/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import java.util.regex.Pattern;

/**
 * People attach the log to an issue, in public. What says who or where they are goes out of it here, on the way out: the exported file
 * and the clipboard. Android writes some of it by itself: a connection that fails names the device's own address, and a file that
 * fails, its folder.
 */
final class LogClean {
    private LogClean() { }

    /** Folders outside the app's own, to the end of the name: names may have spaces, and Android puts ": " after them. */
    private static final Pattern FILE = Pattern.compile("(?:/storage/(?:emulated/\\d+|self/primary|[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4})|/sdcard|/data/media/\\d+|/mnt/media_rw/[^/\\s]+)/"
            + "(?!Android/(?:data|obb)/(?:io\\.github\\.espi0207\\.mewdroidduo|ch\\.plum\\.mewgenics))(?:(?!: )[^\\n\"'<>|])+");
    private static final Pattern CONTENT = Pattern.compile("content://[^\\s\"'<>,)]+");
    private static final Pattern MAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)*\\.[A-Za-z]{2,}");
    /** A Steam account's number. The game's folder has one too, always the same, which is nobody's. */
    private static final Pattern STEAM_ID = Pattern.compile("(?<!\\d)(?!76561197960265729)7656119\\d{10}(?!\\d)|\\[?U:1:\\d+]?");
    /** Steam's servers have the city in the name. */
    private static final Pattern SERVER = Pattern.compile("[\\w.-]+\\.(steamserver\\.net|steamcontent\\.com)");
    private static final String BYTE = "(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)";
    private static final Pattern IP4 = Pattern.compile("(?<![\\w.])(?!127\\.0\\.0\\.1(?!\\d))" + BYTE + "(?:\\." + BYTE + "){3}(?![\\w]|\\.\\d)");
    /** Also a network card's address. Not a time of day (two colons), nor C++ names. */
    private static final Pattern IP6 = Pattern.compile("(?<![\\w:.])(?=[0-9A-Fa-f:]*\\d)(?:(?:[0-9A-Fa-f]{1,4}:){4,7}[0-9A-Fa-f]{1,4}|(?:[0-9A-Fa-f]{1,4}:){1,6}(?::[0-9A-Fa-f]{1,4}){1,6})(?![\\w:])(?:%\\w+)?");

    /** Android's regular expressions are not the desktop's (it refuses UNICODE_CHARACTER_CLASS): LogCleanTest has to pass on a device too.
     *  @param names the device's and the account's, when they are known; null or too short to be one is left alone */
    static String of(String s, String... names) {
        for (String n : names) if (n != null && n.trim().length() > 2) s = Pattern.compile("(?<![\\p{L}\\p{N}_])" + Pattern.quote(n.trim()) + "(?![\\p{L}\\p{N}_])").matcher(s).replaceAll("(name)");
        s = FILE.matcher(s).replaceAll("(file)");
        s = CONTENT.matcher(s).replaceAll("content://(file)");
        s = MAIL.matcher(s).replaceAll("(mail)");
        s = STEAM_ID.matcher(s).replaceAll("(account)");
        s = SERVER.matcher(s).replaceAll("(server).$1");
        s = IP4.matcher(s).replaceAll("(address)");
        return IP6.matcher(s).replaceAll("(address)");
    }
}
