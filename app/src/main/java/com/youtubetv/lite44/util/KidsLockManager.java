package com.youtubetv.lite44.util;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.youtubetv.lite44.R;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

/**
 * Parental Kids Lock protected by a 4-digit PIN (salted SHA-256 hash).
 * Provides a D-Pad + hardware remote numeric keypad (KEYCODE_0..9) + touch PIN dialog.
 */
public final class KidsLockManager {

    public interface PinCallback {
        void onPinSubmitted(String pin, Runnable showErrorAndReset, Runnable dismissDialog);
        void onCancelled();
    }

    private static final String PREFS_NAME = "youtube_tv_lite_prefs";
    private static final String KEY_KIDS_LOCK_ENABLED = "pref_kids_lock_enabled";
    private static final String KEY_KIDS_LOCK_HASH = "pref_kids_lock_pin_hash";
    private static final String KEY_KIDS_LOCK_SALT = "pref_kids_lock_pin_salt";

    private KidsLockManager() {
    }

    public static boolean isValidPinFormat(String pin) {
        if (pin == null || pin.length() != 4) {
            return false;
        }
        for (int i = 0; i < 4; i++) {
            char c = pin.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    public static String hashPin(String pin, String salt) {
        if (pin == null || salt == null) {
            return "";
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((salt + ":" + pin).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    public static boolean verifyPinHash(String pin, String salt, String expectedHash) {
        if (!isValidPinFormat(pin) || salt == null || salt.isEmpty() || expectedHash == null || expectedHash.isEmpty()) {
            return false;
        }
        String computed = hashPin(pin, salt);
        if (computed.length() != expectedHash.length()) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < computed.length(); i++) {
            diff |= computed.charAt(i) ^ expectedHash.charAt(i);
        }
        return diff == 0;
    }

    public static boolean isEnabled(Context context) {
        if (context == null) return false;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_KIDS_LOCK_ENABLED, false) && hasPinConfigured(context);
    }

    public static boolean hasPinConfigured(Context context) {
        if (context == null) return false;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String hash = prefs.getString(KEY_KIDS_LOCK_HASH, "");
        String salt = prefs.getString(KEY_KIDS_LOCK_SALT, "");
        return hash != null && !hash.isEmpty() && salt != null && !salt.isEmpty();
    }

    public static boolean enableWithPin(Context context, String pin) {
        if (context == null || !isValidPinFormat(pin)) {
            return false;
        }
        byte[] saltBytes = new byte[12];
        new SecureRandom().nextBytes(saltBytes);
        StringBuilder saltBuilder = new StringBuilder(saltBytes.length * 2);
        for (byte b : saltBytes) {
            saltBuilder.append(Character.forDigit((b >> 4) & 0xF, 16));
            saltBuilder.append(Character.forDigit(b & 0xF, 16));
        }
        String salt = saltBuilder.toString();
        String hash = hashPin(pin, salt);
        if (hash.isEmpty()) {
            return false;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putString(KEY_KIDS_LOCK_SALT, salt)
                .putString(KEY_KIDS_LOCK_HASH, hash)
                .putBoolean(KEY_KIDS_LOCK_ENABLED, true)
                .apply();
        return true;
    }

    public static boolean verifyPin(Context context, String pin) {
        if (context == null) return false;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String salt = prefs.getString(KEY_KIDS_LOCK_SALT, "");
        String expected = prefs.getString(KEY_KIDS_LOCK_HASH, "");
        return verifyPinHash(pin, salt, expected);
    }

    public static boolean disableWithPin(Context context, String pin) {
        if (!verifyPin(context, pin)) {
            return false;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_KIDS_LOCK_ENABLED, false).apply();
        return true;
    }

    /**
     * Shows a KitKat/TV/Phone compatible 4-digit PIN keypad dialog.
     * Supports hardware numeric keys (0..9, DEL, BACK) and on-screen D-Pad/touch buttons.
     */
    public static AlertDialog showPinDialog(final Activity activity,
                                            String title,
                                            String subtitle,
                                            final PinCallback callback) {
        if (activity == null || activity.isFinishing()) {
            return null;
        }
        final float density = activity.getResources().getDisplayMetrics().density;
        final int pad = Math.round(18 * density);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(Color.parseColor("#181A22"));

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(title);
        tvTitle.setTextColor(Color.WHITE);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        tvTitle.setGravity(Gravity.CENTER);
        root.addView(tvTitle);

        final TextView tvSubtitle = new TextView(activity);
        tvSubtitle.setText(subtitle != null ? subtitle : "Nhập mã PIN 4 chữ số (dùng phím số trên remote hoặc bấm chọn)");
        tvSubtitle.setTextColor(Color.parseColor("#B0B5C2"));
        tvSubtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tvSubtitle.setGravity(Gravity.CENTER);
        tvSubtitle.setPadding(0, Math.round(6 * density), 0, Math.round(12 * density));
        root.addView(tvSubtitle);

        final TextView tvPinDisplay = new TextView(activity);
        tvPinDisplay.setText("○   ○   ○   ○");
        tvPinDisplay.setTextColor(Color.parseColor("#00E5FF"));
        tvPinDisplay.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        tvPinDisplay.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tvPinDisplay.setGravity(Gravity.CENTER);
        tvPinDisplay.setPadding(0, Math.round(6 * density), 0, Math.round(14 * density));
        root.addView(tvPinDisplay);

        final StringBuilder pinBuffer = new StringBuilder(4);
        final AlertDialog[] dialogHolder = new AlertDialog[1];

        final Runnable updateDots = new Runnable() {
            @Override
            public void run() {
                StringBuilder dots = new StringBuilder();
                for (int i = 0; i < 4; i++) {
                    if (i > 0) dots.append("   ");
                    dots.append(i < pinBuffer.length() ? "●" : "○");
                }
                tvPinDisplay.setText(dots.toString());
            }
        };

        final Runnable showErrorAndReset = new Runnable() {
            @Override
            public void run() {
                pinBuffer.setLength(0);
                updateDots.run();
                tvSubtitle.setText("❌ Mã PIN không đúng. Vui lòng thử lại!");
                tvSubtitle.setTextColor(Color.parseColor("#FF5252"));
            }
        };

        final Runnable dismissDialog = new Runnable() {
            @Override
            public void run() {
                if (dialogHolder[0] != null && dialogHolder[0].isShowing()) {
                    dialogHolder[0].dismiss();
                }
            }
        };

        final View.OnClickListener digitHandler = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Object tag = v.getTag();
                if (!(tag instanceof String)) return;
                String action = (String) tag;
                if ("DEL".equals(action)) {
                    if (pinBuffer.length() > 0) {
                        pinBuffer.deleteCharAt(pinBuffer.length() - 1);
                        updateDots.run();
                    }
                    return;
                }
                if ("CANCEL".equals(action)) {
                    dismissDialog.run();
                    if (callback != null) callback.onCancelled();
                    return;
                }
                if (pinBuffer.length() < 4) {
                    pinBuffer.append(action);
                    updateDots.run();
                    if (pinBuffer.length() == 4 && callback != null) {
                        callback.onPinSubmitted(pinBuffer.toString(), showErrorAndReset, dismissDialog);
                    }
                }
            }
        };

        String[][] rows = {
                {"1", "2", "3"},
                {"4", "5", "6"},
                {"7", "8", "9"},
                {"DEL", "0", "CANCEL"}
        };

        Button firstButton = null;
        int btnWidth = Math.round(78 * density);
        int btnHeight = Math.round(46 * density);
        int btnMargin = Math.round(4 * density);

        for (String[] rowKeys : rows) {
            LinearLayout rowLayout = new LinearLayout(activity);
            rowLayout.setOrientation(LinearLayout.HORIZONTAL);
            rowLayout.setGravity(Gravity.CENTER);
            for (String key : rowKeys) {
                Button btn = new Button(activity);
                if ("DEL".equals(key)) {
                    btn.setText("⌫ Xóa");
                } else if ("CANCEL".equals(key)) {
                    btn.setText("Hủy");
                } else {
                    btn.setText(key);
                }
                btn.setTag(key);
                btn.setTextColor(Color.WHITE);
                btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, "DEL".equals(key) || "CANCEL".equals(key) ? 13 : 17);
                btn.setTypeface(Typeface.DEFAULT_BOLD);
                btn.setAllCaps(false);
                btn.setFocusable(true);
                btn.setFocusableInTouchMode(false);
                btn.setBackgroundResource(R.drawable.bg_tv_key_selector);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(btnWidth, btnHeight);
                lp.setMargins(btnMargin, btnMargin, btnMargin, btnMargin);
                btn.setLayoutParams(lp);
                btn.setOnClickListener(digitHandler);
                if (firstButton == null) {
                    firstButton = btn;
                }
                rowLayout.addView(btn);
            }
            root.addView(rowLayout);
        }

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setView(root)
                .setCancelable(true)
                .setOnCancelListener(d -> {
                    if (callback != null) callback.onCancelled();
                })
                .create();
        dialogHolder[0] = dialog;

        dialog.setOnKeyListener((d, keyCode, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN) {
                return false;
            }
            if (keyCode >= KeyEvent.KEYCODE_0 && keyCode <= KeyEvent.KEYCODE_9) {
                int digit = keyCode - KeyEvent.KEYCODE_0;
                if (pinBuffer.length() < 4) {
                    pinBuffer.append(digit);
                    updateDots.run();
                    if (pinBuffer.length() == 4 && callback != null) {
                        callback.onPinSubmitted(pinBuffer.toString(), showErrorAndReset, dismissDialog);
                    }
                }
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DEL) {
                if (pinBuffer.length() > 0) {
                    pinBuffer.deleteCharAt(pinBuffer.length() - 1);
                    updateDots.run();
                }
                return true;
            }
            return false;
        });

        dialog.show();
        if (firstButton != null) {
            firstButton.requestFocus();
        }
        return dialog;
    }
}
