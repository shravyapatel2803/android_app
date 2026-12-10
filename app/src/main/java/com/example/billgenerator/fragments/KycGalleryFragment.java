package com.example.billgenerator.fragments;

import android.app.Dialog;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.util.LruCache;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.billgenerator.R;
import com.example.billgenerator.adapters.BillHistoryAdapter;
import com.example.billgenerator.database.databaseSystem;
import com.example.billgenerator.models.BillHistoryModel;

import java.io.File;
import java.util.ArrayList;

public class KycGalleryFragment extends Fragment {

    private RecyclerView recyclerView;
    private TextView emptyText;
    private databaseSystem dbHelper;
    private KycAdapter adapter;
    private ArrayList<KycItem> kycList = new ArrayList<>();
    private LruCache<String, Bitmap> thumbnailCache;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_kyc_gallery, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        recyclerView = view.findViewById(R.id.kyc_recycler_view);
        emptyText = view.findViewById(R.id.kyc_empty_text);
        dbHelper = databaseSystem.getInstance(requireContext());

        int maxMemoryKb = (int) (Runtime.getRuntime().maxMemory() / 1024L);
        int cacheSizeKb = Math.min(4 * 1024, Math.max(512, maxMemoryKb / 16));
        thumbnailCache = new LruCache<>(cacheSizeKb) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return Math.max(1, value.getByteCount() / 1024);
            }
        };

        recyclerView.setLayoutManager(new GridLayoutManager(requireContext(), 2));
        adapter = new KycAdapter();
        recyclerView.setAdapter(adapter);

        loadKycPhotos();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (thumbnailCache != null) {
            thumbnailCache.evictAll();
        }
    }

    private void loadKycPhotos() {
        databaseSystem.databaseExecutor.execute(() -> {
            ArrayList<KycItem> loaded = new ArrayList<>();
            SQLiteDatabase db = dbHelper.getReadableDatabase();
            try (Cursor cursor = db.query("customer", null, "customer_photo IS NOT NULL AND customer_photo != ''", null, null, null, "name ASC")) {
                if (cursor != null) {
                    while (cursor.moveToNext()) {
                        loaded.add(new KycItem(
                                cursor.getInt(cursor.getColumnIndexOrThrow("id")),
                                cursor.getString(cursor.getColumnIndexOrThrow("name")),
                                cursor.getString(cursor.getColumnIndexOrThrow("phone")),
                                cursor.getString(cursor.getColumnIndexOrThrow("customer_photo"))
                        ));
                    }
                }
            }

            if (getActivity() != null && isAdded()) {
                getActivity().runOnUiThread(() -> {
                    if (!isAdded()) return;
                    kycList.clear();
                    kycList.addAll(loaded);
                    if (kycList.isEmpty()) {
                        emptyText.setVisibility(View.VISIBLE);
                        recyclerView.setVisibility(View.GONE);
                    } else {
                        emptyText.setVisibility(View.GONE);
                        recyclerView.setVisibility(View.VISIBLE);
                        adapter.notifyDataSetChanged();
                    }
                });
            }
        });
    }

    private void showKycDetails(KycItem item) {
        if (!isAdded()) return;
        final Dialog dialog = new Dialog(requireContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_kyc_details);

        Window window = dialog.getWindow();
        if (window != null) {
            com.example.billgenerator.security.ScreenSecurityHelper.secureWindow(requireContext(), window);
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }

        ImageView fullImage = dialog.findViewById(R.id.kyc_detail_image);
        TextView nameText = dialog.findViewById(R.id.kyc_detail_name);
        TextView phoneText = dialog.findViewById(R.id.kyc_detail_phone);
        RecyclerView billsRecyclerView = dialog.findViewById(R.id.kyc_detail_bills_recycler);
        ImageButton closeBtn = dialog.findViewById(R.id.btn_close_kyc_details);

        nameText.setText(item.name);
        phoneText.setText(item.phone);
        Bitmap cachedThumb = (thumbnailCache != null && item.photoPath != null) ? thumbnailCache.get(item.photoPath) : null;
        if (cachedThumb != null && !cachedThumb.isRecycled()) {
            fullImage.setImageBitmap(cachedThumb);
        } else {
            fullImage.setImageResource(android.R.drawable.ic_menu_gallery);
        }

        billsRecyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));

        databaseSystem.databaseExecutor.execute(() -> {
            Bitmap fullBitmap = decodeSampledBitmap(item.photoPath, 900, 900);
            ArrayList<BillHistoryModel> bills = new ArrayList<>();
            SQLiteDatabase db = dbHelper.getReadableDatabase();
            String query = "SELECT b.id, c.name, b.bill_date, b.total_amount, b.debt_amount " +
                    "FROM bills b JOIN customer c ON b.customer_id = c.id " +
                    "WHERE b.customer_id = ? ORDER BY b.id DESC";
            try (Cursor cursor = db.rawQuery(query, new String[]{String.valueOf(item.customerId)})) {
                if (cursor != null) {
                    while (cursor.moveToNext()) {
                        bills.add(new BillHistoryModel(
                                cursor.getInt(0),
                                cursor.getString(1),
                                cursor.getString(2),
                                cursor.getString(2),
                                cursor.getDouble(3),
                                cursor.getDouble(4)
                        ));
                    }
                }
            }

            if (getActivity() != null && isAdded()) {
                getActivity().runOnUiThread(() -> {
                    if (!isAdded() || !dialog.isShowing()) return;
                    if (fullBitmap != null) {
                        fullImage.setImageBitmap(fullBitmap);
                    }
                    BillHistoryAdapter billsAdapter = new BillHistoryAdapter(requireContext(), bills);
                    billsRecyclerView.setAdapter(billsAdapter);
                });
            }
        });

        if (closeBtn != null) closeBtn.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private Bitmap decodeSampledBitmap(String path, int reqWidth, int reqHeight) {
        if (path == null || path.trim().isEmpty()) return null;
        File file = new File(path);
        if (!file.exists()) return null;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, options);
        int inSampleSize = 1;
        if (options.outHeight > reqHeight || options.outWidth > reqWidth) {
            final int halfHeight = options.outHeight / 2;
            final int halfWidth = options.outWidth / 2;
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2;
            }
        }
        options.inSampleSize = inSampleSize;
        options.inJustDecodeBounds = false;
        options.inPreferredConfig = Bitmap.Config.RGB_565;
        return BitmapFactory.decodeFile(path, options);
    }

    private static class KycItem {
        int customerId;
        String name, phone, photoPath;
        KycItem(int id, String name, String phone, String photoPath) {
            this.customerId = id; this.name = name; this.phone = phone; this.photoPath = photoPath;
        }
    }

    private class KycAdapter extends RecyclerView.Adapter<KycAdapter.VH> {
        @NonNull @Override public VH onCreateViewHolder(@NonNull ViewGroup p, int vt) {
            return new VH(LayoutInflater.from(getContext()).inflate(R.layout.item_kyc_photo, p, false));
        }
        @Override public void onBindViewHolder(@NonNull VH h, int pos) {
            KycItem item = kycList.get(pos);
            h.name.setText(item.name);
            h.phone.setText(item.phone);

            final String path = item.photoPath;
            h.img.setTag(path);
            Bitmap cached = (thumbnailCache != null && path != null) ? thumbnailCache.get(path) : null;
            if (cached != null && !cached.isRecycled()) {
                h.img.setImageBitmap(cached);
            } else {
                h.img.setImageResource(android.R.drawable.ic_menu_gallery);
                if (path != null && !path.trim().isEmpty()) {
                    databaseSystem.databaseExecutor.execute(() -> {
                        Bitmap decoded = decodeSampledBitmap(path, 260, 260);
                        if (decoded != null && thumbnailCache != null) {
                            thumbnailCache.put(path, decoded);
                        }
                        if (getActivity() != null && isAdded()) {
                            getActivity().runOnUiThread(() -> {
                                if (!isAdded()) return;
                                if (path.equals(h.img.getTag())) {
                                    if (decoded != null && !decoded.isRecycled()) {
                                        h.img.setImageBitmap(decoded);
                                    } else {
                                        h.img.setImageResource(android.R.drawable.ic_menu_gallery);
                                    }
                                }
                            });
                        }
                    });
                }
            }

            h.itemView.setOnClickListener(v -> showKycDetails(item));
        }
        @Override public int getItemCount() { return kycList.size(); }
        class VH extends RecyclerView.ViewHolder {
            ImageView img; TextView name, phone;
            VH(View v) { super(v); img = v.findViewById(R.id.img_kyc_thumbnail); name = v.findViewById(R.id.kyc_customer_name); phone = v.findViewById(R.id.kyc_customer_phone); }
        }
    }
}
