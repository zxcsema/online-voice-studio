import { setMaxListeners } from "node:events";
import { readFileSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { setTimeout as sleep } from "node:timers/promises";

const config = JSON.parse(readFileSync(0, "utf8"));
const stop = new AbortController();
const { signal } = stop;
setMaxListeners(0, signal);
const voteBody = (score) => ({ actingScore: score, timingScore: score, soundScore: score });
const RUN_TIMEOUT_MS = 220_000;

function random(initial) {
    let seed = initial | 0;
    return () => {
        seed = (Math.imul(seed, 1664525) + 1013904223) | 0;
        return (seed >>> 0) / 2 ** 32;
    };
}

async function pause(ms) {
    await sleep(ms, undefined, { signal }).catch((error) => {
        if (error.name !== "AbortError") throw error;
    });
}

function sample(stats, name, elapsed, status, bytes = 0) {
    const group = stats[name] ??= { times: [], statuses: {}, bytes: 0 };
    group.times.push(elapsed);
    group.statuses[status] = (group.statuses[status] ?? 0) + 1;
    group.bytes += bytes;
}

function describe(values) {
    const sorted = [...values].sort((a, b) => a - b);
    const percentile = (p) => sorted.length === 0 ? null : rounded(sorted[Math.ceil(sorted.length * p) - 1]);
    return { count: sorted.length, p50: percentile(0.5), p95: percentile(0.95), p99: percentile(0.99) };
}

function rounded(value) {
    return Math.round(value * 10) / 10;
}

async function request(stats, name, url, { token, method = "GET", body, segment = false } = {}) {
    const started = performance.now();
    const headers = {};
    if (token) headers.Authorization = "Bearer " + token;
    if (body) headers["Content-Type"] = "application/json";
    try {
        const response = await fetch(url, {
            method, headers, body: body && JSON.stringify(body),
            signal: AbortSignal.any([signal, AbortSignal.timeout(7500)]),
        });
        let data;
        let bytes = 0;
        if (segment && response.ok) {
            for await (const chunk of response.body) bytes += chunk.byteLength;
        } else {
            data = await response.text();
        }
        sample(stats, name, performance.now() - started, response.status, bytes);
        return { status: response.status, data };
    } catch (error) {
        if (!signal.aborted) sample(stats, name, performance.now() - started, error.name);
        return { status: 0 };
    }
}

function endpoint(stream, route) {
    return `${config.base}/api/public/premieres/${stream.id}/${route}`;
}

async function listen(viewer, refresh) {
    const { stream } = viewer;
    while (!signal.aborted && !viewer.finished) {
        const reconnect = viewer.sseConnections > 0;
        const started = performance.now();
        let connected = false;
        try {
            const response = await fetch(endpoint(stream, "events"), {
                headers: { Accept: "text/event-stream" },
                signal: AbortSignal.any([signal, viewer.end.signal, AbortSignal.timeout(58_000)]),
            });
            sample(stream.http, "sseConnect", performance.now() - started, response.status);
            if (!response.ok) {
                await response.body?.cancel();
            } else {
                connected = true;
                viewer.sseConnections++;
                stream.sse++;
                if (reconnect) stream.sseReconnectMs.push(performance.now() - viewer.lastDisconnect);
                updateOverlap();
                refresh();
                const decoder = new TextDecoder();
                let pending = "";
                for await (const chunk of response.body) {
                    pending += decoder.decode(chunk, { stream: true });
                    const frames = pending.replaceAll("\r\n", "\n").split("\n\n");
                    pending = frames.pop();
                    for (const frame of frames) {
                        if (frame.startsWith("event:refresh") || frame.startsWith("event: refresh")) refresh();
                    }
                }
            }
        } catch (error) {
            if (!connected && !viewer.finished && !signal.aborted) {
                sample(stream.http, "sseConnect", performance.now() - started, error.name);
            }
        } finally {
            if (connected) {
                stream.sse--;
                viewer.lastDisconnect = performance.now();
            }
        }
        if (!viewer.finished && !signal.aborted) await pause(3000);
    }
}

async function media(viewer) {
    const { stream } = viewer;
    let next = null;
    while (!signal.aborted) {
        if (!viewer.playlist) {
            if (viewer.finished) return;
            await pause(250);
            continue;
        }
        const manifest = await request(stream.http, "playlist", viewer.playlist);
        if (manifest.status === 200 && manifest.data.startsWith("#EXTM3U")) {
            const files = manifest.data.split(/\r?\n/).filter((line) => /^\d+\.ts$/.test(line));
            const number = (uri) => Number.parseInt(uri, 10);
            if (files.length) {
                const first = number(files[0]);
                next ??= Math.max(first, number(files.at(-1)) - 1);
                if (first > next) stream.skippedSegments += first - next;
                for (const file of files.filter((uri) => number(uri) >= next)) {
                    const url = new URL(file, viewer.playlist);
                    const { status } = await request(stream.http, "segment", url, { segment: true });
                    if (status !== 200) {
                        const retry = await request(stream.http, "segment", url, { segment: true });
                        if (retry.status !== 200) stream.skippedSegments++;
                    } else if (!viewer.playbackStarted) {
                        viewer.playbackStarted = true;
                        stream.mediaViewers++;
                        stream.firstSegmentMs.push(Date.now() - config.startMs);
                        stream.peakMediaViewers = Math.max(stream.peakMediaViewers, stream.mediaViewers);
                    }
                    next = number(file) + 1;
                }
            }
            if (manifest.data.includes("#EXT-X-ENDLIST")) return;
        }
        if (viewer.finished && ++viewer.finalPolls >= 3) return;
        await pause(2000);
    }
}

async function vote(viewer, state) {
    const { stream, token } = viewer;
    const index = stream.versions.indexOf(state.window.id);
    if (index < 0) return;
    const opened = Date.now();
    stream.windowDelayMs.push(opened - Date.parse(state.window.opensAt));
    if (!token) return;

    const url = `${config.base}/api/windows/${state.window.id}/vote`;
    await request(stream.http, "voteRead", url, { token });
    const offset = index === 0 ? 3000 + 27_000 * viewer.random() : 2000 * viewer.random();
    await pause(Math.max(0, opened + offset - Date.now()));
    if (signal.aborted) return;
    const raw = index === 0 ? 1 + viewer.index % 2 : 4 + viewer.index % 2;
    const name = index === 0 ? "voteRegular" : "voteBurst";
    stream.voteTimes[index].push(Date.now());
    const put = await request(stream.http, name, url, { token, method: "PUT", body: voteBody(raw) });
    if (put.status === 200) stream.accepted[index]++;
    else return;
    let expected = raw;
    if (index === 0 && viewer.index % 5 === 0) {
        await pause(4000);
        const changed = await request(stream.http, "voteUpdate", url, { token, method: "PUT", body: voteBody(3) });
        if (changed.status === 200) {
            expected = 3;
            stream.updated++;
        }
    }
    const saved = await request(stream.http, "voteRead", url, { token });
    if (saved.status === 200 && Object.values(JSON.parse(saved.data)).every((score) => score === expected)) {
        stream.confirmed[index]++;
    }
    await viewer.refresh();
}

async function notifications(viewer) {
    while (!signal.aborted && !viewer.finished) {
        await request(viewer.stream.http, "notifications", config.base + "/api/notifications/unread", {
            token: viewer.token,
        });
        await pause(4000);
    }
}

async function watch(stream, index) {
    const viewer = {
        stream, index, token: stream.tokens[index], random: random(config.seed + index + 1009 * stream.number),
        end: new AbortController(), finished: false, finalPolls: 0, sseConnections: 0,
    };
    const windows = new Set();
    const tasks = [];
    let fetching;
    let refreshPending = false;
    viewer.refresh = async () => {
        if (viewer.finished || signal.aborted) return;
        if (fetching) {
            refreshPending = true;
            return fetching;
        }
        fetching = (async () => {
            do {
                refreshPending = false;
                const response = await request(stream.http, "state", endpoint(stream, "state"));
                if (response.status !== 200) continue;
                const state = JSON.parse(response.data);
                if (state.playlist) viewer.playlist = state.playlist;
                if (state.status === "RUNNING" && !stream.detectedStart) {
                    stream.detectedStart = Date.now();
                    console.log(`Эфир ${stream.number} начался, SSE ${stream.sse}/${config.viewers}`);
                }
                if (state.status === "FINISHED" || state.status === "CANCELLED") {
                    viewer.finished = true;
                    viewer.end.abort();
                    if (state.status === "FINISHED") stream.finished++;
                    continue;
                }
                if (state.window?.closesAt && !windows.has(state.window.id)) {
                    windows.add(state.window.id);
                    tasks.push(vote(viewer, state));
                }
            } while (refreshPending && !viewer.finished && !signal.aborted);
        })();
        try {
            await fetching;
        } finally {
            fetching = null;
        }
    };
    await pause(viewer.random() * 3000);
    const background = [listen(viewer, viewer.refresh), media(viewer)];
    if (viewer.token) background.push(notifications(viewer));
    while (!viewer.finished && !signal.aborted) {
        await viewer.refresh();
        await pause(5000);
    }
    await Promise.all([...background, ...tasks]);
}

const streams = config.streams.map((item, index) => ({
    ...item, number: index + 1, sse: 0, mediaViewers: 0, peakMediaViewers: 0, finished: 0, skippedSegments: 0,
    accepted: [0, 0], confirmed: [0, 0], voteTimes: [[], []], updated: 0, http: {},
    windowDelayMs: [], sseReconnectMs: [], firstSegmentMs: [],
}));
let peakJointSse = 0;
let simultaneousFullSse = false;
function updateOverlap() {
    peakJointSse = Math.max(peakJointSse, streams[0].sse + streams[1].sse);
    simultaneousFullSse ||= streams.every((stream) => stream.sse === config.viewers);
}

const memory = [];
const sampling = setInterval(() => memory.push(process.memoryUsage.rss()), 2000);
const timeout = setTimeout(() => stop.abort(), RUN_TIMEOUT_MS);
let aborted;
try {
    await Promise.all(streams.flatMap((stream) =>
        Array.from({ length: config.viewers }, (_, index) => watch(stream, index))));
    aborted = signal.aborted;
} finally {
    clearTimeout(timeout);
    clearInterval(sampling);
}
const results = [];
for (const stream of streams) {
    const voterCount = stream.tokens.length;
    const versionsUrl = `${config.base}/api/windows/${stream.versions[1]}/vote`;
    const late = await request(stream.http, "lateVote", versionsUrl, {
        token: stream.tokens[0], method: "PUT", body: voteBody(5),
    });
    const response = await request(stream.http, "results", endpoint(stream, "results"));
    const rows = response.status === 200 ? JSON.parse(response.data) : [];
    const expected = stream.versions.map((versionId, index) => {
        const scores = Array.from({ length: voterCount }, (_, i) =>
            index === 0 ? (i % 5 === 0 ? 3 : 1 + i % 2) : 4 + i % 2);
        return { versionId, votes: voterCount, rank: 2 - index,
            score: Math.round((scores.reduce((sum, score) => sum + score, 0) * 100) / voterCount) / 100 };
    });
    const correctResults = expected.every((entry) => rows.some((row) =>
        row.versionId === entry.versionId && row.votes === entry.votes && row.rank === entry.rank &&
        [row.acting, row.timing, row.sound, row.average].every((value) => value === entry.score)));
    const http = Object.fromEntries(Object.entries(stream.http).map(([name, group]) =>
        [name, { ...describe(group.times), status: group.statuses, bytes: group.bytes }]));
    const mediaSuccess = (http.segment?.status[200] ?? 0) / (http.segment?.count || 1);
    const checks = {
        allWatched: stream.peakMediaViewers === config.viewers && stream.finished === config.viewers,
        segments: mediaSuccess >= 0.999 && http.segment?.p95 <= 1000 && stream.skippedSegments === 0,
        regularVote: stream.accepted[0] === voterCount && stream.confirmed[0] === voterCount && http.voteRegular?.p95 <= 500,
        burstVote: stream.accepted[1] === voterCount && stream.confirmed[1] === voterCount && http.voteBurst?.p95 <= 1000,
        replacements: stream.updated === Math.ceil(voterCount / 5),
        lateRejected: late.status === 409 && JSON.parse(late.data).code === "WINDOW_CLOSED",
        correctResults,
    };
    results.push({
        number: stream.number, id: stream.id, voters: voterCount, http, checks, expected, results: rows.map(
            ({versionId, votes, rank, acting, timing, sound, average}) =>
            ({versionId, votes, rank, acting, timing, sound, average})),
        mediaSuccess, mediaViewers: stream.peakMediaViewers, finishedViewers: stream.finished,
        accepted: stream.accepted, confirmed: stream.confirmed, updated: stream.updated,
        skippedSegments: stream.skippedSegments, startDetectedAt: stream.detectedStart,
        firstSegmentAfterScheduledStartMs: describe(stream.firstSegmentMs),
        ratingWindowNoticeMs: describe(stream.windowDelayMs), sseReconnectMs: describe(stream.sseReconnectMs),
        voteBurstSpanMs: stream.voteTimes[1].length ? Math.max(...stream.voteTimes[1]) - Math.min(...stream.voteTimes[1]) : null,
        voteBurstStartMs: stream.voteTimes[1].length ? Math.min(...stream.voteTimes[1]) : null,
    });
}
const passed = !aborted && simultaneousFullSse && results.every((result) => Object.values(result.checks).every(Boolean));
const report = {
    passed, aborted, seed: config.seed, viewersPerStream: config.viewers, peakJointSse, simultaneousFullSse,
    scheduledStart: new Date(config.startMs).toISOString(),
    generator: { node: process.version, maxObservedRssBytes: Math.max(0, ...memory), cpu: process.cpuUsage() },
    streams: results,
};
writeFileSync(join(config.output, "summary.json"), JSON.stringify(report, null, 2) + "\n");
for (const result of results) console.log(`Эфир ${result.number}: сегменты ${result.http.segment?.count ?? 0}, оценки ${result.accepted.join("/")}`);
console.log(`Критерии: ${passed ? "выполнены" : "есть отклонения"}`);
process.exitCode = passed ? 0 : 1;
