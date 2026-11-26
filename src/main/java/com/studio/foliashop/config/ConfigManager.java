package com.studio.foliashop.config;

import com.studio.foliashop.engine.Shop;
import com.studio.foliashop.engine.ShopItem;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Loads config.yml, shops.yml and messages.yml. Corrupt or missing files fall
 * back to safe built-in defaults and log a warning instead of crashing the
 * plugin — a broken YAML must never take a shop offline.
 */
public final class ConfigManager {
    private final File dataFolder;
    private final Logger logger;

    private boolean dynamicPricing = true;
    private double maxSwing = 0.25;
    private boolean metricsEnabled = false;
    private int metricsPluginId = 0;
    private final Map<String, Shop> shops = new LinkedHashMap<>();
    private final Map<String, String> messages = new LinkedHashMap<>();

    public ConfigManager(File dataFolder, Logger logger) {
        this.dataFolder = dataFolder;
        this.logger = logger;
        loadMessagesDefaults();
    }

    public void loadAll() {
        loadConfig();
        loadShops();
        loadMessages();
    }

    // ---------------------------------------------------------------- config.yml
    private void loadConfig() {
        File file = new File(dataFolder, "config.yml");
        YamlConfiguration yaml = loadLenient(file);
        if (yaml == null) {
            logger.warning("[FoliaShop] config.yml missing/corrupt — using defaults.");
            return;
        }
        dynamicPricing = yaml.getBoolean("dynamic-pricing.enabled", true);
        maxSwing = yaml.getDouble("dynamic-pricing.max-swing", 0.25);
        metricsEnabled = yaml.getBoolean("metrics.enabled", false);
        metricsPluginId = yaml.getInt("metrics.bstats-plugin-id", 0);
    }

    // ---------------------------------------------------------------- shops.yml
    private void loadShops() {
        shops.clear();
        File file = new File(dataFolder, "shops.yml");
        YamlConfiguration yaml = loadLenient(file);
        if (yaml == null) {
            logger.warning("[FoliaShop] shops.yml missing/corrupt — loading example shop.");
            shops.put("blocks", defaultShop());
            return;
        }
        ConfigurationSection root = yaml.getConfigurationSection("shops");
        if (root == null) {
            logger.warning("[FoliaShop] shops.yml has no 'shops:' section — loading example shop.");
            shops.put("blocks", defaultShop());
            return;
        }
        for (String shopId : root.getKeys(false)) {
            ConfigurationSection shopSec = root.getConfigurationSection(shopId);
            if (shopSec == null) continue;
            String title = shopSec.getString("title", shopId);
            String permission = shopSec.getString("permission", null);
            List<ShopItem> items = new ArrayList<>();
            ConfigurationSection itemsSec = shopSec.getConfigurationSection("items");
            if (itemsSec != null) {
                for (String key : itemsSec.getKeys(false)) {
                    ConfigurationSection itemSec = itemsSec.getConfigurationSection(key);
                    if (itemSec == null) continue;
                    try {
                        String material = itemSec.getString("material", null);
                        if (material == null) continue;
                        int slot;
                        try {
                            slot = Integer.parseInt(key);
                        } catch (NumberFormatException e) {
                            slot = items.size();
                        }
                        items.add(new ShopItem(
                                material,
                                slot,
                                itemSec.getDouble("buy-price", 0),
                                itemSec.getDouble("sell-price", 0),
                                itemSec.getInt("max-stock", -1),
                                itemSec.getString("permission", null)));
                    } catch (IllegalArgumentException e) {
                        logger.warning("[FoliaShop] Skipping bad item '" + key + "' in shop '"
                                + shopId + "': " + e.getMessage());
                    }
                }
            }
            try {
                shops.put(shopId.toLowerCase(java.util.Locale.ROOT),
                        new Shop(shopId, title, permission, items));
            } catch (IllegalArgumentException e) {
                logger.warning("[FoliaShop] Skipping bad shop '" + shopId + "': " + e.getMessage());
            }
        }
        if (shops.isEmpty()) {
            logger.warning("[FoliaShop] No valid shops in shops.yml — loading example shop.");
            shops.put("blocks", defaultShop());
        }
    }

