package com.youtubetv.lite44.adapter;

import android.app.Activity;
import android.content.Context;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DecodeFormat;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.youtubetv.lite44.R;
import com.youtubetv.lite44.model.VideoItem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class SmartTubeCardAdapter extends RecyclerView.Adapter<SmartTubeCardAdapter.ViewHolder> {
    private final List<VideoItem> videos = new ArrayList<>();
    private final OnVideoClickListener listener;
    private OnVideoLongClickListener longClickListener;
    private OnLeftBoundaryDpadListener leftBoundaryListener;
    private final Map<String, Integer> watchProgressMap = new HashMap<>();
    private String highlightedVideoId = null;

    public interface OnVideoClickListener {
        void onVideoClick(VideoItem item);
    }

    public interface OnVideoLongClickListener {
        void onVideoLongClick(VideoItem item);
    }

    public interface OnLeftBoundaryDpadListener {
        boolean onLeftFromFirstCard();
    }

    public SmartTubeCardAdapter(OnVideoClickListener listener) {
        this.listener = listener;
    }

    public void setOnVideoLongClickListener(OnVideoLongClickListener longClickListener) {
        this.longClickListener = longClickListener;
    }

    public void setOnLeftBoundaryDpadListener(OnLeftBoundaryDpadListener leftBoundaryListener) {
        this.leftBoundaryListener = leftBoundaryListener;
    }

    public void setWatchProgressMap(Map<String, Integer> map) {
        watchProgressMap.clear();
        if (map != null) {
            watchProgressMap.putAll(map);
        }
    }

    public void setHighlightedVideoId(String videoId) {
        this.highlightedVideoId = videoId;
    }

    public void setVideos(List<VideoItem> newVideos) {
        videos.clear();
        if (newVideos != null) {
            videos.addAll(newVideos);
        }
        notifyDataSetChanged();
    }

    public List<VideoItem> getVideos() {
        return videos;
    }

    private int computeCardWidthPx(Context context) {
        int screenW = context.getResources().getDisplayMetrics().widthPixels;
        float density = context.getResources().getDisplayMetrics().density;
        int totalSideMarginsPx = Math.round(48 * density);
        int gapsPx = Math.round(24 * density);
        int width = (screenW - totalSideMarginsPx - gapsPx) / 3;
        int minPx = Math.round(215 * density);
        int maxPx = Math.round(350 * density);
        if (width < minPx) width = minPx;
        if (width > maxPx) width = maxPx;
        return width;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_smarttube_card, parent, false);
        int cardW = computeCardWidthPx(parent.getContext());
        ViewGroup.LayoutParams rootLp = view.getLayoutParams();
        if (rootLp != null) {
            rootLp.width = cardW;
            view.setLayoutParams(rootLp);
        }
        View thumbContainer = view.findViewById(R.id.layoutThumbnailContainer);
        if (thumbContainer != null && thumbContainer.getLayoutParams() != null) {
            thumbContainer.getLayoutParams().height = Math.round(cardW * 9f / 16f);
        }
        return new ViewHolder(view, cardW);
    }

    private static boolean isValidContextForGlide(Context ctx) {
        if (ctx == null) {
            return false;
        }
        if (ctx instanceof Activity) {
            Activity act = (Activity) ctx;
            return !act.isFinishing() && !act.isDestroyed();
        }
        return true;
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position, @NonNull List<Object> payloads) {
        if (!payloads.isEmpty() && position >= 0 && position < videos.size()) {
            bindWatchProgress(holder, videos.get(position));
            return;
        }
        super.onBindViewHolder(holder, position, payloads);
    }

    private void bindWatchProgress(@NonNull ViewHolder holder, VideoItem item) {
        Integer pct = watchProgressMap.get(item.getVideoId());
        if (pct != null && pct > 0 && holder.layoutWatchProgress != null && holder.viewWatchProgressFill != null) {
            holder.layoutWatchProgress.setVisibility(View.VISIBLE);
            ViewGroup.LayoutParams fillLp = holder.viewWatchProgressFill.getLayoutParams();
            fillLp.width = Math.max(4, Math.round((holder.cardWidthPx * Math.min(100, pct)) / 100f));
            holder.viewWatchProgressFill.setLayoutParams(fillLp);
        } else if (holder.layoutWatchProgress != null) {
            holder.layoutWatchProgress.setVisibility(View.GONE);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        VideoItem item = videos.get(position);
        Context ctx = holder.itemView.getContext();

        // Update card width cleanly on live screen size/orientation changes
        int expectedCardW = computeCardWidthPx(ctx);
        if (holder.cardWidthPx != expectedCardW) {
            holder.cardWidthPx = expectedCardW;
            ViewGroup.LayoutParams rootLp = holder.itemView.getLayoutParams();
            if (rootLp != null) {
                rootLp.width = expectedCardW;
                holder.itemView.setLayoutParams(rootLp);
            }
            if (holder.layoutThumbnailContainer != null && holder.layoutThumbnailContainer.getLayoutParams() != null) {
                holder.layoutThumbnailContainer.getLayoutParams().height = Math.round(expectedCardW * 9f / 16f);
            }
        }

        // Reset any stale focus/scale animation from recycled ViewHolder
        holder.itemView.animate().cancel();
        float targetScale = holder.itemView.hasFocus() ? 1.04f : 1.0f;
        holder.itemView.setScaleX(targetScale);
        holder.itemView.setScaleY(targetScale);

        holder.tvTitle.setText(item.getTitle());

        StringBuilder meta = new StringBuilder();
        if (!item.getChannelTitle().isEmpty()) {
            meta.append(item.getChannelTitle());
        }
        if (!item.getViewCount().isEmpty()) {
            if (meta.length() > 0) meta.append(" • ");
            meta.append(item.getViewCount());
        }
        if (!item.getPublishedTime().isEmpty()) {
            if (meta.length() > 0) meta.append(" • ");
            meta.append(item.getPublishedTime());
        }
        holder.tvChannel.setText(meta.toString());

        if (!item.getDuration().isEmpty()) {
            holder.tvDuration.setVisibility(View.VISIBLE);
            holder.tvDuration.setText(item.getDuration());
        } else {
            holder.tvDuration.setVisibility(View.GONE);
        }

        bindWatchProgress(holder, item);

        if (!item.getThumbnailUrl().isEmpty() && isValidContextForGlide(ctx)) {
            try {
                Glide.with(ctx)
                        .asBitmap()
                        .load(item.getThumbnailUrl())
                        .override(320, 180)
                        .format(DecodeFormat.PREFER_RGB_565)
                        .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                        .centerCrop()
                        .dontAnimate()
                        .placeholder(R.color.st_card_footer_normal)
                        .into(holder.ivThumbnail);
            } catch (Throwable ignored) {
                holder.ivThumbnail.setImageResource(R.color.st_card_footer_normal);
            }
        } else {
            if (isValidContextForGlide(ctx)) {
                try {
                    Glide.with(ctx).clear(holder.ivThumbnail);
                } catch (Throwable ignored) {}
            }
            holder.ivThumbnail.setImageResource(R.color.st_card_footer_normal);
        }

        boolean isActive = (highlightedVideoId != null && highlightedVideoId.equals(item.getVideoId()));
        applyCardVisualState(holder, holder.itemView.hasFocus() || isActive);

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onVideoClick(item);
            }
        });

        holder.itemView.setOnLongClickListener(v -> {
            if (longClickListener != null) {
                longClickListener.onVideoLongClick(item);
                return true;
            }
            return false;
        });

        holder.itemView.setOnFocusChangeListener((v, hasFocus) -> {
            applyCardVisualState(holder, hasFocus || (highlightedVideoId != null && highlightedVideoId.equals(item.getVideoId())));
            if (hasFocus) {
                v.animate().scaleX(1.04f).scaleY(1.04f).setDuration(110).start();
            } else {
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(110).start();
            }
        });

        holder.itemView.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (keyCode == KeyEvent.KEYCODE_MENU && longClickListener != null) {
                    longClickListener.onVideoLongClick(item);
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                        && holder.getAdapterPosition() == 0
                        && leftBoundaryListener != null) {
                    return leftBoundaryListener.onLeftFromFirstCard();
                }
            }
            return false;
        });
    }

    private static void applyCardVisualState(ViewHolder holder, boolean bright) {
        Context ctx = holder.itemView.getContext();
        if (bright) {
            holder.layoutCardFooter.setBackgroundColor(ContextCompat.getColor(ctx, R.color.st_card_footer_focused));
            holder.tvTitle.setTextColor(ContextCompat.getColor(ctx, R.color.st_card_title_focused));
            holder.tvChannel.setTextColor(ContextCompat.getColor(ctx, R.color.st_card_meta_focused));
        } else {
            holder.layoutCardFooter.setBackgroundColor(ContextCompat.getColor(ctx, R.color.st_card_footer_normal));
            holder.tvTitle.setTextColor(ContextCompat.getColor(ctx, R.color.st_card_title_normal));
            holder.tvChannel.setTextColor(ContextCompat.getColor(ctx, R.color.st_card_meta_normal));
        }
    }

    @Override
    public int getItemCount() {
        return videos.size();
    }

    @Override
    public void onViewRecycled(@NonNull ViewHolder holder) {
        super.onViewRecycled(holder);
        holder.itemView.animate().cancel();
        holder.itemView.setScaleX(1.0f);
        holder.itemView.setScaleY(1.0f);
        if (isValidContextForGlide(holder.ivThumbnail.getContext())) {
            try {
                Glide.with(holder.ivThumbnail.getContext()).clear(holder.ivThumbnail);
            } catch (Throwable ignored) {
            }
        }
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        int cardWidthPx;
        final View layoutThumbnailContainer;
        final ImageView ivThumbnail;
        final TextView tvDuration;
        final View layoutWatchProgress;
        final View viewWatchProgressFill;
        final View layoutCardFooter;
        final TextView tvTitle;
        final TextView tvChannel;

        ViewHolder(@NonNull View itemView, int cardWidthPx) {
            super(itemView);
            this.cardWidthPx = cardWidthPx;
            layoutThumbnailContainer = itemView.findViewById(R.id.layoutThumbnailContainer);
            ivThumbnail = itemView.findViewById(R.id.ivThumbnail);
            tvDuration = itemView.findViewById(R.id.tvDuration);
            layoutWatchProgress = itemView.findViewById(R.id.layoutWatchProgress);
            viewWatchProgressFill = itemView.findViewById(R.id.viewWatchProgressFill);
            layoutCardFooter = itemView.findViewById(R.id.layoutCardFooter);
            tvTitle = itemView.findViewById(R.id.tvTitle);
            tvChannel = itemView.findViewById(R.id.tvChannel);
        }
    }
}
