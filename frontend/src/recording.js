export const recordingStates = {
    TO_RECORD: "Нужно записать",
    DRAFT: "Черновик дубля",
    SUBMITTED: "На проверке",
    RETURNED: "Нужно перезаписать",
    ACCEPTED: "Принято, ждёт выбора",
    READY: "Дубль выбран",
};

export function needsRecording(item) {
    return ["TO_RECORD", "DRAFT", "RETURNED"].includes(item.recording);
}

export function overdueRecording(item) {
    return Boolean(needsRecording(item) && item.dueAt && Date.parse(item.dueAt) < Date.now());
}

export function byRecordingDeadline(first, second) {
    const due = item => (item.dueAt ? Date.parse(item.dueAt) : Infinity);
    return due(first) - due(second) || 0;
}
