package com.mogomarket.app;

import android.content.Context;

import androidx.appcompat.app.AlertDialog;

/** Same as {@link LAlertDialogBuilder}, for the AppCompat AlertDialog. */
class LCompatDialogBuilder extends AlertDialog.Builder {
    LCompatDialogBuilder(Context context) {
        super(context);
    }

    LCompatDialogBuilder(Context context, int themeResId) {
        super(context, themeResId);
    }

    @Override
    public AlertDialog create() {
        AlertDialog dialog = super.create();
        dialog.setOnShowListener(d -> {
            AppLanguage.attach(dialog.getWindow().getDecorView());
            Ui.fitDialog(dialog);
        });
        return dialog;
    }
}
