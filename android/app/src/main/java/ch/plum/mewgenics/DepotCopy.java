/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.Inflater;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * The player's own copy of the game, from Steam and with their own account, as Steam's program would bring it.
 *
 * Steam keeps the game in pieces of up to 1 MB, each named after its SHA-1. What is already on the device is not downloaded again:
 * neither what was brought before the download stopped nor the pieces that the installed version shares with the new one, wherever
 * they are in it. Everything is written beside the installed copy, looked at again from the disk piece by piece, and only then put in
 * its place: until that moment the old version is whole. No Android in here: android/test/steam/DepotCopyTest.java.
 */
final class DepotCopy {
    /** Of an open session with the account. The answer, or an IOException. */
    interface Steam {
        byte[] service(String method, byte[] ask) throws IOException;
        byte[] message(int what, byte[] ask, int answer) throws IOException;
    }
    /** What `path` of that host has, into `b`: how long it is. */
    interface Web { int get(String host, String path, byte[] b) throws IOException; }
    interface Unpack { boolean to(byte[] in, int n, byte[] out, int len); }
    /** `net`: what has come from Steam, of what has to. False: leave it here. */
    interface Progress { boolean at(int stage, long done, long total, long net); }
    static final int COPYING = 0, CHECKING = 1;

    /** Steam says no, and it will go on saying it. */
    static final class Denied extends IOException { final int result; Denied(int r) { super("Steam says " + r); result = r; } }
    static final class Stopped extends IOException { Stopped() { super("stopped"); } }
    static final class NoRoom extends IOException { final long need, free; NoRoom(long n, long f) { super(n + " > " + f); need = n; free = f; } }

    static final String[] WANTED = { "Mewgenics.exe", "resources.gpak" };
    private static final int MOST = 4 << 20, FILES = 20000;                     // of a piece; of a list
    private static final String BESIDE = ".steam", NOTES = "steam-copy";

    static final class Version {
        String branch = "";
        long build, when;                                                      // when: seconds
        final LinkedHashMap<Integer, Long> depots = new LinkedHashMap<>();     // and the list of each one
        long size;
        String id() { return depots.values().toString(); }
    }
    static final class Piece { byte[] sha; long at; int len, packed; }
    static final class Item { String name; long size; Piece[] pieces; int depot; byte[] key; }
    /** What is needed to bring a version, once the session is closed: nothing in it is of the account. */
    static final class Order { Version version; List<Item> items = new ArrayList<>(); final List<List<Item>> others = new ArrayList<>(); String[] hosts; }

    private DepotCopy() { }

    // ---- Steam's messages ----------------------------------------------------------------------------------------------

    static final class Ask {
        private final ByteArrayOutputStream o = new ByteArrayOutputStream();
        private void raw(long v) { for (; (v & ~127L) != 0; v >>>= 7) o.write((int) (v & 127 | 128)); o.write((int) v); }
        Ask num(int f, long v) { raw((long) f << 3); raw(v); return this; }
        Ask bytes(int f, byte[] b) { raw((long) f << 3 | 2); raw(b.length); o.write(b, 0, b.length); return this; }
        Ask text(int f, String s) { return bytes(f, s.getBytes(StandardCharsets.UTF_8)); }
        byte[] done() { return o.toByteArray(); }
    }
    /** One after another: next(), and then what it has. Anything that does not fit is an IOException. */
    static final class Read {
        private final byte[] b; private int i; private final int e;
        int field, from, len; long num; private boolean isBytes;
        Read(byte[] b) { this(b, 0, b.length); }
        Read(byte[] b, int from, int n) { this.b = b; i = from; e = from + n; }
        private long raw() throws IOException {
            long r = 0;
            for (int s = 0; s < 64; s += 7) { if (i >= e) break; int c = b[i++]; r |= (long) (c & 127) << s; if (c >= 0) return r; }
            throw new IOException("cut short");
        }
        boolean next() throws IOException {
            if (i >= e) return false;
            long t = raw();
            field = (int) (t >>> 3); isBytes = false; num = 0; len = 0;
            switch ((int) t & 7) {
                case 0: num = raw(); break;
                case 1: case 5: { int n = (t & 7) == 1 ? 8 : 4; if (e - i < n) throw new IOException("cut short"); for (int k = 0; k < n; k++) num |= (b[i + k] & 255L) << 8 * k; i += n; break; }
                case 2: { long n = raw(); if (n < 0 || n > e - i) throw new IOException("cut short"); from = i; len = (int) n; i += len; isBytes = true; break; }
                default: throw new IOException("not a message");
            }
            return true;
        }
        byte[] bytes() { return isBytes ? Arrays.copyOfRange(b, from, from + len) : new byte[0]; }
        String text() { return isBytes ? new String(b, from, len, StandardCharsets.UTF_8) : ""; }
        Read inside() throws IOException { if (!isBytes) throw new IOException("not a message"); return new Read(b, from, len); }
    }

