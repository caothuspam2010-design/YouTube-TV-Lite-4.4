package com.youtubetv.lite44.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DecodeFormat;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.youtubetv.lite44.R;
import com.youtubetv.lite44.model.VideoItem;

import java.util.ArrayList;
import java.util.List;

public class RelatedVideoAdapter extends RecyclerView.Adapter<RelatedVideoAdapter.ViewHolder> {
    private final List<VideoItem> items = new ArrayList<>();
    private final OnRelatedVideoClickListener listener;

    public interface OnRelatedVideoClickListener {
        void onRelatedVideoClick(VideoItem item);
    }

    public RelatedVideoAdapter(OnRelatedVideoClickListener listener) {
        this.listener = listener;
    }

    public void setItems(List<VideoItem> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    public List<VideoItem> getItems() {
        return items;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_related_video_card, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        VideoItem item = items.get(position);

        holder.tvTitle.setText(item.getTitle());
        holder.tvChannel.setText(item.getChannelTitle());

        if (item.getDuration() != null && !item.getDuration().isEmpty()) {
            holder.tvDuration.setVisibility(View.VISIBLE);
            holder.tvDuration.setText(item.getDuration());
        } else {
            holder.tvDuration.setVisibility(View.GONE);
        }

        if (item.getThumbnailUrl() != null && !item.getThumbnailUrl().isEmpty()) {
            Glide.with(holder.ivThumbnail.getContext())
                    .asBitmap()
                    .load(item.getThumbnailUrl())
                    .override(240, 135)
                    .format(DecodeFormat.PREFER_RGB_565)
                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .centerCrop()
                    .dontAnimate()
                    .placeholder(R.drawable.bg_card_selector)
                    .into(holder.ivThumbnail);
        } else {
            holder.ivThumbnail.setImageResource(R.drawable.bg_card_selector);
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onRelatedVideoClick(item);
            }
        });

        holder.itemView.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                v.animate().scaleX(1.06f).scaleY(1.06f).setDuration(150).start();
                v.setSelected(true);
            } else {
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(150).start();
                v.setSelected(false);
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    @Override
    public void onViewRecycled(@NonNull ViewHolder holder) {
        super.onViewRecycled(holder);
        try {
            Glide.with(holder.ivThumbnail.getContext()).clear(holder.ivThumbnail);
        } catch (Throwable ignored) {}
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ImageView ivThumbnail;
        final TextView tvDuration;
        final TextView tvTitle;
        final TextView tvChannel;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            ivThumbnail = itemView.findViewById(R.id.ivThumbnail);
            tvDuration = itemView.findViewById(R.id.tvDuration);
            tvTitle = itemView.findViewById(R.id.tvTitle);
            tvChannel = itemView.findViewById(R.id.tvChannel);
        }
    }
}
