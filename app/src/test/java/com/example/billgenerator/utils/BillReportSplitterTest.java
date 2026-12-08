package com.example.billgenerator.utils;

import com.example.billgenerator.models.BillHistoryModel;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BillReportSplitterTest {

    @Test
    public void classification_handlesGstEstimateAndReturnBills() {
        BillHistoryModel gst1 = new BillHistoryModel(1, "A", "01 Jan", "2026-01-01", 50000, 0, 50000, "GST", "UPI");
        BillHistoryModel gst2 = new BillHistoryModel(2, "B", "01 Jan", "2026-01-01", 25000, 0, 25000, "GST Bill", "Cash");
        BillHistoryModel est1 = new BillHistoryModel(3, "C", "01 Jan", "2026-01-01", 12000, 0, 12000, "Estimate", "Cash");
        BillHistoryModel est2 = new BillHistoryModel(4, "D", "01 Jan", "2026-01-01", 8000, 0, 8000, "", "Cash");
        BillHistoryModel ret1 = new BillHistoryModel(5, "E", "01 Jan", "2026-01-01", -4500, 0, 0, "Return", "Cash");
        BillHistoryModel ret2 = new BillHistoryModel(6, "F", "01 Jan", "2026-01-01", -1500, 0, 0, "Estimate", "Cash");

        assertTrue(BillReportSplitter.isGstBill(gst1));
        assertTrue(BillReportSplitter.isGstBill(gst2));
        assertFalse(BillReportSplitter.isGstBill(est1));
        assertFalse(BillReportSplitter.isGstBill(ret1));

        assertTrue(BillReportSplitter.isEstimateBill(est1));
        assertTrue(BillReportSplitter.isEstimateBill(est2));
        assertFalse(BillReportSplitter.isEstimateBill(ret2));

        assertTrue(BillReportSplitter.isReturnBill(ret1));
        assertTrue(BillReportSplitter.isReturnBill(ret2));
        assertFalse(BillReportSplitter.isReturnBill(gst1));
    }

    @Test
    public void splitAndFilter_partitionsBillsSeparately() {
        BillHistoryModel gst = new BillHistoryModel(1, "A", "01 Jan", "2026-01-01", 50000, 0, 50000, "GST", "UPI");
        BillHistoryModel est = new BillHistoryModel(2, "B", "01 Jan", "2026-01-01", 12000, 0, 12000, "Estimate", "Cash");
        BillHistoryModel ret = new BillHistoryModel(3, "C", "01 Jan", "2026-01-01", -4500, 0, 0, "Return", "Cash");
        List<BillHistoryModel> all = Arrays.asList(gst, est, ret);

        BillReportSplitter.SplitResult split = BillReportSplitter.split(all);
        assertEquals(1, split.gstBills.size());
        assertEquals(1, split.estimateBills.size());
        assertEquals(1, split.returnBills.size());
        assertEquals(1, split.gstBills.get(0).billId);
        assertEquals(2, split.estimateBills.get(0).billId);
        assertEquals(3, split.returnBills.get(0).billId);

        assertEquals(3, BillReportSplitter.filterByCategory(all, BillReportSplitter.ReportCategory.ALL).size());
        assertEquals(1, BillReportSplitter.filterByCategory(all, BillReportSplitter.ReportCategory.GST).size());
        assertEquals(1, BillReportSplitter.filterByCategory(all, BillReportSplitter.ReportCategory.ESTIMATE).size());
        assertEquals(1, BillReportSplitter.filterByCategory(all, BillReportSplitter.ReportCategory.RETURN).size());
    }

    @Test
    public void getBaseFileName_returnsDistinctNamesPerCategory() {
        assertEquals("Detailed_Bill_Report", BillReportSplitter.getBaseFileName(BillReportSplitter.ReportCategory.ALL));
        assertEquals("Detailed_Estimate_Bills", BillReportSplitter.getBaseFileName(BillReportSplitter.ReportCategory.ESTIMATE));
        assertEquals("Detailed_GST_Bills", BillReportSplitter.getBaseFileName(BillReportSplitter.ReportCategory.GST));
        assertEquals("Detailed_Return_Bills", BillReportSplitter.getBaseFileName(BillReportSplitter.ReportCategory.RETURN));
    }
}
