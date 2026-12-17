package com.youtubetv.lite44.adapter;

import android.app.Activity;
import android.content.Context;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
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

public class VideoGridAdapter extends RecyclerView.Adapter<VideoGridAdapter.ViewHolder> {
    private final List<VideoItem> videos = new ArrayList<>();
    private final OnVideoClickListener listener;
    private OnVideoLongClickListener longClickListener;
    private final Map<String, Integer> watchProgressMap = new HashMap<>();

    private int spanCount = 3;
    private int focusLeftId = R.id.navItemHome;
    private int focusUpId = R.id.rvCategories;

    public interface OnVideoClickListener {
        void onVideoClick(VideoItem item);
    }

    public interface OnVideoLongClickListener {
        void onVideoLongClick(VideoItem item);
    }

    public VideoGridAdapter(OnVideoClickListener listener) {
        this.listener = listener;
    }

    public void setOnVideoLongClickListener(OnVideoLongClickListener longClickListener) {
        this.longClickListener = longClickListener;
    }

    public void setWatchProgressMap(Map<String, Integer> map) {
        watchProgressMap.clear();
        if (map != null) {
            watchProgressMap.putAll(map);
        }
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

    public void setNavigationTargetIds(int spanCount, int focusLeftId, int focusUpId) {
        if (this.spanCount == spanCount && this.focusLeftId == focusLeftId && this.focusUpId == focusUpId) {
            return;
        }
        this.spanCount = spanCount;
        this.focusLeftId = focusLeftId;
        this.focusUpId = focusUpId;
        notifyDataSetChanged();
    }

    public void setVideos(List<VideoItem> newVideos) {
        videos.clear();
        if (newVideos != null) {
            videos.addAll(newVideos);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_video_card, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        VideoItem item = videos.get(position);
        Context ctx = holder.itemView.getContext();

        // Reset stale focus/scale animation from recycled ViewHolder
        holder.itemView.animate().cancel();
        boolean focused = holder.itemView.hasFocus();
        holder.itemView.setScaleX(focused ? 1.08f : 1.0f);
        holder.itemView.setScaleY(focused ? 1.08f : 1.0f);
        holder.itemView.setSelected(focused);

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

        // Load channel avatar
        if (holder.ivChannelAvatar != null) {
            String avatarUrl = item.getChannelAvatarUrl();
            if (avatarUrl != null && !avatarUrl.isEmpty() && isValidContextForGlide(ctx)) {
                try {
                    Glide.with(ctx)
                            .asBitmap()
                            .load(avatarUrl)
                            .override(72, 72)
                            .format(DecodeFormat.PREFER_RGB_565)
                            .circleCrop()
                            .placeholder(R.drawable.bg_channel_avatar_placeholder)
                            .into(holder.ivChannelAvatar);
                } catch (Throwable ignored) {
                    holder.ivChannelAvatar.setImageResource(R.drawable.bg_channel_avatar_placeholder);
                }
            } else {
                if (isValidContextForGlide(ctx)) {
                    try {
                        Glide.with(ctx).clear(holder.ivChannelAvatar);
                    } catch (Throwable ignored) {}
                }
                holder.ivChannelAvatar.setImageResource(R.drawable.bg_channel_avatar_placeholder);
            }
        }

        if (holder.tvCardMenu != null) {
            if (longClickListener != null) {
                holder.tvCardMenu.setVisibility(View.VISIBLE);
                holder.tvCardMenu.setOnClickListener(v -> longClickListener.onVideoLongClick(item));
            } else {
                holder.tvCardMenu.setVisibility(View.GONE);
                holder.tvCardMenu.setOnClickListener(null);
            }
        }

        if (holder.pbWatchProgressPhone != null) {
            Integer pct = watchProgressMap.get(item.getVideoId());
            if (pct != null && pct > 0) {
                holder.pbWatchProgressPhone.setVisibility(View.VISIBLE);
                holder.pbWatchProgressPhone.setProgress(Math.min(100, pct));
            } else {
                holder.pbWatchProgressPhone.setVisibility(View.GONE);
            }
        }

        // Load thumbnail with Glide (Ultra-Lite: 320x180 RGB_565 downsampled directly on decode)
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
                        .placeholder(R.drawable.bg_card_selector)
                        .into(holder.ivThumbnail);
            } catch (Throwable ignored) {
                holder.ivThumbnail.setImageResource(R.drawable.bg_card_selector);
            }
        } else {
            if (isValidContextForGlide(ctx)) {
                try {
                    Glide.with(ctx).clear(holder.ivThumbnail);
                } catch (Throwable ignored) {}
            }
            holder.ivThumbnail.setImageResource(R.drawable.bg_card_selector);
        }

        // TV Remote Navigation Flow
        if (spanCount > 0 && position % spanCount == 0 && focusLeftId != 0) {
            holder.itemView.setNextFocusLeftId(focusLeftId);
        } else {
            holder.itemView.setNextFocusLeftId(View.NO_ID);
        }
        if (spanCount > 0 && position < spanCount && focusUpId != 0) {
            holder.itemView.setNextFocusUpId(focusUpId);
        } else {
            holder.itemView.setNextFocusUpId(View.NO_ID);
        }

        // Adaptive thumbnail height: 200dp in single-column phone mode, 145dp in multi-column TV mode
        if (holder.layoutThumbnailContainer != null) {
            ViewGroup.LayoutParams lp = holder.layoutThumbnailContainer.getLayoutParams();
            if (lp != null) {
                float density = holder.itemView.getContext().getResources().getDisplayMetrics().density;
                int targetHeight = spanCount == 1 ? Math.round(200 * density) : Math.round(145 * density);
                if (lp.height != targetHeight) {
                    lp.height = targetHeight;
                    holder.layoutThumbnailContainer.setLayoutParams(lp);
                }
            }
        }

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

        holder.itemView.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN
                    && keyCode == KeyEvent.KEYCODE_MENU
                    && longClickListener != null) {
                longClickListener.onVideoLongClick(item);
                return true;
            }
            return false;
        });

        // TV Remote Focus scale and elevation animation
        holder.itemView.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                v.animate().scaleX(1.08f).scaleY(1.08f).setDuration(120).start();
                v.setSelected(true);
            } else {
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start();
                v.setSelected(false);
            }
        });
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
        holder.itemView.setSelected(false);
        Context ctx = holder.ivThumbnail.getContext();
        if (isValidContextForGlide(ctx)) {
            try {
                Glide.with(ctx).clear(holder.ivThumbnail);
                if (holder.ivChannelAvatar != null) {
                    Glide.with(ctx).clear(holder.ivChannelAvatar);
                }
            } catch (Throwable ignored) {}
        }
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final View layoutThumbnailContainer;
        final ImageView ivThumbnail;
        final ImageView ivChannelAvatar;
        final TextView tvTitle;
        final TextView tvChannel;
        final TextView tvDuration;
        final TextView tvCardMenu;
        final ProgressBar pbWatchProgressPhone;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            layoutThumbnailContainer = itemView.findViewById(R.id.layoutThumbnailContainer);
            ivThumbnail = itemView.findViewById(R.id.ivThumbnail);
            ivChannelAvatar = itemView.findViewById(R.id.ivChannelAvatar);
            tvTitle = itemView.findViewById(R.id.tvTitle);
            tvChannel = itemView.findViewById(R.id.tvChannel);
            tvDuration = itemView.findViewById(R.id.tvDuration);
            tvCardMenu = itemView.findViewById(R.id.tvCardMenu);
            pbWatchProgressPhone = itemView.findViewById(R.id.pbWatchProgressPhone);
        }
    }
}
