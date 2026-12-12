"""Prepare two local premieres and run the HTTP/SSE experiment."""
import argparse
import base64
from concurrent.futures import ThreadPoolExecutor
from hashlib import sha256
from html.parser import HTMLParser
from http.cookiejar import CookieJar, DefaultCookiePolicy
import json
import os
from pathlib import Path
import re
import secrets
import subprocess
import tempfile
import threading
import time
from urllib.error import HTTPError
from urllib.parse import parse_qs, urlencode, urlsplit
from urllib.request import HTTPCookieProcessor, Request, build_opener, urlopen
from uuid import UUID, uuid4

ROOT = Path(__file__).resolve().parents[2]
FRONTEND = "http://localhost:5173"
VIDEO_SECONDS = 30
RATING_SECONDS = 45
CACHE = Path.home() / ".cache" / "ovs-premiere-load"


def postgres(sql):
    return subprocess.run(
        ["docker", "compose", "exec", "-T", "postgres", "psql", "-U", "studio",
         "-d", "studio", "-At", "-v", "ON_ERROR_STOP=1"],
        input=sql, text=True, stdout=subprocess.PIPE, cwd=ROOT, timeout=15, check=True,
    ).stdout.strip()


def api(path, data=None):
    request = Request(FRONTEND + "/api" + path,
                      data=None if data is None else json.dumps(data).encode(),
                      headers={"Content-Type": "application/json"})
    with urlopen(request, timeout=20) as response:
        return json.load(response)


class LoginForm(HTMLParser):
    def __init__(self, markup):
        super().__init__()
        self.action = None
        self.fields = {}
        self.errors = []
        self.error = False
        self.feed(markup)

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == "form" and attrs.get("id") in {"kc-register-form", "kc-form-login"}:
            self.action = attrs["action"]
        if tag == "input" and attrs.get("name"):
            self.fields[attrs["name"]] = attrs.get("type")
        if (tag == "span" and "error" in attrs.get("id", "")) or (tag == "p" and attrs.get("class") == "instruction"):
            self.error = True

    def handle_data(self, data):
        if self.error and data.strip():
            self.errors.append(data.strip())

    def handle_endtag(self, tag):
        if tag in {"span", "p"}:
            self.error = False


def authorize(config, username, password, register):
    # Browsers accept Secure cookies on HTTP localhost. Match that behavior for this local realm.
    cookies = CookieJar(DefaultCookiePolicy(secure_protocols=("https", "http")))
    opener = build_opener(HTTPCookieProcessor(cookies))
    state = secrets.token_hex(16)
    params = {
        "client_id": config["client_id"], "redirect_uri": config["redirect_uri"],
        "response_type": "code", "scope": "openid profile email", "state": state,
    }
    if register:
        params["prompt"] = "create"
    with opener.open(config["authorization_url"] + "?" + urlencode(params), timeout=20) as page:
        form = LoginForm(page.read().decode())
        referer = page.url
    if not form.action or urlsplit(form.action).hostname not in {"localhost", "127.0.0.1"}:
        raise RuntimeError("Локальная форма Keycloak недоступна")
    fields = {"username": username, "password": password}
    if register:
        fields.update(firstName="Load", lastName="Viewer", email=username + "@example.test")
        fields["password-confirm"] = password
    target = urlsplit(form.action)
    submission = Request(form.action, urlencode(fields).encode(),
                         headers={"Referer": referer, "Origin": f"{target.scheme}://{target.netloc}"})
    try:
        with opener.open(submission, timeout=20) as response:
            args = parse_qs(urlsplit(response.url).query)
            if register and "code" not in args:
                failure = LoginForm(response.read().decode())
                raise RuntimeError(f"Регистрация Keycloak: форма {list(form.fields)}, "
                                   f"ответ {urlsplit(response.url).path}, ошибки {failure.errors}")
    except HTTPError as error:
        if error.code in {400, 401}:
            if register:
                failure = LoginForm(error.read().decode())
                raise RuntimeError(f"Регистрация Keycloak: HTTP {error.code}, форма {list(form.fields)}, "
                                   f"ошибки {failure.errors}") from None
            return None
        raise
    if args.get("state") != [state] or "code" not in args:
        return None
    return api("/auth/callback", {"code": args["code"][0], "redirect_uri": config["redirect_uri"]})


