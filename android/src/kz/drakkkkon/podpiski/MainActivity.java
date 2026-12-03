package kz.drakkkkon.podpiski;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.regex.Pattern;

/**
 * Приложение лежит внутри и работает без интернета (интернет нужен только для входа в аккаунт).
 * SMS и уведомления читаются на телефоне и никуда не отправляются.
 */
public class MainActivity extends Activity {
    /** адрес сайта: запросы к нему отдаются из встроенных файлов, поэтому данные общие с сайтом */
    private static final String ORIGIN = "@SITE_URL@";
    private static final int REQ_SMS = 11;
    private static final Pattern MONEY = NotifService.MONEY;

    private WebView web;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("podpiski", MODE_PRIVATE);
        web = new WebView(this);
        web.setBackgroundColor(0xff0e1014);
        FrameLayout root = new FrameLayout(this);
        root.addView(web);
        root.setOnApplyWindowInsetsListener((View v, WindowInsets in) -> {
            v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(),
                    in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
            return in.consumeSystemWindowInsets();
        });
        setContentView(root);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setTextZoom(100);
        web.setWebChromeClient(new WebChromeClient());
        web.addJavascriptInterface(new Bridge(), "SubsApp");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                String url = req.getUrl().toString();
                return url.startsWith(ORIGIN) ? local(url.substring(ORIGIN.length())) : null;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                if (req.getUrl().toString().startsWith(ORIGIN)) return false;
                browse(req.getUrl().toString());
                return true;
            }
        });
        web.loadUrl(ORIGIN + "index.html");
    }

    private static boolean safe(String path) {
        return path.matches("[A-Za-z0-9_./-]+") && !path.contains("..") && !path.startsWith("/");
    }

    private WebResourceResponse local(String rest) {
        String path = rest.split("[?#]", 2)[0];
        if (path.isEmpty()) path = "index.html";
        try {
            if (!safe(path)) throw new IOException("path");
            String ext = path.substring(path.lastIndexOf('.') + 1);
            String mime = ext.equals("html") ? "text/html" : ext.equals("js") ? "application/javascript" : ext.equals("css") ? "text/css"
                    : ext.equals("png") ? "image/png" : "application/octet-stream";
            return new WebResourceResponse(mime, "UTF-8", getAssets().open(path));
        } catch (IOException e) {
            return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, new ByteArrayInputStream(new byte[0]));
        }
    }

    private void browse(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception ignored) {
        }
    }

    private void tell(String type, String payload) {
        String js = "window.Subs && Subs.onNative(" + JSONObject.quote(type) + "," + JSONObject.quote(payload) + ")";
        runOnUiThread(() -> { if (web != null) web.evaluateJavascript(js, null); });
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (code == REQ_SMS) tell("sms-perm", res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED ? "granted" : "denied");
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.Subs ? Subs.back() : false", value -> {
            if (!"true".equals(value)) finish();
        });
    }

    private class Bridge {
        @JavascriptInterface
        public boolean hasSms() {
            return checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED;
        }

        @JavascriptInterface
        public void requestSms() {
            runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.READ_SMS}, REQ_SMS));
        }

        /** входящие SMS за последние days дней, только те, где есть сумма денег */
        @JavascriptInterface
        public String readSms(int days) {
            JSONArray out = new JSONArray();
            if (!hasSms()) return out.toString();
            long since = System.currentTimeMillis() - Math.min(Math.max(days, 1), 800) * 86400000L;
            try (Cursor c = getContentResolver().query(Uri.parse("content://sms/inbox"), new String[]{"body", "date"},
                    "date>?", new String[]{String.valueOf(since)}, "date DESC")) {
                if (c == null) return out.toString();
                while (c.moveToNext() && out.length() < 4000) {
                    String body = c.getString(0);
                    if (body == null || body.length() > 600 || !MONEY.matcher(body).find()) continue;
                    out.put(new JSONObject().put("t", body).put("d", c.getLong(1)));
                }
            } catch (Exception ignored) {
            }
            return out.toString();
        }

        @JavascriptInterface
        public boolean hasNotifAccess() {
            String s = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
            return s != null && s.contains(getPackageName());
        }

        @JavascriptInterface
        public void openNotifSettings() {
            runOnUiThread(() -> {
                try {
                    startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                } catch (Exception ignored) {
                }
            });
        }

        @JavascriptInterface
        public String readNotifs() {
            synchronized (NotifService.class) {
                return prefs.getString("notifs", "[]");
            }
        }
    }

    @Override
    protected void onPause() {
        web.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
    }
}
