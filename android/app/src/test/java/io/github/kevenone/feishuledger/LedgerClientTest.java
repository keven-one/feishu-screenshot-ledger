package io.github.kevenone.feishuledger;

import static org.junit.Assert.*;

import org.json.*;
import org.junit.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class LedgerClientTest {
    private static final String ROOT = "https://demo.feishu.cn/base/ExampleOnly2026";
    private static final String GRID = ROOT + "?table=tblExample&view=vewExample";
    private static final String CODE = "pt-" + "X".repeat(30);
    private static final byte[] IMAGE = {-1, -40, -1, 4, 5, 6, -1, -39};

    private static LedgerConfig config() {
        return LedgerConfig.from(CODE, "小林", GRID);
    }

    private static List<RuleEngine.Draft> orders() {
        return Arrays.asList(
                new RuleEngine.Draft("一号\"配件店", "0.67", "购物", "支出", true),
                new RuleEngine.Draft("云朵便利店", "12.50", "日用生鲜", "支出", false));
    }

    private static final class Fake implements LedgerClient.Transport {
        final List<String> paths = new ArrayList<>();
        final List<byte[]> bodies = new ArrayList<>();
        final List<String> types = new ArrayList<>();
        final Queue<String> answers = new ArrayDeque<>();

        @Override
        public byte[] send(String method, String path, String type, byte[] body, String key)
                throws IOException {
            assertEquals(CODE, key);
            assertEquals(body == null ? "GET" : "POST", method);
            paths.add(path);
            bodies.add(body);
            types.add(type);
            String result = answers.remove();
            if (result.equals("timeout")) throw new IOException(CODE);
            if (result.startsWith("HTTP "))
                throw new HttpsTransport.HttpError(Integer.parseInt(result.substring(5)));
            return result.getBytes(StandardCharsets.UTF_8);
        }
    }

    private static final String UPLOAD = "{\"code\":0,\"data\":{\"file_token\":\"demoIMG999\"}}";

    private static String success(int id) {
        return "{\"code\":0,\"data\":{\"record\":{\"record_id\":\"recTest" + id + "\"}}}";
    }

    private static String fields() throws Exception {
        JSONArray fields = new JSONArray();
        int n = 0;
        for (String name : new String[] {"商家", "金额", "分类", "收支", "成员", "付款截图"})
            fields.put(
                    new JSONObject()
                            .put("field_name", name)
                            .put("type", new int[] {1, 2, 3, 3, 1, 17}[n++]));
        return new JSONObject()
                .put("code", 0)
                .put("data", new JSONObject().put("items", fields))
                .toString();
    }

    private static UUID uuid(String path) {
        String tail = path.substring(path.indexOf("client_token=") + 13);
        UUID u = UUID.fromString(tail);
        assertEquals(4, u.version());
        assertEquals(2, u.variant());
        return u;
    }

    @Test
    public void fullUrlOnlyAndRecordJump() {
        LedgerConfig d =
                LedgerConfig.from(
                        " " + CODE + "\n",
                        " 小林 ",
                        ROOT + "?from=copy_link&view=vewExample&table=tblExample&trace=abc");
        assertEquals("小林", d.member);
        assertEquals(GRID, d.url);
        assertEquals(GRID + "&record=recDemo", d.view("recDemo"));
        assertEquals(GRID, d.view("recMalicious&redirect=abc"));
        assertEquals(
                ROOT + "?table=tblExample",
                LedgerConfig.from(CODE, "", ROOT + "?table=tblExample").url);
        assertFalse(d.toString().contains(CODE));
        for (String url :
                Arrays.asList(
                        GRID.replace("https:", "http:"),
                        GRID.replace(".cn/", ".cn.fake.invalid/"),
                        GRID.replace("demo.", "demo@"),
                        GRID.replace("/base/", "/wiki/"),
                        ROOT,
                        GRID + "?abc",
                        GRID + "#x",
                        GRID + "&table=tblOther",
                        GRID + "&view=vewOther",
                        GRID + "%00",
                        GRID.replace(".cn/", ".cn:400/"),
                        GRID.replace("tblExample", "tbl"),
                        GRID.replace("table", "%74able"),
                        GRID + "\nfoo"))
            assertThrows(IllegalArgumentException.class, () -> LedgerConfig.from(CODE, "", url));
        for (String bad : Arrays.asList("", CODE + "\r\nInjected", "wrong", "pt- ", CODE + "\""))
            assertThrows(IllegalArgumentException.class, () -> LedgerConfig.from(bad, "", GRID));
        for (String bad :
                Arrays.asList(CODE, "a" + CODE, "https://example.org", "小\n林", "好".repeat(21)))
            assertThrows(IllegalArgumentException.class, () -> LedgerConfig.from(CODE, bad, GRID));
    }

    @Test
    public void testConnectionIsReadOnlyAndChecksColumns() throws Exception {
        Fake t = new Fake();
        LedgerClient c = new LedgerClient(t);
        t.answers.add(fields());
        c.check(config());
        assertEquals(1, t.paths.size());
        assertNull(t.bodies.get(0));
        assertEquals(
                "/bitable/v1/apps/ExampleOnly2026/tables/tblExample/fields?page_size=100",
                t.paths.get(0));
        for (String s :
                new String[] {
                    fields().replace("付款截图", "附件"),
                    fields().replace(":17", ":1"),
                    "{\"code\":0}",
                    "{}"
                }) {
            t.answers.add(s);
            assertThrows(LedgerClient.Failure.class, () -> c.check(config()));
        }
    }

    @Test
    public void uploadsWholeImageOncePostsRowsAsNumbers() throws Exception {
        Fake t = new Fake();
        Collections.addAll(t.answers, UPLOAD, success(1), success(2));
        LedgerClient.Batch batch = new LedgerClient.Batch(IMAGE);
        List<RuleEngine.Draft> ds = orders();
        new LedgerClient(t).save(config(), batch, ds);
        assertEquals(3, t.paths.size());
        assertEquals("/drive/v1/medias/upload_all", t.paths.get(0));
        assertTrue(t.types.get(0).startsWith("multipart/form-data; boundary="));
        String multipart = new String(t.bodies.get(0), StandardCharsets.ISO_8859_1);
        for (String x :
                Arrays.asList(
                        "name=\"parent_type\"\r\n\r\nbitable_image",
                        "name=\"parent_node\"\r\n\r\nExampleOnly2026",
                        "name=\"size\"\r\n\r\n8",
                        "filename=\"receipt.jpg\"",
                        "Content-Type: image/jpeg",
                        new String(IMAGE, StandardCharsets.ISO_8859_1)))
            assertTrue(multipart.contains(x));
        for (int i = 0; i < 2; i++) {
            assertTrue(
                    t.paths
                            .get(i + 1)
                            .startsWith(
                                    "/bitable/v1/apps/ExampleOnly2026/tables/tblExample/records?client_token="));
            String payload = new String(t.bodies.get(i + 1), StandardCharsets.UTF_8);
            assertFalse(payload.contains(CODE));
            JSONObject fields = new JSONObject(payload).getJSONObject("fields");
            assertEquals("小林", fields.getString("成员"));
            assertEquals(ds.get(i).shop, fields.getString("商家"));
            assertEquals("支出", fields.getString("收支"));
            assertTrue(fields.get("金额") instanceof Number);
            assertEquals(
                    0,
                    new BigDecimal(ds.get(i).amount)
                            .compareTo(new BigDecimal(fields.get("金额").toString())));
            assertEquals(
                    "demoIMG999",
                    fields.getJSONArray("付款截图").getJSONObject(0).getString("file_token"));
        }
        assertNotEquals(uuid(t.paths.get(1)), uuid(t.paths.get(2)));
        assertEquals(2, batch.saved.size());
        assertEquals(GRID, batch.url(config()));
    }

    @Test
    public void unselectedRowsNeverPostedAndIdenticalRowsHaveDistinctTokens() throws Exception {
        List<RuleEngine.Draft> ds = orders();
        ds.get(0).selected = false;
        Fake t = new Fake();
        Collections.addAll(t.answers, UPLOAD, success(2));
        LedgerClient.Batch batch = new LedgerClient.Batch(IMAGE);
        new LedgerClient(t).save(config(), batch, ds);
        assertEquals(2, t.paths.size());
        assertFalse(new String(t.bodies.get(1), StandardCharsets.UTF_8).contains(ds.get(0).shop));
        assertEquals(GRID + "&record=recTest2", batch.url(config()));
        Fake again = new Fake();
        Collections.addAll(again.answers, UPLOAD, success(1), success(2));
        new LedgerClient(again)
                .save(config(), new LedgerClient.Batch(IMAGE), Arrays.asList(ds.get(1), ds.get(1)));
        assertEquals(uuid(t.paths.get(1)), uuid(again.paths.get(2)));
        assertNotEquals(uuid(again.paths.get(1)), uuid(again.paths.get(2)));
    }

    @Test
    public void invalidOrEmptyBatchDoesNotUpload() {
        Fake t = new Fake();
        LedgerClient c = new LedgerClient(t);
        List<RuleEngine.Draft> ds = orders();
        for (String bad : Arrays.asList("", "-1", "1E3", "1.234", "999999999", "NaN")) {
            ds.get(1).amount = bad;
            assertThrows(
                    LedgerClient.Failure.class,
                    () -> c.save(config(), new LedgerClient.Batch(IMAGE), ds));
        }
        ds.forEach(x -> x.selected = false);
        assertThrows(
                LedgerClient.Failure.class,
                () -> c.save(config(), new LedgerClient.Batch(IMAGE), ds));
        assertEquals(0, t.paths.size());
    }

    @Test
    public void failuresDoNotLeakKeyOrClaimSuccess() {
        for (String error :
                Arrays.asList(
                        "timeout",
                        "not-json",
                        "{\"code\":0,\"data\":{}}",
                        "{\"data\":{\"file_token\":\"xyz\"}}",
                        "{\"code\":403,\"msg\":\"" + CODE + "\"}")) {
            Fake t = new Fake();
            t.answers.add(error);
            LedgerClient.Batch b = new LedgerClient.Batch(IMAGE);
            LedgerClient.Failure ex =
                    assertThrows(
                            LedgerClient.Failure.class,
                            () -> new LedgerClient(t).save(config(), b, orders()));
            assertFalse(ex.toString().contains(CODE));
            assertTrue(b.saved.isEmpty());
            assertEquals(1, t.paths.size());
        }
    }

    @Test
    public void uncertainRowDoesNotReplayEarlierSuccessOrMixDestinations() throws Exception {
        Fake t = new Fake();
        Collections.addAll(t.answers, UPLOAD, success(1), "timeout", success(2));
        LedgerClient c = new LedgerClient(t);
        LedgerClient.Batch b = new LedgerClient.Batch(IMAGE);
        List<RuleEngine.Draft> ds = orders();
        LedgerClient.Failure f =
                assertThrows(LedgerClient.Failure.class, () -> c.save(config(), b, ds));
        assertTrue(f.uncertain);
        assertFalse(f.toString().contains(CODE));
        assertEquals(Collections.singletonMap(0, "recTest1"), b.saved);
        assertThrows(
                LedgerClient.Failure.class,
                () ->
                        c.save(
                                LedgerConfig.from(
                                        CODE, "", GRID.replace("tblExample", "tblAnother")),
                                b,
                                ds));
        c.save(config(), b, ds);
        assertEquals(4, t.paths.size());
        assertEquals(2, b.saved.size());
        assertEquals(t.paths.get(2), t.paths.get(3));
    }

    @Test
    public void invalidReceiptMustNotMarkRowsComplete() {
        for (String reply :
                Arrays.asList(
                        "{}",
                        success(7).replace("recTest7", "recTest&key=foo"),
                        "{\"code\":0}",
                        "{\"code\":1234,\"msg\":\"" + CODE + "\"}")) {
            Fake t = new Fake();
            Collections.addAll(t.answers, UPLOAD, reply);
            LedgerClient.Batch b = new LedgerClient.Batch(IMAGE);
            LedgerClient.Failure f =
                    assertThrows(
                            LedgerClient.Failure.class,
                            () -> new LedgerClient(t).save(config(), b, orders()));
            assertFalse(f.toString().contains(CODE));
            assertTrue(b.saved.isEmpty());
            assertEquals(2, t.paths.size());
        }
    }

    @Test
    public void rejectedRowsAndUnconfirmedRowsNameOriginalIndex() {
        for (int status : new int[] {400, 401, 403, 404, 413, 429, 408, 502}) {
            Fake t = new Fake();
            Collections.addAll(t.answers, UPLOAD, success(1), "HTTP " + status);
            LedgerClient.Batch b = new LedgerClient.Batch(IMAGE);
            LedgerClient.Failure fault =
                    assertThrows(
                            LedgerClient.Failure.class,
                            () -> new LedgerClient(t).save(config(), b, orders()));
            assertEquals("HTTP " + status, status == 408 || status >= 500, fault.uncertain);
            assertTrue(fault.getMessage(), fault.getMessage().contains("第 2 笔"));
            assertEquals(Collections.singletonMap(0, "recTest1"), b.saved);
            assertFalse(fault.getMessage().contains(CODE));
        }
    }

    @Test
    public void invalidTableIsNotReportedAsConnectionProblem() {
        Fake t = new Fake();
        t.answers.add("HTTP 404");
        LedgerClient.Failure f =
                assertThrows(LedgerClient.Failure.class, () -> new LedgerClient(t).check(config()));
        assertTrue(f.getMessage().contains("流水表"));
        assertFalse(f.uncertain);
    }

    @Test
    public void errorBodyHasALimitAndOnlyNumericCodesCanEscape() {
        String raw = "{\"code\":1254001,\"msg\":\"" + CODE + "\"}";
        HttpsTransport.HttpError err =
                HttpsTransport.HttpError.read(
                        400,
                        new java.io.ByteArrayInputStream(raw.getBytes(StandardCharsets.UTF_8)));
        assertEquals("1254001", err.numericCode);
        assertFalse(err.toString().contains(CODE));
        for (String text :
                new String[] {raw + " ".repeat(8500), "{\"code\":\"" + CODE + "\"}", "not json"}) {
            HttpsTransport.HttpError other =
                    HttpsTransport.HttpError.read(
                            400,
                            new java.io.ByteArrayInputStream(
                                    text.getBytes(StandardCharsets.UTF_8)));
            assertEquals("", other.numericCode);
            assertEquals(400, other.status);
        }
    }
}
