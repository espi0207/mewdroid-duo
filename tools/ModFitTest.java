/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** The mods of the app fitted to the version of the game. Run with tools/menu_test.sh; with copies of the game, on those too. */
public final class ModFitTest {
    private static int bad, n;
    private static void is(String what, Object got, Object want) { n++; if (!String.valueOf(want).equals(String.valueOf(got))) { bad++; System.out.println("BAD   " + what + ": " + got + ", not " + want); } }
    private static void write(File f, byte[] b) throws IOException { f.getParentFile().mkdirs(); Files.write(f.toPath(), b); }
    private static byte[] b(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    private static byte[] read(File f) throws IOException { return Files.readAllBytes(f.toPath()); }
    private static String text(File f) throws IOException { return f.exists() ? new String(read(f), StandardCharsets.UTF_8).trim() : "none"; }
    private static int count(byte[] in, String s) { int c = 0; String t = new String(in, StandardCharsets.ISO_8859_1); for (int i = t.indexOf(s); i >= 0; i = t.indexOf(s, i + 1)) c++; return c; }

    private static byte[] swf(String... names) {
        ByteBuffer l = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN);
        l.putShort((short) names.length);
        for (int i = 0; i < names.length; i++) { l.putShort((short) (i + 1)); l.put(b(names[i])); l.put((byte) 0); }
        ByteBuffer o = ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN);
        o.put(b("FWS")).put((byte) 17).putInt(0).put((byte) 0).putInt(0);                              // an empty frame size, the speed and the frames
        o.putShort((short) (9 << 6 | 3)).put(new byte[] { 1, 2, 3 });                                 // a short tag
        o.putShort((short) (76 << 6 | 63)).putInt(l.position()).put(l.array(), 0, l.position());
        o.putShort((short) (1 << 6)).putShort((short) 0).putInt(4, o.position());
        return java.util.Arrays.copyOf(o.array(), o.position());
    }
    private static byte[] pak(byte[] ui) {
        byte[][] in = { b("abc"), ui, b("the last one") }; String[] names = { "data/a.gon", "swfs/ui.swf", "z.txt" };
        ByteBuffer o = ByteBuffer.allocate(16384).order(ByteOrder.LITTLE_ENDIAN).putInt(3);
        for (int i = 0; i < 3; i++) o.putShort((short) names[i].length()).put(b(names[i])).putInt(in[i].length);
        for (byte[] x : in) o.put(x);
        return java.util.Arrays.copyOf(o.array(), o.position());
    }
    private static void game(File g, String exe, String hud) throws IOException { write(new File(g, "Mewgenics.exe"), b(exe)); write(new File(g, "resources.gpak"), pak(swf("ui_fla.other_3", hud, "Button"))); }

    public static void main(String[] a) throws IOException {
        File root = Files.createTempDirectory("fit").toFile(), g = new File(root, "game"), mods = new File(g, "mods"), chef = new File(mods, "Chef"), names = new File(mods, "mewdroid_names");
        OwnMods.Source app = f -> new FileInputStream(new File(a[0], f));
        for (String id : OwnMods.ALL) OwnMods.turn(mods, app, id, true, null);
        OwnMods.turn(mods, app, "Hacker", false, null);
        names.mkdirs();
        byte[] first = read(new File(chef, "swfs/chef.swf"));

        game(g, "xx", "ui_fla.classicongamehud_215");
        ModFit.all(g, mods);
        is("1.1 asks for nothing", new File(chef, "modinfo.gon").exists(), false);
        is("1.1: the drawings as they came", java.util.Arrays.equals(first, read(new File(chef, "swfs/chef.swf"))), true);

        game(g, "x".repeat(65536 - 10) + "|MEWGENICSEXEVERSIONINFO|1.2|21765|" + "y".repeat(70000), "ui_fla.classicongamehud_1216");       // across two reads, and a longer number
        ModFit.all(g, mods);
        for (String id : new String[] { "Bomber", "Chef", "Grandmaster", "Handyman" }) {
            File f = new File(mods, id + "/swfs/" + id.toLowerCase() + ".swf"); byte[] now = read(f);
            is(id + " says 1.2", text(new File(mods, id + "/modinfo.gon")), "requires_version \"1.2\"");
            is(id + " has the new name", count(now, "_Append_ui_fla.classicongamehud_1216\0"), 1);
            is(id + " has no other", count(now, "classicongamehud_"), 1);
            is(id + " says its length", ByteBuffer.wrap(now).order(ByteOrder.LITTLE_ENDIAN).getInt(4), now.length);
        }
        is("the names too", text(new File(names, "modinfo.gon")), "requires_version \"1.2\"");
        is("the one off, not yet", new File(mods, "_Hacker/modinfo.gon").exists(), false);
        OwnMods.turn(mods, app, "Hacker", true, null); ModFit.all(g, mods);
        is("and when it is on", text(new File(mods, "Hacker/modinfo.gon")), "requires_version \"1.2\"");
        long t = new File(chef, "swfs/chef.swf").lastModified(); new File(chef, "modinfo.gon").delete(); ModFit.all(g, mods);
        is("not done twice", new File(chef, "modinfo.gon").exists() || t != new File(chef, "swfs/chef.swf").lastModified(), false);

        game(g, "xx", "ui_fla.classicongamehud_215"); ModFit.all(g, mods);
        is("back to 1.1, the same drawings", java.util.Arrays.equals(first, read(new File(chef, "swfs/chef.swf"))), true);

        File hand = new File(mods, "Bomber"); ModZip.wipe(hand);
        write(new File(hand, "description.json"), b("{ \"author\": \"espi0207\" }")); write(new File(hand, "modinfo.gon"), b("requires_version \"9\""));
        game(g, "|MEWGENICSEXEVERSIONINFO|1.3|1|", "ui_fla.classicongamehud_7"); ModFit.all(g, mods);
        is("by hand, with its own version: it stays", text(new File(hand, "modinfo.gon")), "requires_version \"9\"");
        is("the others go on to 1.3", text(new File(mods, "Handyman/modinfo.gon")), "requires_version \"1.3\"");

        File old = new File(mods, "Handyman/swfs/handyman.swf"); byte[] was = read(old);
        for (byte[] p : new byte[][] { {}, b("ab"), b("\u0001\0\0\0\u00ff\u00ff"), java.util.Arrays.copyOf(pak(swf("ui_fla.classicongamehud_8")), 60), pak(b("CWS compressed, not read by this")), pak(swf("ui_fla.nothing_1")) }) {
            write(new File(g, "resources.gpak"), p); ModFit.all(g, mods);
            is("a pack that is not known (" + p.length + ")", java.util.Arrays.equals(was, read(old)), true);
        }
        byte[] whole = swf("_Append_ui_fla.classicongamehud_215", "x");
        for (int i = 0; i < whole.length; i++) { byte[] c = java.util.Arrays.copyOf(whole, i); ModFit.named(i < 9 ? java.util.Arrays.copyOf(c, 9) : c, "ui_fla.classicongamehud_216"); }
        n++;    // none of them cut short has thrown

        for (int i = 1; i + 2 < a.length; i += 3) {      // real ones
            is(a[i] + " version", ModFit.version(new File(a[i], "Mewgenics.exe")), a[i + 1].equals("-") ? "" : a[i + 1]);
            is(a[i] + " drawing", ModFit.hud(new File(a[i], "resources.gpak")), "ui_fla.classicongamehud_" + a[i + 2]);
        }
        ModZip.wipe(root);
        System.out.println(bad == 0 ? "good  ModFitTest, " + n + " checks" : bad + " bad of " + n);
        if (bad > 0) System.exit(1);
    }
}