    /** Steam's "key" "value" text: maps inside maps. */
    static Map<String, Object> keyValues(String s) throws IOException {
        int[] at = {0};
        return block(s, at, 0);
    }
    private static Map<String, Object> block(String s, int[] at, int deep) throws IOException {
        if (deep > 32) throw new IOException("too deep");
        Map<String, Object> m = new LinkedHashMap<>();
        for (;;) {
            String k = word(s, at);
            if (k == null || k.equals("}")) return m;
            String v = word(s, at);
            if (v == null) return m;
            m.put(k.substring(1).toLowerCase(Locale.ROOT), v.equals("{") ? block(s, at, deep + 1) : v.substring(1));
        }
    }
    /** "{", "}", or a text with a quote before it. */
    private static String word(String s, int[] at) {
        int i = at[0], n = s.length();
        while (i < n && s.charAt(i) != '"' && s.charAt(i) != '{' && s.charAt(i) != '}') i++;
        if (i >= n) { at[0] = n; return null; }
        char c = s.charAt(i++);
        if (c != '"') { at[0] = i; return String.valueOf(c); }
        StringBuilder b = new StringBuilder("\"");
        for (; i < n && (c = s.charAt(i)) != '"'; i++) b.append(c == '\\' && i + 1 < n ? s.charAt(++i) : c);
        at[0] = i + 1;
        return b.toString();
    }
    @SuppressWarnings("unchecked")
    private static Map<String, Object> in(Object m, String k) {
        Object o = m instanceof Map ? ((Map<String, Object>) m).get(k) : null;
        return o instanceof Map ? (Map<String, Object>) o : new HashMap<>();
    }
    private static long number(Object o) { try { return o instanceof String ? Long.parseUnsignedLong((String) o) : 0; } catch (NumberFormatException e) { return 0; } }

    // ---- what there is ---------------------------------------------------------------------------------------------------

    /** The game's versions for Windows that need no password, the normal one first. */
    static List<Version> versions(Steam steam, int app) throws IOException {
        Read r = new Read(steam.message(8903, new Ask().bytes(2, new Ask().num(1, app).done()).num(3, 0).done(), 8904));
        String text = null;
        while (r.next()) {
            if (r.field != 1) continue;
            Read a = r.inside();
            long id = 0; String t = null;
            while (a.next()) { if (a.field == 1) id = a.num; if (a.field == 5) t = a.text(); }
            if (id == app) text = t;
        }
        if (text == null || text.isEmpty()) throw new IOException("nothing about the game");
        Map<String, Object> depots = in(in(keyValues(text), "appinfo"), "depots");
        List<Version> l = new ArrayList<>();
        for (Map.Entry<String, Object> b : in(depots, "branches").entrySet()) {
            Map<String, Object> about = in(in(depots, "branches"), b.getKey());
            if (number(about.get("pwdrequired")) != 0) continue;
            Version v = new Version();
            v.branch = b.getKey();
            v.build = number(about.get("buildid"));
            v.when = number(about.get("timebuildupdated"));
            if (v.when == 0) v.when = number(about.get("timeupdated"));
            for (String d : depots.keySet()) {
                if (!d.matches("\\d{1,9}")) continue;
                Map<String, Object> depot = in(depots, d), config = in(depot, "config"), list = in(in(depot, "manifests"), v.branch);
                Object os = config.get("oslist");
                if (os != null && !os.toString().contains("windows") || number(list.get("gid")) == 0) continue;
                v.depots.put(Integer.parseInt(d), number(list.get("gid")));
                v.size += number(list.get("size"));
            }
            if (v.depots.isEmpty()) continue;
            if (v.branch.equals("public")) l.add(0, v); else l.add(v);
        }
        if (l.isEmpty()) throw new IOException("no version for Windows");
        return l;
    }

