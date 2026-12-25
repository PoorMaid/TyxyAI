package com.tyxy.agent.core;

import java.util.Random;

public final class Persona {

    public static final String[] MODELS = new String[]{
            "SM-G991B|12|120|360|800|3.0|8|8",
            "SM-S918B|13|121|384|854|2.8125|8|8",
            "Pixel 7|13|121|412|915|2.625|8|8",
            "Pixel 6a|13|120|412|892|2.625|8|6",
            "2201117TG|12|118|393|873|2.75|8|6",
            "RMX3363|11|116|412|915|2.625|8|8",
            "CPH2451|13|120|412|919|2.625|8|8",
            "V2134A|11|115|393|851|2.75|8|8",
            "M2102J20SG|12|119|393|873|2.75|6|6",
            "PCHM00|9|110|360|780|3.0|8|4",
            "23021RAA2Y|13|121|393|873|2.75|8|8",
            "PFJM10|14|124|412|919|2.625|8|12",
            "M2012K11AC|12|119|393|851|2.75|8|8",
            "PDEM10|13|120|412|919|2.625|8|12"
    };

    public static final String[] DESKS = new String[]{
            "Windows NT 10.0; Win64; x64|Windows|120|1920|1080|1.0|8|8|Win32|15.0.0",
            "Windows NT 10.0; Win64; x64|Windows|121|2560|1440|1.0|12|16|Win32|15.0.0",
            "Windows NT 10.0; Win64; x64|Windows|122|1920|1080|1.25|16|16|Win32|15.0.0",
            "Windows NT 10.0; Win64; x64|Windows|119|1366|768|1.0|4|8|Win32|10.0.0",
            "Macintosh; Intel Mac OS X 10_15_7|macOS|120|2560|1440|2.0|8|8|MacIntel|14.5.0",
            "Macintosh; Intel Mac OS X 10_15_7|macOS|121|2880|1800|2.0|10|16|MacIntel|14.6.0",
            "X11; Linux x86_64|Linux|120|1920|1080|1.0|8|8|Linux x86_64|6.5.0"
    };

    public final long seed;
    public final boolean desk;
    public final String model;
    public final String android;
    public final int chrome;
    public final String ua;
    public final int sw;
    public final int sh;
    public final float dpr;
    public final int cores;
    public final int mem;
    public final int cs;
    public final int gs;
    public final int as;
    public final String gpu;
    public final String plat;
    public final String uap;
    public final String uapv;
    public final int touch;
    public final boolean mobile;

    Persona(long seed, boolean desk) {
        this.seed = seed;
        this.desk = desk;
        Random r = new Random(seed);
        if (desk) {
            String[] row = DESKS[r.nextInt(DESKS.length)].split("\\|");
            this.model = "";
            this.android = row[0];
            this.uap = row[1];
            this.chrome = Integer.parseInt(row[2]);
            this.sw = Integer.parseInt(row[3]);
            this.sh = Integer.parseInt(row[4]);
            this.dpr = Float.parseFloat(row[5]);
            this.cores = Integer.parseInt(row[6]);
            this.mem = Integer.parseInt(row[7]);
            this.plat = row[8];
            this.uapv = row[9];
            this.touch = 0;
            this.mobile = false;
            this.ua = "Mozilla/5.0 (" + row[0] + ") AppleWebKit/537.36 (KHTML, like Gecko) Chrome/"
                    + chrome + ".0.0.0 Safari/537.36";
            this.gpu = DeskGpu.of(r.nextInt(DeskGpu.POOL.length));
        } else {
            String[] row = MODELS[r.nextInt(MODELS.length)].split("\\|");
            this.model = row[0];
            this.android = row[1];
            this.uap = "Android";
            this.uapv = row[1] + ".0.0";
            this.chrome = Integer.parseInt(row[2]);
            this.sw = Integer.parseInt(row[3]);
            this.sh = Integer.parseInt(row[4]);
            this.dpr = Float.parseFloat(row[5]);
            this.cores = Integer.parseInt(row[6]);
            this.mem = Integer.parseInt(row[7]);
            this.plat = "Linux armv8l";
            this.touch = 5;
            this.mobile = true;
            this.ua = "Mozilla/5.0 (Linux; Android " + android + "; " + model + ") AppleWebKit/537.36 (KHTML, like Gecko) Chrome/"
                    + chrome + ".0.0.0 Mobile Safari/537.36";
            this.gpu = Gpu.of(r.nextInt(Gpu.POOL.length));
        }
        this.cs = r.nextInt(900000) + 100000;
        this.gs = r.nextInt(900000) + 100000;
        this.as = r.nextInt(900000) + 100000;
    }