    public static Shop defaultShop() {
        List<ShopItem> items = new ArrayList<>();
        items.add(new ShopItem("STONE", 10, 2.0, 1.0, -1, null));
        items.add(new ShopItem("COBBLESTONE", 11, 2.0, 1.0, -1, null));
        items.add(new ShopItem("OAK_LOG", 12, 8.0, 4.0, 512, null));
        items.add(new ShopItem("IRON_INGOT", 13, 24.0, 12.0, 256, null));
        items.add(new ShopItem("DIAMOND", 14, 120.0, 60.0, 64, null));
        items.add(new ShopItem("BREAD", 15, 6.0, 3.0, -1, null));
        return new Shop("blocks", "Block Shop", null, items);
    }

    // ---------------------------------------------------------------- messages.yml
    private void loadMessagesDefaults() {
        messages.put("prefix", "<gold>[FoliaShop]</gold> ");
        messages.put("no-permission", "<red>You don't have permission to use this shop.</red>");
        messages.put("shop-not-found", "<red>Shop '<shop>' does not exist.</red>");
        messages.put("bought", "<green>Bought <white><qty>x <item></white> for <gold>$<total></gold>.</green>");
        messages.put("sold", "<green>Sold <white><qty>x <item></white> for <gold>$<total></gold>.</green>");
        messages.put("insufficient-funds", "<red>You need <gold>$<total></gold> but your balance is too low.</red>");
        messages.put("out-of-stock", "<red>This item is out of stock.</red>");
        messages.put("processing", "<yellow>Your last transaction is still processing — one moment.</yellow>");
        messages.put("refunded", "<yellow>Your inventory was full, so the purchase was refunded.</yellow>");
        messages.put("reloaded", "<green>FoliaShop config reloaded: <white><count> shops</white> loaded.</green>");
        messages.put("import-done", "<green>Imported <white><count> shops</white> from ShopGUI+ (<skipped> entries skipped — see console).</green>");
        messages.put("check-done", "<green>ShopGUI+ check: <white><count> shops, <items> items</white> would import cleanly (<skipped> entries would be skipped — see console).</green>");
        messages.put("import-failed", "<red>Import failed: <reason></red>");
        messages.put("lite-limit", "<red>FoliaShop Lite supports up to 2 shops. Upgrade to Pro for unlimited shops.</red>");
        messages.put("lite-import", "<red>The ShopGUI+ importer is a Pro feature.</red>");
        messages.put("balance", "<gray>Balance: <gold>$<balance></gold></gray>");
        messages.put("close", "<red>Close</red>");
    }

    private void loadMessages() {
        File file = new File(dataFolder, "messages.yml");
        YamlConfiguration yaml = loadLenient(file);
        if (yaml == null) return; // defaults already loaded
        for (String key : yaml.getKeys(false)) {
            String value = yaml.getString(key);
            if (value != null) messages.put(key, value);
        }
    }

    /** Loads a YAML file; returns null (with a warning) instead of throwing. */
    public static YamlConfiguration loadLenient(File file, Logger logger) {
        if (!file.exists()) return null;
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(file);
            return yaml;
        } catch (Exception e) {
            if (logger != null) {
                logger.warning("[FoliaShop] Could not parse " + file.getName() + ": " + e.getMessage());
            }
            return null;
        }
    }

    private YamlConfiguration loadLenient(File file) {
        return loadLenient(file, logger);
    }

    // ---------------------------------------------------------------- accessors
    public boolean dynamicPricing() { return dynamicPricing; }
    public double maxSwing() { return maxSwing; }
    public boolean metricsEnabled() { return metricsEnabled; }
    public int metricsPluginId() { return metricsPluginId; }
    public Map<String, Shop> shops() { return shops; }
    public Shop shop(String id) {
        return id == null ? null : shops.get(id.toLowerCase(java.util.Locale.ROOT));
    }

    public String message(String key) {
        return messages.getOrDefault(key, "<red>Missing message: " + key + "</red>");
    }

    public String message(String key, String... replacements) {
        String text = message(key);
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            text = text.replace(replacements[i], replacements[i + 1]);
        }
        return text;
    }
}
