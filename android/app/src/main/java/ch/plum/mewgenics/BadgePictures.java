/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * The achievements' pictures, which are Steam's and the game's: none comes with the app. Each one is asked for the first time it is
 * going to be seen, from the same public address as Steam's own pages (it says nothing of the account), and stays in the app's cache.
 */
final class BadgePictures {
    private static final String FROM = "https://cdn.cloudflare.steamstatic.com/steamcommunity/public/images/apps/" + SteamAccount.APP + "/";
    private static final int MOST = 256 << 10;
    private static final ExecutorService work = Executors.newFixedThreadPool(4);
    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static final java.util.Set<String> none = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static volatile long quiet;                                  // no connection: not one wait for each picture

    private BadgePictures() { }

    private static final android.util.LruCache<String, Bitmap> seen = new android.util.LruCache<>(400);     // 64x64 each

    /** Into `v`, if there is one and `v` is still on the screen when its turn comes: a list that has gone does not make the new one wait. */
    static void into(android.widget.ImageView v, String name) {
        Bitmap have = name == null ? null : seen.get(name);
        if (have != null) { v.setImageBitmap(have); return; }
        v.setImageResource(R.drawable.ic_cup);                          // Steam has none of some
        Context a = v.getContext().getApplicationContext();
        ui.post(() -> work.execute(() -> {
            byte[] b = v.isAttachedToWindow() ? bytes(a, name) : null;
            Bitmap m = b == null ? null : BitmapFactory.decodeByteArray(b, 0, b.length);
            if (m == null) return;
            seen.put(name, m);
            ui.post(() -> v.setImageBitmap(m));
        }));
    }
    static void raw(Context c, String name, Consumer<byte[]> to) {
        Context a = c.getApplicationContext();
        work.execute(() -> { byte[] b = bytes(a, name); if (b != null) ui.post(() -> to.accept(b)); });
    }

    private static byte[] bytes(Context c, String name) {
        if (name == null || !name.matches("[0-9a-f]{40}")) return null;
        File dir = new File(c.getCacheDir(), "steam-pictures"), f = new File(dir, name);
        try { if (f.isFile()) return Files.readAllBytes(f.toPath()); } catch (IOException e) { /* again, then */ }
        if (System.currentTimeMillis() < quiet || none.contains(name)) return null;
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(FROM + name + ".jpg").openConnection();
            h.setConnectTimeout(6000);
            h.setReadTimeout(6000);
            h.setInstanceFollowRedirects(false);
            int r = h.getResponseCode();
            if (r == 404) none.add(name);
            if (r != 200) return null;
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            try (InputStream in = h.getInputStream()) {
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0; ) { o.write(b, 0, n); if (o.size() > MOST) return null; }
            }
            byte[] b = o.toByteArray();
            BitmapFactory.Options q = new BitmapFactory.Options();
            q.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(b, 0, b.length, q);
            if (q.outWidth < 1 || q.outWidth > 512 || q.outHeight < 1 || q.outHeight > 512) return null;
            dir.mkdirs();
            File t = new File(dir, name + "." + android.os.Process.myPid() + "." + Thread.currentThread().getId());
            Files.write(t.toPath(), b);
            if (!t.renameTo(f)) t.delete();
            return b;
        } catch (IOException e) { quiet = System.currentTimeMillis() + 15000; return null; }
        finally { if (h != null) h.disconnect(); }
    }
}
