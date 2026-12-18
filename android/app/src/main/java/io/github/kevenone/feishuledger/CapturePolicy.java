package io.github.kevenone.feishuledger;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.List;
import java.util.regex.*;

/** Only the explicit one-shot capture path can skip review. Never change the user's selections. */
final class CapturePolicy {
    private CapturePolicy() {}

    private static final Pattern RISK =
            Pattern.compile(
                    "就餐中|用餐中|堂食中|去结[账帐]|待结[账帐]|提交订单|立即支付|去支付|去付款|等待买家付款|待买家付款|等待支付|等待付款|确认下单|立即下单|还需支付|待付金额|支付超时|付款超时|已关闭|退款处理中|退款已到账|退货退款中|支付未完成|支付倒计时|支付剩余时间|待付款|待支付|待收款|未支付|未付款|未完成|支付中|支付失败|付款失败|交易失败|交易关闭|交易取消|已取消|退款成功|已退款|退款中|退款金额|退回成功|部分退款|退款完成|退款到账|退货中|全部订单|订单列表|账单列表|验证码|请输入密码|支付密码|登录密码|确认支付|确认付款|美元|港币|港元|日元|欧元|英镑|[$€£]|USD|HKD|JPY|EUR|GBP",
                    Pattern.CASE_INSENSITIVE);
    private static final Pattern STATUS = Pattern.compile("支付成功|付款成功|收款成功|交易成功|已付款|已支付|已收款");
    private static final Pattern FULFILLED =
            Pattern.compile("已签收|已完成|已发货|已提前发货|已送达|已收货|配送中|已配送|打包中|运输中|交易完成|已提货|已出库");
    private static final Pattern PAID = Pattern.compile("实付(?:款)?(?:金额)?|实际支付(?:金额)?|实收(?:金额)?");
    private static final String NUMBER = "([0-9]{1,8}(?:\\.[0-9]{1,2})?)(?![0-9.,])";
    private static final Pattern PAID_NUMBER = Pattern.compile("[:：]?[-−+]?¥?" + NUMBER);
    private static final Pattern DEBIT_BEFORE_ORIGINAL =
            Pattern.compile("[-−–—﹣－]¥?" + NUMBER + "元?[|丨│]?(?:原价|原價|原金额|原订单金额|优惠前金额|原始金额)");
    private static final Pattern MONEY =
            Pattern.compile(
                    "(?<![0-9.,])(?:¥|"
                            + "[-−+](?=[0-9]{1,8}\\.)|(?=[0-9]{1,8}\\.[0-9]{1,2}(?![0-9])))"
                            + NUMBER);

    private static String compact(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKC)
                .replaceFirst(
                        "\\A[ \\t]*(?:上午|下午)?[0-9]{1,2}:[0-9]{2}[ \\t]*[^\\p{L}\\p{N}\\n]{1,10}\\n",
                        "")
                .replaceAll("[\\s\\p{Z}]+", "");
    }

    private static boolean matches(String s, RuleEngine.Draft d, boolean requireStatus) {
        if (!d.selected
                || d.candidateOnly
                || d.amountOptions.size() > 1
                || d.repairedSuffix
                || !d.hint.isEmpty()
                || !LedgerClient.valid(d)
                || "商家未识别".equals(d.shop)
                || "待补商家".equals(d.shop)
                || d.shop.trim().length() < 2
                || !s.contains(compact(d.shop))
                || RISK.matcher(s).find()) return false;
        BigDecimal expected = new BigDecimal(d.amount);
        if (expected.signum() <= 0 || d.amount.matches("[0-9]{3,}")) return false;

        boolean income = "收入".equals(d.flow);
        Matcher status = STATUS.matcher(s);
        boolean success = status.find();
        if (success && (income != status.group().contains("收款") || status.find())) return false;
        Matcher label = PAID.matcher(s);
        if (label.find()) {
            // A checkout page may already show 实付款. Without a receipt or fulfillment
            // status keep the draft selected and editable, but never submit it silently.
            if (requireStatus && !success && (income || !FULFILLED.matcher(s).find())) return false;
            if (income != label.group().contains("收")) return false;
            Matcher paid = PAID_NUMBER.matcher(s).region(label.end(), s.length());
            return paid.lookingAt()
                    && !label.find()
                    && expected.compareTo(new BigDecimal(paid.group(1))) == 0;
        }
        if (requireStatus && !success) return false;
        // Only an isolated debit on a successful detailed bill can outrank a struck-through price.
        // Recheck the original text independently for each capture scale.
        if (d.signedDebit && success && !income) {
            Matcher debit = DEBIT_BEFORE_ORIGINAL.matcher(s);
            return debit.find()
                    && expected.compareTo(new BigDecimal(debit.group(1))) == 0
                    && !debit.find();
        }
        Matcher money = MONEY.matcher(s);
        return money.find()
                && expected.compareTo(new BigDecimal(money.group(1))) == 0
                && !money.find();
    }

    static boolean clearSingle(String text, List<RuleEngine.Draft> rows) {
        return rows.size() == 1 && !rows.get(0).review && matches(compact(text), rows.get(0), true);
    }

    // One OCR scale sometimes misses a character in 支付成功. Both must independently agree
    // on all draft fields and amount evidence. At least one must read a complete payment label.
    static boolean agrees(
            String text, List<RuleEngine.Draft> rows, String other, List<RuleEngine.Draft> second) {
        if (rows.size() != 1 || second.size() != 1) return false;
        RuleEngine.Draft a = rows.get(0), b = second.get(0);
        return a.shop.equals(b.shop)
                && a.flow.equals(b.flow)
                && a.category.equals(b.category)
                && a.amount.equals(b.amount)
                && ((clearSingle(text, rows) && matches(compact(other), b, false))
                        || (clearSingle(other, second) && matches(compact(text), a, false)));
    }

    // A third scale may settle a merchant spelling only. Never vote away an amount conflict.
    static boolean checkShop(
            String text, List<RuleEngine.Draft> rows, String other, List<RuleEngine.Draft> second) {
        if (rows.size() != 1 || second.size() != 1) return false;
        RuleEngine.Draft a = rows.get(0), b = second.get(0);
        return !a.shop.equals(b.shop)
                && a.amount.equals(b.amount)
                && a.flow.equals(b.flow)
                && matches(compact(text), a, false)
                && matches(compact(other), b, false);
    }

    static boolean shouldSend(
            boolean fromExplicitCapture,
            boolean configured,
            boolean directEnabled,
            boolean foreground,
            boolean clear) {
        return fromExplicitCapture && configured && directEnabled && foreground && clear;
    }
}
