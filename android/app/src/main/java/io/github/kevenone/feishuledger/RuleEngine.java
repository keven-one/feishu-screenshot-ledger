package io.github.kevenone.feishuledger;

import org.json.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/**
 * Isolated interpreter for the ledger's text rules. The node set has no I/O. Ambiguous results
 * become editable draft rows, never authorization to save.
 */
final class RuleEngine {
    static final class Draft {
        String shop, amount, category, flow;
        boolean selected = true, review, repairedSuffix, signedDebit;
        String hint = "";
        final List<String> amountOptions = new ArrayList<>();
        boolean candidateOnly;

        void offer(String value) {
            if (value == null || !value.matches("[0-9]{1,8}(?:\\.[0-9]{1,2})?")) return;
            java.math.BigDecimal number = new java.math.BigDecimal(value);
            if (number.signum() <= 0) return;
            String price = number.setScale(2).toPlainString();
            if (!amountOptions.contains(price)) amountOptions.add(price);
        }

        Draft(String s, String a, String c, String f, boolean r) {
            shop = s;
            amount = a;
            category = c;
            flow = f;
            review = r;
        }
    }

    private static final Pattern ZERO_TOTAL =
            Pattern.compile("(?:实付|应付|合计|总计|总价|支付金额)[款金额\\s:：¥￥]*0(?:\\.0{1,2})?(?![0-9.])");
    private final JSONObject[] args;
    private final String[] names;
    private final Pattern[] regex;
    private final Map<String, Integer> ends = new HashMap<>(), alternatives = new HashMap<>();

    RuleEngine(InputStream stream) throws Exception {
        StringBuilder json = new StringBuilder();
        try (Reader input = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            char[] tmp = new char[16384];
            int n;
            while ((n = input.read(tmp)) != -1) json.append(tmp, 0, n);
        }
        JSONArray list = new JSONArray(json.toString());
        int count = list.length();
        args = new JSONObject[count];
        names = new String[count];
        regex = new Pattern[count];
        for (int i = 0; i < count; i++) {
            JSONArray a = list.getJSONArray(i);
            JSONObject p = a.getJSONObject(1);
            names[i] = a.getString(0);
            args[i] = p;
            String g = p.optString("GroupingIdentifier");
            switch (p.optInt("WFControlFlowMode", -1)) {
                case 2:
                    ends.put(g, i);
                    break;
                case 1:
                    alternatives.put(g, i);
                    break;
            }
            if (names[i].equals("text.match") || names[i].equals("text.replace")) {
                boolean match = names[i].equals("text.match");
                String pattern = p.getString(match ? "WFMatchTextPattern" : "WFReplaceTextFind");
                int flags =
                        p.optBoolean(
                                        match
                                                ? "WFMatchTextCaseSensitive"
                                                : "WFReplaceTextCaseSensitive",
                                        true)
                                ? 0
                                : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
                // ICU accepts the shorthand Han. The explicit Unicode script works on ICU and on
                // the JDK.
                pattern = pattern.replace("\\p{Han}", "\\p{script=Han}");
                try {
                    regex[i] = Pattern.compile(pattern, flags);
                } catch (PatternSyntaxException ex) {
                    throw new IllegalArgumentException(
                            "local rule " + (i + 1) + " " + ex.getDescription());
                }
            }
        }
    }

