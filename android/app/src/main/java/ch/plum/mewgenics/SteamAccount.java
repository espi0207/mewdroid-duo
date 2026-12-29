/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * The player's own Steam account, so that the achievements the game gives reach it. The password is never typed here nor
 * seen: Steam shows a code, the player's Steam app approves it, and what comes back is a key for this device alone, which
 * the player can take away from Steam whenever they like.
 *
 * That key is as good as being signed in. It is kept encrypted with another one that lives in the device's Keystore and
 * cannot be taken out of it, in a folder that goes in no backup; it is never written to the log, and it is sent to nobody
 * but Steam.
 */
final class SteamAccount {
    static final int APP = 686060;
    static final int OFF = 0, BUSY = 1, OK = 2, NO_NET = 3, SIGN_IN_AGAIN = 4, NOT_OWNED = 5;
    private static final String TAG = "MewDroid", ALIAS = "steam-session", NAME = "steam_name", CIPHER = "AES/GCM/NoPadding";

    private SteamAccount() { }

    static native String begin(String device);
    static native String[] poll();
    static native void forget();
    static native byte[] squares(String url);
    private static native int revoke(String account, String token);
    private static native int owns(int app, String account, String token);
    private static native boolean start(int app, String account, String token, String device, String list);
    private static native int look(int app, String account, String token, String device, String file);
    private static native void keepAt(String file);
    /** An achievement that the game has just given, once; null when there are no more. */
    static native String given();
    private static native void hurry();
    private static native int state();

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences(Launcher.PREFS, Context.MODE_PRIVATE); }
    private static File file(Context c) { return new File(c.getNoBackupFilesDir(), "steam-session"); }
    private static File list(Context c) { return new File(c.getNoBackupFilesDir(), "steam-waiting.txt"); }
    /** One digit. A file of its own: the game runs in another process, and two of them writing the same preferences undo each other. */
    private static File state(Context c) { return new File(c.getNoBackupFilesDir(), "steam-state"); }
    /** Steam's last answer about the achievements, for the screen that shows them. */
    private static File kept(Context c) { return new File(c.getNoBackupFilesDir(), "steam-achievements"); }
    /** As it will show in the account's list of devices. */
    static String device() { return "MewDroid Duo (" + Build.MODEL.replaceAll("[^ -~]", "").trim() + ")"; }

    private static SecretKey key(boolean make) throws GeneralSecurityException, IOException {
        KeyStore s = KeyStore.getInstance("AndroidKeyStore");
        s.load(null);
        SecretKey k = (SecretKey) s.getKey(ALIAS, null);
        if (k != null || !make) return k;
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
        return g.generateKey();
    }

    /** The account's number and its key, or null. One that cannot be read any more (another device, a wiped Keystore) is dropped. */
    static String[] session(Context c) {
        File f = file(c);
        if (!f.exists()) return null;
        byte[] clear = null;
        try {
            byte[] b = Files.readAllBytes(f.toPath());
            SecretKey k = key(false);
            if (k == null || b.length < 13 || b.length > 8192) throw new GeneralSecurityException("no key");
            Cipher x = Cipher.getInstance(CIPHER);
            x.init(Cipher.DECRYPT_MODE, k, new GCMParameterSpec(128, b, 0, 12));
            x.updateAAD(c.getPackageName().getBytes(StandardCharsets.UTF_8));
            clear = x.doFinal(b, 12, b.length - 12);
            String[] s = new String(clear, StandardCharsets.UTF_8).split("\n");
            return s.length == 2 && s[0].matches("\\d{17}") ? s : null;
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            Log.w(TAG, "steam: the session cannot be read: " + e.getClass().getSimpleName());
            if (e instanceof GeneralSecurityException) f.delete();
            return null;
        } finally { if (clear != null) Arrays.fill(clear, (byte) 0); }
    }

    static boolean keep(Context c, String account, String name, String token) {
        byte[] clear = (account + "\n" + token).getBytes(StandardCharsets.UTF_8);
        File f = file(c), t = new File(f.getPath() + ".new");
        try {
            Cipher x = Cipher.getInstance(CIPHER);
            x.init(Cipher.ENCRYPT_MODE, key(true));
            x.updateAAD(c.getPackageName().getBytes(StandardCharsets.UTF_8));
            byte[] b = x.doFinal(clear), iv = x.getIV();
            if (iv.length != 12) throw new GeneralSecurityException("iv");
            try (FileOutputStream o = new FileOutputStream(t)) { o.write(iv); o.write(b); o.getFD().sync(); }
            if (!t.renameTo(f)) throw new IOException("rename");
            prefs(c).edit().putString(NAME, name).apply();
            state(c).delete();
            kept(c).delete();
            return true;
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            Log.w(TAG, "steam: the session cannot be kept: " + e.getClass().getSimpleName());
            t.delete();
            return false;
        } finally { Arrays.fill(clear, (byte) 0); }
    }

    static final int KEPT = 0, NOT_KEPT = 1, WITHOUT_GAME = 2, WITHOUT_GAME_UNTOLD = 3;
    /** After signing in. An account without the game has no use here: Steam is told to forget this device, and nothing is kept.
     *  If Steam does not say, it is kept, and asked again before the first achievement is sent. */
    static int welcome(Context c, String account, String name, String token) {
        if (owns(APP, account, token) != 0) return keep(c, account, name, token) ? KEPT : NOT_KEPT;
        return revoke(account, token) == 0 ? WITHOUT_GAME : WITHOUT_GAME_UNTOLD;
    }

    static boolean in(Context c) { return file(c).exists(); }
    static String name(Context c) { return prefs(c).getString(NAME, "Steam"); }
    /** How it went the last time: OK, SIGN_IN_AGAIN... */
    static int last(Context c) {
        try { byte[] b = Files.readAllBytes(state(c).toPath()); return b.length == 1 && b[0] >= '0' && b[0] <= '5' ? b[0] - '0' : OFF; }
        catch (IOException none) { return OFF; }
    }

    /** Whoever asks Steam from the menu leaves said how it went, for the menu to tell it. Without an answer, what was known stays. */
    static void said(Context c, int how) {
        if (how == OK || how == SIGN_IN_AGAIN || how == NOT_OWNED) write(c, how);
    }
    private static void write(Context c, int how) {
        try { Files.write(state(c).toPath(), new byte[] { (byte) ('0' + how) }); } catch (IOException e) { Log.w(TAG, "steam: " + e.getClass().getSimpleName()); }
    }

    /** Achievements the game has given and Steam does not have yet. */
    static int waiting(Context c) {
        try { return Math.max(0, Files.readAllLines(list(c).toPath()).size() - 1); }
        catch (IOException | RuntimeException none) { return 0; }
    }

    /** Tells Steam, and forgets it here whatever Steam says. False: it is still in the account's list of devices. */
    static boolean leave(Context c) {
        String[] s = session(c);
        boolean told = s != null && revoke(s[0], s[1]) == 0;
        file(c).delete();
        try { KeyStore k = KeyStore.getInstance("AndroidKeyStore"); k.load(null); k.deleteEntry(ALIAS); } catch (GeneralSecurityException | IOException e) { Log.w(TAG, "steam: " + e.getClass().getSimpleName()); }
        prefs(c).edit().remove(NAME).remove(GOT).remove(ALL).apply();
        state(c).delete();
        kept(c).delete();
        return told;
    }

    // ---- the achievements' screen -----------------------------------------------------------------------------------

    private static final String GOT = "steam_got", ALL = "steam_all";
    /** Asks Steam what the account has. It blocks, and it only asks: nothing is sent to the account from here. OK, NO_NET... */
    static int look(Context c) {
        String[] s = session(c);
        if (s == null) return SIGN_IN_AGAIN;
        int how = look(APP, s[0], s[1], device(), kept(c).getPath());
        said(c, how);
        return how;
    }
    /** What Steam said the last time, in this language, with what has been given here and still waits; null if it has said nothing yet. */
    static java.util.List<Badges.Badge> badges(Context c, String language) {
        if (!in(c)) return null;
        java.util.List<String> wait = new java.util.ArrayList<>();
        try { wait = Files.readAllLines(list(c).toPath()); if (!wait.isEmpty()) wait.remove(0); } catch (IOException | RuntimeException none) { /* nothing waits */ }
        try { return Badges.read(Files.readAllBytes(kept(c).toPath()), APP, Badges.language(language), wait); }
        catch (IOException none) { return null; }
    }
    /** When Steam said it. */
    static long badgesDay(Context c) { return kept(c).lastModified(); }
    /** For the menu's first page, which does not read them all: {those it has, all}, or null. Written by the screen that does. */
    static int[] count(Context c) { int n = prefs(c).getInt(ALL, 0); return n > 0 ? new int[] { prefs(c).getInt(GOT, 0), n } : null; }
    static void counted(Context c, java.util.List<Badges.Badge> l) { prefs(c).edit().putInt(GOT, Badges.got(l)).putInt(ALL, l.size()).apply(); }

    // ---- while the game runs ---------------------------------------------------------------------------------------

    private static boolean on;
    /** Before the game starts. */
    static void play(Context c) {
        String[] s = session(c);
        if (s != null) keepAt(kept(c).getPath());
        on = s != null && start(APP, s[0], s[1], device(), list(c).getPath());
    }
    static boolean playing() { return on; }
    /** The game goes to the background: what is waiting goes now. */
    static void pause(Context c) {
        if (!on) return;
        hurry();
        int s = state() & 255;
        if (s >= OK) write(c, s);
    }
}
