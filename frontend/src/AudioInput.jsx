import React, { useLayoutEffect, useMemo, useRef, useState } from "react";
import {
    captionTrack,
    countdownSeconds,
    delay,
    millisecondsPerSecond,
    secondsLabel,
    seekToCue,
    startCueVideo,
} from "./takeTiming";
import { audioFormats, Button, Feedback, Video } from "./ui";
import "./audio-input.css";

const formats = [
    { type: "audio/webm;codecs=opus", extension: "webm" },
    { type: "audio/ogg;codecs=opus", extension: "ogg" },
];
const cueUpdateMs = 50;
const buttonLabels = {
    idle: "Записать с микрофона",
    preparing: "Отменить",
    countdown: "Отменить запись",
    recording: "Остановить запись",
    rehearsing: "Остановить репетицию",
};

function RecordedAudio({ file, player }) {
    useLayoutEffect(() => {
        const audio = player.current;
        const url = URL.createObjectURL(file);
        audio.src = url;
        return () => URL.revokeObjectURL(url);
    }, [file, player]);

    return <audio ref={player} controls />;
}

export function AudioInput({ videoRef, media, segment, disabled, onBusyChange }) {
    const [phase, setPhase] = useState("idle");
    const [countdown, setCountdown] = useState(0);
    const [elapsed, setElapsed] = useState(0);
    const [clip, setClip] = useState(null);
    const [error, setError] = useState("");
    const capture = useRef(null);
    const input = useRef(null);
    const preview = useRef(null);
    const duration = segment ? segment.endMs - segment.startMs : 0;
    const busy = phase !== "idle";

    useLayoutEffect(() => {
        const stopHidden = () => {
            if (document.hidden) capture.current?.stop();
        };
        document.addEventListener("visibilitychange", stopHidden);
        return () => {
            document.removeEventListener("visibilitychange", stopHidden);
            capture.current?.stop();
        };
    }, []);

    async function start(rehearse = false) {
        if (capture.current || disabled) return;

        const video = videoRef?.current;
        const fileInput = input.current;
        const controller = new AbortController();
        const session = {};
        const wasMuted = video?.muted;
        let stream;
        let recorder;
        let startedAt;
        let stopClock;
        let refreshClock;
        let recordedDuration = 0;

        function release() {
            if (controller.signal.aborted) return;
            controller.abort();
            clearTimeout(stopClock);
            clearInterval(refreshClock);
            if (video) {
                video.pause();
                video.muted = wasMuted;
            }
            stream?.getTracks().forEach(track => track.stop());
        }

        function finish(file) {
            release();
            if (capture.current !== session) return;
            capture.current = null;
            if (!fileInput.isConnected) return;
            setPhase("idle");
            onBusyChange?.(false);
            if (!file) return;

            const transfer = new DataTransfer();
            transfer.items.add(file);
            fileInput.files = transfer.files;
            setClip({ file, durationMs: recordedDuration || performance.now() - startedAt });
        }

        session.stop = () => {
            if (controller.signal.aborted) return;
            if (recorder?.state === "recording") {
                recordedDuration = performance.now() - startedAt;
                recorder.stop();
                release();
            } else {
                finish();
            }
        };
        capture.current = session;
        setError("");
        setElapsed(0);
        setPhase("preparing");
        onBusyChange?.(true);
        preview.current?.pause();

        try {
            if (!rehearse) {
                const format = formats.find(item => window.MediaRecorder?.isTypeSupported(item.type));
                if (!format) throw new Error("Микрофон недоступен. Загрузите аудиофайл.");

                stream = await navigator.mediaDevices.getUserMedia({ audio: true });
                if (controller.signal.aborted) {
                    stream.getTracks().forEach(track => track.stop());
                    return;
                }

                recorder = new MediaRecorder(stream, { mimeType: format.type });
                const chunks = [];
                recorder.ondataavailable = event => {
                    if (event.data.size) chunks.push(event.data);
                };
                recorder.onstop = () => {
                    const file = chunks.length
                        ? new File(chunks, `recording.${format.extension}`, { type: recorder.mimeType })
                        : null;
                    finish(file);
                };
                recorder.onerror = () => {
                    setError("Запись прервалась. Попробуйте записать дубль заново.");
                    session.stop();
                };
            }

            if (video && segment) {
                if (!rehearse) video.muted = true;
                await seekToCue(video, segment.startMs, controller.signal);
            }
            if (segment && !rehearse) {
                setPhase("countdown");
                for (let seconds = countdownSeconds; seconds > 0; seconds -= 1) {
                    setCountdown(seconds);
                    await delay(millisecondsPerSecond, controller.signal);
                }
            }
            if (video && segment) await startCueVideo(video, controller.signal);
            controller.signal.throwIfAborted();

            recorder?.start();
            startedAt = performance.now();
            setPhase(rehearse ? "rehearsing" : "recording");
            if (segment) {
                refreshClock = setInterval(
                    () => setElapsed(Math.min(duration, performance.now() - startedAt)),
                    cueUpdateMs,
                );
                stopClock = setTimeout(session.stop, duration);
            }
        } catch (failure) {
            if (controller.signal.aborted) return;
            finish();
            setError(
                failure.name === "NotAllowedError"
                    ? "Разрешите доступ к микрофону или выберите файл."
                    : failure.message,
            );
        }
    }

    return (
        <div className="stack">
            {segment && (
                <TakeGuide
                    media={media}
                    videoRef={videoRef}
                    segment={segment}
                    duration={duration}
                    elapsed={elapsed}
                    phase={phase}
                    countdown={countdown}
                />
            )}
            <div className="actions">
                <Button
                    variant={phase === "idle" ? "primary" : "secondary"}
                    disabled={disabled}
                    onClick={() => {
                        if (busy) capture.current?.stop();
                        else void start();
                    }}
                >
                    {buttonLabels[phase]}
                </Button>
                {segment && !busy && (
                    <Button disabled={disabled} onClick={() => void start(true)}>
                        Репетиция
                    </Button>
                )}
            </div>
            <label>
                Аудиофайл
                <input
                    ref={input}
                    type="file"
                    name="file"
                    accept={audioFormats}
                    required
                    disabled={busy || disabled}
                    onChange={() => setClip(null)}
                />
            </label>
            {clip && (
                <div>
                    {segment && (
                        <p className="muted">
                            Записано {secondsLabel(clip.durationMs)} с из {secondsLabel(duration)} с
                        </p>
                    )}
                    <RecordedAudio file={clip.file} player={preview} />
                </div>
            )}
            <Feedback error={error} />
        </div>
    );
}

