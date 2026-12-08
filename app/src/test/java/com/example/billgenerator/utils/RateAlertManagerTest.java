package com.example.billgenerator.utils;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RateAlertManagerTest {

    @Test
    public void evaluateAlerts_triggersExpectedRulesAcrossThresholds() {
        RateAlertManager.AlertConfig config = new RateAlertManager.AlertConfig(
                true, 75000L,
                true, 82000L,
                true, 90000L,
                true, 100000L
        );

        assertTrue(config.hasAnyEnabled());

        List<RateAlertManager.AlertRule> lowTriggered =
                RateAlertManager.evaluateAlerts(74500L, 89500L, config);
        assertEquals(2, lowTriggered.size());
        assertTrue(lowTriggered.contains(RateAlertManager.AlertRule.GOLD_LOW));
        assertTrue(lowTriggered.contains(RateAlertManager.AlertRule.SILVER_LOW));

        List<RateAlertManager.AlertRule> highTriggered =
                RateAlertManager.evaluateAlerts(82000L, 102000L, config);
        assertEquals(2, highTriggered.size());
        assertTrue(highTriggered.contains(RateAlertManager.AlertRule.GOLD_HIGH));
        assertTrue(highTriggered.contains(RateAlertManager.AlertRule.SILVER_HIGH));

        List<RateAlertManager.AlertRule> noneTriggered =
                RateAlertManager.evaluateAlerts(78000L, 95000L, config);
        assertTrue(noneTriggered.isEmpty());
    }

    @Test
    public void evaluateAlerts_ignoresDisabledOrZeroTargetsAndZeroRates() {
        RateAlertManager.AlertConfig disabledConfig = new RateAlertManager.AlertConfig(
                false, 75000L,
                true, 0L,
                false, 0L,
                false, 100000L
        );
        assertFalse(disabledConfig.hasAnyEnabled());
        assertTrue(RateAlertManager.evaluateAlerts(70000L, 120000L, disabledConfig).isEmpty());

        RateAlertManager.AlertConfig activeConfig = new RateAlertManager.AlertConfig(
                true, 75000L,
                false, 0L,
                true, 90000L,
                false, 0L
        );
        assertTrue(RateAlertManager.evaluateAlerts(0L, 0L, activeConfig).isEmpty());
    }
}
