package com.youtubetv.lite44.ui;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.gson.Gson;
import com.youtubetv.lite44.BuildConfig;
import com.youtubetv.lite44.R;
import com.youtubetv.lite44.adapter.CategoryAdapter;
import com.youtubetv.lite44.adapter.SmartTubeCardAdapter;
import com.youtubetv.lite44.adapter.TvShelfAdapter;
import com.youtubetv.lite44.adapter.VideoGridAdapter;
import com.youtubetv.lite44.db.HistoryDbHelper;
import com.youtubetv.lite44.model.CategoryItem;
import com.youtubetv.lite44.model.ChannelItem;
import com.youtubetv.lite44.model.ChannelPageResult;
import com.youtubetv.lite44.model.TvShelfItem;
import com.youtubetv.lite44.model.VideoItem;
import com.youtubetv.lite44.network.YouTubeApi;
import com.youtubetv.lite44.update.AppUpdatePrefs;
import com.youtubetv.lite44.update.AppUpdater;
import com.youtubetv.lite44.util.DeviceUtils;
import com.youtubetv.lite44.util.KidsLockManager;
import com.youtubetv.lite44.util.RecommendationEngine;
import com.youtubetv.lite44.util.SleepTimerManager;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public class MainActivity extends AppCompatActivity implements
        CategoryAdapter.OnCategoryClickListener,
        VideoGridAdapter.OnVideoClickListener,
        SmartTubeCardAdapter.OnVideoClickListener {

    private static final String TAG = "MainActivity";
    private static final String PREFS_NAME = "youtube_tv_lite_prefs";
    private static final String KEY_LAST_REFRESH_DATE = "last_refresh_date";
    private static final String KEY_PREFERRED_QUALITY = "pref_quality";
    private static final String KEY_AUTO_ABR = "pref_auto_abr";
    private static final String KEY_PREFERRED_CODEC = "pref_codec";
    private static final String KEY_AUTOPLAY = "pref_autoplay";
    public static final String KEY_ULTRA_LITE = "pref_ultra_lite";

    // Section Identifiers
    private static final int SECTION_HOME = 0;
    private static final int SECTION_TRENDING = 1;
    private static final int SECTION_MUSIC = 2;
    private static final int SECTION_GAMING = 3;
    private static final int SECTION_NEWS = 4;
    private static final int SECTION_KIDS = 5;
    private static final int SECTION_HISTORY = 6;
    private static final int SECTION_FAVORITES = 7;
    private static final int SECTION_SHORTS = 8;
    private static final int SECTION_SPORTS = 9;
    private static final int SECTION_LIVE = 10;
    private static final int SECTION_WATCH_LATER = 11;
    private static final int SECTION_SUBSCRIPTIONS = 12;
    private static final int REQ_SETTINGS = 3044;

    private static final Gson SHARED_GSON = new Gson();
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "yt-main-io");
        t.setDaemon(true);
        return t;
    });

    private int currentSection = SECTION_HOME;
    private Boolean lastAppliedTvUiMode = null;

    // Sidebar Overlay Views
    private LinearLayout layoutSidebar;
    private View navItemSearch;
    private TextView navItemRegionBadge;
    private View navItemHome;
    private View navItemSubscriptions;
    private View navItemShorts;
    private View navItemKids;
    private View navItemSports;
    private View navItemLive;
    private View navItemGaming;
    private View navItemNews;
    private View navItemMusic;
    private View navItemTrending;
    private View navItemHistory;
    private View navItemFavorites;
    private View navItemWatchLater;
    private View navItemErrorLog;
    private View navItemSettings;
    private View navItemUpdate;
    private TextView tvNavUpdateLabel;

    private boolean isSidebarExpanded = false;

    // Content Views
    private RecyclerView rvCategories;
    private RecyclerView rvVideos;
    private RecyclerView rvShelves;
    private View layoutLoading;
    private View layoutError;
    private TextView tvErrorMessage;
    private Button btnRetry;

    // SmartTube TV Header Views
    private View btnTvQuickSearch;
    private TextView btnTvRegionBadge;
    private View btnTvOpenMenu;
    private TextView btnTvAccountBadge;
    private TextView tvSubHeaderHint;
    private TextView tvKidsLockBadge;
    private TextView tvSleepTimerHeaderBadge;
    private TextView tvRealtimeClock;
    private TextView tvRealtimeDate;
    private TextView btnClearHistory;
    private TextView btnRefresh;
    private TextView btnCheckUpdate;

    // Adaptive Layout Views
    private LinearLayout layoutMainContent;
    private LinearLayout layoutTvTopBar;
    private LinearLayout layoutPhoneTopBar;
    private TextView btnPhoneClearHistory;
    private TextView btnPhoneSearch;
    private TextView btnPhoneRefresh;
    private TextView btnPhoneUpdate;
    private TextView btnPhoneErrorLog;
    private TextView btnPhoneSettings;

    private LinearLayout layoutPhoneBottomNav;
    private View btnBottomHome;
    private TextView tvBottomHomeText;
    private View btnBottomTrending;
    private TextView tvBottomTrendingText;
    private View btnBottomFavorites;
    private TextView tvBottomFavoritesText;
    private View btnBottomHistory;
    private TextView tvBottomHistoryText;
    private View btnBottomErrorLog;
    private TextView tvBottomErrorLogText;

    private CategoryAdapter categoryAdapter;
    private VideoGridAdapter videoGridAdapter;
    private TvShelfAdapter tvShelfAdapter;
    private final List<CategoryItem> categoryList = new ArrayList<>();
    private CategoryItem currentCategory;

    private long lastBackPressTime = 0;
    private boolean isInitialLaunch = true;
    private AlertDialog activeDialog;
    private AppUpdatePrefs updatePrefs;
    private AppUpdater appUpdater;
    private File pendingInstallApkFile;
    private boolean hasCheckedUpdateOnStartup = false;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final SleepTimerManager.Listener sleepTimerListener = new SleepTimerManager.Listener() {
        @Override
        public void onSleepTimerUpdated(boolean active, long remainingMs) {
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (tvSleepTimerHeaderBadge != null) {
                    if (active) {
                        tvSleepTimerHeaderBadge.setText("⏰ " + SleepTimerManager.formatRemainingShort(remainingMs));
                        tvSleepTimerHeaderBadge.setVisibility(View.VISIBLE);
                    } else {
                        tvSleepTimerHeaderBadge.setVisibility(View.GONE);
                    }
                }
            });
        }

        @Override
        public void onSleepTimerExpired() {
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(MainActivity.this, "⏰ Hẹn giờ tắt: Ứng dụng đang tự động tắt...", Toast.LENGTH_LONG).show();
                finishAffinity();
            });
        }
    };
    private final Runnable clockRunnable = new Runnable() {
        @Override
        public void run() {
            updateClock();
            mainHandler.postDelayed(this, 15000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_main);

            initViews();
            updatePrefs = new AppUpdatePrefs(this);
            appUpdater = new AppUpdater();
            setupSidebarInteractions();
            setupRecyclerViews();
            applyAdaptiveLayout();
            SleepTimerManager.getInstance().addListener(sleepTimerListener);

            // Respect Parental Kids Lock on launch
            int initialSection = KidsLockManager.isEnabled(this) ? SECTION_KIDS : SECTION_HOME;
            updateKidsLockBadge();
            updateRegionBadges();
            selectSection(initialSection);

            // Daily Auto-Refresh on app launch
            checkDailyAutoRefresh(false);

            // Background OTA update check on startup
            if (updatePrefs.isAutoUpdateEnabled() && !hasCheckedUpdateOnStartup) {
                hasCheckedUpdateOnStartup = true;
                mainHandler.postDelayed(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        triggerUpdateCheck(false);
                    }
                }, 2500L);
            }

            if (getIntent() != null && getIntent().getBooleanExtra("crash_recovered", false)) {
                Toast.makeText(this, "Ứng dụng đã tự động khôi phục ổn định.", Toast.LENGTH_SHORT).show();
                showManagedDialog(new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                        .setTitle("💥 Ứng dụng vừa tự động khôi phục")
                        .setMessage("Hệ thống vừa ghi nhận một sự cố làm văng app và đã khởi động lại an toàn. Bạn có muốn mở Nhật ký lỗi để xem nguyên nhân không?")
                        .setPositiveButton("📋 Xem nhật ký lỗi", (d, w) ->
                                startActivity(new Intent(MainActivity.this, ErrorLogActivity.class)))
                        .setNegativeButton("Để sau", null)
                        .create());
            }
        } catch (Throwable t) {
            Log.e(TAG, "Error in MainActivity.onCreate", t);
            try {
                com.youtubetv.lite44.util.AppErrorLogger.getInstance(this)
                        .recordCrash("Lỗi khởi tạo màn hình chính", Thread.currentThread(), t);
            } catch (Throwable ignored) {}
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        try {
            Glide.with(this).resumeRequests();
        } catch (Throwable ignored) {}

        updateClock();
        updateTvAccountBadge();
        updateKidsLockBadge();
        updateRegionBadges();
        refreshWatchProgressMapAsync();
        mainHandler.removeCallbacks(clockRunnable);
        mainHandler.post(clockRunnable);

        if (!isInitialLaunch) {
            checkDailyAutoRefresh(true);
        }
        isInitialLaunch = false;

        if (pendingInstallApkFile != null && pendingInstallApkFile.exists()) {
            File apkToInstall = pendingInstallApkFile;
            pendingInstallApkFile = null;
            AppUpdater.InstallResult res = AppUpdater.installApk(this, apkToInstall);
            if (res == AppUpdater.InstallResult.FAILED) {
                Toast.makeText(this, "Không thể mở trình cài đặt APK", Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SETTINGS && resultCode == RESULT_OK && data != null) {
            String action = data.getStringExtra(SettingsActivity.EXTRA_RESULT_ACTION);
            if (SettingsActivity.ACTION_CHECK_UPDATE.equals(action)) {
                triggerUpdateCheck(true);
            } else if (SettingsActivity.ACTION_REFRESH_FEED.equals(action)) {
                updateRegionBadges();
                selectSection(currentSection);
            } else if (SettingsActivity.ACTION_KIDS_ENABLED.equals(action)) {
                updateKidsLockBadge();
                selectSection(SECTION_KIDS);
            }
        }
    }

    private void updateRegionBadges() {
        String gl = YouTubeApi.getInstance().getPreferredGl();
        String badgeText = "VN".equalsIgnoreCase(gl) ? "VIỆT\nNAM" : gl.toUpperCase(Locale.US);
        if (btnTvRegionBadge != null) {
            btnTvRegionBadge.setText(badgeText);
        }
        if (navItemRegionBadge != null) {
            navItemRegionBadge.setText(badgeText);
        }
    }

    private void showQuickRegionPickerDialog() {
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
        showManagedDialog(new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("🌏 Chọn khu vực nội dung YouTube")
                .setItems(labels, (d, w) -> {
                    YouTubeApi.getInstance().setRegionAndLanguage(MainActivity.this, gls[w], hls[w]);
                    updateRegionBadges();
                    Toast.makeText(MainActivity.this, "Đã chuyển khu vực: " + gls[w] + " (" + hls[w] + ")",
                            Toast.LENGTH_SHORT).show();
                    selectSection(currentSection);
                })
                .setNegativeButton("Đóng", null)
                .create());
    }

    @Override
    protected void onPause() {
        super.onPause();
        mainHandler.removeCallbacks(clockRunnable);
        try {
            Glide.with(this).pauseRequests();
        } catch (Throwable ignored) {}
    }

    private void updateClock() {
        Date now = new Date();
        if (tvRealtimeClock != null) {
            String time = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(now);
            tvRealtimeClock.setText(time);
        }
        if (tvRealtimeDate != null) {
            tvRealtimeDate.setText(formatVietnameseDateHeader(now));
        }
    }

    public static String formatVietnameseDateHeader(Date date) {
        if (date == null) {
            return "";
        }
        Calendar cal = Calendar.getInstance();
        cal.setTime(date);
        int dow = cal.get(Calendar.DAY_OF_WEEK);
        String dayPrefix;
        switch (dow) {
            case Calendar.SUNDAY:
                dayPrefix = "CN";
                break;
            case Calendar.MONDAY:
                dayPrefix = "Th 2";
                break;
            case Calendar.TUESDAY:
                dayPrefix = "Th 3";
                break;
            case Calendar.WEDNESDAY:
                dayPrefix = "Th 4";
                break;
            case Calendar.THURSDAY:
                dayPrefix = "Th 5";
                break;
            case Calendar.FRIDAY:
                dayPrefix = "Th 6";
                break;
            case Calendar.SATURDAY:
            default:
                dayPrefix = "Th 7";
                break;
        }
        int dom = cal.get(Calendar.DAY_OF_MONTH);
        int month = cal.get(Calendar.MONTH) + 1;
        return dayPrefix + " " + dom + " thg " + month;
    }

    private void updateTvAccountBadge() {
        if (btnTvAccountBadge == null) {
            return;
        }
        com.youtubetv.lite44.network.YouTubeOAuthManager oauth =
                com.youtubetv.lite44.network.YouTubeOAuthManager.getInstance();
        if (!oauth.isConfigured()) {
            btnTvAccountBadge.setVisibility(View.GONE);
            return;
        }
        btnTvAccountBadge.setVisibility(View.VISIBLE);
        btnTvAccountBadge.setText(oauth.isLoggedIn() ? "TV" : "S");
    }

    private void updateKidsLockBadge() {
        boolean locked = KidsLockManager.isEnabled(this);
        if (tvKidsLockBadge != null) {
            tvKidsLockBadge.setVisibility(locked ? View.VISIBLE : View.GONE);
        }
    }

    private void guardKidsLock(final Runnable onAllowed) {
        if (!KidsLockManager.isEnabled(this)) {
            if (onAllowed != null) onAllowed.run();
            return;
        }
        KidsLockManager.showPinDialog(
                this,
                "🔒 Chế độ Trẻ em đang bật",
                "Nhập mã PIN 4 số của phụ huynh để tiếp tục",
                new KidsLockManager.PinCallback() {
                    @Override
                    public void onPinSubmitted(String pin, Runnable showErrorAndReset, Runnable dismissDialog) {
                        if (KidsLockManager.verifyPin(MainActivity.this, pin)) {
                            dismissDialog.run();
                            if (onAllowed != null) onAllowed.run();
                        } else {
                            showErrorAndReset.run();
                        }
                    }

                    @Override
                    public void onCancelled() {
                    }
                });
    }

    private void refreshWatchProgressMapAsync() {
        if (ioExecutor.isShutdown()) return;
        ioExecutor.execute(() -> {
            try {
                final Map<String, Integer> map = HistoryDbHelper.getInstance(MainActivity.this)
                        .getRecentWatchProgressMap();
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    if (tvShelfAdapter != null) {
                        tvShelfAdapter.updateWatchProgressMap(map);
                    }
                    if (videoGridAdapter != null) {
                        videoGridAdapter.setWatchProgressMap(map);
                        videoGridAdapter.notifyDataSetChanged();
                    }
                });
            } catch (Throwable ignored) {
            }
        });
    }

    private int dpToPx(int dp) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(dp * density);
    }

    private void initViews() {
        layoutSidebar = findViewById(R.id.layoutSidebar);
        navItemSearch = findViewById(R.id.navItemSearch);
        navItemRegionBadge = findViewById(R.id.navItemRegionBadge);
        navItemHome = findViewById(R.id.navItemHome);
        navItemSubscriptions = findViewById(R.id.navItemSubscriptions);
        navItemShorts = findViewById(R.id.navItemShorts);
        navItemKids = findViewById(R.id.navItemKids);
        navItemSports = findViewById(R.id.navItemSports);
        navItemLive = findViewById(R.id.navItemLive);
        navItemGaming = findViewById(R.id.navItemGaming);
        navItemNews = findViewById(R.id.navItemNews);
        navItemMusic = findViewById(R.id.navItemMusic);
        navItemTrending = findViewById(R.id.navItemTrending);
        navItemHistory = findViewById(R.id.navItemHistory);
        navItemFavorites = findViewById(R.id.navItemFavorites);
        navItemWatchLater = findViewById(R.id.navItemWatchLater);
        navItemErrorLog = findViewById(R.id.navItemErrorLog);
        navItemSettings = findViewById(R.id.navItemSettings);
        navItemUpdate = findViewById(R.id.navItemUpdate);
        tvNavUpdateLabel = findViewById(R.id.tvNavUpdateLabel);

        rvCategories = findViewById(R.id.rvCategories);
        rvVideos = findViewById(R.id.rvVideos);
        rvShelves = findViewById(R.id.rvShelves);
        layoutLoading = findViewById(R.id.layoutLoading);
        layoutError = findViewById(R.id.layoutError);
        tvErrorMessage = findViewById(R.id.tvErrorMessage);
        btnRetry = findViewById(R.id.btnRetry);

        btnTvQuickSearch = findViewById(R.id.btnTvQuickSearch);
        btnTvRegionBadge = findViewById(R.id.btnTvRegionBadge);
        btnTvOpenMenu = findViewById(R.id.btnTvOpenMenu);
        btnTvAccountBadge = findViewById(R.id.btnTvAccountBadge);
        tvSubHeaderHint = findViewById(R.id.tvSubHeaderHint);
        tvKidsLockBadge = findViewById(R.id.tvKidsLockBadge);
        tvSleepTimerHeaderBadge = findViewById(R.id.tvSleepTimerHeaderBadge);
        tvRealtimeClock = findViewById(R.id.tvRealtimeClock);
        tvRealtimeDate = findViewById(R.id.tvRealtimeDate);
        btnClearHistory = findViewById(R.id.btnClearHistory);
        btnRefresh = findViewById(R.id.btnRefresh);
        btnCheckUpdate = findViewById(R.id.btnCheckUpdate);

        // Adaptive Views
        layoutMainContent = findViewById(R.id.layoutMainContent);
        layoutTvTopBar = findViewById(R.id.layoutTvTopBar);
        layoutPhoneTopBar = findViewById(R.id.layoutPhoneTopBar);
        btnPhoneClearHistory = findViewById(R.id.btnPhoneClearHistory);
        btnPhoneSearch = findViewById(R.id.btnPhoneSearch);
        btnPhoneRefresh = findViewById(R.id.btnPhoneRefresh);
        btnPhoneUpdate = findViewById(R.id.btnPhoneUpdate);
        btnPhoneErrorLog = findViewById(R.id.btnPhoneErrorLog);
        btnPhoneSettings = findViewById(R.id.btnPhoneSettings);

        layoutPhoneBottomNav = findViewById(R.id.layoutPhoneBottomNav);
        btnBottomHome = findViewById(R.id.btnBottomHome);
        tvBottomHomeText = findViewById(R.id.tvBottomHomeText);
        btnBottomTrending = findViewById(R.id.btnBottomTrending);
        tvBottomTrendingText = findViewById(R.id.tvBottomTrendingText);
        btnBottomFavorites = findViewById(R.id.btnBottomFavorites);
        tvBottomFavoritesText = findViewById(R.id.tvBottomFavoritesText);
        btnBottomHistory = findViewById(R.id.btnBottomHistory);
        tvBottomHistoryText = findViewById(R.id.tvBottomHistoryText);
        btnBottomErrorLog = findViewById(R.id.btnBottomErrorLog);
        tvBottomErrorLogText = findViewById(R.id.tvBottomErrorLogText);

        if (btnTvQuickSearch != null) {
            btnTvQuickSearch.setOnClickListener(v -> guardKidsLock(() ->
                    startActivity(new Intent(MainActivity.this, SearchActivity.class))));
            btnTvQuickSearch.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    expandSidebar();
                    View activeNav = getActiveNavItem();
                    if (activeNav != null) activeNav.requestFocus();
                    return true;
                }
                return false;
            });
            setupFocusAnimation(btnTvQuickSearch);
        }
        if (tvKidsLockBadge != null) {
            tvKidsLockBadge.setOnClickListener(v -> showKidsLockToggleDialog());
            setupFocusAnimation(tvKidsLockBadge);
        }
        if (tvSleepTimerHeaderBadge != null) {
            tvSleepTimerHeaderBadge.setOnClickListener(v -> guardKidsLock(this::showSleepTimerDialog));
            setupFocusAnimation(tvSleepTimerHeaderBadge);
        }
        if (btnTvRegionBadge != null) {
            btnTvRegionBadge.setOnClickListener(v -> {
                if (isSidebarExpanded) {
                    collapseSidebar();
                } else {
                    expandSidebar();
                    View activeNav = getActiveNavItem();
                    if (activeNav != null) activeNav.requestFocus();
                }
            });
            setupFocusAnimation(btnTvRegionBadge);
        }
        if (btnTvOpenMenu != null) {
            btnTvOpenMenu.setOnClickListener(v -> {
                expandSidebar();
                View activeNav = getActiveNavItem();
                if (activeNav != null) activeNav.requestFocus();
            });
            setupFocusAnimation(btnTvOpenMenu);
        }
        if (btnTvAccountBadge != null) {
            btnTvAccountBadge.setOnClickListener(v -> showTvLoginDialog());
            setupFocusAnimation(btnTvAccountBadge);
        }

        if (btnPhoneSearch != null) {
            btnPhoneSearch.setOnClickListener(v -> guardKidsLock(() -> {
                Intent intent = new Intent(MainActivity.this, SearchActivity.class);
                startActivity(intent);
            }));
        }
        if (btnPhoneRefresh != null) {
            btnPhoneRefresh.setOnClickListener(v -> {
                Toast.makeText(MainActivity.this, "🔄 Đang làm mới danh sách video...", Toast.LENGTH_SHORT).show();
                if (currentCategory != null) {
                    selectCategory(currentCategory);
                }
            });
        }
        if (btnPhoneUpdate != null) {
            btnPhoneUpdate.setOnClickListener(v -> guardKidsLock(() -> triggerUpdateCheck(true)));
        }
        if (btnPhoneClearHistory != null) {
            btnPhoneClearHistory.setOnClickListener(v -> confirmClearHistory());
        }
        if (btnPhoneSettings != null) {
            btnPhoneSettings.setOnClickListener(v -> guardKidsLock(this::showSettingsDialog));
        }
        if (btnPhoneErrorLog != null) {
            btnPhoneErrorLog.setOnClickListener(v -> guardKidsLock(() -> {
                Intent intent = new Intent(MainActivity.this, ErrorLogActivity.class);
                startActivity(intent);
            }));
        }

        if (btnBottomHome != null) {
            btnBottomHome.setOnClickListener(v -> selectSectionWithKidsGuard(SECTION_HOME));
        }
        if (btnBottomTrending != null) {
            btnBottomTrending.setOnClickListener(v -> selectSectionWithKidsGuard(SECTION_TRENDING));
        }
        if (btnBottomFavorites != null) {
            btnBottomFavorites.setOnClickListener(v -> selectSectionWithKidsGuard(SECTION_FAVORITES));
        }
        if (btnBottomHistory != null) {
            btnBottomHistory.setOnClickListener(v -> selectSectionWithKidsGuard(SECTION_HISTORY));
        }
        if (btnBottomErrorLog != null) {
            btnBottomErrorLog.setOnClickListener(v -> guardKidsLock(() -> {
                Intent intent = new Intent(MainActivity.this, ErrorLogActivity.class);
                startActivity(intent);
            }));
        }

        btnRetry.setOnClickListener(v -> {
            if (DeviceUtils.isTvUiMode(MainActivity.this)) {
                selectSection(currentSection);
            } else if (currentCategory != null) {
                selectCategory(currentCategory);
            }
        });
        btnRetry.setOnFocusChangeListener((v, hasFocus) -> {
            btnRetry.setTextColor(hasFocus ? Color.parseColor("#0F0F0F") : Color.WHITE);
            v.animate().scaleX(hasFocus ? 1.06f : 1.0f).scaleY(hasFocus ? 1.06f : 1.0f).setDuration(110).start();
        });
        btnRetry.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN
                    && keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                    && DeviceUtils.isTvUiMode(MainActivity.this)) {
                expandSidebar();
                View activeNav = getActiveNavItem();
                if (activeNav != null) activeNav.requestFocus();
                return true;
            }
            return false;
        });

        btnRefresh.setOnClickListener(v -> {
            Toast.makeText(MainActivity.this, "🔄 Đang làm mới danh sách video...", Toast.LENGTH_SHORT).show();
            if (DeviceUtils.isTvUiMode(MainActivity.this)) {
                selectSection(currentSection);
            } else if (currentCategory != null) {
                selectCategory(currentCategory);
            }
        });

        btnClearHistory.setOnClickListener(v -> confirmClearHistory());

        if (btnCheckUpdate != null) {
            btnCheckUpdate.setOnClickListener(v -> guardKidsLock(() -> triggerUpdateCheck(true)));
            setupFocusAnimation(btnCheckUpdate);
        }

        setupFocusAnimation(btnRefresh);
        setupFocusAnimation(btnClearHistory);
    }

    private void setupSidebarInteractions() {
        navItemSearch.setOnClickListener(v -> {
            collapseSidebar();
            guardKidsLock(() -> startActivity(new Intent(MainActivity.this, SearchActivity.class)));
        });
        if (navItemRegionBadge != null) {
            navItemRegionBadge.setOnClickListener(v -> {
                collapseSidebar();
                guardKidsLock(this::showQuickRegionPickerDialog);
            });
        }

        navItemHome.setOnClickListener(v -> selectSectionAndFocusContent(SECTION_HOME));
        if (navItemSubscriptions != null) {
            navItemSubscriptions.setOnClickListener(v -> selectSectionAndFocusContent(SECTION_SUBSCRIPTIONS));
        }
        navItemShorts.setOnClickListener(v -> selectSectionAndFocusContent(SECTION_SHORTS));
        navItemKids.setOnClickListener(v -> selectSectionAndFocusContent(SECTION_KIDS));
        navItemSports.setOnClickListener(v -> selectSectionAndFocusContent(SECTION_SPORTS));
        navItemLive.setOnClickListener(v -> selectSectionAndFocusContent(SECTION_LIVE));
        navItemGaming.setOnClickListener(v -> selectSectionAndFocusContent(SECTION_GAMING));
        navItemNews.setOnClickListener(v -> selectSectionAndFocusContent(SECTION_NEWS));
        navItemMusic.setOnClickListener(v -> selectSectionAndFocusContent(SECTION_MUSIC));
        navItemTrending.setOnClickListener(v -> selectSectionAndFocusContent(SECTION_TRENDING));
        navItemHistory.setOnClickListener(v -> selectSectionAndFocusContent(SECTION_HISTORY));
        navItemFavorites.setOnClickListener(v -> selectSectionAndFocusContent(SECTION_FAVORITES));
        if (navItemWatchLater != null) {
            navItemWatchLater.setOnClickListener(v -> selectSectionAndFocusContent(SECTION_WATCH_LATER));
        }
        navItemErrorLog.setOnClickListener(v -> {
            collapseSidebar();
            guardKidsLock(() -> startActivity(new Intent(MainActivity.this, ErrorLogActivity.class)));
        });
        navItemSettings.setOnClickListener(v -> {
            collapseSidebar();
            guardKidsLock(this::showSettingsDialog);
        });
        if (navItemUpdate != null) {
            navItemUpdate.setOnClickListener(v -> {
                collapseSidebar();
                guardKidsLock(() -> triggerUpdateCheck(true));
            });
        }

        View[] sidebarViews = new View[] {
                navItemSearch, navItemRegionBadge, navItemHome, navItemSubscriptions, navItemShorts,
                navItemKids, navItemSports, navItemLive, navItemGaming,
                navItemNews, navItemMusic, navItemTrending, navItemHistory,
                navItemFavorites, navItemWatchLater, navItemErrorLog, navItemSettings, navItemUpdate
        };
        for (View sv : sidebarViews) {
            setupSidebarItemFocus(sv);
        }

        View.OnKeyListener railRightKeyListener = (v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (v == navItemSearch && navItemRegionBadge != null) {
                    return false;
                }
                collapseSidebar();
                focusPrimaryContentArea();
                return true;
            }
            return false;
        };

        for (View sv : sidebarViews) {
            if (sv != null) {
                sv.setOnKeyListener(railRightKeyListener);
            }
        }
    }

    private void selectSectionWithKidsGuard(final int section) {
        if (section == SECTION_KIDS || !KidsLockManager.isEnabled(this)) {
            selectSection(section);
            return;
        }
        guardKidsLock(() -> selectSection(section));
    }

    private void selectSectionAndFocusContent(final int section) {
        if (section != SECTION_KIDS && KidsLockManager.isEnabled(this)) {
            collapseSidebar();
            guardKidsLock(() -> {
                selectSection(section);
                focusPrimaryContentArea();
            });
            return;
        }
        selectSection(section);
        collapseSidebar();
        focusPrimaryContentArea();
    }

    private void focusPrimaryContentArea() {
        if (DeviceUtils.isTvUiMode(this) && rvShelves != null && rvShelves.getVisibility() == View.VISIBLE) {
            View firstShelf = rvShelves.getChildAt(0);
            if (firstShelf != null) {
                RecyclerView innerRv = firstShelf.findViewById(R.id.rvShelfVideos);
                if (innerRv != null && innerRv.getChildCount() > 0) {
                    innerRv.getChildAt(0).requestFocus();
                    return;
                }
            }
            rvShelves.requestFocus();
            return;
        }
        if (rvCategories != null && rvCategories.getVisibility() == View.VISIBLE && rvCategories.getChildCount() > 0) {
            rvCategories.getChildAt(0).requestFocus();
        } else if (rvVideos != null && rvVideos.getChildCount() > 0) {
            rvVideos.getChildAt(0).requestFocus();
        } else if (layoutError != null && layoutError.getVisibility() == View.VISIBLE && btnRetry != null) {
            btnRetry.requestFocus();
        } else if (btnTvQuickSearch != null && btnTvQuickSearch.getVisibility() == View.VISIBLE) {
            btnTvQuickSearch.requestFocus();
        }
    }

    private void setupSidebarItemFocus(View view) {
        if (view == null)
            return;
        view.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                expandSidebar();
                v.animate().scaleX(1.03f).scaleY(1.03f).setDuration(100).start();
            } else {
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(100).start();
                mainHandler.postDelayed(() -> {
                    if (!isAnySidebarItemFocused()) {
                        collapseSidebar();
                    }
                }, 60);
            }
        });
    }

    private boolean isAnySidebarItemFocused() {
        View[] sidebarViews = new View[] {
                navItemSearch, navItemRegionBadge, navItemHome, navItemSubscriptions, navItemShorts,
                navItemKids, navItemSports, navItemLive, navItemGaming,
                navItemNews, navItemMusic, navItemTrending, navItemHistory,
                navItemFavorites, navItemWatchLater, navItemErrorLog, navItemSettings, navItemUpdate
        };
        for (View sv : sidebarViews) {
            if (sv != null && sv.hasFocus()) {
                return true;
            }
        }
        return false;
    }

    private void expandSidebar() {
        if (!DeviceUtils.isTvUiMode(this) || layoutSidebar == null) {
            return;
        }
        if (layoutMainContent != null) {
            layoutMainContent.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        }
        if (isSidebarExpanded && layoutSidebar.getVisibility() == View.VISIBLE) {
            return;
        }
        isSidebarExpanded = true;
        layoutSidebar.animate().cancel();
        if (layoutSidebar.getVisibility() != View.VISIBLE) {
            layoutSidebar.setTranslationX(-dpToPx(225));
            layoutSidebar.setVisibility(View.VISIBLE);
        }
        layoutSidebar.animate().translationX(0f).setDuration(130).start();
    }

    private void collapseSidebar() {
        if (layoutMainContent != null) {
            layoutMainContent.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        }
        if (layoutSidebar == null) {
            return;
        }
        if (!isSidebarExpanded && layoutSidebar.getVisibility() == View.GONE) {
            return;
        }
        isSidebarExpanded = false;
        layoutSidebar.animate().cancel();
        layoutSidebar.animate()
                .translationX(-dpToPx(225))
                .setDuration(120)
                .withEndAction(() -> {
                    if (!isSidebarExpanded && layoutSidebar != null) {
                        layoutSidebar.setVisibility(View.GONE);
                    }
                })
                .start();
    }

    private void setupFocusAnimation(View view) {
        if (view == null)
            return;
        view.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                v.animate().scaleX(1.06f).scaleY(1.06f).setDuration(110).start();
            } else {
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(110).start();
            }
        });
    }

    private void setupRecyclerViews() {
        // Horizontal Categories (Phone Portrait)
        LinearLayoutManager catLayoutManager = new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false);
        rvCategories.setLayoutManager(catLayoutManager);
        categoryAdapter = new CategoryAdapter(categoryList, this);
        rvCategories.setAdapter(categoryAdapter);

        // Phone Grid
        int spanCount = DeviceUtils.getOptimalGridSpanCount(this);
        GridLayoutManager gridLayoutManager = new GridLayoutManager(this, spanCount);
        rvVideos.setLayoutManager(gridLayoutManager);
        rvVideos.setItemViewCacheSize(4);

        RecyclerView.RecycledViewPool pool = new RecyclerView.RecycledViewPool();
        pool.setMaxRecycledViews(0, 8);
        rvVideos.setRecycledViewPool(pool);

        rvVideos.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(RecyclerView recyclerView, int newState) {
                super.onScrollStateChanged(recyclerView, newState);
                try {
                    if (newState == RecyclerView.SCROLL_STATE_DRAGGING || newState == RecyclerView.SCROLL_STATE_SETTLING) {
                        Glide.with(MainActivity.this).pauseRequests();
                    } else if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                        Glide.with(MainActivity.this).resumeRequests();
                    }
                } catch (Throwable ignored) {}
            }
        });

        videoGridAdapter = new VideoGridAdapter(this);
        videoGridAdapter.setOnVideoLongClickListener(this::showVideoContextMenu);
        videoGridAdapter.setNavigationTargetIds(spanCount, navItemHome != null ? navItemHome.getId() : 0, R.id.rvCategories);
        rvVideos.setAdapter(videoGridAdapter);

        // SmartTube Multi-Shelf Feed (TV / Landscape)
        if (rvShelves != null) {
            rvShelves.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false));
            rvShelves.setItemViewCacheSize(3);
            rvShelves.addOnScrollListener(new RecyclerView.OnScrollListener() {
                @Override
                public void onScrollStateChanged(RecyclerView recyclerView, int newState) {
                    super.onScrollStateChanged(recyclerView, newState);
                    try {
                        if (newState == RecyclerView.SCROLL_STATE_DRAGGING || newState == RecyclerView.SCROLL_STATE_SETTLING) {
                            Glide.with(MainActivity.this).pauseRequests();
                        } else if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                            Glide.with(MainActivity.this).resumeRequests();
                        }
                    } catch (Throwable ignored) {}
                }
            });
            tvShelfAdapter = new TvShelfAdapter(this, () -> {
                expandSidebar();
                View activeNav = getActiveNavItem();
                if (activeNav != null) {
                    activeNav.requestFocus();
                }
                return true;
            });
            tvShelfAdapter.setOnVideoLongClickListener(this::showVideoContextMenu);
            rvShelves.setAdapter(tvShelfAdapter);
        }
    }

    /**
     * Switch active section on Left Navigation Rail
     */
    private void selectSection(int section) {
        this.currentSection = section;

        // Reset sidebar selection highlights
        navItemHome.setSelected(section == SECTION_HOME);
        if (navItemSubscriptions != null) navItemSubscriptions.setSelected(section == SECTION_SUBSCRIPTIONS);
        if (navItemShorts != null) navItemShorts.setSelected(section == SECTION_SHORTS);
        if (navItemKids != null) navItemKids.setSelected(section == SECTION_KIDS);
        if (navItemSports != null) navItemSports.setSelected(section == SECTION_SPORTS);
        if (navItemLive != null) navItemLive.setSelected(section == SECTION_LIVE);
        if (navItemGaming != null) navItemGaming.setSelected(section == SECTION_GAMING);
        if (navItemNews != null) navItemNews.setSelected(section == SECTION_NEWS);
        if (navItemMusic != null) navItemMusic.setSelected(section == SECTION_MUSIC);
        if (navItemTrending != null) navItemTrending.setSelected(section == SECTION_TRENDING);
        if (navItemHistory != null) navItemHistory.setSelected(section == SECTION_HISTORY);
        if (navItemFavorites != null) navItemFavorites.setSelected(section == SECTION_FAVORITES);
        if (navItemWatchLater != null) navItemWatchLater.setSelected(section == SECTION_WATCH_LATER);

        btnClearHistory.setVisibility(section == SECTION_HISTORY ? View.VISIBLE : View.GONE);
        if (btnPhoneClearHistory != null) {
            btnPhoneClearHistory.setVisibility(section == SECTION_HISTORY ? View.VISIBLE : View.GONE);
        }

        // Synchronize Phone Bottom Navigation tabs
        int colorSelected = 0xFFFF0000;
        int colorNormal = 0xFFAAAAAA;
        if (tvBottomHomeText != null) tvBottomHomeText.setTextColor(section == SECTION_HOME ? colorSelected : colorNormal);
        if (tvBottomTrendingText != null) tvBottomTrendingText.setTextColor(section == SECTION_TRENDING ? colorSelected : colorNormal);
        if (tvBottomFavoritesText != null) tvBottomFavoritesText.setTextColor((section == SECTION_FAVORITES || section == SECTION_WATCH_LATER || section == SECTION_SUBSCRIPTIONS) ? colorSelected : colorNormal);
        if (tvBottomHistoryText != null) tvBottomHistoryText.setTextColor(section == SECTION_HISTORY ? colorSelected : colorNormal);
        if (tvBottomErrorLogText != null) tvBottomErrorLogText.setTextColor(colorNormal);

        categoryList.clear();
        final int currentYear = Calendar.getInstance().get(Calendar.YEAR);

        switch (section) {
            case SECTION_HOME:
                tvSubHeaderHint.setText("🎯 Gợi ý cho bạn theo thói quen xem");
                categoryList.add(new CategoryItem("recommend", "Tất cả gợi ý", "", "🎯"));
                categoryList.add(new CategoryItem("live_vtv", "🔴 VTV Trực tiếp", "thời sự vtv1 vtv3 trực tiếp hôm nay", "🔴"));
                categoryList.add(new CategoryItem("trending", "Thịnh hành hôm nay", "xu hướng việt nam hôm nay", "🔥"));
                categoryList.add(new CategoryItem("music", "Nhạc Remix", "nhạc trẻ remix hot tiktok " + currentYear, "🎵"));
                categoryList.add(new CategoryItem("comedy", "Hài kịch", "hài việt nam vui nhộn hot nhất", "😂"));
                categoryList.add(new CategoryItem("news", "Tin tức 24h", "tin tức 24h thời sự hôm nay", "📰"));
                categoryList.add(new CategoryItem("films", "Phim ngắn", "phim ngắn việt nam triệu view", "🎬"));
                categoryList.add(new CategoryItem("sports", "Thể thao", "bóng đá việt nam highlight", "⚽"));
                categoryList.add(new CategoryItem("kids", "Thiếu nhi", "hoạt hình thiếu nhi vui nhộn", "👶"));
                break;

            case SECTION_SHORTS:
                tvSubHeaderHint.setText("⚡ Shorts ngắn nổi bật");
                categoryList.add(new CategoryItem("shorts_hot", "Shorts Thịnh Hành", "shorts việt nam hay nhất hôm nay #shorts", "⚡"));
                categoryList.add(new CategoryItem("shorts_comedy", "Shorts Hài Hước", "shorts hài vui nhộn triệu view #shorts", "😂"));
                categoryList.add(new CategoryItem("shorts_music", "Shorts Âm Nhạc", "shorts nhạc remix hot tiktok #shorts", "🎵"));
                break;

            case SECTION_SPORTS:
                tvSubHeaderHint.setText("🏆 Bóng đá & Thể thao đỉnh cao");
                categoryList.add(new CategoryItem("sports_all", "Highlights Bóng Đá", "highlight bóng đá mới nhất hôm nay", "⚽"));
                categoryList.add(new CategoryItem("sports_vn", "Bóng Đá Việt Nam", "bóng đá việt nam v-league hôm nay", "🇻🇳"));
                categoryList.add(new CategoryItem("sports_c1", "Thể Thao 24h", "tin thể thao bóng đá 24h hôm nay", "🏆"));
                break;

            case SECTION_LIVE:
                tvSubHeaderHint.setText("📡 Phát sóng Trực tiếp");
                categoryList.add(new CategoryItem("live_vtv", "Thời sự VTV Trực tiếp", "thời sự vtv1 vtv3 trực tiếp hôm nay", "📺"));
                categoryList.add(new CategoryItem("live_news", "Tin tức 24h Trực tiếp", "tin tức 24h trực tiếp hôm nay", "🚨"));
                categoryList.add(new CategoryItem("live_chill", "Nhạc Chill Trực tiếp", "nhạc acoustic chill 24/7 live", "🎵"));
                break;

            case SECTION_TRENDING:
                tvSubHeaderHint.setText("🔥 Video thịnh hành & xu hướng hàng đầu Việt Nam");
                categoryList.add(new CategoryItem("trending_all", "Tất cả Thịnh hành",
                        "video xu hướng việt nam hôm nay hot nhất", "🔥"));
                categoryList.add(
                        new CategoryItem("trending_views", "Triệu View", "video việt nam triệu view xu hướng", "🌟"));
                categoryList.add(
                        new CategoryItem("trending_mv", "MV Ca Nhạc Mới", "mv ca nhạc hot mới nhất việt nam", "🎵"));
                categoryList.add(new CategoryItem("trending_comedy", "Hài Mới Nhất",
                        "hài kịch mới nhất việt nam vui nhộn", "😂"));
                categoryList
                        .add(new CategoryItem("trending_films", "Phim Hot", "phim ngắn hot triệu view việt nam", "🎬"));
                break;

            case SECTION_MUSIC:
                tvSubHeaderHint.setText("🎵 Âm nhạc chọn lọc chất lượng cao");
                categoryList
                        .add(new CategoryItem("music_all", "Tất cả Âm nhạc", "nhạc trẻ remix hot tiktok " + currentYear, "🎵"));
                categoryList.add(
                        new CategoryItem("music_remix", "Nhạc Trẻ Remix", "nhạc trẻ remix bass cực căng " + currentYear, "🔥"));
                categoryList.add(new CategoryItem("music_bolero", "Bolero Trữ Tình",
                        "nhạc trữ tình bolero chọn lọc hay nhất", "📻"));
                categoryList.add(new CategoryItem("music_edm", "EDM Sôi Động", "edm việt nam remix cực bốc", "🎧"));
                categoryList.add(new CategoryItem("music_acoustic", "Acoustic Nhẹ Nhàng",
                        "nhạc acoustic việt nam nhẹ nhàng thư giãn", "🎸"));
                categoryList
                        .add(new CategoryItem("music_tet", "Nhạc Xuân " + currentYear, "nhạc xuân nhạc tết " + currentYear + " mới nhất", "🌸"));
                categoryList.add(new CategoryItem("music_karaoke", "Karaoke Chọn Lọc",
                        "karaoke chọn lọc âm thanh chuẩn beat hay", "🎤"));
                categoryList.add(
                        new CategoryItem("music_relax", "Không Lời Thư Giãn", "nhạc thư giãn không lời ngủ ngon", "☕"));
                break;

            case SECTION_GAMING:
                tvSubHeaderHint.setText("🎮 Thế giới Trò chơi & Highlights Esport đỉnh cao");
                categoryList.add(new CategoryItem("game_all", "Tất cả Trò chơi",
                        "game việt nam liên quân free fire pubg", "🎮"));
                categoryList.add(
                        new CategoryItem("game_lq", "Liên Quân Mobile", "liên quân mobile highlight giải đấu", "⚔️"));
                categoryList
                        .add(new CategoryItem("game_ff", "Free Fire", "free fire việt nam highlights vui nhộn", "🔫"));
                categoryList.add(new CategoryItem("game_mc", "Minecraft", "minecraft việt nam thử thách hay", "⛏️"));
                categoryList.add(new CategoryItem("game_pubg", "PUBG Mobile", "pubg mobile highlight việt nam", "🎯"));
                categoryList.add(new CategoryItem("game_roblox", "Roblox", "roblox việt nam vui nhộn hài hước", "🤖"));
                categoryList.add(new CategoryItem("game_esport", "Esport Highlights",
                        "esport việt nam highlights đỉnh cao", "🏆"));
                break;

            case SECTION_NEWS:
                tvSubHeaderHint.setText("📰 Tin tức thời sự 24h & phóng sự cập nhật liên tục");
                categoryList.add(new CategoryItem("news_live", "🔴 Thời sự Trực tiếp", "thời sự vtv1 vtv3 trực tiếp 24h hôm nay", "🔴"));
                categoryList.add(new CategoryItem("news_vtv", "Thời sự VTV", "thời sự vtv hôm nay tin tức 24h", "📺"));
                categoryList.add(new CategoryItem("news_hot", "Tin Nóng 24h", "tin tức 24h mới nhất việt nam", "🚨"));
                categoryList.add(
                        new CategoryItem("news_world", "Thế Giới & Quân Sự", "tin tức quân sự thế giới hôm nay", "🌍"));
                categoryList.add(new CategoryItem("news_economy", "Kinh Tế Thị Trường",
                        "tin tức kinh tế thị trường tài chính", "📈"));
                categoryList.add(new CategoryItem("news_traffic", "Giao Thông Đời Sống",
                        "tin tức giao thông đời sống xã hội", "🚗"));
                break;

            case SECTION_KIDS:
                tvSubHeaderHint.setText("👶 Kênh giải trí & giáo dục vui nhộn cho bé");
                categoryList.add(
                        new CategoryItem("kids_all", "Tất cả Thiếu nhi", "hoạt hình thiếu nhi vui nhộn doremon", "👶"));
                categoryList.add(new CategoryItem("kids_doremon", "Doremon Lồng Tiếng",
                        "hoạt hình doremon lồng tiếng trọn bộ", "🐱"));
                categoryList.add(new CategoryItem("kids_tom", "Tom & Jerry", "hoạt hình tom and jerry vui nhộn", "🐭"));
                categoryList.add(new CategoryItem("kids_song", "Ca Nhạc Thiếu Nhi",
                        "ca nhạc thiếu nhi vui nhộn hay nhất", "🎶"));
                categoryList.add(
                        new CategoryItem("kids_superhero", "Siêu Nhân", "phim siêu nhân anh hùng thiếu nhi", "🦸"));
                categoryList.add(new CategoryItem("kids_english", "Học Tiếng Anh Bé Vui",
                        "học tiếng anh cho bé thiếu nhi vui nhộn", "🔤"));
                break;

            case SECTION_HISTORY:
                tvSubHeaderHint.setText("🕒 Lịch sử các video bạn đã xem trên thiết bị");
                categoryList.add(new CategoryItem("history_all", "Đã xem gần đây", "", "🕒"));
                break;

            case SECTION_FAVORITES:
                tvSubHeaderHint.setText("❤️ Danh sách các video yêu thích, xem sau & kênh đăng ký");
                categoryList.add(new CategoryItem("favorites_all", "❤️ Yêu thích", "", "❤️"));
                categoryList.add(new CategoryItem("watch_later_all", "🕒 Xem sau", "", "🕒"));
                categoryList.add(new CategoryItem("subs_all", "📺 Kênh đăng ký", "", "📺"));
                break;

            case SECTION_WATCH_LATER:
                tvSubHeaderHint.setText("🕒 Danh sách video lưu Xem sau");
                categoryList.add(new CategoryItem("watch_later_all", "🕒 Xem sau", "", "🕒"));
                categoryList.add(new CategoryItem("favorites_all", "❤️ Yêu thích", "", "❤️"));
                categoryList.add(new CategoryItem("subs_all", "📺 Kênh đăng ký", "", "📺"));
                break;

            case SECTION_SUBSCRIPTIONS:
                tvSubHeaderHint.setText("📺 Video mới nhất từ các kênh bạn đã đăng ký (không cần đăng nhập)");
                categoryList.add(new CategoryItem("subs_all", "📺 Kênh đăng ký", "", "📺"));
                break;
        }

        categoryAdapter.notifyDataSetChanged();
        categoryAdapter.setSelectedPosition(0);

        View activeNav = getActiveNavItem();
        int activeNavId = activeNav != null ? activeNav.getId() : R.id.navItemHome;
        if (categoryAdapter != null) {
            categoryAdapter.setFocusLeftId(activeNavId);
        }
        if (videoGridAdapter != null) {
            int spanCount = DeviceUtils.getOptimalGridSpanCount(this);
            videoGridAdapter.setNavigationTargetIds(spanCount, activeNavId, R.id.rvCategories);
        }

        if (DeviceUtils.isTvUiMode(this) && tvShelfAdapter != null) {
            loadTvShelvesForSection(section);
        } else if (!categoryList.isEmpty()) {
            selectCategory(categoryList.get(0));
        }
    }

    private void loadTvShelvesForSection(final int section) {
        final int token = ++feedLoadToken;
        YouTubeApi.getInstance().cancelCallsByTag(YouTubeApi.TAG_FEED_CALL);
        YouTubeApi.getInstance().cancelCallsByTag(YouTubeApi.TAG_CHANNEL_CALL);
        layoutError.setVisibility(View.GONE);
        layoutLoading.setVisibility(View.GONE);
        rvVideos.setVisibility(View.GONE);
        if (rvShelves != null) {
            rvShelves.setVisibility(View.VISIBLE);
        }

        if (section == SECTION_HISTORY) {
            loadHistoryVideos();
            return;
        }
        if (section == SECTION_FAVORITES) {
            loadFavoritesVideos();
            return;
        }
        if (section == SECTION_WATCH_LATER) {
            loadWatchLaterVideos();
            return;
        }
        if (section == SECTION_SUBSCRIPTIONS) {
            loadSubscriptionsSection();
            return;
        }

        if (section == SECTION_HOME) {
            if (ioExecutor.isShutdown()) return;
            final int year = Calendar.getInstance().get(Calendar.YEAR);
            ioExecutor.execute(() -> {
                final RecommendationEngine.RecommendationInfo rec = RecommendationEngine.getRecommendation(MainActivity.this);
                final List<VideoItem> cached = getCachedHomeVideos();
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || token != feedLoadToken || tvShelfAdapter == null) {
                        return;
                    }
                    final List<TvShelfItem> shelves = new ArrayList<>();
                    TvShelfItem s0 = new TvShelfItem("recommend", "Đề xuất", rec.query);
                    if (cached != null && !cached.isEmpty()) {
                        s0.videos.addAll(cached);
                        s0.loading = false;
                    }
                    shelves.add(s0);
                    shelves.add(new TvShelfItem("recent_uploads", "Tải lên gần đây",
                            "video mới hôm nay việt nam trending"));
                    shelves.add(new TvShelfItem("home_music", "Âm nhạc & Giải trí",
                            "nhạc trẻ remix bolero hay nhất " + year));
                    shelves.add(new TvShelfItem("home_live", "TRỰC TIẾP • Thời sự VTV",
                            "thời sự vtv1 vtv3 trực tiếp hôm nay"));
                    bindAndFetchTvShelves(section, token, shelves);
                });
            });
            return;
        }

        final List<TvShelfItem> shelves = new ArrayList<>();
        int maxShelves = Math.min(4, categoryList.size());
        for (int i = 0; i < maxShelves; i++) {
            CategoryItem c = categoryList.get(i);
            shelves.add(new TvShelfItem(c.getId(), c.getTitle(), c.getQuery()));
        }
        bindAndFetchTvShelves(section, token, shelves);
    }

    private void bindAndFetchTvShelves(final int section, final int token, final List<TvShelfItem> shelves) {
        tvShelfAdapter.setShelves(shelves);
        refreshWatchProgressMapAsync();
        focusFirstShelfCardDelayed();

        // Stagger shelf fetches slightly so KitKat 512MB RAM & sockets stay smooth
        for (int i = 0; i < shelves.size(); i++) {
            final int shelfIdx = i;
            final TvShelfItem shelf = shelves.get(i);
            final boolean isHomePrimary = (section == SECTION_HOME && i == 0);
            long delayMs = (i <= 1) ? 0L : (i * 220L);
            mainHandler.postDelayed(() -> {
                if (isFinishing() || token != feedLoadToken) {
                    return;
                }
                YouTubeApi.getInstance().searchVideosWithTag(shelf.query, YouTubeApi.TAG_FEED_CALL,
                        new YouTubeApi.ApiCallback<List<VideoItem>>() {
                            @Override
                            public void onSuccess(List<VideoItem> result) {
                                runOnUiThread(() -> {
                                    if (isFinishing() || isDestroyed() || token != feedLoadToken || tvShelfAdapter == null) {
                                        return;
                                    }
                                    if (result != null && !result.isEmpty()) {
                                        tvShelfAdapter.updateShelfVideos(shelfIdx, result);
                                        if (isHomePrimary) {
                                            saveCachedHomeVideos(result);
                                        }
                                        if (shelfIdx == 0) {
                                            focusFirstShelfCardDelayed();
                                        }
                                    } else {
                                        tvShelfAdapter.updateShelfVideos(shelfIdx, shelf.videos);
                                    }
                                });
                            }

                            @Override
                            public void onError(String error) {
                                runOnUiThread(() -> {
                                    if (isFinishing() || isDestroyed() || token != feedLoadToken || tvShelfAdapter == null) {
                                        return;
                                    }
                                    tvShelfAdapter.updateShelfVideos(shelfIdx, shelf.videos);
                                });
                            }
                        });
            }, delayMs);
        }
    }

    private void focusFirstShelfCardDelayed() {
        if (!DeviceUtils.isTvUiMode(this) || isSidebarExpanded || rvShelves == null) {
            return;
        }
        rvShelves.post(() -> {
            if (isFinishing() || isSidebarExpanded || !DeviceUtils.isTvUiMode(MainActivity.this)) {
                return;
            }
            View currentFocus = getCurrentFocus();
            if (currentFocus != null && currentFocus.getId() == R.id.cardContainer) {
                return;
            }
            View firstShelf = rvShelves.getChildAt(0);
            if (firstShelf != null) {
                RecyclerView innerRv = firstShelf.findViewById(R.id.rvShelfVideos);
                if (innerRv != null && innerRv.getChildCount() > 0) {
                    innerRv.getChildAt(0).requestFocus();
                }
            }
        });
    }

    private static List<TvShelfItem> buildChunkedLocalShelves(String firstTitle, String moreTitle, List<VideoItem> items) {
        List<TvShelfItem> shelves = new ArrayList<>();
        if (items == null || items.isEmpty()) {
            return shelves;
        }
        int chunkSize = 12;
        for (int start = 0; start < items.size(); start += chunkSize) {
            int end = Math.min(items.size(), start + chunkSize);
            String title = (start == 0) ? firstTitle : (moreTitle + " (" + (start + 1) + "-" + end + ")");
            TvShelfItem shelf = new TvShelfItem("local_" + start, title, "");
            shelf.videos.addAll(items.subList(start, end));
            shelf.loading = false;
            shelves.add(shelf);
        }
        return shelves;
    }

    private void selectCategory(CategoryItem category) {
        this.currentCategory = category;

        if ("recommend".equals(category.getId())) {
            final int token = ++feedLoadToken;
            if (ioExecutor.isShutdown()) return;
            ioExecutor.execute(() -> {
                final RecommendationEngine.RecommendationInfo rec = RecommendationEngine.getRecommendation(MainActivity.this);
                final List<VideoItem> cachedList = getCachedHomeVideos();
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || token != feedLoadToken) return;
                    tvSubHeaderHint.setText("🎯 " + rec.explanation);
                    loadRecommendationVideos(rec, cachedList);
                });
            });
        } else if ("history_all".equals(category.getId()) || currentSection == SECTION_HISTORY) {
            tvSubHeaderHint.setText("🕒 Danh sách video đã xem");
            loadHistoryVideos();
        } else if ("subs_all".equals(category.getId()) || currentSection == SECTION_SUBSCRIPTIONS) {
            tvSubHeaderHint.setText("📺 Video mới nhất từ các kênh đã đăng ký");
            loadSubscriptionsSection();
        } else if ("watch_later_all".equals(category.getId())) {
            tvSubHeaderHint.setText("🕒 Danh sách video lưu Xem sau");
            loadWatchLaterVideos();
        } else if ("favorites_all".equals(category.getId()) || currentSection == SECTION_FAVORITES) {
            tvSubHeaderHint.setText("❤️ Danh sách video yêu thích");
            loadFavoritesVideos();
        } else if (currentSection == SECTION_WATCH_LATER) {
            tvSubHeaderHint.setText("🕒 Danh sách video lưu Xem sau");
            loadWatchLaterVideos();
        } else {
            loadVideos(category.getQuery());
        }
    }

    private void loadFavoritesVideos() {
        final int token = ++feedLoadToken;
        layoutLoading.setVisibility(View.VISIBLE);
        if (ioExecutor.isShutdown()) return;
        ioExecutor.execute(() -> {
            final List<VideoItem> favList = HistoryDbHelper.getInstance(MainActivity.this).getFavorites(100);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || token != feedLoadToken) return;
                layoutLoading.setVisibility(View.GONE);
                if (favList == null || favList.isEmpty()) {
                    showError("Chưa có video yêu thích nào.\nHãy giữ nút OK (hoặc bấm ⋮) trên video, hoặc nhấn ❤️ trong trình phát để lưu!");
                    btnRetry.setText("Khám phá Trang chủ");
                    btnRetry.setOnClickListener(v -> selectSectionWithKidsGuard(SECTION_HOME));
                } else {
                    layoutError.setVisibility(View.GONE);
                    if (DeviceUtils.isTvUiMode(MainActivity.this) && tvShelfAdapter != null) {
                        rvVideos.setVisibility(View.GONE);
                        if (rvShelves != null) rvShelves.setVisibility(View.VISIBLE);
                        tvShelfAdapter.setShelves(buildChunkedLocalShelves("Video yêu thích", "Yêu thích khác", favList));
                        refreshWatchProgressMapAsync();
                    } else {
                        if (rvShelves != null) rvShelves.setVisibility(View.GONE);
                        rvVideos.setVisibility(View.VISIBLE);
                        videoGridAdapter.setVideos(favList);
                        refreshWatchProgressMapAsync();
                    }
                }
            });
        });
    }

    private void loadWatchLaterVideos() {
        final int token = ++feedLoadToken;
        layoutLoading.setVisibility(View.VISIBLE);
        if (ioExecutor.isShutdown()) return;
        ioExecutor.execute(() -> {
            final List<VideoItem> watchLaterList = HistoryDbHelper.getInstance(MainActivity.this).getWatchLater(100);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || token != feedLoadToken) return;
                layoutLoading.setVisibility(View.GONE);
                if (watchLaterList == null || watchLaterList.isEmpty()) {
                    showError("Chưa có video nào trong danh sách Xem sau.\nGiữ nút OK trên TV hoặc bấm ⋮ trên điện thoại để thêm video vào Xem sau!");
                    btnRetry.setText("Khám phá Trang chủ");
                    btnRetry.setOnClickListener(v -> selectSectionWithKidsGuard(SECTION_HOME));
                } else {
                    layoutError.setVisibility(View.GONE);
                    if (DeviceUtils.isTvUiMode(MainActivity.this) && tvShelfAdapter != null) {
                        rvVideos.setVisibility(View.GONE);
                        if (rvShelves != null) rvShelves.setVisibility(View.VISIBLE);
                        tvShelfAdapter.setShelves(buildChunkedLocalShelves("Danh sách Xem sau", "Xem sau khác", watchLaterList));
                        refreshWatchProgressMapAsync();
                    } else {
                        if (rvShelves != null) rvShelves.setVisibility(View.GONE);
                        rvVideos.setVisibility(View.VISIBLE);
                        videoGridAdapter.setVideos(watchLaterList);
                        refreshWatchProgressMapAsync();
                    }
                }
            });
        });
    }

    private void loadSubscriptionsSection() {
        final int token = ++feedLoadToken;
        YouTubeApi.getInstance().cancelCallsByTag(YouTubeApi.TAG_FEED_CALL);
        YouTubeApi.getInstance().cancelCallsByTag(YouTubeApi.TAG_CHANNEL_CALL);
        layoutLoading.setVisibility(View.VISIBLE);
        layoutError.setVisibility(View.GONE);
        if (ioExecutor.isShutdown()) return;
        ioExecutor.execute(() -> {
            final List<ChannelItem> subs = HistoryDbHelper.getInstance(MainActivity.this).getSubscriptions(20);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || token != feedLoadToken) return;
                if (subs == null || subs.isEmpty()) {
                    layoutLoading.setVisibility(View.GONE);
                    showError("Chưa đăng ký kênh nào.\nMở video hoặc Trang kênh rồi bấm ĐĂNG KÝ để theo dõi kênh không cần đăng nhập!");
                    btnRetry.setText("Khám phá Trang chủ");
                    btnRetry.setOnClickListener(v -> selectSectionWithKidsGuard(SECTION_HOME));
                    return;
                }

                if (tvSubHeaderHint != null) {
                    tvSubHeaderHint.setText("📺 Đang theo dõi " + subs.size() + " kênh (Giữ nút OK / ⋮ trên video -> Xem trang kênh)");
                }

                if (DeviceUtils.isTvUiMode(MainActivity.this) && tvShelfAdapter != null) {
                    layoutLoading.setVisibility(View.GONE);
                    rvVideos.setVisibility(View.GONE);
                    if (rvShelves != null) rvShelves.setVisibility(View.VISIBLE);

                    final int maxChannels = Math.min(6, subs.size());
                    final List<TvShelfItem> shelves = new ArrayList<>();
                    for (int i = 0; i < maxChannels; i++) {
                        ChannelItem ch = subs.get(i);
                        String title = "📺 " + ch.title + (ch.subscriberCount.isEmpty() ? "" : " • " + ch.subscriberCount);
                        shelves.add(new TvShelfItem("sub_" + i, title, ch.channelId));
                    }
                    tvShelfAdapter.setShelves(shelves);
                    refreshWatchProgressMapAsync();

                    for (int i = 0; i < maxChannels; i++) {
                        final int shelfIdx = i;
                        final ChannelItem ch = subs.get(i);
                        long delayMs = (i <= 1) ? 0L : (i * 240L);
                        mainHandler.postDelayed(() -> {
                            if (isFinishing() || isDestroyed() || token != feedLoadToken) return;
                            if (ch.channelId != null && !ch.channelId.isEmpty()) {
                                YouTubeApi.getInstance().browseChannel(ch.channelId, "EgZ2aWRlb3PyBgQKAjoA", null,
                                        new YouTubeApi.ApiCallback<ChannelPageResult>() {
                                            @Override
                                            public void onSuccess(ChannelPageResult result) {
                                                runOnUiThread(() -> {
                                                    if (isFinishing() || isDestroyed() || token != feedLoadToken || tvShelfAdapter == null) return;
                                                    List<VideoItem> vids = (result != null && result.videos != null) ? result.videos : new ArrayList<>();
                                                    tvShelfAdapter.updateShelfVideos(shelfIdx, vids);
                                                    if (shelfIdx == 0) focusFirstShelfCardDelayed();
                                                });
                                            }

                                            @Override
                                            public void onError(String error) {
                                                runOnUiThread(() -> {
                                                    if (isFinishing() || isDestroyed() || token != feedLoadToken || tvShelfAdapter == null) return;
                                                    tvShelfAdapter.updateShelfVideos(shelfIdx, new ArrayList<>());
                                                });
                                            }
                                        });
                            } else {
                                YouTubeApi.getInstance().searchVideosWithTag(ch.title + " mới nhất", YouTubeApi.TAG_FEED_CALL,
                                        new YouTubeApi.ApiCallback<List<VideoItem>>() {
                                            @Override
                                            public void onSuccess(List<VideoItem> result) {
                                                runOnUiThread(() -> {
                                                    if (isFinishing() || isDestroyed() || token != feedLoadToken || tvShelfAdapter == null) return;
                                                    tvShelfAdapter.updateShelfVideos(shelfIdx, result != null ? result : new ArrayList<>());
                                                    if (shelfIdx == 0) focusFirstShelfCardDelayed();
                                                });
                                            }

                                            @Override
                                            public void onError(String error) {
                                                runOnUiThread(() -> {
                                                    if (isFinishing() || isDestroyed() || token != feedLoadToken || tvShelfAdapter == null) return;
                                                    tvShelfAdapter.updateShelfVideos(shelfIdx, new ArrayList<>());
                                                });
                                            }
                                        });
                            }
                        }, delayMs);
                    }
                } else {
                    if (rvShelves != null) rvShelves.setVisibility(View.GONE);
                    rvVideos.setVisibility(View.GONE);
                    final int maxChannels = Math.min(5, subs.size());
                    @SuppressWarnings("unchecked")
                    final List<VideoItem>[] buckets = new List[maxChannels];
                    final AtomicInteger remaining = new AtomicInteger(maxChannels);

                    Runnable finalizePhoneSubs = () -> runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed() || token != feedLoadToken) return;
                        layoutLoading.setVisibility(View.GONE);
                        List<VideoItem> merged = new ArrayList<>();
                        Set<String> seenIds = new HashSet<>();
                        synchronized (buckets) {
                            for (int slot = 0; slot < 6; slot++) {
                                for (int b = 0; b < maxChannels; b++) {
                                    List<VideoItem> list = buckets[b];
                                    if (list != null && slot < list.size()) {
                                        VideoItem v = list.get(slot);
                                        if (v != null && v.getVideoId() != null && seenIds.add(v.getVideoId())) {
                                            merged.add(v);
                                        }
                                    }
                                }
                            }
                        }
                        if (merged.isEmpty()) {
                            showError("Không tải được video mới từ kênh đã đăng ký.\nKiểm tra mạng rồi thử lại.");
                            btnRetry.setText(R.string.retry);
                            btnRetry.setOnClickListener(v -> loadSubscriptionsSection());
                        } else {
                            layoutError.setVisibility(View.GONE);
                            rvVideos.setVisibility(View.VISIBLE);
                            videoGridAdapter.setVideos(merged);
                            refreshWatchProgressMapAsync();
                        }
                    });

                    for (int i = 0; i < maxChannels; i++) {
                        final int idx = i;
                        final ChannelItem ch = subs.get(i);
                        if (ch.channelId != null && !ch.channelId.isEmpty()) {
                            YouTubeApi.getInstance().browseChannel(ch.channelId, "EgZ2aWRlb3PyBgQKAjoA", null,
                                    new YouTubeApi.ApiCallback<ChannelPageResult>() {
                                        @Override
                                        public void onSuccess(ChannelPageResult result) {
                                            synchronized (buckets) {
                                                buckets[idx] = (result != null && result.videos != null) ? result.videos : null;
                                            }
                                            if (remaining.decrementAndGet() == 0) finalizePhoneSubs.run();
                                        }

                                        @Override
                                        public void onError(String error) {
                                            if (remaining.decrementAndGet() == 0) finalizePhoneSubs.run();
                                        }
                                    });
                        } else {
                            YouTubeApi.getInstance().searchVideosWithTag(ch.title + " mới nhất", YouTubeApi.TAG_FEED_CALL,
                                    new YouTubeApi.ApiCallback<List<VideoItem>>() {
                                        @Override
                                        public void onSuccess(List<VideoItem> result) {
                                            synchronized (buckets) {
                                                buckets[idx] = result;
                                            }
                                            if (remaining.decrementAndGet() == 0) finalizePhoneSubs.run();
                                        }

                                        @Override
                                        public void onError(String error) {
                                            if (remaining.decrementAndGet() == 0) finalizePhoneSubs.run();
                                        }
                                    });
                        }
                    }
                }
            });
        });
    }

    private static final String KEY_HOME_CACHE = "cached_home_videos_json";

    private void saveCachedHomeVideos(final List<VideoItem> list) {
        if (list == null || list.isEmpty() || ioExecutor.isShutdown()) return;
        final List<VideoItem> copy = new ArrayList<>(list);
        ioExecutor.execute(() -> {
            try {
                String json = SHARED_GSON.toJson(copy);
                getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                        .edit()
                        .putString(KEY_HOME_CACHE, json)
                        .apply();
            } catch (Throwable ignored) {}
        });
    }

    private List<VideoItem> getCachedHomeVideos() {
        try {
            String json = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(KEY_HOME_CACHE, null);
            if (json != null && !json.isEmpty()) {
                java.lang.reflect.Type type = new com.google.gson.reflect.TypeToken<List<VideoItem>>() {}.getType();
                return SHARED_GSON.fromJson(json, type);
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private void loadHistoryVideos() {
        final int token = ++feedLoadToken;
        layoutLoading.setVisibility(View.VISIBLE);
        if (ioExecutor.isShutdown()) return;
        ioExecutor.execute(() -> {
            final List<VideoItem> historyList = HistoryDbHelper.getInstance(MainActivity.this).getWatchHistory(60);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || token != feedLoadToken) return;
                layoutLoading.setVisibility(View.GONE);
                if (historyList == null || historyList.isEmpty()) {
                    showError("Chưa có video nào trong lịch sử xem.\nHãy chọn video yêu thích để xem và tự động lưu vào đây!");
                    btnRetry.setText("Khám phá Trang chủ");
                    btnRetry.setOnClickListener(v -> selectSectionWithKidsGuard(SECTION_HOME));
                } else {
                    layoutError.setVisibility(View.GONE);
                    if (DeviceUtils.isTvUiMode(MainActivity.this) && tvShelfAdapter != null) {
                        rvVideos.setVisibility(View.GONE);
                        if (rvShelves != null) rvShelves.setVisibility(View.VISIBLE);
                        tvShelfAdapter.setShelves(buildChunkedLocalShelves("Đã xem gần đây", "Xem trước đó", historyList));
                        refreshWatchProgressMapAsync();
                    } else {
                        if (rvShelves != null) rvShelves.setVisibility(View.GONE);
                        rvVideos.setVisibility(View.VISIBLE);
                        videoGridAdapter.setVideos(historyList);
                        refreshWatchProgressMapAsync();
                    }
                }
            });
        });
    }

    private void loadRecommendationVideos(RecommendationEngine.RecommendationInfo rec, List<VideoItem> cachedList) {
        if (cachedList != null && !cachedList.isEmpty()) {
            layoutLoading.setVisibility(View.GONE);
            layoutError.setVisibility(View.GONE);
            rvVideos.setVisibility(View.VISIBLE);
            videoGridAdapter.setVideos(cachedList);
        } else {
            layoutLoading.setVisibility(View.VISIBLE);
            layoutError.setVisibility(View.GONE);
            rvVideos.setVisibility(View.GONE);
        }
        btnRetry.setText(R.string.retry);
        btnRetry.setOnClickListener(v -> {
            if (currentCategory != null) {
                selectCategory(currentCategory);
            }
        });

        loadMergedQueries(new String[] {
                rec.query,
                "video xu hướng việt nam hôm nay hot nhất",
                "nhạc trẻ phim hài triệu view hot việt nam"
        }, cachedList, true);
    }

    private int feedLoadToken = 0;

    private void loadVideos(String query) {
        layoutLoading.setVisibility(View.VISIBLE);
        layoutError.setVisibility(View.GONE);
        rvVideos.setVisibility(View.GONE);
        btnRetry.setText(R.string.retry);
        btnRetry.setOnClickListener(v -> {
            if (currentCategory != null) {
                selectCategory(currentCategory);
            }
        });

        loadMergedQueries(new String[] {
                query,
                query + " mới nhất hay"
        }, null, false);
    }

    private void loadMergedQueries(final String[] queries, final List<VideoItem> cachedList,
            final boolean saveHomeCache) {
        final int token = ++feedLoadToken;
        YouTubeApi.getInstance().cancelCallsByTag(YouTubeApi.TAG_FEED_CALL);
        @SuppressWarnings("unchecked")
        final List<VideoItem>[] buckets = new List[queries.length];
        final String[] firstError = new String[1];
        final AtomicInteger remaining = new AtomicInteger(queries.length);

        for (int i = 0; i < queries.length; i++) {
            final int bucketIndex = i;
            YouTubeApi.getInstance().searchVideosWithTag(queries[i], YouTubeApi.TAG_FEED_CALL,
                    new YouTubeApi.ApiCallback<List<VideoItem>>() {
                @Override
                public void onSuccess(List<VideoItem> result) {
                    synchronized (buckets) {
                        buckets[bucketIndex] = result;
                    }
                    if (remaining.decrementAndGet() == 0) {
                        runOnUiThread(() -> finalizeMergedQueries(token, buckets, firstError, cachedList, saveHomeCache));
                    }
                }

                @Override
                public void onError(String error) {
                    synchronized (buckets) {
                        if (firstError[0] == null && error != null) {
                            firstError[0] = error;
                        }
                    }
                    if (remaining.decrementAndGet() == 0) {
                        runOnUiThread(() -> finalizeMergedQueries(token, buckets, firstError, cachedList, saveHomeCache));
                    }
                }
            });
        }
    }

    private void finalizeMergedQueries(int token, List<VideoItem>[] buckets, String[] firstErrorHolder,
            List<VideoItem> cachedList, boolean saveHomeCache) {
        if (isFinishing() || token != feedLoadToken) {
            return;
        }
        layoutLoading.setVisibility(View.GONE);

        List<VideoItem> aggregatedList = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        String firstError;
        synchronized (buckets) {
            firstError = firstErrorHolder[0];
            for (List<VideoItem> bucket : buckets) {
                if (bucket == null) {
                    continue;
                }
                for (VideoItem item : bucket) {
                    if (item != null && item.getVideoId() != null && seenIds.add(item.getVideoId())) {
                        aggregatedList.add(item);
                    }
                }
            }
        }

        if (!aggregatedList.isEmpty()) {
            layoutError.setVisibility(View.GONE);
            rvVideos.setVisibility(View.VISIBLE);
            videoGridAdapter.setVideos(aggregatedList);
            if (saveHomeCache) {
                saveCachedHomeVideos(aggregatedList);
            }
        } else if (cachedList != null && !cachedList.isEmpty()) {
            layoutError.setVisibility(View.GONE);
            rvVideos.setVisibility(View.VISIBLE);
            videoGridAdapter.setVideos(cachedList);
        } else {
            showError(firstError != null && !firstError.trim().isEmpty()
                    ? firstError
                    : "Không tìm thấy video nào.");
        }
    }

    private void showError(String message) {
        layoutError.setVisibility(View.VISIBLE);
        rvVideos.setVisibility(View.GONE);
        if (rvShelves != null) {
            rvShelves.setVisibility(View.GONE);
        }
        tvErrorMessage.setText(message);
        btnRetry.requestFocus();
    }

    private void checkDailyAutoRefresh(boolean fromResume) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date());
        String lastRefresh = prefs.getString(KEY_LAST_REFRESH_DATE, "");

        if (!today.equals(lastRefresh)) {
            prefs.edit().putString(KEY_LAST_REFRESH_DATE, today).apply();
            String displayDate = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(new Date());
            Toast.makeText(this, "📅 Đã tự động cập nhật video mới hôm nay (" + displayDate + ")", Toast.LENGTH_LONG)
                    .show();

            if (fromResume) {
                if (DeviceUtils.isTvUiMode(this)) {
                    selectSection(currentSection);
                } else if (currentCategory != null) {
                    selectCategory(currentCategory);
                }
            }
        } else if (fromResume && currentSection == SECTION_HISTORY) {
            loadHistoryVideos();
        } else if (fromResume && currentSection == SECTION_FAVORITES) {
            if (currentCategory != null && "watch_later_all".equals(currentCategory.getId())) {
                loadWatchLaterVideos();
            } else {
                loadFavoritesVideos();
            }
        } else if (fromResume && currentSection == SECTION_WATCH_LATER) {
            loadWatchLaterVideos();
        }
    }

    private void showManagedDialog(AlertDialog dialog) {
        if (isFinishing() || isDestroyed() || dialog == null) {
            return;
        }
        dismissActiveDialog();
        activeDialog = dialog;
        dialog.show();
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

    private void confirmClearHistory() {
        showManagedDialog(new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("Xác nhận xóa")
                .setMessage("Bạn có chắc chắn muốn xóa toàn bộ lịch sử các video đã xem trên thiết bị?")
                .setPositiveButton("Xóa hết", (dialog, which) -> {
                    if (ioExecutor.isShutdown()) return;
                    ioExecutor.execute(() -> {
                        HistoryDbHelper.getInstance(MainActivity.this).clearHistory();
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            loadHistoryVideos();
                            Toast.makeText(MainActivity.this, "Đã xóa toàn bộ lịch sử xem", Toast.LENGTH_SHORT).show();
                        });
                    });
                })
                .setNegativeButton("Hủy", null)
                .create());
    }

    private void showVideoContextMenu(final VideoItem item) {
        if (item == null || item.getVideoId().isEmpty() || ioExecutor.isShutdown()) {
            return;
        }
        ioExecutor.execute(() -> {
            HistoryDbHelper db = HistoryDbHelper.getInstance(MainActivity.this);
            final boolean isFav = db.isFavorite(item.getVideoId());
            final boolean isWl = db.isWatchLater(item.getVideoId());
            final String chId = item.getChannelId();
            final boolean isSub = chId != null && !chId.isEmpty() && db.isSubscribed(chId);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                List<String> labels = new ArrayList<>();
                List<Runnable> actions = new ArrayList<>();

                labels.add("▶ Phát ngay");
                actions.add(() -> openPlayer(item, false));

                labels.add("🎧 Phát chỉ âm thanh (Tắt màn hình)");
                actions.add(() -> openPlayer(item, true));

                if ((chId != null && !chId.isEmpty())
                        || (item.getChannelTitle() != null && !item.getChannelTitle().isEmpty())) {
                    String chLabel = (item.getChannelTitle() != null && !item.getChannelTitle().isEmpty())
                            ? item.getChannelTitle() : "Kênh YouTube";
                    labels.add("📺 Xem trang kênh: " + chLabel);
                    actions.add(() -> ChannelActivity.start(
                            MainActivity.this,
                            chId,
                            item.getChannelTitle(),
                            item.getChannelAvatarUrl(),
                            ""));
                }

                if (chId != null && !chId.isEmpty()) {
                    labels.add(isSub ? "✓ Hủy đăng ký kênh này" : "🔔 Đăng ký kênh này (lưu cục bộ)");
                    actions.add(() -> {
                        if (ioExecutor.isShutdown()) return;
                        ioExecutor.execute(() -> {
                            ChannelItem chItem = new ChannelItem(chId, item.getChannelTitle(), item.getChannelAvatarUrl(), "");
                            final boolean nowSub = HistoryDbHelper.getInstance(MainActivity.this)
                                    .toggleSubscription(chItem.channelId, chItem.title, chItem.avatarUrl, chItem.subscriberCount);
                            runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed()) return;
                                Toast.makeText(MainActivity.this,
                                        nowSub ? "🔔 Đã đăng ký kênh " + item.getChannelTitle() : "Đã hủy đăng ký kênh",
                                        Toast.LENGTH_SHORT).show();
                                if (currentSection == SECTION_SUBSCRIPTIONS
                                        || (currentCategory != null && "subs_all".equals(currentCategory.getId()))) {
                                    loadSubscriptionsSection();
                                }
                            });
                        });
                    });
                }

                labels.add(isWl ? "✓ Xóa khỏi danh sách Xem sau" : "🕒 Thêm vào danh sách Xem sau");
                actions.add(() -> {
                    if (ioExecutor.isShutdown()) return;
                    ioExecutor.execute(() -> {
                        final boolean added = HistoryDbHelper.getInstance(MainActivity.this).toggleWatchLater(item);
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            Toast.makeText(MainActivity.this,
                                    added ? "🕒 Đã thêm vào Xem sau" : "Đã xóa khỏi Xem sau",
                                    Toast.LENGTH_SHORT).show();
                            if (currentSection == SECTION_WATCH_LATER
                                    || (currentCategory != null && "watch_later_all".equals(currentCategory.getId()))) {
                                loadWatchLaterVideos();
                            }
                        });
                    });
                });

                labels.add(isFav ? "🤍 Xóa khỏi Video Yêu thích" : "❤️ Thêm vào Video Yêu thích");
                actions.add(() -> {
                    if (ioExecutor.isShutdown()) return;
                    ioExecutor.execute(() -> {
                        final boolean added = HistoryDbHelper.getInstance(MainActivity.this).toggleFavorite(item);
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            Toast.makeText(MainActivity.this,
                                    added ? "❤️ Đã thêm vào Yêu thích" : "🤍 Đã xóa khỏi Yêu thích",
                                    Toast.LENGTH_SHORT).show();
                            if (currentSection == SECTION_FAVORITES
                                    && (currentCategory == null || !"watch_later_all".equals(currentCategory.getId()))) {
                                loadFavoritesVideos();
                            }
                        });
                    });
                });

                if (currentSection == SECTION_HISTORY) {
                    labels.add("🗑️ Xóa video này khỏi Lịch sử");
                    actions.add(() -> {
                        if (ioExecutor.isShutdown()) return;
                        ioExecutor.execute(() -> {
                            HistoryDbHelper.getInstance(MainActivity.this).removeFromHistory(item.getVideoId());
                            runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed()) return;
                                loadHistoryVideos();
                                Toast.makeText(MainActivity.this, "Đã xóa khỏi lịch sử", Toast.LENGTH_SHORT).show();
                            });
                        });
                    });
                }

                showManagedDialog(new AlertDialog.Builder(MainActivity.this, R.style.DarkAlertDialog)
                        .setTitle(item.getTitle())
                        .setItems(labels.toArray(new String[0]), (d, which) -> {
                            if (which >= 0 && which < actions.size()) {
                                actions.get(which).run();
                            }
                        })
                        .setNegativeButton("Đóng", null)
                        .create());
            });
        });
    }

    /**
     * Opens the structured 5-group Settings screen (D-Pad TV + Phone friendly).
     */
    private void showSettingsDialog() {
        Intent intent = new Intent(MainActivity.this, SettingsActivity.class);
        startActivityForResult(intent, REQ_SETTINGS);
    }

    private void showKidsLockToggleDialog() {
        if (KidsLockManager.isEnabled(this)) {
            KidsLockManager.showPinDialog(
                    this,
                    "🔓 Tắt Chế độ Trẻ em",
                    "Nhập mã PIN 4 số hiện tại để tắt khóa Trẻ em",
                    new KidsLockManager.PinCallback() {
                        @Override
                        public void onPinSubmitted(String pin, Runnable showErrorAndReset, Runnable dismissDialog) {
                            if (KidsLockManager.disableWithPin(MainActivity.this, pin)) {
                                dismissDialog.run();
                                updateKidsLockBadge();
                                Toast.makeText(MainActivity.this, "🔓 Đã TẮT Chế độ Trẻ em", Toast.LENGTH_LONG).show();
                            } else {
                                showErrorAndReset.run();
                            }
                        }

                        @Override
                        public void onCancelled() {
                        }
                    });
        } else {
            KidsLockManager.showPinDialog(
                    this,
                    "🔒 Thiết lập mã PIN Trẻ em (Bước 1/2)",
                    "Nhập mã PIN 4 chữ số mới để khóa ứng dụng ở mục Thiếu nhi",
                    new KidsLockManager.PinCallback() {
                        @Override
                        public void onPinSubmitted(final String firstPin, Runnable showErrorAndReset, Runnable dismissDialog) {
                            dismissDialog.run();
                            KidsLockManager.showPinDialog(
                                    MainActivity.this,
                                    "🔒 Xác nhận mã PIN (Bước 2/2)",
                                    "Nhập lại mã PIN 4 chữ số vừa chọn",
                                    new KidsLockManager.PinCallback() {
                                        @Override
                                        public void onPinSubmitted(String confirmPin, Runnable err2, Runnable dismiss2) {
                                            if (firstPin.equals(confirmPin)
                                                    && KidsLockManager.enableWithPin(MainActivity.this, firstPin)) {
                                                dismiss2.run();
                                                updateKidsLockBadge();
                                                selectSection(SECTION_KIDS);
                                                Toast.makeText(MainActivity.this,
                                                        "🔒 Đã BẬT Chế độ Trẻ em! Ứng dụng chỉ hiển thị mục Thiếu nhi.",
                                                        Toast.LENGTH_LONG).show();
                                            } else {
                                                err2.run();
                                            }
                                        }

                                        @Override
                                        public void onCancelled() {
                                        }
                                    });
                        }

                        @Override
                        public void onCancelled() {
                        }
                    });
        }
    }

    private void showSleepTimerDialog() {
        String[] timerOptions = new String[] {
                "Tắt hẹn giờ",
                "⏰ 15 phút",
                "⏰ 30 phút",
                "⏰ 45 phút",
                "⏰ 60 phút (1 giờ)",
                "⏰ 90 phút (1.5 giờ)",
                "⏰ 120 phút (2 giờ)"
        };
        final int[] minutes = new int[] { 0, 15, 30, 45, 60, 90, 120 };

        String title = SleepTimerManager.getInstance().isActive()
                ? "⏰ Hẹn giờ tắt (Còn " + SleepTimerManager.getInstance().formatRemainingShort() + ")"
                : "⏰ Hẹn giờ tắt ứng dụng khi ngủ";

        showManagedDialog(new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle(title)
                .setItems(timerOptions, (dialog, which) -> {
                    int chosenMin = minutes[which];
                    if (chosenMin <= 0) {
                        SleepTimerManager.getInstance().cancel();
                        Toast.makeText(this, "Đã TẮT hẹn giờ", Toast.LENGTH_SHORT).show();
                    } else {
                        SleepTimerManager.getInstance().startMinutes(chosenMin);
                        Toast.makeText(this, "Ứng dụng sẽ tự động tắt sau " + chosenMin + " phút", Toast.LENGTH_LONG).show();
                    }
                })
                .create());
    }

    private void triggerUpdateCheck(final boolean userInitiated) {
        if (appUpdater == null || updatePrefs == null || isFinishing() || isDestroyed()) {
            return;
        }
        if (userInitiated) {
            Toast.makeText(this, "🔄 Đang kiểm tra phiên bản mới từ GitHub...", Toast.LENGTH_SHORT).show();
        }
        appUpdater.checkForUpdate(updatePrefs.getUpdateUrl(), new AppUpdater.CheckCallback() {
            @Override
            public void onResult(AppUpdater.UpdateInfo info) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (info.isNewerThan(BuildConfig.VERSION_CODE)) {
                    markUpdateAvailableBadge(info.versionName);
                    showUpdateAvailableDialog(info);
                } else if (userInitiated) {
                    showManagedDialog(new AlertDialog.Builder(MainActivity.this, R.style.DarkAlertDialog)
                            .setTitle("✅ Đã là phiên bản mới nhất")
                            .setMessage("Bạn đang dùng YouTube TV Lite v" + BuildConfig.VERSION_NAME
                                    + " (mã " + BuildConfig.VERSION_CODE + ").\n"
                                    + "Bản mới nhất trên GitHub: v" + info.versionName
                                    + " (mã " + info.versionCode + ").")
                            .setPositiveButton("Đóng", null)
                            .create());
                }
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (userInitiated) {
                    showManagedDialog(new AlertDialog.Builder(MainActivity.this, R.style.DarkAlertDialog)
                            .setTitle("⚠️ Không kiểm tra được cập nhật")
                            .setMessage("Không thể kết nối tới máy chủ cập nhật:\n\n" + message)
                            .setPositiveButton("Thử lại", (d, w) -> triggerUpdateCheck(true))
                            .setNegativeButton("Đóng", null)
                            .create());
                }
            }
        });
    }

    private void markUpdateAvailableBadge(String versionName) {
        if (btnCheckUpdate != null) {
            btnCheckUpdate.setText("⬆ v" + versionName);
            btnCheckUpdate.setTextColor(android.graphics.Color.parseColor("#00FF9C"));
        }
        if (tvNavUpdateLabel != null) {
            tvNavUpdateLabel.setText("Cập nhật v" + versionName);
            tvNavUpdateLabel.setTextColor(android.graphics.Color.parseColor("#00FF9C"));
        }
        if (btnPhoneUpdate != null) {
            btnPhoneUpdate.setTextColor(android.graphics.Color.parseColor("#00FF9C"));
        }
    }

    private void showUpdateAvailableDialog(final AppUpdater.UpdateInfo info) {
        StringBuilder msg = new StringBuilder();
        msg.append("Phiên bản hiện tại: v").append(BuildConfig.VERSION_NAME)
                .append(" (code ").append(BuildConfig.VERSION_CODE).append(")\n");
        msg.append("Phiên bản mới: v").append(info.versionName)
                .append(" (code ").append(info.versionCode).append(")\n");
        if (!info.changelog.isEmpty()) {
            msg.append("\nThay đổi mới:\n").append(info.changelog);
        }
        showManagedDialog(new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("⬆️ Có phiên bản mới v" + info.versionName)
                .setMessage(msg.toString())
                .setPositiveButton("Tải & Cài đặt", (d, w) -> startUpdateDownload(info))
                .setNegativeButton("Để sau", null)
                .create());
    }

    private void startUpdateDownload(final AppUpdater.UpdateInfo info) {
        if (appUpdater == null || isFinishing() || isDestroyed()) {
            return;
        }
        int pad = dpToPx(20);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, dpToPx(14), pad, dpToPx(8));

        final TextView tvStatus = new TextView(this);
        tvStatus.setTextColor(android.graphics.Color.WHITE);
        tvStatus.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f);
        tvStatus.setText("Đang kết nối tải YouTube TV Lite v" + info.versionName + "...");
        container.addView(tvStatus);

        final ProgressBar progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setIndeterminate(true);
        progressBar.setMax(100);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pbLp.topMargin = dpToPx(12);
        progressBar.setLayoutParams(pbLp);
        container.addView(progressBar);

        final AlertDialog downloadDialog = new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("⬇️ Đang tải bản cập nhật v" + info.versionName)
                .setView(container)
                .setCancelable(false)
                .setNegativeButton("Hủy tải", (d, w) -> {
                    if (appUpdater != null) {
                        appUpdater.cancelDownload();
                    }
                    Toast.makeText(MainActivity.this, "Đã hủy tải bản cập nhật", Toast.LENGTH_SHORT).show();
                })
                .create();
        showManagedDialog(downloadDialog);

        appUpdater.downloadApk(this, info, new AppUpdater.DownloadCallback() {
            @Override
            public void onProgress(long downloadedBytes, long totalBytes) {
                if (isFinishing() || isDestroyed() || !downloadDialog.isShowing()) {
                    return;
                }
                if (totalBytes > 0) {
                    int pct = (int) Math.min(100, (downloadedBytes * 100L) / totalBytes);
                    progressBar.setIndeterminate(false);
                    progressBar.setProgress(pct);
                    tvStatus.setText("Đã tải " + pct + "% ("
                            + AppUpdater.formatBytes(downloadedBytes) + " / "
                            + AppUpdater.formatBytes(totalBytes) + ")");
                } else {
                    progressBar.setIndeterminate(true);
                    tvStatus.setText("Đã tải " + AppUpdater.formatBytes(downloadedBytes) + "...");
                }
            }

            @Override
            public void onSuccess(File apkFile) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (downloadDialog.isShowing()) {
                    downloadDialog.dismiss();
                }
                AppUpdater.InstallResult res = AppUpdater.installApk(MainActivity.this, apkFile);
                if (res == AppUpdater.InstallResult.NEEDS_UNKNOWN_SOURCES_PERMISSION) {
                    pendingInstallApkFile = apkFile;
                    Toast.makeText(MainActivity.this,
                            "Vui lòng cấp quyền cài đặt ứng dụng từ nguồn này, sau đó quay lại để cài đặt.",
                            Toast.LENGTH_LONG).show();
                } else if (res == AppUpdater.InstallResult.FAILED) {
                    Toast.makeText(MainActivity.this,
                            "Không mở được trình cài đặt APK. Tệp đã lưu tại: " + apkFile.getName(),
                            Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (downloadDialog.isShowing()) {
                    downloadDialog.dismiss();
                }
                showManagedDialog(new AlertDialog.Builder(MainActivity.this, R.style.DarkAlertDialog)
                        .setTitle("❌ Tải bản cập nhật thất bại")
                        .setMessage(message)
                        .setPositiveButton("Thử lại", (d, w) -> startUpdateDownload(info))
                        .setNegativeButton("Đóng", null)
                        .create());
            }
        });
    }

    @Override
    public void onCategoryClick(CategoryItem item, int position) {
        selectCategory(item);
    }

    @Override
    public void onVideoClick(VideoItem item) {
        openPlayer(item, false);
    }

    private void openPlayer(VideoItem item, boolean audioOnly) {
        if (item == null)
            return;
        try {
            // Free bitmap caches so PlayerActivity has maximum RAM for ExoPlayer
            try {
                Glide.with(this).pauseRequests();
                Glide.get(this).clearMemory();
            } catch (Throwable ignored) {}

            Intent intent = new Intent(this, PlayerActivity.class);
            intent.putExtra("video_item", item);
            if (audioOnly) {
                intent.putExtra(PlayerActivity.EXTRA_AUDIO_ONLY, true);
            }
            startActivity(intent);
        } catch (Throwable t) {
            Log.e(TAG, "Lỗi mở PlayerActivity", t);
            Toast.makeText(this, "Lỗi mở video: " + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private View getActiveNavItem() {
        switch (currentSection) {
            case SECTION_SUBSCRIPTIONS:
                return navItemSubscriptions != null ? navItemSubscriptions : navItemHome;
            case SECTION_SHORTS:
                return navItemShorts != null ? navItemShorts : navItemHome;
            case SECTION_SPORTS:
                return navItemSports != null ? navItemSports : navItemHome;
            case SECTION_LIVE:
                return navItemLive != null ? navItemLive : navItemHome;
            case SECTION_TRENDING:
                return navItemTrending;
            case SECTION_MUSIC:
                return navItemMusic;
            case SECTION_GAMING:
                return navItemGaming;
            case SECTION_NEWS:
                return navItemNews;
            case SECTION_KIDS:
                return navItemKids;
            case SECTION_HISTORY:
                return navItemHistory;
            case SECTION_FAVORITES:
                return navItemFavorites;
            case SECTION_WATCH_LATER:
                return navItemWatchLater != null ? navItemWatchLater : navItemFavorites;
            case SECTION_HOME:
            default:
                return navItemHome;
        }
    }

    /**
     * Adaptively configure layout based on TV/Tablet-Landscape vs Phone (both Portrait and Landscape)
     */
    private void applyAdaptiveLayout() {
        boolean tvUi = DeviceUtils.isTvUiMode(this);
        lastAppliedTvUiMode = tvUi;
        if (!tvUi) {
            collapseSidebar();
            if (layoutSidebar != null) layoutSidebar.setVisibility(View.GONE);
            if (layoutTvTopBar != null) layoutTvTopBar.setVisibility(View.GONE);
            if (layoutPhoneTopBar != null) layoutPhoneTopBar.setVisibility(View.VISIBLE);
            if (layoutPhoneBottomNav != null) layoutPhoneBottomNav.setVisibility(View.VISIBLE);
            if (rvCategories != null) rvCategories.setVisibility(View.VISIBLE);
            if (rvShelves != null) rvShelves.setVisibility(View.GONE);
            if (rvVideos != null) rvVideos.setVisibility(View.VISIBLE);
            if (layoutMainContent != null) {
                layoutMainContent.setPadding(dpToPx(8), dpToPx(6), dpToPx(8), 0);
            }
        } else {
            if (layoutTvTopBar != null) layoutTvTopBar.setVisibility(View.VISIBLE);
            if (layoutPhoneTopBar != null) layoutPhoneTopBar.setVisibility(View.GONE);
            if (layoutPhoneBottomNav != null) layoutPhoneBottomNav.setVisibility(View.GONE);
            if (rvCategories != null) rvCategories.setVisibility(View.GONE);
            if (rvVideos != null) rvVideos.setVisibility(View.GONE);
            if (rvShelves != null) rvShelves.setVisibility(View.VISIBLE);
            if (layoutMainContent != null) {
                layoutMainContent.setPadding(dpToPx(24), dpToPx(14), dpToPx(24), dpToPx(6));
            }
        }

        int spanCount = DeviceUtils.getOptimalGridSpanCount(this);
        if (rvVideos != null && rvVideos.getLayoutManager() instanceof GridLayoutManager) {
            ((GridLayoutManager) rvVideos.getLayoutManager()).setSpanCount(spanCount);
        }
        if (videoGridAdapter != null) {
            View activeNav = getActiveNavItem();
            videoGridAdapter.setNavigationTargetIds(spanCount, activeNav != null ? activeNav.getId() : 0, R.id.rvCategories);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        boolean previousTvUi = lastAppliedTvUiMode != null ? lastAppliedTvUiMode : DeviceUtils.isTvUiMode(this);
        applyAdaptiveLayout();
        boolean currentTvUi = DeviceUtils.isTvUiMode(this);
        // Only reload feed if layout container mode actually changed (avoids wiping phone feed on rotation)
        if (previousTvUi != currentTvUi) {
            selectSection(currentSection);
        }
    }

    @Override
    public void onBackPressed() {
        if (!DeviceUtils.isTvUiMode(this)) {
            int homeTarget = KidsLockManager.isEnabled(this) ? SECTION_KIDS : SECTION_HOME;
            if (currentSection != homeTarget) {
                selectSection(homeTarget);
                return;
            }
            if (System.currentTimeMillis() - lastBackPressTime < 2000) {
                super.onBackPressed();
            } else {
                lastBackPressTime = System.currentTimeMillis();
                Toast.makeText(this, R.string.press_back_exit, Toast.LENGTH_SHORT).show();
            }
            return;
        }

        // 1. If sidebar overlay is NOT open, pressing BACK opens SmartTube Sidebar
        if (!isSidebarExpanded && !isAnySidebarItemFocused()) {
            expandSidebar();
            View activeNav = getActiveNavItem();
            if (activeNav != null) {
                activeNav.requestFocus();
                return;
            }
        }

        // 2. If sidebar IS open on a secondary section, pressing BACK collapses sidebar cleanly back to current shelf
        int homeTarget = KidsLockManager.isEnabled(this) ? SECTION_KIDS : SECTION_HOME;
        if (currentSection != homeTarget && (isSidebarExpanded || isAnySidebarItemFocused())) {
            collapseSidebar();
            focusPrimaryContentArea();
            return;
        }

        // 3. Double back in Home/Kids sidebar to exit cleanly
        if (System.currentTimeMillis() - lastBackPressTime < 2000) {
            super.onBackPressed();
        } else {
            lastBackPressTime = System.currentTimeMillis();
            Toast.makeText(this, R.string.press_back_exit, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        try {
            com.bumptech.glide.Glide.get(this).trimMemory(level);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        try {
            com.bumptech.glide.Glide.get(this).clearMemory();
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        SleepTimerManager.getInstance().removeListener(sleepTimerListener);
        YouTubeApi.getInstance().cancelCallsByTag(YouTubeApi.TAG_FEED_CALL);
        YouTubeApi.getInstance().cancelCallsByTag(YouTubeApi.TAG_CHANNEL_CALL);
        com.youtubetv.lite44.network.YouTubeOAuthManager.getInstance().cancelPolling();
        if (appUpdater != null) {
            appUpdater.shutdown();
            appUpdater = null;
        }
        ioExecutor.shutdown();
        dismissActiveDialog();
        mainHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void showTvLoginDialog() {
        final com.youtubetv.lite44.network.YouTubeOAuthManager oauth =
                com.youtubetv.lite44.network.YouTubeOAuthManager.getInstance();

        if (oauth.isLoggedIn()) {
            showManagedDialog(new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                    .setTitle("🔑 Tài khoản YouTube TV")
                    .setMessage(
                            "Đã liên kết tài khoản YouTube TV.\nCác luồng 480p / 720p / 1080p đang chạy qua phiên TVHTML5 xác thực.")
                    .setPositiveButton("Đóng", null)
                    .setNegativeButton("Đăng xuất", (d, w) -> {
                        oauth.logout();
                        updateTvAccountBadge();
                        Toast.makeText(this, "Đã đăng xuất tài khoản YouTube TV", Toast.LENGTH_SHORT).show();
                    })
                    .create());
            return;
        }

        final TextView tvContent = new TextView(this);
        int pad = dpToPx(20);
        tvContent.setPadding(pad, pad, pad, pad);
        tvContent.setTextColor(android.graphics.Color.WHITE);
        tvContent.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f);
        tvContent.setLineSpacing(6f, 1.0f);
        tvContent.setText("⏳ Đang kết nối Google để tạo mã kích hoạt 8 ký tự...");

        final AlertDialog loginDialog = new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("🔑 Đăng nhập YouTube TV")
                .setView(tvContent)
                .setNegativeButton("Đóng / Hủy", (d, w) -> oauth.cancelPolling())
                .setCancelable(true)
                .create();
        loginDialog.setOnDismissListener(d -> oauth.cancelPolling());
        showManagedDialog(loginDialog);

        oauth.requestDeviceCode(new com.youtubetv.lite44.network.YouTubeOAuthManager.DeviceCodeCallback() {
            @Override
            public void onCodeReceived(com.youtubetv.lite44.network.YouTubeOAuthManager.DeviceCodeInfo info) {
                if (isFinishing() || isDestroyed() || !loginDialog.isShowing()) return;
                tvContent.setTextColor(android.graphics.Color.parseColor("#00E5FF"));
                tvContent.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 18f);
                tvContent.setText(
                        "1. Mở điện thoại vào trang:\n"
                                + info.verificationUrl + "\n\n"
                                + "2. Nhập mã kích hoạt:\n\n"
                                + "      >>>  " + info.userCode + "  <<<\n\n"
                                + "3. Bấm Cho phép trên điện thoại (giữ nguyên màn hình này)...");

                oauth.startPollingForToken(info,
                        new com.youtubetv.lite44.network.YouTubeOAuthManager.LoginResultCallback() {
                            @Override
                            public void onLoggedIn() {
                                if (isFinishing() || isDestroyed()) return;
                                updateTvAccountBadge();
                                if (loginDialog.isShowing()) loginDialog.dismiss();
                                Toast.makeText(MainActivity.this,
                                        "✅ Đăng nhập YouTube TV thành công! Đã mở khóa 720p / 1080p.",
                                        Toast.LENGTH_LONG).show();
                            }

                            @Override
                            public void onError(String error) {
                                if (isFinishing() || isDestroyed() || !loginDialog.isShowing()) return;
                                tvContent.setTextColor(android.graphics.Color.parseColor("#FF6B6B"));
                                tvContent.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f);
                                tvContent.setText("❌ Lỗi xác nhận đăng nhập:\n\n" + error);
                            }
                        });
            }

            @Override
            public void onError(String error) {
                if (isFinishing() || isDestroyed() || !loginDialog.isShowing()) return;
                tvContent.setTextColor(android.graphics.Color.parseColor("#FF6B6B"));
                tvContent.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f);
                tvContent.setText("❌ Không lấy được mã đăng nhập:\n\n" + error);
            }
        });
    }
}
