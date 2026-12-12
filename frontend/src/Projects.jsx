import React, { Activity, useEffect, useLayoutEffect, useRef, useState } from "react";
import { api, watchBuilds } from "./api";
import { AudioInput } from "./AudioInput";
import { ScriptImport } from "./ScriptImport";
import { emptyScriptFilters, filterScript, ScriptFilters } from "./ScriptFilters";
import { overdueRecording, recordingStates } from "./recording";
import { buildPending, nextProjectAction } from "./projectWorkflow";
import { EditProject, ProjectTeam } from "./Team";
import { ProjectProduction } from "./Production";
import { TakeVideoPreview } from "./TakeVideoPreview";
import {
    Audio,
    asDate,
    Button,
    dateTime,
    Feedback,
    Field,
    Form,
    LoadStatus,
    localTime,
    RouteLink,
    Select,
    Status,
    Submit,
    Text,
    timecode,
    useAction,
    useApi,
    Video,
    videoFormats,
} from "./ui";

export function Projects({ active, navigate, profile }) {
    const projects = useApi(active.project ? null : "/workspace/projects");
    const [creating, setCreating] = useState(active.create === "1");
    const action = useAction();
    const activeProjects = projects.data?.filter(project => !project.archived);
    const archive = projects.data?.filter(project => project.archived);

    if (active.project) {
        return (
            <Project key={active.project} id={active.project} active={active} navigate={navigate} profile={profile} />
        );
    }

    return (
        <>
            <div className="workspace-heading">
                <h2>Мои проекты</h2>
                <div className="actions">
                    <Button onClick={projects.reload}>Обновить</Button>
                    <Button variant="primary" onClick={() => setCreating(value => !value)}>
                        + Создать проект
                    </Button>
                </div>
            </div>
            <LoadStatus request={projects} label="Загружаем проекты…" />
            <Feedback error={action.error} />
            {creating && (
                <section className="card">
                    <h3>Новый проект</h3>
                    <Form
                        onSubmit={fields =>
                            action.run(
                                () => api("/projects", { method: "POST", body: Object.fromEntries(fields) }),
                                project => {
                                    setCreating(false);
                                    navigate({ project: project.id });
                                },
                            )
                        }
                    >
                        <Field label="Название проекта" name="title" maxLength="200" required autoFocus />
                        <Text label="Описание проекта" name="description" />
                        <div className="actions">
                            <Submit disabled={action.busy}>{action.busy ? "Создаём проект…" : "Создать"}</Submit>
                            <Button onClick={() => setCreating(false)}>Отмена</Button>
                        </div>
                    </Form>
                </section>
            )}
            {activeProjects?.length > 0 && (
                <div className="tile-grid">
                    {activeProjects.map(project => (
                        <RouteLink
                            key={project.id}
                            className="project-row"
                            to={{ project: project.id }}
                            navigate={navigate}
                        >
                            <span>
                                <strong>{project.title}</strong>
                                <small>
                                    {project.owner ? "Режиссёр" : project.engineer ? "Звукорежиссёр" : "Актёр"}
                                </small>
                                {project.description && <small>{project.description}</small>}
                            </span>
                            <span aria-hidden="true">›</span>
                        </RouteLink>
                    ))}
                </div>
            )}
            {archive?.length > 0 && (
                <details className="card stack">
                    <summary>Архив проектов ({archive.length})</summary>
                    {archive.map(project => (
                        <div className="list-row" key={project.id}>
                            <div>
                                <strong>{project.title}</strong>
                                {project.published && <p className="muted">После восстановления выпуск снова появится в каталоге.</p>}
                            </div>
                            <Button
                                disabled={action.busy}
                                onClick={() => action.run(
                                    () => api(`/projects/${project.id}/restore`, { method: "PUT" }),
                                    () => navigate({ project: project.id }),
                                )}
                            >
                                Восстановить проект
                            </Button>
                        </div>
                    ))}
                </details>
            )}
            {activeProjects?.length === 0 && !creating && (
                <p className="card muted">Создайте проект, чтобы загрузить исходное видео и собрать команду.</p>
            )}
        </>
    );
}

