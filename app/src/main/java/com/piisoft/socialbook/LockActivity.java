package com.piisoft.socialbook;

import android.os.Bundle;
import android.os.CountDownTimer;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** PIN screen shown when the app lock is on. */
public class LockActivity extends AppCompatActivity {
    private AppLock lock;
    private EditText pin;
    private TextView message;
    private MaterialButton unlock;
    private CountDownTimer timer;

    @Override protected void onCreate(Bundle b) {
        EdgeToEdge.enable(this);
        super.onCreate(b);
        setContentView(R.layout.activity_lock);
        lock = new AppLock(this);
        pin = findViewById(R.id.pin);
        message = findViewById(R.id.message);
        unlock = findViewById(R.id.unlock);
        pin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        pin.setOnEditorActionListener((v, id, e) -> {
            if (id == EditorInfo.IME_ACTION_DONE || (e != null && e.getKeyCode() == KeyEvent.KEYCODE_ENTER)) { tryUnlock(); return true; }
            return false;
        });
        unlock.setOnClickListener(v -> tryUnlock());
        findViewById(R.id.forgot).setOnClickListener(v -> new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.forgot_title).setMessage(R.string.forgot_text)
                .setPositiveButton(R.string.reset_app, (d, w) -> { AppLock.wipe(this); lock.removePin(); finish(); })
                .setNegativeButton(R.string.cancel, null).show());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { finishAffinity(); }
        });
        refreshLockout();
    }

    private void tryUnlock() {
        String p = pin.getText().toString();
        if (p.isEmpty()) return;
        AppLock.Result r = lock.check(this, p);
        pin.setText("");
        switch (r) {
            case OK: case DESTROYED: finish(); break;     // self-destruct looks like a normal unlock
            case WRONG: message.setText(getString(R.string.wrong_pin, lock.triesLeft())); break;
            case LOCKED: refreshLockout(); break;
        }
    }

    private void refreshLockout() {
        long ms = lock.lockedFor();
        if (timer != null) timer.cancel();
        boolean locked = ms > 0;
        pin.setEnabled(!locked); unlock.setEnabled(!locked);
        if (!locked) { message.setText(R.string.enter_pin); return; }
        timer = new CountDownTimer(ms, 1000) {
            @Override public void onTick(long left) {
                long s = left / 1000;
                message.setText(getString(R.string.locked_for, s >= 3600 ? (s / 3600) + "h " + (s % 3600 / 60) + "m" : (s / 60) + ":" + String.format(java.util.Locale.US, "%02d", s % 60)));
            }
            @Override public void onFinish() { refreshLockout(); }
        }.start();
    }

    @Override protected void onDestroy() { if (timer != null) timer.cancel(); super.onDestroy(); }
}
