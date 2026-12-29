package ch.plum.mewgenics;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * TLS client sockets for the native Steam Cloud code (android_steam_jni.c).
 *
 * The Steam CM session and the Web API / S3 calls run over TLS. The native
 * code has no TLS stack of its own on Android, so the connection is a platform
 * SSLSocket: system trust store and hostname verification come for free.
 *
 * Handles are ints into this static table; opens/writes/reads are serialized
 * because the native side uses one network session at a time anyway.
 */
public final class SteamTls {
    private static final class Conn {
        java.net.Socket socket;
        InputStream in;
        OutputStream out;
    }

    private static final ArrayList<Conn> conns = new ArrayList<>();
    private static String lastError = "";

    private SteamTls() {}

    /** The port of the fake Steam: files/steam-fake, in a test build, outside or (where adb cannot write there) inside. With it, the real one is never spoken to. */
    private static Integer tryOut;
    static void tryOut(android.content.Context a) {
        if (!BuildConfig.DEBUG) return;
        tryOut = null;
        for (java.io.File d : new java.io.File[] { a.getExternalFilesDir(null), a.getFilesDir() })
            try { if (tryOut == null) tryOut = Integer.valueOf(new String(java.nio.file.Files.readAllBytes(new java.io.File(d, "steam-fake").toPath())).trim()); }
            catch (java.io.IOException | RuntimeException none) { /* not there */ }
    }

    /** That port, or null: the real one. */
    static Integer tried() { return BuildConfig.DEBUG ? tryOut : null; }

    public static synchronized int open(String host, int port, int timeoutMs) {
        lastError = "";
        try {
            if (BuildConfig.DEBUG && tryOut != null) {               // only in a test build: android/test/steam/fake_steam.py, never Steam
                Conn c = new Conn();
                c.socket = new java.net.Socket();
                c.socket.setSoTimeout(timeoutMs);
                c.socket.connect(new InetSocketAddress("127.0.0.1", tryOut), timeoutMs);
                c.in = c.socket.getInputStream();
                c.out = c.socket.getOutputStream();
                c.out.write((host + "\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                conns.add(c);
                return conns.size() - 1;
            }
            SSLSocketFactory f = SSLContext.getDefault().getSocketFactory();
            SSLSocket s = (SSLSocket) f.createSocket();
            s.setTcpNoDelay(true);
            s.setSoTimeout(timeoutMs);
            SSLParameters p = s.getSSLParameters();
            p.setEndpointIdentificationAlgorithm("HTTPS");
            s.setSSLParameters(p);
            s.connect(new InetSocketAddress(host, port), timeoutMs);
            s.startHandshake();
            Conn c = new Conn();
            c.socket = s;
            c.in = s.getInputStream();
            c.out = s.getOutputStream();
            conns.add(c);
            return conns.size() - 1;
        } catch (Throwable t) {
            lastError = String.valueOf(t);
            return -1;
        }
    }

    public static synchronized int write(int handle, byte[] buf, int off, int len) {
        lastError = "";
        try {
            if (handle < 0 || handle >= conns.size() || conns.get(handle) == null) {
                lastError = "bad handle";
                return -1;
            }
            conns.get(handle).out.write(buf, off, len);
            return len;
        } catch (Throwable t) {
            lastError = String.valueOf(t);
            return -1;
        }
    }

    /** Returns bytes read, 0 at EOF, -1 on error/timeout. */
    public static synchronized int read(int handle, byte[] buf, int len) {
        lastError = "";
        try {
            if (handle < 0 || handle >= conns.size() || conns.get(handle) == null) {
                lastError = "bad handle";
                return -1;
            }
            return conns.get(handle).in.read(buf, 0, len);
        } catch (Throwable t) {
            lastError = String.valueOf(t);
            return -1;
        }
    }

    public static synchronized void close(int handle) {
        if (handle < 0 || handle >= conns.size()) return;
        Conn c = conns.get(handle);
        conns.set(handle, null);
        if (c != null) {
            try {
                c.socket.close();
            } catch (Throwable ignored) {
            }
        }
    }

    public static synchronized String lastError() {
        return lastError;
    }
}
