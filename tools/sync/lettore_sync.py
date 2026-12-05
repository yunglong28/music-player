#!/usr/bin/env python3
"""
Sincronizza Lettore: copia sul telefono gli album scelti dalla libreria
dell'app Musica del Mac.

Si avvia con un doppio clic su "Sincronizza Lettore.command" e si usa da una
pagina nel browser (solo in locale, su 127.0.0.1).

Regole:
- il telefono contiene esattamente gli album spuntati, nella cartella
  Music/Lettore (specchio, come i vecchi iPod); prima di cancellare chiede conferma;
- i file sul Mac non vengono mai toccati;
- i file Apple Lossless (ALAC) e quelli protetti (.m4p) vengono saltati,
  perché Android non li riproduce.

Solo libreria standard di Python 3.9 (quella di macOS) più adb e afinfo.
"""

import argparse
import json
import re
import os
import shlex
import shutil
import subprocess
import sys
import threading
import time
import urllib.parse
import webbrowser
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Dict, List, Optional, Tuple

HERE = Path(__file__).resolve().parent
REPO = HERE.parent.parent
# Nell'app per Mac i font viaggiano con lo script: macOS non le permette di leggere Documenti.
FONTS = HERE / "font" if (HERE / "font").is_dir() else REPO / "app" / "src" / "main" / "res" / "font"
STATE_DIR = Path.home() / ".lettore-sync"
SELECTION_FILE = STATE_DIR / "selection.json"
CODEC_CACHE_FILE = STATE_DIR / "codecs.json"
CONFIG_FILE = STATE_DIR / "config.json"

DEFAULT_LIBRARY = Path.home() / "Music" / "Music" / "Media.localized" / "Music"
INTERNAL_ROOT = "/sdcard/Music/Lettore"
SD_PATTERN = re.compile(r"^[0-9A-F]{4}-[0-9A-F]{4}$")


def _initial_library() -> Path:
    """Variabile d'ambiente, poi cartella scelta nella pagina, poi quella dell'app Musica."""
    if os.environ.get("LETTORE_LIBRARY"):
        return Path(os.environ["LETTORE_LIBRARY"])
    saved = _read_config().get("library")
    return Path(saved) if saved else DEFAULT_LIBRARY


