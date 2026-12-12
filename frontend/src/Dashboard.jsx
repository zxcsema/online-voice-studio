import React, { useEffect, useState } from "react";
import { api } from "./api";
import { markNoticeRead, noticesChanged } from "./NoticeToasts";
import { byRecordingDeadline, needsRecording, overdueRecording, recordingStates } from "./recording";
import {
    Button,
    dateTime,
    Feedback,
    Field,
    Form,
    LoadStatus,
    RouteLink,
    Status,
    Submit,
    Text,
    useAction,
    useApi,
} from "./ui";

export function Dashboard({ active, navigate, profile }) {
    const tasks = useApi("/workspace/tasks");
    const priorities = useApi("/workspace/priorities");
    const invitations = useApi("/workspace/invitations");
    const [noticePage, setNoticePage] = useState(0);
    const notices = useApi(`/notifications?page=${noticePage}`);
    const action = useAction();

    useEffect(() => {
        const refresh = event => {
            if (event.detail || noticePage === 0) notices.reload();
            if (event.detail) return;
            invitations.reload();
            tasks.reload();
            priorities.reload();
        };
        window.addEventListener(noticesChanged, refresh);
        return () => window.removeEventListener(noticesChanged, refresh);
    }, [noticePage]);

    return (
        <>
            <div className="workspace-heading">
                <h2>Рабочий стол</h2>
                <div className="actions">
                    <RouteLink
                        className="secondary action-link"
                        to={{ tab: "projects", create: "1" }}
                        navigate={navigate}
                    >
                        Создать проект
                    </RouteLink>
                    <Button
                        onClick={() => {
                            tasks.reload();
                            priorities.reload();
                            invitations.reload();
                            notices.reload();
                        }}
                    >
                        Обновить
                    </Button>
                </div>
            </div>
            <Feedback error={action.error} />
            <WorkQueue tasks={tasks} priorities={priorities} navigate={navigate} />
            <div className="dashboard">
                <div className="stack">
                    {profile.data && (
                        <section className="card">
                            <h3>Профиль</h3>
                            <p className="muted">@{profile.data.username}</p>
                            <Form
                                onSubmit={fields =>
                                    action.run(
                                        () => api("/me", { method: "PUT", body: Object.fromEntries(fields) }),
                                        profile.reload,
                                    )
                                }
                            >
                                <Field
                                    label="Отображаемое имя"
                                    name="name"
                                    maxLength="120"
                                    required
                                    defaultValue={profile.data.name}
                                />
                                <Text label="О себе" name="bio" maxLength="2000" defaultValue={profile.data.bio} />
                                <div className="actions">
                                    <Submit disabled={action.busy}>Сохранить профиль</Submit>
                                    <Button onClick={() => navigate({ profile: profile.data.username })}>Портфолио</Button>
                                </div>
                            </Form>
                        </section>
                    )}
                    <section className="card stack">
                        <h3>Приглашения</h3>
                        <LoadStatus request={invitations} label="Загружаем приглашения…" />
                        {invitations.data?.map(item => (
                            <article
                                className={item.id === active.invitation ? "candidate selected" : "candidate"}
                                key={item.id}
                            >
                                <div className="card-heading">
                                    <strong>{item.title}</strong>
                                    <Status value={item.status} />
                                </div>
                                <p>{item.character || "Звукорежиссёр"}</p>
                                <p className="muted">Ответить до {dateTime(item.expiresAt)}</p>
                                {item.status === "PENDING" && (
                                    <div className="actions">
                                        {[
                                            [true, "Принять"],
                                            [false, "Отклонить"],
                                        ].map(([accept, label]) => (
                                            <Button
                                                key={label}
                                                disabled={action.busy}
                                                onClick={() =>
                                                    action.run(
                                                        () =>
                                                            api(`/workspace/invitations/${item.id}`, {
                                                                method: "PUT",
                                                                body: { accept },
                                                            }),
                                                        () => {
                                                            invitations.reload();
                                                            notices.reload();
                                                            tasks.reload();
                                                            priorities.reload();
                                                        },
                                                    )
                                                }
                                            >
                                                {label}
                                            </Button>
                                        ))}
                                    </div>
                                )}
                                {item.status === "ACCEPTED" && (
                                    <Button onClick={() => navigate({ project: item.projectId })}>Открыть проект</Button>
                                )}
                            </article>
                        ))}
                        {invitations.data?.length === 0 && <p className="muted">Приглашений пока нет.</p>}
                    </section>
                </div>
                <section className="card stack">
                    <h3>Уведомления</h3>
                    <LoadStatus request={notices} label="Загружаем уведомления…" />
                    {notices.data?.items.map(notice => (
                        <article className={notice.readAt ? "list-row" : "list-row unread"} key={notice.id}>
                            <div>
                                <button
                                    className="text-link"
                                    onClick={() =>
                                        action.run(async () => {
                                            await markNoticeRead(notice.id);
                                            navigate(Object.fromEntries(new URLSearchParams(notice.target)));
                                        })
                                    }
                                >
                                    {notice.message}
                                </button>
                                <p className="muted">{dateTime(notice.createdAt)}</p>
                            </div>
                            {!notice.readAt && (
                                <Button
                                    disabled={action.busy}
                                    onClick={() => action.run(() => markNoticeRead(notice.id))}
                                >
                                    Прочитано
                                </Button>
                            )}
                        </article>
                    ))}
                    {notices.data?.items.length === 0 && (
                        <p className="muted">{noticePage ? "На этой странице нет уведомлений." : "Уведомлений пока нет."}</p>
                    )}
                    {(noticePage > 0 || notices.data?.hasNext) && (
                        <nav className="actions" aria-label="Страницы уведомлений">
                            <Button
                                disabled={noticePage === 0 || notices.pending}
                                onClick={() => setNoticePage(noticePage - 1)}
                            >
                                Новее
                            </Button>
                            <span className="muted" aria-live="polite">Страница {noticePage + 1}</span>
                            <Button
                                disabled={!notices.data?.hasNext || notices.pending}
                                onClick={() => setNoticePage(noticePage + 1)}
                            >
                                Старее
                            </Button>
                        </nav>
                    )}
                </section>
            </div>
        </>
    );
}

