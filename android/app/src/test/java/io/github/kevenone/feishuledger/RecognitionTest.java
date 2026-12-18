package io.github.kevenone.feishuledger;

import static org.junit.Assert.*;

import org.junit.Before;
import org.junit.Test;

import java.io.*;
import java.util.*;

public final class RecognitionTest {
    private RuleEngine engine;

    @Before
    public void setup() throws Exception {
        engine = new RuleEngine(new FileInputStream("src/main/assets/rules.json"));
    }

    @Test
    public void preferPaidOverDiscountOrListPrice() throws Exception {
        List<RuleEngine.Draft> rows =
                engine.parse(
                        "已签收\n已按承诺送货上门\n春草绳具店\n元旦优惠\n"
                                + "跳绳手柄配件\n¥3.67\nx1\n7天无理由退货\n分享商品\n联系商家\n申请退款\n"
                                + "共优惠 ¥3\n实付：¥0.67（免运费）\n订单编号 2026121111223\n查看物流\n确认收货");
        assertEquals(1, rows.size());
        assertEquals("0.67", rows.get(0).amount);
        assertTrue(rows.get(0).selected);
    }

    @Test
    public void twoSelectedRowsAndTwoStores() throws Exception {
        List<RuleEngine.Draft> rows =
                engine.parse(
                        "全部订单\n青禾服饰旗舰店\n已签收\n女士纯棉长袖上衣\n实付 ¥68.80\n"
                                + "查看物流 申请售后 再买一单\n云朵便利店\n已发货\n牛奶和面包\n实付 ¥12.50\n查看物流\n确认收货");
        assertEquals(2, rows.size());
        assertEquals("68.80", rows.get(0).amount);
        assertEquals("12.50", rows.get(1).amount);
        assertEquals("青禾服饰旗舰店", rows.get(0).shop);
        assertEquals("云朵便利店", rows.get(1).shop);
        assertTrue(rows.get(0).selected && rows.get(1).selected);
    }

    @Test
    public void equalPriceOrdersWithUnknownShopsStaySelectedAndFlagged() throws Exception {
        List<RuleEngine.Draft> rows =
                engine.parse("已签收\n商店一\n实付 ¥29.90\n申请售后\n已签收\n商店二\n实付 ¥29.90\n确认收货");
        assertEquals(2, rows.size());
        for (RuleEngine.Draft d : rows) {
            assertEquals("29.90", d.amount);
            assertTrue(d.selected);
            if ("商家未识别".equals(d.shop)) assertTrue(d.review);
        }
    }

    @Test
    public void reorderedSecondPassCannotTransplantAnotherOrdersShop() {
        RuleEngine.Draft a = new RuleEngine.Draft("春晓书店", "29.90", "购物", "支出", false);
        RuleEngine.Draft b = new RuleEngine.Draft("轻舟文具店", "11.80", "购物", "支出", false);
        RuleEngine.Draft secondB = new RuleEngine.Draft("轻舟文具店", "11.80", "购物", "支出", false);
        RuleEngine.Draft secondA = new RuleEngine.Draft("春晓书店", "29.90", "购物", "支出", false);
        List<RuleEngine.Draft> rows =
                RuleEngine.reconcile(Arrays.asList(a, b), Arrays.asList(secondB, secondA), true);
        assertEquals(2, rows.size());
        assertEquals("春晓书店", rows.get(0).shop);
        assertEquals("29.90", rows.get(0).amount);
        assertEquals("轻舟文具店", rows.get(1).shop);
        assertEquals("11.80", rows.get(1).amount);
        for (RuleEngine.Draft d : rows) assertTrue(d.selected && d.review);
    }

    @Test
    public void fullOrdersFollowedByCroppedPriceDoNotMakeAnExtraPayment() throws Exception {
        List<RuleEngine.Draft> rows =
                engine.parse(
                        "全部订单\n"
                                + "商城 团购 服务\n"
                                + "全部 待支付 待发货1 待收货3\n"
                                + "春晓的小店\n"
                                + "打包中\n"
                                + "儿童羽绒外套\n"
                                + "¥139.90\n"
                                + "连帽羽绒服/140\n"
                                + "x1\n"
                                + "7天无理由退货\n"
                                + "实付 ¥139.90\n"
                                + "打包中 预计后天送达\n"
                                + "更多 申请退款 修改地址 联系商家\n"
                                + "QUID童装推荐\n"
                                + "QUID童装\n"
                                + "已提前发货\n"
                                + "QUID羽绒服\n"
                                + "¥108.90\n"
                                + "x1\n"
                                + "实付 ¥108.90\n"
                                + "已提前发货 预计明天送达\n"
                                + "更多 申请售后 查看物流 确认收货\n"
                                + "初雪服饰馆\n"
                                + "已签收\n"
                                + "厚款花纱拉绒帽\n"
                                + "¥159.00\n"
                                + "x1\n"
                                + "7天无理由退货");
        assertEquals(2, rows.size());
        assertEquals("春晓的小店", rows.get(0).shop);
        assertEquals("139.90", rows.get(0).amount);
        assertEquals("QUID童装", rows.get(1).shop);
        assertEquals("108.90", rows.get(1).amount);
        assertTrue(rows.get(0).selected && rows.get(1).selected);
    }

