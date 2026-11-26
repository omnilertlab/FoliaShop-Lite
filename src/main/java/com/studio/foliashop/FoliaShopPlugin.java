package com.studio.foliashop;

import com.studio.foliashop.config.ConfigManager;
import com.studio.foliashop.economy.VaultEconomyPort;
import com.studio.foliashop.gui.ShopGui;
import com.studio.foliashop.importer.ShopGuiPlusImporter;
import com.studio.foliashop.service.TransactionService;
import com.studio.foliashop.storage.SqliteTransactionStore;
import java.io.File;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.milkbowl.vault.economy.Economy;
import org.bstats.bukkit.Metrics;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServiceRegisterEvent;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * FoliaShop — Folia-native GUI shop, ShopGUI+ drop-in replacement.
 *
 * <p>Folia safety: ZERO legacy scheduler calls anywhere in the codebase.
 * Recurring work uses GlobalRegionScheduler; player callbacks use the
 * player's EntityScheduler; money/stock move on a single-threaded executor.
 * All database work is async with atomic SQLite transactions.
 */
public final class FoliaShopPlugin extends JavaPlugin {
    private final MiniMessage mini = MiniMessage.miniMessage();
    private ConfigManager config;
    private SqliteTransactionStore store;
    private TransactionService transactions;
    private ShopGui shopGui;
    private Economy economy;
    private boolean lite;

    @Override
    public void onEnable() {
        lite = BuildConfig.isLite();
        saveResource("config.yml", false);
        saveResource("shops.yml", false);
        saveResource("messages.yml", false);

        config = new ConfigManager(getDataFolder(), getLogger());
        config.loadAll();
        validateMaterials();
        enforceLiteLimits();

        // Commands work from the start, so /shopadmin check (the free
        // compatibility report) is available even while we wait for an
        // economy provider to register.
        getCommand("shop").setExecutor(this::onShopCommand);
        getCommand("shopadmin").setExecutor(this::onShopAdminCommand);

        tryHookEconomy();
    }

