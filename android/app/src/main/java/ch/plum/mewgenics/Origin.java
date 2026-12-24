/* MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
 * SPDX-License-Identifier: GPL-3.0-or-later */
package ch.plum.mewgenics;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;

import java.security.MessageDigest;

/** Whether this copy is the one its author published. Anybody may build and share their own, that is what the licence is for;
 *  whoever installs one has the right to know which it is, and where the original lives. It stops nothing. */
final class Origin {
    /** SHA-256 of the certificate the published ones are signed with: public, it is in every one of them. */
    private static final String OURS = "2b1dbc7c6aec9a145b16e0504dde3e0c9415a2575192b6648db4a8cf14ae10e4";
    private Origin() { }

    static boolean ours(Context c) {
        try {
            SigningInfo s = c.getPackageManager().getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES).signingInfo;
            if (s == null || s.hasMultipleSigners()) return false;
            for (Signature x : s.getSigningCertificateHistory()) {
                StringBuilder b = new StringBuilder();
                for (byte v : MessageDigest.getInstance("SHA-256").digest(x.toByteArray())) b.append(Character.forDigit(v >> 4 & 15, 16)).append(Character.forDigit(v & 15, 16));
                if (b.toString().equals(OURS)) return true;
            }
        } catch (PackageManager.NameNotFoundException | java.security.GeneralSecurityException | RuntimeException e) { android.util.Log.w("Origin", e.toString()); }
        return false;
    }
}