function TakeGuide({ media, videoRef, segment, duration, elapsed, phase, countdown }) {
    const track = useMemo(() => captionTrack(segment.text, duration), [segment.text, duration]);
    const timing = phase === "recording" || phase === "rehearsing";
    const showsCaption = timing || phase === "countdown";
    const words = track.find(caption => elapsed < caption.at(-1).endMs) ?? track.at(-1) ?? [];
    const activeWord = timing ? words.findIndex(word => elapsed < word.endMs) : -1;
    const state = {
        preparing: "Готовим фрагмент…",
        countdown: `Запись через ${countdown}`,
        recording: "Идёт запись",
        rehearsing: "Репетиция",
    }[phase];

    return (
        <div className="take-guide stack">
            <div className="take-guide-frame">
                <Video media={media} segment={segment} playerRef={videoRef} controls={phase === "idle"} />
                {showsCaption && (
                    <p className="take-caption">
                        {words.map((word, index) => (
                            <React.Fragment key={index}>
                                {index > 0 && " "}
                                <span className={index === activeWord ? "take-caption-word" : undefined}>
                                    {word.text}
                                </span>
                            </React.Fragment>
                        ))}
                    </p>
                )}
            </div>
            {phase === "idle" ? (
                <p className="muted">Подсказка темпа · фрагмент {secondsLabel(duration)} с</p>
            ) : (
                <div className="take-progress">
                    <strong role="status">{state}</strong>
                    <progress aria-label="Время фрагмента" max={duration} value={elapsed} />
                    <span>{secondsLabel(Math.max(0, duration - elapsed))} с</span>
                </div>
            )}
        </div>
    );
}
