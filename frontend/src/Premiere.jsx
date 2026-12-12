import React, { useEffect, useRef, useState } from "react";
import { api } from "./api";
import {
    asDate,
    Button,
    dateTime,
    Feedback,
    Field,
    Form,
    localTime,
    Select,
    Submit,
    useAction,
    useApi,
    Video,
} from "./ui";

const phaseLabels = {
    INTRO: "Представление команды",
    VIDEO: "Показ работы",
    BUFFER: "Перерыв перед оценкой",
    RATING: "Голосование",
};

const scoreFields = [
    ["actingScore", "Актёрская игра"],
    ["timingScore", "Синхронизация"],
    ["soundScore", "Качество звука"],
];

export function Premiere({ id, accepting, authenticated, isOwner, signIn, onUpdate }) {
    const path = "/public/premieres/" + id;
    const snapshot = useApi(path + "/state");
    const state = snapshot.data;
    const terminal = state?.status === "FINISHED" || state?.status === "CANCELLED";
    const onAir = state?.status === "RUNNING" || state?.status === "PAUSED";

    useEffect(() => {
        if (terminal) return;
        const events = new EventSource("/api" + path + "/events");
        events.addEventListener("refresh", snapshot.reload);
        events.onopen = snapshot.reload;
        const interval = setInterval(snapshot.reload, 5000);

        return () => {
            events.close();
            clearInterval(interval);
        };
    }, [path, terminal]);

    useEffect(() => {
        if (onAir || terminal) onUpdate();
    }, [onAir, terminal]);

    return (
        <section className="card stack" aria-labelledby="premiere-heading">
            <h3 id="premiere-heading">Премьера</h3>
            <Feedback error={snapshot.error} />
            {state && (
                <>
                    {state.status === "WAITING" && (
                        <p>
                            Начало {dateTime(state.premiereAt)}.
                            {state.total > 0
                                ? ` Подготовлено работ: ${state.ready} из ${state.total}.`
                                : " Ожидается утверждение программы."}
                        </p>
                    )}
                    {state.status === "WAITING" && state.failed > 0 && (
                        <p role="status">Не удалось подготовить работ: {state.failed}.</p>
                    )}
                    {state.status === "CANCELLED" && <p role="status">Премьера отменена.</p>}
                    {isOwner && !terminal && (
                        <PremiereControls
                            state={state}
                            accepting={accepting}
                            onChange={snapshot.reload}
                            onContestChange={() => {
                                snapshot.reload();
                                onUpdate();
                            }}
                        />
                    )}
                    {state.work && (
                        <div className="stack">
                            <div className="card-heading" aria-live="polite">
                                <strong>
                                    {state.work.position}. {state.work.title}
                                </strong>
                                <span>{state.status === "PAUSED" ? "Пауза" : phaseLabels[state.phase]}</span>
                            </div>
                            {state.playlist && <LiveVideo url={state.playlist} paused={state.status === "PAUSED"} />}
                        </div>
                    )}
                    {state.window && (
                        <Rating
                            key={state.window.id}
                            state={state}
                            authenticated={authenticated}
                            signIn={signIn}
                            reload={snapshot.reload}
                        />
                    )}
                    {state.status === "FINISHED" && <Results path={path + "/results"} />}
                </>
            )}
        </section>
    );
}

