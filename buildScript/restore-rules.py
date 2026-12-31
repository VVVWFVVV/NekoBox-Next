"""复原 1.4.3-maint.3 锁定的两份规则资源。仅在两份下载均通过校验后写入。"""
import hashlib
import lzma
import tempfile
import urllib.request
from pathlib import Path

RULES = {
    "geoip": ("20261212", "093703c41bc539eefa0d6f70c20219166739608001716cc3ce746396e2ac63ed"),
    "geosite": ("20261231020451", "4ad7c2dd82ec36d21bcd87ce4c57e548dea735f6ec97339b50bc9c9129c50ee1"),
}


def restore(folder):
    folder.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=folder) as tmp:
        for name, (version, digest) in RULES.items():
            url = f"https://github.com/SagerNet/sing-{name}/releases/download/{version}/{name}.db"
            with urllib.request.urlopen(url, timeout=120) as response:
                data = response.read(64 * 1024 * 1024)
            if hashlib.sha256(data).hexdigest() != digest:
                raise ValueError(f"{name} 摘要不符，保留原有资源")
            (Path(tmp) / f"{name}.db.xz").write_bytes(lzma.compress(data, preset=7))
            (Path(tmp) / f"{name}.version.txt").write_bytes(version.encode("ascii"))
        for file in Path(tmp).iterdir():
            file.replace(folder / file.name)


if __name__ == "__main__":
    restore(Path(__file__).resolve().parents[1] / "app/src/main/assets/sing-box")
