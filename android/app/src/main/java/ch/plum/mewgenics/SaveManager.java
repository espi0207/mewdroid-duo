package ch.plum.mewgenics;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Import and export Mewgenics PC save files (steamcampaign01.sav .. steamcampaign03.sav).
 *
 * On Windows Steam, saves live in %APPDATA%\Glaiel Games\Mewgenics\<SteamID64>\saves\.
 * This port uses fake SteamID 76561197960265729 (0x0110000100000001); the game loads the saves of
 * any Steam account. On import, we validate the SQLite3 database on a copy, back up any existing
 * save in the target slot, remove stale WAL/SHM sidecars, and store the file byte for byte.
 */
final class SaveManager {
    static final String STEAM_ID = "76561197960265729";
    static final String[] SLOT_FILES = {
        "steamcampaign01.sav",
        "steamcampaign02.sav",
        "steamcampaign03.sav"
    };

    static final class Result {
        final boolean ok;
        final String message;
        Result(boolean ok, String message) { this.ok = ok; this.message = message; }
    }

    static File savesDir(File userDir) {
        return new File(userDir, "pref/Glaiel Games/Mewgenics/" + STEAM_ID + "/saves");
    }

    static File slotFile(File userDir, int slotIndex) {
        return new File(savesDir(userDir), SLOT_FILES[slotIndex]);
    }

    static String displayName(ContentResolver cr, Uri uri) {
        try (Cursor c = cr.query(uri, new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String s = c.getString(0);
                if (s != null && !s.isEmpty()) return s;
            }
        } catch (Exception ignored) {}
        String p = uri.getLastPathSegment();
        return p != null ? p : "save.sav";
    }

    /** The folder, on the way to the saves, that the app cannot write to, or null: one that somebody made from outside. A save that is
     *  locked by itself is dealt with by the runtime (w64_own.c); in a locked folder there is nothing it can do. */
    static File locked(File userDir) {
        for (File d = savesDir(userDir); d != null && d.getPath().startsWith(userDir.getPath()); d = d.getParentFile())
            if (d.exists() && !d.canWrite()) return d;
        return null;
    }

    /** Guess target slot (0..2) from filename like steamcampaign02.sav, defaulting to 0. */
    static int guessSlot(String filename) {
        if (filename == null) return 0;
        String l = filename.toLowerCase(Locale.ROOT);
        java.util.regex.Matcher own = java.util.regex.Pattern.compile("campaign0?([1-3])(?!\\d)").matcher(l);
        if (own.find()) return own.group(1).charAt(0) - '1';   // the date of a copy has digits too
        if (l.contains("03") || l.contains("slot3") || l.endsWith("3.sav")) return 2;
        if (l.contains("02") || l.contains("slot2") || l.endsWith("2.sav")) return 1;
        return 0;
    }

    static String slotSummary(Context ctx, File userDir, int slotIndex) {
        File f = slotFile(userDir, slotIndex);
        if (!f.isFile() || f.length() == 0) return ctx.getString(R.string.save_slot_empty, slotIndex + 1);
        SimpleDateFormat fmt = new SimpleDateFormat("dd.MM. HH:mm", ctx.getResources().getConfiguration().getLocales().get(0));
        return ctx.getString(R.string.save_slot_info, slotIndex + 1,
                Math.max(1.0, f.length() / 1024.0), fmt.format(new Date(f.lastModified())));
    }