    Persona(org.json.JSONObject o) {
        this.seed = o.optLong("seed", 20240101L);
        this.desk = o.optBoolean("desk", false);
        this.model = o.optString("model", "");
        this.android = o.optString("android", this.desk ? "10" : "12");
        this.chrome = o.optInt("chrome", 120);
        this.uap = o.optString("uap", this.desk ? "Windows" : "Android");
        this.uapv = o.optString("uapv", this.desk ? "15.0.0" : this.android + ".0.0");
        this.sw = o.optInt("sw", this.desk ? 1920 : 393);
        this.sh = o.optInt("sh", this.desk ? 1080 : 873);
        this.dpr = (float) o.optDouble("dpr", this.desk ? 1.0 : 2.75);
        this.cores = o.optInt("cores", 8);
        this.mem = o.optInt("mem", 8);
        this.plat = o.optString("plat", this.desk ? "Win32" : "Linux armv8l");
        this.touch = o.optInt("touch", this.desk ? 0 : 5);
        this.mobile = o.optBoolean("mobile", !this.desk);
        this.cs = o.optInt("cs", 123456);
        this.gs = o.optInt("gs", 234567);
        this.as = o.optInt("as", 345678);
        String ua0 = o.optString("ua", "");
        if (ua0.length() == 0) {
            ua0 = this.desk
                    ? "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/" + this.chrome + ".0.0.0 Safari/537.36"
                    : "Mozilla/5.0 (Linux; Android " + this.android + "; " + this.model + ") AppleWebKit/537.36 (KHTML, like Gecko) Chrome/" + this.chrome + ".0.0.0 Mobile Safari/537.36";
        }
        this.ua = ua0;
        String gp = o.optString("gpu", "");
        if (gp.length() == 0) {
            gp = this.desk ? DeskGpu.of((int) this.seed) : Gpu.of((int) this.seed);
        }
        this.gpu = gp;
    }

    public org.json.JSONObject toJson() {
        org.json.JSONObject o = new org.json.JSONObject();
        try {
            o.put("seed", seed);
            o.put("desk", desk);
            o.put("model", model);
            o.put("android", android);
            o.put("chrome", chrome);
            o.put("ua", ua);
            o.put("sw", sw);
            o.put("sh", sh);
            o.put("dpr", (double) dpr);
            o.put("cores", cores);
            o.put("mem", mem);
            o.put("plat", plat);
            o.put("touch", touch);
            o.put("mobile", mobile);
            o.put("uap", uap);
            o.put("uapv", uapv);
            o.put("gpu", gpu);
            o.put("cs", cs);
            o.put("gs", gs);
            o.put("as", as);
        } catch (Throwable t) {
        }
        return o;
    }

    public static Persona make(long seed) {
        return new Persona(seed, false);
    }

    public static Persona make(long seed, boolean desk) {
        return new Persona(seed, desk);
    }

    public static Persona fresh() {
        return new Persona(System.nanoTime() ^ (new Random().nextLong()), false);
    }

    public static Persona fresh(boolean desk) {
        return new Persona(System.nanoTime() ^ (new Random().nextLong()), desk);
    }

    public static Persona parse(String s) {
        if (s == null || s.length() == 0) {
            return null;
        }
        try {
            return new Persona(Long.parseLong(s.trim()), false);
        } catch (Throwable t) {
            return null;
        }
    }

    public static Persona parse(String s, boolean desk) {
        if (s == null || s.length() == 0) {
            return null;
        }
        try {
            return new Persona(Long.parseLong(s.trim()), desk);
        } catch (Throwable t) {
            return null;
        }
    }

    public String key() {
        return seed + (desk ? "D" : "P");
    }

    public String brief() {
        if (desk) {
            return uap + " " + uapv + " · Chrome " + chrome + " · " + sw + "×" + sh + " @" + dpr
                    + " · " + cores + " 核 · " + mem + "G · 桌面身份";
        }
        return model + " · Android " + android + " · " + sw + "×" + sh + " @" + dpr
                + " · " + cores + " 核 · " + mem + "G";
    }

