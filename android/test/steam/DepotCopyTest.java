/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

/** DepotCopyTest <port of fake_steam.py> <how it is> <dir of make_depot.py> <work dir> [small dir: with little room]. See steam_copy.sh. */
public final class DepotCopyTest {
    static int port, bad;
    static void say(boolean ok, String s) { System.out.println((ok ? "ok   " : "BAD  ") + s); if (!ok) bad++; }

    /** The fake one wants the server's name first. Returns how long the answer is; how[0]: Steam's result. */
    static int http(String host, String head, byte[] body, byte[] b, int[] how) throws IOException {
        try (Socket s = new Socket("127.0.0.1", port)) {
            s.setSoTimeout(20000);
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            o.write((host + "\n" + head + " HTTP/1.1\r\nContent-Length: " + body.length + "\r\n\r\n").getBytes()); o.write(body);
            s.getOutputStream().write(o.toByteArray());
            DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream(), 1 << 16));
            int len = -1; String l = in.readLine();
            if (l == null || !l.contains(" 200 ")) throw new IOException("" + l);
            while (!(l = in.readLine()).isEmpty()) { if (l.startsWith("Content-Length: ")) len = Integer.parseInt(l.substring(16)); if (l.startsWith("X-eresult: ")) how[0] = Integer.parseInt(l.substring(11)); }
            in.readFully(b, 0, len);
            return len;
        }
    }
    static byte[] post(String what, byte[] ask, int[] e) throws IOException { byte[] b = new byte[1 << 20]; return Arrays.copyOf(b, http("cm", "POST /ask/" + URLEncoder.encode(what, "UTF-8"), ask, b, e)); }
    static final DepotCopy.Steam STEAM = new DepotCopy.Steam() {
        public byte[] service(String m, byte[] a) throws IOException { int[] e = {0}; byte[] b = post(m, a, e); if (e[0] != 1) throw new DepotCopy.Denied(e[0]); return b; }
        public byte[] message(int w, byte[] a, int r) throws IOException { return post(String.valueOf(w), a, new int[1]); }
    };
    static final Set<String> asked = Collections.synchronizedSet(new HashSet<>());
    static final DepotCopy.Web WEB = (host, path, b) -> {
        asked.add(host);
        return http(host, "GET " + path, new byte[0], b, new int[1]);
    };
    static final AtomicLong net = new AtomicLong(); static long secs;
    static DepotCopy.Order order(int which) throws IOException { return DepotCopy.orders(STEAM, WEB, 686060).get(which); }
    static void bring(File dir, DepotCopy.Order o, long stopAt, int stage) throws IOException {
        net.set(0); long t = System.nanoTime();
        try {
            DepotCopy.bring(dir, o, WEB, SteamCopy::unpack, 8, (s, done, total, n) -> { net.accumulateAndGet(n, Math::max); if (done > total) say(false, "more than all"); return s != stage || done < stopAt; });
        } finally { secs = (System.nanoTime() - t) / 1000000; }
    }
    static void wipe(File d) { File[] l = d.listFiles(); if (l != null) for (File f : l) f.delete(); d.mkdirs(); }
    static boolean same(File dir, String from) throws IOException {
        for (String w : DepotCopy.WANTED) if (Files.mismatch(new File(dir, w).toPath(), Paths.get(from, w)) != -1) return false;
        return true;
    }
    static boolean clean(File dir) { return Arrays.stream(dir.list()).noneMatch(x -> x.contains(".steam") || x.contains(".new")); }
    static void put(File dir, String from) throws IOException { wipe(dir); for (String w : DepotCopy.WANTED) Files.copy(Paths.get(from, w), new File(dir, w).toPath()); }

    public static void main(String[] a) throws Exception {
        port = Integer.parseInt(a[0]); String how = a[1], one = a[2] + "/public", two = a[2] + "/beta"; File d = new File(a[3]);
        System.load(new File("libcopy.so").getAbsolutePath());
        wipe(d);
        if (how.equals("nokey") || how.equals("nocode")) {
            try { order(0); say(false, "refused"); } catch (DepotCopy.Denied e) { say(e.result == 15, "an account without the game is told so: " + e.result); }
            end();
        }
        List<DepotCopy.Version> l = DepotCopy.versions(STEAM, 686060);
        say(l.size() == 2 && l.get(0).branch.equals("public") && l.get(1).branch.equals("beta") && l.get(0).build == 25143593, "the versions, without the one with a password nor the one for Linux");
        DepotCopy.Order v1 = order(0), v2 = order(1);
        say(Arrays.equals(v1.hosts, new String[] {"cache1-mad1.steamcontent.com", "cache2-mad1.steamcontent.com"}), "only Steam's servers, the least busy first: " + Arrays.toString(v1.hosts));
        long all = v1.items.get(0).size + v1.items.get(1).size;
        if (how.equals("big")) {
            bring(d, v1, Long.MAX_VALUE, 0); say(same(d, one) && clean(d), "the real normal version, " + net.get() / 1000000 + " MB in " + secs / 1000 + " s");
            long want = DepotCopy.toDownload(d, v2); bring(d, v2, Long.MAX_VALUE, 0); say(same(d, two) && clean(d) && net.get() == want, "to the beta, " + net.get() / 1000000 + " MB (it said " + want / 1000000 + ") in " + secs / 1000 + " s");
            bring(d, v1, Long.MAX_VALUE, 0); say(same(d, one) && clean(d), "and back, " + net.get() / 1000000 + " MB in " + secs / 1000 + " s");
            wipe(d); end();
        }
        if (how.equals("dies")) {
            try { bring(d, v1, Long.MAX_VALUE, 0); say(false, "without servers"); } catch (IOException e) { say(true, "without servers it stops: " + e.getMessage() + ", in " + secs / 1000 + " s"); }
            long[] h = DepotCopy.halfwayBytes(d);
            say(h[0] > 0 && h[0] < h[1] && v1.version.id().equals(DepotCopy.halfway(d)) && !new File(d, "Mewgenics.exe").exists(), "and what came is kept: " + h[0] + " of " + h[1]);
            end();
        }
        say(DepotCopy.toDownload(d, v1) > all, "what it is going to download, before");
        bring(d, v1, Long.MAX_VALUE, 0);
        say(same(d, one) && clean(d) && v1.version.id().equals(DepotCopy.installed(d)) && DepotCopy.has(d, v1) && !DepotCopy.has(d, v2), "from nothing, " + net.get() + " in " + secs + " ms");
        say(!asked.contains("evil.example"), "nobody else is asked");
        if (how.equals("badcdn")) {
            for (int i = 0; i < 6; i++) { bring(d, i % 2 == 0 ? v2 : v1, Long.MAX_VALUE, 0); if (!same(d, i % 2 == 0 ? two : one)) say(false, "with bad servers " + i); wipe(d); }
            say(true, "with servers that give one piece in five badly"); end();
        }
        long want = DepotCopy.toDownload(d, v2);
        bring(d, v2, Long.MAX_VALUE, 0);
        say(same(d, two) && clean(d) && net.get() == want && want < all / 2, "to the other version, only what changes: " + net.get() + ", it said " + want + " of " + all);
        put(d, two);
        say(DepotCopy.installed(d) == null, "a copy that did not come this way is not taken for one that did");
        want = DepotCopy.toDownload(d, v1);
        bring(d, v1, Long.MAX_VALUE, 0); say(same(d, one) && net.get() == want && want < all / 2, "from a copy brought from the PC, too: " + net.get() + ", it said " + want);
        // stopped, and on again
        put(d, one);
        try { bring(d, v2, all / 3, 0); say(false, "stop"); } catch (DepotCopy.Stopped e) { say(same(d, one) && v2.version.id().equals(DepotCopy.halfway(d)), "stopped: the old one is whole"); }
        long left = DepotCopy.toDownload(d, v2);
        bring(d, v2, Long.MAX_VALUE, 0); say(same(d, two) && clean(d) && net.get() == left, "and on from there: " + net.get());
        wipe(d);
        try { bring(d, v1, 1, 1); say(false, "stop"); } catch (DepotCopy.Stopped e) { say(DepotCopy.toDownload(d, v1) == 0 && !new File(d, "Mewgenics.exe").exists(), "stopped while it is looked at: nothing to download again, nothing in place"); }
        bring(d, v1, Long.MAX_VALUE, 0); say(same(d, one) && net.get() == 0, "and it ends without the network");
        // another one half way
        try { bring(d, v2, all / 2, 0); } catch (DepotCopy.Stopped e) { /* on purpose */ }
        put(d, one); try { bring(d, v2, all / 2, 0); } catch (DepotCopy.Stopped e) { /* again */ }
        bring(d, v1, Long.MAX_VALUE, 0); say(same(d, one) && clean(d), "half way to one, it changes its mind");
        // the disk
        put(d, one); try { bring(d, v2, all / 2, 0); } catch (DepotCopy.Stopped e) { /* on purpose */ }
        try (RandomAccessFile f = new RandomAccessFile(new File(d, "resources.gpak.steam"), "rw")) { for (int i = 0; i < 40; i++) { f.seek(i * 1000003L); f.write(i); } }
        bring(d, v2, Long.MAX_VALUE, 0); say(same(d, two) && clean(d), "what is damaged on the disk is seen and brought again");
        put(d, one); try { bring(d, v2, all / 2, 0); } catch (DepotCopy.Stopped e) { /* on purpose */ }
        new File(d, "resources.gpak.steam").delete(); bring(d, v2, Long.MAX_VALUE, 0); say(same(d, two), "and what is missing");
        put(d, one); try { bring(d, v2, all / 2, 0); } catch (DepotCopy.Stopped e) { /* on purpose */ }
        for (String n : new String[] {"steam-copy.steam", "steam-copy.steam.got", "steam-copy"}) { Files.write(new File(d, n).toPath(), "1 [7]\n= x\nzz\n\n".getBytes()); bring(d, v2, Long.MAX_VALUE, 0); if (!same(d, two)) say(false, "notes " + n); put(d, one); }
        say(true, "spoilt notes");
        // the installed one is not what it seems
        put(d, one); try (RandomAccessFile f = new RandomAccessFile(new File(d, "resources.gpak"), "rw")) { f.seek(9000000); f.write(new byte[5000000]); }
        bring(d, v2, Long.MAX_VALUE, 0); say(same(d, two), "a modified copy is not believed");
        // between one file and the other
        put(d, one); try { bring(d, v2, 1, 1); } catch (DepotCopy.Stopped e) { /* everything is beside */ }
        new File(d, "steam-copy.steam.whole").createNewFile(); Files.move(new File(d, "Mewgenics.exe.steam").toPath(), new File(d, "Mewgenics.exe").toPath(), StandardCopyOption.REPLACE_EXISTING);
        DepotCopy.settle(d); say(same(d, two) && clean(d) && v2.version.id().equals(DepotCopy.installed(d)), "cut between a file and the other, it finishes");
        put(d, one); try { bring(d, v2, all / 2, 0); } catch (DepotCopy.Stopped e) { /* on purpose */ }
        DepotCopy.forget(d); say(same(d, one) && clean(d), "thrown away, the installed one stays");
        // killed, many times
        put(d, one); int kills = 0; Random r = new Random(3);
        for (; kills < 12; kills++) {
            Process p = new ProcessBuilder("java", "-cp", System.getProperty("java.class.path"), "ch.plum.mewgenics.DepotCopyTest$One", a[0], a[3], "" + (kills / 4 % 2)).redirectErrorStream(true).redirectOutput(new File("kill.txt")).start();
            Thread.sleep(300 + r.nextInt(900)); p.destroyForcibly().waitFor();
            DepotCopy.settle(d);
            if (!same(d, one) && !same(d, two)) { say(false, "killed: neither one nor the other"); break; }
        }
        bring(d, v2, Long.MAX_VALUE, 0); say(same(d, two) && clean(d), "killed " + kills + " times: always one or the other, whole");
        if (a.length > 4) {
            try { bring(new File(a[4]), v1, Long.MAX_VALUE, 0); say(false, "without room"); } catch (DepotCopy.NoRoom e) { say(e.need > e.free, "without room it says how much: " + e.need + " of " + e.free); }
        }
        // noise in what Steam says
        byte[] good = DepotCopy.unzip(new byte[0].length == 0 ? listOf(v1) : null, listLen, 1 << 26); long id = v1.version.depots.get(686061); byte[] key = v1.items.get(0).key; int odd = 0;
        for (long e = System.currentTimeMillis() + 6000; System.currentTimeMillis() < e; odd++) {
            byte[] b = good.clone(); for (int k = r.nextInt(6) + 1; k > 0; k--) b[r.nextInt(r.nextBoolean() ? b.length : 60)] = (byte) r.nextInt();
            if (r.nextInt(4) == 0) b = Arrays.copyOf(b, r.nextInt(b.length));
            try { for (DepotCopy.Item i : DepotCopy.list(b, 686061, id, key)) { long at = 0; for (DepotCopy.Piece p : i.pieces) { if (p.at != at) say(false, "gap"); at += p.len; } } } catch (IOException x) { /* as it should */ }
        }
        say(true, odd + " spoilt lists");
        end();
    }
    static int listLen;
    static byte[] listOf(DepotCopy.Order o) throws IOException {
        byte[] b = new byte[1 << 20]; Map.Entry<Integer, Long> d = o.version.depots.entrySet().iterator().next();
        listLen = WEB.get("x", "/depot/" + d.getKey() + "/manifest/" + Long.toUnsignedString(d.getValue()) + "/5/4242", b); return b;
    }
    static void end() { System.out.println(bad == 0 ? "ok" : bad + " BAD"); System.exit(bad == 0 ? 0 : 1); }
    /** In a process of its own, to be killed. */
    public static final class One {
        public static void main(String[] a) throws Exception { port = Integer.parseInt(a[0]); System.load(new File("libcopy.so").getAbsolutePath()); DepotCopy.bring(new File(a[1]), order(Integer.parseInt(a[2])), WEB, SteamCopy::unpack, 2, (s, x, y, z) -> { try { Thread.sleep(8); } catch (InterruptedException e) { } return true; }); }
    }
}
