package com.studio.foliashop.service;

import com.studio.foliashop.engine.DynamicPricing;
import com.studio.foliashop.engine.ShopAccess;
import com.studio.foliashop.engine.ShopItem;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Anti-dupe transaction engine.
 *
 * <p>Every buy/sell runs on ONE single-threaded executor, so concurrent
 * double-clicks, race conditions and replays serialize into a single queue.
 * Each transaction carries a unique idempotency key: if the key was already
 * recorded, the call is a no-op replay (no second charge, no second stock
 * move). Quantity is bounded to 1-64 per action, prices are computed once
 * per transaction from the stock level at that moment, and the stock update
 * + transaction record happen together in the store.
 *
 * <p>Item give/take happens on the caller's (region) thread via the returned
 * future's callback — this service only moves money and stock. If the caller
 * cannot deliver the items (e.g. full inventory), it must call
 * {@link #refund} so money and stock are restored.
 */
public final class TransactionService {
    private final EconomyPort economy;
    private final TransactionStore store;
    private final ExecutorService executor;
    private final boolean dynamicPricing;
    private final double maxSwing;

    public TransactionService(EconomyPort economy, TransactionStore store,
                              boolean dynamicPricing, double maxSwing) {
        this.economy = economy;
        this.store = store;
        this.dynamicPricing = dynamicPricing;
        this.maxSwing = maxSwing;
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "FoliaShop-TX");
            t.setDaemon(true);
            return t;
        });
    }

    public CompletableFuture<TransactionResult> buy(String playerName, String shopId,
                                                    ShopItem item, int requestedQty) {
        String txId = TransactionResult.newTxId();
        return buyWithId(txId, playerName, shopId, item, requestedQty);
    }

    /** Same as buy(), but with a caller-supplied idempotency key (replays are no-ops). */
    public CompletableFuture<TransactionResult> buyWithId(String txId, String playerName,
                                                          String shopId, ShopItem item, int requestedQty) {
        return CompletableFuture.supplyAsync(() -> {
            int qty = ShopAccess.clampQuantity(requestedQty);
            if (qty < 1) {
                return new TransactionResult(TransactionResult.Status.INVALID_QUANTITY, txId, 0, 0, 0);
            }
            try {
                if (store.hasTransaction(txId)) {
                    return new TransactionResult(TransactionResult.Status.IDEMPOTENT_REPLAY, txId, 0, qty, 0);
                }
                int stock = item.isStockTracked() ? store.getStock(shopId, item.material()) : -1;
                if (item.isStockTracked()) {
                    if (stock < 0) stock = item.maxStock(); // first sight: full stock
                    if (stock < qty) {
                        return new TransactionResult(TransactionResult.Status.OUT_OF_STOCK, txId, 0, qty, 0);
                    }
                }
                double unit = dynamicPricing
                        ? DynamicPricing.buyPrice(item.buyPrice(), Math.max(stock, 0), item.maxStock(), maxSwing)
                        : item.buyPrice();
                double total = Math.round(unit * qty * 100.0) / 100.0;
                if (!economy.hasBalance(playerName, total)) {
                    return new TransactionResult(TransactionResult.Status.INSUFFICIENT_FUNDS, txId, total, qty, unit);
                }
                if (!economy.withdraw(playerName, total)) {
                    return new TransactionResult(TransactionResult.Status.ECONOMY_ERROR, txId, total, qty, unit);
                }
                if (item.isStockTracked()) {
                    store.setStock(shopId, item.material(), stock - qty);
                }
                store.recordTransaction(txId, playerName, shopId, item.material(), qty, unit, total, "BUY");
                return new TransactionResult(TransactionResult.Status.OK, txId, total, qty, unit);
            } catch (Exception e) {
                return new TransactionResult(TransactionResult.Status.STORE_ERROR, txId, 0, qty, 0);
            }
        }, executor);
    }

    public CompletableFuture<TransactionResult> sell(String playerName, String shopId,
                                                     ShopItem item, int requestedQty) {
        String txId = TransactionResult.newTxId();
        return CompletableFuture.supplyAsync(() -> {
            int qty = ShopAccess.clampQuantity(requestedQty);
            if (qty < 1) {
                return new TransactionResult(TransactionResult.Status.INVALID_QUANTITY, txId, 0, 0, 0);
            }
            try {
                if (store.hasTransaction(txId)) {
                    return new TransactionResult(TransactionResult.Status.IDEMPOTENT_REPLAY, txId, 0, qty, 0);
                }
                int stock = item.isStockTracked() ? store.getStock(shopId, item.material()) : -1;
                double unit = dynamicPricing
                        ? DynamicPricing.sellPrice(item.sellPrice(), Math.max(stock, 0), item.maxStock(), maxSwing)
                        : item.sellPrice();
                double total = Math.round(unit * qty * 100.0) / 100.0;
                economy.deposit(playerName, total);
                if (item.isStockTracked()) {
                    int current = stock < 0 ? item.maxStock() : stock;
                    store.setStock(shopId, item.material(), Math.min(item.maxStock(), current + qty));
                }
                store.recordTransaction(txId, playerName, shopId, item.material(), qty, unit, total, "SELL");
                return new TransactionResult(TransactionResult.Status.OK, txId, total, qty, unit);
            } catch (Exception e) {
                return new TransactionResult(TransactionResult.Status.STORE_ERROR, txId, 0, qty, 0);
            }
        }, executor);
    }

    /**
     * Compensation: the caller could not deliver items for a completed BUY
     * (e.g. inventory full). Refunds the money, restores the stock and records
     * a REFUND transaction under the original id, so the refund itself is
     * idempotent too.
     */
    public CompletableFuture<Boolean> refund(String originalTxId, String playerName, String shopId,
                                             ShopItem item, int qty, double total) {
        String refundId = "refund:" + originalTxId;
        return CompletableFuture.supplyAsync(() -> {
            try {
                if (store.hasTransaction(refundId)) return false;
                economy.deposit(playerName, total);
                if (item.isStockTracked()) {
                    int current = store.getStock(shopId, item.material());
                    if (current < 0) current = item.maxStock();
                    store.setStock(shopId, item.material(), Math.min(item.maxStock(), current + qty));
                }
                store.recordTransaction(refundId, playerName, shopId, item.material(),
                        qty, total / Math.max(qty, 1), total, "REFUND");
                return true;
            } catch (Exception e) {
                return false;
            }
        }, executor);
    }

    public void shutdown() { executor.shutdownNow(); }
}
