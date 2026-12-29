/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * An account's achievements as Steam tells them (CMsgClientGetUserStatsResponse, kept whole by steam_link.c): each one's name and
 * words in the player's language, its picture's name, and whether the account has it and since when. Nothing of this comes with the
 * app. It only reads bytes, with no Android in it, so that it can be tried on its own (android/test/BadgesTest.java).
 */
final class Badges {
    static final class Badge {
        String id, name, words, picture, grey;   // the pictures: 40 hexadecimal digits, or null
        boolean hidden, got, waiting;            // waiting: given here, and Steam has not been told yet
        long when;                               // seconds; 0 if it is not known
        int stat, bit;
    }

    private Badges() { }

    /** What each language is called in Steam. The rest read English. */
    static String language(String l) {
        switch (l) {
            case "es": return "spanish";
            case "de": return "german";
            case "fr": return "french";
            case "it": return "italian";
            case "pt": return "brazilian";
            case "ru": return "russian";
            case "ja": return "japanese";
            case "ko": return "koreana";
            case "zh": return "schinese";
            default: return "english";
        }
    }

    /** Null if it is not an answer about this game, or is broken. First those the account has, the last one first; then the rest, the hidden ones at the end. */
    static List<Badge> read(byte[] b, int app, String language, Collection<String> waiting) {
        try {
            byte[] schema = null;
            boolean ok = false, right = false;
            Map<Integer, Integer> values = new HashMap<>();
            Map<Integer, long[]> times = new HashMap<>();
            Wire w = new Wire(b, 0, b.length);
            while (w.next()) {
                if (w.field == 1) right = (w.v & 0xffffff) == app;
                else if (w.field == 2) ok = w.v == 1;
                else if (w.field == 4 && w.bytes) schema = java.util.Arrays.copyOfRange(b, w.from, w.to);
                else if (w.field == 5 && w.bytes) {
                    Wire s = new Wire(b, w.from, w.to);
                    int id = -1, v = 0;
                    while (s.next()) if (s.field == 1) id = (int) s.v; else if (s.field == 2) v = (int) s.v;
                    values.put(id, v);
                } else if (w.field == 6 && w.bytes) {
                    Wire s = new Wire(b, w.from, w.to);
                    int id = -1, n = 0;
                    long[] t = new long[32];
                    while (s.next()) {
                        if (s.field == 1) id = (int) s.v;
                        else if (s.field == 2 && !s.bytes) { if (n < 32) t[n++] = s.v & 0xffffffffL; }
                        else if (s.field == 2) for (int i = s.from; i + 4 <= s.to && n < 32; i += 4) t[n++] = number(b, i);
                    }
                    times.put(id, t);
                }
            }
            if (!ok || !right || schema == null) return null;
            List<Badge> all = new ArrayList<>();
            Map<String, Object> game = child(new Tree(schema).read(0), String.valueOf(app));
            for (Map.Entry<String, Object> s : child(game, "stats").entrySet()) {
                if (!s.getKey().matches("\\d{1,6}") || !(s.getValue() instanceof Map)) continue;
                int stat = Integer.parseInt(s.getKey());
                for (Map.Entry<String, Object> x : child(map(s.getValue()), "bits").entrySet()) {
                    if (!x.getKey().matches("\\d|[12]\\d|3[01]") || !(x.getValue() instanceof Map)) continue;
                    Map<String, Object> a = map(x.getValue()), d = child(a, "display");
                    Badge k = new Badge();
                    k.stat = stat;
                    k.bit = Integer.parseInt(x.getKey());
                    k.id = String.valueOf(a.get("name"));
                    k.name = words(d.get("name"), language);
                    if (k.name.isEmpty()) k.name = k.id;
                    k.words = words(d.get("desc"), language);
                    k.hidden = "1".equals(String.valueOf(d.get("hidden")));
                    k.picture = picture(d.get("icon"));
                    k.grey = picture(d.get("icon_gray"));
                    Integer v = values.get(stat);
                    long[] t = times.get(stat);
                    k.got = v != null && (v >>> k.bit & 1) != 0;
                    k.waiting = !k.got && waiting.contains(k.id);
                    k.when = k.got && t != null ? t[k.bit] : 0;
                    all.add(k);
                }
            }
            if (all.isEmpty()) return null;
            all.sort((p, q) -> {
                int i = rank(p) - rank(q);
                if (i == 0) i = Long.compare(q.when, p.when);
                if (i == 0) i = p.stat - q.stat;
                return i == 0 ? p.bit - q.bit : i;
            });
            return all;
        } catch (RuntimeException broken) { return null; }
    }

