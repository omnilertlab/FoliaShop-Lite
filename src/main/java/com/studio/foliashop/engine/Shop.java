package com.studio.foliashop.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A named shop: a title plus the items it sells. Pure data, no Bukkit dependency. */
public final class Shop {
    private final String id;
    private final String title;
    private final String permission; // nullable
    private final List<ShopItem> items;

    public Shop(String id, String title, String permission, List<ShopItem> items) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("shop id must not be blank");
        }
        this.id = id.toLowerCase(java.util.Locale.ROOT);
        this.title = (title == null || title.isBlank()) ? id : title;
        this.permission = (permission == null || permission.isBlank()) ? null : permission;
        this.items = Collections.unmodifiableList(new ArrayList<>(items));
    }

    public String id() { return id; }
    public String title() { return title; }
    public String permission() { return permission; }
    public List<ShopItem> items() { return items; }

    public ShopItem itemAtSlot(int slot) {
        for (ShopItem item : items) {
            if (item.slot() == slot) return item;
        }
        return null;
    }
}
