import React from "react";
import { recordingStates } from "./recording";
import { Button, Field, Select } from "./ui";

export const emptyScriptFilters = { text: "", scene: "", character: "", recording: "" };

export function filterScript(lines, filters, openLineId) {
    const text = filters.text.trim().toLocaleLowerCase("ru");
    const filtered = Boolean(text || filters.scene || filters.character || filters.recording);
    let matched = 0;
    let pinned = false;
    const byScene = new Map();

    for (const line of lines) {
        const matches =
            (!text || line.text.toLocaleLowerCase("ru").includes(text)) &&
            (!filters.scene || line.sceneId === filters.scene) &&
            (!filters.character || line.characterId === filters.character) &&
            (!filters.recording || line.recording === filters.recording);

        if (matches) matched += 1;
        if (!matches && line.id !== openLineId) continue;
        if (!matches) pinned = true;
        if (!byScene.has(line.sceneId)) byScene.set(line.sceneId, []);
        byScene.get(line.sceneId).push(line);
    }

    return { byScene, filtered, matched, pinned };
}

export function ScriptFilters({ filters, scenes, characters, result, onChange }) {
    const set = key => event => onChange({ ...filters, [key]: event.target.value });

    return (
        <section className="card stack" aria-label="Фильтры реплик">
            <Field type="search" label="Поиск по репликам" value={filters.text} onChange={set("text")} />
            <div className="field-grid">
                <Select label="Сцена" value={filters.scene} onChange={set("scene")}>
                    <option value="">Все сцены</option>
                    {scenes.map(scene => (
                        <option value={scene.id} key={scene.id}>
                            {scene.name}
                        </option>
                    ))}
                </Select>
                <Select label="Персонаж" value={filters.character} onChange={set("character")}>
                    <option value="">Все персонажи</option>
                    {characters.map(character => (
                        <option value={character.id} key={character.id}>
                            {character.name}
                        </option>
                    ))}
                </Select>
                <Select label="Статус записи" value={filters.recording} onChange={set("recording")}>
                    <option value="">Все статусы</option>
                    {Object.entries(recordingStates).map(([value, label]) => (
                        <option value={value} key={value}>
                            {label}
                        </option>
                    ))}
                </Select>
            </div>
            {result.filtered && (
                <div className="actions">
                    <p className="muted" role="status">
                        {result.matched ? `Найдено реплик: ${result.matched}.` : "Подходящих реплик нет."}
                        {result.pinned && " Открытая реплика остаётся видимой."}
                    </p>
                    <Button onClick={() => onChange(emptyScriptFilters)}>Сбросить фильтры</Button>
                </div>
            )}
        </section>
    );
}
