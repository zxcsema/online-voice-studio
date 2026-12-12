import React, { useCallback, useEffect, useState } from "react";
import { api } from "./api";
import { Button } from "./ui";
import "./notice-toasts.css";

const pollIntervalMs = 4000;
const visibleLimit = 3;
const rememberedLimit = 120;
const toastDurationMs = 9000;
export const noticesChanged = "studio-notices-changed";

export async function markNoticeRead(id) {
    await api(`/notifications/${id}/read`, { method: "PUT" });
    window.dispatchEvent(new CustomEvent(noticesChanged, { detail: id }));
}

function shownNotices(key) {
    try {
        const saved = JSON.parse(sessionStorage.getItem(key));
        if (Array.isArray(saved)) return new Set(saved);
    } catch {}
    return new Set();
}

export function NoticeToasts({ subject, navigate }) {
    const [notices, setNotices] = useState([]);

    const dismiss = useCallback(id => {
        setNotices(current => current.filter(notice => notice.id !== id));
    }, []);

    useEffect(() => {
        const key = `studio-toasts:${subject}`;
        const shown = shownNotices(key);
        const controller = new AbortController();
        let loading = false;

        async function poll() {
            if (document.hidden || loading) return;
            loading = true;
            try {
                const unread = await api("/notifications/unread", { signal: controller.signal });
                if (controller.signal.aborted) return;

                const fresh = unread.filter(notice => !shown.has(notice.id));
                for (const notice of [...fresh].reverse()) shown.add(notice.id);
                while (shown.size > rememberedLimit) shown.delete(shown.values().next().value);
                if (fresh.length) {
                    try {
                        sessionStorage.setItem(key, JSON.stringify([...shown]));
                    } catch {}
                    window.dispatchEvent(new CustomEvent(noticesChanged));
                }

                const unreadIds = new Set(unread.map(notice => notice.id));
                setNotices(current =>
                    [...fresh, ...current.filter(notice => unreadIds.has(notice.id))].slice(0, visibleLimit),
                );
            } catch {
                // Recover on the next poll or when the tab becomes visible.
            } finally {
                loading = false;
            }
        }

        const onRead = event => {
            if (event.detail) dismiss(event.detail);
        };
        const timer = window.setInterval(poll, pollIntervalMs);
        document.addEventListener("visibilitychange", poll);
        window.addEventListener(noticesChanged, onRead);
        void poll();
        return () => {
            controller.abort();
            window.clearInterval(timer);
            document.removeEventListener("visibilitychange", poll);
            window.removeEventListener(noticesChanged, onRead);
        };
    }, [subject, dismiss]);

    function open(notice) {
        dismiss(notice.id);
        navigate(Object.fromEntries(new URLSearchParams(notice.target)));
        void markNoticeRead(notice.id).catch(() => {});
    }

    return (
        <aside
            className="notice-toasts"
            aria-label="Всплывающие уведомления"
            aria-live="polite"
            aria-relevant="additions"
        >
            {notices.map(notice => (
                <NoticeToast key={notice.id} notice={notice} dismiss={dismiss} open={open} />
            ))}
        </aside>
    );
}

function NoticeToast({ notice, dismiss, open }) {
    const [hovered, setHovered] = useState(false);
    const [focused, setFocused] = useState(false);

    useEffect(() => {
        if (hovered || focused) return;
        const timer = window.setTimeout(() => dismiss(notice.id), toastDurationMs);
        return () => window.clearTimeout(timer);
    }, [dismiss, notice.id, hovered, focused]);

    return (
        <article
            className="notice-toast"
            onPointerEnter={() => setHovered(true)}
            onPointerLeave={() => setHovered(false)}
            onFocus={() => setFocused(true)}
            onBlur={event => {
                if (!event.currentTarget.contains(event.relatedTarget)) setFocused(false);
            }}
        >
            <p>{notice.message}</p>
            <Button
                className="quiet notice-dismiss"
                aria-label="Закрыть уведомление"
                onClick={() => dismiss(notice.id)}
            >
                <span aria-hidden="true">×</span>
            </Button>
            <div>
                <Button onClick={() => open(notice)}>Открыть</Button>
            </div>
        </article>
    );
}
