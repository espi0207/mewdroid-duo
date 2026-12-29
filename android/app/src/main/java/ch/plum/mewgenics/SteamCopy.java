/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import android.content.Context;
import android.util.Log;

import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/**
 * The player's own copy of the game, with the account they have signed in with: DepotCopy.java does it, and here are its session, its
 * connection and the one that is going on, which does not depend on the screen that started it.
 */
final class SteamCopy {
    static final int OK = 0, NO_NET = 1, SIGN_IN_AGAIN = 2, NOT_OWNED = 3, FAILED = 4, NO_ROOM = 5, STOPPED = 6, CUT = 7;
    private static final String TAG = "MewDroid";

    private SteamCopy() { }

    private static native int open(int app, String account, String token, String device);
    private static native byte[] ask(String method, int what, byte[] ask, int answer, int[] how);
    private static native void close();
    private static native boolean unpack(byte[] in, int n, byte[] out, int len);

    /** The versions this app has been made with, by the number of their list. Another one works, but not all of what the app adds. */
    static String name(DepotCopy.Version v) {
        for (long id : v.depots.values()) { if (id == 9085703319287754794L) return "1.1.21239"; if (id == 7940078909551922100L) return "1.2.21765"; }
        return null;
    }

    static final class Offer { int how; List<DepotCopy.Order> orders; }

    private static byte[] said(byte[] b, int how) throws IOException {
        if (b != null) return b;
        if (how == 5 || how == 15) throw new DepotCopy.Denied(how);             // not a matter of trying again
        throw new IOException(how < 0 ? "Steam does not answer" : "Steam says " + how);
    }

    /** What there is. Blocks. Nothing of the account is changed, nor anything on the device. */
    static synchronized Offer look(Context c) {
        Offer o = new Offer();
        String[] s = SteamAccount.session(c);
        if (s == null) { o.how = SIGN_IN_AGAIN; return o; }
        try {
            System.loadLibrary("SDL3");
            System.loadLibrary("main");
            o.how = open(SteamAccount.APP, s[0], s[1], SteamAccount.device());
            SteamAccount.said(c, o.how == OK ? SteamAccount.OK : o.how == SIGN_IN_AGAIN ? SteamAccount.SIGN_IN_AGAIN : o.how == NOT_OWNED ? SteamAccount.NOT_OWNED : SteamAccount.NO_NET);
            if (o.how != OK) return o;
            try {
                o.orders = DepotCopy.orders(new DepotCopy.Steam() {
                    @Override public byte[] service(String m, byte[] a) throws IOException { int[] h = {-1}; return said(ask(m, 0, a, 0, h), h[0]); }
                    @Override public byte[] message(int w, byte[] a, int r) throws IOException { int[] h = {-1}; return said(ask(null, w, a, r, h), h[0]); }
                }, web(), SteamAccount.APP);
            } finally { close(); }
        } catch (DepotCopy.Denied e) { o.how = NOT_OWNED;
        } catch (IOException | RuntimeException | UnsatisfiedLinkError e) { Log.w(TAG, "steam copy: " + e); o.how = FAILED;
        } finally { Arrays.fill(s, null); }
        return o;
    }

    private static DepotCopy.Web web() {
        Integer port = SteamTls.tried();
        return port == null ? new DepotCopy.Https() : (host, path, b) -> {     // only in a test build: fake_steam.py, never Steam
            try (java.net.Socket s = new java.net.Socket("127.0.0.1", port)) {
                s.setSoTimeout(15000);
                s.getOutputStream().write((host + "\nGET " + path + " HTTP/1.1\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(s.getInputStream(), 1 << 16));
                StringBuilder head = new StringBuilder();
                while (head.indexOf("\r\n\r\n") < 0) head.append((char) in.readUnsignedByte());
                if (!head.toString().contains(" 200 ")) throw new IOException(head.substring(0, head.indexOf("\r")));
                int at = head.indexOf("Content-Length: ") + 16, n = Integer.parseInt(head.substring(at, head.indexOf("\r", at)));
                in.readFully(b, 0, n);
                return n;
            }
        };
    }

    /** The one that is going on, or that has just finished and nobody has seen it yet. */
    static final class Job {
        final long toCome;                                                     // from Steam
        volatile int stage, how = -1;                                          // how: -1 while it goes on
        volatile long done, total = 1, net, need, free, since;
        volatile boolean stop;
        Job(long n) { toCome = n; }
        boolean over() { return how >= 0; }
        /** In MB/s, of what comes from Steam. */
        double speed() { double s = (System.nanoTime() - since) / 1e9; return s < 1 ? 0 : net / 1e6 / s; }
    }
    static volatile Job job;

    static synchronized void bring(Context c, DepotCopy.Order o) {
        if (job != null) return;
        File dir = Launcher.importDir(c);
        Job j = job = new Job(DepotCopy.toDownload(dir, o));
        j.since = System.nanoTime();
        new Thread(() -> {
            int how = OK;
            try {
                DepotCopy.bring(dir, o, web(), SteamCopy::unpack, Math.max(4, Math.min(8, Runtime.getRuntime().availableProcessors())), (stage, done, total, net) -> {
                    synchronized (j) {                                         // from several hands: the last word is not always the furthest
                        if (stage != j.stage) { j.stage = stage; j.done = 0; }
                        if (done > j.done) j.done = done;
                        if (net > j.net) j.net = net;
                        j.total = total;
                    }
                    return !j.stop;
                });
            } catch (DepotCopy.Stopped e) { how = STOPPED;
            } catch (DepotCopy.NoRoom e) { j.need = e.need; j.free = e.free; how = NO_ROOM;
            } catch (IOException | RuntimeException | UnsatisfiedLinkError e) {
                Log.w(TAG, "steam copy: " + e);
                DepotCopy.NoRoom n = DepotCopy.tooSmall(dir, o);               // the disk may have filled up on the way: that is not the network's fault
                if (n != null) { j.need = n.need; j.free = n.free; }
                how = n != null ? NO_ROOM : CUT;
            }
            j.how = how;
        }, "steam-copy").start();
    }
}
