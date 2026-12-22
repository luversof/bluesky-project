#!/usr/bin/env python3
"""verify-dynamiccrud2 control: deps / launch / doctor / sql / stop an isolated bluesky-web-dynamiccrud2 for verification.

Standard library only. Usage (PowerShell or Git Bash):
  python control.py deps
  python control.py launch [--port 40198] [--run NAME]
  python control.py doctor [--port 40198]
  python control.py sql    [--port 40198] [--db verify_sample|dynamiccrud2] [--save STEP] "SELECT ..."
  python control.py xlsx   [--port 40198] FILE '["header1","header2"]' '["a",1]' ...   (upload input, into the evidence folder)
  python control.py stop   [--port 40198]

Every launch gets its own throwaway PostgreSQL container (setting catalog + connection store + sample tables), so the
shared catalog and real target databases are never opened. State: ~/.verify-dynamiccrud2/runs/<port>.json (app log next
to it), evidence: ~/.verify-dynamiccrud2/evidence/<run>/ (kept after stop).
"""
import argparse
import datetime
import json
import os
import re
import secrets
import socket
import ssl
import subprocess
import sys
import time
import urllib.error
import urllib.request
import zipfile
from pathlib import Path
from xml.sax.saxutils import escape

SHARED_PORTS = {40125, 30125}  # local / k8s instances the user runs against the real catalog
DEFAULT_PORT = 40198
HOST = "dev.bluesky.local"
IMAGE = os.environ.get("VERIFY_DC2_PG_IMAGE", "postgres:19.0")
READER = "bluesky-boot.connection-info.readers.postgresql-datasource.properties"
DBS = {"catalog": "dynamiccrud2", "store": "connectioninfo", "sample": "verify_sample"}

SKILL_DIR = Path(__file__).resolve().parent
REPO = SKILL_DIR.parents[2]  # bluesky-project
MODULE = REPO / "bluesky-parent" / "bluesky-web" / "bluesky-web-dynamiccrud2"
CATALOG_SQL = MODULE / "src/main/java/net/luversof/web/dynamiccrud2/schema-create-postgresql-dynamiccrud2.sql"
HOME = Path(os.environ.get("VERIFY_DC2_HOME", Path.home() / ".verify-dynamiccrud2"))
RUNS = HOME / "runs"
EVIDENCE = HOME / "evidence"
# own local repository in front of ~/.m2: ~/.m2 SNAPSHOTs may be stale or locked by other JVMs and are never updated here
LOCAL_REPO = f'"-Dmaven.repo.local={HOME / "m2"}" "-Dmaven.repo.local.tail={Path.home() / ".m2" / "repository"}"'
KEYSTORE = HOME / "keystore.json"  # {"path": "...", "password": "..."} - local values stay out of the repository
WATCHED = ["src/main/java", "src/main/resources", "pom.xml"]  # JTE is read live in localdev - not watched


def state_file(port):
    return RUNS / f"{port}.json"


def load_state(port):
    if not state_file(port).exists():
        sys.exit(f"no state for port {port} - this helper did not launch it (launch first)")
    return json.loads(state_file(port).read_text(encoding="utf-8"))


def save_state(st):
    state_file(st["port"]).write_text(json.dumps(st, indent=2), encoding="utf-8")


def port_owner(port):
    # bytes + mbcs: netstat prints in the console code page
    out = subprocess.run(["netstat", "-ano", "-p", "TCP"], capture_output=True).stdout.decode("mbcs", "replace")
    for line in out.splitlines():
        parts = line.split()
        if len(parts) >= 5 and parts[1].endswith(f":{port}") and parts[3] == "LISTENING":
            return int(parts[4])
    return None


def get(port, path, timeout=5):
    """(status, body) without following redirects: 302 to the login page still means the app answers."""
    ctx = ssl.create_default_context()
    ctx.check_hostname = False
    ctx.verify_mode = ssl.CERT_NONE

    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, *a, **k):
            return None

    opener = urllib.request.build_opener(urllib.request.HTTPSHandler(context=ctx), NoRedirect)
    try:
        with opener.open(f"https://{HOST}:{port}{path}", timeout=timeout) as r:
            return r.status, r.read().decode("utf-8", "replace")
    except urllib.error.HTTPError as e:
        return e.code, ""
    except Exception as e:
        return None, str(e)


def docker(*args, stdin=None, check=True):
    r = subprocess.run(["docker", *args], input=stdin, capture_output=True)
    if check and r.returncode != 0:
        raise RuntimeError(f"docker {args[0]} failed: {r.stderr.decode('utf-8', 'replace').strip()}")
    return r


def psql(container, db, sql, *flags):
    return docker("exec", "-i", container, "psql", "-h", "127.0.0.1", "-U", "postgres", "-d", db, "-v", "ON_ERROR_STOP=1",
                  *flags, stdin=sql.encode("utf-8"))


