package com.piisoft.socialbook;

import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** Set / change / remove the app PIN and the self-destruct PIN. */
public class LockSettingsActivity extends AppCompatActivity {
    private AppLock lock;

    @Override protected void onCreate(Bundle b) {
        EdgeToEdge.enable(this);
        super.onCreate(b);
        setContentView(R.layout.activity_lock_settings);
        lock = new AppLock(this);
        MaterialToolbar t = findViewById(R.id.toolbar);
        t.setNavigationOnClickListener(v -> finish());
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root), (v, insets) -> {
            Insets s = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            t.setPadding(0, s.top, 0, 0);
            v.setPadding(s.left, 0, s.right, s.bottom);
            return insets;
        });
        findViewById(R.id.setPin).setOnClickListener(v -> askNew(R.string.set_pin, p -> { lock.setPin(p); toast(R.string.pin_saved); refresh(); }));
        findViewById(R.id.removePin).setOnClickListener(v -> { lock.removePin(); toast(R.string.pin_removed); refresh(); });
        findViewById(R.id.setDestroy).setOnClickListener(v -> askNew(R.string.set_destroy, p -> {
            if (lock.isMainPin(p)) { toast(R.string.destroy_same); return; }
            lock.setDestroyPin(p); toast(R.string.pin_saved); refresh();
        }));
        findViewById(R.id.removeDestroy).setOnClickListener(v -> { lock.removeDestroyPin(); refresh(); });
        refresh();
    }

    private void toast(int s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private void refresh() {
        boolean on = lock.enabled();
        ((TextView) findViewById(R.id.status)).setText(on ? R.string.lock_on : R.string.lock_off);
        ((MaterialButton) findViewById(R.id.setPin)).setText(on ? R.string.change_pin : R.string.set_pin);
        findViewById(R.id.removePin).setEnabled(on);
        findViewById(R.id.destroyCard).setAlpha(on ? 1f : 0.45f);
        findViewById(R.id.setDestroy).setEnabled(on);
        ((MaterialButton) findViewById(R.id.setDestroy)).setText(lock.hasDestroyPin() ? R.string.change_destroy : R.string.set_destroy);
        findViewById(R.id.removeDestroy).setEnabled(lock.hasDestroyPin());
    }

    interface PinCallback { void got(String pin); }

    private void askNew(int title, PinCallback cb) {
        EditText a = field(R.string.new_pin), c = field(R.string.confirm_pin);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(a); box.addView(c);
        AlertDialog d = new MaterialAlertDialogBuilder(this).setTitle(title).setView(box)
                .setPositiveButton(R.string.save, null).setNegativeButton(R.string.cancel, null).show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String p = a.getText().toString(), q = c.getText().toString();
            if (p.length() < 4 || p.length() > 8) { a.setError(getString(R.string.pin_length)); return; }
            if (!p.equals(q)) { c.setError(getString(R.string.pin_mismatch)); return; }
            d.dismiss(); cb.got(p);
        });
    }

    private EditText field(int hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        return e;
    }
}
