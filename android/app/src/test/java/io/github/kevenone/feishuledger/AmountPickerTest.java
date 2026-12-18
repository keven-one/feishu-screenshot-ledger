package io.github.kevenone.feishuledger;

import static org.junit.Assert.*;

import org.junit.*;

import java.io.FileInputStream;
import java.util.*;

/** Only synthetic, locally evaluated OCR text. No device, ledger or account required. */
public final class AmountPickerTest {
    private RuleEngine engine;

    @Before
    public void create() throws Exception {
        engine = new RuleEngine(new FileInputStream("src/main/assets/rules.json"));
    }

    private RuleEngine.Draft check(String text, String... expected) throws Exception {
        List<RuleEngine.Draft> parsed = engine.parse(text);
        assertEquals(1, parsed.size());
        RuleEngine.Draft d = parsed.get(0);
        assertTrue(d.selected);
        assertTrue(d.review);
        assertFalse(CapturePolicy.clearSingle(text, parsed));
        assertEquals(
                text,
                new LinkedHashSet<>(Arrays.asList(expected)),
                new LinkedHashSet<>(d.amountOptions));
        assertEquals(expected.length, d.amountOptions.size());
        return d;
    }

    @Test
    public void evenOneUnlabelledPriceAvoidsTyping() throws Exception {
        assertEquals("35.00", check("午餐 35", "35.00").amount);
        check("零钱\n18.9", "18.90");
        check("餐费 31.\n9\n甜点 16", "31.90", "16.00");
        check("请支付 25\n待付款 26.8", "25.00", "26.80");
    }

    @Test
    public void bothFallbacksOfferDistinctAmountsWithoutAutoPosting() throws Exception {
        check("小碗面\n¥16.00\n¥14.00\n支付成功", "16.00", "14.00");
        check("今天吃饭\n12.5\n18\n36\n¥12.50\n18元", "12.50", "18.00", "36.00");
        check(
                "¥12.5   ¥18   ¥36.00\n13.7元\n¥28\n￥1,234.56",
                "12.50",
                "18.00",
                "36.00",
                "13.70",
                "28.00",
                "1234.56");
        check("- 42.8\n原价 46\n优惠 3.2", "42.80", "46.00", "3.20");
        check("咖啡 ¥26.5 套餐 ￥46\n88折 共4份", "26.50", "46.00");
        check(
                "订单\n点餐\n青禾小炒\n就餐中\n时蔬\n28.00\n共4件\n76.50\n其他菜品\n8.50\n去结账",
                "28.00",
                "76.50",
                "8.50");
    }

    @Test
    public void unrelatedDigitsAreNotOfferedAsPrices() throws Exception {
        check("07:59 4G 23\n2025-08-20 11:49:32\n共4件\n×2\n1.5折\n订单号 987653\n支付时间 10:23\n余额¥0.00");
        check(
                "9:12\n"
                        + "4G\n"
                        + "22\n"
                        + "3件\n"
                        + "电话 12345678901\n"
                        + "2026年3月6日\n"
                        + "银行卡(6732)\n"
                        + "交易单号\n"
                        + "4632156754332245\n"
                        + "取餐号: 36");
        check("点餐\n就餐中\n•\n4\n共4件\n去结账");
        check("我的订单\n待发货\n1\n待收货 2\n待评价(5)\n× 1\n7天无理由退货");
        check("订单号 1234\n优惠 0.00\n合计 ¥0");
    }

    @Test
    public void differingReadingsCanBePickedFromTheSameDraft() throws Exception {
        List<RuleEngine.Draft> x = engine.parse("午餐 35"), y = engine.parse("午餐 38");
        RuleEngine.Draft merged = RuleEngine.reconcile(x, y, false).get(0);
        assertEquals(Arrays.asList("35.00", "38.00"), merged.amountOptions);
        assertTrue(merged.review);
    }

    @Test
    public void knownAmountCanCorroborateOneClearReadButNewGuessesCannot() throws Exception {
        String clear = "支付成功\n青禾咖啡店\n¥ 18.80\n收款方\n青禾咖啡店\n支付方式\n零钱\n完成";
        String fuzzy = clear.replace("支付成功", "支付戌功");
        List<RuleEngine.Draft> x = engine.parse(fuzzy), y = engine.parse(clear);
        assertFalse(CapturePolicy.clearSingle(fuzzy, x));
        assertTrue(CapturePolicy.agrees(fuzzy, x, clear, y));
        assertFalse(CapturePolicy.agrees(fuzzy, x, fuzzy, x));
        String extra = fuzzy + "\n午餐 22.50";
        assertFalse(CapturePolicy.agrees(extra, engine.parse(extra), clear, y));
        RuleEngine.Draft weak = check("早餐 18.8", "18.80");
        weak.shop = y.get(0).shop;
        weak.category = y.get(0).category;
        assertFalse(CapturePolicy.agrees(clear, Collections.singletonList(weak), clear, y));
    }

    @Test
    public void paidLabelsRankAheadOfBareNumbersAndMisreadCurrencyMarks() throws Exception {
        RuleEngine.Draft receipt =
                check(
                        "订单\n今日小馆\n优惠 ¥8.5\n会员积分 1280\n实付：v39.28（免运费）\n其他 66",
                        "39.28",
                        "8.50",
                        "66.00");
        assertEquals("39.28", receipt.amountOptions.get(0));
        RuleEngine.Draft total =
                check("餐费 28\n56.50\n合计：76.5\n其他数字 799", "76.50", "28.00", "56.50", "799.00");
        assertEquals("76.50", total.amountOptions.get(0));
        assertEquals("799.00", total.amountOptions.get(3));
    }
}
