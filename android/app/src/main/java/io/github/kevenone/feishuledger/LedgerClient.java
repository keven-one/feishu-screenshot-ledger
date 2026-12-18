package io.github.kevenone.feishuledger;

import org.json.*;

import java.io.*;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** No background queue. Each call only processes the rows explicitly selected in this batch. */
final class LedgerClient {
    interface Transport {
        byte[] send(String method, String path, String type, byte[] body, String key)
                throws IOException;
    }

    static final class Failure extends Exception {
        final boolean uncertain;

        Failure(String message, boolean uncertain) {
            super(message);
            this.uncertain = uncertain;
        }
    }

    static final class Batch {
        final Map<Integer, String> saved = new LinkedHashMap<>();
        final byte[] jpeg;
        private String file, destination;
        int failedIndex = -1;
        boolean unconfirmed;

        Batch(byte[] jpeg) {
            this.jpeg = jpeg;
        }

        boolean canUse(LedgerConfig config) {
            return destination == null || destination.equals(config.tablePath());
        }

        String url(LedgerConfig config) {
            return config.view(saved.size() == 1 ? saved.values().iterator().next() : null);
        }
    }

    private final Transport transport;

    LedgerClient(Transport transport) {
        this.transport = transport;
    }

    private static byte[] utf(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    private static Failure reject(String hint) {
        return new Failure(hint, false);
    }

    private static Failure unconfirmed(boolean row) {
        return new Failure(
                row ? "未收到这一笔的完整回执，可能已经入账。请先查看飞书，再决定是否重试。" : "未能连接飞书或收到完整回复。请检查网络和账本设置。", row);
    }

    private JSONObject request(
            LedgerConfig config, String path, String type, byte[] body, boolean row)
            throws Failure {
        try {
            if (Thread.currentThread().isInterrupted()) throw reject("已停止后续写入。");
            byte[] data =
                    transport.send(body == null ? "GET" : "POST", path, type, body, config.token);
            JSONObject reply = new JSONObject(new String(data, StandardCharsets.UTF_8));
            Object code = reply.get("code");
            if (!(code instanceof Number) || !code.toString().matches("-?[0-9]{1,10}"))
                throw unconfirmed(row);
            if (!"0".equals(code.toString())) {
                throw reject("飞书返回错误 " + code + "。请核对本表授权码、成员权限、字段和可用行数。");
            }
            return reply.getJSONObject("data");
        } catch (HttpsTransport.HttpError e) {
            if (e.status < 400 || e.status >= 500 || e.status == 408) throw unconfirmed(row);
            String info =
                    "（HTTP "
                            + e.status
                            + (e.numericCode.isEmpty() ? "" : "，飞书错误码 " + e.numericCode)
                            + "）";
            if (e.status == 401 || e.status == 403) throw reject("授权码失效或无权限。请从当前账本重新获取授权码。" + info);
            if (e.status == 429) throw reject("飞书请求过于频繁。请稍后重试。" + info);
            if (e.status == 404) throw reject("找不到目标流水表或资源。请核对「收支明细」网址。" + info);
            if (e.status == 413) throw reject("截图太大，请分屏截图后重试。" + info);
            if (e.status == 409) throw reject("本次请求有冲突，请先查看飞书流水。" + info);
            throw reject("飞书未接受请求，请检查流水表网址、字段和权限。" + info);
        } catch (IOException | JSONException | RuntimeException e) {
            throw unconfirmed(row);
        }
    }

    void check(LedgerConfig config) throws Failure {
        JSONObject data =
                request(config, config.tablePath() + "/fields?page_size=100", null, null, false);
        try {
            JSONArray fields = data.getJSONArray("items");
            Map<String, Integer> types = new HashMap<>();
            for (int i = 0; i < fields.length(); i++) {
                JSONObject field = fields.getJSONObject(i);
                types.put(field.getString("field_name"), field.getInt("type"));
            }
            String[] names = {"商家", "金额", "分类", "收支", "成员", "付款截图"};
            int[] required = {1, 2, 3, 3, 1, 17};
            for (int i = 0; i < names.length; i++) {
                if (!Integer.valueOf(required[i]).equals(types.get(names[i])))
                    throw reject("缺少或不匹配的字段「" + names[i] + "」。请复制家庭流水的「收支明细」网址。");
            }
        } catch (JSONException e) {
            throw unconfirmed(false);
        }
    }

    private static void part(ByteArrayOutputStream out, String boundary, String key, String value)
            throws IOException {
        out.write(
                utf(
                        "--"
                                + boundary
                                + "\r\nContent-Disposition: form-data; name=\""
                                + key
                                + "\"\r\n\r\n"
                                + value
                                + "\r\n"));
    }

    private String upload(LedgerConfig config, byte[] jpeg) throws Failure {
        String boundary = "Bill" + UUID.randomUUID();
        try (ByteArrayOutputStream out = new ByteArrayOutputStream(jpeg.length + 900)) {
            part(out, boundary, "file_name", "receipt.jpg");
            part(out, boundary, "parent_type", "bitable_image");
            part(out, boundary, "parent_node", config.app);
            part(out, boundary, "size", Integer.toString(jpeg.length));
            out.write(
                    utf(
                            "--"
                                    + boundary
                                    + "\r\n"
                                    + "Content-Disposition: form-data; name=\"file\";"
                                    + " filename=\"receipt.jpg\"\r\n"
                                    + "Content-Type: image/jpeg\r\n\r\n"));
            out.write(jpeg);
            out.write(utf("\r\n--" + boundary + "--\r\n"));
            JSONObject data =
                    request(
                            config,
                            "/drive/v1/medias/upload_all",
                            "multipart/form-data; boundary=" + boundary,
                            out.toByteArray(),
                            false);
            Object id = data.opt("file_token");
            if (!(id instanceof String) || !((String) id).matches("[A-Za-z0-9_-]{5,256}"))
                throw reject("未收到飞书截图凭证。尚未写入流水。");
            return (String) id;
        } catch (IOException e) {
            throw reject("截图准备失败，请重新选图。");
        }
    }

    // Retry identity uses the original index, independent of checkbox order or a new attachment ID.
    private String requestId(Batch b, RuleEngine.Draft d, int index) throws Failure {
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            hash.update(b.jpeg);
            hash.update(
                    utf(
                            "\n"
                                    + b.destination
                                    + "\n"
                                    + index
                                    + "\n"
                                    + d.flow
                                    + "\n"
                                    + new BigDecimal(d.amount).setScale(2).toPlainString()
                                    + "\n"
                                    + d.shop));
            byte[] raw = hash.digest();
            raw[6] = (byte) ((raw[6] & 0x0f) | 0x40);
            raw[8] = (byte) ((raw[8] & 0x3f) | 0x80);
            ByteBuffer p = ByteBuffer.wrap(raw);
            return new UUID(p.getLong(), p.getLong()).toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw reject("无法生成本次请求编号。");
        }
    }

