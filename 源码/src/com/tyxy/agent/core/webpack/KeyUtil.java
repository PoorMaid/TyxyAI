package com.tyxy.agent.core.webpack;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.TimeZone;

public class KeyUtil {

    static byte[] tlv(int tag, byte[] c) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(tag);
        int n = c.length;
        if (n < 0x80) {
            o.write(n);
        } else if (n < 0x100) {
            o.write(0x81);
            o.write(n);
        } else if (n < 0x10000) {
            o.write(0x82);
            o.write((n >> 8) & 0xff);
            o.write(n & 0xff);
        } else {
            o.write(0x83);
            o.write((n >> 16) & 0xff);
            o.write((n >> 8) & 0xff);
            o.write(n & 0xff);
        }
        for (int i = 0; i < c.length; i++) o.write(c[i] & 0xff);
        return o.toByteArray();
    }

    static byte[] seq(byte[]... p) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (int i = 0; i < p.length; i++) {
            for (int k = 0; k < p[i].length; k++) o.write(p[i][k] & 0xff);
        }
        return tlv(0x30, o.toByteArray());
    }

    static byte[] set(byte[]... p) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (int i = 0; i < p.length; i++) {
            for (int k = 0; k < p[i].length; k++) o.write(p[i][k] & 0xff);
        }
        return tlv(0x31, o.toByteArray());
    }

    static byte[] oid(String v) {
        String[] p = v.split("\\.");
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(Integer.parseInt(p[0]) * 40 + Integer.parseInt(p[1]));
        for (int i = 2; i < p.length; i++) {
            long x = Long.parseLong(p[i]);
            if (x < 0x80) {
                o.write((int) x);
            } else {
                int sh = 56;
                boolean st = false;
                while (sh >= 0) {
                    int b = (int) ((x >> sh) & 0x7f);
                    if (b != 0 || st || sh == 0) {
                        st = true;
                        o.write(sh == 0 ? b : (b | 0x80));
                    }
                    sh -= 7;
                }
            }
        }
        return tlv(0x06, o.toByteArray());
    }

    static byte[] nul() {
        return new byte[] { 0x05, 0x00 };
    }

    static byte[] bigInt(BigInteger v) {
        return tlv(0x02, v.toByteArray());
    }

    static byte[] utf8(String s) {
        try {
            return tlv(0x0c, s.getBytes("UTF-8"));
        } catch (Throwable t) {
            return tlv(0x0c, s.getBytes());
        }
    }

    static byte[] time(Date d) {
        SimpleDateFormat f = new SimpleDateFormat("yyMMddHHmmss'Z'");
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        try {
            return tlv(0x17, f.format(d).getBytes("UTF-8"));
        } catch (Throwable t) {
            return tlv(0x17, f.format(d).getBytes());
        }
    }

    static byte[] name(String cn) {
        return seq(set(seq(oid("2.5.4.3"), utf8(cn))));
    }

    public static KeyStore fresh(String alias, char[] pass) throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        KeyPair kp = g.generateKeyPair();

        byte[] alg = seq(oid("1.2.840.113549.1.1.11"), nul());
        byte[] issuer = name("XY Studio");
        Date now = new Date();
        Date to = new Date(now.getTime() + 30L * 365 * 24 * 3600 * 1000);
        java.security.interfaces.RSAPublicKey rpk =
                (java.security.interfaces.RSAPublicKey) kp.getPublic();
        byte[] rsaPub = seq(bigInt(rpk.getModulus()), bigInt(rpk.getPublicExponent()));
        byte[] spki = seq(seq(oid("1.2.840.113549.1.1.1"), nul()),
                tlv(0x03, cat(new byte[] { 0x00 }, rsaPub)));
        byte[] serial = bigInt(new BigInteger(64, new java.security.SecureRandom()).abs().add(BigInteger.ONE));

        byte[] tbs = seq(tlv(0xa0, tlv(0x02, new byte[] { 0x02 })),
                serial,
                alg,
                issuer,
                seq(time(new Date(now.getTime() - 24L * 3600 * 1000)), time(to)),
                issuer,
                spki);

        Signature sg = Signature.getInstance("SHA256withRSA");
        sg.initSign(kp.getPrivate());
        sg.update(tbs);
        byte[] sig = sg.sign();
        byte[] certDer = seq(tbs, alg, tlv(0x03, cat(new byte[] { 0x00 }, sig)));

        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        X509Certificate cert = (X509Certificate) cf.generateCertificate(new ByteArrayInputStream(certDer));

        KeyStore ks = emptyStore();
        ks.setKeyEntry(alias, kp.getPrivate(), pass, new Certificate[] { cert });
        return ks;
    }

    public static KeyStore emptyStore() throws Exception {
        String[] ts = { "PKCS12", "BKS", "JKS" };
        Exception last = null;
        for (int i = 0; i < ts.length; i++) {
            try {
                KeyStore ks = KeyStore.getInstance(ts[i]);
                ks.load(null, null);
                return ks;
            } catch (Exception e) {
                last = e;
            }
        }
        throw last;
    }

    public static String firstAlias(java.security.KeyStore ks) {
        if (ks == null) {
            return "";
        }
        try {
            java.util.Enumeration<String> ea = ks.aliases();
            while (ea.hasMoreElements()) {
                String x = ea.nextElement();
                if (x != null && ks.isKeyEntry(x)) {
                    return x;
                }
            }
        } catch (Throwable t) {
        }
        return "";
    }

    public static KeyStore load(byte[] data, char[] pass, String wantAlias) throws Exception {
        if (data == null || data.length == 0) {
            throw new Exception("empty keystore");
        }
        String[] ts = { "PKCS12", "JKS", "BKS" };
        Exception last = null;
        for (int i = 0; i < ts.length; i++) {
            try {
                KeyStore ks = KeyStore.getInstance(ts[i]);
                ks.load(new ByteArrayInputStream(data), pass);
                String first = firstAlias(ks);
                if (wantAlias != null && wantAlias.trim().length() > 0 && first.length() > 0
                        && ks.isKeyEntry(wantAlias.trim())) {
                    return ks;
                }
                if (first.length() > 0) {
                    return ks;
                }
                throw new Exception("keystore 里没有可用密钥");
            } catch (Exception e) {
                last = e;
            }
        }
        throw last != null ? last : new Exception("无法识别签名库");
    }

    static byte[] cat(byte[]... p) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (int i = 0; i < p.length; i++) for (int k = 0; k < p[i].length; k++) o.write(p[i][k] & 0xff);
        return o.toByteArray();
    }

    public static byte[] bytes(KeyStore ks, char[] pass) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        ks.store(o, pass);
        return o.toByteArray();
    }

    public static PrivateKey key(KeyStore ks, String alias, char[] pass) throws Exception {
        return (PrivateKey) ks.getKey(alias, pass);
    }
}