function Project({ id, active, navigate, profile }) {
    const workspace = useApi(`/workspace/projects/${id}`);
    const projectInfo = workspace.data?.project;
    const crew = projectInfo?.owner || projectInfo?.engineer;
    const builds = useApi(crew ? `/projects/${id}/builds` : null);
    const releases = useApi(projectInfo?.owner && !projectInfo.contestId ? `/projects/${id}/releases` : null);
    const [focusTarget, setFocusTarget] = useState(null);
    const shouldWatch = Boolean(crew && (active.section === "builds" || builds.data?.some(buildPending)));

    useEffect(() => {
        if (!shouldWatch) return;
        const controller = new AbortController();
        void watchBuilds(id, builds.reload, controller.signal);
        return () => controller.abort();
    }, [id, shouldWatch]);

    useLayoutEffect(() => {
        if (!focusTarget) return;
        const target = document.getElementById(focusTarget);
        if (!target?.getClientRects().length) return;
        if (target.tagName === "DETAILS") target.open = true;
        const control = target.querySelector(":scope > summary, h3[tabindex]") ?? target;
        control.focus({ preventScroll: true });
        target.scrollIntoView({ block: "start" });
        setFocusTarget(null);
    }, [focusTarget, active.section, builds.data, releases.data]);

    if (!workspace.data)
        return (
            <div className="stack">
                <div>
                    <Button onClick={() => navigate({ tab: "projects" })}>К проектам</Button>
                </div>
                <LoadStatus request={workspace} label="Загружаем проект…" />
            </div>
        );
    const data = workspace.data;
    const { project, progress } = data;
    const { total, ready } = progress;
    const sections = [
        ["script", crew ? "Сценарий и запись" : "Мои реплики"],
        ...(crew ? [["team", "Команда и пробы"], ["builds", project.engineer ? "Сведение и сборки" : "Сборки"]] : []),
        ...(project.owner ? [["settings", "Настройки"]] : []),
    ];
    const section = sections.some(([id]) => id === active.section) ? active.section : "script";
    const next = nextProjectAction(data, builds, releases);

    function navigateInProject(params) {
        if (params.project !== id) {
            navigate(params);
            return;
        }

        const destination = params.section ?? "script";
        const target = { ...params };
        if (destination !== "script" && active.line) target.line = active.line;
        if (destination !== "builds" && active.build) target.build = active.build;
        navigate(target);
    }

    return (
        <div className="stack project-workspace">
            <div className="card project-title">
                <div className="card-heading">
                    <div>
                        <h1>{project.title}</h1>
                        {project.description && <p className="card-description">{project.description}</p>}
                    </div>
                    <Button onClick={() => navigate({ tab: "projects" })}>К проектам</Button>
                </div>
                <div className="progress-row">
                    {total > 0 && (
                        <>
                            <span>
                                Готово обязательных реплик {ready} из {total}
                            </span>
                            <progress max={total} value={ready} aria-label="Прогресс записи" />
                        </>
                    )}
                </div>
                {!crew && (
                    <p className="muted">
                        {project.published ? "Проект опубликован" : !project.sourceId ? "Подготовка исходника"
                            : total > ready ? "Идёт запись" : "Материалы переданы в производство"}
                    </p>
                )}
                <div className="project-next actions">
                    <p>{next.text}</p>
                    {next.route && (
                        <Button
                            variant="primary"
                            onClick={() => {
                                navigateInProject(next.route);
                                setFocusTarget(
                                    next.anchor ?? (next.route.line ? `line-detail-${next.route.line}` : null),
                                );
                            }}
                        >
                            {next.label}
                        </Button>
                    )}
                </div>
                {project.contestId && (
                    <Button onClick={() => navigate({ contest: project.contestId })}>Перейти к конкурсу</Button>
                )}
            </div>
            <Feedback error={workspace.error} />
            <nav className="section-nav" aria-label="Проект">
                {sections.map(([value, label]) => (
                    <Button
                        key={value}
                        aria-pressed={section === value}
                        onClick={() => navigate({ ...active, section: value })}
                    >
                        {label}
                    </Button>
                ))}
                <Button
                    onClick={() => {
                        workspace.reload();
                        builds.reload();
                        releases.reload();
                    }}
                >
                    Обновить проект
                </Button>
            </nav>
            <ProjectSection visible={section === "script"}>
                <ProjectScript
                    data={data}
                    lineId={active.line}
                    subject={profile?.subject}
                    navigate={navigateInProject}
                    onUpdate={workspace.reload}
                />
            </ProjectSection>
            {crew && (
                <>
                    <ProjectSection visible={section === "team"}>
                        <ProjectTeam data={data} profile={profile} onUpdate={workspace.reload} navigate={navigate} />
                    </ProjectSection>
                    <ProjectSection visible={section === "builds"}>
                        <ProjectProduction
                            data={data}
                            activeBuild={active.build}
                            navigate={navigateInProject}
                            builds={builds}
                            releases={releases}
                            onUpdate={workspace.reload}
                        />
                    </ProjectSection>
                </>
            )}
            {project.owner && (
                <ProjectSection visible={section === "settings"}>
                    <EditProject
                        project={project}
                        onUpdate={workspace.reload}
                        onArchive={() => navigate({ tab: "projects" })}
                    />
                </ProjectSection>
            )}
        </div>
    );
}

