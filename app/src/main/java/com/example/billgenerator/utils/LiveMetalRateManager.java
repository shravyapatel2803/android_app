package com.example.billgenerator.utils;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.billgenerator.R;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class LiveMetalRateManager {

    private static final String TAG = "LiveMetalRateManager";

    public static final String PREFS_APP_SETTINGS = "app_settings_prefs";
    public static final String PREFS_SHOP_PROFILE = "shop_profile_prefs";

    public static final String KEY_GOLD_24K = "daily_gold_24k";
    public static final String KEY_GOLD_22K = "daily_gold_22k";
    public static final String KEY_SILVER = "daily_silver_rate";
    public static final String KEY_UPDATED_AT = "daily_rates_updated_at";
    public static final String KEY_SOURCE = "daily_rates_source";
    public static final String KEY_LOCATION = "daily_rates_location";
    public static final String KEY_MANUAL_DATE = "daily_rates_manual_date";
    public static final String KEY_AUTO_LIVE_RATES = "auto_fetch_live_rates";
    public static final String KEY_LAST_FETCH_MS = "last_live_rate_fetch_ms";

    public static final String SOURCE_LIVE = "live";
    public static final String SOURCE_MANUAL = "manual";

    private static final double TROY_OUNCE_TO_GRAMS = 31.1034768;
    // Customs duty + AIDC + 3% GST + standard domestic bullion spread over international spot
    private static final double INDIA_BULLION_PARITY_FACTOR = 1.095;
    private static final long AUTO_FETCH_THROTTLE_MS = 30L * 60L * 1000L;

    private static final ExecutorService FETCH_EXECUTOR = Executors.newSingleThreadExecutor();
    private static volatile Handler mainHandler;

    public enum FetchStatus {
        UPDATED,
        OFFLINE_KEPT_EXISTING,
        SKIPPED_MANUAL_OVERRIDE,
        SKIPPED_DISABLED,
        SKIPPED_RECENT,
        FAILED_KEPT_EXISTING
    }

    public static final class RateSnapshot {
        public final long gold24kPer10g;
        public final long gold22kPer10g;
        public final long silverPerKg;
        public final String locationLabel;
        public final String updatedAt;

        public RateSnapshot(long gold24kPer10g, long gold22kPer10g, long silverPerKg,
                            String locationLabel, String updatedAt) {
            this.gold24kPer10g = gold24kPer10g;
            this.gold22kPer10g = gold22kPer10g;
            this.silverPerKg = silverPerKg;
            this.locationLabel = locationLabel;
            this.updatedAt = updatedAt;
        }
    }

    public static final class ResolvedLocation {
        public final String city;
        public final String state;
        public final String displayLabel;

        public ResolvedLocation(String city, String state, String displayLabel) {
            this.city = city == null ? "" : city.trim();
            this.state = state == null ? "" : state.trim();
            this.displayLabel = displayLabel == null ? "" : displayLabel.trim();
        }
    }

    public interface RateFetchCallback {
        void onComplete(FetchStatus status, @Nullable RateSnapshot snapshot);
    }

    private LiveMetalRateManager() {
    }

    public static boolean isOnline(@NonNull Context context) {
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        Network network = cm.getActiveNetwork();
        if (network == null) return false;
        NetworkCapabilities caps = cm.getNetworkCapabilities(network);
        if (caps == null) return false;
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    public static boolean hasLocationPermission(@NonNull Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean hasManualOverrideForToday(@NonNull Context context) {
        SharedPreferences sp = context.getSharedPreferences(PREFS_APP_SETTINGS, Context.MODE_PRIVATE);
        String source = sp.getString(KEY_SOURCE, "");
        String manualDate = sp.getString(KEY_MANUAL_DATE, "");
        String todayIso = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        return SOURCE_MANUAL.equals(source) && todayIso.equals(manualDate);
    }

    public static void markManualRatesSaved(@NonNull Context context, String g24, String g22, String silver) {
        String now = new SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(new Date());
        String todayIso = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        SharedPreferences sp = context.getSharedPreferences(PREFS_APP_SETTINGS, Context.MODE_PRIVATE);
        sp.edit()
                .putString(KEY_GOLD_24K, g24 == null ? "" : g24.trim())
                .putString(KEY_GOLD_22K, g22 == null ? "" : g22.trim())
                .putString(KEY_SILVER, silver == null ? "" : silver.trim())
                .putString(KEY_UPDATED_AT, now)
                .putString(KEY_SOURCE, SOURCE_MANUAL)
                .putString(KEY_MANUAL_DATE, todayIso)
                .apply();
        com.example.billgenerator.widgets.MetalRateWidgetProvider.updateAllWidgets(context);
    }

    public static void fetchIfEligible(@NonNull Context context, boolean forceManual, @Nullable RateFetchCallback callback) {
        Context appContext = context.getApplicationContext();
        SharedPreferences sp = appContext.getSharedPreferences(PREFS_APP_SETTINGS, Context.MODE_PRIVATE);

        if (!forceManual) {
            if (!sp.getBoolean(KEY_AUTO_LIVE_RATES, true)) {
                dispatchCallback(callback, FetchStatus.SKIPPED_DISABLED, null);
                return;
            }
            if (hasManualOverrideForToday(appContext)) {
                dispatchCallback(callback, FetchStatus.SKIPPED_MANUAL_OVERRIDE, null);
                return;
            }
            long lastFetch = sp.getLong(KEY_LAST_FETCH_MS, 0L);
            boolean hasExisting = !TextUtils.isEmpty(sp.getString(KEY_GOLD_24K, ""))
                    && !TextUtils.isEmpty(sp.getString(KEY_SILVER, ""));
            if (hasExisting && (System.currentTimeMillis() - lastFetch) < AUTO_FETCH_THROTTLE_MS) {
                dispatchCallback(callback, FetchStatus.SKIPPED_RECENT, null);
                return;
            }
        }

        if (!isOnline(appContext)) {
            dispatchCallback(callback, FetchStatus.OFFLINE_KEPT_EXISTING, null);
            return;
        }

        FETCH_EXECUTOR.execute(() -> {
            // Re-check right before saving so offline/manual changes made in the meantime are never clobbered
            if (!isOnline(appContext)) {
                dispatchCallback(callback, FetchStatus.OFFLINE_KEPT_EXISTING, null);
                return;
            }
            if (!forceManual && hasManualOverrideForToday(appContext)) {
                dispatchCallback(callback, FetchStatus.SKIPPED_MANUAL_OVERRIDE, null);
                return;
            }

            try {
                ResolvedLocation location = resolveUserLocation(appContext);
                double xauUsd = fetchSpotPriceUsd("https://api.gold-api.com/price/XAU");
                double xagUsd = fetchSpotPriceUsd("https://api.gold-api.com/price/XAG");
                double usdInr = fetchUsdToInrRate();

                if (xauUsd <= 100.0 || xagUsd <= 1.0 || usdInr <= 10.0) {
                    dispatchCallback(callback, FetchStatus.FAILED_KEPT_EXISTING, null);
                    return;
                }

                // Final safety check before persisting
                if (!isOnline(appContext)) {
                    dispatchCallback(callback, FetchStatus.OFFLINE_KEPT_EXISTING, null);
                    return;
                }
                if (!forceManual && hasManualOverrideForToday(appContext)) {
                    dispatchCallback(callback, FetchStatus.SKIPPED_MANUAL_OVERRIDE, null);
                    return;
                }

                RateSnapshot snapshot = calculateIndianBullionRates(xauUsd, xagUsd, usdInr, location);
                sp.edit()
                        .putString(KEY_GOLD_24K, String.valueOf(snapshot.gold24kPer10g))
                        .putString(KEY_GOLD_22K, String.valueOf(snapshot.gold22kPer10g))
                        .putString(KEY_SILVER, String.valueOf(snapshot.silverPerKg))
                        .putString(KEY_UPDATED_AT, snapshot.updatedAt)
                        .putString(KEY_SOURCE, SOURCE_LIVE)
                        .putString(KEY_LOCATION, snapshot.locationLabel)
                        .remove(KEY_MANUAL_DATE)
                        .putLong(KEY_LAST_FETCH_MS, System.currentTimeMillis())
                        .apply();

                com.example.billgenerator.widgets.MetalRateWidgetProvider.updateAllWidgets(appContext);
                RateAlertManager.checkAndNotifyIfTriggered(appContext, snapshot.gold24kPer10g, snapshot.silverPerKg);
                dispatchCallback(callback, FetchStatus.UPDATED, snapshot);
            } catch (Exception e) {
                Log.w(TAG, "Failed to fetch live metal rates; keeping existing saved rates.", e);
                dispatchCallback(callback, FetchStatus.FAILED_KEPT_EXISTING, null);
            }
        });
    }

    public static RateSnapshot calculateIndianBullionRates(double xauUsdPerOz, double xagUsdPerOz,
                                                           double usdToInr, @NonNull ResolvedLocation location) {
        double cityMultiplier = getCityRegionalMultiplier(location.city, location.state);

        double goldPerGramInr = (xauUsdPerOz / TROY_OUNCE_TO_GRAMS) * usdToInr * INDIA_BULLION_PARITY_FACTOR * cityMultiplier;
        double silverPerGramInr = (xagUsdPerOz / TROY_OUNCE_TO_GRAMS) * usdToInr * INDIA_BULLION_PARITY_FACTOR * cityMultiplier;

        long gold24kPer10g = Math.round((goldPerGramInr * 10.0) / 10.0) * 10L;
        long gold22kPer10g = Math.round((gold24kPer10g * (22.0 / 24.0)) / 10.0) * 10L;
        long silverPerKg = Math.round((silverPerGramInr * 1000.0) / 100.0) * 100L;

        String now = new SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(new Date());
        return new RateSnapshot(gold24kPer10g, gold22kPer10g, silverPerKg, location.displayLabel, now);
    }

    static double getCityRegionalMultiplier(String city, String state) {
        String c = (city == null ? "" : city).toLowerCase(Locale.US);
        String s = (state == null ? "" : state).toLowerCase(Locale.US);
        String combined = c + " " + s;

        if (combined.contains("mumbai") || combined.contains("ahmedabad") || combined.contains("surat")
                || combined.contains("rajkot") || combined.contains("vadodara") || combined.contains("gujarat")) {
            return 1.000;
        }
        if (combined.contains("kolkata") || combined.contains("west bengal")) {
            return 1.001;
        }
        if (combined.contains("delhi") || combined.contains("noida") || combined.contains("gurugram")
                || combined.contains("jaipur") || combined.contains("rajasthan")) {
            return 1.002;
        }
        if (combined.contains("kochi") || combined.contains("kerala") || combined.contains("pune")) {
            return 1.0025;
        }
        if (combined.contains("chennai") || combined.contains("tamil nadu") || combined.contains("hyderabad")
                || combined.contains("bengaluru") || combined.contains("bangalore")) {
            return 1.004;
        }
        return 1.0015;
    }

    @NonNull
    public static ResolvedLocation resolveUserLocation(@NonNull Context context) {
        if (hasLocationPermission(context)) {
            Location bestLocation = getBestLastKnownLocation(context);
            if (bestLocation != null && Geocoder.isPresent()) {
                try {
                    Geocoder geocoder = new Geocoder(context, Locale.ENGLISH);
                    List<Address> addresses = geocoder.getFromLocation(bestLocation.getLatitude(), bestLocation.getLongitude(), 1);
                    if (addresses != null && !addresses.isEmpty()) {
                        Address addr = addresses.get(0);
                        String city = firstNonEmpty(addr.getLocality(), addr.getSubAdminArea());
                        String state = safe(addr.getAdminArea());
                        String label = buildLocationLabel(context, city, state);
                        if (!label.isEmpty()) {
                            return new ResolvedLocation(city, state, label);
                        }
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Geocoder reverse lookup failed", e);
                }
            }
        }

        SharedPreferences shopPrefs = context.getSharedPreferences(PREFS_SHOP_PROFILE, Context.MODE_PRIVATE);
        String shopAddress = safe(shopPrefs.getString("address", ""));
        if (!shopAddress.isEmpty()) {
            if (Geocoder.isPresent()) {
                try {
                    Geocoder geocoder = new Geocoder(context, Locale.ENGLISH);
                    List<Address> addresses = geocoder.getFromLocationName(shopAddress, 1);
                    if (addresses != null && !addresses.isEmpty()) {
                        Address addr = addresses.get(0);
                        String city = firstNonEmpty(addr.getLocality(), addr.getSubAdminArea());
                        String state = safe(addr.getAdminArea());
                        String label = buildLocationLabel(context, city, state);
                        if (!label.isEmpty()) {
                            return new ResolvedLocation(city, state, label);
                        }
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Shop address geocoding failed", e);
                }
            }
            String guessedCity = extractCityTokenFromAddress(shopAddress);
            if (!guessedCity.isEmpty()) {
                return new ResolvedLocation(guessedCity, "", guessedCity);
            }
        }

        return new ResolvedLocation("", "", context.getString(R.string.rate_location_india));
    }

    @Nullable
    private static Location getBestLastKnownLocation(@NonNull Context context) {
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return null;

        Location best = null;
        String[] providers = {
                LocationManager.NETWORK_PROVIDER,
                LocationManager.GPS_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
        };
        for (String provider : providers) {
            try {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
                        && ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                    return null;
                }
                Location loc = lm.getLastKnownLocation(provider);
                if (loc != null && (best == null || loc.getTime() > best.getTime())) {
                    best = loc;
                }
            } catch (SecurityException | IllegalArgumentException ignored) {
            }
        }
        return best;
    }

    private static String buildLocationLabel(Context context, String city, String state) {
        if (!TextUtils.isEmpty(city)) return city;
        if (!TextUtils.isEmpty(state)) return state;
        return context.getString(R.string.rate_location_india);
    }

    private static String extractCityTokenFromAddress(String address) {
        String[] parts = address.split(",");
        for (int i = parts.length - 1; i >= 0; i--) {
            String token = parts[i].replaceAll("[0-9\\-]", "").trim();
            if (token.length() >= 3 && !token.equalsIgnoreCase("india")) {
                return token;
            }
        }
        return "";
    }

    private static double fetchSpotPriceUsd(String endpoint) throws Exception {
        String body = httpGet(endpoint);
        JSONObject json = new JSONObject(body);
        return json.optDouble("price", 0.0);
    }

    private static double fetchUsdToInrRate() throws Exception {
        try {
            String body = httpGet("https://open.er-api.com/v6/latest/USD");
            JSONObject json = new JSONObject(body);
            JSONObject rates = json.optJSONObject("rates");
            if (rates != null) {
                double inr = rates.optDouble("INR", 0.0);
                if (inr > 10.0) return inr;
            }
        } catch (Exception primaryError) {
            Log.w(TAG, "Primary FX API failed, trying fallback", primaryError);
        }

        String fallbackBody = httpGet("https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.json");
        JSONObject fallbackJson = new JSONObject(fallbackBody);
        JSONObject usdObj = fallbackJson.optJSONObject("usd");
        return usdObj != null ? usdObj.optDouble("inr", 0.0) : 0.0;
    }

    private static String httpGet(String urlStr) throws IOException {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", "JewellsManager-Android/1.0");

            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IOException("HTTP " + code + " from " + urlStr);
            }

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line);
                }
                return sb.toString();
            }
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static void dispatchCallback(@Nullable RateFetchCallback callback, FetchStatus status, @Nullable RateSnapshot snapshot) {
        if (callback == null) return;
        Handler handler = mainHandler;
        if (handler == null) {
            handler = new Handler(Looper.getMainLooper());
            mainHandler = handler;
        }
        handler.post(() -> callback.onComplete(status, snapshot));
    }

    private static String firstNonEmpty(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        return b == null ? "" : b.trim();
    }

    private static String safe(String s) {
        return s == null ? "" : s.trim();
    }
}
