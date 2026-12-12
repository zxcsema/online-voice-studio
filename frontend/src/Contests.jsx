import React, { useState } from "react";
import { api } from "./api";
import { Premiere } from "./Premiere";
import {
    asDate,
    Button,
    dateTime,
    Feedback,
    Field,
    Form,
    LoadStatus,
    localTime,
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

export function ContestPage({ active, navigate, authenticated, signIn }) {
    const own = useApi(authenticated ? "/contests/mine" : null);
    const publicList = useApi(active.contest ? null : "/public/contests");
    const [creating, setCreating] = useState(false);
    const action = useAction();
    const isOwner = own.data?.some(contest => contest.id === active.contest) ?? false;

    function refresh() {
        own.reload();
        publicList.reload();
    }

    return (
        <>
            <div className="workspace-heading">
                <h2>Конкурсы</h2>
                <div className="actions">
                    <Button onClick={refresh}>Обновить</Button>
                    {authenticated && !active.contest && (
                        <Button variant="primary" onClick={() => setCreating(value => !value)}>
                            + Создать конкурс
                        </Button>
                    )}
                </div>
            </div>
            <Feedback error={action.error || own.error} />
            {!active.contest && creating && (
                <section className="card spaced">
                    <h3>Новый конкурс</h3>
                    <ContestForm
                        busy={action.busy}
                        save={body =>
                            action.run(
                                () => api("/contests", { method: "POST", body }),
                                id => {
                                    setCreating(false);
                                    refresh();
                                    navigate({ contest: id });
                                },
                            )
                        }
                    />
                </section>
            )}
            {active.contest ? (
                <Contest
                    key={active.contest}
                    id={active.contest}
                    active={active}
                    navigate={navigate}
                    authenticated={authenticated}
                    isOwner={isOwner}
                    signIn={signIn}
                    onUpdate={refresh}
                />
            ) : (
                <div className="stack">
                    <LoadStatus request={publicList} label="Загружаем конкурсы…" />
                    {own.data?.length > 0 && (
                        <section className="stack">
                            <h3>Мои конкурсы</h3>
                            <ContestList contests={own.data} navigate={navigate} />
                        </section>
                    )}
                    <ContestList
                        contests={publicList.data?.filter(contest => !own.data?.some(item => item.id === contest.id))}
                        navigate={navigate}
                    />
                    {publicList.data?.length === 0 && !own.data?.length && (
                        <p className="muted">Открытых конкурсов пока нет.</p>
                    )}
                </div>
            )}
        </>
    );
}

function ContestList({ contests, navigate }) {
    return (
        <div className="tile-grid">
            {contests?.map(contest => (
                <article key={contest.id} className="card stack">
                    <div className="card-heading">
                        <h3>{contest.title}</h3>
                        <Status value={contest.status === "OPEN" && !contest.accepting ? "CLOSED" : contest.status} />
                    </div>
                    <p className="muted">Заявки до {dateTime(contest.deadline)}</p>
                    <div>
                        <Button onClick={() => navigate({ contest: contest.id })}>Открыть конкурс</Button>
                    </div>
                </article>
            ))}
        </div>
    );
}

function ContestForm({ contest, busy, save }) {
    return (
        <Form
            onSubmit={fields => {
                const body = new FormData();
                const data = {
                    title: fields.get("title"),
                    rules: fields.get("rules"),
                    deadline: asDate(fields.get("deadline")),
                    premiereAt: asDate(fields.get("premiereAt")),
                };
                body.set("data", new Blob([JSON.stringify(data)], { type: "application/json" }));
                const file = fields.get("file");
                if (file.size) body.set("file", file);
                save(body);
            }}
        >
            <Field label="Название конкурса" name="title" defaultValue={contest?.title} required maxLength="200" />
            <Text
                label="Правила и условия допуска"
                name="rules"
                defaultValue={contest?.rules}
                required
                maxLength="5000"
            />
            <div className="field-grid">
                <Field
                    label="Приём заявок до"
                    name="deadline"
                    type="datetime-local"
                    defaultValue={localTime(contest?.deadline)}
                    required
                />
                <Field
                    label="Дата и время премьеры"
                    name="premiereAt"
                    type="datetime-local"
                    defaultValue={localTime(contest?.premiereAt)}
                    required
                />
            </div>
            <Field
                label={contest ? "Заменить общий исходник" : "Общий исходник"}
                name="file"
                type="file"
                accept={videoFormats}
                required={!contest}
            />
            <Submit disabled={busy}>{contest ? "Сохранить черновик" : "Создать конкурс"}</Submit>
        </Form>
    );
}

function Contest({ id, active, navigate, authenticated, isOwner, signIn, onUpdate }) {
    const detail = useApi(authenticated ? `/contests/${id}` : `/public/contests/${id}`);
    const entries = useApi(authenticated ? `/contests/${id}/entries` : null);
    const projects = useApi(authenticated && !isOwner && detail.data?.contest.accepting ? "/workspace/projects" : null);
    const action = useAction();
    const data = detail.data;
    const root = `/contests/${id}`;

    function refresh() {
        detail.reload();
        entries.reload();
        onUpdate();
    }

    function change(path, method, body, done) {
        action.run(
            () => api(root + path, { method, body }),
            result => {
                refresh();
                done?.(result);
            },
        );
    }

    if (!data)
        return (
            <div className="stack">
                <div>
                    <Button onClick={() => navigate({ tab: "contests" })}>К конкурсам</Button>
                </div>
                <LoadStatus request={detail} label="Загружаем конкурс…" />
            </div>
        );

    const { contest, program } = data;
    const contestProjects = projects.data?.filter(project => project.owner && !project.archived && project.contestId === id);
    return (
        <div className="stack">
            <Feedback error={detail.error || entries.error || action.error} />
            <section className="card stack">
                <div className="card-heading">
                    <div>
                        <p className="caption">Конкурс озвучки</p>
                        <h2>{contest.title}</h2>
                    </div>
                    <Button onClick={() => navigate({ tab: "contests" })}>К конкурсам</Button>
                </div>
                <p className="card-description">{contest.rules}</p>
                <div className="actions">
                    <Status value={contest.status === "OPEN" && !contest.accepting ? "CLOSED" : contest.status} />
                    <span className="muted">
                        Заявки до {dateTime(contest.deadline)} · Премьера {dateTime(contest.premiereAt)}
                    </span>
                </div>
                <details>
                    <summary>Общий исходник</summary>
                    <Video media={data.source} />
                </details>
                {isOwner && contest.status === "DRAFT" && (
                    <>
                        <details>
                            <summary>Изменить черновик</summary>
                            <ContestForm contest={contest} busy={action.busy} save={body => change("", "PUT", body)} />
                        </details>
                        <div>
                            <Button variant="primary" disabled={action.busy} onClick={() => change("/open", "PUT")}>
                                Открыть приём заявок
                            </Button>
                        </div>
                    </>
                )}
            </section>
            {contest.status !== "DRAFT" && (
                <Premiere
                    id={id}
                    accepting={contest.accepting}
                    authenticated={authenticated}
                    isOwner={isOwner}
                    signIn={signIn}
                    onUpdate={refresh}
                />
            )}
            {authenticated === false && contest.accepting && (
                <section className="card stack">
                    <h3>Участие в конкурсе</h3>
                    <div>
                        <Button variant="primary" onClick={signIn}>
                            Войти, чтобы подать работу
                        </Button>
                    </div>
                </section>
            )}
            {authenticated && contest.accepting && !isOwner && (
                <section className="card stack">
                    <h3>Участие</h3>
                    {contestProjects?.length === 0 && <details>
                        <summary>Создать конкурсный проект</summary>
                        <Form
                            onSubmit={fields =>
                                change("/projects", "POST", Object.fromEntries(fields), project =>
                                    navigate({ project }),
                                )
                            }
                        >
                            <Field label="Название конкурсного проекта" name="title" required maxLength="200" />
                            <Text label="Описание проекта" name="description" />
                            <Submit disabled={action.busy}>Создать на общем исходнике</Submit>
                        </Form>
                    </details>}
                    {contestProjects?.length === 1 && (
                        <div>
                            <Button onClick={() => navigate({ project: contestProjects[0].id })}>
                                Открыть конкурсный проект
                            </Button>
                        </div>
                    )}
                    {projects.data ? (
                        <EntryForm
                            key={active.entryProject ?? "new"}
                            projects={contestProjects}
                            active={active}
                            busy={action.busy}
                            submit={body => change("/entries", "POST", body, () => navigate({ contest: id }))}
                        />
                    ) : (
                        <LoadStatus request={projects} label="Загружаем конкурсные проекты…" />
                    )}
                </section>
            )}
            {authenticated && contest.status !== "DRAFT" && (
                <section className="card stack">
                    <h3>{isOwner ? "Заявки на конкурс" : "Мои конкурсные заявки"}</h3>
                    {entries.data?.map(entry => (
                        <EntryCard
                            key={entry.id}
                            entry={entry}
                            isOwner={isOwner}
                            reviewing={contest.status === "OPEN"}
                            busy={action.busy}
                            decide={body => change(`/entries/versions/${entry.id}/decision`, "PUT", body)}
                            withdraw={() => change(`/entries/${entry.entryId}/withdraw`, "PUT")}
                        />
                    ))}
                    {entries.data?.length === 0 && <p className="muted">Заявок пока нет.</p>}
                </section>
            )}
            {isOwner && !contest.accepting && contest.status === "OPEN" && (
                <section className="card stack">
                    <h3>Программа премьеры</h3>
                    {entries.data && (
                        <ProgramForm
                            key={program.map(item => item.versionId).join(",")}
                            items={entries.data.filter(
                                entry => entry.current && !entry.withdrawn && entry.status === "ADMITTED",
                            )}
                            program={program}
                            busy={action.busy}
                            save={body => change("/program", "PUT", body)}
                        />
                    )}
                </section>
            )}
            {["PROGRAM", "FINISHED", "CANCELLED"].includes(contest.status) && program.length > 0 && (
                <section className="card stack">
                    <h3>Программа премьеры</h3>
                    <ol className="program">
                        {program.map(item => (
                            <li key={item.versionId}>
                                <strong>{item.title}</strong>
                                <p className="muted">
                                    Ролик {timecode(item.durationMs)} · заставка {item.introSeconds} с{" · "}
                                    пауза {item.bufferSeconds} с · окно оценки {item.ratingSeconds} с
                                </p>
                            </li>
                        ))}
                    </ol>
                </section>
            )}
        </div>
    );
}

function EntryForm({ projects, active, busy, submit }) {
    const [project, setProject] = useState(active.entryProject ?? "");
    const builds = useApi(project ? `/projects/${project}/builds` : null);
    const available =
        builds.data?.filter(
            build => build.projectId === project && build.current && build.requestedByEngineer &&
                build.decision === "APPROVED",
        ) ?? [];
    if (projects.length === 0) return <p className="muted">Создайте проект на общем исходнике, чтобы подать работу.</p>;
    return (
        <details open={active.entryProject ? true : undefined}>
            <summary>Подать или заменить работу</summary>
            <Feedback error={builds.error} />
            <Form
                onSubmit={fields =>
                    submit({ projectId: project, buildId: fields.get("buildId"), title: fields.get("title") })
                }
            >
                <Select
                    label="Конкурсный проект"
                    value={project}
                    onChange={event => setProject(event.target.value)}
                    required
                >
                    <option value="">Выберите проект</option>
                    {projects.map(item => (
                        <option value={item.id} key={item.id}>
                            {item.title}
                        </option>
                    ))}
                </Select>
                <Select
                    key={`${project}-${available.map(build => build.id).join(",")}`}
                    label="Утверждённая сборка"
                    name="buildId"
                    defaultValue={available.some(build => build.id === active.build) ? active.build : ""}
                    required
                >
                    <option value="">Выберите сборку</option>
                    {available.map(build => (
                        <option value={build.id} key={build.id}>
                            {dateTime(build.createdAt)} · ревизия {build.revision}
                        </option>
                    ))}
                </Select>
                <Field
                    label="Название работы"
                    name="title"
                    required
                    maxLength="200"
                    key={project}
                    defaultValue={projects.find(item => item.id === project)?.title}
                />
                <Submit disabled={busy || !available.length}>Подать заявку</Submit>
            </Form>
        </details>
    );
}

function EntryCard({ entry, isOwner, reviewing, busy, decide, withdraw }) {
    const [play, setPlay] = useState(false);
    return (
        <article className="candidate stack">
            <div className="card-heading">
                <div>
                    <strong>{entry.title}</strong>
                    <p className="muted">
                        Версия {entry.version} · {dateTime(entry.submittedAt)}
                        {!entry.current && " · Архив"}
                    </p>
                </div>
                <Status value={entry.withdrawn ? "WITHDRAWN" : entry.status} />
            </div>
            <details onToggle={event => setPlay(event.currentTarget.open)}>
                <summary>Посмотреть работу и титры</summary>
                {play && <Video media={entry.video} />}
                <ul className="credits">
                    {entry.credits.map(credit => (
                        <li key={credit.subject + credit.kind + credit.role}>
                            {credit.name} · {credit.role}
                        </li>
                    ))}
                </ul>
            </details>
            {entry.note && <p>{entry.note}</p>}
            {entry.decidedAt && <p className="muted">Решение от {dateTime(entry.decidedAt)}</p>}
            {reviewing &&
                entry.current &&
                !entry.withdrawn &&
                (isOwner ? (
                    entry.status === "SUBMITTED" && (
                        <>
                            <div>
                                <Button variant="primary" disabled={busy} onClick={() => decide({ admit: true })}>
                                    Допустить
                                </Button>
                            </div>
                            <details>
                                <summary>Отклонить заявку</summary>
                                <Form onSubmit={fields => decide({ admit: false, note: fields.get("note") })}>
                                    <Text label="Причина отклонения" name="note" maxLength="2000" required />
                                    <Submit disabled={busy}>Отклонить</Submit>
                                </Form>
                            </details>
                        </>
                    )
                ) : (
                    <div>
                        <Button variant="danger" disabled={busy} onClick={withdraw}>
                            Снять заявку
                        </Button>
                    </div>
                ))}
        </article>
    );
}

const newSlot = versionId => ({ versionId, introSeconds: 5, bufferSeconds: 20, ratingSeconds: 45 });

function ProgramForm({ items, program, busy, save }) {
    const [slots, setSlots] = useState(() =>
        program.length
            ? program.map(({ versionId, introSeconds, bufferSeconds, ratingSeconds }) => ({
                  versionId,
                  introSeconds,
                  bufferSeconds,
                  ratingSeconds,
              }))
            : items.map(item => newSlot(item.id)),
    );
    const available = items.filter(item => !slots.some(slot => slot.versionId === item.id));

    function move(index, delta) {
        setSlots(current => {
            const next = [...current];
            [next[index], next[index + delta]] = [next[index + delta], next[index]];
            return next;
        });
    }
    if (items.length < 2) return <p className="muted">Для программы нужны как минимум две допущенные работы.</p>;
    return (
        <Form onSubmit={fields => save({ slots, approve: fields.has("approve") })}>
            {slots.map((slot, index) => (
                <article className="candidate stack" key={slot.versionId}>
                    <strong>
                        {index + 1}
                        {". "}
                        {items.find(item => item.id === slot.versionId)?.title ?? "Работа больше не допущена"}
                    </strong>
                    <div className="field-grid">
                        {[
                            ["introSeconds", "Заставка (с)", 1],
                            ["bufferSeconds", "Запас (с)", 0],
                            ["ratingSeconds", "Окно оценки (с)", 1],
                        ].map(([field, label, min]) => (
                            <Field
                                key={field}
                                label={label}
                                type="number"
                                min={min}
                                max="300"
                                required
                                value={slot[field]}
                                onChange={event => {
                                    const value = event.target.value;
                                    setSlots(current =>
                                        current.map((item, i) =>
                                            i === index
                                                ? { ...item, [field]: value === "" ? "" : Number(value) }
                                                : item,
                                        ),
                                    );
                                }}
                            />
                        ))}
                    </div>
                    <div className="actions">
                        <Button disabled={index === 0} onClick={() => move(index, -1)}>
                            Выше
                        </Button>
                        <Button disabled={index === slots.length - 1} onClick={() => move(index, 1)}>
                            Ниже
                        </Button>
                        <Button onClick={() => setSlots(current => current.filter(item => item !== slot))}>
                            Убрать
                        </Button>
                    </div>
                </article>
            ))}
            {available.length > 0 && (
                <Select
                    label="Добавить допущенную работу"
                    value=""
                    onChange={event => {
                        const value = event.target.value;
                        if (value) setSlots(current => [...current, newSlot(value)]);
                    }}
                >
                    <option value="">Выберите работу</option>
                    {available.map(item => (
                        <option value={item.id} key={item.id}>
                            {item.title}
                        </option>
                    ))}
                </Select>
            )}
            <label className="check">
                <input name="approve" type="checkbox" />
                Утвердить и опубликовать программу
            </label>
            <Submit disabled={busy || slots.length < 2}>Сохранить программу</Submit>
        </Form>
    );
}
