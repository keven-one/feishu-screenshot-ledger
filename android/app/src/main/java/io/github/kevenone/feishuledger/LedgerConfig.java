package io.github.kevenone.feishuledger;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parse a browser URL locally. Only IDs from this allowlist can enter an API path. */
final class LedgerConfig {
    private static final Pattern LINK =
            Pattern.compile(
                    "https://((?:[a-z0-9][a-z0-9-]{0,61}[a-z0-9]\\.)?feishu\\.cn)/base/([A-Za-z0-9]{12,64})/?\\?(.+)");
    final String token, member, url, app, table;

    private LedgerConfig(
            String token, String member, String host, String app, String table, String view) {
        this.token = token;
        this.member = member;
        this.app = app;
        this.table = table;
        this.url =
                "https://"
                        + host
                        + "/base/"
                        + app
                        + "?table="
                        + table
                        + (view == null ? "" : "&view=" + view);
    }

    static LedgerConfig from(String key, String name, String address) {
        String token = key.trim(), member = name.trim(), link = address.trim();
        if (!token.matches("pt-[A-Za-z0-9._~+/=-]{6,2048}"))
            throw new IllegalArgumentException("请填写 pt- 开头的飞书授权码。电脑打开账本 → 拼图 → 自定义插件 → 获取授权码。");
        if (member.codePointCount(0, member.length()) > 20
                || member.matches(
                        "(?is).*(?:pt-[a-z0-9_]{6,}|https?://|cli_|[\"\\\\\\p{Cntrl}\\u2028\\u2029]).*")
                || member.matches("(?i)^pt-.*"))
            throw new IllegalArgumentException("称呼可留空，或填 1 至 20 个字的昵称，例如「小林」。请勿填写密钥或网址。");
        String help = "请从电脑浏览器复制「收支明细」的飞书网址，需含 /base/ 和 table=tbl…。暂不支持 /wiki/ 或分享短链。";
        Matcher m = LINK.matcher(link);
        if (link.length() > 4096 || !m.matches()) throw new IllegalArgumentException(help);
        String table = null, view = null;
        for (String part : m.group(3).split("&", -1)) {
            int eq = part.indexOf('=');
            String field = eq < 0 ? part : part.substring(0, eq),
                    value = eq < 0 ? "" : part.substring(eq + 1);
            if (field.equals("table")) {
                if (table != null || !value.matches("tbl[A-Za-z0-9]{5,32}"))
                    throw new IllegalArgumentException(help);
                table = value;
            } else if (field.equals("view")) {
                if (view != null || !value.matches("vew[A-Za-z0-9]{3,32}"))
                    throw new IllegalArgumentException(help);
                view = value;
            } else if (!part.matches("[A-Za-z0-9_-]+(?:=[A-Za-z0-9_.~%+/:=,\\-]*)?")) {
                throw new IllegalArgumentException(help);
            }
        }
        if (table == null) throw new IllegalArgumentException(help);
        return new LedgerConfig(token, member, m.group(1), m.group(2), table, view);
    }

    String view(String id) {
        return id != null && id.matches("rec[A-Za-z0-9_-]{1,80}") ? url + "&record=" + id : url;
    }

    String tablePath() {
        return "/bitable/v1/apps/" + app + "/tables/" + table;
    }
}