function ProjectSection({ visible, children }) {
    const panel = useRef(null);

    useLayoutEffect(() => {
        if (!visible) return;
        const section = panel.current;
        return () => section.querySelectorAll("video, audio").forEach(media => media.pause());
    }, [visible]);

    return (
        <Activity mode={visible ? "visible" : "hidden"}>
            <div ref={panel}>{children}</div>
        </Activity>
    );
}

function ProjectScript({ data, lineId, subject, navigate, onUpdate }) {
    const { project, source, scenes, characters, lines, sources } = data;
    const editable = project.owner && !project.published;
    const crew = project.owner || project.engineer;
    const path = `/workspace/projects/${project.id}`;
    const action = useAction();
    const sourceAction = useAction();
    const [sourceMessage, setSourceMessage] = useState("");
    const [filters, setFilters] = useState(emptyScriptFilters);
    const result = filterScript(lines, filters, lineId);
    const charactersById = new Map(characters.map(character => [character.id, character]));

    function save(pathSuffix, method, body, done, request = action) {
        request.run(
            () => api(path + pathSuffix, { method, body }),
            result => {
                onUpdate();
                done?.(result);
            },
        );
    }

    function uploadSource(body, form) {
        setSourceMessage("");
        save(
            "/sources",
            "POST",
            body,
            () => {
                form.reset();
                setSourceMessage(source ? "Видео заменено. Сверьте с ним дубли и заново выберите их для сведения."
                    : "Исходное видео загружено.");
            },
            sourceAction,
        );
    }

    return (
        <div className="stack">
            <Feedback error={action.error} />
            {sourceMessage && (
                <p className="feedback notice" role="status">
                    {sourceMessage}
                </p>
            )}
            {crew && <details className="card project-anchor" id="project-source" open={!source || undefined}>
                <summary>Исходное видео</summary>
                <Video media={source} />
                {source && <p className="muted">Длительность {timecode(source.durationMs)}</p>}
                {editable && !project.contestId && (
                    <>
                        {!source && (
                            <p className="muted">Загрузите MP4 или WebM, чтобы задать таймкоды сцен и реплик.</p>
                        )}
                        <Feedback error={sourceAction.error} />
                        <Form onSubmit={uploadSource}>
                            <Field
                                label={source ? "Новая версия видео" : "Файл исходного видео"}
                                name="file"
                                type="file"
                                accept={videoFormats}
                                disabled={sourceAction.busy}
                                required
                            />
                            <Submit disabled={sourceAction.busy}>
                                {sourceAction.busy ? "Загружаем видео…" : "Загрузить исходник"}
                            </Submit>
                        </Form>
                        {sources.length > 1 && (
                            <Form
                                onSubmit={body => {
                                    setSourceMessage("");
                                    const version = body.get("source");
                                    if (version === project.sourceId) return;
                                    save(`/sources/${version}`, "PUT", undefined, () => {
                                        setSourceMessage("Видео заменено. Заново выберите дубли для сведения.");
                                    }, sourceAction);
                                }}
                            >
                                <Select
                                    key={project.sourceId}
                                    name="source"
                                    label="Текущая версия"
                                    defaultValue={project.sourceId}
                                >
                                    {sources.map(item => (
                                        <option key={item.id} value={item.id}>
                                            Версия {item.version} · {timecode(item.durationMs)}
                                        </option>
                                    ))}
                                </Select>
                                <Submit disabled={sourceAction.busy}>Выбрать версию</Submit>
                            </Form>
                        )}
                    </>
                )}
            </details>}
            {editable && (
                <ScriptImport
                    project={project}
                    subject={subject}
                    source={source}
                    characters={characters}
                    onUpdate={onUpdate}
                    recommended={Boolean(source) && scenes.length === 0}
                />
            )}
            {editable && (
                <div className="tile-grid">
                    <details className="card">
                        <summary>Добавить сцену</summary>
                        {source ? (
                            <SceneForm
                                busy={action.busy}
                                save={(body, form) => save("/scenes", "POST", body, () => form.reset())}
                            />
                        ) : (
                            <p className="muted">Сначала загрузите исходное видео.</p>
                        )}
                    </details>
                    <details className="card">
                        <summary>Добавить персонажа</summary>
                        <CharacterForm
                            busy={action.busy}
                            save={(body, form) => save("/characters", "POST", body, () => form.reset())}
                        />
                    </details>
                    <details className="card project-anchor" id="project-new-line">
                        <summary>Добавить реплику</summary>
                        {scenes.length > 0 && characters.length > 0 ? (
                            <LineForm
                                scenes={scenes}
                                characters={characters}
                                busy={action.busy}
                                save={body =>
                                    save("/lines", "POST", body, id => navigate({ project: project.id, line: id }))
                                }
                            />
                        ) : (
                            <p className="muted">Сначала добавьте сцену и персонажа.</p>
                        )}
                    </details>
                </div>
            )}
            {crew && characters.length > 0 && (
                <details className="card">
                    <summary>Персонажи</summary>
                    <div className="inner-grid">
                        {characters.map(character => (
                            <article className="candidate" key={character.id}>
                                <strong>{character.name}</strong>
                                {character.description && <p>{character.description}</p>}
                                {character.actor && <p className="muted">{character.actor}</p>}
                                {editable && (
                                    <details>
                                        <summary>Изменить персонажа</summary>
                                        <CharacterForm
                                            character={character}
                                            busy={action.busy}
                                            save={body => save(`/characters/${character.id}`, "PUT", body)}
                                        />
                                    </details>
                                )}
                            </article>
                        ))}
                    </div>
                </details>
            )}
            {lines.length > 0 && (
                <ScriptFilters
                    filters={filters}
                    result={result}
                    scenes={scenes}
                    characters={characters}
                    onChange={setFilters}
                />
            )}
            <div className="stack">
                {scenes
                    .filter(scene => !result.filtered || result.byScene.has(scene.id))
                    .map(scene => (
                        <section className="card stack" key={scene.id}>
                            <div className="card-heading">
                                <div>
                                    <h3>{scene.name}</h3>
                                    <p className="muted">
                                        {timecode(scene.startMs)}–{timecode(scene.endMs)}
                                    </p>
                                </div>
                                <span
                                    className={`status ${scene.ready === scene.total && scene.total ? "accepted" : ""}`}
                                >
                                    {scene.total === 0
                                        ? "Без обязательных реплик"
                                        : `${scene.ready} из ${scene.total} готовы`}
                                </span>
                            </div>
                            {editable && (
                                <details>
                                    <summary>Изменить сцену</summary>
                                    <SceneForm
                                        scene={scene}
                                        busy={action.busy}
                                        save={body => save(`/scenes/${scene.id}`, "PUT", body)}
                                    />
                                    {!lines.some(line => line.sceneId === scene.id) && (
                                        <Button variant="danger" disabled={action.busy}
                                            onClick={() => {
                                                if (window.confirm("Удалить пустую сцену?")) save(`/scenes/${scene.id}`, "DELETE");
                                            }}>
                                            Удалить пустую сцену
                                        </Button>
                                    )}
                                </details>
                            )}
                            <div className="stack">
                                {result.byScene.get(scene.id)?.map(item => (
                                    <React.Fragment key={item.id}>
                                        <button
                                            type="button"
                                            id={`line-${item.id}`}
                                            className="project-row"
                                            aria-expanded={item.id === lineId}
                                            onClick={() => navigate({ project: project.id, line: item.id })}
                                        >
                                            <span>
                                                <strong>{item.text}</strong>
                                                <small>
                                                    {charactersById.get(item.characterId)?.name}
                                                    {" · "}
                                                    {timecode(item.startMs)}
                                                    {item.dueAt && !overdueRecording(item) && ` · до ${dateTime(item.dueAt)}`}
                                                    {item.assigned && " · Ваше задание"}
                                                </small>
                                                {!project.published && overdueRecording(item) && (
                                                    <small className="task-overdue">Просрочено · до {dateTime(item.dueAt)}</small>
                                                )}
                                                {(project.owner || item.assigned || item.selectedTakeId) && (
                                                    <small>{recordingStates[item.recording]}</small>
                                                )}
                                            </span>
                                            <span aria-hidden="true">›</span>
                                        </button>
                                        {item.id === lineId && (
                                            <LineDetail
                                                line={item}
                                                data={data}
                                                subject={subject}
                                                close={() => {
                                                    document.getElementById(`line-${item.id}`)?.focus();
                                                    navigate({ project: project.id, section: "script" });
                                                }}
                                                onUpdate={onUpdate}
                                            />
                                        )}
                                    </React.Fragment>
                                ))}
                            </div>
                        </section>
                    ))}
                {scenes.length === 0 && (
                    <p className="muted">{crew ? "В сценарии пока нет сцен." : "Реплики пока не назначены."}</p>
                )}
            </div>
        </div>
    );
}

