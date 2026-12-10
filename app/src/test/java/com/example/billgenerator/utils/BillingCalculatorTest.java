package com.example.billgenerator.utils;

import com.example.billgenerator.models.ReturnItem;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BillingCalculatorTest {

    @Test
    public void parseSafeAmount_handlesIndianCommasAndInvalidInput() {
        assertEquals(0.0, BillingCalculator.parseSafeAmount(null), 0.001);
        assertEquals(0.0, BillingCalculator.parseSafeAmount(""), 0.001);
        assertEquals(0.0, BillingCalculator.parseSafeAmount("  , "), 0.001);
        assertEquals(0.0, BillingCalculator.parseSafeAmount("abc"), 0.001);
        assertEquals(123456.75, BillingCalculator.parseSafeAmount(" 1,23,456.75 "), 0.001);
    }

    @Test
    public void netAfterReturns_respectsSwitchState() {
        ReturnItem r1 = new ReturnItem("Gold", 2.0, 12000.0);
        ReturnItem r2 = new ReturnItem("Silver", 50.0, 3500.0);

        assertEquals(45000.0, BillingCalculator.computeNetAfterReturns(45000.0, Arrays.asList(r1, r2), false), 0.001);
        assertEquals(29500.0, BillingCalculator.computeNetAfterReturns(45000.0, Arrays.asList(r1, r2), true), 0.001);
        assertEquals(45000.0, BillingCalculator.computeNetAfterReturns(45000.0, Collections.emptyList(), true), 0.001);
    }

    @Test
    public void splitPayment_tracksDebtCreditAndUpdateTotalMode() {
        // Partial payment leaves remaining debt
        BillingCalculator.SplitPaymentSummary partial =
                BillingCalculator.computeSplitPayment(50000.0, 20000.0, 10000.0, false);
        assertEquals(30000.0, partial.totalPaid, 0.001);
        assertEquals(50000.0, partial.effectiveBillTotal, 0.001);
        assertEquals(20000.0, partial.debtToAdd, 0.001);
        assertFalse(partial.isCreditAdjustment);

        // Overpayment creates credit adjustment
        BillingCalculator.SplitPaymentSummary overpaid =
                BillingCalculator.computeSplitPayment(50000.0, 30000.0, 25000.0, false);
        assertEquals(55000.0, overpaid.totalPaid, 0.001);
        assertEquals(0.0, overpaid.debtToAdd, 0.001);
        assertTrue(overpaid.isCreditAdjustment);
        assertEquals(-5000.0, overpaid.remainingDebt, 0.001);

        // Update-total-to-paid clears debt and overrides effective total
        BillingCalculator.SplitPaymentSummary discounted =
                BillingCalculator.computeSplitPayment(50000.0, 48000.0, 0.0, true);
        assertEquals(48000.0, discounted.effectiveBillTotal, 0.001);
        assertEquals(0.0, discounted.debtToAdd, 0.001);
        assertEquals(0.0, discounted.remainingDebt, 0.001);
        assertFalse(discounted.isCreditAdjustment);
    }

    @Test
    public void returnOnlySettlement_calculatesCreditAndPayouts() {
        BillingCalculator.ReturnSettlementSummary s =
                BillingCalculator.computeReturnOnlySettlement(15000.0, 5000.0, 2000.0);
        assertEquals(-15000.0, s.finalBillTotal, 0.001);
        assertEquals(7000.0, s.totalPaidOut, 0.001);
        assertEquals(-22000.0, s.netDebtChange, 0.001);
        assertEquals(0.0, s.extraPayoutDebt, 0.001);
    }

    @Test
    public void debtLimitCheck_detectsBreachesCleanly() {
        assertFalse(BillingCalculator.isDebtLimitExceeded(40000.0, 0.0, 50000.0));
        assertFalse(BillingCalculator.isDebtLimitExceeded(40000.0, 10000.0, 50000.0));
        assertTrue(BillingCalculator.isDebtLimitExceeded(40000.0, 10001.0, 50000.0));
        assertFalse(BillingCalculator.isDebtLimitExceeded(40000.0, 20000.0, 0.0));
    }

    @Test
    public void resolvePaymentMode_handlesReturnSplitOnlineAndCash() {
        assertEquals("Return Credit", BillingCalculator.resolvePaymentMode("Return", "Return Credit Applied"));
        assertEquals("Split (Cash/Online)", BillingCalculator.resolvePaymentMode("Estimate", "Cash: ₹1,000, Online: ₹500"));
        assertEquals("Online / UPI", BillingCalculator.resolvePaymentMode("GST", "Online: ₹1,500"));
        assertEquals("Cash", BillingCalculator.resolvePaymentMode("Estimate", "Cash: ₹1,500"));
    }
}
