package com.studio.foliashop.service;

/**
 * Stock + transaction-record store. Implementations MUST be safe to call from
 * the single TransactionService executor thread; the SQLite implementation
 * additionally serializes with its own lock so a stray caller cannot corrupt
 * a transaction.
 */
public interface TransactionStore {
    /** Current stock for an item, or -1 if the item is not stock-tracked. */
    int getStock(String shopId, String material);
    /** Sets stock (only meaningful for stock-tracked items). */
    void setStock(String shopId, String material, int stock);
    /** True if a transaction with this idempotency key was already recorded. */
    boolean hasTransaction(String txId);
    /** Records a completed transaction. Must be atomic with the stock update. */
    void recordTransaction(String txId, String playerName, String shopId, String material,
                           int quantity, double unitPrice, double total, String type);
}
