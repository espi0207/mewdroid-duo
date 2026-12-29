/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The account's saves in Steam's cloud, the ones that the game on the PC uses. Nothing moves by itself: the player sees what there
 * is on each side and says which one goes where. What is going to be replaced is always kept first, here, with the other copies; and
 * if it cannot be kept, it is not replaced. Nothing is ever deleted from the account.
 * It blocks: never from the screen's thread. One at a time, open to close.
 */
final class CloudSaves {
    static final int OK = 0, NO_NET = 1, SIGN_IN_AGAIN = 2, NOT_OWNED = 3, FAILED = 4, CHANGED = 5;
    private static final String TAG = "MewDroid", ROOT = "%WinAppDataRoaming%";
    private static final Pattern NAME = Pattern.compile("(?:%WinAppDataRoaming%/?)?Glaiel Games/Mewgenics/(\\d{17})/saves/steamcampaign0([1-3])\\.sav", Pattern.CASE_INSENSITIVE);

    private CloudSaves() { }

    private static native int open(int app, String account, String token, String device);
    private static native String[] files();
    private static native byte[] download(String name);
    private static native boolean upload(String name, byte[] b);
    private static native long begin(String[] up, String[] gone);
    private static native boolean end(long batch, boolean ok);
    private static native boolean callOff(String name, String sha);
    private static native void close();

    /** What Steam has for a slot, and its file, brought here to be looked at. */
    static final class Save { String name, sha; long when; File file; }
    static final class Answer { int how; final Save[] slots = new Save[3]; }

