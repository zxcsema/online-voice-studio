import { accessToken, clearTokens, refreshTokens } from "./auth";

const errors = {
    400: "Проверьте заполнение полей.",
    401: "Сессия завершилась. Войдите снова.",
    403: "У вас нет доступа к этому действию.",
    404: "Объект не найден или больше недоступен.",
    409: "Состояние изменилось. Обновите раздел.",
    413: "Файл превышает допустимый размер.",
    422: "Проверьте параметры запроса.",
};

function sessionExpired() {
    clearTokens();
    window.dispatchEvent(new Event("studio-session-expired"));
}

async function request(path, options = {}, retry = true) {
    const { method = "GET", body, signal } = options;
    const multipart = body instanceof FormData;
    const headers = new Headers(options.headers);

    const publicRead = method === "GET" && path.startsWith("/public/");
    const token = publicRead ? null : accessToken();
    if (token) headers.set("Authorization", "Bearer " + token);
    if (body !== undefined && !multipart) headers.set("Content-Type", "application/json");

    const response = await fetch("/api" + path, {
        method,
        headers,
        signal,
        credentials: "omit",
        body: multipart || body === undefined ? body : JSON.stringify(body),
    });

    if (retry && response.status === 401 && token && accessToken()) {
        if (accessToken() !== token || (await refreshTokens())) return request(path, options, false);
    }

    return response;
}

export async function api(path, { allowNotFound = false, allowUnauthorized = false, ...options } = {}) {
    let response;
    try {
        response = await request(path, options);
    } catch (error) {
        if (!(error instanceof TypeError)) throw error;
        throw new Error("Нет связи с сервером. Проверьте подключение и попробуйте ещё раз.");
    }

    if (allowNotFound && response.status === 404) return null;
    if (allowUnauthorized && response.status === 401) {
        clearTokens();
        return null;
    }

    if (!response.ok) {
        if (response.status === 401) sessionExpired();
        const detail = await response.json().catch(() => null);
        throw new Error(detail?.detail || detail?.message || errors[response.status] || "Запрос не удалось выполнить.");
    }

    return response.status === 204 ? undefined : response.json();
}

export async function watchBuilds(project, refresh, signal) {
    while (!signal.aborted) {
        try {
            const response = await request(`/projects/${project}/builds/events`, { signal });
            if (response.status === 401) sessionExpired();
            if (response.status === 401 || response.status === 403 || response.status === 404) return;
            if (!response.ok || !response.body) throw new Error("Поток обновлений недоступен");

            const reader = response.body.pipeThrough(new TextDecoderStream()).getReader();
            let pending = "";
            while (!signal.aborted) {
                const { value, done } = await reader.read();
                if (done) break;
                pending += value.replaceAll("\r", "");
                const messages = pending.split("\n\n");
                pending = messages.pop();
                if (messages.some(message => message.startsWith("event:refresh"))) refresh();
            }
        } catch {
            if (!signal.aborted) refresh();
        }

        if (!signal.aborted) await new Promise(resolve => setTimeout(resolve, 2000));
    }
}
