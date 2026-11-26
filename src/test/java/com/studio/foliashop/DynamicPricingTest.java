package com.studio.foliashop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.studio.foliashop.engine.DynamicPricing;
import org.junit.jupiter.api.Test;

class DynamicPricingTest {
    @Test
    void fullStockSellsAtDiscount() {
        assertEquals(0.75, DynamicPricing.multiplier(100, 100, 0.25), 0.001);
    }

    @Test
    void emptyStockSellsAtPremium() {
        assertEquals(1.25, DynamicPricing.multiplier(0, 100, 0.25), 0.001);
    }

    @Test
    void halfStockIsBasePrice() {
        assertEquals(1.0, DynamicPricing.multiplier(50, 100, 0.25), 0.001);
    }

    @Test
    void unlimitedStockIsBasePrice() {
        assertEquals(1.0, DynamicPricing.multiplier(-1, -1, 0.25), 0.001);
        assertEquals(1.0, DynamicPricing.multiplier(0, 0, 0.25), 0.001);
    }

    @Test
    void multiplierNeverExceedsSwingBounds() {
        assertTrue(DynamicPricing.multiplier(0, 100, 0.25) <= 1.25);
        assertTrue(DynamicPricing.multiplier(100, 100, 0.25) >= 0.75);
        assertEquals(1.0, DynamicPricing.multiplier(50, 100, 0.0), 0.001);
    }

    @Test
    void buyPriceRoundsToCentsAndNeverBelowOneCent() {
        assertEquals(7.50, DynamicPricing.buyPrice(10.0, 100, 100, 0.25), 0.001);
        assertEquals(12.50, DynamicPricing.buyPrice(10.0, 0, 100, 0.25), 0.001);
        assertTrue(DynamicPricing.buyPrice(0.001, 0, 100, 0.25) >= 0.01);
    }
}
