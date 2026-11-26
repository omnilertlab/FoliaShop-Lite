package com.studio.foliashop.gui;

import com.studio.foliashop.FoliaShopPlugin;
import com.studio.foliashop.config.ConfigManager;
import com.studio.foliashop.engine.DynamicPricing;
import com.studio.foliashop.engine.Shop;
import com.studio.foliashop.engine.ShopAccess;
import com.studio.foliashop.engine.ShopItem;
import com.studio.foliashop.service.TransactionResult;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * GUI shop. All inventory interaction happens on the calling (region) thread;
 * money and stock move on the TransactionService executor, and results come
 * back to the player's EntityScheduler before any item is given or taken.
 *
 * <p>Double-click guard: one in-flight transaction per player — extra clicks
 * while a transaction is processing are ignored with a message.
 */
public final class ShopGui implements Listener {
    private static final int GUI_SIZE = 54;
    private static final int BALANCE_SLOT = 49;
    private static final int CLOSE_SLOT = 53;

    private final FoliaShopPlugin plugin;
    private final MiniMessage mini = MiniMessage.miniMessage();
    /** UUIDs with a transaction currently in flight. */
    private final Set<UUID> processing = ConcurrentHashMap.newKeySet();

    public ShopGui(FoliaShopPlugin plugin) {
        this.plugin = plugin;
    }

    public static final class ShopHolder implements InventoryHolder {
        private final Shop shop;
        private Inventory inventory;

        ShopHolder(Shop shop) { this.shop = shop; }
        public Shop shop() { return shop; }
        void inventory(Inventory inventory) { this.inventory = inventory; }
        @Override public Inventory getInventory() { return inventory; }
    }

    public void open(Player player, Shop shop) {
        Component title = mini.deserialize(plugin.config().message("prefix") + shop.title());
        Inventory inventory = Bukkit.createInventory(new ShopHolder(shop), GUI_SIZE, title);
        ((ShopHolder) inventory.getHolder()).inventory(inventory);
        for (ShopItem item : shop.items()) {
            Material material = Material.matchMaterial(item.material());
            if (material == null) continue;
            inventory.setItem(item.slot(), displayItem(player, shop, item, material));
        }
        inventory.setItem(BALANCE_SLOT, balanceItem(player));
        inventory.setItem(CLOSE_SLOT, closeItem());
        player.openInventory(inventory);
    }

