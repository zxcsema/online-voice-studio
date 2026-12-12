import React, { useLayoutEffect, useRef, useState } from "react";
import { api } from "./api";
import { useScriptDraft } from "./scriptDraft";
import { maxScriptFileBytes, readScriptDocument, scriptLimits, scriptProblem } from "./scriptDocument";
import { asDate, Button, dateTime, Feedback, Field, localTime, Select, Submit, Text, useAction } from "./ui";
import "./script-import.css";

export function ScriptImport({ project, subject, source, characters, onUpdate, recommended }) {
    const action = useAction();
    const {
        draft,
        update: setDraft,
        replace: replaceDraft,
        restored,
        storageError,
    } = useScriptDraft(subject, project.id);
    const [fileError, setFileError] = useState("");
    const [result, setResult] = useState(null);
    const [reading, setReading] = useState(false);
    const selectedFile = useRef(null);
    const panel = useRef(null);
    const openedOnFirstSource = useRef(false);

    useLayoutEffect(() => {
        if ((!recommended && !restored) || openedOnFirstSource.current) return;
        panel.current.open = true;
        openedOnFirstSource.current = true;
    }, [recommended, restored]);

    async function load(event) {
        const file = event.currentTarget.files?.[0];
        event.currentTarget.value = "";
        if (!file) return;
        selectedFile.current = file;
        action.clearError();
        setReading(true);
        setResult(null);
        setFileError("");

        try {
            if (file.size > maxScriptFileBytes) throw new Error("Размер файла должен быть не больше 2 МиБ.");
            const script = readScriptDocument(await file.text());
            if (selectedFile.current === file) {
                replaceDraft({ fileName: file.name, revision: project.revision, script });
            }
        } catch (error) {
            if (selectedFile.current === file) setFileError(error.message);
        } finally {
            if (selectedFile.current === file) setReading(false);
        }
    }

    function change(group, index, update) {
        setDraft(current => ({
            ...current,
            script: {
                ...current.script,
                [group]: current.script[group].map((item, position) => (position === index ? update(item) : item)),
            },
        }));
    }

    function changeDeadline(dueAt) {
        setDraft(current => ({ ...current, script: { ...current.script, dueAt } }));
    }

    function submit(event) {
        event.preventDefault();
        if (problem || stale || reading) return;

        action.run(
            () =>
                api(`/workspace/projects/${project.id}/script/import`, {
                    method: "POST",
                    body: { projectRevision: draft.revision, script: draft.script },
                }),
            saved => {
                replaceDraft(null);
                setResult(saved);
                onUpdate();
            },
        );
    }

    const problem = draft ? scriptProblem(draft.script, source?.durationMs) : "";
    const stale = draft && draft.revision !== project.revision;
    const existingCharacters = new Map(characters.map(character => [character.name, character]));

    return (
        <details className="card project-anchor" id="project-import" ref={panel}>
            <summary>Импорт сценария</summary>
            <div className="script-import stack">
                <div className="script-import-source">
                    <Field
                        type="file"
                        label="Файл сценария JSON"
                        accept=".json,application/json"
                        disabled={action.busy}
                        onChange={load}
                    />
                    <a className="text-link" href="/script-template.json" download>
                        Скачать шаблон
                    </a>
                </div>
                <Feedback error={fileError || (draft && action.error)} />
                {result && (
                    <p className="feedback notice" role="status">
                        Добавлено сцен: {result.scenes}, персонажей: {result.charactersAdded}, реплик: {result.lines}.
                        {result.charactersReused > 0 && ` Взято из проекта персонажей: ${result.charactersReused}.`}
                    </p>
                )}
                {draft && (
                    <form className="script-review stack" onSubmit={submit}>
                        <div>
                            <h3>Предпросмотр сценария</h3>
                            <p className="muted">{draft.fileName}</p>
                        </div>
                        {restored && (
                            <p className="muted" role="status">
                                Черновик восстановлен.
                            </p>
                        )}
                        {storageError && (
                            <Feedback error="Черновик не помещается в хранилище вкладки. Сохраните сценарий перед обновлением страницы." />
                        )}
                        <fieldset disabled={action.busy} className="script-fields stack">
                            {draft.script.scenes.length > 0 && (
                                <DeadlineField
                                    label="Общий срок записи"
                                    value={draft.script.dueAt}
                                    onChange={changeDeadline}
                                    hint="Применяется к сценам без своего срока."
                                />
                            )}
                            {draft.script.characters.length > 0 && (
                                <details open={draft.script.characters.length <= 4 || undefined}>
                                    <summary>Персонажи ({draft.script.characters.length})</summary>
                                    <div className="inner-grid">
                                        {draft.script.characters.map((character, index) => {
                                            const existing = existingCharacters.get(character.name.trim());
                                            const update = values =>
                                                change("characters", index, item => ({ ...item, ...values }));
                                            return (
                                                <div className="candidate stack" key={character.key}>
                                                    <Field
                                                        label="Имя персонажа"
                                                        value={character.name}
                                                        maxLength={scriptLimits.characterName}
                                                        required
                                                        onChange={event => update({ name: event.target.value })}
                                                    />
                                                    {existing ? (
                                                        <p className="muted">Персонаж из проекта</p>
                                                    ) : (
                                                        <Text
                                                            label="Описание персонажа"
                                                            rows={2}
                                                            value={character.description}
                                                            maxLength={scriptLimits.characterDescription}
                                                            onChange={event =>
                                                                update({ description: event.target.value })
                                                            }
                                                        />
                                                    )}
                                                </div>
                                            );
                                        })}
                                    </div>
                                </details>
                            )}
                            {draft.script.scenes.map((scene, index) => (
                                <SceneReview
                                    key={index}
                                    scene={scene}
                                    index={index}
                                    characters={draft.script.characters}
                                    scriptDeadline={draft.script.dueAt}
                                    update={update => change("scenes", index, update)}
                                />
                            ))}
                        </fieldset>
                        {problem && (
                            <p className="muted" role="status">
                                {problem}
                            </p>
                        )}
                        {stale && <p className="muted">Проект изменился с момента открытия файла.</p>}
                        <div className="actions">
                            {stale && (
                                <Button
                                    disabled={action.busy}
                                    onClick={() => setDraft(current => ({ ...current, revision: project.revision }))}
                                >
                                    Сверить с текущим проектом
                                </Button>
                            )}
                            <Submit disabled={action.busy || reading || Boolean(problem) || stale}>
                                {action.busy ? "Сохраняем…" : "Сохранить сценарий"}
                            </Submit>
                            <Button
                                variant="quiet"
                                disabled={action.busy || reading}
                                onClick={() => replaceDraft(null)}
                            >
                                Отменить
                            </Button>
                        </div>
                    </form>
                )}
            </div>
        </details>
    );
}