    public String js() {
        StringBuilder b = new StringBuilder(6144);
        b.append("(function(){try{");
        b.append("var D=Object.defineProperty;function fx(o,k,v){try{D(o,k,{get:function(){return v;},configurable:true});}catch(e){}}");
        b.append("var UA=").append(q(ua)).append(";");
        b.append("fx(navigator,'userAgent',UA);");
        b.append("fx(navigator,'appVersion',UA.replace('Mozilla/',''));");
        b.append("fx(navigator,'platform',").append(q(plat)).append(");");
        b.append("fx(navigator,'vendor','Google Inc.');");
        b.append("fx(navigator,'product','Gecko');");
        b.append("fx(navigator,'productSub','20030107');");
        b.append("fx(navigator,'hardwareConcurrency',").append(cores).append(");");
        b.append("fx(navigator,'deviceMemory',").append(mem).append(");");
        b.append("fx(navigator,'maxTouchPoints',").append(touch).append(");");
        b.append("fx(navigator,'webdriver',false);");
        b.append("fx(navigator,'pdfViewerEnabled',true);");
        b.append("try{fx(navigator,'plugins',[1,2,3,4,5]);}catch(e){}");
        if (!desk) {
            b.append("if(navigator.connection){try{fx(navigator.connection,'effectiveType','4g');}catch(e){}}");
        }
        b.append("try{fx(screen,'width',").append(sw).append(");}catch(e){}");
        b.append("try{fx(screen,'height',").append(sh).append(");}catch(e){}");
        b.append("try{fx(screen,'availWidth',").append(sw).append(");}catch(e){}");
        b.append("try{fx(screen,'availHeight',").append(desk ? sh - 40 : sh - 24).append(");}catch(e){}");
        b.append("try{fx(screen,'colorDepth',24);}catch(e){}");
        b.append("try{fx(screen,'pixelDepth',24);}catch(e){}");
        b.append("try{fx(window,'devicePixelRatio',").append(dpr).append(");}catch(e){}");
        b.append("try{");
        b.append("var br=[{brand:'Chromium',version:'").append(chrome).append("'},{brand:'Google Chrome',version:'").append(chrome).append("'},{brand:'Not_A Brand',version:'8'}];");
        b.append("var mb=").append(mobile ? "true" : "false").append(";");
        b.append("var uad={brands:br,mobile:mb,platform:").append(q(uap)).append(",getHighEntropyValues:function(h){return Promise.resolve({brands:br,mobile:mb,platform:").append(q(uap)).append(",platformVersion:").append(q(uapv)).append(",architecture:").append(desk ? q("x86") : q("")).append(",bitness:").append(desk ? q("64") : q("")).append(",model:").append(q(model)).append(",uaFullVersion:").append(q(chrome + ".0.0.0")).append(",fullVersionList:br});},toJSON:function(){return {brands:br,mobile:mb,platform:").append(q(uap)).append("};}};");
        b.append("fx(navigator,'userAgentData',uad);");
        b.append("}catch(e){}");
        b.append("try{");
        b.append("var cs=").append(cs).append(";function rr(){cs=(cs*9301+49297)%233280;return cs/233280;}");
        b.append("var cv=document.createElement('canvas');cv.width=240;cv.height=60;var cx=cv.getContext('2d');");
        b.append("var orig=cv.toDataURL;");
        b.append("cv.toDataURL=function(){try{var x=cx;if(x){x.textBaseline='top';x.font='15px Arial';x.fillStyle='rgba(102,204,0,0.7)';x.fillRect(0,0,240,60);x.fillStyle='rgba(0,80,180,0.66)';x.fillText('T'+rr().toFixed(6)+'y',4,6);x.fillText('x'+Math.floor(rr()*999),60,30);}}catch(e){}var d=orig.apply(cv,arguments);return d.slice(0,d.length-8)+").append(q(String.format("%08d", cs))).append(";};");
        b.append("}catch(e){}");
        b.append("try{");
        b.append("var V=").append(q(desk ? DeskGpu.vendor(gpu) : Gpu.vendor(gpu))).append(",R=").append(q(desk ? DeskGpu.renderer(gpu) : Gpu.renderer(gpu))).append(";");
        b.append("var wg=WebGLRenderingContext.prototype.getParameter;");
        b.append("WebGLRenderingContext.prototype.getParameter=function(p){if(p===37445)return V;if(p===37446)return R;if(p===7936)return V;if(p===7937)return R;return wg.apply(this,arguments);};");
        b.append("if(window.WebGL2RenderingContext){var w2=WebGL2RenderingContext.prototype.getParameter;WebGL2RenderingContext.prototype.getParameter=function(p){if(p===37445)return V;if(p===37446)return R;if(p===7936)return V;if(p===7937)return R;return w2.apply(this,arguments);};}");
        b.append("}catch(e){}");
        b.append("try{");
        b.append("var AC=window.AudioContext||window.webkitAudioContext;");
        b.append("if(AC){var co=AC.prototype.createOscillator;AC.prototype.createOscillator=function(){var o=co.apply(this,arguments);try{var f=").append(as % 7).append(";o.frequency.value=440+f;}catch(e){}return o;};}");
        b.append("}catch(e){}");
        b.append("try{if(document.fonts&&document.fonts.check){var fk=document.fonts.check;document.fonts.check=function(f){try{if(/Roboto|Noto|Droid|sans-serif|Arial|Helvetica|Segoe UI|Calibri|Times|Verdana|Tahoma|Microsoft YaHei|PingFang|Menlo|Consolas/i.test(String(f)))return true;}catch(e){}return fk.apply(document.fonts,arguments);};}}catch(e){}");
        b.append("try{fx(window,'chrome',window.chrome||{runtime:{}});}catch(e){}");
        b.append("}catch(e){}})();");
        return b.toString();
    }

