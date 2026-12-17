package com.youtubetv.lite44.ui;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.youtubetv.lite44.BuildConfig;
import com.youtubetv.lite44.R;
import com.youtubetv.lite44.db.HistoryDbHelper;
import com.youtubetv.lite44.network.RemoteClientConfig;
import com.youtubetv.lite44.network.YouTubeApi;
import com.youtubetv.lite44.update.AppUpdatePrefs;
import com.youtubetv.lite44.util.AppErrorLogger;
import com.youtubetv.lite44.util.DeviceUtils;
import com.youtubetv.lite44.util.KidsLockManager;
import com.youtubetv.lite44.util.SleepTimerManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Structured 5-group Settings screen for Android TV (D-Pad friendly) and Phone:
 * 1. Playback & Video   2. Subtitles   3. KitKat Performance & Network
 * 4. Family & Timer     5. System & OTA Updates
 */
public class SettingsActivity extends AppCompatActivity {
    public static final String EXTRA_RESULT_ACTION = "extra_result_action";
    public static final String ACTION_CHECK_UPDATE = "action_check_update";
    public static final String ACTION_REFRESH_FEED = "action_refresh_feed";
    public static final String ACTION_KIDS_ENABLED = "action_kids_enabled";

    private static final String PREFS_NAME = "youtube_tv_lite_prefs";
    public static final String KEY_SPONSORBLOCK = "pref_sponsorblock_enabled";
    public static final String KEY_SHOW_DISLIKES = "pref_show_dislikes";
    private static final String KEY_PREFERRED_QUALITY = "pref_quality";
    private static final String KEY_AUTO_ABR = "pref_auto_abr";
    private static final String KEY_PREFERRED_CODEC = "pref_codec";
    private static final String KEY_AUTOPLAY = "pref_autoplay";
    private static final String KEY_CAPTION_LANG = "pref_caption_lang";
    private static final String KEY_CAPTION_SIZE_SP = "pref_caption_size_sp";

