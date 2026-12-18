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


# These properties have a single implementation in the local Android interpreter.
# Fail visibly when a Shortcuts edit would require different Java behavior.
FIXED = {
    "getitemfromlist": {"WFItemSpecifier": "First Item"},
    "text.split": {"WFTextSeparator": "New Lines"},
    "text.replace": {"WFReplaceTextRegularExpression": True},
    "text.match.getgroup": {"WFGetGroupType": "Group At Index"},
    "count": {"WFCountType": "Items"},
    "ask": {"WFInputType": "Text", "WFAllowsMultilineText": False},
    "image.resize": {
        "WFImageResizeKey": "Percentage",
        "WFImageResizePercentage": "150",
    },
}


def validate(name, p, index):
    def require(key, choices):
        value = p.get(key)
        if not any(
            type(value) is type(choice) and value == choice for choice in choices
        ):
            raise SystemExit(
                f"第 {index + 1} 个动作 {name} 的 {key} 超出安卓解释器支持的范围。"
            )

    for key, expected in FIXED.get(name, {}).items():
        require(key, (expected,))
    if name == "conditional":
        require("WFControlFlowMode", (0, 1, 2))
        require("WFCondition", (100, 101) if p["WFControlFlowMode"] == 0 else (None,))
    if name == "repeat.each":
        require("WFControlFlowMode", (0, 2))
    if name == "choosefromlist":
        require("WFChooseFromListActionSelectMultiple", (True, False))
        require(
            "WFChooseFromListActionSelectAll",
            (True,) if p["WFChooseFromListActionSelectMultiple"] else (None,),
        )
    if name == "text.match.getgroup":
        require("WFGroupIndex", range(1, 100))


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
    for index in range(start, end):
        name, action = names[index], actions[index]
        if name not in ALLOWED:
            raise SystemExit("未识别的动作 " + name)
        p = action["WFWorkflowActionParameters"].copy()
        validate(name, p, index)
        if name == "alert":
            p = {"UUID": p["UUID"]}
        if name == "ask":
            p.pop("WFAskActionPrompt", None)
            # Match the blank merchant prompt by data flow, independent of action numbers.
            following = actions[index + 1]["WFWorkflowActionParameters"]
            if (
                names[index + 1] == "setvariable"
                and following.get("WFVariableName") == "商家"
                and following["WFInput"]["Value"].get("OutputUUID") == p["UUID"]
                and p["WFAskActionDefaultAnswer"]["Value"]["string"] == ""
            ):
                p["LedgerMerchantFallback"] = True
        if name == "choosefromlist":
            p.pop("WFChooseFromListActionPrompt", None)
        graph.append([name, p])
    if sum(1 for _, p in graph if p.get("LedgerMerchantFallback")) != 1:
        raise SystemExit("未找到唯一的空白商家输入动作。")
    serialized = json.dumps(graph, ensure_ascii=False, separators=(",", ":"))
    codes = {}
    serialized = re.sub(
        r"(?i)[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}",
        lambda m: codes.setdefault(m[0], "k" + str(len(codes))),
        serialized,
    )
    if re.search(
        r"base-api\.feishu\.cn|file_token|Authorization|/base/|record_id|WFURL",
        serialized,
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