    public String deskJs() {
        StringBuilder b = new StringBuilder(3072);
        b.append("(function(){try{");
        b.append("var mv=document.querySelector('meta[name=\"viewport\"]');");
        b.append("if(!mv){mv=document.createElement('meta');mv.setAttribute('name','viewport');document.head.appendChild(mv);}");
        b.append("mv.setAttribute('content','width=1280, initial-scale=1, maximum-scale=5, user-scalable=yes');");
        b.append("}catch(e){}");
        b.append("try{");
        b.append("if(!window.__tyxyHover){window.__tyxyHover=1;");
        b.append("document.addEventListener('touchstart',function(e){try{var t=e.target,n=0;var x=e.touches&&e.touches[0]?e.touches[0].clientX:0;var y=e.touches&&e.touches[0]?e.touches[0].clientY:0;while(t&&t!==document.body&&n<5){try{t.dispatchEvent(new MouseEvent('mouseover',{bubbles:true,cancelable:true,view:window,clientX:x,clientY:y}));t.dispatchEvent(new MouseEvent('mouseenter',{bubbles:false,cancelable:true,view:window,clientX:x,clientY:y}));t.dispatchEvent(new MouseEvent('mousemove',{bubbles:true,cancelable:true,view:window,clientX:x,clientY:y}));}catch(x1){}t=t.parentNode;n++;}}catch(x2){}},{capture:true,passive:true});");
        b.append("}");
        b.append("}catch(e){}");
        b.append("})();");
        return b.toString();
    }

    static String q(String s) {
        if (s == null) {
            return "''";
        }
        StringBuilder b = new StringBuilder("'");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\'' || c == '\\') {
                b.append('\\').append(c);
            } else if (c == '\n') {
                b.append("\\n");
            } else if (c < 32) {
                b.append(' ');
            } else {
                b.append(c);
            }
        }
        b.append('\'');
        return b.toString();
    }

    static final class Gpu {
        static final String[] POOL = new String[]{
                "Qualcomm|Adreno (TM) 640",
                "Qualcomm|Adreno (TM) 650",
                "Qualcomm|Adreno (TM) 730",
                "Qualcomm|Adreno (TM) 740",
                "ARM|Mali-G78 MP14",
                "ARM|Mali-G710 MC10",
                "ARM|Mali-G57 MC2",
                "Imagination Technologies|PowerVR Rogue GE8320"
        };

        static String vendor(String row) {
            int i = row.indexOf('|');
            return i < 0 ? "Qualcomm" : row.substring(0, i);
        }

        static String renderer(String row) {
            int i = row.indexOf('|');
            return i < 0 ? "Adreno (TM) 640" : row.substring(i + 1);
        }

        static String of(int idx) {
            return POOL[Math.abs(idx) % POOL.length];
        }
    }

    static final class DeskGpu {
        static final String[] POOL = new String[]{
                "Google Inc. (NVIDIA)|ANGLE (NVIDIA, NVIDIA GeForce GTX 1660 SUPER Direct3D11 vs_5_0 ps_5_0, D3D11)",
                "Google Inc. (NVIDIA)|ANGLE (NVIDIA, NVIDIA GeForce RTX 3060 Direct3D11 vs_5_0 ps_5_0, D3D11)",
                "Google Inc. (Intel)|ANGLE (Intel, Intel(R) UHD Graphics 630 Direct3D11 vs_5_0 ps_5_0, D3D11)",
                "Google Inc. (Intel)|ANGLE (Intel, Intel(R) Iris(R) Xe Graphics Direct3D11 vs_5_0 ps_5_0, D3D11)",
                "Google Inc. (AMD)|ANGLE (AMD, AMD Radeon RX 580 Series Direct3D11 vs_5_0 ps_5_0, D3D11)",
                "Google Inc. (Apple)|ANGLE (Apple, Apple M1, OpenGL 4.1)"
        };

        static String vendor(String row) {
            int i = row.indexOf('|');
            return i < 0 ? "Google Inc. (Intel)" : row.substring(0, i);
        }

        static String renderer(String row) {
            int i = row.indexOf('|');
            return i < 0 ? "ANGLE (Intel, Intel(R) UHD Graphics 630 Direct3D11 vs_5_0 ps_5_0, D3D11)" : row.substring(i + 1);
        }

        static String of(int idx) {
            return POOL[Math.abs(idx) % POOL.length];
        }
    }
}
