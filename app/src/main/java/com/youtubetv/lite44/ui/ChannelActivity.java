package com.youtubetv.lite44.ui;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.youtubetv.lite44.R;
import com.youtubetv.lite44.adapter.VideoGridAdapter;
import com.youtubetv.lite44.db.HistoryDbHelper;
import com.youtubetv.lite44.model.ChannelPageResult;
import com.youtubetv.lite44.model.VideoItem;
import com.youtubetv.lite44.network.YouTubeApi;
import com.youtubetv.lite44.util.DeviceUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Full YouTube Channel Page backed by InnerTube {@code /browse} with Videos/Shorts/Live tabs,
 * infinite scroll continuation pagination, and local SQLite channel subscription (no Google login needed).
 */
public class ChannelActivity extends AppCompatActivity {
    public static final String EXTRA_CHANNEL_ID = "extra_channel_id";
    public static final String EXTRA_CHANNEL_TITLE = "extra_channel_title";
    public static final String EXTRA_CHANNEL_AVATAR = "extra_channel_avatar";
    public static final String EXTRA_SUBSCRIBER_COUNT = "extra_subscriber_count";

    private static final int TAB_VIDEOS = 0;
    private static final int TAB_SHORTS = 1;
    private static final int TAB_LIVE = 2;

    private TextView btnChannelBack;
    private ImageView ivChannelHeaderAvatar;
    private TextView tvChannelHeaderTitle;
    private TextView tvChannelHeaderSubs;
    private TextView btnChannelSubscribe;
    private TextView tabChannelVideos;
    private TextView tabChannelShorts;
    private TextView tabChannelLive;
    private ProgressBar pbChannelLoading;
    private ProgressBar pbChannelMore;
    private TextView tvChannelEmpty;
    private RecyclerView rvChannelVideos;

    private VideoGridAdapter adapter;
    private final List<VideoItem> currentVideos = new ArrayList<>();
    private final Set<String> seenIds = new HashSet<>();

    private String channelId = "";
    private String channelTitle = "";
    private String channelAvatar = "";
    private String subscriberCount = "";
    private String videosTabParams = "";
    private String shortsTabParams = "";
    private String liveTabParams = "";
    private String nextContinuation = "";
    private int activeTab = TAB_VIDEOS;
    private boolean isSubscribed = false;
    private boolean isLoadingMore = false;
    private int requestToken = 0;

