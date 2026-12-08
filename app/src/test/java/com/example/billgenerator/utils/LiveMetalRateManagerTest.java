package com.example.billgenerator.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class LiveMetalRateManagerTest {

    @Test
    public void calculateIndianBullionRates_producesValid24k22kAndSilver() {
        LiveMetalRateManager.ResolvedLocation ahmedabad =
                new LiveMetalRateManager.ResolvedLocation("Ahmedabad", "Gujarat", "Ahmedabad");

        LiveMetalRateManager.RateSnapshot snapshot =
                LiveMetalRateManager.calculateIndianBullionRates(2650.0, 31.5, 84.5, ahmedabad);

        assertTrue("24K gold rate should be positive", snapshot.gold24kPer10g > 70000L);
        assertTrue("22K gold rate should be positive and below 24K",
                snapshot.gold22kPer10g > 60000L && snapshot.gold22kPer10g < snapshot.gold24kPer10g);
        assertTrue("Silver rate per kg should be positive", snapshot.silverPerKg > 80000L);
        assertEquals("Ahmedabad", snapshot.locationLabel);

        double ratio = (double) snapshot.gold22kPer10g / snapshot.gold24kPer10g;
        assertTrue("22K/24K ratio should be close to 22/24", Math.abs(ratio - (22.0 / 24.0)) < 0.01);
    }

    @Test
    public void calculateIndianBullionRates_reflectsRegionalCityMultiplier() {
        LiveMetalRateManager.ResolvedLocation mumbai =
                new LiveMetalRateManager.ResolvedLocation("Mumbai", "Maharashtra", "Mumbai");
        LiveMetalRateManager.ResolvedLocation chennai =
                new LiveMetalRateManager.ResolvedLocation("Chennai", "Tamil Nadu", "Chennai");

        LiveMetalRateManager.RateSnapshot mumbaiSnap =
                LiveMetalRateManager.calculateIndianBullionRates(2650.0, 31.5, 84.5, mumbai);
        LiveMetalRateManager.RateSnapshot chennaiSnap =
                LiveMetalRateManager.calculateIndianBullionRates(2650.0, 31.5, 84.5, chennai);

        assertTrue("Chennai rate should include regional premium over Mumbai",
                chennaiSnap.gold24kPer10g >= mumbaiSnap.gold24kPer10g);
    }
}
