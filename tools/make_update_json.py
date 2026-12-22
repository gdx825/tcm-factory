#!/usr/bin/env python3
"""
生成应用更新描述 `update.json`（放在仓库根目录）。
================================================

App 启动时会读取这个文件判断有没有新版本。每次发版、把 APK 放进 `apk/` 后跑一次：

    python3 tools/make_update_json.py
    python3 tools/make_update_json.py --notes-file 发布说明/v2.2.0.md

规则：
  * 版本号从 app/build.gradle.kts 读取，APK 默认取 apk/tcm-factory-v{versionName}.apk
  * 自动计算 APK 的字节数与 SHA-256，App 下载后会强制校验
  * 主下载地址走 jsDelivr，备用地址走 raw.githubusercontent，发布页走 Releases
  * 说明文件的每一行（去掉 `- ` 前缀）会成为更新弹窗里的要点
"""

from __future__ import annotations

import argparse
import hashlib
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
GRADLE = ROOT / "app/build.gradle.kts"


def read_version() -> tuple[int, str]:
    text = GRADLE.read_text(encoding="utf-8")
    code = int(re.search(r"versionCode\s*=\s*(\d+)", text).group(1))
    name = re.search(r'versionName\s*=\s*"([^"]+)"', text).group(1)
    return code, name


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def parse_notes(path: Path | None) -> list[str]:
    if not path or not path.exists():
        return []
    notes: list[str] = []
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith("#") or line.startswith(">") or line.startswith("```"):
            continue
        line = re.sub(r"^[-*·]\s*", "", line)
        line = line.replace("**", "").strip()
        if line:
            notes.append(line)
    return notes[:12]


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--apk", help="APK 路径（默认 apk/tcm-factory-v{versionName}.apk）")
    ap.add_argument("--notes-file", help="更新说明文件（Markdown/纯文本，可选）")
    ap.add_argument("--out", default=str(ROOT / "update.json"))
    args = ap.parse_args()

    version_code, version_name = read_version()
    apk = Path(args.apk) if args.apk else ROOT / f"apk/tcm-factory-v{version_name}.apk"
    if not apk.is_absolute():
        apk = (ROOT / apk).resolve()
    if not apk.exists():
        print(f"[错误] 找不到 APK：{apk}", file=sys.stderr)
        return 1

    size = apk.stat().st_size
    digest = sha256_file(apk)
    filename = apk.name

    manifest = {
        "schemaVersion": 1,
        "versionCode": version_code,
        "versionName": version_name,
        "apkUrl": f"https://cdn.jsdelivr.net/gh/gdx825/tcm-factory@main/apk/{filename}",
        "apkFallbackUrl": f"https://raw.githubusercontent.com/gdx825/tcm-factory/main/apk/{filename}",
        "apkSha256": digest,
        "apkSize": size,
        "releaseNotes": parse_notes(Path(args.notes_file)) if args.notes_file else [],
        "releaseUrl": "https://github.com/gdx825/tcm-factory/releases/latest",
    }

    out = Path(args.out)
    out.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"已生成 {out}")
    print(f"  版本：v{version_name}（versionCode {version_code}）")
    print(f"  APK ：{apk.name}  {size} 字节")
    print(f"  SHA ：{digest}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
