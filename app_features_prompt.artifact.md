# Bill Generator App - Absolute Technical & Feature Specification

This exhaustive document details every module, workflow, and technical component of the **Bill Generator** application, serving as a complete engineering reference.

---

## 1. Professional Billing Ecosystem
The app balances high-speed retail operations with strict financial and tax integrity.

### A. Dual-Mode Invoicing Engine
*   **Tax Invoice (GST)**:
    *   **Algorithm**: Automatically splits `total_amount` into `Taxable Value` (Base Price) and `GST Amount` (CGST + SGST) using the formula: `Base = Total / (1 + (GST_Rate / 100))`.
    *   **Calculation Precision**: Double-precision floating point for base and tax components to ensure ₹0.01 accuracy.
    *   **Identifiers**: Prefixes IDs with `INV-` (e.g., `INV-00125`).
    *   **UI Components**: Dynamically shows/hides the `gst_layout` in PDF/Print based on the `bill_type` column.
*   **Estimate Bill (Non-GST)**:
    *   **Logic**: No tax calculation; `Billed Amount` equals the sum of item values.
    *   **Identifiers**: Prefixes IDs with `EST-` (e.g., `EST-00125`).
*   **Manual Override**: A secondary `EditText` allow users to "Round-off" the bill. A calculated total of ₹5,002 can be manually overridden to ₹5,000 for customer satisfaction, while the database preserves both `billed_amount` (original) and `total_amount` (final).

### B. Intelligent Billing Workflows
*   **Hybrid Item Entry**:
    *   **GMS ML Kit Barcode Scanning**: Uses `GmsBarcodeScanner` with high-performance edge detection. On successful scan, it performs a `db.query` on the `items` table to retrieve weight and type.
    *   **Autocomplete Search**: `nameEditText` and `phoneEditText` use a custom `MultiCustomerAdapter` that filters `CustomerSuggestion` objects in real-time using a background `Filter` thread.
*   **Bill Drafts (JSON Serialization)**:
    *   **Process**: When a bill is "Parked," the `ArrayList<SelectedItem>` is converted to a **JSON String** using `Gson`.
    *   **Persistence**: Stored in the `bill_drafts` table along with the customer's name.
    *   **Resume Logic**: Upon selection, the JSON is deserialized, repopulating the `RecyclerView` and customer fields precisely.
*   **Model Structure**:
    *   **`SelectedItem`**: `int id`, `String name`, `double weight`, `String type`.
    *   **`ReturnItem`**: `String type`, `double weight`, `double deductAmount`.

---

## 2. Inventory & Stock Lifecycle
### A. Stock Management (3-Decimal Precision)
*   **Data Integrity**: All weights are stored as `REAL` in SQLite and formatted to 3 decimal places (e.g., `12.550 g`) using `String.format(Locale.getDefault(), "%.3f g", weight)` to ensure precious metal weighing accuracy.
*   **Locking Mechanism**: The `is_sold` column (Integer 0/1) acts as a safety latch. Once an item ID is associated with a saved `bill_id`, `updateItemSoldStatus(id, true)` is triggered, hiding it from search but preserving historical reports.

### B. Procurement & Sourcing
*   **Supplier CRM**: A module to track jewelry suppliers, including specialized specialization tags (e.g., "Wholesale Gold").
*   **Purchase Ledger**: Links incoming stock to `suppliers` table via `supplier_id` (FK), allowing tracking of supplier turnover and quality.

---

## 3. Financial Ledger & Debt Recovery
### A. The "Debt History" Timeline
*   **Audit Trail**: Every customer has a `debt_updates` log. When a bill is saved with a `debt_amount > 0`, a row is inserted with `change_amount`, `resulting_balance`, and a system-generated `note`.
*   **Manual Payments**: Users record partial debt payments via `DebtHistoryActivity`, which creates a `debt_payments` entry and reduces the customer's total `debt` in the CRM using an `UPDATE` query.

### B. Automated Debt Reminders (WorkManager)
*   **Background Worker**: `DebtReminderWorker` runs daily at 9:00 AM using `PeriodicWorkRequest`.
*   **Core Query**:
    ```sql
    SELECT b.id AS bill_id, c.id AS customer_id, c.name, c.phone, b.debt_amount
    FROM bills b JOIN customer c ON b.customer_id = c.id
    WHERE b.debt_amount > 0 AND b.debt_due_date = ?
    ```
*   **Logic**:
    1. Checks `notification_history` to prevent duplicate alerts for the same bill.
    2. Triggers a `NotificationCompat` with high priority.
    3. **WhatsApp Deep-Link**: Pre-fills a message via `https://api.whatsapp.com/send?phone=[PHONE]&text=[ENCODED_MESSAGE]`.

---

