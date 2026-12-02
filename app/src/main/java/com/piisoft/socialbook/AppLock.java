package com.piisoft.socialbook;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.util.Base64;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.webkit.WebViewDatabase;

import java.io.File;
import java.security.SecureRandom;
import java.security.spec.KeySpec;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * App lock: PIN (stored as a salted PBKDF2 hash), lockout that grows after every 5 wrong PINs,
 * and an optional self-destruct PIN that signs out of every site.
 */
public final class AppLock {
    public static final int TRIES = 5;
    private static final long FIRST_LOCKOUT = 60_000L, MAX_LOCKOUT = 24 * 3600_000L, RELOCK_AFTER = 30_000L;
    public enum Result { OK, WRONG, DESTROYED, LOCKED }

    private static long unlockedUntilBackground = -1; // elapsedRealtime when the app went to background; -1 = locked
    private final SharedPreferences sp;

    public AppLock(Context c) { sp = c.getApplicationContext().getSharedPreferences("lock", Context.MODE_PRIVATE); }

    public boolean enabled() { return sp.contains("pin"); }
    public boolean hasDestroyPin() { return sp.contains("destroy"); }

    public void setPin(String pin) { sp.edit().putString("pin", hash(pin)).putInt("fails", 0).putInt("level", 0).putLong("until", 0).apply(); unlockedUntilBackground = 0; }
    public void removePin() { sp.edit().remove("pin").remove("destroy").apply(); }
    public void setDestroyPin(String pin) { sp.edit().putString("destroy", hash(pin)).apply(); }
    /** Compares with the main PIN without counting an attempt. */
    public boolean isMainPin(String pin) { return enabled() && matches(pin, sp.getString("pin", "")); }

    public void removeDestroyPin() { sp.edit().remove("destroy").apply(); }

    /** True when the lock screen must be shown now. */
    public boolean needsUnlock() {
        if (!enabled()) return false;
        if (unlockedUntilBackground < 0) return true;
        return unlockedUntilBackground > 0 && SystemClock.elapsedRealtime() - unlockedUntilBackground > RELOCK_AFTER;
    }

    /** Call from onPause / onResume of every screen. */
    public static void onBackground() { if (unlockedUntilBackground == 0) unlockedUntilBackground = SystemClock.elapsedRealtime(); }
    public static void onForeground(AppLock l) { if (!l.needsUnlock() && unlockedUntilBackground > 0) unlockedUntilBackground = 0; }
    public static void relockNow() { unlockedUntilBackground = -1; }

    /** Milliseconds left before another try is allowed (0 = can try). Uses wall clock so it survives restarts. */
    public long lockedFor() { return Math.max(0, sp.getLong("until", 0) - System.currentTimeMillis()); }
    public int triesLeft() { return TRIES - sp.getInt("fails", 0); }

    public Result check(Context c, String pin) {
        if (lockedFor() > 0) return Result.LOCKED;
        if (hasDestroyPin() && matches(pin, sp.getString("destroy", ""))) {
            wipe(c);
            sp.edit().putInt("fails", 0).apply();
            unlockedUntilBackground = 0;
            return Result.DESTROYED;
        }
        if (matches(pin, sp.getString("pin", ""))) {
            sp.edit().putInt("fails", 0).putInt("level", 0).apply();
            unlockedUntilBackground = 0;
            return Result.OK;
        }
        int fails = sp.getInt("fails", 0) + 1;
        SharedPreferences.Editor e = sp.edit();
        if (fails >= TRIES) {
            int level = sp.getInt("level", 0);
            long ms = Math.min(MAX_LOCKOUT, FIRST_LOCKOUT << Math.min(level, 20));
            e.putLong("until", System.currentTimeMillis() + ms).putInt("level", level + 1).putInt("fails", 0);
            e.apply();
            return Result.LOCKED;
        }
        e.putInt("fails", fails).apply();
        return Result.WRONG;
    }

    /** Signs out of every site: cookies, site storage, saved form data and cache. */
    public static void wipe(Context c) {
        CookieManager cm = CookieManager.getInstance();
        cm.removeAllCookies(null);
        cm.flush();
        WebStorage.getInstance().deleteAllData();
        try { WebViewDatabase.getInstance(c).clearFormData(); WebViewDatabase.getInstance(c).clearHttpAuthUsernamePassword(); } catch (Exception ignored) { }
        deleteDir(c.getCacheDir());
    }

    private static void deleteDir(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) { if (k.isDirectory()) deleteDir(k); k.delete(); }
    }

    private static String hash(String pin) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        return Base64.encodeToString(salt, Base64.NO_WRAP) + ":" + Base64.encodeToString(pbkdf2(pin, salt), Base64.NO_WRAP);
    }

    private static boolean matches(String pin, String stored) {
        String[] p = stored.split(":");
        if (p.length != 2) return false;
        byte[] a = pbkdf2(pin, Base64.decode(p[0], Base64.NO_WRAP)), b = Base64.decode(p[1], Base64.NO_WRAP);
        if (a.length != b.length) return false;
        int d = 0; for (int i = 0; i < a.length; i++) d |= a[i] ^ b[i];
        return d == 0;
    }

    private static byte[] pbkdf2(String pin, byte[] salt) {
        try {
            KeySpec spec = new PBEKeySpec(pin.toCharArray(), salt, 20000, 256);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
}
