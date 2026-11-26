package com.studio.foliashop.economy;

import com.studio.foliashop.service.EconomyPort;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;

/** Vault (VaultUnlocked) economy adapter. All calls are made from the TX thread. */
public final class VaultEconomyPort implements EconomyPort {
    private final Economy economy;

    public VaultEconomyPort(Economy economy) {
        this.economy = economy;
    }

    @Override
    public boolean hasBalance(String playerName, double amount) {
        return economy.has(playerName, amount);
    }

    @Override
    public boolean withdraw(String playerName, double amount) {
        EconomyResponse response = economy.withdrawPlayer(playerName, amount);
        return response != null && response.transactionSuccess();
    }

    @Override
    public void deposit(String playerName, double amount) {
        economy.depositPlayer(playerName, amount);
    }

    @Override
    public double balance(String playerName) {
        return economy.getBalance(playerName);
    }
}
