import React, { useEffect, useRef, useState } from "react";
import { Feedback, timecode } from "./ui";

const SECONDS_PER_MILLISECOND = 0.001;
const SEEK_TOLERANCE_SECONDS = 0.015;
const AUDIO_SYNC_TOLERANCE_SECONDS = 0.12;

export function TakeVideoPreview({ source, take, line }) {
    const videoRef = useRef(null);
    const audioRef = useRef(null);
    const [error, setError] = useState("");
    const start = line.startMs * SECONDS_PER_MILLISECOND;
    const end = Math.min(line.endMs, source.durationMs) * SECONDS_PER_MILLISECOND;

    useEffect(() => {
        const video = videoRef.current;
        const audio = audioRef.current;
        return () => {
            video?.pause();
            audio?.pause();
        };
    }, []);

    function pauseAudio() {
        audioRef.current?.pause();
    }

    function checkEnd() {
        const video = videoRef.current;
        if (video.currentTime < end) return;

        video.pause();
        pauseAudio();
        if (video.currentTime > end + SEEK_TOLERANCE_SECONDS) video.currentTime = end;
    }

    function syncAudio() {
        const video = videoRef.current;
        const audio = audioRef.current;
        const offset = Math.max(0, video.currentTime - start);
        if (video.paused || video.seeking || video.currentTime >= end || offset >= audio.duration) {
            pauseAudio();
            return;
        }

        if (Math.abs(audio.currentTime - offset) > AUDIO_SYNC_TOLERANCE_SECONDS || audio.paused) {
            audio.currentTime = offset;
        }
        audio.playbackRate = video.playbackRate;
        void audio.play().catch(failure => {
            if (failure.name === "AbortError") return;
            video.pause();
            setError("Не удалось воспроизвести дубль. Попробуйте открыть его ещё раз.");
        });
    }

    function seekWithinLine() {
        const video = videoRef.current;
        if (video.currentTime < start - SEEK_TOLERANCE_SECONDS) video.currentTime = start;
        else if (video.currentTime > end + SEEK_TOLERANCE_SECONDS) video.currentTime = end;
        else syncAudio();
    }

    if (end <= start) return <Feedback error="Эта реплика выходит за пределы текущего исходника." />;
    return (
        <div className="stack">
            <p className="muted">Фрагмент {timecode(line.startMs)}–{timecode(Math.min(line.endMs, source.durationMs))}. Звук выбранного дубля.</p>
            <video
                ref={videoRef}
                src={source.url}
                aria-label="Видео с дублем"
                controls
                muted
                playsInline
                preload="metadata"
                onLoadedMetadata={event => { event.currentTarget.currentTime = start; }}
                onPlay={event => {
                    const video = event.currentTarget;
                    setError("");
                    if (video.currentTime < start - SEEK_TOLERANCE_SECONDS || video.currentTime >= end) {
                        video.currentTime = start;
                    }
                }}
                onPlaying={syncAudio}
                onRateChange={syncAudio}
                onSeeking={pauseAudio}
                onSeeked={seekWithinLine}
                onWaiting={pauseAudio}
                onPause={pauseAudio}
                onTimeUpdate={checkEnd}
                onError={() => setError("Не удалось загрузить исходное видео. Обновите страницу.")}
            />
            <audio
                ref={audioRef}
                src={take.url}
                preload="auto"
                onError={() => setError("Не удалось загрузить дубль. Обновите страницу.")}
            />
            <Feedback error={error} />
        </div>
    );
}
