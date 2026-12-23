#!/usr/bin/env python3
"""verify-gate control: launch / doctor / stop an isolated bluesky-web-gate instance for verification.

Standard library only. Usage (PowerShell or Git Bash):
  python control.py launch [--port 40199] [--run NAME] [--build-frontend] [--mvn-extra "..."]
                           [--stock-api http://localhost:30134]
  python control.py doctor [--port 40199]
  python control.py stop   [--port 40199]

The shared gate on 40122 (used by the user and other sessions) is never started, driven or stopped here.
State lives in ~/.verify-gate/runs/<port>.json, logs in ~/.verify-gate/runs/<port>.log,
evidence in ~/.verify-gate/evidence/<run>/ (kept after stop).
"""
import argparse
import datetime
import json
import os
import re
import socket
import ssl
import subprocess
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

SHARED_PORT = 40122
DEFAULT_PORT = 40199
STOCK_API = "https://dev.bluesky.local:40134"  # what localdev calls unless launch --stock-api says otherwise
HOST = "dev.bluesky.local"

SKILL_DIR = Path(__file__).resolve().parent
REPO = SKILL_DIR.parents[2]  # bluesky-project
MODULE = REPO / "bluesky-parent" / "bluesky-web" / "bluesky-web-gate"
HOME = Path(os.environ.get("VERIFY_GATE_HOME", Path.home() / ".verify-gate"))
RUNS = HOME / "runs"
EVIDENCE = HOME / "evidence"
KEYSTORE = HOME / "keystore.json"  # {"path": "...", "password": "..."} - local values stay out of the repository
WATCHED = ["src/main/java", "src/main/resources", "pom.xml"]  # JTE is read live in localdev - not watched


def state_file(port):
    return RUNS / f"{port}.json"


def log_file(port):
    return RUNS / f"{port}.log"


def port_owner(port):
    """PID listening on the port (Windows netstat), or None."""
    # bytes + replace: netstat prints in the console code page (cp949 here) and text=True left stdout None
    out = subprocess.run(["netstat", "-ano", "-p", "TCP"], capture_output=True).stdout.decode("mbcs", "replace")
    for line in out.splitlines():
        parts = line.split()
        if len(parts) >= 5 and parts[1].endswith(f":{port}") and parts[3] == "LISTENING":
            return int(parts[4])
    return None


def pid_alive(pid):
    if not pid:
        return False
    out = subprocess.run(["tasklist", "/FI", f"PID eq {pid}", "/NH"], capture_output=True).stdout.decode("mbcs", "replace")
    return str(pid) in out


def http_status(url, timeout=5):
    ctx = ssl.create_default_context()
    ctx.check_hostname = False
    ctx.verify_mode = ssl.CERT_NONE
    req = urllib.request.Request(url, method="GET")
    try:
        # no redirect following: a 302 to the login page still means the app answers
        class NoRedirect(urllib.request.HTTPRedirectHandler):
            def redirect_request(self, *a, **k):
                return None
        opener = urllib.request.build_opener(urllib.request.HTTPSHandler(context=ctx), NoRedirect)
        with opener.open(req, timeout=timeout) as r:
            return r.status
    except urllib.error.HTTPError as e:
        return e.code
    except Exception:
        return None


def resolves():
    try:
        socket.gethostbyname(HOST)
        return True
    except OSError:
        return False


def cmd_launch(a):
    port = a.port
    if port == SHARED_PORT:
        sys.exit(f"refuse: {SHARED_PORT} is the shared gate - use another port (default {DEFAULT_PORT})")
    if port_owner(port):
        sys.exit(f"refuse: port {port} already has a listener (pid {port_owner(port)}) - not touching it")
    if not resolves():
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

    if a.build_frontend:
        print("npm run build (src/main/frontend) ...", flush=True)
        r = subprocess.run("npm run build", cwd=MODULE / "src" / "main" / "frontend", shell=True)
        if r.returncode != 0:
            sys.exit("frontend build failed")

    jvm = " ".join([
        f"-Dserver.ssl.key-store={keystore['path']}",
        "-Dserver.ssl.key-store-type=PKCS12",
        f"-Dserver.ssl.key-store-password={keystore['password']}",
        f"-Dserver.port={port}",
        # a second gate must not register as BLUESKY-WEB-GATE next to the shared one
        "-Deureka.client.register-with-eureka=false",
    ] + ([f"-Dspring.http.serviceclient.client-stock.base-url={a.stock_api}"] if a.stock_api != STOCK_API else []))
    extra = a.mvn_extra if a.mvn_extra is not None else os.environ.get("VERIFY_GATE_MVN_EXTRA", "")
    cmd = f'mvn -o {extra} spring-boot:run -Dspring-boot.run.profiles=localdev "-Dspring-boot.run.jvmArguments={jvm}"'
    log = open(log_file(port), "w", encoding="utf-8", errors="replace")
    flags = subprocess.CREATE_NEW_PROCESS_GROUP if os.name == "nt" else 0
    # cwd must be the module root: localdev reads JTE templates from src/main/jte relative to it
    proc = subprocess.Popen(cmd, cwd=MODULE, shell=True, stdout=log, stderr=subprocess.STDOUT, creationflags=flags)
    started = time.time()
    st = {"port": port, "run": run, "launcher_pid": proc.pid, "app_pid": None,
          "started_at": started, "evidence": str(evidence), "log": str(log_file(port)), "cmd": cmd,
          "stock_api": a.stock_api}
    state_file(port).write_text(json.dumps(st, indent=2), encoding="utf-8")
    print(f"launching on {port} (log {log_file(port)}) ...", flush=True)

    deadline = started + a.timeout
    while time.time() < deadline:
        time.sleep(2)
        if proc.poll() is not None:
            tail = log_file(port).read_text(encoding="utf-8", errors="replace")[-1500:]
            state_file(port).unlink(missing_ok=True)
            sys.exit(f"launch failed (exit {proc.returncode}). log tail:\n{tail}")
        text = log_file(port).read_text(encoding="utf-8", errors="replace")
        if "Started Application" in text and http_status(f"https://{HOST}:{port}/") in (200, 302):
            st["app_pid"] = port_owner(port)
            state_file(port).write_text(json.dumps(st, indent=2), encoding="utf-8")
            print(f"ready https://{HOST}:{port}/ · app pid {st['app_pid']} · run {run} · evidence {evidence} "
                  f"({int(time.time() - started)}s)")
            return
    sys.exit(f"not ready after {a.timeout}s - see {log_file(port)}; run `python control.py stop --port {port}`")


