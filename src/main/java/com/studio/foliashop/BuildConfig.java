package com.studio.foliashop;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Build edition: "pro" or "lite", read from /edition.txt inside the jar. */
public final class BuildConfig {
    private BuildConfig() {}

    public static String edition() {
        try (InputStream in = BuildConfig.class.getResourceAsStream("/edition.txt")) {
            if (in == null) return "pro";
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim().toLowerCase(java.util.Locale.ROOT);
            return text.startsWith("lite") ? "lite" : "pro";
        } catch (Exception e) {
            return "pro";
        }
    }

    public static boolean isLite() { return "lite".equals(edition()); }

    /** Lite edition caps: max shops, dynamic pricing off, importer disabled. */
    public static final int LITE_MAX_SHOPS = 2;
}
