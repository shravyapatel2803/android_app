package com.example.billgenerator.database;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.Build;
import android.util.Log;

import com.example.billgenerator.models.Item;
import com.example.billgenerator.models.ReturnItem;
import com.example.billgenerator.models.SelectedItem;
import com.example.billgenerator.utils.BarcodeUtils;
import com.example.billgenerator.utils.CustomerDuplicateFinder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import android.text.TextUtils;

import androidx.annotation.RequiresApi;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class databaseSystem extends SQLiteOpenHelper {

    public static final ExecutorService databaseExecutor = Executors.newFixedThreadPool(4);
    private static final List<WeakReference<databaseSystem>> TRACKED_INSTANCES = new ArrayList<>();
    private static volatile databaseSystem instance;
    private static final String DATABASE_NAME = "my_database.db";
    private static final int DATABASE_VERSION = 21;

    public static String getDatabaseNamePublic() {
        return DATABASE_NAME;
    }

    private static final String TABLE_ITEMS = "items";
    private static final String TABLE_CUSTOMERS = "customer";
    private static final String TABLE_BILLS = "bills";
    private static final String TABLE_BILL_ITEMS = "bill_items";
    private static final String TABLE_BILL_RETURN_ITEMS = "bill_return_items";
    private static final String TABLE_NOTIFICATION_HISTORY = "notification_history";
    private static final String TABLE_DEBT_UPDATES = "debt_updates";
    private static final String TABLE_SUPPLIERS = "suppliers";
    private static final String TABLE_PURCHASE_BILLS = "purchase_bills";
    private static final String TABLE_SUPPLIER_LEDGER = "supplier_ledger";
    private static final String TABLE_EXPENSES = "expenses";
    private static final String TABLE_BILL_DRAFTS = "bill_drafts";
    private static final String TABLE_WORKERS = "workers";
    private static final String TABLE_WORKER_LOGS = "worker_logs";
    private static final String TABLE_DEBT_PAYMENTS = "debt_payments";
    private static final String TABLE_CUSTOM_ORDERS = "custom_orders";
    private static final String TABLE_GOLD_SCHEMES = "gold_schemes";
    private static final String TABLE_SCHEME_INSTALLMENTS = "scheme_installments";
    private static final String TABLE_RECYCLE_BIN = "recycle_bin";

    private static final String COLUMN_ID = "id";
    private static final String COLUMN_NAME = "name";

    private static final String COLUMN_WEIGHT = "weight";
    private static final String COLUMN_TYPE = "type";
    private static final String COLUMN_IS_SOLD = "is_sold";
    private static final String COLUMN_BARCODE = "barcode";

    private static final String COLUMN_PHONE = "phone";
    private static final String COLUMN_VILLAGE = "village";
    private static final String COLUMN_DEBT = "debt";

    private static final String COLUMN_CUSTOMER_ID = "customer_id";
    private static final String COLUMN_CALCULATED_GOLD_RATE = "calc_gold_rate";
    private static final String COLUMN_CALCULATED_SILVER_RATE = "calc_silver_rate";
    private static final String COLUMN_TOTAL_AMOUNT = "total_amount";
    private static final String COLUMN_BILLED_AMOUNT = "billed_amount";
    private static final String COLUMN_PAID_AMOUNT = "paid_amount";
    private static final String COLUMN_BILL_DATE = "bill_date";
    private static final String COLUMN_GST_PERCENT = "gst_percent";
    private static final String COLUMN_PAYMENT_MODE = "payment_mode";
    private static final String COLUMN_PAYMENT_DETAILS = "payment_details";
    private static final String COLUMN_RETURN_ITEM_TYPE = "return_item_type";
    private static final String COLUMN_RETURN_ITEM_WEIGHT = "return_item_weight";
    private static final String COLUMN_RETURN_ITEM_DEDUCT_AMOUNT = "return_item_deduct_amount";
    private static final String COLUMN_DEBT_DUE_DATE = "debt_due_date";
    private static final String COLUMN_DEBT_AMOUNT = "debt_amount";
    private static final String COLUMN_PDC_DATE = "pdc_date";
    private static final String COLUMN_CUSTOMER_PHOTO = "customer_photo";
    private static final String COLUMN_BILL_TYPE = "bill_type";
    private static final String COLUMN_BILL_IS_ARCHIVED = "is_archived";

    private static final String COLUMN_RB_ENTITY_TYPE = "entity_type";
    private static final String COLUMN_RB_ENTITY_ID = "entity_id";
    private static final String COLUMN_RB_TITLE = "title";
    private static final String COLUMN_RB_SUBTITLE = "subtitle";
    private static final String COLUMN_RB_PAYLOAD_JSON = "payload_json";
    private static final String COLUMN_RB_DELETED_AT = "deleted_at";

    private static final String COLUMN_BILL_ID = "bill_id";
    private static final String COLUMN_ITEM_ID = "item_id";

    private static final String COLUMN_RETURN_TYPE = "return_type";
    private static final String COLUMN_RETURN_WEIGHT = "return_weight";
    private static final String COLUMN_RETURN_DEDUCT_AMOUNT = "return_deduct_amount";

    private static final String COLUMN_NOTIFICATION_TYPE = "notification_type";
    private static final String COLUMN_NOTIFICATION_MESSAGE = "message";
    private static final String COLUMN_NOTIFICATION_CUSTOMER_NAME = "customer_name";
    private static final String COLUMN_NOTIFICATION_NOTIFIED_DATE = "notified_date";
    private static final String COLUMN_NOTIFICATION_CREATED_AT = "created_at";

    private static final String COLUMN_DEBT_UPDATE_BILL_ID = "bill_id";
    private static final String COLUMN_DEBT_UPDATE_CHANGE_AMOUNT = "change_amount";
    private static final String COLUMN_DEBT_UPDATE_RESULTING_BALANCE = "resulting_balance";
    private static final String COLUMN_DEBT_UPDATE_BILLED_AMOUNT = "billed_amount";
    private static final String COLUMN_DEBT_UPDATE_PAID_AMOUNT = "paid_amount";
    private static final String COLUMN_DEBT_UPDATE_DUE_DATE = "due_date";
    private static final String COLUMN_DEBT_UPDATE_NOTE = "note";
    private static final String COLUMN_DEBT_UPDATE_CREATED_AT = "created_at";

    // Supplier Table Columns
    private static final String COLUMN_SUPPLIER_ADDRESS = "address";
    private static final String COLUMN_SUPPLIER_CASH_BALANCE = "cash_balance";
    private static final String COLUMN_SUPPLIER_GOLD_BALANCE = "gold_balance_g";
    private static final String COLUMN_SUPPLIER_SILVER_BALANCE = "silver_balance_g";

    // Purchase Bill Columns
    private static final String COLUMN_SUPPLIER_ID = "supplier_id";
    private static final String COLUMN_PURCHASE_DATE = "purchase_date";
    private static final String COLUMN_PURCHASE_FINE_GOLD = "fine_gold_g";
    private static final String COLUMN_PURCHASE_FINE_SILVER = "fine_silver_g";

    // Supplier Ledger Columns
    private static final String COLUMN_SL_ENTRY_TYPE = "entry_type";
    private static final String COLUMN_SL_CASH_CHANGE = "cash_change";
    private static final String COLUMN_SL_GOLD_CHANGE = "gold_change_g";
    private static final String COLUMN_SL_SILVER_CHANGE = "silver_change_g";
    private static final String COLUMN_SL_RESULTING_CASH = "resulting_cash";
    private static final String COLUMN_SL_RESULTING_GOLD = "resulting_gold_g";
    private static final String COLUMN_SL_RESULTING_SILVER = "resulting_silver_g";
    private static final String COLUMN_SL_NOTE = "note";
    private static final String COLUMN_SL_CREATED_AT = "created_at";

    // Expense Columns
    private static final String COLUMN_EXPENSE_TITLE = "title";
    private static final String COLUMN_EXPENSE_AMOUNT = "amount";
    private static final String COLUMN_EXPENSE_CATEGORY = "category";
    private static final String COLUMN_EXPENSE_DATE = "date";
    private static final String COLUMN_EXPENSE_CREATED_AT = "created_at";

    // Bill Draft Columns
    private static final String COLUMN_DRAFT_CUSTOMER_NAME = "customer_name";
    private static final String COLUMN_DRAFT_JSON_DATA = "draft_data";
    private static final String COLUMN_DRAFT_CREATED_AT = "created_at";

    // Worker Columns
    private static final String COLUMN_WORKER_PHONE = "phone";
    private static final String COLUMN_WORKER_BALANCE_GOLD = "gold_balance";
    private static final String COLUMN_WORKER_BALANCE_SILVER = "silver_balance";

    // Worker Log Columns
    private static final String COLUMN_LOG_WORKER_ID = "worker_id";
    private static final String COLUMN_LOG_TYPE = "type"; // "GIVEN", "RECEIVED", "LOSS"
    private static final String COLUMN_LOG_METAL_TYPE = "metal_type"; // "GOLD", "SILVER"
    private static final String COLUMN_LOG_WEIGHT = "weight";
    private static final String COLUMN_LOG_NOTE = "note";
    private static final String COLUMN_LOG_CREATED_AT = "created_at";

    // Debt Payment Columns
    private static final String COLUMN_PAYMENT_DEBT_ID = "debt_id";
    private static final String COLUMN_PAYMENT_AMOUNT_PAID = "amount_paid";
    private static final String COLUMN_PAYMENT_DATE = "payment_date";

    // Custom Orders Columns
    private static final String COLUMN_ORDER_CUSTOMER_NAME = "customer_name";
    private static final String COLUMN_ORDER_CUSTOMER_PHONE = "customer_phone";
    private static final String COLUMN_ORDER_CUSTOMER_VILLAGE = "customer_village";
    private static final String COLUMN_ORDER_ITEM_TITLE = "item_title";
    private static final String COLUMN_ORDER_METAL_TYPE = "metal_type";
    private static final String COLUMN_ORDER_PURITY = "purity";
    private static final String COLUMN_ORDER_TARGET_WEIGHT = "target_weight";
    private static final String COLUMN_ORDER_LOCKED_RATE = "locked_rate";
    private static final String COLUMN_ORDER_ESTIMATED_TOTAL = "estimated_total";
    private static final String COLUMN_ORDER_ADVANCE_PAID = "advance_paid";
    private static final String COLUMN_ORDER_DUE_DATE = "due_date";
    private static final String COLUMN_ORDER_ASSIGNED_KARIGAR = "assigned_karigar";
    private static final String COLUMN_ORDER_STATUS = "status";
    private static final String COLUMN_ORDER_NOTES = "notes";
    private static final String COLUMN_ORDER_CREATED_AT = "created_at";

    // Gold Savings / Bhisi Scheme Columns
    private static final String COLUMN_SCHEME_NAME = "scheme_name";
    private static final String COLUMN_SCHEME_MONTHLY_AMOUNT = "monthly_amount";
    private static final String COLUMN_SCHEME_TOTAL_MONTHS = "total_months";
    private static final String COLUMN_SCHEME_BONUS_AMOUNT = "bonus_amount";
    private static final String COLUMN_SCHEME_PAID_MONTHS = "paid_months";
    private static final String COLUMN_SCHEME_TOTAL_PAID = "total_paid";
    private static final String COLUMN_SCHEME_START_DATE = "start_date";
    private static final String COLUMN_SCHEME_NEXT_DUE_DATE = "next_due_date";
    private static final String COLUMN_SCHEME_STATUS = "status";
    private static final String COLUMN_SCHEME_NOTES = "notes";

    // Scheme Installment Columns
    private static final String COLUMN_INST_SCHEME_ID = "scheme_id";
    private static final String COLUMN_INST_MONTH_NO = "month_no";
    private static final String COLUMN_INST_AMOUNT = "amount";
    private static final String COLUMN_INST_PAID_DATE = "paid_date";
    private static final String COLUMN_INST_NOTE = "note";

    public static databaseSystem getInstance(Context context) {
        if (instance == null) {
            synchronized (databaseSystem.class) {
                if (instance == null) {
                    instance = new databaseSystem(context.getApplicationContext(), true);
                }
            }
        }
        return instance;
    }

    public databaseSystem(Context context) {
        this(context.getApplicationContext(), true);
    }

    private databaseSystem(Context context, boolean trackInstance) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
        if (trackInstance) {
            synchronized (TRACKED_INSTANCES) {
                Iterator<WeakReference<databaseSystem>> it = TRACKED_INSTANCES.iterator();
                while (it.hasNext()) {
                    if (it.next().get() == null) {
                        it.remove();
                    }
                }
                TRACKED_INSTANCES.add(new WeakReference<>(this));
            }
        }
    }

    public static void closeAllTrackedInstances() {
        synchronized (databaseSystem.class) {
            instance = null;
        }
        synchronized (TRACKED_INSTANCES) {
            Iterator<WeakReference<databaseSystem>> it = TRACKED_INSTANCES.iterator();
            while (it.hasNext()) {
                databaseSystem helper = it.next().get();
                if (helper == null) {
                    it.remove();
                } else {
                    try {
                        helper.close();
                    } catch (Exception e) {
                        Log.w("Database", "Ignoring error closing tracked helper", e);
                    }
                }
            }
        }
    }

    public static boolean prepareStandaloneBackupForRestore(Context context, File stagedFile) {
        if (stagedFile == null || !stagedFile.exists() || stagedFile.length() < 100) {
            return false;
        }
        byte[] header = new byte[16];
        try (FileInputStream fis = new FileInputStream(stagedFile)) {
            if (fis.read(header) != 16) return false;
            String magic = new String(header, StandardCharsets.US_ASCII);
            if (!"SQLite format 3\u0000".equals(magic)) return false;
        } catch (IOException e) {
            return false;
        }

        try (SQLiteDatabase db = SQLiteDatabase.openDatabase(
                stagedFile.getAbsolutePath(), null, SQLiteDatabase.OPEN_READWRITE)) {
            try (Cursor jm = db.rawQuery("PRAGMA journal_mode=DELETE", null)) {
                jm.moveToFirst();
            } catch (Exception ignored) {}

            try (Cursor c = db.rawQuery("PRAGMA quick_check", null)) {
                if (!c.moveToFirst() || !"ok".equalsIgnoreCase(c.getString(0))) {
                    return false;
                }
            }
            try (Cursor t = db.rawQuery(
                    "SELECT COUNT(1) FROM sqlite_master WHERE type='table' AND name IN ('customer', 'bills', 'items')",
                    null)) {
                if (!t.moveToFirst() || t.getInt(0) <= 0) {
                    return false;
                }
            }

            int oldVersion = db.getVersion();
            try (databaseSystem schemaHelper = new databaseSystem(context.getApplicationContext(), false)) {
                db.beginTransaction();
                try {
                    if (oldVersion < DATABASE_VERSION) {
                        schemaHelper.onUpgrade(db, oldVersion, DATABASE_VERSION);
                    } else {
                        schemaHelper.ensureSchemaIntegrity(db);
                    }
                    db.setVersion(DATABASE_VERSION);
                    db.setTransactionSuccessful();
                } finally {
                    db.endTransaction();
                }
            }
            return true;
        } catch (Exception e) {
            Log.e("Database", "Failed preparing backup file for restore", e);
            return false;
        } finally {
            for (String suffix : new String[]{"-wal", "-shm", "-journal"}) {
                File sidecar = new File(stagedFile.getAbsolutePath() + suffix);
                if (sidecar.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    sidecar.delete();
                }
            }
        }
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(true);
        db.enableWriteAheadLogging();
    }

    public void checkpointWal() {
        try {
            SQLiteDatabase db = getWritableDatabase();
            try (Cursor c = db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null)) {
                if (c != null) {
                    c.moveToFirst();
                }
            }
        } catch (Exception e) {
            Log.w("Database", "WAL checkpoint failed", e);
        }
    }

    private boolean columnExists(SQLiteDatabase db, String tableName, String columnName) {
        try (Cursor c = db.rawQuery("PRAGMA table_info(" + tableName + ")", null)) {
            int nameIdx = c.getColumnIndex("name");
            while (c.moveToNext()) {
                if (nameIdx != -1 && columnName.equalsIgnoreCase(c.getString(nameIdx))) {
                    return true;
                }
            }
        } catch (Exception e) {
            Log.w("Database", "Failed checking column " + columnName + " on " + tableName, e);
        }
        return false;
    }

    private void addColumnIfMissing(SQLiteDatabase db, String tableName, String columnName, String columnDef) {
        if (!columnExists(db, tableName, columnName)) {
            db.execSQL("ALTER TABLE " + tableName + " ADD COLUMN " + columnName + " " + columnDef);
        }
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        Log.i("Database", "Creating new database schema version " + DATABASE_VERSION);
        String CREATE_ITEMS_TABLE = "CREATE TABLE " + TABLE_ITEMS + "("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COLUMN_NAME + " TEXT,"
                + COLUMN_WEIGHT + " REAL,"
                + COLUMN_TYPE + " TEXT,"
                + COLUMN_BARCODE + " TEXT,"
                + COLUMN_IS_SOLD + " INTEGER DEFAULT 0" + ")";
        db.execSQL(CREATE_ITEMS_TABLE);

        String CREATE_CUSTOMERS_TABLE = "CREATE TABLE " + TABLE_CUSTOMERS + "("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COLUMN_NAME + " TEXT,"
                + COLUMN_PHONE + " TEXT UNIQUE,"
                + COLUMN_VILLAGE + " TEXT,"
                + COLUMN_DEBT + " REAL DEFAULT 0.0,"
                + COLUMN_CUSTOMER_PHOTO + " TEXT" + ")";
        db.execSQL(CREATE_CUSTOMERS_TABLE);

        String CREATE_BILLS_TABLE = "CREATE TABLE " + TABLE_BILLS + "("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COLUMN_CUSTOMER_ID + " INTEGER,"
                + COLUMN_CALCULATED_GOLD_RATE + " REAL DEFAULT 0.0,"
                + COLUMN_CALCULATED_SILVER_RATE + " REAL DEFAULT 0.0,"
                + COLUMN_TOTAL_AMOUNT + " REAL,"
                + COLUMN_BILLED_AMOUNT + " REAL DEFAULT 0.0,"
                + COLUMN_PAID_AMOUNT + " REAL DEFAULT 0.0,"
                + COLUMN_GST_PERCENT + " REAL DEFAULT 0.0,"
                + COLUMN_PAYMENT_MODE + " TEXT,"
                + COLUMN_PAYMENT_DETAILS + " TEXT,"
                + COLUMN_BILL_DATE + " DATETIME DEFAULT CURRENT_TIMESTAMP,"
                + COLUMN_RETURN_ITEM_TYPE + " TEXT,"
                + COLUMN_RETURN_ITEM_WEIGHT + " REAL,"
                + COLUMN_RETURN_ITEM_DEDUCT_AMOUNT + " REAL,"
            + COLUMN_DEBT_DUE_DATE + " TEXT,"
            + COLUMN_DEBT_AMOUNT + " REAL DEFAULT 0.0,"
            + COLUMN_PDC_DATE + " TEXT,"
            + COLUMN_BILL_TYPE + " TEXT DEFAULT 'Estimate',"
            + COLUMN_BILL_IS_ARCHIVED + " INTEGER DEFAULT 0,"
                + "FOREIGN KEY(" + COLUMN_CUSTOMER_ID + ") REFERENCES " + TABLE_CUSTOMERS + "(" + COLUMN_ID + "))";
        db.execSQL(CREATE_BILLS_TABLE);
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_bills_archived ON " + TABLE_BILLS + "(" + COLUMN_BILL_IS_ARCHIVED + ")");

        String CREATE_BILL_ITEMS_TABLE = "CREATE TABLE " + TABLE_BILL_ITEMS + "("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COLUMN_BILL_ID + " INTEGER,"
                + COLUMN_ITEM_ID + " INTEGER,"
                + "FOREIGN KEY(" + COLUMN_BILL_ID + ") REFERENCES " + TABLE_BILLS + "(" + COLUMN_ID + "),"
                + "FOREIGN KEY(" + COLUMN_ITEM_ID + ") REFERENCES " + TABLE_ITEMS + "(" + COLUMN_ID + "))";
        db.execSQL(CREATE_BILL_ITEMS_TABLE);

        String CREATE_NOTIFICATION_HISTORY_TABLE = "CREATE TABLE " + TABLE_NOTIFICATION_HISTORY + "("
            + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
            + COLUMN_BILL_ID + " INTEGER,"
            + COLUMN_NOTIFICATION_CUSTOMER_NAME + " TEXT,"
            + COLUMN_NOTIFICATION_MESSAGE + " TEXT,"
            + COLUMN_NOTIFICATION_TYPE + " TEXT,"
            + COLUMN_NOTIFICATION_NOTIFIED_DATE + " TEXT,"
            + COLUMN_NOTIFICATION_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP)";
        db.execSQL(CREATE_NOTIFICATION_HISTORY_TABLE);

        String CREATE_DEBT_UPDATES_TABLE = "CREATE TABLE " + TABLE_DEBT_UPDATES + "("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COLUMN_CUSTOMER_ID + " INTEGER NOT NULL,"
                + COLUMN_DEBT_UPDATE_BILL_ID + " INTEGER,"
                + COLUMN_DEBT_UPDATE_CHANGE_AMOUNT + " REAL NOT NULL,"
                + COLUMN_DEBT_UPDATE_RESULTING_BALANCE + " REAL NOT NULL,"
                + COLUMN_DEBT_UPDATE_BILLED_AMOUNT + " REAL DEFAULT 0.0,"
                + COLUMN_DEBT_UPDATE_PAID_AMOUNT + " REAL DEFAULT 0.0,"
                + COLUMN_DEBT_UPDATE_DUE_DATE + " TEXT,"
                + COLUMN_DEBT_UPDATE_NOTE + " TEXT,"
                + COLUMN_DEBT_UPDATE_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP,"
                + "FOREIGN KEY(" + COLUMN_CUSTOMER_ID + ") REFERENCES " + TABLE_CUSTOMERS + "(" + COLUMN_ID + "))";
        db.execSQL(CREATE_DEBT_UPDATES_TABLE);

        String CREATE_BILL_RETURN_ITEMS_TABLE = "CREATE TABLE " + TABLE_BILL_RETURN_ITEMS + "("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COLUMN_BILL_ID + " INTEGER,"
                + COLUMN_RETURN_TYPE + " TEXT,"
                + COLUMN_RETURN_WEIGHT + " REAL,"
                + COLUMN_RETURN_DEDUCT_AMOUNT + " REAL,"
                + "FOREIGN KEY(" + COLUMN_BILL_ID + ") REFERENCES " + TABLE_BILLS + "(" + COLUMN_ID + "))";
        db.execSQL(CREATE_BILL_RETURN_ITEMS_TABLE);

        String CREATE_SUPPLIERS_TABLE = "CREATE TABLE " + TABLE_SUPPLIERS + "("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COLUMN_NAME + " TEXT,"
                + COLUMN_PHONE + " TEXT,"
                + COLUMN_SUPPLIER_ADDRESS + " TEXT,"
                + COLUMN_SUPPLIER_CASH_BALANCE + " REAL DEFAULT 0.0,"
                + COLUMN_SUPPLIER_GOLD_BALANCE + " REAL DEFAULT 0.0,"
                + COLUMN_SUPPLIER_SILVER_BALANCE + " REAL DEFAULT 0.0)";
        db.execSQL(CREATE_SUPPLIERS_TABLE);

        String CREATE_PURCHASE_BILLS_TABLE = "CREATE TABLE " + TABLE_PURCHASE_BILLS + "("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COLUMN_SUPPLIER_ID + " INTEGER,"
                + COLUMN_TOTAL_AMOUNT + " REAL,"
                + COLUMN_PAID_AMOUNT + " REAL DEFAULT 0.0,"
                + COLUMN_PURCHASE_FINE_GOLD + " REAL DEFAULT 0.0,"
                + COLUMN_PURCHASE_FINE_SILVER + " REAL DEFAULT 0.0,"
                + COLUMN_PURCHASE_DATE + " DATETIME DEFAULT CURRENT_TIMESTAMP,"
                + COLUMN_PAYMENT_DETAILS + " TEXT,"
                + "FOREIGN KEY(" + COLUMN_SUPPLIER_ID + ") REFERENCES " + TABLE_SUPPLIERS + "(" + COLUMN_ID + "))";
        db.execSQL(CREATE_PURCHASE_BILLS_TABLE);

        String CREATE_SUPPLIER_LEDGER_TABLE = "CREATE TABLE IF NOT EXISTS " + TABLE_SUPPLIER_LEDGER + "("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COLUMN_SUPPLIER_ID + " INTEGER NOT NULL,"
                + COLUMN_SL_ENTRY_TYPE + " TEXT NOT NULL,"
                + COLUMN_TOTAL_AMOUNT + " REAL DEFAULT 0.0,"
                + COLUMN_PAID_AMOUNT + " REAL DEFAULT 0.0,"
                + COLUMN_SL_CASH_CHANGE + " REAL DEFAULT 0.0,"
                + COLUMN_SL_GOLD_CHANGE + " REAL DEFAULT 0.0,"
                + COLUMN_SL_SILVER_CHANGE + " REAL DEFAULT 0.0,"
                + COLUMN_SL_RESULTING_CASH + " REAL DEFAULT 0.0,"
                + COLUMN_SL_RESULTING_GOLD + " REAL DEFAULT 0.0,"
                + COLUMN_SL_RESULTING_SILVER + " REAL DEFAULT 0.0,"
                + COLUMN_SL_NOTE + " TEXT,"
                + COLUMN_SL_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP,"
                + "FOREIGN KEY(" + COLUMN_SUPPLIER_ID + ") REFERENCES " + TABLE_SUPPLIERS + "(" + COLUMN_ID + ") ON DELETE CASCADE)";
        db.execSQL(CREATE_SUPPLIER_LEDGER_TABLE);

        String CREATE_EXPENSES_TABLE = "CREATE TABLE " + TABLE_EXPENSES + "("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COLUMN_EXPENSE_TITLE + " TEXT,"
                + COLUMN_EXPENSE_AMOUNT + " REAL,"
                + COLUMN_EXPENSE_CATEGORY + " TEXT,"
                + COLUMN_EXPENSE_DATE + " TEXT,"
                + COLUMN_EXPENSE_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP" + ")";
        db.execSQL(CREATE_EXPENSES_TABLE);

        String CREATE_BILL_DRAFTS_TABLE = "CREATE TABLE " + TABLE_BILL_DRAFTS + "("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COLUMN_DRAFT_CUSTOMER_NAME + " TEXT,"
                + COLUMN_DRAFT_JSON_DATA + " TEXT,"
                + COLUMN_DRAFT_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP)";
        db.execSQL(CREATE_BILL_DRAFTS_TABLE);

        String CREATE_WORKERS_TABLE = "CREATE TABLE " + TABLE_WORKERS + "("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COLUMN_NAME + " TEXT,"
                + COLUMN_WORKER_PHONE + " TEXT,"
                + COLUMN_WORKER_BALANCE_GOLD + " REAL DEFAULT 0.0,"
                + COLUMN_WORKER_BALANCE_SILVER + " REAL DEFAULT 0.0)";
        db.execSQL(CREATE_WORKERS_TABLE);

        String CREATE_WORKER_LOGS_TABLE = "CREATE TABLE " + TABLE_WORKER_LOGS + "("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COLUMN_LOG_WORKER_ID + " INTEGER,"
                + COLUMN_LOG_TYPE + " TEXT,"
                + COLUMN_LOG_METAL_TYPE + " TEXT,"
                + COLUMN_LOG_WEIGHT + " REAL,"
                + COLUMN_LOG_NOTE + " TEXT,"
                + COLUMN_LOG_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP,"
                + "FOREIGN KEY(" + COLUMN_LOG_WORKER_ID + ") REFERENCES " + TABLE_WORKERS + "(" + COLUMN_ID + "))";
        db.execSQL(CREATE_WORKER_LOGS_TABLE);

        String CREATE_DEBT_PAYMENTS_TABLE = "CREATE TABLE " + TABLE_DEBT_PAYMENTS + "("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COLUMN_PAYMENT_DEBT_ID + " INTEGER,"
                + COLUMN_PAYMENT_AMOUNT_PAID + " REAL,"
                + COLUMN_PAYMENT_DATE + " DATETIME DEFAULT CURRENT_TIMESTAMP,"
                + "FOREIGN KEY(" + COLUMN_PAYMENT_DEBT_ID + ") REFERENCES " + TABLE_BILLS + "(" + COLUMN_ID + "))";
        db.execSQL(CREATE_DEBT_PAYMENTS_TABLE);

        String CREATE_CUSTOM_ORDERS_TABLE = "CREATE TABLE IF NOT EXISTS " + TABLE_CUSTOM_ORDERS + "("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COLUMN_CUSTOMER_ID + " INTEGER,"
                + COLUMN_ORDER_CUSTOMER_NAME + " TEXT NOT NULL,"
                + COLUMN_ORDER_CUSTOMER_PHONE + " TEXT,"
                + COLUMN_ORDER_CUSTOMER_VILLAGE + " TEXT,"
                + COLUMN_ORDER_ITEM_TITLE + " TEXT NOT NULL,"
                + COLUMN_ORDER_METAL_TYPE + " TEXT,"
                + COLUMN_ORDER_PURITY + " TEXT,"
                + COLUMN_ORDER_TARGET_WEIGHT + " REAL DEFAULT 0.0,"
                + COLUMN_ORDER_LOCKED_RATE + " REAL DEFAULT 0.0,"
                + COLUMN_ORDER_ESTIMATED_TOTAL + " REAL DEFAULT 0.0,"
                + COLUMN_ORDER_ADVANCE_PAID + " REAL DEFAULT 0.0,"
                + COLUMN_ORDER_DUE_DATE + " TEXT,"
                + COLUMN_ORDER_ASSIGNED_KARIGAR + " TEXT,"
                + COLUMN_ORDER_STATUS + " TEXT DEFAULT 'Pending',"
                + COLUMN_ORDER_NOTES + " TEXT,"
                + COLUMN_ORDER_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP)";
        db.execSQL(CREATE_CUSTOM_ORDERS_TABLE);

        String CREATE_GOLD_SCHEMES_TABLE = "CREATE TABLE IF NOT EXISTS " + TABLE_GOLD_SCHEMES + "("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COLUMN_CUSTOMER_ID + " INTEGER,"
                + COLUMN_ORDER_CUSTOMER_NAME + " TEXT NOT NULL,"
                + COLUMN_ORDER_CUSTOMER_PHONE + " TEXT,"
                + COLUMN_ORDER_CUSTOMER_VILLAGE + " TEXT,"
                + COLUMN_SCHEME_NAME + " TEXT NOT NULL,"
                + COLUMN_ORDER_METAL_TYPE + " TEXT DEFAULT 'Gold',"
                + COLUMN_SCHEME_MONTHLY_AMOUNT + " REAL NOT NULL,"
                + COLUMN_SCHEME_TOTAL_MONTHS + " INTEGER DEFAULT 12,"
                + COLUMN_SCHEME_BONUS_AMOUNT + " REAL DEFAULT 0.0,"
                + COLUMN_SCHEME_PAID_MONTHS + " INTEGER DEFAULT 0,"
                + COLUMN_SCHEME_TOTAL_PAID + " REAL DEFAULT 0.0,"
                + COLUMN_SCHEME_START_DATE + " TEXT,"
                + COLUMN_SCHEME_NEXT_DUE_DATE + " TEXT,"
                + COLUMN_SCHEME_STATUS + " TEXT DEFAULT 'Active',"
                + COLUMN_SCHEME_NOTES + " TEXT,"
                + COLUMN_ORDER_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP)";
        db.execSQL(CREATE_GOLD_SCHEMES_TABLE);

        String CREATE_SCHEME_INSTALLMENTS_TABLE = "CREATE TABLE IF NOT EXISTS " + TABLE_SCHEME_INSTALLMENTS + "("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COLUMN_INST_SCHEME_ID + " INTEGER NOT NULL,"
                + COLUMN_INST_MONTH_NO + " INTEGER NOT NULL,"
                + COLUMN_INST_AMOUNT + " REAL NOT NULL,"
                + COLUMN_PAYMENT_MODE + " TEXT DEFAULT 'Cash',"
                + COLUMN_INST_PAID_DATE + " TEXT,"
                + COLUMN_INST_NOTE + " TEXT,"
                + COLUMN_ORDER_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP,"
                + "FOREIGN KEY(" + COLUMN_INST_SCHEME_ID + ") REFERENCES " + TABLE_GOLD_SCHEMES + "(" + COLUMN_ID + ") ON DELETE CASCADE)";
        db.execSQL(CREATE_SCHEME_INSTALLMENTS_TABLE);

        createRecycleBinTable(db);
        createPerformanceIndexes(db);

        Log.i("Database", "Database tables created successfully.");
    }

    private void createRecycleBinTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_RECYCLE_BIN + "("
                + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                + COLUMN_RB_ENTITY_TYPE + " TEXT NOT NULL,"
                + COLUMN_RB_ENTITY_ID + " INTEGER DEFAULT 0,"
                + COLUMN_RB_TITLE + " TEXT,"
                + COLUMN_RB_SUBTITLE + " TEXT,"
                + COLUMN_RB_PAYLOAD_JSON + " TEXT NOT NULL,"
                + COLUMN_RB_DELETED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        Log.w("DatabaseUpgrade", "Upgrading database from version " + oldVersion + " to " + newVersion);
        if (oldVersion < 6) {
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_RETURN_ITEM_TYPE, "TEXT");
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_RETURN_ITEM_WEIGHT, "REAL");
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_RETURN_ITEM_DEDUCT_AMOUNT, "REAL");
        }
        if (oldVersion < 7) {
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_DEBT_DUE_DATE, "TEXT");
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_DEBT_AMOUNT, "REAL DEFAULT 0.0");
        }
        if (oldVersion < 8) {
            String CREATE_NOTIFICATION_HISTORY_TABLE = "CREATE TABLE IF NOT EXISTS " + TABLE_NOTIFICATION_HISTORY + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_BILL_ID + " INTEGER,"
                    + COLUMN_NOTIFICATION_CUSTOMER_NAME + " TEXT,"
                    + COLUMN_NOTIFICATION_MESSAGE + " TEXT,"
                    + COLUMN_NOTIFICATION_TYPE + " TEXT,"
                    + COLUMN_NOTIFICATION_NOTIFIED_DATE + " TEXT,"
                    + COLUMN_NOTIFICATION_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP)";
            db.execSQL(CREATE_NOTIFICATION_HISTORY_TABLE);
        }
        if (oldVersion < 9) {
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_BILLED_AMOUNT, "REAL DEFAULT 0.0");
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_PAID_AMOUNT, "REAL DEFAULT 0.0");
            db.execSQL("UPDATE " + TABLE_BILLS + " SET " + COLUMN_BILLED_AMOUNT + " = " + COLUMN_TOTAL_AMOUNT + " WHERE " + COLUMN_BILLED_AMOUNT + " = 0");
            db.execSQL("UPDATE " + TABLE_BILLS + " SET " + COLUMN_PAID_AMOUNT + " = CASE WHEN " + COLUMN_DEBT_AMOUNT + " > 0 THEN " + COLUMN_TOTAL_AMOUNT + " - " + COLUMN_DEBT_AMOUNT + " ELSE " + COLUMN_TOTAL_AMOUNT + " END WHERE " + COLUMN_PAID_AMOUNT + " = 0");
        }
        if (oldVersion < 10) {
            String CREATE_DEBT_UPDATES_TABLE = "CREATE TABLE IF NOT EXISTS " + TABLE_DEBT_UPDATES + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_CUSTOMER_ID + " INTEGER NOT NULL,"
                    + COLUMN_DEBT_UPDATE_BILL_ID + " INTEGER,"
                    + COLUMN_DEBT_UPDATE_CHANGE_AMOUNT + " REAL NOT NULL,"
                    + COLUMN_DEBT_UPDATE_RESULTING_BALANCE + " REAL NOT NULL,"
                    + COLUMN_DEBT_UPDATE_BILLED_AMOUNT + " REAL DEFAULT 0.0,"
                    + COLUMN_DEBT_UPDATE_PAID_AMOUNT + " REAL DEFAULT 0.0,"
                    + COLUMN_DEBT_UPDATE_DUE_DATE + " TEXT,"
                    + COLUMN_DEBT_UPDATE_NOTE + " TEXT,"
                    + COLUMN_DEBT_UPDATE_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP,"
                    + "FOREIGN KEY(" + COLUMN_CUSTOMER_ID + ") REFERENCES " + TABLE_CUSTOMERS + "(" + COLUMN_ID + "))";
            db.execSQL(CREATE_DEBT_UPDATES_TABLE);
        }
        if (oldVersion < 11) {
            String CREATE_BILL_RETURN_ITEMS_TABLE = "CREATE TABLE IF NOT EXISTS " + TABLE_BILL_RETURN_ITEMS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_BILL_ID + " INTEGER,"
                    + COLUMN_RETURN_TYPE + " TEXT,"
                    + COLUMN_RETURN_WEIGHT + " REAL,"
                    + COLUMN_RETURN_DEDUCT_AMOUNT + " REAL,"
                    + "FOREIGN KEY(" + COLUMN_BILL_ID + ") REFERENCES " + TABLE_BILLS + "(" + COLUMN_ID + "))";
            db.execSQL(CREATE_BILL_RETURN_ITEMS_TABLE);
        }
        if (oldVersion < 12) {
            addColumnIfMissing(db, TABLE_ITEMS, COLUMN_BARCODE, "TEXT");
            
            String CREATE_SUPPLIERS_TABLE = "CREATE TABLE IF NOT EXISTS " + TABLE_SUPPLIERS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_NAME + " TEXT,"
                    + COLUMN_PHONE + " TEXT,"
                    + COLUMN_SUPPLIER_ADDRESS + " TEXT)";
            db.execSQL(CREATE_SUPPLIERS_TABLE);

            String CREATE_PURCHASE_BILLS_TABLE = "CREATE TABLE IF NOT EXISTS " + TABLE_PURCHASE_BILLS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_SUPPLIER_ID + " INTEGER,"
                    + COLUMN_TOTAL_AMOUNT + " REAL,"
                    + COLUMN_PURCHASE_DATE + " DATETIME DEFAULT CURRENT_TIMESTAMP,"
                    + COLUMN_PAYMENT_DETAILS + " TEXT,"
                    + "FOREIGN KEY(" + COLUMN_SUPPLIER_ID + ") REFERENCES " + TABLE_SUPPLIERS + "(" + COLUMN_ID + "))";
            db.execSQL(CREATE_PURCHASE_BILLS_TABLE);
        }
        if (oldVersion < 13) {
            String CREATE_EXPENSES_TABLE = "CREATE TABLE IF NOT EXISTS " + TABLE_EXPENSES + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_EXPENSE_TITLE + " TEXT,"
                    + COLUMN_EXPENSE_AMOUNT + " REAL,"
                    + COLUMN_EXPENSE_CATEGORY + " TEXT,"
                    + COLUMN_EXPENSE_DATE + " TEXT,"
                    + COLUMN_EXPENSE_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP" + ")";
            db.execSQL(CREATE_EXPENSES_TABLE);
        }
        if (oldVersion < 15) {
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_PDC_DATE, "TEXT");
            addColumnIfMissing(db, TABLE_CUSTOMERS, COLUMN_CUSTOMER_PHOTO, "TEXT");
        }
        if (oldVersion < 16) {
            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_WORKERS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_NAME + " TEXT,"
                    + COLUMN_WORKER_PHONE + " TEXT,"
                    + COLUMN_WORKER_BALANCE_GOLD + " REAL DEFAULT 0.0,"
                    + COLUMN_WORKER_BALANCE_SILVER + " REAL DEFAULT 0.0)");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_WORKER_LOGS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_LOG_WORKER_ID + " INTEGER,"
                    + COLUMN_LOG_TYPE + " TEXT,"
                    + COLUMN_LOG_METAL_TYPE + " TEXT,"
                    + COLUMN_LOG_WEIGHT + " REAL,"
                    + COLUMN_LOG_NOTE + " TEXT,"
                    + COLUMN_LOG_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP,"
                    + "FOREIGN KEY(" + COLUMN_LOG_WORKER_ID + ") REFERENCES " + TABLE_WORKERS + "(" + COLUMN_ID + "))");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_BILL_DRAFTS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_DRAFT_CUSTOMER_NAME + " TEXT,"
                    + COLUMN_DRAFT_JSON_DATA + " TEXT,"
                    + COLUMN_DRAFT_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP)");

            String CREATE_DEBT_PAYMENTS_TABLE = "CREATE TABLE IF NOT EXISTS " + TABLE_DEBT_PAYMENTS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_PAYMENT_DEBT_ID + " INTEGER,"
                    + COLUMN_PAYMENT_AMOUNT_PAID + " REAL,"
                    + COLUMN_PAYMENT_DATE + " DATETIME DEFAULT CURRENT_TIMESTAMP,"
                    + "FOREIGN KEY(" + COLUMN_PAYMENT_DEBT_ID + ") REFERENCES " + TABLE_BILLS + "(" + COLUMN_ID + "))";
            db.execSQL(CREATE_DEBT_PAYMENTS_TABLE);
        }
        if (oldVersion < 17) {
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_BILL_TYPE, "TEXT DEFAULT 'Estimate'");
        }
        if (oldVersion < 18) {
            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_CUSTOM_ORDERS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_CUSTOMER_ID + " INTEGER,"
                    + COLUMN_ORDER_CUSTOMER_NAME + " TEXT NOT NULL,"
                    + COLUMN_ORDER_CUSTOMER_PHONE + " TEXT,"
                    + COLUMN_ORDER_CUSTOMER_VILLAGE + " TEXT,"
                    + COLUMN_ORDER_ITEM_TITLE + " TEXT NOT NULL,"
                    + COLUMN_ORDER_METAL_TYPE + " TEXT,"
                    + COLUMN_ORDER_PURITY + " TEXT,"
                    + COLUMN_ORDER_TARGET_WEIGHT + " REAL DEFAULT 0.0,"
                    + COLUMN_ORDER_LOCKED_RATE + " REAL DEFAULT 0.0,"
                    + COLUMN_ORDER_ESTIMATED_TOTAL + " REAL DEFAULT 0.0,"
                    + COLUMN_ORDER_ADVANCE_PAID + " REAL DEFAULT 0.0,"
                    + COLUMN_ORDER_DUE_DATE + " TEXT,"
                    + COLUMN_ORDER_ASSIGNED_KARIGAR + " TEXT,"
                    + COLUMN_ORDER_STATUS + " TEXT DEFAULT 'Pending',"
                    + COLUMN_ORDER_NOTES + " TEXT,"
                    + COLUMN_ORDER_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP)");
        }
        if (oldVersion < 19) {
            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_GOLD_SCHEMES + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_CUSTOMER_ID + " INTEGER,"
                    + COLUMN_ORDER_CUSTOMER_NAME + " TEXT NOT NULL,"
                    + COLUMN_ORDER_CUSTOMER_PHONE + " TEXT,"
                    + COLUMN_ORDER_CUSTOMER_VILLAGE + " TEXT,"
                    + COLUMN_SCHEME_NAME + " TEXT NOT NULL,"
                    + COLUMN_ORDER_METAL_TYPE + " TEXT DEFAULT 'Gold',"
                    + COLUMN_SCHEME_MONTHLY_AMOUNT + " REAL NOT NULL,"
                    + COLUMN_SCHEME_TOTAL_MONTHS + " INTEGER DEFAULT 12,"
                    + COLUMN_SCHEME_BONUS_AMOUNT + " REAL DEFAULT 0.0,"
                    + COLUMN_SCHEME_PAID_MONTHS + " INTEGER DEFAULT 0,"
                    + COLUMN_SCHEME_TOTAL_PAID + " REAL DEFAULT 0.0,"
                    + COLUMN_SCHEME_START_DATE + " TEXT,"
                    + COLUMN_SCHEME_NEXT_DUE_DATE + " TEXT,"
                    + COLUMN_SCHEME_STATUS + " TEXT DEFAULT 'Active',"
                    + COLUMN_SCHEME_NOTES + " TEXT,"
                    + COLUMN_ORDER_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP)");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_SCHEME_INSTALLMENTS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_INST_SCHEME_ID + " INTEGER NOT NULL,"
                    + COLUMN_INST_MONTH_NO + " INTEGER NOT NULL,"
                    + COLUMN_INST_AMOUNT + " REAL NOT NULL,"
                    + COLUMN_PAYMENT_MODE + " TEXT DEFAULT 'Cash',"
                    + COLUMN_INST_PAID_DATE + " TEXT,"
                    + COLUMN_INST_NOTE + " TEXT,"
                    + COLUMN_ORDER_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP,"
                    + "FOREIGN KEY(" + COLUMN_INST_SCHEME_ID + ") REFERENCES " + TABLE_GOLD_SCHEMES + "(" + COLUMN_ID + ") ON DELETE CASCADE)");
        }
        if (oldVersion < 20) {
            addColumnIfMissing(db, TABLE_SUPPLIERS, COLUMN_SUPPLIER_CASH_BALANCE, "REAL DEFAULT 0.0");
            addColumnIfMissing(db, TABLE_SUPPLIERS, COLUMN_SUPPLIER_GOLD_BALANCE, "REAL DEFAULT 0.0");
            addColumnIfMissing(db, TABLE_SUPPLIERS, COLUMN_SUPPLIER_SILVER_BALANCE, "REAL DEFAULT 0.0");

            addColumnIfMissing(db, TABLE_PURCHASE_BILLS, COLUMN_PAID_AMOUNT, "REAL DEFAULT 0.0");
            addColumnIfMissing(db, TABLE_PURCHASE_BILLS, COLUMN_PURCHASE_FINE_GOLD, "REAL DEFAULT 0.0");
            addColumnIfMissing(db, TABLE_PURCHASE_BILLS, COLUMN_PURCHASE_FINE_SILVER, "REAL DEFAULT 0.0");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_SUPPLIER_LEDGER + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_SUPPLIER_ID + " INTEGER NOT NULL,"
                    + COLUMN_SL_ENTRY_TYPE + " TEXT NOT NULL,"
                    + COLUMN_TOTAL_AMOUNT + " REAL DEFAULT 0.0,"
                    + COLUMN_PAID_AMOUNT + " REAL DEFAULT 0.0,"
                    + COLUMN_SL_CASH_CHANGE + " REAL DEFAULT 0.0,"
                    + COLUMN_SL_GOLD_CHANGE + " REAL DEFAULT 0.0,"
                    + COLUMN_SL_SILVER_CHANGE + " REAL DEFAULT 0.0,"
                    + COLUMN_SL_RESULTING_CASH + " REAL DEFAULT 0.0,"
                    + COLUMN_SL_RESULTING_GOLD + " REAL DEFAULT 0.0,"
                    + COLUMN_SL_RESULTING_SILVER + " REAL DEFAULT 0.0,"
                    + COLUMN_SL_NOTE + " TEXT,"
                    + COLUMN_SL_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP,"
                    + "FOREIGN KEY(" + COLUMN_SUPPLIER_ID + ") REFERENCES " + TABLE_SUPPLIERS + "(" + COLUMN_ID + ") ON DELETE CASCADE)");
        }
        if (oldVersion < 21) {
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_BILL_IS_ARCHIVED, "INTEGER DEFAULT 0");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_bills_archived ON " + TABLE_BILLS + "(" + COLUMN_BILL_IS_ARCHIVED + ")");
            createRecycleBinTable(db);
        }
        ensureSchemaIntegrity(db);
    }

    @Override
    public void onDowngrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        Log.w("DatabaseUpgrade", "Opening database with newer schema version " + oldVersion + " (app " + newVersion + "); preserving data.");
        ensureSchemaIntegrity(db);
    }

    public void ensureSchemaIntegrityNow() {
        SQLiteDatabase db = this.getWritableDatabase();
        ensureSchemaIntegrity(db);
    }

    public void ensureSchemaIntegrity(SQLiteDatabase db) {
        try {
            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_ITEMS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_NAME + " TEXT,"
                    + COLUMN_WEIGHT + " REAL,"
                    + COLUMN_TYPE + " TEXT,"
                    + COLUMN_BARCODE + " TEXT,"
                    + COLUMN_IS_SOLD + " INTEGER DEFAULT 0)");
            addColumnIfMissing(db, TABLE_ITEMS, COLUMN_BARCODE, "TEXT");
            addColumnIfMissing(db, TABLE_ITEMS, COLUMN_IS_SOLD, "INTEGER DEFAULT 0");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_CUSTOMERS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_NAME + " TEXT,"
                    + COLUMN_PHONE + " TEXT UNIQUE,"
                    + COLUMN_VILLAGE + " TEXT,"
                    + COLUMN_DEBT + " REAL DEFAULT 0.0,"
                    + COLUMN_CUSTOMER_PHOTO + " TEXT)");
            addColumnIfMissing(db, TABLE_CUSTOMERS, COLUMN_CUSTOMER_PHOTO, "TEXT");

            addColumnIfMissing(db, TABLE_BILLS, COLUMN_CALCULATED_GOLD_RATE, "REAL DEFAULT 0.0");
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_CALCULATED_SILVER_RATE, "REAL DEFAULT 0.0");
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_BILLED_AMOUNT, "REAL DEFAULT 0.0");
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_PAID_AMOUNT, "REAL DEFAULT 0.0");
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_GST_PERCENT, "REAL DEFAULT 0.0");
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_PAYMENT_MODE, "TEXT");
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_PAYMENT_DETAILS, "TEXT");
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_RETURN_ITEM_TYPE, "TEXT");
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_RETURN_ITEM_WEIGHT, "REAL");
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_RETURN_ITEM_DEDUCT_AMOUNT, "REAL");
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_DEBT_DUE_DATE, "TEXT");
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_DEBT_AMOUNT, "REAL DEFAULT 0.0");
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_PDC_DATE, "TEXT");
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_BILL_TYPE, "TEXT DEFAULT 'Estimate'");
            addColumnIfMissing(db, TABLE_BILLS, COLUMN_BILL_IS_ARCHIVED, "INTEGER DEFAULT 0");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_bills_archived ON " + TABLE_BILLS + "(" + COLUMN_BILL_IS_ARCHIVED + ")");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_BILL_ITEMS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_BILL_ID + " INTEGER,"
                    + COLUMN_ITEM_ID + " INTEGER)");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_NOTIFICATION_HISTORY + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_BILL_ID + " INTEGER,"
                    + COLUMN_NOTIFICATION_CUSTOMER_NAME + " TEXT,"
                    + COLUMN_NOTIFICATION_MESSAGE + " TEXT,"
                    + COLUMN_NOTIFICATION_TYPE + " TEXT,"
                    + COLUMN_NOTIFICATION_NOTIFIED_DATE + " TEXT,"
                    + COLUMN_NOTIFICATION_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP)");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_DEBT_UPDATES + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_CUSTOMER_ID + " INTEGER NOT NULL,"
                    + COLUMN_DEBT_UPDATE_BILL_ID + " INTEGER,"
                    + COLUMN_DEBT_UPDATE_CHANGE_AMOUNT + " REAL NOT NULL,"
                    + COLUMN_DEBT_UPDATE_RESULTING_BALANCE + " REAL NOT NULL,"
                    + COLUMN_DEBT_UPDATE_BILLED_AMOUNT + " REAL DEFAULT 0.0,"
                    + COLUMN_DEBT_UPDATE_PAID_AMOUNT + " REAL DEFAULT 0.0,"
                    + COLUMN_DEBT_UPDATE_DUE_DATE + " TEXT,"
                    + COLUMN_DEBT_UPDATE_NOTE + " TEXT,"
                    + COLUMN_DEBT_UPDATE_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP)");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_BILL_RETURN_ITEMS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_BILL_ID + " INTEGER,"
                    + COLUMN_RETURN_TYPE + " TEXT,"
                    + COLUMN_RETURN_WEIGHT + " REAL,"
                    + COLUMN_RETURN_DEDUCT_AMOUNT + " REAL)");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_SUPPLIERS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_NAME + " TEXT,"
                    + COLUMN_PHONE + " TEXT,"
                    + COLUMN_SUPPLIER_ADDRESS + " TEXT,"
                    + COLUMN_SUPPLIER_CASH_BALANCE + " REAL DEFAULT 0.0,"
                    + COLUMN_SUPPLIER_GOLD_BALANCE + " REAL DEFAULT 0.0,"
                    + COLUMN_SUPPLIER_SILVER_BALANCE + " REAL DEFAULT 0.0)");
            addColumnIfMissing(db, TABLE_SUPPLIERS, COLUMN_SUPPLIER_CASH_BALANCE, "REAL DEFAULT 0.0");
            addColumnIfMissing(db, TABLE_SUPPLIERS, COLUMN_SUPPLIER_GOLD_BALANCE, "REAL DEFAULT 0.0");
            addColumnIfMissing(db, TABLE_SUPPLIERS, COLUMN_SUPPLIER_SILVER_BALANCE, "REAL DEFAULT 0.0");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_PURCHASE_BILLS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_SUPPLIER_ID + " INTEGER,"
                    + COLUMN_TOTAL_AMOUNT + " REAL,"
                    + COLUMN_PAID_AMOUNT + " REAL DEFAULT 0.0,"
                    + COLUMN_PURCHASE_FINE_GOLD + " REAL DEFAULT 0.0,"
                    + COLUMN_PURCHASE_FINE_SILVER + " REAL DEFAULT 0.0,"
                    + COLUMN_PURCHASE_DATE + " DATETIME DEFAULT CURRENT_TIMESTAMP,"
                    + COLUMN_PAYMENT_DETAILS + " TEXT)");
            addColumnIfMissing(db, TABLE_PURCHASE_BILLS, COLUMN_PAID_AMOUNT, "REAL DEFAULT 0.0");
            addColumnIfMissing(db, TABLE_PURCHASE_BILLS, COLUMN_PURCHASE_FINE_GOLD, "REAL DEFAULT 0.0");
            addColumnIfMissing(db, TABLE_PURCHASE_BILLS, COLUMN_PURCHASE_FINE_SILVER, "REAL DEFAULT 0.0");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_SUPPLIER_LEDGER + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_SUPPLIER_ID + " INTEGER NOT NULL,"
                    + COLUMN_SL_ENTRY_TYPE + " TEXT NOT NULL,"
                    + COLUMN_TOTAL_AMOUNT + " REAL DEFAULT 0.0,"
                    + COLUMN_PAID_AMOUNT + " REAL DEFAULT 0.0,"
                    + COLUMN_SL_CASH_CHANGE + " REAL DEFAULT 0.0,"
                    + COLUMN_SL_GOLD_CHANGE + " REAL DEFAULT 0.0,"
                    + COLUMN_SL_SILVER_CHANGE + " REAL DEFAULT 0.0,"
                    + COLUMN_SL_RESULTING_CASH + " REAL DEFAULT 0.0,"
                    + COLUMN_SL_RESULTING_GOLD + " REAL DEFAULT 0.0,"
                    + COLUMN_SL_RESULTING_SILVER + " REAL DEFAULT 0.0,"
                    + COLUMN_SL_NOTE + " TEXT,"
                    + COLUMN_SL_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP)");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_EXPENSES + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_EXPENSE_TITLE + " TEXT,"
                    + COLUMN_EXPENSE_AMOUNT + " REAL,"
                    + COLUMN_EXPENSE_CATEGORY + " TEXT,"
                    + COLUMN_EXPENSE_DATE + " TEXT,"
                    + COLUMN_EXPENSE_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP)");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_BILL_DRAFTS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_DRAFT_CUSTOMER_NAME + " TEXT,"
                    + COLUMN_DRAFT_JSON_DATA + " TEXT,"
                    + COLUMN_DRAFT_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP)");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_WORKERS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_NAME + " TEXT,"
                    + COLUMN_WORKER_PHONE + " TEXT,"
                    + COLUMN_WORKER_BALANCE_GOLD + " REAL DEFAULT 0.0,"
                    + COLUMN_WORKER_BALANCE_SILVER + " REAL DEFAULT 0.0)");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_WORKER_LOGS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_LOG_WORKER_ID + " INTEGER,"
                    + COLUMN_LOG_TYPE + " TEXT,"
                    + COLUMN_LOG_METAL_TYPE + " TEXT,"
                    + COLUMN_LOG_WEIGHT + " REAL,"
                    + COLUMN_LOG_NOTE + " TEXT,"
                    + COLUMN_LOG_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP)");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_DEBT_PAYMENTS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_PAYMENT_DEBT_ID + " INTEGER,"
                    + COLUMN_PAYMENT_AMOUNT_PAID + " REAL,"
                    + COLUMN_PAYMENT_DATE + " DATETIME DEFAULT CURRENT_TIMESTAMP)");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_CUSTOM_ORDERS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_CUSTOMER_ID + " INTEGER,"
                    + COLUMN_ORDER_CUSTOMER_NAME + " TEXT NOT NULL,"
                    + COLUMN_ORDER_CUSTOMER_PHONE + " TEXT,"
                    + COLUMN_ORDER_CUSTOMER_VILLAGE + " TEXT,"
                    + COLUMN_ORDER_ITEM_TITLE + " TEXT NOT NULL,"
                    + COLUMN_ORDER_METAL_TYPE + " TEXT,"
                    + COLUMN_ORDER_PURITY + " TEXT,"
                    + COLUMN_ORDER_TARGET_WEIGHT + " REAL DEFAULT 0.0,"
                    + COLUMN_ORDER_LOCKED_RATE + " REAL DEFAULT 0.0,"
                    + COLUMN_ORDER_ESTIMATED_TOTAL + " REAL DEFAULT 0.0,"
                    + COLUMN_ORDER_ADVANCE_PAID + " REAL DEFAULT 0.0,"
                    + COLUMN_ORDER_DUE_DATE + " TEXT,"
                    + COLUMN_ORDER_ASSIGNED_KARIGAR + " TEXT,"
                    + COLUMN_ORDER_STATUS + " TEXT DEFAULT 'Pending',"
                    + COLUMN_ORDER_NOTES + " TEXT,"
                    + COLUMN_ORDER_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP)");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_GOLD_SCHEMES + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_CUSTOMER_ID + " INTEGER,"
                    + COLUMN_ORDER_CUSTOMER_NAME + " TEXT NOT NULL,"
                    + COLUMN_ORDER_CUSTOMER_PHONE + " TEXT,"
                    + COLUMN_ORDER_CUSTOMER_VILLAGE + " TEXT,"
                    + COLUMN_SCHEME_NAME + " TEXT NOT NULL,"
                    + COLUMN_ORDER_METAL_TYPE + " TEXT DEFAULT 'Gold',"
                    + COLUMN_SCHEME_MONTHLY_AMOUNT + " REAL NOT NULL,"
                    + COLUMN_SCHEME_TOTAL_MONTHS + " INTEGER DEFAULT 12,"
                    + COLUMN_SCHEME_BONUS_AMOUNT + " REAL DEFAULT 0.0,"
                    + COLUMN_SCHEME_PAID_MONTHS + " INTEGER DEFAULT 0,"
                    + COLUMN_SCHEME_TOTAL_PAID + " REAL DEFAULT 0.0,"
                    + COLUMN_SCHEME_START_DATE + " TEXT,"
                    + COLUMN_SCHEME_NEXT_DUE_DATE + " TEXT,"
                    + COLUMN_SCHEME_STATUS + " TEXT DEFAULT 'Active',"
                    + COLUMN_SCHEME_NOTES + " TEXT,"
                    + COLUMN_ORDER_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP)");

            db.execSQL("CREATE TABLE IF NOT EXISTS " + TABLE_SCHEME_INSTALLMENTS + "("
                    + COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + COLUMN_INST_SCHEME_ID + " INTEGER NOT NULL,"
                    + COLUMN_INST_MONTH_NO + " INTEGER NOT NULL,"
                    + COLUMN_INST_AMOUNT + " REAL NOT NULL,"
                    + COLUMN_PAYMENT_MODE + " TEXT DEFAULT 'Cash',"
                    + COLUMN_INST_PAID_DATE + " TEXT,"
                    + COLUMN_INST_NOTE + " TEXT,"
                    + COLUMN_ORDER_CREATED_AT + " DATETIME DEFAULT CURRENT_TIMESTAMP)");

            createRecycleBinTable(db);
            createPerformanceIndexes(db);
        } catch (Exception e) {
            Log.e("DatabaseUpgrade", "Error ensuring schema integrity", e);
        }
    }

    private void createPerformanceIndexes(SQLiteDatabase db) {
        try {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_items_barcode_sold ON " + TABLE_ITEMS + "(" + COLUMN_BARCODE + ", " + COLUMN_IS_SOLD + ")");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_items_sold ON " + TABLE_ITEMS + "(" + COLUMN_IS_SOLD + ")");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_bill_items_bill_id ON " + TABLE_BILL_ITEMS + "(" + COLUMN_BILL_ID + ")");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_bill_items_item_id ON " + TABLE_BILL_ITEMS + "(" + COLUMN_ITEM_ID + ")");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_bills_customer_id ON " + TABLE_BILLS + "(" + COLUMN_CUSTOMER_ID + ")");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_bills_date ON " + TABLE_BILLS + "(" + COLUMN_BILL_DATE + ")");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_customers_name ON " + TABLE_CUSTOMERS + "(" + COLUMN_NAME + ")");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_debt_updates_customer ON " + TABLE_DEBT_UPDATES + "(" + COLUMN_CUSTOMER_ID + ", " + COLUMN_ID + ")");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_bill_return_items_bill_id ON " + TABLE_BILL_RETURN_ITEMS + "(" + COLUMN_BILL_ID + ")");
        } catch (Exception e) {
            Log.w("Database", "Error creating performance indexes", e);
        }
    }

    public long insertItem(String name, double weight, String type, String barcode, boolean isSold) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_NAME, name);
        values.put(COLUMN_WEIGHT, weight);
        values.put(COLUMN_TYPE, type);
        values.put(COLUMN_BARCODE, BarcodeUtils.normalize(barcode));
        values.put(COLUMN_IS_SOLD, isSold ? 1 : 0);
        long result = db.insert(TABLE_ITEMS, null, values);
        if (result == -1) {
            Log.e("Database", "Error inserting item: " + name);
        } else {
            Log.d("Database", "Inserted item ID: " + result + " Name: " + name);
        }
        return result;
    }

    public boolean deleteItem(int id) {
        SQLiteDatabase db = this.getWritableDatabase();
        try (Cursor c = db.query(TABLE_BILL_ITEMS, new String[]{COLUMN_ID}, COLUMN_ITEM_ID + " = ?", new String[]{String.valueOf(id)}, null, null, null, "1")) {
            if (c != null && c.moveToFirst()) {
                Log.w("Database", "Cannot delete item ID " + id + " because it is referenced by a bill.");
                return false;
            }
        }
        return db.delete(TABLE_ITEMS, COLUMN_ID + " = ?", new String[]{String.valueOf(id)}) > 0;
    }

    public Cursor fetchItems() {
        SQLiteDatabase db = this.getReadableDatabase();
        Log.d("Database", "Fetching all items for stock screen.");
        return db.query(TABLE_ITEMS, null, null, null, null, null, COLUMN_IS_SOLD + " ASC, " + COLUMN_ID + " DESC");
    }

    public Cursor fetchAllItemsCursor() {
        SQLiteDatabase db = this.getReadableDatabase();
        Log.d("Database", "Fetching all items cursor.");
        return db.query(TABLE_ITEMS, null, null, null, null, null, COLUMN_ID + " DESC");
    }

    public Item findItemByBarcode(String barcode) {
        return findItemByBarcodeInternal(barcode, false);
    }

    public Item findSoldItemByBarcode(String barcode) {
        return findItemByBarcodeInternal(barcode, true);
    }

    public Item findConflictingAvailableItemByBarcode(String barcode, int excludeItemId) {
        String clean = BarcodeUtils.normalize(barcode);
        if (clean == null) return null;

        SQLiteDatabase db = this.getReadableDatabase();
        String[] cols = new String[]{COLUMN_ID, COLUMN_NAME, COLUMN_WEIGHT, COLUMN_TYPE, COLUMN_BARCODE};
        String normalizedSqlCol = "TRIM(REPLACE(REPLACE(REPLACE(IFNULL(" + COLUMN_BARCODE
                + ", ''), char(13), ''), char(10), ''), char(9), ''))";

        try (Cursor cursor = db.query(TABLE_ITEMS,
                cols,
                normalizedSqlCol + " = ? COLLATE NOCASE AND " + COLUMN_IS_SOLD + " = 0 AND " + COLUMN_ID + " != ?",
                new String[]{clean, String.valueOf(excludeItemId)}, null, null, COLUMN_ID + " DESC", "1")) {
            if (cursor != null && cursor.moveToFirst()) {
                return readItemFromCursor(cursor);
            }
        }

        try (Cursor cursor = db.query(TABLE_ITEMS,
                cols,
                COLUMN_IS_SOLD + " = 0 AND " + COLUMN_ID + " != ? AND " + COLUMN_BARCODE + " IS NOT NULL AND " + COLUMN_BARCODE + " != ''",
                new String[]{String.valueOf(excludeItemId)}, null, null, COLUMN_ID + " DESC")) {
            if (cursor != null) {
                int bcIdx = cursor.getColumnIndexOrThrow(COLUMN_BARCODE);
                while (cursor.moveToNext()) {
                    if (BarcodeUtils.matches(cursor.getString(bcIdx), clean)) {
                        return readItemFromCursor(cursor);
                    }
                }
            }
        }
        return null;
    }

    private Item findItemByBarcodeInternal(String barcode, boolean sold) {
        String clean = BarcodeUtils.normalize(barcode);
        if (clean == null) return null;

        SQLiteDatabase db = this.getReadableDatabase();
        String soldArg = sold ? "1" : "0";
        String[] cols = new String[]{COLUMN_ID, COLUMN_NAME, COLUMN_WEIGHT, COLUMN_TYPE, COLUMN_BARCODE};

        // 1. Fast SQL lookup ignoring leading/trailing spaces, CR/LF/TAB, and ASCII case
        String normalizedSqlCol = "TRIM(REPLACE(REPLACE(REPLACE(IFNULL(" + COLUMN_BARCODE
                + ", ''), char(13), ''), char(10), ''), char(9), ''))";
        try (Cursor cursor = db.query(TABLE_ITEMS,
                cols,
                normalizedSqlCol + " = ? COLLATE NOCASE AND " + COLUMN_IS_SOLD + " = ?",
                new String[]{clean, soldArg}, null, null, COLUMN_ID + " DESC", "1")) {
            if (cursor != null && cursor.moveToFirst()) {
                return readItemFromCursor(cursor);
            }
        }

        // 2. Fallback scan for legacy rows containing non-breaking spaces, zero-width chars, or non-ASCII case
        try (Cursor cursor = db.query(TABLE_ITEMS,
                cols,
                COLUMN_IS_SOLD + " = ? AND " + COLUMN_BARCODE + " IS NOT NULL AND " + COLUMN_BARCODE + " != ''",
                new String[]{soldArg}, null, null, COLUMN_ID + " DESC")) {
            if (cursor != null) {
                int bcIdx = cursor.getColumnIndexOrThrow(COLUMN_BARCODE);
                while (cursor.moveToNext()) {
                    if (BarcodeUtils.matches(cursor.getString(bcIdx), clean)) {
                        return readItemFromCursor(cursor);
                    }
                }
            }
        }

        // 3. Fallback for printed fallback tag IDs (e.g. JWL-00012)
        int tagItemId = BarcodeUtils.parseTagItemId(clean);
        if (tagItemId > 0) {
            try (Cursor cursor = db.query(TABLE_ITEMS,
                    cols,
                    COLUMN_ID + " = ? AND " + COLUMN_IS_SOLD + " = ?",
                    new String[]{String.valueOf(tagItemId), soldArg}, null, null, null, "1")) {
                if (cursor != null && cursor.moveToFirst()) {
                    return readItemFromCursor(cursor);
                }
            }
        }

        return null;
    }

    private Item readItemFromCursor(Cursor cursor) {
        return new Item(
                cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_ID)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_NAME)),
                cursor.getDouble(cursor.getColumnIndexOrThrow(COLUMN_WEIGHT)),
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_TYPE)),
                BarcodeUtils.normalize(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_BARCODE)))
        );
    }

    public List<Item> fetchAllItems() {
        Log.d("Database", "Fetching UNSOLD items for AddItemDialog.");
        List<Item> itemList = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_ITEMS,
                null,
                COLUMN_IS_SOLD + " = ?",
                new String[]{"0"},
                null, null,
                COLUMN_NAME + " ASC");

        if (cursor != null) {
            try {
                int idCol = cursor.getColumnIndexOrThrow(COLUMN_ID);
                int nameCol = cursor.getColumnIndexOrThrow(COLUMN_NAME);
                int weightCol = cursor.getColumnIndexOrThrow(COLUMN_WEIGHT);
                int typeCol = cursor.getColumnIndexOrThrow(COLUMN_TYPE);
                int barcodeCol = cursor.getColumnIndexOrThrow(COLUMN_BARCODE);

                while (cursor.moveToNext()) {
                    int id = cursor.getInt(idCol);
                    String name = cursor.getString(nameCol);
                    double weight = cursor.getDouble(weightCol);
                    String type = cursor.getString(typeCol);
                    String barcode = BarcodeUtils.normalize(cursor.getString(barcodeCol));
                    itemList.add(new Item(id, name, weight, type, barcode));
                }
            } catch (Exception e) {
                Log.e("Database", "Error fetching unsold items: " + e.getMessage());
            } finally {
                cursor.close();
            }
        }
        Log.d("Database", "Found " + itemList.size() + " unsold items.");
        return itemList;
    }

    public void updateItemSoldStatus(int id, boolean isSold) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_IS_SOLD, isSold ? 1 : 0);
        int rows = db.update(TABLE_ITEMS, values, COLUMN_ID + " = ?", new String[]{String.valueOf(id)});
        if (rows > 0) {
            Log.d("Database", "Updated sold status for item ID " + id + " to " + isSold);
        } else {
            Log.w("Database", "Failed to update sold status for item ID " + id);
        }
    }

    public void updateItem(int id, String name, double weight, String type, String barcode) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_NAME, name);
        values.put(COLUMN_WEIGHT, weight);
        values.put(COLUMN_TYPE, type);
        values.put(COLUMN_BARCODE, BarcodeUtils.normalize(barcode));
        db.update(TABLE_ITEMS, values, COLUMN_ID + " = ?", new String[]{String.valueOf(id)});
    }

    public long insertCustomer(String name, String phone, String village) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_NAME, name);
        values.put(COLUMN_PHONE, phone);
        values.put(COLUMN_VILLAGE, village);
        values.put(COLUMN_DEBT, 0.0);
        Log.d("Database", "Attempting to insert new customer: " + name + ", Phone: " + phone);
        long result = db.insertWithOnConflict(TABLE_CUSTOMERS, null, values, SQLiteDatabase.CONFLICT_IGNORE);
        if (result == -1) {
            Log.w("Database", "Customer insertion ignored or failed (Phone likely exists): " + phone);
        } else {
            Log.i("Database", "Inserted new customer ID: " + result);
        }
        return result;
    }

    public int updateCustomer(long id, String name, String village, double debt, String photoPath) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_NAME, name);
        values.put(COLUMN_VILLAGE, village);
        values.put(COLUMN_DEBT, debt);
        values.put(COLUMN_CUSTOMER_PHOTO, photoPath);
        Log.d("Database", "Updating customer ID " + id + " - Name: " + name + ", Village: " + village + ", Debt: " + debt);
        int rows = db.update(TABLE_CUSTOMERS, values, COLUMN_ID + " = ?", new String[]{String.valueOf(id)});
        if (rows <= 0) {
            Log.w("Database", "Failed to update customer ID " + id);
        }
        return rows;
    }

    public int updateCustomer(long id, String name, String village, double debt) {
        return updateCustomer(id, name, village, debt, null);
    }

    public int updateCustomerDebt(long customerId, double debtChange) {
        SQLiteDatabase db = this.getWritableDatabase();
        int rowsAffected = 0;
        db.beginTransaction();
        try {
            db.execSQL("UPDATE " + TABLE_CUSTOMERS +
                    " SET " + COLUMN_DEBT + " = " + COLUMN_DEBT + " + ?" +
                    " WHERE " + COLUMN_ID + " = ?", new Object[]{debtChange, customerId});
            db.setTransactionSuccessful();
            rowsAffected = 1;
        } catch (Exception e) {
            Log.e("Database", "Error updating debt", e);
        } finally {
            db.endTransaction();
        }
        return rowsAffected;
    }

    public double getCustomerDebt(long customerId) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = null;
        try {
            cursor = db.query(TABLE_CUSTOMERS,
                    new String[]{COLUMN_DEBT},
                    COLUMN_ID + " = ?",
                    new String[]{String.valueOf(customerId)},
                    null,
                    null,
                    null,
                    "1");
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getDouble(cursor.getColumnIndexOrThrow(COLUMN_DEBT));
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return 0.0;
    }

    public long insertDebtUpdate(long customerId, long billId, double debtChange, double resultingBalance,
                                 double billedAmount, double paidAmount, String dueDate, String note) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_CUSTOMER_ID, customerId);
        values.put(COLUMN_DEBT_UPDATE_BILL_ID, billId > 0 ? billId : null);
        values.put(COLUMN_DEBT_UPDATE_CHANGE_AMOUNT, debtChange);
        values.put(COLUMN_DEBT_UPDATE_RESULTING_BALANCE, resultingBalance);
        values.put(COLUMN_DEBT_UPDATE_BILLED_AMOUNT, billedAmount);
        values.put(COLUMN_DEBT_UPDATE_PAID_AMOUNT, paidAmount);
        values.put(COLUMN_DEBT_UPDATE_DUE_DATE, dueDate);
        values.put(COLUMN_DEBT_UPDATE_NOTE, note);
        return db.insert(TABLE_DEBT_UPDATES, null, values);
    }

    public long insertDebtUpdateWithDate(long customerId, long billId, double debtChange, double resultingBalance,
                                         double billedAmount, double paidAmount, String dueDate, String note, String createdAt) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_CUSTOMER_ID, customerId);
        values.put(COLUMN_DEBT_UPDATE_BILL_ID, billId > 0 ? billId : null);
        values.put(COLUMN_DEBT_UPDATE_CHANGE_AMOUNT, debtChange);
        values.put(COLUMN_DEBT_UPDATE_RESULTING_BALANCE, resultingBalance);
        values.put(COLUMN_DEBT_UPDATE_BILLED_AMOUNT, billedAmount);
        values.put(COLUMN_DEBT_UPDATE_PAID_AMOUNT, paidAmount);
        values.put(COLUMN_DEBT_UPDATE_DUE_DATE, dueDate);
        values.put(COLUMN_DEBT_UPDATE_NOTE, note);
        if (!TextUtils.isEmpty(createdAt)) {
            values.put(COLUMN_DEBT_UPDATE_CREATED_AT, createdAt);
        }
        return db.insert(TABLE_DEBT_UPDATES, null, values);
    }

    public Cursor fetchDebtUpdatesForCustomer(long customerId) {
        SQLiteDatabase db = this.getReadableDatabase();
        return db.query(TABLE_DEBT_UPDATES,
                null,
                COLUMN_CUSTOMER_ID + " = ?",
                new String[]{String.valueOf(customerId)},
                null,
                null,
                "datetime(" + COLUMN_DEBT_UPDATE_CREATED_AT + ") DESC, " + COLUMN_ID + " DESC");
    }

    public String getCustomerPhoneById(long customerId) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = null;
        try {
            cursor = db.query(TABLE_CUSTOMERS,
                    new String[]{COLUMN_PHONE},
                    COLUMN_ID + " = ?",
                    new String[]{String.valueOf(customerId)},
                    null,
                    null,
                    null,
                    "1");
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_PHONE));
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        return "";
    }

    public long insertOrGetCustomer(String name, String phone, String village) {
        SQLiteDatabase db = this.getWritableDatabase();
        long customerId = -1;
        Cursor cursor = null;
        Log.d("Database", "Checking for customer with phone: " + phone);
        try {
            cursor = db.query(TABLE_CUSTOMERS, new String[]{COLUMN_ID}, COLUMN_PHONE + " = ?", new String[]{phone}, null, null, null, "1");
            if (cursor != null && cursor.moveToFirst()) {
                int idIndex = cursor.getColumnIndex(COLUMN_ID);
                if (idIndex != -1) {
                    customerId = cursor.getLong(idIndex);
                    ContentValues updateValues = new ContentValues();
                    updateValues.put(COLUMN_NAME, name);
                    updateValues.put(COLUMN_VILLAGE, village);
                    db.update(TABLE_CUSTOMERS, updateValues, COLUMN_ID + " = ?", new String[]{String.valueOf(customerId)});
                    Log.d("Database", "Customer found with ID: " + customerId + ". Updated name/village from latest bill input.");
                    return customerId;
                }
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }

        // If we've reached here, the customer was not found.
        Log.d("Database", "Customer not found. Inserting new customer: " + name);
        ContentValues insertValues = new ContentValues();
        insertValues.put(COLUMN_NAME, name);
        insertValues.put(COLUMN_PHONE, phone);
        insertValues.put(COLUMN_VILLAGE, village);
        insertValues.put(COLUMN_DEBT, 0.0);
        long newId = db.insert(TABLE_CUSTOMERS, null, insertValues);
        if (newId == -1) {
            Log.e("Database", "Failed to insert new customer: " + name);
        } else {
            Log.i("Database", "Inserted new customer ID: " + newId);
        }
        return newId;
    }

    public Cursor getCustomerByPhone(String phone) {
        SQLiteDatabase db = this.getReadableDatabase();
        Log.d("Database", "Fetching customer by phone: " + phone);
        return db.query(TABLE_CUSTOMERS, null, COLUMN_PHONE + " = ?", new String[]{phone}, null, null, null);
    }

    public Cursor fetchCustomers() {
        SQLiteDatabase db = this.getReadableDatabase();
        Log.d("Database", "Fetching all customers.");
        return db.query(TABLE_CUSTOMERS, null, null, null, null, null, COLUMN_NAME + " ASC");
    }

    public Cursor searchCustomersByName(String prefix, int limit) {
        SQLiteDatabase db = this.getReadableDatabase();
        String safePrefix = prefix == null ? "" : prefix.trim();
        String safeLimit = String.valueOf(Math.max(1, limit));
        return db.query(
                TABLE_CUSTOMERS,
                new String[]{COLUMN_ID, COLUMN_NAME, COLUMN_PHONE, COLUMN_VILLAGE, COLUMN_DEBT},
                COLUMN_NAME + " LIKE ?",
                new String[]{safePrefix + "%"},
                null,
                null,
                COLUMN_NAME + " ASC",
                safeLimit
        );
    }

    public Cursor searchCustomersByPhone(String prefix, int limit) {
        SQLiteDatabase db = this.getReadableDatabase();
        String safePrefix = prefix == null ? "" : prefix.trim();
        String safeLimit = String.valueOf(Math.max(1, limit));
        return db.query(
                TABLE_CUSTOMERS,
                new String[]{COLUMN_ID, COLUMN_NAME, COLUMN_PHONE, COLUMN_VILLAGE, COLUMN_DEBT},
                COLUMN_PHONE + " LIKE ?",
                new String[]{safePrefix + "%"},
                null,
                null,
                COLUMN_NAME + " ASC",
                safeLimit
        );
    }

    public Cursor fetchRecentCustomers(int limit) {
        SQLiteDatabase db = this.getReadableDatabase();
        String safeLimit = String.valueOf(Math.max(1, limit));
        String query = "SELECT "
                + "c." + COLUMN_ID + " AS customer_id, "
                + "c." + COLUMN_NAME + " AS name, "
                + "c." + COLUMN_PHONE + " AS phone, "
                + "c." + COLUMN_VILLAGE + " AS village, "
                + "c." + COLUMN_DEBT + " AS debt, "
                + "MAX(b." + COLUMN_BILL_DATE + ") AS last_bill_date "
                + "FROM " + TABLE_CUSTOMERS + " c "
                + "LEFT JOIN " + TABLE_BILLS + " b ON c." + COLUMN_ID + " = b." + COLUMN_CUSTOMER_ID + " "
                + "GROUP BY c." + COLUMN_ID + ", c." + COLUMN_NAME + ", c." + COLUMN_PHONE + ", c." + COLUMN_VILLAGE + ", c." + COLUMN_DEBT + " "
                + "ORDER BY CASE WHEN last_bill_date IS NULL THEN 1 ELSE 0 END, last_bill_date DESC "
                + "LIMIT " + safeLimit;
        return db.rawQuery(query, null);
    }

    public boolean deleteCustomer(int id) {
        SQLiteDatabase db = this.getWritableDatabase();

        // Check for existing bills for this customer
        try (Cursor cursor = db.query(TABLE_BILLS, new String[]{COLUMN_ID}, COLUMN_CUSTOMER_ID + " = ?", new String[]{String.valueOf(id)}, null, null, null, "1")) {
            if (cursor != null && cursor.getCount() > 0) {
                Log.w("Database", "Attempt to delete customer ID " + id + " who has existing bills. Deletion aborted.");
                return false; // Bills exist, do not delete
            }
        }

        // If no bills, proceed with deletion
        Log.w("Database", "Deleting customer ID: " + id);
        int rows = db.delete(TABLE_CUSTOMERS, COLUMN_ID + " = ?", new String[]{String.valueOf(id)});
        if (rows > 0) {
            Log.i("Database", "Successfully deleted customer ID: " + id);
            return true; // Deletion successful
        } else {
            Log.w("Database", "Failed to delete customer ID " + id + " (no rows affected).");
            return false; // Deletion failed
        }
    }

    public List<CustomerDuplicateFinder.CustomerCandidate> fetchCustomerCandidatesForCleanup() {
        List<CustomerDuplicateFinder.CustomerCandidate> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        String query = "SELECT "
                + "c." + COLUMN_ID + ", "
                + "c." + COLUMN_NAME + ", "
                + "c." + COLUMN_PHONE + ", "
                + "c." + COLUMN_VILLAGE + ", "
                + "c." + COLUMN_DEBT + ", "
                + "(SELECT COUNT(*) FROM " + TABLE_BILLS + " b WHERE b." + COLUMN_CUSTOMER_ID + " = c." + COLUMN_ID + ") AS bill_count, "
                + "(SELECT COUNT(*) FROM " + TABLE_CUSTOM_ORDERS + " o WHERE o." + COLUMN_CUSTOMER_ID + " = c." + COLUMN_ID + ") AS order_count, "
                + "(SELECT COUNT(*) FROM " + TABLE_GOLD_SCHEMES + " s WHERE s." + COLUMN_CUSTOMER_ID + " = c." + COLUMN_ID + ") AS scheme_count "
                + "FROM " + TABLE_CUSTOMERS + " c "
                + "ORDER BY c." + COLUMN_ID + " ASC";
        try (Cursor cursor = db.rawQuery(query, null)) {
            while (cursor.moveToNext()) {
                list.add(new CustomerDuplicateFinder.CustomerCandidate(
                        cursor.getInt(0),
                        cursor.getString(1),
                        cursor.getString(2),
                        cursor.getString(3),
                        cursor.getDouble(4),
                        cursor.getInt(5),
                        cursor.getInt(6),
                        cursor.getInt(7)
                ));
            }
        } catch (Exception e) {
            Log.e("Database", "Error fetching customer cleanup candidates", e);
        }
        return list;
    }

    public boolean mergeCustomers(int primaryId, List<Integer> secondaryIds) {
        if (secondaryIds == null || secondaryIds.isEmpty()) return false;

        List<Integer> distinctSecondaries = new ArrayList<>();
        for (Integer secId : secondaryIds) {
            if (secId != null && secId != primaryId && !distinctSecondaries.contains(secId)) {
                distinctSecondaries.add(secId);
            }
        }
        if (distinctSecondaries.isEmpty()) return false;

        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            String primaryName;
            String primaryPhone;
            String primaryVillage;
            double totalDebt;
            String primaryPhoto;

            try (Cursor c = db.query(
                    TABLE_CUSTOMERS,
                    new String[]{COLUMN_NAME, COLUMN_PHONE, COLUMN_VILLAGE, COLUMN_DEBT, COLUMN_CUSTOMER_PHOTO},
                    COLUMN_ID + " = ?",
                    new String[]{String.valueOf(primaryId)},
                    null, null, null)) {
                if (!c.moveToFirst()) {
                    return false;
                }
                primaryName = c.getString(0);
                primaryPhone = c.getString(1);
                primaryVillage = c.getString(2);
                totalDebt = c.getDouble(3);
                primaryPhoto = c.getString(4);
            }

            List<Integer> existingSecondaries = new ArrayList<>();
            for (int secId : distinctSecondaries) {
                try (Cursor c = db.query(
                        TABLE_CUSTOMERS,
                        new String[]{COLUMN_VILLAGE, COLUMN_DEBT, COLUMN_CUSTOMER_PHOTO},
                        COLUMN_ID + " = ?",
                        new String[]{String.valueOf(secId)},
                        null, null, null)) {
                    if (c != null && c.moveToFirst()) {
                        existingSecondaries.add(secId);
                        String secVillage = c.getString(0);
                        totalDebt += c.getDouble(1);
                        String secPhoto = c.getString(2);
                        if ((primaryVillage == null || primaryVillage.trim().isEmpty())
                                && secVillage != null && !secVillage.trim().isEmpty()) {
                            primaryVillage = secVillage.trim();
                        }
                        if ((primaryPhoto == null || primaryPhoto.trim().isEmpty())
                                && secPhoto != null && !secPhoto.trim().isEmpty()) {
                            primaryPhoto = secPhoto.trim();
                        }
                    }
                }
            }

            if (existingSecondaries.isEmpty()) {
                return false;
            }

            for (int secId : existingSecondaries) {
                String[] secArg = new String[]{String.valueOf(secId)};

                ContentValues billCv = new ContentValues();
                billCv.put(COLUMN_CUSTOMER_ID, primaryId);
                db.update(TABLE_BILLS, billCv, COLUMN_CUSTOMER_ID + " = ?", secArg);

                ContentValues debtCv = new ContentValues();
                debtCv.put(COLUMN_CUSTOMER_ID, primaryId);
                db.update(TABLE_DEBT_UPDATES, debtCv, COLUMN_CUSTOMER_ID + " = ?", secArg);

                ContentValues childCustomerCv = new ContentValues();
                childCustomerCv.put(COLUMN_CUSTOMER_ID, primaryId);
                db.update(TABLE_CUSTOM_ORDERS, childCustomerCv, COLUMN_CUSTOMER_ID + " = ?", secArg);
                db.update(TABLE_GOLD_SCHEMES, childCustomerCv, COLUMN_CUSTOMER_ID + " = ?", secArg);

                db.delete(TABLE_CUSTOMERS, COLUMN_ID + " = ?", secArg);
            }

            // Normalize primary phone only after secondaries are deleted to avoid UNIQUE(phone) collision
            String finalPhone = primaryPhone;
            String cleanedPhone = CustomerDuplicateFinder.normalizeIndianPhoneDisplay(primaryPhone);
            if (!cleanedPhone.isEmpty() && !cleanedPhone.equals(primaryPhone)) {
                boolean collision = false;
                try (Cursor c = db.query(
                        TABLE_CUSTOMERS,
                        new String[]{COLUMN_ID},
                        COLUMN_PHONE + " = ? AND " + COLUMN_ID + " != ?",
                        new String[]{cleanedPhone, String.valueOf(primaryId)},
                        null, null, null, "1")) {
                    if (c != null && c.moveToFirst()) {
                        collision = true;
                    }
                }
                if (!collision) {
                    finalPhone = cleanedPhone;
                }
            }

            if (Math.abs(totalDebt) < 0.001) {
                totalDebt = 0.0;
            }

            ContentValues primaryCv = new ContentValues();
            primaryCv.put(COLUMN_VILLAGE, primaryVillage);
            primaryCv.put(COLUMN_PHONE, finalPhone);
            primaryCv.put(COLUMN_DEBT, totalDebt);
            if (primaryPhoto != null && !primaryPhoto.trim().isEmpty()) {
                primaryCv.put(COLUMN_CUSTOMER_PHOTO, primaryPhoto);
            }
            db.update(TABLE_CUSTOMERS, primaryCv, COLUMN_ID + " = ?", new String[]{String.valueOf(primaryId)});

            ContentValues syncChildCv = new ContentValues();
            syncChildCv.put(COLUMN_ORDER_CUSTOMER_NAME, primaryName);
            syncChildCv.put(COLUMN_ORDER_CUSTOMER_PHONE, finalPhone);
            syncChildCv.put(COLUMN_ORDER_CUSTOMER_VILLAGE, primaryVillage);
            String[] primaryArg = new String[]{String.valueOf(primaryId)};
            db.update(TABLE_CUSTOM_ORDERS, syncChildCv, COLUMN_CUSTOMER_ID + " = ?", primaryArg);
            db.update(TABLE_GOLD_SCHEMES, syncChildCv, COLUMN_CUSTOMER_ID + " = ?", primaryArg);

            db.setTransactionSuccessful();
            return true;
        } catch (Exception e) {
            Log.e("Database", "Error merging customers into primary ID " + primaryId, e);
            return false;
        } finally {
            db.endTransaction();
        }
    }

    public int normalizeSafeCustomerPhones() {
        List<CustomerDuplicateFinder.CustomerCandidate> candidates = fetchCustomerCandidatesForCleanup();
        List<CustomerDuplicateFinder.PhoneCleanupItem> items = CustomerDuplicateFinder.findMessyPhones(candidates);
        if (items.isEmpty()) return 0;

        SQLiteDatabase db = this.getWritableDatabase();
        int updatedCount = 0;
        db.beginTransaction();
        try {
            for (CustomerDuplicateFinder.PhoneCleanupItem item : items) {
                ContentValues cv = new ContentValues();
                cv.put(COLUMN_PHONE, item.cleanedPhone);
                int rows = db.update(TABLE_CUSTOMERS, cv, COLUMN_ID + " = ?", new String[]{String.valueOf(item.customerId)});
                if (rows > 0) {
                    updatedCount += rows;
                    ContentValues childCv = new ContentValues();
                    childCv.put(COLUMN_ORDER_CUSTOMER_PHONE, item.cleanedPhone);
                    String[] custArg = new String[]{String.valueOf(item.customerId)};
                    db.update(TABLE_CUSTOM_ORDERS, childCv, COLUMN_CUSTOMER_ID + " = ?", custArg);
                    db.update(TABLE_GOLD_SCHEMES, childCv, COLUMN_CUSTOMER_ID + " = ?", custArg);
                }
            }
            db.setTransactionSuccessful();
        } catch (Exception e) {
            Log.e("Database", "Error normalizing customer phones", e);
            return 0;
        } finally {
            db.endTransaction();
        }
        return updatedCount;
    }

    public long insertBill(long customerId, double calcGoldRate, double calcSilverRate, double finalTotalAmount, double gstPercent, String paymentMode, String paymentDetails, List<SelectedItem> items, String returnItemType, double returnItemWeight, double returnItemDeductAmount) {
        List<ReturnItem> returnItems = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.GINGERBREAD) {
            if (returnItemType != null && !returnItemType.isEmpty()) {
                returnItems.add(new ReturnItem(returnItemType, returnItemWeight, returnItemDeductAmount));
            }
        }
        return insertBill(customerId, calcGoldRate, calcSilverRate, finalTotalAmount, gstPercent, paymentMode, paymentDetails, items, returnItems, null, 0.0, finalTotalAmount, finalTotalAmount);
    }

    @RequiresApi(api = Build.VERSION_CODES.GINGERBREAD)
    public long insertBill(long customerId, double calcGoldRate, double calcSilverRate, double finalTotalAmount, double gstPercent, String paymentMode, String paymentDetails, List<SelectedItem> items, String returnItemType, double returnItemWeight, double returnItemDeductAmount, String debtDueDate, double debtAmount) {
        List<ReturnItem> returnItems = new ArrayList<>();
        if (returnItemType != null && !returnItemType.isEmpty()) {
            returnItems.add(new ReturnItem(returnItemType, returnItemWeight, returnItemDeductAmount));
        }
        return insertBill(customerId, calcGoldRate, calcSilverRate, finalTotalAmount, gstPercent, paymentMode, paymentDetails, items, returnItems, debtDueDate, debtAmount, finalTotalAmount, finalTotalAmount);
    }

    public long insertBill(long customerId, double calcGoldRate, double calcSilverRate, double finalTotalAmount, double gstPercent, String paymentMode, String paymentDetails, List<SelectedItem> items, List<ReturnItem> returnItems, String debtDueDate, double debtAmount, double billedAmount, double paidAmount) {
        return insertBill(null, customerId, calcGoldRate, calcSilverRate, finalTotalAmount, gstPercent, paymentMode, paymentDetails, items, returnItems, debtDueDate, debtAmount, billedAmount, paidAmount);
    }

    public long insertBill(Integer explicitBillId, long customerId, double calcGoldRate, double calcSilverRate, double finalTotalAmount, double gstPercent, String paymentMode, String paymentDetails, List<SelectedItem> items, List<ReturnItem> returnItems, String debtDueDate, double debtAmount, double billedAmount, double paidAmount, String pdcDate, String billType) {
        SQLiteDatabase db = this.getWritableDatabase();
        long billId = -1;
        db.beginTransaction();
        try {
            ContentValues values = new ContentValues();
            if (explicitBillId != null) {
                values.put(COLUMN_ID, explicitBillId);
            }
            values.put(COLUMN_CUSTOMER_ID, customerId);
            values.put(COLUMN_CALCULATED_GOLD_RATE, calcGoldRate);
            values.put(COLUMN_CALCULATED_SILVER_RATE, calcSilverRate);
            values.put(COLUMN_TOTAL_AMOUNT, finalTotalAmount);
            values.put(COLUMN_BILLED_AMOUNT, billedAmount);
            values.put(COLUMN_PAID_AMOUNT, paidAmount);
            values.put(COLUMN_GST_PERCENT, gstPercent);
            values.put(COLUMN_PAYMENT_MODE, paymentMode);
            values.put(COLUMN_PAYMENT_DETAILS, paymentDetails);

            if (returnItems != null && !returnItems.isEmpty()) {
                values.put(COLUMN_RETURN_ITEM_TYPE, returnItems.get(0).getType());
                values.put(COLUMN_RETURN_ITEM_WEIGHT, returnItems.get(0).getWeight());
                values.put(COLUMN_RETURN_ITEM_DEDUCT_AMOUNT, returnItems.get(0).getDeductAmount());
            }

            values.put(COLUMN_DEBT_DUE_DATE, debtDueDate);
            values.put(COLUMN_DEBT_AMOUNT, debtAmount);
            values.put(COLUMN_PDC_DATE, pdcDate);
            values.put(COLUMN_BILL_TYPE, billType);

            billId = db.insert(TABLE_BILLS, null, values);

            if (billId != -1) {
                if (items != null && !items.isEmpty()) {
                    ContentValues soldCv = new ContentValues();
                    soldCv.put(COLUMN_IS_SOLD, 1);
                    for (SelectedItem item : items) {
                        insertBillItemInternal(db, billId, item.getId());
                        db.update(TABLE_ITEMS, soldCv, COLUMN_ID + " = ?", new String[]{String.valueOf(item.getId())});
                    }
                }

                if (returnItems != null && !returnItems.isEmpty()) {
                    for (ReturnItem returnItem : returnItems) {
                        insertBillReturnItemInternal(db, billId, returnItem);
                    }
                }
                db.setTransactionSuccessful();
            }
        } catch (Exception e) {
            Log.e("Database", "Error inserting bill in transaction", e);
        } finally {
            db.endTransaction();
        }
        return billId;
    }

    public long insertBill(Integer explicitBillId, long customerId, double calcGoldRate, double calcSilverRate, double finalTotalAmount, double gstPercent, String paymentMode, String paymentDetails, List<SelectedItem> items, List<ReturnItem> returnItems, String debtDueDate, double debtAmount, double billedAmount, double paidAmount) {
        return insertBill(explicitBillId, customerId, calcGoldRate, calcSilverRate, finalTotalAmount, gstPercent, paymentMode, paymentDetails, items, returnItems, debtDueDate, debtAmount, billedAmount, paidAmount, null, "Estimate");
    }

    private void insertBillReturnItemInternal(SQLiteDatabase db, long billId, ReturnItem item) {
        ContentValues values = new ContentValues();
        values.put(COLUMN_BILL_ID, billId);
        values.put(COLUMN_RETURN_TYPE, item.getType());
        values.put(COLUMN_RETURN_WEIGHT, item.getWeight());
        values.put(COLUMN_RETURN_DEDUCT_AMOUNT, item.getDeductAmount());
        db.insert(TABLE_BILL_RETURN_ITEMS, null, values);
    }

    private void insertBillItemInternal(SQLiteDatabase db, long billId, int itemId) {
        ContentValues values = new ContentValues();
        values.put(COLUMN_BILL_ID, billId);
        values.put(COLUMN_ITEM_ID, itemId);
        db.insert(TABLE_BILL_ITEMS, null, values);
    }

    public void insertBillReturnItem(long billId, ReturnItem item) {
        insertBillReturnItemInternal(getWritableDatabase(), billId, item);
    }

    public void insertBillItem(long billId, int itemId) {
        insertBillItemInternal(getWritableDatabase(), billId, itemId);
    }

    public Cursor fetchBillHistory() {
        SQLiteDatabase db = this.getReadableDatabase();
        Log.d("Database", "Fetching bill history summary.");
        String query = "SELECT " +
                "b." + COLUMN_ID + ", " +
                "c." + COLUMN_NAME + ", " +
                "b." + COLUMN_BILL_DATE + ", " +
                "b." + COLUMN_TOTAL_AMOUNT + ", " +
                "b." + COLUMN_DEBT_AMOUNT + ", " +
                "b." + COLUMN_PAID_AMOUNT + ", " +
                "IFNULL(b." + COLUMN_BILL_TYPE + ", 'Estimate') AS " + COLUMN_BILL_TYPE + ", " +
                "IFNULL(b." + COLUMN_PAYMENT_MODE + ", 'Cash') AS " + COLUMN_PAYMENT_MODE +
                " FROM " + TABLE_BILLS + " b" +
                " JOIN " + TABLE_CUSTOMERS + " c ON b." + COLUMN_CUSTOMER_ID + " = c." + COLUMN_ID +
                " WHERE IFNULL(b." + COLUMN_BILL_IS_ARCHIVED + ", 0) = 0" +
                " ORDER BY b." + COLUMN_ID + " DESC";
        return db.rawQuery(query, null);
    }

    public Cursor fetchArchivedBillHistory() {
        SQLiteDatabase db = this.getReadableDatabase();
        String query = "SELECT " +
                "b." + COLUMN_ID + ", " +
                "c." + COLUMN_NAME + ", " +
                "b." + COLUMN_BILL_DATE + ", " +
                "b." + COLUMN_TOTAL_AMOUNT + ", " +
                "b." + COLUMN_DEBT_AMOUNT + ", " +
                "b." + COLUMN_PAID_AMOUNT + ", " +
                "IFNULL(b." + COLUMN_BILL_TYPE + ", 'Estimate') AS " + COLUMN_BILL_TYPE + ", " +
                "IFNULL(b." + COLUMN_PAYMENT_MODE + ", 'Cash') AS " + COLUMN_PAYMENT_MODE +
                " FROM " + TABLE_BILLS + " b" +
                " JOIN " + TABLE_CUSTOMERS + " c ON b." + COLUMN_CUSTOMER_ID + " = c." + COLUMN_ID +
                " WHERE IFNULL(b." + COLUMN_BILL_IS_ARCHIVED + ", 0) = 1" +
                " ORDER BY b." + COLUMN_ID + " DESC";
        return db.rawQuery(query, null);
    }

    public int archiveSettledBillsOlderThanMonths(int months) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_BILL_IS_ARCHIVED, 1);
        String where = "IFNULL(" + COLUMN_BILL_IS_ARCHIVED + ", 0) = 0 AND ABS(IFNULL(" + COLUMN_DEBT_AMOUNT + ", 0)) <= 0.01"
                + " AND datetime(" + COLUMN_BILL_DATE + ") < datetime('now', ?)";
        return db.update(TABLE_BILLS, values, where, new String[]{"-" + Math.max(1, months) + " months"});
    }

    public int setBillArchived(int billId, boolean archived) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_BILL_IS_ARCHIVED, archived ? 1 : 0);
        return db.update(TABLE_BILLS, values, COLUMN_ID + " = ?", new String[]{String.valueOf(billId)});
    }

    public int countArchivedBills() {
        SQLiteDatabase db = this.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT COUNT(1) FROM " + TABLE_BILLS + " WHERE IFNULL(" + COLUMN_BILL_IS_ARCHIVED + ", 0) = 1", null)) {
            if (c != null && c.moveToFirst()) return c.getInt(0);
        } catch (Exception ignored) {}
        return 0;
    }

    public String getBillIdsForCustomer(long customerId) {
        SQLiteDatabase db = this.getReadableDatabase();
        ArrayList<String> billIds = new ArrayList<>();
        Log.d("Database", "Fetching bill IDs for customer ID: " + customerId);
        Cursor cursor = db.query(TABLE_BILLS, new String[]{COLUMN_ID}, COLUMN_CUSTOMER_ID + " = ?", new String[]{String.valueOf(customerId)}, null, null, COLUMN_ID + " DESC");

        if (cursor != null) {
            try {
                if (cursor.moveToFirst()) {
                    int idCol = cursor.getColumnIndexOrThrow(COLUMN_ID);
                    do {
                        billIds.add(String.valueOf(cursor.getInt(idCol)));
                    } while (cursor.moveToNext());
                }
            } finally {
                cursor.close();
            }
        }
        Log.d("Database", "Found bill IDs: [" + TextUtils.join(", ", billIds) + "] for customer ID: " + customerId);
        return TextUtils.join(", ", billIds);
    }

    public Cursor getBillDetails(long billId) {
        SQLiteDatabase db = this.getReadableDatabase();
        Log.d("Database", "Fetching details for bill ID: " + billId);
        String query = "SELECT " +
                "b." + COLUMN_ID + ", " +
                "b." + COLUMN_CUSTOMER_ID + ", " +
                "c." + COLUMN_NAME + ", " +
                "c." + COLUMN_PHONE + ", " +
                "c." + COLUMN_VILLAGE + ", " +
                "b." + COLUMN_BILL_DATE + ", " +
                "b." + COLUMN_CALCULATED_GOLD_RATE + ", " +
                "b." + COLUMN_CALCULATED_SILVER_RATE + ", " +
                "b." + COLUMN_TOTAL_AMOUNT + ", " +
                "b." + COLUMN_BILLED_AMOUNT + ", " +
                "b." + COLUMN_PAID_AMOUNT + ", " +
                "b." + COLUMN_GST_PERCENT + ", " +
                "b." + COLUMN_PAYMENT_MODE + ", " +
                "b." + COLUMN_PAYMENT_DETAILS + ", " +
                "b." + COLUMN_RETURN_ITEM_TYPE + ", " +
                "b." + COLUMN_RETURN_ITEM_WEIGHT + ", " +
                "b." + COLUMN_RETURN_ITEM_DEDUCT_AMOUNT + ", " +
                "b." + COLUMN_DEBT_DUE_DATE + ", " +
                "b." + COLUMN_DEBT_AMOUNT + ", " +
                "b." + COLUMN_PDC_DATE + ", " +
                "b." + COLUMN_BILL_TYPE +
                " FROM " + TABLE_BILLS + " b" +
                " JOIN " + TABLE_CUSTOMERS + " c ON b." + COLUMN_CUSTOMER_ID + " = c." + COLUMN_ID +
                " WHERE b." + COLUMN_ID + " = ?";

        String[] selectionArgs = {String.valueOf(billId)};
        return db.rawQuery(query, selectionArgs);
    }

    public Cursor getItemsForBill(long billId) {
        SQLiteDatabase db = this.getReadableDatabase();
        Log.d("Database", "Fetching items for bill ID: " + billId);
        String query = "SELECT " +
                "i." + COLUMN_ID + ", " +
                "i." + COLUMN_NAME + ", " +
                "i." + COLUMN_WEIGHT + ", " +
                "i." + COLUMN_TYPE +
                " FROM " + TABLE_BILL_ITEMS + " bi" +
                " JOIN " + TABLE_ITEMS + " i ON bi." + COLUMN_ITEM_ID + " = i." + COLUMN_ID +
                " WHERE bi." + COLUMN_BILL_ID + " = ?";

        String[] selectionArgs = {String.valueOf(billId)};
        Cursor cursor = db.rawQuery(query, selectionArgs);
        if (cursor != null) {
            Log.d("Database", "Found " + cursor.getCount() + " items for bill ID: " + billId);
        } else {
            Log.w("Database", "Cursor is null when fetching items for bill ID: " + billId);
        }
        return cursor;
    }

    public Cursor getReturnItemsForBill(long billId) {
        SQLiteDatabase db = this.getReadableDatabase();
        String query = "SELECT " +
                COLUMN_RETURN_TYPE + ", " +
                COLUMN_RETURN_WEIGHT + ", " +
                COLUMN_RETURN_DEDUCT_AMOUNT +
                " FROM " + TABLE_BILL_RETURN_ITEMS +
                " WHERE " + COLUMN_BILL_ID + " = ?";
        return db.rawQuery(query, new String[]{String.valueOf(billId)});
    }

    public void clearAllDataForImport(SQLiteDatabase db) {
        db.delete(TABLE_SCHEME_INSTALLMENTS, null, null);
        db.delete(TABLE_GOLD_SCHEMES, null, null);
        db.delete(TABLE_DEBT_PAYMENTS, null, null);
        db.delete(TABLE_BILL_RETURN_ITEMS, null, null);
        db.delete(TABLE_BILL_ITEMS, null, null);
        db.delete(TABLE_DEBT_UPDATES, null, null);
        db.delete(TABLE_BILLS, null, null);
        db.delete(TABLE_CUSTOMERS, null, null);
        db.delete(TABLE_ITEMS, null, null);
        db.delete(TABLE_NOTIFICATION_HISTORY, null, null);
        db.delete(TABLE_CUSTOM_ORDERS, null, null);
        try {
            db.execSQL("DELETE FROM sqlite_sequence WHERE name IN ('" + TABLE_SCHEME_INSTALLMENTS + "','" + TABLE_GOLD_SCHEMES + "','" + TABLE_DEBT_PAYMENTS + "','" + TABLE_BILL_RETURN_ITEMS + "','" + TABLE_BILL_ITEMS + "','" + TABLE_DEBT_UPDATES + "','" + TABLE_BILLS + "','" + TABLE_CUSTOMERS + "','" + TABLE_ITEMS + "','" + TABLE_NOTIFICATION_HISTORY + "','" + TABLE_CUSTOM_ORDERS + "')");
        } catch (Exception ignored) {
            // sqlite_sequence may not exist if no AUTOINCREMENT rows have been inserted yet
        }
    }

    public long upsertCustomerForImport(SQLiteDatabase db, String name, String phone, String village, double debt) {
        String safePhone = phone == null ? "" : phone.trim();
        String safeName = name == null ? "Unknown" : name.trim();
        String safeVillage = village == null ? "" : village.trim();

        Cursor cursor = null;
        try {
            cursor = db.query(TABLE_CUSTOMERS, new String[]{COLUMN_ID}, COLUMN_PHONE + " = ?", new String[]{safePhone}, null, null, null, "1");
            if (cursor != null && cursor.moveToFirst()) {
                long existingId = cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_ID));
                ContentValues updateValues = new ContentValues();
                updateValues.put(COLUMN_NAME, safeName);
                updateValues.put(COLUMN_VILLAGE, safeVillage);
                updateValues.put(COLUMN_DEBT, debt);
                db.update(TABLE_CUSTOMERS, updateValues, COLUMN_ID + " = ?", new String[]{String.valueOf(existingId)});
                return existingId;
            }
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }

        ContentValues values = new ContentValues();
        values.put(COLUMN_NAME, safeName);
        values.put(COLUMN_PHONE, safePhone);
        values.put(COLUMN_VILLAGE, safeVillage);
        values.put(COLUMN_DEBT, debt);
        return db.insert(TABLE_CUSTOMERS, null, values);
    }

    public long insertItemForImport(SQLiteDatabase db, Integer explicitId, String name, double weight, String type, boolean isSold) {
        ContentValues values = new ContentValues();
        if (explicitId != null) {
            values.put(COLUMN_ID, explicitId);
        }
        values.put(COLUMN_NAME, name);
        values.put(COLUMN_WEIGHT, weight);
        values.put(COLUMN_TYPE, type);
        values.put(COLUMN_IS_SOLD, isSold ? 1 : 0);
        return db.insert(TABLE_ITEMS, null, values);
    }

    public long insertBillForImport(SQLiteDatabase db,
                                    Integer explicitBillId,
                                    long customerId,
                                    double totalAmount,
                                    double gstPercent,
                                    String paymentMode,
                                    String paymentDetails,
                                    String billDate,
                                    String billType) {
        ContentValues values = new ContentValues();
        if (explicitBillId != null) {
            values.put(COLUMN_ID, explicitBillId);
        }
        values.put(COLUMN_CUSTOMER_ID, customerId);
        values.put(COLUMN_CALCULATED_GOLD_RATE, 0.0);
        values.put(COLUMN_CALCULATED_SILVER_RATE, 0.0);
        values.put(COLUMN_TOTAL_AMOUNT, totalAmount);
        values.put(COLUMN_BILLED_AMOUNT, totalAmount);
        values.put(COLUMN_PAID_AMOUNT, totalAmount);
        values.put(COLUMN_GST_PERCENT, gstPercent);
        values.put(COLUMN_PAYMENT_MODE, paymentMode == null ? "Cash" : paymentMode);
        values.put(COLUMN_PAYMENT_DETAILS, paymentDetails == null ? "" : paymentDetails);
        if (!TextUtils.isEmpty(billDate)) {
            values.put(COLUMN_BILL_DATE, billDate);
        }
        values.put(COLUMN_RETURN_ITEM_TYPE, (String) null);
        values.put(COLUMN_RETURN_ITEM_WEIGHT, 0.0);
        values.put(COLUMN_RETURN_ITEM_DEDUCT_AMOUNT, 0.0);
        values.put(COLUMN_DEBT_DUE_DATE, (String) null);
        values.put(COLUMN_DEBT_AMOUNT, 0.0);
        values.put(COLUMN_BILL_TYPE, billType != null ? billType : "Estimate");
        return db.insert(TABLE_BILLS, null, values);
    }

    public Cursor fetchCustomersWithDebt() {
        SQLiteDatabase db = this.getReadableDatabase();
        return db.query(TABLE_CUSTOMERS, null, COLUMN_DEBT + " > ?", new String[]{"0"}, null, null, COLUMN_DEBT + " DESC");
    }

    public Cursor fetchDueDebtBills(String dueDateIso) {
        SQLiteDatabase db = this.getReadableDatabase();
        String query = "SELECT b." + COLUMN_ID + " AS bill_id, c." + COLUMN_ID + " AS customer_id, c." + COLUMN_NAME + " AS name, c." + COLUMN_PHONE + " AS phone, b." + COLUMN_DEBT_AMOUNT + " AS debt_amount, b." + COLUMN_DEBT_DUE_DATE + " AS debt_due_date" +
                " FROM " + TABLE_BILLS + " b" +
                " JOIN " + TABLE_CUSTOMERS + " c ON b." + COLUMN_CUSTOMER_ID + " = c." + COLUMN_ID +
                " WHERE b." + COLUMN_DEBT_AMOUNT + " > 0 AND b." + COLUMN_DEBT_DUE_DATE + " = ?";
        return db.rawQuery(query, new String[]{dueDateIso});
    }

    public Cursor fetchDuePdcBills(String todayIso, String tomorrowIso) {
        SQLiteDatabase db = this.getReadableDatabase();
        String query = "SELECT b." + COLUMN_ID + " AS bill_id, c." + COLUMN_ID + " AS customer_id, " +
                "c." + COLUMN_NAME + " AS name, c." + COLUMN_PHONE + " AS phone, " +
                "b." + COLUMN_BILLED_AMOUNT + " AS billed_amount, b." + COLUMN_TOTAL_AMOUNT + " AS total_amount, " +
                "b." + COLUMN_DEBT_AMOUNT + " AS debt_amount, b." + COLUMN_PDC_DATE + " AS pdc_date" +
                " FROM " + TABLE_BILLS + " b" +
                " JOIN " + TABLE_CUSTOMERS + " c ON b." + COLUMN_CUSTOMER_ID + " = c." + COLUMN_ID +
                " WHERE b." + COLUMN_PDC_DATE + " IS NOT NULL AND TRIM(b." + COLUMN_PDC_DATE + ") != ''" +
                " AND (date(b." + COLUMN_PDC_DATE + ") = date(?) OR date(b." + COLUMN_PDC_DATE + ") = date(?))" +
                " ORDER BY date(b." + COLUMN_PDC_DATE + ") ASC, b." + COLUMN_ID + " ASC";
        return db.rawQuery(query, new String[]{todayIso, tomorrowIso});
    }

    public boolean hasRecentSimilarBillByPhone(String phone, double billedAmount, int minutesWindow) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = null;
        try {
            String query = "SELECT COUNT(1) FROM " + TABLE_BILLS + " b "
                    + "JOIN " + TABLE_CUSTOMERS + " c ON b." + COLUMN_CUSTOMER_ID + " = c." + COLUMN_ID + " "
                    + "WHERE c." + COLUMN_PHONE + " = ? "
                    + "AND ABS(b." + COLUMN_BILLED_AMOUNT + " - ?) <= 0.01 "
                    + "AND datetime(b." + COLUMN_BILL_DATE + ") >= datetime('now', ?)";
            String windowExpr = "-" + Math.max(1, minutesWindow) + " minutes";
            cursor = db.rawQuery(query, new String[]{phone, String.valueOf(billedAmount), windowExpr});
            return cursor != null && cursor.moveToFirst() && cursor.getInt(0) > 0;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
    }

    public boolean hasNotificationSentForBill(int billId, String type, String notifiedDateIso) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = null;
        try {
            cursor = db.query(TABLE_NOTIFICATION_HISTORY,
                    new String[]{COLUMN_ID},
                    COLUMN_BILL_ID + " = ? AND " + COLUMN_NOTIFICATION_TYPE + " = ? AND " + COLUMN_NOTIFICATION_NOTIFIED_DATE + " = ?",
                    new String[]{String.valueOf(billId), type, notifiedDateIso},
                    null, null, null, "1");
            return cursor != null && cursor.moveToFirst();
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
    }

    public long insertNotificationHistory(int billId, String customerName, String message, String type, String notifiedDateIso) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_BILL_ID, billId);
        values.put(COLUMN_NOTIFICATION_CUSTOMER_NAME, customerName);
        values.put(COLUMN_NOTIFICATION_MESSAGE, message);
        values.put(COLUMN_NOTIFICATION_TYPE, type);
        values.put(COLUMN_NOTIFICATION_NOTIFIED_DATE, notifiedDateIso);
        return db.insert(TABLE_NOTIFICATION_HISTORY, null, values);
    }

    public Cursor fetchNotificationHistory() {
        SQLiteDatabase db = this.getReadableDatabase();
        return db.query(TABLE_NOTIFICATION_HISTORY, null, null, null, null, null, COLUMN_ID + " DESC");
    }

    public void clearOldNotifications(int days) {
        SQLiteDatabase db = this.getWritableDatabase();
        String where = "datetime(" + COLUMN_NOTIFICATION_CREATED_AT + ") < datetime('now', ?)";
        db.delete(TABLE_NOTIFICATION_HISTORY, where, new String[]{"-" + Math.max(0, days) + " days"});
    }

    public void clearAllNotifications() {
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_NOTIFICATION_HISTORY, null, null);
    }

    public Cursor fetchDebtCustomerDetails() {
        SQLiteDatabase db = this.getReadableDatabase();
        String query = "SELECT "
                + "c." + COLUMN_ID + " AS customer_id, "
                + "c." + COLUMN_NAME + " AS customer_name, "
                + "c." + COLUMN_PHONE + " AS customer_phone, "
                + "c." + COLUMN_VILLAGE + " AS customer_village, "
                + "c." + COLUMN_DEBT + " AS customer_total_debt, "
                + "SUM(CASE WHEN b." + COLUMN_DEBT_AMOUNT + " > 0 THEN b." + COLUMN_DEBT_AMOUNT + " ELSE 0 END) AS active_bill_debt, "
                + "MIN(CASE WHEN b." + COLUMN_DEBT_AMOUNT + " > 0 THEN b." + COLUMN_DEBT_DUE_DATE + " END) AS nearest_due_date, "
                + "MAX(b." + COLUMN_BILL_DATE + ") AS last_bill_date "
                + "FROM " + TABLE_CUSTOMERS + " c "
                + "LEFT JOIN " + TABLE_BILLS + " b ON c." + COLUMN_ID + " = b." + COLUMN_CUSTOMER_ID + " "
                + "WHERE c." + COLUMN_DEBT + " != 0 "
                + "GROUP BY c." + COLUMN_ID + ", c." + COLUMN_NAME + ", c." + COLUMN_PHONE + ", c." + COLUMN_VILLAGE + ", c." + COLUMN_DEBT + " "
                + "ORDER BY ABS(c." + COLUMN_DEBT + ") DESC";
        return db.rawQuery(query, null);
    }

    public long insertBillItemForImport(SQLiteDatabase db, long billId, int itemId) {
        ContentValues values = new ContentValues();
        values.put(COLUMN_BILL_ID, billId);
        values.put(COLUMN_ITEM_ID, itemId);
        return db.insert(TABLE_BILL_ITEMS, null, values);
    }

    public long insertSupplier(String name, String phone, String address) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_NAME, name);
        values.put(COLUMN_PHONE, phone);
        values.put(COLUMN_SUPPLIER_ADDRESS, address);
        return db.insert(TABLE_SUPPLIERS, null, values);
    }

    public long insertPurchaseBill(int supplierId, double totalAmount, String paymentDetails) {
        return recordSupplierPurchase(supplierId, totalAmount, totalAmount, 0.0, 0.0, paymentDetails);
    }

    public long recordSupplierPurchase(
            int supplierId,
            double totalAmount,
            double paidNow,
            double fineGoldOwedG,
            double fineSilverOwedG,
            String paymentDetails) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        long billId = -1;
        try {
            ContentValues purchaseValues = new ContentValues();
            purchaseValues.put(COLUMN_SUPPLIER_ID, supplierId);
            purchaseValues.put(COLUMN_TOTAL_AMOUNT, totalAmount);
            purchaseValues.put(COLUMN_PAID_AMOUNT, paidNow);
            purchaseValues.put(COLUMN_PURCHASE_FINE_GOLD, fineGoldOwedG);
            purchaseValues.put(COLUMN_PURCHASE_FINE_SILVER, fineSilverOwedG);
            purchaseValues.put(COLUMN_PAYMENT_DETAILS, paymentDetails);
            billId = db.insert(TABLE_PURCHASE_BILLS, null, purchaseValues);

            double cashDelta = totalAmount - paidNow;
            applySupplierBalanceDelta(db, supplierId, "PURCHASE", totalAmount, paidNow,
                    cashDelta, fineGoldOwedG, fineSilverOwedG, paymentDetails);

            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return billId;
    }

    public void recordSupplierSettlement(
            int supplierId,
            double cashPaid,
            double fineGoldGivenG,
            double fineSilverGivenG,
            String note) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            String entryType = "SETTLEMENT";
            if (cashPaid > 0 && fineGoldGivenG == 0 && fineSilverGivenG == 0) {
                entryType = "CASH_PAYMENT";
            } else if (fineGoldGivenG > 0 && cashPaid == 0 && fineSilverGivenG == 0) {
                entryType = "GOLD_SETTLEMENT";
            } else if (fineSilverGivenG > 0 && cashPaid == 0 && fineGoldGivenG == 0) {
                entryType = "SILVER_SETTLEMENT";
            }
            applySupplierBalanceDelta(db, supplierId, entryType, 0.0, cashPaid,
                    -cashPaid, -fineGoldGivenG, -fineSilverGivenG, note);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private void applySupplierBalanceDelta(
            SQLiteDatabase db,
            int supplierId,
            String entryType,
            double billAmount,
            double paidAmount,
            double cashDelta,
            double goldDeltaG,
            double silverDeltaG,
            String note) {
        double currentCash = 0.0;
        double currentGold = 0.0;
        double currentSilver = 0.0;
        try (Cursor c = db.query(TABLE_SUPPLIERS,
                new String[]{COLUMN_SUPPLIER_CASH_BALANCE, COLUMN_SUPPLIER_GOLD_BALANCE, COLUMN_SUPPLIER_SILVER_BALANCE},
                COLUMN_ID + " = ?",
                new String[]{String.valueOf(supplierId)}, null, null, null, "1")) {
            if (c != null && c.moveToFirst()) {
                currentCash = c.getDouble(0);
                currentGold = c.getDouble(1);
                currentSilver = c.getDouble(2);
            }
        }

        double newCash = sanitizeZero(currentCash + cashDelta, 0.01);
        double newGold = sanitizeZero(currentGold + goldDeltaG, 0.0005);
        double newSilver = sanitizeZero(currentSilver + silverDeltaG, 0.0005);

        ContentValues supplierUpdate = new ContentValues();
        supplierUpdate.put(COLUMN_SUPPLIER_CASH_BALANCE, newCash);
        supplierUpdate.put(COLUMN_SUPPLIER_GOLD_BALANCE, newGold);
        supplierUpdate.put(COLUMN_SUPPLIER_SILVER_BALANCE, newSilver);
        db.update(TABLE_SUPPLIERS, supplierUpdate, COLUMN_ID + " = ?", new String[]{String.valueOf(supplierId)});

        ContentValues ledgerValues = new ContentValues();
        ledgerValues.put(COLUMN_SUPPLIER_ID, supplierId);
        ledgerValues.put(COLUMN_SL_ENTRY_TYPE, entryType);
        ledgerValues.put(COLUMN_TOTAL_AMOUNT, billAmount);
        ledgerValues.put(COLUMN_PAID_AMOUNT, paidAmount);
        ledgerValues.put(COLUMN_SL_CASH_CHANGE, cashDelta);
        ledgerValues.put(COLUMN_SL_GOLD_CHANGE, goldDeltaG);
        ledgerValues.put(COLUMN_SL_SILVER_CHANGE, silverDeltaG);
        ledgerValues.put(COLUMN_SL_RESULTING_CASH, newCash);
        ledgerValues.put(COLUMN_SL_RESULTING_GOLD, newGold);
        ledgerValues.put(COLUMN_SL_RESULTING_SILVER, newSilver);
        ledgerValues.put(COLUMN_SL_NOTE, note);
        db.insert(TABLE_SUPPLIER_LEDGER, null, ledgerValues);
    }

    private static double sanitizeZero(double value, double threshold) {
        return Math.abs(value) < threshold ? 0.0 : value;
    }

    public Cursor fetchSuppliers() {
        SQLiteDatabase db = this.getReadableDatabase();
        return db.query(TABLE_SUPPLIERS, null, null, null, null, null, COLUMN_NAME + " ASC");
    }

    public Cursor fetchSuppliersWithStats() {
        SQLiteDatabase db = this.getReadableDatabase();
        String query = "SELECT s." + COLUMN_ID + ", s." + COLUMN_NAME + ", s." + COLUMN_PHONE + ", s." + COLUMN_SUPPLIER_ADDRESS + ", " +
                "IFNULL(s." + COLUMN_SUPPLIER_CASH_BALANCE + ", 0) AS " + COLUMN_SUPPLIER_CASH_BALANCE + ", " +
                "IFNULL(s." + COLUMN_SUPPLIER_GOLD_BALANCE + ", 0) AS " + COLUMN_SUPPLIER_GOLD_BALANCE + ", " +
                "IFNULL(s." + COLUMN_SUPPLIER_SILVER_BALANCE + ", 0) AS " + COLUMN_SUPPLIER_SILVER_BALANCE + ", " +
                "COUNT(p." + COLUMN_ID + ") AS purchase_count, " +
                "IFNULL(SUM(p." + COLUMN_TOTAL_AMOUNT + "), 0) AS total_purchased, " +
                "MAX(p." + COLUMN_PURCHASE_DATE + ") AS last_purchase_date " +
                "FROM " + TABLE_SUPPLIERS + " s " +
                "LEFT JOIN " + TABLE_PURCHASE_BILLS + " p ON s." + COLUMN_ID + " = p." + COLUMN_SUPPLIER_ID + " " +
                "GROUP BY s." + COLUMN_ID + ", s." + COLUMN_NAME + ", s." + COLUMN_PHONE + ", s." + COLUMN_SUPPLIER_ADDRESS + ", " +
                "s." + COLUMN_SUPPLIER_CASH_BALANCE + ", s." + COLUMN_SUPPLIER_GOLD_BALANCE + ", s." + COLUMN_SUPPLIER_SILVER_BALANCE + " " +
                "ORDER BY s." + COLUMN_NAME + " ASC";
        return db.rawQuery(query, null);
    }

    public Cursor fetchPurchaseBillsForSupplier(int supplierId) {
        SQLiteDatabase db = this.getReadableDatabase();
        return db.query(TABLE_PURCHASE_BILLS,
                null,
                COLUMN_SUPPLIER_ID + " = ?",
                new String[]{String.valueOf(supplierId)},
                null, null,
                COLUMN_PURCHASE_DATE + " DESC, " + COLUMN_ID + " DESC");
    }

    public Cursor fetchSupplierLedger(int supplierId) {
        SQLiteDatabase db = this.getReadableDatabase();
        return db.query(TABLE_SUPPLIER_LEDGER,
                null,
                COLUMN_SUPPLIER_ID + " = ?",
                new String[]{String.valueOf(supplierId)},
                null, null,
                COLUMN_SL_CREATED_AT + " DESC, " + COLUMN_ID + " DESC");
    }

    public int updateSupplier(int id, String name, String phone, String address) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_NAME, name);
        values.put(COLUMN_PHONE, phone);
        values.put(COLUMN_SUPPLIER_ADDRESS, address);
        return db.update(TABLE_SUPPLIERS, values, COLUMN_ID + " = ?", new String[]{String.valueOf(id)});
    }

    public void deleteSupplier(int supplierId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(TABLE_SUPPLIER_LEDGER, COLUMN_SUPPLIER_ID + " = ?", new String[]{String.valueOf(supplierId)});
            db.delete(TABLE_PURCHASE_BILLS, COLUMN_SUPPLIER_ID + " = ?", new String[]{String.valueOf(supplierId)});
            db.delete(TABLE_SUPPLIERS, COLUMN_ID + " = ?", new String[]{String.valueOf(supplierId)});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void deleteWorker(int workerId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(TABLE_WORKER_LOGS, COLUMN_LOG_WORKER_ID + " = ?", new String[]{String.valueOf(workerId)});
            db.delete(TABLE_WORKERS, COLUMN_ID + " = ?", new String[]{String.valueOf(workerId)});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public Cursor fetchPurchaseHistory() {
        SQLiteDatabase db = this.getReadableDatabase();
        String query = "SELECT p.*, s." + COLUMN_NAME + " AS supplier_name FROM " + TABLE_PURCHASE_BILLS + " p " +
                "JOIN " + TABLE_SUPPLIERS + " s ON p." + COLUMN_SUPPLIER_ID + " = s." + COLUMN_ID + " " +
                "ORDER BY p." + COLUMN_PURCHASE_DATE + " DESC";
        return db.rawQuery(query, null);
    }

    public void deleteBill(int billId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            deleteBillInternal(db, billId);
            db.setTransactionSuccessful();
            Log.i("Database", "Successfully deleted bill ID: " + billId);
        } catch (Exception e) {
            Log.e("Database", "Error deleting bill ID: " + billId, e);
        } finally {
            db.endTransaction();
        }
    }

    private void deleteBillInternal(SQLiteDatabase db, int billId) {
        String[] idArg = new String[]{String.valueOf(billId)};
        db.delete(TABLE_DEBT_PAYMENTS, COLUMN_PAYMENT_DEBT_ID + " = ?", idArg);
        db.delete(TABLE_BILL_RETURN_ITEMS, COLUMN_BILL_ID + " = ?", idArg);
        db.delete(TABLE_BILL_ITEMS, COLUMN_BILL_ID + " = ?", idArg);
        db.delete(TABLE_DEBT_UPDATES, COLUMN_DEBT_UPDATE_BILL_ID + " = ?", idArg);
        db.delete(TABLE_BILLS, COLUMN_ID + " = ?", idArg);
    }

    public boolean deleteBillAndRevertEffects(int billId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            long customerId = -1;
            double total = 0;
            double debt = 0;
            double billed = 0;
            double paid = 0;
            try (Cursor billCursor = db.query(TABLE_BILLS,
                    new String[]{COLUMN_CUSTOMER_ID, COLUMN_TOTAL_AMOUNT, COLUMN_DEBT_AMOUNT, COLUMN_BILLED_AMOUNT, COLUMN_PAID_AMOUNT},
                    COLUMN_ID + " = ?", new String[]{String.valueOf(billId)}, null, null, null, "1")) {
                if (billCursor != null && billCursor.moveToFirst()) {
                    customerId = billCursor.getLong(billCursor.getColumnIndexOrThrow(COLUMN_CUSTOMER_ID));
                    total = billCursor.getDouble(billCursor.getColumnIndexOrThrow(COLUMN_TOTAL_AMOUNT));
                    debt = billCursor.getDouble(billCursor.getColumnIndexOrThrow(COLUMN_DEBT_AMOUNT));
                    int billedIdx = billCursor.getColumnIndex(COLUMN_BILLED_AMOUNT);
                    int paidIdx = billCursor.getColumnIndex(COLUMN_PAID_AMOUNT);
                    billed = (billedIdx != -1) ? billCursor.getDouble(billedIdx) : total;
                    paid = (paidIdx != -1) ? billCursor.getDouble(paidIdx) : Math.max(0.0, total - debt);
                    if (billed <= 0.001 && Math.abs(total) > 0.001) billed = total;
                } else {
                    return false;
                }
            }

            if (customerId != -1) {
                double netChange = billed - paid;
                if (Math.abs(netChange) > 0.001) {
                    db.execSQL("UPDATE " + TABLE_CUSTOMERS +
                            " SET " + COLUMN_DEBT + " = " + COLUMN_DEBT + " + ?" +
                            " WHERE " + COLUMN_ID + " = ?", new Object[]{-netChange, customerId});
                }
            }

            try (Cursor itemCursor = db.query(TABLE_BILL_ITEMS,
                    new String[]{COLUMN_ITEM_ID},
                    COLUMN_BILL_ID + " = ?", new String[]{String.valueOf(billId)}, null, null, null)) {
                if (itemCursor != null) {
                    ContentValues unsoldValues = new ContentValues();
                    unsoldValues.put(COLUMN_IS_SOLD, 0);
                    while (itemCursor.moveToNext()) {
                        int itemId = itemCursor.getInt(0);
                        db.update(TABLE_ITEMS, unsoldValues, COLUMN_ID + " = ?", new String[]{String.valueOf(itemId)});
                    }
                }
            }

            deleteBillInternal(db, billId);
            db.setTransactionSuccessful();
            Log.i("Database", "Deleted bill #" + billId + " and reverted stock/debt effects.");
            return true;
        } catch (Exception e) {
            Log.e("Database", "Error deleting bill with revert ID: " + billId, e);
            return false;
        } finally {
            db.endTransaction();
        }
    }

    public long insertExpense(String title, double amount, String category, String date) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_EXPENSE_TITLE, title);
        values.put(COLUMN_EXPENSE_AMOUNT, amount);
        values.put(COLUMN_EXPENSE_CATEGORY, category);
        values.put(COLUMN_EXPENSE_DATE, date);
        return db.insert(TABLE_EXPENSES, null, values);
    }

    public Cursor fetchExpenses() {
        SQLiteDatabase db = this.getReadableDatabase();
        return db.query(TABLE_EXPENSES, null, null, null, null, null, COLUMN_EXPENSE_DATE + " DESC, " + COLUMN_ID + " DESC");
    }

    public void deleteExpense(int id) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_EXPENSES, COLUMN_ID + " = ?", new String[]{String.valueOf(id)});
    }

    public Cursor fetchAllTransactionsForCustomer(long customerId) {
        SQLiteDatabase db = this.getReadableDatabase();
        String query = "SELECT 'bill' as type, " + COLUMN_ID + " as id, " + COLUMN_BILL_DATE + " as date, " + COLUMN_TOTAL_AMOUNT + " as amount, " + COLUMN_PAID_AMOUNT + " as paid, " + COLUMN_DEBT_AMOUNT + " as balance, '' as note " +
                "FROM " + TABLE_BILLS + " WHERE " + COLUMN_CUSTOMER_ID + " = ? " +
                "UNION ALL " +
                "SELECT 'debt_update' as type, " + COLUMN_ID + " as id, " + COLUMN_DEBT_UPDATE_CREATED_AT + " as date, " + COLUMN_DEBT_UPDATE_CHANGE_AMOUNT + " as amount, " + COLUMN_DEBT_UPDATE_PAID_AMOUNT + " as paid, " + COLUMN_DEBT_UPDATE_RESULTING_BALANCE + " as balance, " + COLUMN_DEBT_UPDATE_NOTE + " as note " +
                "FROM " + TABLE_DEBT_UPDATES + " WHERE " + COLUMN_CUSTOMER_ID + " = ? " +
                "ORDER BY date DESC, id DESC";
        return db.rawQuery(query, new String[]{String.valueOf(customerId), String.valueOf(customerId)});
    }

    // Bill Drafts
    public long insertDraft(String customerName, String jsonData) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_DRAFT_CUSTOMER_NAME, customerName);
        values.put(COLUMN_DRAFT_JSON_DATA, jsonData);
        return db.insert(TABLE_BILL_DRAFTS, null, values);
    }

    public Cursor fetchDrafts() {
        SQLiteDatabase db = this.getReadableDatabase();
        return db.query(TABLE_BILL_DRAFTS, null, null, null, null, null, COLUMN_DRAFT_CREATED_AT + " DESC");
    }

    public void deleteDraft(int draftId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.delete(TABLE_BILL_DRAFTS, COLUMN_ID + " = ?", new String[]{String.valueOf(draftId)});
    }

    // Worker Management
    public long insertWorker(String name, String phone) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_NAME, name);
        values.put(COLUMN_WORKER_PHONE, phone);
        return db.insert(TABLE_WORKERS, null, values);
    }

    public Cursor fetchWorkers() {
        SQLiteDatabase db = this.getReadableDatabase();
        return db.query(TABLE_WORKERS, null, null, null, null, null, COLUMN_NAME + " ASC");
    }

    public void logWorkerTransaction(int workerId, String type, String metalType, double weight, String note) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues values = new ContentValues();
            values.put(COLUMN_LOG_WORKER_ID, workerId);
            values.put(COLUMN_LOG_TYPE, type);
            values.put(COLUMN_LOG_METAL_TYPE, metalType);
            values.put(COLUMN_LOG_WEIGHT, weight);
            values.put(COLUMN_LOG_NOTE, note);
            db.insert(TABLE_WORKER_LOGS, null, values);

            // Update balance
            double change = 0;
            if ("GIVEN".equalsIgnoreCase(type)) {
                change = weight;
            } else if ("RECEIVED".equalsIgnoreCase(type) || "LOSS".equalsIgnoreCase(type)) {
                change = -weight;
            }

            String columnToUpdate = "GOLD".equalsIgnoreCase(metalType) ? COLUMN_WORKER_BALANCE_GOLD : COLUMN_WORKER_BALANCE_SILVER;
            db.execSQL("UPDATE " + TABLE_WORKERS + " SET " + columnToUpdate + " = " + columnToUpdate + " + ? WHERE " + COLUMN_ID + " = ?",
                    new Object[]{change, workerId});

            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public Cursor fetchWorkerLogs(int workerId) {
        SQLiteDatabase db = this.getReadableDatabase();
        return db.query(TABLE_WORKER_LOGS, null, COLUMN_LOG_WORKER_ID + " = ?", new String[]{String.valueOf(workerId)}, null, null, COLUMN_LOG_CREATED_AT + " DESC");
    }

    // Debt Payment Methods
    public long insertDebtPayment(long billId, double amountPaid) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_PAYMENT_DEBT_ID, billId);
        values.put(COLUMN_PAYMENT_AMOUNT_PAID, amountPaid);
        return db.insert(TABLE_DEBT_PAYMENTS, null, values);
    }

    public double getTotalAmountPaidForDebt(long billId) {
        SQLiteDatabase db = this.getReadableDatabase();
        String query = "SELECT SUM(" + COLUMN_PAYMENT_AMOUNT_PAID + ") FROM " + TABLE_DEBT_PAYMENTS + " WHERE " + COLUMN_PAYMENT_DEBT_ID + " = ?";
        Cursor cursor = db.rawQuery(query, new String[]{String.valueOf(billId)});
        double total = 0;
        if (cursor != null && cursor.moveToFirst()) {
            total = cursor.getDouble(0);
            cursor.close();
        }
        return total;
    }

    public double recordPartialDebtPayment(long customerId, double amount, String note) {
        if (amount <= 0) {
            return getCustomerDebt(customerId);
        }
        SQLiteDatabase db = this.getWritableDatabase();
        double resultingBalance = 0.0;
        db.beginTransaction();
        try {
            double remainingToApply = amount;
            try (Cursor openBills = db.query(
                    TABLE_BILLS,
                    new String[]{COLUMN_ID, COLUMN_DEBT_AMOUNT, COLUMN_PAID_AMOUNT},
                    COLUMN_CUSTOMER_ID + " = ? AND " + COLUMN_DEBT_AMOUNT + " > 0.001",
                    new String[]{String.valueOf(customerId)},
                    null, null,
                    COLUMN_ID + " ASC")) {
                if (openBills != null) {
                    while (openBills.moveToNext() && remainingToApply > 0.001) {
                        long billId = openBills.getLong(0);
                        double billDebt = openBills.getDouble(1);
                        double billPaid = openBills.getDouble(2);
                        double applied = Math.min(remainingToApply, billDebt);
                        if (applied > 0.001) {
                            ContentValues billVals = new ContentValues();
                            billVals.put(COLUMN_DEBT_AMOUNT, Math.max(0.0, billDebt - applied));
                            billVals.put(COLUMN_PAID_AMOUNT, billPaid + applied);
                            db.update(TABLE_BILLS, billVals, COLUMN_ID + " = ?", new String[]{String.valueOf(billId)});

                            ContentValues paymentVals = new ContentValues();
                            paymentVals.put(COLUMN_PAYMENT_DEBT_ID, billId);
                            paymentVals.put(COLUMN_PAYMENT_AMOUNT_PAID, applied);
                            db.insert(TABLE_DEBT_PAYMENTS, null, paymentVals);

                            remainingToApply -= applied;
                        }
                    }
                }
            }

            db.execSQL("UPDATE " + TABLE_CUSTOMERS +
                    " SET " + COLUMN_DEBT + " = " + COLUMN_DEBT + " - ?" +
                    " WHERE " + COLUMN_ID + " = ?", new Object[]{amount, customerId});

            try (Cursor c = db.query(TABLE_CUSTOMERS, new String[]{COLUMN_DEBT}, COLUMN_ID + " = ?", new String[]{String.valueOf(customerId)}, null, null, null, "1")) {
                if (c != null && c.moveToFirst()) {
                    resultingBalance = c.getDouble(0);
                }
            }

            ContentValues updateValues = new ContentValues();
            updateValues.put(COLUMN_CUSTOMER_ID, customerId);
            updateValues.putNull(COLUMN_DEBT_UPDATE_BILL_ID);
            updateValues.put(COLUMN_DEBT_UPDATE_CHANGE_AMOUNT, -amount);
            updateValues.put(COLUMN_DEBT_UPDATE_RESULTING_BALANCE, resultingBalance);
            updateValues.put(COLUMN_DEBT_UPDATE_BILLED_AMOUNT, 0.0);
            updateValues.put(COLUMN_DEBT_UPDATE_PAID_AMOUNT, amount);
            updateValues.putNull(COLUMN_DEBT_UPDATE_DUE_DATE);
            updateValues.put(COLUMN_DEBT_UPDATE_NOTE, TextUtils.isEmpty(note) ? "Partial Payment" : note);
            db.insert(TABLE_DEBT_UPDATES, null, updateValues);

            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return resultingBalance;
    }

    // Custom Jewelry Orders & Advance Bookings
    public long insertCustomOrder(long customerId, String customerName, String customerPhone, String customerVillage,
                                  String itemTitle, String metalType, String purity, double targetWeight,
                                  double lockedRate, double estimatedTotal, double advancePaid,
                                  String dueDate, String assignedKarigar, String status, String notes) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        if (customerId > 0) {
            values.put(COLUMN_CUSTOMER_ID, customerId);
        } else {
            values.putNull(COLUMN_CUSTOMER_ID);
        }
        values.put(COLUMN_ORDER_CUSTOMER_NAME, customerName);
        values.put(COLUMN_ORDER_CUSTOMER_PHONE, customerPhone);
        values.put(COLUMN_ORDER_CUSTOMER_VILLAGE, customerVillage);
        values.put(COLUMN_ORDER_ITEM_TITLE, itemTitle);
        values.put(COLUMN_ORDER_METAL_TYPE, metalType);
        values.put(COLUMN_ORDER_PURITY, purity);
        values.put(COLUMN_ORDER_TARGET_WEIGHT, targetWeight);
        values.put(COLUMN_ORDER_LOCKED_RATE, lockedRate);
        values.put(COLUMN_ORDER_ESTIMATED_TOTAL, estimatedTotal);
        values.put(COLUMN_ORDER_ADVANCE_PAID, advancePaid);
        values.put(COLUMN_ORDER_DUE_DATE, dueDate);
        values.put(COLUMN_ORDER_ASSIGNED_KARIGAR, assignedKarigar);
        values.put(COLUMN_ORDER_STATUS, TextUtils.isEmpty(status) ? "Pending" : status);
        values.put(COLUMN_ORDER_NOTES, notes);
        return db.insert(TABLE_CUSTOM_ORDERS, null, values);
    }

    public int updateCustomOrder(int orderId, long customerId, String customerName, String customerPhone, String customerVillage,
                                 String itemTitle, String metalType, String purity, double targetWeight,
                                 double lockedRate, double estimatedTotal, double advancePaid,
                                 String dueDate, String assignedKarigar, String status, String notes) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        if (customerId > 0) {
            values.put(COLUMN_CUSTOMER_ID, customerId);
        } else {
            values.putNull(COLUMN_CUSTOMER_ID);
        }
        values.put(COLUMN_ORDER_CUSTOMER_NAME, customerName);
        values.put(COLUMN_ORDER_CUSTOMER_PHONE, customerPhone);
        values.put(COLUMN_ORDER_CUSTOMER_VILLAGE, customerVillage);
        values.put(COLUMN_ORDER_ITEM_TITLE, itemTitle);
        values.put(COLUMN_ORDER_METAL_TYPE, metalType);
        values.put(COLUMN_ORDER_PURITY, purity);
        values.put(COLUMN_ORDER_TARGET_WEIGHT, targetWeight);
        values.put(COLUMN_ORDER_LOCKED_RATE, lockedRate);
        values.put(COLUMN_ORDER_ESTIMATED_TOTAL, estimatedTotal);
        values.put(COLUMN_ORDER_ADVANCE_PAID, advancePaid);
        values.put(COLUMN_ORDER_DUE_DATE, dueDate);
        values.put(COLUMN_ORDER_ASSIGNED_KARIGAR, assignedKarigar);
        values.put(COLUMN_ORDER_STATUS, TextUtils.isEmpty(status) ? "Pending" : status);
        values.put(COLUMN_ORDER_NOTES, notes);
        return db.update(TABLE_CUSTOM_ORDERS, values, COLUMN_ID + " = ?", new String[]{String.valueOf(orderId)});
    }

    public int updateCustomOrderStatus(int orderId, String newStatus) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_ORDER_STATUS, newStatus);
        return db.update(TABLE_CUSTOM_ORDERS, values, COLUMN_ID + " = ?", new String[]{String.valueOf(orderId)});
    }

    public void addOrderAdvancePayment(int orderId, double additionalAdvance) {
        if (additionalAdvance <= 0) return;
        SQLiteDatabase db = this.getWritableDatabase();
        db.execSQL("UPDATE " + TABLE_CUSTOM_ORDERS +
                " SET " + COLUMN_ORDER_ADVANCE_PAID + " = " + COLUMN_ORDER_ADVANCE_PAID + " + ?" +
                " WHERE " + COLUMN_ID + " = ?", new Object[]{additionalAdvance, orderId});
    }

    public int deleteCustomOrder(int orderId) {
        SQLiteDatabase db = this.getWritableDatabase();
        return db.delete(TABLE_CUSTOM_ORDERS, COLUMN_ID + " = ?", new String[]{String.valueOf(orderId)});
    }

    public Cursor fetchCustomOrders() {
        SQLiteDatabase db = this.getReadableDatabase();
        String orderBy = "CASE " + COLUMN_ORDER_STATUS +
                " WHEN 'Ready' THEN 1 " +
                " WHEN 'In Progress' THEN 2 " +
                " WHEN 'Pending' THEN 3 " +
                " WHEN 'Delivered' THEN 4 " +
                " ELSE 5 END ASC, " +
                "CASE WHEN " + COLUMN_ORDER_DUE_DATE + " IS NULL OR " + COLUMN_ORDER_DUE_DATE + " = '' THEN 1 ELSE 0 END ASC, " +
                COLUMN_ORDER_DUE_DATE + " ASC, " +
                COLUMN_ID + " DESC";
        return db.query(TABLE_CUSTOM_ORDERS, null, null, null, null, null, orderBy);
    }

    public ArrayList<String> fetchWorkerNames() {
        ArrayList<String> names = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        try (Cursor c = db.query(TABLE_WORKERS, new String[]{COLUMN_NAME}, null, null, null, null, COLUMN_NAME + " ASC")) {
            if (c != null) {
                while (c.moveToNext()) {
                    String n = c.getString(0);
                    if (n != null && !n.trim().isEmpty()) {
                        names.add(n.trim());
                    }
                }
            }
        } catch (Exception e) {
            Log.w("Database", "Error fetching worker names", e);
        }
        return names;
    }

    // Gold Savings / Bhisi Schemes
    public long insertGoldScheme(long customerId, String customerName, String customerPhone, String customerVillage,
                                 String schemeName, String metalType, double monthlyAmount, int totalMonths,
                                 double bonusAmount, String startDateIso, String nextDueDateIso, String notes) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        if (customerId > 0) {
            values.put(COLUMN_CUSTOMER_ID, customerId);
        } else {
            values.putNull(COLUMN_CUSTOMER_ID);
        }
        values.put(COLUMN_ORDER_CUSTOMER_NAME, customerName);
        values.put(COLUMN_ORDER_CUSTOMER_PHONE, customerPhone);
        values.put(COLUMN_ORDER_CUSTOMER_VILLAGE, customerVillage);
        values.put(COLUMN_SCHEME_NAME, schemeName);
        values.put(COLUMN_ORDER_METAL_TYPE, TextUtils.isEmpty(metalType) ? "Gold" : metalType);
        values.put(COLUMN_SCHEME_MONTHLY_AMOUNT, monthlyAmount);
        values.put(COLUMN_SCHEME_TOTAL_MONTHS, Math.max(1, totalMonths));
        values.put(COLUMN_SCHEME_BONUS_AMOUNT, Math.max(0.0, bonusAmount));
        values.put(COLUMN_SCHEME_PAID_MONTHS, 0);
        values.put(COLUMN_SCHEME_TOTAL_PAID, 0.0);
        values.put(COLUMN_SCHEME_START_DATE, startDateIso);
        values.put(COLUMN_SCHEME_NEXT_DUE_DATE, nextDueDateIso);
        values.put(COLUMN_SCHEME_STATUS, "Active");
        values.put(COLUMN_SCHEME_NOTES, notes);
        return db.insert(TABLE_GOLD_SCHEMES, null, values);
    }

    public int updateGoldScheme(int schemeId, long customerId, String customerName, String customerPhone, String customerVillage,
                                String schemeName, String metalType, double monthlyAmount, int totalMonths,
                                double bonusAmount, String nextDueDateIso, String notes) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        if (customerId > 0) {
            values.put(COLUMN_CUSTOMER_ID, customerId);
        } else {
            values.putNull(COLUMN_CUSTOMER_ID);
        }
        values.put(COLUMN_ORDER_CUSTOMER_NAME, customerName);
        values.put(COLUMN_ORDER_CUSTOMER_PHONE, customerPhone);
        values.put(COLUMN_ORDER_CUSTOMER_VILLAGE, customerVillage);
        values.put(COLUMN_SCHEME_NAME, schemeName);
        values.put(COLUMN_ORDER_METAL_TYPE, TextUtils.isEmpty(metalType) ? "Gold" : metalType);
        values.put(COLUMN_SCHEME_MONTHLY_AMOUNT, monthlyAmount);
        values.put(COLUMN_SCHEME_TOTAL_MONTHS, Math.max(1, totalMonths));
        values.put(COLUMN_SCHEME_BONUS_AMOUNT, Math.max(0.0, bonusAmount));
        values.put(COLUMN_SCHEME_NEXT_DUE_DATE, nextDueDateIso);
        values.put(COLUMN_SCHEME_NOTES, notes);
        return db.update(TABLE_GOLD_SCHEMES, values, COLUMN_ID + " = ?", new String[]{String.valueOf(schemeId)});
    }

    public int deleteGoldScheme(int schemeId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(TABLE_SCHEME_INSTALLMENTS, COLUMN_INST_SCHEME_ID + " = ?", new String[]{String.valueOf(schemeId)});
            int rows = db.delete(TABLE_GOLD_SCHEMES, COLUMN_ID + " = ?", new String[]{String.valueOf(schemeId)});
            db.setTransactionSuccessful();
            return rows;
        } finally {
            db.endTransaction();
        }
    }

    public Cursor fetchGoldSchemes() {
        SQLiteDatabase db = this.getReadableDatabase();
        String orderBy = "CASE " + COLUMN_SCHEME_STATUS +
                " WHEN 'Matured' THEN 1 " +
                " WHEN 'Active' THEN 2 " +
                " WHEN 'Redeemed' THEN 3 " +
                " ELSE 4 END ASC, " +
                "CASE WHEN " + COLUMN_SCHEME_NEXT_DUE_DATE + " IS NULL OR " + COLUMN_SCHEME_NEXT_DUE_DATE + " = '' THEN 1 ELSE 0 END ASC, " +
                COLUMN_SCHEME_NEXT_DUE_DATE + " ASC, " +
                COLUMN_ID + " DESC";
        return db.query(TABLE_GOLD_SCHEMES, null, null, null, null, null, orderBy);
    }

    public boolean recordSchemeInstallment(int schemeId, double amount, String paymentMode, String paidDateIso, String note) {
        if (amount <= 0) return false;
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try {
            int paidMonths = 0;
            int totalMonths = 12;
            double totalPaid = 0.0;
            String currentNextDue = paidDateIso;
            String status = "Active";

            try (Cursor c = db.query(TABLE_GOLD_SCHEMES,
                    new String[]{COLUMN_SCHEME_PAID_MONTHS, COLUMN_SCHEME_TOTAL_MONTHS, COLUMN_SCHEME_TOTAL_PAID, COLUMN_SCHEME_NEXT_DUE_DATE, COLUMN_SCHEME_STATUS},
                    COLUMN_ID + " = ?", new String[]{String.valueOf(schemeId)}, null, null, null, "1")) {
                if (c != null && c.moveToFirst()) {
                    paidMonths = c.getInt(0);
                    totalMonths = Math.max(1, c.getInt(1));
                    totalPaid = c.getDouble(2);
                    currentNextDue = c.getString(3);
                    status = c.getString(4);
                } else {
                    return false;
                }
            }

            int nextMonthNo = paidMonths + 1;
            ContentValues instValues = new ContentValues();
            instValues.put(COLUMN_INST_SCHEME_ID, schemeId);
            instValues.put(COLUMN_INST_MONTH_NO, nextMonthNo);
            instValues.put(COLUMN_INST_AMOUNT, amount);
            instValues.put(COLUMN_PAYMENT_MODE, TextUtils.isEmpty(paymentMode) ? "Cash" : paymentMode);
            instValues.put(COLUMN_INST_PAID_DATE, paidDateIso);
            instValues.put(COLUMN_INST_NOTE, note);
            long inserted = db.insert(TABLE_SCHEME_INSTALLMENTS, null, instValues);
            if (inserted == -1) return false;

            String advancedDueDate = addOneMonthIso(TextUtils.isEmpty(currentNextDue) ? paidDateIso : currentNextDue);
            String newStatus = status;
            if ("Active".equalsIgnoreCase(status) && nextMonthNo >= totalMonths) {
                newStatus = "Matured";
            }

            ContentValues schemeValues = new ContentValues();
            schemeValues.put(COLUMN_SCHEME_PAID_MONTHS, nextMonthNo);
            schemeValues.put(COLUMN_SCHEME_TOTAL_PAID, totalPaid + amount);
            schemeValues.put(COLUMN_SCHEME_NEXT_DUE_DATE, advancedDueDate);
            schemeValues.put(COLUMN_SCHEME_STATUS, newStatus);
            db.update(TABLE_GOLD_SCHEMES, schemeValues, COLUMN_ID + " = ?", new String[]{String.valueOf(schemeId)});

            db.setTransactionSuccessful();
            return true;
        } catch (Exception e) {
            Log.e("Database", "Error recording scheme installment", e);
            return false;
        } finally {
            db.endTransaction();
        }
    }

    public Cursor fetchSchemeInstallments(int schemeId) {
        SQLiteDatabase db = this.getReadableDatabase();
        return db.query(TABLE_SCHEME_INSTALLMENTS,
                null,
                COLUMN_INST_SCHEME_ID + " = ?",
                new String[]{String.valueOf(schemeId)},
                null, null,
                COLUMN_INST_MONTH_NO + " DESC, " + COLUMN_ID + " DESC");
    }

    public int markSchemeRedeemed(int schemeId) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COLUMN_SCHEME_STATUS, "Redeemed");
        return db.update(TABLE_GOLD_SCHEMES, values, COLUMN_ID + " = ?", new String[]{String.valueOf(schemeId)});
    }

    private String addOneMonthIso(String isoDate) {
        try {
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
            java.util.Date parsed = sdf.parse(isoDate);
            if (parsed != null) {
                java.util.Calendar cal = java.util.Calendar.getInstance();
                cal.setTime(parsed);
                cal.add(java.util.Calendar.MONTH, 1);
                return sdf.format(cal.getTime());
            }
        } catch (Exception ignored) {}
        return isoDate;
    }

    public static class DailyCashbookSummary {
        public double billsCollected;
        public double debtPaymentsIn;
        public double orderAdvancesIn;
        public double schemeInstallmentsIn;
        public double expensesOut;
        public double returnPayoutsOut;

        public double getTotalInflow() {
            return billsCollected + debtPaymentsIn + orderAdvancesIn + schemeInstallmentsIn;
        }

        public double getTotalOutflow() {
            return expensesOut + returnPayoutsOut;
        }

        public double getNetBalance() {
            return getTotalInflow() - getTotalOutflow();
        }
    }

    public DailyCashbookSummary getDailyCashbookSummary(String dateIso) {
        DailyCashbookSummary summary = new DailyCashbookSummary();
        SQLiteDatabase db = this.getReadableDatabase();
        String[] args = new String[]{dateIso};

        // 1. Sales Bills Collected (exclude Return-only bills)
        try (Cursor c = db.rawQuery(
                "SELECT IFNULL(SUM(CASE WHEN debt_amount <= 0 AND paid_amount <= 0 AND total_amount > 0 THEN total_amount ELSE paid_amount END), 0) " +
                        "FROM " + TABLE_BILLS + " WHERE date(" + COLUMN_BILL_DATE + ") = date(?) " +
                        "AND UPPER(IFNULL(" + COLUMN_BILL_TYPE + ", '')) != 'RETURN' AND " + COLUMN_TOTAL_AMOUNT + " >= 0", args)) {
            if (c.moveToFirst()) summary.billsCollected = c.getDouble(0);
        } catch (Exception e) {
            Log.w("Database", "Cashbook billsCollected error", e);
        }

        // 2. Return Cash/UPI Payouts
        try (Cursor c = db.rawQuery(
                "SELECT IFNULL(SUM(" + COLUMN_PAID_AMOUNT + "), 0) " +
                        "FROM " + TABLE_BILLS + " WHERE date(" + COLUMN_BILL_DATE + ") = date(?) " +
                        "AND (UPPER(IFNULL(" + COLUMN_BILL_TYPE + ", '')) = 'RETURN' OR " + COLUMN_TOTAL_AMOUNT + " < 0) " +
                        "AND " + COLUMN_PAID_AMOUNT + " > 0", args)) {
            if (c.moveToFirst()) summary.returnPayoutsOut = c.getDouble(0);
        } catch (Exception e) {
            Log.w("Database", "Cashbook returnPayoutsOut error", e);
        }

        // 3. Debt Payments Recovered Today
        try (Cursor c = db.rawQuery(
                "SELECT IFNULL(SUM(" + COLUMN_PAYMENT_AMOUNT_PAID + "), 0) FROM " + TABLE_DEBT_PAYMENTS +
                        " WHERE date(" + COLUMN_PAYMENT_DATE + ") = date(?)", args)) {
            if (c.moveToFirst()) summary.debtPaymentsIn = c.getDouble(0);
        } catch (Exception e) {
            Log.w("Database", "Cashbook debtPaymentsIn error", e);
        }

        // 4. Custom Order Advances Booked Today
        try (Cursor c = db.rawQuery(
                "SELECT IFNULL(SUM(" + COLUMN_ORDER_ADVANCE_PAID + "), 0) FROM " + TABLE_CUSTOM_ORDERS +
                        " WHERE date(" + COLUMN_ORDER_CREATED_AT + ") = date(?)", args)) {
            if (c.moveToFirst()) summary.orderAdvancesIn = c.getDouble(0);
        } catch (Exception e) {
            Log.w("Database", "Cashbook orderAdvancesIn error", e);
        }

        // 5. Gold Scheme / Bhisi Installments Collected Today
        try (Cursor c = db.rawQuery(
                "SELECT IFNULL(SUM(" + COLUMN_INST_AMOUNT + "), 0) FROM " + TABLE_SCHEME_INSTALLMENTS +
                        " WHERE date(" + COLUMN_INST_PAID_DATE + ") = date(?)", args)) {
            if (c.moveToFirst()) summary.schemeInstallmentsIn = c.getDouble(0);
        } catch (Exception e) {
            Log.w("Database", "Cashbook schemeInstallmentsIn error", e);
        }

        // 6. Operating Expenses Paid Today
        try (Cursor c = db.rawQuery(
                "SELECT IFNULL(SUM(" + COLUMN_EXPENSE_AMOUNT + "), 0) FROM " + TABLE_EXPENSES +
                        " WHERE date(" + COLUMN_EXPENSE_DATE + ") = date(?)", args)) {
            if (c.moveToFirst()) summary.expensesOut = c.getDouble(0);
        } catch (Exception e) {
            Log.w("Database", "Cashbook expensesOut error", e);
        }

        return summary;
    }

    public static class KhataEntry {
        public final String date;
        public final String title;
        public final String subtitle;
        public final double debitAmount;
        public final double creditAmount;
        public double runningBalance;

        public KhataEntry(String date, String title, String subtitle, double debitAmount, double creditAmount) {
            this.date = date;
            this.title = title;
            this.subtitle = subtitle;
            this.debitAmount = debitAmount;
            this.creditAmount = creditAmount;
        }
    }

    public static class KhataStatementData {
        public long customerId;
        public String customerName = "";
        public String customerPhone = "";
        public String customerVillage = "";
        public double currentDebt = 0.0;
        public double totalDebit = 0.0;
        public double totalCredit = 0.0;
        public final List<KhataEntry> entries = new ArrayList<>();
    }

    public KhataStatementData fetchCustomerKhataStatement(long customerId) {
        KhataStatementData statement = new KhataStatementData();
        statement.customerId = customerId;
        SQLiteDatabase db = this.getReadableDatabase();

        try (Cursor c = db.query(TABLE_CUSTOMERS,
                new String[]{COLUMN_NAME, COLUMN_PHONE, COLUMN_VILLAGE, COLUMN_DEBT},
                COLUMN_ID + " = ?",
                new String[]{String.valueOf(customerId)},
                null, null, null, "1")) {
            if (c != null && c.moveToFirst()) {
                statement.customerName = c.getString(0) == null ? "" : c.getString(0);
                statement.customerPhone = c.getString(1) == null ? "" : c.getString(1);
                statement.customerVillage = c.getString(2) == null ? "" : c.getString(2);
                statement.currentDebt = c.getDouble(3);
            }
        }

        // Map initial bill-linked debt updates (so partial debt payments aren't double counted)
        java.util.Map<Integer, Double> billInitialPaidMap = new java.util.HashMap<>();
        try (Cursor du = db.query(TABLE_DEBT_UPDATES,
                new String[]{COLUMN_DEBT_UPDATE_BILL_ID, COLUMN_DEBT_UPDATE_PAID_AMOUNT},
                COLUMN_CUSTOMER_ID + " = ? AND " + COLUMN_DEBT_UPDATE_BILL_ID + " IS NOT NULL AND " + COLUMN_DEBT_UPDATE_BILL_ID + " > 0",
                new String[]{String.valueOf(customerId)},
                null, null, null)) {
            if (du != null) {
                while (du.moveToNext()) {
                    billInitialPaidMap.put(du.getInt(0), du.getDouble(1));
                }
            }
        }

        // Chronological union of bills and standalone debt_updates
        String unionQuery =
                "SELECT 'bill' AS entry_type, b." + COLUMN_ID + " AS ref_id, b." + COLUMN_BILL_DATE + " AS entry_date, " +
                        "b." + COLUMN_BILL_TYPE + " AS bill_type, b." + COLUMN_TOTAL_AMOUNT + " AS total_amount, " +
                        "b." + COLUMN_BILLED_AMOUNT + " AS billed_amount, b." + COLUMN_PAID_AMOUNT + " AS paid_amount, " +
                        "b." + COLUMN_PAYMENT_MODE + " AS payment_mode, '' AS note, 0.0 AS change_amount, " +
                        "IFNULL((SELECT SUM(dp." + COLUMN_PAYMENT_AMOUNT_PAID + ") FROM " + TABLE_DEBT_PAYMENTS + " dp WHERE dp." + COLUMN_PAYMENT_DEBT_ID + " = b." + COLUMN_ID + "), 0.0) AS later_paid " +
                        "FROM " + TABLE_BILLS + " b WHERE b." + COLUMN_CUSTOMER_ID + " = ? " +
                "UNION ALL " +
                "SELECT 'ledger' AS entry_type, d." + COLUMN_ID + " AS ref_id, d." + COLUMN_DEBT_UPDATE_CREATED_AT + " AS entry_date, " +
                        "'' AS bill_type, 0.0 AS total_amount, " +
                        "d." + COLUMN_DEBT_UPDATE_BILLED_AMOUNT + " AS billed_amount, d." + COLUMN_DEBT_UPDATE_PAID_AMOUNT + " AS paid_amount, " +
                        "'' AS payment_mode, d." + COLUMN_DEBT_UPDATE_NOTE + " AS note, d." + COLUMN_DEBT_UPDATE_CHANGE_AMOUNT + " AS change_amount, " +
                        "0.0 AS later_paid " +
                        "FROM " + TABLE_DEBT_UPDATES + " d WHERE d." + COLUMN_CUSTOMER_ID + " = ? AND (d." + COLUMN_DEBT_UPDATE_BILL_ID + " IS NULL OR d." + COLUMN_DEBT_UPDATE_BILL_ID + " <= 0) " +
                "ORDER BY datetime(entry_date) ASC, ref_id ASC";

        List<KhataEntry> rawEntries = new ArrayList<>();
        try (Cursor c = db.rawQuery(unionQuery, new String[]{String.valueOf(customerId), String.valueOf(customerId)})) {
            if (c != null) {
                while (c.moveToNext()) {
                    String entryType = c.getString(0);
                    int refId = c.getInt(1);
                    String entryDate = c.getString(2);
                    if ("bill".equals(entryType)) {
                        String billType = c.getString(3) == null ? "Estimate" : c.getString(3);
                        double totalAmount = c.getDouble(4);
                        double billedAmount = c.getDouble(5);
                        double currentBillPaid = c.getDouble(6);
                        String paymentMode = c.getString(7) == null ? "" : c.getString(7);
                        double laterPaid = c.getDouble(10);

                        if (Math.abs(billedAmount) <= 0.001 && Math.abs(totalAmount) > 0.001) {
                            billedAmount = totalAmount;
                        }
                        double initialPaid;
                        if (billInitialPaidMap.containsKey(refId)) {
                            Double mapped = billInitialPaidMap.get(refId);
                            initialPaid = mapped != null ? mapped : 0.0;
                        } else {
                            initialPaid = Math.max(0.0, currentBillPaid - laterPaid);
                        }

                        boolean isReturn = "Return".equalsIgnoreCase(billType) || (totalAmount < 0 && !"GST".equalsIgnoreCase(billType));
                        double debit = isReturn ? 0.0 : Math.max(0.0, billedAmount);
                        double credit = isReturn ? (Math.abs(billedAmount) + Math.max(0.0, initialPaid)) : Math.max(0.0, initialPaid);

                        String itemsSummary = buildCompactBillItemsSummary(db, refId);
                        String title = isReturn ? ("Return Bill #" + refId) : ("Bill #" + refId + " (" + billType + ")");
                        StringBuilder sub = new StringBuilder();
                        if (!itemsSummary.isEmpty()) sub.append(itemsSummary);
                        if (!paymentMode.isEmpty()) {
                            if (sub.length() > 0) sub.append(" • ");
                            sub.append(paymentMode);
                        }
                        rawEntries.add(new KhataEntry(entryDate, title, sub.toString(), debit, credit));
                    } else {
                        String note = c.getString(8) == null ? "" : c.getString(8).trim();
                        double change = c.getDouble(9);
                        double debit = change > 0 ? change : 0.0;
                        double credit = change < 0 ? Math.abs(change) : 0.0;
                        String title = "Ledger #" + refId;
                        rawEntries.add(new KhataEntry(entryDate, title, note, debit, credit));
                    }
                }
            }
        } catch (Exception e) {
            Log.e("Database", "Error fetching Khata statement", e);
        }

        double entriesNet = 0.0;
        for (KhataEntry e : rawEntries) {
            entriesNet += (e.debitAmount - e.creditAmount);
        }
        double openingBalance = statement.currentDebt - entriesNet;
        double running = 0.0;
        if (Math.abs(openingBalance) > 0.01) {
            double openDebit = openingBalance > 0 ? openingBalance : 0.0;
            double openCredit = openingBalance < 0 ? Math.abs(openingBalance) : 0.0;
            KhataEntry openEntry = new KhataEntry("", "OPENING_BALANCE", "", openDebit, openCredit);
            running += (openDebit - openCredit);
            openEntry.runningBalance = running;
            statement.totalDebit += openDebit;
            statement.totalCredit += openCredit;
            statement.entries.add(openEntry);
        }

        for (KhataEntry e : rawEntries) {
            running += (e.debitAmount - e.creditAmount);
            e.runningBalance = running;
            statement.totalDebit += e.debitAmount;
            statement.totalCredit += e.creditAmount;
            statement.entries.add(e);
        }

        return statement;
    }

    private String buildCompactBillItemsSummary(SQLiteDatabase db, int billId) {
        StringBuilder sb = new StringBuilder();
        try (Cursor c = db.rawQuery(
                "SELECT i." + COLUMN_NAME + ", i." + COLUMN_WEIGHT + " FROM " + TABLE_BILL_ITEMS + " bi " +
                        "JOIN " + TABLE_ITEMS + " i ON bi." + COLUMN_ITEM_ID + " = i." + COLUMN_ID +
                        " WHERE bi." + COLUMN_BILL_ID + " = ?",
                new String[]{String.valueOf(billId)})) {
            int count = 0;
            while (c.moveToNext()) {
                if (count < 2) {
                    if (sb.length() > 0) sb.append(", ");
                    sb.append(c.getString(0)).append(String.format(java.util.Locale.US, " (%.2fg)", c.getDouble(1)));
                }
                count++;
            }
            if (count > 2) {
                sb.append(" +").append(count - 2).append(" more");
            }
        } catch (Exception ignored) {}
        return sb.toString();
    }

    // ==================== 30-Day Recycle Bin (#73) ====================
    public static class RecycleBinItem {
        public final int id;
        public final String entityType;
        public final int entityId;
        public final String title;
        public final String subtitle;
        public final String deletedAt;

        public RecycleBinItem(int id, String entityType, int entityId, String title, String subtitle, String deletedAt) {
            this.id = id;
            this.entityType = entityType;
            this.entityId = entityId;
            this.title = title;
            this.subtitle = subtitle;
            this.deletedAt = deletedAt;
        }
    }

    public int purgeExpiredRecycleBinItems() {
        SQLiteDatabase db = this.getWritableDatabase();
        try {
            return db.delete(TABLE_RECYCLE_BIN,
                    "datetime(" + COLUMN_RB_DELETED_AT + ") < datetime('now', '-30 days')",
                    null);
        } catch (Exception e) {
            Log.w("Database", "Error purging expired recycle bin items", e);
            return 0;
        }
    }

    public int countRecycleBinItems() {
        purgeExpiredRecycleBinItems();
        SQLiteDatabase db = this.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT COUNT(1) FROM " + TABLE_RECYCLE_BIN, null)) {
            if (c != null && c.moveToFirst()) return c.getInt(0);
        } catch (Exception ignored) {}
        return 0;
    }

    public List<RecycleBinItem> fetchRecycleBinItems() {
        purgeExpiredRecycleBinItems();
        List<RecycleBinItem> items = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        try (Cursor c = db.query(TABLE_RECYCLE_BIN,
                new String[]{COLUMN_ID, COLUMN_RB_ENTITY_TYPE, COLUMN_RB_ENTITY_ID, COLUMN_RB_TITLE, COLUMN_RB_SUBTITLE, COLUMN_RB_DELETED_AT},
                null, null, null, null, COLUMN_ID + " DESC")) {
            if (c != null) {
                while (c.moveToNext()) {
                    items.add(new RecycleBinItem(
                            c.getInt(0),
                            c.getString(1),
                            c.getInt(2),
                            c.getString(3),
                            c.getString(4),
                            c.getString(5)
                    ));
                }
            }
        } catch (Exception e) {
            Log.w("Database", "Error fetching recycle bin items", e);
        }
        return items;
    }

    public boolean moveItemToRecycleBin(int itemId) {
        SQLiteDatabase db = this.getWritableDatabase();
        try (Cursor c = db.query(TABLE_BILL_ITEMS, new String[]{COLUMN_ID}, COLUMN_ITEM_ID + " = ?", new String[]{String.valueOf(itemId)}, null, null, null, "1")) {
            if (c != null && c.moveToFirst()) {
                return false;
            }
        }
        db.beginTransaction();
        try (Cursor c = db.query(TABLE_ITEMS, null, COLUMN_ID + " = ?", new String[]{String.valueOf(itemId)}, null, null, null, "1")) {
            if (c == null || !c.moveToFirst()) return false;
            String name = c.getString(c.getColumnIndexOrThrow(COLUMN_NAME));
            double weight = c.getDouble(c.getColumnIndexOrThrow(COLUMN_WEIGHT));
            String type = c.getString(c.getColumnIndexOrThrow(COLUMN_TYPE));
            String barcode = c.getString(c.getColumnIndexOrThrow(COLUMN_BARCODE));
            int isSold = c.getInt(c.getColumnIndexOrThrow(COLUMN_IS_SOLD));

            JSONObject obj = new JSONObject();
            obj.put(COLUMN_NAME, name);
            obj.put(COLUMN_WEIGHT, weight);
            obj.put(COLUMN_TYPE, type);
            obj.put(COLUMN_BARCODE, barcode == null ? "" : barcode);
            obj.put(COLUMN_IS_SOLD, isSold);

            String sub = String.format(java.util.Locale.US, "%s • %.3f g", type == null ? "" : type, weight);
            insertRecycleEntry(db, "ITEM", itemId, name, sub, obj.toString());
            int deleted = db.delete(TABLE_ITEMS, COLUMN_ID + " = ?", new String[]{String.valueOf(itemId)});
            if (deleted > 0) {
                db.setTransactionSuccessful();
                return true;
            }
        } catch (Exception e) {
            Log.e("Database", "Error moving item to recycle bin", e);
        } finally {
            db.endTransaction();
        }
        return false;
    }

    public boolean moveExpenseToRecycleBin(int expenseId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try (Cursor c = db.query(TABLE_EXPENSES, null, COLUMN_ID + " = ?", new String[]{String.valueOf(expenseId)}, null, null, null, "1")) {
            if (c == null || !c.moveToFirst()) return false;
            String title = c.getString(c.getColumnIndexOrThrow(COLUMN_EXPENSE_TITLE));
            double amount = c.getDouble(c.getColumnIndexOrThrow(COLUMN_EXPENSE_AMOUNT));
            String category = c.getString(c.getColumnIndexOrThrow(COLUMN_EXPENSE_CATEGORY));
            String date = c.getString(c.getColumnIndexOrThrow(COLUMN_EXPENSE_DATE));

            JSONObject obj = new JSONObject();
            obj.put(COLUMN_EXPENSE_TITLE, title);
            obj.put(COLUMN_EXPENSE_AMOUNT, amount);
            obj.put(COLUMN_EXPENSE_CATEGORY, category == null ? "" : category);
            obj.put(COLUMN_EXPENSE_DATE, date == null ? "" : date);

            String sub = String.format(java.util.Locale.US, "₹%.2f • %s", amount, category == null ? "" : category);
            insertRecycleEntry(db, "EXPENSE", expenseId, title, sub, obj.toString());
            int deleted = db.delete(TABLE_EXPENSES, COLUMN_ID + " = ?", new String[]{String.valueOf(expenseId)});
            if (deleted > 0) {
                db.setTransactionSuccessful();
                return true;
            }
        } catch (Exception e) {
            Log.e("Database", "Error moving expense to recycle bin", e);
        } finally {
            db.endTransaction();
        }
        return false;
    }

    public boolean moveDraftToRecycleBin(int draftId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try (Cursor c = db.query(TABLE_BILL_DRAFTS, null, COLUMN_ID + " = ?", new String[]{String.valueOf(draftId)}, null, null, null, "1")) {
            if (c == null || !c.moveToFirst()) return false;
            String custName = c.getString(c.getColumnIndexOrThrow(COLUMN_DRAFT_CUSTOMER_NAME));
            String jsonData = c.getString(c.getColumnIndexOrThrow(COLUMN_DRAFT_JSON_DATA));
            String createdAt = c.getString(c.getColumnIndexOrThrow(COLUMN_DRAFT_CREATED_AT));

            JSONObject obj = new JSONObject();
            obj.put(COLUMN_DRAFT_CUSTOMER_NAME, custName == null ? "" : custName);
            obj.put(COLUMN_DRAFT_JSON_DATA, jsonData == null ? "{}" : jsonData);
            obj.put(COLUMN_DRAFT_CREATED_AT, createdAt == null ? "" : createdAt);

            insertRecycleEntry(db, "DRAFT", draftId, custName == null ? "Draft" : custName, createdAt == null ? "" : createdAt, obj.toString());
            int deleted = db.delete(TABLE_BILL_DRAFTS, COLUMN_ID + " = ?", new String[]{String.valueOf(draftId)});
            if (deleted > 0) {
                db.setTransactionSuccessful();
                return true;
            }
        } catch (Exception e) {
            Log.e("Database", "Error moving draft to recycle bin", e);
        } finally {
            db.endTransaction();
        }
        return false;
    }

    public boolean moveCustomOrderToRecycleBin(int orderId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try (Cursor c = db.query(TABLE_CUSTOM_ORDERS, null, COLUMN_ID + " = ?", new String[]{String.valueOf(orderId)}, null, null, null, "1")) {
            if (c == null || !c.moveToFirst()) return false;
            JSONObject obj = new JSONObject();
            obj.put(COLUMN_CUSTOMER_ID, c.isNull(c.getColumnIndexOrThrow(COLUMN_CUSTOMER_ID)) ? 0L : c.getLong(c.getColumnIndexOrThrow(COLUMN_CUSTOMER_ID)));
            String custName = c.getString(c.getColumnIndexOrThrow(COLUMN_ORDER_CUSTOMER_NAME));
            String itemTitle = c.getString(c.getColumnIndexOrThrow(COLUMN_ORDER_ITEM_TITLE));
            obj.put(COLUMN_ORDER_CUSTOMER_NAME, custName);
            obj.put(COLUMN_ORDER_CUSTOMER_PHONE, c.getString(c.getColumnIndexOrThrow(COLUMN_ORDER_CUSTOMER_PHONE)));
            obj.put(COLUMN_ORDER_CUSTOMER_VILLAGE, c.getString(c.getColumnIndexOrThrow(COLUMN_ORDER_CUSTOMER_VILLAGE)));
            obj.put(COLUMN_ORDER_ITEM_TITLE, itemTitle);
            obj.put(COLUMN_ORDER_METAL_TYPE, c.getString(c.getColumnIndexOrThrow(COLUMN_ORDER_METAL_TYPE)));
            obj.put(COLUMN_ORDER_PURITY, c.getString(c.getColumnIndexOrThrow(COLUMN_ORDER_PURITY)));
            obj.put(COLUMN_ORDER_TARGET_WEIGHT, c.getDouble(c.getColumnIndexOrThrow(COLUMN_ORDER_TARGET_WEIGHT)));
            obj.put(COLUMN_ORDER_LOCKED_RATE, c.getDouble(c.getColumnIndexOrThrow(COLUMN_ORDER_LOCKED_RATE)));
            obj.put(COLUMN_ORDER_ESTIMATED_TOTAL, c.getDouble(c.getColumnIndexOrThrow(COLUMN_ORDER_ESTIMATED_TOTAL)));
            obj.put(COLUMN_ORDER_ADVANCE_PAID, c.getDouble(c.getColumnIndexOrThrow(COLUMN_ORDER_ADVANCE_PAID)));
            obj.put(COLUMN_ORDER_DUE_DATE, c.getString(c.getColumnIndexOrThrow(COLUMN_ORDER_DUE_DATE)));
            obj.put(COLUMN_ORDER_ASSIGNED_KARIGAR, c.getString(c.getColumnIndexOrThrow(COLUMN_ORDER_ASSIGNED_KARIGAR)));
            obj.put(COLUMN_ORDER_STATUS, c.getString(c.getColumnIndexOrThrow(COLUMN_ORDER_STATUS)));
            obj.put(COLUMN_ORDER_NOTES, c.getString(c.getColumnIndexOrThrow(COLUMN_ORDER_NOTES)));

            insertRecycleEntry(db, "CUSTOM_ORDER", orderId, itemTitle, custName, obj.toString());
            int deleted = db.delete(TABLE_CUSTOM_ORDERS, COLUMN_ID + " = ?", new String[]{String.valueOf(orderId)});
            if (deleted > 0) {
                db.setTransactionSuccessful();
                return true;
            }
        } catch (Exception e) {
            Log.e("Database", "Error moving custom order to recycle bin", e);
        } finally {
            db.endTransaction();
        }
        return false;
    }

    public boolean moveGoldSchemeToRecycleBin(int schemeId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try (Cursor c = db.query(TABLE_GOLD_SCHEMES, null, COLUMN_ID + " = ?", new String[]{String.valueOf(schemeId)}, null, null, null, "1")) {
            if (c == null || !c.moveToFirst()) return false;
            JSONObject obj = new JSONObject();
            String custName = c.getString(c.getColumnIndexOrThrow(COLUMN_ORDER_CUSTOMER_NAME));
            String schemeName = c.getString(c.getColumnIndexOrThrow(COLUMN_SCHEME_NAME));
            obj.put(COLUMN_CUSTOMER_ID, c.isNull(c.getColumnIndexOrThrow(COLUMN_CUSTOMER_ID)) ? 0L : c.getLong(c.getColumnIndexOrThrow(COLUMN_CUSTOMER_ID)));
            obj.put(COLUMN_ORDER_CUSTOMER_NAME, custName);
            obj.put(COLUMN_ORDER_CUSTOMER_PHONE, c.getString(c.getColumnIndexOrThrow(COLUMN_ORDER_CUSTOMER_PHONE)));
            obj.put(COLUMN_ORDER_CUSTOMER_VILLAGE, c.getString(c.getColumnIndexOrThrow(COLUMN_ORDER_CUSTOMER_VILLAGE)));
            obj.put(COLUMN_SCHEME_NAME, schemeName);
            obj.put(COLUMN_ORDER_METAL_TYPE, c.getString(c.getColumnIndexOrThrow(COLUMN_ORDER_METAL_TYPE)));
            obj.put(COLUMN_SCHEME_MONTHLY_AMOUNT, c.getDouble(c.getColumnIndexOrThrow(COLUMN_SCHEME_MONTHLY_AMOUNT)));
            obj.put(COLUMN_SCHEME_TOTAL_MONTHS, c.getInt(c.getColumnIndexOrThrow(COLUMN_SCHEME_TOTAL_MONTHS)));
            obj.put(COLUMN_SCHEME_BONUS_AMOUNT, c.getDouble(c.getColumnIndexOrThrow(COLUMN_SCHEME_BONUS_AMOUNT)));
            obj.put(COLUMN_SCHEME_PAID_MONTHS, c.getInt(c.getColumnIndexOrThrow(COLUMN_SCHEME_PAID_MONTHS)));
            obj.put(COLUMN_SCHEME_TOTAL_PAID, c.getDouble(c.getColumnIndexOrThrow(COLUMN_SCHEME_TOTAL_PAID)));
            obj.put(COLUMN_SCHEME_START_DATE, c.getString(c.getColumnIndexOrThrow(COLUMN_SCHEME_START_DATE)));
            obj.put(COLUMN_SCHEME_NEXT_DUE_DATE, c.getString(c.getColumnIndexOrThrow(COLUMN_SCHEME_NEXT_DUE_DATE)));
            obj.put(COLUMN_SCHEME_STATUS, c.getString(c.getColumnIndexOrThrow(COLUMN_SCHEME_STATUS)));
            obj.put(COLUMN_SCHEME_NOTES, c.getString(c.getColumnIndexOrThrow(COLUMN_SCHEME_NOTES)));

            JSONArray installments = new JSONArray();
            try (Cursor instC = db.query(TABLE_SCHEME_INSTALLMENTS, null, COLUMN_INST_SCHEME_ID + " = ?", new String[]{String.valueOf(schemeId)}, null, null, null)) {
                if (instC != null) {
                    while (instC.moveToNext()) {
                        JSONObject inst = new JSONObject();
                        inst.put(COLUMN_INST_MONTH_NO, instC.getInt(instC.getColumnIndexOrThrow(COLUMN_INST_MONTH_NO)));
                        inst.put(COLUMN_INST_AMOUNT, instC.getDouble(instC.getColumnIndexOrThrow(COLUMN_INST_AMOUNT)));
                        inst.put(COLUMN_PAYMENT_MODE, instC.getString(instC.getColumnIndexOrThrow(COLUMN_PAYMENT_MODE)));
                        inst.put(COLUMN_INST_PAID_DATE, instC.getString(instC.getColumnIndexOrThrow(COLUMN_INST_PAID_DATE)));
                        inst.put(COLUMN_INST_NOTE, instC.getString(instC.getColumnIndexOrThrow(COLUMN_INST_NOTE)));
                        installments.put(inst);
                    }
                }
            }
            obj.put("installments", installments);

            insertRecycleEntry(db, "GOLD_SCHEME", schemeId, schemeName, custName, obj.toString());
            db.delete(TABLE_SCHEME_INSTALLMENTS, COLUMN_INST_SCHEME_ID + " = ?", new String[]{String.valueOf(schemeId)});
            int deleted = db.delete(TABLE_GOLD_SCHEMES, COLUMN_ID + " = ?", new String[]{String.valueOf(schemeId)});
            if (deleted > 0) {
                db.setTransactionSuccessful();
                return true;
            }
        } catch (Exception e) {
            Log.e("Database", "Error moving gold scheme to recycle bin", e);
        } finally {
            db.endTransaction();
        }
        return false;
    }

    public boolean moveSupplierToRecycleBin(int supplierId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try (Cursor c = db.query(TABLE_SUPPLIERS, null, COLUMN_ID + " = ?", new String[]{String.valueOf(supplierId)}, null, null, null, "1")) {
            if (c == null || !c.moveToFirst()) return false;
            String name = c.getString(c.getColumnIndexOrThrow(COLUMN_NAME));
            String phone = c.getString(c.getColumnIndexOrThrow(COLUMN_PHONE));
            String address = c.getString(c.getColumnIndexOrThrow(COLUMN_SUPPLIER_ADDRESS));
            double cashBal = c.getDouble(c.getColumnIndexOrThrow(COLUMN_SUPPLIER_CASH_BALANCE));
            double goldBal = c.getDouble(c.getColumnIndexOrThrow(COLUMN_SUPPLIER_GOLD_BALANCE));
            double silverBal = c.getDouble(c.getColumnIndexOrThrow(COLUMN_SUPPLIER_SILVER_BALANCE));

            JSONObject obj = new JSONObject();
            obj.put(COLUMN_NAME, name);
            obj.put(COLUMN_PHONE, phone == null ? "" : phone);
            obj.put(COLUMN_SUPPLIER_ADDRESS, address == null ? "" : address);
            obj.put(COLUMN_SUPPLIER_CASH_BALANCE, cashBal);
            obj.put(COLUMN_SUPPLIER_GOLD_BALANCE, goldBal);
            obj.put(COLUMN_SUPPLIER_SILVER_BALANCE, silverBal);

            JSONArray purchases = new JSONArray();
            try (Cursor pc = db.query(TABLE_PURCHASE_BILLS, null, COLUMN_SUPPLIER_ID + " = ?", new String[]{String.valueOf(supplierId)}, null, null, null)) {
                if (pc != null) {
                    while (pc.moveToNext()) {
                        JSONObject p = new JSONObject();
                        p.put(COLUMN_TOTAL_AMOUNT, pc.getDouble(pc.getColumnIndexOrThrow(COLUMN_TOTAL_AMOUNT)));
                        p.put(COLUMN_PAID_AMOUNT, pc.getDouble(pc.getColumnIndexOrThrow(COLUMN_PAID_AMOUNT)));
                        p.put(COLUMN_PURCHASE_FINE_GOLD, pc.getDouble(pc.getColumnIndexOrThrow(COLUMN_PURCHASE_FINE_GOLD)));
                        p.put(COLUMN_PURCHASE_FINE_SILVER, pc.getDouble(pc.getColumnIndexOrThrow(COLUMN_PURCHASE_FINE_SILVER)));
                        p.put(COLUMN_PURCHASE_DATE, pc.getString(pc.getColumnIndexOrThrow(COLUMN_PURCHASE_DATE)));
                        p.put(COLUMN_PAYMENT_DETAILS, pc.getString(pc.getColumnIndexOrThrow(COLUMN_PAYMENT_DETAILS)));
                        purchases.put(p);
                    }
                }
            }
            obj.put("purchases", purchases);

            JSONArray ledger = new JSONArray();
            try (Cursor lc = db.query(TABLE_SUPPLIER_LEDGER, null, COLUMN_SUPPLIER_ID + " = ?", new String[]{String.valueOf(supplierId)}, null, null, null)) {
                if (lc != null) {
                    while (lc.moveToNext()) {
                        JSONObject l = new JSONObject();
                        l.put(COLUMN_SL_ENTRY_TYPE, lc.getString(lc.getColumnIndexOrThrow(COLUMN_SL_ENTRY_TYPE)));
                        l.put(COLUMN_TOTAL_AMOUNT, lc.getDouble(lc.getColumnIndexOrThrow(COLUMN_TOTAL_AMOUNT)));
                        l.put(COLUMN_PAID_AMOUNT, lc.getDouble(lc.getColumnIndexOrThrow(COLUMN_PAID_AMOUNT)));
                        l.put(COLUMN_SL_CASH_CHANGE, lc.getDouble(lc.getColumnIndexOrThrow(COLUMN_SL_CASH_CHANGE)));
                        l.put(COLUMN_SL_GOLD_CHANGE, lc.getDouble(lc.getColumnIndexOrThrow(COLUMN_SL_GOLD_CHANGE)));
                        l.put(COLUMN_SL_SILVER_CHANGE, lc.getDouble(lc.getColumnIndexOrThrow(COLUMN_SL_SILVER_CHANGE)));
                        l.put(COLUMN_SL_RESULTING_CASH, lc.getDouble(lc.getColumnIndexOrThrow(COLUMN_SL_RESULTING_CASH)));
                        l.put(COLUMN_SL_RESULTING_GOLD, lc.getDouble(lc.getColumnIndexOrThrow(COLUMN_SL_RESULTING_GOLD)));
                        l.put(COLUMN_SL_RESULTING_SILVER, lc.getDouble(lc.getColumnIndexOrThrow(COLUMN_SL_RESULTING_SILVER)));
                        l.put(COLUMN_SL_NOTE, lc.getString(lc.getColumnIndexOrThrow(COLUMN_SL_NOTE)));
                        l.put(COLUMN_SL_CREATED_AT, lc.getString(lc.getColumnIndexOrThrow(COLUMN_SL_CREATED_AT)));
                        ledger.put(l);
                    }
                }
            }
            obj.put("ledger", ledger);

            insertRecycleEntry(db, "SUPPLIER", supplierId, name, phone == null ? "" : phone, obj.toString());
            db.delete(TABLE_SUPPLIER_LEDGER, COLUMN_SUPPLIER_ID + " = ?", new String[]{String.valueOf(supplierId)});
            db.delete(TABLE_PURCHASE_BILLS, COLUMN_SUPPLIER_ID + " = ?", new String[]{String.valueOf(supplierId)});
            int deleted = db.delete(TABLE_SUPPLIERS, COLUMN_ID + " = ?", new String[]{String.valueOf(supplierId)});
            if (deleted > 0) {
                db.setTransactionSuccessful();
                return true;
            }
        } catch (Exception e) {
            Log.e("Database", "Error moving supplier to recycle bin", e);
        } finally {
            db.endTransaction();
        }
        return false;
    }

    private void insertRecycleEntry(SQLiteDatabase db, String entityType, int entityId, String title, String subtitle, String payloadJson) {
        ContentValues cv = new ContentValues();
        cv.put(COLUMN_RB_ENTITY_TYPE, entityType);
        cv.put(COLUMN_RB_ENTITY_ID, entityId);
        cv.put(COLUMN_RB_TITLE, title == null ? "" : title);
        cv.put(COLUMN_RB_SUBTITLE, subtitle == null ? "" : subtitle);
        cv.put(COLUMN_RB_PAYLOAD_JSON, payloadJson);
        db.insert(TABLE_RECYCLE_BIN, null, cv);
    }

    public boolean restoreFromRecycleBin(int recycleId) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.beginTransaction();
        try (Cursor c = db.query(TABLE_RECYCLE_BIN,
                new String[]{COLUMN_RB_ENTITY_TYPE, COLUMN_RB_PAYLOAD_JSON},
                COLUMN_ID + " = ?", new String[]{String.valueOf(recycleId)}, null, null, null, "1")) {
            if (c == null || !c.moveToFirst()) return false;
            String entityType = c.getString(0);
            JSONObject obj = new JSONObject(c.getString(1));

            boolean restored = false;
            if ("ITEM".equals(entityType)) {
                ContentValues cv = new ContentValues();
                cv.put(COLUMN_NAME, obj.optString(COLUMN_NAME));
                cv.put(COLUMN_WEIGHT, obj.optDouble(COLUMN_WEIGHT, 0.0));
                cv.put(COLUMN_TYPE, obj.optString(COLUMN_TYPE));
                cv.put(COLUMN_BARCODE, BarcodeUtils.normalize(obj.optString(COLUMN_BARCODE, "")));
                cv.put(COLUMN_IS_SOLD, obj.optInt(COLUMN_IS_SOLD, 0));
                restored = db.insert(TABLE_ITEMS, null, cv) != -1;
            } else if ("EXPENSE".equals(entityType)) {
                ContentValues cv = new ContentValues();
                cv.put(COLUMN_EXPENSE_TITLE, obj.optString(COLUMN_EXPENSE_TITLE));
                cv.put(COLUMN_EXPENSE_AMOUNT, obj.optDouble(COLUMN_EXPENSE_AMOUNT, 0.0));
                cv.put(COLUMN_EXPENSE_CATEGORY, obj.optString(COLUMN_EXPENSE_CATEGORY, ""));
                cv.put(COLUMN_EXPENSE_DATE, obj.optString(COLUMN_EXPENSE_DATE, ""));
                restored = db.insert(TABLE_EXPENSES, null, cv) != -1;
            } else if ("DRAFT".equals(entityType)) {
                ContentValues cv = new ContentValues();
                cv.put(COLUMN_DRAFT_CUSTOMER_NAME, obj.optString(COLUMN_DRAFT_CUSTOMER_NAME, ""));
                cv.put(COLUMN_DRAFT_JSON_DATA, obj.optString(COLUMN_DRAFT_JSON_DATA, "{}"));
                String createdAt = obj.optString(COLUMN_DRAFT_CREATED_AT, "");
                if (!createdAt.isEmpty()) cv.put(COLUMN_DRAFT_CREATED_AT, createdAt);
                restored = db.insert(TABLE_BILL_DRAFTS, null, cv) != -1;
            } else if ("CUSTOM_ORDER".equals(entityType)) {
                ContentValues cv = new ContentValues();
                long custId = obj.optLong(COLUMN_CUSTOMER_ID, 0L);
                if (custId > 0) cv.put(COLUMN_CUSTOMER_ID, custId); else cv.putNull(COLUMN_CUSTOMER_ID);
                cv.put(COLUMN_ORDER_CUSTOMER_NAME, obj.optString(COLUMN_ORDER_CUSTOMER_NAME, ""));
                cv.put(COLUMN_ORDER_CUSTOMER_PHONE, obj.optString(COLUMN_ORDER_CUSTOMER_PHONE, ""));
                cv.put(COLUMN_ORDER_CUSTOMER_VILLAGE, obj.optString(COLUMN_ORDER_CUSTOMER_VILLAGE, ""));
                cv.put(COLUMN_ORDER_ITEM_TITLE, obj.optString(COLUMN_ORDER_ITEM_TITLE, ""));
                cv.put(COLUMN_ORDER_METAL_TYPE, obj.optString(COLUMN_ORDER_METAL_TYPE, ""));
                cv.put(COLUMN_ORDER_PURITY, obj.optString(COLUMN_ORDER_PURITY, ""));
                cv.put(COLUMN_ORDER_TARGET_WEIGHT, obj.optDouble(COLUMN_ORDER_TARGET_WEIGHT, 0.0));
                cv.put(COLUMN_ORDER_LOCKED_RATE, obj.optDouble(COLUMN_ORDER_LOCKED_RATE, 0.0));
                cv.put(COLUMN_ORDER_ESTIMATED_TOTAL, obj.optDouble(COLUMN_ORDER_ESTIMATED_TOTAL, 0.0));
                cv.put(COLUMN_ORDER_ADVANCE_PAID, obj.optDouble(COLUMN_ORDER_ADVANCE_PAID, 0.0));
                cv.put(COLUMN_ORDER_DUE_DATE, obj.optString(COLUMN_ORDER_DUE_DATE, ""));
                cv.put(COLUMN_ORDER_ASSIGNED_KARIGAR, obj.optString(COLUMN_ORDER_ASSIGNED_KARIGAR, ""));
                cv.put(COLUMN_ORDER_STATUS, obj.optString(COLUMN_ORDER_STATUS, "Pending"));
                cv.put(COLUMN_ORDER_NOTES, obj.optString(COLUMN_ORDER_NOTES, ""));
                restored = db.insert(TABLE_CUSTOM_ORDERS, null, cv) != -1;
            } else if ("GOLD_SCHEME".equals(entityType)) {
                ContentValues cv = new ContentValues();
                long custId = obj.optLong(COLUMN_CUSTOMER_ID, 0L);
                if (custId > 0) cv.put(COLUMN_CUSTOMER_ID, custId); else cv.putNull(COLUMN_CUSTOMER_ID);
                cv.put(COLUMN_ORDER_CUSTOMER_NAME, obj.optString(COLUMN_ORDER_CUSTOMER_NAME, ""));
                cv.put(COLUMN_ORDER_CUSTOMER_PHONE, obj.optString(COLUMN_ORDER_CUSTOMER_PHONE, ""));
                cv.put(COLUMN_ORDER_CUSTOMER_VILLAGE, obj.optString(COLUMN_ORDER_CUSTOMER_VILLAGE, ""));
                cv.put(COLUMN_SCHEME_NAME, obj.optString(COLUMN_SCHEME_NAME, ""));
                cv.put(COLUMN_ORDER_METAL_TYPE, obj.optString(COLUMN_ORDER_METAL_TYPE, "Gold"));
                cv.put(COLUMN_SCHEME_MONTHLY_AMOUNT, obj.optDouble(COLUMN_SCHEME_MONTHLY_AMOUNT, 0.0));
                cv.put(COLUMN_SCHEME_TOTAL_MONTHS, obj.optInt(COLUMN_SCHEME_TOTAL_MONTHS, 12));
                cv.put(COLUMN_SCHEME_BONUS_AMOUNT, obj.optDouble(COLUMN_SCHEME_BONUS_AMOUNT, 0.0));
                cv.put(COLUMN_SCHEME_PAID_MONTHS, obj.optInt(COLUMN_SCHEME_PAID_MONTHS, 0));
                cv.put(COLUMN_SCHEME_TOTAL_PAID, obj.optDouble(COLUMN_SCHEME_TOTAL_PAID, 0.0));
                cv.put(COLUMN_SCHEME_START_DATE, obj.optString(COLUMN_SCHEME_START_DATE, ""));
                cv.put(COLUMN_SCHEME_NEXT_DUE_DATE, obj.optString(COLUMN_SCHEME_NEXT_DUE_DATE, ""));
                cv.put(COLUMN_SCHEME_STATUS, obj.optString(COLUMN_SCHEME_STATUS, "Active"));
                cv.put(COLUMN_SCHEME_NOTES, obj.optString(COLUMN_SCHEME_NOTES, ""));
                long newSchemeId = db.insert(TABLE_GOLD_SCHEMES, null, cv);
                if (newSchemeId != -1) {
                    JSONArray installments = obj.optJSONArray("installments");
                    if (installments != null) {
                        for (int i = 0; i < installments.length(); i++) {
                            JSONObject inst = installments.optJSONObject(i);
                            if (inst == null) continue;
                            ContentValues icv = new ContentValues();
                            icv.put(COLUMN_INST_SCHEME_ID, newSchemeId);
                            icv.put(COLUMN_INST_MONTH_NO, inst.optInt(COLUMN_INST_MONTH_NO, i + 1));
                            icv.put(COLUMN_INST_AMOUNT, inst.optDouble(COLUMN_INST_AMOUNT, 0.0));
                            icv.put(COLUMN_PAYMENT_MODE, inst.optString(COLUMN_PAYMENT_MODE, "Cash"));
                            icv.put(COLUMN_INST_PAID_DATE, inst.optString(COLUMN_INST_PAID_DATE, ""));
                            icv.put(COLUMN_INST_NOTE, inst.optString(COLUMN_INST_NOTE, ""));
                            db.insert(TABLE_SCHEME_INSTALLMENTS, null, icv);
                        }
                    }
                    restored = true;
                }
            } else if ("SUPPLIER".equals(entityType)) {
                ContentValues cv = new ContentValues();
                cv.put(COLUMN_NAME, obj.optString(COLUMN_NAME, ""));
                cv.put(COLUMN_PHONE, obj.optString(COLUMN_PHONE, ""));
                cv.put(COLUMN_SUPPLIER_ADDRESS, obj.optString(COLUMN_SUPPLIER_ADDRESS, ""));
                cv.put(COLUMN_SUPPLIER_CASH_BALANCE, obj.optDouble(COLUMN_SUPPLIER_CASH_BALANCE, 0.0));
                cv.put(COLUMN_SUPPLIER_GOLD_BALANCE, obj.optDouble(COLUMN_SUPPLIER_GOLD_BALANCE, 0.0));
                cv.put(COLUMN_SUPPLIER_SILVER_BALANCE, obj.optDouble(COLUMN_SUPPLIER_SILVER_BALANCE, 0.0));
                long newSupplierId = db.insert(TABLE_SUPPLIERS, null, cv);
                if (newSupplierId != -1) {
                    JSONArray purchases = obj.optJSONArray("purchases");
                    if (purchases != null) {
                        for (int i = 0; i < purchases.length(); i++) {
                            JSONObject p = purchases.optJSONObject(i);
                            if (p == null) continue;
                            ContentValues pcv = new ContentValues();
                            pcv.put(COLUMN_SUPPLIER_ID, newSupplierId);
                            pcv.put(COLUMN_TOTAL_AMOUNT, p.optDouble(COLUMN_TOTAL_AMOUNT, 0.0));
                            pcv.put(COLUMN_PAID_AMOUNT, p.optDouble(COLUMN_PAID_AMOUNT, 0.0));
                            pcv.put(COLUMN_PURCHASE_FINE_GOLD, p.optDouble(COLUMN_PURCHASE_FINE_GOLD, 0.0));
                            pcv.put(COLUMN_PURCHASE_FINE_SILVER, p.optDouble(COLUMN_PURCHASE_FINE_SILVER, 0.0));
                            pcv.put(COLUMN_PURCHASE_DATE, p.optString(COLUMN_PURCHASE_DATE, ""));
                            pcv.put(COLUMN_PAYMENT_DETAILS, p.optString(COLUMN_PAYMENT_DETAILS, ""));
                            db.insert(TABLE_PURCHASE_BILLS, null, pcv);
                        }
                    }
                    JSONArray ledger = obj.optJSONArray("ledger");
                    if (ledger != null) {
                        for (int i = 0; i < ledger.length(); i++) {
                            JSONObject l = ledger.optJSONObject(i);
                            if (l == null) continue;
                            ContentValues lcv = new ContentValues();
                            lcv.put(COLUMN_SUPPLIER_ID, newSupplierId);
                            lcv.put(COLUMN_SL_ENTRY_TYPE, l.optString(COLUMN_SL_ENTRY_TYPE, "PURCHASE"));
                            lcv.put(COLUMN_TOTAL_AMOUNT, l.optDouble(COLUMN_TOTAL_AMOUNT, 0.0));
                            lcv.put(COLUMN_PAID_AMOUNT, l.optDouble(COLUMN_PAID_AMOUNT, 0.0));
                            lcv.put(COLUMN_SL_CASH_CHANGE, l.optDouble(COLUMN_SL_CASH_CHANGE, 0.0));
                            lcv.put(COLUMN_SL_GOLD_CHANGE, l.optDouble(COLUMN_SL_GOLD_CHANGE, 0.0));
                            lcv.put(COLUMN_SL_SILVER_CHANGE, l.optDouble(COLUMN_SL_SILVER_CHANGE, 0.0));
                            lcv.put(COLUMN_SL_RESULTING_CASH, l.optDouble(COLUMN_SL_RESULTING_CASH, 0.0));
                            lcv.put(COLUMN_SL_RESULTING_GOLD, l.optDouble(COLUMN_SL_RESULTING_GOLD, 0.0));
                            lcv.put(COLUMN_SL_RESULTING_SILVER, l.optDouble(COLUMN_SL_RESULTING_SILVER, 0.0));
                            lcv.put(COLUMN_SL_NOTE, l.optString(COLUMN_SL_NOTE, ""));
                            lcv.put(COLUMN_SL_CREATED_AT, l.optString(COLUMN_SL_CREATED_AT, ""));
                            db.insert(TABLE_SUPPLIER_LEDGER, null, lcv);
                        }
                    }
                    restored = true;
                }
            }

            if (restored) {
                db.delete(TABLE_RECYCLE_BIN, COLUMN_ID + " = ?", new String[]{String.valueOf(recycleId)});
                db.setTransactionSuccessful();
                return true;
            }
        } catch (Exception e) {
            Log.e("Database", "Error restoring from recycle bin id=" + recycleId, e);
        } finally {
            db.endTransaction();
        }
        return false;
    }

    public int permanentlyDeleteFromRecycleBin(int recycleId) {
        SQLiteDatabase db = this.getWritableDatabase();
        return db.delete(TABLE_RECYCLE_BIN, COLUMN_ID + " = ?", new String[]{String.valueOf(recycleId)});
    }

    public int emptyRecycleBin() {
        SQLiteDatabase db = this.getWritableDatabase();
        return db.delete(TABLE_RECYCLE_BIN, null, null);
    }
}
