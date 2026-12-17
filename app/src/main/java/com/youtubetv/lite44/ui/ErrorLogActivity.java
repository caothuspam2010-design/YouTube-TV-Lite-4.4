package com.youtubetv.lite44.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.youtubetv.lite44.R;
import com.youtubetv.lite44.adapter.ErrorLogAdapter;
import com.youtubetv.lite44.util.AppErrorLogger;
import com.youtubetv.lite44.util.DeviceUtils;

import java.util.List;

/**
 * Displays recorded application crashes, resolution mismatches/fallbacks, and playback errors
 * with filtering, detail inspection, clipboard copy, and clear support for both Phone and Android TV.
 */
public class ErrorLogActivity extends AppCompatActivity {

    private static final String FILTER_ALL = "ALL";

    private TextView btnBackLogs;
    private TextView btnClearLogs;
    private TextView btnFilterAll;
    private TextView btnFilterCrash;
    private TextView btnFilterQuality;
    private TextView btnFilterPlayback;
    private RecyclerView rvErrorLogs;
    private View layoutEmptyLogs;

    private ErrorLogAdapter adapter;
    private String activeFilter = FILTER_ALL;
    private AlertDialog activeDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_error_log);

        btnBackLogs = findViewById(R.id.btnBackLogs);
        btnClearLogs = findViewById(R.id.btnClearLogs);
        btnFilterAll = findViewById(R.id.btnFilterAll);
        btnFilterCrash = findViewById(R.id.btnFilterCrash);
        btnFilterQuality = findViewById(R.id.btnFilterQuality);
        btnFilterPlayback = findViewById(R.id.btnFilterPlayback);
        rvErrorLogs = findViewById(R.id.rvErrorLogs);
        layoutEmptyLogs = findViewById(R.id.layoutEmptyLogs);

        adapter = new ErrorLogAdapter(this::showEntryDetailDialog);
        rvErrorLogs.setLayoutManager(new LinearLayoutManager(this));
        rvErrorLogs.setAdapter(adapter);

        btnBackLogs.setOnClickListener(v -> finish());
        btnClearLogs.setOnClickListener(v -> confirmClearAllLogs());

        btnFilterAll.setOnClickListener(v -> setFilter(FILTER_ALL));
        btnFilterCrash.setOnClickListener(v -> setFilter(AppErrorLogger.CATEGORY_CRASH));
        btnFilterQuality.setOnClickListener(v -> setFilter(AppErrorLogger.CATEGORY_QUALITY));
        btnFilterPlayback.setOnClickListener(v -> setFilter(AppErrorLogger.CATEGORY_PLAYBACK));

        setupChipFocusContrast(btnBackLogs, false);
        setupChipFocusContrast(btnClearLogs, false);
        setupChipFocusContrast(btnFilterAll, true);
        setupChipFocusContrast(btnFilterCrash, false);
        setupChipFocusContrast(btnFilterQuality, false);
        setupChipFocusContrast(btnFilterPlayback, false);

        refreshLogs(true);
    }

    private void setupChipFocusContrast(final TextView btn, final boolean defaultSelected) {
        if (btn == null) return;
        btn.setTag(defaultSelected);
        btn.setOnFocusChangeListener((v, hasFocus) -> {
            boolean selected = Boolean.TRUE.equals(v.getTag());
            if (hasFocus) {
                btn.setTextColor(Color.parseColor("#0F0F0F"));
                v.animate().scaleX(1.05f).scaleY(1.05f).setDuration(100).start();
            } else {
                btn.setTextColor(selected ? Color.parseColor("#00E5FF") : Color.WHITE);
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(100).start();
            }
        });
    }

    private void setFilter(String filter) {
        activeFilter = filter;
        refreshLogs(false);
    }

    private void refreshLogs(boolean moveFocusToInitialTarget) {
        AppErrorLogger logger = AppErrorLogger.getInstance(this);
        int allCount = logger.getEntryCount();
        int crashCount = logger.getCountByCategory(AppErrorLogger.CATEGORY_CRASH);
        int qualityCount = logger.getCountByCategory(AppErrorLogger.CATEGORY_QUALITY);
        int playbackCount = logger.getCountByCategory(AppErrorLogger.CATEGORY_PLAYBACK);

        btnFilterAll.setText(formatFilterLabel(FILTER_ALL, "Tất cả", allCount));
        btnFilterCrash.setText(formatFilterLabel(AppErrorLogger.CATEGORY_CRASH, "💥 Văng app", crashCount));
        btnFilterQuality.setText(formatFilterLabel(AppErrorLogger.CATEGORY_QUALITY, "📺 Độ phân giải", qualityCount));
        btnFilterPlayback.setText(formatFilterLabel(AppErrorLogger.CATEGORY_PLAYBACK, "⚠️ Lỗi phát", playbackCount));

        applyFilterButtonStyle(btnFilterAll, FILTER_ALL.equals(activeFilter));
        applyFilterButtonStyle(btnFilterCrash, AppErrorLogger.CATEGORY_CRASH.equals(activeFilter));
        applyFilterButtonStyle(btnFilterQuality, AppErrorLogger.CATEGORY_QUALITY.equals(activeFilter));
        applyFilterButtonStyle(btnFilterPlayback, AppErrorLogger.CATEGORY_PLAYBACK.equals(activeFilter));

        List<AppErrorLogger.ErrorEntry> entries = logger.getEntriesByCategory(activeFilter);
        adapter.setEntries(entries);

        boolean empty = entries.isEmpty();
        layoutEmptyLogs.setVisibility(empty ? View.VISIBLE : View.GONE);
        rvErrorLogs.setVisibility(empty ? View.GONE : View.VISIBLE);
        btnClearLogs.setVisibility(allCount > 0 ? View.VISIBLE : View.GONE);

        if (moveFocusToInitialTarget) {
            if (!empty) {
                rvErrorLogs.post(() -> rvErrorLogs.requestFocus());
            } else {
                btnBackLogs.requestFocus();
            }
        }
    }

    private String formatFilterLabel(String filterKey, String baseLabel, int count) {
        String prefix = filterKey.equals(activeFilter) ? "✓ " : "";
        return prefix + baseLabel + " (" + count + ")";
    }

    private static void applyFilterButtonStyle(TextView btn, boolean selected) {
        if (btn == null) return;
        btn.setTag(selected);
        if (btn.hasFocus()) {
            btn.setTextColor(Color.parseColor("#0F0F0F"));
        } else {
            btn.setTextColor(selected ? Color.parseColor("#00E5FF") : Color.WHITE);
        }
    }

    private void showEntryDetailDialog(AppErrorLogger.ErrorEntry entry) {
        if (entry == null) {
            return;
        }
        String fullText = AppErrorLogger.formatEntryForClipboard(entry);

        int pad = (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 16, getResources().getDisplayMetrics());
        ScrollView scrollView = new ScrollView(this);
        scrollView.setBackgroundColor(Color.parseColor("#14141E"));
        scrollView.setFocusable(true);
        scrollView.setFocusableInTouchMode(true);
        TextView tv = new TextView(this);
        tv.setPadding(pad, pad, pad, pad);
        tv.setTextColor(Color.parseColor("#F5F5FF"));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setText(fullText);
        if (!DeviceUtils.isTv(this)) {
            tv.setTextIsSelectable(true);
        }
        scrollView.addView(tv);

        AlertDialog dialog = new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle(entry.getCategoryDisplayName() + " • " + entry.getFormattedTime())
                .setView(scrollView)
                .setNeutralButton("📋 Sao chép", (d, which) -> copyToClipboard(fullText))
                .setPositiveButton("Đóng", (d, which) -> d.dismiss())
                .create();
        showDarkDialog(dialog);
    }

    private void copyToClipboard(String text) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("YouTubeTVLiteErrorLog", text));
                Toast.makeText(this, "Đã sao chép chi tiết lỗi", Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) {
            Toast.makeText(this, "Không thể sao chép trên thiết bị này", Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmClearAllLogs() {
        AlertDialog dialog = new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("🗑️ Xóa nhật ký lỗi")
                .setMessage("Bạn có muốn xóa toàn bộ nhật ký lỗi đã lưu không?")
                .setPositiveButton("Xóa hết", (d, which) -> {
                    AppErrorLogger.getInstance(this).clear();
                    refreshLogs(true);
                    Toast.makeText(this, "Đã xóa sạch nhật ký lỗi", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Hủy", null)
                .create();
        showDarkDialog(dialog);
    }

    private void showDarkDialog(AlertDialog dialog) {
        if (isFinishing() || isDestroyed() || dialog == null) {
            return;
        }
        dismissActiveDialog();
        activeDialog = dialog;
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(R.drawable.bg_dark_dialog);
        }
        TextView titleView = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
        if (titleView != null) {
            titleView.setTextColor(Color.WHITE);
        }
        TextView msgView = dialog.findViewById(android.R.id.message);
        if (msgView != null) {
            msgView.setTextColor(Color.parseColor("#E6E6F0"));
        }
        if (dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null) {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#00E5FF"));
        }
        if (dialog.getButton(AlertDialog.BUTTON_NEUTRAL) != null) {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(Color.WHITE);
        }
        if (dialog.getButton(AlertDialog.BUTTON_NEGATIVE) != null) {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.parseColor("#B0B0C0"));
        }
    }

    private void dismissActiveDialog() {
        if (activeDialog != null) {
            try {
                if (activeDialog.isShowing()) {
                    activeDialog.dismiss();
                }
            } catch (Throwable ignored) {
            }
            activeDialog = null;
        }
    }

    @Override
    protected void onDestroy() {
        dismissActiveDialog();
        super.onDestroy();
    }
}

