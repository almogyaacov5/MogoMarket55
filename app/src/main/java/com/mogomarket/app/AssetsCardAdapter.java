package com.mogomarket.app;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Locale;

/**
 * The long-term assets as one card next to the open positions. Kept apart from StocksAdapter, so
 * it never enters the stock totals, allocation, beta or trade actions.
 */
class AssetsCardAdapter extends RecyclerView.Adapter<AssetsCardAdapter.Holder> {

    static class Holder extends RecyclerView.ViewHolder {
        final TextView value, yearly, count;

        Holder(View view) {
            super(view);
            value = view.findViewById(R.id.tvAssetsCardValue);
            yearly = view.findViewById(R.id.tvAssetsCardReturn);
            count = view.findViewById(R.id.tvAssetsCardCount);
        }
    }

    private final Runnable onClick;
    @Nullable
    private AssetsOverview overview;

    AssetsCardAdapter(Runnable onClick) {
        this.onClick = onClick;
    }

    /** Pass null to hide the card. */
    void show(@Nullable AssetsOverview next) {
        overview = next == null || next.count == 0 ? null : next;
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return overview == null ? 0 : 1;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_assets_position, parent, false);
        AppLanguage.applyDirection(view);
        return new Holder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        if (overview == null) return;
        holder.value.setText(FundsFragment.ils(overview.totalIls));
        holder.count.setText(overview.count == 1 ? "1 fund" : overview.count + " funds");
        double yearly = overview.yearlyReturn;
        holder.yearly.setText(Double.isNaN(yearly) ? "No return data"
                : "12 months (estimate) " + String.format(Locale.US, "‎%s%.2f%%",
                yearly > 0 ? "+" : "", yearly));
        holder.yearly.setTextColor(holder.itemView.getContext().getColor(Double.isNaN(yearly)
                ? R.color.pf_8d9aae : yearly < 0 ? R.color.pf_ff7279 : R.color.pf_34d399));
        holder.itemView.setOnClickListener(v -> onClick.run());
    }
}