function PremiereControls({ state, accepting, onChange, onContestChange }) {
    const action = useAction();
    const waiting = state.status === "WAITING";
    const ready = state.total > 0 && state.ready === state.total;
    let startHint;
    if (accepting) startHint = "Сначала завершите приём заявок и утвердите программу.";
    else if (state.total === 0) startHint = "Утвердите программу из допущенных работ.";
    else if (state.failed > 0) startHint = "Повторите подготовку работ с ошибками.";
    else if (!ready) startHint = "Дождитесь подготовки всех работ.";

    function submit(command) {
        if (command === "CANCEL" && !window.confirm("Отменить премьеру? Итоговые места присвоены не будут.")) return;
        if (command === "START" && !window.confirm("Начать эфир сейчас? Зрители увидят трансляцию сразу.")) return;

        action.run(async () => {
            const request = await api(`/premieres/${state.id}/commands`, {
                method: "POST",
                body: { action: command },
            });
            for (let attempt = 0; attempt < 40; attempt += 1) {
                const result = await api("/commands/" + request.id);
                if (result.status === "APPLIED") return result;
                if (result.status === "REJECTED") throw new Error(result.message);
                await new Promise(resolve => setTimeout(resolve, 500));
            }
            throw new Error("Команда принята. Статус обновится после обработки.");
        }, onChange);
    }

    function reschedule(fields) {
        action.run(
            () =>
                api(`/contests/${state.id}/premiere-date`, {
                    method: "PUT",
                    body: { premiereAt: asDate(fields.get("premiereAt")) },
                }),
            onContestChange,
        );
    }

    function closeEntries() {
        if (!window.confirm("Завершить приём заявок сейчас? Участники больше не смогут подать или заменить работу.")) {
            return;
        }
        action.run(
            () => api(`/contests/${state.id}/close`, { method: "PUT" }),
            onContestChange,
        );
    }

    return (
        <>
            <Feedback error={action.error} />
            <div className="actions">
                {waiting && (
                    <Button
                        variant="primary"
                        onClick={() => submit("START")}
                        disabled={action.busy || accepting || !ready}
                        aria-describedby={startHint ? "premiere-start-hint" : undefined}
                    >
                        Начать эфир сейчас
                    </Button>
                )}
                {waiting && accepting && (
                    <Button onClick={closeEntries} disabled={action.busy}>
                        Завершить приём заявок
                    </Button>
                )}
                {state.status === "RUNNING" && (
                    <Button onClick={() => submit("PAUSE")} disabled={action.busy}>
                        Пауза
                    </Button>
                )}
                {state.status === "PAUSED" && (
                    <Button onClick={() => submit("RESUME")} disabled={action.busy}>
                        Продолжить эфир
                    </Button>
                )}
                {state.status === "WAITING" && state.failed > 0 && (
                    <Button onClick={() => submit("RETRY_PREPARATION")} disabled={action.busy}>
                        Повторить подготовку
                    </Button>
                )}
                <Button onClick={() => submit("CANCEL")} disabled={action.busy}>
                    Отменить премьеру
                </Button>
            </div>
            {waiting && startHint && <p id="premiere-start-hint" className="muted">{startHint}</p>}
            {waiting && (
                <details>
                    <summary>Перенести премьеру</summary>
                    <Form key={state.premiereAt} onSubmit={reschedule}>
                        <Field
                            name="premiereAt"
                            label="Новая дата премьеры"
                            type="datetime-local"
                            required
                            defaultValue={localTime(state.premiereAt)}
                        />
                        <Submit disabled={action.busy}>Сохранить дату</Submit>
                    </Form>
                </details>
            )}
        </>
    );
}

function LiveVideo({ url, paused }) {
    const videoRef = useRef(null);
    const [error, setError] = useState("");
    const [attempt, setAttempt] = useState(0);

    useEffect(() => {
        const video = videoRef.current;
        let stopped = false;
        let hls;

        async function attach() {
            const { default: Hls } = await import("hls.js/light");
            if (stopped) return;
            if (!Hls.isSupported()) {
                if (!video.canPlayType("application/vnd.apple.mpegurl")) {
                    throw new Error("Этот браузер не поддерживает воспроизведение HLS.");
                }
                video.src = url;
                return;
            }

            hls = new Hls({ liveSyncDurationCount: 2, liveMaxLatencyDurationCount: 5 });
            hls.on(Hls.Events.ERROR, (_, data) => {
                if (data.fatal) setError("Плеер потерял соединение с эфиром.");
            });
            hls.loadSource(url);
            hls.attachMedia(video);
        }

        setError("");
        attach().catch(reason => {
            if (!stopped) setError(reason.message);
        });
        return () => {
            stopped = true;
            hls?.destroy();
            video.removeAttribute("src");
        };
    }, [url, attempt]);

    useEffect(() => {
        const video = videoRef.current;
        if (paused) video.pause();
        else video.play().catch(() => {});
    }, [paused, attempt]);

    return (
        <>
            <video
                ref={videoRef}
                aria-label="Прямой эфир премьеры"
                controls
                muted
                playsInline
                autoPlay={!paused}
                onPlay={event => {
                    if (paused) event.currentTarget.pause();
                }}
            />
            <Feedback error={error} />
            {error && <Button onClick={() => setAttempt(value => value + 1)}>Переподключить плеер</Button>}
        </>
    );
}

