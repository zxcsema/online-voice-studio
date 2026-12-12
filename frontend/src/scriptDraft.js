import { useCallback, useLayoutEffect, useRef, useState } from "react";
import { readScriptDocument } from "./scriptDocument";

const saveDelayMs = 300;

function readDraft(key) {
    try {
        const stored = JSON.parse(sessionStorage.getItem(key));
        if (!stored || typeof stored.fileName !== "string" || !Number.isSafeInteger(stored.revision)) return null;

        const script = readScriptDocument(JSON.stringify(stored.script), { draft: true });
        return { fileName: stored.fileName, revision: stored.revision, script };
    } catch {
        return null;
    }
}

export function useScriptDraft(subject, projectId) {
    const key = `studio-script-draft-v1:${subject}:${projectId}`;
    const [draft, setDraft] = useState(() => readDraft(key));
    const [restored, setRestored] = useState(Boolean(draft));
    const [storageError, setStorageError] = useState(false);
    const current = useRef(draft);
    const persisted = useRef(draft);
    const timer = useRef(null);

    const flush = useCallback(() => {
        clearTimeout(timer.current);
        if (current.current === persisted.current) return true;

        try {
            if (current.current) sessionStorage.setItem(key, JSON.stringify(current.current));
            else sessionStorage.removeItem(key);
            persisted.current = current.current;
            return true;
        } catch {
            return false;
        }
    }, [key]);

    useLayoutEffect(() => {
        window.addEventListener("pagehide", flush);
        return () => {
            window.removeEventListener("pagehide", flush);
            flush();
        };
    }, [flush]);

    function update(value) {
        const next = typeof value === "function" ? value(current.current) : value;
        current.current = next;
        setDraft(next);
        clearTimeout(timer.current);
        if (next) {
            timer.current = setTimeout(() => setStorageError(!flush()), saveDelayMs);
        } else {
            setStorageError(!flush());
        }
    }

    function replace(next) {
        setRestored(false);
        update(next);
    }

    return { draft, update, replace, restored, storageError };
}
