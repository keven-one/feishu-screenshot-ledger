package io.github.kevenone.feishuledger;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import javax.net.ssl.HttpsURLConnection;

/** A fixed API origin, no redirects. Never log response bodies, bearer credentials or URLs. */
final class HttpsTransport implements LedgerClient.Transport {
    private static final String API = "https://base-api.feishu.cn/open-apis";
    private static final int LIMIT = 1024 * 1024;

    @Override
    public byte[] send(String method, String path, String type, byte[] body, String key)
            throws IOException {
        if (!path.startsWith("/bitable/v1/apps/") && !path.equals("/drive/v1/medias/upload_all"))
            throw new IOException();
        HttpsURLConnection c = (HttpsURLConnection) new URL(API + path).openConnection();
        try {
            c.setUseCaches(false);
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(12000);
            c.setReadTimeout(30000);
            c.setRequestMethod(method);
            c.setRequestProperty("Authorization", "Bearer " + key);
            c.setRequestProperty("Accept", "application/json");
            if (body != null) {
                c.setDoOutput(true);
                c.setFixedLengthStreamingMode(body.length);
                c.setRequestProperty("Content-Type", type);
                try (OutputStream stream = c.getOutputStream()) {
                    stream.write(body);
                }
            }
            int status = c.getResponseCode();
            if (status < 200 || status >= 300) {
                if (status >= 400 && status < 500) throw HttpError.read(status, c.getErrorStream());
                throw new HttpError(status);
            }
            try (InputStream stream = c.getInputStream();
                    ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = stream.read(buf)) != -1) {
                    if (out.size() + n > LIMIT) throw new IOException();
                    out.write(buf, 0, n);
                }
                return out.toByteArray();
            }
        } finally {
            c.disconnect();
        }
    }

    static final class HttpError extends IOException {
        final int status;
        final String numericCode;

        HttpError(int status) {
            this(status, "");
        }

        private HttpError(int status, String numericCode) {
            this.status = status;
            this.numericCode = numericCode;
        }

        // Whitelist a numeric error code. Provider messages can include private field values.
        static HttpError read(int status, InputStream body) {
            if (body == null) return new HttpError(status);
            try (InputStream in = body) {
                byte[] data = new byte[8193];
                int offset = 0;
                while (offset < data.length) {
                    int n = in.read(data, offset, data.length - offset);
                    if (n < 0) break;
                    if (n == 0) return new HttpError(status);
                    offset += n;
                }
                if (offset < data.length) {
                    Object code =
                            new JSONObject(new String(data, 0, offset, StandardCharsets.UTF_8))
                                    .opt("code");
                    if (code instanceof Number && code.toString().matches("-?[1-9][0-9]{0,9}"))
                        return new HttpError(status, code.toString());
                }
            } catch (IOException | JSONException | RuntimeException ignored) {
                // A malformed error description must not mask the HTTP response.
            }
            return new HttpError(status);
        }
    }
}