def login_viewers(count):
    CACHE.mkdir(mode=0o700, parents=True, exist_ok=True)
    password_file = CACHE / "viewer-password"
    try:
        with open(password_file, "x", opener=lambda path, flags: os.open(path, flags, 0o600)) as file:
            file.write(secrets.token_urlsafe(24))
    except FileExistsError:
        pass
    password = password_file.read_text().strip()
    config = api("/auth/config")
    for url in (config["redirect_uri"], config["authorization_url"]):
        if urlsplit(url).hostname not in {"localhost", "127.0.0.1"}:
            raise RuntimeError("Эксперимент рассчитан на локальный Keycloak")
    prefix = "ovs-load-" + sha256(password.encode()).hexdigest()[:8]

    def one(index):
        username = f"{prefix}-{index:03}"
        tokens = authorize(config, username, password, False) or authorize(config, username, password, True)
        if not tokens:
            raise RuntimeError(f"Не удалось получить тестовую сессию Keycloak для {username}")
        token = tokens["access_token"]
        claims = token.split(".")[1]
        claims = json.loads(base64.urlsafe_b64decode(claims + "=" * (-len(claims) % 4)))
        return token, claims["sub"], claims["exp"]

    first = one(0)
    with ThreadPoolExecutor(max_workers=10) as executor:
        sessions = [first, *executor.map(one, range(1, count))]
    if len({subject for _, subject, _ in sessions}) != count:
        raise RuntimeError("Тестовым зрителям выданы повторяющиеся идентификаторы")
    if min(exp for _, _, exp in sessions) < time.time() + 2 * (VIDEO_SECONDS + RATING_SECONDS + 4) + 25:
        raise RuntimeError("Срок действия тестовых токенов слишком короткий для прогона")
    return [token for token, _, _ in sessions]


def make_asset(directory, key, number):
    path = directory / f"work-{number}.mp4"
    subprocess.run(
        ["ffmpeg", "-hide_banner", "-loglevel", "error", "-f", "lavfi", "-i",
         "testsrc2=size=1280x720:rate=25", "-f", "lavfi", "-i",
         f"sine=frequency={350 + 100 * number}:sample_rate=48000",
         "-vf", f"hue=h={60 * number}", "-t", str(VIDEO_SECONDS),
         "-c:v", "libx264", "-threads:v", "2", "-preset", "veryfast", "-c:a", "aac", str(path)],
        check=True, timeout=90,
    )
    access = os.environ.get("STORAGE_ACCESS_KEY", "studio-media")
    secret = os.environ.get("STORAGE_SECRET_KEY", "studio-media-demo")
    curl_config = "user = " + json.dumps(f"{access}:{secret}")
    subprocess.run(["curl", "-fsS", "--max-time", "20", "--aws-sigv4", "aws:amz:us-east-1:s3",
                    "--config", "-", "-H", "Content-Type: video/mp4", "-T", str(path),
                    f"http://localhost:9000/studio/{key}"], input=curl_config, text=True, check=True)
    return path.stat().st_size


def prepare(run_id):
    statements = ["BEGIN;"]
    fixtures = []
    with tempfile.TemporaryDirectory(prefix="ovs-load-video-") as directory:
        for index in range(2):
            asset = str(uuid4())
            key = f"load-test/{run_id}/work-{index + 1}.mp4"
            size = make_asset(Path(directory), key, index + 1)
            fixtures.append(asset)
            statements.append(f"""INSERT INTO media_assets (id, object_key, content_type, size_bytes, duration_ms)
                VALUES ('{asset}', '{key}', 'video/mp4', {size}, {VIDEO_SECONDS * 1000});""")

    streams = []
    for number in (1, 2):
        premiere = str(uuid4())
        versions = []
        statements.extend([
            f"""INSERT INTO contests (id, organizer, title, rules, source_id, deadline, premiere_at, status)
                VALUES ('{premiere}', 'ovs-load-fixture', 'Нагрузочный тест {run_id} — эфир {number}',
                'Автоматический локальный эксперимент', '{fixtures[0]}', now() - interval '1 minute',
                now() + interval '30 minutes', 'PROGRAM');""",
            f"INSERT INTO premieres (id, status) VALUES ('{premiere}', 'WAITING');",
        ])
        for position, asset in enumerate(fixtures, 1):
            project, build, entry, version = [str(uuid4()) for _ in range(4)]
            versions.append(version)
            statements.append(f"""
                INSERT INTO projects (id, title, description, owner_subject, source_id, contest_id)
                VALUES ('{project}', 'Тестовая работа {position}', '', 'ovs-load-fixture', '{asset}', '{premiere}');
                INSERT INTO builds (id, project_id, request_key, request_body, snapshot, revision, status,
                    progress, result_id, decision)
                VALUES ('{build}', '{project}', '{build}', '{{}}', '{{}}', 0, 'READY', 100, '{asset}', 'APPROVED');
                INSERT INTO contest_entries (id, contest_id, project_id, current_version)
                VALUES ('{entry}', '{premiere}', '{project}', 1);
                INSERT INTO entry_versions (id, entry_id, version, build_id, asset_id, title, credits, status)
                VALUES ('{version}', '{entry}', 1, '{build}', '{asset}', 'Тестовая работа {position}', '[]', 'ADMITTED');
                INSERT INTO contest_program (contest_id, sequence_no, entry_version_id, intro_seconds,
                    buffer_seconds, rating_seconds)
                VALUES ('{premiere}', {position}, '{version}', 2, 2, {RATING_SECONDS});
            """)
        streams.append({"id": premiere, "versions": versions})
    postgres("\n".join([*statements, "COMMIT;"]))
    return streams


