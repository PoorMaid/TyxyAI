package com.tyxy.agent;

import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.LeadingMarginSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.text.style.UnderlineSpan;

public class Md {

    static final int CODE_BG = 0x2233D6A0;
    static final int CODE_FG = 0xFFBFE9D8;
    static final int QUOTE_FG = 0xFF7FA894;
    static final int LINK_FG = 0xFF6FD0FF;
    static final int HR_FG = 0xFF2E4750;
    static final int HEAD_FG = 0xFFEAF6F1;

    public static CharSequence render(String src, int basePx) {
        SpannableStringBuilder out = new SpannableStringBuilder();
        if (src == null) {
            return out;
        }
        if (src.length() > 24000) {
            src = src.substring(0, 24000) + "\n…（太长，后面的没渲染）";
        }
        String[] L = src.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        int i = 0;
        while (i < L.length) {
            String ln = L[i];
            String tr = ln.trim();
            if (tr.startsWith("```")) {
                int j = i + 1;
                StringBuilder code = new StringBuilder();
                while (j < L.length && !L[j].trim().startsWith("```")) {
                    code.append(L[j]).append('\n');
                    j++;
                }
                if (code.length() > 0) {
                    code.setLength(code.length() - 1);
                }
                int st = out.length();
                out.append(code);
                int en = out.length();
                if (en > st) {
                    out.setSpan(new TypefaceSpan("monospace"), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new BackgroundColorSpan(CODE_BG), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new ForegroundColorSpan(CODE_FG), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new AbsoluteSizeSpan(Math.max(9, (int) (basePx * 0.9f))), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                out.append('\n');
                i = j < L.length ? j + 1 : j;
                continue;
            }
            if (tr.length() == 0) {
                if (out.length() > 0) {
                    out.append('\n');
                }
                i++;
                continue;
            }
            if (tr.matches("^(-{3,}|\\*{3,}|_{3,})$")) {
                int st = out.length();
                out.append("────────────────────────");
                out.setSpan(new ForegroundColorSpan(HR_FG), st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.append('\n');
                i++;
                continue;
            }
            int h = headingLevel(tr);
            if (h > 0) {
                String txt = tr.substring(h).trim();
                int st = out.length();
                out.append(txt);
                int en = out.length();
                out.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new ForegroundColorSpan(HEAD_FG), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                float sc = h == 1 ? 1.32f : h == 2 ? 1.2f : h == 3 ? 1.1f : 1.03f;
                out.setSpan(new AbsoluteSizeSpan(Math.max(10, (int) (basePx * sc))), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.append('\n');
                i++;
                continue;
            }
            if (isTableStart(L, i)) {
                i = table(out, L, i, basePx);
                continue;
            }
            if (tr.startsWith(">")) {
                StringBuilder q = new StringBuilder();
                int j = i;
                while (j < L.length && L[j].trim().startsWith(">")) {
                    String inner = L[j].trim().substring(1).trim();
                    q.append(inner);
                    j++;
                    if (j < L.length && L[j].trim().startsWith(">")) {
                        q.append('\n');
                    }
                }
                String[] ql = q.toString().split("\n", -1);
                for (int k = 0; k < ql.length; k++) {
                    int st = out.length();
                    out.append("▎ ");
                    inline(out, ql[k], basePx);
                    out.setSpan(new ForegroundColorSpan(QUOTE_FG), st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.append('\n');
                }
                i = j;
                continue;
            }
            String bullet = bulletOf(tr);
            if (bullet != null) {
                String rest = tr.substring(bullet.length()).trim();
                int st0 = out.length();
                int indent = bullet.startsWith("•") ? basePx : basePx + 6;
                out.append(bullet);
                inline(out, rest, basePx);
                out.setSpan(new LeadingMarginSpan.Standard(indent, indent + basePx), st0, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.append('\n');
                i++;
                continue;
            }
            inline(out, tr, basePx);
            out.append('\n');
            i++;
        }
        while (out.length() > 1 && out.charAt(out.length() - 1) == '\n' && out.charAt(out.length() - 2) == '\n') {
            out.delete(out.length() - 1, out.length());
        }
        return out;
    }

    static int headingLevel(String tr) {
        int n = 0;
        while (n < tr.length() && n < 6 && tr.charAt(n) == '#') {
            n++;
        }
        if (n == 0 || n >= tr.length() || tr.charAt(n) != ' ') {
            return 0;
        }
        return n + 1;
    }

    static String bulletOf(String tr) {
        if (tr.startsWith("- ") || tr.startsWith("* ") || tr.startsWith("+ ")) {
            return "• ";
        }
        int d = 0;
        while (d < tr.length() && Character.isDigit(tr.charAt(d)) && d < 3) {
            d++;
        }
        if (d > 0 && d < tr.length() && (tr.charAt(d) == '.' || tr.charAt(d) == ')') && d + 1 < tr.length() && tr.charAt(d + 1) == ' ') {
            return tr.substring(0, d + 1) + " ";
        }
        return null;
    }

    static boolean isTableStart(String[] L, int i) {
        String a = L[i].trim();
        if (a.indexOf('|') < 0) {
            return false;
        }
        if (i + 1 >= L.length) {
            return false;
        }
        String b = L[i + 1].trim();
        if (b.indexOf('|') < 0) {
            return false;
        }
        String c = b.replace("|", "").replace(":", "").replace("-", "").replace(" ", "").replace("\t", "");
        return c.length() == 0 && b.indexOf('-') >= 0;
    }

    static int table(SpannableStringBuilder out, String[] L, int i, int basePx) {
        java.util.ArrayList<String[]> rows = new java.util.ArrayList<String[]>();
        int j = i;
        while (j < L.length && L[j].trim().indexOf('|') >= 0 && L[j].trim().length() > 0) {
            String t = L[j].trim();
            if (j == i + 1 && t.replace("|", "").replace(":", "").replace("-", "").replace(" ", "").length() == 0) {
                j++;
                continue;
            }
            if (t.startsWith("|")) {
                t = t.substring(1);
            }
            if (t.endsWith("|")) {
                t = t.substring(0, t.length() - 1);
            }
            rows.add(t.split("\\|", -1));
            j++;
        }
        if (rows.isEmpty()) {
            return i + 1;
        }
        int cols = 0;
        for (int r = 0; r < rows.size(); r++) {
            cols = Math.max(cols, rows.get(r).length);
        }
        int[] wd = new int[cols];
        for (int r = 0; r < rows.size(); r++) {
            for (int c = 0; c < rows.get(r).length; c++) {
                wd[c] = Math.max(wd[c], cells(rows.get(r)[c].trim()));
            }
        }
        for (int c = 0; c < cols; c++) {
            wd[c] = Math.min(wd[c], 22);
        }
        for (int r = 0; r < rows.size(); r++) {
            StringBuilder line = new StringBuilder();
            String[] row = rows.get(r);
            for (int c = 0; c < cols; c++) {
                String cell = c < row.length ? row[c].trim() : "";
                if (cells(cell) > wd[c]) {
                    cell = clip(cell, wd[c]);
                }
                line.append(cell);
                int pad = wd[c] - cells(cell);
                for (int k = 0; k < pad; k++) {
                    line.append(' ');
                }
                if (c < cols - 1) {
                    line.append(" │ ");
                }
            }
            int st = out.length();
            out.append(line);
            int en = out.length();
            out.setSpan(new TypefaceSpan("monospace"), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            out.setSpan(new AbsoluteSizeSpan(Math.max(9, (int) (basePx * 0.9f))), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (r == 0) {
                out.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            out.append('\n');
            if (r == 0) {
                StringBuilder sep = new StringBuilder();
                for (int c = 0; c < cols; c++) {
                    for (int k = 0; k < wd[c]; k++) {
                        sep.append('─');
                    }
                    if (c < cols - 1) {
                        sep.append("─┼─");
                    }
                }
                int s2 = out.length();
                out.append(sep);
                out.setSpan(new ForegroundColorSpan(HR_FG), s2, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.append('\n');
            }
        }
        return j;
    }

    static int cells(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            n += (c > 0x2E80) ? 2 : 1;
        }
        return n;
    }

    static String clip(String s, int max) {
        StringBuilder b = new StringBuilder();
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int w = c > 0x2E80 ? 2 : 1;
            if (n + w > max - 1) {
                b.append('…');
                break;
            }
            b.append(c);
            n += w;
        }
        return b.toString();
    }

    static void inline(SpannableStringBuilder out, String s, int basePx) {
        int i = 0;
        int n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            if (c == '`') {
                int k = s.indexOf('`', i + 1);
                if (k > i + 1 && k - i < 400) {
                    int st = out.length();
                    out.append(s, i + 1, k);
                    int en = out.length();
                    out.setSpan(new TypefaceSpan("monospace"), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new BackgroundColorSpan(CODE_BG), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new ForegroundColorSpan(CODE_FG), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = k + 1;
                    continue;
                }
            }
            if (c == '*' || c == '_') {
                boolean dbl = i + 1 < n && s.charAt(i + 1) == c;
                String mk = dbl ? new String(new char[]{c, c}) : String.valueOf(c);
                int k = s.indexOf(mk, i + mk.length());
                if (k > i + mk.length() && k - i < 400) {
                    int st = out.length();
                    out.append(s, i + mk.length(), k);
                    int en = out.length();
                    out.setSpan(new StyleSpan(dbl ? android.graphics.Typeface.BOLD : android.graphics.Typeface.ITALIC),
                            st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = k + mk.length();
                    continue;
                }
            }
            if (c == '~' && i + 1 < n && s.charAt(i + 1) == '~') {
                int k = s.indexOf("~~", i + 2);
                if (k > i + 2 && k - i < 400) {
                    int st = out.length();
                    out.append(s, i + 2, k);
                    out.setSpan(new StrikethroughSpan(), st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = k + 2;
                    continue;
                }
            }
            if (c == '[') {
                int rb = s.indexOf("](", i);
                int rp = rb > 0 ? s.indexOf(')', rb + 2) : -1;
                if (rb > i && rp > rb) {
                    int st = out.length();
                    out.append(s, i + 1, rb);
                    int en = out.length();
                    out.setSpan(new ForegroundColorSpan(LINK_FG), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new UnderlineSpan(), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = rp + 1;
                    continue;
                }
            }
            out.append(c);
            i++;
        }
    }
}