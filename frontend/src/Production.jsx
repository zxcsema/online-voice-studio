import React, { useState } from "react";
import { api } from "./api";
import { buildIsCurrent, buildPending, missingRequiredLines } from "./projectWorkflow";
import { TakeVideoPreview } from "./TakeVideoPreview";
import { useMixPlayback } from "./useMixPlayback";
import {
    audioFormats,
    Button,
    dateTime,
    Feedback,
    Field,
    Form,
    LoadStatus,
    Select,
    Status,
    Submit,
    Text,
    timecode,
    useAction,
    useApi,
    Video,
} from "./ui";

export function ProjectProduction({ data, activeBuild, navigate, builds, releases, onUpdate }) {
    const { project, scenes, lines, characters, source } = data;
    const path = `/projects/${project.id}`;
    const canMix = project.engineer && !project.published;
    const mix = useApi(canMix ? path + "/mix" : null);
    const action = useAction();
    const missing = missingRequiredLines(data.lines);
    const canBuild = Boolean(project.sourceId) && missing.length === 0;
    const release = releases.data?.[0];
    const fragments = source
        ? scenes.filter(scene => scene.startMs > 0 || scene.endMs < source.durationMs)
        : [];

    function mutate(target, method, body, refresh, headers) {
        action.run(() => api(target, { method, body, headers }), refresh);
    }

    function refreshMix() {
        mix.reload();
        builds.reload();
        onUpdate();
    }

    function request(body) {
        mutate(
            path + "/builds",
            "POST",
            body,
            build => {
                builds.reload();
                navigate({ project: project.id, section: "builds", build: build.id });
            },
            { "Idempotency-Key": crypto.randomUUID() },
        );
    }

    function publishBuild(build, fields) {
        const input = { ...fields, buildId: build.id };
        mutate(path + "/releases", "POST", input, () => {
            releases.reload();
            onUpdate();
            navigate({ project: project.id, section: "builds", build: build.id });
        });
    }

    return (
        <div className="stack">
            <Feedback error={action.error || releases.error} />
            {canMix && (
                <section className="card stack">
                    <div className="card-heading">
                        <h3>Сведение</h3>
                        {mix.data?.version > 0 && <span className="status">Версия {mix.data.version}</span>}
                    </div>
                    <LoadStatus request={mix} label="Загружаем дорожки…" />
                    {mix.data && (
                        <MixForm
                            key={`${mix.data.version}-${mix.data.tracks.map(track => track.id).join(",")}`}
                            mix={mix.data}
                            source={source}
                            lines={lines}
                            characters={characters}
                            busy={action.busy}
                            save={body => mutate(path + "/mix", "PUT", body, refreshMix)}
                            remove={id => mutate(path + "/mix/tracks/" + id, "DELETE", undefined, refreshMix)}
                        />
                    )}
                    <details>
                        <summary>Добавить музыку или эффект</summary>
                        <Form
                            onSubmit={(body, form) =>
                                mutate(path + "/mix/tracks", "POST", body, () => {
                                    form.reset();
                                    refreshMix();
                                })
                            }
                        >
                            <Field label="Название дорожки" name="name" maxLength="160" required />
                            <Field label="Аудиофайл дорожки" name="file" type="file" accept={audioFormats} required />
                            <Submit disabled={action.busy}>Добавить дорожку</Submit>
                        </Form>
                    </details>
                </section>
            )}
            <section className="card stack project-anchor" id="project-builds" tabIndex={-1}>
                <div className="card-heading">
                    <h3>Сборки</h3>
                    <Button onClick={builds.reload}>Обновить сборки</Button>
                </div>
                <LoadStatus request={builds} label="Загружаем сборки…" />
                {canMix && (
                    <div className="actions">
                        <Button variant="primary" disabled={action.busy || !canBuild} onClick={() => request({})}>
                            Собрать весь проект
                        </Button>
                        {!project.sourceId && <p className="muted">Сначала загрузите исходное видео.</p>}
                        {missing.length > 0 && (
                            <Button onClick={() => navigate({ project: project.id, line: missing[0].id })}>
                                К обязательным репликам ({missing.length})
                            </Button>
                        )}
                    </div>
                )}
                {canMix && fragments.length > 0 && (
                    <details>
                        <summary>Собрать фрагмент видео</summary>
                        <p className="muted">
                            Использует сохранённые дорожки и настройки сведения в пределах выбранной сцены.
                        </p>
                        <Form onSubmit={fields => request({ sceneId: fields.get("sceneId") })}>
                            <Select label="Фрагмент по сцене" name="sceneId">
                                {fragments.map(scene => (
                                    <option key={scene.id} value={scene.id}>
                                        {scene.name} · {timecode(scene.startMs)}–{timecode(scene.endMs)}
                                    </option>
                                ))}
                            </Select>
                            <Submit disabled={action.busy}>Собрать фрагмент</Submit>
                        </Form>
                    </details>
                )}
                {builds.data?.map(build => (
                    <BuildCard
                        key={build.id}
                        build={build}
                        project={project}
                        active={activeBuild === build.id}
                        busy={action.busy}
                        cancel={() => mutate(`/builds/${build.id}/cancel`, "PUT", undefined, builds.reload)}
                        retry={() => request({ retryId: build.id })}
                        decide={body => mutate(`/builds/${build.id}/decision`, "PUT", body, builds.reload)}
                        release={release}
                        canPublish={releases.data && !releases.pending && !release}
                        publish={fields => publishBuild(build, fields)}
                        contest={() =>
                            navigate({ contest: project.contestId, entryProject: project.id, build: build.id })
                        }
                    />
                ))}
                {builds.data?.length === 0 && <p className="muted">Сборок пока нет.</p>}
            </section>
            {release && (
                <section className="card stack project-anchor" id="project-releases" tabIndex={-1}>
                    <h3>Выпуск проекта</h3>
                    <div className="list-row">
                        <div>
                            <strong>{release.title}</strong>
                            <p className="muted">
                                {release.visible ? "В каталоге" : "Скрыт"}
                                {release.reissuedAt && ` · Переиздан ${dateTime(release.reissuedAt)}`}
                            </p>
                        </div>
                        {release.visible && (
                            <Button onClick={() => navigate({ release: release.id })}>Открыть</Button>
                        )}
                    </div>
                </section>
            )}
        </div>
    );
}

