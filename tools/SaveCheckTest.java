/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import android.content.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** SaveCheck in a real Android, with the app's own code: app_process with the APK and this in the CLASSPATH. args: folder with the saves, folder to work in. */
public final class SaveCheckTest {
    private static int bad, n;
    private static void is(String what, Object got, Object want) { n++; boolean ok = String.valueOf(want).equals(String.valueOf(got)); if (!ok) bad++; System.out.println((ok ? "ok    " : "BAD   ") + what + (ok ? "" : ": " + got + ", not " + want)); }
    private static byte[] all(File f) throws IOException { return Files.readAllBytes(f.toPath()); }

    public static void main(String[] a) throws Exception {
        File in = new File(a[0]), work = new File(a[1]), cache = new File(work, "cache"), files = new File(work, "files");
        cache.mkdirs();
        Context c = new ContextWrapper(null) {
            @Override public File getCacheDir() { return cache; }
            @Override public File getExternalFilesDir(String t) { return files; }
            @Override public File getFilesDir() { return files; }
            @Override public File getObbDir() { return null; }
            @Override public Context getApplicationContext() { return this; }
        };
        System.out.println("Android " + android.os.Build.VERSION.RELEASE);
        for (File f : in.listFiles((d, s) -> s.endsWith(".sav"))) {
            byte[] before = all(f);
            long t = System.nanoTime();
            Set<String> need = SaveCheck.needs(c, f, null);
            System.out.println("      " + f.getName() + " " + need + " in " + (System.nanoTime() - t) / 1000000 + " ms");
            File out = new File(work, "clean-" + f.getName());
            t = System.nanoTime();
            SaveCheck.clean(c, f, out, SaveMods.all());
            System.out.println("      clean in " + (System.nanoTime() - t) / 1000000 + " ms");
            is(f.getName() + " is not touched", Arrays.equals(before, all(f)), true);
            is("its clean copy has none", SaveCheck.needs(c, out, null), "[]");
            if (need.size() > 1) {
                String one = need.iterator().next();
                File o = new File(work, "one.sav");
                SaveCheck.clean(c, f, o, Collections.singleton(one));
                Set<String> left = new TreeSet<>(need); left.remove(one);
                is("only " + one + " out", SaveCheck.needs(c, o, null), left);
                o.delete();
            }
        }
        File slot = SaveManager.slotFile(Launcher.userDir(c), 0), two = SaveManager.slotFile(Launcher.userDir(c), 1), three = SaveManager.slotFile(Launcher.userDir(c), 2), any = new File(in, "real1.sav"), plain = new File(in, "plain.sav");
        slot.getParentFile().mkdirs();
        SaveManager.copyFile(any, slot); SaveManager.copyFile(plain, two);
        is("slots", SaveCheck.slots(c, null), "{0=[Bomber, Chef, Grandmaster, Hacker, Handyman]}");
        SaveCheck.cleanSlots(c, Collections.singleton("Chef"));
        is("a class out of the slots", SaveCheck.slots(c, null), "{0=[Bomber, Grandmaster, Hacker, Handyman]}");
        is("the other slot is the same file", Arrays.equals(all(two), all(plain)), true);
        File[] kept = new File(slot.getParentFile(), "backups").listFiles();
        is("one copy of how it was", kept.length + " " + Arrays.equals(all(kept[0]), all(any)), "1 true");
        is("and the page of earlier saves knows it", SaveManager.copies(Launcher.userDir(c)).size(), 1);

        // what goes wrong leaves everything as it was
        byte[] now = all(slot);
        SaveManager.copyFile(any, three);
        try (RandomAccessFile r = new RandomAccessFile(three, "rw")) { r.setLength(200000); }
        String said = "nothing";
        try { SaveCheck.cleanSlots(c, Collections.singleton("Bomber")); } catch (IOException e) { said = "refused"; }
        is("with a broken save in another slot", said + " " + Arrays.equals(now, all(slot)), "refused true");
        three.delete();
        File j = new File(slot.getPath() + "-journal");
        Files.write(j.toPath(), new byte[600]);
        said = "nothing";
        try { SaveCheck.cleanSlots(c, Collections.singleton("Bomber")); } catch (IOException e) { said = "refused"; }
        is("with the game half way through a save", said + " " + Arrays.equals(now, all(slot)) + " " + j.length(), "refused true 600");
        j.delete();
        List<String> left = new ArrayList<>();
        for (File f : slot.getParentFile().listFiles()) if (!f.isDirectory()) left.add(f.getName());
        Collections.sort(left);
        is("nothing left behind", left + " " + cache.list().length, "[steamcampaign01.sav, steamcampaign02.sav] 0");
        System.out.println(bad == 0 ? "good  SaveCheckTest, " + n + " checks" : bad + " bad of " + n);
        System.exit(bad == 0 ? 0 : 1);
    }
}
