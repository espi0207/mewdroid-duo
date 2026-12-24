/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The mods in <game>/mods. The game is given every folder in there whose name does not start with "_" (android_main.c), in the
 * order of their names, so turning one off is putting that sign in front.
 */
final class Mods {
    /** The name to show, for the ones put in from the menu: the folder's own has no room for spaces or accents. */
    static final String NAME = ".mewdroid-name";
    private static final String PREF_LAST = "mods_last";
    private Mods() { }

    static final class Mod {
        File dir; String name;
        boolean on() { return !dir.getName().startsWith("_"); }
        /** Where it came from: "gb123" for number 123 of the library, "zip" for a file, or nothing. */
        String mark() { return dir.getName().replaceFirst("^.*_", ""); }
    }
    static final class Result { final boolean ok; final String message; Result(boolean ok, String m) { this.ok = ok; message = m; } }
    interface Progress { void at(String name, int percent); }

    static File folder(Context c) { return new File(Launcher.gameDir(c), "mods"); }

    private static String small(File f, int most) {
        try (InputStream in = new FileInputStream(f)) {
            byte[] b = new byte[most];
            int n = 0;
            for (int k; n < most && (k = in.read(b, n, most - n)) > 0; ) n += k;
            return new String(b, 0, n, StandardCharsets.UTF_8);
        } catch (IOException e) { return ""; }
    }

    static List<Mod> all(Context c) {
        List<Mod> out = new ArrayList<>();
        File[] in = folder(c).listFiles(File::isDirectory);
        if (in != null) for (File d : in) {
            if (d.getName().startsWith(".")) continue;
            Mod m = new Mod();
            m.dir = d;
            m.name = ModLibrary.words(small(new File(d, NAME), 400), 70);
            if (m.name.isEmpty()) {
                java.util.regex.Matcher t = java.util.regex.Pattern.compile("\"title\"\\s*:\\s*\"([^\"]{1,200})\"").matcher(small(new File(d, "description.json"), 1 << 16));
                m.name = t.find() ? ModLibrary.words(t.group(1), 70) : "";
            }
            if (m.name.isEmpty()) m.name = ModLibrary.words(d.getName().replace('_', ' '), 70);
            out.add(m);
        }
        out.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        return out;
    }

    /** The one that came with that mark, on or off; null if there is none. */
    static File withMark(File mods, String mark) {
        File[] in = mark.equals("zip") ? null : mods.listFiles(File::isDirectory);
        if (in != null) for (File d : in) if (d.getName().endsWith("_" + mark)) return d;
        return null;
    }

    static boolean turn(Mod m, boolean on) {
        if (m.on() == on) return true;
        // a name with a space is skipped by the game whatever it starts with
        File to = new File(m.dir.getParentFile(), on ? m.dir.getName().replaceFirst("^_+", "").replace(' ', '_') : "_" + m.dir.getName());
        if (to.exists() || !m.dir.renameTo(to)) return false;
        m.dir = to;
        return true;
    }

    static Result fault(Context c, IOException e) {
        android.util.Log.w("MewDroid", "mod: " + e);
        if (!(e instanceof ModZip.Bad)) return new Result(false, c.getString(R.string.mod_no_net));
        switch (((ModZip.Bad) e).why) {
            case PROGRAM: case NAME: return new Result(false, c.getString(R.string.mod_unsafe));
            case BIG: return new Result(false, c.getString(R.string.mod_big));
            case NOT_A_MOD: return new Result(false, c.getString(R.string.mod_zip_bad));
            default: return new Result(false, c.getString(R.string.mod_broken));
        }
    }

    static Result fromLibrary(Context c, ModLibrary.Item x, ModLibrary.Offer o, Progress p) {
        try {
            ModLibrary.install(folder(c), x, o, pct -> p.at(x.name, pct));
            return new Result(true, c.getString(R.string.mod_added, x.name));
        } catch (IOException e) { return fault(c, e); }
    }

    static Result fromZip(Context c, Uri from, Progress p) {
        File work = new File(Launcher.gameDir(c), ".mod-zip");
        ModZip.wipe(work);
        try (InputStream in = c.getContentResolver().openInputStream(from)) {
            if (in == null || !work.mkdirs()) return new Result(false, c.getString(R.string.mod_broken));
            String name = ModLibrary.words(SaveManager.displayName(c.getContentResolver(), from).replaceFirst("(?i)\\.zip$", ""), 70);
            File zip = new File(work, "mod.zip");
            try (OutputStream o = new FileOutputStream(zip)) {
                byte[] b = new byte[1 << 16];
                long n = 0;
                for (int k; (k = in.read(b)) > 0; ) { if ((n += k) > ModLibrary.MAX_FILE) throw new ModZip.Bad(ModZip.Bad.Why.BIG, "too much"); o.write(b, 0, k); }
            }
            ModLibrary.place(folder(c), zip, name, "zip", (d, all) -> p.at(name, all > 0 ? (int) (d * 99 / all) : 0));
            return new Result(true, c.getString(R.string.mod_added, name));
        } catch (ModZip.Bad e) { return fault(c, e);
        } catch (IOException | RuntimeException e) { android.util.Log.w("MewDroid", "zip", e); return new Result(false, c.getString(R.string.mod_broken));
        } finally { ModZip.wipe(work); }
    }

    /** Out of the way in one move and only then deleted: a mod is never left by halves. */
    static Result remove(Context c, Mod m) {
        File gone = new File(Launcher.gameDir(c), ".mod-gone");
        ModZip.wipe(gone);
        if (!folder(c).equals(m.dir.getParentFile()) || !m.dir.renameTo(gone)) return new Result(false, c.getString(R.string.mod_stays, m.name));
        ModZip.wipe(gone);
        return new Result(true, c.getString(R.string.mod_removed, m.name));
    }

    /** Before a game with other mods than the last time, a copy of the saves: a mod can leave things in them that the game
     *  without it does not know. Kept in the saves' own "backups" folder, the last five. */
    static void keepSaves(Context c) {
        StringBuilder s = new StringBuilder();
        List<String> on = new ArrayList<>();
        for (Mod m : all(c)) if (m.on()) on.add(m.dir.getName());
        java.util.Collections.sort(on);
        for (String n : on) s.append(n).append('\n');
        SharedPreferences p = c.getSharedPreferences(Launcher.PREFS, Context.MODE_PRIVATE);
        String last = p.getString(PREF_LAST, "");
        if (s.toString().equals(last)) return;
        boolean ok = true;
        String when = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.ROOT).format(new java.util.Date());
        for (int i = 0; i < SaveManager.SLOT_FILES.length; i++) {
            File f = SaveManager.slotFile(Launcher.userDir(c), i);
            if (!f.isFile() || f.length() == 0) continue;
            File dir = new File(f.getParentFile(), "backups"), to = new File(dir, f.getName() + ".before_mods_" + when + ".sav");
            dir.mkdirs();
            try { SaveManager.copyFile(f, to); } catch (IOException e) { ok = false; android.util.Log.w("MewDroid", "copy of the saves", e); }
            String mine = f.getName() + ".before_mods_";
            File[] old = dir.listFiles((d, n) -> n.startsWith(mine));
            if (old != null && old.length > 5) { java.util.Arrays.sort(old); for (int k = 0; k < old.length - 5; k++) old[k].delete(); }
        }
        if (ok) p.edit().putString(PREF_LAST, s.toString()).apply();
    }
}
