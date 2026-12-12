import React, { useEffect, useState } from "react";
import { createRoot } from "react-dom/client";
import { finishLogin, login, logout } from "./auth";
import { Catalog } from "./Catalog";
import { ContestPage } from "./Contests";
import { Dashboard } from "./Dashboard";
import { NoticeToasts } from "./NoticeToasts";
import { Projects } from "./Projects";
import { Auditions } from "./Team";
import { ThemeToggle } from "./ThemeToggle";
import { Button, Feedback, LoadStatus, routeHref, RouteLink, useAction, useApi } from "./ui";
import "./style.css";
import "./catalog.css";

const publicTabs = [
    ["catalog", "Каталог"],
    ["contests", "Конкурсы"],
];
const privateTabs = [
    ["projects", "Мои проекты"],
    ["auditions", "Открытые пробы"],
    ["dashboard", "Рабочий стол"],
];

function route() {
    const query = new URLSearchParams(location.search);
    const tab = query.get("project")
        ? "projects"
        : query.get("contest")
          ? "contests"
          : query.get("release") || query.get("profile") || query.has("q")
            ? "catalog"
            : query.get("invitation") || query.get("section") === "invitations"
              ? "dashboard"
              : query.get("tab");
    return { query, tab };
}

function CatalogSearch({ query, navigate }) {
    const [text, setText] = useState(query);

    useEffect(() => setText(query), [query]);

    function search(event) {
        event.preventDefault();
        const term = text.trim();
        navigate(term ? { tab: "catalog", q: term } : { tab: "catalog" });
    }

    return (
        <form className="catalog-search" role="search" onSubmit={search}>
            <span className="search-icon" aria-hidden="true" />
            <input
                type="search"
                name="q"
                aria-label="Поиск озвучек"
                placeholder="Поиск по каталогу"
                value={text}
                onChange={event => setText(event.target.value)}
                maxLength={200}
            />
            <button type="submit">Найти</button>
        </form>
    );
}

function Navigation({ tab, authenticated, navigate }) {
    function items(tabs) {
        return tabs.map(([id, label]) => (
            <RouteLink
                key={id}
                className="nav-item"
                aria-current={tab === id ? "page" : undefined}
                to={{ tab: id }}
                navigate={navigate}
            >
                <span className={`nav-icon nav-icon-${id}`} aria-hidden="true" />
                {label}
            </RouteLink>
        ));
    }

    return (
        <nav className="side-nav" aria-label="Разделы студии">
            <div className="nav-group">{items(publicTabs)}</div>
            {authenticated && <div className="nav-group nav-group-private">{items(privateTabs)}</div>}
        </nav>
    );
}

function App({ loginFailed }) {
    const [sessionExpired, setSessionExpired] = useState(false);
    const [location, setLocation] = useState(route);
    const profile = useApi("/me", { allowUnauthorized: true });
    const authenticated = profile.loading ? null : Boolean(profile.data) && !sessionExpired;
    const action = useAction();

    function navigate(params = {}) {
        const target = routeHref(params);
        if (window.location.pathname + window.location.search !== target) {
            history.pushState(null, "", target);
            const enteringDetail = ["project", "contest"].some(
                key => params[key] && params[key] !== location.query.get(key),
            );
            if (params.tab || params.release || params.profile || enteringDetail) {
                window.scrollTo(0, 0);
            }
        }
        setLocation(route());
    }

    useEffect(() => {
        const pop = () => setLocation(route());
        const expire = () => setSessionExpired(true);
        window.addEventListener("popstate", pop);
        window.addEventListener("studio-session-expired", expire);
        return () => {
            window.removeEventListener("popstate", pop);
            window.removeEventListener("studio-session-expired", expire);
        };
    }, []);

    const needsLogin = privateTabs.some(([id]) => id === location.tab);
    const locked = needsLogin && !authenticated;
    const shownTabs = [...publicTabs, ...privateTabs];
    const tab =
        location.tab && shownTabs.some(([id]) => id === location.tab)
            ? location.tab
            : authenticated
              ? "dashboard"
              : "catalog";
    const active = Object.fromEntries(location.query);

    function signIn() {
        action.run(() => login());
    }

    function register() {
        action.run(() => login(true));
    }

    const authError = loginFailed
        ? "Не удалось выполнить вход."
        : sessionExpired
          ? "Сессия завершилась. Войдите снова."
          : "";

    return (
        <>
            <a className="skip-link" href="#workspace">
                К содержимому
            </a>
            <header className="topbar">
                <div className="topbar-inner">
                    <RouteLink
                        className="brand"
                        to={{ tab: "catalog" }}
                        navigate={navigate}
                        aria-label="OnlineVoiceStudio, каталог"
                    >
                        <span className="brand-mark" aria-hidden="true">
                            <i />
                            <i />
                            <i />
                        </span>
                        <span>
                            <span className="brand-prefix">Online</span>Voice
                            <span className="brand-accent">Studio</span>
                        </span>
                    </RouteLink>
                    <div className="topbar-tools">
                        <CatalogSearch query={active.q ?? ""} navigate={navigate} />
                        <ThemeToggle />
                    </div>
                    <div className="account">
                        {authenticated ? (
                            <>
                                <span className="username">{profile.data.name}</span>
                                <Button disabled={action.busy} onClick={() => action.run(logout)}>
                                    Выйти
                                </Button>
                            </>
                        ) : (
                            !locked && (
                                <>
                                    <Button
                                        variant="quiet"
                                        disabled={authenticated === null || action.busy}
                                        onClick={register}
                                    >
                                        Регистрация
                                    </Button>
                                    <Button
                                        variant="primary"
                                        disabled={authenticated === null || action.busy}
                                        onClick={signIn}
                                    >
                                        Войти
                                    </Button>
                                </>
                            )
                        )}
                    </div>
                </div>
            </header>
            {authenticated && (
                <NoticeToasts key={profile.data.subject} subject={profile.data.subject} navigate={navigate} />
            )}
            <div className="app-shell">
                <Navigation tab={tab} authenticated={authenticated} navigate={navigate} />
                <main className="workspace" id="workspace" tabIndex={-1}>
                    <Feedback error={authError || action.error || (!locked && profile.error)} />
                    {locked && (
                        <section className="card stack">
                            {profile.loading || profile.error ? (
                                <LoadStatus request={profile} label="Проверяем вход…" />
                            ) : (
                                <>
                                    <h2>Войдите, чтобы открыть этот раздел</h2>
                                    <div className="actions">
                                        <Button variant="primary" disabled={action.busy} onClick={signIn}>
                                            Войти
                                        </Button>
                                        <Button disabled={action.busy} onClick={register}>
                                            Регистрация
                                        </Button>
                                    </div>
                                </>
                            )}
                        </section>
                    )}
                    {tab === "projects" && !locked && (
                        <Projects active={active} navigate={navigate} profile={profile.data} />
                    )}
                    {tab === "auditions" && !locked && <Auditions />}
                    {tab === "dashboard" && !locked && (
                        <Dashboard active={active} navigate={navigate} profile={profile} />
                    )}
                    {tab === "catalog" && (
                        <Catalog active={active} navigate={navigate} authenticated={authenticated} signIn={signIn} />
                    )}
                    {tab === "contests" && (
                        <ContestPage
                            active={active}
                            navigate={navigate}
                            authenticated={authenticated}
                            signIn={signIn}
                        />
                    )}
                </main>
            </div>
        </>
    );
}

const root = createRoot(document.getElementById("root"));
finishLogin().then(
    () => root.render(<App loginFailed={false} />),
    () => root.render(<App loginFailed />),
);
