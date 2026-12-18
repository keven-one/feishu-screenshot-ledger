#!/usr/bin/env python3
"""Provision a new private Feishu ledger through the official lark-cli. Plan by default."""

import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path
from urllib.parse import urlsplit

PROFILE = "screenshot-ledger"
SCOPES = "base:app:create base:table:read base:table:create base:table:update base:table:delete base:field:read base:field:create base:field:update base:view:read base:view:write_only base:record:read base:record:create base:dashboard:read base:dashboard:create"
CATS = [
    "医疗健康",
    "交通出行",
    "日用生鲜",
    "居家缴费",
    "教育育儿",
    "餐饮",
    "休闲娱乐",
    "旅行住宿",
    "购物",
    "其他",
    "工资",
    "其他收入",
]
FLOW, MONTH = "家庭流水", "月度报表"


def select(name, values):
    return {
        "name": name,
        "type": "select",
        "multiple": False,
        "options": [{"name": n} for n in values],
    }


FIELDS = [
    {"name": "商家", "type": "text"},
    {
        "name": "金额",
        "type": "number",
        "style": {"type": "plain", "precision": 2, "thousands_separator": True},
    },
    select("分类", CATS),
    select("收支", ["支出", "收入"]),
    {"name": "成员", "type": "text"},
    {"name": "备注", "type": "text"},
    {"name": "入账时间", "type": "created_at", "style": {"format": "yyyy-MM-dd HH:mm"}},
]
ATTACH = [{"name": "付款截图", "type": "attachment"}, {"name": "记账人", "type": "created_by"}]
PERIODS = [
    {"name": "期间", "type": "text"},
    {"name": "往前月数", "type": "number", "style": {"type": "plain", "precision": 0}},
]
FX1 = {
    "家庭成员": 'IF(ISBLANK([成员]),[记账人]&"",[成员])',
    "月份": 'TEXT([入账时间],"YYYY-MM")',
    "收入": 'IF([收支]="收入",ABS([金额]),0)',
    "支出": 'IF([收支]="支出",ABS([金额]),0)',
}
FX2 = {"净额": "[收入]-[支出]"}
FX3 = {
    "本月" + k: 'IF([月份]=TEXT(TODAY(),"YYYY-MM"),[' + k + "],0)" for k in ["收入", "支出", "净额"]
}
MONTH1 = {"月份": 'TEXT(EDATE(TODAY(),0-[往前月数]),"YYYY-MM")'}
MONTH2 = {
    k: "[家庭流水].FILTER(CurrentValue.[月份]=[月份]).[" + k + "].LISTCOMBINE().SUM()"
    for k in ["收入", "支出"]
}
MONTH2["笔数"] = "[家庭流水].COUNTIF(CurrentValue.[月份]=[月份])"
for cat in CATS[:10]:
    MONTH2[cat] = (
        '[家庭流水].FILTER(AND(CurrentValue.[月份]=[月份],CurrentValue.[分类]="'
        + cat
        + '")).[支出].LISTCOMBINE().SUM()'
    )
MONTH3 = {"结余": "[收入]-[支出]"}
VIEW_COLS = ["商家", "金额", "分类", "收支", "家庭成员", "付款截图", "入账时间", "备注"]
REPORT_COLS = [
    "期间",
    "月份",
    "收入",
    "支出",
    "结余",
    "笔数",
    "餐饮",
    "日用生鲜",
    "交通出行",
    "购物",
    "居家缴费",
    "教育育儿",
    "医疗健康",
    "休闲娱乐",
    "旅行住宿",
    "其他",
]
ROWS = [
    {"期间": ("本月" if i == 0 else "上月" if i == 1 else str(i) + " 个月前"), "往前月数": i}
    for i in range(12)
]


def formula(obj):
    return [{"name": k, "type": "formula", "expression": v} for k, v in obj.items()]


def charts():
    def item(name, kind, metrics, by, pos):
        spec = {
            "table_name": MONTH if by == "月份" else FLOW,
            "series": [{"field_name": m, "rollup": "SUM"} for m in metrics],
        }
        if by:
            order = (
                {"type": "group", "order": "asc"}
                if by == "月份"
                else {"type": "value", "order": "desc"}
            )
            spec["group_by"] = [{"field_name": by, "mode": "integrated", "sort": order}]
            if by != "月份":
                spec["filter"] = {
                    "conjunction": "and",
                    "conditions": [{"field_name": "本月支出", "operator": "isGreater", "value": 0}],
                }
        else:
            spec["number_format"] = {"formatName": "digital", "precision": 2}
        return {"name": name, "type": kind, "data_config": spec, "position": dict(zip("xywh", pos))}

    return [
        item("本月收入", "statistics", ["本月收入"], None, [0, 0, 4, 2]),
        item("本月支出", "statistics", ["本月支出"], None, [4, 0, 4, 2]),
        item("本月结余", "statistics", ["本月净额"], None, [8, 0, 4, 2]),
        item("本月支出 · 分类", "ring", ["本月支出"], "分类", [0, 2, 6, 4]),
        item("本月支出 · 成员", "bar", ["本月支出"], "家庭成员", [6, 2, 6, 4]),
        item("每月收支", "column", ["收入", "支出"], "月份", [0, 6, 6, 4]),
        item("每月结余", "line", ["结余"], "月份", [6, 6, 6, 4]),
    ]


