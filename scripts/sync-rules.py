#!/usr/bin/env python3
"""Extract only the local parsing subgraph from the Shortcuts source."""

import argparse
import json
import plistlib
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DEST = ROOT / "android/app/src/main/assets/rules.json"
ALLOWED = {
    "extracttextfromimage",
    "image.resize",
    "gettext",
    "setvariable",
    "appendvariable",
    "conditional",
    "repeat.each",
    "text.match",
    "text.replace",
    "count",
    "getitemfromlist",
    "text.match.getgroup",
    "text.split",
    "choosefromlist",
    "ask",
    "alert",
    "exit",
}


def extract():
    actions = plistlib.loads((ROOT / "ios/ScreenshotLedger.plist").read_bytes())[
        "WFWorkflowActions"
    ]
    names = [a["WFWorkflowActionIdentifier"].split("actions.")[1] for a in actions]
    start = names.index("extracttextfromimage")
    end = start + 776
    if names[end] != "gettext" or "本次识别结果" not in str(actions[end]):
        raise SystemExit("识别区间已变化，请重新核对边界。")
    graph = []
    for name, action in zip(names[start:end], actions[start:end]):
        if name not in ALLOWED:
            raise SystemExit("未识别的动作 " + name)
        p = action["WFWorkflowActionParameters"].copy()
        if name == "alert":
            p = {"UUID": p["UUID"]}
        if name == "ask":
            p.pop("WFAskActionPrompt", None)
        if name == "choosefromlist":
            p.pop("WFChooseFromListActionPrompt", None)
        graph.append([name, p])
    serialized = json.dumps(graph, ensure_ascii=False, separators=(",", ":"))
    codes = {}
    serialized = re.sub(
        r"(?i)[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}",
        lambda m: codes.setdefault(m[0], "k" + str(len(codes))),
        serialized,
    )
    if re.search(
        r"base-api\.feishu\.cn|file_token|Authorization|/base/|record_id|WFURL", serialized
    ):
        raise SystemExit("发现非本地识别动作。")
    return serialized.encode("utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    data = extract()
    if args.check:
        if not DEST.is_file() or DEST.read_bytes() != data:
            raise SystemExit("安卓识别规则需要重新生成。")
        print("两个客户端的 776 个识别动作相同。")
    else:
        DEST.write_bytes(data)