function SceneReview({ scene, index, characters, scriptDeadline, update }) {
    const [expanded, setExpanded] = useState(index === 0);
    const sceneDeadline = scene.dueAt ?? scriptDeadline;

    function setScene(fields) {
        update(current => ({ ...current, ...fields }));
    }

    function setLine(index, fields) {
        update(current => ({
            ...current,
            lines: current.lines.map((item, position) => (position === index ? { ...item, ...fields } : item)),
        }));
    }

    return (
        <details className="candidate" open={expanded} onToggle={event => setExpanded(event.currentTarget.open)}>
            <summary>
                {scene.name || `Сцена ${index + 1}`} · реплик {scene.lines.length}
                {sceneDeadline && ` · до ${dateTime(sceneDeadline)}`}
            </summary>
            {expanded && (
                <div className="stack">
                    <Field
                        label="Название сцены"
                        value={scene.name}
                        maxLength={scriptLimits.sceneName}
                        required
                        onChange={event => setScene({ name: event.target.value })}
                    />
                    <IntervalFields item={scene} update={setScene} />
                    <DeadlineField
                        label="Свой срок сцены"
                        value={scene.dueAt}
                        onChange={dueAt => setScene({ dueAt })}
                        hint={!scene.dueAt && scriptDeadline && `Общий срок · до ${dateTime(scriptDeadline)}`}
                    />
                    {scene.lines.map((line, index) => (
                        <div className="script-line stack" key={index}>
                            <Text
                                label={`Текст реплики ${index + 1}`}
                                rows={2}
                                value={line.text}
                                maxLength={scriptLimits.lineText}
                                required
                                onChange={event => setLine(index, { text: event.target.value })}
                            />
                            <Select
                                label="Персонаж"
                                required
                                value={characters.some(item => item.key === line.character) ? line.character : ""}
                                onChange={event => setLine(index, { character: event.target.value })}
                            >
                                <option value="" disabled>
                                    Выберите персонажа
                                </option>
                                {characters.map(character => (
                                    <option value={character.key} key={character.key}>
                                        {character.name || character.key}
                                    </option>
                                ))}
                            </Select>
                            <IntervalFields item={line} update={fields => setLine(index, fields)} />
                            <div className="field-grid script-line-options">
                                <DeadlineField
                                    label="Свой срок реплики"
                                    value={line.dueAt}
                                    onChange={dueAt => setLine(index, { dueAt })}
                                    hint={!line.dueAt && sceneDeadline && `Срок сцены · до ${dateTime(sceneDeadline)}`}
                                />
                                <label className="check">
                                    <input
                                        type="checkbox"
                                        checked={line.required}
                                        onChange={event => setLine(index, { required: event.target.checked })}
                                    />
                                    Обязательная реплика
                                </label>
                            </div>
                        </div>
                    ))}
                </div>
            )}
        </details>
    );
}

function DeadlineField({ label, value, onChange, hint }) {
    return (
        <div>
            <Field
                type="datetime-local"
                label={label}
                value={localTime(value)}
                onChange={event => onChange(asDate(event.target.value))}
            />
            {hint && <small className="muted">{hint}</small>}
        </div>
    );
}

function IntervalFields({ item, update }) {
    return (
        <div className="field-grid">
            <Field
                label="Начало (мс)"
                type="number"
                min="0"
                required
                value={item.startMs ?? ""}
                onChange={event => update({ startMs: event.target.value === "" ? null : Number(event.target.value) })}
            />
            <Field
                label="Конец (мс)"
                type="number"
                min="1"
                required
                value={item.endMs ?? ""}
                onChange={event => update({ endMs: event.target.value === "" ? null : Number(event.target.value) })}
            />
        </div>
    );
}