def enc(v):
    return json.dumps(v, ensure_ascii=False, separators=(",", ":"))


class Problem(Exception):
    pass


def require(test, msg):
    if not test:
        raise Problem(msg)


def checked(value, prefix=""):
    require(
        isinstance(value, str) and re.fullmatch(prefix + r"[A-Za-z0-9]{4,68}", value),
        "飞书返回的标识格式不符合预期，已停止。",
    )
    return value


def norm_host(app):
    p = urlsplit(app.get("url", ""))
    require(
        p.scheme == "https"
        and re.fullmatch(r"(?:[a-z0-9][a-z0-9-]*\.)?feishu\.cn", p.netloc)
        and p.path.rstrip("/") == "/base/" + app["base_token"],
        "请在飞书打开新账本，并核实地址为中国版飞书的 /base/ 网址。",
    )
    return p.netloc


def run(cli, *argv):
    try:
        r = subprocess.run(
            cli + list(argv),
            text=True,
            encoding="utf-8",
            errors="replace",
            capture_output=True,
            check=False,
            timeout=110,
        )
        data = json.loads(r.stdout)
    except (OSError, subprocess.TimeoutExpired, ValueError):
        raise Problem(
            "运行飞书 CLI 超时或未收到 JSON。请核对飞书状态，切勿反复新建账本。"
        ) from None
    if r.returncode or not isinstance(data, dict) or data.get("ok") is False:
        msg = "请检查网络和登录授权。"
        if re.search("scope|permission|权限", r.stdout + r.stderr, re.IGNORECASE):
            msg = "请对照 --scopes 输出核对 CLI 的飞书用户授权。"
        raise Problem("飞书命令未成功（" + argv[1] + "）。" + msg)
    return data.get("data", data)


def backend(profile):
    program = shutil.which("lark-cli")
    require(program, "找不到 lark-cli。请先按照飞书官方文档安装，然后重新打开终端。")
    cli = [program, "--profile", profile]
    status = run(cli, "auth", "status", "--json")
    user = status.get("identities", {}).get("user", {})
    require(
        status.get("identity") == "user"
        and status.get("brand") == "feishu"
        and user.get("openId")
        and status.get("appId"),
        "请先登录中国版飞书，再用相同的 CLI 配置名运行。",
    )
    scope = user.get("scope", "")
    grants = set(scope.split() if isinstance(scope, str) else scope)
    need = set(SCOPES.split()) - grants
    require(not need, "CLI 尚缺少这些权限  " + " ".join(sorted(need)))
    identity = hashlib.sha256((status["appId"] + "|" + user["openId"]).encode()).hexdigest()

    def api(op, **kw):
        args = ["base", "+" + op, "--as", "user", "--format", "json"]
        for k, v in kw.items():
            flag = "--" + k.replace("_", "-")
            if v is True:
                args.append(flag)
            else:
                args.extend([flag, v if isinstance(v, str) else enc(v)])
        return run(cli, *args)

    return api, identity


def save(file, data):
    tmp = file.with_suffix(".part")
    with tmp.open("w", encoding="utf8") as f:
        f.write(enc(data))
        f.flush()
        os.fsync(f.fileno())
    tmp.replace(file)


def byname(items, name):
    found = [r for r in items if r.get("name", r.get("table_name")) == name]
    require(len(found) <= 1, "同名项目不唯一，请人工检查。")
    return found[0] if found else None


def grid(info):
    return next(
        (v.get("id") or v.get("view_id") for v in info.get("views", []) if v.get("type") == "grid"),
        None,
    )


