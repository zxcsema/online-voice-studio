import { useEffect, useRef, useState } from "react";

const LOAD_TIMEOUT_MS = 15_000;
const TRIM_CHECK_INTERVAL_MS = 20;

export function useMixPlayback() {
    const context = useRef(null);
    const session = useRef(null);
    const [playing, setPlaying] = useState(null);
    const [error, setError] = useState("");

    function stop() {
        session.current?.close();
        session.current = null;
        setPlaying(null);
    }

    useEffect(() => () => {
        session.current?.close();
        session.current = null;
        void context.current?.close();
        context.current = null;
    }, []);

    async function play(clips, target) {
        stop();
        setError("");
        if (clips.length === 0) {
            setError("В выбранном интервале нет звука.");
            return;
        }

        const controller = new AbortController();
        const { signal } = controller;
        const players = new Map();
        const playback = {
            players,
            close() {
                controller.abort();
                for (const { audio, source, volume, start, trim } of players.values()) {
                    clearTimeout(start);
                    clearInterval(trim);
                    audio.pause();
                    audio.removeAttribute("src");
                    audio.load();
                    source.disconnect();
                    volume.disconnect();
                }
            },
        };
        session.current = playback;
        setPlaying(target);

        function fail() {
            if (signal.aborted) return;
            stop();
            setError("Не удалось прослушать аудио. Обновите дорожки и попробуйте снова.");
        }

        try {
            const output = context.current ??= new AudioContext();
            await output.resume();
            if (signal.aborted) return;

            let remaining = clips.length;
            for (const clip of clips) {
                const audio = new Audio();
                audio.preload = "auto";
                const source = output.createMediaElementSource(audio);
                const volume = output.createGain();
                volume.gain.value = clip.gain;
                source.connect(volume).connect(output.destination);

                const player = { audio, source, volume };
                players.set(clip.trackId, player);
                audio.addEventListener("error", fail, { signal });
                audio.addEventListener("loadedmetadata", () => {
                    audio.currentTime = clip.trimStartMs / 1000;
                }, { once: true, signal });
                audio.src = clip.url;
            }

            await Promise.all([...players.values()].map(({ audio }) => readyToPlay(audio, signal)));
            if (signal.aborted) return;
            for (const clip of clips) {
                const player = players.get(clip.trackId);
                const { audio } = player;
                let finished = false;
                function finish() {
                    if (finished) return;
                    finished = true;
                    clearInterval(player.trim);
                    audio.pause();
                    remaining -= 1;
                    if (remaining === 0) stop();
                }
                audio.addEventListener("ended", finish, { once: true, signal });
                player.start = setTimeout(() => {
                    void audio.play().catch(fail);
                    player.trim = setInterval(() => {
                        if (audio.currentTime >= clip.trimEndMs / 1000) finish();
                    }, TRIM_CHECK_INTERVAL_MS);
                }, clip.offsetMs);
            }
        } catch {
            fail();
        }
    }

    function setGain(trackId, gain) {
        const player = session.current?.players.get(trackId);
        if (player && gain >= 0 && gain <= 4) player.volume.gain.value = gain;
    }

    return { play, playing, stop, setGain, error };
}

function readyToPlay(audio, signal) {
    if (!audio.seeking && audio.readyState >= HTMLMediaElement.HAVE_FUTURE_DATA) return Promise.resolve();

    return new Promise((resolve, reject) => {
        const timeout = setTimeout(() => finish(reject), LOAD_TIMEOUT_MS);
        function finish(done) {
            clearTimeout(timeout);
            signal.removeEventListener("abort", aborted);
            audio.removeEventListener("canplay", ready);
            done();
        }
        const aborted = () => finish(reject);
        const ready = () => {
            if (!audio.seeking) finish(resolve);
        };
        signal.addEventListener("abort", aborted, { once: true });
        audio.addEventListener("canplay", ready);
    });
}
