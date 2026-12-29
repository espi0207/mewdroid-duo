/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * The mods made by espi0207, that come inside the app (assets/own, packed by tools/pack_own_mods.py): turned on for the first
 * time, one is opened into the mods folder; later it is turned on and off like any other. The folder keeps the mod's own name,
 * and a stamp with the ZIP it came from: when the app brings another, the folder is replaced. One put there by hand has no
 * stamp, and its files are not touched.
 * This code is under the GPL; the mods are not: assets/own/LICENSE-MODS.md. Without them in assets/own, the app has no page for them.
 */
final class OwnMods {
    static final String[] ALL = { "Hacker", "Grandmaster", "Chef", "Handyman", "Bomber" };
    static final String STAMP = ".mewdroid-own";

    interface Source { InputStream open(String file) throws IOException; }

    private OwnMods() { }

    private static byte[] all(InputStream from, int most) throws IOException {
        try (InputStream in = from) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[1 << 13];
            for (int k; (k = in.read(b)) > 0; ) { if (o.size() + k > most) throw new IOException("too long"); o.write(b, 0, k); }
            return o.toByteArray();
        }
    }
    private static String words(File f) {
        try { return new String(all(new FileInputStream(f), 1 << 16), StandardCharsets.UTF_8); } catch (IOException e) { return ""; }
    }

    /** Whether the app brings them: a version of it made by somebody else has to leave them out (assets/own/LICENSE-MODS.md). */
    static boolean here(Source s) { try (InputStream in = s.open("list.txt")) { return true; } catch (IOException e) { return false; } }

    /** The SHA-256 of the ZIP that the app brings, from its list. */
    static String sum(Source s, String id) throws IOException {
        for (String l : new String(all(s.open("list.txt"), 1 << 14), StandardCharsets.UTF_8).split("\n")) if (l.startsWith(id + " ")) return l.substring(id.length() + 1).trim();
        throw new IOException("not in the list: " + id);
    }

    /** Its folder, on or off; null if it is not there, or if what has that name is somebody else's. */
    static File in(File mods, String id) {
        for (String n : new String[] { id, "_" + id }) {
            File d = new File(mods, n);
            if (d.isDirectory() && (new File(d, STAMP).isFile() || words(new File(d, "description.json")).matches("(?s).*\"author\"\\s*:\\s*\"espi0207\".*"))) return d;
        }
        return null;
    }
    static boolean on(File mods, String id) { File d = in(mods, id); return d != null && d.getName().equals(id); }

    static boolean is(File mods, File dir) {
        for (String id : ALL) if (dir.equals(in(mods, id))) return true;
        return false;
    }

    /** Put there by this app from another ZIP than the one it brings now. */
    static boolean old(File mods, Source s, String id) throws IOException {
        File d = in(mods, id);
        String mark = d == null ? "" : words(new File(d, STAMP)).trim();
        return !mark.isEmpty() && !mark.equals(sum(s, id));
    }
    static boolean anyOld(File mods, Source s) {
        try { for (String id : ALL) if (old(mods, s, id)) return true; } catch (IOException e) { /* the app's own files: the mods there stay as they are */ }
        return false;
    }
    static void renew(File mods, Source s, ModZip.Progress p) throws IOException {
        for (String id : ALL) if (old(mods, s, id)) put(mods, s, id, on(mods, id), p);
    }

    /** On or off; false if its place is taken. */
    static boolean turn(File mods, Source s, String id, boolean on, ModZip.Progress p) throws IOException {
        File d = in(mods, id), to = new File(mods, on ? id : "_" + id);
        if (d == null && !on || to.equals(d)) return true;
        if (to.exists()) return false;
        if (d != null) return d.renameTo(to);
        put(mods, s, id, true, p);
        return true;
    }

    /** Opened aside, checked and then into the mods folder in one move; the one there comes back if anything fails. */
    private static void put(File mods, Source s, String id, boolean on, ModZip.Progress p) throws IOException {
        File work = new File(mods.getParentFile(), ".mod-own"), zip = new File(work, "mod.zip"), out = new File(work, "open"), was = new File(work, "old");
        String sum = sum(s, id);
        ModZip.wipe(work);
        try {
            if (!work.mkdirs()) throw new IOException("no folder to work in");
            MessageDigest md;
            try { md = MessageDigest.getInstance("SHA-256"); } catch (java.security.NoSuchAlgorithmException e) { throw new IOException(e); }
            try (InputStream in = s.open(id + ".zip"); OutputStream o = new FileOutputStream(zip)) {
                byte[] b = new byte[1 << 16];
                for (int k; (k = in.read(b)) > 0; ) { md.update(b, 0, k); o.write(b, 0, k); }
            }
            StringBuilder hex = new StringBuilder();
            for (byte v : md.digest()) hex.append(String.format(Locale.ROOT, "%02x", v));
            if (!hex.toString().equals(sum)) throw new ModZip.Bad(ModZip.Bad.Why.BROKEN, "not the one listed");
            ModZip.open(zip, out, p);
            File mod = ModZip.mod(out, 1), old = in(mods, id), to = new File(mods, on ? id : "_" + id);
            try (OutputStream o = new FileOutputStream(new File(mod, STAMP))) { o.write(sum.getBytes(StandardCharsets.UTF_8)); }
            if (!mods.isDirectory() && !mods.mkdirs()) throw new IOException("mods");
            if (old != null && !old.renameTo(was)) throw new IOException(old.getName());
            if (to.exists() || !mod.renameTo(to)) { if (old != null) was.renameTo(old); throw new IOException(to.getName()); }
        } finally { ModZip.wipe(work); }
    }
}
