/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The mods of OwnMods, and the one with the names of CatNames, fitted to the game that is there. Two things of theirs depend on its version:
 * - From 1.2 on the game only takes a mod with a modinfo.gon that names that very version. Without it the mod is left out,
 *   and a save with one of its cats closes the game.
 * - The class icon of the fight goes into a drawing of the game whose name ends in a number that is another in each version
 *   (classicongamehud_215 in 1.1, _216 in 1.2). If it is not there, the game says so and its title no longer answers.
 * Both are read from the game itself, once for each game and mod.
 */
final class ModFit {
    static final String MARK = ".mewdroid-fit", INFO = "modinfo.gon", NAMES = "mewdroid_names";   // the last one, the folder of CatNames
    private static final String HUD = "ui_fla.classicongamehud_";

    private ModFit() { }

    /** Before the game starts. What cannot be read leaves the mods as they are. */
    static void all(File game, File mods) throws IOException {
        File exe = new File(game, "Mewgenics.exe"), pak = new File(game, "resources.gpak");
        String key = exe.length() + " " + exe.lastModified() + " " + pak.length() + " " + pak.lastModified(), version = null, hud = null;
        List<File> ours = new ArrayList<>();
        for (String id : OwnMods.ALL) if (OwnMods.on(mods, id)) ours.add(OwnMods.in(mods, id));
        if (new File(mods, NAMES).isDirectory()) ours.add(new File(mods, NAMES));
        for (File d : ours) {
            File mark = new File(d, MARK);
            if (mark.isFile() && key.equals(new String(Files.readAllBytes(mark.toPath()), StandardCharsets.UTF_8))) continue;
            if (version == null) { version = version(exe); hud = hud(pak); }
            if (!version.isEmpty() && (mark.isFile() || !new File(d, INFO).exists())) put(new File(d, INFO), info(version));
            File[] swfs = new File(d, "swfs").listFiles((x, n) -> n.endsWith(".swf"));
            if (swfs != null && !hud.isEmpty()) for (File f : swfs) {
                byte[] was = Files.readAllBytes(f.toPath()), now = named(was, hud);
                if (now != was) put(f, now);
            }
            put(mark, key.getBytes(StandardCharsets.UTF_8));
        }
    }

    static byte[] info(String version) { return ("requires_version \"" + version + "\"\n").getBytes(StandardCharsets.UTF_8); }

    /** "1.2", as the executable says it of itself; empty in 1.1, which does not say it and does not ask it of the mods. */
    static String version(File exe) throws IOException {
        byte[] mark = "|MEWGENICSEXEVERSIONINFO|".getBytes(StandardCharsets.US_ASCII);
        try (RandomAccessFile f = new RandomAccessFile(exe, "r")) {
            ByteBuffer b = f.getChannel().map(FileChannel.MapMode.READ_ONLY, 0, f.length());
            byte[] part = new byte[1 << 16];
            for (int at = 0; at + mark.length < b.limit(); at += part.length - 64) {
                b.position(at);
                int n = Math.min(part.length, b.remaining());
                b.get(part, 0, n);
                next:
                for (int i = 0; i + mark.length < n; i++) {
                    for (int k = 0; k < mark.length; k++) if (part[i + k] != mark[k]) continue next;
                    int s = i + mark.length, e = s;
                    while (e < n && (part[e] >= '0' && part[e] <= '9' || part[e] == '.')) e++;
                    if (e < n && part[e] == '|' && e > s) return new String(part, s, e - s, StandardCharsets.US_ASCII);
                }
            }
        }
        return "";
    }

    /** The name in this game of the drawing with the class icons of the fight; empty if it is not found. */
    static String hud(File pak) throws IOException {
        long at = 0, size = 0;
        try (RandomAccessFile f = new RandomAccessFile(pak, "r")) {
            // the pack: how many files, then the name and the size of each, then all of them in that order
            ByteBuffer b = f.getChannel().map(FileChannel.MapMode.READ_ONLY, 0, Math.min(f.length(), 1 << 24)).order(ByteOrder.LITTLE_ENDIAN);
            int n = b.getInt();
            for (int i = 0; i < n; i++) {
                byte[] name = new byte[b.getShort() & 0xffff];
                b.get(name);
                long s = b.getInt() & 0xffffffffL;
                if (new String(name, StandardCharsets.UTF_8).equals("swfs/ui.swf")) size = s;
                else if (size == 0) at += s;
            }
            at += b.position();
            if (size < 16 || size > 1 << 28 || at + size > f.length()) return "";
            ByteBuffer swf = f.getChannel().map(FileChannel.MapMode.READ_ONLY, at, size).order(ByteOrder.LITTLE_ENDIAN);
            String[] found = { "" };
            tags(swf, (from, start, end) -> {
                names(swf, start, end, (id, name) -> { if (name.matches("ui_fla\\.classicongamehud_\\d+")) found[0] = name; return name; });
            });
            return found[0];
        } catch (java.nio.BufferUnderflowException | IllegalArgumentException | IndexOutOfBoundsException | NegativeArraySizeException e) { return ""; }   // not a pack as we know them
    }

