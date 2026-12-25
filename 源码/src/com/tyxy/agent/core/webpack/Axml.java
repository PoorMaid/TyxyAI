package com.tyxy.agent.core.webpack;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashMap;

public class Axml {

    static final int T_STRING = 0x03;
    static final int T_REF = 0x01;
    static final int T_INT = 0x10;
    static final int T_BOOL = 0x12;

    ArrayList<String> strings = new ArrayList<String>();
    HashMap<String, Integer> map = new HashMap<String, Integer>();
    HashMap<Integer, Integer> resIds = new HashMap<Integer, Integer>();
    ByteArrayOutputStream body = new ByteArrayOutputStream();

    int s(String v) {
        Integer i = map.get(v);
        if (i != null) return i.intValue();
        int k = strings.size();
        strings.add(v);
        map.put(v, Integer.valueOf(k));
        return k;
    }

    int an(String name, int res) {
        int i = s(name);
        resIds.put(Integer.valueOf(i), Integer.valueOf(res));
        return i;
    }

    static int id(String n) {
        if (n.equals("theme")) return 0x01010000;
        if (n.equals("label")) return 0x01010001;
        if (n.equals("icon")) return 0x01010002;
        if (n.equals("name")) return 0x01010003;
        if (n.equals("exported")) return 0x01010010;
        if (n.equals("allowBackup")) return 0x01010280;
        if (n.equals("versionCode")) return 0x0101021b;
        if (n.equals("versionName")) return 0x0101021c;
        if (n.equals("minSdkVersion")) return 0x0101020c;
        if (n.equals("targetSdkVersion")) return 0x01010270;
        if (n.equals("screenOrientation")) return 0x0101001e;
        if (n.equals("configChanges")) return 0x0101001f;
        if (n.equals("hardwareAccelerated")) return 0x010102d3;
        return 0;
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

    static void chunkHead(ByteArrayOutputStream o, int type, int headSize, int size) {
        w16(o, type);
        w16(o, headSize);
        w32(o, size);
    }

    void ns(String prefix, String uri) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        chunkHead(o, 0x0100, 16, 24);
        w32(o, 0xffffffff);
        w32(o, 0xffffffff);
        w32(o, s(prefix));
        w32(o, s(uri));
        byte[] b = o.toByteArray();
        body.write(b, 0, b.length);
    }

    void ens(String prefix, String uri) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        chunkHead(o, 0x0101, 16, 24);
        w32(o, 0xffffffff);
        w32(o, 0xffffffff);
        w32(o, s(prefix));
        w32(o, s(uri));
        byte[] b = o.toByteArray();
        body.write(b, 0, b.length);
    }

    class E {
        int name;
        ArrayList<int[]> at = new ArrayList<int[]>();
        ArrayList<byte[]> raw = new ArrayList<byte[]>();
    }

    E start(String name) {
        E e = new E();
        e.name = s(name);
        return e;
    }

    void add(E e, String nsUri, String name, int type, int data, String strVal) {
        int nsi = nsUri == null ? -1 : s(nsUri);
        int ni = an(name, id(name));
        int rawIdx = -1;
        if (strVal != null && type == T_STRING) rawIdx = s(strVal);
        e.at.add(new int[] { nsi, ni, rawIdx, type, data });
    }

    void aStr(E e, String nsUri, String name, String v) {
        int idx = s(v);
        add(e, nsUri, name, T_STRING, idx, v);
    }

    void aInt(E e, String nsUri, String name, int v) {
        add(e, nsUri, name, T_INT, v, null);
    }

    void aIntR(E e, String nsUri, String name, int v, String raw) {
        int nsi = nsUri == null ? -1 : s(nsUri);
        int ni = an(name, id(name));
        e.at.add(new int[] { nsi, ni, s(raw), T_INT, v });
    }

    void aBool(E e, String nsUri, String name, boolean v) {
        add(e, nsUri, name, T_BOOL, v ? 1 : 0, null);
    }

    void aRef(E e, String nsUri, String name, int v) {
        add(e, nsUri, name, T_REF, v, null);
    }

    void open(E e) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int ac = e.at.size();
        chunkHead(o, 0x0102, 16, 16 + 20 + ac * 20);
        w32(o, 0xffffffff);
        w32(o, 0xffffffff);
        w32(o, 0xffffffff);
        w32(o, e.name);
        w16(o, 20);
        w16(o, 20);
        w16(o, ac);
        w16(o, 0);
        w16(o, 0);
        w16(o, 0);
        for (int k = 0; k < ac; k++) {
            int[] a = e.at.get(k);
            w32(o, a[0]);
            w32(o, a[1]);
            w32(o, a[2]);
            w16(o, 8);
            o.write(0);
            o.write(a[3]);
            w32(o, a[4]);
        }
        byte[] b = o.toByteArray();
        body.write(b, 0, b.length);
    }

    void close(E e) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        chunkHead(o, 0x0103, 16, 24);
        w32(o, 0xffffffff);
        w32(o, 0xffffffff);
        w32(o, 0xffffffff);
        w32(o, e.name);
        byte[] b = o.toByteArray();
        body.write(b, 0, b.length);
    }

    byte[] pool() {
        int n = strings.size();
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        int[] offs = new int[n];
        for (int i = 0; i < n; i++) {
            offs[i] = data.size();
            String v = strings.get(i);
            byte[] u = utf8(v);
            int ul = u.length;
            int cl = v.length();
            if (cl > 0x7f) {
                data.write((cl >> 8) | 0x80);
                data.write(cl & 0xff);
            } else {
                data.write(cl);
            }
            if (ul > 0x7f) {
                data.write((ul >> 8) | 0x80);
                data.write(ul & 0xff);
            } else {
                data.write(ul);
            }
            data.write(u, 0, u.length);
            data.write(0);
        }
        while (data.size() % 4 != 0) data.write(0);
        int stringsStart = 28 + n * 4;
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        chunkHead(o, 0x0001, 28, stringsStart + data.size());
        w32(o, n);
        w32(o, 0);
        w32(o, 0x100);
        w32(o, stringsStart);
        w32(o, 0);
        for (int i = 0; i < n; i++) w32(o, offs[i]);
        byte[] d = data.toByteArray();
        o.write(d, 0, d.length);
        return o.toByteArray();
    }

    static byte[] utf8(String v) {
        try {
            return v.getBytes("UTF-8");
        } catch (Throwable t) {
            return v.getBytes();
        }
    }

    byte[] resMap() {
        int n = strings.size();
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        chunkHead(o, 0x0180, 8, 8 + n * 4);
        for (int i = 0; i < n; i++) {
            Integer r = resIds.get(Integer.valueOf(i));
            w32(o, r == null ? 0 : r.intValue());
        }
        return o.toByteArray();
    }

    byte[] build() {
        byte[] p = pool();
        byte[] r = resMap();
        byte[] b = body.toByteArray();
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        chunkHead(o, 0x0003, 8, 8 + p.length + r.length + b.length);
        o.write(p, 0, p.length);
        o.write(r, 0, r.length);
        o.write(b, 0, b.length);
        return o.toByteArray();
    }
}