def project(api, identity, file, mode):
    # This program accepts no destination URL or credential from a prompt or package.
    # A project can only originate from the response to our own base-create operation.
    if mode == "create":
        require(
            not file.exists(), "这个用户已有建账进度。使用 --resume 继续，或 --link 取回原链接。"
        )
        state = {"owner": identity, "stage": "requesting"}
        with file.open("x", encoding="utf8") as f:
            f.write(enc(state))
        first = api(
            "base-create",
            name="截图记账 · 我的账本",
            time_zone="Asia/Shanghai",
            table_name=FLOW,
            fields=FIELDS,
        )
        app = first["base"]
        app["base_token"] = checked(app.get("base_token") or app.get("app_token"))
        first_table = first["table"]
        state.update(
            stage="ledger",
            app=app["base_token"],
            host=norm_host(app),
            flow=checked(first_table.get("id") or first_table.get("table_id"), "tbl"),
        )
        save(file, state)
    else:
        require(file.is_file(), "找不到本账号的建账记录。尚未建表可用 --create。")
        state = json.loads(file.read_text(encoding="utf8"))
        require(state.get("owner") == identity, "登录用户和建表用户不同，已停止。")
        require(
            state.get("stage") != "requesting",
            "上次创建请求的结果不确定。请先到飞书核实是否已创建，避免重复。",
        )
    app = checked(state["app"])
    host = state["host"]
    require(re.fullmatch(r"(?:[a-z0-9][a-z0-9-]*\.)?feishu\.cn", host), "域名格式异常。")
    base = {"base_token": app}
    flow = dict(**base, table_id=checked(state["flow"], "tbl"))

    def link():
        return (
            "https://"
            + host
            + "/base/"
            + app
            + "?table="
            + flow["table_id"]
            + "&view="
            + checked(state.get("view"), "vew")
        )

    if mode == "link" or state.get("stage") == "done":
        return link()

    def findtable(name):
        r = api("table-list", **base)
        return byname(r.get("tables", r.get("items", [])), name)

    def tableid(obj):
        return checked((obj or {}).get("id") or (obj or {}).get("table_id"), "tbl")

    require(tableid(findtable(FLOW)) == flow["table_id"], "找不到创建时的家庭流水，已停止。")

    def fields(tb):
        return {r.get("name", r.get("field_name")): r for r in api("field-list", **tb)["fields"]}

    def ensure(tb, wanted):
        old = fields(tb)
        missing = [z for z in wanted if z["name"] not in old]
        for z in wanted:
            if z["name"] in old:
                require(z["type"] == old[z["name"]]["type"], "字段类型已变更，未覆盖已有字段。")
        if missing:
            flag = {}
            if missing[0]["type"] == "formula":
                api("table-get", **tb)
                if tb != flow:
                    api("table-get", **flow)
                flag["i_have_read_guide"] = True
            api("field-create", **tb, json=missing, **flag)
            actual = fields(tb)
            require(
                all(actual.get(z["name"], {}).get("type") == z["type"] for z in wanted),
                "字段未完全同步，请稍后用 --resume 继续。",
            )

    def view(tb, title, columns, sort=False):
        v = checked(grid(api("view-list", **tb)), "vew")
        opts = dict(**tb, view_id=v)
        api("view-rename", **opts, name=title)
        api("view-set-visible-fields", **opts, json={"visible_fields": columns})
        if sort:
            api(
                "view-set-sort", **opts, json={"sort_config": [{"field": "入账时间", "desc": True}]}
            )
            config = api("view-get-sort", **opts).get("sort", [])
            require(
                config and config[0].get("field") == "入账时间" and config[0].get("desc"),
                "请核对收支明细的排序。",
            )
        return v

    if state.get("stage") == "ledger":
        print("正在检查家庭流水和截图附件字段。")
        for group in [FIELDS, ATTACH, formula(FX1), formula(FX2), formula(FX3)]:
            ensure(flow, group)
        state.update(view=view(flow, "收支明细", VIEW_COLS, True), stage="report")
        save(file, state)
    if state.get("stage") == "report":
        print("正在生成近十二个月的报表。")
        item = findtable(MONTH)
        if not item:
            require(not state.get("requestedReport"), "月报请求结果不确定，请核对飞书后再继续。")
            state["requestedReport"] = True
            save(file, state)
            item = api("table-create", **base, name=MONTH, fields=PERIODS)["table"]
        require(state.get("requestedReport"), "发现非本工具创建的同名月报，已停止。")
        mid = tableid(item)
        require(state.get("month", mid) == mid, "月报表已更换，已停止。")
        state["month"] = mid
        save(file, state)
        report = dict(**base, table_id=mid)
        ensure(report, PERIODS)

        def offsets():
            d = api("record-list", **report, field_id="往前月数", limit=13)
            require(not d.get("has_more"), "月报已有额外行，请人工核对。")
            a = [float(x[0]) for x in d["data"]]
            require(
                len(a) == len(set(a)) and set(a) <= set(range(12)),
                "月份参数重复或无效，请人工核对。",
            )
            return set(a)

        existing = offsets()
        missing = [r for r in ROWS if r["往前月数"] not in existing]
        if missing:
            require(
                not state.get("requestedRows"), "上次月报写入尚未确认，请先检查报表，避免重复。"
            )
            state["requestedRows"] = True
            save(file, state)
            api("record-batch-create", **report, json={"create_records": missing})
        require(offsets() == set(range(12)), "月报行还没同步完，请稍后 --resume。")
        for group in [MONTH1, MONTH2, MONTH3]:
            ensure(report, formula(group))
        view(report, "近 12 个月", REPORT_COLS)
        state.update(stage="charts")
        save(file, state)
    if state.get("stage") == "charts":
        print("正在生成收支看板。")
        if not state.get("dash"):
            require(
                not state.get("requestedDash"),
                "上次创建看板结果不确定，请到飞书核实。已有流水和月报可直接使用。",
            )
            state["requestedDash"] = True
            save(file, state)
            dashboard = api("dashboard-create", **base, name="收支看板")["dashboard"]
            state["dash"] = checked(dashboard.get("dashboard_id") or dashboard.get("id"))
            save(file, state)
        dash = dict(**base, dashboard_id=state["dash"])

        def blocks():
            return api("dashboard-block-list", **dash)["items"]

        existing = blocks()
        for item in charts():
            found = byname(existing, item["name"])
            if found:
                require(found["type"] == item["type"], "遇到类型不符的同名图表，请人工核对。")
                continue
            require(
                item["name"] not in state.get("pending", []),
                "上次图表创建状态未确认，请稍后 --resume。",
            )
            state.setdefault("pending", []).append(item["name"])
            save(file, state)
            api("dashboard-block-create", **dash, **item)
        present = blocks()
        require(
            all(byname(present, z["name"]) for z in charts()), "图表尚未同步，请稍后 --resume。"
        )
        state.update(stage="done")
        save(file, state)
    return link()