## 4. Document Engine & Printing Pipeline
### A. Multi-Lingual PDF Rendering
*   **Context Wrapping**: Uses `LocaleHelper` to wrap the `Context` with the selected language (English/Hindi/Gujarati) using `Context.createConfigurationContext(config)`.
*   **Pixel-Perfect Canvas**: Renders layout XMLs (`professional_bill_layout.xml`) to a `PdfDocument.Page` using the `View.draw(Canvas)` method.

### B. Thermal Printing (The Bitmap Pipeline)
*   **Width Optimization**: Forced layout width of **384px** (standard for 58mm thermal printers).
*   **ESC/POS Bit-Image Command**:
    *   Command: `GS v 0` (`1D 76 30 00`).
    *   **Grayscale Conversion Algorithm**:
        1. Bitmaps are iterated pixel-by-pixel.
        2. Luminance calculation: `(Red + Green + Blue) / 3`.
        3. Thresholding: If luminance < 128, the bit is set to `1` (Black), else `0` (White).
        4. Bits are packed into bytes (8 bits per byte) and streamed to the Bluetooth socket.

---

## 5. Security & Privacy
*   **Biometric Vault**: `BiometricPrompt` with `DeviceCredential` fallback. It manages session-level authentication via `isAuthenticatedForSession` to prevent intrusive prompts during active use.
*   **Screenshot & Screen Recording Protection**: Centralized security mechanism (`ScreenSecurityHelper`) applied to all Activities and Dialogs using `WindowManager.LayoutParams.FLAG_SECURE`. Utilizes Android 14+ `ScreenCaptureCallback` and Android 15+ `ScreenRecordingCallback` to display debounced Toast warnings when capture attempts are detected, ensuring complete data privacy for shop operations.
*   **Privacy Mode**: A `SharedPreferences` toggle. When active, `DashboardFragment` applies a masking transformation (replacing text with `****`) for all currency `TextView` elements.
*   **Offline Philosophy**: Zero network dependencies. All data (SQLite), images (internal storage), and configurations are stored locally on the device.

---

## 6. Comprehensive Technical Stack
### A. Database Schema (14 Relational Tables - Primary Columns)
1.  **`items`**: `id` (PK), `name`, `weight`, `type`, `barcode`, `is_sold`.
2.  **`customer`**: `id` (PK), `name`, `phone` (Unique), `village`, `debt`, `customer_photo`.
3.  **`bills`**: `id` (PK), `customer_id` (FK), `calc_gold_rate`, `calc_silver_rate`, `total_amount`, `billed_amount`, `paid_amount`, `gst_percent`, `payment_mode`, `payment_details`, `bill_date`, `return_item_type`, `return_item_weight`, `return_item_deduct_amount`, `debt_due_date`, `debt_amount`, `pdc_date`, `bill_type`.
4.  **`bill_items`**: `id` (PK), `bill_id` (FK), `item_id` (FK).
5.  **`bill_return_items`**: `id` (PK), `bill_id` (FK), `return_type`, `return_weight`, `return_deduct_amount`.
6.  **`notification_history`**: `id` (PK), `bill_id`, `customer_name`, `message`, `notification_type`, `notified_date`, `created_at`.
7.  **`debt_updates`**: `id` (PK), `customer_id` (FK), `bill_id`, `change_amount`, `resulting_balance`, `billed_amount`, `paid_amount`, `due_date`, `note`, `created_at`.
8.  **`suppliers`**: `id` (PK), `name`, `phone`, `address`.
9.  **`purchase_bills`**: `id` (PK), `supplier_id` (FK), `total_amount`, `purchase_date`, `payment_details`.
10. **`expenses`**: `id` (PK), `title`, `amount`, `category`, `date`, `created_at`.
11. **`bill_drafts`**: `id` (PK), `customer_name`, `draft_data` (JSON), `created_at`.
12. **`workers`**: `id` (PK), `name`, `phone`, `gold_balance`, `silver_balance`.
13. **`worker_logs`**: `id` (PK), `worker_id` (FK), `type`, `metal_type`, `weight`, `note`, `created_at`.
14. **`debt_payments`**: `id` (PK), `debt_id` (FK), `amount_paid`, `payment_date`.

### B. Specialized Algorithms
*   **Indian Currency Formatting**: Custom logic in `CurrencyUtils` to handle commas after 3 digits and then every 2 digits (e.g., `12,34,567`).
    ```java
    if (n > 3) sb.insert(n - 3, ",");
    int pos = n - 3;
    while (pos > 2) { pos -= 2; sb.insert(pos, ","); }
    ```
*   **UPI QR Generation**: Dynamic encoding of `upi://pay?pa=[VPA]&pn=[NAME]&am=[AMOUNT]&cu=INR&tn=[NOTE]` using Zxing's `MultiFormatWriter`.
