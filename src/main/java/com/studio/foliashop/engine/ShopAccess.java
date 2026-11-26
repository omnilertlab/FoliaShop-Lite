package com.studio.foliashop.engine;

import java.util.Set;

/**
 * Permission boundaries, expressed as pure functions over a set of permission
 * strings so they are unit-testable without a Player object.
 */
public final class ShopAccess {
    private ShopAccess() {}

    public static boolean canUseShop(Set<String> permissions, Shop shop) {
        if (permissions.contains("foliashop.admin")) return true;
        if (!permissions.contains("foliashop.use")) return false;
        if (shop.permission() != null && !permissions.contains(shop.permission())) return false;
        return true;
    }

    public static boolean canBuyItem(Set<String> permissions, ShopItem item) {
        if (permissions.contains("foliashop.admin")) return true;
        if (item.permission() != null && !permissions.contains(item.permission())) return false;
        return true;
    }

    /** Quantity bounds for a single click action. Shift-click caps at a full stack. */
    public static int clampQuantity(int requested) {
        if (requested < 1) return 1;
        if (requested > 64) return 64;
        return requested;
    }
}
