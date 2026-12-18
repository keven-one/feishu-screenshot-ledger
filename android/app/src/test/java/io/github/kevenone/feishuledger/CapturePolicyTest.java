package io.github.kevenone.feishuledger;

import static org.junit.Assert.*;

import org.junit.*;

import java.io.*;
import java.util.*;

public final class CapturePolicyTest {
    private static final String PAID = "微信支付\n支付成功\n¥18.80\n青禾咖啡店\n支付方式 零钱\n完成";

    private static RuleEngine.Draft known() {
        return new RuleEngine.Draft("青禾咖啡店", "18.80", "餐饮", "支出", false);
    }

    private boolean can(String text, RuleEngine.Draft d) {
        return CapturePolicy.clearSingle(text, Collections.singletonList(d));
    }

    @Test
    public void clearPaymentOrderAndReceiptQualify() throws Exception {
        RuleEngine e = new RuleEngine(new FileInputStream("src/main/assets/rules.json"));
        for (String s :
                new String[] {
                    PAID,
                    "支付寶\n付款成功\n青禾咖啡店\n-18.80\n支付方式\n余额",
                    "已签收\n青年文具专卖店\n绘画笔\n¥36.90\n优惠 ¥10\n实付 ¥26.90\n申请退款\n查看物流"
                }) {
            List<RuleEngine.Draft> rows = e.parse(s);
            assertTrue("clear " + s, CapturePolicy.clearSingle(s, rows));
        }
        assertTrue(
                can(
                        "收款成功\n春光茶馆\n¥16.88",
                        new RuleEngine.Draft("春光茶馆", "16.88", "其他收入", "收入", false)));
    }

    @Test
    public void multipleOrRiskyItemsRemainEditableAndSelected() {
        assertFalse(CapturePolicy.clearSingle(PAID, Arrays.asList(known(), known())));
        for (String extra :
                new String[] {
                    "\n退款成功",
                    "\n待付款",
                    "\n交易关闭",
                    "\n全部订单",
                    "\n付款失败",
                    "\n其他商家 实付 ¥2.18",
                    "\n未支付",
                    "\n退款中",
                    "\n美元",
                    "\n登录验证码",
                    "\n已取消",
                    "\n待支付",
                    "\n另一笔 ¥18.80",
                    "\n收款成功"
                }) {
            RuleEngine.Draft d = known();
            assertFalse(extra, can(PAID + extra, d));
            assertTrue(d.selected);
        }
        for (String s :
                new String[] {
                    "青禾咖啡店\n¥18.80",
                    "请确认支付\n青禾咖啡店\n¥18.80",
                    "支付成功\n青禾咖啡店\n¥1880",
                    "支付成功\n¥18.80",
                    "未支付成功\n青禾咖啡店\n¥18.80"
                }) {
            assertFalse(s, can(s, known()));
        }
        RuleEngine.Draft d = known();
        d.review = true;
        assertFalse(can(PAID, d));
        d.review = false;
        d.selected = false;
        assertFalse(can(PAID, d));
        d.selected = true;
        d.amount = "0";
        assertFalse(can(PAID, d));
        d.amount = "18.80";
        d.shop = "商家未识别";
        assertFalse(can(PAID, d));
    }

    @Test
    public void onlyForegroundExplicitCaptureCanDirectPost() {
        assertTrue(CapturePolicy.shouldSend(true, true, true, true, true));
        for (int i = 0; i < 5; i++) {
            boolean[] flags = {true, true, true, true, true};
            flags[i] = false;
            assertFalse(CapturePolicy.shouldSend(flags[0], flags[1], flags[2], flags[3], flags[4]));
        }
    }

    @Test
    public void twoReadingsMustAgreeOnAllFields() {
        List<RuleEngine.Draft> first = Collections.singletonList(known());
        RuleEngine.Draft alternative = known();
        List<RuleEngine.Draft> next = Collections.singletonList(alternative);
        alternative.review = true;
        String missingStatus = PAID.replace("支付成功", "支付戌功");
        assertTrue(CapturePolicy.agrees(PAID, first, missingStatus, next));
        assertTrue(CapturePolicy.agrees(missingStatus, next, PAID, first));
        assertFalse(CapturePolicy.agrees(missingStatus, next, missingStatus, next));
        assertFalse(CapturePolicy.agrees(PAID, first, missingStatus + "\n退款成功", next));
        alternative.amount = "1880";
        assertFalse(CapturePolicy.agrees(PAID, first, PAID, next));
        alternative.amount = "18.80";
        alternative.category = "其他";
        assertFalse(CapturePolicy.agrees(PAID, first, PAID, next));
        alternative.category = "餐饮";
        alternative.flow = "收入";
        assertFalse(CapturePolicy.agrees(PAID, first, PAID, next));
        alternative.flow = "支出";
        alternative.shop = "昔禾咖啡店";
        String other = PAID.replace("青禾", "昔禾");
        assertFalse(CapturePolicy.agrees(PAID, first, other, next));
        assertTrue(CapturePolicy.checkShop(PAID, first, other, next));
        alternative.amount = "18.00";
        assertFalse(CapturePolicy.checkShop(PAID, first, other.replace("18.80", "18.00"), next));
        alternative.amount = "18.80";
        assertFalse(CapturePolicy.checkShop(PAID, first, other + "\n待付款", next));
        assertFalse(CapturePolicy.checkShop(PAID, first, PAID, Arrays.asList(known(), known())));
    }

    @Test
    public void neverGuessFromPriceOrCurrency() {
        for (String s :
                new String[] {
                    "已签收\n青禾咖啡店\n商品总价¥18.80\n实付¥6.50",
                    "已签收\n青禾咖啡店\n实付¥18.80\n实付¥18.80",
                    "青禾咖啡店\n支付成功\n¥18.80\n¥10.90",
                    "青禾咖啡店\n支付成功\n¥18.801",
                    "青禾咖啡店\n已支付\n¥18,800.00",
                    "青禾咖啡店\n实付款 ¥18.80\n待支付",
                    "青禾咖啡店\n收款成功\n¥18.80"
                }) {
            assertFalse(s, can(s, known()));
        }
        assertTrue(can("已签收\n共优惠￥3\n青禾咖啡店\n实付：￥ 18.80 （免运费）\n申请退款", known()));
    }

    @Test
    public void checkoutMustNotBeTreatedAsACompletedPurchase() throws Exception {
        String order = "青禾咖啡店\n美式咖啡\n实付款 ¥18.80";
        for (String trailer :
                new String[] {
                    "", "提交订单", "立即支付", "去支付", "去付款", "等待买家付款", "待买家付款", "待确认支付", "等待支付", "确认下单",
                    "立即下单", "还需支付", "支付已取消", "付款超时", "已关闭", "退款处理中", "退款已到账", "支付未完成", "支付失败"
                }) {
            assertFalse(trailer, can(order + "\n" + trailer, known()));
            if (!trailer.isEmpty())
                assertFalse(trailer, can("已签收\n" + order + "\n" + trailer, known()));
        }
        for (String status :
                new String[] {"已签收", "已完成", "交易成功", "已发货", "已送达", "打包中", "配送中", "已提前发货", "已收货"}) {
            assertTrue(status, can(status + "\n" + order + "\n申请退款", known()));
        }
        assertTrue(can("已签收\n青禾咖啡店\n商品价¥21.80\n共优惠¥3\n实付款金额 ¥18.80", known()));
        RuleEngine.Draft incomplete = known();
        assertFalse(can(order, incomplete));
        assertTrue(incomplete.selected);
        assertEquals("18.80", incomplete.amount);
    }
}
