import React, { useState } from "react";
import { api } from "./api";
import { AudioInput } from "./AudioInput";
import { CastingPanel, MyApplications, ProjectForm } from "./StudioViews";
import {
    Audio,
    asDate,
    Button,
    dateTime,
    Feedback,
    Field,
    Form,
    Select,
    Status,
    Submit,
    Text,
    useAction,
    useApi,
} from "./ui";

export function EditProject({ project, onUpdate, onArchive }) {
    const action = useAction();
    return (
        <section className="card stack">
            <h3>Настройки проекта</h3>
            <Feedback error={action.error} />
            {!project.published && <ProjectForm
                project={project}
                busy={action.busy}
                onSave={body => action.run(() => api(`/projects/${project.id}`, { method: "PUT", body }), onUpdate)}
            />}
            <div>
                <Button variant="danger" disabled={action.busy} onClick={() => {
                    if (window.confirm(`Отправить «${project.title}» в архив? Доступ к проекту и выпуску закроется до восстановления.`)) {
                        action.run(() => api(`/projects/${project.id}/archive`, { method: "PUT" }), onArchive);
                    }
                }}>
                    В архив
                </Button>
            </div>
        </section>
    );
}

export function ProjectTeam({ data, profile, onUpdate, navigate }) {
    const { project, characters, members } = data;
    const canEdit = project.owner && !project.published;
    const path = `/workspace/projects/${project.id}`;
    const auditions = useApi(project.owner ? path + "/auditions" : null);
    const invitations = useApi(project.owner ? path + "/invitations" : null);
    const legacy = useApi(project.owner ? `/projects/${project.id}/casting` : null, { allowNotFound: true });
    const action = useAction();

    function update(suffix, method, body, done) {
        action.run(
            () => api(path + suffix, { method, body }),
            () => {
                auditions.reload();
                invitations.reload();
                onUpdate();
                done?.();
            },
        );
    }

    function endAssignment(member) {
        const role = member.character || "Звукорежиссёр";
        const question = project.owner ? `Снять ${member.name} с роли «${role}»?` : `Покинуть роль «${role}»?`;
        if (!window.confirm(`${question} Доступ по этой роли закроется. Записи и сборки сохранятся.`)) return;

        update(`/assignments/${member.id}`, "DELETE", undefined, () => {
            if (!project.owner && members.filter(item => item.subject === profile?.subject).length === 1) {
                navigate({ tab: "projects" });
            }
        });
    }

    return (
        <div className="stack">
            <Feedback error={action.error || auditions.error || invitations.error || legacy.error} />
            <section className="card stack">
                <h3>Состав команды</h3>
                {members.map(member => (
                    <div className="list-row" key={member.id}>
                        <div>
                            <strong>{member.name}</strong>
                            <p className="muted">{member.character || "Звукорежиссёр"}</p>
                        </div>
                        {!project.published && (project.owner || profile?.subject === member.subject) && (
                            <Button
                                variant="danger"
                                disabled={action.busy}
                                onClick={() => endAssignment(member)}
                            >
                                {project.owner ? "Снять с роли" : "Покинуть роль"}
                            </Button>
                        )}
                    </div>
                ))}
                {members.length === 0 && <p className="muted">Активных назначений пока нет.</p>}
                {canEdit && (
                    <details id="project-invite" className="project-anchor">
                        <summary>Пригласить участника</summary>
                        <Form
                            onSubmit={(fields, form) =>
                                update(
                                    "/invitations",
                                    "POST",
                                    {
                                        username: fields.get("username"),
                                        characterId: fields.get("characterId") || null,
                                        expiresAt: asDate(fields.get("expiresAt")),
                                    },
                                    () => form.reset(),
                                )
                            }
                        >
                            <Field label="Имя пользователя в Keycloak" name="username" maxLength="255" required />
                            <Select label="Назначение" name="characterId">
                                <option value="">Звукорежиссёр</option>
                                {characters
                                    .filter(character => !character.actor)
                                    .map(character => (
                                        <option key={character.id} value={character.id}>
                                            {character.name}
                                        </option>
                                    ))}
                            </Select>
                            <Field label="Ответить до" name="expiresAt" type="datetime-local" required />
                            <Submit disabled={action.busy}>Отправить приглашение</Submit>
                        </Form>
                    </details>
                )}
                {invitations.data?.length > 0 && (
                    <details>
                        <summary>Отправленные приглашения</summary>
                        <div className="stack">
                            {invitations.data.map(invitation => (
                                <div className="list-row" key={invitation.id}>
                                    <div>
                                        <strong>{invitation.name}</strong>
                                        <p className="muted">
                                            {invitation.character || "Звукорежиссёр"} · до{" "}
                                            {dateTime(invitation.expiresAt)}
                                        </p>
                                    </div>
                                    <div className="actions">
                                        <Status value={invitation.status} />
                                        {canEdit && invitation.status === "PENDING" && (
                                            <Button disabled={action.busy}
                                                onClick={() => update("/invitations/" + invitation.id, "DELETE")}>
                                                Отозвать приглашение
                                            </Button>
                                        )}
                                    </div>
                                </div>
                            ))}
                        </div>
                    </details>
                )}
            </section>
            {canEdit && (
                <section className="card stack">
                    <h3>Аудиопробы</h3>
                    {characters
                        .filter(
                            character =>
                                !character.actor &&
                                !auditions.data?.some(
                                    audition => audition.characterId === character.id && audition.open,
                                ),
                        )
                        .map(character => (
                            <details key={character.id}>
                                <summary>Открыть пробы · {character.name}</summary>
                                <Form
                                    onSubmit={(fields, form) =>
                                        update(
                                            `/characters/${character.id}/auditions`,
                                            "POST",
                                            Object.fromEntries(fields),
                                            () => form.reset(),
                                        )
                                    }
                                >
                                    <Text label="Условия проб" name="brief" required maxLength="2000" />
                                    <Text label="Пробный текст" name="sample" required maxLength="2000" />
                                    <Submit disabled={action.busy}>Открыть пробы</Submit>
                                </Form>
                            </details>
                        ))}
                    {auditions.data?.map(item => (
                        <AuditionReview
                            key={item.id}
                            item={item}
                            close={() => update(`/auditions/${item.id}/close`, "PUT")}
                            invite={(body, done) => update("/invitations", "POST", body, done)}
                            busy={action.busy}
                        />
                    ))}
                    {characters.length === 0 && (
                        <p className="muted">Добавьте персонажа в сценарии, чтобы открыть пробы.</p>
                    )}
                </section>
            )}
            {legacy.data && (
                <section className="card">
                    <h3 className="section-title">История текстовых проб</h3>
                    <CastingPanel casting={legacy.data} />
                </section>
            )}
        </div>
    );
}