function MixForm({ mix, source, lines, characters, busy, save, remove }) {
    const preview = useMixPlayback();
    const [videoTake, setVideoTake] = useState(null);
    const linesByTake = new Map(lines.filter(line => line.selectedTakeId).map(line => [line.selectedTakeId, line]));
    const names = new Map(characters.map(character => [character.id, character.name]));
    const durationMs = source?.durationMs;

    function trackSettings(fields, track) {
        const end = fields.get(`to-${track.id}`);
        return {
            trackId: track.id,
            offsetMs: Number(fields.get(`offset-${track.id}`)),
            gain: Number(fields.get(`gain-${track.id}`)),
            trimStartMs: Number(fields.get(`from-${track.id}`)),
            trimEndMs: end ? Number(end) : null,
        };
    }

    function listen(event, solo) {
        const target = solo?.id ?? "mix";
        if (preview.playing === target) {
            preview.stop();
            return;
        }
        const form = event.currentTarget.form;
        if (!form.reportValidity()) return;
        setVideoTake(null);

        const fields = new FormData(form);
        const clips = (solo ? [solo] : mix.tracks).map(track => {
            const settings = trackSettings(fields, track);
            const offsetMs = solo ? 0 : settings.offsetMs;
            const availableMs = solo || durationMs == null ? Infinity : durationMs - offsetMs;
            const trimEndMs = Math.min(
                settings.trimEndMs ?? track.audio.durationMs,
                settings.trimStartMs + availableMs,
            );
            return { ...settings, url: track.audio.url, offsetMs, trimEndMs };
        }).filter(clip => clip.trimStartMs < clip.trimEndMs);
        void preview.play(clips, target);
    }

    if (!mix.tracks.length) return <p className="muted">Выбранные дубли и добавленные дорожки появятся здесь.</p>;
    return (
        <Form onSubmit={fields => save({ tracks: mix.tracks.map(track => trackSettings(fields, track)) })}>
            <div>
                <Button onClick={event => listen(event)} disabled={busy}>
                    {preview.playing === "mix" ? "Остановить сведение" : "Прослушать сведение"}
                </Button>
            </div>
            <p className="muted">При прослушивании громкость меняется сразу. Настройки можно проверить до сохранения.</p>
            <Feedback error={preview.error} />
            {mix.tracks.map(track => {
                const line = linesByTake.get(track.id);
                const watching = videoTake === track.id;
                return (
                    <article className="candidate" key={track.id}>
                        <div className="card-heading">
                            {line ? (
                                <div>
                                    <strong>{names.get(line.characterId) ?? "Дубль"}</strong>
                                    <p className="muted">{line.text}</p>
                                </div>
                            ) : <strong>{track.name}</strong>}
                            <div className="actions">
                                <Button onClick={event => listen(event, track)} disabled={busy}>
                                    {preview.playing === track.id ? "Остановить дорожку" : "Прослушать дорожку"}
                                </Button>
                                {line && source && (
                                    <Button aria-expanded={watching} onClick={() => {
                                        preview.stop();
                                        setVideoTake(watching ? null : track.id);
                                    }}>
                                        {watching ? "Скрыть видео" : "Посмотреть дубль с видео"}
                                    </Button>
                                )}
                            </div>
                        </div>
                        {watching && line && source && (
                            <TakeVideoPreview key={source.id} source={source} take={track.audio} line={line} />
                        )}
                        <div className="field-grid">
                            <Field
                                label="Позиция (мс)"
                                type="number"
                                min="0"
                                required
                                name={`offset-${track.id}`}
                                defaultValue={track.settings.offsetMs}
                                onChange={preview.stop}
                            />
                            <Field
                                label="Громкость"
                                type="number"
                                min="0"
                                max="4"
                                step="0.01"
                                required
                                name={`gain-${track.id}`}
                                defaultValue={track.settings.gain}
                                onChange={event => preview.setGain(track.id, event.target.valueAsNumber)}
                            />
                            <Field
                                label="Обрезать с (мс)"
                                type="number"
                                min="0"
                                max={track.audio.durationMs}
                                required
                                name={`from-${track.id}`}
                                defaultValue={track.settings.trimStartMs}
                                onChange={preview.stop}
                            />
                            <Field
                                label="Обрезать до (мс)"
                                type="number"
                                min="1"
                                max={track.audio.durationMs}
                                name={`to-${track.id}`}
                                placeholder={String(track.audio.durationMs)}
                                defaultValue={track.settings.trimEndMs ?? undefined}
                                onChange={preview.stop}
                            />
                        </div>
                        {track.extra && (
                            <Button variant="danger" disabled={busy} onClick={() => remove(track.id)}>
                                Удалить дорожку
                            </Button>
                        )}
                    </article>
                );
            })}
            <Submit disabled={busy}>Сохранить сведение</Submit>
        </Form>
    );
}