    List<Draft> parse(String ocr) throws Exception {
        if (ocr.length() > 12000) throw new IllegalArgumentException("length");
        Run run = new Run(ocr);
        run.eval(0, args.length);
        ArrayList<Draft> out = new ArrayList<>();
        String lines = plain(run.vars.get("本次识别结果"));
        if (lines.isEmpty()) lines = plain(run.vars.get("候选明细"));
        Set<String> seen = new HashSet<>();
        for (String l : lines.split("\n")) {
            String[] v = l.trim().split("\\|", -1);
            if (v.length == 5 && v[0].equals("L1"))
                out.add(new Draft(v[4], v[3], v[2], v[1], run.review));
            else if (v.length == 6 && v[0].equals("L2"))
                out.add(new Draft(v[5], v[4], v[3], v[2], run.review));
            else {
                String[] c = l.trim().split(" · ", 4);
                if (c.length == 4 && c[1].startsWith("¥") && seen.add(c[0]))
                    out.add(
                            new Draft(
                                    c[3].replaceFirst("^【核对·[^】]+】", ""),
                                    c[1].substring(1),
                                    c[2],
                                    "支出",
                                    true));
            }
        }
        if (out.isEmpty()) {
            String amount = run.first("金额建议", "金额"),
                    shop = run.first("识别店名", "商家"),
                    cat = run.first("预计分类", "分类");
            out.add(new Draft(shop, amount, cat, "支出", true));
        }
        if (out.size() == 1) {
            Draft d = out.get(0);
            // A single-choice amount menu represents alternatives for one row, never separate
            // orders.
            String candidates = plain(run.vars.get("候选金额"));
            if (!candidates.isEmpty()) {
                for (String n : candidates.split("\n")) d.offer(n);
                d.review = true;
                // A previously parsed amount can still corroborate another scale. A new
                // fallback candidate by itself must never provide that evidence.
                d.candidateOnly =
                        d.amountOptions.size() != 1 || !d.amountOptions.contains(d.amount);
                if (d.amountOptions.size() == 1 && !ZERO_TOTAL.matcher(ocr).find()) {
                    String only = d.amountOptions.get(0);
                    if (!d.amount.matches("[0-9]{3,8}") || !(d.amount + ".00").equals(only))
                        d.amount = only;
                } else if (d.amountOptions.size() > 1 || ZERO_TOTAL.matcher(ocr).find()) {
                    d.amount = "";
                }
                if (d.amount.isEmpty()) d.hint = "点选要记的金额，留意原价和优惠";
                else if (d.candidateOnly) d.hint = "已填入候选金额，请核对";
            }
            d.signedDebit = !d.amount.isEmpty() && d.amount.equals(plain(run.vars.get("账单扣款")));
            if (plain(run.vars.get("候选明细")).contains("【核对·未结账】")) {
                d.review = true;
                d.hint = "还未结账，金额可能变化";
            }
        }
        for (Draft d : out) {
            if (d.shop.isEmpty() || d.shop.equals("待补商家") || d.shop.equals("商家未识别")) {
                d.shop = "商家未识别";
                d.review = true;
            }
            if (d.category.isEmpty()) {
                d.category = "其他";
                d.review = true;
            }
            if (!d.amount.matches("[0-9]{1,8}(?:\\.[0-9]{1,2})?")) {
                d.amount = "";
                d.review = true;
            } else if (d.amount.matches("[0-9]{3,}")) {
                d.review = true;
                d.hint = "读到整数金额，请核对小数点";
            }
        }
        return out;
    }

    // When the two scales disagree, never infer a decimal point solely from the amount.
    static void correctSuffix(Draft d) {
        if (d.shop.matches(".+使利店$")) {
            d.shop = d.shop.substring(0, d.shop.length() - 3) + "便利店";
            d.hint = "店名后缀按常见写法修正，请核对";
            d.review = true;
            d.repairedSuffix = true;
        }
    }

    // Enlarging an already split 便 glyph may reproduce 便使 at both scales.
    // Ask for a smaller second reading before attempting any suffix repair.
    static boolean mayOverlapSuffix(List<Draft> drafts) {
        for (Draft row : drafts) if (row.shop.endsWith("便使利店")) return true;
        return false;
    }

    // A corrected 使利店 may overlap the final 便 of an OCR prefix. Never collapse brand-name repeats.
    private static boolean overlapsSuffix(Draft longer, Draft shorter) {
        if (!longer.repairedSuffix || !longer.shop.endsWith("便便利店")) return false;
        return shorter.shop.equals(longer.shop.substring(0, longer.shop.length() - 4) + "便利店");
    }

    // Positions can shift when a scale misses one order and picks up a different one.
    // Never splice a shop from one row onto another row's price.
    private static boolean mayPair(List<Draft> a, List<Draft> b, int i) {
        if (a.size() == 1) return true;
        Draft x = a.get(i), y = b.get(i);
        if (x.shop.equals(y.shop)) return true;
        for (int j = 0; j < a.size(); j++) {
            if (j == i) continue;
            if (!x.shop.equals("商家未识别") && x.shop.equals(b.get(j).shop)) return false;
            if (!y.shop.equals("商家未识别") && y.shop.equals(a.get(j).shop)) return false;
        }
        if (x.amount.isEmpty() || y.amount.isEmpty()) return false;
        return new java.math.BigDecimal(x.amount).compareTo(new java.math.BigDecimal(y.amount)) == 0
                || x.amount.replace(".", "").equals(y.amount.replace(".", ""));
    }

