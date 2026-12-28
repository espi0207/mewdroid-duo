/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A save as the game would open it. If the game is closed while it saves (Android does it, or the player), the .sav is left
 * half written, and next to it a "-journal" with the pages as they were: SQLite puts them back the next time it opens the
 * save. Whoever takes the .sav alone takes a broken one, so everything here that reads or copies a save goes through this.
 * Format: https://www.sqlite.org/fileformat2.html#the_rollback_journal
 */
final class SaveWhole {
    private SaveWhole() { }

    private static final byte[] MAGIC = { (byte) 0xd9, (byte) 0xd5, 0x05, (byte) 0xf9, 0x20, (byte) 0xa1, 0x63, (byte) 0xd7 };

    static byte[] read(File sav) throws IOException {
        File j = new File(sav.getPath() + "-journal");
        for (int i = 0; ; i++) {                                   // the game may be saving right now: both from the same moment
            long len = j.length(), when = j.lastModified();
            byte[] log = len > 0 ? bytes(j) : new byte[0], db = Files.readAllBytes(sav.toPath());
            if (i == 5 || j.length() == len && j.lastModified() == when) return back(db, log);
        }
    }
    private static byte[] bytes(File f) throws IOException {
        try { return Files.readAllBytes(f.toPath()); } catch (java.nio.file.NoSuchFileException e) { return new byte[0]; }     // it has just finished
    }

    /** A whole copy, on the disk before it returns. */
    static void copy(File sav, File to) throws IOException { write(to, read(sav)); }
    static void write(File to, byte[] b) throws IOException {
        try (FileOutputStream o = new FileOutputStream(to)) { o.write(b); o.getFD().sync(); }
    }

    /** Leaves the save itself whole and without a journal, before something else takes its place: a journal that stays would be put
     *  over the new one. With the game closed. Cut at any point, it is still the same save: putting the pages back twice changes nothing. */
    static void settle(File sav) throws IOException {
        File j = new File(sav.getPath() + "-journal");
        if (!j.exists()) return;
        if (j.length() > 0 && sav.isFile()) {
            File part = new File(sav.getPath() + ".whole");
            try {
                copy(sav, part);
                if (!part.renameTo(sav)) throw new IOException("cannot write " + sav.getName());
            } finally { part.delete(); }
        }
        if (!j.delete() && j.exists()) throw new IOException("cannot delete " + j.getName());
    }

    /** A journal that stayed there from another save: somebody has put a good .sav by hand where the game was closed while saving. The
     *  game would put those pages over the good save and break it, so before it opens the journal is set aside. */
    static boolean aside(File sav) throws IOException {
        File j = new File(sav.getPath() + "-journal");
        if (j.length() == 0 || !sav.isFile() || sav.length() == 0) return false;
        byte[] log = bytes(j), db = Files.readAllBytes(sav.toPath());
        if (pages(log) == null || theirs(db, log) || !Arrays.equals(log, bytes(j))) return false;     // the last: a game that is open and saving
        File to = new File(sav.getPath() + ".other-journal");
        if (!j.renameTo(to)) throw new IOException("cannot set aside " + j.getName());
        return true;
    }

    /** Where each page of the journal is, as { number, place }: only those that reached the disk whole. Null if it is not a journal. */
    private static List<int[]> pages(byte[] log) {
        ByteBuffer b = ByteBuffer.wrap(log);
        if (log.length < 28) return null;
        int sector = b.getInt(20), page = b.getInt(24), at = 0;
        if (page < 512 || page > 65536 || Integer.bitCount(page) != 1 || sector < 32 || sector > 65536 || Integer.bitCount(sector) != 1) return null;
        List<int[]> l = null;
        while (at + 28 <= log.length) {
            for (int i = 0; i < 8; i++) if (log[at + i] != MAGIC[i]) return l;
            if (l == null) l = new ArrayList<>();
            int n = b.getInt(at + 8), nonce = b.getInt(at + 12);
            at += sector;
            if (n == -1) n = (log.length - at) / (page + 8);       // written without waiting for the disk: up to where it goes
            for (int i = 0; i < n; i++, at += page + 8) {
                if (at + page + 8 > log.length) return l;
                int no = b.getInt(at), sum = nonce;
                for (int k = page - 200; k > 0; k -= 200) sum += log[at + 4 + k] & 0xff;
                if (no <= 0 || sum != b.getInt(at + 4 + page)) return l;       // from here on it did not reach the disk, and neither did the save
                l.add(new int[] { no, at + 4 });
            }
            at = (at + sector - 1) / sector * sector;
        }
        return l;
    }

    /** Is that journal of that save? Page 1 counts the times the save has been written, and says how many pages it has: in one half
     *  written it is still the page 1 of before or the next one. */
    static boolean theirs(byte[] db, byte[] log) {
        List<int[]> l = pages(log);
        if (l == null || db.length < 100) return false;
        ByteBuffer d = ByteBuffer.wrap(db), b = ByteBuffer.wrap(log);
        int size = d.getShort(16) & 0xffff;
        if (b.getInt(24) != (size == 1 ? 65536 : size)) return false;
        for (int[] p : l) if (p[0] == 1) return (d.getInt(24) - b.getInt(p[1] + 24) & ~1) == 0;
        return d.getInt(28) == b.getInt(16);
    }

    /** `db` with the pages of the journal back in their place; the same array if there is nothing to put back, or it is not its own. */
    static byte[] back(byte[] db, byte[] log) {
        if (!theirs(db, log)) return db;
        ByteBuffer b = ByteBuffer.wrap(log);
        int page = b.getInt(24);
        long whole = (b.getInt(16) & 0xffffffffL) * page;          // how big the save was
        if (whole <= 0 || whole > 1 << 28) return db;
        byte[] r = Arrays.copyOf(db, (int) whole);
        for (int[] p : pages(log)) if ((long) p[0] * page <= whole) System.arraycopy(log, p[1], r, (p[0] - 1) * page, page);
        return r;
    }
}
