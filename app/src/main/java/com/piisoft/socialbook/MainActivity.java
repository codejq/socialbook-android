package com.piisoft.socialbook;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

/** Home: a grid of social networks. */
public class MainActivity extends AppCompatActivity {

    static final String PRIVACY_URL = "https://codejq.github.io/socialbook-android/privacy.html";
    static final String CHILD_SAFETY_URL = "https://codejq.github.io/socialbook-android/child-safety.html";
    static final String REPORT_EMAIL = "mali@qb-solutions.us";

    private RecyclerView grid;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        View header = findViewById(R.id.header);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root), (v, insets) -> {
            Insets b = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            header.setPadding(header.getPaddingLeft(), b.top + dp(16), header.getPaddingRight(), header.getPaddingBottom());
            grid.setPadding(dp(12), dp(12), dp(12), b.bottom + dp(12));
            return insets;
        });

        grid = findViewById(R.id.grid);
        int cols = Math.max(3, (int) (getResources().getConfiguration().screenWidthDp / 120));
        grid.setLayoutManager(new GridLayoutManager(this, cols));
        findViewById(R.id.btn_menu).setOnClickListener(this::showMenu);
    }

    @Override
    protected void onPause() {
        super.onPause();
        AppLock.onBackground();
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppLock lock = new AppLock(this);
        if (lock.needsUnlock()) startActivity(new Intent(this, LockActivity.class));
        else AppLock.onForeground(lock);
        grid.setAdapter(new Adapter(Site.all(this)));
    }

    private void showMenu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.inflate(R.menu.main_menu);
        m.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_add) { addSite(); return true; }
            if (id == R.id.action_signout) {
                AppLock.wipe(this);
                Toast.makeText(this, R.string.signout_done, Toast.LENGTH_LONG).show();
                return true;
            }
            if (id == R.id.action_lock) { startActivity(new Intent(this, LockSettingsActivity.class)); return true; }
            if (id == R.id.action_report) {
                Intent mail = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + REPORT_EMAIL));
                mail.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.report_subject));
                try { startActivity(mail); }
                catch (android.content.ActivityNotFoundException e) {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(CHILD_SAFETY_URL)));
                }
                return true;
            }
            if (id == R.id.action_privacy) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_URL)));
                return true;
            }
            return false;
        });
        m.show();
    }

    private void addSite() {
        EditText name = new EditText(this);
        name.setHint(R.string.add_site_name);
        name.setSingleLine(true);
        EditText url = new EditText(this);
        url.setHint(R.string.add_site_url);
        url.setSingleLine(true);
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(name);
        box.addView(url);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.add_site)
                .setView(box)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.add, (d, w) -> {
                    String n = name.getText().toString().trim();
                    String u = url.getText().toString().trim();
                    if (!u.matches("(?i)^https?://.*")) u = "https://" + u;
                    if (n.isEmpty() || Uri.parse(u).getHost() == null || !u.contains(".")) {
                        Toast.makeText(this, R.string.invalid_url, Toast.LENGTH_LONG).show();
                        return;
                    }
                    Site.addCustom(this, n, u);
                    grid.setAdapter(new Adapter(Site.all(this)));
                })
                .show();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private class Adapter extends RecyclerView.Adapter<Adapter.Holder> {
        private final List<Site> sites;

        Adapter(List<Site> sites) { this.sites = sites; }

        class Holder extends RecyclerView.ViewHolder {
            final TextView badge, name;
            Holder(View v) {
                super(v);
                badge = v.findViewById(R.id.badge);
                name = v.findViewById(R.id.name);
            }
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_site, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            Site s = sites.get(position);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(s.color);
            h.badge.setBackground(circle);
            h.badge.setText(s.badge);
            h.badge.setTextColor(s.color == 0xFFF7C600 ? 0xFF111111 : 0xFFFFFFFF);
            h.badge.setTextSize(s.badge.length() > 1 ? 19 : 24);
            h.name.setText(s.name);
            h.itemView.setOnClickListener(v -> startActivity(new Intent(MainActivity.this, SiteActivity.class)
                    .putExtra(SiteActivity.EXTRA_NAME, s.name)
                    .putExtra(SiteActivity.EXTRA_URL, s.url)
                    .putExtra(SiteActivity.EXTRA_DESKTOP, Site.desktopFor(MainActivity.this, s))));
            h.itemView.setOnLongClickListener(v -> {
                if (!s.custom) return false;
                new MaterialAlertDialogBuilder(MainActivity.this)
                        .setTitle(getString(R.string.remove_site, s.name))
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.remove, (d, w) -> {
                            Site.removeCustom(MainActivity.this, s.url);
                            grid.setAdapter(new Adapter(Site.all(MainActivity.this)));
                        })
                        .show();
                return true;
            });
        }

        @Override
        public int getItemCount() { return sites.size(); }
    }
}