    static List<Draft> reconcile(List<Draft> a, List<Draft> b, boolean sharper) {
        for (Draft d : a) correctSuffix(d);
        for (Draft d : b) correctSuffix(d);
        if (a.size() != b.size()) {
            List<Draft> result = a.size() > b.size() ? a : b;
            for (Draft d : result) {
                d.review = true;
                d.hint = "两次识别笔数不同，请比对原图";
            }
            return result;
        }
        boolean[] paired = new boolean[a.size()];
        for (int i = 0; i < a.size(); i++) paired[i] = mayPair(a, b, i);
        for (int i = 0; i < a.size(); i++) {
            Draft x = a.get(i), y = b.get(i);
            if (!paired[i]) {
                x.review = true;
                x.hint = "两次识别的订单对应不上，请比对原图";
                continue;
            }
            boolean hasOptions = !x.amountOptions.isEmpty() || !y.amountOptions.isEmpty();
            if (hasOptions) {
                x.review = true;
                x.offer(x.amount);
                for (String choice : y.amountOptions) x.offer(choice);
                x.offer(y.amount);
            }
            if (x.amount.isEmpty() && !y.amount.isEmpty()) {
                x.amount = y.amount;
                x.review = true;
                x.hint = "金额只读出一次，请核对";
            } else if (!x.amount.isEmpty() && y.amount.isEmpty()) {
                x.review = true;
                x.hint = "金额只读出一次，请核对";
            } else if (!x.amount.isEmpty()
                    && new java.math.BigDecimal(x.amount)
                                    .compareTo(new java.math.BigDecimal(y.amount))
                            != 0) {
                String first = x.amount, second = y.amount;
                x.offer(first);
                x.offer(second);
                x.review = true;
                if (!first.contains(".")
                        && second.contains(".")
                        && second.replace(".", "").equals(first)) x.amount = second;
                x.hint = "读数有差异　¥" + first + " / ¥" + second;
            }
            if (hasOptions && x.amountOptions.size() > 1) {
                x.amount = "";
                x.hint = "点选要记的金额，留意原价和优惠";
            }
            if (!x.shop.equals(y.shop)) {
                if (overlapsSuffix(x, y)) x.shop = y.shop;
                else if (!overlapsSuffix(y, x)
                        && !y.shop.equals("商家未识别")
                        && (sharper || x.shop.equals("商家未识别"))) x.shop = y.shop;
                x.review = true;
                // A sharper reading can recover the order status and product category as well.
                // Do not copy a different amount's category or replace a specific category.
                if (x.shop.equals(y.shop)
                        && !x.amount.isEmpty()
                        && x.amount.equals(y.amount)
                        && "支出".equals(x.flow)
                        && x.flow.equals(y.flow)
                        && ("购物".equals(x.category) || "其他".equals(x.category))
                        && !y.category.isEmpty()
                        && !"其他".equals(y.category)) x.category = y.category;
                if (x.hint.isEmpty()) x.hint = "两次识别的店名不同，请核对";
            }
            if (!x.flow.equals(y.flow) || !x.category.equals(y.category)) x.review = true;
        }
        return a;
    }

    private static List<String[]> resolve(Map<String, List<String[]>> map, String key) {
        return map.containsKey(key) ? map.get(key) : Collections.emptyList();
    }

    private static List<String[]> one(String s) {
        return Collections.singletonList(new String[] {s});
    }

