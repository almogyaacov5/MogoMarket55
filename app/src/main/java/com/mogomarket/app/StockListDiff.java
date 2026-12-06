package com.mogomarket.app;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Updates a list of trades in a RecyclerView by changing only the cards that differ, instead of
 * rebinding every card. Items match by their database key; contents are compared field by field.
 */
final class StockListDiff {

    private StockListDiff() {}

    static List<StockData> snapshot(List<StockData> list) {
        return new ArrayList<>(list);
    }

    /** Call after {@code list} has been refilled; {@code before} is the earlier snapshot. */
    static void dispatch(List<StockData> before, List<StockData> after,
                         RecyclerView.Adapter<?> adapter) {
        DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override public int getOldListSize() { return before.size(); }
            @Override public int getNewListSize() { return after.size(); }

            @Override
            public boolean areItemsTheSame(int o, int n) {
                String a = before.get(o).firebaseKey;
                String b = after.get(n).firebaseKey;
                return a != null && a.equals(b);
            }

            @Override
            public boolean areContentsTheSame(int o, int n) {
                return sameFields(before.get(o), after.get(n));
            }
        }).dispatchUpdatesTo(adapter);
    }

    private static boolean sameFields(@NonNull StockData x, @NonNull StockData y) {
        try {
            for (Field f : StockData.class.getFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                if (!Objects.equals(f.get(x), f.get(y))) return false;
            }
            return true;
        } catch (IllegalAccessException e) {
            return false;
        }
    }
}