function AuditionReview({ item, close, invite, busy }) {
    const [expanded, setExpanded] = useState(false);
    const candidates = useApi(expanded ? `/workspace/auditions/${item.id}/takes` : null);
    return (
        <details className="candidate" onToggle={event => setExpanded(event.currentTarget.open)}>
            <summary>
                {item.character} · {item.open ? "открыты" : "закрыты"}
            </summary>
            <p>{item.brief}</p>
            <p className="muted">{item.sample}</p>
            {item.open && (
                <Button disabled={busy} onClick={close}>
                    Закрыть пробы
                </Button>
            )}
            <Feedback error={candidates.error} />
            <div className="stack">
                {candidates.data?.map(candidate => (
                    <article key={candidate.id} className="candidate">
                        <strong>{candidate.name}</strong>
                        <Audio media={candidate.audio} />
                        {candidate.message && <p>{candidate.message}</p>}
                        <Form
                            onSubmit={(fields, form) =>
                                invite(
                                    {
                                        auditionTakeId: candidate.id,
                                        expiresAt: asDate(fields.get("expiresAt")),
                                    },
                                    () => form.reset(),
                                )
                            }
                        >
                            <Field label="Принять предложение до" name="expiresAt" type="datetime-local" required />
                            <Submit disabled={busy}>Предложить роль</Submit>
                        </Form>
                    </article>
                ))}
                {candidates.data?.length === 0 && <p className="muted">Аудиопроб пока нет.</p>}
            </div>
        </details>
    );
}

export function Auditions() {
    const open = useApi("/workspace/auditions");
    const mine = useApi("/workspace/auditions/mine");
    const legacyMine = useApi("/castings/applications/mine");
    const action = useAction();
    const [recording, setRecording] = useState(null);

    return (
        <>
            <div className="workspace-heading">
                <h2>Открытые пробы</h2>
                <Button
                    onClick={() => {
                        open.reload();
                        mine.reload();
                        legacyMine.reload();
                    }}
                >
                    Обновить
                </Button>
            </div>
            <Feedback error={action.error || open.error || mine.error || legacyMine.error} />
            <div className="tile-grid">
                {open.data?.map(audition => (
                    <article className="card stack" key={audition.id}>
                        <div className="card-heading">
                            <div>
                                <p className="caption">{audition.title}</p>
                                <h3>{audition.character}</h3>
                            </div>
                            {audition.own && <span className="status">Ваш проект</span>}
                        </div>
                        <p>{audition.brief}</p>
                        <blockquote>{audition.sample}</blockquote>
                        {audition.canApply && (
                            <details>
                                <summary>Отправить аудиопробу</summary>
                                <Form
                                    onSubmit={(body, form) =>
                                        action.run(
                                            () =>
                                                api(`/workspace/auditions/${audition.id}/takes`, {
                                                    method: "POST",
                                                    body,
                                                }),
                                            () => {
                                                form.reset();
                                                mine.reload();
                                                open.reload();
                                                form.closest("details").open = false;
                                            },
                                        )
                                    }
                                >
                                    <AudioInput
                                        disabled={action.busy || (recording !== null && recording !== audition.id)}
                                        onBusyChange={busy => setRecording(busy ? audition.id : null)}
                                    />
                                    <Text label="Сообщение режиссёру" name="message" maxLength="1000" />
                                    <Submit disabled={action.busy || recording === audition.id}>Отправить пробу</Submit>
                                </Form>
                            </details>
                        )}
                    </article>
                ))}
            </div>
            {open.data?.length === 0 && <p className="muted">Открытых проб пока нет.</p>}
            <section className="spaced stack">
                <h3>Мои пробы</h3>
                {mine.data?.length === 0 && !legacyMine.data?.length && (
                    <p className="muted">Вы ещё не отправляли пробы.</p>
                )}
                <div className="tile-grid">
                    {mine.data?.map(audition => (
                        <article key={audition.id} className="card card-heading">
                            <div>
                                <p className="caption">{audition.title}</p>
                                <h3>{audition.character}</h3>
                            </div>
                            <Status value={audition.status} />
                        </article>
                    ))}
                </div>
                {legacyMine.data?.length > 0 && <MyApplications applications={legacyMine.data} />}
            </section>
        </>
    );
}
