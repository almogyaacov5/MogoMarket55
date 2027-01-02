package com.mogomarket.app;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;

/**
 * A holding in the portfolio grid. With two cards a row, its height is half the list, so four
 * holdings fill the screen exactly: the small chart gives or takes the difference first, then the
 * symbol row and the padding. Anywhere else the card keeps its natural height.
 */
public class PortfolioCard extends MaterialCardView {

    public PortfolioCard(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        setSizes(48, 52, 10);
        // The natural height. A grid asks again with the row's exact height, so not that one.
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        int target = targetHeight();
        if (target > 0) {
            float density = getResources().getDisplayMetrics().density;
            int spare = (int) Math.floor((target - getMeasuredHeight()) / density);
            int chart = Math.max(12, Math.min(96, 48 + spare));
            int left = Math.min(0, spare + 48 - chart); // what the chart could not give up
            int symbolRow = Math.max(34, 52 + left);
            left = Math.min(0, left + 52 - symbolRow);
            int padding = Math.max(3, 10 + (int) Math.floor(left / 2f));
            setSizes(chart, symbolRow, padding);
        }
        super.onMeasure(widthSpec, heightSpec);
        if (target > getMeasuredHeight()
                && MeasureSpec.getMode(heightSpec) != MeasureSpec.EXACTLY) {
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(target, MeasureSpec.EXACTLY));
        }
    }

    /** Height of one of the two rows, or 0 where cards keep their natural height. */
    private int targetHeight() {
        ViewParent parent = getParent();
        if (!(parent instanceof RecyclerView)) return 0;
        RecyclerView list = (RecyclerView) parent;
        if (list.getId() != R.id.tradesRecyclerView
                || !(list.getLayoutManager() instanceof GridLayoutManager)
                || ((GridLayoutManager) list.getLayoutManager()).getSpanCount() != 2) {
            return 0;
        }
        int room = list.getMeasuredHeight() - list.getPaddingTop() - list.getPaddingBottom();
        // Opening "Details" pushes the list down; the cards keep the size they had.
        View details = ((View) list.getParent()).findViewById(R.id.portfolioDetailsContainer);
        if (details != null && details.getParent() == list.getParent()
                && details.getVisibility() == VISIBLE) {
            room += details.getMeasuredHeight();
        }
        ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) getLayoutParams();
        return room / 2 - margins.topMargin - margins.bottomMargin;
    }

    private void setSizes(int chartDp, int symbolRowDp, int paddingDp) {
        View chart = findViewById(R.id.stockTrend);
        View symbol = findViewById(R.id.stockSymbol);
        View ring = findViewById(R.id.portfolioAllocationRing);
        if (chart == null || symbol == null || ring == null) return;
        chart.getLayoutParams().height = Ui.dp(getContext(), chartDp);
        symbol.getLayoutParams().height = Ui.dp(getContext(), symbolRowDp);
        ring.getLayoutParams().height = Ui.dp(getContext(), symbolRowDp);
        ring.getLayoutParams().width = Ui.dp(getContext(), symbolRowDp);
        View column = (View) chart.getParent();
        column.setPadding(column.getPaddingLeft(), Ui.dp(getContext(), paddingDp),
                column.getPaddingRight(), Ui.dp(getContext(), paddingDp));
        remeasure(chart);
        remeasure(symbol);
        remeasure(ring);
    }

    /** A changed size is only read when the view and everything between it and here measure again. */
    private void remeasure(View view) {
        while (view != null && view != this) {
            view.forceLayout();
            view = (View) view.getParent();
        }
    }
}
