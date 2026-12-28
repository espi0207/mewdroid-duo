/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.util.Arrays;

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

    /** `db` with the pages of the journal back in their place; the same array if there is nothing to put back. */
    static byte[] back(byte[] db, byte[] log) {
        ByteBuffer b = ByteBuffer.wrap(log).order(ByteOrder.BIG_ENDIAN);
        int at = 0, page = 0, sector = 0;
        long pages = 0;
        byte[] r = null;
        all:
        while (at + 28 <= log.length) {
            for (int i = 0; i < 8; i++) if (log[at + i] != MAGIC[i]) break all;
            int n = b.getInt(at + 8), nonce = b.getInt(at + 12);
            if (r == null) {                                       // how big the save was, and the sizes, are in the first header
                pages = b.getInt(at + 16) & 0xffffffffL; sector = b.getInt(at + 20); page = b.getInt(at + 24);
                if (page < 512 || page > 65536 || Integer.bitCount(page) != 1 || sector < 32 || sector > 65536 || Integer.bitCount(sector) != 1 || pages * page > 1 << 28) return db;
                r = Arrays.copyOf(db, Math.max(db.length, (int) pages * page));
            }
            at += sector;
            if (n == -1) n = (log.length - at) / (page + 8);       // written without waiting for the disk: up to where it goes
            for (int i = 0; i < n; i++, at += page + 8) {
                if (at + page + 8 > log.length) break all;
                long no = b.getInt(at) & 0xffffffffL;
                int sum = nonce;
                for (int k = page - 200; k > 0; k -= 200) sum += log[at + 4 + k] & 0xff;
                if (no == 0 || sum != b.getInt(at + 4 + page)) break all;      // from here on it did not reach the disk, and neither did the save
                if (no <= pages) System.arraycopy(log, at + 4, r, (int) (no - 1) * page, page);
            }
            at = (at + sector - 1) / sector * sector;
        }
        return r == null ? db : pages > 0 ? Arrays.copyOf(r, (int) pages * page) : r;
    }
}