    static String sha(byte[] b) {
        try {
            StringBuilder s = new StringBuilder();
            for (byte x : MessageDigest.getInstance("SHA-1").digest(b)) s.append(Character.forDigit(x >> 4 & 15, 16)).append(Character.forDigit(x & 15, 16));
            return s.toString();
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    private interface Work { int go(String account) throws IOException; }
    /** One session, start to end. */
    private static synchronized int with(Context c, Work w) {
        String[] s = SteamAccount.session(c);
        if (s == null) return SIGN_IN_AGAIN;
        try {
            int how = open(SteamAccount.APP, s[0], s[1], SteamAccount.device());
            SteamAccount.said(c, how == OK ? SteamAccount.OK : how == SIGN_IN_AGAIN ? SteamAccount.SIGN_IN_AGAIN : how == NOT_OWNED ? SteamAccount.NOT_OWNED : SteamAccount.NO_NET);
            if (how != OK) return how;
            Pending p = new Pending(c, s[0]);
            try { p.settle(); return w.go(s[0]); }
            finally {
                close();
                // the line went in the middle: once more now, rather than leave the account waiting until the next time
                if (p.any() && open(SteamAccount.APP, s[0], s[1], SteamAccount.device()) == OK) try { p.settle(); } finally { close(); }
            }
        } catch (IOException | RuntimeException | UnsatisfiedLinkError e) {
            Log.w(TAG, "steam saves: " + e);
            return FAILED;
        } finally { Arrays.fill(s, null); }
    }

    /** The account's own, by slot. Those of another account's folder, that Steam also keeps, are not looked at. */
    private static Save[] list(String account) throws IOException {
        String[] l = files();
        if (l == null) throw new IOException("the list");
        Save[] r = new Save[3];
        for (int i = 0; i + 2 < l.length; i += 3) {
            Matcher m = NAME.matcher(l[i]);
            if (!m.matches() || !m.group(1).equals(account) || !l[i + 1].matches("[0-9a-fA-F]{40}")) continue;
            Save s = new Save();
            s.name = l[i];
            s.sha = l[i + 1].toLowerCase(java.util.Locale.ROOT);
            s.when = Long.parseLong(l[i + 2]) * 1000;
            int k = m.group(2).charAt(0) - '1';
            if (r[k] == null || r[k].when < s.when) r[k] = s;
        }
        return r;
    }

    /** What Steam has. Each one is brought to the cache, whole and checked, but goes nowhere yet. */
    static Answer look(Context c) {
        Answer a = new Answer();
        a.how = with(c, account -> {
            Save[] l = list(account);
            for (int k = 0; k < 3; k++) {
                if (l[k] == null) continue;
                File f = new File(c.getCacheDir(), "steam-save-" + (k + 1) + ".sav");
                if (!f.isFile() || !sha(Files.readAllBytes(f.toPath())).equals(l[k].sha)) {
                    byte[] b = download(l[k].name);
                    if (b == null || !sha(b).equals(l[k].sha)) throw new IOException("down " + (k + 1));
                    try (FileOutputStream o = new FileOutputStream(f)) { o.write(b); }
                }
                l[k].file = f;
                a.slots[k] = l[k];
            }
            return OK;
        });
        return a;
    }

    /** This save to Steam, over `seen`, which is what the player was shown (null: there was none). If Steam has another by now, nothing. */
    static int send(Context c, byte[] save, int slot, Save seen, File userDir) {
        return with(c, account -> {
            Save now = list(account)[slot];
            if (seen == null ? now != null : now == null || !now.sha.equals(seen.sha)) return CHANGED;
            if (now != null) {
                if (!sha(Files.readAllBytes(seen.file.toPath())).equals(now.sha)) return CHANGED;
                SaveManager.keepCloud(seen.file, userDir, slot);
            }
            String name = now != null ? now.name : ROOT + "Glaiel Games/Mewgenics/" + account + "/saves/" + SaveManager.SLOT_FILES[slot], sha = sha(save);
            Pending p = new Pending(c, account);
            long batch = begin(new String[] { name }, new String[0]);
            if (batch == 0) throw new IOException("Steam takes nothing now");
            boolean ok = false;
            try {
                p.opened(batch);
                p.going(name, sha);
                ok = upload(name, save);
                if (ok) p.going(null, null);
            } finally { if (end(batch, ok) && ok) p.opened(0); }
            if (!ok) throw new IOException("up");
            now = list(account)[slot];
            if (now == null || !now.sha.equals(sha)) throw new IOException("it is not there");
            return OK;
        });
    }

    /**
     * What this device has open in Steam's cloud, on disk before it is asked for. If the device sleeps, the line goes or the app is
     * closed half way, the file stays "busy" and the account "with too many pending", for the PC too: it is closed as soon as there
     * is a session again. From TboiDroid Duo.
     */
    private static final class Pending {
        private static final long OLD = 24 * 3600_000L;       // Steam has forgotten it long before
        private final File f; private final String account; private long batch; private String name, sha;
        Pending(Context c, String account) { f = new File(c.getNoBackupFilesDir(), "steam-saves-open"); this.account = account; }
        boolean any() { return f.isFile(); }
        private void keep() throws IOException {
            if (batch == 0) { Files.deleteIfExists(f.toPath()); return; }
            File t = new File(f.getPath() + ".new");
            try (FileOutputStream o = new FileOutputStream(t)) {
                o.write((account + "\n" + Long.toUnsignedString(batch) + "\n" + (name == null ? "" : sha + "\n" + name + "\n")).getBytes(StandardCharsets.UTF_8));
                o.getFD().sync();
            }
            if (!t.renameTo(f)) throw new IOException("rename");
        }
        void opened(long b) throws IOException { batch = b; name = sha = null; keep(); }
        void going(String n, String h) throws IOException { name = n; sha = h; keep(); }
        void settle() throws IOException {
            if (!f.isFile()) return;
            String[] l = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).split("\n");
            if (l.length < 2 || !l[1].matches("\\d{1,20}") || Math.abs(System.currentTimeMillis() - f.lastModified()) > OLD) { opened(0); return; }
            if (!l[0].equals(account)) return;
            if (l.length > 3 && l[2].matches("[0-9a-f]{40}") && !callOff(l[3], l[2]) || !end(Long.parseUnsignedLong(l[1]), false)) throw new IOException("what was left open");
            Log.i(TAG, "steam saves: closed what was left open");
            opened(0);
        }
    }
}