def _read_config() -> Dict:
    try:
        return json.loads(CONFIG_FILE.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return {}


LIBRARY = _initial_library()
# Destinazione sul telefono: memoria interna o scheda SD, scelta nella pagina.
TARGET = _read_config().get("target", "internal")
REMOTE_ROOT = os.environ.get("LETTORE_REMOTE", INTERNAL_ROOT)
PORT = int(os.environ.get("LETTORE_PORT", "8766"))

PLAYABLE = {".mp3", ".m4a", ".aac", ".wav", ".flac", ".ogg", ".opus"}
PROTECTED = {".m4p"}

# Oltre questa soglia di file cambiati conviene riavviare il telefono:
# l'indicizzazione completa all'avvio è più rapida di mille notifiche singole.
REBOOT_THRESHOLD = 150


# --------------------------------------------------------------------------- adb

def find_adb() -> Optional[str]:
    candidates = [
        os.environ.get("ADB"),
        str(HERE / "adb"),  # copia dentro l'app per Mac, che non può eseguire da Download
        str(Path.home() / "Downloads" / "platform-tools" / "adb"),
        str(Path.home() / "Library" / "Android" / "sdk" / "platform-tools" / "adb"),
        shutil.which("adb"),
    ]
    for candidate in candidates:
        if candidate and os.access(candidate, os.X_OK):
            return candidate
    return None


ADB = find_adb()


def adb(*args: str, timeout: int = 60) -> subprocess.CompletedProcess:
    if ADB is None:
        raise RuntimeError("adb non trovato: metti platform-tools in Download.")
    return subprocess.run([ADB, *args], capture_output=True, text=True, timeout=timeout)


def adb_shell(command: str, timeout: int = 60) -> str:
    """Esegue un comando nella shell del telefono. Il comando è già quotato."""
    result = adb("shell", command, timeout=timeout)
    return result.stdout.replace("\r", "")


def q(path: str) -> str:
    """Quota un percorso per la shell del telefono."""
    return shlex.quote(path)


def device_info() -> Dict:
    if ADB is None:
        return {"connected": False, "reason": "adb non trovato in Download/platform-tools"}
    try:
        state = adb("get-state", timeout=5)
    except subprocess.TimeoutExpired:
        return {"connected": False, "reason": "Il telefono non risponde"}
    if state.returncode != 0 or state.stdout.strip() != "device":
        reason = "Telefono non collegato"
        if "unauthorized" in (state.stderr + state.stdout):
            reason = "Sblocca il telefono e autorizza il debug USB"
        return {"connected": False, "reason": reason}
    model = adb_shell("getprop ro.product.model").strip()
    targets = list_targets()
    apply_target(targets)
    current = next((t for t in targets if t["id"] == TARGET), targets[0])
    return {"connected": True, "model": model, "free": current["free"], "targets": targets, "target": current["id"]}


def free_bytes(path: str) -> int:
    df = adb_shell(f"df -k {q(path)}").strip().splitlines()
    if len(df) >= 2:
        parts = df[-1].split()
        if len(parts) >= 4 and parts[3].isdigit():
            return int(parts[3]) * 1024
    return 0


def list_targets() -> List[Dict]:
    """Memoria interna e, se inserita, la scheda SD (cartella /storage/XXXX-XXXX)."""
    targets = [{"id": "internal", "label": "Telefono", "root": INTERNAL_ROOT, "free": free_bytes("/sdcard")}]
    for name in adb_shell("ls /storage").split():
        if SD_PATTERN.match(name):
            base = f"/storage/{name}"
            targets.append({"id": f"sd:{name}", "label": "Scheda SD", "root": f"{base}/Music/Lettore", "free": free_bytes(base)})
    return targets


def apply_target(targets: List[Dict]) -> None:
    """Imposta la cartella di destinazione; se la scheda scelta non c'è, torna alla memoria interna."""
    global REMOTE_ROOT, TARGET
    if os.environ.get("LETTORE_REMOTE"):
        return
    chosen = next((t for t in targets if t["id"] == TARGET), None)
    if chosen is None:
        TARGET = "internal"
        chosen = targets[0]
    REMOTE_ROOT = chosen["root"]


def save_config() -> None:
    save_json(CONFIG_FILE, {"library": str(LIBRARY), "target": TARGET})


def choose_library_folder() -> Optional[str]:
    """Finestra nativa di macOS per scegliere la cartella, in primo piano sul browser."""
    script = (
        'tell application (path to frontmost application as text) to '
        'POSIX path of (choose folder with prompt "Cartella della libreria musicale")'
    )
    try:
        result = subprocess.run(["osascript", "-e", script], capture_output=True, text=True, timeout=600)
    except (OSError, subprocess.TimeoutExpired):
        return None
    path = result.stdout.strip()
    return path.rstrip("/") if result.returncode == 0 and path else None


def remote_files() -> Dict[str, int]:
    """Percorso relativo → dimensione, per i file già in Music/Lettore."""
    out = adb_shell(
        f"[ -d {q(REMOTE_ROOT)} ] && find {q(REMOTE_ROOT)} -type f -exec stat -c '%s|%n' {{}} +",
        timeout=120,
    )
    files = {}
    prefix = REMOTE_ROOT.rstrip("/") + "/"
    for line in out.splitlines():
        size, _, path = line.partition("|")
        if size.isdigit() and path.startswith(prefix):
            files[path[len(prefix):]] = int(size)
    return files


# ----------------------------------------------------------------------- libreria

def load_json(path: Path, default):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return default


def save_json(path: Path, value) -> None:
    STATE_DIR.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(".tmp")
    tmp.write_text(json.dumps(value, ensure_ascii=False, indent=1), encoding="utf-8")
    tmp.replace(path)


_codec_cache: Dict[str, str] = load_json(CODEC_CACHE_FILE, {})


def is_alac(path: Path) -> bool:
    """Legge il codec con afinfo (incluso in macOS), con cache per percorso, dimensione e data."""
    stat = path.stat()
    key = f"{path}|{stat.st_size}|{int(stat.st_mtime)}"
    if key not in _codec_cache:
        try:
            info = subprocess.run(["afinfo", str(path)], capture_output=True, text=True, timeout=20).stdout
        except (OSError, subprocess.TimeoutExpired):
            info = ""
        _codec_cache[key] = "alac" if "'alac'" in info or "Apple Lossless" in info else "other"
    return _codec_cache[key] == "alac"


def scan_library() -> List[Dict]:
    """Artista/Album/brani, come li organizza l'app Musica."""
    artists = []
    if not LIBRARY.is_dir():
        return artists
    for artist_dir in sorted(p for p in LIBRARY.iterdir() if p.is_dir() and not p.name.startswith(".")):
        albums = []
        for album_dir in sorted(p for p in artist_dir.iterdir() if p.is_dir() and not p.name.startswith(".")):
            tracks, skipped = [], []
            for f in sorted(album_dir.iterdir()):
                if not f.is_file() or f.name.startswith("."):
                    continue
                ext = f.suffix.lower()
                rel = f"{artist_dir.name}/{album_dir.name}/{f.name}"
                if ext in PROTECTED:
                    skipped.append({"name": f.name, "why": "protetto"})
                elif ext == ".m4a" and is_alac(f):
                    skipped.append({"name": f.name, "why": "ALAC"})
                elif ext in PLAYABLE:
                    tracks.append({"rel": rel, "size": f.stat().st_size, "path": str(f)})
            if tracks or skipped:
                albums.append({
                    "id": f"{artist_dir.name}/{album_dir.name}",
                    "artist": artist_dir.name,
                    "title": album_dir.name,
                    "tracks": tracks,
                    "skipped": skipped,
                    "size": sum(t["size"] for t in tracks),
                })
        if albums:
            artists.append({"name": artist_dir.name, "albums": albums})
    save_json(CODEC_CACHE_FILE, _codec_cache)
    return artists


# ---------------------------------------------------------------------- piano

def make_plan(artists: List[Dict], selected: List[str], on_phone: Dict[str, int]) -> Dict:
    selected_set = set(selected)
    wanted: Dict[str, Dict] = {}
    for artist in artists:
        for album in artist["albums"]:
            if album["id"] in selected_set:
                for track in album["tracks"]:
                    wanted[track["rel"]] = track
    to_push = [t for rel, t in wanted.items() if on_phone.get(rel) != t["size"]]
    to_delete = sorted(rel for rel in on_phone if rel not in wanted)
    deleted_albums = sorted({"/".join(rel.split("/")[:2]) for rel in to_delete})
    return {
        "push": to_push,
        "delete": to_delete,
        "deleteAlbums": deleted_albums,
        "pushBytes": sum(t["size"] for t in to_push),
        "deleteBytes": sum(on_phone[rel] for rel in to_delete),
        "selectedBytes": sum(t["size"] for t in wanted.values()),
    }


# ------------------------------------------------------------------ sincronizzazione

class Job:
    def __init__(self):
        self.lock = threading.Lock()
        self.running = False
        self.phase = ""
        self.done = 0
        self.total = 0
        self.current = ""
        self.errors: List[str] = []
        self.summary = ""
        self.bytes_done = 0
        self.bytes_total = 0
        self.started = 0.0

    def snapshot(self) -> Dict:
        with self.lock:
            elapsed = time.time() - self.started if self.started else 0
            remaining = None
            if self.bytes_done and self.bytes_total and elapsed > 2:
                remaining = int(elapsed * (self.bytes_total - self.bytes_done) / self.bytes_done)
            return {
                "running": self.running, "phase": self.phase, "done": self.done,
                "total": self.total, "current": self.current,
                "bytesDone": self.bytes_done, "bytesTotal": self.bytes_total,
                "remaining": remaining,
                "errors": self.errors[-20:], "summary": self.summary,
            }

    def update(self, **values) -> None:
        with self.lock:
            for key, value in values.items():
                setattr(self, key, value)


JOB = Job()


PUSH_BATCH = 40


def group_by_album(tracks: List[Dict]) -> List[Tuple[str, List[Dict]]]:
    """Raggruppa i brani per cartella Artista/Album, mantenendo l'ordine."""
    groups: Dict[str, List[Dict]] = {}
    for track in tracks:
        groups.setdefault(track["rel"].rsplit("/", 1)[0], []).append(track)
    return list(groups.items())


def media_scan(paths: List[str]) -> None:
    """Notifica al telefono i file aggiunti o tolti, in un unico script."""
    lines = []
    for path in paths:
        uri = "file://" + urllib.parse.quote(path)
        lines.append(f"am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d {q(uri)} >/dev/null")
    script = STATE_DIR / "scan.sh"
    STATE_DIR.mkdir(parents=True, exist_ok=True)
    script.write_text("\n".join(lines) + "\n", encoding="utf-8")
    adb("push", str(script), "/data/local/tmp/lettore_scan.sh", timeout=60)
    adb_shell("sh /data/local/tmp/lettore_scan.sh; rm /data/local/tmp/lettore_scan.sh", timeout=1800)


def run_sync(plan: Dict) -> None:
    changed: List[str] = []
    try:
        to_delete = plan["delete"]
        to_push = plan["push"]
        JOB.update(running=True, errors=[], summary="", done=0,
                   total=len(to_delete) + len(to_push), phase="Rimozione",
                   bytes_done=0, bytes_total=sum(t["size"] for t in to_push), started=time.time())

        # Cancellazioni a gruppi di 50, una sola chiamata adb per gruppo.
        for start in range(0, len(to_delete), 50):
            batch = to_delete[start:start + 50]
            paths = [f"{REMOTE_ROOT}/{rel}" for rel in batch]
            adb_shell("rm -f " + " ".join(q(p) for p in paths), timeout=120)
            changed.extend(paths)
            JOB.update(done=JOB.done + len(batch), current=batch[-1])
        if to_delete:
            adb_shell(f"find {q(REMOTE_ROOT)} -mindepth 1 -type d -empty -delete", timeout=60)

        JOB.update(phase="Copia", started=time.time())
        for album, tracks in group_by_album(to_push):
            remote_dir = f"{REMOTE_ROOT}/{album}"
            JOB.update(current=album.replace("/", " — "))
            adb_shell(f"mkdir -p {q(remote_dir)}")
            # Più file nella stessa cartella con un solo processo adb.
            for start in range(0, len(tracks), PUSH_BATCH):
                batch = tracks[start:start + PUSH_BATCH]
                result = adb("push", *[t["path"] for t in batch], remote_dir + "/", timeout=1800)
                if result.returncode != 0:
                    JOB.errors.append(f"{album}: {(result.stderr or result.stdout).strip()[-300:]}")
                else:
                    changed.extend(f"{REMOTE_ROOT}/{t['rel']}" for t in batch)
                JOB.update(done=JOB.done + len(batch), bytes_done=JOB.bytes_done + sum(t["size"] for t in batch))

        if not changed:
            JOB.update(summary="Già tutto sincronizzato.")
        elif len(changed) > REBOOT_THRESHOLD:
            JOB.update(phase="Riavvio", current="Il telefono si riavvia per indicizzare la musica")
            adb("reboot", timeout=30)
            JOB.update(summary=f"{len(to_push)} brani copiati, {len(to_delete)} rimossi. "
                               "Il telefono si sta riavviando: alla riaccensione il Lettore mostra la libreria aggiornata.")
        else:
            JOB.update(phase="Indicizzazione", current="Il telefono aggiorna la libreria")
            media_scan(changed)
            JOB.update(summary=f"{len(to_push)} brani copiati, {len(to_delete)} rimossi.")
    except Exception as error:  # noqa: BLE001 — l'errore va mostrato nella pagina
        JOB.errors.append(str(error))
        JOB.update(summary="La sincronizzazione si è interrotta.")
    finally:
        JOB.update(running=False, phase="Fatto", current="")


# ------------------------------------------------------------------------ server

class State:
    """Libreria e contenuto del telefono, letti una volta e aggiornati su richiesta."""

    def __init__(self):
        self.lock = threading.Lock()
        self.artists: List[Dict] = []
        self.device: Dict = {}
        self.on_phone: Dict[str, int] = {}
        self.selected: List[str] = []
        self.loaded = False

    def refresh(self) -> None:
        artists = scan_library()
        device = device_info()
        on_phone = remote_files() if device.get("connected") else {}
        saved = load_json(SELECTION_FILE, None)
        known = {album["id"] for artist in artists for album in artist["albums"]}
        if saved is None:
            # Prima volta: la selezione parte da ciò che è già sul telefono.
            selected = sorted({"/".join(rel.split("/")[:2]) for rel in on_phone} & known)
        else:
            selected = [album_id for album_id in saved if album_id in known]
        with self.lock:
            self.artists, self.device, self.on_phone, self.selected = artists, device, on_phone, selected
            self.loaded = True

    def view(self) -> Dict:
        if not self.loaded:
            return {"loading": True}
        with self.lock:
            plan = make_plan(self.artists, self.selected, self.on_phone)
            artists = []
            for artist in self.artists:
                albums = []
                for album in artist["albums"]:
                    present = sum(1 for t in album["tracks"] if self.on_phone.get(t["rel"]) == t["size"])
                    albums.append({
                        "id": album["id"], "title": album["title"], "size": album["size"],
                        "count": len(album["tracks"]), "present": present,
                        "skipped": album["skipped"],
                    })
                artists.append({"name": artist["name"], "albums": albums})
            return {
                "library": str(LIBRARY), "libraryFound": LIBRARY.is_dir(),
                "remote": REMOTE_ROOT, "device": self.device,
                "artists": artists, "selected": self.selected,
                "plan": {k: plan[k] for k in ("deleteAlbums", "pushBytes", "deleteBytes", "selectedBytes")}
                | {"pushCount": len(plan["push"]), "deleteCount": len(plan["delete"])},
            }

    def poll_device(self) -> bool:
        """Controllo leggero del collegamento. True se è cambiato e lo stato è stato riletto."""
        if JOB.running:
            return False
        connected = False
        if ADB is not None:
            try:
                state = adb("get-state", timeout=5)
                connected = state.returncode == 0 and state.stdout.strip() == "device"
            except subprocess.TimeoutExpired:
                connected = False
        if self.loaded and connected != bool(self.device.get("connected")):
            self.refresh()
            return True
        return False

    def select(self, selected: List[str]) -> None:
        with self.lock:
            known = {album["id"] for artist in self.artists for album in artist["albums"]}
            self.selected = sorted(set(selected) & known)
            save_json(SELECTION_FILE, self.selected)

    def plan(self) -> Dict:
        with self.lock:
            return make_plan(self.artists, self.selected, self.on_phone)


STATE = State()


class Idle:
    """La pagina manda un segnale ogni pochi secondi; senza segnali il server si chiude."""

    def __init__(self):
        self.last = time.time()

    def ping(self) -> None:
        self.last = time.time()

    def watch(self, timeout: int) -> None:
        while True:
            time.sleep(5)
            if not JOB.running and time.time() - self.last > timeout:
                print("Pagina chiusa: arrivederci.")
                os._exit(0)


IDLE = Idle()


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):  # silenzioso nel Terminale
        pass

    def send(self, status: int, body: bytes, content_type: str) -> None:
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def send_json(self, value, status: int = 200) -> None:
        self.send(status, json.dumps(value, ensure_ascii=False).encode("utf-8"), "application/json; charset=utf-8")

    def read_json(self):
        length = int(self.headers.get("Content-Length", "0") or 0)
        return json.loads(self.rfile.read(length) or b"{}")

    def do_GET(self):
        path = urllib.parse.urlparse(self.path).path
        if path == "/":
            self.send(200, (HERE / "index.html").read_bytes(), "text/html; charset=utf-8")
        elif path.startswith("/font/"):
            name = os.path.basename(path)
            font = FONTS / name
            if font.suffix == ".otf" and font.is_file():
                self.send(200, font.read_bytes(), "font/otf")
            else:
                self.send(404, b"", "text/plain")
        elif path == "/api/state":
            self.send_json(STATE.view())
        elif path == "/api/progress":
            IDLE.ping()
            self.send_json(JOB.snapshot())
        elif path == "/api/ping":
            IDLE.ping()
            changed = STATE.poll_device()
            self.send_json({"changed": changed, "app": "lettore-sync"})
        else:
            self.send(404, b"", "text/plain")

    def do_POST(self):
        global LIBRARY, TARGET
        path = urllib.parse.urlparse(self.path).path
        if path == "/api/refresh":
            if JOB.running:
                return self.send_json({"error": "Sincronizzazione in corso"}, 409)
            STATE.refresh()
            self.send_json(STATE.view())
        elif path == "/api/library":
            if JOB.running:
                return self.send_json({"error": "Sincronizzazione in corso"}, 409)
            chosen = choose_library_folder()
            if chosen:
                LIBRARY = Path(chosen)
                save_config()
                STATE.refresh()
            self.send_json(STATE.view())
        elif path == "/api/target":
            if JOB.running:
                return self.send_json({"error": "Sincronizzazione in corso"}, 409)
            TARGET = self.read_json().get("id", "internal")
            save_config()
            STATE.refresh()
            self.send_json(STATE.view())
        elif path == "/api/select":
            STATE.select(self.read_json().get("selected", []))
            self.send_json(STATE.view())
        elif path == "/api/sync":
            if JOB.running:
                return self.send_json({"error": "Sincronizzazione già in corso"}, 409)
            if not STATE.device.get("connected"):
                return self.send_json({"error": "Telefono non collegato"}, 409)
            plan = STATE.plan()
            free = STATE.device.get("free", 0)
            if plan["pushBytes"] - plan["deleteBytes"] > free:
                return self.send_json({"error": "Spazio insufficiente nella destinazione scelta"}, 409)

            def work():
                run_sync(plan)
                STATE.refresh()

            threading.Thread(target=work, daemon=True).start()
            self.send_json({"started": True})
        else:
            self.send(404, b"", "text/plain")


