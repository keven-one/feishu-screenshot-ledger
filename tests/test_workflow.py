"""Regression checks for the shared shortcut. No account, network or Apple apps required."""

import copy
import json
import plistlib
import re
import runpy
import unittest
from pathlib import Path
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[1]
wf = plistlib.loads((ROOT / "ios/ScreenshotLedger.plist").read_bytes())
actions = wf["WFWorkflowActions"]
names = [a["WFWorkflowActionIdentifier"].split("actions.")[1] for a in actions]
params = [a["WFWorkflowActionParameters"] for a in actions]


class WorkflowTests(unittest.TestCase):
    def test_visible_config_and_questions(self):
        questions = wf["WFWorkflowImportQuestions"]
        self.assertEqual([q["ActionIndex"] for q in questions], [1, 3, 5])
        for q, words in zip(
            questions,
            [
                ["pt-", "自定义插件", "获取授权码"],
                ["称呼", "小林", "留空"],
                ["收支明细", "/base/", "table="],
            ],
        ):
            i = q["ActionIndex"]
            self.assertEqual(names[i - 1 : i + 1], ["comment", "gettext"])
            self.assertEqual(q["DefaultValue"], "")
            self.assertEqual(params[i][q["ParameterKey"]]["Value"]["string"], "")
            for word in words:
                self.assertIn(word, params[i - 1]["WFCommentActionText"])
                self.assertIn(word, q["Text"])

    def test_missing_key_help_is_before_capture(self):
        menu = names.index("choosefrommenu")
        capture = names.index("takescreenshot")
        self.assertIn("查看获取步骤", params[menu]["WFMenuItems"])
        self.assertIn("自定义插件", params[menu]["WFMenuPrompt"]["Value"]["string"])
        self.assertLess(menu, capture)
        self.assertIn("exit", names[menu:capture])
        self.assertEqual(names[:capture].count("downloadurl"), 0)
        first = names.index("url")
        self.assertEqual(
            params[first]["WFURLActionURL"]["Value"]["string"],
            "https://github.com/keven-one/feishu-screenshot-ledger/blob/main/docs/setup.md#key",
        )

    def test_no_private_defaults_and_two_writes(self):
        self.assertEqual(
            wf["WFWorkflowInputContentItemClasses"], ["WFImageContentItem"]
        )
        self.assertEqual(wf["WFWorkflowTypes"], ["ActionExtension"])
        self.assertNotRegex(
            str(wf), r"(?i)(?:pt-|cli_|ou_|[.]feishu.cn/base/|/Users/)[\w.-]{6,}"
        )
        self.assertEqual(names.count("downloadurl"), 2)
        for name, p in zip(names, params):
            if "VariableName': 'Token'" in str(p) and name not in (
                "setvariable",
                "text.match",
            ):
                self.assertEqual(name, "downloadurl")
            if name == "downloadurl":
                self.assertEqual(p["WFHTTPMethod"], "POST")
                self.assertIn("Bearer", str(p["WFHTTPHeaders"]))
        self.assertIn("client_token=", str(params))
        self.assertIn("&record=", str(params))
        self.assertIn("查看账单", str(params))

    def test_references_and_control_flow(self):
        groups, ids = [], set()
        for p in params:
            for key in re.findall("'OutputUUID': '([^']+)'", str(p)):
                self.assertIn(key, ids)
            self.assertNotIn(p["UUID"], ids)
            ids.add(p["UUID"])
            if "GroupingIdentifier" in p:
                g, mode = p["GroupingIdentifier"], p["WFControlFlowMode"]
                if mode == 0:
                    groups.append(g)
                else:
                    self.assertEqual(groups[-1], g)
                    if mode == 2:
                        groups.pop()
        self.assertFalse(groups)

    def test_sync_rejects_unsupported_action_settings(self):
        extract = runpy.run_path(str(ROOT / "scripts/sync-rules.py"))["extract"]
        for name, key, value in [
            ("getitemfromlist", "WFItemSpecifier", "Last Item"),
            ("text.replace", "WFReplaceTextRegularExpression", False),
            ("text.split", "WFTextSeparator", "Spaces"),
            ("count", "WFCountType", "Words"),
            ("text.match.getgroup", "WFGetGroupType", "All Groups"),
            ("conditional", "WFCondition", 4),
            ("choosefromlist", "WFChooseFromListActionSelectAll", False),
        ]:
            with self.subTest(action=name, key=key):
                changed = copy.deepcopy(wf)
                index = next(
                    i
                    for i in range(names.index("extracttextfromimage"), len(names))
                    if names[i] == name and key in params[i]
                )
                changed["WFWorkflowActions"][index]["WFWorkflowActionParameters"][
                    key
                ] = value
                with (
                    patch("plistlib.loads", return_value=changed),
                    self.assertRaises(SystemExit),
                ):
                    extract()

    def test_merchant_fallback_follows_variable_reference(self):
        extract = runpy.run_path(str(ROOT / "scripts/sync-rules.py"))["extract"]
        shifted = copy.deepcopy(wf)
        shifted["WFWorkflowActions"].insert(0, copy.deepcopy(actions[0]))
        with patch("plistlib.loads", return_value=shifted):
            graph = json.loads(extract())
        points = [
            i
            for i, (name, p) in enumerate(graph)
            if name == "ask" and p.get("LedgerMerchantFallback")
        ]
        self.assertEqual(len(points), 1)
        ask = points[0]
        name, params_next = graph[ask + 1]
        self.assertEqual(name, "setvariable")
        self.assertEqual(params_next["WFVariableName"], "商家")
        self.assertEqual(
            params_next["WFInput"]["Value"]["OutputUUID"], graph[ask][1]["UUID"]
        )

    def test_android_rules_are_data_only(self):
        data = (ROOT / "android/app/src/main/assets/rules.json").read_text(
            encoding="utf8"
        )
        self.assertEqual(len(json.loads(data)), 805)
        self.assertNotRegex(
            data, r"downloadurl|WFURL|file_token|base-api\.feishu\.cn|Authorization"
        )


if __name__ == "__main__":
    unittest.main()