function BuildCard({ build, project, active, busy, cancel, retry, decide, release, canPublish, publish, contest }) {
    const [showVideo, setShowVideo] = useState(false);
    const current = buildIsCurrent(build, project.revision);
    const canReview = !project.published && project.owner && build.status === "READY" && !build.preview;
    const canApprove = canReview && current && build.requestedByEngineer && build.decision !== "RETURNED";
    const canManage = project.engineer && !project.published;
    const approved = canApprove && build.decision === "APPROVED";

    return (
        <article
            id={`build-${build.id}`}
            tabIndex={-1}
            className={`candidate stack project-anchor${active ? " selected" : ""}`}
        >
            <div className="card-heading">
                <div>
                    <strong>{build.preview ? "Предпросмотр сцены" : "Полная сборка"}</strong>
                    <p className="muted">
                        {dateTime(build.createdAt)} · ревизия {build.revision}
                        {!current && " · материалы обновлены"}
                    </p>
                </div>
                <div className="actions">
                    {build.status === "ACCEPTED" ? (
                        <span className="status">Принята к отправке</span>
                    ) : (
                        <Status value={build.status} />
                    )}
                    {build.decision && <Status value={build.decision} />}
                    {canApprove && !approved && (
                        <Button variant="primary" disabled={busy} onClick={() => decide({ approve: true })}>
                            Утвердить сборку
                        </Button>
                    )}
                </div>
            </div>
            {buildPending(build) && (
                <div className="progress-row">
                    <progress max="100" value={build.progress} aria-label="Прогресс сборки" />
                    <span>{build.progress}%</span>
                </div>
            )}
            {build.error && <Feedback error={build.error} />}
            {build.note && <p>{build.note}</p>}
            {build.id === release?.buildId && <p className="muted">Текущая сборка выпуска</p>}
            {canReview && current && !build.requestedByEngineer && (
                <p className="muted">Попросите звукорежиссёра запустить сборку для утверждения и публикации.</p>
            )}
            {build.result && (
                <details onToggle={event => setShowVideo(event.currentTarget.open)}>
                    <summary>Посмотреть видео</summary>
                    {showVideo && <Video media={build.result} />}
                </details>
            )}
            <div className="actions">
                {canManage && buildPending(build) && (
                    <Button variant="danger" disabled={busy} onClick={cancel}>
                        Отменить сборку
                    </Button>
                )}
                {canManage && !buildPending(build) && (
                    <Button disabled={busy} onClick={retry}>
                        Повторить из снимка
                    </Button>
                )}
                {approved && project.contestId && (
                    <Button disabled={busy} onClick={contest}>
                        Подать работу на конкурс
                    </Button>
                )}
            </div>
            {canReview && build.decision !== "RETURNED" && (
                <details>
                    <summary>Вернуть сборку с замечанием</summary>
                    <Form onSubmit={fields => decide({ approve: false, note: fields.get("note") })}>
                        <Text label="Замечание к сборке" name="note" maxLength="2000" required />
                        <Submit disabled={busy}>Вернуть сборку</Submit>
                    </Form>
                </details>
            )}
            {approved && !project.contestId && canPublish && (
                <details id={`publish-${build.id}`} className="project-anchor">
                    <summary>Опубликовать выпуск</summary>
                    <Form onSubmit={fields => publish(Object.fromEntries(fields))}>
                        <Field
                            label="Название выпуска"
                            name="title"
                            defaultValue={project.title}
                            required
                            maxLength="200"
                        />
                        <Text
                            label="Описание выпуска"
                            name="description"
                            defaultValue={project.description}
                            maxLength="5000"
                        />
                        <Submit disabled={busy}>Опубликовать</Submit>
                    </Form>
                </details>
            )}
        </article>
    );
}
