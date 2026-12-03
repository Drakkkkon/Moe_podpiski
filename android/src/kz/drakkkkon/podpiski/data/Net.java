package kz.drakkkkon.podpiski.data;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Простые сетевые запросы (вызывать только из фонового потока). */
public final class Net {
    private Net() {}

    public static final class Reply {
        public int code;
        public byte[] body = new byte[0];
        public String etag;
        public String text() { return new String(body, StandardCharsets.UTF_8); }
    }

    public interface Transport {
        Reply send(String method, String url, Map<String, String> headers, byte[] body, int maxBytes) throws IOException;
    }

    /** в тестах подменяется, чтобы не ходить в сеть */
    public static volatile Transport transport = Net::real;

    public static Reply send(String method, String url, Map<String, String> headers, String body) throws IOException {
        return transport.send(method, url, headers, body == null ? null : body.getBytes(StandardCharsets.UTF_8), 4 * 1024 * 1024);
    }

    public static Reply get(String url) throws IOException { return send("GET", url, null, null); }

    private static Reply real(String method, String url, Map<String, String> headers, byte[] body, int maxBytes) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setRequestMethod(method);
            if (headers != null) for (Map.Entry<String, String> h : headers.entrySet()) c.setRequestProperty(h.getKey(), h.getValue());
            if (body != null) {
                c.setDoOutput(true);
                try (OutputStream o = c.getOutputStream()) { o.write(body); }
            }
            Reply r = new Reply();
            r.code = c.getResponseCode();
            r.etag = c.getHeaderField("ETag");
            try (InputStream in = r.code < 400 ? c.getInputStream() : c.getErrorStream()) {
                if (in != null) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[16384];
                    for (int n; (n = in.read(buf)) > 0; ) {
                        out.write(buf, 0, n);
                        if (out.size() > maxBytes) throw new IOException("слишком большой ответ");
                    }
                    r.body = out.toByteArray();
                }
            }
            return r;
        } finally {
            c.disconnect();
        }
    }
}
