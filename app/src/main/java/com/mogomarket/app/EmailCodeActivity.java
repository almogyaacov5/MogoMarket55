package com.mogomarket.app;

import android.content.Intent;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.util.Log;
import android.util.Patterns;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.functions.FirebaseFunctionsException;

import java.util.HashMap;
import java.util.Map;

/**
 * Sign-in without a password: the server mails a 6 digit code and, for the right code, answers
 * with a token for the user's existing account (functions/emailCode.js). The app never sees or
 * stores anything but what the user types.
 */
public class EmailCodeActivity extends AppCompatActivity {

    private static final String TAG = "EmailCode";
    private static final long RESEND_MS = 60_000;
    private static final String STATE_EMAIL = "sent_to";

    private EditText emailInput, codeInput;
    private View codeArea, progress;
    private TextView message, resend;
    private MaterialButton action;
    /** The address the last code went to, or null while asking for the address. */
    private String sentTo;
    private CountDownTimer countdown;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        EdgeToEdgeHelper.enable(this);
        setContentView(R.layout.activity_email_code);
        Ui.makeScrollable(this);
        AppLanguage.applyDirection(findViewById(android.R.id.content));
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        emailInput = findViewById(R.id.emailCodeAddress);
        codeInput = findViewById(R.id.emailCodeDigits);
        codeArea = findViewById(R.id.emailCodeArea);
        progress = findViewById(R.id.emailCodeProgress);
        message = findViewById(R.id.emailCodeMessage);
        resend = findViewById(R.id.emailCodeResend);
        action = findViewById(R.id.emailCodeAction);

        String prefill = getIntent().getStringExtra("email");
        if (prefill != null) emailInput.setText(prefill);
        action.setOnClickListener(v -> {
            if (sentTo == null) requestCode();
            else verify();
        });
        resend.setOnClickListener(v -> requestCode());
        findViewById(R.id.emailCodeBack).setOnClickListener(v -> {
            if (sentTo == null) finish();
            else askForAddress();
        });
        codeInput.setOnEditorActionListener((v, id, event) -> {
            if (id != EditorInfo.IME_ACTION_DONE) return false;
            verify();
            return true;
        });
        if (state != null && state.getString(STATE_EMAIL) != null) {
            sentTo = state.getString(STATE_EMAIL);
            showCodeStep(false);
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(STATE_EMAIL, sentTo);
    }

    @Override
    protected void onDestroy() {
        if (countdown != null) countdown.cancel();
        super.onDestroy();
    }

