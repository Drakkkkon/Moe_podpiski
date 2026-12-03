package kz.drakkkkon.podpiski;

import kz.drakkkkon.podpiski.core.Catalog;
import kz.drakkkkon.podpiski.data.Net;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Сеть для тестов: картинки из папки ICONS, Firebase в памяти. Настоящих запросов нет. */
final class Fake implements Net.Transport {
    final List<String> log = new ArrayList<>();
    String cloud;                 // содержимое users/<uid>/apps/podpiski
    int version = 1, conflicts;   // сколько раз ответить «кто-то записал раньше»
    boolean offline, expired;
    Catalog catalog;

    static Net.Reply reply(int code, String body) {
        Net.Reply r = new Net.Reply();
        r.code = code;
        r.body = body.getBytes(StandardCharsets.UTF_8);
        return r;
    }

    @Override
    public synchronized Net.Reply send(String method, String url, Map<String, String> headers, byte[] body, int max) throws IOException {
        log.add(method + " " + url);
        if (offline) throw new java.net.UnknownHostException("offline");
        try {
            if (url.contains("accounts:signInWithPassword") || url.contains("accounts:signUp")) {
                JSONObject q = new JSONObject(new String(body, StandardCharsets.UTF_8));
                if (!q.getString("password").equals("secret1")) return reply(400, "{\"error\":{\"message\":\"INVALID_LOGIN_CREDENTIALS\"}}");
                return reply(200, "{\"idToken\":\"id\",\"refreshToken\":\"rt\",\"localId\":\"u1\",\"expiresIn\":\"3600\",\"email\":\"" + q.getString("email") + "\"}");
            }
            if (url.contains("accounts:sendOobCode")) return reply(200, "{}");
            if (url.contains("securetoken")) return expired ? reply(400, "{\"error\":{\"message\":\"TOKEN_EXPIRED\"}}") : reply(200, "{\"id_token\":\"id\",\"expires_in\":\"3600\"}");
            if (url.contains("firebaseio.com/users/u1/apps/podpiski.json")) {
                if (method.equals("GET")) {
                    Net.Reply r = reply(200, cloud == null ? "null" : new JSONObject().put("json", cloud).put("v", 1).toString());
                    r.etag = "v" + version;
                    return r;
                }
                if (conflicts > 0) {
                    conflicts--;
                    version++;
                    return reply(412, "{}");
                }
                if (headers != null && headers.containsKey("if-match") && !headers.get("if-match").equals("v" + version)) return reply(412, "{}");
                cloud = new JSONObject(new String(body, StandardCharsets.UTF_8)).getString("json");
                version++;
                return reply(200, "{}");
            }
            if (url.startsWith("https://itunes.apple.com/search")) {
                StringBuilder b = new StringBuilder("{\"results\":[");
                String[] n = {"Spotify: Music and Podcasts", "Netflix", "Disney+"};
                int i = 0;
                for (Catalog.Service s : catalog.all()) {
                    if (s.icon.isEmpty() || i >= 3) continue;
                    b.append(i > 0 ? "," : "").append("{\"trackName\":\"").append(n[i]).append("\",\"artworkUrl512\":\"").append(s.icon).append("\"}");
                    i++;
                }
                return reply(200, b.append("]}").toString());
            }
            String dir = System.getProperty("icons", "");
            if (!dir.isEmpty() && catalog != null) for (Catalog.Service s : catalog.all()) {
                File f = new File(dir, s.id + ".img");
                if (!f.exists()) continue;
                if (url.equals(s.icon) || s.icon.isEmpty() && url.contains(URLEncoder.encode(s.domain, "UTF-8"))) {
                    Net.Reply r = reply(200, "");
                    r.body = Files.readAllBytes(f.toPath());
                    return r;
                }
            }
            return reply(404, "");
        } catch (org.json.JSONException e) {
            throw new IOException(e);
        }
    }
}
