package io.github.kevenone.feishuledger;

import java.io.*;
import java.net.URL;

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
            if (status < 200 || status >= 300) throw new HttpError(status);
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

        HttpError(int status) {
            this.status = status;
        }
    }
}
