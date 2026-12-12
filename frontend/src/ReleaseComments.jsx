import React, { useState } from "react";
import { api } from "./api";
import { Button, dateTime, Feedback, Form, Submit, Text, timecode, useAction } from "./ui";

const MAX_COMMENT_LENGTH = 2000;

function threadOrder(comments) {
    const byParent = new Map();
    for (const comment of comments) {
        const parent = comment.parentId ?? null;
        const siblings = byParent.get(parent) ?? [];
        siblings.push(comment);
        byParent.set(parent, siblings);
    }

    const ordered = [];
    const pending = (byParent.get(null) ?? []).slice().reverse();
    while (pending.length > 0) {
        const comment = pending.pop();
        ordered.push(comment);

        const replies = byParent.get(comment.id) ?? [];
        for (let index = replies.length - 1; index >= 0; index -= 1) {
            pending.push(replies[index]);
        }
    }

    return ordered;
}

export function ReleaseComments({ releaseId, videoId, comments, player, authenticated, signIn, onChange }) {
    const [replyTo, setReplyTo] = useState(null);
    const byId = new Map(comments.map(comment => [comment.id, comment]));

    function submit(fields, parentId = null) {
        const attachTime = fields.has("time");
        return api(`/releases/${releaseId}/comments`, {
            method: "POST",
            body: {
                body: fields.get("body"),
                timeMs: attachTime ? Math.round((player.current?.currentTime ?? 0) * 1000) : null,
                videoId: attachTime ? videoId : null,
                parentId,
            },
        });
    }

    function seek(position) {
        if (!player.current) return;
        player.current.currentTime = position / 1000;
        player.current.scrollIntoView({ block: "center" });
    }

    return (
        <section className="watch-comments" aria-labelledby="comments-title">
            <h2 id="comments-title">Комментарии</h2>
            {authenticated ? (
                <CommentForm onSubmit={submit} onPosted={onChange} />
            ) : (
                <div>
                    <Button onClick={signIn}>Войти, чтобы оставить комментарий</Button>
                </div>
            )}
            {threadOrder(comments).map(item => {
                const parent = byId.get(item.parentId);
                const replying = authenticated && replyTo === item.id;

                return (
                    <article
                        id={`comment-${item.id}`}
                        className={parent ? "watch-comment watch-reply" : "watch-comment"}
                        key={item.id}
                    >
                        <div className="card-heading">
                            <strong>{item.author}</strong>
                            <time className="muted" dateTime={item.createdAt}>
                                {dateTime(item.createdAt)}
                            </time>
                        </div>
                        {parent && (
                            <a className="text-link" href={`#comment-${parent.id}`}>
                                Ответ на комментарий · {parent.author}
                            </a>
                        )}
                        <p>{item.body}</p>
                        {(item.timeMs != null || authenticated) && (
                            <div className="actions watch-comment-actions">
                                {item.timeMs != null && item.previousVersion && (
                                    <span className="muted">Таймкод прошлой версии · {timecode(item.timeMs)}</span>
                                )}
                                {item.timeMs != null && !item.previousVersion && (
                                    <Button variant="quiet" onClick={() => seek(item.timeMs)}>
                                        {timecode(item.timeMs)}
                                    </Button>
                                )}
                                {authenticated && (
                                    <Button
                                        variant="quiet"
                                        aria-expanded={replying}
                                        onClick={() => setReplyTo(replying ? null : item.id)}
                                    >
                                        Ответить
                                    </Button>
                                )}
                            </div>
                        )}
                        {replying && (
                            <CommentForm
                                onSubmit={fields => submit(fields, item.id)}
                                onPosted={() => {
                                    setReplyTo(current => (current === item.id ? null : current));
                                    onChange();
                                }}
                                cancel={() => setReplyTo(null)}
                            />
                        )}
                    </article>
                );
            })}
        </section>
    );
}

function CommentForm({ onSubmit, onPosted, cancel }) {
    const action = useAction();
    return (
        <Form onSubmit={(fields, form) =>
            action.run(() => onSubmit(fields), () => {
                form.reset();
                onPosted();
            })
        }>
            <Feedback error={action.error} />
            <Text label={cancel ? "Ответ" : "Комментарий"} name="body" maxLength={MAX_COMMENT_LENGTH} required />
            <label className="check">
                <input type="checkbox" name="time" />
                Прикрепить текущую позицию
            </label>
            <div className="actions">
                <Submit disabled={action.busy}>{cancel ? "Отправить ответ" : "Отправить комментарий"}</Submit>
                {cancel && (
                    <Button variant="quiet" disabled={action.busy} onClick={cancel}>
                        Отмена
                    </Button>
                )}
            </div>
        </Form>
    );
}
