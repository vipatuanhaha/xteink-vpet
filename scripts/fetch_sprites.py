import json
import pathlib
import sys
import urllib.error
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parents[1]
MONSTERS_PATH = ROOT / "app/src/main/assets/monsters.json"
PK_DIR = ROOT / "app/src/main/assets/sprites/pk"
DM_DIR = ROOT / "app/src/main/assets/sprites/dm"

PK_GRAY_URL = (
    "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/"
    "versions/generation-i/red-blue/gray/{dex}.png"
)
PK_FALLBACK_URL = (
    "https://raw.githubusercontent.com/PokeAPI/sprites/master/sprites/pokemon/"
    "versions/generation-i/red-blue/{dex}.png"
)


def download(url: str, dest: pathlib.Path) -> bool:
    try:
        req = urllib.request.Request(url, headers={"User-Agent": "xteink-vpet-ci/1.0"})
        with urllib.request.urlopen(req, timeout=15) as resp:
            data = resp.read()
        if not data:
            return False
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_bytes(data)
        return True
    except (urllib.error.URLError, TimeoutError, OSError):
        return False


def main() -> int:
    dm_base = ""
    for arg in sys.argv[1:]:
        if arg.startswith("--dm-base-url="):
            dm_base = arg.split("=", 1)[1].rstrip("/")

    if not MONSTERS_PATH.exists():
        print("monsters.json not found, skipping.")
        return 0

    data = json.loads(MONSTERS_PATH.read_text(encoding="utf-8"))
    for species_id, spec in data.items():
        source = spec.get("source", "")
        if source == "PK":
            dex = spec.get("dexId")
            if not dex:
                continue
            out = PK_DIR / f"{species_id}.png"
            if out.exists():
                continue
            ok = download(PK_GRAY_URL.format(dex=dex), out) or download(
                PK_FALLBACK_URL.format(dex=dex), out
            )
            print(f"[PK] {species_id} (#{dex}): {'OK' if ok else 'SKIP'}")
        elif source == "DM":
            key = spec.get("dmSpriteKey") or species_id.removeprefix("dm_")
            out = DM_DIR / f"{species_id}.png"
            if out.exists() or not dm_base:
                continue
            ok = download(f"{dm_base}/{key}.png", out)
            print(f"[DM] {species_id} ({key}): {'OK' if ok else 'SKIP'}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