    private static int rank(Badge b) { return b.waiting ? 0 : b.got ? 1 : b.hidden ? 3 : 2; }
    static int got(List<Badge> all) { int n = 0; for (Badge b : all) if (b.got || b.waiting) n++; return n; }

    private static String words(Object o, String language) {
        if (o instanceof String) return ((String) o).trim();
        if (!(o instanceof Map)) return "";
        Object w = map(o).get(language);
        if (!(w instanceof String) || ((String) w).trim().isEmpty()) w = map(o).get("english");
        return w instanceof String ? ((String) w).trim() : "";
    }
    /** Only the name of a picture of Steam's: it goes into an address and into a file's name. */
    private static String picture(Object o) { return o instanceof String && ((String) o).matches("[0-9a-f]{40}\\.jpg") ? ((String) o).substring(0, 40) : null; }
    @SuppressWarnings("unchecked") private static Map<String, Object> map(Object o) { return (Map<String, Object>) o; }
    private static Map<String, Object> child(Map<String, Object> m, String k) { Object o = m.get(k); return o instanceof Map ? map(o) : new HashMap<>(); }
    private static long number(byte[] b, int i) { return b[i] & 255 | (b[i + 1] & 255) << 8 | (b[i + 2] & 255) << 16 | (b[i + 3] & 255L) << 24; }

    /** Protobuf, one field after another. */
    private static final class Wire {
        private final byte[] b;
        private final int end;
        private int at;
        int field, from, to;
        long v;
        boolean bytes;
        Wire(byte[] b, int from, int to) { this.b = b; at = from; end = to; }
        private long varint() {
            long r = 0;
            for (int k = 0; k < 64; k += 7) {
                if (at >= end) break;
                byte c = b[at++];
                r |= (long) (c & 127) << k;
                if (c >= 0) return r;
            }
            throw new IllegalArgumentException();
        }
        boolean next() {
            if (at >= end) return false;
            long t = varint();
            field = (int) (t >>> 3);
            v = 0;
            bytes = (t & 7) == 2;
            switch ((int) (t & 7)) {
                case 0: v = varint(); return true;
                case 1: from = at; at += 8; if (at > end) break; v = number(b, from) | number(b, from + 4) << 32; return true;
                case 2: long n = varint(); if (n < 0 || n > end - at) break; from = at; to = at += (int) n; return true;
                case 5: from = at; at += 4; if (at > end) break; v = number(b, from); return true;
                default:
            }
            throw new IllegalArgumentException();
        }
    }

    /** Steam's binary KeyValues. */
    private static final class Tree {
        private final byte[] b;
        private int at;
        Tree(byte[] b) { this.b = b; }
        private String text() {
            int s = at;
            while (b[at] != 0) at++;
            return new String(b, s, at++ - s, StandardCharsets.UTF_8);
        }
        Map<String, Object> read(int depth) {
            if (depth > 12) throw new IllegalArgumentException();
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            while (at < b.length) {
                int t = b[at++];
                if (t == 8) return m;
                String k = text();
                if (t == 0) m.put(k, read(depth + 1));
                else if (t == 1) m.put(k, text());
                else if (t == 2) { m.put(k, (int) number(b, at)); at += 4; }
                else if (t == 3 || t == 4 || t == 6) at += 4;
                else if (t == 7 || t == 10) at += 8;
                else throw new IllegalArgumentException();
                if (at > b.length) throw new IllegalArgumentException();
            }
            if (depth > 0) throw new IllegalArgumentException();
            return m;
        }
    }
}