function SceneForm({ scene, save, busy }) {
    return (
        <Form
            onSubmit={(fields, form) =>
                save(
                    {
                        name: fields.get("name"),
                        startMs: Number(fields.get("startMs")),
                        endMs: Number(fields.get("endMs")),
                    },
                    form,
                )
            }
        >
            <Field label="Название сцены" name="name" defaultValue={scene?.name} required maxLength="160" />
            <div className="field-grid">
                <Field
                    label="Начало (мс)"
                    name="startMs"
                    defaultValue={scene?.startMs ?? 0}
                    type="number"
                    min="0"
                    required
                />
                <Field label="Конец (мс)" name="endMs" defaultValue={scene?.endMs} type="number" min="1" required />
            </div>
            <Submit disabled={busy}>{scene ? "Сохранить сцену" : "Создать сцену"}</Submit>
        </Form>
    );
}

function CharacterForm({ character, save, busy }) {
    return (
        <Form onSubmit={(fields, form) => save(Object.fromEntries(fields), form)}>
            <Field label="Имя персонажа" name="name" defaultValue={character?.name} required maxLength="100" />
            <Text
                label="Описание персонажа"
                name="description"
                defaultValue={character?.description}
                maxLength="2000"
            />
            <Submit disabled={busy}>{character ? "Сохранить персонажа" : "Создать персонажа"}</Submit>
        </Form>
    );
}

