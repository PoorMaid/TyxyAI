package com.tyxy.agent;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class AboutActivity extends Activity {

    private static final String REPO_URL = "https://github.com/PoorMaid/TyxyAI";
    private static final String SITE_URL = "https://nobady.bbroot.com";
    private static final String MAIL_ADDR = "tyxypoor@outlook.com";

    void openUrl(Uri u) {
        try {
            Intent i = new Intent(AboutActivity.this, MainActivity.class);
            i.putExtra("open_url", u.toString());
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            finish();
        } catch (Throwable t) {
        }
    }

    void openMail(String addr) {
        try {
            Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + addr
                    + "?subject=" + Uri.encode("蜥蜴AI 反馈")));
            startActivity(i);
        } catch (Throwable t) {
        }
    }

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = Style.page(this);
        root.addView(Style.topBar(this, "关于", new Runnable() {
            public void run() {
                try {
                    finish();
                } catch (Throwable x) {
                }
            }
        }), new LinearLayout.LayoutParams(-1, -2));
        ScrollView sc = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(Style.dp(this, 16), Style.dp(this, 6), Style.dp(this, 16), Style.dp(this, 26));

        LinearLayout hero = Style.card(this);
        hero.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        TextView nm = Style.label(this, "蜥蜴 AI", 20, Style.TXT);
        nm.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        hero.addView(nm, Style.lp(-1, -2, 0, Style.dp(this, 6), 0, 0));
        hero.addView(Style.label(this, "v" + ver() + " · 田园蜥蜴", 11.5f, Style.SUB),
                Style.lp(-1, -2, 0, Style.dp(this, 4), 0, 0));
        hero.addView(Style.label(this, "把一台安卓手机交给 AI 去操作", 12, 0xFF9FD9C3),
                Style.lp(-1, -2, 0, Style.dp(this, 10), 0, 0));
        body.addView(hero, new LinearLayout.LayoutParams(-1, -2));
        Style.fadeUp(hero, 40);

        LinearLayout info = Style.card(this);
        info.addView(Style.label(this, "软件信息", 13, Style.ACC2));
        String[][] rows = new String[][]{
                {"作者", "田园蜥蜴"},
                {"工作室", "田园蜥蜴工作室"},
                {"版本", "v" + ver() + "（versionCode " + vcode() + "）"},
                {"包名", getPackageName()},
                {"运行方式", "内置网页 AI（可换站点）+ 本机权限执行"},
                {"权限链", "Shizuku / Shevery / Dhizuku / root"},
                {"数据", "全部在本机，不上传"}
        };
        for (int i = 0; i < rows.length; i++) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setPadding(0, Style.dp(this, 6), 0, Style.dp(this, 6));
            TextView k = Style.label(this, rows[i][0], 11.5f, Style.SUB);
            r.addView(k, new LinearLayout.LayoutParams(Style.dp(this, 76), -2));
            TextView v = Style.label(this, rows[i][1], 11.5f, Style.TXT);
            r.addView(v, new LinearLayout.LayoutParams(0, -2, 1f));
            info.addView(r);
        }
        body.addView(info, Style.lp(-1, -2, 0, Style.dp(this, 12), 0, 0));
        Style.fadeUp(info, 90);

        LinearLayout dis = Style.card(this);
        dis.addView(Style.label(this, "免责与边界", 13, 0xFFE0B84A));
        String[] lines = new String[]{
                "银行类、支付类、带反作弊的主流游戏、微信 / QQ 等，大概率无法自动化，或用后被限制。",
                "因使用本软件导致的封号、禁赛、数据异常等后果，由使用者自行承担，作者不负责。",
                "只在你自己拥有或明确授权的设备与账号上使用；不要拿它去刷单、批量操作他人账号。",
                "本软件不注入、不修改任何其他应用；它通过无障碍与 shell 权限完成你交代的操作。",
                "所有对话与执行记录都存在本机，换机或清数据会丢。"
        };
        for (int i = 0; i < lines.length; i++) {
            dis.addView(Style.label(this, "· " + lines[i], 11.5f, 0xFFCFE8DC),
                    Style.lp(-1, -2, 0, Style.dp(this, 6), 0, 0));
        }
        body.addView(dis, Style.lp(-1, -2, 0, Style.dp(this, 12), 0, 0));
        Style.fadeUp(dis, 130);

        LinearLayout links = Style.card(this);
        links.addView(Style.label(this, "联系与官方", 13, Style.ACC2));
        TextView repo = Style.label(this, "开源仓库  ›", 12.5f, Style.ACC);
        repo.setPadding(0, Style.dp(this, 9), 0, Style.dp(this, 9));
        repo.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    openUrl(Uri.parse(REPO_URL));
                } catch (Throwable t) {
                }
            }
        });
        links.addView(repo);
        TextView site = Style.label(this, "官方网站  ›", 12.5f, Style.ACC);
        site.setPadding(0, Style.dp(this, 9), 0, Style.dp(this, 9));
        site.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    openUrl(Uri.parse(SITE_URL));
                } catch (Throwable t) {
                }
            }
        });
        links.addView(site);
        TextView mail = Style.label(this, "反馈邮箱  ›", 12.5f, Style.ACC);
        mail.setPadding(0, Style.dp(this, 9), 0, Style.dp(this, 9));
        mail.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    openMail(MAIL_ADDR);
                } catch (Throwable t) {
                }
            }
        });
        links.addView(mail);
        TextView mod = Style.label(this, "应用管理  ›", 12.5f, Style.ACC);
        mod.setPadding(0, Style.dp(this, 9), 0, Style.dp(this, 9));
        mod.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    startActivity(new Intent(AboutActivity.this, AppsActivity.class));
                } catch (Throwable t) {
                }
            }
        });
        links.addView(mod);
        TextView care = Style.label(this, "宝贝回家公益  ›", 12.5f, Style.ACC);
        care.setPadding(0, Style.dp(this, 9), 0, Style.dp(this, 9));
        care.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(Care.SITE)));
                } catch (Throwable t) {
                }
            }
        });
        links.addView(care);
        TextView tip = Style.label(this, "遇到问题可先在诊断面板导出诊断包，再通过反馈邮箱联系作者。", 10.5f, Style.SUB);
        tip.setPadding(0, Style.dp(this, 6), 0, 0);
        links.addView(tip);
        body.addView(links, Style.lp(-1, -2, 0, Style.dp(this, 12), 0, 0));

        TextView foot = Style.label(this, "感谢每一个把手机交给 AI 折腾的人。", 10.5f, Style.SUB);
        foot.setGravity(android.view.Gravity.CENTER);
        body.addView(foot, Style.lp(-1, -2, 0, Style.dp(this, 20), 0, 0));

        sc.addView(body);
        root.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
    }

    String ver() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    int vcode() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (Throwable t) {
            return 0;
        }
    }

    public void onBackPressed() {
        finish();
    }
}
