#!/usr/bin/env python3
"""Build the public, unconfigured workflow on a Mac with Shortcuts."""

import argparse
import plistlib
import re
import shutil
import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def sign(source, destination):
    if not shutil.which("shortcuts"):
        raise SystemExit("请在有「快捷指令」的 Mac 上签名。")
    if destination.exists():
        raise SystemExit("目标文件已存在。请换一个输出目录。")
    destination.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as root:
        raw = Path(root) / "ScreenshotLedger.shortcut"
        raw.write_bytes(plistlib.dumps(source, fmt=plistlib.FMT_BINARY, sort_keys=False))
        subprocess.run(
            [
                "shortcuts",
                "sign",
                "--mode",
                "anyone",
                "--input",
                str(raw),
                "--output",
                str(destination),
            ],
            check=True,
        )
    if not destination.is_file() or destination.stat().st_size < 2000:
        raise SystemExit("签名未生成可用的文件。")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ROOT / "build/截图记账.shortcut")
    args = parser.parse_args()
    source = plistlib.loads((ROOT / "ios/ScreenshotLedger.plist").read_bytes())
    questions = source["WFWorkflowImportQuestions"]
    if len(questions) != 3 or any(
        q.get("DefaultValue")
        or source["WFWorkflowActions"][q["ActionIndex"]]["WFWorkflowActionParameters"][
            q["ParameterKey"]
        ]["Value"]["string"]
        for q in questions
    ):
        raise SystemExit("请清空所有个人设置，禁止分发个人副本。")
    if re.search(r"(?i)(?:pt-|cli_|ou_|\.feishu\.cn/base/|/Users/)[\w.-]{6,}", str(source)):
        raise SystemExit("发现可能的个人信息，已停止签名。")
    sign(source, args.output)