def phone_steps():
    print(
        "1. 飞书授权码（Key）　电脑打开账本 → 拼图 → 自定义插件 → 获取授权码。把 pt- 开头的整段只填在自己手机上。"
    )
    print("2. 记账人称呼　例如小林或妈妈，留空沿用飞书显示名。")
    print("3. 流水表网址　复制家庭流水 → 收支明细的浏览器完整地址，需含 /base/ 和 table=tbl…。")


def main():
    os.umask(0o077)
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    a = argparse.ArgumentParser(description="给当前飞书用户新建独立账本，不接受已有表格地址。")
    a.add_argument("--profile", default=PROFILE)
    g = a.add_mutually_exclusive_group()
    for flag in ["plan", "scopes", "create", "resume", "link"]:
        g.add_argument("--" + flag, dest="action", action="store_const", const=flag)
    o = a.parse_args()
    if o.action in [None, "plan"]:
        print("仅预览，未联网。普通用户可直接导入 FeishuLedger.base，无需运行创建命令。")
        print(
            "使用 --create 时将新建一本飞书多维表格，包含家庭流水、近 12 个月的月度报表和 7 张图表。"
        )
        print(
            "不发布、不邀请协作者。只有 --create 新建账本。记账按写入时间统计，时区为中国标准时间。"
        )
        phone_steps()
        return
    if o.action == "scopes":
        print(SCOPES)
        return
    require(
        re.fullmatch(r"[a-zA-Z0-9_.-]{1,48}", o.profile) and not o.profile.startswith("-"),
        "CLI 配置名不合规。",
    )
    api, identity = backend(o.profile)
    state = Path.home() / ".screenshot-ledger"
    state.mkdir(exist_ok=True, mode=0o700)
    f = state / (identity + ".json")
    lock = f.with_suffix(".lock")
    try:
        l = lock.open("x", encoding="utf-8")
    except FileExistsError:
        raise Problem("已有建账进程或上次进程异常中断。先核实飞书和本机进度。") from None
    try:
        l.close()
        url = project(api, identity, f, o.action)
        phone_steps()
        print("你的收支明细网址（仅用于公开版第三项）")
        print(url)
        print("个人授权码请直接在飞书取得并填在自己手机上，无需发给他人。")
    finally:
        lock.unlink(missing_ok=True)


if __name__ == "__main__":
    try:
        main()
    except Problem as e:
        sys.exit(str(e))
    except (ValueError, KeyError, TypeError, IndexError, OSError, AttributeError):
        sys.exit("结果或本地进度与预期不符。请检查飞书里的新账本和配置，切勿重复创建。")
