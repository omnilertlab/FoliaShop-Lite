package com.studio.foliashop.engine;

import java.util.Objects;

/**
 * One sellable entry inside a shop. Pure data — no Bukkit dependency, so the
 * pricing and transaction logic around it is unit-testable without a server.
 *
 * <p>stock: -1 means unlimited (no stock tracking). maxStock is the reference
 * level dynamic pricing measures scarcity against; when stock is -1, dynamic
 * pricing is a no-op for this item.
 */
public final class ShopItem {
    private final String material;
    private final int slot;
    private final double buyPrice;
    private final double sellPrice;
    private final int maxStock;
    private final String permission; // nullable: no extra permission required

    public ShopItem(String material, int slot, double buyPrice, double sellPrice,
                    int maxStock, String permission) {
        if (material == null || material.isBlank()) {
            throw new IllegalArgumentException("material must not be blank");
        }
        if (slot < 0 || slot > 53) {
            throw new IllegalArgumentException("slot must be 0-53, was " + slot);
        }
        if (buyPrice < 0 || sellPrice < 0) {
            throw new IllegalArgumentException("prices must not be negative");
        }
        if (maxStock < -1 || maxStock == 0) {
            throw new IllegalArgumentException("maxStock must be -1 (unlimited) or >= 1");
        }
        this.material = material.toUpperCase(java.util.Locale.ROOT);
        this.slot = slot;
        this.buyPrice = buyPrice;
        this.sellPrice = sellPrice;
        this.maxStock = maxStock;
        this.permission = (permission == null || permission.isBlank()) ? null : permission;
    }

    public String material() { return material; }
    public int slot() { return slot; }
    public double buyPrice() { return buyPrice; }
    public double sellPrice() { return sellPrice; }
    public int maxStock() { return maxStock; }
    public String permission() { return permission; }
    public boolean isStockTracked() { return maxStock > 0; }

    @Override public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ShopItem other)) return false;
        return slot == other.slot && material.equals(other.material);
    }

    @Override public int hashCode() { return Objects.hash(material, slot); }
}
