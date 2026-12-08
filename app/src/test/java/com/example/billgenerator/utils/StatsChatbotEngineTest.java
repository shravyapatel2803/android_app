package com.example.billgenerator.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class StatsChatbotEngineTest {

    private StatsChatbotEngine.StatsDataSource createFakeDataSource() {
        return new StatsChatbotEngine.StatsDataSource() {
            @Override
            public StatsChatbotEngine.StatsPeriodSummary fetchPeriodSummary(StatsChatbotEngine.Timeframe timeframe) {
                StatsChatbotEngine.StatsPeriodSummary s = new StatsChatbotEngine.StatsPeriodSummary();
                s.periodLabel = timeframe.name();
                s.billCount = 6;
                s.grossRevenue = 250000;
                s.collectedAmount = 210000;
                s.pendingDebt = 40000;

                s.gstCount = 4;
                s.gstRevenue = 190000;
                s.estimateCount = 2;
                s.estimateRevenue = 60000;

                s.uniqueCustomers = 5;
                s.repeatCustomers = 2;

                s.hasPrev = true;
                s.prevBillCount = 5;
                s.prevRevenue = 200000;

                s.soldGoldCount = 4;
                s.soldGoldWeight = 32.5;
                s.soldSilverCount = 3;
                s.soldSilverWeight = 180.0;
                s.soldOtherCount = 1;
                s.soldOtherWeight = 5.0;

                s.returnCount = 1;
                s.returnWeight = 4.25;
                s.returnDeduct = 28000;

                s.cashCount = 2;
                s.cashAmount = 80000;
                s.onlineCount = 3;
                s.onlineAmount = 100000;
                s.splitCount = 1;
                s.splitAmount = 30000;

                s.expensesTotal = 12000;
                s.purchasesTotal = 45000;

                s.topCustomers.add(new StatsChatbotEngine.NameAmount("Ramesh Patel", 2, 120000, 10000));
                s.topItems.add(new StatsChatbotEngine.NameWeight("Gold Chain", "Gold", 2, 22.5));
                s.topExpenseCategories.add(new StatsChatbotEngine.NameAmount("Tea & Shop", 3, 5000, 0));
                return s;
            }

            @Override
            public StatsChatbotEngine.UdharSummary fetchUdharSummary() {
                StatsChatbotEngine.UdharSummary u = new StatsChatbotEngine.UdharSummary();
                u.totalDebtors = 3;
                u.totalPendingDebt = 95000;
                u.topDebtors.add(new StatsChatbotEngine.NameAmount("Suresh Shah", 1, 55000, 0));
                u.topDebtors.add(new StatsChatbotEngine.NameAmount("Kiran Joshi", 1, 40000, 0));
                return u;
            }

            @Override
            public StatsChatbotEngine.StockSummary fetchStockSummary() {
                StatsChatbotEngine.StockSummary stock = new StatsChatbotEngine.StockSummary();
                stock.totalItems = 42;
                stock.goldWeight = 310.75;
                stock.silverWeight = 1420.50;
                stock.otherCount = 4;
                return stock;
            }
        };
    }

    @Test
    public void detectTimeframe_recognizesEnglishHinglishAndGujarati() {
        assertEquals(StatsChatbotEngine.Timeframe.TODAY, StatsChatbotEngine.detectTimeframe("Today vs Yesterday"));
        assertEquals(StatsChatbotEngine.Timeframe.TODAY, StatsChatbotEngine.detectTimeframe("आज बनाम कल"));
        assertEquals(StatsChatbotEngine.Timeframe.TODAY, StatsChatbotEngine.detectTimeframe("આજ વિ ગઈકાલ"));
        assertEquals(StatsChatbotEngine.Timeframe.TODAY, StatsChatbotEngine.detectTimeframe("aaj ka dhandha"));

        assertEquals(StatsChatbotEngine.Timeframe.YESTERDAY, StatsChatbotEngine.detectTimeframe("Yesterday sales"));
        assertEquals(StatsChatbotEngine.Timeframe.YESTERDAY, StatsChatbotEngine.detectTimeframe("kal kitna sale hua"));
        assertEquals(StatsChatbotEngine.Timeframe.THIS_WEEK, StatsChatbotEngine.detectTimeframe("last 7 days revenue"));
        assertEquals(StatsChatbotEngine.Timeframe.LAST_MONTH, StatsChatbotEngine.detectTimeframe("pichle mahine ka hisab"));
        assertEquals(StatsChatbotEngine.Timeframe.THIS_MONTH, StatsChatbotEngine.detectTimeframe("this month sales"));
        assertEquals(StatsChatbotEngine.Timeframe.THIS_YEAR, StatsChatbotEngine.detectTimeframe("annual revenue"));
        assertEquals(StatsChatbotEngine.Timeframe.ALL_TIME, StatsChatbotEngine.detectTimeframe("overall business"));
        assertEquals(StatsChatbotEngine.Timeframe.SELECTED_PERIOD, StatsChatbotEngine.detectTimeframe("pending udhar"));
    }

    @Test
    public void detectIntent_recognizesAllSupportedCategoriesMultilingual() {
        assertEquals(StatsChatbotEngine.IntentType.HELP, StatsChatbotEngine.detectIntent(""));
        assertEquals(StatsChatbotEngine.IntentType.HELP, StatsChatbotEngine.detectIntent("hello"));
        assertEquals(StatsChatbotEngine.IntentType.UDHAR_DEBT, StatsChatbotEngine.detectIntent("बाकी उधार"));
        assertEquals(StatsChatbotEngine.IntentType.UDHAR_DEBT, StatsChatbotEngine.detectIntent("બાકી ઉધાર"));
        assertEquals(StatsChatbotEngine.IntentType.METAL_MIX, StatsChatbotEngine.detectIntent("सोना और चांदी"));
        assertEquals(StatsChatbotEngine.IntentType.METAL_MIX, StatsChatbotEngine.detectIntent("સોનું અને ચાંદી"));
        assertEquals(StatsChatbotEngine.IntentType.TOP_CUSTOMERS, StatsChatbotEngine.detectIntent("शीर्ष ग्राहक"));
        assertEquals(StatsChatbotEngine.IntentType.TOP_CUSTOMERS, StatsChatbotEngine.detectIntent("ટોચના ગ્રાહકો"));
        assertEquals(StatsChatbotEngine.IntentType.TOP_ITEMS, StatsChatbotEngine.detectIntent("best item sold"));
        assertEquals(StatsChatbotEngine.IntentType.EXPENSES_CASHFLOW, StatsChatbotEngine.detectIntent("ખર્ચ અને કેશફ્લો"));
        assertEquals(StatsChatbotEngine.IntentType.PAYMENT_SPLIT, StatsChatbotEngine.detectIntent("upi vs cash payment"));
        assertEquals(StatsChatbotEngine.IntentType.GST_VS_ESTIMATE, StatsChatbotEngine.detectIntent("GST बनाम एस्टिमेट"));
        assertEquals(StatsChatbotEngine.IntentType.STOCK_ON_HAND, StatsChatbotEngine.detectIntent("બચા સ્ટોક / બાકી સ્ટોક"));
        assertEquals(StatsChatbotEngine.IntentType.SALES_SUMMARY, StatsChatbotEngine.detectIntent("today sales summary"));
    }

    @Test
    public void answer_formatsEveryIntentAndRespectsActionTypes() {
        StatsChatbotEngine.StatsDataSource ds = createFakeDataSource();

        StatsChatbotEngine.BotReply help = StatsChatbotEngine.answer("help", ds, false);
        assertEquals(StatsChatbotEngine.ActionType.NONE, help.actionType);
        assertTrue(help.text.contains("Today vs yesterday"));

        StatsChatbotEngine.BotReply sales = StatsChatbotEngine.answer("today sales", ds, false);
        assertEquals(StatsChatbotEngine.ActionType.EXPORT_CSV, sales.actionType);
        assertTrue(sales.text.contains("2,50,000"));
        assertTrue(sales.text.contains("+25.0%"));

        StatsChatbotEngine.BotReply udhar = StatsChatbotEngine.answer("pending udhar", ds, false);
        assertEquals(StatsChatbotEngine.ActionType.OPEN_UDHAR, udhar.actionType);
        assertTrue(udhar.text.contains("95,000"));
        assertTrue(udhar.text.contains("Suresh Shah"));

        StatsChatbotEngine.BotReply stock = StatsChatbotEngine.answer("stock left", ds, false);
        assertEquals(StatsChatbotEngine.ActionType.OPEN_STOCK, stock.actionType);
        assertTrue(stock.text.contains("310.75 g"));

        StatsChatbotEngine.BotReply metals = StatsChatbotEngine.answer("gold silver sold", ds, false);
        assertEquals(StatsChatbotEngine.ActionType.EXPORT_CSV, metals.actionType);
        assertTrue(metals.text.contains("32.50 g"));
        assertTrue(metals.text.contains("180.00 g"));

        StatsChatbotEngine.BotReply customers = StatsChatbotEngine.answer("top customers", ds, false);
        assertTrue(customers.text.contains("Ramesh Patel"));

        StatsChatbotEngine.BotReply items = StatsChatbotEngine.answer("top item", ds, false);
        assertTrue(items.text.contains("Gold Chain"));

        StatsChatbotEngine.BotReply cashflow = StatsChatbotEngine.answer("expenses and cashflow", ds, false);
        assertEquals(StatsChatbotEngine.ActionType.OPEN_EXPENSES, cashflow.actionType);
        assertTrue(cashflow.text.contains("1,53,000"));
        assertTrue(cashflow.text.contains("Tea & Shop"));

        StatsChatbotEngine.BotReply payment = StatsChatbotEngine.answer("upi vs cash", ds, false);
        assertTrue(payment.text.contains("1,00,000"));

        StatsChatbotEngine.BotReply gst = StatsChatbotEngine.answer("gst vs estimate", ds, false);
        assertTrue(gst.text.contains("1,90,000"));
    }

    @Test
    public void answer_masksMonetaryFiguresWhenPrivacyModeEnabled() {
        StatsChatbotEngine.StatsDataSource ds = createFakeDataSource();

        StatsChatbotEngine.BotReply sales = StatsChatbotEngine.answer("today sales", ds, true);
        assertTrue(sales.text.contains("₹ ••••"));
        assertFalse(sales.text.contains("2,50,000"));
        assertFalse(sales.text.contains("2,10,000"));

        StatsChatbotEngine.BotReply udhar = StatsChatbotEngine.answer("pending udhar", ds, true);
        assertTrue(udhar.text.contains("₹ ••••"));
        assertFalse(udhar.text.contains("95,000"));
        assertFalse(udhar.text.contains("55,000"));

        StatsChatbotEngine.BotReply cashflow = StatsChatbotEngine.answer("cashflow", ds, true);
        assertTrue(cashflow.text.contains("₹ ••••"));
        assertFalse(cashflow.text.contains("1,53,000"));
    }
}
