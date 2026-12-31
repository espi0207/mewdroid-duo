/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** How the last games ended, as Android tells it, for the exported log: a crash leaves nothing in runtime.log, and a phone
 *  without memory does not either. */
final class LastExits {
    private LastExits() { }

    static String text(Context c) {
        if (Build.VERSION.SDK_INT < 30) return "";
        StringBuilder sb = new StringBuilder();
        try {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
            int left = 8;
            for (ApplicationExitInfo e : am.getHistoricalProcessExitReasons(null, 0, 0)) {   // all that it keeps, newest first
                if (!e.getProcessName().startsWith(c.getPackageName())) continue;            // WebView's helper, stopped with every menu
                if (left-- == 0) break;
                sb.append("  ").append(f.format(new Date(e.getTimestamp()))).append(e.getProcessName().endsWith(":game") ? " game: " : " menu: ")
                  .append(reason(e.getReason())).append(", status ").append(e.getStatus()).append(", importance ").append(e.getImportance())
                  .append(", ").append(e.getRss() >> 10).append(" MB");
                if (e.getDescription() != null) sb.append(", ").append(e.getDescription());
                if (e.getReason() == ApplicationExitInfo.REASON_CRASH_NATIVE && Build.VERSION.SDK_INT >= 31)
                    try (InputStream in = e.getTraceInputStream()) { if (in != null) sb.append(crash(head(in, 64 << 10))); }
                sb.append('\n');
            }
        } catch (Exception e) { sb.append("  (").append(e).append(")\n"); }
        return sb.length() == 0 ? "" : "Last exits, as Android tells them:\n" + sb;
    }

    private static String reason(int r) {
        switch (r) {
            case ApplicationExitInfo.REASON_EXIT_SELF: return "closed by itself";
            case ApplicationExitInfo.REASON_SIGNALED: return "killed by a signal";
            case ApplicationExitInfo.REASON_LOW_MEMORY: return "the device ran out of memory";
            case ApplicationExitInfo.REASON_CRASH: return "crash (Java)";
            case ApplicationExitInfo.REASON_CRASH_NATIVE: return "crash (native)";
            case ApplicationExitInfo.REASON_ANR: return "did not answer";
            case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: return "used too much";
            case ApplicationExitInfo.REASON_USER_REQUESTED: return "closed by the user";
            default: return "reason " + r;
        }
    }

    private static byte[] head(InputStream in, int most) throws IOException {
        byte[] b = new byte[most];
        int n = 0;
        for (int k; n < most && (k = in.read(b, n, most - n)) > 0; ) n += k;
        return java.util.Arrays.copyOf(b, n);
    }

    /** The signal, its address and the reason for an abort, from the start of Android's crash report (tombstone.proto: 10 is the
     *  signal, with 2 its name, 4 its code and 9 the address; 14 the reason). Whatever does not look like one gives "". */
    static String crash(byte[] b) {
        String signal = "", why = "";
        try {
            int[] p = { 0 };
            while (p[0] < b.length) {
                long key = varint(b, p, b.length);
                int field = (int) (key >>> 3), kind = (int) (key & 7);
                if (kind == 0) { varint(b, p, b.length); continue; }
                if (kind != 2) break;
                int len = length(b, p, b.length), end = p[0] + len;
                if (field == 10) signal = signal(b, p[0], end);
                else if (field == 14) why = ", " + new String(b, p[0], Math.min(len, 300), java.nio.charset.StandardCharsets.UTF_8).replace('\n', ' ');
                else if (field > 14) break;
                p[0] = end;
            }
        } catch (IllegalArgumentException cutShort) { }     // what was read up to there still counts
        return signal + why;
    }

    private static String signal(byte[] b, int at, int end) {
        int[] p = { at };
        String name = "?", code = "";
        String where = "";
        while (p[0] < end) {
            long key = varint(b, p, end);
            int field = (int) (key >>> 3), kind = (int) (key & 7);
            if (kind == 0) { long v = varint(b, p, end); if (field == 9) where = " at 0x" + Long.toHexString(v); }
            else if (kind == 2) {
                int len = length(b, p, end);
                String s = new String(b, p[0], len, java.nio.charset.StandardCharsets.UTF_8);
                if (field == 2) name = s; else if (field == 4) code = " " + s;
                p[0] += len;
            } else break;
        }
        return ", " + name + code + where;
    }

    private static long varint(byte[] b, int[] p, int end) {
        long v = 0;
        for (int s = 0; s < 64; s += 7) {
            if (p[0] >= end) throw new IllegalArgumentException();
            byte x = b[p[0]++];
            v |= (long) (x & 0x7f) << s;
            if (x >= 0) return v;
        }
        throw new IllegalArgumentException();
    }

    private static int length(byte[] b, int[] p, int end) {
        long n = varint(b, p, end);
        if (n < 0 || n > end - p[0]) throw new IllegalArgumentException();
        return (int) n;
    }
}
