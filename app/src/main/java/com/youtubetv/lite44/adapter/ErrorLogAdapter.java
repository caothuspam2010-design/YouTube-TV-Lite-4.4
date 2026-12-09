package com.youtubetv.lite44.adapter;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.youtubetv.lite44.R;
import com.youtubetv.lite44.util.AppErrorLogger;

import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView adapter displaying recorded crash, resolution, and playback error entries
 * with full D-Pad focus & touch support.
 */
public class ErrorLogAdapter extends RecyclerView.Adapter<ErrorLogAdapter.ErrorViewHolder> {

    public interface OnErrorClickListener {
        void onErrorClick(AppErrorLogger.ErrorEntry entry);
    }

    private final List<AppErrorLogger.ErrorEntry> items = new ArrayList<>();
    private final OnErrorClickListener listener;

    public ErrorLogAdapter(OnErrorClickListener listener) {
        this.listener = listener;
    }

    public void setEntries(List<AppErrorLogger.ErrorEntry> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ErrorViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_error_log, parent, false);
        return new ErrorViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ErrorViewHolder holder, int position) {
        AppErrorLogger.ErrorEntry entry = items.get(position);
        holder.tvCategory.setText(entry.getCategoryDisplayName());
        holder.tvTime.setText(entry.getFormattedTime());
        holder.tvTitle.setText(entry.title);

        if (entry.summary != null && !entry.summary.isEmpty()) {
            holder.tvSummary.setVisibility(View.VISIBLE);
            holder.tvSummary.setText(entry.summary);
        } else {
            holder.tvSummary.setVisibility(View.GONE);
        }

        if (AppErrorLogger.CATEGORY_CRASH.equals(entry.category)) {
            holder.tvCategory.setTextColor(Color.parseColor("#FF6B6B"));
        } else if (AppErrorLogger.CATEGORY_QUALITY.equals(entry.category)) {
            holder.tvCategory.setTextColor(Color.parseColor("#FFD166"));
        } else {
            holder.tvCategory.setTextColor(Color.parseColor("#00E5FF"));
        }

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onErrorClick(entry);
            }
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static final class ErrorViewHolder extends RecyclerView.ViewHolder {
        final TextView tvCategory;
        final TextView tvTime;
        final TextView tvTitle;
        final TextView tvSummary;

        ErrorViewHolder(@NonNull View itemView) {
            super(itemView);
            tvCategory = itemView.findViewById(R.id.tvErrorCategory);
            tvTime = itemView.findViewById(R.id.tvErrorTime);
            tvTitle = itemView.findViewById(R.id.tvErrorTitle);
            tvSummary = itemView.findViewById(R.id.tvErrorSummary);
        }
    }
}

