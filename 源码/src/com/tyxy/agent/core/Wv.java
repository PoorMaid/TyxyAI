package com.tyxy.agent.core;

import com.tyxy.agent.Agent;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public final class Wv {

    static boolean main() {
        return android.os.Looper.myLooper() == android.os.Looper.getMainLooper();
    }

    static android.webkit.WebView v() {
        return Agent.WV;
    }

    public static void run(final Runnable r) {
        final android.webkit.WebView w = v();
        if (w == null || r == null) {
            return;
        }
        if (main()) {
            try {
                r.run();
            } catch (Throwable t) {
            }
            return;
        }
        try {
            w.post(r);
        } catch (Throwable t) {
        }
    }

    public static void wait(final Runnable r, long ms) {
        final android.webkit.WebView w = v();
        if (w == null || r == null) {
            return;
        }
        if (main()) {
            try {
                r.run();
            } catch (Throwable t) {
            }
            return;
        }
        final CountDownLatch lt = new CountDownLatch(1);
        try {
            w.post(new Runnable() {
                public void run() {
                    try {
                        r.run();
                    } catch (Throwable t) {
                    }
                    lt.countDown();
                }
            });
        } catch (Throwable t) {
            return;
        }
        try {
            lt.await(ms <= 0 ? 4000L : ms, TimeUnit.MILLISECONDS);
        } catch (Throwable t) {
        }
    }

    public static String url() {
        final String[] b = new String[]{""};
        wait(new Runnable() {
            public void run() {
                try {
                    android.webkit.WebView w = v();
                    String u = w == null ? "" : w.getUrl();
                    b[0] = u == null ? "" : u;
                } catch (Throwable t) {
                }
            }
        }, 3000L);
        return b[0];
    }

    public static int progress() {
        final int[] b = new int[]{100};
        wait(new Runnable() {
            public void run() {
                try {
                    android.webkit.WebView w = v();
                    b[0] = w == null ? 100 : w.getProgress();
                } catch (Throwable t) {
                }
            }
        }, 2000L);
        return b[0];
    }

    public static boolean canBack() {
        final boolean[] b = new boolean[]{false};
        wait(new Runnable() {
            public void run() {
                try {
                    android.webkit.WebView w = v();
                    b[0] = w != null && w.canGoBack();
                } catch (Throwable t) {
                }
            }
        }, 2000L);
        return b[0];
    }

    public static void load(final String u) {
        if (u == null || u.length() == 0) {
            return;
        }
        run(new Runnable() {
            public void run() {
                try {
                    android.webkit.WebView w = v();
                    if (w != null) {
                        w.loadUrl(u);
                    }
                } catch (Throwable t) {
                }
            }
        });
    }

    public static void loadWait(final String u) {
        if (u == null || u.length() == 0) {
            return;
        }
        wait(new Runnable() {
            public void run() {
                try {
                    android.webkit.WebView w = v();
                    if (w != null) {
                        w.loadUrl(u);
                    }
                } catch (Throwable t) {
                }
            }
        }, 3000L);
    }

    public static void js(final String code) {
        if (code == null || code.length() == 0) {
            return;
        }
        run(new Runnable() {
            public void run() {
                try {
                    android.webkit.WebView w = v();
                    if (w != null) {
                        w.evaluateJavascript(code, null);
                    }
                } catch (Throwable t) {
                }
            }
        });
    }

    public static String jsWait(final String code, long ms) {
        final String[] b = new String[]{null};
        if (code == null || code.length() == 0) {
            return null;
        }
        wait(new Runnable() {
            public void run() {
                try {
                    android.webkit.WebView w = v();
                    if (w == null) {
                        return;
                    }
                    w.evaluateJavascript(code, new android.webkit.ValueCallback<String>() {
                        public void onReceiveValue(String s) {
                            b[0] = s;
                        }
                    });
                } catch (Throwable t) {
                }
            }
        }, ms <= 0 ? 6000L : ms);
        return b[0];
    }

    public static void reload() {
        run(new Runnable() {
            public void run() {
                try {
                    android.webkit.WebView w = v();
                    if (w != null) {
                        w.reload();
                    }
                } catch (Throwable t) {
                }
            }
        });
    }

    public static void stopLoading() {
        run(new Runnable() {
            public void run() {
                try {
                    android.webkit.WebView w = v();
                    if (w != null) {
                        w.stopLoading();
                    }
                } catch (Throwable t) {
                }
            }
        });
    }

    public static void ua(final String s) {
        if (s == null || s.length() == 0) {
            return;
        }
        run(new Runnable() {
            public void run() {
                try {
                    android.webkit.WebView w = v();
                    if (w != null) {
                        w.getSettings().setUserAgentString(s);
                    }
                } catch (Throwable t) {
                }
            }
        });
    }

    public static String uaNow() {
        final String[] b = new String[]{""};
        wait(new Runnable() {
            public void run() {
                try {
                    android.webkit.WebView w = v();
                    String s = w == null ? "" : w.getSettings().getUserAgentString();
                    b[0] = s == null ? "" : s;
                } catch (Throwable t) {
                }
            }
        }, 2000L);
        return b[0];
    }

    public static void wide(final boolean desk) {
        run(new Runnable() {
            public void run() {
                try {
                    android.webkit.WebView w = v();
                    if (w != null) {
                        android.webkit.WebSettings s = w.getSettings();
                        s.setUseWideViewPort(desk);
                        s.setLoadWithOverviewMode(desk);
                    }
                } catch (Throwable t) {
                }
            }
        });
    }
}