    /**
     * Economy hook-up. The economy plugin may enable AFTER FoliaShop (Bukkit
     * load order is not guaranteed), so a missing registration at onEnable
     * time is NOT a fatal error when Vault itself is present: we wait for
     * the Economy service to register and activate then. Only a completely
     * absent Vault bridge disables the plugin.
     */
    private void tryHookEconomy() {
        RegisteredServiceProvider<Economy> provider =
                getServer().getServicesManager().getRegistration(Economy.class);
        if (provider != null) {
            finishEnable(provider.getProvider());
            return;
        }
        boolean vaultPresent = getServer().getPluginManager().getPlugin("Vault") != null
                || getServer().getPluginManager().getPlugin("VaultUnlocked") != null;
        if (!vaultPresent) {
            getLogger().severe("[FoliaShop] No economy found — install Vault (classic) or "
                    + "VaultUnlocked (https://modrinth.com/plugin/vaultunlocked) plus an "
                    + "economy plugin, then restart. Either bridge works.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        getLogger().warning("[FoliaShop] Vault is installed but no economy provider has "
                + "registered yet — FoliaShop will activate automatically when one does.");
        getServer().getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void onServiceRegister(ServiceRegisterEvent event) {
                if (event.getProvider().getService() == Economy.class) {
                    finishEnable((Economy) event.getProvider().getProvider());
                }
            }
        }, this);
    }

    /** Completes enable once an Economy provider exists. Runs exactly once. */
    private synchronized void finishEnable(Economy economy) {
        if (transactions != null) return;
        this.economy = economy;

        try {
            store = new SqliteTransactionStore(getDataFolder(), getLogger());
        } catch (SQLException e) {
            getLogger().log(Level.SEVERE, "[FoliaShop] Could not open SQLite store — disabling.", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        transactions = new TransactionService(
                new VaultEconomyPort(economy), store,
                lite ? false : config.dynamicPricing(), config.maxSwing());
        shopGui = new ShopGui(this);
        getServer().getPluginManager().registerEvents(shopGui, this);

        // Folia-safe recurring work: prune transactions older than 90 days, hourly.
        getServer().getGlobalRegionScheduler().runAtFixedRate(this,
                task -> transactionsPrune(),
                20L * 60L * 60L, 20L * 60L * 60L);

        if (config.metricsEnabled() && config.metricsPluginId() > 0) {
            new Metrics(this, config.metricsPluginId());
            getLogger().info("[FoliaShop] bStats metrics enabled.");
        }
        getLogger().info("[FoliaShop] v" + getPluginMeta().getVersion()
                + " (" + (lite ? "Lite" : "Pro") + ") enabled — "
                + config.shops().size() + " shop(s) loaded. Folia-safe, Vault-ready.");
    }

    private void transactionsPrune() {
        // Runs on the global region thread; hand the DB work to the TX executor.
        getServer().getAsyncScheduler().runNow(this, task -> store.pruneOldTransactions(
                System.currentTimeMillis() - 90L * 24L * 60L * 60L * 1000L));
    }

    private void validateMaterials() {
        for (Map.Entry<String, com.studio.foliashop.engine.Shop> entry : config.shops().entrySet()) {
            for (com.studio.foliashop.engine.ShopItem item : entry.getValue().items()) {
                if (Material.matchMaterial(item.material()) == null) {
                    getLogger().warning("[FoliaShop] Shop '" + entry.getKey()
                            + "': unknown material '" + item.material() + "' — item will be hidden.");
                }
            }
        }
    }

    private void enforceLiteLimits() {
        if (!lite) return;
        if (config.shops().size() > BuildConfig.LITE_MAX_SHOPS) {
            getLogger().warning("[FoliaShop] Lite edition supports up to "
                    + BuildConfig.LITE_MAX_SHOPS + " shops — extra shops are disabled.");
            Set<String> keep = new HashSet<>();
            for (String id : config.shops().keySet()) {
                keep.add(id);
                if (keep.size() >= BuildConfig.LITE_MAX_SHOPS) break;
            }
            config.shops().keySet().retainAll(keep);
        }
    }

    @Override
    public void onDisable() {
        if (transactions != null) transactions.shutdown();
        if (store != null) store.close();
    }

    // ---------------------------------------------------------------- accessors
    public ConfigManager config() { return config; }
    public SqliteTransactionStore store() { return store; }
    public TransactionService transactions() { return transactions; }

    public double economyBalance(String playerName) {
        return economy == null ? 0 : economy.getBalance(playerName);
    }

    // ---------------------------------------------------------------- /shop
    private boolean onShopCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can open shops.");
            return true;
        }
        if (transactions == null) {
            send(player, "economy-not-ready");
            return true;
        }
        if (!player.hasPermission("foliashop.use")) {
            send(player, "no-permission");
            return true;
        }
        com.studio.foliashop.engine.Shop shop;
        if (args.length == 0) {
            if (config.shops().isEmpty()) {
                send(player, "shop-not-found", "<shop>", "-");
                return true;
            }
            shop = config.shops().values().iterator().next();
        } else {
            shop = config.shop(args[0]);
            if (shop == null) {
                send(player, "shop-not-found", "<shop>", args[0]);
                return true;
            }
        }
        Set<String> perms = new HashSet<>();
        if (player.hasPermission("foliashop.admin")) perms.add("foliashop.admin");
        perms.add("foliashop.use");
        if (shop.permission() != null) perms.add(shop.permission());
        if (!com.studio.foliashop.engine.ShopAccess.canUseShop(perms, shop)) {
            send(player, "no-permission");
            return true;
        }
        shopGui.open(player, shop);
        return true;
    }

    // ---------------------------------------------------------------- /shopadmin
    private boolean onShopAdminCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("foliashop.admin")) {
            sender.sendMessage(mini.deserialize(config.message("prefix") + config.message("no-permission")));
            return true;
        }
        if (args.length == 0 || "reload".equalsIgnoreCase(args[0])) {
            config.loadAll();
            validateMaterials();
            enforceLiteLimits();
            sender.sendMessage(mini.deserialize(config.message("prefix")
                    + config.message("reloaded", "<count>", String.valueOf(config.shops().size()))));
            return true;
        }
        if ("check".equalsIgnoreCase(args[0])) {
            // Compatibility checker — dry-run only, available in Lite too.
            String path = args.length > 1 ? args[1]
                    : new File(getDataFolder().getParentFile(), "ShopGUIPlus").getPath();
            File target = new File(path);
            ShopGuiPlusImporter.ImportReport report = target.isDirectory()
                    ? ShopGuiPlusImporter.parseFolder(target)
                    : ShopGuiPlusImporter.parse(target);
            for (String skipped : report.skipped) {
                getLogger().warning("[FoliaShop] Check skipped: " + skipped);
            }
            sender.sendMessage(mini.deserialize(config.message("prefix")
                    + config.message("check-done",
                            "<count>", String.valueOf(report.shops.size()),
                            "<items>", String.valueOf(report.totalItems()),
                            "<skipped>", String.valueOf(report.skipped.size()))));
            return true;
        }
        if ("import".equalsIgnoreCase(args[0])) {
            if (lite) {
                sender.sendMessage(mini.deserialize(config.message("prefix") + config.message("lite-import")));
                return true;
            }
            String path = args.length > 1 ? args[1]
                    : new File(getDataFolder().getParentFile(), "ShopGUIPlus").getPath();
            File target = new File(path);
            if (!target.exists()) {
                sender.sendMessage(mini.deserialize(config.message("prefix")
                        + config.message("import-failed", "<reason>", "not found: " + path)));
                return true;
            }
            ShopGuiPlusImporter.ImportReport report = target.isDirectory()
                    ? ShopGuiPlusImporter.parseFolder(target)
                    : ShopGuiPlusImporter.parse(target);
            int imported = 0;
            for (com.studio.foliashop.engine.Shop shop : report.shops) {
                config.shops().put(shop.id(), shop);
                imported++;
            }
            for (String skipped : report.skipped) {
                getLogger().warning("[FoliaShop] Import skipped: " + skipped);
            }
            if (imported > 0) writeShopsYml();
            sender.sendMessage(mini.deserialize(config.message("prefix")
                    + config.message("import-done",
                            "<count>", String.valueOf(imported),
                            "<skipped>", String.valueOf(report.skipped.size()))));
            return true;
        }
        sender.sendMessage("Usage: /shopadmin <reload|check [folder-or-file]|import [folder-or-file]>");
        return true;
    }

    private void writeShopsYml() {
        try {
            File file = new File(getDataFolder(), "shops.yml");
            StringBuilder out = new StringBuilder("# FoliaShop shops — written by the ShopGUI+ importer.\nshops:\n");
            for (com.studio.foliashop.engine.Shop shop : config.shops().values()) {
                out.append("  ").append(shop.id()).append(":\n");
                out.append("    title: '").append(shop.title().replace("'", "''")).append("'\n");
                out.append("    items:\n");
                for (com.studio.foliashop.engine.ShopItem item : shop.items()) {
                    out.append("      '").append(item.slot()).append("':\n");
                    out.append("        material: ").append(item.material()).append("\n");
                    out.append("        buy-price: ").append(item.buyPrice()).append("\n");
                    out.append("        sell-price: ").append(item.sellPrice()).append("\n");
                    out.append("        max-stock: ").append(item.maxStock()).append("\n");
                }
            }
            java.nio.file.Files.writeString(file.toPath(), out.toString());
        } catch (Exception e) {
            getLogger().warning("[FoliaShop] Could not write shops.yml after import: " + e.getMessage());
        }
    }

    private void send(Player player, String key, String... replacements) {
        player.sendMessage(mini.deserialize(
                config.message("prefix") + config.message(key, replacements)));
    }
}
