import { chooseLibrary, hasPermission, savedLibrary, scanLibrary } from "./library";
import { Phone, supported, type Target } from "./phone";
import { REBOOT_THRESHOLD, albumOf, groupByAlbum, makePlan, q, scanScript, type Artist, type Plan } from "./plan";

const $ = <T extends HTMLElement = HTMLElement>(id: string) => document.getElementById(id) as T;

const SELECTION_KEY = "lettore.selection";
const TARGET_KEY = "lettore.target";


let library: FileSystemDirectoryHandle | undefined;
let artists: Artist[] = [];
let libraryState: "none" | "locked" | "reading" | "ready" = "none";
let phone: Phone | undefined;
let phoneError = "";
let targets: Target[] = [];
let target: Target | undefined;
let onPhone = new Map<string, number>();
let selected = new Set<string>(JSON.parse(localStorage.getItem(SELECTION_KEY) ?? "null") ?? []);
let firstSelection = localStorage.getItem(SELECTION_KEY) === null;
let onlyPhone = false;
let syncing = false;
const open = new Set<string>();

const gb = (bytes: number) =>
  bytes >= 1e9 ? (bytes / 1e9).toFixed(1).replace(".", ",") + " GB" : bytes >= 1e6 ? Math.round(bytes / 1e6) + " MB" : Math.round(bytes / 1e3) + " kB";
const esc = (s: string) => s.replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" })[c]!);

function saveSelection() {
  localStorage.setItem(SELECTION_KEY, JSON.stringify([...selected]));
  firstSelection = false;
}

function plan(): Plan {
  return makePlan(artists, selected, onPhone);
}

// ------------------------------------------------------------------ libreria

async function loadLibrary(ask: boolean) {
  library ??= await savedLibrary();
  if (!library) {
    libraryState = "none";
    return render();
  }
  if (!(await hasPermission(library, ask))) {
    libraryState = "locked";
    return render();
  }
  libraryState = "reading";
  render();
  artists = await scanLibrary(library, (name) => ($("list").innerHTML = `<div class="empty">Lettura della libreria… ${esc(name)}</div>`));
  libraryState = "ready";
  adoptPhoneSelection();
  render();
}

/** Prima volta: la selezione parte da ciò che è già sul telefono. */
function adoptPhoneSelection() {
  if (!firstSelection || libraryState !== "ready" || !phone) return;
  const known = new Set(artists.flatMap((a) => a.albums.map((b) => b.id)));
  selected = new Set([...onPhone.keys()].map(albumOf).filter((id) => known.has(id)));
  saveSelection();
}

// ------------------------------------------------------------------ telefono

async function connect(pick: boolean) {
  if (!supported) {
    phoneError = "Questo browser non può usare l'USB: apri la pagina in Chrome.";
    return render();
  }
  try {
    phoneError = "";
    $("device").textContent = "Collegamento… se il telefono lo chiede, tocca Consenti.";
    const next = await Phone.connect(pick);
    if (!next) {
      phone = undefined;
      return render();
    }
    phone = next;
    phone.disconnected.then(() => {
      if (phone === next) {
        phone = undefined;
        onPhone = new Map();
        render();
      }
    });
    await readPhone();
  } catch (error) {
    phone = undefined;
    phoneError = error instanceof Error ? error.message : String(error);
    render();
  }
}

async function readPhone() {
  if (!phone) return;
  targets = await phone.targets();
  const wanted = localStorage.getItem(TARGET_KEY) ?? "internal";
  target = targets.find((t) => t.id === wanted) ?? targets[0];
  onPhone = await phone.files(target.root);
  adoptPhoneSelection();
  render();
}

navigator.usb?.addEventListener("connect", () => !phone && !syncing && connect(false));

// ------------------------------------------------------------------ interfaccia

