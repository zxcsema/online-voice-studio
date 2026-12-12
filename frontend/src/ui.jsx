import React, { useEffect, useState } from "react";
import { api } from "./api";

export const audioFormats = "audio/wav,audio/flac,audio/mpeg,audio/ogg,audio/webm,.wav,.flac,.mp3,.ogg,.opus,.webm";
export const videoFormats = "video/mp4,video/webm";
export const dateTime = value =>
    value ? new Date(value).toLocaleString("ru-RU", { dateStyle: "short", timeStyle: "short" }) : "Срок не задан";
export const localTime = value => {
    if (!value) return "";
    const date = new Date(value);
    return new Date(+date - date.getTimezoneOffset() * 60_000).toISOString().slice(0, 16);
};
export const asDate = value => (value ? new Date(value).toISOString() : null);
export const timecode = ms => {
    const seconds = ms / 1000;
    return `${Math.floor(seconds / 60)}:${(seconds % 60).toFixed(3).padStart(6, "0")}`;
};

export function useApi(path, options = {}) {
    const [result, setResult] = useState(null);
    const [revision, setRevision] = useState(0);
    const allowNotFound = options.allowNotFound === true;
    const allowUnauthorized = options.allowUnauthorized === true;

    useEffect(() => {
        if (!path) return;
        const controller = new AbortController();
        api(path, { signal: controller.signal, allowNotFound, allowUnauthorized })
            .then(result => {
                if (!controller.signal.aborted) setResult({ path, revision, data: result, error: "" });
            })
            .catch(failure => {
                if (!controller.signal.aborted)
                    setResult(current => ({
                        path,
                        revision,
                        data: current?.path === path ? current.data : null,
                        error: failure.message,
                    }));
            });
        return () => controller.abort();
    }, [path, revision, allowNotFound, allowUnauthorized]);
    const current = result?.path === path ? result : null;
    return {
        loading: Boolean(path) && !current,
        pending: Boolean(path) && current?.revision !== revision,
        data: current?.data ?? null,
        error: current?.error ?? "",
        reload: () => setRevision(value => value + 1),
    };
}

export function useAction() {
    const [error, setError] = useState("");
    const [busy, setBusy] = useState(false);
    async function run(action, success) {
        if (busy) return;
        setError("");
        setBusy(true);
        try {
            const result = await action();
            success?.(result);
        } catch (failure) {
            setError(failure.message);
        } finally {
            setBusy(false);
        }
    }
    return { busy, error, run, clearError: () => setError("") };
}

export function Feedback({ error }) {
    return error ? (
        <p className="feedback error" role="alert">
            {error}
        </p>
    ) : null;
}

export function LoadStatus({ request, label }) {
    if (request.pending)
        return (
            <p className="muted" role="status">
                {label}
            </p>
        );
    if (!request.error) return null;

    return (
        <div className="stack">
            <Feedback error={request.error} />
            <div>
                <Button onClick={request.reload}>Попробовать снова</Button>
            </div>
        </div>
    );
}

export function routeHref(params) {
    const query = new URLSearchParams(params);
    return query.size ? `/?${query}` : "/";
}

export function RouteLink({ to, navigate, ...props }) {
    return (
        <a
            {...props}
            href={routeHref(to)}
            onClick={event => {
                if (event.button !== 0 || event.ctrlKey || event.metaKey || event.altKey || event.shiftKey) return;
                event.preventDefault();
                navigate(to);
            }}
        />
    );
}

export function Form({ onSubmit, children, className = "editor-form", ...props }) {
    return (
        <form
            className={className}
            {...props}
            onSubmit={event => {
                event.preventDefault();
                onSubmit(new FormData(event.currentTarget), event.currentTarget);
            }}
        >
            {children}
        </form>
    );
}

export function Field({ label, ...props }) {
    return (
        <label>
            {label}
            <input {...props} />
        </label>
    );
}

export function Text({ label, rows = 3, ...props }) {
    return (
        <label>
            {label}
            <textarea rows={rows} {...props} />
        </label>
    );
}

export function Select({ label, children, ...props }) {
    return (
        <label>
            {label}
            <select {...props}>{children}</select>
        </label>
    );
}

export function Button({ children, variant = "secondary", type = "button", ...props }) {
    return (
        <button className={variant} type={type} {...props}>
            {children}
        </button>
    );
}

export function Submit(props) {
    return <Button variant="primary" type="submit" {...props} />;
}

export function Status({ value }) {
    const labels = {
        SUBMITTED: "На рассмотрении",
        ACCEPTED: "Принято",
        DECLINED: "Отклонено",
        REJECTED: "Отклонено",
        PENDING: "Ожидает ответа",
        EXPIRED: "Срок истёк",
        DRAFT: "Черновик",
        RETURNED: "На доработке",
        QUEUED: "В очереди",
        PROCESSING: "Обработка",
        READY: "Готово",
        FAILED: "Ошибка",
        CANCELLED: "Отменено",
        APPROVED: "Утверждено",
        ADMITTED: "Допущено",
        CLOSED: "Закрыто",
        OPEN: "Открыто",
        PROGRAM: "Программа утверждена",
        FINISHED: "Завершён",
        WITHDRAWN: "Снята",
    };

    return <span className={`status ${value.toLowerCase()}`}>{labels[value] ?? value}</span>;
}

export function Video({ media, segment, initialTime, playerRef, ...props }) {
    if (!media) return null;
    return (
        <video
            key={media.id}
            ref={playerRef}
            controls
            preload="metadata"
            playsInline
            src={media.url}
            onLoadedMetadata={event => {
                const start = segment ? segment.startMs / 1000 : initialTime;
                if (start) event.currentTarget.currentTime = Math.min(start, event.currentTarget.duration);
            }}
            onTimeUpdate={
                segment
                    ? event => {
                          const video = event.currentTarget;
                          if (video.currentTime >= segment.endMs / 1000 && !video.paused) video.pause();
                      }
                    : undefined
            }
            {...props}
        />
    );
}

export function Audio({ media, playerRef, ...props }) {
    return media ? <audio ref={playerRef} controls preload="none" src={media.url} {...props} /> : null;
}