    private ItemStack displayItem(Player player, Shop shop, ShopItem item, Material material) {
        ItemStack stack = new ItemStack(material, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(mini.deserialize("<white>" + prettyName(material) + "</white>"));
            List<Component> lore = new ArrayList<>();
            int stock = item.isStockTracked()
                    ? plugin.store().getStock(shop.id(), item.material()) : -1;
            double buy = currentBuyPrice(shop, item, stock);
            double sell = currentSellPrice(shop, item, stock);
            lore.add(mini.deserialize("<gray>Buy: <gold>$" + format(buy) + "</gold></gray>"));
            lore.add(mini.deserialize("<gray>Sell: <gold>$" + format(sell) + "</gold></gray>"));
            if (item.isStockTracked()) {
                int shown = stock < 0 ? item.maxStock() : stock;
                lore.add(mini.deserialize("<gray>Stock: <white>" + shown + "/" + item.maxStock() + "</white></gray>"));
            }
            lore.add(mini.deserialize("<dark_gray>Left-click: buy 1 | Shift-left: buy 64</dark_gray>"));
            lore.add(mini.deserialize("<dark_gray>Right-click: sell 1 | Shift-right: sell 64</dark_gray>"));
            meta.lore(lore);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private double currentBuyPrice(Shop shop, ShopItem item, int stock) {
        if (!plugin.config().dynamicPricing() || !item.isStockTracked()) return item.buyPrice();
        return DynamicPricing.buyPrice(item.buyPrice(), Math.max(stock, 0), item.maxStock(),
                plugin.config().maxSwing());
    }

    private double currentSellPrice(Shop shop, ShopItem item, int stock) {
        if (!plugin.config().dynamicPricing() || !item.isStockTracked()) return item.sellPrice();
        return DynamicPricing.sellPrice(item.sellPrice(), Math.max(stock, 0), item.maxStock(),
                plugin.config().maxSwing());
    }

    private ItemStack balanceItem(Player player) {
        ItemStack stack = new ItemStack(Material.GOLD_INGOT, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            double balance = plugin.economyBalance(player.getName());
            meta.displayName(mini.deserialize(plugin.config().message("balance",
                    "<balance>", format(balance))));
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private ItemStack closeItem() {
        ItemStack stack = new ItemStack(Material.BARRIER, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(mini.deserialize(plugin.config().message("close")));
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private static String prettyName(Material material) {
        String name = material.name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        String[] words = name.split(" ");
        StringBuilder out = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) continue;
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1)).append(' ');
        }
        return out.toString().trim();
    }

    private static String format(double value) {
        return String.format(java.util.Locale.ROOT, "%.2f", value);
    }

    private void message(Player player, String key, String... replacements) {
        String prefix = plugin.config().message("prefix");
        player.sendMessage(mini.deserialize(prefix + plugin.config().message(key, replacements)));
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof ShopHolder holder)) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;
        event.setCancelled(true);
        if (event.getClickedInventory() == null
                || event.getClickedInventory() != event.getInventory()) return;
        int slot = event.getSlot();
        if (slot == CLOSE_SLOT) {
            player.closeInventory();
            return;
        }
        if (slot == BALANCE_SLOT) return;
        Shop shop = holder.shop();
        ShopItem item = shop.itemAtSlot(slot);
        if (item == null) return;
        if (!ShopAccess.canBuyItem(playerPermissions(player), item)) {
            message(player, "no-permission");
            return;
        }
        boolean shift = event.isShiftClick();
        int qty = shift ? 64 : 1;
        boolean sell = event.isRightClick();
        if (processing.contains(player.getUniqueId())) {
            message(player, "processing");
            return;
        }
        if (sell) {
            handleSell(player, shop, item, qty);
        } else {
            handleBuy(player, shop, item, qty);
        }
    }

    private void handleBuy(Player player, Shop shop, ShopItem item, int qty) {
        processing.add(player.getUniqueId());
        plugin.transactions().buy(player.getName(), shop.id(), item, qty)
                .thenAccept(result -> player.getScheduler().run(plugin, task -> {
                    processing.remove(player.getUniqueId());
                    if (!player.isOnline()) return;
                    switch (result.status()) {
                        case OK, IDEMPOTENT_REPLAY -> deliverBought(player, shop, item, result);
                        case INSUFFICIENT_FUNDS -> message(player, "insufficient-funds",
                                "<total>", format(result.total()));
                        case OUT_OF_STOCK -> message(player, "out-of-stock");
                        default -> message(player, "insufficient-funds",
                                "<total>", format(result.total()));
                    }
                }, null));
    }

    private void deliverBought(Player player, Shop shop, ShopItem item, TransactionResult result) {
        Material material = Material.matchMaterial(item.material());
        if (material == null) {
            refund(player, shop, item, result);
            return;
        }
        int remaining = result.quantity();
        while (remaining > 0) {
            int stackSize = Math.min(remaining, material.getMaxStackSize());
            Map<Integer, ItemStack> leftover = player.getInventory()
                    .addItem(new ItemStack(material, stackSize));
            int undelivered = leftover.values().stream().mapToInt(ItemStack::getAmount).sum();
            int delivered = stackSize - undelivered;
            remaining -= delivered;
            if (undelivered > 0) break; // inventory full
        }
        if (remaining > 0) {
            // Could not deliver everything: refund the undelivered part.
            int deliveredQty = result.quantity() - remaining;
            double refundTotal = Math.round(result.unitPrice() * remaining * 100.0) / 100.0;
            plugin.transactions().refund(result.txId(), player.getName(), shop.id(),
                    item, remaining, refundTotal);
            message(player, "refunded");
            if (deliveredQty > 0) {
                message(player, "bought", "<qty>", String.valueOf(deliveredQty),
                        "<item>", prettyName(material), "<total>",
                        format(Math.round(result.unitPrice() * deliveredQty * 100.0) / 100.0));
            }
        } else {
            message(player, "bought", "<qty>", String.valueOf(result.quantity()),
                    "<item>", prettyName(material), "<total>", format(result.total()));
        }
        // Refresh prices/stock in the open GUI.
        if (player.getOpenInventory().getTopInventory().getHolder() instanceof ShopHolder open
                && open.shop().id().equals(shop.id())) {
            open(player, shop);
        }
    }

