package com.example.sleepapnea2;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Backs the timeline RecyclerView with the top-3-by-intensity episodes for the day.
 * Room's LiveData (SnoringEpisodeDao#getTopEpisodesForDate) delivers a fresh, already
 * highest-first list any time the underlying table changes -- this adapter just needs
 * submitList() called from the LiveData observer, no manual re-sorting needed.
 */
public class SnoringTimelineAdapter extends RecyclerView.Adapter<SnoringTimelineAdapter.ViewHolder> {

    public interface OnPlayClickListener {
        void onPlayClicked(SnoringEpisode episode);
    }

    private static final SimpleDateFormat HHMM_FORMAT = new SimpleDateFormat("HH:mm", Locale.getDefault());

    private final List<SnoringEpisode> items = new ArrayList<>();
    private final OnPlayClickListener listener;

    public SnoringTimelineAdapter(OnPlayClickListener listener) {
        this.listener = listener;
    }

    /** Call from the LiveData observer whenever the top-3 query emits. */
    public void submitList(List<SnoringEpisode> newItems) {
        items.clear();
        if (newItems != null) items.addAll(newItems);
        notifyDataSetChanged();
    }

    public SnoringEpisode getItem(int position) {
        return items.get(position);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_timeline_episode, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        SnoringEpisode ep = items.get(position);

        holder.tvTime.setText(HHMM_FORMAT.format(new Date(ep.startTimeMs)));
        holder.tvDuration.setText(String.format(Locale.getDefault(), "Duration: %ds", Math.round(ep.durationSec)));
        holder.tvIntensity.setText(String.format(Locale.getDefault(), "%s \u00b7 %d%%", ep.intensity, ep.intensityPercent));

        int color = "High".equals(ep.intensity) ? Color.parseColor("#FF6B6B")
                : "Medium".equals(ep.intensity) ? Color.parseColor("#FFCC66")
                : Color.parseColor("#66BB6A");
        holder.tvIntensity.setTextColor(color);

        holder.btnPlay.setOnClickListener(v -> {
            if (listener != null) listener.onPlayClicked(ep);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvTime, tvDuration, tvIntensity;
        ImageView btnPlay;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvTime = itemView.findViewById(R.id.tvItemTime);
            tvDuration = itemView.findViewById(R.id.tvItemDuration);
            tvIntensity = itemView.findViewById(R.id.tvItemIntensity);
            btnPlay = itemView.findViewById(R.id.btnItemPlay);
        }
    }
}
