/** Logica pura della sincronizzazione: nessun accesso a file o telefono, così è testabile. */

export interface Track {
  /** Percorso relativo Artista/Album/file, uguale sul Mac e sul telefono. */
  rel: string;
  size: number;
  file: File;
}

export interface Skipped {
  name: string;
  why: "ALAC" | "protetto";
}

export interface Album {
  id: string;
  artist: string;
  title: string;
  tracks: Track[];
  skipped: Skipped[];
  size: number;
}

export interface Artist {
  name: string;
  albums: Album[];
}

export interface Plan {
  push: Track[];
  delete: string[];
  deleteAlbums: string[];
  pushBytes: number;
  deleteBytes: number;
  selectedBytes: number;
}

export const PLAYABLE = new Set([".mp3", ".m4a", ".aac", ".wav", ".flac", ".ogg", ".opus"]);
export const PROTECTED = new Set([".m4p"]);

/** Oltre questa soglia conviene riavviare: l'indicizzazione all'avvio è più rapida di mille notifiche. */
export const REBOOT_THRESHOLD = 150;

export function extension(name: string): string {
  const dot = name.lastIndexOf(".");
  return dot < 0 ? "" : name.slice(dot).toLowerCase();
}

export function albumOf(rel: string): string {
  return rel.split("/").slice(0, 2).join("/");
}

/** Il telefono deve contenere esattamente gli album scelti: copia ciò che manca o differisce, toglie il resto. */
export function makePlan(artists: Artist[], selected: Iterable<string>, onPhone: Map<string, number>): Plan {
  const chosen = new Set(selected);
  const wanted = new Map<string, Track>();
  for (const artist of artists) {
    for (const album of artist.albums) {
      if (!chosen.has(album.id)) continue;
      for (const track of album.tracks) wanted.set(track.rel, track);
    }
  }
  const push = [...wanted.values()].filter((t) => onPhone.get(t.rel) !== t.size);
  const del = [...onPhone.keys()].filter((rel) => !wanted.has(rel)).sort();
  return {
    push,
    delete: del,
    deleteAlbums: [...new Set(del.map(albumOf))].sort(),
    pushBytes: push.reduce((s, t) => s + t.size, 0),
    deleteBytes: del.reduce((s, rel) => s + (onPhone.get(rel) ?? 0), 0),
    selectedBytes: [...wanted.values()].reduce((s, t) => s + t.size, 0),
  };
}

/** Raggruppa per cartella Artista/Album mantenendo l'ordine. */
export function groupByAlbum(tracks: Track[]): [string, Track[]][] {
  const groups = new Map<string, Track[]>();
  for (const track of tracks) {
    const dir = track.rel.slice(0, track.rel.lastIndexOf("/"));
    const list = groups.get(dir);
    if (list) list.push(track);
    else groups.set(dir, [track]);
  }
  return [...groups.entries()];
}

/** Quota un percorso per la shell del telefono. */
export function q(path: string): string {
  return `'${path.replace(/'/g, `'\\''`)}'`;
}

/** Righe di `stat -c '%s|%n'` → percorso relativo e dimensione, solo sotto [root]. */
export function parseRemoteFiles(output: string, root: string): Map<string, number> {
  const prefix = root.replace(/\/+$/, "") + "/";
  const files = new Map<string, number>();
  for (const line of output.replace(/\r/g, "").split("\n")) {
    const bar = line.indexOf("|");
    if (bar < 0) continue;
    const size = line.slice(0, bar);
    const path = line.slice(bar + 1);
    if (/^\d+$/.test(size) && path.startsWith(prefix)) files.set(path.slice(prefix.length), Number(size));
  }
  return files;
}

/** Spazio libero in byte dall'uscita di `df -k`. */
export function parseFree(output: string): number {
  const lines = output.trim().split("\n");
  if (lines.length < 2) return 0;
  const parts = lines[lines.length - 1].trim().split(/\s+/);
  return parts.length >= 4 && /^\d+$/.test(parts[3]) ? Number(parts[3]) * 1024 : 0;
}

/** Script di notifica al MediaScanner per i file aggiunti o tolti. */
export function scanScript(paths: string[]): string {
  return paths
    .map((p) => `am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d ${q("file://" + p.split("/").map(encodeURIComponent).join("/"))} >/dev/null`)
    .join("\n") + "\n";
}

/**
 * Codec di un file MP4/M4A: cerca la prima voce di `stsd` dentro `moov`.
 * Restituisce il tipo a quattro lettere ("alac", "mp4a"…) o null.
 */
export function mp4Codec(moov: Uint8Array): string | null {
  for (let i = 0; i + 16 < moov.length; i++) {
    if (moov[i] === 0x73 && moov[i + 1] === 0x74 && moov[i + 2] === 0x73 && moov[i + 3] === 0x64) {
      // "stsd" + versione/flag (4) + numero voci (4) + dimensione voce (4) → tipo
      const at = i + 4 + 4 + 4 + 4;
      if (at + 4 > moov.length) return null;
      return String.fromCharCode(moov[at], moov[at + 1], moov[at + 2], moov[at + 3]);
    }
  }
  return null;
}