    private LinearLayout container;
    private AppUpdatePrefs updatePrefs;
    private int cachedErrorLogCount = 0;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "yt-settings-io");
        t.setDaemon(true);
        return t;
    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        updatePrefs = new AppUpdatePrefs(this);
        container = findViewById(R.id.layoutSettingsContainer);
        TextView btnBack = findViewById(R.id.btnSettingsBack);
        TextView tvVer = findViewById(R.id.tvSettingsVersion);
        tvVer.setText("v" + BuildConfig.VERSION_NAME + " (mã " + BuildConfig.VERSION_CODE + ")");
        btnBack.setOnClickListener(v -> finish());
        btnBack.setOnFocusChangeListener((v, hasFocus) ->
                v.animate().scaleX(hasFocus ? 1.06f : 1.0f).scaleY(hasFocus ? 1.06f : 1.0f).setDuration(100).start());

        rebuildRows();
        loadErrorLogCountAsync();
    }

    private void loadErrorLogCountAsync() {
        if (ioExecutor.isShutdown()) return;
        ioExecutor.execute(() -> {
            final int count = AppErrorLogger.getInstance(SettingsActivity.this).getEntryCount();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                cachedErrorLogCount = count;
                rebuildRows();
            });
        });
    }

    private void rebuildRows() {
        if (container == null) return;
        container.removeAllViews();

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        boolean isUltraLite = DeviceUtils.isUltraLiteModeEnabled(this);
        String quality = prefs.getString(KEY_PREFERRED_QUALITY, "AUTO");
        String codec = prefs.getString(KEY_PREFERRED_CODEC, "AUTO");
        boolean autoplay = prefs.getBoolean(KEY_AUTOPLAY, true);
        boolean sponsorBlock = prefs.getBoolean(KEY_SPONSORBLOCK, true);
        boolean showDislikes = prefs.getBoolean(KEY_SHOW_DISLIKES, true);
        String captionLang = prefs.getString(KEY_CAPTION_LANG, "OFF");
        int captionSize = prefs.getInt(KEY_CAPTION_SIZE_SP, DeviceUtils.isTv(this) ? 28 : 22);
        String regionGl = YouTubeApi.getInstance().getPreferredGl();
        String langHl = YouTubeApi.getInstance().getPreferredHl();
        boolean kidsLock = KidsLockManager.isEnabled(this);
        boolean sleepActive = SleepTimerManager.getInstance().isActive();
        boolean autoUpdate = updatePrefs != null && updatePrefs.isAutoUpdateEnabled();

        // GROUP 1: Playback & Video
        addGroupHeader("🎬 1. Phát lại & Hình ảnh");
        addRow("Độ phân giải mặc định",
                "AUTO".equalsIgnoreCase(quality) ? "Tự động (1080p/720p)" : quality,
                this::showQualityDialog);
        addRow("Bộ giải mã Video (Codec)",
                formatCodecLabel(codec),
                this::showCodecDialog);
        addRow("Tự động phát video kế tiếp (Up-Next)",
                autoplay ? "BẬT" : "TẮT",
                () -> {
                    prefs.edit().putBoolean(KEY_AUTOPLAY, !autoplay).apply();
                    rebuildRows();
                });
        addRow("SponsorBlock — Tự bỏ qua quảng cáo lồng / Intro",
                sponsorBlock ? "BẬT" : "TẮT",
                () -> {
                    prefs.edit().putBoolean(KEY_SPONSORBLOCK, !sponsorBlock).apply();
                    Toast.makeText(this, !sponsorBlock ? "Đã BẬT SponsorBlock" : "Đã TẮT SponsorBlock", Toast.LENGTH_SHORT).show();
                    rebuildRows();
                });
        addRow("Hiển thị lượt Không thích (Return YouTube Dislike)",
                showDislikes ? "BẬT" : "TẮT",
                () -> {
                    prefs.edit().putBoolean(KEY_SHOW_DISLIKES, !showDislikes).apply();
                    rebuildRows();
                });

        // GROUP 2: Subtitles
        addGroupHeader("💬 2. Phụ đề (Subtitles / CC)");
        addRow("Ngôn ngữ phụ đề mặc định",
                formatCaptionLangLabel(captionLang),
                this::showCaptionLangDialog);
        addRow("Cỡ chữ phụ đề trên màn hình",
                captionSize + "sp",
                this::showCaptionSizeDialog);

        // GROUP 3: Performance & Network
        addGroupHeader("⚡ 3. Hiệu năng KitKat & Mạng");
        addRow("Chế độ Siêu nhẹ (Tối ưu RAM 512MB TV Box)",
                isUltraLite ? "BẬT" : "TẮT",
                () -> {
                    prefs.edit().putBoolean(MainActivity.KEY_ULTRA_LITE, !isUltraLite).apply();
                    rebuildRows();
                });
        addRow("Khu vực & Ngôn ngữ nội dung (hl / gl)",
                regionGl + " / " + langHl,
                this::showRegionDialog);
        RemoteClientConfig.ConfigSnapshot rc = RemoteClientConfig.getInstance().get();
        addRow("Làm mới Cấu hình Client từ xa (GitHub)",
                "IOSP " + rc.iosProducerVersion,
                () -> {
                    Toast.makeText(this, "🔄 Đang tải remote_config.json...", Toast.LENGTH_SHORT).show();
                    RemoteClientConfig.getInstance().refreshAsync(YouTubeApi.getInstance().getOkHttpClient(),
                            (ok, msg) -> runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed()) return;
                                Toast.makeText(SettingsActivity.this, (ok ? "✅ " : "⚠️ ") + msg, Toast.LENGTH_LONG).show();
                                rebuildRows();
                            }));
                });
        addRow("Dọn bộ nhớ đệm hình ảnh & HTTP Cache",
                "Giải phóng RAM/đĩa",
                () -> {
                    if (ioExecutor.isShutdown()) return;
                    ioExecutor.execute(() -> {
                        try {
                            Glide.get(getApplicationContext()).clearDiskCache();
                            YouTubeApi.getInstance().clearHttpDiskCache();
                        } catch (Throwable ignored) {}
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            try { Glide.get(getApplicationContext()).clearMemory(); } catch (Throwable ignored) {}
                            Toast.makeText(SettingsActivity.this, "🧹 Đã dọn sạch Cache hình ảnh & mạng!", Toast.LENGTH_SHORT).show();
                        });
                    });
                });

        // GROUP 4: Family & Timer
        addGroupHeader("👨‍👩‍👧 4. Gia đình & Hẹn giờ");
        addRow("Chế độ Trẻ em (Khóa mã PIN 4 số)",
                kidsLock ? "ĐANG BẬT" : "TẮT",
                this::showKidsLockFlow);
        addRow("Hẹn giờ tắt ứng dụng khi ngủ (Sleep Timer)",
                sleepActive ? "Còn " + SleepTimerManager.getInstance().formatRemainingShort() : "TẮT",
                this::showSleepTimerDialog);

        // GROUP 5: System & OTA Updates
        addGroupHeader("🛡️ 5. Hệ thống & Cập nhật OTA");
        addRow("Kiểm tra & Cập nhật phiên bản mới (SHA-256 + HTTPS)",
                "v" + BuildConfig.VERSION_NAME,
                () -> {
                    Intent res = new Intent();
                    res.putExtra(EXTRA_RESULT_ACTION, ACTION_CHECK_UPDATE);
                    setResult(RESULT_OK, res);
                    finish();
                });
        addRow("Tự động kiểm tra cập nhật khi mở ứng dụng",
                autoUpdate ? "BẬT" : "TẮT",
                () -> {
                    if (updatePrefs != null) {
                        updatePrefs.setAutoUpdateEnabled(!autoUpdate);
                        rebuildRows();
                    }
                });
        addRow("Cấu hình đường dẫn cập nhật (HTTPS version.json)",
                "GitHub",
                this::showUpdateUrlDialog);
        addRow("Nhật ký lỗi & Chẩn đoán hệ thống",
                cachedErrorLogCount + " bản ghi",
                () -> startActivity(new Intent(this, ErrorLogActivity.class)));
        addRow("Xóa toàn bộ lịch sử xem",
                "Xóa DB",
                this::confirmClearHistory);
        addRow("Thông tin ứng dụng",
                "YouTube TV Lite v" + BuildConfig.VERSION_NAME,
                this::showAboutDialog);
    }

    private void addGroupHeader(String title) {
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(Color.parseColor("#00E5FF"));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        lp.bottomMargin = dp(6);
        tv.setLayoutParams(lp);
        container.addView(tv);
    }

    private void addRow(String title, String value, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.bg_st_sidebar_item);
        row.setFocusable(true);
        row.setClickable(true);
        int padH = dp(14);
        int padV = dp(11);
        row.setPadding(padH, padV, padH, padV);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(4);
        row.setLayoutParams(lp);

        final TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(Color.WHITE);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(tvTitle);

        final TextView tvValue = new TextView(this);
        tvValue.setText(value);
        tvValue.setTextColor(Color.parseColor("#00E5FF"));
        tvValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        tvValue.setTypeface(Typeface.DEFAULT_BOLD);
        tvValue.setPadding(dp(10), 0, 0, 0);
        row.addView(tvValue);

        row.setOnClickListener(v -> {
            if (onClick != null) onClick.run();
        });
        row.setOnFocusChangeListener((v, hasFocus) -> {
            tvTitle.setTextColor(hasFocus ? Color.parseColor("#0F0F0F") : Color.WHITE);
            tvValue.setTextColor(hasFocus ? Color.parseColor("#005566") : Color.parseColor("#00E5FF"));
            v.animate().scaleX(hasFocus ? 1.015f : 1.0f).scaleY(hasFocus ? 1.015f : 1.0f).setDuration(90).start();
        });

        container.addView(row);
    }

    private String formatCodecLabel(String codec) {
        if ("VP9".equalsIgnoreCase(codec) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            return "VP9 / 4K Phần cứng";
        }
        if ("H264".equalsIgnoreCase(codec)) return "H.264 / AVC";
        return "Tự động tối ưu";
    }

    private String formatCaptionLangLabel(String lang) {
        if (lang == null || "OFF".equalsIgnoreCase(lang)) return "Tắt";
        if ("AUTO_VI".equalsIgnoreCase(lang)) return "Tự dịch Tiếng Việt";
        if ("vi".equalsIgnoreCase(lang)) return "Tiếng Việt (VI)";
        if ("en".equalsIgnoreCase(lang)) return "Tiếng Anh (EN)";
        return lang.toUpperCase();
    }

    private void showQualityDialog() {
        final String[] labels = {
                "🌟 Tự động nét & mượt nhất (1080p / 720p)",
                "💎 2160p (4K UHD - Máy đời mới API 21+)",
                "📺 1440p (2K QHD - Máy đời mới API 21+)",
                "📺 1080p (Full HD)",
                "🎬 720p (HD - Siêu mượt cho TV)",
                "⚡ 480p (SD - Mạng yếu)",
                "📶 360p (Tiết kiệm dữ liệu)"
        };
        final String[] vals = { "AUTO", "2160p", "1440p", "1080p", "720p", "480p", "360p" };
        new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("📺 Độ phân giải mặc định")
                .setItems(labels, (d, w) -> {
                    String q = vals[w];
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                            .putString(KEY_PREFERRED_QUALITY, q)
                            .putBoolean(KEY_AUTO_ABR, "AUTO".equalsIgnoreCase(q))
                            .apply();
                    rebuildRows();
                }).show();
    }

    private void showCodecDialog() {
        boolean vp9Capable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && YouTubeApi.isHardwareVp9Supported();
        final String[] labels = vp9Capable
                ? new String[]{
                        "Tự động tối ưu (Khuyên dùng)",
                        "H.264 / AVC (Mát máy, ổn định 100%)",
                        "VP9 / 4K Phần cứng (Mở khóa 1440p / 2160p trên Android 5+)"
                }
                : new String[]{
                        "Tự động tối ưu (Khuyên dùng)",
                        "H.264 / AVC (Tăng tốc phần cứng KitKat)"
                };
        final String[] vals = vp9Capable ? new String[]{"AUTO", "H264", "VP9"} : new String[]{"AUTO", "H264"};
        new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("🚀 Bộ giải mã Video")
                .setItems(labels, (d, w) -> {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                            .putString(KEY_PREFERRED_CODEC, vals[w]).apply();
                    rebuildRows();
                }).show();
    }

    private void showCaptionLangDialog() {
        final String[] labels = { "Tắt phụ đề", "Tiếng Việt (vi)", "🌐 Dịch tự động sang Tiếng Việt", "Tiếng Anh (en)" };
        final String[] vals = { "OFF", "vi", "AUTO_VI", "en" };
        new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("💬 Ngôn ngữ phụ đề mặc định")
                .setItems(labels, (d, w) -> {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                            .putString(KEY_CAPTION_LANG, vals[w]).apply();
                    rebuildRows();
                }).show();
    }

    private void showCaptionSizeDialog() {
        final String[] labels = { "Nhỏ (16sp)", "Vừa (22sp)", "Lớn (28sp)", "Rất lớn (34sp)" };
        final int[] vals = { 16, 22, 28, 34 };
        new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("🔤 Cỡ chữ phụ đề")
                .setItems(labels, (d, w) -> {
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                            .putInt(KEY_CAPTION_SIZE_SP, vals[w]).apply();
                    rebuildRows();
                }).show();
    }

    private void showRegionDialog() {
        final String[] labels = {
                "🇻🇳 Việt Nam (VN / Tiếng Việt)",
                "🇺🇸 Hoa Kỳ (US / English)",
                "🇯🇵 Nhật Bản (JP / 日本語)",
                "🇰🇷 Hàn Quốc (KR / 한국어)",
                "🇬🇧 Vương quốc Anh (GB / English)",
                "🇸🇬 Singapore (SG / English)"
        };
        final String[] gls = { "VN", "US", "JP", "KR", "GB", "SG" };
        final String[] hls = { "vi", "en", "ja", "ko", "en", "en" };
        new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("🌏 Khu vực & Ngôn ngữ YouTube")
                .setItems(labels, (d, w) -> {
                    YouTubeApi.getInstance().setRegionAndLanguage(this, gls[w], hls[w]);
                    Intent res = new Intent();
                    res.putExtra(EXTRA_RESULT_ACTION, ACTION_REFRESH_FEED);
                    setResult(RESULT_OK, res);
                    Toast.makeText(this, "Đã chuyển khu vực: " + gls[w] + " (" + hls[w] + ")", Toast.LENGTH_SHORT).show();
                    rebuildRows();
                }).show();
    }

    private void showKidsLockFlow() {
        if (KidsLockManager.isEnabled(this)) {
            KidsLockManager.showPinDialog(this, "🔓 Tắt Chế độ Trẻ em",
                    "Nhập mã PIN 4 số hiện tại", new KidsLockManager.PinCallback() {
                        @Override
                        public void onPinSubmitted(String pin, Runnable err, Runnable dismiss) {
                            if (KidsLockManager.disableWithPin(SettingsActivity.this, pin)) {
                                dismiss.run();
                                Toast.makeText(SettingsActivity.this, "🔓 Đã TẮT Chế độ Trẻ em", Toast.LENGTH_SHORT).show();
                                rebuildRows();
                            } else {
                                err.run();
                            }
                        }
                        @Override public void onCancelled() {}
                    });
        } else {
            KidsLockManager.showPinDialog(this, "🔒 Đặt mã PIN Trẻ em (1/2)",
                    "Nhập mã PIN 4 chữ số mới", new KidsLockManager.PinCallback() {
                        @Override
                        public void onPinSubmitted(final String firstPin, Runnable err1, Runnable dismiss1) {
                            dismiss1.run();
                            KidsLockManager.showPinDialog(SettingsActivity.this, "🔒 Xác nhận mã PIN (2/2)",
                                    "Nhập lại mã PIN 4 chữ số", new KidsLockManager.PinCallback() {
                                        @Override
                                        public void onPinSubmitted(String secondPin, Runnable err2, Runnable dismiss2) {
                                            if (firstPin.equals(secondPin) && KidsLockManager.enableWithPin(SettingsActivity.this, firstPin)) {
                                                dismiss2.run();
                                                Intent res = new Intent();
                                                res.putExtra(EXTRA_RESULT_ACTION, ACTION_KIDS_ENABLED);
                                                setResult(RESULT_OK, res);
                                                Toast.makeText(SettingsActivity.this, "🔒 Đã BẬT Chế độ Trẻ em!", Toast.LENGTH_LONG).show();
                                                rebuildRows();
                                            } else {
                                                err2.run();
                                            }
                                        }
                                        @Override public void onCancelled() {}
                                    });
                        }
                        @Override public void onCancelled() {}
                    });
        }
    }

    private void showSleepTimerDialog() {
        final String[] options = { "Tắt hẹn giờ", "15 phút", "30 phút", "45 phút", "60 phút", "90 phút", "120 phút" };
        final int[] mins = { 0, 15, 30, 45, 60, 90, 120 };
        new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("⏰ Hẹn giờ tắt ứng dụng")
                .setItems(options, (d, w) -> {
                    if (mins[w] <= 0) {
                        SleepTimerManager.getInstance().cancel();
                        Toast.makeText(this, "Đã tắt hẹn giờ", Toast.LENGTH_SHORT).show();
                    } else {
                        SleepTimerManager.getInstance().startMinutes(mins[w]);
                        Toast.makeText(this, "Sẽ tự tắt ứng dụng sau " + mins[w] + " phút", Toast.LENGTH_SHORT).show();
                    }
                    rebuildRows();
                }).show();
    }

    private void showUpdateUrlDialog() {
        final EditText input = new EditText(this);
        input.setText(updatePrefs != null ? updatePrefs.getUpdateUrl() : AppUpdatePrefs.DEFAULT_UPDATE_URL);
        input.setTextColor(Color.WHITE);
        input.setSingleLine(true);
        new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("🔗 Link kiểm tra cập nhật (HTTPS)")
                .setView(input)
                .setPositiveButton("Lưu", (d, w) -> {
                    String url = input.getText().toString().trim();
                    if (updatePrefs != null && com.youtubetv.lite44.update.AppUpdater.isValidHttpsUrl(url)) {
                        updatePrefs.setUpdateUrl(url);
                        Toast.makeText(this, "Đã lưu link HTTPS cập nhật", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "Chỉ chấp nhận đường dẫn https:// hợp lệ", Toast.LENGTH_LONG).show();
                    }
                })
                .setNeutralButton("Mặc định", (d, w) -> {
                    if (updatePrefs != null) updatePrefs.resetDefaultUpdateUrl();
                    Toast.makeText(this, "Đã khôi phục link GitHub mặc định", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void confirmClearHistory() {
        new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("Xóa lịch sử xem")
                .setMessage("Xóa toàn bộ video đã xem trên thiết bị?")
                .setPositiveButton("Xóa hết", (d, w) -> {
                    if (ioExecutor.isShutdown()) return;
                    ioExecutor.execute(() -> {
                        HistoryDbHelper.getInstance(SettingsActivity.this).clearHistory();
                        runOnUiThread(() -> Toast.makeText(SettingsActivity.this, "Đã xóa sạch lịch sử xem", Toast.LENGTH_SHORT).show());
                    });
                })
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void showAboutDialog() {
        String msg = "★ YouTube TV Lite v" + BuildConfig.VERSION_NAME + " (mã " + BuildConfig.VERSION_CODE + ")\n\n"
                + "• Single-DEX siêu gọn với R8, tối ưu Android 4.4.2 KitKat (512MB RAM) & Android 12+\n"
                + "• Xác thực TLS hiện đại (Conscrypt + ISRG/GTS/DigiCert CA) & DoH DNS dự phòng\n"
                + "• Cấu hình Client từ xa (remote_config.json) & OTA kiểm tra SHA-256 + HTTPS\n"
                + "• InnerTube /next + /browse: Trang Kênh, Kênh đăng ký nội bộ, Chapters, Bình luận\n"
                + "• SmartTube Pro: SponsorBlock, Return YouTube Dislike, Audio-Only, Phụ đề dịch VI, Khóa Trẻ em PIN, PiP";
        new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("Thông tin ứng dụng")
                .setMessage(msg)
                .setPositiveButton("Đóng", null)
                .show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        ioExecutor.shutdown();
        super.onDestroy();
    }
}
