package com.namulabs.playnow.p2p;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Built-in VPN (P2P tunnel) — connection code and crypto. Same rules as PlayNow for Windows (src/P2p/P2pCrypto.cs):
 *  code = 15 random bytes as base32 (24 letters, shown as 6 groups of 4); room and keys are HMAC-SHA256 of it.
 *  Signalling text is sealed with AES-256-GCM: nonce 12 + ciphertext + tag 16, base64url.
 * Plain Java only (no Android APIs) so it can also be tested on a desktop JVM.
 */
public final class P2pCode {
    private P2pCode() {}
    private static final String ALPHA = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final SecureRandom RNG = new SecureRandom();

    public static byte[] rand(int n) { byte[] b = new byte[n]; RNG.nextBytes(b); return b; }

    /** Typed code → 15 bytes, or null. Spaces / dashes ignored, 0→O 1→I 8→B. */
    public static byte[] parse(String code) {
        if (code == null) return null;
        StringBuilder s = new StringBuilder();
        for (char ch : code.toUpperCase(java.util.Locale.ROOT).toCharArray()) {
            char c = ch == '0' ? 'O' : ch == '1' ? 'I' : ch == '8' ? 'B' : ch;
            if (ALPHA.indexOf(c) >= 0) s.append(c);
            else if (Character.isLetterOrDigit(c)) return null;
        }
        if (s.length() != 24) return null;
        byte[] out = new byte[15]; int n = 0, buf = 0, bits = 0;
        for (int i = 0; i < s.length(); i++) {
            buf = (buf << 5) | ALPHA.indexOf(s.charAt(i)); bits += 5;
            if (bits >= 8) { if (n >= 15) return null; out[n++] = (byte) (buf >> (bits - 8)); bits -= 8; }
        }
        return n == 15 ? out : null;
    }
    public static String format(byte[] b) {
        StringBuilder sb = new StringBuilder(); int buf = 0, bits = 0;
        for (byte x : b) { buf = (buf << 8) | (x & 0xFF); bits += 8; while (bits >= 5) { sb.append(ALPHA.charAt((buf >> (bits - 5)) & 31)); bits -= 5; } }
        if (bits > 0) sb.append(ALPHA.charAt((buf << (5 - bits)) & 31));
        StringBuilder o = new StringBuilder();
        for (int i = 0; i < sb.length(); i++) { if (i > 0 && i % 4 == 0) o.append('-'); o.append(sb.charAt(i)); }
        return o.toString();
    }
    public static String normalize(String code) { byte[] b = parse(code); return b == null ? null : format(b); }

    public static byte[] hmac(byte[] key, byte[]... parts) {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(key, "HmacSHA256"));
            for (byte[] p : parts) m.update(p);
            return m.doFinal();
        } catch (Exception e) { throw new RuntimeException(e); }
    }
    private static byte[] u(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    public static String topic(byte[] secret) { return "namu/pn/" + b64(Arrays.copyOf(hmac(secret, u("playnow-p2p room")), 16)); }
    public static byte[] sealKey(byte[] secret) { return hmac(secret, u("playnow-p2p seal")); }
    public static byte[] sessionKey(byte[] sealKey, byte[] offerNonce, byte[] answerNonce) { return hmac(sealKey, u("pn-tun"), offerNonce, answerNonce); }

    private static final char[] B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_".toCharArray();
    public static String b64(byte[] b) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        for (; i + 2 < b.length; i += 3) {
            int v = ((b[i] & 0xFF) << 16) | ((b[i + 1] & 0xFF) << 8) | (b[i + 2] & 0xFF);
            sb.append(B64[v >> 18]).append(B64[(v >> 12) & 63]).append(B64[(v >> 6) & 63]).append(B64[v & 63]);
        }
        if (b.length - i == 1) { int v = (b[i] & 0xFF) << 16; sb.append(B64[v >> 18]).append(B64[(v >> 12) & 63]); }
        else if (b.length - i == 2) { int v = ((b[i] & 0xFF) << 16) | ((b[i + 1] & 0xFF) << 8); sb.append(B64[v >> 18]).append(B64[(v >> 12) & 63]).append(B64[(v >> 6) & 63]); }
        return sb.toString();
    }
    public static byte[] unb64(String s) {
        int[] rev = new int[128]; Arrays.fill(rev, -1);
        for (int i = 0; i < 64; i++) rev[B64[i]] = i;
        rev['+'] = 62; rev['/'] = 63;
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        int buf = 0, bits = 0;
        for (char c : s.toCharArray()) {
            if (c == '=') break;
            if (c >= 128 || rev[c] < 0) throw new IllegalArgumentException("b64");
            buf = (buf << 6) | rev[c]; bits += 6;
            if (bits >= 8) { o.write((buf >> (bits - 8)) & 0xFF); bits -= 8; }
        }
        return o.toByteArray();
    }

    public static String seal(byte[] key, String text) {
        try {
            byte[] nonce = rand(12), pt = u(text);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
            byte[] ct = c.doFinal(pt);
            byte[] all = new byte[12 + ct.length];
            System.arraycopy(nonce, 0, all, 0, 12); System.arraycopy(ct, 0, all, 12, ct.length);
            return b64(all);
        } catch (Exception e) { throw new RuntimeException(e); }
    }
    /** Open a sealed text, or null (other key / broken). */
    public static String open(byte[] key, String sealed) {
        try {
            byte[] b = unb64(sealed);
            if (b.length < 28) return null;
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, b, 0, 12));
            return new String(c.doFinal(b, 12, b.length - 12), StandardCharsets.UTF_8);
        } catch (Exception e) { return null; }
    }
}