def start_db(port):
    """Throwaway PostgreSQL with the three databases. Returns (container id, host port, password)."""
    password = secrets.token_hex(12)
    # loopback only: Rancher Desktop otherwise publishes ports to the whole network. No volume = data dies with it.
    cid = docker("run", "-d", "--rm", "--name", f"verify-dynamiccrud2-{port}", "-e", f"POSTGRES_PASSWORD={password}",
                 "-e", "TZ=Asia/Seoul", "-p", "127.0.0.1::5432", IMAGE).stdout.decode().strip()
    try:
        # the image runs a temporary server (socket only) during init: TCP answers only once the real one is up
        for _ in range(60):
            if docker("exec", cid, "psql", "-h", "127.0.0.1", "-U", "postgres", "-c", "SELECT 1", check=False).returncode == 0:
                break
            time.sleep(0.5)
        else:
            raise RuntimeError("PostgreSQL not ready after 30s")
        host_port = int(docker("port", cid, "5432/tcp").stdout.decode().split()[0].rsplit(":", 1)[1])
        psql(cid, "postgres", "".join(f"CREATE DATABASE {db};\n" for db in DBS.values()), "-q")
        psql(cid, DBS["catalog"], CATALOG_SQL.read_text(encoding="utf-8-sig"), "-q")
        psql(cid, DBS["sample"], (SKILL_DIR / "seed.sql").read_text(encoding="utf-8"), "-q")
        rows = ",\n".join(f"('{db}', 'jdbc:postgresql://127.0.0.1:{host_port}/{db}', 'postgres', '{password}')"
                          for db in DBS.values())
        psql(cid, DBS["store"], 'CREATE TABLE "DataSourceConnectionConfig" (connection VARCHAR(100) PRIMARY KEY, '
             f'url VARCHAR(500), username VARCHAR(200), password VARCHAR(200));\n'
             f'INSERT INTO "DataSourceConnectionConfig" VALUES {rows};', "-q")
        return cid, host_port, password
    except BaseException:
        docker("rm", "-f", cid, check=False)
        raise


def isolation_problem(st):
    """None when the running app really reads connections from our container."""
    status, body = get(st["port"], f"/actuator/env/{READER}.url")
    value = (json.loads(body).get("property") or {}).get("value") if status == 200 else None
    return None if value == st["store_url"] else f"connection store is {value!r} (HTTP {status}), not {st['store_url']}"


def teardown(st):
    """Stop exactly what launch recorded: the app that owns our port, the maven tree, the container."""
    port, killed = st["port"], []
    launcher = st.get("launcher_pid")
    tree = subprocess.run(["tasklist", "/FI", f"PID eq {launcher}", "/NH"], capture_output=True).stdout.decode("mbcs", "replace")
    if launcher and str(launcher) in tree:
        subprocess.run(["taskkill", "/PID", str(launcher), "/T", "/F"], capture_output=True)
        killed.append(launcher)
    owner = port_owner(port)
    if owner and owner == st.get("app_pid"):
        subprocess.run(["taskkill", "/PID", str(owner), "/T", "/F"], capture_output=True)
        killed.append(owner)
    docker("rm", "-f", st["container"], check=False)
    for _ in range(20):
        if not port_owner(port):
            break
        time.sleep(0.5)
    left = port_owner(port)
    if left:
        sys.exit(f"port {port} still owned by pid {left} (not ours or survived) - check manually; state kept")
    state_file(port).unlink(missing_ok=True)
    return killed


def cmd_deps(a):
    """Newest bluesky-boot SNAPSHOTs + this checkout's sibling modules into the skill's own repository."""
    HOME.mkdir(parents=True, exist_ok=True)
    # -Djib.skip: jib:build is bound to package and would push an image
    cmd = (f"mvn -U -q {LOCAL_REPO} -pl bluesky-web/bluesky-web-dynamiccrud2 -am install "
           "-Dmaven.test.skip=true -Djib.skip=true")
    started = time.time()
    if subprocess.run(cmd, cwd=REPO / "bluesky-parent", shell=True).returncode != 0:
        sys.exit("deps failed - see the maven output above")
    print(f"deps ready in {HOME / 'm2'} ({int(time.time() - started)}s)")


