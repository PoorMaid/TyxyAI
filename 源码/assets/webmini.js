(function () {
    if (window.__tyxyWebMini === 1) {
        return;
    }
    window.__tyxyWebMini = 1;
    var T = window.Tyxy || {};
    window.Tyxy = T;
    function vis(e) {
        if (!e) {
            return false;
        }
        try {
            var s = window.getComputedStyle(e);
            if (!s || s.display === 'none' || s.visibility === 'hidden' || s.opacity === '0') {
                return false;
            }
            var r = e.getBoundingClientRect();
            return r.width > 1 && r.height > 1;
        } catch (x) {
            return false;
        }
    }
    T.pageTitle = T.pageTitle || function () {
        return String(document.title || '');
    };
    T.pageText = T.pageText || function (max) {
        var t = '';
        try {
            t = document.body ? (document.body.innerText || '') : '';
        } catch (e) {
            t = '';
        }
        t = t.replace(/\r/g, '').replace(/\n{3,}/g, '\n\n').replace(/[ \t]{2,}/g, ' ');
        var m = max ? Number(max) : 4000;
        if (!m || m < 100) {
            m = 4000;
        }
        return t.length > m ? t.slice(0, m) : t;
    };
    T.pageHtml = T.pageHtml || function (sel, max) {
        var e = null;
        try {
            e = sel ? document.querySelector(sel) : document.body;
        } catch (x) {
            e = null;
        }
        if (!e) {
            e = document.body;
        }
        var h = e ? (e.outerHTML || '') : '';
        var m = max ? Number(max) : 4000;
        if (!m || m < 100) {
            m = 4000;
        }
        return h.length > m ? h.slice(0, m) : h;
    };
    T.pageLinks = T.pageLinks || function (max) {
        var lim = max ? Number(max) : 40;
        if (!lim || lim < 5) {
            lim = 40;
        }
        var a = document.querySelectorAll('a[href],[role="button"],button');
        var o = [];
        var i = 0;
        for (i = 0; i < a.length && o.length < lim; i++) {
            if (!vis(a[i])) {
                continue;
            }
            var tx = String(a[i].innerText || a[i].getAttribute('aria-label') || a[i].title || '').replace(/\s+/g, ' ').trim();
            if (tx.length > 46) {
                tx = tx.slice(0, 46) + '…';
            }
            var href = a[i].href || a[i].getAttribute('href') || '';
            o.push('[' + (o.length + 1) + '] ' + (tx.length ? tx : a[i].tagName) + (href ? ' -> ' + href : ''));
        }
        return o.join('\n');
    };
    T.clickAt = T.clickAt || function (x, y) {
        var e = document.elementFromPoint(Number(x), Number(y));
        if (!e) {
            return 'no-el';
        }
        try {
            e.click();
            return 'ok:' + e.tagName;
        } catch (err) {
            return 'err:' + err;
        }
    };
    T.clickText = T.clickText || function (kw) {
        var want = String(kw || '').trim();
        if (!want) {
            return 'no-kw';
        }
        var a = document.querySelectorAll('a,button,[role="button"],input[type="submit"],input[type="button"]');
        var i = 0;
        for (i = 0; i < a.length; i++) {
            if (!vis(a[i])) {
                continue;
            }
            var tx = String(a[i].innerText || a[i].value || a[i].getAttribute('aria-label') || '').replace(/\s+/g, ' ').trim();
            if (tx.indexOf(want) >= 0) {
                try {
                    a[i].click();
                    return 'ok:' + tx.slice(0, 30);
                } catch (err) {
                    return 'err:' + err;
                }
            }
        }
        return 'no-match';
    };
    T.typeInto = T.typeInto || function (sel, text) {
        var e = null;
        try {
            e = sel ? document.querySelector(sel) : null;
        } catch (x) {
            e = null;
        }
        if (!e) {
            var cand = document.querySelectorAll('textarea,input[type="text"],input[type="search"],input:not([type]),[contenteditable="true"]');
            var i = 0;
            for (i = 0; i < cand.length; i++) {
                if (vis(cand[i])) {
                    e = cand[i];
                    break;
                }
            }
        }
        if (!e) {
            return 'no-el';
        }
        var s = String(text == null ? '' : text);
        try {
            e.focus();
            if ('value' in e) {
                e.value = s;
                e.dispatchEvent(new Event('input', {bubbles: true}));
                e.dispatchEvent(new Event('change', {bubbles: true}));
            } else {
                e.innerText = s;
                e.dispatchEvent(new InputEvent('input', {bubbles: true, data: s}));
                e.dispatchEvent(new Event('change', {bubbles: true}));
            }
            return 'ok:' + (e.tagName || '') + ' ' + s.length + '字';
        } catch (err) {
            return 'err:' + err;
        }
    };
    T.send = T.send || function () {
        var a = document.activeElement;
        if (!a) {
            return 'no-focus';
        }
        try {
            var d = {key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true, cancelable: true};
            a.dispatchEvent(new KeyboardEvent('keydown', d));
            a.dispatchEvent(new KeyboardEvent('keypress', d));
            a.dispatchEvent(new KeyboardEvent('keyup', d));
            if (a.form && typeof a.form.requestSubmit === 'function') {
                try {
                    a.form.requestSubmit();
                } catch (x) {
                }
            }
            return 'ok:' + (a.tagName || '');
        } catch (err) {
            return 'err:' + err;
        }
    };
    T.overlay = T.overlay || function (title, body) {
        try {
            var old = document.getElementById('__tyxy_tr');
            if (old) {
                old.parentNode.removeChild(old);
            }
            var box = document.createElement('div');
            box.id = '__tyxy_tr';
            box.setAttribute('style', 'position:fixed;left:8px;right:8px;bottom:8px;top:64px;z-index:2147483600;'
                + 'background:rgba(10,14,18,0.94);color:#e8f6ef;border:1px solid rgba(120,255,210,0.35);'
                + 'border-radius:12px;padding:12px 12px 44px 12px;overflow:auto;font-size:15px;line-height:1.65;'
                + 'font-family:system-ui,sans-serif;box-shadow:0 8px 32px rgba(0,0,0,0.55);isolation:isolate;');
            var hd = document.createElement('div');
            hd.setAttribute('style', 'font-weight:700;font-size:16px;margin-bottom:8px;color:#7dffcd;padding-right:72px;');
            hd.innerText = String(title || '译文');
            var bd = document.createElement('div');
            bd.setAttribute('style', 'white-space:pre-wrap;word-break:break-word;');
            bd.innerText = String(body == null ? '' : body);
            var cl = document.createElement('div');
            cl.setAttribute('style', 'position:absolute;right:10px;top:10px;padding:4px 10px;border-radius:8px;'
                + 'background:rgba(255,255,255,0.12);color:#fff;font-size:13px;cursor:pointer;');
            cl.innerText = '关';
            cl.onclick = function () {
                try {
                    box.parentNode.removeChild(box);
                } catch (e) {
                }
            };
            box.appendChild(hd);
            box.appendChild(bd);
            box.appendChild(cl);
            document.body.appendChild(box);
            return '浮层已显示：' + String(title || '译文') + '（' + String(body == null ? '' : body).length + ' 字）';
        } catch (e) {
            return 'err:' + e;
        }
    };
    T.clearOverlay = T.clearOverlay || function () {
        var old = document.getElementById('__tyxy_tr');
        if (old) {
            old.parentNode.removeChild(old);
            return '浮层已关';
        }
        return '没有浮层';
    };
    T.find = T.find || function (kw) {
        var want = String(kw || '').trim();
        if (!want) {
            return 'no-kw';
        }
        try {
            var ok = window.find ? window.find(want, false, false, true) : false;
            return ok ? 'ok' : 'no-match';
        } catch (e) {
            return 'err:' + e;
        }
    };
    T.scrollBy = T.scrollBy || function (dy) {
        try {
            window.scrollBy(0, Number(dy) || 600);
            return 'ok:' + Math.round(window.scrollY || 0);
        } catch (e) {
            return 'err:' + e;
        }
    };
    T.pageInfo = T.pageInfo || function () {
        var s = '标题：' + String(document.title || '') + '\n地址：' + String(location.href || '')
            + '\n滚动：' + Math.round(window.scrollY || 0) + ' / ' + Math.round((document.body ? document.body.scrollHeight : 0) || 0)
            + '\n可视：' + window.innerWidth + 'x' + window.innerHeight;
        return s;
    };
    return 'webmini:ok';
})();