def wait_for_preparation(streams):
    deadline = time.monotonic() + 240
    while time.monotonic() < deadline:
        states = [api(f"/public/premieres/{stream['id']}/state") for stream in streams]
        if any(state["failed"] for state in states):
            raise RuntimeError("Медиаворкер сообщил об ошибке подготовки HLS, см. docker compose logs media-worker")
        if all(state["ready"] == state["total"] == 2 for state in states):
            return
        time.sleep(2)
    raise TimeoutError("Четыре комплекта HLS не подготовлены за 240 секунд")


def resume_fixtures(path):
    streams = json.loads(path.read_text())
    if len(streams) != 2 or any(len(stream["versions"]) != 2 for stream in streams):
        raise ValueError("Нужны два тестовых эфира по две работы")
    ids = ", ".join(f"'{UUID(stream['id'])}'" for stream in streams)
    waiting = postgres(f"""SELECT count(*) FROM premieres JOIN contests USING (id)
        WHERE id IN ({ids}) AND premieres.status = 'WAITING' AND organizer = 'ovs-load-fixture';""")
    if waiting != "2":
        raise ValueError("Оба тестовых эфира должны ожидать запуска")
    return streams


def monitor(output, stop):
    with (output / "resources.jsonl").open("w") as file:
        while not stop.is_set():
            started = time.monotonic()
            record = {"time": time.time()}
            try:
                sample = subprocess.run(
                    ["docker", "stats", "--no-stream", "--format", "{{json .}}"],
                    cwd=ROOT, capture_output=True, text=True, timeout=12, check=True,
                )
                record["containers"] = [json.loads(line) for line in sample.stdout.splitlines()
                                        if line and line.find("online-voice-studio-demo-") >= 0]
                record["postgres"] = json.loads(postgres("""
                    SELECT json_build_object('active', count(*) FILTER (WHERE state = 'active'),
                        'lockWaits', count(*) FILTER (WHERE wait_event_type = 'Lock'),
                        'connections', count(*))
                    FROM pg_stat_activity WHERE datname = 'studio' AND pid <> pg_backend_pid();
                """))
                disk = os.statvfs(ROOT)
                record["diskFreeBytes"] = disk.f_bavail * disk.f_frsize
            except (subprocess.SubprocessError, ValueError) as error:
                record["error"] = type(error).__name__
            file.write(json.dumps(record) + "\n")
            file.flush()
            stop.wait(max(0, 5 - (time.monotonic() - started)))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--viewers", type=int, default=100, help="Зрителей в каждом из двух эфиров")
    parser.add_argument("--seed", type=int, default=20261212, help="Seed расписания запросов и оценок")
    parser.add_argument("--output", type=Path)
    parser.add_argument("--fixtures", type=Path, help="Продолжить с подготовленными тестовыми эфирами")
    args = parser.parse_args()
    if not 2 <= args.viewers <= 200:
        parser.error("Укажите 2–200 зрителей на эфир")
    run_id = uuid4().hex[:10]
    output = (args.output or (ROOT / "out" / "premiere-load" / run_id)).resolve()
    output.mkdir(parents=True, exist_ok=False)
    print(f"Результаты: {output}", flush=True)
    print("Проверяем подготовленные конкурсы" if args.fixtures else "Готовим два тестовых конкурса и HLS", flush=True)
    streams = resume_fixtures(args.fixtures) if args.fixtures else prepare(run_id)
    (output / "fixtures.json").write_text(json.dumps(streams, indent=2) + "\n")
    wait_for_preparation(streams)
    voters = round(args.viewers * 0.7)
    print(f"Вход {2 * voters} тестовых зрителей в Keycloak", flush=True)
    tokens = login_viewers(2 * voters)
    for index, stream in enumerate(streams):
        stream["tokens"] = tokens[index * voters:(index + 1) * voters]
    ids = ", ".join(f"'{stream['id']}'" for stream in streams)
    start = postgres(f"""
        WITH start AS (SELECT clock_timestamp() + interval '12 seconds' AS t),
        updated AS (UPDATE contests SET premiere_at = start.t FROM start WHERE id IN ({ids}) RETURNING premiere_at)
        SELECT extract(epoch FROM min(premiere_at)) FROM updated;
    """)
    settings = {"base": FRONTEND, "streams": streams, "viewers": args.viewers, "seed": args.seed,
                "output": str(output), "startMs": round(float(start) * 1000)}
    stop = threading.Event()
    monitoring = threading.Thread(target=monitor, args=(output, stop))
    monitoring.start()
    try:
        print(f"Запуск: 2 × {args.viewers} зрителей", flush=True)
        return subprocess.run(["node", str(Path(__file__).with_name("viewers.mjs"))],
                              input=json.dumps(settings), text=True, cwd=ROOT, timeout=260).returncode
    finally:
        stop.set()
        monitoring.join()


if __name__ == "__main__":
    raise SystemExit(main())
