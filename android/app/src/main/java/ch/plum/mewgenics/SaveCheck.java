/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** The files of SaveMods: which classes a save needs, and a clean copy of it. A save is only ever read here: what is written is another file. */
final class SaveCheck {
    private SaveCheck() { }

    private static final Set<String> GAME = new HashSet<>(Arrays.asList("Colorless", "Fighter", "Hunter", "Mage", "Tank", "Medic", "Thief", "Necromancer", "Druid", "Psychic", "Tinkerer", "Butcher", "Monk", "Jester"));

    /** Our classes that the save needs: a cat has something of them, or their collar is unlocked. Others, that are not the game's, go to `rest`. */
    static Set<String> needs(Context c, File sav, Set<String> rest) throws IOException {
        Set<String> s = new TreeSet<>();
        File copy = File.createTempFile("needs", ".db", c.getCacheDir());
        try {
            MewSave.readableCopy(sav, copy);
            try (SQLiteDatabase db = open(copy, SQLiteDatabase.OPEN_READONLY)) {
                try (Cursor q = db.rawQuery("select data from cats", null)) { while (q.moveToNext()) s.addAll(SaveMods.inCat(SaveMods.open(q.getBlob(0)))); }
                try (Cursor q = db.rawQuery("select data from files where key='unlocks'", null)) {
                    if (q.moveToFirst()) for (String k : SaveMods.collars(q.getBlob(0))) if (SaveMods.owner(k) != null) s.add(k); else if (rest != null && !GAME.contains(k)) rest.add(k);
                }
            }
        } catch (RuntimeException e) { throw new IOException(e); }
        finally { SQLiteDatabase.deleteDatabase(copy); }
        return s;
    }

    private static SQLiteDatabase open(File f, int how) { return SQLiteDatabase.openDatabase(f.getPath(), null, how | SQLiteDatabase.NO_LOCALIZED_COLLATORS); }

    /** Writes to `to` the save without those classes. If anything is not as expected it writes nothing. */
    static void clean(Context c, File sav, File to, Set<String> gone) throws IOException {
        for (String end : new String[] { "-journal", "-wal" }) if (new File(sav.getPath() + end).length() > 0) throw new IOException("the game did not finish saving");
        byte[] raw = Files.readAllBytes(sav.toPath());
        File work = File.createTempFile("clean", ".db", c.getCacheDir()), was = File.createTempFile("was", ".db", c.getCacheDir());
        try {
            MewSave.readableCopy(sav, was);
            byte[] plain = Files.readAllBytes(was.toPath());
            if (plain.length != raw.length) throw new IOException("it changed meanwhile");
            Files.write(work.toPath(), plain);
            Set<String> touched = new HashSet<>();
            try (SQLiteDatabase db = open(work, SQLiteDatabase.OPEN_READWRITE)) {
                try (Cursor q = db.rawQuery("pragma journal_mode=delete", null)) { q.moveToFirst(); }
                db.beginTransaction();
                try {
                    try (Cursor q = db.rawQuery("select key, data from cats", null)) {
                        while (q.moveToNext()) {
                            byte[] x = SaveMods.open(q.getBlob(1)), y = SaveMods.cleanCat(x, gone);
                            if (x != y) put(db, "cats", q.getLong(0), SaveMods.close(y), touched);
                        }
                    }
                    try (Cursor q = db.rawQuery("select key, data from files where key in ('unlocks', 'adventure_state', 'npc_progress')", null)) {
                        while (q.moveToNext()) {
                            String k = q.getString(0);
                            byte[] x = q.getBlob(1), y = k.equals("unlocks") ? SaveMods.cleanUnlocks(x, gone) : k.equals("npc_progress") ? SaveMods.cleanProgress(x, gone) : SaveMods.cleanTeam(x, gone);
                            if (!Arrays.equals(x, y)) put(db, "files", k, y, touched);
                        }
                    }
                    db.setTransactionSuccessful();
                } finally { db.endTransaction(); }
                same(was, db, touched);
                try (Cursor q = db.rawQuery("pragma integrity_check", null)) { if (!q.moveToFirst() || !"ok".equals(q.getString(0))) throw new IOException("integrity"); }
            }
            // The definitions of the tables go back to how they were: in the copy a few letters are blank, for older versions of Android
            byte[] now = Files.readAllBytes(work.toPath());
            for (int i = 100; i < raw.length && i < 65536 + 16; i++) if (raw[i] != plain[i]) { if (now[i] != plain[i]) throw new IOException("the tables moved"); now[i] = raw[i]; }
            if (now[18] != raw[18] || now[19] != raw[19] || !Arrays.equals(Arrays.copyOf(now, 18), Arrays.copyOf(raw, 18))) throw new IOException("the header changed");
            File part = new File(to.getPath() + ".part");
            try {
                try (FileOutputStream o = new FileOutputStream(part)) { o.write(now); o.getFD().sync(); }
                if (!java.util.Collections.disjoint(needs(c, part, null), gone)) throw new IOException("something is left");
                if (!part.renameTo(to)) throw new IOException("no room for it");
            } finally { part.delete(); }
        } catch (RuntimeException e) { throw new IOException(e); }
        finally { SQLiteDatabase.deleteDatabase(work); SQLiteDatabase.deleteDatabase(was); }
    }