    @Test
    public void insufficientTextIsAnEditableDraft() throws Exception {
        List<RuleEngine.Draft> rows = engine.parse("未完整显示的订单");
        assertEquals(1, rows.size());
        RuleEngine.Draft d = rows.get(0);
        assertTrue(d.selected && d.review);
        assertTrue(d.amount.isEmpty());
    }

    @Test
    public void contradictoryReadingsStaySelectedForReview() {
        RuleEngine.Draft a = new RuleEngine.Draft("便利店", "1250", "购物", "支出", false);
        RuleEngine.Draft b = new RuleEngine.Draft("便利店", "12.50", "购物", "支出", false);
        RuleEngine.Draft d =
                RuleEngine.reconcile(
                                Collections.singletonList(a), Collections.singletonList(b), true)
                        .get(0);
        assertTrue(d.selected && d.review);
        assertFalse(d.hint.isEmpty());
    }

    @Test
    public void duplicateSuffixNeedsSupportFromOtherReading() {
        for (boolean reverse : new boolean[] {false, true}) {
            RuleEngine.Draft shorter = new RuleEngine.Draft("多多使利店", "1250", "购物", "支出", false);
            RuleEngine.Draft overlap = new RuleEngine.Draft("多多便使利店", "12.50", "购物", "支出", false);
            RuleEngine.Draft merged =
                    RuleEngine.reconcile(
                                    Collections.singletonList(reverse ? overlap : shorter),
                                    Collections.singletonList(reverse ? shorter : overlap),
                                    true)
                            .get(0);
            assertEquals("多多便利店", merged.shop);
            assertEquals("12.50", merged.amount);
            assertTrue(merged.review && merged.selected);
        }
        RuleEngine.Draft legit = new RuleEngine.Draft("多多便便利店", "1.00", "购物", "支出", false);
        RuleEngine.correctSuffix(legit);
        assertEquals("多多便便利店", legit.shop);
    }

    @Test
    public void repeatedLargeIntegerSuggestsDecimalCheckButKeepsSelection() throws Exception {
        String screenshot = "支付成功\n¥1250\n青禾咖啡店\n支付方式 零钱\n完成";
        List<RuleEngine.Draft> pair =
                RuleEngine.reconcile(engine.parse(screenshot), engine.parse(screenshot), true);
        assertEquals(1, pair.size());
        RuleEngine.Draft d = pair.get(0);
        assertEquals("1250", d.amount);
        assertTrue(d.hint.contains("小数点"));
        assertTrue(d.review && d.selected);
        assertFalse(engine.parse(screenshot.replace("1250", "125.00")).get(0).hint.contains("小数点"));
    }

    @Test
    public void aChangedMerchantUsesTheMoreSpecificCategoryForTheSameExpense() {
        RuleEngine.Draft x = new RuleEngine.Draft("山水便梗利店", "12.50", "购物", "支出", false);
        RuleEngine.Draft y = new RuleEngine.Draft("山水使利店", "12.50", "餐饮", "支出", false);
        RuleEngine.reconcile(Collections.singletonList(x), Collections.singletonList(y), true);
        assertEquals("山水便利店", x.shop);
        assertEquals("餐饮", x.category);
        assertTrue(x.review);
        assertTrue(x.selected);
        RuleEngine.Draft z = new RuleEngine.Draft("山水便梗利店", "12.50", "购物", "支出", false);
        RuleEngine.Draft other = new RuleEngine.Draft("山水便利店", "125.00", "餐饮", "支出", false);
        RuleEngine.reconcile(Collections.singletonList(z), Collections.singletonList(other), true);
        assertEquals("购物", z.category);
        assertTrue(z.review);
    }

    @Test
    public void onlyPotentialOcrOverlapChangesSecondReadingSize() {
        RuleEngine.Draft a = new RuleEngine.Draft("山泉便使利店", "12.50", "购物", "支出", false);
        RuleEngine.Draft b = new RuleEngine.Draft("便便便利店", "18.00", "购物", "支出", false);
        RuleEngine.Draft c = new RuleEngine.Draft("山泉使利店", "12.50", "购物", "支出", false);
        assertTrue(RuleEngine.mayOverlapSuffix(Arrays.asList(b, a)));
        assertFalse(RuleEngine.mayOverlapSuffix(Arrays.asList(b, c)));
        List<RuleEngine.Draft> result =
                RuleEngine.reconcile(
                        Arrays.asList(b, a),
                        Arrays.asList(new RuleEngine.Draft("便便便利店", "18.00", "购物", "支出", false), c),
                        false);
        assertEquals("便便便利店", result.get(0).shop);
        assertEquals("山泉便利店", result.get(1).shop);
        assertTrue(result.get(1).review && result.get(1).selected);
    }
}
