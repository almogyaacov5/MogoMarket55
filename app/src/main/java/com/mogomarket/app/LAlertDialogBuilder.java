package com.mogomarket.app;

import android.app.AlertDialog;
import android.content.Context;

/** AlertDialog builder whose dialog is translated when the app language is Hebrew. */
class LAlertDialogBuilder extends AlertDialog.Builder {
    LAlertDialogBuilder(Context context) {
        super(context);
    }

    LAlertDialogBuilder(Context context, int themeResId) {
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