    private static void put(SQLiteDatabase db, String table, Object key, byte[] data, Set<String> touched) throws IOException {
        android.content.ContentValues v = new android.content.ContentValues();
        v.put("data", data);
        if (db.update(table, v, "key=" + (key instanceof Long ? key.toString() : "'" + key + "'"), null) != 1) throw new IOException(table + " " + key);
        touched.add(table + " " + key);
    }

    /** Every row but those is as it was, and none is missing or new. */
    private static void same(File was, SQLiteDatabase now, Set<String> touched) throws IOException {
        try (SQLiteDatabase old = open(was, SQLiteDatabase.OPEN_READONLY)) {
            for (String t : new String[] { "cats", "files", "furniture", "properties", "winning_teams" }) {
                try (Cursor q = old.rawQuery("select 1 from sqlite_master where type='table' and name='" + t + "'", null)) { if (!q.moveToFirst()) continue; }
                String sql = "select key, data from " + t + " order by key";
                try (Cursor a = old.rawQuery(sql, null); Cursor b = now.rawQuery(sql, null)) {
                    if (a.getCount() != b.getCount()) throw new IOException("rows of " + t);
                    while (a.moveToNext() && b.moveToNext()) {
                        if (!a.getString(0).equals(b.getString(0))) throw new IOException("keys of " + t);
                        if (touched.contains(t + " " + a.getString(0))) continue;
                        int k = a.getType(1);
                        if (k != b.getType(1) || !(k == Cursor.FIELD_TYPE_BLOB ? Arrays.equals(a.getBlob(1), b.getBlob(1)) : k == Cursor.FIELD_TYPE_FLOAT ? a.getDouble(1) == b.getDouble(1) : java.util.Objects.equals(a.getString(1), b.getString(1)))) throw new IOException("a row of " + t);
                    }
                }
            }
        }
    }

    /** The slots, from 0, that need one of those classes. One that cannot be read says nothing: the game will. */
    static java.util.Map<Integer, Set<String>> slots(Context c, Set<String> rest) {
        java.util.Map<Integer, Set<String>> m = new java.util.TreeMap<>();
        for (int i = 0; i < SaveManager.SLOT_FILES.length; i++) {
            File f = SaveManager.slotFile(Launcher.userDir(c), i);
            if (!f.isFile() || f.length() == 0) continue;
            try { Set<String> s = needs(c, f, rest); if (!s.isEmpty()) m.put(i, s); }
            catch (IOException e) { android.util.Log.w("MewDroid", "slot " + (i + 1) + ": " + e); }
        }
        return m;
    }

    /** Takes the classes out of every slot that has them, each with a copy of how it was. All the clean ones are made before any is put in its place. */
    static void cleanSlots(Context c, Set<String> gone) throws IOException {
        java.util.Map<File, File> ready = new java.util.LinkedHashMap<>();
        String when = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.ROOT).format(new java.util.Date());
        try {
            for (int i = 0; i < SaveManager.SLOT_FILES.length; i++) {
                File f = SaveManager.slotFile(Launcher.userDir(c), i);
                if (!f.isFile() || f.length() == 0 || java.util.Collections.disjoint(needs(c, f, null), gone)) continue;
                File to = new File(f.getPath() + ".clean"), dir = new File(f.getParentFile(), "backups"), keep = new File(dir, f.getName() + ".before_class_off_" + when + ".sav");
                dir.mkdirs();
                SaveManager.copyFile(f, keep);
                if (!Arrays.equals(Files.readAllBytes(f.toPath()), Files.readAllBytes(keep.toPath()))) throw new IOException("the copy");
                clean(c, f, to, gone);
                ready.put(to, f);
            }
            for (java.util.Map.Entry<File, File> e : ready.entrySet()) if (!e.getKey().renameTo(e.getValue())) throw new IOException(e.getValue().getName());
        } finally { for (File f : ready.keySet()) f.delete(); }
        for (File f : ready.values()) SaveManager.keepLast(new File(f.getParentFile(), "backups"), f.getName() + ".before_class_off_", 5);
    }

    /** The classes that the mods turned on bring. */
    static Set<String> brought(List<Mods.Mod> mods) {
        Set<String> s = new HashSet<>();
        java.util.regex.Pattern p = java.util.regex.Pattern.compile("(?m)^\\s{0,3}(\\w+)\\s*\\{");
        for (Mods.Mod m : mods) {
            File[] l = m.on() ? new File(m.dir, "data/classes").listFiles() : null;
            if (l != null) for (File f : l) try { java.util.regex.Matcher x = p.matcher(new String(Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.ISO_8859_1)); while (x.find()) s.add(x.group(1)); } catch (IOException e) { /* then it brings none */ }
        }
        return s;
    }
}
