package com.example.billgenerator.utils;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.billgenerator.R;
import com.example.billgenerator.database.databaseSystem;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.NumberFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class PdfUtils {

    private static final String TAG = "PdfUtils";
    private static final NumberFormat currencyFormat = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
    private static final String DEFAULT_ENGLISH_TERMS = "1. Goods once sold will not be taken back.\n2. Interest @18% will be charged if not paid within 30 days.";

    public static File generateBillPdf(Context context, int billId) throws IOException {
        databaseSystem dbHelper = databaseSystem.getInstance(context);
        Cursor billCursor = dbHelper.getBillDetails(billId);

        if (billCursor == null || !billCursor.moveToFirst()) {
            throw new IOException("Bill details not found for ID: " + billId);
        }

        View billView;
        try {
            double totalAmt = billCursor.getDouble(billCursor.getColumnIndexOrThrow("total_amount"));
            double gstPercent = billCursor.getDouble(billCursor.getColumnIndexOrThrow("gst_percent"));
            String paymentMode = billCursor.getString(billCursor.getColumnIndexOrThrow("payment_mode"));

            // Load settings
            SharedPreferences settingsPrefs = context.getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
            String pdfLang = LocaleHelper.normalizeLanguageKey(settingsPrefs.getString("pdf_language", "English"));

            // Set locale for formatting and strings based on selection
            Locale pdfLocale = new Locale(LocaleHelper.getLocaleCode(pdfLang));

            // Update context configuration for resource retrieval
            android.content.res.Configuration config = new android.content.res.Configuration(context.getResources().getConfiguration());
            config.setLocale(pdfLocale);
            Context pdfContext = context.createConfigurationContext(config);

            String dbBillType = billCursor.getString(billCursor.getColumnIndexOrThrow("bill_type"));
            boolean isGstBill = "GST".equalsIgnoreCase(dbBillType) || "GST Bill".equalsIgnoreCase(dbBillType);
            boolean isReturnBill = "Return".equalsIgnoreCase(dbBillType) || (!isGstBill && totalAmt < 0);

            int layoutResId = isGstBill ? R.layout.professional_bill_layout : R.layout.estimate_bill_layout;
            billView = LayoutInflater.from(pdfContext).inflate(layoutResId, null);

            TextView billTitle = billView.findViewById(R.id.bill_title_textview);
            TextView shopNameView = billView.findViewById(R.id.shop_name_textview);
            TextView customerName = billView.findViewById(R.id.customer_name_textview);
            TextView billDate = billView.findViewById(R.id.bill_date_textview);
            TextView customerPhone = billView.findViewById(R.id.customer_phone_textview);
            TextView customerVillage = billView.findViewById(R.id.customer_village_textview);
            TextView shopMetaLine1 = billView.findViewById(R.id.shop_meta_line1_textview);
            TextView shopMetaLine2 = billView.findViewById(R.id.shop_meta_line2_textview);
            TextView shopTagline = billView.findViewById(R.id.shop_tagline_textview);
            TextView shopGstin = billView.findViewById(R.id.shop_gstin_textview);
            TextView invoiceNo = billView.findViewById(R.id.invoice_no_value_textview);
            TextView paymentModeView = billView.findViewById(R.id.payment_mode_value_textview);
            TextView metalRatesBanner = billView.findViewById(R.id.metal_rates_banner_textview);
            LinearLayout itemsContainer = billView.findViewById(R.id.items_container);
            TextView totalItemsCountView = billView.findViewById(R.id.total_items_count_textview);
            TextView totalWeightView = billView.findViewById(R.id.total_weight_textview);
            TextView subtotal = billView.findViewById(R.id.subtotal_textview);
            LinearLayout gstLayout = billView.findViewById(R.id.gst_layout);
            TextView gstLabel = billView.findViewById(R.id.gst_label_textview);
            TextView gstAmount = billView.findViewById(R.id.gst_amount_textview);
            LinearLayout cgstLayout = billView.findViewById(R.id.cgst_layout);
            TextView cgstLabel = billView.findViewById(R.id.cgst_label_textview);
            TextView cgstAmount = billView.findViewById(R.id.cgst_amount_textview);
            LinearLayout sgstLayout = billView.findViewById(R.id.sgst_layout);
            TextView sgstLabel = billView.findViewById(R.id.sgst_label_textview);
            TextView sgstAmount = billView.findViewById(R.id.sgst_amount_textview);
            TextView totalAmount = billView.findViewById(R.id.total_amount_textview);
            TextView paymentSummary = billView.findViewById(R.id.payment_summary_textview);
            TextView debtDueDateView = billView.findViewById(R.id.debt_due_date_textview);
            TextView returnItemView = billView.findViewById(R.id.return_item_textview);
            TextView amountInWordsView = billView.findViewById(R.id.amount_in_words_textview);
            TextView termsView = billView.findViewById(R.id.terms_conditions_textview);
            TextView signatoryShopView = billView.findViewById(R.id.signatory_shop_textview);
            LinearLayout upiQrContainer = billView.findViewById(R.id.upi_qr_container);
            android.widget.ImageView upiQrImageView = billView.findViewById(R.id.upi_qr_imageview);
            android.widget.ImageView logoView = billView.findViewById(R.id.shop_logo_imageview);

            String resolvedShopName = applyShopProfileToBillHeader(pdfContext, shopNameView, shopMetaLine1, shopMetaLine2, shopTagline, shopGstin, logoView);
            if (signatoryShopView != null) {
                signatoryShopView.setText(pdfContext.getString(R.string.pdf_for_shop_fmt, resolvedShopName));
            }

            SharedPreferences shopPrefs = context.getSharedPreferences("shop_profile_prefs", Context.MODE_PRIVATE);
            String shopNotes = safeText(shopPrefs.getString("notes", ""));
            if (termsView != null) {
                String storedTerms = safeText(settingsPrefs.getString("pdf_terms", ""));
                boolean isDefaultTerms = storedTerms.isEmpty() || DEFAULT_ENGLISH_TERMS.equals(storedTerms)
                        || storedTerms.equals(context.getString(R.string.default_pdf_terms));
                String terms = isDefaultTerms ? pdfContext.getString(R.string.default_pdf_terms) : storedTerms;
                if (!isGstBill && !isReturnBill && isDefaultTerms) {
                    terms = pdfContext.getString(R.string.default_estimate_terms);
                }
                if (!shopNotes.isEmpty()) {
                    terms = terms + "\n" + pdfContext.getString(R.string.pdf_note_fmt, shopNotes);
                }
                termsView.setText(terms);
            }

            if (isGstBill) {
                billTitle.setText(pdfContext.getString(R.string.tax_invoice));
                gstLayout.setVisibility(View.VISIBLE);
                double subTotalAmt = totalAmt / (1 + (gstPercent / 100));
                double gstAmt = totalAmt - subTotalAmt;
                subtotal.setText(currencyFormat.format(subTotalAmt));
                gstLabel.setText(pdfContext.getString(R.string.pdf_total_gst_fmt, pdfContext.getString(R.string.pdf_gst), gstPercent));
                gstAmount.setText(currencyFormat.format(gstAmt));
                if (gstPercent > 0.001 && cgstLayout != null && sgstLayout != null) {
                    double halfPct = gstPercent / 2.0;
                    double halfAmt = gstAmt / 2.0;
                    cgstLayout.setVisibility(View.VISIBLE);
                    sgstLayout.setVisibility(View.VISIBLE);
                    if (cgstLabel != null) cgstLabel.setText(pdfContext.getString(R.string.pdf_cgst_fmt, halfPct));
                    if (cgstAmount != null) cgstAmount.setText(currencyFormat.format(halfAmt));
                    if (sgstLabel != null) sgstLabel.setText(pdfContext.getString(R.string.pdf_sgst_fmt, halfPct));
                    if (sgstAmount != null) sgstAmount.setText(currencyFormat.format(halfAmt));
                }
                if (invoiceNo != null) invoiceNo.setText(String.format(pdfLocale, "INV-%05d", billId));
            } else if (isReturnBill) {
                billTitle.setText(pdfContext.getString(R.string.pdf_return_bill));
                gstLayout.setVisibility(View.GONE);
                subtotal.setText(currencyFormat.format(totalAmt));
                if (invoiceNo != null) invoiceNo.setText(String.format(pdfLocale, "RET-%05d", billId));
            } else {
                billTitle.setText(pdfContext.getString(R.string.estimate_bill));
                gstLayout.setVisibility(View.GONE);
                subtotal.setText(currencyFormat.format(totalAmt));
                if (invoiceNo != null) invoiceNo.setText(String.format(pdfLocale, "EST-%05d", billId));
            }

            customerName.setText(safeText(billCursor.getString(billCursor.getColumnIndexOrThrow("name"))));
            billDate.setText(formatPdfInvoiceDate(billCursor.getString(billCursor.getColumnIndexOrThrow("bill_date")), pdfLocale, pdfContext));
            String phoneStr = safeText(billCursor.getString(billCursor.getColumnIndexOrThrow("phone")));
            customerPhone.setText(phoneStr.isEmpty() ? "" : String.format(pdfLocale, "%s: %s", pdfContext.getString(R.string.pdf_phone), phoneStr));
            if (phoneStr.isEmpty()) {
                customerPhone.setVisibility(View.GONE);
            }

            int villageCol = billCursor.getColumnIndex("village");
            String villageStr = villageCol != -1 ? safeText(billCursor.getString(villageCol)) : "";
            if (customerVillage != null) {
                if (!villageStr.isEmpty()) {
                    customerVillage.setText(villageStr);
                    customerVillage.setVisibility(View.VISIBLE);
                } else {
                    customerVillage.setVisibility(View.GONE);
                }
            }

            if (paymentModeView != null) {
                paymentModeView.setText(localizePaymentMode(pdfContext, paymentMode));
            }

            int goldRateCol = billCursor.getColumnIndex("calc_gold_rate");
            int silverRateCol = billCursor.getColumnIndex("calc_silver_rate");
            double goldRate = goldRateCol != -1 ? billCursor.getDouble(goldRateCol) : 0.0;
            double silverRate = silverRateCol != -1 ? billCursor.getDouble(silverRateCol) : 0.0;
            if (metalRatesBanner != null) {
                ArrayList<String> rateParts = new ArrayList<>();
                if (goldRate > 0.001) {
                    rateParts.add(pdfContext.getString(R.string.pdf_gold_rate_fmt, currencyFormat.format(goldRate)));
                }
                if (silverRate > 0.001) {
                    rateParts.add(pdfContext.getString(R.string.pdf_silver_rate_fmt, currencyFormat.format(silverRate)));
                }
                if (!rateParts.isEmpty()) {
                    StringBuilder rb = new StringBuilder(pdfContext.getString(R.string.pdf_applied_rates_prefix));
                    for (int i = 0; i < rateParts.size(); i++) {
                        if (i > 0) rb.append("   |   ");
                        rb.append(rateParts.get(i));
                    }
                    metalRatesBanner.setText(rb.toString());
                    metalRatesBanner.setVisibility(View.VISIBLE);
                } else {
                    metalRatesBanner.setVisibility(View.GONE);
                }
            }

            totalAmount.setText(currencyFormat.format(totalAmt));

            if (amountInWordsView != null) {
                String words = convertAmountToIndianWords(Math.abs(totalAmt));
                amountInWordsView.setText(pdfContext.getString(
                        isReturnBill ? R.string.pdf_return_credit_words_fmt : R.string.pdf_in_words_fmt, words));
            }

            double debtAmount = billCursor.getDouble(billCursor.getColumnIndexOrThrow("debt_amount"));
            int billedAmountIndex = billCursor.getColumnIndex("billed_amount");
            int paidAmountIndex = billCursor.getColumnIndex("paid_amount");
            int paymentDetailsIndex = billCursor.getColumnIndex("payment_details");
            int debtDueDateIndex = billCursor.getColumnIndex("debt_due_date");
            double billedAmount = billedAmountIndex != -1 ? billCursor.getDouble(billedAmountIndex) : totalAmt;
            double paidAmount = paidAmountIndex != -1 ? billCursor.getDouble(paidAmountIndex) : Math.max(0.0, totalAmt - debtAmount);
            if (Math.abs(billedAmount) <= 0.001) billedAmount = totalAmt;
            if (paidAmount <= 0.001 && debtAmount <= 0.001 && totalAmt > 0.001) paidAmount = totalAmt;
            String paymentDetails = paymentDetailsIndex != -1 ? safeText(billCursor.getString(paymentDetailsIndex)) : "";
            String debtDueDateStr = debtDueDateIndex != -1 ? safeText(billCursor.getString(debtDueDateIndex)) : "";

            if (paymentSummary != null) {
                String balanceText = debtAmount > 0.001
                        ? currencyFormat.format(debtAmount)
                        : pdfContext.getString(R.string.pdf_cleared_zero);
                String summary = pdfContext.getString(
                        R.string.pdf_payment_summary_fmt,
                        currencyFormat.format(billedAmount),
                        currencyFormat.format(paidAmount),
                        balanceText);

                if (!paymentDetails.isEmpty()) {
                    summary += "\n" + pdfContext.getString(R.string.pdf_split_fmt, paymentDetails);
                }
                paymentSummary.setText(summary);
            }

            if (debtDueDateView != null) {
                if (debtAmount > 0.001 && !debtDueDateStr.isEmpty()) {
                    debtDueDateView.setText(pdfContext.getString(R.string.pdf_due_date_fmt, debtDueDateStr));
                    debtDueDateView.setVisibility(View.VISIBLE);
                } else {
                    debtDueDateView.setVisibility(View.GONE);
                }
            }

            if (upiQrContainer != null && upiQrImageView != null) {
                String upiId = safeText(shopPrefs.getString("upi_id", ""));
                if (!upiId.isEmpty() && !isReturnBill) {
                    double qrPayAmount = debtAmount > 0.001 ? debtAmount : Math.max(0.0, totalAmt);
                    String amtStr = qrPayAmount > 0.001 ? String.format(Locale.US, "%.2f", qrPayAmount) : "";
                    Bitmap qr = QrCodeGenerator.generateUpiQrCode(upiId, resolvedShopName, amtStr, "Bill #" + billId);
                    if (qr != null) {
                        upiQrImageView.setImageBitmap(qr);
                        upiQrContainer.setVisibility(View.VISIBLE);
                    } else {
                        upiQrContainer.setVisibility(View.GONE);
                    }
                } else {
                    upiQrContainer.setVisibility(View.GONE);
                }
            }

            itemsContainer.removeAllViews();
            int totalItemCount = 0;
            double totalWeightGrams = 0.0;
            try (Cursor itemCursor = dbHelper.getItemsForBill(billId)) {
                if (itemCursor != null && itemCursor.moveToFirst()) {
                    int nameCol = itemCursor.getColumnIndexOrThrow("name");
                    int weightCol = itemCursor.getColumnIndexOrThrow("weight");
                    int typeCol = itemCursor.getColumnIndex("type");
                    do {
                        View itemRow = LayoutInflater.from(pdfContext).inflate(R.layout.pdf_bill_item_row, itemsContainer, false);
                        View rowRoot = itemRow.findViewById(R.id.row_root_layout);
                        if (rowRoot != null && (totalItemCount % 2 == 1)) {
                            rowRoot.setBackgroundColor(Color.parseColor("#F8FAFC"));
                        }

                        double weight = itemCursor.getDouble(weightCol);
                        String metalType = typeCol != -1 ? safeText(itemCursor.getString(typeCol)) : "";
                        totalWeightGrams += weight;
                        totalItemCount++;

                        ((TextView) itemRow.findViewById(R.id.row_no_textview)).setText(String.valueOf(totalItemCount));
                        ((TextView) itemRow.findViewById(R.id.row_name_textview)).setText(itemCursor.getString(nameCol));
                        TextView metalTv = itemRow.findViewById(R.id.row_metal_textview);
                        if (metalTv != null && !metalType.isEmpty()) {
                            metalTv.setText(pdfContext.getString(R.string.pdf_jewellery_fmt, metalType));
                            metalTv.setVisibility(View.VISIBLE);
                        }
                        ((TextView) itemRow.findViewById(R.id.row_qty_textview)).setText("1");
                        ((TextView) itemRow.findViewById(R.id.row_weight_textview)).setText(String.format(pdfLocale, "%.3f g", weight));
                        itemsContainer.addView(itemRow);
                    } while (itemCursor.moveToNext());
                }
            }

            // Load return items
            StringBuilder returnSummaryBuilder = new StringBuilder();
            try (Cursor returnCursor = dbHelper.getReturnItemsForBill(billId)) {
                if (returnCursor != null && returnCursor.moveToFirst()) {
                    int typeCol = returnCursor.getColumnIndexOrThrow("return_type");
                    int weightCol = returnCursor.getColumnIndexOrThrow("return_weight");
                    int deductCol = returnCursor.getColumnIndexOrThrow("return_deduct_amount");
                    do {
                        View itemRow = LayoutInflater.from(pdfContext).inflate(R.layout.pdf_bill_item_row, itemsContainer, false);
                        View rowRoot = itemRow.findViewById(R.id.row_root_layout);
                        if (rowRoot != null) {
                            rowRoot.setBackgroundColor(Color.parseColor("#FFFBEB"));
                        }
                        String rType = safeText(returnCursor.getString(typeCol));
                        double rWeight = returnCursor.getDouble(weightCol);
                        double rDeduct = returnCursor.getDouble(deductCol);
                        totalItemCount++;

                        String resolvedMetal = rType.isEmpty() ? pdfContext.getString(R.string.pdf_metal_fallback) : rType;
                        ((TextView) itemRow.findViewById(R.id.row_no_textview)).setText(String.valueOf(totalItemCount));
                        ((TextView) itemRow.findViewById(R.id.row_name_textview)).setText(pdfContext.getString(R.string.pdf_old_metal_return_fmt, resolvedMetal));
                        TextView metalTv = itemRow.findViewById(R.id.row_metal_textview);
                        if (metalTv != null) {
                            metalTv.setText(pdfContext.getString(R.string.pdf_deduction_fmt, currencyFormat.format(rDeduct)));
                            metalTv.setVisibility(View.VISIBLE);
                        }
                        TextView hsnTv = itemRow.findViewById(R.id.row_hsn_textview);
                        if (hsnTv != null) hsnTv.setText(pdfContext.getString(R.string.bill_type_badge_ret));
                        ((TextView) itemRow.findViewById(R.id.row_qty_textview)).setText("1");
                        ((TextView) itemRow.findViewById(R.id.row_weight_textview)).setText(String.format(pdfLocale, "-%.3f g", rWeight));

                        itemsContainer.addView(itemRow);

                        if (returnSummaryBuilder.length() > 0) returnSummaryBuilder.append("\n");
                        returnSummaryBuilder.append(pdfContext.getString(
                                R.string.pdf_return_summary_line_fmt,
                                resolvedMetal,
                                rWeight,
                                currencyFormat.format(rDeduct)));
                    } while (returnCursor.moveToNext());
                }
            }

            if (returnItemView != null) {
                if (returnSummaryBuilder.length() > 0) {
                    returnItemView.setText(returnSummaryBuilder.toString());
                    returnItemView.setVisibility(View.VISIBLE);
                } else {
                    returnItemView.setVisibility(View.GONE);
                }
            }

            if (totalItemsCountView != null) {
                totalItemsCountView.setText(pdfContext.getString(R.string.pdf_total_items_fmt, totalItemCount));
            }
            if (totalWeightView != null) {
                totalWeightView.setText(pdfContext.getString(R.string.pdf_total_item_wt_fmt, totalWeightGrams));
            }

        } finally {
            billCursor.close();
        }

        return createPdfFromView(context, billView, "bill_" + billId);
    }

    private static String localizePaymentMode(Context ctx, String mode) {
        String trimmed = safeText(mode);
        if (trimmed.isEmpty() || "Cash".equalsIgnoreCase(trimmed)) {
            return ctx.getString(R.string.label_cash);
        } else if ("Online / UPI".equalsIgnoreCase(trimmed) || "Online".equalsIgnoreCase(trimmed)) {
            return ctx.getString(R.string.label_online_upi);
        } else if ("Split".equalsIgnoreCase(trimmed)) {
            return ctx.getString(R.string.label_split);
        } else if ("Credit/Due".equalsIgnoreCase(trimmed) || "Debt".equalsIgnoreCase(trimmed)) {
            return ctx.getString(R.string.label_credit_due);
        }
        return trimmed;
    }

    private static String applyShopProfileToBillHeader(Context context, TextView shopName, TextView metaLine1, TextView metaLine2, TextView taglineView, TextView gstinView, android.widget.ImageView logoView) {
        SharedPreferences prefs = context.getSharedPreferences("shop_profile_prefs", Context.MODE_PRIVATE);
        String rawShopName = safeText(prefs.getString("shop_name", ""));
        String resolvedShopName = rawShopName.isEmpty() ? context.getString(R.string.app_name) : rawShopName;
        shopName.setText(resolvedShopName);

        String owner = safeText(prefs.getString("owner_name", ""));
        String phone = safeText(prefs.getString("phone", ""));
        String whatsapp = safeText(prefs.getString("whatsapp", ""));
        String address = safeText(prefs.getString("address", ""));
        String gstin = safeText(prefs.getString("gstin", ""));
        String tagline = safeText(prefs.getString("tagline", ""));
        String logoUriStr = prefs.getString("shop_logo_uri", null);

        if (logoView != null && logoUriStr != null) {
            try {
                Uri uri = Uri.parse(logoUriStr);
                Bitmap bitmap = decodeSampledLogo(context, uri, 256);

                if (bitmap != null) {
                    logoView.setImageBitmap(bitmap);
                    logoView.setVisibility(View.VISIBLE);
                } else {
                    logoView.setVisibility(View.GONE);
                }
            } catch (SecurityException se) {
                Log.e(TAG, "Permission denied for shop logo URI: " + logoUriStr, se);
                logoView.setVisibility(View.GONE);
                prefs.edit().remove("shop_logo_uri").apply();
            } catch (Exception e) {
                Log.e(TAG, "Error loading shop logo for PDF", e);
                logoView.setVisibility(View.GONE);
            }
        }

        if (metaLine1 != null) {
            ArrayList<String> line1Parts = new ArrayList<>();
            if (!owner.isEmpty()) line1Parts.add(context.getString(R.string.pdf_owner) + ": " + owner);
            if (!phone.isEmpty()) line1Parts.add(context.getString(R.string.pdf_phone) + ": " + phone);
            else if (!whatsapp.isEmpty()) line1Parts.add(context.getString(R.string.action_whatsapp) + ": " + whatsapp);

            if (!line1Parts.isEmpty()) {
                metaLine1.setText(String.join("  •  ", line1Parts));
                metaLine1.setVisibility(View.VISIBLE);
            } else {
                metaLine1.setVisibility(View.GONE);
            }
        }

        if (metaLine2 != null) {
            if (!address.isEmpty()) {
                metaLine2.setText(address);
                metaLine2.setVisibility(View.VISIBLE);
            } else {
                metaLine2.setVisibility(View.GONE);
            }
        }

        if (taglineView != null) {
            if (!tagline.isEmpty()) {
                taglineView.setText(tagline);
                taglineView.setVisibility(View.VISIBLE);
            } else {
                taglineView.setVisibility(View.GONE);
            }
        }

        if (gstinView != null) {
            if (!gstin.isEmpty()) {
                gstinView.setText("GSTIN: " + gstin);
                gstinView.setVisibility(View.VISIBLE);
            } else {
                gstinView.setVisibility(View.GONE);
            }
        }
        return resolvedShopName;
    }

    private static String convertAmountToIndianWords(double amount) {
        long rupees = Math.round(amount);
        if (rupees == 0) return "Rupees Zero Only";
        return "Rupees " + numberToWordsIndian(rupees).trim() + " Only";
    }

    private static String numberToWordsIndian(long n) {
        String[] units = {
                "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
                "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
                "Seventeen", "Eighteen", "Nineteen"
        };
        String[] tens = {
                "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
        };
        if (n < 20) return units[(int) n];
        if (n < 100) return tens[(int) (n / 10)] + (n % 10 != 0 ? " " + units[(int) (n % 10)] : "");
        if (n < 1000) return units[(int) (n / 100)] + " Hundred" + (n % 100 != 0 ? " " + numberToWordsIndian(n % 100) : "");
        if (n < 100000) return numberToWordsIndian(n / 1000) + " Thousand" + (n % 1000 != 0 ? " " + numberToWordsIndian(n % 1000) : "");
        if (n < 10000000) return numberToWordsIndian(n / 100000) + " Lakh" + (n % 100000 != 0 ? " " + numberToWordsIndian(n % 100000) : "");
        return numberToWordsIndian(n / 10000000) + " Crore" + (n % 10000000 != 0 ? " " + numberToWordsIndian(n % 10000000) : "");
    }

    private static Bitmap decodeSampledLogo(Context context, Uri uri, int maxDimPx) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            if ("file".equals(uri.getScheme()) && uri.getPath() != null) {
                BitmapFactory.decodeFile(uri.getPath(), bounds);
            } else {
                try (java.io.InputStream is = context.getContentResolver().openInputStream(uri)) {
                    if (is == null) return null;
                    BitmapFactory.decodeStream(is, null, bounds);
                }
            }
            int sample = 1;
            while (bounds.outWidth / sample > maxDimPx * 2 || bounds.outHeight / sample > maxDimPx * 2) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            if ("file".equals(uri.getScheme()) && uri.getPath() != null) {
                return BitmapFactory.decodeFile(uri.getPath(), opts);
            }
            try (java.io.InputStream is = context.getContentResolver().openInputStream(uri)) {
                return is != null ? BitmapFactory.decodeStream(is, null, opts) : null;
            }
        } catch (SecurityException se) {
            throw se;
        } catch (Exception e) {
            Log.w(TAG, "Logo downsample failed", e);
            return null;
        }
    }

    private static File createPdfFromView(Context context, View view, String filename) throws IOException {
        view.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        view.layout(0, 0, view.getMeasuredWidth(), view.getMeasuredHeight());
        Bitmap bitmap = Bitmap.createBitmap(view.getMeasuredWidth(), view.getMeasuredHeight(), Bitmap.Config.ARGB_8888);
        PdfDocument document = new PdfDocument();
        try {
            view.draw(new Canvas(bitmap));
            File pdfFile = new File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), filename + ".pdf");
            PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(bitmap.getWidth(), bitmap.getHeight(), 1).create();
            PdfDocument.Page page = document.startPage(pageInfo);
            page.getCanvas().drawBitmap(bitmap, 0, 0, null);
            document.finishPage(page);
            try (FileOutputStream os = new FileOutputStream(pdfFile)) {
                document.writeTo(os);
            }
            return pdfFile;
        } finally {
            document.close();
            if (!bitmap.isRecycled()) {
                bitmap.recycle();
            }
        }
    }

    private static String formatPdfInvoiceDate(String dateStr, Locale locale, Context ctx) {
        if (dateStr == null) return ctx.getString(R.string.label_na);
        SimpleDateFormat inputFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        SimpleDateFormat outputFormat = new SimpleDateFormat("dd MMM yyyy", locale);
        try {
            Date date = inputFormat.parse(dateStr);
            if (date != null) return outputFormat.format(date);
        } catch (ParseException ignored) {}
        return dateStr;
    }

    private static String safeText(String value) {
        return value == null ? "" : value.trim();
    }

    public static final class KhataPdfResult {
        public final File shareFile;
        public final String fileName;
        public final boolean savedToDownloads;

        public KhataPdfResult(File shareFile, String fileName, boolean savedToDownloads) {
            this.shareFile = shareFile;
            this.fileName = fileName;
            this.savedToDownloads = savedToDownloads;
        }
    }

    public static KhataPdfResult generateCustomerKhataPdf(Context context, long customerId) throws IOException {
        databaseSystem dbHelper = databaseSystem.getInstance(context);
        databaseSystem.KhataStatementData data = dbHelper.fetchCustomerKhataStatement(customerId);

        SharedPreferences settingsPrefs = context.getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE);
        String pdfLang = LocaleHelper.normalizeLanguageKey(settingsPrefs.getString("pdf_language", "English"));
        Locale pdfLocale = new Locale(LocaleHelper.getLocaleCode(pdfLang));
        android.content.res.Configuration config = new android.content.res.Configuration(context.getResources().getConfiguration());
        config.setLocale(pdfLocale);
        Context pdfContext = context.createConfigurationContext(config);

        SharedPreferences shopPrefs = context.getSharedPreferences("shop_profile_prefs", Context.MODE_PRIVATE);
        String shopName = safeText(shopPrefs.getString("shop_name", ""));
        if (shopName.isEmpty()) shopName = pdfContext.getString(R.string.app_name);
        String shopPhone = safeText(shopPrefs.getString("phone", ""));
        String shopAddress = safeText(shopPrefs.getString("address", ""));
        String shopGstin = safeText(shopPrefs.getString("gstin", ""));

        final int pageWidth = 595;
        final int pageHeight = 842;
        final int margin = 32;
        final int contentWidth = pageWidth - (margin * 2);

        PdfDocument document = new PdfDocument();
        int pageNum = 1;
        PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create());
        Canvas canvas = page.getCanvas();

        Paint navyFill = new Paint();
        navyFill.setColor(Color.parseColor("#0F1E36"));
        Paint goldFill = new Paint();
        goldFill.setColor(Color.parseColor("#D4AF37"));
        Paint lightCardFill = new Paint();
        lightCardFill.setColor(Color.parseColor("#F1F5F9"));
        Paint zebraFill = new Paint();
        zebraFill.setColor(Color.parseColor("#F8FAFC"));
        Paint tableHeaderFill = new Paint();
        tableHeaderFill.setColor(Color.parseColor("#E2E8F0"));
        Paint borderPaint = new Paint();
        borderPaint.setColor(Color.parseColor("#CBD5E1"));
        borderPaint.setStrokeWidth(1f);

        Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(Color.WHITE);
        titlePaint.setTextSize(16f);
        titlePaint.setFakeBoldText(true);

        Paint headerSubPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        headerSubPaint.setColor(Color.parseColor("#CBD5E1"));
        headerSubPaint.setTextSize(9.5f);

        Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        badgePaint.setColor(Color.parseColor("#FDE68A"));
        badgePaint.setTextSize(10.5f);
        badgePaint.setFakeBoldText(true);
        badgePaint.setTextAlign(Paint.Align.RIGHT);

        Paint bodyBoldPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bodyBoldPaint.setColor(Color.parseColor("#0F172A"));
        bodyBoldPaint.setTextSize(10f);
        bodyBoldPaint.setFakeBoldText(true);

        Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bodyPaint.setColor(Color.parseColor("#1E293B"));
        bodyPaint.setTextSize(9.5f);

        Paint mutedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mutedPaint.setColor(Color.parseColor("#64748B"));
        mutedPaint.setTextSize(8f);

        Paint numPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        numPaint.setColor(Color.parseColor("#0F172A"));
        numPaint.setTextSize(9f);
        numPaint.setTextAlign(Paint.Align.RIGHT);

        Paint numBoldPaint = new Paint(numPaint);
        numBoldPaint.setFakeBoldText(true);

        // Header banner
        canvas.drawRect(0, 0, pageWidth, 74, navyFill);
        canvas.drawRect(0, 74, pageWidth, 78, goldFill);
        canvas.drawText(shopName, margin, 28, titlePaint);

        StringBuilder shopMeta = new StringBuilder();
        if (!shopPhone.isEmpty()) shopMeta.append(pdfContext.getString(R.string.pdf_phone)).append(": ").append(shopPhone);
        if (!shopAddress.isEmpty()) {
            if (shopMeta.length() > 0) shopMeta.append("  •  ");
            shopMeta.append(truncateText(shopAddress, 48));
        }
        if (!shopGstin.isEmpty()) {
            if (shopMeta.length() > 0) shopMeta.append("  •  ");
            shopMeta.append("GSTIN: ").append(shopGstin);
        }
        canvas.drawText(shopMeta.toString(), margin, 46, headerSubPaint);

        String generatedLabel = new SimpleDateFormat("dd MMM yyyy, hh:mm a", pdfLocale).format(new Date());
        canvas.drawText(pdfContext.getString(R.string.khata_pdf_title), pageWidth - margin, 28, badgePaint);
        headerSubPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(pdfContext.getString(R.string.khata_pdf_period_fmt, generatedLabel), pageWidth - margin, 46, headerSubPaint);
        headerSubPaint.setTextAlign(Paint.Align.LEFT);

        // Customer Card
        int y = 94;
        canvas.drawRoundRect(margin, y, pageWidth - margin, y + 58, 8, 8, lightCardFill);
        canvas.drawText(pdfContext.getString(R.string.khata_pdf_customer_details), margin + 12, y + 16, mutedPaint);
        bodyBoldPaint.setTextSize(12f);
        canvas.drawText(data.customerName.isEmpty() ? pdfContext.getString(R.string.pdf_customer) : data.customerName, margin + 12, y + 33, bodyBoldPaint);
        bodyBoldPaint.setTextSize(10f);

        StringBuilder custMeta = new StringBuilder();
        if (!data.customerPhone.isEmpty()) custMeta.append(pdfContext.getString(R.string.pdf_phone)).append(": ").append(data.customerPhone);
        if (!data.customerVillage.isEmpty()) {
            if (custMeta.length() > 0) custMeta.append("  •  ");
            custMeta.append(data.customerVillage);
        }
        canvas.drawText(custMeta.toString(), margin + 12, y + 48, bodyPaint);

        Paint balBadgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        balBadgePaint.setTextSize(11f);
        balBadgePaint.setFakeBoldText(true);
        balBadgePaint.setTextAlign(Paint.Align.RIGHT);
        String closingLabel;
        if (data.currentDebt > 0.001) {
            balBadgePaint.setColor(Color.parseColor("#B91C1C"));
            closingLabel = pdfContext.getString(R.string.khata_pdf_current_due_fmt, currencyFormat.format(data.currentDebt));
        } else if (data.currentDebt < -0.001) {
            balBadgePaint.setColor(Color.parseColor("#15803D"));
            closingLabel = pdfContext.getString(R.string.khata_pdf_current_credit_fmt, currencyFormat.format(Math.abs(data.currentDebt)));
        } else {
            balBadgePaint.setColor(Color.parseColor("#0F766E"));
            closingLabel = pdfContext.getString(R.string.khata_pdf_current_settled);
        }
        canvas.drawText(closingLabel, pageWidth - margin - 12, y + 34, balBadgePaint);

        y += 74;

        // Column X coordinates
        final int colDateX = margin + 6;
        final int colPartX = margin + 78;
        final int colDebitRightX = pageWidth - margin - 166;
        final int colCreditRightX = pageWidth - margin - 88;
        final int colBalRightX = pageWidth - margin - 6;

        drawKhataTableHeader(canvas, pdfContext, margin, y, contentWidth, tableHeaderFill, bodyBoldPaint,
                colDateX, colPartX, colDebitRightX, colCreditRightX, colBalRightX);
        y += 26;

        if (data.entries.isEmpty()) {
            canvas.drawText(pdfContext.getString(R.string.khata_pdf_no_transactions), margin + 8, y + 18, bodyPaint);
            y += 32;
        } else {
            int rowIdx = 0;
            for (databaseSystem.KhataEntry entry : data.entries) {
                boolean hasSub = entry.subtitle != null && !entry.subtitle.trim().isEmpty();
                int rowHeight = hasSub ? 32 : 22;

                if (y + rowHeight > pageHeight - 72) {
                    drawKhataPageFooter(canvas, pdfContext, pageNum, pageWidth, pageHeight, margin, mutedPaint);
                    document.finishPage(page);
                    pageNum++;
                    page = document.startPage(new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create());
                    canvas = page.getCanvas();
                    y = 36;
                    drawKhataTableHeader(canvas, pdfContext, margin, y, contentWidth, tableHeaderFill, bodyBoldPaint,
                            colDateX, colPartX, colDebitRightX, colCreditRightX, colBalRightX);
                    y += 26;
                }

                if (rowIdx % 2 == 1) {
                    canvas.drawRect(margin, y, pageWidth - margin, y + rowHeight, zebraFill);
                }
                canvas.drawLine(margin, y + rowHeight, pageWidth - margin, y + rowHeight, borderPaint);

                String dateStr = formatKhataShortDate(entry.date, pdfLocale);
                String titleStr = localizeKhataTitle(pdfContext, entry.title);
                canvas.drawText(dateStr, colDateX, y + 14, bodyPaint);
                canvas.drawText(truncateText(titleStr, 34), colPartX, y + 14, bodyBoldPaint);
                if (hasSub) {
                    canvas.drawText(truncateText(entry.subtitle, 42), colPartX, y + 26, mutedPaint);
                }

                if (entry.debitAmount > 0.001) {
                    numPaint.setColor(Color.parseColor("#B91C1C"));
                    canvas.drawText(currencyFormat.format(entry.debitAmount), colDebitRightX, y + 14, numPaint);
                } else {
                    numPaint.setColor(Color.parseColor("#94A3B8"));
                    canvas.drawText("-", colDebitRightX, y + 14, numPaint);
                }

                if (entry.creditAmount > 0.001) {
                    numPaint.setColor(Color.parseColor("#15803D"));
                    canvas.drawText(currencyFormat.format(entry.creditAmount), colCreditRightX, y + 14, numPaint);
                } else {
                    numPaint.setColor(Color.parseColor("#94A3B8"));
                    canvas.drawText("-", colCreditRightX, y + 14, numPaint);
                }

                numBoldPaint.setColor(entry.runningBalance > 0.001
                        ? Color.parseColor("#B91C1C")
                        : (entry.runningBalance < -0.001 ? Color.parseColor("#15803D") : Color.parseColor("#0F172A")));
                canvas.drawText(currencyFormat.format(entry.runningBalance), colBalRightX, y + 14, numBoldPaint);

                y += rowHeight;
                rowIdx++;
            }
        }

        // Summary box
        if (y + 84 > pageHeight - 40) {
            drawKhataPageFooter(canvas, pdfContext, pageNum, pageWidth, pageHeight, margin, mutedPaint);
            document.finishPage(page);
            pageNum++;
            page = document.startPage(new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create());
            canvas = page.getCanvas();
            y = 40;
        } else {
            y += 14;
        }

        canvas.drawRoundRect(margin, y, pageWidth - margin, y + 68, 8, 8, lightCardFill);
        canvas.drawText(pdfContext.getString(R.string.khata_pdf_summary_title), margin + 12, y + 17, bodyBoldPaint);
        canvas.drawText(pdfContext.getString(R.string.khata_pdf_total_billed_fmt, currencyFormat.format(data.totalDebit)),
                margin + 12, y + 35, bodyPaint);
        canvas.drawText(pdfContext.getString(R.string.khata_pdf_total_paid_fmt, currencyFormat.format(data.totalCredit)),
                margin + 12, y + 51, bodyPaint);
        canvas.drawText(closingLabel, pageWidth - margin - 12, y + 43, balBadgePaint);

        drawKhataPageFooter(canvas, pdfContext, pageNum, pageWidth, pageHeight, margin, mutedPaint);
        document.finishPage(page);

        String safeName = data.customerName.replaceAll("[^a-zA-Z0-9]+", "_");
        if (safeName.isEmpty()) safeName = "Customer";
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String fileName = "Khata_" + safeName + "_" + stamp + ".pdf";

        File docsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
        if (docsDir == null) docsDir = context.getFilesDir();
        if (!docsDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            docsDir.mkdirs();
        }
        File shareFile = new File(docsDir, fileName);
        try (FileOutputStream fos = new FileOutputStream(shareFile)) {
            document.writeTo(fos);
        } finally {
            document.close();
        }

        boolean savedToDownloads = false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
            values.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/BillGenerator");
            Uri dlUri = null;
            try {
                dlUri = context.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (dlUri != null) {
                    try (InputStream in = new FileInputStream(shareFile);
                         OutputStream out = context.getContentResolver().openOutputStream(dlUri)) {
                        if (out != null) {
                            byte[] buf = new byte[8192];
                            int len;
                            while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
                            out.flush();
                            savedToDownloads = true;
                        }
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "Could not mirror Khata PDF to Downloads", e);
                if (dlUri != null) {
                    try { context.getContentResolver().delete(dlUri, null, null); } catch (Exception ignored) {}
                }
            }
        }

        return new KhataPdfResult(shareFile, fileName, savedToDownloads);
    }

    private static void drawKhataTableHeader(Canvas canvas, Context pdfContext, int margin, int y, int contentWidth,
                                             Paint bgPaint, Paint textPaint,
                                             int colDateX, int colPartX, int colDebitRightX, int colCreditRightX, int colBalRightX) {
        canvas.drawRect(margin, y, margin + contentWidth, y + 24, bgPaint);
        Paint leftHdr = new Paint(textPaint);
        leftHdr.setTextSize(9f);
        Paint rightHdr = new Paint(leftHdr);
        rightHdr.setTextAlign(Paint.Align.RIGHT);

        canvas.drawText(pdfContext.getString(R.string.khata_pdf_col_date), colDateX, y + 16, leftHdr);
        canvas.drawText(pdfContext.getString(R.string.khata_pdf_col_particulars), colPartX, y + 16, leftHdr);
        canvas.drawText(pdfContext.getString(R.string.khata_pdf_col_billed), colDebitRightX, y + 16, rightHdr);
        canvas.drawText(pdfContext.getString(R.string.khata_pdf_col_paid), colCreditRightX, y + 16, rightHdr);
        canvas.drawText(pdfContext.getString(R.string.khata_pdf_col_balance), colBalRightX, y + 16, rightHdr);
    }

    private static void drawKhataPageFooter(Canvas canvas, Context pdfContext, int pageNum,
                                            int pageWidth, int pageHeight, int margin, Paint mutedPaint) {
        Paint footerPaint = new Paint(mutedPaint);
        footerPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(pdfContext.getString(R.string.khata_pdf_page_fmt, pageNum), pageWidth - margin, pageHeight - 18, footerPaint);
    }

    private static String localizeKhataTitle(Context ctx, String rawTitle) {
        if ("OPENING_BALANCE".equals(rawTitle)) {
            return ctx.getString(R.string.khata_pdf_opening_balance);
        }
        return rawTitle == null ? "" : rawTitle;
    }

    private static String formatKhataShortDate(String rawDate, Locale locale) {
        if (rawDate == null || rawDate.trim().isEmpty()) return "-";
        SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        SimpleDateFormat out = new SimpleDateFormat("dd MMM yy", locale);
        try {
            Date d = in.parse(rawDate.trim());
            if (d != null) return out.format(d);
        } catch (ParseException ignored) {}
        return rawDate.length() >= 10 ? rawDate.substring(0, 10) : rawDate;
    }

    private static String truncateText(String s, int maxLen) {
        if (s == null) return "";
        String t = s.trim();
        return t.length() <= maxLen ? t : t.substring(0, maxLen - 1) + "…";
    }
}