function renderHeader() {
  const device = $("device");
  if (phone && target) {
    device.innerHTML = `<span class="dot on"></span>${esc(phone.model)} collegato · ${gb(target.free)} liberi`;
  } else {
    const reason = phoneError || "Telefono non collegato";
    device.innerHTML = `<span class="dot"></span>${esc(reason)} <button id="connect">Collega telefono</button>`;
    $("connect").onclick = () => connect(true);
  }
  const lib = $("library");
  lib.classList.toggle("missing", libraryState === "none" || libraryState === "locked");
  lib.textContent = library ? library.name : "Nessuna cartella scelta";
  $("unlock").style.display = libraryState === "locked" ? "" : "none";
  $("targetRow").style.display = targets.length > 1 ? "" : "none";
  $("targets").innerHTML = targets
    .map((t) => `<button data-target="${esc(t.id)}" class="${t.id === target?.id ? "toggled" : ""}">${esc(t.label)} · ${gb(t.free)} liberi</button>`)
    .join("");
}

function renderStats(p: Plan) {
  const parts = [`Selezionati <b>${gb(p.selectedBytes)}</b>`];
  if (p.push.length) parts.push(`da copiare <b>${p.push.length} brani · ${gb(p.pushBytes)}</b>`);
  if (p.delete.length) parts.push(`da rimuovere <b>${p.delete.length} brani</b>`);
  if (phone && !p.push.length && !p.delete.length) parts.push("telefono già allineato");
  $("stats").innerHTML = parts.join(" · ");
  $<HTMLButtonElement>("sync").disabled = !phone || libraryState !== "ready" || syncing || (!p.push.length && !p.delete.length);
}

function render() {
  renderHeader();
  renderStats(plan());
  const list = $("list");
  if (libraryState === "none") {
    list.innerHTML = `<div class="empty">Scegli la cartella della musica: di solito Musica › Music › Media › Music.<br><br><button id="pick" class="primary">Scegli cartella</button></div>`;
    $("pick").onclick = pickLibrary;
    return;
  }
  if (libraryState === "locked") {
    list.innerHTML = `<div class="empty">Chrome chiede di nuovo il permesso per leggere ${esc(library!.name)}.<br><br><button id="allow" class="primary">Consenti lettura</button></div>`;
    $("allow").onclick = () => loadLibrary(true);
    return;
  }
  if (libraryState === "reading") return;

  const query = $<HTMLInputElement>("search").value.trim().toLowerCase();
  const rows: string[] = [];
  for (const artist of artists) {
    const albums = artist.albums.filter(
      (a) =>
        (!query || artist.name.toLowerCase().includes(query) || a.title.toLowerCase().includes(query)) &&
        (!onlyPhone || a.tracks.some((t) => onPhone.has(t.rel))),
    );
    if (!albums.length) continue;
    const on = artist.albums.filter((a) => selected.has(a.id)).length;
    const box = on === 0 ? "" : on === artist.albums.length ? "on" : "part";
    const expanded = open.has(artist.name) || !!query || onlyPhone;
    const size = artist.albums.reduce((s, a) => s + a.size, 0);
    rows.push(`<div class="row artist" data-artist="${esc(artist.name)}">
      <span class="chev">${expanded ? "▾" : "▸"}</span>
      <span class="box ${box}" data-toggle-artist="${esc(artist.name)}"></span>
      <span class="name">${esc(artist.name)}</span>
      <span class="meta">${artist.albums.length} album · ${gb(size)}</span></div>`);
    if (!expanded) continue;
    for (const album of albums) {
      const present = album.tracks.filter((t) => onPhone.get(t.rel) === t.size).length;
      let tag = "";
      if (present && present === album.tracks.length) tag = '<span class="tag dark">sul telefono</span>';
      else if (present) tag = `<span class="tag">${present}/${album.tracks.length} sul telefono</span>`;
      rows.push(`<div class="row album" data-album="${esc(album.id)}">
        <span class="box ${selected.has(album.id) ? "on" : ""}"></span>
        <span class="name">${esc(album.title)}${tag}</span>
        <span class="meta">${album.tracks.length} brani · ${gb(album.size)}</span></div>`);
      if (album.skipped.length) {
        const alac = album.skipped.filter((s) => s.why === "ALAC").length;
        const bits = [];
        if (alac) bits.push(`${alac} in Apple Lossless`);
        if (album.skipped.length - alac) bits.push(`${album.skipped.length - alac} protetti`);
        rows.push(`<div class="note">Saltati: ${bits.join(", ")}</div>`);
      }
    }
  }
  list.innerHTML = rows.join("") || `<div class="empty">${query ? "Nessun risultato." : "Nessun album trovato in " + esc(library!.name) + ": servono cartelle Artista › Album."}</div>`;
}

