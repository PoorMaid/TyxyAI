package com.tyxy.agent.core;

import java.util.Random;

public final class Finger {

    static final Random R = new Random();

    public static final String[] MODELS = new String[]{
            "SM-G991B", "SM-S918B", "Pixel 7", "Pixel 8", "23021RAA2Y", "2211133C",
            "RMX3363", "PDEM10", "CPH2451", "M2102J20SG", "V2134A", "PFJM10", "PCHM00"
    };

    public static final String[] ANDROIDS = new String[]{"10", "11", "12", "13", "14"};

    public static final String[] LANGS = new String[]{"zh-CN,zh;q=0.9", "zh-CN,zh;q=0.9,en;q=0.8"};

    static String ua(String model, String and) {
        return "Mozilla/5.0 (Linux; Android " + and + "; " + model + ") AppleWebKit/537.36 (KHTML, like Gecko) Chrome/"
                + (108 + R.nextInt(19)) + ".0.0.0 Mobile Safari/537.36";
    }

    public static String freshUa() {
        String m = MODELS[R.nextInt(MODELS.length)];
        String a = ANDROIDS[R.nextInt(ANDROIDS.length)];
        return ua(m, a);
    }

    public static int freshCores() {
        int[] a = new int[]{4, 6, 8};
        return a[R.nextInt(a.length)];
    }

    public static int freshMem() {
        int[] a = new int[]{2, 4, 4, 6, 8};
        return a[R.nextInt(a.length)];
    }

    public static int freshSeed() {
        return R.nextInt(900000) + 100000;
    }

    public static String pack(String ua, int cores, int mem, int seed) {
        return ua + "||" + cores + "||" + mem + "||" + seed;
    }

    public static String packFresh() {
        return pack(freshUa(), freshCores(), freshMem(), freshSeed());
    }

    public static String uaOf(String pack) {
        if (pack == null || pack.length() == 0) {
            return "";
        }
        int i = pack.indexOf("||");
        return i < 0 ? pack : pack.substring(0, i);
    }

    static int part(String pack, int idx, int def) {
        try {
            String[] ps = pack.split("\\|\\|");
            if (ps.length > idx) {
                return Integer.parseInt(ps[idx].trim());
            }
        } catch (Throwable t) {
        }
        return def;
    }

    public static int coresOf(String pack) {
        return part(pack, 1, 8);
    }

    public static int memOf(String pack) {
        return part(pack, 2, 4);
    }

    public static int seedOf(String pack) {
        return part(pack, 3, 12345);
    }

    public static String js(String pack) {
        int cores = coresOf(pack);
        int mem = memOf(pack);
        int seed = seedOf(pack);
        StringBuilder b = new StringBuilder();
        b.append("(function(){try{");
        b.append("var s=").append(seed).append(";function rnd(){s=(s*9301+49297)%233280;return s/233280;}");
        b.append("var D=Object.defineProperty;");
        b.append("function fix(o,k,v){try{D(o,k,{get:function(){return v;},configurable:true});}catch(e){}}");
        b.append("var N=navigator;");
        b.append("if(N.hardwareConcurrency)fix(N,'hardwareConcurrency',").append(cores).append(");else fix(N,'hardwareConcurrency',").append(cores).append(");");
        b.append("fix(N,'deviceMemory',").append(mem).append(");");
        b.append("fix(N,'webdriver',false);");
        b.append("try{fix(N,'platform','Linux armv8l');}catch(e){}");
        b.append("try{fix(N,'vendor','Google Inc.');}catch(e){}");
        b.append("if(!N.plugins||!N.plugins.length){fix(N,'plugins',[1,2,3,4,5]);}");
        b.append("if(N.connection){try{fix(N.connection,'effectiveType','4g');}catch(e){}}");
        b.append("var c=document.createElement('canvas');c.width=200;c.height=40;var x=c.getContext('2d');");
        b.append("if(x){x.textBaseline='top';x.font='14px Arial';x.fillStyle='#f60';x.fillRect(0,0,200,40);x.fillStyle='#069';x.fillText('tyxy'+").append(seed).append(",2,4);");
        b.append("var op=c.toDataURL;try{c.toDataURL=function(){var d=op.apply(c,arguments);return d.slice(0,d.length-6)+").append(String.format("%06d", seed)).append(";};}catch(e){}}");
        b.append("try{var gp=WebGLRenderingContext.prototype.getParameter;WebGLRenderingContext.prototype.getParameter=function(p){if(p===37445)return 'Qualcomm';if(p===37446)return 'Adreno (TM) 6'+(").append(seed % 5 + 40).append("%10)+'';return gp.apply(this,arguments);};}catch(e){}");
        b.append("try{var ac=window.AudioContext||window.webkitAudioContext;if(ac){var op2=ac.prototype.createOscillator;ac.prototype.createOscillator=function(){var o=op2.apply(this,arguments);try{o.frequency.value=440+(rnd()*3|0);}catch(e){}return o;};}}catch(e){}");
        b.append("}catch(e){}})();");
        return b.toString();
    }

    public static String brief(String pack) {
        String u = uaOf(pack);
        String m = u;
        int a = u.indexOf("Android ");
        int b = u.indexOf(")", a);
        if (a > 0 && b > a) {
            m = u.substring(a + 8, b);
        }
        return m + " · " + coresOf(pack) + " 核 · " + memOf(pack) + "G · 种子 " + seedOf(pack);
    }
}
