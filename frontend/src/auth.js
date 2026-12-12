const tokenKey = "studio-tokens";
const loginKey = "studio-login";
let tokens = readStored(tokenKey);
let refreshing;

function readStored(key) {
    try {
        return JSON.parse(sessionStorage.getItem(key) ?? "null");
    } catch {
        return null;
    }
}

export function accessToken() {
    return tokens?.access_token;
}

export function clearTokens() {
    tokens = null;
    sessionStorage.removeItem(tokenKey);
}

function saveTokens(value) {
    tokens = value;
    sessionStorage.setItem(tokenKey, JSON.stringify(value));
}

async function authRequest(path, body) {
    const response = await fetch(
        "/api/auth/" + path,
        body === undefined
            ? undefined
            : {
                  method: "POST",
                  headers: { "Content-Type": "application/json" },
                  body: JSON.stringify(body),
              },
    );
    if (response.ok) return response.json();

    const problem = await response.json().catch(() => null);
    const error = new Error(problem?.detail || "Не удалось связаться со службой входа.");
    error.status = response.status;
    throw error;
}

export async function login(register = false) {
    const config = await authRequest("config");
    const state = [...crypto.getRandomValues(new Uint8Array(32))]
        .map(byte => byte.toString(16).padStart(2, "0"))
        .join("");

    sessionStorage.setItem(loginKey, JSON.stringify({ state, returnQuery: location.search }));

    const url = new URL(config.authorization_url);
    url.search = new URLSearchParams({
        client_id: config.client_id,
        redirect_uri: config.redirect_uri,
        response_type: "code",
        scope: "openid profile email",
        state,
    });
    if (register) url.searchParams.set("prompt", "create");

    location.assign(url);
}

export async function finishLogin() {
    if (location.pathname !== "/callback") return;

    const params = new URLSearchParams(location.search);
    const attempt = readStored(loginKey);
    sessionStorage.removeItem(loginKey);

    const returnQuery = attempt?.returnQuery;
    const redirectUri = location.origin + location.pathname;
    history.replaceState(null, "", returnQuery?.startsWith("?") ? "/" + returnQuery : "/");

    const code = params.get("code");
    if (!code || !attempt?.state || params.get("state") !== attempt.state || params.has("error")) {
        throw new Error("Не удалось выполнить вход.");
    }

    saveTokens(await authRequest("callback", { code, redirect_uri: redirectUri }));
}

export function refreshTokens() {
    const previous = tokens;
    if (!previous?.refresh_token) return Promise.resolve(false);

    refreshing ??= authRequest("refresh", { refresh_token: previous.refresh_token })
        .then(next => {
            if (tokens === previous) saveTokens({ ...next, id_token: next.id_token ?? previous.id_token });
            return Boolean(tokens);
        })
        .catch(error => {
            if (error.status !== 401) throw error;
            if (tokens === previous) clearTokens();
            return Boolean(tokens);
        })
        .finally(() => {
            refreshing = undefined;
        });

    return refreshing;
}

export async function logout() {
    const idToken = tokens?.id_token;
    clearTokens();
    window.dispatchEvent(new Event("studio-session-expired"));

    const config = await authRequest("config");
    const form = document.createElement("form");
    form.method = "POST";
    form.action = config.logout_url;

    const fields = { client_id: config.client_id, post_logout_redirect_uri: config.post_logout_redirect_uri };
    if (idToken) fields.id_token_hint = idToken;
    for (const [name, value] of Object.entries(fields)) {
        const input = document.createElement("input");
        input.type = "hidden";
        input.name = name;
        input.value = value;
        form.append(input);
    }

    document.body.append(form);
    form.submit();
}
