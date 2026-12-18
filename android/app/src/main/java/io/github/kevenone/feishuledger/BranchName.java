package io.github.kevenone.feishuledger;

import java.util.regex.Pattern;

/**
 * Only a separate, identifiable branch name may be reread. Never change the branch suffix or money.
 */
final class BranchName {
    private BranchName() {}

    private static final Pattern DINING = Pattern.compile("就餐中|用餐中|堂食中|[去待]结[账帐]");
    private static final Pattern DETAIL = Pattern.compile("支付成功|付款成功|交易成功");
    private static final Pattern BRANCH =
            Pattern.compile(
                    "[\\p{L}0-9·&._ \\-]{2,30}[(（][\\p{L}0-9· \\-]{1,16}店[)）]"
                        + " *(?:订单|[>＞›〉》❯»﹥⟩→])?");

    static boolean eligible(String page) {
        return (page.contains("店)") || page.contains("店）"))
                && (DINING.matcher(page).find()
                        || (page.contains("订单") && DETAIL.matcher(page).find()));
    }

    static boolean candidate(String text) {
        return text != null && BRANCH.matcher(text).matches();
    }

    static String resolve(String line, String first, String second, String third) {
        if (!candidate(line)) return line;
        String read;
        if (first != null && (first.equals(second) || first.equals(third))) read = first;
        else if (second != null && second.equals(third)) read = second;
        else return line;
        if (line.length() != read.length() || !candidate(read)) return line;
        int end = Math.max(line.indexOf('('), line.indexOf('（'));
        int different = 0;
        for (int i = 0; i < line.length(); i++) {
            char a = line.charAt(i), b = read.charAt(i);
            if (a == b) continue;
            if (i >= end
                    || ++different > 1
                    || Character.UnicodeBlock.of(a) != Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS
                    || Character.UnicodeBlock.of(b)
                            != Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS) return line;
        }
        return read;
    }
}
