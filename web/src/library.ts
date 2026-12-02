import { PLAYABLE, PROTECTED, extension, mp4Codec, type Album, type Artist, type Skipped, type Track } from "./plan";
import * as store from "./store";

const LIBRARY_KEY = "library";
const CODECS_KEY = "codecs";

/** La cartella scelta l'ultima volta, se c'è. */
export async function savedLibrary(): Promise<FileSystemDirectoryHandle | undefined> {
  return store.get<FileSystemDirectoryHandle>(LIBRARY_KEY);
}

/** Finestra di Chrome per scegliere la cartella della libreria. */
export async function chooseLibrary(): Promise<FileSystemDirectoryHandle> {
  const handle = await window.showDirectoryPicker({ id: "lettore-libreria", mode: "read", startIn: "music" });
  await store.set(LIBRARY_KEY, handle);
  return handle;
}

/** Chrome chiede di nuovo il permesso di lettura a ogni visita: serve un clic. */
export async function hasPermission(handle: FileSystemDirectoryHandle, ask: boolean): Promise<boolean> {
  if ((await handle.queryPermission({ mode: "read" })) === "granted") return true;
  return ask && (await handle.requestPermission({ mode: "read" })) === "granted";
}

async function dirs(handle: FileSystemDirectoryHandle): Promise<FileSystemDirectoryHandle[]> {
  const out: FileSystemDirectoryHandle[] = [];
  for await (const entry of handle.values()) {
    if (entry.kind === "directory" && !entry.name.startsWith(".")) out.push(entry as FileSystemDirectoryHandle);
  }
  return out.sort((a, b) => a.name.localeCompare(b.name, "it"));
}

async function files(handle: FileSystemDirectoryHandle): Promise<File[]> {
  const out: File[] = [];
  for await (const entry of handle.values()) {
    if (entry.kind === "file" && !entry.name.startsWith(".")) out.push(await (entry as FileSystemFileHandle).getFile());
  }
  return out.sort((a, b) => a.name.localeCompare(b.name, "it", { numeric: true }));
}

/** Legge solo l'atomo `moov` del file, senza caricare l'audio. */
async function codecOf(file: File): Promise<string | null> {
  let offset = 0;
  while (offset + 8 <= file.size) {
    const head = new DataView(await file.slice(offset, offset + 16).arrayBuffer());
    let size = head.getUint32(0);
    const type = String.fromCharCode(head.getUint8(4), head.getUint8(5), head.getUint8(6), head.getUint8(7));
    let header = 8;
    if (size === 1) {
      size = Number(head.getBigUint64(8));
      header = 16;
    } else if (size === 0) {
      size = file.size - offset;
    }
    if (size < header) return null;
    if (type === "moov") return mp4Codec(new Uint8Array(await file.slice(offset, offset + size).arrayBuffer()));
    offset += size;
  }
  return null;
}

let codecCache: Record<string, string> | undefined;

async function isAlac(file: File, rel: string): Promise<boolean> {
  codecCache ??= (await store.get<Record<string, string>>(CODECS_KEY)) ?? {};
  const key = `${rel}|${file.size}|${file.lastModified}`;
  if (!(key in codecCache)) codecCache[key] = (await codecOf(file).catch(() => null)) === "alac" ? "alac" : "other";
  return codecCache[key] === "alac";
}

/** Artista/Album/brani, come li organizza l'app Musica. */
export async function scanLibrary(root: FileSystemDirectoryHandle, onProgress: (artist: string) => void): Promise<Artist[]> {
  const artists: Artist[] = [];
  for (const artistDir of await dirs(root)) {
    onProgress(artistDir.name);
    const albums: Album[] = [];
    for (const albumDir of await dirs(artistDir)) {
      const tracks: Track[] = [];
      const skipped: Skipped[] = [];
      for (const file of await files(albumDir)) {
        const ext = extension(file.name);
        const rel = `${artistDir.name}/${albumDir.name}/${file.name}`;
        if (PROTECTED.has(ext)) skipped.push({ name: file.name, why: "protetto" });
        else if (ext === ".m4a" && (await isAlac(file, rel))) skipped.push({ name: file.name, why: "ALAC" });
        else if (PLAYABLE.has(ext)) tracks.push({ rel, size: file.size, file });
      }
      if (tracks.length || skipped.length) {
        albums.push({
          id: `${artistDir.name}/${albumDir.name}`,
          artist: artistDir.name,
          title: albumDir.name,
          tracks,
          skipped,
          size: tracks.reduce((s, t) => s + t.size, 0),
        });
      }
    }
    if (albums.length) artists.push({ name: artistDir.name, albums });
  }
  if (codecCache) await store.set(CODECS_KEY, codecCache);
  return artists;
}