    private final ExecutorService dbExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "yt-channel-db");
        t.setDaemon(true);
        return t;
    });

    public static void start(Context context, String channelId, String channelTitle, String avatarUrl, String subCount) {
        if (context == null) return;
        Intent intent = new Intent(context, ChannelActivity.class);
        intent.putExtra(EXTRA_CHANNEL_ID, channelId != null ? channelId : "");
        intent.putExtra(EXTRA_CHANNEL_TITLE, channelTitle != null ? channelTitle : "");
        intent.putExtra(EXTRA_CHANNEL_AVATAR, avatarUrl != null ? avatarUrl : "");
        intent.putExtra(EXTRA_SUBSCRIBER_COUNT, subCount != null ? subCount : "");
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_channel);

        channelId = getIntent().getStringExtra(EXTRA_CHANNEL_ID);
        channelTitle = getIntent().getStringExtra(EXTRA_CHANNEL_TITLE);
        channelAvatar = getIntent().getStringExtra(EXTRA_CHANNEL_AVATAR);
        subscriberCount = getIntent().getStringExtra(EXTRA_SUBSCRIBER_COUNT);
        if (channelId == null) channelId = "";
        if (channelTitle == null) channelTitle = "";
        if (channelAvatar == null) channelAvatar = "";
        if (subscriberCount == null) subscriberCount = "";

        initViews();
        bindHeaderMeta();
        refreshSubscriptionStateAsync();
        loadChannelTab(TAB_VIDEOS);
    }

    private void initViews() {
        btnChannelBack = findViewById(R.id.btnChannelBack);
        ivChannelHeaderAvatar = findViewById(R.id.ivChannelHeaderAvatar);
        tvChannelHeaderTitle = findViewById(R.id.tvChannelHeaderTitle);
        tvChannelHeaderSubs = findViewById(R.id.tvChannelHeaderSubs);
        btnChannelSubscribe = findViewById(R.id.btnChannelSubscribe);
        tabChannelVideos = findViewById(R.id.tabChannelVideos);
        tabChannelShorts = findViewById(R.id.tabChannelShorts);
        tabChannelLive = findViewById(R.id.tabChannelLive);
        pbChannelLoading = findViewById(R.id.pbChannelLoading);
        pbChannelMore = findViewById(R.id.pbChannelMore);
        tvChannelEmpty = findViewById(R.id.tvChannelEmpty);
        rvChannelVideos = findViewById(R.id.rvChannelVideos);

        btnChannelBack.setOnClickListener(v -> finish());
        btnChannelSubscribe.setOnClickListener(v -> toggleSubscription());
        tabChannelVideos.setOnClickListener(v -> loadChannelTab(TAB_VIDEOS));
        tabChannelShorts.setOnClickListener(v -> loadChannelTab(TAB_SHORTS));
        tabChannelLive.setOnClickListener(v -> loadChannelTab(TAB_LIVE));

        setupFocusScale(btnChannelBack);
        setupFocusScale(btnChannelSubscribe);
        setupTabFocus(tabChannelVideos, TAB_VIDEOS);
        setupTabFocus(tabChannelShorts, TAB_SHORTS);
        setupTabFocus(tabChannelLive, TAB_LIVE);

        int spanCount = DeviceUtils.getOptimalGridSpanCount(this);
        final GridLayoutManager lm = new GridLayoutManager(this, spanCount);
        rvChannelVideos.setLayoutManager(lm);
        adapter = new VideoGridAdapter(item -> openVideo(item, false));
        adapter.setOnVideoLongClickListener(this::showCardMenu);
        adapter.setNavigationTargetIds(spanCount, 0, R.id.tabChannelVideos);
        rvChannelVideos.setAdapter(adapter);

        // Infinite scroll continuation loader
        rvChannelVideos.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (dy <= 0 || isLoadingMore || nextContinuation.isEmpty()) return;
                int visibleCount = lm.getChildCount();
                int totalCount = lm.getItemCount();
                int firstVisible = lm.findFirstVisibleItemPosition();
                if ((visibleCount + firstVisible) >= totalCount - 4) {
                    loadNextContinuationPage();
                }
            }
        });
    }

    private void setupFocusScale(View v) {
        if (v == null) return;
        v.setOnFocusChangeListener((view, hasFocus) ->
                view.animate().scaleX(hasFocus ? 1.06f : 1.0f).scaleY(hasFocus ? 1.06f : 1.0f).setDuration(100).start());
    }

    private void setupTabFocus(final TextView tv, final int tabIndex) {
        if (tv == null) return;
        tv.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                tv.setTextColor(Color.parseColor("#0F0F0F"));
                v.animate().scaleX(1.06f).scaleY(1.06f).setDuration(100).start();
            } else {
                tv.setTextColor(activeTab == tabIndex ? Color.parseColor("#00E5FF") : Color.WHITE);
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(100).start();
            }
        });
    }

    private void updateTabColors() {
        applyTabStyle(tabChannelVideos, activeTab == TAB_VIDEOS);
        applyTabStyle(tabChannelShorts, activeTab == TAB_SHORTS);
        applyTabStyle(tabChannelLive, activeTab == TAB_LIVE);
    }

    private static void applyTabStyle(TextView tv, boolean selected) {
        if (tv == null) return;
        if (tv.hasFocus()) {
            tv.setTextColor(Color.parseColor("#0F0F0F"));
        } else {
            tv.setTextColor(selected ? Color.parseColor("#00E5FF") : Color.WHITE);
        }
    }

    private void bindHeaderMeta() {
        tvChannelHeaderTitle.setText(channelTitle.isEmpty() ? "Kênh YouTube" : channelTitle);
        tvChannelHeaderSubs.setText(subscriberCount.isEmpty() ? "Kênh YouTube" : subscriberCount);
        if (!channelAvatar.isEmpty()) {
            try {
                Glide.with(this)
                        .asBitmap()
                        .load(channelAvatar)
                        .override(88, 88)
                        .circleCrop()
                        .placeholder(R.drawable.bg_channel_avatar_placeholder)
                        .into(ivChannelHeaderAvatar);
            } catch (Throwable ignored) {
            }
        }
        updateSubscribeButtonUi();
    }

    private void updateSubscribeButtonUi() {
        if (btnChannelSubscribe == null) return;
        btnChannelSubscribe.setVisibility(channelId.isEmpty() ? View.GONE : View.VISIBLE);
        if (isSubscribed) {
            btnChannelSubscribe.setText("ĐÃ ĐĂNG KÝ ✓");
            btnChannelSubscribe.setBackgroundResource(R.drawable.bg_subscribed_btn);
            btnChannelSubscribe.setTextColor(0xFFCCCCCC);
        } else {
            btnChannelSubscribe.setText("ĐĂNG KÝ");
            btnChannelSubscribe.setBackgroundResource(R.drawable.bg_subscribe_btn);
            btnChannelSubscribe.setTextColor(Color.WHITE);
        }
    }

    private void refreshSubscriptionStateAsync() {
        if (channelId.isEmpty() || dbExecutor.isShutdown()) return;
        final String cid = channelId;
        dbExecutor.execute(() -> {
            final boolean sub = HistoryDbHelper.getInstance(ChannelActivity.this).isSubscribed(cid);
            final java.util.Map<String, Integer> prog = HistoryDbHelper.getInstance(ChannelActivity.this).getRecentWatchProgressMap();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                isSubscribed = sub;
                updateSubscribeButtonUi();
                if (adapter != null) {
                    adapter.setWatchProgressMap(prog);
                    adapter.notifyDataSetChanged();
                }
            });
        });
    }

    private void toggleSubscription() {
        if (channelId.isEmpty() || dbExecutor.isShutdown()) return;
        final String cid = channelId;
        final String title = channelTitle;
        final String avatar = channelAvatar;
        final String subs = subscriberCount;
        dbExecutor.execute(() -> {
            final boolean added = HistoryDbHelper.getInstance(ChannelActivity.this)
                    .toggleSubscription(cid, title, avatar, subs);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                isSubscribed = added;
                updateSubscribeButtonUi();
                Toast.makeText(ChannelActivity.this,
                        added ? "✓ Đã đăng ký kênh " + title : "Đã hủy đăng ký kênh",
                        Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void loadChannelTab(int tab) {
        activeTab = tab;
        updateTabColors();
        final int token = ++requestToken;
        nextContinuation = "";
        isLoadingMore = false;
        currentVideos.clear();
        seenIds.clear();
        adapter.setVideos(currentVideos);
        pbChannelLoading.setVisibility(View.VISIBLE);
        pbChannelMore.setVisibility(View.GONE);
        tvChannelEmpty.setVisibility(View.GONE);
        YouTubeApi.getInstance().cancelCallsByTag(YouTubeApi.TAG_CHANNEL_CALL);

        if (channelId.isEmpty()) {
            // Fallback search by channel title if channelId wasn't passed
            String suffix = tab == TAB_SHORTS ? " #shorts" : (tab == TAB_LIVE ? " trực tiếp live" : "");
            YouTubeApi.getInstance().searchVideosWithTag(channelTitle + suffix, YouTubeApi.TAG_CHANNEL_CALL,
                    new YouTubeApi.ApiCallback<List<VideoItem>>() {
                        @Override
                        public void onSuccess(List<VideoItem> result) {
                            if (isFinishing() || isDestroyed() || token != requestToken) return;
                            pbChannelLoading.setVisibility(View.GONE);
                            appendUnique(result);
                            if (channelId.isEmpty()) {
                                for (VideoItem v : currentVideos) {
                                    if (!v.getChannelId().isEmpty()) {
                                        channelId = v.getChannelId();
                                        refreshSubscriptionStateAsync();
                                        break;
                                    }
                                }
                            }
                            renderVideosState();
                        }

                        @Override
                        public void onError(String error) {
                            if (isFinishing() || isDestroyed() || token != requestToken) return;
                            pbChannelLoading.setVisibility(View.GONE);
                            tvChannelEmpty.setText("Lỗi tải video kênh: " + error);
                            tvChannelEmpty.setVisibility(View.VISIBLE);
                        }
                    });
            return;
        }

        // Standard YouTube channel browse tab params when not yet discovered from initial response
        String params = "";
        if (tab == TAB_VIDEOS) {
            params = !videosTabParams.isEmpty() ? videosTabParams : "EgZ2aWRlb3PyBgQKAjoA";
        } else if (tab == TAB_SHORTS) {
            params = !shortsTabParams.isEmpty() ? shortsTabParams : "EgZzaG9ydHPyBgUKA5oBAA%3D%3D";
        } else if (tab == TAB_LIVE) {
            params = !liveTabParams.isEmpty() ? liveTabParams : "EgdzdHJlYW1z8gYECgJ6AA%3D%3D";
        }

        YouTubeApi.getInstance().browseChannel(channelId, params, null, new YouTubeApi.ApiCallback<ChannelPageResult>() {
            @Override
            public void onSuccess(ChannelPageResult res) {
                if (isFinishing() || isDestroyed() || token != requestToken) return;
                pbChannelLoading.setVisibility(View.GONE);
                if (res != null) {
                    if (!res.title.isEmpty()) channelTitle = res.title;
                    if (!res.subscriberCountText.isEmpty()) subscriberCount = res.subscriberCountText;
                    if (!res.avatarUrl.isEmpty()) channelAvatar = res.avatarUrl;
                    if (!res.videosTabParams.isEmpty()) videosTabParams = res.videosTabParams;
                    if (!res.shortsTabParams.isEmpty()) shortsTabParams = res.shortsTabParams;
                    if (!res.liveTabParams.isEmpty()) liveTabParams = res.liveTabParams;
                    nextContinuation = res.continuationToken;
                    bindHeaderMeta();
                    appendUnique(res.videos);
                }
                renderVideosState();
            }

            @Override
            public void onError(String error) {
                if (isFinishing() || isDestroyed() || token != requestToken) return;
                pbChannelLoading.setVisibility(View.GONE);
                tvChannelEmpty.setText("Không tải được mục này (" + error + ")");
                tvChannelEmpty.setVisibility(View.VISIBLE);
            }
        });
    }

    private void loadNextContinuationPage() {
        if (isLoadingMore || nextContinuation.isEmpty()) return;
        isLoadingMore = true;
        pbChannelMore.setVisibility(View.VISIBLE);
        final int token = requestToken;
        final String cont = nextContinuation;
        nextContinuation = "";

        YouTubeApi.getInstance().browseChannel(channelId, null, cont, new YouTubeApi.ApiCallback<ChannelPageResult>() {
            @Override
            public void onSuccess(ChannelPageResult res) {
                if (isFinishing() || isDestroyed() || token != requestToken) return;
                isLoadingMore = false;
                pbChannelMore.setVisibility(View.GONE);
                if (res != null) {
                    nextContinuation = res.continuationToken;
                    appendUnique(res.videos);
                    adapter.setVideos(currentVideos);
                }
            }

            @Override
            public void onError(String error) {
                if (isFinishing() || isDestroyed() || token != requestToken) return;
                isLoadingMore = false;
                pbChannelMore.setVisibility(View.GONE);
            }
        });
    }

    private void appendUnique(List<VideoItem> list) {
        if (list == null) return;
        for (VideoItem v : list) {
            if (v != null && !v.getVideoId().isEmpty() && seenIds.add(v.getVideoId())) {
                if (v.getChannelId().isEmpty() && !channelId.isEmpty()) {
                    v.setChannelId(channelId);
                }
                if (v.getChannelTitle().isEmpty() && !channelTitle.isEmpty()) {
                    v.setChannelTitle(channelTitle);
                }
                currentVideos.add(v);
            }
        }
    }

    private void renderVideosState() {
        if (currentVideos.isEmpty()) {
            tvChannelEmpty.setText("Kênh chưa có video nào trong mục này");
            tvChannelEmpty.setVisibility(View.VISIBLE);
        } else {
            tvChannelEmpty.setVisibility(View.GONE);
            adapter.setVideos(currentVideos);
            rvChannelVideos.post(() -> {
                if (rvChannelVideos.getChildCount() > 0 && DeviceUtils.isTv(ChannelActivity.this)) {
                    rvChannelVideos.getChildAt(0).requestFocus();
                }
            });
        }
    }

    private void openVideo(VideoItem item, boolean audioOnly) {
        if (item == null) return;
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra("video_item", item);
        if (audioOnly) intent.putExtra(PlayerActivity.EXTRA_AUDIO_ONLY, true);
        startActivity(intent);
    }

    private void showCardMenu(final VideoItem item) {
        if (item == null || dbExecutor.isShutdown()) return;
        dbExecutor.execute(() -> {
            HistoryDbHelper db = HistoryDbHelper.getInstance(ChannelActivity.this);
            final boolean isFav = db.isFavorite(item.getVideoId());
            final boolean isWl = db.isWatchLater(item.getVideoId());
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                String[] options = new String[]{
                        "▶ Phát ngay",
                        "🎧 Phát chỉ âm thanh",
                        isWl ? "✓ Xóa khỏi Xem sau" : "🕒 Thêm vào Xem sau",
                        isFav ? "🤍 Xóa khỏi Yêu thích" : "❤️ Thêm vào Yêu thích"
                };
                new AlertDialog.Builder(ChannelActivity.this, R.style.DarkAlertDialog)
                        .setTitle(item.getTitle())
                        .setItems(options, (d, w) -> {
                            if (w == 0) openVideo(item, false);
                            else if (w == 1) openVideo(item, true);
                            else if (w == 2) dbExecutor.execute(() -> {
                                boolean added = HistoryDbHelper.getInstance(ChannelActivity.this).toggleWatchLater(item);
                                runOnUiThread(() -> Toast.makeText(ChannelActivity.this,
                                        added ? "🕒 Đã lưu Xem sau" : "Đã xóa khỏi Xem sau", Toast.LENGTH_SHORT).show());
                            });
                            else if (w == 3) dbExecutor.execute(() -> {
                                boolean added = HistoryDbHelper.getInstance(ChannelActivity.this).toggleFavorite(item);
                                runOnUiThread(() -> Toast.makeText(ChannelActivity.this,
                                        added ? "❤️ Đã thêm Yêu thích" : "🤍 Đã xóa Yêu thích", Toast.LENGTH_SHORT).show());
                            });
                        })
                        .setNegativeButton("Đóng", null)
                        .show();
            });
        });
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        int spanCount = DeviceUtils.getOptimalGridSpanCount(this);
        if (rvChannelVideos.getLayoutManager() instanceof GridLayoutManager) {
            ((GridLayoutManager) rvChannelVideos.getLayoutManager()).setSpanCount(spanCount);
        }
        adapter.setNavigationTargetIds(spanCount, 0, R.id.tabChannelVideos);
    }

    @Override
    protected void onDestroy() {
        YouTubeApi.getInstance().cancelCallsByTag(YouTubeApi.TAG_CHANNEL_CALL);
        dbExecutor.shutdown();
        super.onDestroy();
    }
}
