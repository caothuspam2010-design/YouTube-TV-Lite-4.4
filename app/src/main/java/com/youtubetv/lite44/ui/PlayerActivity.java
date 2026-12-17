package com.youtubetv.lite44.ui;

import androidx.appcompat.app.AlertDialog;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import com.bumptech.glide.Glide;
import android.graphics.Color;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.DefaultLoadControl;
import com.google.android.exoplayer2.DefaultRenderersFactory;
import com.google.android.exoplayer2.ExoPlayer;
import com.google.android.exoplayer2.Format;
import com.google.android.exoplayer2.MediaItem;
import com.google.android.exoplayer2.PlaybackException;
import com.google.android.exoplayer2.PlaybackParameters;
import com.google.android.exoplayer2.Player;
import com.google.android.exoplayer2.RenderersFactory;
import com.google.android.exoplayer2.audio.AudioAttributes;
import com.google.android.exoplayer2.extractor.DefaultExtractorsFactory;
import com.google.android.exoplayer2.extractor.mp4.FragmentedMp4Extractor;
import com.google.android.exoplayer2.source.MediaSource;
import com.google.android.exoplayer2.source.MergingMediaSource;
import com.google.android.exoplayer2.source.ProgressiveMediaSource;
import com.google.android.exoplayer2.source.SingleSampleMediaSource;
import com.google.android.exoplayer2.source.dash.DashMediaSource;
import com.google.android.exoplayer2.source.dash.manifest.AdaptationSet;
import com.google.android.exoplayer2.source.dash.manifest.DashManifest;
import com.google.android.exoplayer2.source.dash.manifest.Descriptor;
import com.google.android.exoplayer2.source.dash.manifest.Period;
import com.google.android.exoplayer2.source.dash.manifest.Representation;
import com.google.android.exoplayer2.source.hls.HlsMediaSource;
import com.google.android.exoplayer2.trackselection.DefaultTrackSelector;
import com.google.android.exoplayer2.ui.AspectRatioFrameLayout;
import com.google.android.exoplayer2.ui.CaptionStyleCompat;
import com.google.android.exoplayer2.ui.PlayerView;
import com.google.android.exoplayer2.ui.SubtitleView;
import com.google.android.exoplayer2.upstream.DataSource;
import com.google.android.exoplayer2.upstream.DefaultBandwidthMeter;
import com.google.android.exoplayer2.upstream.DefaultDataSource;
import com.google.android.exoplayer2.upstream.DefaultHttpDataSource;
import com.google.android.exoplayer2.upstream.HttpDataSource;
import com.google.android.exoplayer2.util.MimeTypes;
import com.youtubetv.lite44.R;
import com.youtubetv.lite44.adapter.SmartTubeCardAdapter;
import com.youtubetv.lite44.adapter.VideoGridAdapter;
import com.youtubetv.lite44.db.HistoryDbHelper;
import com.youtubetv.lite44.model.CaptionTrack;
import com.youtubetv.lite44.model.CommentItem;
import com.youtubetv.lite44.model.NextVideoResult;
import com.youtubetv.lite44.model.SponsorSegment;
import com.youtubetv.lite44.model.StreamOption;
import com.youtubetv.lite44.model.VideoChapter;
import com.youtubetv.lite44.network.OkHttpMediaDataSource;
import com.youtubetv.lite44.model.VideoItem;
import com.youtubetv.lite44.network.SponsorBlockClient;
import com.youtubetv.lite44.network.YouTubeApi;
import com.youtubetv.lite44.network.YouTubeChunkedDataSource;
import com.youtubetv.lite44.player.ChapterController;
import com.youtubetv.lite44.player.KitKatRenderersFactory;
import com.youtubetv.lite44.player.PlayerTouchMath;
import com.youtubetv.lite44.player.SponsorSkipController;
import com.youtubetv.lite44.player.StreamRecoveryManager;
import com.youtubetv.lite44.util.AppErrorLogger;
import com.youtubetv.lite44.util.DeviceUtils;
import com.youtubetv.lite44.util.SleepTimerManager;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.Formatter;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class PlayerActivity extends AppCompatActivity {
    public static final String EXTRA_AUDIO_ONLY = "extra_audio_only";
    private static final String TAG = "PlayerActivity";
    private static final int HIDE_CONTROLS_DELAY_MS = 6000;
    private static final String PREFS_NAME = "youtube_tv_lite_prefs";
    private static final String KEY_AUTOPLAY = "pref_autoplay";
    private static final String KEY_PREFERRED_QUALITY = "pref_quality";
    private static final String KEY_AUTO_ABR = "pref_auto_abr";
    private static final String KEY_PREFERRED_CODEC = "pref_codec"; // "AUTO", "H264", "VP9"
    private static final String KEY_ULTRA_LITE = "pref_ultra_lite";
    private static final String KEY_CAPTION_LANG = "pref_caption_lang";
    private static final String KEY_CAPTION_SIZE_SP = "pref_caption_size_sp";
    private static final long ABR_COOLDOWN_MS = 12000; // 12 seconds cooldown between automatic switches
    private static final int[] CAPTION_FONT_SIZES_SP = { 16, 22, 28, 34 };
    private static final String[] CAPTION_FONT_SIZE_LABELS = { "Nhỏ (16sp)", "Vừa (22sp)", "Lớn (28sp)", "Rất lớn (34sp)" };
    private static final int[][] AUDIO_ONLY_DRIFT_OFFSETS_DP = {
            { 0, 0 }, { 26, -16 }, { -24, 18 }, { 20, 22 }, { -22, -18 }
    };

    private DefaultBandwidthMeter bandwidthMeter;
    private boolean isAutoAbrEnabled = true;
    private boolean isUltraLiteMode = true;
    private String preferredCodec = "AUTO";
    private long lastAbrSwitchTimeMs = 0;

    private PlayerView playerView;
    private View layoutHud;
    private ProgressBar pbBuffering;
    private ImageView ivPlayPauseIndicator;
    private TextView tvTouchFeedback;

    // Top & SmartTube HUD Header Views
    private TextView btnBackTop;
    private View layoutBottomSection;
    private View layoutTvHeaderMeta;
    private View layoutHudRow1;
    private View layoutHudRow2;
    private View layoutHudTeaser;
    private TextView tvPlayerTitle;
    private TextView tvPlayerChannel;
    private TextView tvHudChapterBadge;
    private TextView tvHudTechBadge;
    private TextView tvTopClock;
    private TextView tvLiveBadge;
    private TextView tvTeaserTitle;

    // Row 1 & Row 2 Icon Controls (ImageViews for SmartTube flat vector UI)
    private ImageView btnPrevVideo;
    private ImageView btnNextVideo;
    private ImageView btnAutoplayToggle;
    private ImageView btnPlaybackSpeed;
    private ImageView btnAspectRatio;
    private ImageView btnCenterSetting;
    private ImageView btnSearchInPlayer;

    private ImageView btnPlayPause;
    private ImageView ivHudChannelAvatar;
    private ImageView btnHudLike;
    private ImageView btnHudDislike;
    private ImageView btnSubtitles;
    private ImageView btnFavorite;
    private ImageView btnAudioOnly;
    private ImageView btnHudInfo;
    private ImageView btnTvErrorLog;
    private ImageView btnSleepTimer;
    private TextView tvSleepTimerBadge;
    private ImageView btnPhonePiP;
    private ImageView btnPhoneTouchLock;
    private View layoutUpNextOverlay;
    private ImageView ivUpNextThumb;
    private TextView tvUpNextCountdown;
    private TextView tvUpNextTitle;
    private TextView tvUpNextChannel;
    private TextView btnUpNextPlayNow;
    private TextView btnUpNextCancel;
    private View layoutAudioOnlyOverlay;
    private View layoutAudioOnlyContent;
    private TextView tvAudioOnlyClock;
    private TextView tvAudioOnlyTitle;
    private TextView tvAudioOnlyChannel;
    private View viewTouchLockShield;
    private TextView btnUnlockTouchOverlay;
    private boolean isLiked = false;
    private boolean isDisliked = false;
    private boolean isFavoriteSaved = false;
    private boolean isWatchLaterSaved = false;
    private boolean isAudioOnlyMode = false;
    private boolean isTouchLocked = false;
    private boolean isUpNextVisible = false;
    private boolean hasAppliedInitialResume = false;
    private VideoItem pendingUpNextVideo;
    private int upNextCountdownSec = 5;
    private int audioOnlyDriftIndex = 0;
    private boolean isSuggestionsExpanded = false;
    private final List<VideoItem> playbackHistoryStack = new ArrayList<>();
    private String enrichedViewCountText = "";
    private String enrichedPublishDate = "";
    private String enrichedTitle = "";
    private String enrichedChannel = "";
    private String enrichedChannelId = "";
    private String enrichedChannelAvatar = "";
    private String enrichedSubscriberCount = "";
    private String enrichedDescription = "";
    private String enrichedLikeCount = "";
    private String enrichedDislikeCount = "";
    private final ChapterController chapterController = new ChapterController();
    private final SponsorSkipController sponsorSkipController = new SponsorSkipController();
    private final List<CommentItem> topComments = new ArrayList<>();
    private long lastPositionSaveElapsedMs = 0L;
    private volatile long pendingInitialResumePosMs = 0L;
    private int videoLoadGeneration = 0;
    private AlertDialog activeDialog;
    private final ExecutorService dbExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "yt-player-db");
        t.setDaemon(true);
        return t;
    });

    private final List<CaptionTrack> captionTracks = new ArrayList<>();
    private int selectedCaptionIndex = -1; // -1 = OFF
    private boolean isAutoTranslateCaptionVi = false;
    private String attachedSubtitleKey = "";
    private int captionSizeSp = 24;
    private boolean isCurrentLive = false;

    // Debounced progressive D-Pad seek state (10s -> 30s -> 60s, single commit after 400ms)
    private int dpadSeekConsecutiveCount = 0;
    private int dpadSeekLastDirection = 0;
    private long dpadSeekLastPressElapsedMs = 0L;
    private long dpadSeekStartPosMs = 0L;
    private long dpadSeekPendingTargetMs = -1L;

    private final SleepTimerManager.Listener sleepTimerListener = new SleepTimerManager.Listener() {
        @Override
        public void onSleepTimerUpdated(boolean active, long remainingMs) {
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                updateSleepTimerUi(active, remainingMs);
            });
        }

        @Override
        public void onSleepTimerExpired() {
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(PlayerActivity.this, "⏰ Hẹn giờ tắt: Ứng dụng đang tự động tắt...", Toast.LENGTH_LONG)
                        .show();
                if (player != null) {
                    player.setVolume(0.0f);
                    player.stop();
                }
                finishAffinity();
            });
        }
    };

    // Timeline Views
    private TextView tvRemainingTime;
    private TextView tvCurrentTime;
    private TextView tvTimeSeparator;
    private TextView tvTotalDuration;
    private SeekBar seekBarTimeline;

    // Related Videos / SmartTube Dual-Layer Suggestions
    private View layoutRelatedSection;
    private TextView tvPlaylistRowTitle;
    private RecyclerView rvPlaylistVideos;
    private RecyclerView rvRelatedVideos;
    private SmartTubeCardAdapter playlistQueueAdapter;
    private SmartTubeCardAdapter relatedVideoAdapter;
    private final List<VideoItem> relatedVideosList = new ArrayList<>();

    // Adaptive Layout Views (Docked Portrait Player & Details via ConcatAdapter)
    private View layoutVideoContainer;
    private ImageView btnFullscreenToggle;
    private View layoutPortraitDetails;
    private View portraitHeaderView;
    private TextView tvPortraitTitle;
    private TextView tvPortraitMeta;
    private ImageView ivPortraitChannelAvatar;
    private TextView tvPortraitChannelName;
    private TextView tvPortraitChannelSubCount;
    private View layoutPortraitChannelRow;
    private TextView btnPortraitSubscribe;
    private TextView btnPortraitFavorite;
    private TextView btnPortraitWatchLater;
    private TextView btnPortraitAudioOnly;
    private TextView btnPortraitQuality;
    private TextView btnPortraitSpeed;
    private TextView btnPortraitSubtitles;
    private TextView btnPortraitChapters;
    private TextView btnPortraitComments;
    private TextView btnPortraitTimer;
    private TextView btnPortraitErrorLog;
    private boolean isSubscribed = false;
    private RecyclerView rvRelatedVideosPortrait;
    private VideoGridAdapter portraitRelatedAdapter;

    // ExoPlayer & State
    private ExoPlayer player;
    private DefaultTrackSelector trackSelector;
    private KitKatRenderersFactory renderersFactory;
    private OkHttpMediaDataSource.Factory okHttpDataSourceFactory;
    private DataSource.Factory dataSourceFactory;
    private VideoItem videoItem;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final StringBuilder formatBuilder = new StringBuilder();
    private final Formatter formatter = new Formatter(formatBuilder, Locale.getDefault());

    private final List<StreamOption> streamOptions = new ArrayList<>();
    private int currentQualityIndex = 0;
    private int consecutiveErrorCount = 0;
    private boolean forceMergingFallbackForCurrentOption = false;
    private boolean forceBypassHlsForCurrentOption = false;
    private boolean minimalHwRetriedForCurrentOption = false;
    private boolean softwareRetriedForCurrentOption = false;
    private boolean pendingSwRecoveryNotice = false;
    private int decoderAttemptGeneration = 0;
    private final Set<String> failedVideoCodecsForCurrentOption = new HashSet<>();
    private final List<String> fallbackDiagnosticReasons = new ArrayList<>();
    private String requestedQualityForCurrentVideo = "AUTO";
    private boolean qualityMismatchLoggedForCurrentSelection = false;
    private boolean isAutoplayEnabled = true;
    private String activeHlsManifestUrl;
    private boolean hasRefreshedUrlsForCurrentStall = false;
    private int http403RecoveryStage = 0;
    private final Set<String> http403TriedClients = new HashSet<>();
    private final List<String> http403TraceLines = new ArrayList<>();
    private boolean pendingHttp403RecoveryLog = false;
    private String activeStreamSourceClient = "";
    private AlertDialog qualityDialog;

    // Aspect Ratio Modes (Fit -> Zoom -> Fill)
    private int currentResizeModeIndex = 0;
    private static final int[] RESIZE_MODES = {
            AspectRatioFrameLayout.RESIZE_MODE_FIT,
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
            AspectRatioFrameLayout.RESIZE_MODE_FILL
    };
    private static final String[] RESIZE_MODE_NAMES = {
            "⛶ Chuẩn 16:9",
            "⛶ Cắt vừa (Zoom)",
            "⛶ Đầy màn hình"
    };

    // Playback Speed (0.75x, 1.0x, 1.25x, 1.5x, 2.0x)
    private int currentSpeedIndex = 1; // default index for 1.0x
    private static final float[] PLAYBACK_SPEEDS = { 0.75f, 1.0f, 1.25f, 1.5f, 2.0f };
    private static final String[] SPEED_LABELS = { "⚡ 0.75x", "⚡ 1.0x", "⚡ 1.25x", "⚡ 1.5x", "⚡ 2.0x" };

    private enum TouchGestureMode {
        NONE,
        SEEK,
        BRIGHTNESS,
        VOLUME
    }

    private AudioManager audioManager;
    private boolean isUserSeekingTimeline = false;
    private long pendingSeekHoldTargetMs = 0L;
    private long pendingSeekHoldUntilMs = 0L;
    private TouchGestureMode activeTouchGesture = TouchGestureMode.NONE;
    private float touchDownX;
    private float touchDownY;
    private long swipeSeekStartPosMs;
    private long swipeSeekDurationMs;
    private long pendingSwipeSeekTargetMs;
    private float swipeStartBrightness;
    private int swipeStartVolume;
    private int lastDoubleTapDirection = 0;
    private long accumulatedDoubleTapSeekMs = 0L;
    private long lastDoubleTapTimeMs = 0L;

    private final Runnable hideControlsRunnable = this::hideHud;
    private final Runnable hideTouchFeedbackRunnable = this::hideTouchFeedbackAnimated;
    private final Runnable hideUnlockPillRunnable = () -> {
        if (btnUnlockTouchOverlay != null && isTouchLocked) {
            btnUnlockTouchOverlay.setVisibility(View.GONE);
        }
    };
    private final Runnable releasePortraitLockRunnable = () -> {
        if (!DeviceUtils.isTv(this) && !isFinishing() && !isDestroyed()) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        }
    };
    private final Runnable commitDpadSeekRunnable = new Runnable() {
        @Override
        public void run() {
            long target = dpadSeekPendingTargetMs;
            dpadSeekPendingTargetMs = -1L;
            dpadSeekConsecutiveCount = 0;
            dpadSeekLastDirection = 0;
            if (target >= 0L && player != null && !isCurrentLive) {
                seekToPositionMs(target, false);
            }
            hideTouchFeedbackDelayed(450);
        }
    };
    private final Runnable upNextCountdownRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isUpNextVisible || pendingUpNextVideo == null || isFinishing() || isDestroyed()) {
                return;
            }
            upNextCountdownSec--;
            if (upNextCountdownSec <= 0) {
                VideoItem next = pendingUpNextVideo;
                cancelUpNextCountdown();
                playVideoItem(next);
            } else {
                if (tvUpNextCountdown != null) {
                    tvUpNextCountdown.setText("▶ TIẾP THEO • Tự động phát sau " + upNextCountdownSec + "s");
                }
                handler.postDelayed(this, 1000L);
            }
        }
    };
    private final Runnable audioOnlyDriftRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isAudioOnlyMode || isFinishing() || isDestroyed()) {
                return;
            }
            audioOnlyDriftIndex = (audioOnlyDriftIndex + 1) % AUDIO_ONLY_DRIFT_OFFSETS_DP.length;
            if (layoutAudioOnlyContent != null) {
                int dx = dpToPx(AUDIO_ONLY_DRIFT_OFFSETS_DP[audioOnlyDriftIndex][0]);
                int dy = dpToPx(AUDIO_ONLY_DRIFT_OFFSETS_DP[audioOnlyDriftIndex][1]);
                layoutAudioOnlyContent.animate().translationX(dx).translationY(dy).setDuration(900).start();
            }
            handler.postDelayed(this, 30_000L);
        }
    };

    private final Runnable updateProgressRunnable = new Runnable() {
        @Override
        public void run() {
            if (player != null && !isUserSeekingTimeline) {
                long pos = player.getCurrentPosition();
                long dur = getEffectiveDurationMs();
                if (SystemClock.elapsedRealtime() < pendingSeekHoldUntilMs) {
                    if (Math.abs(pos - pendingSeekHoldTargetMs) <= 1500L) {
                        pendingSeekHoldUntilMs = 0L;
                    } else {
                        pos = pendingSeekHoldTargetMs;
                    }
                }
                if (player.isPlaying() || SystemClock.elapsedRealtime() < pendingSeekHoldUntilMs) {
                    if (!isCurrentLive && player.isPlaying()) {
                        SponsorSegment skipSeg = sponsorSkipController.checkAndConsumeSkip(pos);
                        if (skipSeg != null) {
                            seekToPositionMs(skipSeg.endMs, false);
                            Toast.makeText(PlayerActivity.this,
                                    "⏭ SponsorBlock: Đã bỏ qua " + skipSeg.getVietnameseCategoryLabel(),
                                    Toast.LENGTH_SHORT).show();
                            pos = skipSeg.endMs;
                        }
                    }
                    updateActiveChapterBadge(pos);
                    updateTimeline(pos, dur);
                    if (!isCurrentLive && dur > 0
                            && SystemClock.elapsedRealtime() - lastPositionSaveElapsedMs >= 10000L) {
                        lastPositionSaveElapsedMs = SystemClock.elapsedRealtime();
                        saveCurrentPlaybackPositionAsync();
                    }
                }
            }
            handler.postDelayed(this, 1000);
        }
    };

    private final Runnable updateClockRunnable = new Runnable() {
        @Override
        public void run() {
            try {
                Date now = new Date();
                String timeStr = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(now);
                String dateStr = MainActivity.formatVietnameseDateHeader(now);
                if (tvTopClock != null) {
                    tvTopClock.setText(dateStr + " " + timeStr);
                }
                if (tvAudioOnlyClock != null) {
                    tvAudioOnlyClock.setText(timeStr);
                }
            } catch (Throwable ignored) {
            }
            handler.postDelayed(this, 30000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            // Android TV is locked to Landscape
            if (DeviceUtils.isTv(this)) {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
            }

            // Keep screen awake during video playback
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            setContentView(R.layout.activity_player);
            setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);

            videoItem = resolveVideoItemFromIntent(getIntent());
            if (videoItem == null || videoItem.getVideoId().isEmpty()) {
                Toast.makeText(this, "Không có thông tin video", Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
            boolean startAudioOnly = getIntent().getBooleanExtra(EXTRA_AUDIO_ONLY, false);

            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            isAutoplayEnabled = prefs.getBoolean(KEY_AUTOPLAY, true);
            isAutoAbrEnabled = prefs.getBoolean(KEY_AUTO_ABR, true);
            isUltraLiteMode = DeviceUtils.isUltraLiteModeEnabled(this);
            preferredCodec = prefs.getString(KEY_PREFERRED_CODEC, "AUTO");
            if ("VP9".equalsIgnoreCase(preferredCodec)
                    && (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP || !YouTubeApi.isHardwareVp9Supported())) {
                preferredCodec = "AUTO";
            }
            sponsorSkipController.setEnabled(prefs.getBoolean(SettingsActivity.KEY_SPONSORBLOCK, true));
            captionSizeSp = prefs.getInt(KEY_CAPTION_SIZE_SP, DeviceUtils.isTv(this) ? 28 : 22);
            YouTubeChunkedDataSource.setUltraLiteMode(isUltraLiteMode);

            initViews();
            applyOrientationLayout(DeviceUtils.isPortrait(this));
            setupPlayer();
            if (startAudioOnly) {
                setAudioOnlyMode(true);
            }
            SleepTimerManager.getInstance().addListener(sleepTimerListener);
            loadVideoStreams();
            loadRelatedVideos();
            recordWatchHistory();

            handler.post(updateClockRunnable);
        } catch (Throwable t) {
            Log.e(TAG, "Lỗi khởi động PlayerActivity", t);
            try {
                AppErrorLogger.getInstance(this).recordCrash("Lỗi khởi động PlayerActivity", Thread.currentThread(), t);
            } catch (Throwable ignored) {}
            Toast.makeText(this, "Lỗi mở video: " + t.getMessage(), Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        VideoItem incoming = resolveVideoItemFromIntent(intent);
        if (incoming != null && !incoming.getVideoId().isEmpty()) {
            playVideoItem(incoming);
            if (intent.getBooleanExtra(EXTRA_AUDIO_ONLY, false)) {
                setAudioOnlyMode(true);
            }
        }
    }

    private VideoItem resolveVideoItemFromIntent(Intent intent) {
        if (intent == null) return null;
        VideoItem extraItem = (VideoItem) intent.getSerializableExtra("video_item");
        if (extraItem != null && !extraItem.getVideoId().isEmpty()) {
            return extraItem;
        }
        Uri data = intent.getData();
        if (data != null) {
            String vid = PlayerTouchMath.extractYouTubeVideoId(data.toString());
            if (vid != null && !vid.isEmpty()) {
                return new VideoItem(
                        vid,
                        "Đang tải video YouTube...",
                        "https://i.ytimg.com/vi/" + vid + "/hqdefault.jpg",
                        "",
                        "",
                        "");
            }
        }
        return null;
    }

    private void initViews() {
        playerView = findViewById(R.id.playerView);
        layoutHud = findViewById(R.id.layoutHud);
        pbBuffering = findViewById(R.id.pbBuffering);
        ivPlayPauseIndicator = findViewById(R.id.ivPlayPauseIndicator);
        tvTouchFeedback = findViewById(R.id.tvTouchFeedback);
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);

        btnBackTop = findViewById(R.id.btnBackTop);
        layoutBottomSection = findViewById(R.id.layoutBottomSection);
        layoutTvHeaderMeta = findViewById(R.id.layoutTvHeaderMeta);
        layoutHudRow1 = findViewById(R.id.layoutHudRow1);
        layoutHudRow2 = findViewById(R.id.layoutHudRow2);
        layoutHudTeaser = findViewById(R.id.layoutHudTeaser);
        tvPlayerTitle = findViewById(R.id.tvPlayerTitle);
        tvPlayerChannel = findViewById(R.id.tvPlayerChannel);
        tvHudChapterBadge = findViewById(R.id.tvHudChapterBadge);
        tvHudTechBadge = findViewById(R.id.tvHudTechBadge);
        tvTopClock = findViewById(R.id.tvTopClock);
        tvLiveBadge = findViewById(R.id.tvLiveBadge);
        tvTeaserTitle = findViewById(R.id.tvTeaserTitle);

        // Row 1 Controls
        btnPrevVideo = findViewById(R.id.btnPrevVideo);
        btnNextVideo = findViewById(R.id.btnNextVideo);
        btnAutoplayToggle = findViewById(R.id.btnAutoplayToggle);
        btnPlaybackSpeed = findViewById(R.id.btnPlaybackSpeed);
        btnAspectRatio = findViewById(R.id.btnAspectRatio);
        btnCenterSetting = findViewById(R.id.btnCenterSetting);
        btnSearchInPlayer = findViewById(R.id.btnSearchInPlayer);

        // Row 2 Controls
        btnPlayPause = findViewById(R.id.btnPlayPause);
        ivHudChannelAvatar = findViewById(R.id.ivHudChannelAvatar);
        btnHudLike = findViewById(R.id.btnHudLike);
        btnHudDislike = findViewById(R.id.btnHudDislike);
        btnSubtitles = findViewById(R.id.btnSubtitles);
        btnFavorite = findViewById(R.id.btnFavorite);
        btnAudioOnly = findViewById(R.id.btnAudioOnly);
        btnHudInfo = findViewById(R.id.btnHudInfo);
        btnTvErrorLog = findViewById(R.id.btnTvErrorLog);
        btnSleepTimer = findViewById(R.id.btnSleepTimer);
        tvSleepTimerBadge = findViewById(R.id.tvSleepTimerBadge);
        btnPhonePiP = findViewById(R.id.btnPhonePiP);
        btnPhoneTouchLock = findViewById(R.id.btnPhoneTouchLock);

        // Overlays: Up-Next, Audio-Only, Touch Lock
        layoutUpNextOverlay = findViewById(R.id.layoutUpNextOverlay);
        ivUpNextThumb = findViewById(R.id.ivUpNextThumb);
        tvUpNextCountdown = findViewById(R.id.tvUpNextCountdown);
        tvUpNextTitle = findViewById(R.id.tvUpNextTitle);
        tvUpNextChannel = findViewById(R.id.tvUpNextChannel);
        btnUpNextPlayNow = findViewById(R.id.btnUpNextPlayNow);
        btnUpNextCancel = findViewById(R.id.btnUpNextCancel);
        layoutAudioOnlyOverlay = findViewById(R.id.layoutAudioOnlyOverlay);
        layoutAudioOnlyContent = findViewById(R.id.layoutAudioOnlyContent);
        tvAudioOnlyClock = findViewById(R.id.tvAudioOnlyClock);
        tvAudioOnlyTitle = findViewById(R.id.tvAudioOnlyTitle);
        tvAudioOnlyChannel = findViewById(R.id.tvAudioOnlyChannel);
        viewTouchLockShield = findViewById(R.id.viewTouchLockShield);
        btnUnlockTouchOverlay = findViewById(R.id.btnUnlockTouchOverlay);

        // Timeline Views
        tvRemainingTime = findViewById(R.id.tvRemainingTime);
        tvCurrentTime = findViewById(R.id.tvCurrentTime);
        tvTimeSeparator = findViewById(R.id.tvTimeSeparator);
        tvTotalDuration = findViewById(R.id.tvTotalDuration);
        seekBarTimeline = findViewById(R.id.seekBarTimeline);

        // SmartTube Dual-Row Drawer Views
        layoutRelatedSection = findViewById(R.id.layoutRelatedSection);
        tvPlaylistRowTitle = findViewById(R.id.tvPlaylistRowTitle);
        rvPlaylistVideos = findViewById(R.id.rvPlaylistVideos);
        rvRelatedVideos = findViewById(R.id.rvRelatedVideos);

        // Portrait & Adaptive Views (Single RecyclerView + ConcatAdapter for full View recycling)
        layoutVideoContainer = findViewById(R.id.layoutVideoContainer);
        btnFullscreenToggle = findViewById(R.id.btnFullscreenToggle);
        rvRelatedVideosPortrait = findViewById(R.id.rvRelatedVideosPortrait);
        layoutPortraitDetails = rvRelatedVideosPortrait;
        if (rvRelatedVideosPortrait != null) {
            // Set LayoutManager BEFORE inflating item_player_portrait_header with parent=rvRelatedVideosPortrait
            rvRelatedVideosPortrait
                    .setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false));
        }

        portraitHeaderView = LayoutInflater.from(this).inflate(
                R.layout.item_player_portrait_header, rvRelatedVideosPortrait, false);
        tvPortraitTitle = portraitHeaderView.findViewById(R.id.tvPortraitTitle);
        tvPortraitMeta = portraitHeaderView.findViewById(R.id.tvPortraitMeta);
        ivPortraitChannelAvatar = portraitHeaderView.findViewById(R.id.ivPortraitChannelAvatar);
        tvPortraitChannelName = portraitHeaderView.findViewById(R.id.tvPortraitChannelName);
        tvPortraitChannelSubCount = portraitHeaderView.findViewById(R.id.tvPortraitChannelSubCount);
        layoutPortraitChannelRow = portraitHeaderView.findViewById(R.id.layoutPortraitChannelRow);
        btnPortraitSubscribe = portraitHeaderView.findViewById(R.id.btnPortraitSubscribe);
        btnPortraitFavorite = portraitHeaderView.findViewById(R.id.btnPortraitFavorite);
        btnPortraitWatchLater = portraitHeaderView.findViewById(R.id.btnPortraitWatchLater);
        btnPortraitAudioOnly = portraitHeaderView.findViewById(R.id.btnPortraitAudioOnly);
        btnPortraitQuality = portraitHeaderView.findViewById(R.id.btnPortraitQuality);
        btnPortraitSpeed = portraitHeaderView.findViewById(R.id.btnPortraitSpeed);
        btnPortraitSubtitles = portraitHeaderView.findViewById(R.id.btnPortraitSubtitles);
        btnPortraitChapters = portraitHeaderView.findViewById(R.id.btnPortraitChapters);
        btnPortraitComments = portraitHeaderView.findViewById(R.id.btnPortraitComments);
        btnPortraitTimer = portraitHeaderView.findViewById(R.id.btnPortraitTimer);
        btnPortraitErrorLog = portraitHeaderView.findViewById(R.id.btnPortraitErrorLog);

        tvPlayerTitle.setText(videoItem.getTitle());
        updateTvHeaderMeta();
        loadHudChannelAvatar();
        bindPortraitDetails();
        updateAudioOnlyOverlayMeta();
        applySubtitleStyling();

        updateAutoplayUi();
        updateSpeedUi();
        updateAspectRatioUi();
        updateLikeDislikeUi();
        updateFavoriteUi();
        updateWatchLaterUi();
        updateAudioOnlyUi();
        updatePlayPauseUi(false);

        // Setup SmartTube Dual-Row Horizontal Suggestions (Image 2)
        if (rvPlaylistVideos != null) {
            rvPlaylistVideos.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
            playlistQueueAdapter = new SmartTubeCardAdapter(this::playVideoItem);
            rvPlaylistVideos.setAdapter(playlistQueueAdapter);
        }
        if (rvRelatedVideos != null) {
            rvRelatedVideos.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
            relatedVideoAdapter = new SmartTubeCardAdapter(this::playVideoItem);
            rvRelatedVideos.setAdapter(relatedVideoAdapter);
        }

        // Setup Related Videos vertical list with ConcatAdapter (zero NestedScrollView overhead)
        if (rvRelatedVideosPortrait != null) {
            portraitRelatedAdapter = new VideoGridAdapter(this::playVideoItem);
            portraitRelatedAdapter.setNavigationTargetIds(1, 0, 0);
            PortraitHeaderAdapter headerAdapter = new PortraitHeaderAdapter(portraitHeaderView);
            rvRelatedVideosPortrait.setAdapter(new ConcatAdapter(headerAdapter, portraitRelatedAdapter));
        }

        // Click listeners
        btnBackTop.setOnClickListener(v -> finish());
        if (btnAudioOnly != null) {
            btnAudioOnly.setOnClickListener(v -> toggleAudioOnlyMode());
        }
        btnCenterSetting.setOnClickListener(v -> showQualityDialog());

        if (btnPhonePiP != null) {
            btnPhonePiP.setVisibility(isPipSupported() ? View.VISIBLE : View.GONE);
            btnPhonePiP.setOnClickListener(v -> enterPipIfSupported());
        }
        if (btnPhoneTouchLock != null) {
            btnPhoneTouchLock.setVisibility(DeviceUtils.isTv(this) ? View.GONE : View.VISIBLE);
            btnPhoneTouchLock.setOnClickListener(v -> setTouchLocked(true));
        }
        if (viewTouchLockShield != null) {
            viewTouchLockShield.setOnClickListener(v -> showUnlockPillTemporarily());
        }
        if (btnUnlockTouchOverlay != null) {
            btnUnlockTouchOverlay.setOnClickListener(v -> setTouchLocked(false));
        }
        if (layoutAudioOnlyOverlay != null) {
            layoutAudioOnlyOverlay.setOnClickListener(v -> setAudioOnlyMode(false));
        }
        if (btnUpNextPlayNow != null) {
            btnUpNextPlayNow.setOnClickListener(v -> {
                VideoItem next = pendingUpNextVideo;
                cancelUpNextCountdown();
                if (next != null) {
                    playVideoItem(next);
                }
            });
            setupButtonFocusAnimation(btnUpNextPlayNow);
        }
        if (btnUpNextCancel != null) {
            btnUpNextCancel.setOnClickListener(v -> {
                cancelUpNextCountdown();
                showHud();
                if (btnPlayPause != null) btnPlayPause.requestFocus();
            });
            setupButtonFocusAnimation(btnUpNextCancel);
        }

        if (btnFullscreenToggle != null) {
            if (DeviceUtils.isTv(this)) {
                btnFullscreenToggle.setVisibility(View.GONE);
            } else {
                btnFullscreenToggle.setOnClickListener(v -> {
                    handler.removeCallbacks(releasePortraitLockRunnable);
                    if (DeviceUtils.isPortrait(this)) {
                        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                    } else {
                        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
                        handler.postDelayed(releasePortraitLockRunnable, 1500L);
                    }
                });
            }
        }

        if (btnPortraitFavorite != null) {
            btnPortraitFavorite.setOnClickListener(v -> toggleFavorite());
        }
        if (btnPortraitWatchLater != null) {
            btnPortraitWatchLater.setOnClickListener(v -> toggleWatchLater());
        }
        if (btnPortraitAudioOnly != null) {
            btnPortraitAudioOnly.setOnClickListener(v -> toggleAudioOnlyMode());
        }
        if (btnPortraitQuality != null) {
            btnPortraitQuality.setOnClickListener(v -> showQualityDialog());
        }
        if (btnPortraitSpeed != null) {
            btnPortraitSpeed.setOnClickListener(v -> togglePlaybackSpeed());
        }
        if (btnPortraitSubtitles != null) {
            btnPortraitSubtitles.setOnClickListener(v -> showSubtitlesDialog());
        }
        if (btnPortraitChapters != null) {
            btnPortraitChapters.setOnClickListener(v -> showChaptersDialog());
        }
        if (btnPortraitComments != null) {
            btnPortraitComments.setOnClickListener(v -> showDescriptionAndCommentsDialog());
        }
        if (tvHudChapterBadge != null) {
            tvHudChapterBadge.setOnClickListener(v -> showChaptersDialog());
            setupButtonFocusAnimation(tvHudChapterBadge);
        }
        if (layoutPortraitChannelRow != null) {
            layoutPortraitChannelRow.setOnClickListener(v -> openCurrentChannelPage());
        }
        if (btnPortraitTimer != null) {
            btnPortraitTimer.setOnClickListener(v -> showSleepTimerDialog());
        }
        if (btnPortraitSubscribe != null) {
            btnPortraitSubscribe.setOnClickListener(v -> toggleCurrentChannelSubscription());
        }
        if (btnPortraitErrorLog != null) {
            btnPortraitErrorLog.setOnClickListener(v -> {
                startActivity(new Intent(PlayerActivity.this, ErrorLogActivity.class));
            });
        }
        if (btnTvErrorLog != null) {
            btnTvErrorLog.setOnClickListener(v -> {
                startActivity(new Intent(PlayerActivity.this, ErrorLogActivity.class));
            });
            setupButtonFocusAnimation(btnTvErrorLog);
        }

        if (btnPrevVideo != null) {
            btnPrevVideo.setOnClickListener(v -> playPreviousVideo());
        }
        if (btnSearchInPlayer != null) {
            btnSearchInPlayer.setOnClickListener(v -> {
                startActivity(new Intent(PlayerActivity.this, SearchActivity.class));
            });
        }
        if (ivHudChannelAvatar != null) {
            ivHudChannelAvatar.setOnClickListener(v -> openCurrentChannelPage());
        }
        if (btnHudLike != null) {
            btnHudLike.setOnClickListener(v -> {
                isLiked = !isLiked;
                if (isLiked) {
                    isDisliked = false;
                }
                updateLikeDislikeUi();
                Toast.makeText(PlayerActivity.this,
                        isLiked ? "👍 Đã thích video" : "Đã bỏ thích video", Toast.LENGTH_SHORT).show();
                scheduleHideHud();
            });
        }
        if (btnHudDislike != null) {
            btnHudDislike.setOnClickListener(v -> {
                isDisliked = !isDisliked;
                if (isDisliked) {
                    isLiked = false;
                }
                updateLikeDislikeUi();
                Toast.makeText(PlayerActivity.this,
                        isDisliked ? "👎 Đã đánh dấu không thích" : "Đã bỏ đánh dấu", Toast.LENGTH_SHORT).show();
                scheduleHideHud();
            });
        }
        if (btnHudInfo != null) {
            btnHudInfo.setOnClickListener(v -> showVideoInfoDialog());
        }
        if (layoutHudTeaser != null) {
            layoutHudTeaser.setOnClickListener(v -> {
                if (!relatedVideosList.isEmpty()) {
                    setSuggestionsExpanded(true);
                    if (rvPlaylistVideos != null) {
                        rvPlaylistVideos.post(() -> focusFirstRecyclerChild(rvPlaylistVideos));
                    }
                    scheduleHideHud();
                }
            });
        }

        btnPlayPause.setOnClickListener(v -> togglePlayPause());
        btnFavorite.setOnClickListener(v -> toggleFavorite());
        btnNextVideo.setOnClickListener(v -> playNextVideo());
        btnSubtitles.setOnClickListener(v -> showSubtitlesDialog());
        btnSleepTimer.setOnClickListener(v -> showSleepTimerDialog());
        btnAutoplayToggle.setOnClickListener(v -> toggleAutoplay());
        btnAspectRatio.setOnClickListener(v -> toggleAspectRatio());
        btnPlaybackSpeed.setOnClickListener(v -> togglePlaybackSpeed());

        // TV Remote Focus animation
        setupButtonFocusAnimation(btnBackTop);
        setupButtonFocusAnimation(btnPrevVideo);
        setupButtonFocusAnimation(btnNextVideo);
        setupButtonFocusAnimation(btnAutoplayToggle);
        setupButtonFocusAnimation(btnPlaybackSpeed);
        setupButtonFocusAnimation(btnAspectRatio);
        setupButtonFocusAnimation(btnCenterSetting);
        setupButtonFocusAnimation(btnSearchInPlayer);
        setupButtonFocusAnimation(btnPlayPause);
        setupButtonFocusAnimation(ivHudChannelAvatar);
        setupButtonFocusAnimation(btnHudLike);
        setupButtonFocusAnimation(btnHudDislike);
        setupButtonFocusAnimation(btnSubtitles);
        setupButtonFocusAnimation(btnFavorite);
        setupButtonFocusAnimation(btnAudioOnly);
        setupButtonFocusAnimation(btnHudInfo);
        setupButtonFocusAnimation(btnSleepTimer);

        setupTimelineSeekBar();
        setupVideoTouchControls();
    }

    private void updateTvHeaderMeta() {
        if (tvPlayerChannel == null || videoItem == null) {
            return;
        }
        String channel = videoItem.getChannelTitle();
        String views = !enrichedViewCountText.isEmpty() ? enrichedViewCountText : videoItem.getViewCount();
        String pubDate = !enrichedPublishDate.isEmpty() ? enrichedPublishDate : videoItem.getPublishedTime();
        String metaLine = formatPlayerMetaLine(channel, views, pubDate);
        tvPlayerChannel.setText(metaLine.isEmpty() ? "YouTube Video" : metaLine);
    }

    private void loadHudChannelAvatar() {
        if (ivHudChannelAvatar == null || videoItem == null) {
            return;
        }
        String avatarUrl = videoItem.getChannelAvatarUrl();
        if (avatarUrl != null && !avatarUrl.isEmpty()) {
            try {
                Glide.with(this)
                        .asBitmap()
                        .load(avatarUrl)
                        .override(64, 64)
                        .circleCrop()
                        .placeholder(R.drawable.bg_channel_avatar_placeholder)
                        .error(R.drawable.bg_channel_avatar_placeholder)
                        .into(ivHudChannelAvatar);
            } catch (Throwable ignored) {
                ivHudChannelAvatar.setImageResource(R.drawable.bg_channel_avatar_placeholder);
            }
        } else {
            ivHudChannelAvatar.setImageResource(R.drawable.bg_channel_avatar_placeholder);
        }
    }

    private void updatePlayPauseUi(boolean isPlaying) {
        if (btnPlayPause != null) {
            btnPlayPause.setImageResource(isPlaying ? R.drawable.ic_st_pause : R.drawable.ic_st_play);
        }
    }

    private void updateLikeDislikeUi() {
        if (btnHudLike != null) {
            btnHudLike.setSelected(isLiked);
            btnHudLike.setColorFilter(isLiked
                    ? ContextCompat.getColor(this, R.color.st_hud_orange)
                    : Color.WHITE);
        }
        if (btnHudDislike != null) {
            btnHudDislike.setSelected(isDisliked);
            btnHudDislike.setColorFilter(isDisliked
                    ? ContextCompat.getColor(this, R.color.youtube_red)
                    : Color.WHITE);
        }
    }

    private void updateSpeedUi() {
        if (btnPlaybackSpeed != null) {
            boolean custom = Math.abs(PLAYBACK_SPEEDS[currentSpeedIndex] - 1.0f) > 0.01f;
            btnPlaybackSpeed.setSelected(custom);
            btnPlaybackSpeed.setColorFilter(custom
                    ? ContextCompat.getColor(this, R.color.tv_focus_cyan)
                    : Color.WHITE);
        }
    }

    private void updateAspectRatioUi() {
        if (btnAspectRatio != null) {
            boolean custom = currentResizeModeIndex != 0;
            btnAspectRatio.setSelected(custom);
            btnAspectRatio.setColorFilter(custom
                    ? ContextCompat.getColor(this, R.color.tv_focus_cyan)
                    : Color.WHITE);
        }
    }

    private void setSuggestionsExpanded(boolean expanded) {
        if (!DeviceUtils.isTv(this) && DeviceUtils.isPortrait(this)) {
            expanded = false;
        }
        if (expanded && relatedVideosList.isEmpty()) {
            expanded = false;
        }
        isSuggestionsExpanded = expanded;
        updateHudLayoutState();
    }

    private void updateHudLayoutState() {
        boolean isPhonePortrait = !DeviceUtils.isTv(this) && DeviceUtils.isPortrait(this);
        if (isPhonePortrait) {
            if (layoutTvHeaderMeta != null) layoutTvHeaderMeta.setVisibility(View.GONE);
            if (layoutHudRow1 != null) layoutHudRow1.setVisibility(View.GONE);
            if (layoutHudRow2 != null) layoutHudRow2.setVisibility(View.VISIBLE);
            if (layoutHudTeaser != null) layoutHudTeaser.setVisibility(View.GONE);
            if (layoutRelatedSection != null) layoutRelatedSection.setVisibility(View.GONE);
            if (layoutBottomSection != null) {
                layoutBottomSection.setBackgroundResource(R.drawable.bg_player_gradient_bottom);
            }
            if (ivHudChannelAvatar != null) ivHudChannelAvatar.setVisibility(View.GONE);
            if (btnHudLike != null) btnHudLike.setVisibility(View.GONE);
            if (btnHudDislike != null) btnHudDislike.setVisibility(View.GONE);
            if (btnSubtitles != null) btnSubtitles.setVisibility(View.GONE);
            if (btnFavorite != null) btnFavorite.setVisibility(View.GONE);
            if (btnAudioOnly != null) btnAudioOnly.setVisibility(View.GONE);
            if (btnHudInfo != null) btnHudInfo.setVisibility(View.GONE);
            if (btnTvErrorLog != null) btnTvErrorLog.setVisibility(View.GONE);
            if (btnSleepTimer != null) btnSleepTimer.setVisibility(View.GONE);
            if (tvSleepTimerBadge != null) tvSleepTimerBadge.setVisibility(View.GONE);
            if (tvRemainingTime != null) tvRemainingTime.setVisibility(View.GONE);
            return;
        }

        // TV & Phone Landscape: restore Row 2 icons
        if (layoutHudRow2 != null) layoutHudRow2.setVisibility(View.VISIBLE);
        if (ivHudChannelAvatar != null) ivHudChannelAvatar.setVisibility(View.VISIBLE);
        if (btnHudLike != null) btnHudLike.setVisibility(View.VISIBLE);
        if (btnHudDislike != null) btnHudDislike.setVisibility(View.VISIBLE);
        if (btnFavorite != null) btnFavorite.setVisibility(View.VISIBLE);
        if (btnAudioOnly != null) btnAudioOnly.setVisibility(View.VISIBLE);
        if (btnHudInfo != null) btnHudInfo.setVisibility(View.VISIBLE);
        if (btnTvErrorLog != null) btnTvErrorLog.setVisibility(View.VISIBLE);
        if (btnSleepTimer != null) btnSleepTimer.setVisibility(View.VISIBLE);
        if (tvSleepTimerBadge != null) {
            boolean timerActive = SleepTimerManager.getInstance().isActive();
            tvSleepTimerBadge.setVisibility(timerActive ? View.VISIBLE : View.GONE);
            if (timerActive) {
                tvSleepTimerBadge.setText(SleepTimerManager.getInstance().formatRemainingShort());
            }
        }
        if (tvRemainingTime != null) {
            tvRemainingTime.setVisibility(isCurrentLive ? View.GONE : View.VISIBLE);
        }
        updateSubtitlesButtonUi();

        boolean showExpanded = isSuggestionsExpanded && !relatedVideosList.isEmpty();
        if (showExpanded) {
            if (layoutBottomSection != null) {
                layoutBottomSection.setBackgroundColor(0xEB0A0C12);
            }
            if (layoutTvHeaderMeta != null) layoutTvHeaderMeta.setVisibility(View.GONE);
            if (layoutHudRow1 != null) layoutHudRow1.setVisibility(View.GONE);
            if (layoutHudTeaser != null) layoutHudTeaser.setVisibility(View.GONE);
            if (layoutRelatedSection != null) {
                ViewGroup.LayoutParams lp = layoutRelatedSection.getLayoutParams();
                if (lp != null) {
                    int screenH = getResources().getDisplayMetrics().heightPixels;
                    int maxDrawerH = Math.round(screenH * 0.58f);
                    if (maxDrawerH < dpToPx(220)) {
                        maxDrawerH = dpToPx(220);
                    }
                    lp.height = maxDrawerH;
                    layoutRelatedSection.setLayoutParams(lp);
                }
                layoutRelatedSection.setVisibility(View.VISIBLE);
                if (layoutRelatedSection instanceof android.widget.ScrollView) {
                    ((android.widget.ScrollView) layoutRelatedSection).scrollTo(0, 0);
                }
            }
        } else {
            if (layoutBottomSection != null) {
                layoutBottomSection.setBackgroundResource(R.drawable.bg_player_gradient_bottom);
            }
            if (layoutTvHeaderMeta != null) layoutTvHeaderMeta.setVisibility(View.VISIBLE);
            if (layoutHudRow1 != null) layoutHudRow1.setVisibility(View.VISIBLE);
            if (layoutHudTeaser != null) {
                layoutHudTeaser.setVisibility(!relatedVideosList.isEmpty() ? View.VISIBLE : View.GONE);
            }
            if (layoutRelatedSection != null) layoutRelatedSection.setVisibility(View.GONE);
        }
    }

    private void focusFirstRecyclerChild(RecyclerView rv) {
        if (rv == null) return;
        rv.requestFocus();
        rv.post(() -> {
            RecyclerView.ViewHolder vh = rv.findViewHolderForAdapterPosition(0);
            if (vh != null && vh.itemView != null) {
                vh.itemView.requestFocus();
            } else if (rv.getChildCount() > 0) {
                rv.getChildAt(0).requestFocus();
            }
        });
    }

    private void updateActiveChapterBadge(long positionMs) {
        if (tvHudChapterBadge == null) return;
        if (!chapterController.hasChapters()) {
            tvHudChapterBadge.setVisibility(View.GONE);
            return;
        }
        VideoChapter active = chapterController.getActiveChapter(positionMs);
        if (active != null && !active.title.isEmpty()) {
            tvHudChapterBadge.setText("📑 " + active.title);
            tvHudChapterBadge.setVisibility(View.VISIBLE);
        } else {
            tvHudChapterBadge.setVisibility(View.GONE);
        }
    }

    private void showChaptersDialog() {
        List<VideoChapter> list = chapterController.getChapters();
        if (list.isEmpty()) {
            Toast.makeText(this, "Video này không có mốc chương (Chapters)", Toast.LENGTH_SHORT).show();
            return;
        }
        long curPos = player != null ? Math.max(0L, player.getCurrentPosition()) : 0L;
        int activeIdx = chapterController.findActiveChapterIndex(curPos);
        String[] labels = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            VideoChapter c = list.get(i);
            labels[i] = stringForTime(c.startMs) + "  •  " + c.title + (i == activeIdx ? "  ✓" : "");
        }
        showManagedDialog(new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("📑 Chương video (Chapters)")
                .setSingleChoiceItems(labels, Math.max(0, activeIdx), (d, which) -> {
                    d.dismiss();
                    if (which >= 0 && which < list.size()) {
                        seekToPositionMs(list.get(which).startMs, true);
                    }
                    scheduleHideHud();
                })
                .setNegativeButton("Đóng", (d, w) -> d.dismiss())
                .create());
    }

    private void showDescriptionAndCommentsDialog() {
        StringBuilder sb = new StringBuilder();
        String title = tvPlayerTitle != null ? String.valueOf(tvPlayerTitle.getText()) : "";
        sb.append(title).append("\n");
        if (!enrichedLikeCount.isEmpty() || !enrichedDislikeCount.isEmpty()) {
            sb.append("👍 ").append(enrichedLikeCount.isEmpty() ? "--" : enrichedLikeCount);
            if (!enrichedDislikeCount.isEmpty()) {
                sb.append("   •   👎 ").append(enrichedDislikeCount);
            }
            sb.append("\n");
        }
        if (!enrichedDescription.isEmpty()) {
            sb.append("\n── MÔ TẢ VIDEO ──\n");
            sb.append(enrichedDescription.length() > 1600
                    ? enrichedDescription.substring(0, 1600) + "..."
                    : enrichedDescription);
            sb.append("\n");
        }
        if (!topComments.isEmpty()) {
            sb.append("\n── BÌNH LUẬN NỔI BẬT ──\n");
            int max = Math.min(8, topComments.size());
            for (int i = 0; i < max; i++) {
                CommentItem c = topComments.get(i);
                sb.append("\n• ").append(c.author);
                if (!c.publishedTime.isEmpty()) sb.append(" (").append(c.publishedTime).append(")");
                if (!c.likeCount.isEmpty()) sb.append("  👍 ").append(c.likeCount);
                sb.append("\n  ").append(c.text).append("\n");
            }
        } else if (enrichedDescription.isEmpty()) {
            sb.append("\nChưa có mô tả hoặc bình luận cho video này.");
        }

        ScrollView scrollView = new ScrollView(this);
        scrollView.setFocusable(true);
        scrollView.setFocusableInTouchMode(true);
        TextView tv = new TextView(this);
        int pad = dpToPx(16);
        tv.setPadding(pad, pad, pad, pad);
        tv.setTextColor(Color.parseColor("#EAECEF"));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tv.setLineSpacing(4f, 1.0f);
        tv.setText(sb.toString());
        scrollView.addView(tv);

        showManagedDialog(new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("📝 Mô tả & Bình luận")
                .setView(scrollView)
                .setPositiveButton("Đóng", (d, w) -> d.dismiss())
                .create());
    }

    private void openCurrentChannelPage() {
        String cid = !enrichedChannelId.isEmpty() ? enrichedChannelId
                : (videoItem != null ? videoItem.getChannelId() : "");
        String cTitle = !enrichedChannel.isEmpty() ? enrichedChannel
                : (videoItem != null ? videoItem.getChannelTitle() : "");
        String cAvatar = !enrichedChannelAvatar.isEmpty() ? enrichedChannelAvatar
                : (videoItem != null ? videoItem.getChannelAvatarUrl() : "");
        if (cid.isEmpty() && cTitle.isEmpty()) {
            Toast.makeText(this, "Chưa có thông tin kênh của video này", Toast.LENGTH_SHORT).show();
            return;
        }
        ChannelActivity.start(this, cid, cTitle, cAvatar, enrichedSubscriberCount);
    }

    private void refreshChannelSubscriptionStateAsync() {
        final String cid = !enrichedChannelId.isEmpty() ? enrichedChannelId
                : (videoItem != null ? videoItem.getChannelId() : "");
        if (cid.isEmpty() || dbExecutor.isShutdown()) return;
        final int loadGen = videoLoadGeneration;
        dbExecutor.execute(() -> {
            final boolean sub = HistoryDbHelper.getInstance(PlayerActivity.this).isSubscribed(cid);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || loadGen != videoLoadGeneration) return;
                isSubscribed = sub;
                updateSubscribeUi();
            });
        });
    }

    private void toggleCurrentChannelSubscription() {
        final String cid = !enrichedChannelId.isEmpty() ? enrichedChannelId
                : (videoItem != null ? videoItem.getChannelId() : "");
        final String cTitle = !enrichedChannel.isEmpty() ? enrichedChannel
                : (videoItem != null ? videoItem.getChannelTitle() : "");
        final String cAvatar = !enrichedChannelAvatar.isEmpty() ? enrichedChannelAvatar
                : (videoItem != null ? videoItem.getChannelAvatarUrl() : "");
        if (cid.isEmpty()) {
            isSubscribed = !isSubscribed;
            updateSubscribeUi();
            Toast.makeText(this, isSubscribed ? "✓ Đã đăng ký kênh " + cTitle : "Đã hủy đăng ký kênh",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (dbExecutor.isShutdown()) return;
        final int loadGen = videoLoadGeneration;
        dbExecutor.execute(() -> {
            final boolean added = HistoryDbHelper.getInstance(PlayerActivity.this)
                    .toggleSubscription(cid, cTitle, cAvatar, enrichedSubscriberCount);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || loadGen != videoLoadGeneration) return;
                isSubscribed = added;
                updateSubscribeUi();
                Toast.makeText(PlayerActivity.this,
                        added ? "✓ Đã đăng ký kênh " + cTitle : "Đã hủy đăng ký kênh",
                        Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void showVideoInfoDialog() {
        String title = tvPlayerTitle != null ? String.valueOf(tvPlayerTitle.getText()) : "";
        String meta = tvPlayerChannel != null ? String.valueOf(tvPlayerChannel.getText()) : "";
        String streamInfo = "Chưa sẵn sàng";
        if (!streamOptions.isEmpty() && currentQualityIndex >= 0 && currentQualityIndex < streamOptions.size()) {
            StreamOption opt = streamOptions.get(currentQualityIndex);
            String client = detectClientTagFromUrl(opt.getVideoUrl());
            streamInfo = formatStreamTechBadge(opt)
                    + " • " + opt.getQualityLabel()
                    + " • itag " + opt.getItag()
                    + " • Nguồn: " + client;
        }
        StringBuilder msg = new StringBuilder();
        msg.append("Tiêu đề: ").append(title).append("\n\n");
        msg.append("Thông tin: ").append(meta);
        if (!enrichedLikeCount.isEmpty() || !enrichedDislikeCount.isEmpty()) {
            msg.append("\nĐánh giá: 👍 ").append(enrichedLikeCount.isEmpty() ? "--" : enrichedLikeCount);
            if (!enrichedDislikeCount.isEmpty()) {
                msg.append("  •  👎 ").append(enrichedDislikeCount);
            }
        }
        msg.append("\n\nLuồng phát: ").append(streamInfo);
        if (chapterController.hasChapters()) {
            msg.append("\nMốc chương: ").append(chapterController.getChapters().size()).append(" chương");
        }
        if (!sponsorSkipController.getSegments().isEmpty()) {
            msg.append("\nSponsorBlock: ").append(sponsorSkipController.getSegments().size()).append(" đoạn bỏ qua");
        }

        AlertDialog.Builder b = new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("ℹ Chi tiết video & luồng phát")
                .setMessage(msg.toString())
                .setPositiveButton("Đóng", (d, w) -> d.dismiss())
                .setNegativeButton("📝 Mô tả & Bình luận", (d, w) -> showDescriptionAndCommentsDialog());
        if (chapterController.hasChapters()) {
            b.setNeutralButton("📑 Chương (" + chapterController.getChapters().size() + ")", (d, w) -> showChaptersDialog());
        } else {
            b.setNeutralButton("📺 Xem kênh", (d, w) -> openCurrentChannelPage());
        }
        showManagedDialog(b.create());
    }

    private void showManagedDialog(AlertDialog dialog) {
        if (isFinishing() || isDestroyed() || dialog == null) {
            return;
        }
        if (activeDialog != null && activeDialog.isShowing()) {
            try {
                activeDialog.dismiss();
            } catch (Throwable ignored) {}
        }
        activeDialog = dialog;
        dialog.show();
    }

    private void saveCurrentPlaybackPositionAsync() {
        if (player == null || videoItem == null || isCurrentLive) {
            return;
        }
        final String vid = videoItem.getVideoId();
        if (vid == null || vid.isEmpty()) {
            return;
        }
        final long pos = Math.max(0L, player.getCurrentPosition());
        final long dur = getEffectiveDurationMs();
        if (!dbExecutor.isShutdown()) {
            dbExecutor.execute(() -> {
                try {
                    HistoryDbHelper.getInstance(PlayerActivity.this).savePlaybackPosition(vid, pos, dur);
                } catch (Throwable ignored) {
                }
            });
        }
    }

    private void loadWatchProgressForPlayerAdaptersAsync() {
        if (dbExecutor.isShutdown()) return;
        dbExecutor.execute(() -> {
            try {
                final java.util.Map<String, Integer> map = HistoryDbHelper.getInstance(PlayerActivity.this)
                        .getRecentWatchProgressMap();
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (playlistQueueAdapter != null) {
                        playlistQueueAdapter.setWatchProgressMap(map);
                        playlistQueueAdapter.notifyDataSetChanged();
                    }
                    if (relatedVideoAdapter != null) {
                        relatedVideoAdapter.setWatchProgressMap(map);
                        relatedVideoAdapter.notifyDataSetChanged();
                    }
                    if (portraitRelatedAdapter != null) {
                        portraitRelatedAdapter.setWatchProgressMap(map);
                        portraitRelatedAdapter.notifyDataSetChanged();
                    }
                });
            } catch (Throwable ignored) {
            }
        });
    }

    private void updateFavoriteUi() {
        if (btnFavorite == null || videoItem == null || dbExecutor.isShutdown())
            return;
        final String targetVid = videoItem.getVideoId();
        final int loadGen = videoLoadGeneration;
        dbExecutor.execute(() -> {
            try {
                final boolean isFav = HistoryDbHelper.getInstance(PlayerActivity.this)
                        .isFavorite(targetVid);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || loadGen != videoLoadGeneration) return;
                    isFavoriteSaved = isFav;
                    btnFavorite.setSelected(isFav);
                    btnFavorite.setColorFilter(isFav
                            ? ContextCompat.getColor(PlayerActivity.this, R.color.youtube_red)
                            : Color.WHITE);
                    if (btnPortraitFavorite != null) {
                        btnPortraitFavorite.setText(isFav ? "❤️ Đã thích" : "🤍 Yêu thích");
                        btnPortraitFavorite.setTextColor(ContextCompat.getColor(
                                PlayerActivity.this, isFav ? R.color.youtube_red : R.color.text_white));
                    }
                });
            } catch (Throwable ignored) {
            }
        });
    }

    private void toggleFavorite() {
        if (videoItem == null || dbExecutor.isShutdown())
            return;
        final VideoItem targetItem = videoItem;
        final int loadGen = videoLoadGeneration;
        dbExecutor.execute(() -> {
            try {
                final boolean added = HistoryDbHelper.getInstance(PlayerActivity.this).toggleFavorite(targetItem);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || loadGen != videoLoadGeneration) return;
                    isFavoriteSaved = added;
                    if (btnFavorite != null) {
                        btnFavorite.setSelected(added);
                        btnFavorite.setColorFilter(added
                                ? ContextCompat.getColor(PlayerActivity.this, R.color.youtube_red)
                                : Color.WHITE);
                    }
                    if (btnPortraitFavorite != null) {
                        btnPortraitFavorite.setText(added ? "❤️ Đã thích" : "🤍 Yêu thích");
                        btnPortraitFavorite.setTextColor(ContextCompat.getColor(
                                PlayerActivity.this, added ? R.color.youtube_red : R.color.text_white));
                    }
                    Toast.makeText(PlayerActivity.this,
                            added ? "❤️ Đã thêm vào Video Yêu thích" : "🤍 Đã xóa khỏi Video Yêu thích",
                            Toast.LENGTH_SHORT).show();
                });
            } catch (Throwable t) {
                Log.e(TAG, "Error toggle favorite", t);
            }
        });
        scheduleHideHud();
    }

    private void updateSleepTimerUi(boolean active, long remainingMs) {
        String shortText = active ? SleepTimerManager.formatRemainingShort(remainingMs) : "";
        boolean showBadge = active && (DeviceUtils.isTv(this) || !DeviceUtils.isPortrait(this));
        if (tvSleepTimerBadge != null) {
            tvSleepTimerBadge.setVisibility(showBadge ? View.VISIBLE : View.GONE);
            if (showBadge) {
                tvSleepTimerBadge.setText(shortText);
            }
        }
        if (btnSleepTimer != null) {
            btnSleepTimer.setSelected(active);
            btnSleepTimer.setColorFilter(active
                    ? ContextCompat.getColor(this, R.color.tv_focus_cyan)
                    : Color.WHITE);
        }
        if (btnPortraitTimer != null) {
            btnPortraitTimer.setText(active ? "⏰ " + shortText : "⏰ Hẹn giờ");
            btnPortraitTimer.setTextColor(ContextCompat.getColor(this,
                    active ? R.color.tv_focus_cyan : R.color.text_white));
        }
    }

    private void showSleepTimerDialog() {
        final String[] options = {
                "Tắt hẹn giờ",
                "15 phút",
                "30 phút",
                "45 phút",
                "60 phút (1 giờ)",
                "90 phút (1.5 giờ)",
                "120 phút (2 giờ)"
        };
        final int[] minutes = { 0, 15, 30, 45, 60, 90, 120 };

        String title = SleepTimerManager.getInstance().isActive()
                ? "⏰ Hẹn giờ tắt (Còn " + SleepTimerManager.getInstance().formatRemainingShort() + ")"
                : "⏰ Hẹn giờ tắt ứng dụng";

        showManagedDialog(new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle(title)
                .setItems(options, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == 0) {
                        SleepTimerManager.getInstance().cancel();
                        Toast.makeText(PlayerActivity.this, "Đã tắt bộ hẹn giờ ngủ", Toast.LENGTH_SHORT).show();
                    } else {
                        int selectedMinutes = minutes[which];
                        SleepTimerManager.getInstance().startMinutes(selectedMinutes);
                        Toast.makeText(PlayerActivity.this,
                                "⏰ Sẽ tự động tắt ứng dụng sau " + selectedMinutes + " phút", Toast.LENGTH_LONG).show();
                    }
                    scheduleHideHud();
                })
                .setNegativeButton("Đóng", (dialog, which) -> dialog.dismiss())
                .create());
    }

    private void applySubtitleStyling() {
        if (playerView == null) return;
        SubtitleView subtitleView = playerView.getSubtitleView();
        if (subtitleView == null) return;
        CaptionStyleCompat style = new CaptionStyleCompat(
                Color.WHITE,
                0xB3000000,
                Color.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                Color.BLACK,
                null);
        subtitleView.setStyle(style);
        subtitleView.setApplyEmbeddedStyles(false);
        subtitleView.setApplyEmbeddedFontSizes(false);
        subtitleView.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, captionSizeSp);
    }

    private boolean hasNativeVietnameseCaption() {
        for (CaptionTrack t : captionTracks) {
            if (t != null && t.getLanguageCode().toLowerCase(Locale.US).startsWith("vi")) {
                return true;
            }
        }
        return false;
    }

    private void restoreSavedCaptionPreference() {
        selectedCaptionIndex = -1;
        isAutoTranslateCaptionVi = false;
        attachedSubtitleKey = "";
        if (captionTracks.isEmpty()) {
            return;
        }
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String savedLang = prefs.getString(KEY_CAPTION_LANG, "OFF");
        if (savedLang == null || savedLang.isEmpty() || "OFF".equalsIgnoreCase(savedLang)) {
            return;
        }
        if ("AUTO_VI".equalsIgnoreCase(savedLang)) {
            for (int i = 0; i < captionTracks.size(); i++) {
                if (captionTracks.get(i).getLanguageCode().toLowerCase(Locale.US).startsWith("vi")) {
                    selectedCaptionIndex = i;
                    isAutoTranslateCaptionVi = false;
                    return;
                }
            }
            selectedCaptionIndex = 0;
            isAutoTranslateCaptionVi = true;
            return;
        }
        String normSaved = savedLang.toLowerCase(Locale.US);
        for (int i = 0; i < captionTracks.size(); i++) {
            String code = captionTracks.get(i).getLanguageCode().toLowerCase(Locale.US);
            if (code.equals(normSaved) || code.startsWith(normSaved + "-") || normSaved.startsWith(code + "-")) {
                selectedCaptionIndex = i;
                isAutoTranslateCaptionVi = false;
                return;
            }
        }
    }

    private void showCaptionFontSizeDialog() {
        int currentIdx = 1;
        for (int i = 0; i < CAPTION_FONT_SIZES_SP.length; i++) {
            if (CAPTION_FONT_SIZES_SP[i] == captionSizeSp) {
                currentIdx = i;
                break;
            }
        }
        showManagedDialog(new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("🔤 Cỡ chữ phụ đề")
                .setSingleChoiceItems(CAPTION_FONT_SIZE_LABELS, currentIdx, (dialog, which) -> {
                    dialog.dismiss();
                    captionSizeSp = CAPTION_FONT_SIZES_SP[which];
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                            .putInt(KEY_CAPTION_SIZE_SP, captionSizeSp).apply();
                    applySubtitleStyling();
                    Toast.makeText(PlayerActivity.this, "Đã đổi cỡ chữ phụ đề: " + CAPTION_FONT_SIZE_LABELS[which],
                            Toast.LENGTH_SHORT).show();
                    scheduleHideHud();
                })
                .setNegativeButton("Đóng", (d, w) -> d.dismiss())
                .create());
    }

    private void showSubtitlesDialog() {
        if (captionTracks.isEmpty()) {
            Toast.makeText(this, "Video này không có phụ đề", Toast.LENGTH_SHORT).show();
            return;
        }

        final boolean offerAutoVi = !hasNativeVietnameseCaption();
        List<String> items = new ArrayList<>();
        items.add("Tắt phụ đề" + (selectedCaptionIndex == -1 ? "  ✓" : ""));
        if (offerAutoVi) {
            boolean isAutoViSel = selectedCaptionIndex >= 0 && isAutoTranslateCaptionVi;
            items.add("🌐 Dịch tự động sang Tiếng Việt (VI)" + (isAutoViSel ? "  ✓" : ""));
        }
        int trackOffset = offerAutoVi ? 2 : 1;
        for (int i = 0; i < captionTracks.size(); i++) {
            CaptionTrack track = captionTracks.get(i);
            boolean isSelected = (i == selectedCaptionIndex && !isAutoTranslateCaptionVi);
            items.add(track.getName() + " (" + track.getLanguageCode() + ")" + (isSelected ? "  ✓" : ""));
        }

        String[] itemArray = items.toArray(new String[0]);
        int checkedItem;
        if (selectedCaptionIndex == -1) {
            checkedItem = 0;
        } else if (offerAutoVi && isAutoTranslateCaptionVi) {
            checkedItem = 1;
        } else {
            checkedItem = selectedCaptionIndex + trackOffset;
        }

        showManagedDialog(new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("💬 Phụ đề (Subtitles / CC)")
                .setSingleChoiceItems(itemArray, checkedItem, (dialog, which) -> {
                    dialog.dismiss();
                    SharedPreferences.Editor editor = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit();
                    if (which == 0) {
                        selectedCaptionIndex = -1;
                        isAutoTranslateCaptionVi = false;
                        editor.putString(KEY_CAPTION_LANG, "OFF").apply();
                        setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true);
                        updateSubtitlesButtonUi();
                        Toast.makeText(this, "Đã tắt phụ đề", Toast.LENGTH_SHORT).show();
                        scheduleHideHud();
                        return;
                    }
                    int nextTrackIdx;
                    boolean nextAutoVi;
                    String label;
                    if (offerAutoVi && which == 1) {
                        nextTrackIdx = 0;
                        nextAutoVi = true;
                        label = "Dịch tự động Tiếng Việt";
                        editor.putString(KEY_CAPTION_LANG, "AUTO_VI").apply();
                    } else {
                        nextTrackIdx = which - trackOffset;
                        nextAutoVi = false;
                        CaptionTrack track = captionTracks.get(nextTrackIdx);
                        label = track.getName();
                        editor.putString(KEY_CAPTION_LANG, track.getLanguageCode()).apply();
                    }
                    selectedCaptionIndex = nextTrackIdx;
                    isAutoTranslateCaptionVi = nextAutoVi;
                    String desiredKey = nextTrackIdx + ":" + nextAutoVi;
                    updateSubtitlesButtonUi();
                    applySubtitleStyling();
                    Toast.makeText(this, "Đã bật phụ đề: " + label, Toast.LENGTH_SHORT).show();
                    if (desiredKey.equals(attachedSubtitleKey)) {
                        // Seamless toggle without tearing down ExoPlayer or rebuffering
                        setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false);
                    } else {
                        long currentPos = player != null ? Math.max(0, player.getCurrentPosition()) : 0;
                        playCurrentOption(currentPos);
                    }
                    scheduleHideHud();
                })
                .setNeutralButton("🔤 Cỡ chữ (" + captionSizeSp + "sp)", (dialog, which) -> showCaptionFontSizeDialog())
                .setNegativeButton("Đóng", (dialog, which) -> dialog.dismiss())
                .create());
    }

    private void updateSubtitlesButtonUi() {
        boolean hasCaptions = !captionTracks.isEmpty();
        boolean isPhonePortrait = !DeviceUtils.isTv(this) && DeviceUtils.isPortrait(this);
        int visibility = hasCaptions ? View.VISIBLE : View.GONE;
        boolean enabled = hasCaptions && selectedCaptionIndex >= 0 && selectedCaptionIndex < captionTracks.size();
        String code = enabled
                ? (isAutoTranslateCaptionVi ? "VI*" : captionTracks.get(selectedCaptionIndex).getLanguageCode().toUpperCase(Locale.getDefault()))
                : "";
        String label = enabled ? "💬 CC: " + code : "💬 Phụ đề";
        int portraitColor = ContextCompat.getColor(this, enabled ? R.color.tv_focus_cyan : R.color.text_white);

        if (btnSubtitles != null) {
            btnSubtitles.setVisibility(isPhonePortrait ? View.GONE : visibility);
            btnSubtitles.setSelected(enabled);
            btnSubtitles.setColorFilter(enabled
                    ? ContextCompat.getColor(this, R.color.tv_focus_cyan)
                    : Color.WHITE);
        }
        if (btnPortraitSubtitles != null) {
            btnPortraitSubtitles.setVisibility(visibility);
            btnPortraitSubtitles.setText(label);
            btnPortraitSubtitles.setTextColor(portraitColor);
        }
    }

    private void setTrackTypeDisabled(int trackType, boolean disabled) {
        if (trackSelector == null || player == null) {
            return;
        }
        try {
            DefaultTrackSelector.ParametersBuilder builder = trackSelector.buildUponParameters();
            int count = player.getRendererCount();
            for (int i = 0; i < count; i++) {
                if (player.getRendererType(i) == trackType) {
                    builder.setRendererDisabled(i, disabled);
                }
            }
            trackSelector.setParameters(builder);
        } catch (Throwable t) {
            Log.w(TAG, "setTrackTypeDisabled failed: " + t.getMessage());
        }
    }

    private void toggleAudioOnlyMode() {
        setAudioOnlyMode(!isAudioOnlyMode);
    }

    private void setAudioOnlyMode(boolean enabled) {
        isAudioOnlyMode = enabled;
        setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, enabled);
        updateAudioOnlyUi();
        updateAudioOnlyOverlayMeta();
        if (layoutAudioOnlyOverlay != null) {
            layoutAudioOnlyOverlay.setVisibility(enabled ? View.VISIBLE : View.GONE);
        }
        handler.removeCallbacks(audioOnlyDriftRunnable);
        if (enabled) {
            hideHudInternal(true);
            handler.postDelayed(audioOnlyDriftRunnable, 30_000L);
            Toast.makeText(this, "🎧 Chế độ Chỉ âm thanh — Bấm phím bất kỳ hoặc chạm để bật lại hình",
                    Toast.LENGTH_SHORT).show();
        } else {
            if (layoutAudioOnlyContent != null) {
                layoutAudioOnlyContent.animate().translationX(0).translationY(0).setDuration(200).start();
            }
            showHud();
            scheduleHideHud();
        }
    }

    private void updateAudioOnlyUi() {
        int activeColor = ContextCompat.getColor(this, R.color.tv_focus_cyan);
        if (btnAudioOnly != null) {
            btnAudioOnly.setSelected(isAudioOnlyMode);
            btnAudioOnly.setColorFilter(isAudioOnlyMode ? activeColor : Color.WHITE);
        }
        if (btnPortraitAudioOnly != null) {
            btnPortraitAudioOnly.setText(isAudioOnlyMode ? "🎧 Đang tắt hình" : "🎧 Chỉ âm thanh");
            btnPortraitAudioOnly.setTextColor(isAudioOnlyMode ? activeColor
                    : ContextCompat.getColor(this, R.color.text_white));
        }
    }

    private void updateAudioOnlyOverlayMeta() {
        if (videoItem == null) return;
        if (tvAudioOnlyTitle != null) {
            String t = !enrichedTitle.isEmpty() ? enrichedTitle : videoItem.getTitle();
            tvAudioOnlyTitle.setText(t);
        }
        if (tvAudioOnlyChannel != null) {
            String c = !enrichedChannel.isEmpty() ? enrichedChannel : videoItem.getChannelTitle();
            tvAudioOnlyChannel.setText(c);
        }
    }

    private void updateWatchLaterUi() {
        if (btnPortraitWatchLater == null || videoItem == null || dbExecutor.isShutdown()) return;
        final String targetVid = videoItem.getVideoId();
        final int loadGen = videoLoadGeneration;
        dbExecutor.execute(() -> {
            try {
                final boolean saved = HistoryDbHelper.getInstance(PlayerActivity.this).isWatchLater(targetVid);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || loadGen != videoLoadGeneration) return;
                    isWatchLaterSaved = saved;
                    if (btnPortraitWatchLater != null) {
                        btnPortraitWatchLater.setText(saved ? "✓ Đã lưu Xem sau" : "🕒 Xem sau");
                        btnPortraitWatchLater.setTextColor(ContextCompat.getColor(PlayerActivity.this,
                                saved ? R.color.tv_focus_cyan : R.color.text_white));
                    }
                });
            } catch (Throwable ignored) {
            }
        });
    }

    private void toggleWatchLater() {
        if (videoItem == null || dbExecutor.isShutdown()) return;
        final VideoItem target = videoItem;
        final int loadGen = videoLoadGeneration;
        dbExecutor.execute(() -> {
            try {
                final boolean added = HistoryDbHelper.getInstance(PlayerActivity.this).toggleWatchLater(target);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || loadGen != videoLoadGeneration) return;
                    isWatchLaterSaved = added;
                    if (btnPortraitWatchLater != null) {
                        btnPortraitWatchLater.setText(added ? "✓ Đã lưu Xem sau" : "🕒 Xem sau");
                        btnPortraitWatchLater.setTextColor(ContextCompat.getColor(PlayerActivity.this,
                                added ? R.color.tv_focus_cyan : R.color.text_white));
                    }
                    Toast.makeText(PlayerActivity.this,
                            added ? "🕒 Đã thêm vào danh sách Xem sau" : "Đã xóa khỏi danh sách Xem sau",
                            Toast.LENGTH_SHORT).show();
                });
            } catch (Throwable ignored) {
            }
        });
    }

    private void setTouchLocked(boolean locked) {
        isTouchLocked = locked;
        handler.removeCallbacks(hideUnlockPillRunnable);
        if (viewTouchLockShield != null) {
            viewTouchLockShield.setVisibility(locked ? View.VISIBLE : View.GONE);
        }
        if (locked) {
            hideHudInternal(true);
            showUnlockPillTemporarily();
        } else {
            if (btnUnlockTouchOverlay != null) {
                btnUnlockTouchOverlay.setVisibility(View.GONE);
            }
            showHud();
            scheduleHideHud();
        }
    }

    private void showUnlockPillTemporarily() {
        if (!isTouchLocked || btnUnlockTouchOverlay == null) return;
        btnUnlockTouchOverlay.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideUnlockPillRunnable);
        handler.postDelayed(hideUnlockPillRunnable, 3000L);
    }

    private void startUpNextCountdown(VideoItem nextItem) {
        if (nextItem == null || isFinishing() || isDestroyed()) return;
        if (isAudioOnlyMode) {
            // In Audio-Only mode, keep screen pitch black and move directly to next track
            Toast.makeText(this, "▶ Tiếp theo: " + nextItem.getTitle(), Toast.LENGTH_SHORT).show();
            playVideoItem(nextItem);
            return;
        }
        pendingUpNextVideo = nextItem;
        upNextCountdownSec = 5;
        isUpNextVisible = true;
        hideHudInternal(true);
        if (tvUpNextCountdown != null) {
            tvUpNextCountdown.setText("▶ TIẾP THEO • Tự động phát sau " + upNextCountdownSec + "s");
        }
        if (tvUpNextTitle != null) {
            tvUpNextTitle.setText(nextItem.getTitle());
        }
        if (tvUpNextChannel != null) {
            tvUpNextChannel.setText(nextItem.getChannelTitle());
        }
        if (ivUpNextThumb != null) {
            try {
                Glide.with(this)
                        .asBitmap()
                        .load(nextItem.getThumbnailUrl())
                        .override(224, 126)
                        .centerCrop()
                        .into(ivUpNextThumb);
            } catch (Throwable ignored) {
            }
        }
        if (layoutUpNextOverlay != null) {
            layoutUpNextOverlay.setVisibility(View.VISIBLE);
        }
        if (btnUpNextPlayNow != null) {
            btnUpNextPlayNow.requestFocus();
        }
        handler.removeCallbacks(upNextCountdownRunnable);
        handler.postDelayed(upNextCountdownRunnable, 1000L);
    }

    private void cancelUpNextCountdown() {
        isUpNextVisible = false;
        pendingUpNextVideo = null;
        handler.removeCallbacks(upNextCountdownRunnable);
        if (layoutUpNextOverlay != null) {
            layoutUpNextOverlay.setVisibility(View.GONE);
        }
    }

    private boolean isCurrentlyInPipMode() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode();
    }

    private boolean isPipSupported() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || DeviceUtils.isTv(this)) {
            return false;
        }
        try {
            return getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void enterPipIfSupported() {
        if (!isPipSupported() || isFinishing() || isDestroyed()) {
            return;
        }
        try {
            Api26PipHelper.enterPip(this);
        } catch (Throwable t) {
            Log.w(TAG, "enterPipIfSupported failed: " + t.getMessage());
        }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.O)
    private static final class Api26PipHelper {
        static void enterPip(AppCompatActivity activity) {
            android.app.PictureInPictureParams params = new android.app.PictureInPictureParams.Builder()
                    .setAspectRatio(new android.util.Rational(16, 9))
                    .build();
            activity.enterPictureInPictureMode(params);
        }
    }

    private static final class PortraitHeaderAdapter extends RecyclerView.Adapter<PortraitHeaderAdapter.VH> {
        private final View headerView;

        PortraitHeaderAdapter(View headerView) {
            this.headerView = headerView;
        }

        @Override
        public VH onCreateViewHolder(ViewGroup parent, int viewType) {
            ViewParent existingParent = headerView.getParent();
            if (existingParent instanceof ViewGroup) {
                ((ViewGroup) existingParent).removeView(headerView);
            }
            return new VH(headerView);
        }

        @Override
        public void onBindViewHolder(VH holder, int position) {
        }

        @Override
        public int getItemCount() {
            return 1;
        }

        static final class VH extends RecyclerView.ViewHolder {
            VH(View itemView) {
                super(itemView);
            }
        }
    }

    private void updateAutoplayUi() {
        if (btnAutoplayToggle != null) {
            btnAutoplayToggle.setSelected(isAutoplayEnabled);
            btnAutoplayToggle.setColorFilter(isAutoplayEnabled
                    ? ContextCompat.getColor(this, R.color.st_hud_orange)
                    : Color.parseColor("#B0B5C2"));
        }
    }

    private void toggleAutoplay() {
        isAutoplayEnabled = !isAutoplayEnabled;
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        prefs.edit().putBoolean(KEY_AUTOPLAY, isAutoplayEnabled).apply();
        updateAutoplayUi();
        Toast.makeText(this, isAutoplayEnabled ? "Đã BẬT tự động phát tiếp" : "Đã TẮT tự động phát tiếp",
                Toast.LENGTH_SHORT).show();
        scheduleHideHud();
    }

    private void toggleAspectRatio() {
        currentResizeModeIndex = (currentResizeModeIndex + 1) % RESIZE_MODES.length;
        playerView.setResizeMode(RESIZE_MODES[currentResizeModeIndex]);
        String modeName = RESIZE_MODE_NAMES[currentResizeModeIndex];
        updateAspectRatioUi();
        Toast.makeText(this, "Chế độ hiển thị: " + modeName, Toast.LENGTH_SHORT).show();
        scheduleHideHud();
    }

    private void togglePlaybackSpeed() {
        currentSpeedIndex = (currentSpeedIndex + 1) % PLAYBACK_SPEEDS.length;
        float speed = PLAYBACK_SPEEDS[currentSpeedIndex];
        if (player != null) {
            player.setPlaybackParameters(new PlaybackParameters(speed));
        }
        updateSpeedUi();
        if (btnPortraitSpeed != null) {
            btnPortraitSpeed.setText(SPEED_LABELS[currentSpeedIndex]);
        }
        Toast.makeText(this, "Tốc độ phát: " + SPEED_LABELS[currentSpeedIndex], Toast.LENGTH_SHORT).show();
        scheduleHideHud();
    }

    private void playPreviousVideo() {
        if (!playbackHistoryStack.isEmpty()) {
            VideoItem prevItem = playbackHistoryStack.remove(playbackHistoryStack.size() - 1);
            Toast.makeText(PlayerActivity.this, "⏮ Quay lại video trước", Toast.LENGTH_SHORT).show();
            playVideoItemInternal(prevItem, false);
        } else if (player != null && !isCurrentLive && player.getCurrentPosition() > 5000L) {
            seekToPositionMs(0L, true);
            Toast.makeText(PlayerActivity.this, "↺ Phát lại từ đầu", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(PlayerActivity.this, "Đây là video đầu tiên", Toast.LENGTH_SHORT).show();
        }
    }

    private void playNextVideo() {
        if (!relatedVideosList.isEmpty()) {
            VideoItem nextItem = relatedVideosList.get(0);
            Toast.makeText(PlayerActivity.this, "▶ Đang mở video tiếp theo", Toast.LENGTH_SHORT).show();
            playVideoItem(nextItem);
        } else {
            Toast.makeText(PlayerActivity.this, "Đang tải danh sách video tiếp theo...", Toast.LENGTH_SHORT).show();
        }
    }

    private void playVideoItem(VideoItem newVideo) {
        playVideoItemInternal(newVideo, true);
    }

    private void playVideoItemInternal(VideoItem newVideo, boolean pushCurrentToHistory) {
        if (newVideo == null)
            return;
        saveCurrentPlaybackPositionAsync();
        if (pushCurrentToHistory && this.videoItem != null
                && !this.videoItem.getVideoId().equals(newVideo.getVideoId())) {
            playbackHistoryStack.add(this.videoItem);
            if (playbackHistoryStack.size() > 20) {
                playbackHistoryStack.remove(0);
            }
        }
        isUserSeekingTimeline = false;
        pendingSeekHoldTargetMs = 0L;
        pendingSeekHoldUntilMs = 0L;
        pendingInitialResumePosMs = 0L;
        hasAppliedInitialResume = false;
        dpadSeekPendingTargetMs = -1L;
        dpadSeekConsecutiveCount = 0;
        dpadSeekLastDirection = 0;
        handler.removeCallbacks(commitDpadSeekRunnable);
        cancelUpNextCountdown();
        YouTubeApi.getInstance().cancelCallsByTag(YouTubeApi.TAG_RELATED_CALL);
        activeTouchGesture = TouchGestureMode.NONE;
        lastDoubleTapTimeMs = 0L;
        hideTouchFeedbackAnimated();
        this.videoItem = newVideo;
        this.videoLoadGeneration++;
        this.isCurrentLive = false;
        if (tvLiveBadge != null) {
            tvLiveBadge.setVisibility(View.GONE);
        }
        if (player != null) {
            try {
                player.stop();
                player.clearMediaItems();
            } catch (Throwable ignored) {}
        }
        this.selectedCaptionIndex = -1;
        this.isAutoTranslateCaptionVi = false;
        this.attachedSubtitleKey = "";
        this.captionTracks.clear();
        this.isLiked = false;
        this.isDisliked = false;
        this.isSubscribed = false;
        this.isSuggestionsExpanded = false;
        this.enrichedViewCountText = "";
        this.enrichedPublishDate = "";
        this.enrichedTitle = "";
        this.enrichedChannel = "";
        this.enrichedChannelId = newVideo.getChannelId();
        this.enrichedChannelAvatar = newVideo.getChannelAvatarUrl();
        this.enrichedSubscriberCount = "";
        this.enrichedDescription = "";
        this.enrichedLikeCount = "";
        this.enrichedDislikeCount = "";
        this.chapterController.clear();
        this.sponsorSkipController.reset();
        this.topComments.clear();
        if (tvHudChapterBadge != null) tvHudChapterBadge.setVisibility(View.GONE);
        if (btnPortraitChapters != null) btnPortraitChapters.setVisibility(View.GONE);
        decoderAttemptGeneration++;
        http403TriedClients.clear();
        http403TraceLines.clear();
        pendingHttp403RecoveryLog = false;
        activeStreamSourceClient = "";
        resetCodecPolicyAndRecreateIfNeeded(true);
        this.relatedVideosList.clear();
        if (playlistQueueAdapter != null) {
            playlistQueueAdapter.setHighlightedVideoId(newVideo.getVideoId());
            playlistQueueAdapter.setVideos(relatedVideosList);
        }
        if (relatedVideoAdapter != null) {
            relatedVideoAdapter.setVideos(relatedVideosList);
        }
        if (portraitRelatedAdapter != null) {
            portraitRelatedAdapter.setVideos(relatedVideosList);
        }
        updateSubtitlesButtonUi();
        updateLikeDislikeUi();
        tvPlayerTitle.setText(videoItem.getTitle());
        updateTvHeaderMeta();
        loadHudChannelAvatar();
        updateHudLayoutState();
        bindPortraitDetails();
        updateAudioOnlyOverlayMeta();

        updateFavoriteUi();
        updateWatchLaterUi();
        updatePortraitButtons();
        recordWatchHistory();
        loadVideoStreams();
        loadRelatedVideos();
    }

    private void setupButtonFocusAnimation(View view) {
        if (view == null)
            return;
        view.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                v.animate().scaleX(1.09f).scaleY(1.09f).setDuration(150).start();
                scheduleHideHud();
            } else {
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(150).start();
            }
        });
    }

    private void setupPlayer() {
        renderersFactory = new KitKatRenderersFactory(this);
        renderersFactory.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF);
        renderersFactory.setEnableDecoderFallback(true);
        renderersFactory.setAllowedVideoJoiningTimeMs(6000);
        applyDecoderPolicyToRenderersFactory();

        trackSelector = new DefaultTrackSelector(this);
        boolean allowVp9Hardware = "VP9".equalsIgnoreCase(preferredCodec)
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP
                && YouTubeApi.isHardwareVp9Supported();
        DefaultTrackSelector.ParametersBuilder tsBuilder = trackSelector.buildUponParameters()
                .clearViewportSizeConstraints()
                .setAllowVideoMixedMimeTypeAdaptiveness(false)
                .setAllowVideoNonSeamlessAdaptiveness(true)
                .setExceedVideoConstraintsIfNecessary(true)
                .setExceedRendererCapabilitiesIfNecessary(true);
        if (!allowVp9Hardware) {
            tsBuilder.setPreferredVideoMimeType(MimeTypes.VIDEO_H264);
        } else {
            tsBuilder.setPreferredVideoMimeType(MimeTypes.VIDEO_VP9);
        }
        trackSelector.setParameters(tsBuilder);

        // LoadControl calibrated for Android 4.4 KitKat Smart TVs & 512MB RAM TV Boxes:
        int targetBufferBytes = isUltraLiteMode ? 3 * 1024 * 1024 : 6 * 1024 * 1024;
        int minBufferMs = isUltraLiteMode ? 3500 : 5000;
        int maxBufferMs = isUltraLiteMode ? 9000 : 15000;
        int bufferForPlaybackMs = isUltraLiteMode ? 800 : 1000;
        int bufferForPlaybackAfterRebufferMs = isUltraLiteMode ? 1500 : 2000;

        DefaultLoadControl loadControl = new DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                        minBufferMs,
                        maxBufferMs,
                        bufferForPlaybackMs,
                        bufferForPlaybackAfterRebufferMs)
                .setTargetBufferBytes(targetBufferBytes)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build();

        player = new ExoPlayer.Builder(this, renderersFactory)
                .setTrackSelector(trackSelector)
                .setLoadControl(loadControl)
                .build();

        // Lock CPU & Wi-Fi so TV boxes never sleep or drop internet during playback
        player.setWakeMode(C.WAKE_MODE_NETWORK);
        player.setHandleAudioBecomingNoisy(true);
        playerView.setPlayer(player);
        playerView.setResizeMode(RESIZE_MODES[currentResizeModeIndex]);
        applySubtitleStyling();
        if (isAudioOnlyMode) {
            setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true);
        }

        // Configure audio attributes explicitly for TV media playback
        AudioAttributes audioAttributes = new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.CONTENT_TYPE_MOVIE)
                .build();
        player.setAudioAttributes(audioAttributes, true);
        player.setVolume(1.0f);
        if (currentSpeedIndex >= 0 && currentSpeedIndex < PLAYBACK_SPEEDS.length) {
            player.setPlaybackParameters(new PlaybackParameters(PLAYBACK_SPEEDS[currentSpeedIndex]));
        }

        if (dataSourceFactory == null) {
            // Initialize BandwidthMeter (8 Mbps initial estimate so 1080p HLS ~4.8 Mbps isn't capped to 720p at startup)
            bandwidthMeter = new DefaultBandwidthMeter.Builder(this)
                    .setInitialBitrateEstimate(8000000)
                    .build();

            // Dedicated uncached OkHttpClient for ExoPlayer video/audio media streaming
            okHttpDataSourceFactory = new OkHttpMediaDataSource.Factory(
                    YouTubeApi.getInstance().getMediaOkHttpClient(),
                    YouTubeApi.IOS_PRODUCER_USER_AGENT);
            okHttpDataSourceFactory.setTransferListener(bandwidthMeter);

            // Adaptive HTTP chunk sizing prevents KitKat memory spikes & CDN throttling on
            // HD/FHD
            YouTubeChunkedDataSource.Factory chunkedDataSourceFactory = new YouTubeChunkedDataSource.Factory(
                    okHttpDataSourceFactory, bandwidthMeter);

            // DefaultDataSource delegates http/https to YouTubeChunkedDataSource -> OkHttp
            dataSourceFactory = new DefaultDataSource.Factory(this, chunkedDataSourceFactory);
        }

        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (playbackState == Player.STATE_BUFFERING) {
                    pbBuffering.setVisibility(View.VISIBLE);
                } else {
                    pbBuffering.setVisibility(View.GONE);
                }

                if (playbackState == Player.STATE_READY) {
                    consecutiveErrorCount = 0; // Reset error counter on successful playback
                    hasRefreshedUrlsForCurrentStall = false;
                    http403RecoveryStage = 0;
                    StreamOption activeOpt = (!streamOptions.isEmpty()
                            && currentQualityIndex >= 0
                            && currentQualityIndex < streamOptions.size())
                                    ? streamOptions.get(currentQualityIndex)
                                    : null;
                    String qLabel = activeOpt != null ? activeOpt.getQualityLabel() : "";
                    String activeSrc = detectEffectiveClientName(
                            activeOpt, activeHlsManifestUrl, activeStreamSourceClient, forceBypassHlsForCurrentOption);
                    String activeCodec = renderersFactory != null ? renderersFactory.getLastVideoCodecName() : null;
                    Log.i(TAG, "Playback READY: " + qLabel
                            + " client=" + activeSrc
                            + " codec=" + activeCodec
                            + " minimal=" + minimalHwRetriedForCurrentOption
                            + " sw=" + softwareRetriedForCurrentOption);
                    if (pendingHttp403RecoveryLog) {
                        pendingHttp403RecoveryLog = false;
                        http403TraceLines.add("Playback READY: " + qLabel + " [" + activeSrc + "]");
                        AppErrorLogger.getInstance(PlayerActivity.this).recordQualityIssue(
                                "Phục hồi HTTP 403 -> " + qLabel + " [" + activeSrc + "]",
                                getSafeVideoTitle(),
                                getSafeVideoId(),
                                requestedQualityForCurrentVideo,
                                qLabel + " (" + activeSrc + ")",
                                joinDiagnosticsLines(http403TraceLines));
                    }
                    if (pendingSwRecoveryNotice) {
                        pendingSwRecoveryNotice = false;
                        Toast.makeText(PlayerActivity.this,
                                "⚙ Đã bật giải mã phần mềm cho " + qLabel,
                                Toast.LENGTH_SHORT).show();
                    }
                    if (!fallbackDiagnosticReasons.isEmpty()) {
                        Toast.makeText(PlayerActivity.this,
                                "Chuyển " + qLabel + " (" + joinDiagnostics(fallbackDiagnosticReasons) + ")",
                                Toast.LENGTH_LONG).show();
                        fallbackDiagnosticReasons.clear();
                    }
                    checkAndLogQualityMismatchOnReady(activeOpt, activeCodec);
                    updateQualityButtonsUi();
                    handler.removeCallbacks(updateProgressRunnable);
                    handler.post(updateProgressRunnable);
                    updateTimeline(player.getCurrentPosition(), player.getDuration());
                } else if (playbackState == Player.STATE_ENDED) {
                    if (isAutoplayEnabled && !relatedVideosList.isEmpty()) {
                        startUpNextCountdown(relatedVideosList.get(0));
                    } else {
                        showHud();
                        btnPlayPause.requestFocus();
                    }
                }
            }

            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                if (isPlaying) {
                    consecutiveErrorCount = 0;
                    updatePlayPauseUi(true);
                    scheduleHideHud();
                } else {
                    updatePlayPauseUi(false);
                    showHud();
                }
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                if (isFinishing() || isDestroyed() || player == null) {
                    return;
                }
                try {
                    int errorCode = error.errorCode;
                    String errCode = error.getErrorCodeName();
                    String errMsg = error.getMessage();
                    String failedCodec = renderersFactory != null ? renderersFactory.getLastVideoCodecName() : null;
                    String codecErrSummary = renderersFactory != null
                            ? renderersFactory.getLastCodecErrorSummary()
                            : null;
                    boolean codecErrObserved = renderersFactory != null
                            && renderersFactory.consumeVideoCodecErrorObserved();

                    Log.e(TAG, "ExoPlayer playback error [" + errorCode + "]: " + errCode
                            + " codec=" + failedCodec
                            + (codecErrSummary != null ? " detail=" + codecErrSummary : "")
                            + " - " + errMsg, error);
                    pbBuffering.setVisibility(View.GONE);

                    final long currentPos = player != null ? Math.max(0, player.getCurrentPosition()) : 0;
                    StreamOption currentOpt = (!streamOptions.isEmpty()
                            && currentQualityIndex >= 0
                            && currentQualityIndex < streamOptions.size())
                                    ? streamOptions.get(currentQualityIndex)
                                    : null;
                    String qLabel = currentOpt != null ? currentOpt.getQualityLabel() : "AUTO";

                    // 0. Adaptive/Progressive HLS failure: bypass HLS and retry SAME resolution via DASH/Merging/Progressive
                    boolean hasNonHlsFallback = currentOpt != null
                            && currentOpt.getVideoUrl() != null
                            && !currentOpt.getVideoUrl().trim().isEmpty()
                            && !currentOpt.getVideoUrl().contains(".m3u8")
                            && (currentOpt.isProgressive()
                                    || (currentOpt.getAudioUrl() != null && !currentOpt.getAudioUrl().trim().isEmpty()));

                    boolean isUsingHlsForVod = currentOpt != null
                            && !currentOpt.isLive()
                            && !forceBypassHlsForCurrentOption
                            && currentOpt.getItag() != 18
                            && currentOpt.getItag() != 36
                            && hasNonHlsFallback
                            && ((currentOpt.getHlsUrl() != null && !currentOpt.getHlsUrl().trim().isEmpty())
                                    || (activeHlsManifestUrl != null && !activeHlsManifestUrl.trim().isEmpty()));
                    if (isUsingHlsForVod) {
                        forceBypassHlsForCurrentOption = true;
                        final int gen = ++decoderAttemptGeneration;
                        Log.w(TAG, "HLS failed on " + qLabel + " (code=" + errorCode + "); bypassing HLS to DASH/Merging/Progressive");
                        handler.postDelayed(() -> {
                            if (!isFinishing() && player != null && gen == decoderAttemptGeneration) {
                                playCurrentOption(currentPos);
                            }
                        }, 150);
                        return;
                    }

                    // 1. Adaptive DASH container / manifest / 416 range error: switch same
                    // resolution to MergingMediaSource
                    boolean isDashAdaptive = currentOpt != null
                            && !currentOpt.isLive()
                            && !currentOpt.isProgressive()
                            && currentOpt.getAudioUrl() != null
                            && !currentOpt.getAudioUrl().trim().isEmpty();
                    boolean isManifestOrRangeError = errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
                            || errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED
                            || errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
                            || errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED
                            || errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE;
                    if (isDashAdaptive && isManifestOrRangeError && !forceMergingFallbackForCurrentOption) {
                        forceMergingFallbackForCurrentOption = true;
                        final int gen = ++decoderAttemptGeneration;
                        Log.w(TAG, "DASH parsing/range error on " + qLabel
                                + "; retrying same quality via MergingMediaSource");
                        handler.postDelayed(() -> {
                            if (!isFinishing() && player != null && gen == decoderAttemptGeneration) {
                                playCurrentOption(currentPos);
                            }
                        }, 150);
                        return;
                    }

                    // 2. MediaCodec / OMX decode error (including post-start render()
                    // IllegalStateException on KitKat):
                    // Escalate cleanly on the SAME resolution before stepping down quality:
                    // Pass A: HW with minimal MediaFormat (no max-input-size / frame-rate hints)
                    // Pass B: Blacklist failed HW codec & force software decoder
                    // (OMX.google.h264.decoder)
                    // Pass C: Step down resolution with concise diagnostic detail
                    if (isPlaybackCodecError(error, errorCode, codecErrObserved)) {
                        boolean lastWasSoftware = softwareRetriedForCurrentOption
                                || KitKatRenderersFactory.isSoftwareDecoderName(failedCodec);

                        if (!lastWasSoftware && !minimalHwRetriedForCurrentOption) {
                            minimalHwRetriedForCurrentOption = true;
                            Log.w(TAG, "KitKat HW codec failed on " + qLabel + " (" + failedCodec
                                    + ", code=" + errorCode + "); rebuilding player with minimal MediaFormat");
                            scheduleDecoderRebuildAndRetry(currentPos, 80);
                            return;
                        }

                        if (!lastWasSoftware && !softwareRetriedForCurrentOption) {
                            if (failedCodec != null && !failedCodec.trim().isEmpty()) {
                                failedVideoCodecsForCurrentOption.add(failedCodec.trim());
                            }
                            softwareRetriedForCurrentOption = true;
                            pendingSwRecoveryNotice = true;
                            Log.w(TAG, "KitKat HW minimal retry failed on " + qLabel + " (" + failedCodec
                                    + "); switching to software decoder OMX.google.h264.decoder");
                            AppErrorLogger.getInstance(PlayerActivity.this).recordQualityIssue(
                                    "Bộ giải mã phần cứng lỗi ở " + qLabel,
                                    getSafeVideoTitle(),
                                    getSafeVideoId(),
                                    requestedQualityForCurrentVideo,
                                    qLabel + " (Giải mã phần mềm)",
                                    formatDiagnosticReason(qLabel, errorCode, true, failedCodec, error)
                                            + (codecErrSummary != null ? " - " + codecErrSummary : ""));
                            scheduleDecoderRebuildAndRetry(currentPos, 80);
                            return;
                        }

                        pendingSwRecoveryNotice = false;
                        recordDiagnosticFailure(qLabel, errorCode, true, failedCodec, error, codecErrSummary);
                        fallbackToLowerQuality(currentPos);
                        return;
                    }

                    // 3. First transient non-HTTP network error: re-open stream at exact current
                    // position.
                    // HTTP status errors (e.g., 403 Forbidden) bypass same-URL retry and refresh
                    // URLs immediately.
                    if (consecutiveErrorCount < 1 && !hasHttpResponseStatusError(error)) {
                        consecutiveErrorCount++;
                        final int gen = ++decoderAttemptGeneration;
                        Log.d(TAG, "Auto-recovering network error at " + currentPos + "ms");
                        handler.postDelayed(() -> {
                            if (!isFinishing() && player != null && gen == decoderAttemptGeneration) {
                                playCurrentOption(currentPos);
                            }
                        }, 800);
                        return;
                    }

                    // 4. HTTP 403 recovery (v2.1.10): try ONLY remaining single clients cleanly
                    // (IOS_PRODUCER -> VISIONOS -> ANDROID_VR -> IOS -> Piped), verifying exact resolution before accepting.
                    int httpStatus = findHttpResponseStatusCode(error);
                    if (httpStatus == 403 && http403RecoveryStage < 5) {
                        consecutiveErrorCount = 0;
                        final String prevQualityLabel = currentOpt != null ? currentOpt.getQualityLabel() : "AUTO";
                        final String failedClient = detectEffectiveClientName(
                                currentOpt, activeHlsManifestUrl, activeStreamSourceClient, forceBypassHlsForCurrentOption);
                        if (!failedClient.isEmpty()) {
                            http403TriedClients.add(failedClient);
                        }
                        String traceEntry = "HTTP 403 sourceClient=" + (!failedClient.isEmpty() ? failedClient : "UNK")
                                + " (" + prevQualityLabel + " @ " + stringForTime(currentPos) + ")";
                        http403TraceLines.add(traceEntry);
                        Log.w(TAG, traceEntry);

                        List<String> recoveryQueue = buildRemaining403RecoveryClients(failedClient, http403TriedClients);
                        if (!recoveryQueue.isEmpty()) {
                            recoverHttp403NextClient(
                                    recoveryQueue, 0, prevQualityLabel, currentPos,
                                    qLabel, errorCode, failedCodec, error, errCode, null);
                            return;
                        }
                    }

                    if (!hasRefreshedUrlsForCurrentStall && httpStatus != 403) {
                        hasRefreshedUrlsForCurrentStall = true;
                        consecutiveErrorCount = 0;
                        final int gen = ++decoderAttemptGeneration;
                        final String prevQualityLabel = currentOpt != null ? currentOpt.getQualityLabel() : "AUTO";
                        if (httpStatus > 0) {
                            activeHlsManifestUrl = null;
                            YouTubeApi.getInstance().clearVisionOsVisitorData();
                            YouTubeApi.getInstance().clearCachedHlsUrl(videoItem.getVideoId());
                        }
                        YouTubeApi.getInstance().getVideoStreams(videoItem.getVideoId(),
                                new YouTubeApi.ApiCallback<YouTubeApi.StreamListResult>() {
                                    @Override
                                    public void onSuccess(YouTubeApi.StreamListResult result) {
                                        if (isFinishing() || isDestroyed() || player == null
                                                || gen != decoderAttemptGeneration)
                                            return;
                                        if (result != null && result.options != null && !result.options.isEmpty()) {
                                            streamOptions.clear();
                                            streamOptions.addAll(result.options);
                                            currentQualityIndex = pickBestStreamIndex(prevQualityLabel, preferredCodec,
                                                    false);
                                            resetCodecPolicyAndRecreateIfNeeded(false);
                                            consecutiveErrorCount = 0;
                                            playCurrentOption(currentPos);
                                        } else {
                                            recordDiagnosticFailure(qLabel, errorCode, false, failedCodec, error,
                                                    errCode);
                                            fallbackToLowerQuality(currentPos);
                                        }
                                    }

                                    @Override
                                    public void onError(String refreshError) {
                                        if (isFinishing() || isDestroyed() || player == null
                                                || gen != decoderAttemptGeneration) {
                                            return;
                                        }
                                        String proxyTag = qLabel + ":PROXY_ERR("
                                                + (refreshError != null ? refreshError : "fail") + ")";
                                        if (fallbackDiagnosticReasons.size() < 4
                                                && !fallbackDiagnosticReasons.contains(proxyTag)) {
                                            fallbackDiagnosticReasons.add(proxyTag);
                                        }
                                        fallbackToLowerQuality(currentPos);
                                    }
                                });
                        return;
                    }

                    // 5. Fallback to next lower quality so playback never stops
                    recordDiagnosticFailure(qLabel, errorCode, false, failedCodec, error, errCode);
                    fallbackToLowerQuality(currentPos);
                } catch (Throwable t) {
                    Log.e(TAG, "Error in onPlayerError handler", t);
                    AppErrorLogger.getInstance(PlayerActivity.this)
                            .recordCrash("Lỗi xử lý sự cố phát video", Thread.currentThread(), t);
                }
            }
        });
    }

    public static boolean isPlaybackCodecError(
            PlaybackException error, int errorCode, boolean codecErrObserved) {
        return StreamRecoveryManager.isPlaybackCodecError(error, errorCode, codecErrObserved);
    }

    public static int findHttpResponseStatusCode(Throwable throwable) {
        return StreamRecoveryManager.findHttpResponseStatusCode(throwable);
    }

    public static boolean hasHttpResponseStatusError(Throwable throwable) {
        return StreamRecoveryManager.hasHttpResponseStatusError(throwable);
    }

    public static String detectClientTagFromUrl(String url) {
        return StreamRecoveryManager.detectClientTagFromUrl(url);
    }

    public static String formatDiagnosticReason(
            String qualityLabel,
            int errorCode,
            boolean isCodecError,
            String failedCodec,
            Throwable cause) {
        return StreamRecoveryManager.formatDiagnosticReason(qualityLabel, errorCode, isCodecError, failedCodec, cause, null);
    }

    public static String formatDiagnosticReason(
            String qualityLabel,
            int errorCode,
            boolean isCodecError,
            String failedCodec,
            Throwable cause,
            String streamUrl) {
        return StreamRecoveryManager.formatDiagnosticReason(qualityLabel, errorCode, isCodecError, failedCodec, cause, streamUrl);
    }

    private void resetCodecRecoveryForCurrentOption(boolean clearDiagnostics) {
        consecutiveErrorCount = 0;
        forceMergingFallbackForCurrentOption = false;
        forceBypassHlsForCurrentOption = false;
        minimalHwRetriedForCurrentOption = false;
        softwareRetriedForCurrentOption = false;
        pendingSwRecoveryNotice = false;
        failedVideoCodecsForCurrentOption.clear();
        if (clearDiagnostics) {
            fallbackDiagnosticReasons.clear();
        }
        applyDecoderPolicyToRenderersFactory();
    }

    private void applyDecoderPolicyToRenderersFactory() {
        if (renderersFactory == null) {
            return;
        }
        renderersFactory.resetAttemptDiagnostics();
        renderersFactory.setMinimalMediaFormatMode(minimalHwRetriedForCurrentOption);
        renderersFactory.setPreferSoftwareVideoDecoder(softwareRetriedForCurrentOption);
        renderersFactory.setBlacklistedVideoCodecs(failedVideoCodecsForCurrentOption);
    }

    private void releasePlayerInstance() {
        handler.removeCallbacks(updateProgressRunnable);
        if (player != null) {
            if (playerView != null) {
                playerView.setPlayer(null);
            }
            player.release();
            player = null;
        }
    }

    private void resetCodecPolicyAndRecreateIfNeeded(boolean clearDiagnostics) {
        boolean dirty = minimalHwRetriedForCurrentOption
                || softwareRetriedForCurrentOption
                || !failedVideoCodecsForCurrentOption.isEmpty();
        resetCodecRecoveryForCurrentOption(clearDiagnostics);
        if (dirty || player == null) {
            releasePlayerInstance();
            setupPlayer();
        }
    }

    private void scheduleDecoderRebuildAndRetry(long resumePosMs, int delayMs) {
        final int gen = ++decoderAttemptGeneration;
        releasePlayerInstance();
        setupPlayer();
        handler.postDelayed(() -> {
            if (!isFinishing() && player != null && gen == decoderAttemptGeneration) {
                playCurrentOption(resumePosMs);
            }
        }, delayMs);
    }

    public static List<String> buildRemaining403RecoveryClients(
            String failedClientRaw,
            Collection<String> alreadyTriedRaw) {
        return StreamRecoveryManager.buildRemaining403RecoveryClients(failedClientRaw, alreadyTriedRaw);
    }

    public static boolean hasMatchingResolutionOption(
            List<StreamOption> options,
            String targetQualityLabel,
            boolean requireH264) {
        return StreamRecoveryManager.hasMatchingResolutionOption(options, targetQualityLabel, requireH264);
    }

    private static int getMaxStreamHeight(List<StreamOption> options) {
        return StreamRecoveryManager.getMaxStreamHeight(options);
    }

    private static String detectEffectiveClientName(
            StreamOption opt,
            String fallbackHlsUrl,
            String apiSourceClient,
            boolean bypassHls) {
        return StreamRecoveryManager.detectEffectiveClientName(opt, fallbackHlsUrl, apiSourceClient, bypassHls);
    }

    private static String joinDiagnosticsLines(List<String> lines) {
        return StreamRecoveryManager.joinDiagnosticsLines(lines);
    }

    /**
     * Recover from media HTTP 403 (v2.1.8) by testing each candidate client in isolation
     * with NO hidden client chaining and verifying the target resolution before accepting.
     */
    private void recoverHttp403NextClient(
            final List<String> recoveryQueue,
            final int queueIndex,
            final String targetQuality,
            final long resumePositionMs,
            final String failedQuality,
            final int originalErrorCode,
            final String failedCodec,
            final Throwable originalError,
            final String errorCodeName,
            final YouTubeApi.StreamListResult bestLowerBackupResult) {
        if (isFinishing() || isDestroyed() || videoItem == null || player == null) {
            return;
        }
        if (recoveryQueue == null || queueIndex >= recoveryQueue.size()) {
            boolean oauthActive = com.youtubetv.lite44.network.YouTubeOAuthManager.getInstance().isLoggedIn();
            String traceJoined = joinDiagnosticsLines(http403TraceLines);
            String diagTag = failedQuality + "(oauth=" + oauthActive + "):403_ALL_FAILED["
                    + (traceJoined.replace('\n', ';')) + "]";
            if (fallbackDiagnosticReasons.size() < 4 && !fallbackDiagnosticReasons.contains(diagTag)) {
                fallbackDiagnosticReasons.add(diagTag);
            }

            if (bestLowerBackupResult != null && bestLowerBackupResult.options != null
                    && !bestLowerBackupResult.options.isEmpty()) {
                int backupH = getMaxStreamHeight(bestLowerBackupResult.options);
                String backupTarget = backupH > 0 ? (backupH + "p") : "480p";
                streamOptions.clear();
                streamOptions.addAll(bestLowerBackupResult.options);
                activeStreamSourceClient = bestLowerBackupResult.sourceClient;
                currentQualityIndex = pickBestStreamIndex(backupTarget, preferredCodec, false);
                resetCodecPolicyAndRecreateIfNeeded(false);
                forceBypassHlsForCurrentOption = true;
                pendingHttp403RecoveryLog = true;
                http403TraceLines.add("Fallback lower resolution (" + backupTarget + ") via "
                        + bestLowerBackupResult.sourceClient);
                playCurrentOption(resumePositionMs);
                return;
            }

            recordDiagnosticFailure(failedQuality, originalErrorCode, false, failedCodec,
                    originalError, traceJoined.isEmpty() ? errorCodeName : traceJoined);
            fallbackToLowerQuality(resumePositionMs);
            return;
        }

        final String clientName = recoveryQueue.get(queueIndex);
        http403RecoveryStage = Math.min(5, http403RecoveryStage + 1);
        http403TriedClients.add(clientName);
        final int generation = ++decoderAttemptGeneration;
        activeHlsManifestUrl = null;
        YouTubeApi.getInstance().clearVisionOsVisitorData();
        YouTubeApi.getInstance().clearCachedHlsUrl(videoItem.getVideoId());

        String tryingMsg = "Trying ONLY " + clientName;
        http403TraceLines.add(tryingMsg);
        Log.w(TAG, tryingMsg + " for " + targetQuality);

        YouTubeApi.ApiCallback<YouTubeApi.StreamListResult> callback =
                new YouTubeApi.ApiCallback<YouTubeApi.StreamListResult>() {
                    @Override
                    public void onSuccess(YouTubeApi.StreamListResult result) {
                        if (isFinishing() || player == null || generation != decoderAttemptGeneration) {
                            return;
                        }
                        if (result == null || result.options == null || result.options.isEmpty()) {
                            String emptyMsg = clientName + " returned no playable streams";
                            http403TraceLines.add(emptyMsg);
                            Log.w(TAG, emptyMsg);
                            recoverHttp403NextClient(
                                    recoveryQueue, queueIndex + 1, targetQuality, resumePositionMs,
                                    failedQuality, originalErrorCode, failedCodec, originalError,
                                    errorCodeName, bestLowerBackupResult);
                            return;
                        }

                        boolean matchesTarget = hasMatchingResolutionOption(result.options, targetQuality, true);
                        if (!matchesTarget) {
                            int maxH = getMaxStreamHeight(result.options);
                            String missMsg = clientName + " missing " + targetQuality + " (max=" + maxH + "p)";
                            http403TraceLines.add(missMsg);
                            Log.w(TAG, missMsg);
                            YouTubeApi.StreamListResult nextBackup = bestLowerBackupResult;
                            if (nextBackup == null && maxH >= 360) {
                                nextBackup = result;
                            }
                            recoverHttp403NextClient(
                                    recoveryQueue, queueIndex + 1, targetQuality, resumePositionMs,
                                    failedQuality, originalErrorCode, failedCodec, originalError,
                                    errorCodeName, nextBackup);
                            return;
                        }

                        String suppliedMsg = clientName + " supplied " + targetQuality;
                        http403TraceLines.add(suppliedMsg);
                        Log.i(TAG, suppliedMsg + "; HLS bypass enabled");
                        pendingHttp403RecoveryLog = true;
                        activeStreamSourceClient = (result.sourceClient != null && !result.sourceClient.isEmpty())
                                ? result.sourceClient : clientName;
                        streamOptions.clear();
                        streamOptions.addAll(result.options);
                        currentQualityIndex = pickBestStreamIndex(targetQuality, preferredCodec, false);
                        resetCodecPolicyAndRecreateIfNeeded(false);
                        // resetCodecPolicy... clears this flag; set it after the reset.
                        forceBypassHlsForCurrentOption = true;
                        playCurrentOption(resumePositionMs);
                    }

                    @Override
                    public void onError(String refreshError) {
                        if (generation != decoderAttemptGeneration || isFinishing()) {
                            return;
                        }
                        String errMsg = clientName + " ERR(" + (refreshError != null ? refreshError : "fail") + ")";
                        http403TraceLines.add(errMsg);
                        Log.w(TAG, errMsg);
                        recoverHttp403NextClient(
                                recoveryQueue, queueIndex + 1, targetQuality, resumePositionMs,
                                failedQuality, originalErrorCode, failedCodec, originalError,
                                errorCodeName, bestLowerBackupResult);
                    }
                };

        if ("PIPED".equals(clientName)) {
            YouTubeApi.getInstance().getPipedHdStreams(videoItem.getVideoId(), callback);
        } else {
            YouTubeApi.getInstance().getVideoStreamsForSingleClient(videoItem.getVideoId(), clientName, callback);
        }
    }

    private void recordDiagnosticFailure(
            String qualityLabel,
            int errorCode,
            boolean isCodecError,
            String failedCodec,
            Throwable cause,
            String detailSummary) {
        StreamOption opt = (!streamOptions.isEmpty()
                && currentQualityIndex >= 0
                && currentQualityIndex < streamOptions.size())
                        ? streamOptions.get(currentQualityIndex)
                        : null;
        String streamUrl = opt != null ? opt.getVideoUrl() : null;
        String entry = formatDiagnosticReason(qualityLabel, errorCode, isCodecError, failedCodec, cause, streamUrl);
        if (fallbackDiagnosticReasons.size() < 4 && !fallbackDiagnosticReasons.contains(entry)) {
            fallbackDiagnosticReasons.add(entry);
        }
        if (detailSummary != null && !detailSummary.isEmpty()) {
            Log.w(TAG, "Quality " + qualityLabel + " exhausted (" + entry + "): " + detailSummary);
        }
    }

    private static String joinDiagnostics(List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(items.get(i));
        }
        return sb.toString();
    }

    public static boolean isQualitySelectionSatisfied(String requestedQuality, String actualQuality) {
        if (requestedQuality == null || requestedQuality.trim().isEmpty()
                || "AUTO".equalsIgnoreCase(requestedQuality.trim())) {
            return true;
        }
        if (actualQuality == null || actualQuality.trim().isEmpty()) {
            return false;
        }
        int reqHeight = YouTubeApi.extractResolutionHeight(requestedQuality);
        int actHeight = YouTubeApi.extractResolutionHeight(actualQuality);
        if (reqHeight > 0 && actHeight > 0) {
            return reqHeight == actHeight;
        }
        return requestedQuality.trim().equalsIgnoreCase(actualQuality.trim());
    }

    private String getSafeVideoTitle() {
        return videoItem != null && videoItem.getTitle() != null ? videoItem.getTitle() : "";
    }

    private String getSafeVideoId() {
        return videoItem != null && videoItem.getVideoId() != null ? videoItem.getVideoId() : "";
    }

    private void checkAndLogQualityMismatchOnReady(StreamOption activeOpt, String activeCodec) {
        if (activeOpt == null || qualityMismatchLoggedForCurrentSelection) {
            return;
        }
        String activeLabel = activeOpt.getQualityLabel();
        if (!isQualitySelectionSatisfied(requestedQualityForCurrentVideo, activeLabel)) {
            qualityMismatchLoggedForCurrentSelection = true;
            AppErrorLogger.getInstance(this).recordQualityIssue(
                    "Không chạy đúng độ phân giải đã chọn",
                    getSafeVideoTitle(),
                    getSafeVideoId(),
                    requestedQualityForCurrentVideo,
                    activeLabel,
                    "Luồng phát thực tế: " + activeOpt.getFormatDesc()
                            + (activeCodec != null && !activeCodec.isEmpty() ? " (" + activeCodec + ")" : ""));
            return;
        }
        Format videoFormat = player != null ? player.getVideoFormat() : null;
        if (videoFormat != null && videoFormat.width > 0 && videoFormat.height > 0) {
            if (shouldBypassHlsForLowResolution(
                    activeOpt,
                    activeHlsManifestUrl,
                    requestedQualityForCurrentVideo,
                    forceBypassHlsForCurrentOption,
                    videoFormat.width,
                    videoFormat.height)) {
                forceBypassHlsForCurrentOption = true;
                final long resumePosMs = player != null ? Math.max(0L, player.getCurrentPosition()) : 0L;
                final int gen = ++decoderAttemptGeneration;
                Log.w(TAG, "HLS picked lower track " + videoFormat.width + "x" + videoFormat.height
                        + " for requested " + requestedQualityForCurrentVideo
                        + "; bypassing HLS to exact single-track DASH at " + resumePosMs + "ms");
                handler.post(() -> {
                    if (!isFinishing() && !isDestroyed() && player != null && gen == decoderAttemptGeneration) {
                        playCurrentOption(resumePosMs);
                    }
                });
                return;
            }
            int expectedShortSide = computeExpectedRenderedShortSide(requestedQualityForCurrentVideo, activeOpt);
            int renderedShortSide = Math.min(videoFormat.width, videoFormat.height);
            if (expectedShortSide > 0 && renderedShortSide + 40 < expectedShortSide) {
                qualityMismatchLoggedForCurrentSelection = true;
                AppErrorLogger.getInstance(this).recordQualityIssue(
                        "Độ phân giải phát thực tế thấp hơn mức chọn",
                        getSafeVideoTitle(),
                        getSafeVideoId(),
                        requestedQualityForCurrentVideo,
                        renderedShortSide + "p (" + videoFormat.width + "x" + videoFormat.height + ")",
                        "ExoPlayer chọn track nhỏ hơn mức " + requestedQualityForCurrentVideo);
            }
        }
    }

    private void fallbackToLowerQuality(long currentPos) {
        StreamOption failedOpt = !streamOptions.isEmpty()
                && currentQualityIndex >= 0
                && currentQualityIndex < streamOptions.size()
                        ? streamOptions.get(currentQualityIndex)
                        : null;
        String fromLabel = failedOpt != null ? failedOpt.getQualityLabel() : "AUTO";
        String diagList = joinDiagnostics(fallbackDiagnosticReasons);

        int fallbackIndex = findNextFallbackQualityIndex(currentQualityIndex);
        if (fallbackIndex != -1 && fallbackIndex != currentQualityIndex) {
            StreamOption nextOpt = streamOptions.get(fallbackIndex);
            String toLabel = nextOpt != null ? nextOpt.getQualityLabel() : "";
            String wantedLabel = !"AUTO".equalsIgnoreCase(requestedQualityForCurrentVideo)
                    ? requestedQualityForCurrentVideo
                    : fromLabel;
            qualityMismatchLoggedForCurrentSelection = true;
            AppErrorLogger.getInstance(this).recordQualityIssue(
                    "Không chạy được " + fromLabel + " -> chuyển " + toLabel,
                    getSafeVideoTitle(),
                    getSafeVideoId(),
                    wantedLabel,
                    toLabel,
                    (!diagList.isEmpty() ? diagList : "Lỗi phát luồng")
                            + " (tại " + stringForTime(currentPos) + ")");
            boolean keepBypassHls = forceBypassHlsForCurrentOption;
            resetCodecRecoveryForCurrentOption(false);
            forceBypassHlsForCurrentOption = keepBypassHls;
            consecutiveErrorCount = 0;
            hasRefreshedUrlsForCurrentStall = false;
            http403RecoveryStage = 0;
            currentQualityIndex = fallbackIndex;
            scheduleDecoderRebuildAndRetry(currentPos, 80);
            return;
        }

        // Show toast & focus settings with concise diagnostic cause
        AppErrorLogger.getInstance(this).recordPlaybackError(
                "Không thể phát ở " + fromLabel,
                getSafeVideoTitle(),
                getSafeVideoId(),
                fromLabel,
                !diagList.isEmpty() ? diagList : "Đã thử mọi phương án khôi phục nhưng không phát được",
                null);
        resetCodecRecoveryForCurrentOption(false);
        String qStr = fromLabel;
        String diagSuffix = fallbackDiagnosticReasons.isEmpty()
                ? ""
                : " [" + diagList + "]";
        fallbackDiagnosticReasons.clear();
        Toast.makeText(PlayerActivity.this,
                "Không thể phát " + qStr + diagSuffix + ". Hãy chọn độ phân giải khác ở nút ⚙ Cài đặt",
                Toast.LENGTH_LONG).show();
        showHud();
        btnCenterSetting.requestFocus();
    }

    private void recordWatchHistory() {
        if (videoItem == null || dbExecutor.isShutdown())
            return;
        final VideoItem targetItem = videoItem;
        final String vid = targetItem.getVideoId();
        final int loadGen = videoLoadGeneration;
        dbExecutor.execute(() -> {
            try {
                HistoryDbHelper db = HistoryDbHelper.getInstance(PlayerActivity.this);
                final long savedPos = db.getSavedPlaybackPosition(vid);
                if (loadGen == videoLoadGeneration) {
                    pendingInitialResumePosMs = savedPos;
                    if (savedPos > 8000L) {
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed() || loadGen != videoLoadGeneration
                                    || isCurrentLive || hasAppliedInitialResume || player == null) {
                                return;
                            }
                            if (player.getPlaybackState() != Player.STATE_IDLE
                                    && player.getCurrentPosition() < 4500L) {
                                hasAppliedInitialResume = true;
                                pendingInitialResumePosMs = 0L;
                                seekToPositionMs(savedPos, false);
                                Toast.makeText(PlayerActivity.this,
                                        "⏩ Tiếp tục từ " + stringForTime(savedPos), Toast.LENGTH_SHORT).show();
                            }
                        });
                    }
                }
                db.recordWatch(targetItem);
            } catch (Exception e) {
                Log.e(TAG, "Error saving history", e);
            }
        });
    }

    private void loadVideoStreams() {
        if (videoItem == null) return;
        final int loadGen = videoLoadGeneration;
        activeHlsManifestUrl = null;
        hasRefreshedUrlsForCurrentStall = false;
        consecutiveErrorCount = 0;
        http403RecoveryStage = 0;
        http403TriedClients.clear();
        http403TraceLines.clear();
        pendingHttp403RecoveryLog = false;
        activeStreamSourceClient = "";
        pbBuffering.setVisibility(View.VISIBLE);
        showHud();

        YouTubeApi.getInstance().resetPrimaryClientProfile();
        YouTubeApi.getInstance().getVideoStreams(videoItem.getVideoId(),
                new YouTubeApi.ApiCallback<YouTubeApi.StreamListResult>() {
                    @Override
                    public void onSuccess(YouTubeApi.StreamListResult result) {
                        if (isFinishing() || isDestroyed() || player == null || loadGen != videoLoadGeneration)
                            return;
                        try {
                            if (result == null || result.options == null || result.options.isEmpty()) {
                                AppErrorLogger.getInstance(PlayerActivity.this).recordPlaybackError(
                                        "Không có luồng phát cho video",
                                        getSafeVideoTitle(),
                                        getSafeVideoId(),
                                        requestedQualityForCurrentVideo,
                                        "Danh sách luồng trả về trống",
                                        null);
                                Toast.makeText(PlayerActivity.this, "Không có luồng phát cho video này",
                                        Toast.LENGTH_SHORT).show();
                                finish();
                                return;
                            }

                            activeStreamSourceClient = result.sourceClient != null ? result.sourceClient : "";
                            if (result.permanentlyFailedClients != null) {
                                for (String failedInit : result.permanentlyFailedClients) {
                                    String normFailed = YouTubeApi.normalizeClientName(failedInit);
                                    if (!normFailed.isEmpty()) {
                                        http403TriedClients.add(normFailed);
                                    }
                                }
                            }
                            if (result.clientTrace != null && !result.clientTrace.isEmpty()) {
                                http403TraceLines.add("Initial: " + result.clientTrace);
                                Log.i(TAG, "Initial stream trace: " + result.clientTrace
                                        + " (sourceClient=" + activeStreamSourceClient + ")");
                            }

                            if (result.title != null && !result.title.isEmpty()) {
                                enrichedTitle = result.title;
                                tvPlayerTitle.setText(result.title);
                            }
                            if (result.channel != null && !result.channel.isEmpty()) {
                                enrichedChannel = result.channel;
                            }
                            enrichedViewCountText = result.viewCountText != null ? result.viewCountText : "";
                            enrichedPublishDate = result.publishDate != null ? result.publishDate : "";
                            updateTvHeaderMeta();
                            bindPortraitDetails();
                            updateAudioOnlyOverlayMeta();

                            isCurrentLive = result.isLive;
                            if (tvLiveBadge != null) {
                                tvLiveBadge.setVisibility(isCurrentLive ? View.VISIBLE : View.GONE);
                            }
                            if (isCurrentLive) {
                                if (tvCurrentTime != null) tvCurrentTime.setText("●");
                                if (tvTimeSeparator != null) tvTimeSeparator.setVisibility(View.GONE);
                                tvTotalDuration.setText("TRỰC TIẾP");
                                if (tvRemainingTime != null) tvRemainingTime.setVisibility(View.GONE);
                                seekBarTimeline.setEnabled(false);
                                seekBarTimeline.setFocusable(false);
                            } else {
                                if (tvTimeSeparator != null) tvTimeSeparator.setVisibility(View.VISIBLE);
                                seekBarTimeline.setEnabled(true);
                                seekBarTimeline.setFocusable(true);
                            }
                            updateHudLayoutState();

                            captionTracks.clear();
                            if (result.captions != null && !result.captions.isEmpty()) {
                                captionTracks.addAll(result.captions);
                            }
                            restoreSavedCaptionPreference();
                            updateSubtitlesButtonUi();

                            streamOptions.clear();
                            streamOptions.addAll(result.options);
                            decoderAttemptGeneration++;
                            resetCodecPolicyAndRecreateIfNeeded(true);

                            // Default resolution with Smart ABR & Codec preferences
                            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
                            isAutoAbrEnabled = prefs.getBoolean(KEY_AUTO_ABR, true);
                            preferredCodec = prefs.getString(KEY_PREFERRED_CODEC, "AUTO");
                            if ("VP9".equalsIgnoreCase(preferredCodec)
                                    && (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP || !YouTubeApi.isHardwareVp9Supported())) {
                                preferredCodec = "AUTO";
                            }
                            String rawPreferred = prefs.getString(KEY_PREFERRED_QUALITY, "AUTO");
                            requestedQualityForCurrentVideo = rawPreferred != null ? rawPreferred.trim() : "AUTO";
                            if (!"AUTO".equalsIgnoreCase(requestedQualityForCurrentVideo)
                                    && !requestedQualityForCurrentVideo.isEmpty()) {
                                isAutoAbrEnabled = false;
                            }
                            qualityMismatchLoggedForCurrentSelection = false;
                            String preferred = requestedQualityForCurrentVideo.toLowerCase(Locale.getDefault());

                            int selectedIdx = pickBestStreamIndex(preferred, preferredCodec, isAutoAbrEnabled);
                            currentQualityIndex = selectedIdx;
                            StreamOption selectedOpt = streamOptions.get(selectedIdx);
                            if (!isQualitySelectionSatisfied(requestedQualityForCurrentVideo,
                                    selectedOpt.getQualityLabel())) {
                                qualityMismatchLoggedForCurrentSelection = true;
                                int reqHeight = YouTubeApi.extractResolutionHeight(requestedQualityForCurrentVideo);
                                int maxAvailHeight = 0;
                                for (StreamOption opt : streamOptions) {
                                    int h = YouTubeApi.extractResolutionHeight(opt.getQualityLabel());
                                    if (h > maxAvailHeight) {
                                        maxAvailHeight = h;
                                    }
                                }
                                String issueTitle = (reqHeight > 0 && maxAvailHeight > 0 && maxAvailHeight < reqHeight)
                                        ? "Video chỉ hỗ trợ tối đa " + maxAvailHeight + "p (chọn "
                                                + requestedQualityForCurrentVideo + ")"
                                        : "Video không có độ phân giải chọn (" + requestedQualityForCurrentVideo + ")";
                                String issueDetail = (reqHeight > 0 && maxAvailHeight > 0 && maxAvailHeight < reqHeight)
                                        ? "Video gốc trên YouTube chỉ có tối đa " + maxAvailHeight
                                                + "p, không có bản " + requestedQualityForCurrentVideo
                                        : "YouTube không trả về luồng H.264/MP4 tương thích ở mức "
                                                + requestedQualityForCurrentVideo;
                                AppErrorLogger.getInstance(PlayerActivity.this).recordQualityIssue(
                                        issueTitle,
                                        getSafeVideoTitle(),
                                        getSafeVideoId(),
                                        requestedQualityForCurrentVideo,
                                        selectedOpt.getQualityLabel(),
                                        issueDetail);
                            }

                            long startSeekPosMs = isCurrentLive ? 0L : pendingInitialResumePosMs;
                            if (startSeekPosMs > 8000L) {
                                hasAppliedInitialResume = true;
                            }
                            pendingInitialResumePosMs = 0L;
                            playCurrentOption(startSeekPosMs);
                            if (startSeekPosMs > 8000L) {
                                Toast.makeText(PlayerActivity.this,
                                        "⏩ Tiếp tục từ " + stringForTime(startSeekPosMs), Toast.LENGTH_SHORT).show();
                            }
                            handler.post(updateProgressRunnable);
                            scheduleHideHud();
                        } catch (Throwable t) {
                            Log.e(TAG, "Error handling video streams result", t);
                            AppErrorLogger.getInstance(PlayerActivity.this)
                                    .recordCrash("Lỗi xử lý danh sách luồng phát", Thread.currentThread(), t);
                            Toast.makeText(PlayerActivity.this, "Lỗi tải luồng: " + t.getMessage(), Toast.LENGTH_SHORT)
                                    .show();
                        }
                    }

                    @Override
                    public void onError(String error) {
                        if (isFinishing() || isDestroyed() || loadGen != videoLoadGeneration)
                            return;
                        pbBuffering.setVisibility(View.GONE);
                        AppErrorLogger.getInstance(PlayerActivity.this).recordPlaybackError(
                                "Lỗi tải luồng video",
                                getSafeVideoTitle(),
                                getSafeVideoId(),
                                requestedQualityForCurrentVideo,
                                error,
                                null);
                        Toast.makeText(PlayerActivity.this, "Lỗi tải video: " + error, Toast.LENGTH_LONG).show();
                        finish();
                    }
                });
    }

    private void loadRelatedVideos() {
        if (videoItem == null) return;
        final int loadGen = videoLoadGeneration;
        final String vid = videoItem.getVideoId();
        refreshChannelSubscriptionStateAsync();

        // Single fast InnerTube /next call for related videos, chapters, description, channelId, subscriber count & comments
        YouTubeApi.getInstance().getNextVideoDetails(videoItem, new YouTubeApi.ApiCallback<NextVideoResult>() {
            @Override
            public void onSuccess(NextVideoResult next) {
                if (isFinishing() || isDestroyed() || next == null || loadGen != videoLoadGeneration)
                    return;

                if (!next.channelId.isEmpty()) {
                    enrichedChannelId = next.channelId;
                    if (videoItem != null && videoItem.getChannelId().isEmpty()) {
                        videoItem.setChannelId(next.channelId);
                    }
                    refreshChannelSubscriptionStateAsync();
                }
                if (!next.channelTitle.isEmpty()) enrichedChannel = next.channelTitle;
                if (!next.channelAvatarUrl.isEmpty()) {
                    enrichedChannelAvatar = next.channelAvatarUrl;
                    if (videoItem != null && videoItem.getChannelAvatarUrl().isEmpty()) {
                        videoItem.setChannelAvatarUrl(next.channelAvatarUrl);
                    }
                    loadHudChannelAvatar();
                }
                if (!next.subscriberCountText.isEmpty()) enrichedSubscriberCount = next.subscriberCountText;
                if (!next.likeCountText.isEmpty()) enrichedLikeCount = next.likeCountText;
                if (!next.description.isEmpty()) enrichedDescription = next.description;

                topComments.clear();
                topComments.addAll(next.topComments);

                chapterController.setChapters(next.chapters);
                if (btnPortraitChapters != null) {
                    btnPortraitChapters.setVisibility(chapterController.hasChapters() ? View.VISIBLE : View.GONE);
                    if (chapterController.hasChapters()) {
                        btnPortraitChapters.setText("📑 Chương (" + chapterController.getChapters().size() + ")");
                    }
                }
                if (player != null) {
                    updateActiveChapterBadge(Math.max(0L, player.getCurrentPosition()));
                }
                bindPortraitDetails();

                List<VideoItem> result = next.relatedVideos;
                relatedVideosList.clear();
                relatedVideosList.addAll(result);

                List<VideoItem> playlistRow = new ArrayList<>();
                if (videoItem != null) {
                    playlistRow.add(videoItem);
                }
                int queueLimit = result.size() > 3 ? Math.min(8, result.size()) : result.size();
                for (int i = 0; i < queueLimit; i++) {
                    VideoItem item = result.get(i);
                    if (videoItem == null || !item.getVideoId().equals(videoItem.getVideoId())) {
                        playlistRow.add(item);
                    }
                }
                List<VideoItem> suggestedRow = new ArrayList<>();
                if (result.size() > 3) {
                    for (int i = 3; i < result.size(); i++) {
                        suggestedRow.add(result.get(i));
                    }
                } else {
                    suggestedRow.addAll(result);
                }

                if (playlistQueueAdapter != null) {
                    playlistQueueAdapter.setHighlightedVideoId(videoItem != null ? videoItem.getVideoId() : null);
                    playlistQueueAdapter.setVideos(playlistRow);
                }
                if (relatedVideoAdapter != null) {
                    relatedVideoAdapter.setVideos(suggestedRow);
                }
                if (tvTeaserTitle != null) {
                    String nextTitle = !result.isEmpty()
                            ? result.get(0).getTitle()
                            : (videoItem != null ? videoItem.getTitle() : "Video gợi ý xem tiếp");
                    tvTeaserTitle.setText(nextTitle);
                }
                if (portraitRelatedAdapter != null) {
                    portraitRelatedAdapter.setVideos(result);
                }
                loadWatchProgressForPlayerAdaptersAsync();
                updateHudLayoutState();
            }

            @Override
            public void onError(String error) {
                Log.e(TAG, "Error loading /next details: " + error);
            }
        });

        // SponsorBlock & Return YouTube Dislike (lightweight opt-in background lookups)
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (prefs.getBoolean(SettingsActivity.KEY_SPONSORBLOCK, true)) {
            sponsorSkipController.setEnabled(true);
            SponsorBlockClient.fetchSegments(vid, segments -> runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || loadGen != videoLoadGeneration) return;
                sponsorSkipController.setSegments(segments);
            }));
        } else {
            sponsorSkipController.setEnabled(false);
            sponsorSkipController.reset();
        }
        if (prefs.getBoolean(SettingsActivity.KEY_SHOW_DISLIKES, true)) {
            SponsorBlockClient.fetchDislikeVotes(vid, votes -> runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || loadGen != videoLoadGeneration || votes == null) return;
                if (votes.dislikes > 0L) {
                    enrichedDislikeCount = SponsorBlockClient.formatCompactCount(votes.dislikes);
                }
                if (enrichedLikeCount.isEmpty() && votes.likes > 0L) {
                    enrichedLikeCount = SponsorBlockClient.formatCompactCount(votes.likes);
                }
                bindPortraitDetails();
            }));
        }
    }

    private void playCurrentOption(long seekPositionMs) {
        if (streamOptions.isEmpty() || player == null)
            return;
        try {
            if (currentQualityIndex < 0 || currentQualityIndex >= streamOptions.size()) {
                currentQualityIndex = 0;
            }
            StreamOption option = streamOptions.get(currentQualityIndex);

            // Inform YouTubeChunkedDataSource of the current video bitrate for 2s - 10s
            // chunk duration sizing
            YouTubeChunkedDataSource.setCurrentVideoBitrate(option.getVideoBitrate());

            updateQualityButtonsUi();

            pbBuffering.setVisibility(View.VISIBLE);

            // Crucial for Android 4.4: Stop old playback and clear items to release
            // MediaCodec decoder instance cleanly
            player.stop();
            player.clearMediaItems();

            // Free Glide bitmap memory caches to give ExoPlayer maximum RAM for decoding
            try {
                com.bumptech.glide.Glide.get(this).clearMemory();
            } catch (Throwable ignored) {
            }

            MediaSource mediaSource = buildMediaSource(option);
            if (mediaSource == null) {
                AppErrorLogger.getInstance(this).recordPlaybackError(
                        "Không tạo được luồng phát",
                        getSafeVideoTitle(),
                        getSafeVideoId(),
                        option.getQualityLabel(),
                        "buildMediaSource trả về null",
                        null);
                Toast.makeText(this, "Không tạo được luồng phát", Toast.LENGTH_SHORT).show();
                return;
            }
            if (isAudioOnlyMode) {
                setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true);
            }
            setTrackTypeDisabled(C.TRACK_TYPE_TEXT, selectedCaptionIndex < 0);

            // Pass initial seek position directly so ExoPlayer initialises timeline at the
            // target position
            if (seekPositionMs > 0) {
                player.setMediaSource(mediaSource, seekPositionMs);
            } else {
                player.setMediaSource(mediaSource, true);
            }

            player.prepare();
            player.setPlayWhenReady(true);
        } catch (Throwable t) {
            Log.e(TAG, "Error in playCurrentOption", t);
            AppErrorLogger.getInstance(this).recordCrash("Lỗi khởi chạy trình phát video", Thread.currentThread(), t);
            Toast.makeText(this, "Lỗi khởi chạy video: " + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    public static final class VideoTrackConstraints {
        public final int minWidth;
        public final int minHeight;
        public final int maxWidth;
        public final int maxHeight;
        public final int maxFrameRate;
        public final boolean forceHighestSupportedBitrate;

        public VideoTrackConstraints(
                int minWidth,
                int minHeight,
                int maxWidth,
                int maxHeight,
                int maxFrameRate,
                boolean forceHighestSupportedBitrate) {
            this.minWidth = minWidth;
            this.minHeight = minHeight;
            this.maxWidth = maxWidth;
            this.maxHeight = maxHeight;
            this.maxFrameRate = maxFrameRate;
            this.forceHighestSupportedBitrate = forceHighestSupportedBitrate;
        }
    }

    public static boolean isExplicitResolutionLocked(String requestedQuality, boolean isAutoAbrEnabled) {
        if (!isAutoAbrEnabled) {
            return true;
        }
        return requestedQuality != null
                && !requestedQuality.trim().isEmpty()
                && !"AUTO".equalsIgnoreCase(requestedQuality.trim());
    }

    public static int computeExpectedRenderedShortSide(String requestedQuality, StreamOption activeOpt) {
        if (requestedQuality == null || requestedQuality.trim().isEmpty()
                || "AUTO".equalsIgnoreCase(requestedQuality.trim())) {
            return 0;
        }
        int reqHeight = YouTubeApi.extractResolutionHeight(requestedQuality);
        if (reqHeight <= 0) {
            return 0;
        }
        if (activeOpt != null && activeOpt.getWidth() > 0 && activeOpt.getHeight() > 0) {
            int optLabelHeight = YouTubeApi.extractResolutionHeight(activeOpt.getQualityLabel());
            if (optLabelHeight == reqHeight) {
                return Math.min(activeOpt.getWidth(), activeOpt.getHeight());
            }
        }
        return reqHeight;
    }

    public static boolean shouldBypassHlsForLowResolution(
            StreamOption activeOpt,
            String fallbackHlsUrl,
            String requestedQuality,
            boolean forceBypassHls,
            int renderedWidth,
            int renderedHeight) {
        if (activeOpt == null || activeOpt.isLive() || forceBypassHls) {
            return false;
        }
        if (activeOpt.getItag() == 18 || activeOpt.getItag() == 36) {
            return false;
        }
        if (renderedWidth <= 0 || renderedHeight <= 0) {
            return false;
        }
        boolean hasHls = (activeOpt.getHlsUrl() != null && !activeOpt.getHlsUrl().trim().isEmpty())
                || (fallbackHlsUrl != null && !fallbackHlsUrl.trim().isEmpty());
        if (!hasHls) {
            return false;
        }
        boolean hasAdaptiveDashFallback = !activeOpt.isProgressive()
                && activeOpt.getVideoUrl() != null && !activeOpt.getVideoUrl().trim().isEmpty()
                && !activeOpt.getVideoUrl().contains(".m3u8")
                && activeOpt.getAudioUrl() != null && !activeOpt.getAudioUrl().trim().isEmpty();
        if (!hasAdaptiveDashFallback) {
            return false;
        }
        int expectedShortSide = computeExpectedRenderedShortSide(requestedQuality, activeOpt);
        if (expectedShortSide <= 0) {
            return false;
        }
        int renderedShortSide = Math.min(renderedWidth, renderedHeight);
        return renderedShortSide + 40 < expectedShortSide;
    }

    public static VideoTrackConstraints computeVideoTrackConstraints(
            StreamOption option,
            String requestedQuality,
            boolean isAutoAbrEnabled,
            boolean isKitKatApi) {
        if (option == null || option.isLive()) {
            return new VideoTrackConstraints(
                    0,
                    0,
                    Integer.MAX_VALUE,
                    Integer.MAX_VALUE,
                    isKitKatApi ? 30 : Integer.MAX_VALUE,
                    false);
        }

        int optW = option.getWidth();
        int optH = option.getHeight();
        int targetH = optH > 0 ? optH : YouTubeApi.extractResolutionHeight(option.getQualityLabel());
        int targetW = optW > 0 ? optW : (targetH > 0 ? (int) Math.round(targetH * 16.0 / 9.0) : 0);

        boolean pinExact = isExplicitResolutionLocked(requestedQuality, isAutoAbrEnabled);
        int maxW = Integer.MAX_VALUE;
        int maxH = Integer.MAX_VALUE;
        int minW = 0;
        int minH = 0;

        if (targetH > 0) {
            int aspectW = (int) Math.round(targetH * 16.0 / 9.0);
            maxW = Math.max(Math.max(targetW, targetH), aspectW) + 32;
            maxH = targetH + 32;
            if (pinExact) {
                minH = Math.max(0, targetH - 40);
            }
        }

        int maxFps = Integer.MAX_VALUE;
        if (isKitKatApi) {
            boolean optionHighFps = YouTubeApi.isHighFrameRateStream(
                    option.getItag(), option.getQualityLabel(), 0);
            if (!optionHighFps) {
                maxFps = 30;
            }
        }

        return new VideoTrackConstraints(minW, minH, maxW, maxH, maxFps, pinExact);
    }

    private void applyTrackSelectionForQuality(StreamOption option) {
        if (trackSelector == null) {
            return;
        }
        VideoTrackConstraints c = computeVideoTrackConstraints(
                option,
                requestedQualityForCurrentVideo,
                isAutoAbrEnabled,
                KitKatRenderersFactory.isKitKatApi());

        DefaultTrackSelector.ParametersBuilder builder = trackSelector.buildUponParameters()
                .clearViewportSizeConstraints()
                .clearVideoSizeConstraints()
                .setMinVideoSize(c.minWidth, c.minHeight)
                .setMaxVideoSize(c.maxWidth, c.maxHeight)
                .setMaxVideoFrameRate(c.maxFrameRate)
                .setForceHighestSupportedBitrate(c.forceHighestSupportedBitrate)
                .setPreferredVideoMimeType(MimeTypes.VIDEO_H264)
                .setAllowVideoMixedMimeTypeAdaptiveness(false)
                .setAllowVideoNonSeamlessAdaptiveness(true)
                .setExceedVideoConstraintsIfNecessary(true)
                .setExceedRendererCapabilitiesIfNecessary(true);
        trackSelector.setParameters(builder);
    }

    private void clearVideoSizeConstraintsOnTrackSelector() {
        if (trackSelector != null) {
            trackSelector.setParameters(
                    trackSelector.buildUponParameters()
                            .clearViewportSizeConstraints()
                            .clearVideoSizeConstraints()
                            .setMinVideoSize(0, 0)
                            .setMaxVideoFrameRate(Integer.MAX_VALUE)
                            .setForceHighestSupportedBitrate(false));
        }
    }

    private MediaSource buildMediaSource(StreamOption option) {
        if (option == null || option.getVideoUrl() == null || option.getVideoUrl().trim().isEmpty()) {
            return null;
        }

        if (okHttpDataSourceFactory != null) {
            String effectiveClient = detectEffectiveClientName(
                    option, activeHlsManifestUrl, activeStreamSourceClient, forceBypassHlsForCurrentOption);
            okHttpDataSourceFactory.setUserAgent(YouTubeApi.resolveUserAgentForClient(effectiveClient));
        }

        MediaSource baseSource = null;

        String hlsUrl = option.getHlsUrl();
        if (hlsUrl == null || hlsUrl.trim().isEmpty()) {
            hlsUrl = activeHlsManifestUrl;
        } else {
            activeHlsManifestUrl = hlsUrl;
        }
        boolean hasHls = (hlsUrl != null && !hlsUrl.trim().isEmpty());

        // 0. Live stream HLS (.m3u8)
        if (option.isLive() || (option.getVideoUrl() != null && option.getVideoUrl().contains(".m3u8"))) {
            applyTrackSelectionForQuality(option);
            try {
                baseSource = new HlsMediaSource.Factory(dataSourceFactory)
                        .setAllowChunklessPreparation(false)
                        .createMediaSource(MediaItem.fromUri(Uri.parse(option.getVideoUrl())));
            } catch (Throwable t) {
                Log.e(TAG, "Error creating HlsMediaSource", t);
                return null;
            }
        } else {
            // 1. Thử HLS master playlist trước (trừ itag 18 / 36)
            if (hasHls && !forceBypassHlsForCurrentOption && (option.getItag() != 18 && option.getItag() != 36)) {
                try {
                    applyTrackSelectionForQuality(option);
                    baseSource = new HlsMediaSource.Factory(dataSourceFactory)
                            .setAllowChunklessPreparation(false)
                            .createMediaSource(MediaItem.fromUri(Uri.parse(hlsUrl)));
                    Log.d(TAG, "Built HlsMediaSource for " + option.getFormatDesc());
                } catch (Throwable t) {
                    Log.w(TAG, "Failed to build HlsMediaSource for " + option.getFormatDesc()
                            + ", falling back to DASH/Progressive", t);
                    baseSource = null;
                }
            }

            // 2. Progressive fallback (itag 18, itag 22...) nếu không dùng HLS hoặc HLS khởi tạo lỗi
            if (baseSource == null && (option.isProgressive() || option.getAudioUrl() == null
                    || option.getAudioUrl().trim().isEmpty())) {
                clearVideoSizeConstraintsOnTrackSelector();
                try {
                    baseSource = new ProgressiveMediaSource.Factory(dataSourceFactory, new DefaultExtractorsFactory())
                            .createMediaSource(MediaItem.fromUri(Uri.parse(option.getVideoUrl())));
                } catch (Throwable t) {
                    Log.e(TAG, "Error creating ProgressiveMediaSource", t);
                    return null;
                }
            }

            // 3. Adaptive DASH / MergingMediaSource fallback (480p / 720p / 1080p)
            if (baseSource == null) {
                clearVideoSizeConstraintsOnTrackSelector();
                if (!forceMergingFallbackForCurrentOption) {
                    baseSource = createDashMediaSource(option);
                }

                if (baseSource == null) {
                    try {
                        DefaultExtractorsFactory extractorsFactory = new DefaultExtractorsFactory()
                                .setFragmentedMp4ExtractorFlags(
                                        FragmentedMp4Extractor.FLAG_WORKAROUND_EVERY_VIDEO_FRAME_IS_SYNC_FRAME);
                        MediaSource videoSource = new ProgressiveMediaSource.Factory(dataSourceFactory, extractorsFactory)
                                .createMediaSource(MediaItem.fromUri(Uri.parse(option.getVideoUrl())));
                        MediaSource audioSource = new ProgressiveMediaSource.Factory(dataSourceFactory, extractorsFactory)
                                .createMediaSource(MediaItem.fromUri(Uri.parse(option.getAudioUrl())));
                        baseSource = new MergingMediaSource(true, true, videoSource, audioSource);
                        Log.d(TAG, "Built MergingMediaSource fallback for " + option.getFormatDesc());
                    } catch (Throwable t) {
                        Log.e(TAG, "Failed to build MergingMediaSource for " + option.getFormatDesc(), t);
                        try {
                            baseSource = new ProgressiveMediaSource.Factory(dataSourceFactory,
                                    new DefaultExtractorsFactory())
                                    .createMediaSource(MediaItem.fromUri(Uri.parse(option.getVideoUrl())));
                        } catch (Throwable t2) {
                            Log.e(TAG, "Failed to build video only media source", t2);
                            return null;
                        }
                    }
                }
            }
        }

        // 3. Attach Subtitles if user enabled (with auto-translate VI & non-fatal load errors)
        attachedSubtitleKey = "";
        if (baseSource != null && selectedCaptionIndex >= 0 && selectedCaptionIndex < captionTracks.size()) {
            try {
                CaptionTrack track = captionTracks.get(selectedCaptionIndex);
                String subUrl = track.getBaseUrl();
                if (subUrl.contains("fmt=")) {
                    subUrl = subUrl.replaceAll("fmt=[^&]+", "fmt=vtt");
                } else {
                    subUrl += (subUrl.contains("?") ? "&" : "?") + "fmt=vtt";
                }
                if (isAutoTranslateCaptionVi) {
                    subUrl = PlayerTouchMath.buildAutoTranslatedCaptionUrl(subUrl, "vi");
                }
                String effectiveLang = isAutoTranslateCaptionVi ? "vi" : track.getLanguageCode();
                String effectiveLabel = isAutoTranslateCaptionVi ? "Tiếng Việt (Tự dịch)" : track.getName();
                MediaItem.SubtitleConfiguration subtitleConfig = new MediaItem.SubtitleConfiguration.Builder(
                        Uri.parse(subUrl))
                        .setMimeType(MimeTypes.TEXT_VTT)
                        .setLanguage(effectiveLang)
                        .setLabel(effectiveLabel)
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build();
                SingleSampleMediaSource subtitleSource = new SingleSampleMediaSource.Factory(dataSourceFactory)
                        .setTreatLoadErrorsAsEndOfStream(true)
                        .createMediaSource(subtitleConfig, C.TIME_UNSET);
                attachedSubtitleKey = selectedCaptionIndex + ":" + isAutoTranslateCaptionVi;
                return new MergingMediaSource(true, false, baseSource, subtitleSource);
            } catch (Throwable t) {
                Log.e(TAG, "Error attaching subtitle source", t);
            }
        }

        return baseSource;
    }

    private MediaSource createDashMediaSource(StreamOption option) {
        if (option == null || option.getVideoUrl() == null || option.getAudioUrl() == null) {
            return null;
        }

        long[] vInit = parseRange(option.getVideoInitRange());
        long[] vIndex = parseRange(option.getVideoIndexRange());
        long[] aInit = parseRange(option.getAudioInitRange());
        long[] aIndex = parseRange(option.getAudioIndexRange());

        if (vInit == null || vIndex == null || aInit == null || aIndex == null) {
            Log.w(TAG, "Missing init or index ranges for DASH creation: vInit=" + option.getVideoInitRange()
                    + ", vIndex=" + option.getVideoIndexRange() + ", aInit=" + option.getAudioInitRange()
                    + ", aIndex=" + option.getAudioIndexRange());
            return null;
        }

        try {
            int width = option.getWidth() > 0 ? option.getWidth() : 1280;
            int height = option.getHeight() > 0 ? option.getHeight() : 720;
            int vBitrate = option.getVideoBitrate() > 0 ? option.getVideoBitrate() : 1500000;
            int aBitrate = option.getAudioBitrate() > 0 ? option.getAudioBitrate() : 128000;

            // Video format: strictly use VIDEO_H264 (video/avc) WITHOUT restricting codecs
            // profile/level
            // so any Android 4.4 TV box hardware decoder accepts and plays it without
            // FORMAT_EXCEEDS_CAPABILITIES!
            Format videoFormat = new Format.Builder()
                    .setId(String.valueOf(option.getItag()))
                    .setContainerMimeType(MimeTypes.VIDEO_MP4)
                    .setSampleMimeType(MimeTypes.VIDEO_H264)
                    .setAverageBitrate(vBitrate)
                    .setWidth(width)
                    .setHeight(height)
                    .build();

            Format audioFormat = new Format.Builder()
                    .setId(String.valueOf(option.getAudioItag() > 0 ? option.getAudioItag() : 140))
                    .setContainerMimeType(MimeTypes.AUDIO_MP4)
                    .setSampleMimeType(MimeTypes.AUDIO_AAC)
                    .setAverageBitrate(aBitrate)
                    .setChannelCount(2)
                    .setSampleRate(44100)
                    .build();

            Representation.SingleSegmentRepresentation videoRep = Representation.SingleSegmentRepresentation
                    .newInstance(
                            -1L,
                            videoFormat,
                            option.getVideoUrl(),
                            vInit[0], vInit[1],
                            vIndex[0], vIndex[1],
                            Collections.<Descriptor>emptyList(),
                            null,
                            -1L);

            Representation.SingleSegmentRepresentation audioRep = Representation.SingleSegmentRepresentation
                    .newInstance(
                            -1L,
                            audioFormat,
                            option.getAudioUrl(),
                            aInit[0], aInit[1],
                            aIndex[0], aIndex[1],
                            Collections.<Descriptor>emptyList(),
                            null,
                            -1L);

            List<Representation> videoReps = Collections.singletonList((Representation) videoRep);
            List<Representation> audioReps = Collections.singletonList((Representation) audioRep);

            List<Descriptor> emptyDescriptors = Collections.emptyList();
            AdaptationSet videoSet = new AdaptationSet(0, C.TRACK_TYPE_VIDEO, videoReps,
                    emptyDescriptors, emptyDescriptors, emptyDescriptors);
            AdaptationSet audioSet = new AdaptationSet(1, C.TRACK_TYPE_AUDIO, audioReps,
                    emptyDescriptors, emptyDescriptors, emptyDescriptors);

            List<AdaptationSet> adaptationSets = new ArrayList<>(2);
            adaptationSets.add(videoSet);
            adaptationSets.add(audioSet);

            Period period = new Period("0", 0L, adaptationSets);
            List<Period> periods = Collections.singletonList(period);

            long durationMs = option.getDurationSeconds() > 0
                    ? (long) (option.getDurationSeconds() * 1000)
                    : C.TIME_UNSET;

            DashManifest manifest = new DashManifest(
                    C.TIME_UNSET,
                    durationMs,
                    1500L,
                    false,
                    C.TIME_UNSET,
                    C.TIME_UNSET,
                    C.TIME_UNSET,
                    C.TIME_UNSET,
                    null,
                    null,
                    null,
                    null,
                    periods);

            DashMediaSource dashSource = new DashMediaSource.Factory(dataSourceFactory)
                    .createMediaSource(manifest);

            Log.d(TAG, "Successfully built in-memory DashMediaSource for " + option.getFormatDesc());
            return dashSource;
        } catch (Throwable t) {
            Log.e(TAG, "Error building in-memory DashMediaSource", t);
            return null;
        }
    }

    private static long[] parseRange(String rangeStr) {
        if (rangeStr == null || rangeStr.trim().isEmpty()) {
            return null;
        }
        String[] parts = rangeStr.trim().split("-");
        if (parts.length == 2) {
            try {
                long start = Long.parseLong(parts[0].trim());
                long end = Long.parseLong(parts[1].trim());
                return new long[] { start, end };
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    private int findNextFallbackQualityIndex(int currentIndex) {
        if (streamOptions.isEmpty() || currentIndex < 0 || currentIndex >= streamOptions.size())
            return -1;
        StreamOption currentOpt = streamOptions.get(currentIndex);
        int currentHeight = YouTubeApi.extractResolutionHeight(currentOpt.getQualityLabel());
        boolean currentHighFps = YouTubeApi.isHighFrameRateStream(
                currentOpt.getItag(), currentOpt.getQualityLabel(), 0);

        // Priority 0: Same resolution at <= 30fps when currently failing on 60fps
        if (currentHighFps && currentHeight > 0) {
            for (int i = 0; i < streamOptions.size(); i++) {
                if (i == currentIndex)
                    continue;
                StreamOption opt = streamOptions.get(i);
                int h = YouTubeApi.extractResolutionHeight(opt.getQualityLabel());
                boolean highFps = YouTubeApi.isHighFrameRateStream(opt.getItag(), opt.getQualityLabel(), 0);
                if (h == currentHeight && !highFps && opt.isH264()) {
                    return i;
                }
            }
        }

        // Priority 1: Highest available resolution strictly below currentHeight with
        // H.264 (prefer <= 30fps)
        int bestIdx = -1;
        int bestHeight = -1;
        boolean bestHighFps = true;
        for (int i = 0; i < streamOptions.size(); i++) {
            if (i == currentIndex)
                continue;
            StreamOption opt = streamOptions.get(i);
            int h = YouTubeApi.extractResolutionHeight(opt.getQualityLabel());
            boolean highFps = YouTubeApi.isHighFrameRateStream(opt.getItag(), opt.getQualityLabel(), 0);
            if (h > 0 && h < currentHeight && opt.isH264()) {
                if (h > bestHeight || (h == bestHeight && bestHighFps && !highFps)) {
                    bestHeight = h;
                    bestIdx = i;
                    bestHighFps = highFps;
                }
            }
        }
        if (bestIdx != -1) {
            return bestIdx;
        }

        // Priority 2: Highest available resolution strictly below currentHeight with
        // any codec
        bestHeight = -1;
        for (int i = 0; i < streamOptions.size(); i++) {
            if (i == currentIndex)
                continue;
            StreamOption opt = streamOptions.get(i);
            int h = YouTubeApi.extractResolutionHeight(opt.getQualityLabel());
            if (h > 0 && h < currentHeight && h > bestHeight) {
                bestHeight = h;
                bestIdx = i;
            }
        }
        if (bestIdx != -1) {
            return bestIdx;
        }

        // Priority 3: Any progressive stream (e.g. 360p itag 18)
        for (int i = 0; i < streamOptions.size(); i++) {
            if (i != currentIndex && streamOptions.get(i).isProgressive()) {
                return i;
            }
        }
        // Priority 4: Next index in list
        if (currentIndex + 1 < streamOptions.size()) {
            return currentIndex + 1;
        }
        return -1;
    }

    private void showPlayPauseIndicator(boolean isPlaying) {
        if (ivPlayPauseIndicator == null)
            return;
        ivPlayPauseIndicator
                .setImageResource(isPlaying ? android.R.drawable.ic_media_play : android.R.drawable.ic_media_pause);
        ivPlayPauseIndicator.setVisibility(View.VISIBLE);
        ivPlayPauseIndicator.setAlpha(1.0f);
        ivPlayPauseIndicator.setScaleX(1.0f);
        ivPlayPauseIndicator.setScaleY(1.0f);
        ivPlayPauseIndicator.animate()
                .scaleX(1.35f)
                .scaleY(1.35f)
                .alpha(0.0f)
                .setDuration(450)
                .withEndAction(() -> ivPlayPauseIndicator.setVisibility(View.GONE))
                .start();
    }

    private void updateQualityButtonsUi() {
        if (streamOptions.isEmpty() || currentQualityIndex < 0 || currentQualityIndex >= streamOptions.size())
            return;
        StreamOption option = streamOptions.get(currentQualityIndex);
        String qLabel = option.getQualityLabel();
        String codecTag = (option.isVp9() ? "VP9" : "H.264")
                + (softwareRetriedForCurrentOption ? " SW" : "");
        String shortBadge = (qLabel.contains("1080") ? "1080p FHD"
                : (qLabel.contains("720") ? "720p HD"
                        : (qLabel.contains("480") ? "480p SD" : (qLabel.contains("360") ? "360p" : qLabel))))
                + " • " + codecTag;
        if (tvHudTechBadge != null) {
            tvHudTechBadge.setText(formatStreamTechBadge(option));
        }
        if (btnPortraitQuality != null) {
            btnPortraitQuality.setText("⚙ " + shortBadge);
        }
    }

    public static String formatStreamTechBadge(StreamOption option) {
        if (option == null) {
            return "AUTO/AVC";
        }
        int height = option.getHeight() > 0
                ? option.getHeight()
                : YouTubeApi.extractResolutionHeight(option.getQualityLabel());
        String resPart = height > 0 ? String.valueOf(height) : option.getQualityLabel();
        String fpsPart = YouTubeApi.isHighFrameRateStream(
                option.getItag(), option.getQualityLabel(), 0) ? "60" : "30";
        String codecPart = option.isVp9() ? "VP9" : "AVC";
        return resPart + "/" + fpsPart + "/" + codecPart;
    }

    public static String formatPlayerMetaLine(String channel, String viewCount, String publishDate) {
        StringBuilder sb = new StringBuilder();
        if (channel != null && !channel.trim().isEmpty()) {
            sb.append(channel.trim());
        }
        if (viewCount != null && !viewCount.trim().isEmpty()) {
            if (sb.length() > 0) sb.append(" • ");
            sb.append(viewCount.trim());
        }
        if (publishDate != null && !publishDate.trim().isEmpty()) {
            if (sb.length() > 0) sb.append(" • ");
            sb.append(publishDate.trim());
        }
        return sb.toString();
    }

    /**
     * Pick the optimal resolution for smoothest & sharpest TV playback without
     * stutter or stopping.
     * Default (AUTO): 1080p FHD H.264 (Nét nhất, 100% phần cứng VPU) -> 720p HD
     * H.264 (Cực mượt) -> 480p -> 360p.
     * Strictly prioritizes H.264 (AVC) which uses hardware acceleration (0-2% CPU).
     * Strictly avoids VP9 which causes 100% CPU spikes and freezing on Android 4.4
     * TV boxes.
     */
    private int findFirstMatchingStream(String resolutionToken, boolean requireH264, boolean requireProgressive) {
        String needle = resolutionToken.toLowerCase(Locale.getDefault());
        int highFpsFallback = -1;
        for (int i = 0; i < streamOptions.size(); i++) {
            StreamOption opt = streamOptions.get(i);
            if (requireH264 && !opt.isH264()) {
                continue;
            }
            if (requireProgressive && !opt.isProgressive()) {
                continue;
            }
            String q = opt.getQualityLabel().toLowerCase(Locale.getDefault());
            if (q.contains(needle)) {
                boolean highFps = YouTubeApi.isHighFrameRateStream(
                        opt.getItag(), opt.getQualityLabel(), 0);
                if (!highFps) {
                    return i;
                }
                if (highFpsFallback == -1) {
                    highFpsFallback = i;
                }
            }
        }
        return highFpsFallback;
    }

    private int pickBestStreamIndex(String preferredQuality, String preferredCodec, boolean isAutoAbr) {
        if (streamOptions.isEmpty())
            return 0;

        // 1. If user explicitly chose a specific resolution (1080p, 720p, 480p, 360p)
        if (preferredQuality != null && !preferredQuality.isEmpty() && !"AUTO".equalsIgnoreCase(preferredQuality)) {
            int exactH264 = findFirstMatchingStream(preferredQuality, true, false);
            if (exactH264 != -1) {
                return exactH264;
            }
            int exactAny = findFirstMatchingStream(preferredQuality, false, false);
            if (exactAny != -1) {
                return exactAny;
            }
        }

        // 2. AUTO selection: Modern phones (!isUltraLiteMode) prefer 1080p FHD first;
        // KitKat / TV Ultra-Lite prefers 720p HD first for guaranteed 0% frame drops.
        if (!isUltraLiteMode) {
            int fhdH264 = findFirstMatchingStream("1080", true, false);
            if (fhdH264 != -1) {
                return fhdH264;
            }
        }

        int hdH264 = findFirstMatchingStream("720", true, false);
        if (hdH264 != -1) {
            return hdH264;
        }
        int hdProgressive = findFirstMatchingStream("720", true, true);
        if (hdProgressive != -1) {
            return hdProgressive;
        }

        // Priority 4: 480p H.264 (Extremely smooth on 512MB RAM TV Box & weak TV Wi-Fi)
        int sdH264 = findFirstMatchingStream("480", true, false);
        if (sdH264 != -1) {
            return sdH264;
        }

        // Priority 5: 360p Progressive Muxed (itag 18: MP4 H.264)
        for (int i = 0; i < streamOptions.size(); i++) {
            StreamOption opt = streamOptions.get(i);
            if (opt.isProgressive() && opt.isH264()) {
                return i;
            }
        }

        // Priority 6: Any H.264 stream available
        for (int i = 0; i < streamOptions.size(); i++) {
            if (streamOptions.get(i).isH264()) {
                return i;
            }
        }

        // Priority 7: Any progressive stream
        for (int i = 0; i < streamOptions.size(); i++) {
            if (streamOptions.get(i).isProgressive()) {
                return i;
            }
        }

        // Last resort: Any stream
        return 0;
    }

    public void showQualityDialog() {
        if (streamOptions.isEmpty()) {
            Toast.makeText(this, "Đang tải danh sách độ phân giải...", Toast.LENGTH_SHORT).show();
            return;
        }

        List<String> items = new ArrayList<>();
        // Item 0: Auto Nét & Mượt
        items.add("🌟 Tự động nét & mượt (" + (isUltraLiteMode ? "720p HD Siêu nhẹ" : "1080p / 720p") + " H.264)"
                + (isAutoAbrEnabled ? "  ✓ [Đang bật]" : ""));

        for (int i = 0; i < streamOptions.size(); i++) {
            StreamOption opt = streamOptions.get(i);
            boolean isSelected = (!isAutoAbrEnabled && i == currentQualityIndex);
            items.add(opt.getFormatDesc() + (isSelected ? "  ✓" : ""));
        }

        String[] itemArray = items.toArray(new String[0]);
        int checkedItem = isAutoAbrEnabled ? 0 : (currentQualityIndex + 1);

        AlertDialog.Builder builder = new AlertDialog.Builder(this, R.style.DarkAlertDialog);
        builder.setTitle("⚙ Chọn chất lượng & Độ phân giải");
        builder.setSingleChoiceItems(itemArray, checkedItem, (dialog, which) -> {
            dialog.dismiss();
            if (which == 0) {
                isAutoAbrEnabled = true;
                requestedQualityForCurrentVideo = "AUTO";
                qualityMismatchLoggedForCurrentSelection = false;
                SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
                prefs.edit().putBoolean(KEY_AUTO_ABR, true).apply();
                prefs.edit().putString(KEY_PREFERRED_QUALITY, "AUTO").apply();
                Toast.makeText(this, "🌟 Đã BẬT Tự động nét & mượt ("
                        + (isUltraLiteMode ? "720p HD Siêu nhẹ" : "1080p / 720p") + " H.264)", Toast.LENGTH_SHORT)
                        .show();
                int bestIdx = pickBestStreamIndex("AUTO", preferredCodec, true);
                if (bestIdx != currentQualityIndex) {
                    switchQuality(bestIdx, true);
                } else {
                    updateQualityButtonsUi();
                }
            } else {
                int streamIdx = which - 1;
                isAutoAbrEnabled = false;
                SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
                prefs.edit().putBoolean(KEY_AUTO_ABR, false).apply();
                switchQuality(streamIdx, false);
            }
        });

        String codecBtnLabel = "H264".equalsIgnoreCase(preferredCodec) ? "Codec: H.264" : "Codec: Tự động";
        builder.setNeutralButton("⚙ " + codecBtnLabel, (dialog, which) -> {
            dialog.dismiss();
            showCodecSelectionDialog();
        });

        String ultraLiteLabel = isUltraLiteMode ? "⚡ Siêu nhẹ: BẬT" : "⚡ Siêu nhẹ: TẮT";
        builder.setPositiveButton(ultraLiteLabel, (dialog, which) -> {
            dialog.dismiss();
            isUltraLiteMode = !isUltraLiteMode;
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            prefs.edit().putBoolean(KEY_ULTRA_LITE, isUltraLiteMode).apply();
            YouTubeChunkedDataSource.setUltraLiteMode(isUltraLiteMode);
            Toast.makeText(this,
                    isUltraLiteMode ? "⚡ Đã BẬT Chế độ Siêu nhẹ (Tối ưu RAM 512MB)" : "Đã TẮT Chế độ Siêu nhẹ",
                    Toast.LENGTH_SHORT).show();
            showQualityDialog();
        });

        builder.setNegativeButton("Đóng", (dialog, which) -> dialog.dismiss());

        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (qualityDialog != null && qualityDialog.isShowing()) {
            try {
                qualityDialog.dismiss();
            } catch (Throwable ignored) {}
        }
        qualityDialog = builder.create();
        qualityDialog.show();
    }

    private void showCodecSelectionDialog() {
        String[] codecs = {
                "Tự động (Khuyên dùng: H.264 phần cứng mượt TV & ĐT)",
                "H.264 / AVC (Tương thích 100% phần cứng Android 4.4)"
        };
        int selected = "H264".equalsIgnoreCase(preferredCodec) ? 1 : 0;

        AlertDialog codecDialog = new AlertDialog.Builder(this, R.style.DarkAlertDialog)
                .setTitle("⚙ Chọn Bộ giải mã Video (Codec)")
                .setSingleChoiceItems(codecs, selected, (dialog, which) -> {
                    dialog.dismiss();
                    preferredCodec = (which == 1) ? "H264" : "AUTO";

                    SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
                    prefs.edit().putString(KEY_PREFERRED_CODEC, preferredCodec).apply();
                    Toast.makeText(this, "Đã chọn: " + codecs[which], Toast.LENGTH_SHORT).show();

                    if (!streamOptions.isEmpty() && currentQualityIndex >= 0
                            && currentQualityIndex < streamOptions.size()) {
                        int newIdx = pickBestStreamIndex(streamOptions.get(currentQualityIndex).getQualityLabel(),
                                preferredCodec, isAutoAbrEnabled);
                        if (newIdx != currentQualityIndex) {
                            switchQuality(newIdx, isAutoAbrEnabled);
                        } else {
                            updateQualityButtonsUi();
                        }
                    }
                })
                .setNegativeButton("Đóng", (dialog, which) -> dialog.dismiss())
                .create();
        showManagedDialog(codecDialog);
    }

    private void switchQuality(int newIndex, boolean keepAuto) {
        if (newIndex < 0 || newIndex >= streamOptions.size()) {
            return;
        }

        pbBuffering.setVisibility(View.VISIBLE);
        decoderAttemptGeneration++;
        long currentPos = player != null ? Math.max(0, player.getCurrentPosition()) : 0;
        resetCodecPolicyAndRecreateIfNeeded(true);
        consecutiveErrorCount = 0;
        hasRefreshedUrlsForCurrentStall = false;
        http403RecoveryStage = 0;
        currentQualityIndex = newIndex;
        StreamOption option = streamOptions.get(newIndex);

        if (!keepAuto) {
            requestedQualityForCurrentVideo = option.getQualityLabel();
            qualityMismatchLoggedForCurrentSelection = false;
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            prefs.edit().putString(KEY_PREFERRED_QUALITY, option.getQualityLabel()).apply();
        }

        playCurrentOption(currentPos);
        Toast.makeText(this, "Đã phát: " + option.getFormatDesc(), Toast.LENGTH_SHORT).show();
        scheduleHideHud();
    }

    private void switchQuality(int newIndex) {
        switchQuality(newIndex, false);
    }

    private long getEffectiveDurationMs() {
        long duration = player != null ? player.getDuration() : 0L;
        if (duration <= 0L && currentQualityIndex >= 0 && currentQualityIndex < streamOptions.size()) {
            StreamOption opt = streamOptions.get(currentQualityIndex);
            if (opt.getDurationSeconds() > 0) {
                duration = (long) (opt.getDurationSeconds() * 1000.0);
            }
        }
        return Math.max(0L, duration);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupTimelineSeekBar() {
        if (seekBarTimeline == null) {
            return;
        }
        seekBarTimeline.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                ViewParent parent = v.getParent();
                if (parent != null) {
                    parent.requestDisallowInterceptTouchEvent(true);
                }
                if (isCurrentLive) {
                    Toast.makeText(PlayerActivity.this, "🔴 Đang phát trực tiếp", Toast.LENGTH_SHORT).show();
                    return true;
                }
            }
            return isCurrentLive;
        });

        seekBarTimeline.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    handleDpadSeekStep(-1);
                    return true;
                } else if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    handleDpadSeekStep(1);
                    return true;
                }
            }
            return false;
        });

        seekBarTimeline.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser || isCurrentLive) {
                    return;
                }
                long effectiveDuration = getEffectiveDurationMs();
                long targetMs = PlayerTouchMath.calculateTimelineSeekPositionMs(
                        progress, seekBar.getMax(), effectiveDuration);
                if (tvCurrentTime != null) {
                    tvCurrentTime.setText(stringForTime(targetMs));
                }
                if (isUserSeekingTimeline) {
                    String preview = "⏩ " + stringForTime(targetMs)
                            + (effectiveDuration > 0 ? " / " + stringForTime(effectiveDuration) : "");
                    showTouchFeedback(preview, Gravity.CENTER, false);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                if (isCurrentLive) {
                    return;
                }
                isUserSeekingTimeline = true;
                handler.removeCallbacks(hideControlsRunnable);
                showHud();
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                isUserSeekingTimeline = false;
                if (!isCurrentLive) {
                    long effectiveDuration = getEffectiveDurationMs();
                    long targetMs = PlayerTouchMath.calculateTimelineSeekPositionMs(
                            seekBar.getProgress(), seekBar.getMax(), effectiveDuration);
                    seekToPositionMs(targetMs, true);
                    hideTouchFeedbackDelayed(450);
                }
                scheduleHideHud();
            }
        });
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupVideoTouchControls() {
        final View touchContainer = layoutVideoContainer != null ? layoutVideoContainer : playerView;
        final int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();

        final GestureDetector gestureDetector = new GestureDetector(this,
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onDown(MotionEvent e) {
                        return true;
                    }

                    @Override
                    public boolean onSingleTapConfirmed(MotionEvent e) {
                        if (layoutHud != null && layoutHud.getVisibility() == View.VISIBLE) {
                            hideHudInternal(true);
                        } else {
                            showHud();
                            scheduleHideHud();
                        }
                        return true;
                    }

                    @Override
                    public boolean onDoubleTap(MotionEvent e) {
                        int containerWidth = touchContainer != null ? touchContainer.getWidth() : 0;
                        PlayerTouchMath.TapZone zone = PlayerTouchMath.classifyTapZone(e.getX(), containerWidth);
                        if (zone == PlayerTouchMath.TapZone.CENTER) {
                            togglePlayPause();
                            return true;
                        }
                        if (isCurrentLive) {
                            showTouchFeedback("🔴 Đang phát trực tiếp", Gravity.CENTER, true);
                            return true;
                        }
                        int direction = (zone == PlayerTouchMath.TapZone.LEFT) ? -1 : 1;
                        long now = SystemClock.elapsedRealtime();
                        if (lastDoubleTapDirection == direction && (now - lastDoubleTapTimeMs) <= 1100L) {
                            accumulatedDoubleTapSeekMs += direction * 10_000L;
                        } else {
                            lastDoubleTapDirection = direction;
                            accumulatedDoubleTapSeekMs = direction * 10_000L;
                        }
                        lastDoubleTapTimeMs = now;
                        seekRelative(direction * 10_000L);

                        long absSeconds = Math.abs(accumulatedDoubleTapSeekMs) / 1000L;
                        if (direction < 0) {
                            showTouchFeedback("⏪ -" + absSeconds + "s",
                                    Gravity.CENTER_VERTICAL | Gravity.START, true);
                        } else {
                            showTouchFeedback("+" + absSeconds + "s ⏩",
                                    Gravity.CENTER_VERTICAL | Gravity.END, true);
                        }
                        return true;
                    }
                });

        View.OnTouchListener videoTouchListener = (v, event) -> {
            if (qualityDialog != null && qualityDialog.isShowing()) {
                return false;
            }
            int width = touchContainer != null ? touchContainer.getWidth() : v.getWidth();
            int height = touchContainer != null ? touchContainer.getHeight() : v.getHeight();
            int action = event.getActionMasked();

            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    touchDownX = event.getX();
                    touchDownY = event.getY();
                    activeTouchGesture = TouchGestureMode.NONE;
                    gestureDetector.onTouchEvent(event);
                    return true;

                case MotionEvent.ACTION_MOVE:
                    float dx = event.getX() - touchDownX;
                    float dy = event.getY() - touchDownY;

                    if (activeTouchGesture == TouchGestureMode.NONE) {
                        if (Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                            if (player != null && !isCurrentLive) {
                                activeTouchGesture = TouchGestureMode.SEEK;
                                swipeSeekStartPosMs = Math.max(0L, player.getCurrentPosition());
                                swipeSeekDurationMs = getEffectiveDurationMs();
                                pendingSwipeSeekTargetMs = swipeSeekStartPosMs;
                                isUserSeekingTimeline = true;
                                handler.removeCallbacks(hideControlsRunnable);
                            }
                        } else if (Math.abs(dy) > touchSlop && Math.abs(dy) > Math.abs(dx) * 1.2f
                                && touchDownY >= dpToPx(24)) {
                            if (width > 0 && touchDownX < width * 0.5f) {
                                activeTouchGesture = TouchGestureMode.BRIGHTNESS;
                                swipeStartBrightness = getWindow().getAttributes().screenBrightness;
                            } else if (audioManager != null) {
                                activeTouchGesture = TouchGestureMode.VOLUME;
                                swipeStartVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
                            }
                        }
                    }

                    if (activeTouchGesture == TouchGestureMode.SEEK) {
                        pendingSwipeSeekTargetMs = PlayerTouchMath.calculateSwipeSeekTargetMs(
                                swipeSeekStartPosMs, swipeSeekDurationMs, dx, width);
                        long deltaMs = pendingSwipeSeekTargetMs - swipeSeekStartPosMs;
                        String label = (deltaMs >= 0 ? "⏩ " : "⏪ ")
                                + stringForTime(pendingSwipeSeekTargetMs)
                                + (swipeSeekDurationMs > 0 ? " / " + stringForTime(swipeSeekDurationMs) : "")
                                + " (" + PlayerTouchMath.formatSignedDelta(deltaMs) + ")";
                        showTouchFeedback(label, Gravity.CENTER, false);
                        if (tvCurrentTime != null) {
                            tvCurrentTime.setText(stringForTime(pendingSwipeSeekTargetMs));
                        }
                        if (seekBarTimeline != null && swipeSeekDurationMs > 0) {
                            seekBarTimeline.setProgress(PlayerTouchMath.calculateProgressForPositionMs(
                                    pendingSwipeSeekTargetMs, seekBarTimeline.getMax(), swipeSeekDurationMs));
                        }
                        return true;
                    } else if (activeTouchGesture == TouchGestureMode.BRIGHTNESS) {
                        float newBrightness = PlayerTouchMath.calculateAdjustedBrightness(
                                swipeStartBrightness, dy, height);
                        WindowManager.LayoutParams lp = getWindow().getAttributes();
                        lp.screenBrightness = newBrightness;
                        getWindow().setAttributes(lp);
                        int pct = Math.round(newBrightness * 100f);
                        showTouchFeedback("☀ Độ sáng: " + pct + "%", Gravity.CENTER, false);
                        return true;
                    } else if (activeTouchGesture == TouchGestureMode.VOLUME && audioManager != null) {
                        int maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                        int newVol = PlayerTouchMath.calculateAdjustedVolume(
                                swipeStartVolume, maxVol, dy, height);
                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVol, 0);
                        int pct = maxVol > 0 ? Math.round((newVol * 100f) / maxVol) : 0;
                        showTouchFeedback(newVol == 0 ? "🔇 Tắt tiếng" : "🔊 Âm lượng: " + pct + "%",
                                Gravity.CENTER, false);
                        return true;
                    }

                    gestureDetector.onTouchEvent(event);
                    return true;

                case MotionEvent.ACTION_UP:
                    if (activeTouchGesture == TouchGestureMode.SEEK) {
                        isUserSeekingTimeline = false;
                        if (player != null && !isCurrentLive) {
                            seekToPositionMs(pendingSwipeSeekTargetMs, false);
                        }
                        hideTouchFeedbackDelayed(500);
                        scheduleHideHud();
                    } else if (activeTouchGesture == TouchGestureMode.BRIGHTNESS
                            || activeTouchGesture == TouchGestureMode.VOLUME) {
                        hideTouchFeedbackDelayed(600);
                    } else {
                        gestureDetector.onTouchEvent(event);
                    }
                    activeTouchGesture = TouchGestureMode.NONE;
                    return true;

                case MotionEvent.ACTION_CANCEL:
                    isUserSeekingTimeline = false;
                    activeTouchGesture = TouchGestureMode.NONE;
                    hideTouchFeedbackDelayed(300);
                    return true;
            }
            return gestureDetector.onTouchEvent(event);
        };

        if (playerView != null) {
            playerView.setOnTouchListener(videoTouchListener);
        }
        if (layoutHud != null) {
            layoutHud.setOnTouchListener(videoTouchListener);
        }
    }

    private void showTouchFeedback(String message, int gravity, boolean autoHide) {
        if (tvTouchFeedback == null) {
            return;
        }
        handler.removeCallbacks(hideTouchFeedbackRunnable);
        tvTouchFeedback.animate().cancel();
        tvTouchFeedback.animate().withEndAction(null);
        ViewGroup.LayoutParams rawLp = tvTouchFeedback.getLayoutParams();
        if (rawLp instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) rawLp;
            if (lp.gravity != gravity) {
                lp.gravity = gravity;
                tvTouchFeedback.setLayoutParams(lp);
            }
        }
        tvTouchFeedback.setText(message);
        tvTouchFeedback.setAlpha(1.0f);
        tvTouchFeedback.setVisibility(View.VISIBLE);
        if (autoHide) {
            hideTouchFeedbackDelayed(800);
        }
    }

    private void hideTouchFeedbackDelayed(long delayMs) {
        handler.removeCallbacks(hideTouchFeedbackRunnable);
        handler.postDelayed(hideTouchFeedbackRunnable, delayMs);
    }

    private void hideTouchFeedbackAnimated() {
        if (tvTouchFeedback == null || tvTouchFeedback.getVisibility() != View.VISIBLE) {
            return;
        }
        tvTouchFeedback.animate()
                .alpha(0.0f)
                .setDuration(220)
                .withEndAction(() -> {
                    if (tvTouchFeedback != null) {
                        tvTouchFeedback.setVisibility(View.GONE);
                        tvTouchFeedback.setAlpha(1.0f);
                    }
                })
                .start();
    }

    private void updateTimeline(long currentPos, long duration) {
        if (isCurrentLive) {
            if (tvCurrentTime != null) tvCurrentTime.setText("●");
            if (tvTimeSeparator != null) tvTimeSeparator.setVisibility(View.GONE);
            if (tvTotalDuration != null) tvTotalDuration.setText("TRỰC TIẾP");
            if (tvRemainingTime != null) tvRemainingTime.setVisibility(View.GONE);
            if (seekBarTimeline != null) seekBarTimeline.setProgress(1000);
            return;
        }
        if (isUserSeekingTimeline) {
            return;
        }
        long displayPos = currentPos;
        if (SystemClock.elapsedRealtime() < pendingSeekHoldUntilMs) {
            if (Math.abs(currentPos - pendingSeekHoldTargetMs) <= 1500L) {
                pendingSeekHoldUntilMs = 0L;
            } else {
                displayPos = pendingSeekHoldTargetMs;
            }
        }
        long effectiveDuration = duration > 0 ? duration : getEffectiveDurationMs();
        boolean showRemaining = DeviceUtils.isTv(this) || !DeviceUtils.isPortrait(this);
        if (tvTimeSeparator != null) {
            tvTimeSeparator.setVisibility(View.VISIBLE);
        }
        if (effectiveDuration > 0) {
            int progress = PlayerTouchMath.calculateProgressForPositionMs(
                    displayPos, seekBarTimeline.getMax(), effectiveDuration);
            seekBarTimeline.setProgress(progress);
            if (player != null) {
                long bufferedPos = Math.max(displayPos, player.getBufferedPosition());
                int secondary = PlayerTouchMath.calculateProgressForPositionMs(
                        bufferedPos, seekBarTimeline.getMax(), effectiveDuration);
                seekBarTimeline.setSecondaryProgress(secondary);
            }
            tvCurrentTime.setText(stringForTime(displayPos));
            tvTotalDuration.setText(stringForTime(effectiveDuration));
            if (tvRemainingTime != null) {
                if (showRemaining) {
                    long remainingMs = Math.max(0L, effectiveDuration - displayPos);
                    tvRemainingTime.setVisibility(View.VISIBLE);
                    tvRemainingTime.setText("Còn lại: " + stringForTime(remainingMs));
                } else {
                    tvRemainingTime.setVisibility(View.GONE);
                }
            }
        } else {
            tvCurrentTime.setText(stringForTime(displayPos));
            if (tvRemainingTime != null) {
                tvRemainingTime.setVisibility(View.GONE);
            }
        }
    }

    private String stringForTime(long timeMs) {
        if (timeMs < 0)
            timeMs = 0;
        long totalSeconds = (timeMs + 500) / 1000;
        long seconds = totalSeconds % 60;
        long minutes = (totalSeconds / 60) % 60;
        long hours = totalSeconds / 3600;
        formatBuilder.setLength(0);
        if (hours > 0) {
            return formatter.format("%d:%02d:%02d", hours, minutes, seconds).toString();
        } else {
            return formatter.format("%02d:%02d", minutes, seconds).toString();
        }
    }

    private void togglePlayPause() {
        if (player == null)
            return;
        if (player.isPlaying()) {
            player.pause();
            updatePlayPauseUi(false);
            showPlayPauseIndicator(false);
            showHud();
        } else {
            player.play();
            updatePlayPauseUi(true);
            showPlayPauseIndicator(true);
            scheduleHideHud();
        }
    }

    private void seekToPositionMs(long targetMs, boolean playIfPaused) {
        if (player == null)
            return;
        if (isCurrentLive) {
            Toast.makeText(this, "🔴 Đang phát trực tiếp", Toast.LENGTH_SHORT).show();
            return;
        }
        long dur = getEffectiveDurationMs();
        long target = Math.max(0L, targetMs);
        if (dur > 0 && target > dur) {
            target = dur;
        }
        pendingSeekHoldTargetMs = target;
        pendingSeekHoldUntilMs = SystemClock.elapsedRealtime() + 1200L;
        player.seekTo(target);
        if (playIfPaused && !player.isPlaying()) {
            player.play();
            updatePlayPauseUi(true);
        }
        updateTimeline(target, dur);
        showHud();
        scheduleHideHud();
    }

    private void seekRelative(long offsetMs) {
        if (player == null)
            return;
        if (isCurrentLive) {
            Toast.makeText(this, "🔴 Đang phát trực tiếp", Toast.LENGTH_SHORT).show();
            return;
        }
        long basePos = (SystemClock.elapsedRealtime() < pendingSeekHoldUntilMs)
                ? pendingSeekHoldTargetMs
                : Math.max(0L, player.getCurrentPosition());
        seekToPositionMs(basePos + offsetMs, false);
    }

    /**
     * SmartTube debounced progressive D-Pad seek:
     * Steps 1-3 = 10s, 4-7 = 30s, 8+ = 60s; updates timeline preview instantly and commits
     * a single ExoPlayer seekTo() 400ms after the user stops tapping.
     */
    private void handleDpadSeekStep(int direction) {
        if (player == null) {
            return;
        }
        if (isCurrentLive) {
            Toast.makeText(this, "🔴 Đang phát trực tiếp", Toast.LENGTH_SHORT).show();
            return;
        }
        long now = SystemClock.elapsedRealtime();
        long dur = getEffectiveDurationMs();
        if (dpadSeekPendingTargetMs >= 0L && dpadSeekLastDirection == direction && (now - dpadSeekLastPressElapsedMs) <= 1200L) {
            dpadSeekConsecutiveCount++;
        } else {
            dpadSeekConsecutiveCount = 1;
            dpadSeekLastDirection = direction;
            dpadSeekStartPosMs = (dpadSeekPendingTargetMs >= 0L)
                    ? dpadSeekPendingTargetMs
                    : (now < pendingSeekHoldUntilMs ? pendingSeekHoldTargetMs : Math.max(0L, player.getCurrentPosition()));
            if (dpadSeekPendingTargetMs < 0L) {
                dpadSeekPendingTargetMs = dpadSeekStartPosMs;
            }
        }
        dpadSeekLastPressElapsedMs = now;
        long stepMs = PlayerTouchMath.calculateProgressiveSeekDeltaMs(dpadSeekConsecutiveCount, direction);
        long nextTarget = Math.max(0L, dpadSeekPendingTargetMs + stepMs);
        if (dur > 0L && nextTarget > dur) {
            nextTarget = dur;
        }
        dpadSeekPendingTargetMs = nextTarget;
        pendingSeekHoldTargetMs = nextTarget;
        pendingSeekHoldUntilMs = now + 1500L;

        long totalDelta = nextTarget - dpadSeekStartPosMs;
        String arrow = totalDelta >= 0L ? "⏩ " : "⏪ ";
        String preview = arrow + stringForTime(nextTarget)
                + (dur > 0L ? " / " + stringForTime(dur) : "")
                + " (" + PlayerTouchMath.formatSignedDelta(totalDelta) + ")";
        showTouchFeedback(preview, Gravity.CENTER, false);
        updateTimeline(nextTarget, dur);
        showHud();
        scheduleHideHud();

        handler.removeCallbacks(commitDpadSeekRunnable);
        handler.postDelayed(commitDpadSeekRunnable, 400L);
    }

    private void showHud() {
        if (isCurrentlyInPipMode() || isAudioOnlyMode || isTouchLocked) {
            return;
        }
        layoutHud.animate().cancel();
        layoutHud.animate().withEndAction(null);
        updateHudLayoutState();
        layoutHud.setVisibility(View.VISIBLE);
        layoutHud.animate().alpha(1.0f).setDuration(200).start();
    }

    private void hideHud() {
        hideHudInternal(false);
    }

    private void hideHudInternal(boolean force) {
        boolean dialogOpen = (qualityDialog != null && qualityDialog.isShowing())
                || (activeDialog != null && activeDialog.isShowing());
        if (player != null && !dialogOpen && !isUserSeekingTimeline && (force || player.isPlaying())) {
            handler.removeCallbacks(hideControlsRunnable);
            layoutHud.animate().cancel();
            layoutHud.animate().alpha(0.0f).setDuration(200).withEndAction(() -> {
                if (layoutHud.getAlpha() <= 0.05f) {
                    layoutHud.setVisibility(View.GONE);
                    if (isSuggestionsExpanded) {
                        isSuggestionsExpanded = false;
                        updateHudLayoutState();
                    }
                }
            }).start();
        }
    }

    private void scheduleHideHud() {
        handler.removeCallbacks(hideControlsRunnable);
        handler.postDelayed(hideControlsRunnable, HIDE_CONTROLS_DELAY_MS);
    }

    private boolean isHudRow1ViewFocused() {
        return (btnPrevVideo != null && btnPrevVideo.isFocused())
                || (btnNextVideo != null && btnNextVideo.isFocused())
                || (btnAutoplayToggle != null && btnAutoplayToggle.isFocused())
                || (btnPlaybackSpeed != null && btnPlaybackSpeed.isFocused())
                || (btnAspectRatio != null && btnAspectRatio.isFocused())
                || (btnCenterSetting != null && btnCenterSetting.isFocused())
                || (btnSearchInPlayer != null && btnSearchInPlayer.isFocused());
    }

    private boolean isHudRow2ViewFocused() {
        return (btnPlayPause != null && btnPlayPause.isFocused())
                || (ivHudChannelAvatar != null && ivHudChannelAvatar.isFocused())
                || (btnHudLike != null && btnHudLike.isFocused())
                || (btnHudDislike != null && btnHudDislike.isFocused())
                || (btnSubtitles != null && btnSubtitles.isFocused())
                || (btnFavorite != null && btnFavorite.isFocused())
                || (btnAudioOnly != null && btnAudioOnly.isFocused())
                || (btnHudInfo != null && btnHudInfo.isFocused())
                || (btnTvErrorLog != null && btnTvErrorLog.isFocused())
                || (btnSleepTimer != null && btnSleepTimer.isFocused());
    }

    private boolean isAnySuggestionRecyclerFocused() {
        return (rvPlaylistVideos != null && rvPlaylistVideos.hasFocus())
                || (rvRelatedVideos != null && rvRelatedVideos.hasFocus());
    }

    private boolean isHudActionView(View v) {
        return v == btnBackTop || v == btnPrevVideo || v == btnNextVideo
                || v == btnAutoplayToggle || v == btnPlaybackSpeed
                || v == btnAspectRatio || v == btnCenterSetting || v == btnSearchInPlayer
                || v == btnPlayPause || v == ivHudChannelAvatar
                || v == btnHudLike || v == btnHudDislike
                || v == btnSubtitles || v == btnFavorite || v == btnAudioOnly
                || v == btnHudInfo || v == btnTvErrorLog || v == btnSleepTimer
                || v == btnPhonePiP || v == btnPhoneTouchLock
                || v == btnFullscreenToggle || v == layoutHudTeaser;
    }

    private boolean isSeekBarFocusableNow() {
        return !isCurrentLive && seekBarTimeline != null && seekBarTimeline.isEnabled() && seekBarTimeline.isFocusable();
    }

    // Android TV Remote Control Key Handler
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (isAudioOnlyMode) {
            if (keyCode == KeyEvent.KEYCODE_VOLUME_UP
                    || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
                    || keyCode == KeyEvent.KEYCODE_VOLUME_MUTE) {
                return super.onKeyDown(keyCode, event);
            }
            if (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
                togglePlayPause();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_MEDIA_NEXT) {
                playNextVideo();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS) {
                playPreviousVideo();
                return true;
            }
            setAudioOnlyMode(false);
            return true;
        }
        if (isUpNextVisible) {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                cancelUpNextCountdown();
                showHud();
                if (btnPlayPause != null) btnPlayPause.requestFocus();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT && btnUpNextCancel != null) {
                btnUpNextCancel.requestFocus();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && btnUpNextPlayNow != null) {
                btnUpNextPlayNow.requestFocus();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                View focused = getCurrentFocus();
                if (focused == btnUpNextCancel) {
                    btnUpNextCancel.performClick();
                } else if (btnUpNextPlayNow != null) {
                    btnUpNextPlayNow.performClick();
                }
                return true;
            }
        }

        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (layoutHud.getVisibility() == View.VISIBLE) {
                    if (isAnySuggestionRecyclerFocused()) {
                        return super.onKeyDown(keyCode, event);
                    }
                    View focused = getCurrentFocus();
                    if (focused != null && isHudActionView(focused)) {
                        focused.performClick();
                        return true;
                    }
                }
                togglePlayPause();
                return true;

            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                togglePlayPause();
                return true;

            case KeyEvent.KEYCODE_MEDIA_PLAY:
                if (player != null && !player.isPlaying()) {
                    togglePlayPause();
                }
                return true;

            case KeyEvent.KEYCODE_MEDIA_PAUSE:
                if (player != null && player.isPlaying()) {
                    togglePlayPause();
                }
                return true;

            case KeyEvent.KEYCODE_MEDIA_NEXT:
                playNextVideo();
                return true;

            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                playPreviousVideo();
                return true;

            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (layoutHud.getVisibility() == View.VISIBLE && seekBarTimeline != null && seekBarTimeline.isFocused()) {
                    handleDpadSeekStep(-1);
                    return true;
                }
                if (layoutHud.getVisibility() == View.VISIBLE &&
                        (isHudRow1ViewFocused() || isHudRow2ViewFocused()
                                || (btnBackTop != null && btnBackTop.isFocused())
                                || isAnySuggestionRecyclerFocused())) {
                    scheduleHideHud();
                    return super.onKeyDown(keyCode, event);
                }
                handleDpadSeekStep(-1);
                return true;

            case KeyEvent.KEYCODE_MEDIA_REWIND:
                handleDpadSeekStep(-1);
                return true;

            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (layoutHud.getVisibility() == View.VISIBLE && seekBarTimeline != null && seekBarTimeline.isFocused()) {
                    handleDpadSeekStep(1);
                    return true;
                }
                if (layoutHud.getVisibility() == View.VISIBLE &&
                        (isHudRow1ViewFocused() || isHudRow2ViewFocused()
                                || (btnBackTop != null && btnBackTop.isFocused())
                                || isAnySuggestionRecyclerFocused())) {
                    scheduleHideHud();
                    return super.onKeyDown(keyCode, event);
                }
                handleDpadSeekStep(1);
                return true;

            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                handleDpadSeekStep(1);
                return true;

            case KeyEvent.KEYCODE_DPAD_UP:
                showHud();
                if (rvRelatedVideos != null && rvRelatedVideos.hasFocus()) {
                    focusFirstRecyclerChild(rvPlaylistVideos);
                    if (layoutRelatedSection instanceof android.widget.ScrollView) {
                        layoutRelatedSection.post(() -> ((android.widget.ScrollView) layoutRelatedSection).fullScroll(View.FOCUS_UP));
                    }
                } else if (rvPlaylistVideos != null && rvPlaylistVideos.hasFocus()) {
                    setSuggestionsExpanded(false);
                    if (btnPlayPause != null) btnPlayPause.requestFocus();
                } else if (isHudRow2ViewFocused()) {
                    if (isSeekBarFocusableNow()) {
                        seekBarTimeline.requestFocus();
                    } else if (!isSuggestionsExpanded && btnCenterSetting != null) {
                        btnCenterSetting.requestFocus();
                    } else if (btnBackTop != null) {
                        btnBackTop.requestFocus();
                    }
                } else if (seekBarTimeline != null && seekBarTimeline.isFocused()) {
                    if (!isSuggestionsExpanded && btnCenterSetting != null) {
                        btnCenterSetting.requestFocus();
                    } else if (btnBackTop != null) {
                        btnBackTop.requestFocus();
                    }
                } else if (isHudRow1ViewFocused()) {
                    if (btnBackTop != null) btnBackTop.requestFocus();
                } else if (btnPlayPause != null) {
                    btnPlayPause.requestFocus();
                }
                scheduleHideHud();
                return true;

            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (layoutHud.getVisibility() != View.VISIBLE) {
                    showHud();
                    if (btnPlayPause != null) btnPlayPause.requestFocus();
                    scheduleHideHud();
                    return true;
                }
                if (btnBackTop != null && btnBackTop.isFocused()) {
                    if (!isSuggestionsExpanded && btnPrevVideo != null) {
                        btnPrevVideo.requestFocus();
                    } else if (isSeekBarFocusableNow()) {
                        seekBarTimeline.requestFocus();
                    } else if (btnPlayPause != null) {
                        btnPlayPause.requestFocus();
                    }
                } else if (isHudRow1ViewFocused()) {
                    if (isSeekBarFocusableNow()) {
                        seekBarTimeline.requestFocus();
                    } else if (btnPlayPause != null) {
                        btnPlayPause.requestFocus();
                    }
                } else if (seekBarTimeline != null && seekBarTimeline.isFocused()) {
                    if (btnPlayPause != null) btnPlayPause.requestFocus();
                } else if (isHudRow2ViewFocused()) {
                    if (!relatedVideosList.isEmpty() && (DeviceUtils.isTv(this) || !DeviceUtils.isPortrait(this))) {
                        setSuggestionsExpanded(true);
                        if (rvPlaylistVideos != null) {
                            rvPlaylistVideos.post(() -> focusFirstRecyclerChild(rvPlaylistVideos));
                        }
                    } else {
                        hideHud();
                    }
                } else if (rvPlaylistVideos != null && rvPlaylistVideos.hasFocus()) {
                    if (rvRelatedVideos != null && relatedVideoAdapter != null && relatedVideoAdapter.getItemCount() > 0) {
                        focusFirstRecyclerChild(rvRelatedVideos);
                        if (layoutRelatedSection instanceof android.widget.ScrollView) {
                            layoutRelatedSection.post(() -> ((android.widget.ScrollView) layoutRelatedSection).fullScroll(View.FOCUS_DOWN));
                        }
                    }
                } else if (rvRelatedVideos != null && rvRelatedVideos.hasFocus()) {
                    // Keep browsing row 2
                } else if (btnPlayPause != null) {
                    btnPlayPause.requestFocus();
                }
                scheduleHideHud();
                return true;

            case KeyEvent.KEYCODE_MENU:
            case KeyEvent.KEYCODE_SETTINGS:
                showQualityDialog();
                return true;

            case KeyEvent.KEYCODE_BACK:
                if (activeDialog != null && activeDialog.isShowing()) {
                    activeDialog.dismiss();
                    return true;
                }
                if (qualityDialog != null && qualityDialog.isShowing()) {
                    qualityDialog.dismiss();
                    return true;
                }
                if (isSuggestionsExpanded) {
                    setSuggestionsExpanded(false);
                    if (btnPlayPause != null) btnPlayPause.requestFocus();
                    scheduleHideHud();
                    return true;
                }
                if (layoutHud.getVisibility() == View.VISIBLE && player != null && player.isPlaying()
                        && DeviceUtils.isTv(this)) {
                    hideHud();
                    return true;
                }
                if (!DeviceUtils.isTv(this) && !DeviceUtils.isPortrait(this)) {
                    handler.removeCallbacks(releasePortraitLockRunnable);
                    setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
                    handler.postDelayed(releasePortraitLockRunnable, 1500L);
                    return true;
                }
                finish();
                return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onBackPressed() {
        if (isAudioOnlyMode) {
            setAudioOnlyMode(false);
            return;
        }
        if (isUpNextVisible) {
            cancelUpNextCountdown();
            showHud();
            return;
        }
        if (!DeviceUtils.isTv(this) && !DeviceUtils.isPortrait(this)) {
            handler.removeCallbacks(releasePortraitLockRunnable);
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
            handler.postDelayed(releasePortraitLockRunnable, 1500L);
            return;
        }
        super.onBackPressed();
    }

    private int dpToPx(int dp) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(dp * density);
    }

    private void setImmersiveSystemUi(boolean immersive) {
        try {
            View decor = getWindow().getDecorView();
            if (decor == null) return;
            if (immersive) {
                decor.setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_FULLSCREEN);
            } else {
                decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
            }
        } catch (Throwable ignored) {
        }
    }

    private void applyOrientationLayout(boolean isPortrait) {
        if (isCurrentlyInPipMode()) {
            if (layoutPortraitDetails != null) layoutPortraitDetails.setVisibility(View.GONE);
            if (layoutHud != null) layoutHud.setVisibility(View.GONE);
            if (layoutVideoContainer != null) {
                ViewGroup.LayoutParams lp = layoutVideoContainer.getLayoutParams();
                if (lp != null) {
                    lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    layoutVideoContainer.setLayoutParams(lp);
                }
            }
            return;
        }

        if (DeviceUtils.isTv(this)) {
            if (layoutPortraitDetails != null)
                layoutPortraitDetails.setVisibility(View.GONE);
            if (btnFullscreenToggle != null)
                btnFullscreenToggle.setVisibility(View.GONE);
            if (layoutVideoContainer != null) {
                ViewGroup.LayoutParams lp = layoutVideoContainer.getLayoutParams();
                if (lp != null) {
                    lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    layoutVideoContainer.setLayoutParams(lp);
                }
            }
            setImmersiveSystemUi(true);
            updateHudLayoutState();
            return;
        }

        if (isPortrait) {
            isSuggestionsExpanded = false;
            setImmersiveSystemUi(false);
            // Docked 16:9 player at top
            if (layoutVideoContainer != null) {
                ViewGroup.LayoutParams lp = layoutVideoContainer.getLayoutParams();
                if (lp != null) {
                    int screenWidth = getResources().getDisplayMetrics().widthPixels;
                    int height = Math.round(screenWidth * 9f / 16f);
                    if (height < dpToPx(180))
                        height = dpToPx(210);
                    lp.height = height;
                    layoutVideoContainer.setLayoutParams(lp);
                }
            }
            if (layoutPortraitDetails != null) {
                layoutPortraitDetails.setVisibility(View.VISIBLE);
            }
            if (btnFullscreenToggle != null) {
                btnFullscreenToggle.setVisibility(View.VISIBLE);
                btnFullscreenToggle.setImageResource(R.drawable.ic_st_fullscreen);
            }
            updateHudLayoutState();
            bindPortraitDetails();
            updatePortraitButtons();
        } else {
            // Fullscreen 100% video player with immersive bars hidden
            setImmersiveSystemUi(true);
            if (layoutVideoContainer != null) {
                ViewGroup.LayoutParams lp = layoutVideoContainer.getLayoutParams();
                if (lp != null) {
                    lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    layoutVideoContainer.setLayoutParams(lp);
                }
            }
            if (layoutPortraitDetails != null) {
                layoutPortraitDetails.setVisibility(View.GONE);
            }
            if (btnFullscreenToggle != null) {
                btnFullscreenToggle.setVisibility(View.VISIBLE);
                btnFullscreenToggle.setImageResource(R.drawable.ic_st_fullscreen_exit);
            }
            updateHudLayoutState();
        }
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (isPipSupported() && player != null && player.isPlaying() && !isFinishing() && !isChangingConfigurations()) {
            enterPipIfSupported();
        }
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
        if (isInPictureInPictureMode) {
            cancelUpNextCountdown();
            if (layoutHud != null) layoutHud.setVisibility(View.GONE);
            if (layoutPortraitDetails != null) layoutPortraitDetails.setVisibility(View.GONE);
            if (layoutVideoContainer != null) {
                ViewGroup.LayoutParams lp = layoutVideoContainer.getLayoutParams();
                if (lp != null) {
                    lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    layoutVideoContainer.setLayoutParams(lp);
                }
            }
        } else {
            applyOrientationLayout(newConfig.orientation == Configuration.ORIENTATION_PORTRAIT);
            showHud();
            scheduleHideHud();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyOrientationLayout(newConfig.orientation == Configuration.ORIENTATION_PORTRAIT);
    }

    private void updatePortraitButtons() {
        updateSubtitlesButtonUi();
        if (btnPortraitFavorite != null && videoItem != null && !dbExecutor.isShutdown()) {
            final String targetVid = videoItem.getVideoId();
            final int loadGen = videoLoadGeneration;
            dbExecutor.execute(() -> {
                try {
                    final boolean isFav = HistoryDbHelper.getInstance(PlayerActivity.this)
                            .isFavorite(targetVid);
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed() || loadGen != videoLoadGeneration) return;
                        if (btnPortraitFavorite != null) {
                            btnPortraitFavorite.setText(isFav ? "❤️ Đã thích" : "🤍 Yêu thích");
                            btnPortraitFavorite.setTextColor(isFav ? getResources().getColor(R.color.youtube_red)
                                    : getResources().getColor(R.color.text_white));
                        }
                    });
                } catch (Throwable ignored) {
                }
            });
        }
        updateQualityButtonsUi();
        if (btnPortraitSpeed != null && currentSpeedIndex >= 0 && currentSpeedIndex < SPEED_LABELS.length) {
            btnPortraitSpeed.setText(SPEED_LABELS[currentSpeedIndex]);
        }
    }

    private void bindPortraitDetails() {
        if (videoItem == null)
            return;
        if (tvPortraitTitle != null) {
            String displayTitle = !enrichedTitle.isEmpty() ? enrichedTitle : videoItem.getTitle();
            tvPortraitTitle.setText(displayTitle);
        }
        if (tvPortraitMeta != null) {
            String views = !enrichedViewCountText.isEmpty() ? enrichedViewCountText : videoItem.getViewCount();
            String pub = !enrichedPublishDate.isEmpty() ? enrichedPublishDate : videoItem.getPublishedTime();
            String meta = formatPlayerMetaLine("", views, pub);
            if (!enrichedLikeCount.isEmpty() || !enrichedDislikeCount.isEmpty()) {
                String votes = "👍 " + (enrichedLikeCount.isEmpty() ? "--" : enrichedLikeCount)
                        + (!enrichedDislikeCount.isEmpty() ? " • 👎 " + enrichedDislikeCount : "");
                meta = meta.isEmpty() ? votes : (meta + " • " + votes);
            }
            if (meta.isEmpty()) {
                meta = "YouTube Video";
            }
            tvPortraitMeta.setText(meta);
        }
        if (tvPortraitChannelName != null) {
            String displayChannel = !enrichedChannel.isEmpty() ? enrichedChannel : videoItem.getChannelTitle();
            tvPortraitChannelName.setText(displayChannel);
        }
        if (tvPortraitChannelSubCount != null) {
            tvPortraitChannelSubCount.setText(!enrichedSubscriberCount.isEmpty()
                    ? enrichedSubscriberCount + " • Bấm xem kênh"
                    : "Bấm để xem trang kênh");
        }
        if (ivPortraitChannelAvatar != null) {
            String avatarUrl = !enrichedChannelAvatar.isEmpty() ? enrichedChannelAvatar : videoItem.getChannelAvatarUrl();
            if (avatarUrl != null && !avatarUrl.isEmpty()) {
                try {
                    Glide.with(this)
                            .asBitmap()
                            .load(avatarUrl)
                            .override(76, 76)
                            .circleCrop()
                            .placeholder(R.drawable.bg_channel_avatar_placeholder)
                            .error(R.drawable.bg_channel_avatar_placeholder)
                            .into(ivPortraitChannelAvatar);
                } catch (Throwable t) {
                    ivPortraitChannelAvatar.setImageResource(R.drawable.bg_channel_avatar_placeholder);
                }
            } else {
                ivPortraitChannelAvatar.setImageResource(R.drawable.bg_channel_avatar_placeholder);
            }
        }
        updateSubscribeUi();
    }

    private void updateSubscribeUi() {
        if (btnPortraitSubscribe != null) {
            if (isSubscribed) {
                btnPortraitSubscribe.setText("ĐÃ ĐĂNG KÝ ✓");
                btnPortraitSubscribe.setBackgroundResource(R.drawable.bg_subscribed_btn);
                btnPortraitSubscribe.setTextColor(0xFFAAAAAA);
            } else {
                btnPortraitSubscribe.setText("ĐĂNG KÝ");
                btnPortraitSubscribe.setBackgroundResource(R.drawable.bg_subscribe_btn);
                btnPortraitSubscribe.setTextColor(0xFFFFFFFF);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (player != null) {
            player.setVolume(1.0f);
        }
        handler.removeCallbacks(updateProgressRunnable);
        handler.post(updateProgressRunnable);
        handler.removeCallbacks(updateClockRunnable);
        handler.post(updateClockRunnable);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(updateProgressRunnable);
        handler.removeCallbacks(updateClockRunnable);
        saveCurrentPlaybackPositionAsync();
        // On API < 24 (KitKat/Lollipop/Marshmallow) pause in onPause; on API 24+ pause in onStop so PiP/Split-Screen keeps playing
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N && player != null) {
            player.pause();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        cancelUpNextCountdown();
        saveCurrentPlaybackPositionAsync();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && player != null) {
            player.pause();
        }
    }

    @Override
    protected void onDestroy() {
        videoLoadGeneration++;
        decoderAttemptGeneration++;
        SleepTimerManager.getInstance().removeListener(sleepTimerListener);
        YouTubeApi.getInstance().cancelCallsByTag(YouTubeApi.TAG_RELATED_CALL);
        handler.removeCallbacksAndMessages(null);
        if (qualityDialog != null && qualityDialog.isShowing()) {
            try {
                qualityDialog.dismiss();
            } catch (Throwable ignored) {}
        }
        qualityDialog = null;
        if (activeDialog != null && activeDialog.isShowing()) {
            try {
                activeDialog.dismiss();
            } catch (Throwable ignored) {}
        }
        activeDialog = null;
        if (playerView != null) {
            playerView.setPlayer(null);
        }
        if (player != null) {
            player.release();
            player = null;
        }
        dbExecutor.shutdown();
        super.onDestroy();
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
}