    private String post(LedgerConfig config, Batch b, RuleEngine.Draft draft, int index)
            throws Failure {
        byte[] body;
        try {
            JSONObject fields =
                    new JSONObject()
                            .put("商家", draft.shop)
                            .put("金额", new BigDecimal(draft.amount))
                            .put("分类", draft.category)
                            .put("收支", draft.flow)
                            .put("成员", config.member)
                            .put(
                                    "付款截图",
                                    new JSONArray()
                                            .put(new JSONObject().put("file_token", b.file)));
            body = utf(new JSONObject().put("fields", fields).toString());
        } catch (JSONException e) {
            throw reject("明细格式错误，请点开重新编辑。");
        }
        String path = config.tablePath() + "/records?client_token=" + requestId(b, draft, index);
        JSONObject data = request(config, path, "application/json; charset=utf-8", body, true);
        JSONObject record = data.optJSONObject("record");
        Object id = record == null ? null : record.opt("record_id");
        if (!(id instanceof String) || !((String) id).matches("rec[A-Za-z0-9_-]{1,80}"))
            throw unconfirmed(true);
        return (String) id;
    }

    static boolean valid(RuleEngine.Draft draft) {
        return draft.amount.matches("[0-9]{1,8}(?:\\.[0-9]{1,2})?")
                && !draft.shop.trim().isEmpty()
                && draft.shop.length() <= 120
                && !draft.category.isEmpty()
                && ("支出".equals(draft.flow) || "收入".equals(draft.flow));
    }

    void save(LedgerConfig config, Batch b, List<RuleEngine.Draft> rows) throws Failure {
        if (!b.canUse(config)) throw reject("此图已上传到另一张表，请退出本次核对，重新选择截图。");
        List<Integer> queue = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            if (!rows.get(i).selected || b.saved.containsKey(i)) continue;
            if (!valid(rows.get(i))) throw reject("请点开第 " + (i + 1) + " 笔补齐金额、商家和分类。");
            queue.add(i);
        }
        if (queue.isEmpty()) throw reject("请至少勾选一笔还未写入的明细。");
        if (b.jpeg == null || b.jpeg.length == 0 || b.jpeg.length > 20 * 1024 * 1024)
            throw reject("这张截图无法上传，请重新选择图片。");
        if (b.file == null) {
            b.file = upload(config, b.jpeg);
            b.destination = config.tablePath();
        }
        b.failedIndex = -1;
        for (int i : queue) {
            try {
                b.saved.put(i, post(config, b, rows.get(i), i));
            } catch (Failure e) {
                b.failedIndex = i;
                b.unconfirmed = e.uncertain;
                throw new Failure("第 " + (i + 1) + " 笔 · " + e.getMessage(), e.uncertain);
            }
        }
    }
}