function LineForm({ line, scenes, characters, save, busy }) {
    return (
        <Form
            onSubmit={fields =>
                save({
                    sceneId: fields.get("sceneId"),
                    characterId: fields.get("characterId"),
                    text: fields.get("text"),
                    startMs: Number(fields.get("startMs")),
                    endMs: Number(fields.get("endMs")),
                    required: fields.has("required"),
                    dueAt: asDate(fields.get("dueAt")),
                })
            }
        >
            <div className="field-grid">
                <Select label="Сцена" name="sceneId" defaultValue={line?.sceneId}>
                    {scenes.map(scene => (
                        <option key={scene.id} value={scene.id}>
                            {scene.name}
                        </option>
                    ))}
                </Select>
                <Select label="Персонаж" name="characterId" defaultValue={line?.characterId}>
                    {characters.map(character => (
                        <option key={character.id} value={character.id}>
                            {character.name}
                        </option>
                    ))}
                </Select>
            </div>
            <Text label="Текст реплики" name="text" defaultValue={line?.text} maxLength="4000" required />
            <div className="field-grid">
                <Field
                    label="Начало реплики (мс)"
                    name="startMs"
                    type="number"
                    min="0"
                    defaultValue={line?.startMs}
                    required
                />
                <Field
                    label="Конец реплики (мс)"
                    name="endMs"
                    type="number"
                    min="1"
                    defaultValue={line?.endMs}
                    required
                />
                <Field label="Записать до" name="dueAt" type="datetime-local" defaultValue={localTime(line?.dueAt)} />
            </div>
            <label className="check">
                <input name="required" type="checkbox" defaultChecked={line?.required ?? true} />
                Обязательная реплика
            </label>
            <Submit disabled={busy}>{line ? "Сохранить новую версию" : "Создать реплику"}</Submit>
        </Form>
    );
}

