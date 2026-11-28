package com.sojib.lockdot;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Maps chipset codes that Android reports (for example SM8550, MT6983, s5e9925)
 * to their public marketing names. Only well-known, unambiguous mappings are listed.
 * If a code is not in the table, lookup() returns null and the app shows the raw code.
 * Nothing is guessed from the phone model.
 */
public final class SocNames {
    private static final Map<String, String> MAP = new HashMap<>();

    static {
        // Qualcomm Snapdragon
        q("SM8750", "Snapdragon 8 Elite");
        q("SM8650", "Snapdragon 8 Gen 3");
        q("SM8550", "Snapdragon 8 Gen 2");
        q("SM8475", "Snapdragon 8+ Gen 1");
        q("SM8450", "Snapdragon 8 Gen 1");
        q("SM8350", "Snapdragon 888 / 888+");
        q("SM8250", "Snapdragon 865 / 865+ / 870");
        q("SM8150", "Snapdragon 855 / 855+");
        q("SDM845", "Snapdragon 845");
        q("MSM8998", "Snapdragon 835");
        q("MSM8996", "Snapdragon 820 / 821");
        q("SM7675", "Snapdragon 7+ Gen 3");
        q("SM7550", "Snapdragon 7 Gen 3");
        q("SM7475", "Snapdragon 7+ Gen 2");
        q("SM7450", "Snapdragon 7 Gen 1");
        q("SM7435", "Snapdragon 7s Gen 2");
        q("SM7350", "Snapdragon 780G");
        q("SM7325", "Snapdragon 778G / 778G+");
        q("SM7250", "Snapdragon 765 / 765G / 768G");
        q("SM7150", "Snapdragon 730 / 730G");
        q("SM7125", "Snapdragon 720G");
        q("SDM710", "Snapdragon 710");
        q("SM6450", "Snapdragon 6 Gen 1");
        q("SM6375", "Snapdragon 695");
        q("SM6350", "Snapdragon 690");
        q("SM6225", "Snapdragon 680");
        q("SM6150", "Snapdragon 675");
        q("SM6125", "Snapdragon 665");
        q("SM6115", "Snapdragon 662");
        q("SDM670", "Snapdragon 670");
        q("SDM660", "Snapdragon 660");
        q("SDM636", "Snapdragon 636");
        q("SM4250", "Snapdragon 460");
        q("SDM450", "Snapdragon 450");

        // MediaTek Dimensity / Helio
        q("MT6991", "Dimensity 9400");
        q("MT6989", "Dimensity 9300");
        q("MT6985", "Dimensity 9200");
        q("MT6983", "Dimensity 9000");
        q("MT6897", "Dimensity 8300");
        q("MT6896", "Dimensity 8200");
        q("MT6895", "Dimensity 8100");
        q("MT6893", "Dimensity 1200");
        q("MT6891", "Dimensity 1100");
        q("MT6889", "Dimensity 1000+");
        q("MT6885", "Dimensity 1000L");
        q("MT6877", "Dimensity 900 series");
        q("MT6875", "Dimensity 820");
        q("MT6873", "Dimensity 800");
        q("MT6853", "Dimensity 720");
        q("MT6833", "Dimensity 700");
        q("MT6789", "Helio G99");
        q("MT6781", "Helio G96");
        q("MT6785", "Helio G90 series");
        q("MT6769", "Helio G80 / G85 series");
        q("MT6765", "Helio P35 / G35");
        q("MT6762", "Helio P22 / G25");

        // Samsung Exynos
        q("S5E9945", "Exynos 2400");
        q("S5E9925", "Exynos 2200");
        q("S5E9840", "Exynos 2100");
        q("S5E9830", "Exynos 990");
        q("S5E8835", "Exynos 1380");
        q("S5E8825", "Exynos 1280");
        q("EXYNOS9820", "Exynos 9820");
        q("EXYNOS9810", "Exynos 9810");

        // Google Tensor
        q("GS101", "Google Tensor");
        q("GS201", "Google Tensor G2");
    }

    private SocNames() { }

    private static void q(String code, String name) { MAP.put(code, name); }

    /** Returns the marketing name for a chipset code, or null if it is not in the table. */
    public static String lookup(String text) {
        if (text == null) return null;
        String upper = text.trim().toUpperCase(Locale.US);
        if (upper.isEmpty()) return null;
        String direct = MAP.get(upper);
        if (direct != null) return direct;
        for (String token : upper.split("[^A-Z0-9]+")) {
            if (token.isEmpty()) continue;
            String name = MAP.get(token);
            if (name != null) return name;
        }
        // Handles forms like "SM8250-AC": the base code before the dash.
        int dash = upper.indexOf('-');
        if (dash > 0) {
            String name = MAP.get(upper.substring(0, dash));
            if (name != null) return name;
        }
        return null;
    }

    /**
     * Narrows a generic range name using the real maximum CPU frequency (kHz) read from this phone.
     * If the frequency is unknown, the generic range name is returned unchanged.
     */
    public static String refine(String marketing, long maxKhz) {
        if (marketing == null || maxKhz <= 0) return marketing;
        if (marketing.equals("Snapdragon 865 / 865+ / 870")) {
            if (maxKhz >= 3150000L) return "Snapdragon 870";
            if (maxKhz >= 3000000L) return "Snapdragon 865+";
            if (maxKhz >= 2700000L) return "Snapdragon 865";
        } else if (marketing.equals("Snapdragon 888 / 888+")) {
            if (maxKhz >= 2950000L) return "Snapdragon 888+";
            if (maxKhz >= 2700000L) return "Snapdragon 888";
        } else if (marketing.equals("Snapdragon 855 / 855+")) {
            if (maxKhz >= 2900000L) return "Snapdragon 855+";
            if (maxKhz >= 2700000L) return "Snapdragon 855";
        }
        return marketing;
    }
}
