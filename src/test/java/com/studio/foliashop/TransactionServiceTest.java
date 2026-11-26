package com.studio.foliashop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.studio.foliashop.engine.ShopItem;
import com.studio.foliashop.service.EconomyPort;
import com.studio.foliashop.service.TransactionResult;
import com.studio.foliashop.service.TransactionService;
import com.studio.foliashop.service.TransactionStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Adversarial transaction tests: concurrent double-click / race-condition
 * dupe simulations, idempotent replays, rollback via refund, and stock
 * atomicity — all against in-memory fakes so they run without a server.
 */
class TransactionServiceTest {
    static final class FakeEconomy implements EconomyPort {
        final Map<String, Double> balances = new ConcurrentHashMap<>();

        @Override public boolean hasBalance(String p, double amount) {
            return balances.getOrDefault(p, 0.0) >= amount;
        }

        @Override public synchronized boolean withdraw(String p, double amount) {
            double bal = balances.getOrDefault(p, 0.0);
            if (bal < amount) return false;
            balances.put(p, bal - amount);
            return true;
        }

        @Override public synchronized void deposit(String p, double amount) {
            balances.merge(p, amount, Double::sum);
        }

        @Override public double balance(String p) { return balances.getOrDefault(p, 0.0); }
    }

    static final class FakeStore implements TransactionStore {
        final Map<String, Integer> stock = new ConcurrentHashMap<>();
        final Map<String, String> txs = new ConcurrentHashMap<>();

        @Override public synchronized int getStock(String shop, String material) {
            return stock.getOrDefault(shop + ":" + material, -1);
        }

        @Override public synchronized void setStock(String shop, String material, int value) {
            stock.put(shop + ":" + material, value);
        }

        @Override public synchronized boolean hasTransaction(String txId) {
            return txs.containsKey(txId);
        }

        @Override public synchronized void recordTransaction(String txId, String player, String shop,
                String material, int qty, double unit, double total, String type) {
            txs.put(txId, type);
        }
    }

    private FakeEconomy economy;
    private FakeStore store;
    private TransactionService service;

    @BeforeEach
    void setUp() {
        economy = new FakeEconomy();
        economy.balances.put("Steve", 10_000.0);
        store = new FakeStore();
        service = new TransactionService(economy, store, false, 0.25);
    }

    @AfterEach
    void tearDown() { service.shutdown(); }

    @Test
    void buyDeductsBalanceAndRecordsTransaction() throws Exception {
        ShopItem diamond = new ShopItem("DIAMOND", 10, 100.0, 50.0, -1, null);
        TransactionResult result = service.buy("Steve", "blocks", diamond, 2).get(5, TimeUnit.SECONDS);
        assertEquals(TransactionResult.Status.OK, result.status());
        assertEquals(200.0, result.total(), 0.001);
        assertEquals(9_800.0, economy.balance("Steve"), 0.001);
        assertEquals(1, store.txs.size());
    }

    @Test
    void insufficientFundsChargesNothing() throws Exception {
        ShopItem diamond = new ShopItem("DIAMOND", 10, 100_000.0, 50.0, -1, null);
        TransactionResult result = service.buy("Steve", "blocks", diamond, 1).get(5, TimeUnit.SECONDS);
        assertEquals(TransactionResult.Status.INSUFFICIENT_FUNDS, result.status());
        assertEquals(10_000.0, economy.balance("Steve"), 0.001);
        assertTrue(store.txs.isEmpty());
    }