    /** Everything the session is for: what versions there are and, of each one, what it takes to bring it, with the lists of the others, which may be what is installed. */
    static List<Order> orders(Steam steam, Web web, int app) throws IOException {
        List<Version> versions = versions(steam, app);
        Read r = new Read(steam.service("ContentServerDirectory.GetServersForSteamPipe#1", new Ask().num(1, 0).num(2, 20).done()));
        Hosts servers = new Hosts();
        while (r.next()) if (r.field == 1) servers.add(r.inside());
        String[] hosts = servers.best();
        if (hosts.length == 0) throw new IOException("no servers");
        Map<Integer, byte[]> keys = new HashMap<>();
        List<Order> all = new ArrayList<>();
        for (Version v : versions) try {
            Order o = new Order();
            o.version = v;
            o.hosts = hosts;
            o.items = lists(steam, web, app, v, hosts, keys);
            for (String w : WANTED) if (find(o.items, w) == null) throw new IOException(w + " is not in it");
            all.add(o);
        } catch (IOException e) { if (v == versions.get(0)) throw e; }            // one of the others can be missing
        for (Order o : all) for (Order x : all) if (x != o) o.others.add(x.items);
        return all;
    }

    private static final class Hosts {
        private final List<Object[]> l = new ArrayList<>();
        void add(Read s) throws IOException {
            String type = "", host = "", https = ""; float load = 0;
            while (s.next()) switch (s.field) {
                case 1: type = s.text(); break;
                case 5: load = Float.intBitsToFloat((int) s.num); break;
                case 8: host = s.text(); break;
                case 12: https = s.text(); break;
                default:
            }
            if ((type.equals("SteamCache") || type.equals("CDN")) && !https.equals("unavailable") && !https.equals("none")
                    && host.matches("[a-z0-9][a-z0-9.-]{0,80}\\.steamcontent\\.com")) l.add(new Object[] {load, host});
        }
        String[] best() {
            l.sort((a, b) -> Float.compare((Float) a[0], (Float) b[0]));
            return l.stream().limit(8).map(x -> (String) x[1]).toArray(String[]::new);
        }
    }

    private static List<Item> lists(Steam steam, Web web, int app, Version v, String[] hosts, Map<Integer, byte[]> keys) throws IOException {
        List<Item> all = new ArrayList<>();
        for (Map.Entry<Integer, Long> d : v.depots.entrySet()) {
            int depot = d.getKey();
            byte[] key = keys.get(depot);
            if (key == null) {
                Read k = new Read(steam.message(5438, new Ask().num(1, depot).num(2, app).done(), 5439));
                int result = 2; long of = 0;
                while (k.next()) { if (k.field == 1) result = (int) k.num; if (k.field == 2) of = k.num; if (k.field == 3) key = k.bytes(); }
                if (result != 1) throw new Denied(result);
                if (of != depot || key == null || key.length != 32) throw new IOException("the key of " + depot);
                keys.put(depot, key);
            }
            Read c = new Read(steam.service("ContentServerDirectory.GetManifestRequestCode#1",
                    new Ask().num(1, app).num(2, depot).num(3, d.getValue()).text(4, v.branch).done()));
            long code = 0;
            while (c.next()) if (c.field == 1) code = c.num;
            if (code == 0) throw new IOException("no way to the list of " + depot);
            byte[] b = new byte[16 << 20];
            String path = "/depot/" + depot + "/manifest/" + Long.toUnsignedString(d.getValue()) + "/5/" + Long.toUnsignedString(code);
            IOException last = null;
            for (String h : hosts) {
                try { all.addAll(list(unzip(b, web.get(h, path, b), 64 << 20), depot, d.getValue(), key)); last = null; break; }
                catch (IOException e) { last = e; }
            }
            if (last != null) throw last;
        }
        return all;
    }

    static Item find(List<Item> l, String name) { for (Item i : l) if (i.name.equalsIgnoreCase(name)) return i; return null; }

