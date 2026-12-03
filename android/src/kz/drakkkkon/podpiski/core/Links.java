package kz.drakkkkon.podpiski.core;

import java.util.regex.Pattern;

public final class Links {
    private Links() {}

    private static final Pattern OK = Pattern.compile("^https?://[^\\s\"'<>]+\\.[^\\s\"'<>]+$", Pattern.CASE_INSENSITIVE);

    /** только http(s); «netflix.com/x» дополняется до https; всё остальное — пусто */
    public static String safe(String url) {
        String u = url == null ? "" : url.trim();
        if (u.isEmpty()) return "";
        if (!u.matches("(?i)^[a-z][a-z0-9+.-]*:.*")) u = "https://" + u;
        return OK.matcher(u).matches() ? u : "";
    }

    public static String host(String url) {
        return url.replaceFirst("(?i)^https?://(www\\.)?", "").split("[/?#]", 2)[0];
    }
}