async function pickLibrary() {
  try {
    library = await chooseLibrary();
  } catch {
    return; // finestra chiusa senza scegliere
  }
  firstSelection = localStorage.getItem(SELECTION_KEY) === null;
  await loadLibrary(true);
}

function setSelection(next: Set<string>) {
  selected = next;
  saveSelection();
  render();
}

$("list").addEventListener("click", (event) => {
  const el = event.target as HTMLElement;
  const artistBox = el.closest<HTMLElement>("[data-toggle-artist]");
  if (artistBox) {
    const artist = artists.find((a) => a.name === artistBox.dataset.toggleArtist)!;
    const ids = artist.albums.map((a) => a.id);
    const allOn = ids.every((id) => selected.has(id));
    const next = new Set(selected);
    ids.forEach((id) => (allOn ? next.delete(id) : next.add(id)));
    return setSelection(next);
  }
  const albumRow = el.closest<HTMLElement>("[data-album]");
  if (albumRow) {
    const next = new Set(selected);
    const id = albumRow.dataset.album!;
    if (next.has(id)) next.delete(id);
    else next.add(id);
    return setSelection(next);
  }
  const artistRow = el.closest<HTMLElement>("[data-artist]");
  if (artistRow) {
    const name = artistRow.dataset.artist!;
    if (open.has(name)) open.delete(name);
    else open.add(name);
    render();
  }
});

$("search").addEventListener("input", render);
$("changeLibrary").onclick = pickLibrary;
$("unlock").onclick = () => loadLibrary(true);
$("targets").addEventListener("click", async (event) => {
  const button = (event.target as HTMLElement).closest<HTMLElement>("[data-target]");
  if (!button || button.dataset.target === target?.id) return;
  localStorage.setItem(TARGET_KEY, button.dataset.target!);
  $("device").textContent = "Lettura della destinazione…";
  await readPhone();
});
$("filter").onclick = () => {
  onlyPhone = !onlyPhone;
  $("filter").classList.toggle("toggled", onlyPhone);
  render();
};
document.addEventListener("keydown", (e) => {
  const search = $<HTMLInputElement>("search");
  if (e.key === "/" && document.activeElement !== search) {
    e.preventDefault();
    search.focus();
  }
  if (e.key === "Escape") {
    search.value = "";
    search.blur();
    render();
  }
});
$("all").onclick = () => setSelection(new Set(artists.flatMap((a) => a.albums.map((b) => b.id))));
$("none").onclick = () => setSelection(new Set());
$("reload").onclick = async () => {
  $("device").textContent = "Lettura…";
  await Promise.all([loadLibrary(true), phone ? readPhone() : connect(false)]);
};

// ------------------------------------------------------------------ sincronizzazione

$("sync").onclick = () => {
  const p = plan();
  if (!p.deleteAlbums.length) return start(p);
  $("confirmText").textContent = `${p.delete.length} brani di ${p.deleteAlbums.length} album non spuntati verranno tolti dal telefono. Sul Mac restano.`;
  $("confirmList").innerHTML = p.deleteAlbums.map((a) => `<li>${esc(a.replace("/", " — "))}</li>`).join("");
  $("confirm").classList.add("show");
  $("go").onclick = () => {
    $("confirm").classList.remove("show");
    start(p);
  };
};
$("cancel").onclick = () => $("confirm").classList.remove("show");

window.addEventListener("beforeunload", (event) => {
  if (syncing) event.preventDefault();
});

