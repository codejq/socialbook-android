package com.piisoft.socialbook;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Message;
import android.view.ViewGroup;
import android.webkit.PermissionRequest;
import android.widget.FrameLayout;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One social network, shown full screen inside the app. */
public class SiteActivity extends AppCompatActivity {

    public static final String EXTRA_NAME = "name";
    public static final String EXTRA_URL = "url";
    public static final String EXTRA_DESKTOP = "desktop";

    private WebView web;
    private SwipeRefreshLayout swipe;
    private LinearProgressIndicator progress;
    private View errorView;
    private String homeUrl;
    private String mobileUa;
    private boolean desktop;
    private ValueCallback<Uri[]> fileCallback;
    private FrameLayout content;
    private WebView popup;               // window.open() target, e.g. a Messenger call window
    private PermissionRequest pendingPermission;

    /** A site asked for camera / microphone (calls, voice notes): ask Android, then answer the page. */
    private final ActivityResultLauncher<String[]> permissionAsker = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), this::onPermissionResult);

    private final ActivityResultLauncher<Intent> filePicker = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (fileCallback == null) return;
                fileCallback.onReceiveValue(
                        WebChromeClient.FileChooserParams.parseResult(result.getResultCode(), result.getData()));
                fileCallback = null;
            });

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_site);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root), (v, insets) -> {
            Insets b = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(b.left, b.top, b.right, b.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        String name = getIntent().getStringExtra(EXTRA_NAME);
        homeUrl = getIntent().getStringExtra(EXTRA_URL);
        desktop = getIntent().getBooleanExtra(EXTRA_DESKTOP, false);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setTitle(name);
        toolbar.setSubtitle(Uri.parse(homeUrl).getHost());
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.inflateMenu(R.menu.site_menu);
        toolbar.getMenu().findItem(R.id.action_desktop).setChecked(desktop);
        toolbar.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_refresh) { reload(); return true; }
            if (id == R.id.action_desktop) {
                desktop = !item.isChecked();
                item.setChecked(desktop);
                Site.setDesktop(this, homeUrl, desktop);
                applyUserAgent();
                web.reload();
                return true;
            }
            if (id == R.id.action_share) {
                String u = web.getUrl() != null ? web.getUrl() : homeUrl;
                startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                        .setType("text/plain").putExtra(Intent.EXTRA_TEXT, u), null));
                return true;
            }
            if (id == R.id.action_browser) {
                openExternal(Uri.parse(web.getUrl() != null ? web.getUrl() : homeUrl));
                return true;
            }
            return false;
        });

        progress = findViewById(R.id.progress);
        errorView = findViewById(R.id.error_view);
        swipe = findViewById(R.id.swipe);
        web = findViewById(R.id.web);
        content = findViewById(R.id.content);
        swipe.setColorSchemeResources(R.color.brand);
        swipe.setOnRefreshListener(this::reload);
        swipe.setOnChildScrollUpCallback((parent, child) -> web.getScrollY() > 0);
        findViewById(R.id.btn_retry).setOnClickListener(v -> reload());

        setupWebView();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (popup != null) {
                    if (popup.canGoBack()) popup.goBack(); else closePopup();
                } else if (web.canGoBack()) {
                    web.goBack();
                } else {
                    finish();
                }
            }
        });

        if (savedInstanceState != null) {
            web.restoreState(savedInstanceState);
        } else {
            web.loadUrl(homeUrl);
        }
    }

    /**
     * WhatsApp Web and Messenger refuse phone browsers, so in desktop mode the
     * app identifies as desktop Chrome (same engine version as the phone's).
     */
    private void applyUserAgent() {
        WebSettings s = web.getSettings();
        if (desktop) {
            String version = "131.0.0.0";
            Matcher m = Pattern.compile("Chrome/([\\d.]+)").matcher(mobileUa);
            if (m.find()) version = m.group(1);
            s.setUserAgentString("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/" + version + " Safari/537.36");
            s.setUseWideViewPort(true);
            s.setLoadWithOverviewMode(true);
        } else {
            // Drop the "; wv" WebView marker: some sites block embedded browsers.
            s.setUserAgentString(mobileUa.replace("; wv", ""));
            s.setUseWideViewPort(true);
            s.setLoadWithOverviewMode(false);
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void setupWebView() {
        WebSettings s = web.getSettings();
        mobileUa = s.getUserAgentString();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        applyUserAgent();

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(web, true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleLink(view, request.getUrl());
            }

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                errorView.setVisibility(View.GONE);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                swipe.setRefreshing(false);
                CookieManager.getInstance().flush();
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    swipe.setRefreshing(false);
                    errorView.setVisibility(View.VISIBLE);
                }
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest request) {
                runOnUiThread(() -> askPermission(request));
            }

            @Override
            public void onPermissionRequestCanceled(PermissionRequest request) {
                if (pendingPermission == request) pendingPermission = null;
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture, Message resultMsg) {
                openPopup(resultMsg);
                return true;
            }

            @Override
            public void onProgressChanged(WebView view, int p) {
                progress.setVisibility(p < 100 ? View.VISIBLE : View.INVISIBLE);
                progress.setProgressCompat(p, true);
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                try {
                    filePicker.launch(params.createIntent());
                } catch (ActivityNotFoundException e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
        });

        web.setDownloadListener((url, userAgent, contentDisposition, mimeType, length) -> {
            if (url.startsWith("blob:") || url.startsWith("data:")) return;
            try {
                String name = URLUtil.guessFileName(url, contentDisposition, mimeType);
                DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url))
                        .setMimeType(mimeType)
                        .addRequestHeader("Cookie", CookieManager.getInstance().getCookie(url))
                        .addRequestHeader("User-Agent", userAgent)
                        .setTitle(name)
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
                ((DownloadManager) getSystemService(DOWNLOAD_SERVICE)).enqueue(r);
                Toast.makeText(this, R.string.downloading, Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                openExternal(Uri.parse(url));
            }
        });
    }

    /**
     * Web pages stay inside the app. Links meant for the Facebook / Messenger / WhatsApp
     * apps (fb-messenger://, intent://...) are opened as web pages instead, so calls and
     * chats never jump to another app. Other schemes (mailto:, tel:, ...) open normally.
     */
    private boolean handleLink(WebView view, Uri u) {
        String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase();
        if (scheme.equals("http") || scheme.equals("https")) return false;
        if (scheme.equals("about") || scheme.equals("blob") || scheme.equals("data") || scheme.equals("javascript")) return false;
        if (scheme.equals("intent")) {
            try {
                Intent i = Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME);
                String fallback = i.getStringExtra("browser_fallback_url");
                if (fallback != null) { view.loadUrl(fallback); return true; }
                Uri data = i.getData();
                if (data != null && data.getScheme() != null && data.getScheme().startsWith("http")) {
                    view.loadUrl(data.toString()); return true;
                }
                if (isSocialApp(i.getPackage()) || isSocialApp(i.getScheme())) return true; // stay here
                startActivity(i);
            } catch (Exception ignored) { }
            return true;
        }
        if (isSocialApp(scheme)) return true; // fb://, fb-messenger://, whatsapp:// ... stay in the app
        openExternal(u);
        return true;
    }

    private static boolean isSocialApp(String s) {
        if (s == null) return false;
        s = s.toLowerCase();
        return s.startsWith("fb") || s.startsWith("com.facebook") || s.contains("messenger")
                || s.startsWith("whatsapp") || s.startsWith("com.whatsapp") || s.startsWith("instagram")
                || s.startsWith("com.instagram");
    }

    /** window.open() (Messenger / WhatsApp call windows, login popups) opens on top, inside the app. */
    @SuppressLint("SetJavaScriptEnabled")
    private void openPopup(Message resultMsg) {
        closePopup();
        popup = new WebView(this);
        WebSettings ps = popup.getSettings();
        WebSettings s = web.getSettings();
        ps.setJavaScriptEnabled(true);
        ps.setDomStorageEnabled(true);
        ps.setDatabaseEnabled(true);
        ps.setMediaPlaybackRequiresUserGesture(false);
        ps.setSupportMultipleWindows(false);
        ps.setJavaScriptCanOpenWindowsAutomatically(true);
        ps.setUserAgentString(s.getUserAgentString());
        ps.setUseWideViewPort(s.getUseWideViewPort());
        ps.setLoadWithOverviewMode(s.getLoadWithOverviewMode());
        ps.setBuiltInZoomControls(true);
        ps.setDisplayZoomControls(false);
        CookieManager.getInstance().setAcceptThirdPartyCookies(popup, true);
        popup.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleLink(view, request.getUrl());
            }
        });
        popup.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest request) {
                runOnUiThread(() -> askPermission(request));
            }

            @Override
            public void onPermissionRequestCanceled(PermissionRequest request) {
                if (pendingPermission == request) pendingPermission = null;
            }

            @Override
            public void onCloseWindow(WebView window) {
                closePopup();
            }
        });
        popup.setBackgroundColor(0xFFFFFFFF);
        content.addView(popup, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
        transport.setWebView(popup);
        resultMsg.sendToTarget();
    }

    private void closePopup() {
        if (popup == null) return;
        content.removeView(popup);
        popup.stopLoading();
        popup.destroy();
        popup = null;
    }

    private void askPermission(PermissionRequest request) {
        List<String> need = new ArrayList<>();
        for (String r : request.getResources()) {
            String p = androidPermission(r);
            if (p != null && ContextCompat.checkSelfPermission(this, p) != PackageManager.PERMISSION_GRANTED
                    && !need.contains(p)) need.add(p);
        }
        if (need.isEmpty()) { grantAllowed(request); return; }
        if (pendingPermission != null) pendingPermission.deny();
        pendingPermission = request;
        permissionAsker.launch(need.toArray(new String[0]));
    }

    private void onPermissionResult(Map<String, Boolean> result) {
        PermissionRequest r = pendingPermission;
        pendingPermission = null;
        if (r == null) return;
        if (result.containsValue(false)) Toast.makeText(this, R.string.perm_denied, Toast.LENGTH_LONG).show();
        grantAllowed(r);
    }

    /** Grants the page whatever Android allowed (camera and/or microphone). */
    private void grantAllowed(PermissionRequest request) {
        List<String> ok = new ArrayList<>();
        for (String r : request.getResources()) {
            String p = androidPermission(r);
            if (p == null) {
                if (PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID.equals(r)) ok.add(r);
            } else if (ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED) {
                ok.add(r);
            }
        }
        if (ok.isEmpty()) request.deny(); else request.grant(ok.toArray(new String[0]));
    }

    private static String androidPermission(String resource) {
        if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)) return Manifest.permission.CAMERA;
        if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)) return Manifest.permission.RECORD_AUDIO;
        return null;
    }

    private void reload() {
        errorView.setVisibility(View.GONE);
        if (web.getUrl() == null) web.loadUrl(homeUrl); else web.reload();
    }

    private void openExternal(Uri u) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, u));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.no_app_found, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        web.saveState(outState);
    }

    @Override
    protected void onPause() {
        super.onPause();
        AppLock.onBackground();
        CookieManager.getInstance().flush();
        web.onPause();
        if (popup != null) popup.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        AppLock lock = new AppLock(this);
        if (lock.needsUnlock()) startActivity(new Intent(this, LockActivity.class));
        else AppLock.onForeground(lock);
        web.onResume();
        if (popup != null) popup.onResume();
    }

    @Override
    protected void onDestroy() {
        closePopup();
        web.destroy();
        super.onDestroy();
    }
}