function LineDetail({ line, data, subject, close, onUpdate }) {
    const { project, scenes, characters, source } = data;
    const path = `/workspace/projects/${project.id}/lines/${line.id}`;
    const takes = useApi(`${path}/takes`);
    const versions = useApi(`${path}/versions`);
    const action = useAction();
    const [uploadVersion, setUploadVersion] = useState(0);
    const [shown, setShown] = useState(null);
    const [recordingBusy, setRecordingBusy] = useState(false);
    const [videoTake, setVideoTake] = useState(null);
    const heading = useRef(null);
    const focused = useRef(false);
    const player = useRef(null);
    const takePlayers = useRef(new Map());
    const selectedVersion = shown === line.version
        ? line
        : versions.data?.find(item => item.version === shown) ?? line;
    const current = selectedVersion.version === line.version;
    const editable = !project.published;
    const canRecord = editable && current && line.assigned;
    const records = takes.data?.filter(take => take.version === selectedVersion.version) ?? [];

    useLayoutEffect(() => {
        if (focused.current) return;
        focused.current = true;
        heading.current.focus();
        heading.current.scrollIntoView({ block: "start" });
    }, []);

    function save(suffix, method, body, done) {
        action.run(
            () => api(path + suffix, { method, body }),
            () => {
                takes.reload();
                versions.reload();
                onUpdate();
                done?.();
            },
        );
    }
    return (
        <section className="card stack line-detail project-anchor" id={`line-detail-${line.id}`}>
            <div className="card-heading">
                <div>
                    <p className="caption">
                        {current ? "Текущая версия" : "Прошлая версия"} · {selectedVersion.version}
                    </p>
                    <h3 ref={heading} tabIndex={-1}>
                        {selectedVersion.text}
                    </h3>
                </div>
                <Button onClick={close}>Закрыть</Button>
            </div>
            <p className="muted">
                {characters.find(character => character.id === selectedVersion.characterId)?.name ?? "Персонаж"}
                {" · "}
                {scenes.find(scene => scene.id === selectedVersion.sceneId)?.name ?? "Сцена"}
                {" · "}
                {timecode(selectedVersion.startMs)}–{timecode(selectedVersion.endMs)}
                {" · "}
                {selectedVersion.required ? "Обязательная" : "Необязательная"}
                {selectedVersion.dueAt && ` · записать до ${dateTime(selectedVersion.dueAt)}`}
            </p>
            {editable && overdueRecording(selectedVersion) && <span className="status returned">Просрочено</span>}
            <Feedback error={action.error || takes.error || versions.error} />
            {versions.data?.length > 1 && (
                <Select
                    label="История версий"
                    value={selectedVersion.version}
                    disabled={recordingBusy}
                    onChange={event => setShown(Number(event.target.value))}
                >
                    {versions.data.map(version => (
                        <option key={version.version} value={version.version}>
                            {version.version === line.version ? "Текущая, " : ""}
                            версия {version.version} · {timecode(version.startMs)}–{timecode(version.endMs)}
                        </option>
                    ))}
                </Select>
            )}
            {!canRecord && (
                <Video
                    key={selectedVersion.version}
                    media={source}
                    segment={selectedVersion}
                    playerRef={player}
                    onPlay={() => setVideoTake(null)}
                />
            )}
            {editable && project.owner && current && (
                <details>
                    <summary>Изменить реплику</summary>
                    <LineForm
                        key={line.version}
                        line={line}
                        scenes={scenes}
                        characters={characters}
                        busy={action.busy}
                        save={body => save("", "PUT", body, () => setShown(null))}
                    />
                    {takes.data?.length === 0 && (
                        <Button variant="danger" disabled={action.busy} onClick={() => {
                            if (window.confirm("Удалить реплику?")) save("", "DELETE", undefined, close);
                        }}>
                            Удалить реплику
                        </Button>
                    )}
                </details>
            )}
            {canRecord && (
                <Form
                    key={uploadVersion}
                    onSubmit={body => {
                        if (recordingBusy) return;
                        if (!body.get("previous")) body.delete("previous");
                        save("/takes", "POST", body, () => setUploadVersion(count => count + 1));
                    }}
                >
                    <AudioInput
                        videoRef={player}
                        media={source}
                        segment={selectedVersion}
                        disabled={action.busy}
                        onBusyChange={busy => {
                            setRecordingBusy(busy);
                            if (busy) {
                                takePlayers.current.forEach(audio => audio.pause());
                                setVideoTake(null);
                            }
                        }}
                    />
                    {records.some(take => take.status === "RETURNED" && take.subject === subject) && (
                        <Select label="Перезаписываемый дубль" name="previous" disabled={recordingBusy}>
                            <option value="">Новая запись</option>
                            {records
                                .filter(take => take.status === "RETURNED" && take.subject === subject)
                                .map(take => (
                                    <option key={take.id} value={take.id}>
                                        {take.name} · {dateTime(take.createdAt)}
                                    </option>
                                ))}
                        </Select>
                    )}
                    <Submit disabled={action.busy || recordingBusy}>Сохранить дубль</Submit>
                </Form>
            )}
            <div className="stack">
                {records.map(take => (
                    <article className="candidate" key={take.id}>
                        <div className="card-heading">
                            <div>
                                <strong>{take.name}</strong>
                                <p className="muted">{dateTime(take.createdAt)}</p>
                            </div>
                            <Status value={take.status} />
                        </div>
                        <Audio
                            media={take.audio}
                            onPlay={() => setVideoTake(null)}
                            playerRef={node => {
                                if (node) takePlayers.current.set(take.id, node);
                                else takePlayers.current.delete(take.id);
                            }}
                        />
                        {source && (
                            <Button
                                disabled={recordingBusy}
                                aria-expanded={videoTake === take.id}
                                onClick={() => {
                                    takePlayers.current.forEach(audio => audio.pause());
                                    player.current?.pause();
                                    setVideoTake(videoTake === take.id ? null : take.id);
                                }}
                            >
                                {videoTake === take.id ? "Скрыть видео" : "Посмотреть дубль с видео"}
                            </Button>
                        )}
                        {source && videoTake === take.id && (
                            <TakeVideoPreview key={source.id} source={source} take={take.audio} line={selectedVersion} />
                        )}
                        {take.supersedes && <p className="muted">Повторная запись</p>}
                        {take.reviews.map((review, index) => (
                            <div key={index} className="review-note">
                                <p>
                                    <strong>{review.reviewer}</strong> · {dateTime(review.createdAt)}
                                </p>
                                {review.note && <p>{review.note}</p>}
                                {review.timeMs != null && (
                                    <Button
                                        onClick={() => {
                                            if (player.current) player.current.currentTime = review.timeMs / 1000;
                                        }}
                                    >
                                        {timecode(review.timeMs)}
                                    </Button>
                                )}
                            </div>
                        ))}
                        {canRecord && take.status === "DRAFT" && (
                            <Button disabled={action.busy} onClick={() => save(`/takes/${take.id}/submit`, "PUT")}>
                                Отправить на приёмку
                            </Button>
                        )}
                        {editable && current && project.owner && take.status === "SUBMITTED" && (
                            <div className="stack">
                                <div>
                                    <Button
                                        disabled={action.busy}
                                        onClick={() => save(`/takes/${take.id}/review`, "PUT", { accept: true })}
                                    >
                                        {line.selectedTakeId ? "Принять и заменить дубль" : "Принять в сведение"}
                                    </Button>
                                </div>
                                <details>
                                    <summary>Вернуть на доработку</summary>
                                    <Form
                                        onSubmit={fields =>
                                            save(`/takes/${take.id}/review`, "PUT", {
                                                accept: false,
                                                note: fields.get("note"),
                                                timeMs: Number(fields.get("timeMs")),
                                            })
                                        }
                                    >
                                        <Text label="Замечание" name="note" required maxLength="2000" />
                                        <Field
                                            label="Таймкод замечания (мс)"
                                            name="timeMs"
                                            type="number"
                                            min={line.startMs}
                                            max={line.endMs}
                                            defaultValue={line.startMs}
                                            required
                                        />
                                        <Submit disabled={action.busy}>Вернуть дубль</Submit>
                                    </Form>
                                </details>
                            </div>
                        )}
                        {take.id === selectedVersion.selectedTakeId ? (
                            <p className="muted">Выбран для сведения</p>
                        ) : (
                            current &&
                            editable &&
                            project.owner &&
                            take.status === "ACCEPTED" && (
                                <Button disabled={action.busy} onClick={() => save(`/takes/${take.id}/select`, "PUT")}>
                                    {line.selectedTakeId ? "Использовать этот дубль" : "Подтвердить для сведения"}
                                </Button>
                            )
                        )}
                    </article>
                ))}
                {records.length === 0 && <p className="muted">Дублей этой версии пока нет.</p>}
            </div>
        </section>
    );
}
