package com.studio.foliashop.service;

import java.util.UUID;

/** Outcome of one buy/sell attempt. */
public final class TransactionResult {
    public enum Status {
        OK,
        IDEMPOTENT_REPLAY, // txId was already recorded — no second charge, no second stock move
        INSUFFICIENT_FUNDS,
        OUT_OF_STOCK,
        INVALID_QUANTITY,
        ECONOMY_ERROR,
        STORE_ERROR
    }

    private final Status status;
    private final String txId;
    private final double total;
    private final int quantity;
    private final double unitPrice;

    public TransactionResult(Status status, String txId, double total, int quantity, double unitPrice) {
        this.status = status;
        this.txId = txId;
        this.total = total;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
    }

    public static String newTxId() { return UUID.randomUUID().toString(); }

    public Status status() { return status; }
    public String txId() { return txId; }
    public double total() { return total; }
    public int quantity() { return quantity; }
    public double unitPrice() { return unitPrice; }
    public boolean ok() { return status == Status.OK || status == Status.IDEMPOTENT_REPLAY; }
}
