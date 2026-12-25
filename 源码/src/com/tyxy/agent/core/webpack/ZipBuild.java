package com.tyxy.agent.core.webpack;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

public class ZipBuild {

    public static class Ent {
        public String name;
        public byte[] data;
        public boolean store;
        public int align;
        public int crc;
        public int csize;
        public int usize;
        public int method;
        public long off;
        public int pad;
    }

    ArrayList<Ent> list = new ArrayList<Ent>();

    public Ent add(String name, byte[] data) {
        return add(name, data, false, 0);
    }

    public Ent add(String name, byte[] data, boolean store, int align) {
        Ent e = new Ent();
        e.name = name;
        e.data = data;
        e.store = store;
        e.align = align;
        e.usize = data.length;
        CRC32 c = new CRC32();
        c.update(data, 0, data.length);
        e.crc = (int) c.getValue();
        list.add(e);
        return e;
    }

    static void w16(ByteArrayOutputStream o, int v) {
        o.write(v & 0xff);
        o.write((v >> 8) & 0xff);
    }

    static void w32(ByteArrayOutputStream o, int v) {
        o.write(v & 0xff);
        o.write((v >> 8) & 0xff);
        o.write((v >> 16) & 0xff);
        o.write((v >> 24) & 0xff);
    }

    public byte[] build() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i = 0; i < list.size(); i++) {
            Ent e = list.get(i);
            byte[] name = Axml.utf8(e.name);
            if (e.store) {
                e.method = 0;
                e.csize = e.data.length;
            } else {
                byte[] cb = deflate(e.data);
                if (cb.length < e.data.length) {
                    e.data = cb;
                    e.method = 8;
                    e.csize = cb.length;
                } else {
                    e.method = 0;
                    e.csize = e.data.length;
                }
            }
            long cur = out.size();
            int pad = 0;
            if (e.align > 1) {
                pad = 0;
                while (true) {
                    long at = cur + 30 + name.length + pad + 4;
                    if (at % e.align == 0 && pad >= 0) break;
                    pad++;
                }
                if (pad < 0) pad = 0;
            }
            e.pad = pad;
            e.off = out.size();
            w32(out, 0x04034b50);
            w16(out, 20);
            w16(out, 0x0800);
            w16(out, e.method);
            w16(out, 0);
            w16(out, 0x21);
            w32(out, e.crc);
            w32(out, e.csize);
            w32(out, e.usize);
            w16(out, name.length);
            w16(out, pad + 4);
            out.write(name, 0, name.length);
            w16(out, 0x0000);
            w16(out, pad);
            for (int k = 0; k < pad; k++) out.write(0);
            byte[] d = e.data;
            out.write(d, 0, d.length);
        }
        long cdStart = out.size();
        for (int i = 0; i < list.size(); i++) {
            Ent e = list.get(i);
            byte[] name = Axml.utf8(e.name);
            w32(out, 0x02014b50);
            w16(out, 20);
            w16(out, 20);
            w16(out, 0x0800);
            w16(out, e.method);
            w16(out, 0);
            w16(out, 0x21);
            w32(out, e.crc);
            w32(out, e.csize);
            w32(out, e.usize);
            w16(out, name.length);
            w16(out, 0);
            w16(out, 0);
            w16(out, 0);
            w16(out, 0);
            w32(out, 0);
            w32(out, (int) e.off);
            out.write(name, 0, name.length);
        }
        long cdSize = out.size() - cdStart;
        w32(out, 0x06054b50);
        w16(out, 0);
        w16(out, 0);
        w16(out, list.size());
        w16(out, list.size());
        w32(out, (int) cdSize);
        w32(out, (int) cdStart);
        w16(out, 0);
        return out.toByteArray();
    }

    static byte[] deflate(byte[] d) {
        Deflater df = new Deflater(9, true);
        df.setInput(d);
        df.finish();
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        while (!df.finished()) {
            int n = df.deflate(buf);
            if (n > 0) o.write(buf, 0, n);
        }
        df.end();
        return o.toByteArray();
    }
}
