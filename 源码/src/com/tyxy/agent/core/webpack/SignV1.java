package com.tyxy.agent.core.webpack;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Base64;

public class SignV1 {

    static byte[] cat(byte[]... parts) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (int i = 0; i < parts.length; i++) {
            for (int k = 0; k < parts[i].length; k++) o.write(parts[i][k] & 0xff);
        }
        return o.toByteArray();
    }

    static byte[] tlv(int tag, byte[] content) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(tag);
        int n = content.length;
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
        byte[] b = content;
        for (int i = 0; i < b.length; i++) o.write(b[i] & 0xff);
        return o.toByteArray();
    }

    static byte[] seq(byte[]... p) {
        return tlv(0x30, cat(p));
    }

    static byte[] set(byte[]... p) {
        return tlv(0x31, cat(p));
    }

    static byte[] octet(byte[] v) {
        return tlv(0x04, v);
    }

    static byte[] nul() {
        return new byte[] { 0x05, 0x00 };
    }

    static byte[] integer(BigInteger v) {
        return tlv(0x02, v.toByteArray());
    }

    static byte[] integer(int v) {
        return tlv(0x02, BigInteger.valueOf(v).toByteArray());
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
        byte[] body = o.toByteArray();
        return tlv(0x06, body);
    }

    static byte[] ctx0(byte[] content) {
        return tlv(0xA0, content);
    }

    static String b64(byte[] v) {
        return Base64.getEncoder().encodeToString(v);
    }

    static byte[] sha256(byte[] v) throws Exception {
        java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
        return md.digest(v);
    }

    public static void sign(ZipBuild z, KeyStore ks, String alias, char[] pass) throws Exception {
        PrivateKey key = (PrivateKey) ks.getKey(alias, pass);
        Certificate[] chain = ks.getCertificateChain(alias);
        if (chain == null) chain = new Certificate[] { ks.getCertificate(alias) };
        X509Certificate cert = (X509Certificate) chain[0];

        StringBuilder mf = new StringBuilder();
        mf.append("Manifest-Version: 1.0\r\nCreated-By: 1.0 (XY)\r\n\r\n");
        StringBuilder sf = new StringBuilder();

        for (int i = 0; i < z.list.size(); i++) {
            ZipBuild.Ent e = z.list.get(i);
            if (e.name.startsWith("META-INF/")) continue;
            if (e.name.endsWith("/")) continue;
            byte[] sec = ("Name: " + e.name + "\r\nSHA-256-Digest: " + b64(sha256(e.data)) + "\r\n\r\n").getBytes("UTF-8");
            mf.append("Name: ").append(e.name).append("\r\n")
                    .append("SHA-256-Digest: ").append(b64(sha256(e.data))).append("\r\n\r\n");
            sf.append("Name: ").append(e.name).append("\r\n")
                    .append("SHA-256-Digest: ").append(b64(sha256(sec))).append("\r\n\r\n");
        }

        byte[] mfBytes = mf.toString().getBytes("UTF-8");

        StringBuilder sh = new StringBuilder();
        sh.append("Signature-Version: 1.0\r\nCreated-By: 1.0 (XY)\r\n")
                .append("SHA-256-Digest-Manifest: ").append(b64(sha256(mfBytes))).append("\r\n\r\n");
        sh.append(sf);
        byte[] sfBytes = sh.toString().getBytes("UTF-8");

        Signature sg = Signature.getInstance("SHA256withRSA");
        sg.initSign(key);
        sg.update(sfBytes);
        byte[] sig = sg.sign();

        byte[] digestAlg = seq(oid("2.16.840.1.101.3.4.2.1"), nul());
        byte[] encAlg = seq(oid("1.2.840.113549.1.1.11"), nul());

        byte[] issuer = cert.getIssuerX500Principal().getEncoded();
        byte[] ser = integer(cert.getSerialNumber());

        byte[] signerInfo = seq(
                integer(1),
                seq(issuer, ser),
                digestAlg,
                encAlg,
                octet(sig));

        byte[] signedData = seq(
                integer(1),
                set(digestAlg),
                seq(oid("1.2.840.113549.1.7.1"), ctx0(octet(sfBytes))),
                tlv(0xA0, cert.getEncoded()),
                set(signerInfo));

        byte[] p7 = seq(oid("1.2.840.113549.1.7.2"), ctx0(signedData));

        z.add("META-INF/MANIFEST.MF", mfBytes);
        z.add("META-INF/CERT.SF", sfBytes);
        z.add("META-INF/CERT.RSA", p7);
    }
}