    private void refund(Player player, Shop shop, ShopItem item, TransactionResult result) {
        plugin.transactions().refund(result.txId(), player.getName(), shop.id(),
                item, result.quantity(), result.total());
        message(player, "refunded");
    }

    private void handleSell(Player player, Shop shop, ShopItem item, int requestedQty) {
        Material material = Material.matchMaterial(item.material());
        if (material == null) return;
        int owned = countOwned(player, material);
        int qty = Math.min(requestedQty, owned);
        if (qty < 1) {
            message(player, "out-of-stock");
            return;
        }
        // Remove first (escrow): if the deposit then fails, items are returned.
        removeItems(player, material, qty);
        processing.add(player.getUniqueId());
        plugin.transactions().sell(player.getName(), shop.id(), item, qty)
                .thenAccept(result -> player.getScheduler().run(plugin, task -> {
                    processing.remove(player.getUniqueId());
                    if (!player.isOnline()) return;
                    if (result.ok()) {
                        message(player, "sold", "<qty>", String.valueOf(qty),
                                "<item>", prettyName(material), "<total>", format(result.total()));
                        if (player.getOpenInventory().getTopInventory().getHolder() instanceof ShopHolder open
                                && open.shop().id().equals(shop.id())) {
                            open(player, shop);
                        }
                    } else {
                        // Deposit failed: give the items back.
                        int remaining = qty;
                        while (remaining > 0) {
                            int stackSize = Math.min(remaining, material.getMaxStackSize());
                            player.getInventory().addItem(new ItemStack(material, stackSize));
                            remaining -= stackSize;
                        }
                        message(player, "insufficient-funds", "<total>", format(result.total()));
                    }
                }, null));
    }

    private int countOwned(Player player, Material material) {
        int count = 0;
        for (ItemStack stack : player.getInventory().getContents()) {
            if (stack != null && stack.getType() == material) count += stack.getAmount();
        }
        return count;
    }

    private void removeItems(Player player, Material material, int qty) {
        int remaining = qty;
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack stack = contents[i];
            if (stack == null || stack.getType() != material) continue;
            int take = Math.min(remaining, stack.getAmount());
            stack.setAmount(stack.getAmount() - take);
            remaining -= take;
            if (stack.getAmount() <= 0) contents[i] = null;
        }
        player.getInventory().setContents(contents);
    }

    private Set<String> playerPermissions(Player player) {
        Set<String> perms = new HashSet<>();
        // Cheap, explicit checks for the permissions this plugin defines.
        for (String perm : new String[]{"foliashop.use", "foliashop.admin"}) {
            if (player.hasPermission(perm)) perms.add(perm);
        }
        for (Shop shop : plugin.config().shops().values()) {
            if (shop.permission() != null && player.hasPermission(shop.permission())) {
                perms.add(shop.permission());
            }
            for (ShopItem item : shop.items()) {
                if (item.permission() != null && player.hasPermission(item.permission())) {
                    perms.add(item.permission());
                }
            }
        }
        return perms;
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof ShopHolder) {
            processing.remove(event.getPlayer().getUniqueId());
        }
    }
}