function Rating({ state, authenticated, signIn, reload }) {
    const path = `/windows/${state.window.id}/vote`;
    const mine = useApi(authenticated ? path : null);
    const action = useAction();
    const [saved, setSaved] = useState(false);
    const [seconds, setSeconds] = useState(null);
    const paused = state.status === "PAUSED";
    const countdown = paused ? Math.ceil((state.remainingMs ?? 0) / 1000) : seconds;

    useEffect(() => {
        if (!state.window.closesAt) return;
        const start = performance.now();
        const intervalMs = Date.parse(state.window.closesAt) - Date.parse(state.serverTime);
        const update = () => setSeconds(Math.max(0, Math.ceil((intervalMs - (performance.now() - start)) / 1000)));
        update();
        const timer = setInterval(update, 250);
        return () => clearInterval(timer);
    }, [state]);

    function submit(fields) {
        const body = Object.fromEntries(scoreFields.map(([key]) => [key, Number(fields.get(key))]));
        setSaved(false);
        action.run(
            () => api(path, { method: "PUT", body }),
            () => {
                setSaved(true);
                mine.reload();
                reload();
            },
        );
    }

    return (
        <div className="stack">
            <h4>Оценка работы</h4>
            {countdown !== null && (
                <p>
                    {paused ? "Пауза. Осталось" : "До закрытия окна"} {countdown} с.
                </p>
            )}
            {!authenticated && <Button onClick={signIn}>Войти для голосования</Button>}
            <Feedback error={mine.error || action.error} />
            {saved && <p role="status">Оценка сохранена.</p>}
            {authenticated && !mine.loading && (
                <Form key={scoreFields.map(([key]) => mine.data?.[key]).join(",")} onSubmit={submit}>
                    <div className="field-grid">
                        {scoreFields.map(([key, label]) => (
                            <Select
                                key={key}
                                name={key}
                                label={label}
                                aria-label={label}
                                defaultValue={mine.data?.[key] ?? ""}
                                required
                            >
                                <option value="" disabled>
                                    Выберите балл
                                </option>
                                {[1, 2, 3, 4, 5].map(value => (
                                    <option key={value} value={value}>
                                        {value}
                                    </option>
                                ))}
                            </Select>
                        ))}
                    </div>
                    <Submit disabled={action.busy || paused || countdown === 0}>
                        {mine.data ? "Заменить оценку" : "Отправить оценку"}
                    </Submit>
                </Form>
            )}
        </div>
    );
}

function Results({ path }) {
    const results = useApi(path);
    const [selected, setSelected] = useState(null);
    const work = results.data?.find(item => item.versionId === selected);
    const format = new Intl.NumberFormat("ru-RU", { minimumFractionDigits: 2, maximumFractionDigits: 2 });

    return (
        <div className="stack">
            <h4>Итоги конкурса</h4>
            <Feedback error={results.error} />
            {results.data && (
                <div className="results-scroll">
                    <table className="results">
                        <thead>
                            <tr>
                                <th scope="col">Место</th>
                                <th scope="col">Работа</th>
                                <th scope="col">Актёрская игра</th>
                                <th scope="col">Синхронизация</th>
                                <th scope="col">Звук</th>
                                <th scope="col">Общая оценка</th>
                                <th scope="col">Голосов</th>
                            </tr>
                        </thead>
                        <tbody>
                            {results.data.map(item => (
                                <tr key={item.versionId}>
                                    <td>{item.rank ?? "—"}</td>
                                    <th scope="row">
                                        <Button
                                            aria-pressed={selected === item.versionId}
                                            onClick={() =>
                                                setSelected(selected === item.versionId ? null : item.versionId)
                                            }
                                        >
                                            {item.title}
                                        </Button>
                                    </th>
                                    {["acting", "timing", "sound", "average"].map(field => (
                                        <td key={field}>
                                            {item[field] !== null
                                                ? format.format(item[field])
                                                : field === "average"
                                                  ? "Нет оценок"
                                                  : "—"}
                                        </td>
                                    ))}
                                    <td>{item.votes}</td>
                                </tr>
                            ))}
                        </tbody>
                    </table>
                </div>
            )}
            {work && <Video media={work.video} />}
        </div>
    );
}
