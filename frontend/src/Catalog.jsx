import React, { useRef } from "react";
import { ReleaseComments } from "./ReleaseComments";
import { Button, dateTime, Feedback, LoadStatus, RouteLink, useApi, Video } from "./ui";

export function Catalog({ active, navigate, authenticated, signIn }) {
    const position = useRef(null);
    if (active.release) {
        return (
            <Release
                key={active.release}
                id={active.release}
                navigate={navigate}
                authenticated={authenticated}
                signIn={signIn}
                position={position}
                query={active.q ?? ""}
            />
        );
    }
    if (active.profile) return <Portfolio key={active.profile} username={active.profile} navigate={navigate} />;
    return <CatalogList query={active.q ?? ""} navigate={navigate} />;
}

function CatalogList({ query, navigate }) {
    const releases = useApi("/public/releases");
    const term = query.trim().toLocaleLowerCase("ru-RU");
    const matches = term
        ? releases.data?.filter(release =>
              [release.title, release.description].some(value => value?.toLocaleLowerCase("ru-RU").includes(term)),
          )
        : releases.data;

    return (
        <div className="catalog">
            {!term && (
                <section className="catalog-feature" aria-labelledby="catalog-feature-title">
                    <div className="feature-photo" aria-hidden="true" />
                    <div className="feature-content">
                        <h1 id="catalog-feature-title">Студия озвучки</h1>
                        <p>Смотрите озвучки и конкурсные премьеры.</p>
                        <Button variant="primary" onClick={() => navigate({ tab: "contests" })}>
                            К конкурсам
                        </Button>
                    </div>
                </section>
            )}
            <section aria-labelledby="catalog-heading">
                <div className="workspace-heading catalog-heading">
                    <h2 id="catalog-heading">{term ? "Результаты поиска" : "Каталог озвучек"}</h2>
                    <Button variant="quiet" onClick={releases.reload}>
                        Обновить
                    </Button>
                </div>
                <LoadStatus request={releases} label="Загружаем выпуски…" />
                {matches?.length === 0 ? (
                    <div className="catalog-empty">
                        <span className="catalog-empty-mark" aria-hidden="true">
                            <span className="play-mark" />
                        </span>
                        <h3>{term ? "Ничего не найдено" : "Открытых выпусков пока нет"}</h3>
                        {term && <Button onClick={() => navigate({ tab: "catalog" })}>Сбросить поиск</Button>}
                    </div>
                ) : (
                    <ReleaseList
                        releases={matches}
                        target={release => (term ? { release: release.id, q: query } : { release: release.id })}
                        navigate={navigate}
                    />
                )}
            </section>
        </div>
    );
}

function ReleaseList({ releases, target, navigate, compact = false }) {
    if (!releases?.length) return null;
    return (
        <div className={compact ? "release-grid release-grid-compact" : "release-grid"}>
            {releases.map(release => (
                <RouteLink key={release.id} className="release-card" to={target(release)} navigate={navigate}>
                    <span className="release-cover" aria-hidden="true">
                        <span className="play-mark" />
                    </span>
                    <span className="release-card-info">
                        <strong>{release.title}</strong>
                        {!compact && release.description && (
                            <span className="release-card-description">{release.description}</span>
                        )}
                        <time dateTime={release.createdAt}>{dateTime(release.createdAt)}</time>
                    </span>
                </RouteLink>
            ))}
        </div>
    );
}

function Portfolio({ username, navigate }) {
    const encoded = encodeURIComponent(username);
    const profile = useApi(`/public/profiles/${encoded}`);
    const works = useApi(`/public/profiles/${encoded}/portfolio`);
    return (
        <div className="stack">
            <div className="workspace-heading">
                <h2>Портфолио</h2>
                <Button onClick={() => navigate({ tab: "catalog" })}>К каталогу</Button>
            </div>
            <LoadStatus request={profile} label="Загружаем профиль…" />
            {profile.data && (
                <article className="card">
                    <h3>{profile.data.name}</h3>
                    <p className="muted">@{profile.data.username}</p>
                    {profile.data.bio && <p className="card-description">{profile.data.bio}</p>}
                </article>
            )}
            <LoadStatus request={works} label="Загружаем работы…" />
            {works.data?.length === 0 && <p className="muted">Открытых выпусков пока нет.</p>}
            <ReleaseList releases={works.data} target={release => ({ release: release.id })} navigate={navigate} />
        </div>
    );
}

function Release({ id, navigate, authenticated, signIn, position, query }) {
    const detail = useApi(`/public/releases/${id}`);
    const player = useRef(null);
    const data = detail.data;
    const back = () => navigate(query ? { tab: "catalog", q: query } : { tab: "catalog" });

    function rememberPosition() {
        position.current = {
            source: data.release.sourceId,
            time: player.current?.currentTime ?? 0,
        };
    }

    function openRelated(target) {
        rememberPosition();
        navigate(target);
    }

    if (!data) {
        return (
            <div className="stack">
                <div>
                    <Button variant="quiet" onClick={back}>
                        ← К каталогу
                    </Button>
                </div>
                <LoadStatus request={detail} label="Загружаем выпуск…" />
            </div>
        );
    }

    const { release, video, versions, credits, comments } = data;
    const related = versions.length > 0;

    return (
        <div className="watch">
            <Button variant="quiet" className="quiet watch-back" onClick={back}>
                ← К каталогу
            </Button>
            <Feedback error={detail.error} />
            <div className={related ? "watch-grid watch-grid-related" : "watch-grid"}>
                <div className="watch-main">
                    <div className="watch-player">
                        <Video
                            media={video}
                            playerRef={player}
                            initialTime={position.current?.source === release.sourceId ? position.current.time : 0}
                        />
                    </div>
                    <div className="watch-info">
                        <h1>{release.title}</h1>
                        <time className="muted" dateTime={release.createdAt}>
                            {dateTime(release.createdAt)}
                        </time>
                        {release.reissuedAt && (
                            <time className="muted" dateTime={release.reissuedAt}>
                                Переиздан {dateTime(release.reissuedAt)}
                            </time>
                        )}
                        {release.description && <p className="watch-description">{release.description}</p>}
                        {credits.length > 0 && (
                            <details className="watch-credits">
                                <summary>Авторы и роли</summary>
                                <ul className="credits">
                                    {credits.map(credit => (
                                        <li key={credit.subject + credit.kind + credit.role}>
                                            {credit.username && credit.kind === "ACTOR" ? (
                                                <button
                                                    type="button"
                                                    className="text-link"
                                                    onClick={() => navigate({ profile: credit.username })}
                                                >
                                                    {credit.name}
                                                </button>
                                            ) : (
                                                credit.name
                                            )}
                                            {" · "}
                                            {credit.role}
                                        </li>
                                    ))}
                                </ul>
                            </details>
                        )}
                    </div>
                    <ReleaseComments
                        releaseId={id}
                        videoId={video.id}
                        comments={comments}
                        player={player}
                        authenticated={authenticated}
                        signIn={signIn}
                        onChange={() => {
                            rememberPosition();
                            detail.reload();
                        }}
                    />
                </div>
                {related && (
                    <aside className="watch-related" aria-labelledby="related-title">
                        <h2 id="related-title">Другие озвучки этого исходника</h2>
                        <ReleaseList
                            releases={versions}
                            target={release => (query ? { release: release.id, q: query } : { release: release.id })}
                            navigate={openRelated}
                            compact
                        />
                    </aside>
                )}
            </div>
        </div>
    );
}
