"""Test dello strumento di sincronizzazione: piano, raggruppamento e una sincronizzazione
completa contro un telefono simulato (adb finto che scrive in una cartella temporanea)."""

import importlib
import os
import stat
import sys
import tempfile
import textwrap
import unittest
from pathlib import Path

HERE = Path(__file__).resolve().parent

FAKE_ADB = textwrap.dedent("""\
    #!/bin/bash
    P="$FAKE_PHONE"
    map() { local s="${1//\\/sdcard/$P/sdcard}"; s="${s//\\/storage/$P/storage}"; echo "${s//\\/data\\/local\\/tmp/$P/tmp}"; }
    case "$1" in
      get-state) echo device ;;
      push) shift; dst="$(map "${@: -1}")"; set -- "${@:1:$#-1}"
            if [[ "$dst" == */ ]]; then mkdir -p "$dst"; cp "$@" "$dst"; else mkdir -p "$(dirname "$dst")"; cp "$1" "$dst"; fi ;;
      reboot) echo reboot >> "$P/log" ;;
      shell) shift; cmd="$(map "$*")"; getprop() { echo SM-A600FN; }
             cd "$P"; PATH="$P/bin:$PATH" eval "$cmd" | sed "s#$P/sdcard#/sdcard#g; s#$P/storage#/storage#g" ;;
    esac
""")


def write_tree(root: Path, files):
    for rel, size in files.items():
        path = root / rel
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(b"x" * size)


class SyncTest(unittest.TestCase):

    def setUp(self):
        self.tmp = Path(tempfile.mkdtemp())
        self.library = self.tmp / "lib"
        self.phone = self.tmp / "phone"
        (self.phone / "sdcard").mkdir(parents=True)
        (self.phone / "storage" / "ABCD-1234").mkdir(parents=True)
        (self.phone / "tmp").mkdir()
        (self.phone / "bin").mkdir()
        am = self.phone / "bin" / "am"
        am.write_text(f"#!/bin/bash\necho \"am $*\" >> {self.phone}/log\n")
        am.chmod(am.stat().st_mode | stat.S_IEXEC)
        adb = self.tmp / "adb"
        adb.write_text(FAKE_ADB)
        adb.chmod(adb.stat().st_mode | stat.S_IEXEC)
        write_tree(self.library, {
            "Burial/Untrue/01 Archangel.mp3": 300,
            "Burial/Untrue/02 Near Dark.mp3": 400,
            "Burial/Untrue/03 Old.m4p": 10,
            "Burial/Rival Dealer/01 Rival Dealer.mp3": 500,
            "Cindy Lee/Diamond Jubilee/01 Diamond Jubilee.wav": 100,
            "Yung Lean & Bladee/Psykos/01 Coda.mp3": 200,
        })
        os.environ.update({
            "ADB": str(adb), "FAKE_PHONE": str(self.phone), "HOME": str(self.tmp / "home"),
            "LETTORE_LIBRARY": str(self.library),
        })
        sys.path.insert(0, str(HERE))
        import lettore_sync
        self.s = importlib.reload(lettore_sync)

    def phone_files(self):
        root = self.phone / "sdcard" / "Music" / "Lettore"
        return sorted(str(p.relative_to(root)) for p in root.rglob("*") if p.is_file())

    def test_library_scan_skips_protected_files(self):
        artists = self.s.scan_library()
        self.assertEqual(["Burial", "Cindy Lee", "Yung Lean & Bladee"], [a["name"] for a in artists])
        untrue = next(a for a in artists[0]["albums"] if a["title"] == "Untrue")
        self.assertEqual(2, len(untrue["tracks"]))
        self.assertEqual("protetto", untrue["skipped"][0]["why"])

    def test_group_by_album_keeps_order(self):
        tracks = [{"rel": "A/X/1"}, {"rel": "B/Y/1"}, {"rel": "A/X/2"}]
        self.assertEqual(["A/X", "B/Y"], [album for album, _ in self.s.group_by_album(tracks)])

    def test_plan_mirrors_selection(self):
        artists = self.s.scan_library()
        on_phone = {"Burial/Untrue/01 Archangel.mp3": 300, "Old/Album/x.mp3": 5}
        plan = self.s.make_plan(artists, ["Burial/Untrue"], on_phone)
        self.assertEqual(["Burial/Untrue/02 Near Dark.mp3"], [t["rel"] for t in plan["push"]])
        self.assertEqual(["Old/Album/x.mp3"], plan["delete"])
        self.assertEqual(["Old/Album"], plan["deleteAlbums"])

    def test_full_sync_round_trip(self):
        s = self.s
        s.STATE.refresh()
        self.assertTrue(s.STATE.device["connected"])
        s.STATE.select(["Burial/Untrue", "Yung Lean & Bladee/Psykos"])
        s.run_sync(s.STATE.plan())
        self.assertEqual([], s.JOB.errors)
        self.assertEqual([
            "Burial/Untrue/01 Archangel.mp3",
            "Burial/Untrue/02 Near Dark.mp3",
            "Yung Lean & Bladee/Psykos/01 Coda.mp3",
        ], self.phone_files())

        s.STATE.refresh()
        plan = s.STATE.plan()
        self.assertEqual(([], []), (plan["push"], plan["delete"]), "una seconda sincronizzazione non fa nulla")

        s.STATE.select(["Cindy Lee/Diamond Jubilee"])
        s.run_sync(s.STATE.plan())
        self.assertEqual(["Cindy Lee/Diamond Jubilee/01 Diamond Jubilee.wav"], self.phone_files())
        self.assertFalse((self.phone / "sdcard/Music/Lettore/Burial").exists(), "cartelle vuote rimosse")
        self.assertIn("MEDIA_SCANNER_SCAN_FILE", (self.phone / "log").read_text())


    def test_sd_card_is_offered_and_used(self):
        s = self.s
        s.STATE.refresh()
        targets = s.STATE.device["targets"]
        self.assertEqual(["internal", "sd:ABCD-1234"], [t["id"] for t in targets])
        s.TARGET = "sd:ABCD-1234"
        s.STATE.refresh()
        self.assertEqual("/storage/ABCD-1234/Music/Lettore", s.REMOTE_ROOT)
        s.STATE.select(["Burial/Rival Dealer"])
        s.run_sync(s.STATE.plan())
        sd = self.phone / "storage" / "ABCD-1234" / "Music" / "Lettore"
        self.assertTrue((sd / "Burial" / "Rival Dealer" / "01 Rival Dealer.mp3").is_file())
        self.assertEqual([], self.phone_files(), "la memoria interna resta intatta")

    def test_missing_sd_falls_back_to_internal(self):
        s = self.s
        s.TARGET = "sd:FFFF-0000"
        s.STATE.refresh()
        self.assertEqual("internal", s.STATE.device["target"])
        self.assertEqual("/sdcard/Music/Lettore", s.REMOTE_ROOT)

    def test_missing_library_does_not_crash(self):
        s = self.s
        s.LIBRARY = self.tmp / "disco-esterno-scollegato"
        s.STATE.refresh()
        view = s.STATE.view()
        self.assertFalse(view["libraryFound"])
        self.assertEqual([], view["artists"])


if __name__ == "__main__":
    unittest.main()