def already_running(url: str) -> bool:
    try:
        with urllib.request.urlopen(url + "api/ping", timeout=2) as response:
            return json.load(response).get("app") == "lettore-sync"
    except (OSError, ValueError):
        return False


def main() -> None:
    parser = argparse.ArgumentParser(description="Sincronizza Lettore")
    parser.add_argument("--no-browser", action="store_true", help="non aprire il browser")
    parser.add_argument("--idle-exit", type=int, default=0, metavar="SECONDI",
                        help="chiude il server quando la pagina resta chiusa per questo tempo")
    args = parser.parse_args()

    url = f"http://127.0.0.1:{PORT}/"
    if already_running(url):
        # Secondo avvio: basta riportare in primo piano la pagina.
        if not args.no_browser:
            webbrowser.open(url)
        return

    print("Sincronizza Lettore")
    print(f"Libreria: {LIBRARY}")
    if not LIBRARY.is_dir():
        # Per esempio un disco esterno non collegato: la pagina lo segnala e permette di cambiarla.
        print("Cartella della libreria non trovata: collegala o scegline un'altra dalla pagina.")
    # La pagina si apre subito e mostra "Lettura…" mentre la libreria viene letta.
    threading.Thread(target=STATE.refresh, daemon=True).start()
    server = ThreadingHTTPServer(("127.0.0.1", PORT), Handler)
    print(f"In ascolto su {url}")
    if args.idle_exit:
        threading.Thread(target=IDLE.watch, args=(args.idle_exit,), daemon=True).start()
    if not args.no_browser:
        threading.Timer(0.3, lambda: webbrowser.open(url)).start()
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
