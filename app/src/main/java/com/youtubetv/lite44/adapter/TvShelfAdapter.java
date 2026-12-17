package com.youtubetv.lite44.adapter;

import android.os.Parcelable;
import android.util.SparseArray;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.youtubetv.lite44.R;
import com.youtubetv.lite44.model.TvShelfItem;
import com.youtubetv.lite44.model.VideoItem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TvShelfAdapter extends RecyclerView.Adapter<TvShelfAdapter.ViewHolder> {
    private static final Object PAYLOAD_WATCH_PROGRESS = new Object();

    private final List<TvShelfItem> shelves = new ArrayList<>();
    private final SmartTubeCardAdapter.OnVideoClickListener videoClickListener;
    private SmartTubeCardAdapter.OnVideoLongClickListener videoLongClickListener;
    private final SmartTubeCardAdapter.OnLeftBoundaryDpadListener leftBoundaryListener;
    private final RecyclerView.RecycledViewPool sharedCardPool;
    private final Map<String, Integer> watchProgressMap = new HashMap<>();
    private final SparseArray<Parcelable> shelfScrollStates = new SparseArray<>();

    public TvShelfAdapter(
            SmartTubeCardAdapter.OnVideoClickListener videoClickListener,
            SmartTubeCardAdapter.OnLeftBoundaryDpadListener leftBoundaryListener) {
        this.videoClickListener = videoClickListener;
        this.leftBoundaryListener = leftBoundaryListener;
        this.sharedCardPool = new RecyclerView.RecycledViewPool();
        this.sharedCardPool.setMaxRecycledViews(0, 14);
    }

    public void setOnVideoLongClickListener(SmartTubeCardAdapter.OnVideoLongClickListener listener) {
        this.videoLongClickListener = listener;
    }

    public void setWatchProgressMap(Map<String, Integer> map) {
        watchProgressMap.clear();
        if (map != null) {
            watchProgressMap.putAll(map);
        }
    }

    public void updateWatchProgressMap(Map<String, Integer> map) {
        if (map == null && watchProgressMap.isEmpty()) {
            return;
        }
        if (map != null && map.equals(watchProgressMap)) {
            return;
        }
        setWatchProgressMap(map);
        if (!shelves.isEmpty()) {
            notifyItemRangeChanged(0, shelves.size(), PAYLOAD_WATCH_PROGRESS);
        }
    }

    public void setShelves(List<TvShelfItem> newShelves) {
        shelves.clear();
        shelfScrollStates.clear();
        if (newShelves != null) {
            shelves.addAll(newShelves);
        }
        notifyDataSetChanged();
    }

    public void updateShelfVideos(int shelfIndex, List<VideoItem> videos) {
        if (shelfIndex < 0 || shelfIndex >= shelves.size()) {
            return;
        }
        TvShelfItem shelf = shelves.get(shelfIndex);
        if (videos != shelf.videos) {
            shelf.videos.clear();
            if (videos != null) {
                shelf.videos.addAll(videos);
            }
        }
        shelf.loading = false;
        notifyItemChanged(shelfIndex);
    }

    public List<TvShelfItem> getShelves() {
        return shelves;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_tv_shelf, parent, false);
        return new ViewHolder(view, videoClickListener, leftBoundaryListener, sharedCardPool);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position, @NonNull List<Object> payloads) {
        if (!payloads.isEmpty() && payloads.contains(PAYLOAD_WATCH_PROGRESS)) {
            holder.cardAdapter.setWatchProgressMap(watchProgressMap);
            holder.cardAdapter.notifyItemRangeChanged(0, holder.cardAdapter.getItemCount(), PAYLOAD_WATCH_PROGRESS);
            return;
        }
        super.onBindViewHolder(holder, position, payloads);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        TvShelfItem shelf = shelves.get(position);
        holder.boundPosition = position;
        holder.tvShelfTitle.setText(shelf.title);
        holder.cardAdapter.setOnVideoLongClickListener(videoLongClickListener);
        holder.cardAdapter.setWatchProgressMap(watchProgressMap);
        holder.cardAdapter.setVideos(shelf.videos);

        RecyclerView.LayoutManager lm = holder.rvShelfVideos.getLayoutManager();
        if (lm != null) {
            Parcelable saved = shelfScrollStates.get(position);
            if (saved != null) {
                lm.onRestoreInstanceState(saved);
            } else {
                lm.scrollToPosition(0);
            }
        }

        if (shelf.loading && shelf.videos.isEmpty()) {
            holder.tvShelfStatus.setText("Đang tải...");
            holder.tvShelfStatus.setVisibility(View.VISIBLE);
        } else if (!shelf.loading && shelf.videos.isEmpty()) {
            holder.tvShelfStatus.setText("Chưa có video");
            holder.tvShelfStatus.setVisibility(View.VISIBLE);
        } else {
            holder.tvShelfStatus.setVisibility(View.GONE);
        }
    }

    @Override
    public void onViewRecycled(@NonNull ViewHolder holder) {
        if (holder.boundPosition >= 0 && holder.rvShelfVideos.getLayoutManager() != null) {
            shelfScrollStates.put(holder.boundPosition, holder.rvShelfVideos.getLayoutManager().onSaveInstanceState());
        }
        super.onViewRecycled(holder);
    }

    @Override
    public int getItemCount() {
        return shelves.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        int boundPosition = RecyclerView.NO_POSITION;
        final TextView tvShelfTitle;
        final TextView tvShelfStatus;
        final RecyclerView rvShelfVideos;
        final SmartTubeCardAdapter cardAdapter;

        ViewHolder(
                @NonNull View itemView,
                SmartTubeCardAdapter.OnVideoClickListener videoClickListener,
                SmartTubeCardAdapter.OnLeftBoundaryDpadListener leftBoundaryListener,
                RecyclerView.RecycledViewPool sharedCardPool) {
            super(itemView);
            tvShelfTitle = itemView.findViewById(R.id.tvShelfTitle);
            tvShelfStatus = itemView.findViewById(R.id.tvShelfStatus);
            rvShelfVideos = itemView.findViewById(R.id.rvShelfVideos);

            LinearLayoutManager lm = new LinearLayoutManager(itemView.getContext(), LinearLayoutManager.HORIZONTAL, false);
            rvShelfVideos.setLayoutManager(lm);
            rvShelfVideos.setRecycledViewPool(sharedCardPool);
            rvShelfVideos.setItemViewCacheSize(4);

            cardAdapter = new SmartTubeCardAdapter(videoClickListener);
            cardAdapter.setOnLeftBoundaryDpadListener(leftBoundaryListener);
            rvShelfVideos.setAdapter(cardAdapter);
        }
    }
}