    /** The drawings of a mod, with the class icon going into `hud`; the same array if there is nothing to change. */
    static byte[] named(byte[] swf, String hud) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(swf).order(ByteOrder.LITTLE_ENDIAN);
        ByteArrayOutputStream out = new ByteArrayOutputStream(swf.length + 64);
        int[] done = { 0, 0 };    // up to where it is copied, and how many names have changed
        try {
            tags(b, (from, start, end) -> {
                int[] was = { done[1] };
                byte[] body = names(b, start, end, (id, name) -> {
                    if (!name.matches("_Append_ui_fla\\.classicongamehud_\\d+") || name.equals("_Append_" + hud)) return name;
                    done[1]++;
                    return "_Append_" + hud;
                });
                if (done[1] == was[0]) return;
                out.write(swf, done[0], from - done[0]);
                out.write(new byte[] { 0x3f, 76 << 6 >> 8, (byte) body.length, (byte) (body.length >> 8), (byte) (body.length >> 16), (byte) (body.length >> 24) });
                out.write(body);
                done[0] = end;
            });
        } catch (java.nio.BufferUnderflowException | IllegalArgumentException | IndexOutOfBoundsException e) { return swf; }
        if (done[1] == 0) return swf;
        out.write(swf, done[0], swf.length - done[0]);
        byte[] all = out.toByteArray();
        ByteBuffer.wrap(all).order(ByteOrder.LITTLE_ENDIAN).putInt(4, all.length);
        return all;
    }

    private interface Tag { void at(int from, int start, int end) throws IOException; }
    private interface Name { String of(int id, String name); }

    /** Every list of names (tag 76) of an SWF that is not compressed. */
    private static void tags(ByteBuffer b, Tag each) throws IOException {
        if (b.get(0) != 'F' || b.get(1) != 'W' || b.get(2) != 'S') return;
        int p = 8 + (5 + ((b.get(8) & 0xff) >> 3) * 4 + 7) / 8 + 4;
        while (p + 2 <= b.limit()) {
            int from = p, t = b.getShort(p) & 0xffff, len = t & 63;
            p += 2;
            if (len == 63) { len = b.getInt(p); p += 4; }
            if (len < 0 || len > b.limit() - p) throw new IllegalArgumentException();
            if (t >> 6 == 76) each.at(from, p, p + len);
            if (t >> 6 == 0) return;
            p += len;
        }
    }

    /** That list again, with each name as `name` gives it back. */
    private static byte[] names(ByteBuffer b, int start, int end, Name name) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int n = b.getShort(start) & 0xffff, p = start + 2;
        o.write(n); o.write(n >> 8);
        for (int i = 0; i < n; i++) {
            int id = b.getShort(p) & 0xffff, e = p += 2;
            while (b.get(e) != 0) e++;
            if (e >= end) throw new IllegalArgumentException();
            byte[] s = new byte[e - p];
            for (int k = 0; k < s.length; k++) s[k] = b.get(p + k);
            byte[] now = name.of(id, new String(s, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
            o.write(id); o.write(id >> 8); o.write(now, 0, now.length); o.write(0);
            p = e + 1;
        }
        return o.toByteArray();
    }

    private static void put(File f, byte[] b) throws IOException {
        if (f.length() == b.length && f.isFile() && Arrays.equals(Files.readAllBytes(f.toPath()), b)) return;
        File part = new File(f.getParentFile(), f.getName() + ".part");
        try (OutputStream o = new FileOutputStream(part)) { o.write(b); }
        if (!part.renameTo(f)) { part.delete(); throw new IOException("cannot write " + f.getName()); }
    }
}
