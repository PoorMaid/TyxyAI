package com.tyxy.agent.core;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;

public final class Text {

    public static final int MAX = 400 * 1024;
    public static final int SNIFF = 4096;

    public static final class Res {

        public String text = "";
        public String enc = "";
        public boolean binary;
        public boolean truncated;
        public boolean replaced;

        public boolean ok() {
            return text.length() > 0 && !binary;
        }

        public String brief() {
            if (text.length() == 0) {
                return binary ? "看着是二进制，没有可读文字" : "没读到内容";
            }
            StringBuilder b = new StringBuilder(Size.human(text.length()) + " 字");
            if (enc.length() > 0) {
                b.append(" · ").append(enc);
            }
            if (replaced) {
                b.append(" · 有字符没对上，已用占位符代替");
            }
            if (truncated) {
                b.append(" · 超长只读了前面一截");
            }
            return b.toString();
        }
    }

    public static Res read(byte[] raw) {
        return read(raw, MAX);
    }

    public static Res read(byte[] raw, int max) {
        Res r = new Res();
        if (raw == null || raw.length == 0) {
            return r;
        }
        int lim = max <= 0 ? MAX : max;
        boolean cut = raw.length > lim;
        byte[] b = trim(raw, lim);
        r.truncated = cut;
        int skip = 0;
        String bom = "";
        if (b.length >= 3 && (b[0] & 0xff) == 0xef && (b[1] & 0xff) == 0xbb && (b[2] & 0xff) == 0xbf) {
            skip = 3;
            bom = "UTF-8";
        } else if (b.length >= 2 && (b[0] & 0xff) == 0xff && (b[1] & 0xff) == 0xfe) {
            skip = 2;
            bom = "UTF-16LE";
        } else if (b.length >= 2 && (b[0] & 0xff) == 0xfe && (b[1] & 0xff) == 0xff) {
            skip = 2;
            bom = "UTF-16BE";
        }
        if (skip > 0 && b.length > skip) {
            byte[] c = new byte[b.length - skip];
            System.arraycopy(b, skip, c, 0, c.length);
            b = c;
        }
        if (bom.startsWith("UTF-16")) {
            String w = strict(b, bom);
            if (w != null) {
                r.text = w;
                r.enc = bom;
                return r;
            }
        }
        r.binary = binary(b);
        if (r.binary) {
            return r;
        }
        String t = strict(b, "UTF-8");
        if (t != null) {
            r.text = t;
            r.enc = "UTF-8";
            return r;
        }
        t = strict(b, "GBK");
        if (t != null) {
            r.text = t;
            r.enc = "GBK";
            return r;
        }
        t = loose(b, "UTF-8");
        if (t != null) {
            r.text = t;
            r.enc = "UTF-8";
            r.replaced = true;
            return r;
        }
        return r;
    }

    static byte[] trim(byte[] b, int lim) {
        if (b.length <= lim) {
            return b;
        }
        byte[] c = new byte[lim];
        System.arraycopy(b, 0, c, 0, lim);
        return c;
    }

    public static String decode(byte[] raw) {
        return read(raw).text;
    }

    public static String decode(byte[] raw, int max) {
        return read(raw, max).text;
    }

    public static boolean binary(byte[] b) {
        if (b == null || b.length == 0) {
            return false;
        }
        int n = b.length > SNIFF ? SNIFF : b.length;
        int odd = 0;
        for (int i = 0; i < n; i++) {
            int c = b[i] & 0xff;
            if (c == 0) {
                odd += 4;
                continue;
            }
            if (c < 7) {
                odd += 2;
                continue;
            }
            if (c < 32 && c != 9 && c != 10 && c != 13 && c != 12 && c != 27) {
                odd++;
            }
        }
        return odd * 100 > n * 6;
    }

    public static String strict(byte[] b, String cs) {
        if (b == null || b.length == 0) {
            return "";
        }
        try {
            Charset c = Charset.forName(cs);
            CharsetDecoder d = c.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT);
            return d.decode(ByteBuffer.wrap(b)).toString();
        } catch (CharacterCodingException e) {
            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    public static String loose(byte[] b, String cs) {
        if (b == null || b.length == 0) {
            return "";
        }
        try {
            Charset c = Charset.forName(cs);
            CharsetDecoder d = c.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPLACE)
                    .onUnmappableCharacter(CodingErrorAction.REPLACE);
            return d.decode(ByteBuffer.wrap(b)).toString();
        } catch (Throwable t) {
            return null;
        }
    }
}
