/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.nio.file.*;

/** LogClean: what has to go and what has to stay. args: logs that must come out the same but for what it hides (each change is printed). */
public final class LogCleanTest {
    private static int bad;
    private static void is(String in, String want) { String got = LogClean.of(in, "A54 de Fulano", "gato_de_pruebas", null, "ab"); boolean ok = got.equals(want); if (!ok) bad++;
        System.out.println((ok ? "good  " : "BAD   ") + in + (ok ? "" : "\n      got  " + got + "\n      want " + want)); }
    public static void main(String[] a) throws Exception {
        is("failed to connect to /127.0.0.1 (port 28650) from /192.168.7.23 (port 40222) after 15000ms: ECONNREFUSED", "failed to connect to /127.0.0.1 (port 28650) from /(address) (port 40222) after 15000ms: ECONNREFUSED");
        is("failed to connect to api.steampowered.com/23.1.2.3 (port 443) from /2a02:9130:84a1:1:10ff:fe2e:1:2 (port 4) after", "failed to connect to api.steampowered.com/(address) (port 443) from /(address) (port 4) after");
        is("from /fe80::1c2b:3aff:fe4d:5e6f%wlan0 (port 4)", "from /(address) (port 4)");
        is("to /::ffff:10.0.0.7 now", "to /::ffff:(address) now");
        is("card 3C:5A:B4:01:02:03 up", "card (address) up");
        is("connected to ext1-mad1.steamserver.net:443 (handle 4)", "connected to (server).steamserver.net:443 (handle 4)");
        is("GET https://cache3-mad1.steamcontent.com/depot/1", "GET https://(server).steamcontent.com/depot/1");
        is("/storage/emulated/0/Download/Carpeta de Fulano/partida.sav: open failed: ENOENT", "(file): open failed: ENOENT");
        is("java.io.FileNotFoundException: /storage/1A2B-3C4D/Juegos de Ana/x.zip", "java.io.FileNotFoundException: (file)");
        is("uri content://com.android.externalstorage.documents/tree/primary%3ADownload%2FFulano, bad", "uri content://(file), bad");
        is("device A54 de Fulano, user gato_de_pruebas!", "device (name), user (name)!");
        is("gato_de_pruebas2 and ab stay", "gato_de_pruebas2 and ab stay");
        is("steamid 76561198000000001 [U:1:39734273] x@y.es", "steamid (account) (account) (mail)");
        // these stay
        for (String s : new String[] { "12-29 10:55:24.429 15118 15241 I mewsteam: read", "10:49:12", "std::string a::b", "[android] game /storage/emulated/0/Android/data/io.github.espi0207.mewdroidduo/files/game user",
                "saves /storage/emulated/0/Android/data/io.github.espi0207.mewdroidduo/files/user/pref/Glaiel Games/Mewgenics/76561197960265729/saves", "driver 031.36.08.30", "OpenGL ES 3.2 V@0676.53", "1.2.21765", "0x1412e7000", "[fps] 58.2 (frame 292)",
                "/127.0.0.1 (port 28650)", "C:\\Users\\Player", "SM-A546B (Android 16, SDK 36" }) is(s, s);
        for (String f : a) {
            String s = new String(Files.readAllBytes(Paths.get(f)), "UTF-8"); String[] x = s.split("\n", -1), y = LogClean.of(s).split("\n", -1); int n = 0;
            if (x.length != y.length) { bad++; System.out.println("BAD   lines " + f); continue; }
            for (int i = 0; i < x.length; i++) if (!x[i].equals(y[i]) && n++ < 6) System.out.println("  " + x[i] + "\n  -> " + y[i]);
            System.out.println(n + " lines changed of " + x.length + " in " + f.replaceAll(".*/", ""));
        }
        System.out.println(bad == 0 ? "all good" : bad + " BAD"); System.exit(bad == 0 ? 0 : 1);
    }
}