    static String allSlotsSummary(Context ctx, File userDir) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < SLOT_FILES.length; i++) {
            if (i > 0) sb.append("  ·  ");
            sb.append(slotSummary(ctx, userDir, i));
        }
        return sb.toString();
    }

    static Result importSave(Context ctx, ContentResolver cr, Uri srcUri, File userDir, int slotIndex) {
        return put(ctx, () -> "file".equals(srcUri.getScheme()) ? new java.io.ByteArrayInputStream(SaveWhole.read(new File(srcUri.getPath()))) : cr.openInputStream(srcUri), userDir, slotIndex, ".pre_import_", R.string.save_import_ok, R.string.save_import_failed);
    }

    /** Puts an earlier copy back in its slot. What the slot had is kept first, so this can be undone the same way. */
    static Result restore(Context ctx, Copy c, File userDir) {
        Result r = put(ctx, () -> new FileInputStream(c.file), userDir, c.slot, ".before_return_", R.string.copy_done, R.string.copy_failed);
        if (r.ok) keepLast(new File(savesDir(userDir), "backups"), SLOT_FILES[c.slot] + ".before_return_", 5);
        return r;
    }

    /** One from Steam's cloud, in its slot. What the slot had is kept first, like in the rest. */
    static Result fromCloud(Context ctx, File from, File userDir, int slot) {
        Result r = put(ctx, () -> new FileInputStream(from), userDir, slot, ".before_cloud_", R.string.cloud_down_done, R.string.cloud_failed);
        if (r.ok) keepLast(new File(savesDir(userDir), "backups"), SLOT_FILES[slot] + ".before_cloud_", 5);
        return r;
    }
    /** What Steam had, before something from here takes its place there. On the disk when it returns, or it fails. */
    static void keepCloud(File from, File userDir, int slot) throws IOException { keep(from, userDir, slot, ".in_cloud_"); }
    /** All of them, before another version of the game opens them. */
    static void keepAll(File userDir) throws IOException {
        for (int k = 0; k < SLOT_FILES.length; k++) { File f = slotFile(userDir, k); if (f.isFile() && f.length() > 0) keep(f, userDir, k, ".before_version_"); }
    }
    private static void keep(File from, File userDir, int slot, String why) throws IOException {
        File dir = new File(savesDir(userDir), "backups");
        dir.mkdirs();
        File to = new File(dir, SLOT_FILES[slot] + why + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(new Date()) + ".sav");
        try (InputStream in = new FileInputStream(from); FileOutputStream out = new FileOutputStream(to)) {
            byte[] b = new byte[65536];
            for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
            out.getFD().sync();
        }
        if (to.length() != from.length()) throw new IOException("copy");
        keepLast(dir, SLOT_FILES[slot] + why, 5);
    }

    /** Before the game opens them. See SaveWhole.aside. */
    static void guard(File userDir) {
        for (int i = 0; i < SLOT_FILES.length; i++)
            try { if (SaveWhole.aside(slotFile(userDir, i))) android.util.Log.w("MewDroid", "slot " + (i + 1) + ": a journal of another save, set aside"); }
            catch (IOException | RuntimeException e) { android.util.Log.w("MewDroid", "slot " + (i + 1) + ": " + e); }
    }

    private interface Source { InputStream open() throws IOException; }

    private static Result put(Context ctx, Source from, File userDir, int slotIndex, String tag, int okText, int failText) {
        File dir = savesDir(userDir);
        dir.mkdirs();
        File target = slotFile(userDir, slotIndex);
        File tmp = new File(dir, target.getName() + ".import_tmp");
        File work = new File(ctx.getCacheDir(), target.getName() + ".import");
        try {
            try (InputStream in = from.open()) {
                if (in == null) return new Result(false, ctx.getString(R.string.save_err_open));
                byte[] hdr = new byte[16];
                int hread = readFully(in, hdr);
                byte[] magic = "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII);
                if (hread < 16 || !bytesEqual(hdr, magic)) {
                    return new Result(false, ctx.getString(R.string.save_err_not_sqlite));
                }
                try (FileOutputStream out = new FileOutputStream(tmp)) {
                    out.write(hdr, 0, hread);
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    out.getFD().sync();                    // on the disk before it takes the other's place
                }
            }

            // Validate it on a copy: Android deletes a database that it takes for corrupt
            MewSave.readableCopy(tmp, work);
            try (SQLiteDatabase db = SQLiteDatabase.openDatabase(work.getPath(), null,
                    SQLiteDatabase.OPEN_READONLY | SQLiteDatabase.NO_LOCALIZED_COLLATORS)) {
                if (!tableExists(db, "properties") && !tableExists(db, "cats")) {
                    tmp.delete();
                    return new Result(false, ctx.getString(R.string.save_err_no_tables));
                }
                try (Cursor c = db.rawQuery("PRAGMA quick_check(1)", null)) {
                    if (!c.moveToFirst() || !"ok".equals(c.getString(0))) throw new IOException(c.getCount() > 0 ? c.getString(0) : "quick_check");
                }
            } catch (Exception e) {
                tmp.delete();
                return new Result(false, ctx.getString(R.string.save_err_db, e.getMessage()));
            }

            File bak = null;
            // Back up any existing save in this slot before replacing
            if (target.isFile() && target.length() > 0) {
                File bakDir = new File(dir, "backups");
                bakDir.mkdirs();
                String ts = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(new Date());
                bak = new File(bakDir, target.getName() + tag + ts + ".sav");
                SaveWhole.settle(target);
                SaveWhole.copy(target, bak);
            }

            // Remove stale WAL/SHM/journal sidecars
            new File(target.getPath() + "-wal").delete();
            new File(target.getPath() + "-shm").delete();
            new File(target.getPath() + "-journal").delete();

            if (!tmp.renameTo(target)) {
                target.delete();
                if (!tmp.renameTo(target)) {
                    tmp.delete();
                    if (bak != null) SaveWhole.copy(bak, target);         // the slot keeps what it had
                    return new Result(false, ctx.getString(R.string.save_err_overwrite));
                }
            }
            return new Result(true, ctx.getString(okText,
                    slotIndex + 1, target.getName()));
        } catch (Exception e) {
            tmp.delete();
            return new Result(false, ctx.getString(failText, e.getMessage()));
        } finally {
            SQLiteDatabase.deleteDatabase(work);
        }
    }

    /** Saves that somebody copied to the app's folder by hand, but not to where the game looks: next to the game's files, loose in
     *  user/, or with the folder that the PC names after the Steam account, which here is always the same. */
    static java.util.List<Copy> strays(File files) {
        java.util.List<Copy> l = new java.util.ArrayList<>();
        walk(files, savesDir(new File(files, "user")), 0, l);
        l.sort((x, y) -> Long.compare(y.when, x.when));
        return l;
    }

    private static void walk(File dir, File right, int depth, java.util.List<Copy> l) {
        File[] all = depth > 8 || dir.equals(right) ? null : dir.listFiles();
        if (all == null) return;
        for (File f : all) {
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (f.isDirectory()) { if (!n.equals("backups") && !n.equals("jit_cache") && !n.equals("panel") && !n.equals("mods")) walk(f, right, depth + 1, l); }
            else if (n.matches("steamcampaign0[1-3]\\.sav") && f.length() > 0) l.add(new Copy(f, guessSlot(n), f.lastModified(), 0));
        }
    }

    /** One of the copies in the saves' "backups" folder: the game makes some by itself, and the app others. */
    static final class Copy {
        final File file;
        final int slot;
        final long when;
        final int why;                                      // a text of the app, 0 for the game's own
        long day = -1, percent = -1, frames = -1;           // -1: it could not be read
        boolean away;
        Copy(File file, int slot, long when, int why) { this.file = file; this.slot = slot; this.when = when; this.why = why; }
        boolean readable() { return day >= 0; }
    }

    private static final java.util.regex.Pattern OF_GAME = java.util.regex.Pattern.compile("steamcampaign0([1-3])_(\\d{4}-\\d\\d-\\d\\d_\\d\\d-\\d\\d)\\.savbackup"),
            OF_APP = java.util.regex.Pattern.compile("steamcampaign0([1-3])\\.sav\\.(pre_import|before_mods|before_return|before_class_off|before_cloud|in_cloud|before_version)_(\\d{8})[-_](\\d{6})\\.sav");

    /** Every copy there is, the newest first, without opening them. The date is the one in the name: the file's own is lost
     *  when somebody moves the folder to another device. The game writes it in UTC, the clock this port gives it. */
    static java.util.List<Copy> copies(File userDir) {
        java.util.List<Copy> l = new java.util.ArrayList<>();
        File[] all = new File(savesDir(userDir), "backups").listFiles();
        if (all == null) return l;
        SimpleDateFormat game = new SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.ROOT), app = new SimpleDateFormat("yyyyMMddHHmmss", Locale.ROOT);
        game.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        for (File f : all) {
            if (!f.isFile() || f.length() == 0) continue;
            java.util.regex.Matcher g = OF_GAME.matcher(f.getName()), a = OF_APP.matcher(f.getName());
            try {
                if (g.matches()) l.add(new Copy(f, g.group(1).charAt(0) - '1', game.parse(g.group(2)).getTime(), 0));
                else if (a.matches()) l.add(new Copy(f, a.group(1).charAt(0) - '1', app.parse(a.group(3) + a.group(4)).getTime(),
                        a.group(2).equals("pre_import") ? R.string.copy_import : a.group(2).equals("before_mods") ? R.string.copy_mods : a.group(2).equals("before_class_off") ? R.string.copy_class : a.group(2).equals("before_cloud") ? R.string.copy_cloud : a.group(2).equals("before_version") ? R.string.copy_version : a.group(2).equals("in_cloud") ? R.string.copy_in_cloud : R.string.copy_return));
            } catch (java.text.ParseException e) { /* not a name of ours */ }
        }
        l.sort((x, y) -> Long.compare(y.when, x.when));
        return l;
    }

    /** Reads what a copy has, on a copy of it. */
    static void look(Context ctx, Copy c) {
        File work = new File(ctx.getCacheDir(), "earlier.db");
        try {
            MewSave.readableCopy(c.file, work);
            long day = 0, percent = 0, frames = 0, away = 0;
            try (SQLiteDatabase db = SQLiteDatabase.openDatabase(work.getPath(), null, SQLiteDatabase.OPEN_READONLY | SQLiteDatabase.NO_LOCALIZED_COLLATORS);
                 Cursor q = db.rawQuery("select key, data from properties where key in ('current_day', 'save_file_percent', 'savefile_timer', 'on_adventure')", null)) {
                while (q.moveToNext()) {
                    long v = q.getLong(1);
                    switch (q.getString(0)) {
                    case "current_day": day = v; break;
                    case "save_file_percent": percent = v; break;
                    case "savefile_timer": frames = v; break;
                    default: away = v;
                    }
                }
            }
            c.percent = percent; c.frames = frames; c.away = away != 0; c.day = Math.max(0, day);
        } catch (IOException | RuntimeException e) {
            android.util.Log.w("MewDroid", "copy " + c.file.getName() + ": " + e);
        } finally {
            SQLiteDatabase.deleteDatabase(work);
        }
    }

    /** Leaves the last `n` files of that kind. Their names end in the date, so by name is by age. */
    static void keepLast(File dir, String start, int n) {
        File[] old = dir.listFiles((d, name) -> name.startsWith(start));
        if (old == null || old.length <= n) return;
        java.util.Arrays.sort(old);
        for (int k = 0; k < old.length - n; k++) old[k].delete();
    }

    static Result exportSave(Context ctx, ContentResolver cr, File userDir, int slotIndex, Uri dstUri, boolean clean) {
        File src = slotFile(userDir, slotIndex);
        if (!src.isFile() || src.length() == 0) {
            return new Result(false, ctx.getString(R.string.status_slot_empty, slotIndex + 1));
        }
        File tidy = clean ? new File(ctx.getCacheDir(), "clean.sav") : null;
        if (clean) {
            try { SaveCheck.clean(ctx, src, tidy, SaveMods.all()); src = tidy; }
            catch (IOException e) { android.util.Log.w("MewDroid", "clean copy", e); tidy.delete(); return new Result(false, ctx.getString(R.string.own_clean_failed)); }
        }
        try (InputStream in = new java.io.ByteArrayInputStream(SaveWhole.read(src)); OutputStream out = fresh(cr, dstUri)) {
            if (out == null) return new Result(false, ctx.getString(R.string.save_err_write));
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return new Result(true, ctx.getString(R.string.save_export_ok, slotIndex + 1, SLOT_FILES[slotIndex]));
        } catch (Exception e) {
            return new Result(false, ctx.getString(R.string.save_export_failed, e.getMessage()));
        } finally { if (tidy != null) tidy.delete(); }
    }

    /** Over a longer file, "w" alone may leave the end of the old one after the new. */
    private static OutputStream fresh(ContentResolver cr, Uri to) throws IOException {
        try { OutputStream o = cr.openOutputStream(to, "wt"); if (o != null) return o; } catch (IOException | RuntimeException e) { /* not all of them know it */ }
        return cr.openOutputStream(to);
    }

    private static boolean tableExists(SQLiteDatabase db, String name) {
        try (Cursor c = db.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", new String[] { name })) {
            return c.moveToFirst();
        }
    }

    private static int readFully(InputStream in, byte[] dst) throws IOException {
        int off = 0;
        while (off < dst.length) {
            int n = in.read(dst, off, dst.length - off);
            if (n <= 0) break;
            off += n;
        }
        return off;
    }

    private static boolean bytesEqual(byte[] a, byte[] b) {
        if (a.length != b.length) return false;
        for (int i = 0; i < a.length; i++) if (a[i] != b[i]) return false;
        return true;
    }
}
