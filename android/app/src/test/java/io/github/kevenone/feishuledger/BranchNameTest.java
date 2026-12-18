package io.github.kevenone.feishuledger;

import static org.junit.Assert.*;

import org.junit.Test;

public final class BranchNameTest {
    @Test
    public void onlyReplaceOneHanCharacterWithTwoMatchingLocalReads() {
        String correct = "映月小炒(南门店)订单";
        String first = "映月小妙(南门店)订单";
        assertEquals(correct, BranchName.resolve(first, correct, correct, null));
        assertEquals(correct, BranchName.resolve(first, "", correct, correct));
        assertEquals(first, BranchName.resolve(first, correct, null, ""));
        assertEquals(first, BranchName.resolve(first, correct, "映月小沙(南门店)订单", ""));
        assertEquals(first, BranchName.resolve(first, "映月小炒(北门店)订单", "映月小炒(北门店)订单", null));
    }

    @Test
    public void doNotReinterpretAmountsBranchesOrAnotherOrder() {
        String line = "映月小炒(南门店)订单";
        for (String other :
                new String[] {
                    "映月小炒(北门店)订单", "映月小炒(南门店)退款", "映月小炒(南门店)订单\n¥21.90", "¥12.00", "映月小炒(店)订单"
                }) {
            assertEquals(line, BranchName.resolve(line, other, other, other));
        }
        assertTrue(BranchName.eligible("订单\n点餐\n就餐中\n映月小炒(南门店)>\n¥17.5\n共3件\n去结账"));
        assertTrue(BranchName.eligible("支付成功\n全部账单\n" + line));
        assertFalse(BranchName.eligible("订单列表\n" + line));
        assertFalse(BranchName.eligible("商品推荐\n" + line));
    }
}