    private static String plain(List<String[]> values) {
        if (values == null || values.isEmpty()) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) b.append('\n');
            b.append(values.get(i)[0]);
        }
        return b.toString();
    }

    private final class Run {
        final Map<String, List<String[]>> outputs = new HashMap<>(), vars = new HashMap<>();
        final String source;
        boolean stop, review;
        int operations;

        Run(String text) {
            source = text;
        }

        String first(String... fieldNames) {
            for (String s : fieldNames) {
                String v = plain(vars.get(s));
                if (!v.isEmpty()) return v;
            }
            return "";
        }

        List<String[]> value(Object o) throws JSONException {
            if (o == null || o == JSONObject.NULL) return Collections.emptyList();
            if (o instanceof String) return one((String) o);
            JSONObject m = (JSONObject) o;
            if (m.has("WFSerializationType")) return value(m.opt("Value"));
            if (m.has("OutputUUID")) return resolve(outputs, m.getString("OutputUUID"));
            if (m.has("VariableName")) return resolve(vars, m.getString("VariableName"));
            if (m.has("Variable")) return value(m.get("Variable"));
            if (m.has("string")) {
                StringBuilder b = new StringBuilder(m.getString("string"));
                JSONObject slots = m.optJSONObject("attachmentsByRange");
                if (slots == null || slots.length() == 0) return one(b.toString());
                for (int j = b.length() - 1; j >= 0; j--)
                    if (b.charAt(j) == '\uFFFC') {
                        Object a = slots.opt("{" + j + ", 1}");
                        if (a != null) b.replace(j, j + 1, plain(value(a)));
                    }
                if (b.length() > 80000) throw new IllegalArgumentException("size");
                return one(b.toString());
            }
            if ("ExtensionInput".equals(m.optString("Type"))) return one(source);
            return Collections.emptyList();
        }

        void eval(int lo, int hi) throws JSONException {
            for (int i = lo; i < hi && !stop; i++) {
                if (++operations > 10000 || Thread.currentThread().isInterrupted())
                    throw new IllegalArgumentException("budget");
                JSONObject p = args[i];
                String name = names[i], id = p.getString("UUID");
                List<String[]> x = value(p.opt("WFInput")), v = new ArrayList<>();
                switch (name) {
                    case "image.resize":
                    case "extracttextfromimage":
                        v = one(source);
                        break;
                    case "gettext":
                        v = value(p.opt("WFTextActionText"));
                        break;
                    case "setvariable":
                    case "appendvariable":
                        {
                            String k = p.getString("WFVariableName");
                            if (name.equals("setvariable")) vars.put(k, x);
                            else {
                                List<String[]> prev = new ArrayList<>(resolve(vars, k));
                                prev.addAll(x);
                                vars.put(k, prev);
                            }
                            v = x;
                            break;
                        }
                    case "conditional":
                    case "repeat.each":
                        {
                            String group = p.getString("GroupingIdentifier");
                            int end = ends.get(group);
                            int branch =
                                    alternatives.containsKey(group) ? alternatives.get(group) : end;
                            if (name.equals("conditional")) {
                                if (!plain(x).isEmpty() == (p.getInt("WFCondition") == 100))
                                    eval(i + 1, branch);
                                else if (branch < end) eval(branch + 1, end);
                            } else {
                                List<String[]> oldItem = vars.get("Repeat Item"),
                                        oldIndex = vars.get("Repeat Index");
                                for (int j = 0; j < x.size() && !stop; j++) {
                                    vars.put("Repeat Item", Collections.singletonList(x.get(j)));
                                    vars.put("Repeat Index", one(Integer.toString(j + 1)));
                                    eval(i + 1, end);
                                }
                                if (oldItem == null) vars.remove("Repeat Item");
                                else vars.put("Repeat Item", oldItem);
                                if (oldIndex == null) vars.remove("Repeat Index");
                                else vars.put("Repeat Index", oldIndex);
                            }
                            i = end;
                            continue;
                        }
                    case "text.match":
                        {
                            Matcher matcher = regex[i].matcher(plain(value(p.get("text"))));
                            while (matcher.find()) {
                                String[] parts = new String[matcher.groupCount() + 1];
                                for (int k = 0; k < parts.length; k++)
                                    parts[k] = matcher.group(k) == null ? "" : matcher.group(k);
                                v.add(parts);
                                if (v.size() > 1500)
                                    throw new IllegalArgumentException("too many matches");
                            }
                            break;
                        }
                    case "text.replace":
                        v =
                                one(
                                        regex[i].matcher(plain(x))
                                                .replaceAll(p.getString("WFReplaceTextReplace")));
                        break;
                    case "count":
                        v = one(Integer.toString(value(p.get("Input")).size()));
                        break;
                    case "getitemfromlist":
                        if (!x.isEmpty()) v.add(x.get(0));
                        break;
                    case "text.match.getgroup":
                        {
                            int group = p.getInt("WFGroupIndex");
                            for (String[] part : value(p.opt("matches")))
                                v.add(new String[] {part.length > group ? part[group] : ""});
                            break;
                        }
                    case "text.split":
                        for (String line : plain(value(p.get("text"))).split("\n"))
                            if (!line.isEmpty()) v.add(new String[] {line});
                        break;
                    case "choosefromlist":
                        {
                            if (p.optBoolean("WFChooseFromListActionSelectMultiple")) {
                                v = x;
                                if (plain(x).contains("【核对")) review = true;
                                break;
                            }
                            review = true;
                            if (x.isEmpty()) {
                                stop = true;
                                break;
                            }
                            if (plain(x).contains("其他收入")) v = one("其他收入");
                            else if (plain(x).endsWith("\n其他")) v = one("其他");
                            else if (plain(x).contains("手动输入")) {
                                stop = true;
                                break;
                            } else v = one(x.get(0)[0]);
                            break;
                        }
                    case "ask":
                        review = true;
                        v = value(p.opt("WFAskActionDefaultAnswer"));
                        if (plain(v).isEmpty() && p.optBoolean("LedgerMerchantFallback"))
                            v = one("商家未识别");
                        if (plain(v).isEmpty()) stop = true;
                        break;
                    case "alert":
                    case "exit":
                        stop = true;
                        review = true;
                        break;
                    default:
                        throw new IllegalArgumentException("unsupported action");
                }
                outputs.put(id, v);
            }
        }
    }
}