def cmd_launch(a):
    port = a.port
    if port in SHARED_PORTS:
        sys.exit(f"refuse: {port} is a shared instance on the real catalog - use another port (default {DEFAULT_PORT})")
    if state_file(port).exists():
        sys.exit(f"refuse: a run is recorded on {port} - `stop --port {port}` first, or use another port")
    if port_owner(port):
        sys.exit(f"refuse: port {port} already has a listener (pid {port_owner(port)}) - not touching it")
    if not (HOME / "m2").exists():
        sys.exit("library repository missing - run `python control.py deps` once first")
    try:
        socket.gethostbyname(HOST)
    except OSError:
        sys.exit(f"{HOST} does not resolve - add it to hosts first")
    if not KEYSTORE.exists():
        sys.exit(f'keystore settings missing: write {{"path": "<PKCS12 file>", "password": "..."}} to {KEYSTORE}')
    keystore = json.loads(KEYSTORE.read_text(encoding="utf-8"))
    if not Path(keystore["path"]).exists():
        sys.exit(f"keystore file named in {KEYSTORE} does not exist")
    RUNS.mkdir(parents=True, exist_ok=True)
    run = a.run or datetime.datetime.now().strftime("%Y%m%d-%H%M%S")
    evidence = EVIDENCE / run
    evidence.mkdir(parents=True, exist_ok=True)
    started = time.time()
    cid, db_port, password = start_db(port)
    store_url = f"jdbc:postgresql://127.0.0.1:{db_port}/{DBS['store']}"
    log = RUNS / f"{port}.log"
    st = {"port": port, "run": run, "container": cid, "store_url": store_url, "launcher_pid": None, "app_pid": None,
          "started_at": started, "evidence": str(evidence), "log": str(log)}
    save_state(st)
    jvm = " ".join([
        f"-Dserver.ssl.key-store={keystore['path']}",
        "-Dserver.ssl.key-store-type=PKCS12",
        f"-Dserver.ssl.key-store-password={keystore['password']}",
        f"-Dserver.port={port}",
        "-Deureka.client.register-with-eureka=false",
        # system properties win over the config server: every connection name resolves inside our container
        f"-D{READER}.url={store_url}",
        f"-D{READER}.username=postgres",
        f"-D{READER}.password={password}",
    ])
    cmd = f'mvn -o {LOCAL_REPO} spring-boot:run -Dspring-boot.run.profiles=localdev "-Dspring-boot.run.jvmArguments={jvm}"'
    # cwd must be the module root: localdev reads JTE templates from src/main/jte relative to it
    with open(log, "w", encoding="utf-8", errors="replace") as out:
        proc = subprocess.Popen(cmd, cwd=MODULE, shell=True, stdout=out, stderr=subprocess.STDOUT,
                                creationflags=getattr(subprocess, "CREATE_NEW_PROCESS_GROUP", 0))
    st["launcher_pid"] = proc.pid
    save_state(st)
    print(f"db ready on 127.0.0.1:{db_port}, app starting on {port} (log {log}) ...", flush=True)
    problem = f"not ready after {a.timeout}s"
    while time.time() < started + a.timeout:
        time.sleep(1)
        if proc.poll() is not None:
            problem = f"maven exited {proc.returncode}"
            break
        if "Started Application" in log.read_text(encoding="utf-8", errors="replace") and get(port, "/")[0] in (200, 302):
            st["app_pid"] = port_owner(port)
            save_state(st)
            problem = isolation_problem(st)
            break
    if problem:
        tail = log.read_text(encoding="utf-8", errors="replace")[-1500:].replace(password, "***")
        teardown(st)
        sys.exit(f"launch failed: {problem}; everything it started was removed. log {log} tail:\n{tail}")
    print(f"ready https://{HOST}:{port}/ · app pid {st['app_pid']} · run {run} · evidence {evidence} ({int(time.time() - started)}s)")


def cmd_doctor(a):
    st = load_state(a.port)
    port, problems = st["port"], []
    owner = port_owner(port)
    if not owner or owner != st["app_pid"]:
        problems.append(f"port {port} owner is {owner}, not the app this helper started ({st['app_pid']})")
    code = get(port, "/")[0]
    if code not in (200, 302):
        problems.append(f"GET / -> {code}")
    else:
        problem = isolation_problem(st)
        if problem:
            problems.append("NOT ISOLATED, do not drive: " + problem)
    r = docker("exec", st["container"], "psql", "-h", "127.0.0.1", "-U", "postgres", "-d", DBS["sample"], "-Atc",
               "SELECT count(*) FROM product", check=False)
    if r.returncode != 0:
        problems.append("throwaway database does not answer: " + r.stderr.decode("utf-8", "replace").strip())
    stale = [str(f.relative_to(MODULE)) for rel in WATCHED
             for f in ([MODULE / rel] if (MODULE / rel).is_file() else (MODULE / rel).rglob("*"))
             if f.is_file() and f.stat().st_mtime > st["started_at"]]
    if stale:
        problems.append("changed after launch (stop + launch to pick up): " + ", ".join(stale[:5]))
    log = Path(st["log"]).read_text(encoding="utf-8", errors="replace")
    errors = [line[:200] for line in log.splitlines() if re.search(r"\bERROR\b|NoSuchMethodError|IncompatibleClassChangeError", line)]
    if errors:
        problems.append(f"{len(errors)} error line(s) in the app log, last: {errors[-1]}")
    if problems:
        print("doctor FAIL")
        for p in problems:
            print(" -", p)
        sys.exit(1)
    print(f"doctor ok https://{HOST}:{port}/ · app pid {owner} · isolated db, product rows {r.stdout.decode().strip()} · "
          f"run {st['run']} · evidence {st['evidence']}")
    print("   login is checked by drive.cjs (exit 3 = login expired, see SKILL.md Login)")