def cmd_doctor(a):
    port = a.port
    problems, notes = [], []
    sf = state_file(port)
    if not sf.exists():
        sys.exit(f"doctor FAIL: no state for port {port} - this helper did not launch it (launch first)")
    st = json.loads(sf.read_text(encoding="utf-8"))
    owner = port_owner(port)
    if not owner:
        problems.append(f"nothing listens on {port}")
    elif st.get("app_pid") and owner != st["app_pid"]:
        problems.append(f"port {port} owner pid {owner} is not the app this helper started ({st['app_pid']})")
    code = http_status(f"https://{HOST}:{port}/")
    if code not in (200, 302):
        problems.append(f"GET / -> {code}")
    log = Path(st["log"]).read_text(encoding="utf-8", errors="replace") if Path(st["log"]).exists() else ""
    icce = log.count("IncompatibleClassChangeError")
    if icce:
        problems.append(f"{icce} IncompatibleClassChangeError in log - stale SNAPSHOT jar in ~/.m2 (see Gotchas)")
    ws = re.findall(r"WARN .*stock view failed: (\S+).*?(Connect to \S+ failed|I/O error)", log)
    if ws:
        problems.append(f"{len(ws)} 'stock view failed' (api-stock unreachable?) e.g. {ws[0][0]}")
    stock_api = st.get("stock_api", STOCK_API)
    api = http_status(f"{stock_api}/actuator/health")
    if api != 200:
        problems.append(f"api-stock health {stock_api} -> {api} (stock screens will show '불러오지 못했습니다'; "
                        "stop, then launch --stock-api <a running one>)")
    stale = []
    for rel in WATCHED:
        base = MODULE / rel
        files = [base] if base.is_file() else base.rglob("*")
        for f in files:
            if f.is_file() and f.stat().st_mtime > st["started_at"]:
                stale.append(str(f.relative_to(MODULE)))
                if len(stale) >= 5:
                    break
    if stale:
        problems.append("changed after launch (stop + launch to pick up): " + ", ".join(stale))
    static = MODULE / "src" / "main" / "resources" / "static"
    frontend = MODULE / "src" / "main" / "frontend" / "src"
    newest_src = max((f.stat().st_mtime for f in frontend.rglob("*.ts")), default=0)
    newest_out = max((f.stat().st_mtime for f in static.rglob("*.js")), default=0)
    if newest_src > newest_out:
        problems.append("frontend .ts newer than built static js - launch with --build-frontend")
    notes.append(f"run {st['run']} · evidence {st['evidence']} · up {int(time.time() - st['started_at'])}s")
    if problems:
        print("doctor FAIL")
        for p in problems:
            print(" -", p)
        for n in notes:
            print("   ", n)
        sys.exit(1)
    print(f"doctor ok https://{HOST}:{port}/ · app pid {owner} · api-stock {stock_api} 200 · " + "; ".join(notes))
    print("   auth is checked by drive.cjs (exit 3 = login expired, see SKILL.md Login)")


def cmd_stop(a):
    port = a.port
    if port == SHARED_PORT:
        sys.exit(f"refuse: never stop the shared gate {SHARED_PORT}")
    sf = state_file(port)
    if not sf.exists():
        sys.exit(f"no state for port {port} - nothing this helper started")
    st = json.loads(sf.read_text(encoding="utf-8"))
    owner = port_owner(port)
    killed = []
    # kill the app we recorded (and only if it still owns our port), then the maven launcher tree we spawned
    if owner and owner == st.get("app_pid"):
        subprocess.run(["taskkill", "/PID", str(owner), "/T", "/F"], capture_output=True)
        killed.append(owner)
    if pid_alive(st.get("launcher_pid")):
        subprocess.run(["taskkill", "/PID", str(st["launcher_pid"]), "/T", "/F"], capture_output=True)
        killed.append(st["launcher_pid"])
    for _ in range(20):
        if not port_owner(port):
            break
        time.sleep(1)
    left = port_owner(port)
    sf.unlink(missing_ok=True)
    if left:
        sys.exit(f"port {port} still owned by pid {left} (not ours or survived) - check manually")
    print(f"stopped {port} (killed {killed}) · evidence kept at {st['evidence']}")


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = p.add_subparsers(dest="cmd", required=True)
    for name in ("launch", "doctor", "stop"):
        s = sub.add_parser(name)
        s.add_argument("--port", type=int, default=DEFAULT_PORT)
        if name == "launch":
            s.add_argument("--run")
            s.add_argument("--build-frontend", action="store_true")
            s.add_argument("--mvn-extra")
            s.add_argument("--stock-api", default=STOCK_API)
            s.add_argument("--timeout", type=int, default=300)
    a = p.parse_args()
    {"launch": cmd_launch, "doctor": cmd_doctor, "stop": cmd_stop}[a.cmd](a)


if __name__ == "__main__":
    main()