    @Test
    void sameTxIdReplayedTenTimesChargesOnce() throws Exception {
        ShopItem iron = new ShopItem("IRON_INGOT", 10, 10.0, 5.0, -1, null);
        String txId = TransactionResult.newTxId();
        List<CompletableFuture<TransactionResult>> futures = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            futures.add(service.buyWithId(txId, "Steve", "blocks", iron, 1));
        }
        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).get(5, TimeUnit.SECONDS);
        long okCount = futures.stream().map(CompletableFuture::join)
                .filter(r -> r.status() == TransactionResult.Status.OK).count();
        long replayCount = futures.stream().map(CompletableFuture::join)
                .filter(r -> r.status() == TransactionResult.Status.IDEMPOTENT_REPLAY).count();
        assertEquals(1, okCount, "exactly one buy should succeed");
        assertEquals(9, replayCount, "the other nine must be idempotent replays");
        assertEquals(9_990.0, economy.balance("Steve"), 0.001);
        assertEquals(1, store.txs.size());
    }

    @Test
    void twentyConcurrentBuysAgainstFiveStockSellExactlyFive() throws Exception {
        ShopItem diamond = new ShopItem("DIAMOND", 10, 100.0, 50.0, 5, null);
        store.setStock("blocks", "DIAMOND", 5);
        int threads = 20;
        CountDownLatch start = new CountDownLatch(1);
        List<CompletableFuture<TransactionResult>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(CompletableFuture.supplyAsync(() -> {
                try {
                    start.await();
                    return service.buy("Steve", "blocks", diamond, 1).get(5, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }));
        }
        start.countDown();
        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).get(10, TimeUnit.SECONDS);
        long okCount = futures.stream().map(CompletableFuture::join)
                .filter(r -> r.status() == TransactionResult.Status.OK).count();
        long oosCount = futures.stream().map(CompletableFuture::join)
                .filter(r -> r.status() == TransactionResult.Status.OUT_OF_STOCK).count();
        assertEquals(5, okCount, "only the 5 stocked diamonds may sell");
        assertEquals(15, oosCount);
        assertEquals(0, store.getStock("blocks", "DIAMOND"));
        assertEquals(9_500.0, economy.balance("Steve"), 0.001);
        assertEquals(5, store.txs.size());
    }

    @Test
    void sellDepositsAndRestocksCappedAtMax() throws Exception {
        ShopItem iron = new ShopItem("IRON_INGOT", 10, 10.0, 5.0, 10, null);
        store.setStock("blocks", "IRON_INGOT", 8);
        TransactionResult result = service.sell("Steve", "blocks", iron, 5).get(5, TimeUnit.SECONDS);
        assertEquals(TransactionResult.Status.OK, result.status());
        assertEquals(25.0, result.total(), 0.001);
        assertEquals(10_025.0, economy.balance("Steve"), 0.001);
        assertEquals(10, store.getStock("blocks", "IRON_INGOT"), "stock caps at maxStock");
    }

    @Test
    void refundRestoresBalanceAndStockExactlyOnce() throws Exception {
        ShopItem diamond = new ShopItem("DIAMOND", 10, 100.0, 50.0, 5, null);
        store.setStock("blocks", "DIAMOND", 5);
        TransactionResult bought = service.buy("Steve", "blocks", diamond, 2).get(5, TimeUnit.SECONDS);
        assertEquals(TransactionResult.Status.OK, bought.status());
        assertEquals(3, store.getStock("blocks", "DIAMOND"));
        boolean first = service.refund(bought.txId(), "Steve", "blocks", diamond, 2, 200.0)
                .get(5, TimeUnit.SECONDS);
        boolean second = service.refund(bought.txId(), "Steve", "blocks", diamond, 2, 200.0)
                .get(5, TimeUnit.SECONDS);
        assertTrue(first, "first refund applies");
        assertTrue(!second, "second refund with same id is a no-op");
        assertEquals(10_000.0, economy.balance("Steve"), 0.001);
        assertEquals(5, store.getStock("blocks", "DIAMOND"));
    }

    @Test
    void quantityBoundsAreEnforced() throws Exception {
        ShopItem stone = new ShopItem("STONE", 10, 1.0, 0.5, -1, null);
        TransactionResult result = service.buy("Steve", "blocks", stone, 1000).get(5, TimeUnit.SECONDS);
        assertEquals(TransactionResult.Status.OK, result.status());
        assertEquals(64, result.quantity(), "a 1000-click clamps to one stack");
        assertEquals(64.0, result.total(), 0.001);
    }
}
