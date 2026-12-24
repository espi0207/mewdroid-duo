/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.net.URL;
import java.util.List;
import java.util.Random;
import org.json.JSONException;

/** What GameBanana answers, wrong in every way there is. On a device, with Android's own JSON: see test/mod_library.sh. */
public final class ModLibraryTest {
    static void yes(boolean b, String what) { if (!b) throw new AssertionError(what); }
    static final String MD5 = "0123456789abcdef0123456789abcdef";
    static String file(String name, String av, String an, String md5, String size, int id, int date) {
        return "{\"_idRow\":" + id + ",\"_sFile\":\"" + name + "\",\"_nFilesize\":" + size + ",\"_sAvState\":\"done\",\"_sAvResult\":\"" + av + "\",\"_sAnalysisResult\":\"" + an + "\",\"_sMd5Checksum\":\"" + md5 + "\",\"_tsDateAdded\":" + date + "}";
    }
    static ModLibrary.Offer offer(String files) throws JSONException { return ModLibrary.readOffer("{\"_sDescription\":\"d\",\"_aFiles\":[" + files + "]}"); }
    static String item(String more) { return "{\"_aRecords\":[{\"_idRow\":7,\"_sName\":\"A mod\",\"_sInitialVisibility\":\"show\",\"_aSubmitter\":{\"_sName\":\"Someone\"}" + more + "}]}"; }

    public static void main(String[] a) throws Exception {
        for (String u : new String[] { "https://gamebanana.com/dl/1", "https://files.gamebanana.com/mods/x.zip", "https://FILES.GameBanana.com/x", "https://gamebanana.com:443/x" }) yes(ModLibrary.theirs(new URL(u)), u);
        for (String u : new String[] { "http://gamebanana.com/dl/1", "https://gamebanana.com.evil.org/", "https://evilgamebanana.com/", "https://gamebanana.com@evil.org/", "https://me@gamebanana.com/", "https://gamebanana.com:8443/", "https://evil.org/?gamebanana.com", "file:///sdcard/x", "https://gamebanana.com./x", "https://127.0.0.1/" })
            yes(!ModLibrary.theirs(new URL(u)), "went through: " + u);

        yes(offer(file("a.zip", "clean", "ok", MD5, "100", 5, 9)).fileId == 5, "a good one");
        yes(offer(file("a.zip", "clean", "ok", MD5, "100", 5, 9) + "," + file("b.zip", "clean", "ok", MD5, "100", 6, 10)).fileId == 6, "the newest");
        yes(offer(file("a.zip", "clean", "ok", MD5, "100", 5, 9) + "," + file("b.zip", "infected", "ok", MD5, "100", 6, 10)).fileId == 5, "not the infected one");
        String[] no = { file("a.zip", "infected", "ok", MD5, "100", 5, 9), file("a.zip", "clean", "contains_exe", MD5, "100", 5, 9), file("a.zip", "clean", "ok", "", "100", 5, 9), file("a.zip", "clean", "ok", MD5 + "0", "100", 5, 9),
            file("a.zip", "clean", "ok", MD5, "0", 5, 9), file("a.zip", "clean", "ok", MD5, "-1", 5, 9), file("a.zip", "clean", "ok", MD5, "99999999999", 5, 9), file("a.zip", "clean", "ok", MD5, "100", -5, 9), file("a.exe", "clean", "ok", MD5, "100", 5, 9), "null", "3", "[]", "{}", "" };
        for (String f : no) yes(offer(f).file == null, "offered: " + f);
        for (String w : new String[] { "_bIsTrashed", "_bIsWithheld", "_bIsPrivate" }) yes(ModLibrary.readOffer("{\"" + w + "\":true,\"_aFiles\":[" + file("a.zip", "clean", "ok", MD5, "100", 5, 9) + "]}").file == null, w);

        yes(ModLibrary.read(item("")).size() == 1, "one mod");
        for (String m : new String[] { ",\"_bIsObsolete\":true", ",\"_bHasContentRatings\":true", ",\"_bHasFiles\":false" }) yes(ModLibrary.read(item(m)).isEmpty(), m);
        yes(ModLibrary.read(item("").replace("\"show\"", "\"warn\"")).isEmpty(), "hidden");
        yes(ModLibrary.read(item(",\"_aPreviewMedia\":{\"_aImages\":[{\"_sBaseUrl\":\"https://images.gamebanana.com/i\",\"_sFile220\":\"../../x\"}]}")).get(0).picture == null, "picture path");
        String w = ModLibrary.words("<b>Hi</b>\u202Eevil\u0000\n\n\u200Bthere &amp;lt;", 200);
        yes(w.equals("Hi evil there &lt;"), "words: " + w);
        StringBuilder cats = new StringBuilder(); for (int i = 0; i < 500; i++) cats.append("\uD83D\uDC31");
        String c = ModLibrary.words(cats.toString(), 70); yes(c.codePointCount(0, c.length()) == 70 && !Character.isHighSurrogate(c.charAt(c.length() - 2)), "cut in half");

        Random r = new Random(24); String good = item(",\"_aPreviewMedia\":{\"_aImages\":[{\"_sBaseUrl\":\"https://images.gamebanana.com/i\",\"_sFile220\":\"a.jpg\"}]}"), deal = "{\"_sText\":\"t\",\"_aFiles\":[" + file("a.zip", "clean", "ok", MD5, "100", 5, 9) + "]}";
        String[] bits = { "null", "{", "}", "[", "]", "\"", ",", ":", "-1", "1e999", "true", "\\u0000", "\\uD800", "9223372036854775808" };
        long end = System.nanoTime() + (a.length > 0 ? Long.parseLong(a[0]) : 5) * 1000000000L; int n = 0, read = 0;
        for (; System.nanoTime() < end; n++) {
            StringBuilder s = new StringBuilder(n % 2 == 0 ? good : deal);
            for (int k = 1 + r.nextInt(4); k > 0 && s.length() > 2; k--) { int at = r.nextInt(s.length()); switch (r.nextInt(4)) {
                case 0: s.setCharAt(at, (char) r.nextInt(0x300)); break; case 1: s.delete(at, Math.min(s.length(), at + 1 + r.nextInt(20))); break;
                case 2: s.insert(at, bits[r.nextInt(bits.length)]); break; default: s.setLength(at); } }
            try {
                if (n % 2 == 0) { List<ModLibrary.Item> l = ModLibrary.read(s.toString()); for (ModLibrary.Item x : l) yes(x.id > 0 && !x.name.isEmpty() && x.name.length() <= 141 && x.page.startsWith("https://gamebanana.com/mods/"), "item from " + s); }
                else { ModLibrary.Offer o = ModLibrary.readOffer(s.toString()); yes(o.file == null || o.md5.matches("[0-9a-f]{32}") && o.size > 0 && o.size <= ModLibrary.MAX_FILE && o.fileId > 0, "offer from " + s); }
                read++;
            } catch (JSONException e) { /* said, and the menu shows it */ }
        }
        StringBuilder deep = new StringBuilder("{\"_aRecords\":"); for (int i = 0; i < 200000; i++) deep.append('[');
        try { ModLibrary.read(deep.toString()); yes(false, "deep"); } catch (JSONException e) { /* and not the end of the app */ }
        try { ModLibrary.readOffer(deep.toString()); yes(false, "deep"); } catch (JSONException e) { /* the same */ }
        System.out.println("ModLibraryTest ok: " + n + " broken answers, " + read + " still readable");
    }
}
