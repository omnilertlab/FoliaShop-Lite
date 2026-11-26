package com.studio.foliashop.engine;

/**
 * Dynamic pricing: the unit price moves with scarcity.
 *
 * <p>multiplier = 1 + (scarcity - 0.5) * 2 * maxSwing, where
 * scarcity = 1 - stock/maxStock, clamped to [0, 1], and the multiplier is
 * clamped to [1 - maxSwing, 1 + maxSwing]. Full stock sells at a discount,
 * near-empty stock sells at a premium. Unlimited-stock items (maxStock &lt;= 0)
 * always price at base.
 *
 * <p>Pure static math — fully unit-tested, no Bukkit dependency.
 */
public final class DynamicPricing {
    private DynamicPricing() {}

    public static double multiplier(int stock, int maxStock, double maxSwing) {
        if (maxStock <= 0 || stock < 0) return 1.0;
        if (maxSwing < 0) maxSwing = 0;
        if (maxSwing > 0.9) maxSwing = 0.9;
        double scarcity = 1.0 - Math.min(1.0, (double) stock / (double) maxStock);
        double m = 1.0 + (scarcity - 0.5) * 2.0 * maxSwing;
        return Math.max(1.0 - maxSwing, Math.min(1.0 + maxSwing, m));
    }

    /** Unit buy price after dynamic pricing, rounded to 2 decimals. Never below 0.01. */
    public static double buyPrice(double base, int stock, int maxStock, double maxSwing) {
        double priced = base * multiplier(stock, maxStock, maxSwing);
        return Math.max(0.01, Math.round(priced * 100.0) / 100.0);
    }

    /** Unit sell price after dynamic pricing (sell moves the same way as buy). */
    public static double sellPrice(double base, int stock, int maxStock, double maxSwing) {
        return buyPrice(base, stock, maxStock, maxSwing);
    }
}
