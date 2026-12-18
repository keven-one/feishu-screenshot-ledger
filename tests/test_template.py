import base64
import gzip
import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
data = json.loads((ROOT / "template/FeishuLedger.base").read_bytes())
tree = {k: json.loads(gzip.decompress(base64.b64decode(v))) for k, v in data.items()}
tables = {}
for row in tree["gzipSnapshot"]:
    schema = row["schema"]
    content = schema["data"]
    name = schema["tableMap"][content["table"]["meta"]["id"]]["name"]
    tables[name] = content


class TemplateTests(unittest.TestCase):
    def test_only_two_expected_tables_and_no_people(self):
        self.assertEqual(set(tables), {"家庭流水", "月度报表"})
        self.assertEqual(len(tree["gzipSnapshot"]), 2)
        self.assertFalse(tree["gzipAutomation"])
        for row in tree["gzipSnapshot"]:
            s = row["schema"]
            self.assertEqual(s["owner"], "0")
            self.assertEqual(s["base"]["tenantID"], 0)
            self.assertTrue(s["base"]["token"].startswith("Tpl"))
            self.assertFalse(s["data"]["table"].get("userMap"))
        self.assertNotRegex(
            json.dumps(tree), r"https?://|avatarUrl|pt-[a-zA-Z0-9]+|ou_[a-zA-Z0-9]+"
        )

    def test_flow_is_empty_and_has_typed_columns(self):
        data = tables["家庭流水"]
        self.assertFalse(data["recordMap"])
        self.assertFalse(data["recordMeta"])
        table = data["table"]
        actual = {v["name"]: v["type"] for v in table["fieldMap"].values()}
        self.assertEqual(len(actual), 17)
        for name, t in {
            "商家": 1,
            "金额": 2,
            "分类": 3,
            "收支": 3,
            "成员": 1,
            "付款截图": 17,
            "家庭成员": 20,
        }.items():
            self.assertEqual(actual[name], t)
        self.assertIn("收支明细", [v["name"] for v in table["viewMap"].values()])

    def test_month_offset_rows_and_formulas(self):
        report = tables["月度报表"]
        columns = report["table"]["fieldMap"]
        self.assertEqual(len(columns), 17)
        self.assertEqual(sum(v["type"] == 20 for v in columns.values()), 15)
        offset = next(k for k, v in columns.items() if v["name"] == "往前月数")
        self.assertEqual(
            sorted(int(r[offset]["value"]) for r in report["recordMap"].values()), list(range(12))
        )
        self.assertEqual(len(report["recordMeta"]), 12)
        for r in report["recordMeta"].values():
            self.assertEqual([r["recMeta"][k] for k in ("createdUser", "modifiedUser")], ["0", "0"])

    def test_dashboard_has_seven_charts_scoped_to_this_copy(self):
        self.assertEqual(len(tree["gzipDashboard"]), 1)
        d = tree["gzipDashboard"][0]
        self.assertEqual(len(d["charts"]), 7)
        base = tree["gzipSnapshot"][0]["schema"]["base"]["token"]
        for c in d["charts"]:
            decoded = base64.b64decode(c["snapshot"]).decode()
            self.assertIn(base, decoded)
            self.assertNotRegex(decoded, r"https?://|avatarUrl")
            self.assertTrue(any(t["table"]["meta"]["id"] in decoded for t in tables.values()))


if __name__ == "__main__":
    unittest.main()