def cmd_sql(a):
    st = load_state(a.port)
    try:
        out = psql(st["container"], a.db, a.query).stdout.decode("utf-8", "replace")
    except RuntimeError as e:
        sys.exit(str(e))
    print(out, end="")
    if a.save:
        (Path(st["evidence"]) / f"{a.save}.sql.txt").write_text(f"-- {a.db}\n{a.query}\n\n{out}", encoding="utf-8")


def cmd_xlsx(a):
    """Minimal one-sheet workbook: strings inline, numbers as numbers, null = empty cell."""
    def cell(ref, v):
        if v is None:
            return ""
        if isinstance(v, (int, float)) and not isinstance(v, bool):
            return f'<c r="{ref}"><v>{v}</v></c>'
        return f'<c r="{ref}" t="inlineStr"><is><t>{escape(str(v))}</t></is></c>'
    rows = "".join(f'<row r="{n}">' + "".join(cell(f"{chr(65 + i)}{n}", v) for i, v in enumerate(json.loads(row))) + "</row>"
                   for n, row in enumerate(a.rows, 1))
    ns, rel = "http://schemas.openxmlformats.org/", "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    ct = "application/vnd.openxmlformats-officedocument.spreadsheetml."
    parts = {
        "[Content_Types].xml": f'<Types xmlns="{ns}package/2006/content-types">'
            '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
            f'<Override PartName="/xl/workbook.xml" ContentType="{ct}sheet.main+xml"/>'
            f'<Override PartName="/xl/worksheets/sheet1.xml" ContentType="{ct}worksheet+xml"/></Types>',
        "_rels/.rels": f'<Relationships xmlns="{ns}package/2006/relationships">'
            f'<Relationship Id="rId1" Type="{rel}/officeDocument" Target="xl/workbook.xml"/></Relationships>',
        "xl/workbook.xml": f'<workbook xmlns="{ns}spreadsheetml/2006/main" xmlns:r="{rel}">'
            '<sheets><sheet name="Sheet1" sheetId="1" r:id="rId1"/></sheets></workbook>',
        "xl/_rels/workbook.xml.rels": f'<Relationships xmlns="{ns}package/2006/relationships">'
            f'<Relationship Id="rId1" Type="{rel}/worksheet" Target="worksheets/sheet1.xml"/></Relationships>',
        "xl/worksheets/sheet1.xml": f'<worksheet xmlns="{ns}spreadsheetml/2006/main"><sheetData>{rows}</sheetData></worksheet>',
    }
    file = Path(load_state(a.port)["evidence"]) / a.file
    with zipfile.ZipFile(file, "w", zipfile.ZIP_DEFLATED) as z:
        for name, body in parts.items():
            z.writestr(name, '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' + body)
    print(file)


def cmd_stop(a):
    st = load_state(a.port)
    killed = teardown(st)
    print(f"stopped {a.port} (killed {killed}, container {st['container'][:12]} removed) · evidence kept at {st['evidence']}")


def main():
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = p.add_subparsers(dest="cmd", required=True)
    sub.add_parser("deps")
    s = sub.add_parser("xlsx")
    s.add_argument("--port", type=int, default=DEFAULT_PORT)
    s.add_argument("file")
    s.add_argument("rows", nargs="+", help="one JSON array per row, header row first")
    for name in ("launch", "doctor", "sql", "stop"):
        s = sub.add_parser(name)
        s.add_argument("--port", type=int, default=DEFAULT_PORT)
        if name == "launch":
            s.add_argument("--run")
            s.add_argument("--timeout", type=int, default=180)
        if name == "sql":
            s.add_argument("--db", choices=[DBS["sample"], DBS["catalog"]], default=DBS["sample"])
            s.add_argument("--save", metavar="STEP", help="also write <STEP>.sql.txt into the evidence folder")
            s.add_argument("query")
    a = p.parse_args()
    {"deps": cmd_deps, "launch": cmd_launch, "doctor": cmd_doctor, "sql": cmd_sql, "xlsx": cmd_xlsx, "stop": cmd_stop}[a.cmd](a)


if __name__ == "__main__":
    main()
