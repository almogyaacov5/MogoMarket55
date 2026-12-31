package com.mogomarket.app;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;

/** What a screen shows before it has any data: what belongs here, and a button that starts it. */
final class EmptyState {

    private EmptyState() {}

    static final class Action {
        final String label;
        final Runnable run;

        Action(String label, Runnable run) {
            this.label = label;
            this.run = run;
        }
    }

    /** The first action is the main one. */
    static View create(Context context, int icon, String message, Action... actions) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = Onboarding.dp(context, 20);
        box.setPadding(pad, pad, pad, pad);

        ImageView image = new ImageView(context);
        image.setImageResource(icon);
        image.setColorFilter(context.getColor(R.color.pf_ffb84d));
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        box.addView(image, new LinearLayout.LayoutParams(
                Onboarding.dp(context, 48), Onboarding.dp(context, 48)));

        TextView text = new TextView(context);
        text.setText(AppLanguage.tr(message));
        text.setTextSize(16);
        text.setLineSpacing(0f, 1.15f);
        text.setGravity(Gravity.CENTER);
        text.setTextColor(context.getColor(R.color.pf_ffffff));
        text.setMaxWidth(Onboarding.dp(context, 420));
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        textParams.topMargin = Onboarding.dp(context, 12);
        textParams.bottomMargin = Onboarding.dp(context, 8);
        box.addView(text, textParams);

        for (int i = 0; i < actions.length; i++) {
            Action action = actions[i];
            MaterialButton button = new MaterialButton(context);
            button.setText(AppLanguage.tr(action.label));
            button.setAllCaps(false);
            button.setTextSize(15);
            button.setMinHeight(Onboarding.dp(context, 48));
            button.setMinWidth(Onboarding.dp(context, 200));
            button.setCornerRadius(Onboarding.dp(context, 16));
            button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    context.getColor(i == 0 ? R.color.watchlist_gold : R.color.pf_1e2a3a)));
            button.setTextColor(context.getColor(
                    i == 0 ? R.color.watchlist_add_icon : R.color.pf_4da3ff));
            button.setOnClickListener(v -> action.run.run());
            box.addView(button, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        return box;
    }

    /** The empty state as the only row of a list; hidden until the data is known to be empty. */
    static final class Row extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private final int icon;
        private final String message;
        private final Action[] actions;
        private boolean visible;

        Row(int icon, String message, Action... actions) {
            this.icon = icon;
            this.message = message;
            this.actions = actions;
        }

        void setVisible(boolean show) {
            if (show == visible) return;
            visible = show;
            if (show) notifyItemInserted(0);
            else notifyItemRemoved(0);
        }

        boolean isVisible() {
            return visible;
        }

        @Override
        public int getItemCount() {
            return visible ? 1 : 0;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            View view = create(parent.getContext(), icon, message, actions);
            view.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return new RecyclerView.ViewHolder(view) { };
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) { }
    }
}
