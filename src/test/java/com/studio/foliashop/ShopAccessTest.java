package com.studio.foliashop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.studio.foliashop.engine.Shop;
import com.studio.foliashop.engine.ShopAccess;
import com.studio.foliashop.engine.ShopItem;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ShopAccessTest {
    private static Shop shopWithPerm() {
        return new Shop("vip", "VIP Shop", "foliashop.shop.vip",
                List.of(new ShopItem("DIAMOND", 10, 100, 50, -1, "foliashop.item.diamond")));
    }

    @Test
    void adminBypassesEverything() {
        assertTrue(ShopAccess.canUseShop(Set.of("foliashop.admin"), shopWithPerm()));
        assertTrue(ShopAccess.canBuyItem(Set.of("foliashop.admin"),
                shopWithPerm().items().get(0)));
    }

    @Test
    void usePermissionRequired() {
        assertFalse(ShopAccess.canUseShop(Set.of(), shopWithPerm()));
        assertFalse(ShopAccess.canUseShop(Set.of("foliashop.use"), shopWithPerm()));
        assertTrue(ShopAccess.canUseShop(
                Set.of("foliashop.use", "foliashop.shop.vip"), shopWithPerm()));
    }

    @Test
    void itemPermissionEnforced() {
        ShopItem item = shopWithPerm().items().get(0);
        assertFalse(ShopAccess.canBuyItem(Set.of("foliashop.use"), item));
        assertTrue(ShopAccess.canBuyItem(Set.of("foliashop.use", "foliashop.item.diamond"), item));
    }

    @Test
    void quantityClampedToStack() {
        assertEquals(1, ShopAccess.clampQuantity(0));
        assertEquals(1, ShopAccess.clampQuantity(-5));
        assertEquals(64, ShopAccess.clampQuantity(65));
        assertEquals(64, ShopAccess.clampQuantity(1000));
        assertEquals(32, ShopAccess.clampQuantity(32));
    }
}
