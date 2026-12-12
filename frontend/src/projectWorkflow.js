import { byRecordingDeadline, needsRecording } from "./recording";

export function buildPending(build) {
    return ["ACCEPTED", "QUEUED", "PROCESSING"].includes(build.status);
}

export function buildIsCurrent(build, projectRevision) {
    return build.current && build.revision >= projectRevision;
}

export function missingRequiredLines(lines) {
    return lines.filter(line => line.required && !line.selectedTakeId);
}

export function nextProjectAction({ project, scenes, characters, lines, members }, builds, releases) {
    const { id, owner, engineer, sourceId, contestId } = project;
    const script = { project: id, section: "script" };
    const production = { project: id, section: "builds" };
    const step = (text, label, route, anchor) => ({ text, label, route, anchor });

    if (project.published) {
        return owner
            ? step("Проект опубликован.", "К выпуску", production, "project-releases")
            : step("Проект опубликован.");
    }

    const assigned = lines.filter(line => line.assigned);
    const next = assigned.filter(needsRecording).sort(byRecordingDeadline)[0];
    if (!owner && next) return step("Есть реплика, которую нужно записать.", "К записи", { ...script, line: next.id });
    if (!owner && !engineer) {
        if (assigned.some(line => !line.selectedTakeId)) return step("Дубли переданы режиссёру.");
        return step(assigned.length ? "Все ваши реплики готовы." : "Назначенных вам реплик пока нет.");
    }

    if (!sourceId) {
        return owner
            ? step("Для работы нужен исходный ролик.", "Загрузить видео", script, "project-source")
            : step("Режиссёр ещё загружает исходный ролик.");
    }
    if (owner && !lines.length) {
        if (!scenes.length || !characters.length) {
            return step(
                "Добавьте сцены и реплики исходного ролика.",
                "Импортировать сценарий",
                script,
                "project-import",
            );
        }
        return step("Добавьте первую реплику.", "Добавить реплику", script, "project-new-line");
    }

    const missing = missingRequiredLines(lines);
    if (owner) {
        const review = missing.find(line => line.recording === "SUBMITTED" || line.recording === "ACCEPTED");
        if (review) return step("Дубль ждёт проверки или выбора.", "Открыть дубль", { ...script, line: review.id });
    }
    if (missing.length) {
        const text = `Обязательных реплик без выбранного дубля — ${missing.length}.`;
        const unassigned = missing.some(line => !members.some(member => member.characterId === line.characterId));
        if (owner && unassigned) return step(text, "Назначить актёров", { project: id, section: "team" });
        return step(text, "Открыть сценарий", { ...script, line: missing[0].id });
    }

    if (!builds.data) return step("Материалы готовы к сведению.", "Открыть сборки", production, "project-builds");

    const current = builds.data.filter(
        build => !build.preview && buildIsCurrent(build, project.revision) && build.requestedByEngineer,
    );
    const approved = current.filter(build => build.status === "READY" && build.decision === "APPROVED");
    if (approved.length && !owner)
        return step(
            "Сборка утверждена режиссёром.",
            "Посмотреть сборку",
            { ...production, build: approved[0].id },
            `build-${approved[0].id}`,
        );
    if (approved.length && owner) {
        if (contestId)
            return step("Сборка утверждена. Можно подать её на конкурс.", "К заявке", {
                contest: contestId,
                entryProject: id,
                build: approved[0].id,
            });
        if (!releases.data)
            return step(
                "Сборка утверждена.",
                "Открыть сборку",
                { ...production, build: approved[0].id },
                `build-${approved[0].id}`,
            );

        if (releases.data.length === 0) {
            const candidate = approved[0];
            return step(
                "Сборка готова к публикации.",
                "Опубликовать выпуск",
                { ...production, build: candidate.id },
                `publish-${candidate.id}`,
            );
        }
    }

    const ready = current.find(build => build.status === "READY" && build.decision !== "RETURNED");
    if (ready)
        return step(
            owner ? "Сборка готова к проверке." : "Сборка готова и ждёт проверки режиссёра.",
            "Посмотреть сборку",
            { ...production, build: ready.id },
            `build-${ready.id}`,
        );

    const processing = current.find(buildPending);
    if (processing)
        return step(
            `Сборка в работе · ${processing.progress}%.`,
            "Следить за сборкой",
            {
                ...production,
                build: processing.id,
            },
            `build-${processing.id}`,
        );

    if (engineer) {
        const returned = current.find(build => build.decision === "RETURNED");
        if (returned) {
            return step(
                "Режиссёр вернул сборку. Проверьте замечание и запустите новую.",
                "Посмотреть замечание",
                { ...production, build: returned.id },
                `build-${returned.id}`,
            );
        }
        return step("Материалы готовы к сведению и сборке.", "Открыть сборки", production, "project-builds");
    }

    const hasEngineer = members.some(member => member.characterId == null && member.subject !== project.ownerSubject);
    if (!hasEngineer) {
        return step(
            "Пригласите звукорежиссёра, чтобы он свёл дорожки и запустил сборку.",
            "Пригласить звукорежиссёра",
            { project: id, section: "team" },
            "project-invite",
        );
    }

    return step("Материалы готовы. Сборку запускает звукорежиссёр.", "Открыть сборки", production, "project-builds");
}
