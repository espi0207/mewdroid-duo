/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.nio.file.*;
import java.util.*;

/** Badges against what steam/fake_steam.py says. arg: the answer that steam_link.sh keeps; after it, broken in every way for some seconds. */
public final class BadgesTest {
    private static int bad;
    private static void is(String what, Object got, Object want) { boolean ok = String.valueOf(want).equals(String.valueOf(got)); if (!ok) bad++; System.out.println((ok ? "good  " : "BAD   ") + what + (ok ? "" : ": " + got + ", not " + want)); }
    public static void main(String[] a) throws Exception {
        byte[] b = Files.readAllBytes(Paths.get(a[0]));
        List<String> none = Collections.emptyList();
        List<Badges.Badge> l = Badges.read(b, 686060, "spanish", none);
        is("all of them", l.size(), 326);
        is("those it has", Badges.got(l), 4);                 // three from before and the one that the test gives
        is("the last one goes first", l.get(0).got && l.get(0).when >= l.get(1).when && l.get(1).when >= l.get(2).when, true);
        is("with its day", l.get(1).when, 1766900000L);
        is("the first that it had", l.get(3).id + " " + l.get(3).name + " " + l.get(3).words, "class_unlock_fighter_ability Rompepatas Completa las cuevas con el luchador.");
        is("then those left, the hidden ones at the end", !l.get(4).got && !l.get(4).hidden && l.get(325).hidden, true);
        is("every picture", l.stream().allMatch(x -> x.picture != null && x.grey != null), true);
        is("every one has words", l.stream().allMatch(x -> !x.name.isEmpty() && !x.words.isEmpty()), true);
        l = Badges.read(b, 686060, Badges.language("xx"), Collections.singletonList("class_unlock_thief_ability"));
        is("one that waits goes first", l.get(0).waiting + " " + l.get(0).id + " " + Badges.got(l), "true class_unlock_thief_ability 5");
        is("in English for the rest", l.get(4).name, "Paw Breaker");
        is("another game's", Badges.read(b, 250900, "english", none), null);
        is("nothing", Badges.read(new byte[0], 686060, "english", none), null);
        Random r = new Random(7);
        int n = 0;
        for (long end = System.currentTimeMillis() + 6000; System.currentTimeMillis() < end; n++) {
            byte[] c = r.nextInt(4) == 0 ? Arrays.copyOf(b, r.nextInt(b.length)) : b.clone();
            for (int i = r.nextInt(6); i >= 0 && c.length > 0; i--) c[r.nextInt(r.nextBoolean() ? c.length : Math.min(400, c.length))] = (byte) r.nextInt();
            Badges.read(c, 686060, "spanish", none);         // whatever it says, it does not fall
        }
        System.out.println("good  " + n + " broken answers");
        System.exit(bad == 0 ? 0 : 1);
    }
}