    /** The one file of a zip, by its first header. */
    static byte[] unzip(byte[] z, int n, int most) throws IOException {
        if (n < 30 || z[0] != 'P' || z[1] != 'K' || z[2] != 3 || z[3] != 4) throw new IOException("not a zip");
        int how = z[8] & 255 | (z[9] & 255) << 8, from = 30 + (z[26] & 255 | (z[27] & 255) << 8) + (z[28] & 255 | (z[29] & 255) << 8);
        if (from > n || how != 0 && how != 8) throw new IOException("not a zip");
        if (how == 0) {
            int len = ByteBuffer.wrap(z, 22, 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt();
            if (len < 0 || len > n - from) throw new IOException("not a zip");
            return Arrays.copyOfRange(z, from, from + len);
        }
        Inflater f = new Inflater(true);
        try {
            f.setInput(z, from, n - from);
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[1 << 16];
            while (!f.finished()) {
                int k = f.inflate(b);
                if (k == 0 && (f.needsInput() || f.needsDictionary())) throw new IOException("cut short");
                o.write(b, 0, k);
                if (o.size() > most) throw new IOException("too long");
            }
            return o.toByteArray();
        } catch (java.util.zip.DataFormatException e) { throw new IOException(e); }
        finally { f.end(); }
    }

    static byte[] decrypt(byte[] key, byte[] b, int n) throws IOException {
        if (n < 32 || n % 16 != 0) throw new IOException("not whole");
        try {
            SecretKeySpec k = new SecretKeySpec(key, "AES");
            Cipher c = Cipher.getInstance("AES/ECB/NoPadding");
            c.init(Cipher.DECRYPT_MODE, k);
            byte[] iv = c.doFinal(b, 0, 16);
            c = Cipher.getInstance("AES/CBC/PKCS5Padding");
            c.init(Cipher.DECRYPT_MODE, k, new IvParameterSpec(iv));
            return c.doFinal(b, 16, n - 16);
        } catch (GeneralSecurityException e) { throw new IOException(e); }
    }

    /** The files of a list that the game here needs, with their pieces in order and without a gap. */
    static List<Item> list(byte[] m, int depot, long id, byte[] key) throws IOException {
        List<Item> l = new ArrayList<>();
        List<Object[]> names = new ArrayList<>();
        boolean hidden = false, about = false;
        ByteBuffer b = ByteBuffer.wrap(m).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        while (b.remaining() >= 8) {
            int what = b.getInt();
            if (what == 0x32C415AB) break;
            int n = b.getInt();
            if (n < 0 || n > b.remaining()) throw new IOException("the list is cut short");
            Read r = new Read(m, b.position(), n);
            b.position(b.position() + n);
            if (what == 0x71F617D0) {
                while (r.next()) if (r.field == 1) {
                    if (names.size() >= FILES) throw new IOException("too many files");
                    Read f = r.inside();
                    Item i = new Item();
                    List<Piece> p = new ArrayList<>();
                    byte[] name = {};
                    while (f.next()) switch (f.field) {
                        case 1: name = f.bytes(); break;
                        case 2: i.size = f.num; break;
                        case 6: p.add(piece(f.inside())); break;
                        default:
                    }
                    i.pieces = p.toArray(new Piece[0]);
                    names.add(new Object[] {name, i});
                }
            } else if (what == 0x1F4812BE) {
                long d = 0, g = 0;
                while (r.next()) { if (r.field == 1) d = r.num; if (r.field == 2) g = r.num; if (r.field == 4) hidden = r.num != 0; }
                if (d != depot || g != id) throw new IOException("the list of something else");
                about = true;
            }
        }
        if (!about) throw new IOException("the list is cut short");
        for (Object[] x : names) {
            byte[] name = (byte[]) x[0];
            if (hidden) {
                try { name = java.util.Base64.getMimeDecoder().decode(name); } catch (IllegalArgumentException e) { throw new IOException(e); }
                name = decrypt(key, name, name.length);
            }
            int n = name.length;
            while (n > 0 && name[n - 1] == 0) n--;
            String s = new String(name, 0, n, StandardCharsets.UTF_8);
            for (String w : WANTED) if (w.equalsIgnoreCase(s)) {
                Item i = (Item) x[1];
                i.name = w; i.depot = depot; i.key = key;
                whole(i);
                l.add(i);
            }
        }
        return l;
    }
    private static Piece piece(Read r) throws IOException {
        Piece p = new Piece();
        while (r.next()) switch (r.field) {
            case 1: p.sha = r.bytes(); break;
            case 3: p.at = r.num; break;
            case 4: p.len = (int) Math.min(r.num, Integer.MAX_VALUE); break;
            case 5: p.packed = (int) Math.min(r.num, Integer.MAX_VALUE); break;
            default:
        }
        if (p.sha == null || p.sha.length != 20 || p.at < 0 || p.len <= 0 || p.len > MOST || p.packed <= 0 || p.packed > MOST + 4096) throw new IOException("a piece that is not");
        return p;
    }
    private static void whole(Item i) throws IOException {
        Arrays.sort(i.pieces, (a, b) -> Long.compare(a.at, b.at));
        long at = 0;
        for (Piece p : i.pieces) { if (p.at != at) throw new IOException("a gap in " + i.name); at += p.len; }
        if (at != i.size || at == 0) throw new IOException("a gap in " + i.name);
    }

    // ---- notes: what is installed, and what is on its way ----------------------------------------------------------------

    /** A version's name and its pieces, in the game's folder. `dates`: of the files in their place, to know that they are still those. */
    private static void note(File f, String id, List<Item> items, File dates) throws IOException {
        StringBuilder s = new StringBuilder("1 " + id + "\n");
        for (Item i : items) {
            s.append("= ").append(i.name).append(' ').append(i.size).append(' ').append(dates == null ? 0 : new File(dates, i.name).lastModified()).append('\n');
            for (Piece p : i.pieces) s.append(hex(p.sha)).append(' ').append(p.len).append('\n');
        }
        File t = new File(f.getPath() + ".new");
        Files.write(t.toPath(), s.toString().getBytes(StandardCharsets.US_ASCII));
        Files.move(t.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }
    private static final class Note { String id; final List<Item> items = new ArrayList<>(); final List<Long> dates = new ArrayList<>(); }
    private static Note read(File f) {
        try {
            List<String> l = Files.readAllLines(f.toPath(), StandardCharsets.US_ASCII);
            Note n = new Note();
            if (l.isEmpty() || !l.get(0).startsWith("1 ")) return null;
            n.id = l.get(0).substring(2);
            List<Piece> p = new ArrayList<>();
            Item i = null; long at = 0;
            for (int k = 1; k <= l.size(); k++) {
                String[] w = k < l.size() ? l.get(k).split(" ") : null;
                if (w == null || w[0].equals("=")) {
                    if (i != null) { i.pieces = p.toArray(new Piece[0]); whole(i); n.items.add(i); }
                    if (w == null) return n;
                    i = new Item(); i.name = w[1]; i.size = Long.parseLong(w[2]); n.dates.add(Long.parseLong(w[3])); p = new ArrayList<>(); at = 0;
                    if (!Arrays.asList(WANTED).contains(i.name)) return null;
                } else {
                    Piece x = new Piece(); x.sha = unhex(w[0]); x.len = Integer.parseInt(w[1]); x.at = at; at += x.len; p.add(x);
                    if (x.len <= 0 || x.len > MOST) return null;
                }
            }
            return n;
        } catch (IOException | RuntimeException e) { return null; }
    }
    static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(Character.forDigit(x >> 4 & 15, 16)).append(Character.forDigit(x & 15, 16)); return s.toString(); }
    private static byte[] unhex(String s) { byte[] b = new byte[20]; if (s.length() != 40) throw new IllegalArgumentException(); for (int i = 0; i < 20; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16); return b; }

    /** The version that is installed, if it came this way and nobody has touched it since; or null. */
    static String installed(File dir) {
        Note n = read(new File(dir, NOTES));
        if (n == null || n.items.size() != WANTED.length) return null;
        for (int i = 0; i < n.items.size(); i++) {
            File f = new File(dir, n.items.get(i).name);
            if (f.length() != n.items.get(i).size || f.lastModified() != n.dates.get(i)) return null;
        }
        return n.id;
    }
    private static File beside(File dir, String name) { return new File(dir, name + BESIDE); }
    private static File coming(File dir) { return new File(dir, NOTES + BESIDE); }
    private static File got(File dir) { return new File(dir, NOTES + BESIDE + ".got"); }
    private static File placing(File dir) { return new File(dir, NOTES + BESIDE + ".whole"); }

    /** The version that was on its way when it stopped, or null. */
    static String halfway(File dir) { Note n = read(coming(dir)); return n == null ? null : n.id; }
    /** How much of it is here, of how much. */
    static long[] halfwayBytes(File dir) {
        Note n = read(coming(dir));
        if (n == null) return new long[] {0, 1};
        BitSet have = marks(dir);
        long d = 0, t = 0; int k = 0;
        for (Item i : n.items) for (Piece p : i.pieces) { t += p.len; if (have.get(k++)) d += p.len; }
        return new long[] {d, t};
    }
    /** What was on its way is thrown away. What is installed is not touched. */
    static void forget(File dir) {
        if (placing(dir).exists()) try { settle(dir); } catch (IOException e) { return; }
        coming(dir).delete();
        got(dir).delete();
        for (String w : WANTED) beside(dir, w).delete();
    }
    private static BitSet marks(File dir) { try { return BitSet.valueOf(Files.readAllBytes(got(dir).toPath())); } catch (IOException e) { return new BitSet(); } }

    /** Everything is here and looked at: into its place. Stopped half way, the next one goes on. */
    static void settle(File dir) throws IOException {
        if (!placing(dir).exists()) return;
        Note n = read(coming(dir));
        if (n != null) {
            new File(dir, NOTES).delete();
            for (String w : WANTED) {
                File f = beside(dir, w);
                if (f.exists()) Files.move(f.toPath(), new File(dir, w).toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            note(new File(dir, NOTES), n.id, n.items, dir);
        }
        coming(dir).delete();
        got(dir).delete();
        if (!placing(dir).delete()) throw new IOException("cannot write in " + dir);
    }

    // ---- bringing it ---------------------------------------------------------------------------------------------------------

    private static final class Task { Item item; Piece piece; int n; FileChannel out; File from; long at; }

    /** Steam's servers, over HTTPS. What they give is only worth something if its SHA-1 is the one in the list. */
    static final class Https implements Web {
        @Override public int get(String host, String path, byte[] b) throws IOException {
            java.net.HttpURLConnection h = (java.net.HttpURLConnection) new java.net.URL("https", host, path).openConnection();
            h.setConnectTimeout(10000);
            h.setReadTimeout(15000);
            h.setInstanceFollowRedirects(false);
            h.setUseCaches(false);
            h.setRequestProperty("User-Agent", "MewDroid Duo");
            h.setRequestProperty("Accept-Encoding", "identity");
            boolean ok = false;
            try {
                int r = h.getResponseCode();
                if (r != 200) throw new IOException(host + " says " + r);
                int n = 0;
                try (java.io.InputStream in = h.getInputStream()) {              // read to its end and closed, the connection serves for the next piece
                    for (int k; (k = in.read(b, n, b.length - n)) > 0; ) { n += k; if (n == b.length) throw new IOException("too long"); }
                }
                ok = true;
                return n;
            } finally { if (!ok) h.disconnect(); }
        }
    }

    static byte[] sha(MessageDigest d, byte[] b, int n) { d.reset(); d.update(b, 0, n); return d.digest(); }
    private static MessageDigest digest() { try { return MessageDigest.getInstance("SHA-1"); } catch (GeneralSecurityException e) { throw new IllegalStateException(e); } }

    /** Where in the installed files each piece is, as far as is known. Each one is looked at before it is used, so a wrong guess costs nothing. */
    private static Map<String, Object[]> here(File dir, Order o) {
        Map<String, Object[]> m = new HashMap<>();
        List<List<Item>> l = new ArrayList<>(o.others);
        l.add(o.items);
        Note n = read(new File(dir, NOTES));
        if (n != null) l.add(n.items);
        for (List<Item> v : l) for (Item i : v) {
            File f = new File(dir, i.name);
            if (is(f, i)) for (Piece p : i.pieces) m.put(hex(p.sha), new Object[] {f, p.at});
        }
        return m;
    }

    /** By its length and by how it begins and ends: two versions may be as long. */
    private static boolean is(File f, Item i) {
        if (f.length() != i.size) return false;
        MessageDigest d = digest();
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            for (Piece p : new Piece[] {i.pieces[0], i.pieces[i.pieces.length - 1]}) {
                byte[] b = new byte[p.len];
                if (!read(r.getChannel(), b, p.len, p.at) || !Arrays.equals(sha(d, b, p.len), p.sha)) return false;
            }
            return true;
        } catch (IOException e) { return false; }
    }

    /** Whether what is installed is this version, wherever it came from. */
    static boolean has(File dir, Order o) { for (String w : WANTED) if (!is(new File(dir, w), find(o.items, w))) return false; return true; }

    /** How much has to come from Steam, if the pieces that seem to be here are. */
    static long toDownload(File dir, Order o) {
        Map<String, Object[]> here = here(dir, o);
        BitSet have = o.version.id().equals(halfway(dir)) ? marks(dir) : new BitSet();
        long t = 0; int k = 0;
        for (Item i : o.items) for (Piece p : i.pieces) if (!have.get(k++) && !here.containsKey(hex(p.sha))) t += p.packed;
        return t;
    }
    /** What it still has to take from the disk. */
    static long toWrite(File dir, Order o) {
        long t = 0;
        boolean same = o.version.id().equals(halfway(dir));
        BitSet have = same ? marks(dir) : new BitSet();
        int k = 0;
        for (Item i : o.items) for (Piece p : i.pieces) if (!have.get(k++)) t += p.len;
        if (!same) for (String w : WANTED) t -= beside(dir, w).length();
        return Math.max(0, t);
    }

    /** Null if what is left of it fits in the disk. */
    static NoRoom tooSmall(File dir, Order o) {
        long need = toWrite(dir, o) + (64L << 20), free = dir.getUsableSpace();
        return need > free ? new NoRoom(need, free) : null;
    }

    /** From wherever it was to the end. Blocks. An IOException leaves what there is for the next time. */
    static void bring(File dir, Order o, Web web, Unpack unpack, int hands, Progress progress) throws IOException {
        settle(dir);
        Files.createDirectories(dir.toPath());
        if (!o.version.id().equals(halfway(dir))) { forget(dir); note(coming(dir), o.version.id(), o.items, null); }
        NoRoom small = tooSmall(dir, o);
        if (small != null) throw small;
        List<RandomAccessFile> open = new ArrayList<>();
        try {
            List<Task> all = new ArrayList<>();
            int n = 0; long total = 0;
            BitSet have = marks(dir);
            for (Item i : o.items) {
                RandomAccessFile f = new RandomAccessFile(beside(dir, i.name), "rw");
                open.add(f);
                if (f.length() != i.size) { if (f.length() == 0) have.clear(n, n + i.pieces.length); f.setLength(i.size); }
                for (Piece p : i.pieces) { Task t = new Task(); t.item = i; t.piece = p; t.n = n++; t.out = f.getChannel(); all.add(t); total += p.len; }
            }
            Map<String, Object[]> here = here(dir, o);
            for (int round = 0; ; round++) {
                List<Task> left = new ArrayList<>();
                for (Task t : all) if (!have.get(t.n)) {
                    Object[] h = round == 0 ? here.get(hex(t.piece.sha)) : null;
                    if (h != null) { t.from = (File) h[0]; t.at = (Long) h[1]; } else t.from = null;
                    left.add(t);
                }
                copy(dir, left, have, total, o, web, unpack, hands, progress);
                BitSet good = check(all, total, hands, progress);
                if (good.cardinality() == all.size()) break;
                have.and(good);
                keep(dir, have);
                if (round == 2) throw new IOException("the disk does not give back what is written");
            }
            for (RandomAccessFile f : open) f.getFD().sync();
        } finally { for (RandomAccessFile f : open) try { f.close(); } catch (IOException e) { /* it said it before */ } }
        if (!placing(dir).createNewFile() && !placing(dir).exists()) throw new IOException("cannot write in " + dir);
        settle(dir);
    }

    private static void keep(File dir, BitSet have) throws IOException {
        File t = new File(got(dir).getPath() + ".new");
        Files.write(t.toPath(), have.toByteArray());
        Files.move(t.toPath(), got(dir).toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    private interface Hand { void run() throws IOException; }
    /** `hands` of them at once, until all finish. The first that fails stops the rest, and is what is thrown. */
    private static void together(int hands, IOException[] failed, Hand h) throws IOException {
        Thread[] t = new Thread[hands];
        for (int i = 0; i < hands; i++) {
            t[i] = new Thread(() -> {
                try { h.run(); }
                catch (IOException | RuntimeException | OutOfMemoryError | UnsatisfiedLinkError e) {
                    synchronized (failed) { if (failed[0] == null) failed[0] = e instanceof IOException ? (IOException) e : new IOException(e); }
                }
            }, "copy-" + i);
            t[i].start();
        }
        boolean cut = false;
        for (Thread x : t) for (;;) try { x.join(); break; } catch (InterruptedException e) { cut = true; synchronized (failed) { if (failed[0] == null) failed[0] = new Stopped(); } }
        if (cut) Thread.currentThread().interrupt();
        if (failed[0] != null) throw failed[0];
    }
    private static void fails(IOException[] failed, IOException e) { synchronized (failed) { if (failed[0] == null) failed[0] = e; } }
    private static boolean failed(IOException[] f) { synchronized (f) { return f[0] != null; } }

    private static void copy(File dir, List<Task> left, BitSet have, long total, Order o, Web web, Unpack unpack, int hands, Progress progress) throws IOException {
        if (left.isEmpty()) return;
        long before = total;
        for (Task t : left) before -= t.piece.len;
        AtomicLong done = new AtomicLong(before), net = new AtomicLong();
        AtomicInteger next = new AtomicInteger(), server = new AtomicInteger();
        BitSet written = new BitSet();                                         // not yet safe on the disk
        IOException[] failed = {null};
        Object pen = new Object();
        long[] kept = {System.nanoTime()};
        FileChannel[] outs = left.stream().map(t -> t.out).distinct().toArray(FileChannel[]::new);
        Hand note = () -> {
            BitSet w;
            synchronized (written) { w = (BitSet) written.clone(); }
            for (FileChannel c : outs) c.force(false);                         // first what they say is there, and then that it is
            synchronized (have) { have.or(w); keep(dir, have); }
        };
        try {
            together(Math.min(hands, left.size()), failed, () -> {
                MessageDigest d = digest();
                byte[] in = new byte[MOST + 8192], b = new byte[1 << 20];
                Map<File, RandomAccessFile> old = new HashMap<>();
                try {
                    for (int k; !failed(failed) && (k = next.getAndIncrement()) < left.size(); ) {
                        Task t = left.get(k);
                        if (b.length < t.piece.len) b = new byte[t.piece.len];
                        if (t.from == null || !local(t, old, b, d)) net.addAndGet(fetch(t, o.hosts, server, web, unpack, in, b, d, failed));
                        ByteBuffer w = ByteBuffer.wrap(b, 0, t.piece.len);
                        for (long at = t.piece.at; w.hasRemaining(); ) at += t.out.write(w, at);
                        synchronized (written) { written.set(t.n); }
                        if (!progress.at(COPYING, done.addAndGet(t.piece.len), total, net.get())) fails(failed, new Stopped());
                        boolean mine = false;
                        synchronized (pen) { if (System.nanoTime() - kept[0] > 3_000_000_000L) { kept[0] = Long.MAX_VALUE / 2; mine = true; } }
                        if (mine) { note.run(); synchronized (pen) { kept[0] = System.nanoTime(); } }
                    }
                } finally { for (RandomAccessFile f : old.values()) f.close(); }
            });
        } finally { note.run(); }
    }

    private static boolean local(Task t, Map<File, RandomAccessFile> open, byte[] b, MessageDigest d) {
        try {
            RandomAccessFile f = open.get(t.from);
            if (f == null) open.put(t.from, f = new RandomAccessFile(t.from, "r"));
            return read(f.getChannel(), b, t.piece.len, t.at) && Arrays.equals(sha(d, b, t.piece.len), t.piece.sha);
        } catch (IOException e) { return false; }                              // then from Steam
    }
    private static boolean read(FileChannel c, byte[] b, int n, long at) throws IOException {
        ByteBuffer r = ByteBuffer.wrap(b, 0, n);
        while (r.hasRemaining()) { int k = c.read(r, at); if (k < 0) return false; at += k; }
        return true;
    }

    /** From one server and, if it does not go well, from the others, with a wait. */
    private static long fetch(Task t, String[] hosts, AtomicInteger server, Web web, Unpack unpack, byte[] in, byte[] b, MessageDigest d, IOException[] failed) throws IOException {
        IOException last = null;
        String path = "/depot/" + t.item.depot + "/chunk/" + hex(t.piece.sha);
        for (int turn = 0; turn < 7; turn++) {
            if (failed(failed)) throw new Stopped();
            if (turn > 1) try { Thread.sleep(500L << Math.min(turn - 2, 3)); } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new Stopped(); }
            int s = server.get();
            try {
                int n = web.get(hosts[Math.floorMod(s, hosts.length)], path, in);
                if (n != t.piece.packed) throw new IOException("a piece of another size");
                byte[] z = decrypt(t.item.key, in, n);
                boolean ok;
                if (z.length > 4 && z[0] == 'P' && z[1] == 'K') { byte[] u = unzip(z, z.length, t.piece.len); ok = u.length == t.piece.len; if (ok) System.arraycopy(u, 0, b, 0, u.length); }
                else ok = unpack.to(z, z.length, b, t.piece.len);
                if (!ok || !Arrays.equals(sha(d, b, t.piece.len), t.piece.sha)) throw new IOException("a damaged piece");
                return n;
            } catch (IOException e) { last = e; server.compareAndSet(s, s + 1); }
        }
        throw last;
    }

    private static BitSet check(List<Task> all, long total, int hands, Progress progress) throws IOException {
        AtomicInteger next = new AtomicInteger(); AtomicLong done = new AtomicLong();
        BitSet good = new BitSet();
        IOException[] failed = {null};
        together(hands, failed, () -> {
            MessageDigest d = digest();
            byte[] b = new byte[MOST];
            for (int k; !failed(failed) && (k = next.getAndIncrement()) < all.size(); ) {
                Task t = all.get(k);
                if (read(t.out, b, t.piece.len, t.piece.at) && Arrays.equals(sha(d, b, t.piece.len), t.piece.sha)) synchronized (good) { good.set(t.n); }
                if (!progress.at(CHECKING, done.addAndGet(t.piece.len), total, 0)) fails(failed, new Stopped());
            }
        });
        return good;
    }
}
