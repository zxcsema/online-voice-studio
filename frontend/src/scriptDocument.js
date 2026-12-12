const maxCharacters = 100;
const maxScenes = 100;
const maxLines = 500;
export const maxScriptFileBytes = 2 * 1024 * 1024;
export const scriptLimits = { characterName: 100, characterDescription: 2000, sceneName: 160, lineText: 4000 };

function object(value, allowed, path) {
    if (!value || typeof value !== "object" || Array.isArray(value)) {
        throw new Error(`${path}: ожидается объект.`);
    }
    const unknown = Object.keys(value).find(key => !allowed.includes(key));
    if (unknown) throw new Error(`${path}: неизвестное поле «${unknown}».`);
    return value;
}

function list(value, limit, path) {
    if (!Array.isArray(value)) throw new Error(`${path}: ожидается список.`);
    if (value.length > limit) throw new Error(`${path}: допустимо не более ${limit} элементов.`);
    return value;
}

function string(value, path) {
    if (typeof value !== "string") throw new Error(`${path}: ожидается текст.`);
    return value;
}

function key(value, path) {
    if (typeof value !== "string" || !/^[a-zA-Z0-9_-]{1,40}$/.test(value)) {
        throw new Error(`${path}: используйте до 40 латинских букв, цифр, дефисов или подчёркиваний.`);
    }
    return value;
}

function deadline(value, path) {
    if (value === null || value === undefined) return null;
    if (typeof value !== "string" || !/T.*(?:Z|[+-]\d{2}:\d{2})$/.test(value) || !Number.isFinite(Date.parse(value))) {
        throw new Error(`${path}: укажите дату ISO 8601 с часовым поясом.`);
    }
    return value;
}

export function readScriptDocument(text, { draft = false } = {}) {
    let parsed;
    try {
        parsed = JSON.parse(text.replace(/^\uFEFF/, ""));
    } catch {
        throw new Error("Не удалось прочитать JSON. Сверьте структуру файла с шаблоном.");
    }

    function time(value, path) {
        if (draft && value === null) return null;
        if (!Number.isSafeInteger(value)) throw new Error(`${path}: ожидается целое число миллисекунд.`);
        return value;
    }

    const value = object(parsed, ["dueAt", "characters", "scenes"], "Сценарий");
    const dueAt = deadline(value.dueAt, "Общий срок записи");
    const characters = list(value.characters ?? [], maxCharacters, "Персонажи").map((item, index) => {
        const path = `Персонаж ${index + 1}`;
        const character = object(item, ["key", "name", "description"], path);
        return {
            key: key(character.key, path + ", ключ"),
            name: string(character.name, path + ", имя"),
            description: string(character.description ?? "", path + ", описание"),
        };
    });
    if (new Set(characters.map(character => character.key)).size !== characters.length) {
        throw new Error("Ключи персонажей должны быть уникальными.");
    }

    let linesRead = 0;
    const scenes = list(value.scenes ?? [], maxScenes, "Сцены").map((item, index) => {
        const path = `Сцена ${index + 1}`;
        const scene = object(item, ["name", "startMs", "endMs", "dueAt", "lines"], path);
        const lines = list(scene.lines ?? [], maxLines, path + ", реплики");
        linesRead += lines.length;
        if (linesRead > maxLines) throw new Error(`В одном файле допустимо не более ${maxLines} реплик.`);
        return {
            name: string(scene.name, path + ", название"),
            startMs: time(scene.startMs, path + ", начало"),
            endMs: time(scene.endMs, path + ", конец"),
            dueAt: deadline(scene.dueAt, path + ", срок"),
            lines: lines.map((item, index) => {
                const linePath = `${path}, реплика ${index + 1}`;
                const line = object(item, ["character", "text", "startMs", "endMs", "required", "dueAt"], linePath);
                const required = line.required ?? true;
                if (typeof required !== "boolean") throw new Error(`${linePath}: required должно быть true или false.`);
                return {
                    character: key(line.character, linePath + ", персонаж"),
                    text: string(line.text, linePath + ", текст"),
                    startMs: time(line.startMs, linePath + ", начало"),
                    endMs: time(line.endMs, linePath + ", конец"),
                    required,
                    dueAt: deadline(line.dueAt, linePath + ", срок"),
                };
            }),
        };
    });

    if (!characters.length && !scenes.length) throw new Error("В файле нет сцен и персонажей.");
    return { dueAt, characters, scenes };
}

export function scriptProblem(script, durationMs) {
    const names = script.characters.map(character => character.name.trim());
    if (names.some(name => !name)) return "Укажите имена всех персонажей.";
    if (new Set(names).size !== names.length) return "Имена персонажей в файле должны быть уникальными.";
    for (const character of script.characters) {
        const label = `Персонаж «${character.name}»`;
        if (character.name.length > scriptLimits.characterName) return `${label}: сократите имя.`;
        if (character.description.length > scriptLimits.characterDescription) return `${label}: сократите описание.`;
    }
    if (script.scenes.length && durationMs == null) return "Чтобы сохранить сцены, сначала загрузите исходное видео.";

    const keys = new Set(script.characters.map(character => character.key));
    for (const [index, scene] of script.scenes.entries()) {
        const label = `Сцена ${index + 1}`;
        if (!scene.name.trim()) return `${label}: укажите название.`;
        if (scene.name.length > scriptLimits.sceneName) return `${label}: сократите название.`;
        if (!validInterval(scene, 0, durationMs)) return `${label}: интервал должен помещаться в исходное видео.`;
        for (const [lineIndex, line] of scene.lines.entries()) {
            const prefix = `${label}, реплика ${lineIndex + 1}`;
            if (!line.text.trim()) return `${prefix}: введите текст.`;
            if (line.text.length > scriptLimits.lineText) return `${prefix}: сократите текст.`;
            if (!keys.has(line.character)) return `${prefix}: выберите персонажа из списка.`;
            if (!validInterval(line, scene.startMs, scene.endMs))
                return `${prefix}: реплика должна помещаться в сцену.`;
        }
    }
    return "";
}

function validInterval({ startMs, endMs }, minimum, maximum) {
    return (
        Number.isSafeInteger(startMs) &&
        Number.isSafeInteger(endMs) &&
        minimum <= startMs &&
        startMs < endMs &&
        endMs <= maximum
    );
}