function progress(phase: string, current: string, done: number, total: number, bytesDone: number, bytesTotal: number, started: number) {
  $("phase").textContent = phase;
  $("current").textContent = current || " ";
  const fraction = bytesTotal ? bytesDone / bytesTotal : total ? done / total : 0;
  $("fill").style.width = `${Math.round(fraction * 100)}%`;
  const parts = [];
  if (total) parts.push(`${done} di ${total} brani`);
  if (bytesTotal) parts.push(`${gb(bytesDone)} di ${gb(bytesTotal)}`);
  const elapsed = (Date.now() - started) / 1000;
  if (bytesDone && elapsed > 2 && bytesDone < bytesTotal) {
    const remaining = (elapsed * (bytesTotal - bytesDone)) / bytesDone;
    parts.push(remaining < 60 ? "meno di un minuto" : `circa ${Math.round(remaining / 60)} min`);
  }
  $("count").textContent = parts.join(" · ") || " ";
}

async function start(p: Plan) {
  if (!phone || !target) return;
  const device = phone;
  const root = target.root;
  syncing = true;
  $("running").classList.add("show");
  $("close").style.display = "none";
  $("summary").textContent = "";
  const errors: string[] = [];
  const showErrors = () => ($("errors").textContent = errors.slice(-20).join("\n"));
  showErrors();
  const changed: string[] = [];
  const total = p.delete.length + p.push.length;
  let done = 0;
  let bytesDone = 0;
  let started = Date.now();
  try {
    for (let i = 0; i < p.delete.length; i += 50) {
      const batch = p.delete.slice(i, i + 50).map((rel) => `${root}/${rel}`);
      await device.shell("rm -f " + batch.map(q).join(" "));
      changed.push(...batch);
      done += batch.length;
      progress("Rimozione", p.delete[Math.min(i + 49, p.delete.length - 1)], done, total, 0, p.pushBytes, started);
    }
    if (p.delete.length) await device.shell(`find ${q(root)} -mindepth 1 -type d -empty -delete`);

    started = Date.now();
    for (const [album, tracks] of groupByAlbum(p.push)) {
      await device.shell(`mkdir -p ${q(`${root}/${album}`)}`);
      for (const track of tracks) {
        progress("Copia", album.replace("/", " — "), done, total, bytesDone, p.pushBytes, started);
        try {
          await device.push(track.file, `${root}/${track.rel}`);
          changed.push(`${root}/${track.rel}`);
        } catch (error) {
          errors.push(`${track.rel}: ${error instanceof Error ? error.message : error}`);
          showErrors();
        }
        done += 1;
        bytesDone += track.size;
      }
    }
    progress("Copia", "", done, total, bytesDone, p.pushBytes, started);

    const copied = p.push.length - errors.length;
    if (!changed.length) {
      $("summary").textContent = errors.length ? "Nessun brano copiato." : "Già tutto sincronizzato.";
    } else if (changed.length > REBOOT_THRESHOLD) {
      $("phase").textContent = "Riavvio";
      await device.reboot();
      $("summary").textContent = `${copied} brani copiati, ${p.delete.length} rimossi. Il telefono si sta riavviando: alla riaccensione il Lettore mostra la libreria aggiornata.`;
    } else {
      $("phase").textContent = "Indicizzazione";
      $("current").textContent = "Il telefono aggiorna la libreria";
      await device.writeText("/data/local/tmp/lettore_scan.sh", scanScript(changed));
      await device.shell("sh /data/local/tmp/lettore_scan.sh; rm /data/local/tmp/lettore_scan.sh");
      $("summary").textContent = `${copied} brani copiati, ${p.delete.length} rimossi.`;
    }
  } catch (error) {
    errors.push(error instanceof Error ? error.message : String(error));
    showErrors();
    $("summary").textContent = "La sincronizzazione si è interrotta.";
  } finally {
    syncing = false;
    $("phase").textContent = "Fatto";
    $("current").textContent = " ";
    $("fill").style.width = "100%";
    $("close").style.display = "";
  }
}

$("close").onclick = async () => {
  $("running").classList.remove("show");
  if (phone) await readPhone().catch(() => undefined);
  render();
};

// ------------------------------------------------------------------ avvio

if (!("showDirectoryPicker" in window) || !supported) {
  document.body.innerHTML = `<main><h1>Sincronizza Lettore</h1><p class="sub">Apri questa pagina in Google Chrome sul Mac: serve per leggere la cartella della musica e parlare con il telefono via USB.</p></main>`;
} else {
  render();
  loadLibrary(false);
  connect(false);
}
