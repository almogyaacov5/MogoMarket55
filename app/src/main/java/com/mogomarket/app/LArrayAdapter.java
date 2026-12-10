package com.mogomarket.app;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;

import androidx.annotation.NonNull;

import java.util.List;

/**
 * Spinner adapter that shows its rows in the app language while the values stay in English. The
 * open list of a spinner is its own window, which the window translator does not reach.
 */
class LArrayAdapter<T> extends ArrayAdapter<T> {
    LArrayAdapter(Context context, int resource, T[] objects) {
        super(context, resource, objects);
    }

    LArrayAdapter(Context context, int resource, List<T> objects) {
        super(context, resource, objects);
    }

    @NonNull
    @Override
    public View getView(int position, View convertView, @NonNull ViewGroup parent) {
        View view = super.getView(position, convertView, parent);
        AppLanguage.translateTree(view);
        return view;
    }

    @Override
    public View getDropDownView(int position, View convertView, @NonNull ViewGroup parent) {
        View view = super.getDropDownView(position, convertView, parent);
        AppLanguage.translateTree(view);
        return view;
    }
}
