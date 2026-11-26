package com.studio.foliashop.service;

/** Minimal economy port so TransactionService is testable without Vault/Bukkit. */
public interface EconomyPort {
    boolean hasBalance(String playerName, double amount);
    /** Returns true only if the full amount was withdrawn. */
    boolean withdraw(String playerName, double amount);
    void deposit(String playerName, double amount);
    double balance(String playerName);
}
