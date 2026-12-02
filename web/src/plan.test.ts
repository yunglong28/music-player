import { describe, expect, it } from "vitest";
import { makePlan, mp4Codec, parseFree, parseRemoteFiles, q, groupByAlbum, type Artist, type Track } from "./plan";

const track = (rel: string, size: number): Track => ({ rel, size, file: {} as File });
const artists: Artist[] = [
  {
    name: "Burial",
    albums: [
      { id: "Burial/Untrue", artist: "Burial", title: "Untrue", skipped: [], size: 30,
        tracks: [track("Burial/Untrue/01 Archangel.mp3", 10), track("Burial/Untrue/02 Near Dark.mp3", 20)] },
      { id: "Burial/Burial", artist: "Burial", title: "Burial", skipped: [], size: 5, tracks: [track("Burial/Burial/01 Distant Lights.mp3", 5)] },
    ],
  },
];

describe("makePlan", () => {
  it("copia solo ciò che manca o ha dimensione diversa", () => {
    const plan = makePlan(artists, ["Burial/Untrue"], new Map([["Burial/Untrue/01 Archangel.mp3", 10], ["Burial/Untrue/02 Near Dark.mp3", 19]]));
    expect(plan.push.map((t) => t.rel)).toEqual(["Burial/Untrue/02 Near Dark.mp3"]);
    expect(plan.delete).toEqual([]);
    expect(plan.selectedBytes).toBe(30);
  });

  it("toglie dal telefono gli album non scelti", () => {
    const plan = makePlan(artists, [], new Map([["Burial/Burial/01 Distant Lights.mp3", 5], ["Altro/Disco/a.mp3", 7]]));
    expect(plan.delete).toEqual(["Altro/Disco/a.mp3", "Burial/Burial/01 Distant Lights.mp3"]);
    expect(plan.deleteAlbums).toEqual(["Altro/Disco", "Burial/Burial"]);
    expect(plan.deleteBytes).toBe(12);
  });
});

describe("telefono", () => {
  it("legge l'elenco dei file sotto la radice", () => {
    const out = "123|/sdcard/Music/Lettore/A/B/c d.mp3\r\n9|/sdcard/Altro/x.mp3\nnoise\n";
    expect([...parseRemoteFiles(out, "/sdcard/Music/Lettore")]).toEqual([["A/B/c d.mp3", 123]]);
  });
  it("legge lo spazio libero", () => {
    expect(parseFree("Filesystem 1K-blocks Used Available Use% Mounted on\n/dev/fuse 100 40 60 40% /sdcard\n")).toBe(60 * 1024);
  });
  it("quota gli apostrofi", () => {
    expect(q("/a/l'album")).toBe(`'/a/l'\\''album'`);
  });
  it("raggruppa per album", () => {
    expect(groupByAlbum(artists[0].albums[0].tracks).map(([dir, t]) => [dir, t.length])).toEqual([["Burial/Untrue", 2]]);
  });
});

describe("mp4Codec", () => {
  const box = (type: string) => {
    const bytes = new Uint8Array(40);
    bytes.set([...("xxxxstsd")].map((c) => c.charCodeAt(0)), 0);
    bytes.set([...type].map((c) => c.charCodeAt(0)), 4 + 4 + 4 + 4 + 4);
    return bytes;
  };
  it("riconosce Apple Lossless e AAC", () => {
    expect(mp4Codec(box("alac"))).toBe("alac");
    expect(mp4Codec(box("mp4a"))).toBe("mp4a");
  });
  it("senza stsd non decide", () => {
    expect(mp4Codec(new Uint8Array(30))).toBeNull();
  });
});
