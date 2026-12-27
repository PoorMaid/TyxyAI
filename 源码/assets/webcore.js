(function () {
    if (window.__tyxyCore === 1) {
        return;
    }
    window.__tyxyCore = 1;
    var T = window.Tyxy || {};
    window.Tyxy = T;
    var SHOW = {};

    function gcs(e) {
        try {
            return window.getComputedStyle(e);
        } catch (x) {
            return null;
        }
    }

    function rect(e) {
        try {
            return e.getBoundingClientRect();
        } catch (x) {
            return null;
        }
    }

    function vis(e) {
        if (!e || e.nodeType !== 1) {
            return false;
        }
        var s = gcs(e);
        if (!s) {
            return false;
        }
        if (s.display === 'none' || s.visibility === 'hidden' || s.visibility === 'collapse') {
            return false;
        }
        if (Number(s.opacity) === 0) {
            return false;
        }
        if (s.pointerEvents === 'none') {
            return false;
        }
        var r = rect(e);
        if (!r || r.width < 1 || r.height < 1) {
            return false;
        }
        if (r.bottom < -2000 || r.top > (window.innerHeight || 800) + 4000) {
            return false;
        }
        return true;
    }

    function tx(e) {
        if (!e) {
            return '';
        }
        var s = '';
        try {
            s = String(e.innerText || e.textContent || '');
        } catch (x) {
            s = '';
        }
        if (!s) {
            s = String(e.getAttribute ? (e.getAttribute('aria-label') || e.getAttribute('title') || e.value || '') : '');
        }
        return s.replace(/\s+/g, ' ').trim();
    }

    function clean(s) {
        return String(s == null ? '' : s).replace(/\r/g, '').replace(/\n{3,}/g, '\n\n').replace(/[ \t]{2,}/g, ' ').trim();
    }

    function fire(e, type, extra) {
        var o = {bubbles: true, cancelable: true, composed: true};
        if (extra) {
            for (var k in extra) {
                o[k] = extra[k];
            }
        }
        try {
            if (type.indexOf('pointer') === 0 && window.PointerEvent) {
                e.dispatchEvent(new PointerEvent(type, o));
            } else if (type.indexOf('touch') === 0) {
                e.dispatchEvent(new Event(type, o));
            } else if (type === 'click' || type.indexOf('mouse') === 0) {
                e.dispatchEvent(new MouseEvent(type, o));
            } else {
                e.dispatchEvent(new Event(type, o));
            }
            return true;
        } catch (x) {
            return false;
        }
    }

    function scrollTo(e) {
        try {
            var r = rect(e);
            if (!r) {
                return;
            }
            if (r.top < 60 || r.bottom > (window.innerHeight || 800) - 60) {
                e.scrollIntoView({block: 'center', inline: 'center'});
            }
        } catch (x) {
            try {
                e.scrollIntoView();
            } catch (y) {
            }
        }
    }

    function tap(e) {
        if (!e) {
            return 'no-el';
        }
        scrollTo(e);
        var r = rect(e) || {left: 0, top: 0, width: 0, height: 0};
        var x = Math.round(r.left + r.width / 2);
        var y = Math.round(r.top + r.height / 2);
        var o = {clientX: x, clientY: y, screenX: x, screenY: y, button: 0, buttons: 1, pointerId: 1, pointerType: 'touch', isPrimary: true};
        try {
            if (e.focus && e.tagName !== 'BODY') {
                e.focus();
            }
        } catch (x0) {
        }
        fire(e, 'pointerover', o);
        fire(e, 'pointerenter', o);
        fire(e, 'pointerdown', o);
        fire(e, 'mousedown', o);
        fire(e, 'pointerup', o);
        fire(e, 'mouseup', o);
        fire(e, 'click', o);
        return 'ok:' + (e.tagName || '') + ' ' + x + ',' + y;
    }

    function clickable(e) {
        var n = e;
        for (var i = 0; i < 8 && n && n.nodeType === 1; i++) {
            var tag = String(n.tagName || '').toUpperCase();
            if (tag === 'A' || tag === 'BUTTON' || tag === 'LABEL' || tag === 'SUMMARY') {
                return n;
            }
            if (n.getAttribute && n.getAttribute('role') === 'button') {
                return n;
            }
            if (n.getAttribute && n.hasAttribute && n.hasAttribute('onclick')) {
                return n;
            }
            var st = gcs(n);
            if (st && (st.cursor === 'pointer' || st.cursor === 'hand') && tag !== 'HTML' && tag !== 'BODY') {
                return n;
            }
            n = n.parentNode;
        }
        return e;
    }

    function pick(kw) {
        var want = String(kw || '').trim().toLowerCase();
        if (!want) {
            return null;
        }
        var sel = 'a,button,[role="button"],input[type="submit"],input[type="button"],label,summary,[onclick],[tabindex]';
        var all = document.querySelectorAll(sel);
        var i = 0;
        var best = null;
        var bestScore = 0;
        for (i = 0; i < all.length; i++) {
            var e = all[i];
            if (!vis(e)) {
                continue;
            }
            var t = tx(e).toLowerCase();
            if (!t) {
                continue;
            }
            var sc = 0;
            if (t === want) {
                sc = 100;
            } else if (t.indexOf(want) === 0) {
                sc = 80;
            } else if (t.indexOf(want) >= 0) {
                sc = 60;
            } else if (want.length >= 2 && t.replace(/\s/g, '').indexOf(want.replace(/\s/g, '')) >= 0) {
                sc = 40;
            }
            if (!sc) {
                continue;
            }
            var r = rect(e);
            if (r) {
                var area = r.width * r.height;
                if (area > 0 && area < 60000) {
                    sc += 8;
                }
                if (r.top >= 0 && r.bottom <= (window.innerHeight || 800)) {
                    sc += 6;
                }
            }
            if (sc > bestScore) {
                bestScore = sc;
                best = e;
            }
        }
        return best;
    }

    function mainEl() {
        var cands = [];
        var i = 0;
        var sel = 'article,main,[role="main"],.markdown-body,.article-content,.post-content,#content,.content,.article';
        try {
            var a = document.querySelectorAll(sel);
            for (i = 0; i < a.length; i++) {
                if (vis(a[i])) {
                    cands.push(a[i]);
                }
            }
        } catch (x) {
        }
        var best = null;
        var bestLen = 0;
        for (i = 0; i < cands.length; i++) {
            var len = 0;
            try {
                len = String(cands[i].innerText || '').length;
            } catch (x2) {
                len = 0;
            }
            if (len > bestLen) {
                bestLen = len;
                best = cands[i];
            }
        }
        if (best && bestLen > 240) {
            return best;
        }
        return document.body;
    }

    function setVal(e, s) {
        var proto = null;
        try {
            if (window.HTMLTextAreaElement && e instanceof HTMLTextAreaElement) {
                proto = HTMLTextAreaElement.prototype;
            } else if (window.HTMLInputElement && e instanceof HTMLInputElement) {
                proto = HTMLInputElement.prototype;
            }
        } catch (x) {
        }
        var done = false;
        if (proto) {
            try {
                var d = Object.getOwnPropertyDescriptor(proto, 'value');
                if (d && d.set) {
                    d.set.call(e, s);
                    done = true;
                }
            } catch (x2) {
            }
        }
        if (!done) {
            try {
                e.value = s;
            } catch (x3) {
            }
        }
        fire(e, 'input');
        fire(e, 'change');
        try {
            e.dispatchEvent(new InputEvent('input', {bubbles: true, composed: true, data: s, inputType: 'insertText'}));
        } catch (x4) {
        }
    }

    T.pageTitle = function () {
        var t = String(document.title || '');
        if (!t) {
            var h = document.querySelector('h1');
            if (h) {
                t = tx(h).slice(0, 80);
            }
        }
        return t;
    };

    T.pageText = function (max) {
        var m = max ? Number(max) : 4000;
        if (!m || m < 100) {
            m = 4000;
        }
        var e = mainEl();
        var t = '';
        try {
            t = e ? String(e.innerText || '') : '';
        } catch (x) {
            t = '';
        }
        if (clean(t).length < 120) {
            try {
                t = document.body ? String(document.body.innerText || '') : t;
            } catch (x2) {
            }
        }
        t = clean(t);
        return t.length > m ? t.slice(0, m) : t;
    };

    T.pageHtml = function (sel, max) {
        var e = null;
        try {
            e = sel ? document.querySelector(sel) : null;
        } catch (x) {
            e = null;
        }
        if (!e) {
            e = mainEl();
        }
        var h = e ? String(e.outerHTML || '') : '';
        var m = max ? Number(max) : 4000;
        if (!m || m < 100) {
            m = 4000;
        }
        return h.length > m ? h.slice(0, m) : h;
    };

    T.pageLinks = function (max) {
        var lim = max ? Number(max) : 40;
        if (!lim || lim < 5) {
            lim = 40;
        }
        var a = document.querySelectorAll('a[href],button,[role="button"],input[type="submit"]');
        var o = [];
        var i = 0;
        for (i = 0; i < a.length && o.length < lim; i++) {
            if (!vis(a[i])) {
                continue;
            }
            var t = tx(a[i]);
            if (t.length > 46) {
                t = t.slice(0, 46) + '…';
            }
            var href = '';
            try {
                href = a[i].href || a[i].getAttribute('href') || '';
            } catch (x) {
                href = '';
            }
            if (href.indexOf('javascript:') === 0) {
                href = '';
            }
            if (href.length > 72) {
                href = href.slice(0, 72) + '…';
            }
            o.push('[' + (o.length + 1) + '] ' + (t.length ? t : a[i].tagName) + (href ? ' -> ' + href : ''));
        }
        return o.join('\n');
    };

    T.pageInfo = function () {
        var h = 0;
        try {
            h = (document.documentElement ? document.documentElement.scrollHeight : 0) || (document.body ? document.body.scrollHeight : 0);
        } catch (x) {
            h = 0;
        }
        return '标题：' + T.pageTitle() + '\n地址：' + String(location.href || '')
            + '\n滚动：' + Math.round(window.scrollY || 0) + ' / ' + Math.round(h || 0)
            + '\n可视：' + window.innerWidth + 'x' + window.innerHeight
            + '\n正文：' + T.pageText(200000).length + ' 字';
    };

    T.hit = function (x, y) {
        var e = null;
        try {
            e = document.elementFromPoint(Number(x), Number(y));
        } catch (x0) {
            e = null;
        }
        if (!e) {
            return 'nothing';
        }
        var s = gcs(e);
        return (e.tagName || '') + ' id=' + String(e.id || '-') + ' cls=' + String(e.className || '-').slice(0, 40)
            + ' pe=' + (s ? s.pointerEvents : '?') + ' txt=' + tx(e).slice(0, 30);
    };

    T.clickAt = function (x, y) {
        var e = null;
        try {
            e = document.elementFromPoint(Number(x), Number(y));
        } catch (x0) {
            e = null;
        }
        if (!e) {
            return 'no-el';
        }
        var c = clickable(e);
        var r = tap(c);
        return r + ' @' + (e.tagName || '');
    };

    T.clickText = function (kw) {
        var e = pick(kw);
        if (!e) {
            return 'no-match';
        }
        var t = tx(e).slice(0, 30);
        var r = tap(e);
        return r + ' ' + t;
    };

    T.clickSel = function (sel) {
        var e = null;
        try {
            e = document.querySelector(sel);
        } catch (x) {
            e = null;
        }
        if (!e) {
            return 'no-el';
        }
        return tap(e) + ' ' + tx(e).slice(0, 30);
    };

    T.visibleInputs = function () {
        var cand = document.querySelectorAll('textarea,input[type="text"],input[type="search"],input[type="email"],input[type="url"],input:not([type]),[contenteditable="true"],[role="textbox"]');
        var o = [];
        var i = 0;
        for (i = 0; i < cand.length; i++) {
            if (!vis(cand[i])) {
                continue;
            }
            var r = rect(cand[i]);
            o.push('[' + (o.length + 1) + '] ' + cand[i].tagName + ' id=' + String(cand[i].id || '-')
                + ' ph=' + String(cand[i].getAttribute('placeholder') || '').slice(0, 20)
                + ' @' + Math.round(r.left) + ',' + Math.round(r.top));
        }
        return o.join('\n');
    };

    T.typeInto = function (sel, text) {
        var e = null;
        if (sel) {
            try {
                e = document.querySelector(sel);
            } catch (x) {
                e = null;
            }
            if (!e) {
                var byPh = document.querySelectorAll('[placeholder]');
                var q = 0;
                for (q = 0; q < byPh.length; q++) {
                    if (String(byPh[q].getAttribute('placeholder') || '').indexOf(sel) >= 0 && vis(byPh[q])) {
                        e = byPh[q];
                        break;
                    }
                }
            }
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
            if (e.isContentEditable) {
                var ok = false;
                try {
                    document.execCommand('selectAll', false, null);
                    ok = document.execCommand('insertText', false, s);
                } catch (x2) {
                    ok = false;
                }
                if (!ok) {
                    e.innerText = s;
                    fire(e, 'input');
                }
            } else {
                setVal(e, s);
            }
            try {
                var r = rect(e);
                var y = r ? Math.round(r.top + r.height / 2) : 0;
                if (r && (y < 80 || y > (window.innerHeight || 800) - 80)) {
                    e.scrollIntoView({block: 'center'});
                }
            } catch (x3) {
            }
            return 'ok:' + (e.tagName || '') + ' ' + s.length + '字';
        } catch (err) {
            return 'err:' + err;
        }
    };

    T.send = function () {
        var a = document.activeElement;
        var d = {key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true, cancelable: true, composed: true};
        var typed = a && (a.tagName === 'TEXTAREA' || a.tagName === 'INPUT' || a.isContentEditable);
        if (typed) {
            try {
                a.dispatchEvent(new KeyboardEvent('keydown', d));
                a.dispatchEvent(new KeyboardEvent('keypress', d));
                a.dispatchEvent(new KeyboardEvent('keyup', d));
            } catch (x) {
            }
        }
        var btn = pick('发送') || pick('send') || pick('提交') || pick('回复');
        if (btn) {
            return tap(btn) + ' 发送键';
        }
        if (typed && a.form && typeof a.form.requestSubmit === 'function') {
            try {
                a.form.requestSubmit();
                return 'ok:requestSubmit';
            } catch (x2) {
            }
        }
        var form = document.querySelector('form');
        if (form && typeof form.requestSubmit === 'function') {
            try {
                form.requestSubmit();
                return 'ok:form';
            } catch (x3) {
            }
        }
        return typed ? '回车已发，但没找到发送键（可能没生效，先点一下输入框再发）' : 'no-focus';
    };

    T.find = function (kw) {
        var want = String(kw || '').trim();
        if (!want) {
            return 'no-kw';
        }
        try {
            var ok = window.find ? window.find(want, false, false, true) : false;
            if (ok) {
                return 'ok';
            }
        } catch (x) {
        }
        var e = pick(want);
        if (e) {
            scrollTo(e);
            return 'ok-scroll';
        }
        var body = document.body ? String(document.body.innerText || '') : '';
        if (body.indexOf(want) >= 0) {
            return 'has-but-hidden';
        }
        return 'no-match';
    };

    T.scrollBy = function (dy) {
        try {
            window.scrollBy(0, Number(dy) || 600);
            return 'ok:' + Math.round(window.scrollY || 0);
        } catch (e) {
            return 'err:' + e;
        }
    };

    T.overlay = function (title, body) {
        try {
            T.clearOverlay();
            var wrap = document.createElement('div');
            wrap.id = '__tyxy_tr';
            wrap.setAttribute('style', 'position:fixed;inset:0;z-index:2147483600;pointer-events:none;');
            var box = document.createElement('div');
            box.setAttribute('style', 'position:absolute;left:8px;right:8px;bottom:8px;top:64px;pointer-events:auto;'
                + 'background:rgba(10,14,18,0.95);color:#e8f6ef;border:1px solid rgba(120,255,210,0.35);'
                + 'border-radius:12px;padding:12px 12px 10px 12px;overflow:auto;font-size:15px;line-height:1.7;'
                + 'font-family:system-ui,sans-serif;box-shadow:0 8px 32px rgba(0,0,0,0.55);-webkit-overflow-scrolling:touch;');
            var hd = document.createElement('div');
            hd.setAttribute('style', 'font-weight:700;font-size:16px;margin-bottom:8px;color:#7dffcd;padding-right:120px;');
            hd.innerText = String(title || '译文');
            var bd = document.createElement('div');
            bd.setAttribute('style', 'white-space:pre-wrap;word-break:break-word;');
            bd.innerText = String(body == null ? '' : body);
            var bar = document.createElement('div');
            bar.setAttribute('style', 'position:absolute;right:8px;top:8px;display:flex;gap:6px;');
            var mini = document.createElement('div');
            mini.setAttribute('style', 'padding:4px 10px;border-radius:8px;background:rgba(255,255,255,0.12);'
                + 'color:#fff;font-size:13px;cursor:pointer;');
            mini.innerText = '缩';
            mini.onclick = function () {
                if (box.getAttribute('data-mini') === '1') {
                    box.setAttribute('data-mini', '0');
                    box.style.top = '64px';
                    bd.style.display = '';
                    mini.innerText = '缩';
                } else {
                    box.setAttribute('data-mini', '1');
                    box.style.top = 'auto';
                    box.style.height = '72px';
                    bd.style.display = 'none';
                    mini.innerText = '展';
                }
            };
            var cl = document.createElement('div');
            cl.setAttribute('style', 'padding:4px 10px;border-radius:8px;background:rgba(255,255,255,0.12);'
                + 'color:#fff;font-size:13px;cursor:pointer;');
            cl.innerText = '关';
            cl.onclick = function () {
                try {
                    wrap.parentNode.removeChild(wrap);
                } catch (e) {
                }
            };
            bar.appendChild(mini);
            bar.appendChild(cl);
            box.appendChild(hd);
            box.appendChild(bd);
            box.appendChild(bar);
            wrap.appendChild(box);
            document.body.appendChild(wrap);
            return '浮层已显示：' + String(title || '译文') + '（' + String(body == null ? '' : body).length + ' 字，点右上「缩」收起、「关」关掉）';
        } catch (e) {
            return 'err:' + e;
        }
    };

    T.clearOverlay = function () {
        var n = 0;
        try {
            var a = document.querySelectorAll('[id^="__tyxy"]');
            var i = 0;
            for (i = 0; i < a.length; i++) {
                if (a[i].parentNode) {
                    a[i].parentNode.removeChild(a[i]);
                    n++;
                }
            }
        } catch (e) {
        }
        return n > 0 ? ('清掉了 ' + n + ' 个浮层') : '没有浮层';
    };

    var JW = ['仅限必要项', '只接受必要项', '仅必要', '全部接受', '全部同意', '接受全部', '接受并关闭',
        '同意并继续', '我同意', '不同意', '取消', '关闭', '跳过', '以后再说', '稍后再说', '稍后', '知道了',
        '明白了', '好的', '好', '不用了', '不需要', '我再看看', '×', '✕', '✖',
        'Accept all', 'Reject all', 'Accept', 'Reject', 'Close', 'Skip', 'Cancel', 'Got it', 'Dismiss',
        'No thanks', 'Later', 'Decline', 'OK', 'Okay'];
    var JB = /删除|支付|付款|购买|下单|订阅|退出登录|注销|清空|重置|发送验证码|确认支付|开会员|升级|充值/;
    var OH = /cookie|consent|gdpr|privacy|notice|banner|guide|tour|onboard|welcome|sticker|emoji|ads|advert|promo|mask|backdrop/i;

    function jOver(n) {
        var p = n;
        for (var d = 0; d < 9 && p; d++) {
            try {
                var st = gcs(p);
                if (st && (st.position === 'fixed' || st.position === 'absolute')) {
                    var z = parseInt(st.zIndex, 10);
                    if (!isNaN(z) && z >= 5) {
                        return true;
                    }
                }
            } catch (e) {
            }
            try {
                var cls = String(p.className || '') + ' ' + String(p.id || '');
                if (OH.test(cls)) {
                    return true;
                }
            } catch (e2) {
            }
            p = p.parentElement || p.parentNode;
        }
        return false;
    }

    T.blockers = function (limit, dry) {
        var done = [];
        var words = JW.slice(0);
        try {
            var uj = window.__tyxyJunk;
            if (uj && uj.length) {
                words = words.concat(uj);
            }
        } catch (e0) {
        }
        var lim = limit > 0 ? limit : 3;
        var cands = document.querySelectorAll('button,[role="button"],[aria-label]');
        for (var i = 0; i < cands.length && done.length < lim; i++) {
            var e = cands[i];
            if (!e || e.disabled || e.offsetParent === null) {
                continue;
            }
            var r = null;
            try {
                r = e.getBoundingClientRect();
            } catch (e1) {
                continue;
            }
            if (!r || r.width < 8 || r.height < 8) {
                continue;
            }
            var allTxt = String((e.innerText || '') + ' ' + (e.getAttribute('aria-label') || '') + ' ' + (e.title || '')).replace(/\s+/g, ' ').trim();
            if (!allTxt || JB.test(allTxt)) {
                continue;
            }
            var hit = '';
            var arr = [String(e.innerText || ''), String(e.getAttribute('aria-label') || ''), String(e.title || '')];
            for (var c = 0; c < arr.length && !hit; c++) {
                var one = arr[c].replace(/\s+/g, ' ').trim();
                if (!one || one.length > 12) {
                    continue;
                }
                for (var k = 0; k < words.length; k++) {
                    if (one === words[k]) {
                        hit = one;
                        break;
                    }
                }
            }
            if (!hit || !jOver(e)) {
                continue;
            }
            if (dry) {
                done.push(hit);
                continue;
            }
            try {
                e.click();
                done.push(hit);
            } catch (e3) {
            }
        }
        return done;
    };

    T.blockList = function () {
        var d = T.blockers(9, true) || [];
        return JSON.stringify({ok: true, count: d.length, words: d});
    };

    T.clearJunk = function () {
        var n = 0;
        try {
            var a = document.querySelectorAll('[id^="__tyxy"],[class^="__tyxy"]');
            var i = 0;
            for (i = 0; i < a.length; i++) {
                if (a[i].parentNode) {
                    a[i].parentNode.removeChild(a[i]);
                    n++;
                }
            }
            var all = document.querySelectorAll('body > div');
            for (i = 0; i < all.length; i++) {
                var s = gcs(all[i]);
                if (!s) {
                    continue;
                }
                if (s.position === 'fixed' && s.zIndex && Number(s.zIndex) > 2147480000 && all[i].querySelector('[id^="__tyxy"]')) {
                    all[i].parentNode.removeChild(all[i]);
                    n++;
                }
            }
        } catch (e) {
        }
        if (document.body) {
            try {
                var bs = gcs(document.body);
                if (bs && (bs.overflow === 'hidden' || bs.pointerEvents === 'none')) {
                    document.body.style.overflow = '';
                    document.body.style.pointerEvents = '';
                }
            } catch (e2) {
            }
        }
        var bl = [];
        try {
            bl = T.blockers(3) || [];
        } catch (e3) {
            bl = [];
        }
        var head = (bl.length > 0 ? ('清掉挡路浮层 ' + bl.length + ' 个（' + bl.join(' / ') + '）') : '');
        var tail = (n > 0 ? ('清掉了 ' + n + ' 处残留（页面滚动与点击已恢复）') : '没有残留');
        return head.length > 0 ? (head + '；' + tail) : tail;
    };

    T.probe = function () {
        var o = {};
        try {
            o.t = T.pageTitle();
            o.u = String(location.href || '');
            o.len = T.pageText(300000).length;
            o.inputs = document.querySelectorAll('textarea,input[type="text"],input[type="search"],input:not([type]),[contenteditable="true"]').length;
            o.links = document.querySelectorAll('a[href],button,[role="button"]').length;
            o.ov = !!document.getElementById('__tyxy_tr');
            o.sy = Math.round(window.scrollY || 0);
            o.h = Math.round((document.documentElement ? document.documentElement.scrollHeight : 0) || 0);
            o.vw = window.innerWidth;
            o.vh = window.innerHeight;
            o.rs = document.readyState;
            var c = document.elementFromPoint(Math.round(window.innerWidth / 2), Math.round(window.innerHeight / 2));
            o.c = c ? (c.tagName + '#' + String(c.id || '-') + '.' + String(c.className || '-').slice(0, 24)) : 'none';
            var bs = document.body ? gcs(document.body) : null;
            o.bpe = bs ? bs.pointerEvents : '?';
            o.bov = bs ? bs.overflow : '?';
        } catch (e) {
            o.err = String(e);
        }
        try {
            return JSON.stringify(o);
        } catch (e2) {
            return '{"err":"json"}';
        }
    };

    T.each = function (sel, max) {
        try {
            var m = parseInt(max, 10);
            if (!m || m < 1) { m = 20; }
            if (m > 80) { m = 80; }
            var ns = document.querySelectorAll(sel);
            var out = [];
            var i;
            for (i = 0; i < ns.length && i < m; i++) {
                var e = ns[i];
                var t = (e.innerText || e.textContent || '').replace(/\s+/g, ' ').trim();
                if (t.length > 60) { t = t.slice(0, 60); }
                var h = e.getAttribute ? (e.getAttribute('href') || '') : '';
                var v = (e.value !== undefined && e.value !== null) ? String(e.value) : '';
                out.push(i + '|' + e.tagName.toLowerCase() + '|' + t + (h ? '|' + h : '') + (v ? '|v=' + v : ''));
            }
            if (!out.length) {
                return '无匹配：' + sel + '（共 ' + ns.length + ' 个）';
            }
            return out.join('\n');
        } catch (e) {
            return 'err:' + String(e);
        }
    };

    T.pick = function (sel, idx, attr) {
        try {
            var ns = document.querySelectorAll(sel);
            var n = parseInt(idx, 10);
            if (!n || n < 0) { n = 0; }
            if (!ns.length || n >= ns.length) {
                return '<无第' + n + '个，共' + ns.length + '>';
            }
            var e = ns[n];
            if (!attr || attr === 'text') {
                var t = (e.innerText || e.textContent || '').replace(/\s+/g, ' ').trim();
                return t;
            }
            if (attr === 'html') {
                return e.innerHTML;
            }
            if (attr === 'value') {
                return String(e.value === undefined ? '' : e.value);
            }
            if (attr === 'cls') {
                return String(e.className || '');
            }
            if (attr === 'num') {
                var m = ((e.innerText || e.textContent || '') + '').match(/-?\d+(\.\d+)?/);
                return m ? m[0] : '';
            }
            return String(e.getAttribute(attr) === null ? '<无此属性>' : e.getAttribute(attr));
        } catch (e) {
            return 'err:' + String(e);
        }
    };

    var __at = {parts: [], total: 0};

    T.pushChunk = function (i, total, part) {
        try {
            if (__at.total !== total || !__at.parts.length) {
                __at = {parts: [], total: total};
            }
            __at.parts[i] = part;
            return 1;
        } catch (e) {
            return 0;
        }
    };

    T.attachInfo = function () {
        try {
            var fs = document.querySelectorAll('input[type="file"]');
            var o = {n: fs.length, acc: '', multi: false, hidden: false};
            if (fs.length) {
                o.acc = fs[0].getAttribute('accept') || '';
                o.multi = !!fs[0].multiple;
                o.hidden = fs[0].offsetParent === null;
            }
            return JSON.stringify(o);
        } catch (e) {
            return '{"err":"' + String(e) + '"}';
        }
    };

    T.limit = function () {
        try {
            var e = document.querySelector('textarea:not([readonly])') || document.querySelector('[contenteditable="true"]');
            if (!e) {
                return '{"err":"noinput"}';
            }
            var ml = e.getAttribute ? e.getAttribute('maxlength') : null;
            var cur = e.value !== undefined && e.value !== null ? String(e.value).length : (e.innerText || '').length;
            return JSON.stringify({tag: e.tagName, maxlength: ml === null ? '' : ml, ce: !!e.isContentEditable, cur: cur});
        } catch (e2) {
            return '{"err":"' + String(e2) + '"}';
        }
    };

    T.finishAttach = function (name, mime) {
        window.__tyxyAttach = {ok: false, msg: 'running'};
        try {
            var s = __at.parts.join('');
            if (!s) {
                window.__tyxyAttach = {ok: false, msg: '没有收到文件内容'};
                return false;
            }
            var bin = atob(s);
            var u8 = new Uint8Array(bin.length);
            var i;
            for (i = 0; i < bin.length; i++) {
                u8[i] = bin.charCodeAt(i);
            }
            var f = new File([u8], name, {type: mime || 'application/octet-stream'});
            var fs = document.querySelectorAll('input[type="file"]');
            if (!fs.length) {
                window.__tyxyAttach = {ok: false, msg: '这一页没有文件输入框，先点页面的「+ / 附件」把上传口打开'};
                return false;
            }
            var ok = false;
            var j;
            for (j = 0; j < fs.length && !ok; j++) {
                try {
                    var dt = new DataTransfer();
                    dt.items.add(f);
                    fs[j].files = dt.files;
                    fs[j].dispatchEvent(new Event('input', {bubbles: true}));
                    fs[j].dispatchEvent(new Event('change', {bubbles: true}));
                    if (fs[j].files && fs[j].files.length > 0) {
                        ok = true;
                    }
                } catch (e1) {
                }
            }
            if (!ok) {
                window.__tyxyAttach = {ok: false, msg: '塞进文件框被拒（大小或类型不符）：' + f.size + 'B ' + (mime || '')};
                return false;
            }
            window.__tyxyAttach = {ok: true, msg: '已塞入 ' + name + ' ' + Math.round(f.size / 1024) + 'KB'};
            return true;
        } catch (e) {
            window.__tyxyAttach = {ok: false, msg: '拼装失败：' + String(e)};
            return false;
        }
    };

    T.attachCount = function () {
        try {
            var n = 0;
            n += document.querySelectorAll('[class*="file-item"]').length;
            n += document.querySelectorAll('[class*="fileItem"]').length;
            n += document.querySelectorAll('[class*="attachment"]').length;
            n += document.querySelectorAll('[class*="attach-card"]').length;
            return n;
        } catch (e) {
            return 0;
        }
    };

    T.enterChat = function () {
        var words = ['跳过', 'skip', '关闭', 'close', '知道了', 'got it'];
        var site = window.__tyxySite || {};
        var extra = site.enter || [];
        for (var x = 0; x < extra.length; x++) {
            words.push(String(extra[x]).toLowerCase());
        }
        var base = ['免费开始对话', '开始对话', '打开对话', '进入对话', '开始使用', '立即体验', '开始聊天', 'start chatting', 'open chat'];
        for (var b = 0; b < base.length; b++) {
            words.push(base[b]);
        }
        var cands = document.querySelectorAll('a[href],button,[role="button"]');
        var hit = null;
        function find(list, strict) {
            var only = strict ? ['跳过', 'skip'] : words;
            for (var i = 0; i < list.length; i++) {
                var e = list[i];
                if (e.offsetParent === null) {
                    continue;
                }
                var r = e.getBoundingClientRect();
                if (r.width < 24 || r.height < 12) {
                    continue;
                }
                var t = (e.innerText || e.getAttribute('aria-label') || '').toLowerCase().replace(/\s+/g, '');
                if (!t || t.length > 30) {
                    continue;
                }
                for (var w = 0; w < only.length; w++) {
                    if (strict ? t === only[w] : t.indexOf(only[w]) >= 0) {
                        return e;
                    }
                }
            }
            return null;
        }
        hit = find(cands, true);
        if (!hit) {
            hit = find(cands, false);
        }
        if (!hit) {
            var ta = document.querySelector('textarea,[contenteditable="true"]');
            if (ta) {
                return 'ready';
            }
            return 'none';
        }
        var href = hit.getAttribute && hit.getAttribute('href');
        try {
            hit.click();
        } catch (e2) {
        }
        return 'click:' + (href || (hit.innerText || '').slice(0, 12));
    }

    T.chatReady = function () {
        var ta = document.querySelector('textarea,[contenteditable="true"]');
        if (!ta) {
            return '0';
        }
        var bs = document.querySelectorAll('button,[role="button"]');
        for (var i = 0; i < bs.length; i++) {
            var e = bs[i];
            if (e.offsetParent === null) {
                continue;
            }
            var t = (e.innerText || e.getAttribute('aria-label') || '').replace(/\s+/g, '');
            if (t === '跳过' || t === 'Skip' || t === 'skip') {
                return 'onboard';
            }
        }
        return '1';
    }

    T.tech = function () {
        var vis = function (e) {
            if (!e) {
                return false;
            }
            try {
                if (e.offsetParent === null && getComputedStyle(e).position !== 'fixed') {
                    return false;
                }
                var r = e.getBoundingClientRect();
                if (r.width < 2 || r.height < 2) {
                    return false;
                }
                var c = getComputedStyle(e);
                if (c.visibility === 'hidden' || c.display === 'none') {
                    return false;
                }
                var o = parseFloat(c.opacity);
                if (!isNaN(o) && o <= 0.05) {
                    return false;
                }
                return true;
            } catch (x) {
                return false;
            }
        };
        var cnt = function (sels) {
            var n = 0;
            var i;
            for (i = 0; i < sels.length; i++) {
                try {
                    var c = document.querySelectorAll(sels[i]).length;
                    if (c > n) {
                        n = c;
                    }
                } catch (e1) {
                }
            }
            return n;
        };
        try {
            var s = window.__tyxySite || {};
            var ta = document.querySelector('textarea') || document.querySelector('[contenteditable="true"]') || document.querySelector('[role="textbox"]');
            var send = null;
            var lab = '';
            var bs = document.querySelectorAll('button,[role="button"]');
            var i;
            for (i = 0; i < bs.length; i++) {
                var b = bs[i];
                if (!vis(b)) {
                    continue;
                }
                var a = (b.getAttribute('aria-label') || '') + ' ' + (b.getAttribute('title') || '') + ' ' + ((b.innerText || '').length < 12 ? b.innerText : '');
                if (/发送|send|submit/i.test(a) && !b.disabled) {
                    send = b;
                    lab = a.replace(/\s+/g, ' ').trim().slice(0, 14);
                    break;
                }
            }
            var stop = null;
            for (i = 0; i < bs.length; i++) {
                var b2 = bs[i];
                var a2 = (b2.getAttribute('aria-label') || '') + ' ' + (b2.title || '');
                if (/停止生成|停止输出|stop generating/i.test(a2) && vis(b2) && !b2.disabled) {
                    stop = b2;
                    break;
                }
            }
            var q = '';
            var qs = s.quota || [];
            for (i = 0; i < qs.length; i++) {
                try {
                    var qe = document.querySelector(qs[i]);
                    if (qe) {
                        var m = (qe.textContent || '').replace(/\s+/g, '');
                        if (m) {
                            q = m.slice(0, 16);
                            break;
                        }
                    }
                } catch (e2) {
                }
            }
            if (!q) {
                var bd = document.body ? (document.body.innerText || '') : '';
                var mm = bd.match(/(?:还剩|剩余|还有|剩)\s*\d+\s*(?:条|次)/);
                if (mm) {
                    q = mm[0];
                }
            }
            return [
                'site=' + (s.k || '?'),
                'addr=' + location.href.slice(0, 90),
                'input=' + (vis(ta) ? 1 : 0),
                'send=' + (send ? 1 : 0) + (lab ? '(' + lab + ')' : ''),
                'gen=' + (stop ? 1 : 0),
                'user=' + cnt(s.user || []),
                'ai=' + cnt(s.ai || []),
                'quota=' + (q || '-')
            ].join(' | ');
        } catch (e) {
            return 'tech-err:' + e;
        }
    }

    T.openAttach = function () {
        try {
            var fs = document.querySelectorAll('input[type="file"]');
            if (fs.length) {
                return 'already:' + fs.length;
            }
            var ta = document.querySelector('textarea:not([readonly])') || document.querySelector('[contenteditable="true"]');
            if (!ta) {
                return 'no-input';
            }
            var box = ta.getBoundingClientRect();
            var bs = document.querySelectorAll('button,[role="button"],label');
            var i;
            var hit = null;
            for (i = 0; i < bs.length; i++) {
                var e = bs[i];
                if (e.offsetParent === null) {
                    continue;
                }
                var r = e.getBoundingClientRect();
                if (r.width < 8 || r.height < 8) {
                    continue;
                }
                var nearV = r.top > box.top - 60 && r.bottom < box.bottom + 60;
                if (nearV && r.left < box.left + 70) {
                    hit = e;
                    break;
                }
            }
            if (hit) {
                try {
                    hit.click();
                } catch (e1) {
                }
                return 'left:' + String(hit.className || hit.tagName).slice(0, 24);
            }
            var kw = ['附件', '上传', '文件', '图片', '添加', 'upload', 'file', 'attach', 'paperclip'];
            for (i = 0; i < bs.length; i++) {
                var g = bs[i];
                if (g.offsetParent === null) {
                    continue;
                }
                var t = ((g.getAttribute('aria-label') || '') + ' ' + (g.getAttribute('title') || '') + ' ' + (g.className || '') + ' ' + (g.innerText || '')).toLowerCase();
                var j;
                for (j = 0; j < kw.length; j++) {
                    if (t.indexOf(kw[j].toLowerCase()) >= 0) {
                        try {
                            g.click();
                        } catch (e2) {
                        }
                        return 'kw:' + kw[j];
                    }
                }
            }
            return 'no-button';
        } catch (e3) {
            return 'err:' + String(e3);
        }
    };

    T.openAttach2 = function () {
        try {
            var fs = document.querySelectorAll('input[type="file"]');
            if (fs.length) {
                return 'has:' + fs.length;
            }
            var kw = ['上传文件', '上传文档', '文件', '文档', 'txt', 'pdf', 'docx', 'upload file', 'document', 'attach file'];
            var ns = document.querySelectorAll('[role="menuitem"],li,button,div,span,a');
            var i, j;
            for (i = 0; i < ns.length; i++) {
                var e = ns[i];
                if (e.offsetParent === null) {
                    continue;
                }
                var t = (e.innerText || '').replace(/\s+/g, ' ').trim().toLowerCase();
                if (!t || t.length > 14) {
                    continue;
                }
                for (j = 0; j < kw.length; j++) {
                    if (t.indexOf(kw[j].toLowerCase()) >= 0) {
                        var r = e.getBoundingClientRect();
                        if (r.width < 20 || r.height < 12) {
                            continue;
                        }
                        try {
                            e.click();
                        } catch (e2) {
                        }
                        return 'menu:' + t.slice(0, 12);
                    }
                }
            }
            return 'no-menu';
        } catch (e4) {
            return 'err:' + String(e4);
        }
    };

    T.probeChat = function () {
        var o = {};
        try {
            var ta = document.querySelector('textarea:not([readonly])') || document.querySelector('[contenteditable="true"]');
            o.input = ta ? String(ta.tagName).toLowerCase() : 'none';
            o.ml = ta && ta.getAttribute ? String(ta.getAttribute('maxlength') || '') : '';
            o.cur = ta ? String(ta.value === undefined ? (ta.innerText || '') : ta.value).length : -1;
            var bs = [];
            var all = document.querySelectorAll('button,[role="button"]');
            var i;
            for (i = 0; i < all.length && bs.length < 14; i++) {
                if (all[i].offsetParent === null) {
                    continue;
                }
                var r = all[i].getBoundingClientRect();
                if (r.width < 6 || r.height < 6) {
                    continue;
                }
                bs.push(Math.round(r.left) + ',' + Math.round(r.top) + ' ' + String(all[i].className || all[i].getAttribute('aria-label') || '').slice(0, 16));
            }
            o.btn = bs;
            o.file = document.querySelectorAll('input[type="file"]').length;
            o.att = T.attachCount();
            o.reply = document.querySelectorAll('[class*="markdown"]').length;
            o.url = location.href;
        } catch (e) {
            o.err = String(e);
        }
        try {
            return JSON.stringify(o);
        } catch (e1) {
            return '{"err":"json"}';
        }
    };

    (function () {
        if (window.__tyxyAd === 0) {
            return;
        }
        var AD = /ads?|advert|sponsor|promo|popup|pop-?up|modal|banner|float(ing)?|backdrop|ad-|ad_|推广|广告/i;
        function adFixed(el) {
            try {
                var st = gcs(el);
                if (st && (st.position === 'fixed' || st.position === 'absolute')) {
                    var z = parseInt(st.zIndex, 10);
                    if (!isNaN(z) && z >= 5) {
                        return true;
                    }
                }
            } catch (e) {
            }
            return false;
        }
        function sweep() {
            try {
                var all = document.querySelectorAll('div,section,aside,iframe,ins,svg');
                for (var i = 0; i < all.length; i++) {
                    var el = all[i];
                    var cls = String(el.className || '') + ' ' + String(el.id || '') + ' '
                            + String(el.getAttribute && el.getAttribute('data-ad') || '') + ' '
                            + String(el.getAttribute && el.getAttribute('aria-label') || '');
                    if (!AD.test(cls) || !adFixed(el)) {
                        continue;
                    }
                    el.style.display = 'none';
                }
            } catch (e) {
            }
        }
        try {
            window.open = function () {
                return null;
            };
        } catch (e0) {
        }
        sweep();
        setInterval(sweep, 2500);
    })();

    return 'webcore:ok';
})();
