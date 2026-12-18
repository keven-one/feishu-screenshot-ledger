import contextlib
import copy
import io
import re
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

root = Path(__file__).resolve().parents[1]
path = root / "skills/setup-feishu-ledger/scripts"
sys.path.insert(0, str(path))
import create_ledger as m


class Mock:
    def __init__(self):
        self.calls = []
        self.blocks = []
        self.new = 0
        self.rows = []
        self.fields = {}
        self.views = {}
        self.charts = []
        self.put = 0
        self.sort = []
        self.fail = None
        self.ids = ["tblTestr45ampta12", "tblTestMonth1234"]
        self.titles = [m.FLOW, m.MONTH]
        self.tok = "AbcD1234567890TestBase56789"
        self.v = ["vewTest123", "vewMonth45"]
        self.did = "dashTEST1234"
        self.viewsById = {}

    def __call__(self, op, **k):
        self.calls.append((op, copy.deepcopy(k)))
        d = self.answer(op, **k)
        if op == self.fail:
            self.fail = None
            raise m.Problem("network mock")
        return copy.deepcopy(d)

    def answer(self, op, **k):
        if op != "base-create":
            assert k["base_token"] == self.tok
        tb = k.get("table_id", "")
        if op in ["base-create", "table-create"]:
            i = int(op == "table-create")
            tid = self.ids[i]
            if not i:
                self.new += 1
            assert tid not in self.fields
            self.fields[tid] = copy.deepcopy(k["fields"])
            self.views[tid] = [{"name": "表格", "id": self.v[i], "type": "grid"}]
            t = {
                "id": tid,
                "name": k["name"] if i else k["table_name"],
                "views": self.views[tid],
                "fields": self.fields[tid],
            }
            return {
                "table": t,
                "base": {"base_token": self.tok, "url": "https://demo.feishu.cn/base/" + self.tok},
            }
        if op == "table-list":
            return {
                "tables": [
                    {"id": key, "name": self.titles[self.ids.index(key)]} for key in self.fields
                ]
            }
        if op in ["table-get", "field-list"]:
            return {"fields": self.fields[tb]}
        if op == "field-create":
            fields = k["json"]
            assert isinstance(fields, list)
            for f in fields:
                assert not [x for x in self.fields[tb] if x["name"] == f["name"]]
                if f["type"] == "formula":
                    assert k["i_have_read_guide"] == True
                    text = f["expression"]
                    valid = set(
                        [x["name"] for vals in self.fields.values() for x in vals] + self.titles
                    )
                    assert set(re.findall(r"\[([^\[\]]+)\]", text)) <= valid
            self.fields[tb] += copy.deepcopy(fields)
            return {"created": fields}
        if op == "view-list":
            return {"views": self.views[tb]}
        if op.startswith("view-"):
            v = self.views[tb][0]
            assert k["view_id"] == v["id"]
            if op == "view-rename":
                v["name"] = k["name"]
            elif op == "view-set-visible-fields":
                cols = k["json"]["visible_fields"]
                assert set(cols) <= {f["name"] for f in self.fields[tb]}
                v["cols"] = cols
            elif op == "view-set-sort":
                self.sort = k["json"]["sort_config"]
            elif op == "view-get-sort":
                return {"sort": self.sort}
            else:
                raise AssertionError(op)
            return {}
        if op == "record-batch-create":
            assert tb == self.ids[1]
            self.rows += k["json"]["create_records"]
            self.put += 1
            return {"record_id_list": ["recDemo"] * 12}
        if op == "record-list":
            assert tb == self.ids[1] and k["field_id"] == "往前月数"
            return {"data": [[r["往前月数"]] for r in self.rows], "has_more": False}
        if op == "dashboard-create":
            assert not self.charts
            self.charts.append("main")
            return {"dashboard": {"dashboard_id": self.did}}
        if op == "dashboard-block-create":
            assert k["dashboard_id"] == self.did
            assert not [z for z in self.blocks if z["name"] == k["name"]]
            spec = k["data_config"]
            tab = self.ids[self.titles.index(spec["table_name"])]
            for val in spec["series"] + spec.get("group_by", []):
                assert val["field_name"] in [f["name"] for f in self.fields[tab]]
            self.blocks.append({"name": k["name"], "type": k["type"]})
            return {"created": True}
        if op == "dashboard-block-list":
            return {"items": self.blocks}
        raise AssertionError(op)


def expect_error(fn):
    try:
        fn()
    except m.Problem:
        return
    raise AssertionError("missing stop")


def simulate(failure=None):
    with tempfile.TemporaryDirectory() as d:
        path = Path(d) / "state.json"
        remote = Mock()
        remote.fail = failure

        def run(cmd, identity="profileX"):
            return m.project(remote, identity, path, cmd)

        if failure:
            expect_error(lambda: run("create"))
            expect_error(lambda: run("create"))
            expect_error(lambda: run("resume", "wrongprofile"))
            if failure in ["base-create", "dashboard-create"]:
                expect_error(lambda: run("resume"))
                assert remote.new == 1
                return remote
            url = run("resume")
        else:
            url = run("create")
        assert (
            url
            == "https://demo.feishu.cn/base/"
            + remote.tok
            + "?table="
            + remote.ids[0]
            + "&view="
            + remote.v[0]
        )
        assert (
            remote.new == 1
            and remote.put == 1
            and len(remote.rows) == 12
            and len(remote.blocks) == 7
            and len(remote.charts) == 1
        )
        assert "付款截图" in remote.views[remote.ids[0]][0]["cols"]
        before = len(remote.calls)
        assert run("link") == run("resume") == url
        expect_error(lambda: run("create"))
        expect_error(lambda: run("link", "wrongprofile"))
        assert len(remote.calls) == before
        return remote


class SetupTests(unittest.TestCase):
    def test_default_is_offline_and_explains_all_inputs(self):
        out = subprocess.check_output([sys.executable, str(path / "create_ledger.py")], text=True)
        for word in [
            "未联网",
            "FeishuLedger.base",
            "自定义插件",
            "获取授权码",
            "称呼",
            "小林",
            "收支明细",
            "留空",
        ]:
            self.assertIn(word, out)

    def test_resume_after_interrupted_writes(self):
        with contextlib.redirect_stdout(io.StringIO()):
            remote = simulate()
            for action in sorted({op for op, _ in remote.calls}):
                with self.subTest(action=action):
                    simulate(action)

    def test_skill_and_quickstart_keep_the_same_order(self):
        for source in [root / "skills/setup-feishu-ledger/SKILL.md", root / "docs/setup.md"]:
            txt = source.read_text(encoding="utf-8")
            positions = [
                txt.index(word)
                for word in ("1. **飞书授权码", "2. **记账人称呼", "3. **流水表网址")
            ]
            self.assertEqual(positions, sorted(positions))
            for word in (
                "pt-",
                "拼图",
                "自定义插件",
                "获取授权码",
                "留空",
                "小林",
                "收支明细",
                "安卓",
                "FeishuLedger.base",
            ):
                self.assertIn(word, txt)
