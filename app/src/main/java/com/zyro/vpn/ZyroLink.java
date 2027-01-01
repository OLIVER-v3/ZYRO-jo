package com.zyro.vpn;

import android.util.Base64;

import org.json.JSONObject;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Iterator;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * zyro://c/<base64 JSON> is a plain link. zyro://l/<base64 IV + AES-GCM> is a locked link.
 * The lock hides the server from normal users; the key is inside the APK, so it is not unbreakable.
 */
public final class ZyroLink {
    private ZyroLink() {}

    private static final String PLAIN = "zyro://c/", LOCKED = "zyro://l/";
    private static final int FLAGS = Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP;

    public static String encode(Profile p, boolean lock) throws Exception {
        JSONObject o = p.toJson();
        o.remove("id");
        o.remove("locked");
        for (Iterator<String> keys = o.keys(); keys.hasNext(); ) {
            if ("".equals(o.opt(keys.next()))) keys.remove();
        }
        byte[] data = o.toString().getBytes("UTF-8");
        if (!lock) return PLAIN + Base64.encodeToString(data, FLAGS);

        byte[] iv = new byte[12];
        new SecureRandom().nextBytes(iv);
        byte[] sealed = cipher(Cipher.ENCRYPT_MODE, iv).doFinal(data);
        byte[] out = new byte[iv.length + sealed.length];
        System.arraycopy(iv, 0, out, 0, iv.length);
        System.arraycopy(sealed, 0, out, iv.length, sealed.length);
        return LOCKED + Base64.encodeToString(out, FLAGS);
    }

    public static Profile decode(String link) throws Exception {
        boolean locked = link.startsWith(LOCKED);
        if (!locked && !link.startsWith(PLAIN)) throw new IllegalArgumentException("Unknown link");
        byte[] data = Base64.decode(link.substring(PLAIN.length()).trim(), FLAGS);
        if (locked) {
            byte[] iv = java.util.Arrays.copyOfRange(data, 0, 12);
            data = cipher(Cipher.DECRYPT_MODE, iv).doFinal(data, 12, data.length - 12);
        }
        JSONObject o = new JSONObject(new String(data, "UTF-8"));
        o.remove("id");
        Profile p = Profile.fromJson(o);
        p.locked = locked;
        return p;
    }

    private static Cipher cipher(int mode, byte[] iv) throws Exception {
        byte[] key = MessageDigest.getInstance("SHA-256").digest(BuildConfig.LOCK_KEY.getBytes("UTF-8"));
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        return c;
    }
}
