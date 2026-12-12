const wordsPerCaption = 6;
const longPause = /[.!?…][»"')\]]*$/u;
const shortPause = /[,;:—][»"')\]]*$/u;
const videoWaitMs = 8000;
export const countdownSeconds = 3;
export const millisecondsPerSecond = 1000;

export function captionTrack(text, duration) {
    const words = text.trim().split(/\s+/u).filter(Boolean);
    const weights = words.map(word => {
        const length = word.replace(/[^\p{L}\p{N}]/gu, "").length;
        const pause = longPause.test(word) ? 4 : shortPause.test(word) ? 2 : 0;
        return Math.max(2, length) + pause;
    });
    const total = weights.reduce((sum, weight) => sum + weight, 0);
    const captions = [];
    let elapsed = 0;
    let caption = [];

    words.forEach((word, index) => {
        elapsed += weights[index];
        caption.push({ text: word, endMs: (elapsed / total) * duration });
        if (caption.length === wordsPerCaption || longPause.test(word) || index === words.length - 1) {
            captions.push(caption);
            caption = [];
        }
    });
    return captions;
}

export function secondsLabel(ms) {
    return new Intl.NumberFormat("ru", { minimumFractionDigits: 1, maximumFractionDigits: 1 }).format(
        ms / millisecondsPerSecond,
    );
}

export function delay(ms, signal) {
    return new Promise((resolve, reject) => {
        signal.throwIfAborted();
        const abort = () => {
            clearTimeout(timer);
            reject(signal.reason);
        };
        const timer = setTimeout(() => {
            signal.removeEventListener("abort", abort);
            resolve();
        }, ms);
        signal.addEventListener("abort", abort, { once: true });
    });
}

function awaitVideo(video, event, signal) {
    return new Promise((resolve, reject) => {
        signal.throwIfAborted();
        const timer = setTimeout(failure, videoWaitMs);

        function cleanup() {
            clearTimeout(timer);
            video.removeEventListener(event, done);
            video.removeEventListener("error", failure);
            signal.removeEventListener("abort", abort);
        }
        function done() {
            cleanup();
            resolve();
        }
        function failure() {
            cleanup();
            reject(new Error("Фрагмент не загрузился. Попробуйте ещё раз."));
        }
        function abort() {
            cleanup();
            reject(signal.reason);
        }

        video.addEventListener(event, done, { once: true });
        video.addEventListener("error", failure, { once: true });
        signal.addEventListener("abort", abort, { once: true });
        if (video.error) failure();
    });
}

export async function seekToCue(video, startMs, signal) {
    video.pause();
    if (!video.readyState) await awaitVideo(video, "loadedmetadata", signal);
    signal.throwIfAborted();
    video.playbackRate = 1;
    video.currentTime = Math.min(startMs / millisecondsPerSecond, video.duration);
    if (video.seeking) await awaitVideo(video, "seeked", signal);
}

export async function startCueVideo(video, signal) {
    const playing = awaitVideo(video, "playing", signal);
    await Promise.all([
        playing,
        video.play().catch(() => {
            throw new Error("Не удалось запустить видео фрагмента. Попробуйте ещё раз.");
        }),
    ]);
}
