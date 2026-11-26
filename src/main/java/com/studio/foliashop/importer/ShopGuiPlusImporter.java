package com.studio.foliashop.importer;

import com.studio.foliashop.engine.Shop;
import com.studio.foliashop.engine.ShopItem;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * 1-click ShopGUI+ config importer.
 *
 * <p>ShopGUI+ stores its data in two layouts, and both are supported:
 * <ul>
 *   <li><b>Folder layout</b> (standard): {@code plugins/ShopGUIPlus/config.yml} plus
 *       one file per shop in {@code plugins/ShopGUIPlus/shops/*.yml}, each file
 *       holding that shop's {@code items:} at its root.</li>
 *   <li><b>Single-file layout</b>: one {@code shops.yml} with a {@code shops:}
 *       root mapping shop ids to their items.</li>
 * </ul>
 * ShopGUI+ item entries look like:
 * <pre>
 * items:
 *   '1':
 *     type: item
 *     item: STONE
 *     buy-price: 5.0
 *     sell-price: 2.5
 * </pre>
 * Every entry we cannot map (unknown material, missing prices, non-item
 * types) is reported in {@link ImportReport#skipped} instead of silently
 * dropped, so the owner can fix the leftovers by hand.
 */
public final class ShopGuiPlusImporter {
    private ShopGuiPlusImporter() {}

    public static final class ImportReport {
        public final List<Shop> shops = new ArrayList<>();
        public final List<String> skipped = new ArrayList<>();

        public int totalItems() {
            int count = 0;
            for (Shop shop : shops) count += shop.items().size();
            return count;
        }
    }

    /** Imports from a ShopGUI+ plugin folder (config.yml + shops/*.yml). */
    public static ImportReport parseFolder(File folder) {
        ImportReport report = new ImportReport();
        if (folder == null || !folder.isDirectory()) {
            report.skipped.add("Not a ShopGUI+ folder: " + folder);
            return report;
        }
        File shopsDir = new File(folder, "shops");
        if (shopsDir.isDirectory()) {
            File[] files = shopsDir.listFiles((dir, name) -> name.toLowerCase(java.util.Locale.ROOT).endsWith(".yml"));
            if (files != null) {
                for (File file : files) {
                    String shopId = file.getName().substring(0, file.getName().length() - 4);
                    parseShopFile(file, shopId, report);
                }
            }
        }
        File singleFile = new File(folder, "shops.yml");
        if (singleFile.isFile()) {
            ImportReport single = parse(singleFile);
            report.shops.addAll(single.shops);
            report.skipped.addAll(single.skipped);
        }
        if (report.shops.isEmpty() && report.skipped.isEmpty()) {
            report.skipped.add("No shops found in " + folder + " (expected shops/*.yml or shops.yml).");
        }
        return report;
    }

    /** Imports from a single shops.yml file (multi-shop, {@code shops:} root). */
    public static ImportReport parse(File shopGuiPlusFile) {
        ImportReport report = new ImportReport();
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(shopGuiPlusFile);
        } catch (Exception e) {
            report.skipped.add("Could not parse file: " + e.getMessage());
            return report;
        }
        ConfigurationSection root = yaml.getConfigurationSection("shops");
        if (root == null) {
            report.skipped.add("No 'shops:' section found in ShopGUI+ config.");
            return report;
        }
        for (String shopId : root.getKeys(false)) {
            ConfigurationSection shopSec = root.getConfigurationSection(shopId);
            if (shopSec == null) {
                report.skipped.add("Shop '" + shopId + "': not a section, skipped.");
                continue;
            }
            parseShopSection(shopId, shopSec, report);
        }
        return report;
    }

    /** Parses one per-shop file (items at the root, optional name/title). */
    public static void parseShopFile(File file, String shopId, ImportReport report) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (Exception e) {
            report.skipped.add("Shop '" + shopId + "': could not parse " + file.getName() + ": " + e.getMessage());
            return;
        }
        parseShopSection(shopId, yaml, report);
    }

    private static void parseShopSection(String shopId, ConfigurationSection shopSec, ImportReport report) {
        String title = shopSec.getString("name", shopSec.getString("title", shopId));
        ConfigurationSection itemsSec = shopSec.getConfigurationSection("items");
        if (itemsSec == null) {
            report.skipped.add("Shop '" + shopId + "': no items, skipped.");
            return;
        }
        List<ShopItem> items = new ArrayList<>();
        for (String key : itemsSec.getKeys(false)) {
            ConfigurationSection itemSec = itemsSec.getConfigurationSection(key);
            if (itemSec == null) {
                report.skipped.add("Shop '" + shopId + "' slot " + key + ": not a section.");
                continue;
            }
            ShopItem item = parseItem(shopId, key, itemSec, items.size(), report);
            if (item != null) items.add(item);
        }
        if (items.isEmpty()) {
            report.skipped.add("Shop '" + shopId + "': no importable items.");
            return;
        }
        try {
            report.shops.add(new Shop(shopId, title, null, items));
        } catch (IllegalArgumentException e) {
            report.skipped.add("Shop '" + shopId + "': " + e.getMessage());
        }
    }

    private static ShopItem parseItem(String shopId, String key, ConfigurationSection itemSec,
                                      int fallbackSlot, ImportReport report) {
        String type = itemSec.getString("type", "item");
        if (!"item".equalsIgnoreCase(type)) {
            report.skipped.add("Shop '" + shopId + "' slot " + key
                    + ": type '" + type + "' is not a sellable item.");
            return null;
        }
        String material = itemSec.getString("item", null);
        if (material == null || material.isBlank()) {
            report.skipped.add("Shop '" + shopId + "' slot " + key + ": missing item material.");
            return null;
        }
        int slot;
        try {
            slot = Integer.parseInt(key);
        } catch (NumberFormatException e) {
            slot = fallbackSlot;
        }
        double buy = itemSec.getDouble("buy-price", -1);
        double sell = itemSec.getDouble("sell-price", -1);
        if (buy < 0 && sell < 0) {
            report.skipped.add("Shop '" + shopId + "' slot " + key
                    + ": no buy-price or sell-price set.");
            return null;
        }
        try {
            return new ShopItem(material, slot,
                    Math.max(0, buy), Math.max(0, sell), -1, null);
        } catch (IllegalArgumentException e) {
            report.skipped.add("Shop '" + shopId + "' slot " + key + ": " + e.getMessage());
            return null;
        }
    }
}
