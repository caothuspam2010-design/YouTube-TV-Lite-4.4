package com.youtubetv.lite44.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.youtubetv.lite44.R;
import com.youtubetv.lite44.model.CategoryItem;

import java.util.List;

public class CategoryAdapter extends RecyclerView.Adapter<CategoryAdapter.ViewHolder> {
    private final List<CategoryItem> categories;
    private final OnCategoryClickListener listener;
    private int selectedPosition = 0;
    private int focusLeftId = R.id.navItemHome;

    public interface OnCategoryClickListener {
        void onCategoryClick(CategoryItem item, int position);
    }

    public CategoryAdapter(List<CategoryItem> categories, OnCategoryClickListener listener) {
        this.categories = categories != null ? categories : java.util.Collections.<CategoryItem>emptyList();
        this.listener = listener;
    }

    public void setFocusLeftId(int focusLeftId) {
        if (this.focusLeftId == focusLeftId) {
            return;
        }
        this.focusLeftId = focusLeftId;
        notifyDataSetChanged();
    }

    public int getSelectedPosition() {
        return selectedPosition;
    }

    public void setSelectedPosition(int position) {
        if (position < 0 || position >= categories.size()) {
            selectedPosition = 0;
            return;
        }
        int oldPos = selectedPosition;
        if (oldPos == position) {
            return;
        }
        selectedPosition = position;
        if (oldPos >= 0 && oldPos < categories.size()) {
            notifyItemChanged(oldPos);
        }
        notifyItemChanged(selectedPosition);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_category_chip, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        CategoryItem item = categories.get(position);
        String emoji = item.getIconEmoji() != null ? item.getIconEmoji() : "";
        String title = item.getTitle() != null ? item.getTitle() : "";
        holder.tvChip.setText(emoji.isEmpty() ? title : (emoji + " " + title));
        holder.itemView.animate().cancel();
        boolean focused = holder.itemView.hasFocus();
        holder.itemView.setScaleX(focused ? 1.08f : 1.0f);
        holder.itemView.setScaleY(focused ? 1.08f : 1.0f);
        holder.tvChip.setSelected(position == selectedPosition);
        holder.tvChip.setTextColor(focused ? 0xFF0F0F0F : 0xFFFFFFFF);

        // TV Remote Navigation Flow
        if (position == 0 && focusLeftId != 0) {
            holder.itemView.setNextFocusLeftId(focusLeftId);
        } else {
            holder.itemView.setNextFocusLeftId(View.NO_ID);
        }
        holder.itemView.setNextFocusDownId(R.id.rvVideos);
        holder.itemView.setNextFocusUpId(R.id.btnPhoneRefresh);

        holder.itemView.setOnClickListener(v -> {
            int adapterPos = holder.getAdapterPosition();
            if (adapterPos == RecyclerView.NO_POSITION || adapterPos >= categories.size()) return;
            setSelectedPosition(adapterPos);
            if (listener != null) {
                listener.onCategoryClick(categories.get(adapterPos), adapterPos);
            }
        });

        // TV Remote Focus animation & text contrast
        holder.itemView.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                holder.tvChip.setTextColor(0xFF0F0F0F);
                v.animate().scaleX(1.08f).scaleY(1.08f).setDuration(120).start();
            } else {
                holder.tvChip.setTextColor(0xFFFFFFFF);
                v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start();
            }
        });
    }

    @Override
    public void onViewRecycled(@NonNull ViewHolder holder) {
        super.onViewRecycled(holder);
        holder.itemView.animate().cancel();
        holder.itemView.setScaleX(1.0f);
        holder.itemView.setScaleY(1.0f);
    }

    @Override
    public int getItemCount() {
        return categories.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvChip;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvChip = itemView.findViewById(R.id.tvChip);
        }
    }
}
