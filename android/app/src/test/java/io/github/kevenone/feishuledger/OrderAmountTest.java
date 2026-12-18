package io.github.kevenone.feishuledger;

import static org.junit.Assert.*;

import org.junit.*;

import java.io.FileInputStream;
import java.util.*;

/** Synthetic examples only. Cover the two layouts independently of fonts and OCR engines. */
public final class OrderAmountTest {
    private RuleEngine engine;
    private static final String STORE = "青禾小炒（东湖店）";
    private static final String DINING = "订单\n点餐\n储值\n外卖\n" + STORE + "〉\n就餐中\n";
    private static final String ITEMS = "\n共4件\n时蔬\n米饭\n加菜\n去结账";
    private static final String COMPANY = "青禾餐饮有限公司";
    private static final String HEADER = "全部账单\n" + COMPANY + "\n";
    private static final String PRICES = "\n原价\n优惠\n¥88.60\n银行卡立减优惠¥2.00";
    private static final String DETAILS =
            "\n当前状态\n支付时间\n商品\n商户全称\n支付成功\n" + "青禾小炒（东湖店）订单\n" + COMPANY + "\n收单机构\n支付方式\n交易单号";

    @Before
    public void create() throws Exception {
        engine = new RuleEngine(new FileInputStream("src/main/assets/rules.json"));
    }

    private RuleEngine.Draft single(String text) throws Exception {
        List<RuleEngine.Draft> result = engine.parse(text);
        assertEquals(1, result.size());
        assertTrue(result.get(0).selected);
        return result.get(0);
    }

    @Test
    public void diningOrderOffersCheckedProvisionalAmountWithoutTyping() throws Exception {
        for (String price :
                new String[] {
                    "¥76.5",
                    "·76.5",
                    "•76.5",
                    "・76.5",
                    "￥ 76.50",
                    "¥\n76.5",
                    "76.5",
                    "y76.5\n|●ee",
                    "76.5\n●00"
                }) {
            String text = DINING + price + ITEMS;
            RuleEngine.Draft d = single(text);
            assertEquals("76.50", d.amount);
            assertEquals(STORE, d.shop);
            assertEquals("餐饮", d.category);
            assertEquals("支出", d.flow);
            assertTrue(d.review);
            assertTrue(d.hint.contains("结账"));
            assertFalse(CapturePolicy.clearSingle(text, Collections.singletonList(d)));
        }
    }

    @Test
    public void diningTotalAfterTheCountOutranksAnUnmarkedDishOrBadge() throws Exception {
        for (String block :
                new String[] {
                    "时蔬\n28.00\n共4件\n76.50",
                    "时蔬\n28.00\n共4件 合计 y76.50",
                    "时蔬\n28.00\n共4件\n¥76.50",
                    "时蔬\n28.00\n共4件\n合计：￥76.5",
                    "•\n4\n共4件\n76.50",
                    "y\n4\n共4件\n76.50",
                    "·\n4\n共4份  总计 ¥76.50",
                    "·\n76.5\n共4件"
                }) {
            String text = DINING + block + "\n去结账";
            RuleEngine.Draft d = single(text);
            assertEquals(block, "76.50", d.amount);
            assertEquals(STORE, d.shop);
            assertTrue(d.review);
            assertTrue(d.hint.contains("结账"));
            assertFalse(CapturePolicy.clearSingle(text, Collections.singletonList(d)));
        }
    }

    @Test
    public void cartBulletsAndConflictingPricesNeverPreselectTheQuantityOrBareDish()
            throws Exception {
        for (String block :
                new String[] {
                    "•\n4\n共4件",
                    "y\n4\n共4件",
                    "·\n4\n共4份",
                    "时蔬\n28.00\n共4件\n76.50\n其他菜品\n8.50",
                    "时蔬\n28.00\n共4件 合计 0.00",
                    "时蔬\n28.00\n共4件\n已优惠 5.00"
                }) {
            String text = DINING + block + "\n去结账";
            RuleEngine.Draft d = single(text);
            assertTrue(block, d.review);
            assertTrue(block, d.amount.isEmpty());
            assertFalse(CapturePolicy.clearSingle(text, Collections.singletonList(d)));
        }
    }

    @Test
    public void detailedPaymentUsesDebitBeforeListPriceAndDiscount() throws Exception {
        for (String price : new String[] {"-86.60", "−86.60", "－ ￥86.60", "— 86.60", "-\n86.60"}) {
            String text =
                    "9:18 $\n"
                            + HEADER
                            + price
                            + (price.startsWith("−") ? PRICES.replace("原价", "|原价") : PRICES)
                            + DETAILS;
            RuleEngine.Draft d = single(text);
            assertEquals("86.60", d.amount);
            assertEquals("支出", d.flow);
            assertEquals("餐饮", d.category);
            assertEquals(STORE, d.shop);
            assertFalse(d.review);
            assertTrue(
                    CapturePolicy.agrees(
                            text, Collections.singletonList(d), text, engine.parse(text)));
        }
    }

    @Test
    public void interleavedFieldsAndMissingProductTitleUseMerchantLine() throws Exception {
        String text = HEADER + "-86.60\n原价 ¥88.60\n优惠 ¥2.00\n当前状态 支付成功\n商品 午餐\n商户全称 " + COMPANY;
        RuleEngine.Draft d = single(text);
        assertEquals("86.60", d.amount);
        assertEquals(COMPANY, d.shop);
        assertEquals("餐饮", d.category);
    }

    @Test
    public void keepUnrelatedAndConflictingAmountsOutOfDirectEntry() throws Exception {
        for (String text :
                new String[] {
                    HEADER + "-86.60" + PRICES + DETAILS + "\n-10.00",
                    HEADER + "-86.60" + PRICES + DETAILS + "\n退款成功",
                    HEADER + "-86.60" + PRICES + DETAILS + "\n支付失败",
                    HEADER + "-86.60" + PRICES + DETAILS + "\n支付成功\n-19.00",
                    HEADER + "-86.60" + PRICES + DETAILS + "\n退款中",
                    HEADER + "-86.60" + PRICES + DETAILS + "\n美元",
                    HEADER + "-86.60" + PRICES + DETAILS + "\nUSD",
                    DINING + "¥18.00\n¥28.00" + ITEMS,
                    DINING + "共4件\n去结账",
                    DINING + "仅优惠¥10.00" + ITEMS,
                    DINING + "¥0.0" + ITEMS,
                    "订单\n点餐\n优惠券\n¥9.90\n加入购物车"
                }) {
            assertFalse(CapturePolicy.clearSingle(text, engine.parse(text)));
        }
    }
}