    private void requestCode() {
        String email = sentTo != null ? sentTo : emailInput.getText().toString().trim();
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailInput.setError(AppLanguage.tr("Enter a valid email address"));
            emailInput.requestFocus();
            return;
        }
        busy(true);
        Map<String, Object> data = new HashMap<>();
        data.put("email", email);
        data.put("language", AppLanguage.isHebrew() ? "he" : "en");
        FirebaseFunctions.getInstance().getHttpsCallable("requestEmailCode").call(data)
                .addOnCompleteListener(this, task -> {
                    busy(false);
                    if (task.isSuccessful()) {
                        sentTo = email;
                        codeInput.setText("");
                        showCodeStep(true);
                    } else {
                        say(errorText(reason(task.getException()), task.getException()), true);
                    }
                });
    }

    private void verify() {
        String code = codeInput.getText().toString().trim();
        if (code.length() != 6) {
            say("Enter the 6 digits from the email.", true);
            return;
        }
        busy(true);
        Map<String, Object> data = new HashMap<>();
        data.put("email", sentTo);
        data.put("code", code);
        FirebaseFunctions.getInstance().getHttpsCallable("verifyEmailCode").call(data)
                .addOnCompleteListener(this, task -> {
                    Object answer = task.isSuccessful() ? task.getResult().getData() : null;
                    Object token = answer instanceof Map ? ((Map<?, ?>) answer).get("token") : null;
                    if (token instanceof String) {
                        signIn((String) token);
                        return;
                    }
                    busy(false);
                    codeInput.setText("");
                    String reason = reason(task.getException());
                    say(errorText(reason, task.getException()), true);
                    if ("expired".equals(reason) || "too-many-tries".equals(reason)) allowResend();
                });
    }

    private void signIn(String token) {
        FirebaseAuth.getInstance().signInWithCustomToken(token).addOnCompleteListener(this, task -> {
            busy(false);
            if (!task.isSuccessful()) {
                Log.w(TAG, "Sign-in with the token failed", task.getException());
                say(errorText("server", task.getException()), true);
                return;
            }
            startActivity(new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
        });
    }

    // ---------------------------------------------------------------------------------------

    /** Why the server said no: see emailCode.js. Empty when the answer did not come from it. */
    private static String reason(Exception error) {
        if (!(error instanceof FirebaseFunctionsException)) return "";
        FirebaseFunctionsException e = (FirebaseFunctionsException) error;
        Object details = e.getDetails();
        Object reason = details instanceof Map ? ((Map<?, ?>) details).get("reason") : null;
        if (reason != null) return String.valueOf(reason);
        return e.getCode() == FirebaseFunctionsException.Code.NOT_FOUND ? "not-deployed" : "";
    }

    static String errorText(String reason, Exception error) {
        switch (reason) {
            case "bad-email": return "Enter a valid email address";
            case "wait": return "A code was just sent. Please wait a minute before asking for another.";
            case "too-many": return "Too many attempts. Please try again later.";
            case "not-sent": return "The email could not be sent. Please try again in a few minutes.";
            case "wrong-code": return "That code is not right. Check the email and try again.";
            case "too-many-tries": return "Too many wrong codes. Ask for a new one.";
            case "expired": return "This code is no longer valid. Ask for a new one.";
            case "not-deployed": return "Sign-in by code is not available yet. Please sign in another way.";
            default:
                if (error instanceof FirebaseNetworkException
                        || error instanceof FirebaseFunctionsException
                        && ((FirebaseFunctionsException) error).getCode()
                        == FirebaseFunctionsException.Code.UNAVAILABLE) {
                    return "No internet connection. Please try again.";
                }
                return "Something went wrong. Please try again.";
        }
    }

    private void showCodeStep(boolean justSent) {
        emailInput.setEnabled(false);
        codeArea.setVisibility(View.VISIBLE);
        action.setText(AppLanguage.tr("Sign in"));
        say("If this address has an account, a code is on its way. It is valid for 10 minutes. Check the spam folder too.", false);
        codeInput.requestFocus();
        if (!justSent) {
            allowResend();
            return;
        }
        resend.setEnabled(false);
        resend.setAlpha(0.55f);
        if (countdown != null) countdown.cancel();
        countdown = new CountDownTimer(RESEND_MS, 1000) {
            @Override
            public void onTick(long left) {
                resend.setText(AppLanguage.tr(String.format(java.util.Locale.US,
                        "New code in %d seconds", (left + 999) / 1000)));
            }

            @Override
            public void onFinish() {
                allowResend();
            }
        }.start();
    }

    private void allowResend() {
        if (countdown != null) countdown.cancel();
        resend.setEnabled(true);
        resend.setAlpha(1f);
        resend.setText(AppLanguage.tr("Send a new code"));
    }

    private void askForAddress() {
        sentTo = null;
        if (countdown != null) countdown.cancel();
        emailInput.setEnabled(true);
        codeArea.setVisibility(View.GONE);
        action.setText(AppLanguage.tr("Send me a code"));
        say("We will email you a 6 digit code. No password needed.", false);
    }

    private void say(String text, boolean problem) {
        message.setText(AppLanguage.tr(text));
        message.setTextColor(getColor(problem ? R.color.loss : R.color.pf_8d9aae));
        if (problem) message.announceForAccessibility(message.getText());
    }

    private void busy(boolean on) {
        progress.setVisibility(on ? View.VISIBLE : View.GONE);
        action.setEnabled(!on);
    }
}
