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
}