function WorkQueue({ tasks, priorities, navigate }) {
    const actorTasks = [...(tasks.data ?? [])];
    const nextTask = actorTasks.filter(needsRecording).sort(byRecordingDeadline)[0];
    const otherTasks = actorTasks.filter(task => task.lineId !== nextTask?.lineId);
    const reviews = priorities.data?.filter(project => project.reviewLineId) ?? [];
    const mixing = priorities.data?.filter(project => project.readyForMix) ?? [];

    return (
        <div className="tile-grid workspace-priorities">
            <LoadStatus request={tasks} label="Загружаем реплики…" />
            <LoadStatus request={priorities} label="Загружаем задачи по проектам…" />
            {actorTasks.length > 0 && (
                <section className="card stack">
                    <h3>{nextTask ? "Следующая реплика" : "Мои реплики"}</h3>
                    {nextTask && <TaskLink task={nextTask} navigate={navigate} featured />}
                    {otherTasks.length > 0 && (
                        <details open={!nextTask || undefined}>
                            <summary>
                                {nextTask ? "Остальные реплики" : "Статусы записи"} ({otherTasks.length})
                            </summary>
                            <div className="stack">
                                {otherTasks.map(task => (
                                    <TaskLink key={task.lineId} task={task} navigate={navigate} />
                                ))}
                            </div>
                        </details>
                    )}
                </section>
            )}
            {reviews.length > 0 && (
                <section className="card stack">
                    <h3>Дубли требуют внимания</h3>
                    {reviews.map(project => (
                        <RouteLink
                            key={project.projectId}
                            className="project-row"
                            to={{ project: project.projectId, line: project.reviewLineId }}
                            navigate={navigate}
                        >
                            <span>
                                <strong>{project.title}</strong>
                                <small>{project.reviewText}</small>
                            </span>
                            <span aria-hidden="true">›</span>
                        </RouteLink>
                    ))}
                </section>
            )}
            {mixing.length > 0 && (
                <section className="card stack">
                    <h3>Готово к сведению</h3>
                    {mixing.map(project => (
                        <RouteLink
                            key={project.projectId}
                            className="project-row"
                            to={{ project: project.projectId, section: "builds" }}
                            navigate={navigate}
                        >
                            <span>
                                <strong>{project.title}</strong>
                                <small>Открыть сведение</small>
                            </span>
                            <span aria-hidden="true">›</span>
                        </RouteLink>
                    ))}
                </section>
            )}
            {!actorTasks.length && !reviews.length && !mixing.length && tasks.data && priorities.data && (
                <section className="card stack">
                    <h3>Срочных действий нет</h3>
                    <div>
                        <RouteLink className="secondary action-link" to={{ tab: "projects" }} navigate={navigate}>
                            Открыть проекты
                        </RouteLink>
                    </div>
                </section>
            )}
        </div>
    );
}

function TaskLink({ task, navigate, featured = false }) {
    return (
        <RouteLink
            className={featured ? "project-row priority-task" : "project-row"}
            to={{ project: task.projectId, line: task.lineId }}
            navigate={navigate}
        >
            <span>
                <strong>{task.text}</strong>
                <small>
                    {task.title} · {task.character}
                </small>
                <TaskDeadline task={task} />
            </span>
            {featured ? <span className="task-cta">К записи</span> : <span aria-hidden="true">›</span>}
        </RouteLink>
    );
}

function TaskDeadline({ task }) {
    const label = recordingStates[task.recording];
    if (!needsRecording(task) || !task.dueAt) return <small>{label}</small>;

    const overdue = overdueRecording(task);
    return (
        <small className={overdue ? "task-overdue" : undefined}>
            {label} · {overdue ? "Просрочено" : "До"} {dateTime(task.dueAt)}
        </small>
    );
}
