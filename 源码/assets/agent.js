(function () {
    if (window.__tyxy === 2 && window.Tyxy) {
        return;
    }
    window.__tyxy = 1;

    var aborted = false;
    var chunks = [];
    var chunkTotal = 0;

    function log(s) {
        try {
            TyxyAgent.log(String(s));
        } catch (e) {
        }
    }

    function sleep(ms) {
        return new Promise(function (r) {
            setTimeout(r, ms);
        });
    }

    var LEARN = 'tyxy_pick_v1';

    var PRESET = [
        {
            m: 'agent123.codenews.cc',
            n: 'Agent123',
            input: ['#user-input', 'textarea.input-box'],
            send: ['button.send-btn', '.send-btn'],
            box: '',
            mode: 'button.trigger-btn',
            model: 'button.model-btn',
            attach: '#select_datasets',
            reply: '.ai-content',
            tog: [{n: '普通对话', k: '普通对话'}, {n: '简单搜索', k: '简单搜索'}, {n: '联网搜索', k: '联网搜索'}, {n: '深度调研', k: '深度调研'}],
            newChat: 'button.new-chat',
            item: '.session-item',
            feat: ['普通对话', '简单搜索', '联网搜索', '深度调研', '知识库']
        },
        {
            m: 'codenews.cc',
            n: 'CodeNews',
            input: ['#textbox', 'textarea[placeholder*="回车发送"]', 'textarea'],
            send: ['#__tyxy_enter_only__'],
            box: '',
            mode: '',
            model: 'select#qa_type',
            attach: '#fileupload_btn',
            reply: '[class*="response"]',
            tog: [{n: '联网&深度调研', k: 'deepresearch'}, {n: '免费模型', k: '免费'}],
            newChat: '',
            item: '',
            feat: ['联网&深度调研', '免费模型', '文件上传']
        },
        {
            m: 'homiwork.com',
            n: 'Homi',
            input: ['#message-input', 'textarea.comp-ta'],
            send: ['#send-message-button', 'button.btn-generate'],
            box: '',
            mode: '',
            model: '',
            attach: 'button[aria-label="附加照片"]',
            reply: '.markdown-content',
            tog: [{n: '标准', k: '标准'}, {n: '高·深度回答', k: '高'}],
            newChat: '',
            item: '',
            feat: ['标准', '高·深度回答', '附加照片']
        },
        {
            m: 'gpt.me',
            n: 'GPT.me',
            input: ['#cg-input', 'textarea#cg-input'],
            send: ['button.cg-send', 'button#cg-send', '#cg-send', 'button[aria-label="发送"]'],
            box: '#cg-input',
            mode: '#cg-think',
            model: '#cg-model',
            attach: '#cg-attach',
            reply: '.cg-md',
            tog: [{n: '思考', k: '思考'}, {n: 'GPT-6 Luna', k: 'Luna'}, {n: 'GPT-6.1 Terra', k: 'Terra'}, {n: 'GPT-6 Sol', k: 'Sol'}],
            newChat: '#cg-new',
            item: '.cg-hist-item,.cg-item',
            feat: ['思考', '模型切换', '添加图片', '提示词库', '智能助手', '分享']
        },
        {
            m: 'nokeep.ai',
            n: 'nokeep',
            input: ['textarea.prompt-box__field', 'textarea'],
            send: ['button.send-pill[aria-label="发送"]', '.send-pill', 'button[type="submit"]'],
            box: '',
            mode: '',
            model: '',
            attach: '.plus-btn',
            reply: '.app-answer .md',
            tog: [],
            newChat: '',
            item: '',
            feat: ['添加到消息', '语音输入']
        },
        {
            m: 'chagpt.ai',
            n: 'ChaGPT',
            input: ['#chat-input', 'textarea#chat-input', 'div[contenteditable="true"]'],
            send: ['button[aria-label="发送"]', 'button[type="submit"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            reply: '.prose-chat',
            tog: [],
            newChat: '',
            item: '',
            feat: ['停止生成']
        },
        {
            m: 'doubao.com',
            n: '豆包',
            input: ['textarea[data-testid="chat_input_input"]', '[data-testid="chat_input_input"] [contenteditable="true"]', 'div.tiptap.ProseMirror'],
            send: ['[data-testid="chat_input_send_button"]', '[data-testid="chat_input"] button[aria-label="发送"]', 'button[aria-label="发送"]', '[data-testid="chat_input"] [class*="send"]'],
            box: '[data-testid="chat_input"]',
            mode: '[data-testid="chat_input_action_mode"]',
            model: '[data-testid="chat_input_action_model"]',
            attach: '[data-testid="upload_file_button"]',
            reply: '[data-testid="message_text_content"]',
            tog: [{n: '对话', k: '对话'}, {n: '工作·本地电脑', k: '本地电脑'}, {n: '工作·云电脑', k: '云电脑'}, {n: '快速', k: '快速'}, {n: '专家', k: '专家'}],
            newChat: '[data-testid="create_conversation_button"]',
            item: '[data-testid="conversation-list-v2-item"]',
            feat: ['深度思考', '联网搜索', '技能']
        },
        {
            m: 'yuanbao.tencent.com',
            n: '腾讯元宝',
            input: ['.ql-editor', 'div.ql-editor[contenteditable="true"]', 'div[contenteditable="true"]'],
            send: ['div[aria-label="发送"]', 'button[aria-label="发送"]', '[class*="SendButton_sendButton"]'],
            box: '',
            mode: '',
            model: '[aria-label="切换模型"]',
            reply: '[class*="hyc-content"]',
            tog: [{n: '快速回答', k: '快速回答'}, {n: '深度思考', k: '深度思考'}, {n: '专家模式', k: '专家模式'}, {n: 'AI 生图', k: 'AI 生图'}, {n: '深度研究', k: '深度研究'}, {n: 'PPT 生成', k: 'PPT 生成'}],
            attach: '[aria-label="添加"]',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网', '快速回答']
        },
        {
            m: 'deepseek.com',
            n: 'DeepSeek',
            input: ['textarea#chat-input', 'textarea[placeholder]'],
            send: ['[class*="send-btn"]', 'div[role="button"][aria-disabled="false"]', '._7436101', 'div[role="button"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            tog: [{n: '深度思考', k: '深度思考'}, {n: '智能搜索', k: '智能搜索'}],
            feat: ['深度思考', '智能搜索']
        },
        {
            m: 'kimi.com',
            n: 'Kimi',
            input: ['#chat-input-editor', 'div.chat-input-editor', '.chat-input-editor[contenteditable="true"]', '[contenteditable="true"]'],
            send: ['div.send-button', '[class*="send-button"]', '[class*="sendButton"]', '[class*="send"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            tog: [{n: '深度思考', k: '深度思考'}, {n: '联网搜索', k: '联网搜索'}],
            feat: ['深度思考', '联网搜索']
        },
        {
            m: 'moonshot.cn',
            n: 'Kimi',
            input: ['.chat-input-editor', 'div.chat-input-editor[contenteditable="true"]', '[contenteditable="true"]'],
            send: ['[class*="send"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网搜索']
        },
        {
            m: 'tongyi.aliyun.com',
            n: '通义',
            input: ['textarea[placeholder]', 'div[contenteditable="true"]'],
            send: ['[class*="operateBtn"]', '[class*="send"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            tog: [{n: '深度思考', k: '深度思考'}, {n: '联网搜索', k: '联网搜索'}],
            feat: ['深度思考', '联网搜索']
        },
        {
            m: 'tongyi.com',
            n: '通义',
            input: ['textarea[placeholder]', 'div[contenteditable="true"]'],
            send: ['[class*="operateBtn"]', '[class*="send"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网搜索']
        },
        {
            m: 'qianwen.com',
            n: '千问',
            input: ['[data-placeholder*="向千问提问"]', 'div[contenteditable="true"]', 'textarea'],
            send: ['[class*="send"]', 'button[aria-label*="发送"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            tog: [{n: '深度思考', k: '深度思考'}, {n: '联网搜索', k: '联网搜索'}, {n: '研究', k: '研究'}],
            feat: ['深度思考', '联网搜索', '研究', '向千问提问']
        },
        {
            m: ['chatglm.cn', 'chatglm.zhipuai.cn'],
            n: '智谱清言',
            input: ['textarea.el-textarea__inner', 'textarea[placeholder]', 'textarea'],
            send: ['button.send-button', '[aria-label="发送"]', '[class*="send-button"]', 'div[class*="send"]'],
            box: '',
            mode: '.mode-switch__item',
            model: 'button.think-mode-button',
            reply: '[class*="markdown"]',
            tog: [{n: 'GLM-5.3', k: 'GLM-5.3'}, {n: 'GLM-5.3-Flash', k: 'Flash'}, {n: '思考·快速', k: '快速'}, {n: '思考·深度', k: '深度'}, {n: '思考·极致', k: '极致'}],
            attach: '[aria-label="添加"]',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网搜索', '对话', '任务', '插件']
        },
        {
            m: 'chat.baidu.com',
            n: '文心',
            input: ['textarea#chat-textarea', 'textarea.ci-textarea', 'textarea'],
            send: ['img#ci-submit-button-ai', 'span.ci-submit-button', '.ci-submit-button-ai-active', '[class*="submit-button"]'],
            box: '',
            mode: '.ci-input-mode-wrapper',
            model: '[class*="ci-input-mode"]',
            attach: '',
            newChat: '',
            item: '',
            tog: [{n: '对话', k: '对话'}, {n: '任务', k: '任务'}],
            feat: ['深度思考', '联网', '对话', '任务', '更多', '知识库', '技能广场']
        },
        {
            m: 'yiyan.baidu.com',
            n: '文心一言',
            input: ['textarea#chat-textarea', 'textarea.ci-textarea', 'textarea'],
            send: ['img#ci-submit-button-ai', 'span.ci-submit-button', '.ci-submit-button-ai-active', '#sendBtn', '[class*="submit-button"]'],
            box: '',
            mode: '.ci-input-mode-wrapper',
            model: '[class*="ci-input-mode"]',
            attach: '',
            newChat: '',
            item: '',
            tog: [{n: '对话', k: '对话'}, {n: '任务', k: '任务'}],
            feat: ['深度思考', '联网', '对话', '任务']
        },
        {
            m: 'chatgpt.com',
            n: 'ChatGPT',
            input: ['#prompt-textarea', 'div[contenteditable="true"]'],
            send: ['[data-testid="send-button"]', 'button[aria-label*="Send"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网搜索']
        },
        {
            m: 'claude.ai',
            n: 'Claude',
            input: ['div[contenteditable="true"]', 'fieldset div[contenteditable="true"]'],
            send: ['button[aria-label*="Send"]', 'button[type="submit"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网搜索']
        },
        {
            m: 'gemini.google.com',
            n: 'Gemini',
            input: ['div.ql-editor', 'rich-textarea div[contenteditable="true"]'],
            send: ['button[aria-label*="Send"]', 'button.send-button'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网']
        },
        {
            m: 'grok.com',
            n: 'Grok',
            input: ['textarea', 'div[contenteditable="true"]'],
            send: ['button[type="submit"]', 'button[aria-label*="Submit"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网']
        },
        {
            m: 'x.ai',
            n: 'Grok',
            input: ['textarea', 'div[contenteditable="true"]'],
            send: ['button[type="submit"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网']
        },
        {
            m: 'qwen.ai',
            n: '千问',
            input: ['textarea.message-input-textarea', 'textarea.chat-input', 'textarea[placeholder]'],
            send: ['[class*="send"]', 'button[aria-label*="发送"]', 'button[aria-label*="Send"]'],
            box: '',
            mode: '',
            model: '',
            attach: '[class*="upload"]',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网搜索', '图片生成']
        },
        {
            m: 'hunyuan.tencent.com',
            n: '腾讯混元',
            input: ['.ql-editor', 'textarea[placeholder]', 'div[contenteditable="true"]'],
            send: ['[class*="send"]', 'button[aria-label*="发送"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网搜索']
        },
        {
            m: 'n.cn',
            n: '纳米AI',
            input: ['[class*="chat-input"]', 'textarea[placeholder]', 'div[contenteditable="true"]'],
            send: ['[class*="send"]', 'button[aria-label*="发送"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网', '智能体']
        },
        {
            m: 'tiangong.cn',
            n: '天工',
            input: ['.tiptap.ProseMirror', 'div.tiptap[contenteditable="true"]', 'div.ProseMirror[contenteditable="true"]'],
            send: ['[class*="send"]', 'button[aria-label*="发送"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网搜索', 'AI搜索']
        },
        {
            m: 'minimax.cn',
            n: 'MiniMax',
            input: ['div[data-testid="message-textarea"]', 'div.tiptap.ProseMirror', 'div[contenteditable="true"]'],
            send: ['[class*="send"]', 'button[aria-label*="发送"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网']
        },
        {
            m: 'minimaxi.com',
            n: 'MiniMax',
            input: ['div[data-testid="message-textarea"]', 'div.tiptap.ProseMirror', 'div[contenteditable="true"]'],
            send: ['[class*="send"]', 'button[aria-label*="发送"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网']
        },
        {
            m: ['stepfun.com', 'stepfun.cn', 'yuewen.cn'],
            n: '跃问',
            input: ['textarea[placeholder]', 'div[contenteditable="true"]'],
            send: ['[class*="send"]', 'button[aria-label*="发送"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网搜索']
        },
        {
            m: 'zhida.zhihu.com',
            n: '知乎直答',
            input: ['textarea[placeholder]', 'div[contenteditable="true"]'],
            send: ['[class*="send"]', 'button[aria-label*="发送"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['深度思考', '搜索']
        },
        {
            m: 'quark.sm.cn',
            n: '夸克',
            input: ['input[type="search"]', 'textarea', 'input'],
            send: ['[class*="send"]', '[class*="search-btn"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['深度思考', 'AI搜索']
        },
        {
            m: 'xfyun.cn',
            n: '讯飞星火',
            input: ['textarea[placeholder]', 'div[contenteditable="true"]'],
            send: ['[class*="send"]', 'button[aria-label*="发送"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网搜索']
        },
        {
            m: 'sensetime.com',
            n: '商量',
            input: ['textarea[placeholder]', 'div[contenteditable="true"]'],
            send: ['[class*="send"]', 'button[aria-label*="发送"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网']
        },
        {
            m: 'perplexity.ai',
            n: 'Perplexity',
            input: ['textarea', 'div[contenteditable="true"]'],
            send: ['button[aria-label*="Submit"]', 'button[type="submit"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['Pro搜索', '深度研究', '推理']
        },
        {
            m: ['copilot.microsoft', 'copilot.microsoft.com', 'copilot.microsoft365.com'],
            n: 'Copilot',
            input: ['textarea', 'div[contenteditable="true"]'],
            send: ['button[aria-label*="Submit"]', 'button[aria-label*="Send"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网']
        },
        {
            m: 'poe.com',
            n: 'Poe',
            input: ['textarea', 'div[contenteditable="true"]'],
            send: ['button[aria-label*="Send"]', 'button[type="submit"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['推理', '联网']
        },
        {
            m: 'mistral.ai',
            n: 'Mistral',
            input: ['textarea', 'div[contenteditable="true"]'],
            send: ['button[type="submit"]', 'button[aria-label*="Send"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['推理', '联网']
        },
        {
            m: 'z.ai',
            n: '智谱国际',
            input: ['textarea', 'div[contenteditable="true"]'],
            send: ['button[type="submit"]', '[class*="send"]'],
            box: '',
            mode: '',
            model: '',
            attach: '',
            newChat: '',
            item: '',
            feat: ['深度思考', '联网搜索']
        }
    ];

    function storeHost() {
        return String(location.host || 'x');
    }

    function presetOf() {
        var h = storeHost().toLowerCase();
        for (var i = 0; i < PRESET.length; i++) {
            var ms = PRESET[i].m;
            if (typeof ms === 'string') { ms = [ms]; }
            for (var j = 0; j < ms.length; j++) {
                if (h === ms[j] || h.slice(-(ms[j].length + 1)) === '.' + ms[j]) {
                    return PRESET[i];
                }
            }
        }
        return null;
    }

    function okEl(kind, e) {
        if (!e || !e.getBoundingClientRect) {
            return false;
        }
        var r = null;
        try {
            r = e.getBoundingClientRect();
        } catch (e0) {
            return false;
        }
        if (!r || r.width < 8 || r.height < 8) {
            return false;
        }
        if (kind === 'input' && r.width < 50) {
            return false;
        }
        if (r.bottom < -80 || r.top > innerHeight + 6000) {
            return false;
        }
        if (kind === 'send' && isStopBtn(e)) {
            return false;
        }
        return true;
    }

    function selHit(kind) {
        var arr = siteList(kind);
        if (!arr || !arr.length) {
            var p = presetOf();
            if (!p) {
                return null;
            }
            arr = p[kind];
        }
        if (!arr || !arr.length) {
            return null;
        }
        for (var i = 0; i < arr.length; i++) {
            var one = arr[i];
            if (!one) {
                continue;
            }
            try {
                var e = document.querySelector(one);
                if (okEl(kind, e)) {
                    return e;
                }
            } catch (er) {
            }
        }
        return null;
    }

    function learnedAll() {
        try {
            return JSON.parse(localStorage.getItem(LEARN) || '{}');
        } catch (e) {
            return {};
        }
    }

    function sigOf(el) {
        if (!el || !el.getAttribute) {
            return '';
        }
        var tag = String(el.tagName || '').toLowerCase();
        if (!tag) {
            return '';
        }
        var id = el.id;
        if (id && /^[A-Za-z][A-Za-z0-9_-]{0,40}$/.test(id)) {
            return '#' + id;
        }
        var dt = el.getAttribute('data-testid');
        if (dt) {
            return tag + '[data-testid="' + String(dt).replace(/"/g, '') + '"]';
        }
        var al = el.getAttribute('aria-label');
        if (al && al.length < 40) {
            return tag + '[aria-label="' + String(al).replace(/"/g, '') + '"]';
        }
        var ph = el.getAttribute('placeholder');
        if (ph && ph.length < 40) {
            return tag + '[placeholder]';
        }
        var cls = String(el.className && el.className.baseVal !== undefined ? el.className.baseVal : (el.className || '')).split(/\s+/);
        for (var i = 0; i < cls.length; i++) {
            var c = cls[i];
            if (!c || c.length < 3 || c.length > 40) {
                continue;
            }
            if (/^[0-9]/.test(c)) {
                continue;
            }
            if (/^(css|sc|jsx|emotion|styled)-/.test(c)) {
                continue;
            }
            return tag + '.' + c;
        }
        return tag;
    }

    function pick(kind) {
        var m = learnedAll();
        var host = storeHost();
        var one = m[host] ? m[host][kind] : '';
        if (one) {
            try {
                var e = document.querySelector(one);
                if (okEl(kind, e)) {
                    return e;
                }
            } catch (er) {
            }
        }
        var p = selHit(kind);
        if (p) {
            learn(kind, p);
            return p;
        }
        return null;
    }

    function learn(kind, el) {
        if (!el) {
            return;
        }
        if (kind === 'send' && isStopBtn(el)) {
            return;
        }
        var s = sigOf(el);
        if (!s || s.length < 2) {
            return;
        }
        var m = learnedAll();
        var host = storeHost();
        if (!m[host]) {
            m[host] = {};
        }
        if (m[host][kind] === s) {
            return;
        }
        m[host][kind] = s;
        try {
            localStorage.setItem(LEARN, JSON.stringify(m));
            log('记住本机这一站的' + (kind === 'send' ? '发送键' : '输入框') + '：' + s);
        } catch (er) {
        }
    }

    function chatEditor(n) {
        if (!n || !n.getAttribute) {
            return false;
        }
        var id = (n.getAttribute('id') || '').toLowerCase();
        var cl = '';
        try {
            cl = String(n.className || '').toLowerCase();
        } catch (e) {
            cl = '';
        }
        var all = id + ' ' + cl;
        if (all.indexOf('chat-textarea') >= 0 || all.indexOf('ci-textarea') >= 0) {
            return true;
        }
        if (all.indexOf('chat-input') >= 0 || all.indexOf('chatinput') >= 0 || all.indexOf('input-editor') >= 0) {
            return true;
        }
        return false;
    }

    function isSearchBox(n) {
        if (!n || !n.getAttribute) {
            return false;
        }
        if (chatEditor(n)) {
            return false;
        }
        var ty = (n.getAttribute('type') || '').toLowerCase();
        if (ty === 'search') {
            return true;
        }
        var nm = (n.getAttribute('name') || '').toLowerCase();
        var id = (n.getAttribute('id') || '').toLowerCase();
        if (nm === 'word' || nm === 'wd' || nm === 'q' || nm === 'query' || nm === 'kw') {
            return true;
        }
        if (id === 'kw' || id === 'kw2' || id === 'su' || id === 'chat-textarea-search') {
            return true;
        }
        var p = n;
        for (var d = 0; d < 3 && p; d++) {
            var c = ((p.className || '') + ' ' + (p.getAttribute && (p.getAttribute('data-role') || '') || '')).toLowerCase();
            if (c.indexOf('search') >= 0 || c.indexOf('sug') >= 0) {
                return true;
            }
            p = p.parentElement;
        }
        return false;
    }

    var badAt = 0;
    var badVal = '';
    var badUrl = '';

    function badPage() {
        var nb = Date.now();
        if (nb - badAt < 800 && badUrl === String(location.href || '')) {
            return badVal;
        }
        var v = badPage0();
        badAt = nb;
        badUrl = String(location.href || '');
        badVal = v;
        return v;
    }

    function badPage0() {
        try {
            var h = String(location.href || '');
            var ti = String(document.title || '');
            if (h.indexOf('chrome-error://') === 0 || h.indexOf('about:neterror') === 0) {
                return '网页没打开（浏览器错误页，不是网站本身）。断网、代理没通、或者这一站的地址已经换了，都会这样。先点「回首页」再试，还不行就换一站。';
            }
            if (/网页无法打开|This site can.t be reached|ERR_/.test(ti)) {
                return '网页没打开：' + ti.slice(0, 40);
            }
            var pth = String(location.pathname || '');
            var qs = String(location.search || '');
            var host = String(location.host || '');
            if (pth.indexOf('/search') >= 0 && /(^|[?&])(word|wd|q|query)=/.test(qs)) {
                var ed0 = null;
                try {
                    ed0 = document.querySelector('textarea#chat-textarea, .ci-textarea, [class*="ci-textarea"], [class*="chat-textarea"], [contenteditable="true"]');
                } catch (e3) {
                    ed0 = null;
                }
                if (!ed0) {
                    return '这一页是搜索结果页，不是对话页。在这儿打字会变成搜索，还容易把提示词带到地址栏里。先点「回首页」进到对话页再发。';
                }
            }
            var tx = '';
            try {
                tx = String((document.body && document.body.innerText) || '').slice(0, 1200);
            } catch (e2) {
                tx = '';
            }
            if (tx.length > 0 && !inputEl0()) {
                var se = document.querySelector('textarea#kw, .se-input, input#kw, #search-input');
                if (se) {
                    return '这一页是搜索引擎首页（那一栏是搜网页用的），不是 AI 对话页。往那儿打字会变成搜索。点「回首页」再试，或者换一站。';
                }
                var land = /立即下载|预约演示|企业版|官网|下载客户端|下载桌面|下载电脑版|产品介绍|联系我们/;
                var hit = 0;
                var kw = ['立即下载', '预约演示', '下载客户端', '下载电脑版', '下载桌面', '企业版', '试用', '了解更多'];
                for (var q = 0; q < kw.length; q++) {
                    if (tx.indexOf(kw[q]) >= 0) {
                        hit++;
                    }
                }
                if (land.test(tx) && hit >= 1 && tx.length < 1200) {
                    return '这一页是官网落地页，不是对话页（页面上没有可输入的框，只有下载/预约按钮）。点「回首页」再试；这个站的对话地址可能已经改了，可以先换到 DeepSeek 用着。';
                }
                if (tx.length < 700) {
                    return '这一页没有对话输入框，正文也只有几十上百字，像官网或介绍页。点「回首页」再试；还不行就换一站。';
                }
            }
            return '';
        } catch (e) {
            return '';
        }
    }

    function rectOf(n) {
        var r = n.getBoundingClientRect();
        if (r.width >= 120 && r.height >= 16) {
            return r;
        }
        var p = n.parentElement;
        for (var i = 0; i < 4 && p; i++) {
            var pr = p.getBoundingClientRect();
            if (pr.width > r.width || pr.height > r.height) {
                r = pr;
            }
            if (r.width >= 160 && r.height >= 24) {
                break;
            }
            p = p.parentElement;
        }
        return r;
    }

    function editableNode(n) {
        if (!n) {
            return null;
        }
        var tag = String(n.tagName || '').toLowerCase();
        if (tag === 'textarea') {
            return n;
        }
        if (tag === 'input') {
            var ty = String(n.getAttribute('type') || 'text').toLowerCase();
            if (ty === 'text' || ty === 'search' || ty === '') {
                return n;
            }
            return null;
        }
        if (n.getAttribute && n.getAttribute('contenteditable') === 'true') {
            return n;
        }
        if (n.getAttribute && n.getAttribute('role') === 'textbox') {
            return n;
        }
        try {
            var d = n.querySelector('textarea, [contenteditable="true"], [role="textbox"]');
            if (d && d.offsetParent !== null) {
                return d;
            }
        } catch (e) {
        }
        return null;
    }

    function inputEl0() {
        var hit = pick('input');
        if (hit) {
            return hit;
        }
        var list = document.querySelectorAll('textarea, [contenteditable="true"], [role="textbox"], [class*="ProseMirror"], [class*="ql-editor"], [class*="chat-input"], [class*="chatInput"], [class*="input-editor"]');
        var best = null;
        var bestY = -1e9;
        var bestA = 0;
        for (var i = 0; i < list.length; i++) {
            var n = list[i];
            if (n.offsetParent === null) {
                continue;
            }
            var cea = n.getAttribute ? n.getAttribute('contenteditable') : null;
            if (cea === 'false') {
                continue;
            }
            if (isSearchBox(n)) {
                continue;
            }
            var tg = editableNode(n);
            if (!tg) {
                continue;
            }
            if (isSearchBox(tg)) {
                continue;
            }
            var r0 = rectOf(n);
            if (r0.width < 60 || r0.height < 12) {
                continue;
            }
            if (r0.top < -20 || r0.top > innerHeight + 20) {
                continue;
            }
            var a = r0.width * Math.min(r0.height, 220);
            var y = r0.top;
            if (y > bestY + 40 || (Math.abs(y - bestY) <= 40 && a > bestA)) {
                bestY = y;
                bestA = a;
                best = tg;
            }
        }
        if (best) {
            return best;
        }
        var ta = document.querySelectorAll('textarea');
        for (var k = 0; k < ta.length; k++) {
            if (ta[k].offsetParent !== null) {
                return ta[k];
            }
        }
        return document.querySelector('textarea');
    }

    function watchInput(tries) {
        if (tries > 24) {
            var cu = '';
            try {
                cu = window.__tyxyChat || '';
            } catch (e) {
            }
            var here = '';
            try {
                here = location.href;
            } catch (e) {
            }
            if (cu && cu !== here && window.__tyxyAutoBack !== 1) {
                window.__tyxyAutoBack = 1;
                log('两分钟没输入框，自动切回上次那个对话：' + cu);
                try {
                    location.href = cu;
                    return;
                } catch (e) {
                }
            }
            log('等了两分钟还是没输入框，可能停在对话列表页；点「网页」进到某个对话里');
            return;
        }
        setTimeout(function () {
            var e = inputEl();
            if (e) {
                log('输入框后来出现了（页面刚渲染完），可以继续');
                return;
            }
            watchInput(tries + 1);
        }, 700);
    }

    function inputEl() {
        var e = inputEl0();
        if (e) {
            try {
                var r0 = e.getBoundingClientRect();
                if (r0.width > 40 && r0.height > 8) {
                    return e;
                }
            } catch (er) {
            }
        }
        var cands = document.querySelectorAll('[role="textbox"], [contenteditable="true"], [contenteditable=""]');
        var best = null;
        var bestY = -1;
        for (var i = 0; i < cands.length; i++) {
            var n = cands[i];
            if (!n || n.offsetParent === null) {
                continue;
            }
            var r = n.getBoundingClientRect();
            if (r.width < 60 || r.height < 12) {
                continue;
            }
            if (isSearchBox(n)) {
                continue;
            }
            if (r.top < innerHeight * 0.4) {
                continue;
            }
            var cy = r.top + r.height / 2;
            if (cy > bestY) {
                bestY = cy;
                best = n;
            }
        }
        if (best) {
            log('输入框兜底命中：' + String(best.tagName || '') + '.' + String(best.className || '').slice(0, 30));
            return best;
        }
        return e || null;
    }

    function composer() {
        var ta = inputEl();
        var e = ta;
        for (var i = 0; i < 4 && e; i++) {
            e = e.parentElement;
        }
        return e || document.body;
    }

    function isStopBtn(n) {
        if (!n) return false;
        var lab = flat((n.getAttribute('aria-label') || '') + ' ' + (n.innerText || '') + ' ' + (n.className || ''));
        return /停止|stop|中断|regenerat|重新生成|stop generation/i.test(lab);
    }

    function sendBtn0() {
        var hit = pick('send');
        if (hit) {
            return hit;
        }
        var root = composer();
        var c = root.querySelectorAll('[role="button"].ds-button--circle, .ds-button--circle');
        var best = null;
        var bx = -1;
        for (var i = 0; i < c.length; i++) {
            var n = c[i];
            if (n.offsetParent === null) {
                continue;
            }
            if (isStopBtn(n)) {
                continue;
            }
            if (n.querySelector('img')) {
                continue;
            }
            var r = n.getBoundingClientRect();
            if (r.width < 20 || r.width > 90) {
                continue;
            }
            if (r.right > bx) {
                bx = r.right;
                best = n;
            }
        }
        if (best) {
            return best;
        }
        var p = root.querySelectorAll('[role="button"].ds-button--primary');
        for (var j = p.length - 1; j >= 0; j--) {
            if (p[j].offsetParent !== null && !isStopBtn(p[j])) {
                return p[j];
            }
        }
        return null;
    }


    function sendBtn() {
        var b = sendBtn0();
        if (b && !b.disabled) {
            return b;
        }
        var root = composer();
        if (!root) {
            root = document.body;
        }
        var all = root.querySelectorAll('[role="button"], button');
        var kw = /发送|send|submit|提交/i;
        var best = null;
        var bestScore = -1;
        for (var i = 0; i < all.length; i++) {
            var host = all[i];
            if (!host || host.offsetParent === null || host.disabled) {
                continue;
            }
            if (isStopBtn(host)) {
                continue;
            }
            var r = host.getBoundingClientRect();
            if (r.width < 14 || r.height < 14) {
                continue;
            }
            if (r.top < innerHeight * 0.28) {
                continue;
            }
            var lab = flat((host.getAttribute('aria-label') || '') + ' ' + (host.innerText || '') + ' ' + (host.className || ''));
            if (!kw.test(lab)) {
                continue;
            }
            var score = 10000 + r.left + r.top / 10;
            if (score > bestScore) {
                bestScore = score;
                best = host;
            }
        }
        if (best) {
            var bk = 'fb|' + location.href + '|' + flat((best.getAttribute('aria-label') || '') + ' ' + (best.className || '')).slice(0, 40);
            if (window.__tyxyBtnKey !== bk) {
                window.__tyxyBtnKey = bk;
                log('发送键兜底命中：' + flat((best.getAttribute('aria-label') || '') + ' ' + (best.className || '')).slice(0, 40));
            }
            return best;
        }
        var ne = nearSend();
        if (ne) {
            var nk = 'nr|' + location.href + '|' + Math.round(ne.getBoundingClientRect().width) + 'x' + Math.round(ne.getBoundingClientRect().height);
            if (window.__tyxyBtnKey !== nk) {
                window.__tyxyBtnKey = nk;
                log('发送键按位置命中：输入框右侧那个小按钮');
            }
        }
        return ne;
    }

    function nearSend() {
        var ip = inputEl0();
        if (!ip) {
            return null;
        }
        var ir = rectOf(ip);
        var pool = document.querySelectorAll('button, [role="button"], [class*="send"], [class*="Send"], [class*="submit"], [class*="Submit"], svg, img');
        var best = null;
        var bs = 1e9;
        for (var i = 0; i < pool.length; i++) {
            var n = pool[i];
            if (!n || n.disabled) {
                continue;
            }
            if (isStopBtn(n)) {
                continue;
            }
            var rn0 = null;
            try {
                rn0 = n.getBoundingClientRect();
            } catch (en0) {
                rn0 = null;
            }
            if (!rn0 || rn0.width < 2 || rn0.height < 2) {
                continue;
            }
            if (n.getAttribute('aria-disabled') === 'true') {
                continue;
            }
            if (n.tagName && String(n.tagName).toLowerCase() === 'svg') {
                n = n.parentNode;
                if (!n || !n.getBoundingClientRect) {
                    continue;
                }
            }
            var r = n.getBoundingClientRect();
            if (r.width < 14 || r.width > 90 || r.height < 14 || r.height > 90) {
                continue;
            }
            if (r.top < ir.top - 30 || r.top > ir.bottom + 90) {
                continue;
            }
            if (r.left < ir.left + 40) {
                continue;
            }
            var d = Math.abs(r.top - ir.top) + Math.abs(r.left - ir.right);
            if (d < bs) {
                bs = d;
                best = n;
            }
        }
        return best;
    }

    function modeText() {
        var p = presetOf();
        var sels = p ? [p.mode, p.model] : [];
        sels.push('[aria-label*="模型"]', '[aria-label*="模式"]', '[class*="modelSwitcher"]', '[class*="model-switch"]');
        for (var i = 0; i < sels.length; i++) {
            if (!sels[i]) {
                continue;
            }
            try {
                var e = document.querySelector(sels[i]);
                if (!e || e.offsetParent === null) {
                    continue;
                }
                var t = flat(e.innerText || e.textContent || e.getAttribute('aria-label') || '');
                if (t.length > 0 && t.length <= 24) {
                    return t;
                }
            } catch (er) {
            }
        }
        return '';
    }

    function boxOf() {
        var p = presetOf();
        if (p && p.box) {
            try {
                var b = document.querySelector(p.box);
                if (b && b.offsetParent !== null) {
                    return b;
                }
            } catch (er) {
            }
        }
        var e = inputEl0();
        for (var i = 0; i < 6 && e && e.parentElement; i++) {
            e = e.parentElement;
            if (e.querySelectorAll('button, [role="button"]').length >= 2) {
                return e;
            }
        }
        return null;
    }

    function openerFor(kw) {
        var p = presetOf();
        var sels = [];
        if (!p) {
            return sels;
        }
        var mSel = p.model || '';
        var dSel = p.mode || '';
        if (/思考|推理|模型|快速|专家|模式|flash|glm|max|o1|r1/i.test(kw)) {
            if (mSel) {
                sels.push(mSel);
            }
            if (dSel) {
                sels.push(dSel);
            }
        } else if (/联网|搜索|对话|任务|分组|插件|技能|工具/.test(kw)) {
            if (dSel) {
                sels.push(dSel);
            }
            if (mSel) {
                sels.push(mSel);
            }
        } else {
            if (mSel) {
                sels.push(mSel);
            }
            if (dSel) {
                sels.push(dSel);
            }
        }
        return sels;
    }

    function toggleOpen(kw) {
        var q = flat(kw || '');
        if (!q) {
            return 'need-name';
        }
        var sels = openerFor(q);
        var b = boxOf();
        if (b) {
            var bs = b.querySelectorAll('button, [role="button"]');
            for (var i = 0; i < bs.length; i++) {
                var t = flat(bs[i].innerText || bs[i].textContent || bs[i].getAttribute('aria-label') || '');
                if (t.length > 0 && t.length <= 12 && bs[i].offsetParent !== null && /模式|模型|快速|思考|工具|more|More/.test(t)) {
                    sels.push(bs[i]);
                    break;
                }
            }
        }
        var el = null;
        for (var k = 0; k < sels.length; k++) {
            var s = sels[k];
            if (typeof s === 'string') {
                try {
                    var cand = document.querySelector(s);
                    if (cand && cand.offsetParent !== null) {
                        el = cand;
                        break;
                    }
                } catch (er2) {
                }
            } else if (s && s.offsetParent !== null) {
                el = s;
                break;
            }
        }
        if (!el) {
            return 'no-opener';
        }
        try {
            realClick(el);
        } catch (e1) {
            try {
                el.click();
            } catch (e2) {
            }
        }
        window.__tyxyTogKw = q;
        return 'opened [' + flat(el.innerText || el.getAttribute('aria-label') || '').slice(0, 16) + ']';
    }

    function togglePick(kw) {
        var q = flat(kw || window.__tyxyTogKw || '');
        if (!q) {
            return 'need-name';
        }
        var re = new RegExp(q.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'), 'i');
        var all = document.querySelectorAll('[role="menuitemradio"], [role="menuitem"], [role="option"], [role="switch"], [role="radio"], li, button, [role="button"], [class*="menu__row"], [class*="menu-item"], [class*="option"], [class*="item"]');
        var best = null;
        var bs = -1e9;
        for (var i = 0; i < all.length; i++) {
            var n = all[i];
            if (!n || n.offsetParent === null) {
                continue;
            }
            var r = n.getBoundingClientRect();
            if (r.width < 40 || r.height < 16 || r.width > 520) {
                continue;
            }
            var t = flat(n.innerText || n.textContent || '');
            if (!t || t.length > 40) {
                continue;
            }
            if (!re.test(t + ' ' + (n.getAttribute('aria-label') || ''))) {
                continue;
            }
            var role = String(n.getAttribute('role') || '');
            var sc = 500 - Math.min(t.length, 40);
            if (/menuitemradio|option|radio/i.test(role)) {
                sc += 600;
            } else if (/menuitem|switch/i.test(role)) {
                sc += 400;
            }
            if (/menu__row|menu-item|MenuItem/.test(String(n.className || ''))) {
                sc += 300;
            }
            if (sc > bs) {
                bs = sc;
                best = n;
            }
        }
        if (!best) {
            window.__tyxyTogKw = '';
            try {
                dismissModal();
            } catch (e3) {
            }
            return 'not-found';
        }
        var before = String(best.getAttribute('aria-checked') || best.getAttribute('data-state') || best.getAttribute('aria-selected') || '');
        try {
            realClick(best);
        } catch (e4) {
            try {
                best.click();
            } catch (e5) {
            }
        }
        var after = String(best.getAttribute('aria-checked') || best.getAttribute('data-state') || best.getAttribute('aria-selected') || '');
        window.__tyxyTogKw = '';
        return 'clicked [' + flat(best.innerText || best.getAttribute('aria-label') || '').slice(0, 22) + '] '
            + (before || '?') + ' -> ' + (after || '?');
    }

    function featName(n) {
        var t = flat(n.getAttribute('aria-label') || '');
        var x = flat(n.innerText || n.textContent || '');
        if (t.length > 0 && t.length <= 24) {
            if (x.length > 0 && x.length <= 24 && x !== t) {
                return (t + ' ' + x).slice(0, 24);
            }
            return t;
        }
        if (x.length > 0 && x.length <= 24) {
            return x;
        }
        return '';
    }

    function featSink(out, n, zone) {
        if (!n || !n.offsetParent) {
            return;
        }
        if (n.getAttribute('aria-hidden') === 'true') {
            return;
        }
        var r = n.getBoundingClientRect();
        if (r.width < 16 || r.height < 14 || r.width > 460) {
            return;
        }
        var name = featName(n);
        if (!name) {
            return;
        }
        if (/(展开侧边栏|收起|关闭|返回|删除|清空|退出|登录|注销)/.test(name)) {
            return;
        }
        var role = String(n.getAttribute('role') || '');
        var cls = String(n.className.baseVal !== undefined ? n.className.baseVal : n.className);
        for (var i = 0; i < out.length; i++) {
            if (out[i].t === name) {
                return;
            }
        }
        out.push({
            t: name,
            r: role,
            z: zone,
            c: cls.slice(0, 40),
            y: Math.round(r.top),
            x: Math.round(r.left),
            on: String(n.getAttribute('aria-checked') || n.getAttribute('aria-selected') || n.getAttribute('data-state') || '')
        });
    }

    function feats() {
        var out = [];
        var roots = [];
        var b = boxOf();
        if (b) {
            roots.push(b);
        }
        var cp = composer();
        if (cp && cp !== b) {
            roots.push(cp);
        }
        for (var ri = 0; ri < roots.length; ri++) {
            var bs = roots[ri].querySelectorAll('button, [role="button"], [role="switch"], label, [class*="trigger"], [class*="Trigger"]');
            for (var i = 0; i < bs.length; i++) {
                featSink(out, bs[i], 'bar');
            }
        }
        var panel = document.querySelectorAll('[class*="menu__row"], [class*="menu-item"], [role="menuitemradio"], [role="menuitem"], [role="option"]');
        for (var j = 0; j < panel.length; j++) {
            featSink(out, panel[j], 'menu');
        }
        var more = document.querySelectorAll('[class*="tool-icon"], [class*="toolIcon"], [class*="sender-"][class*="trigger"], [class*="SendButton"], [class*="send-button"]');
        for (var k = 0; k < more.length; k++) {
            featSink(out, more[k], 'tool');
        }
        var ip = inputEl0();
        var ir = ip ? ip.getBoundingClientRect() : null;
        if (ir) {
            for (var m0 = 0; m0 < out.length; m0++) {
                out[m0].d = Math.abs((out[m0].y || 0) - ir.top) + Math.abs((out[m0].x || 0) - ir.left) / 6;
            }
            out.sort(function (a, b) {
                return (a.d || 0) - (b.d || 0);
            });
        }
        return out;
    }

    function findFeat(name) {
        var q = flat(name || '');
        if (!q) {
            return null;
        }
        var list = feats();
        var i;
        for (i = 0; i < list.length; i++) {
            if (list[i].t === q) {
                return list[i];
            }
        }
        for (i = 0; i < list.length; i++) {
            if (list[i].t.indexOf(q) >= 0) {
                return list[i];
            }
        }
        return null;
    }

    function tapFeat(name) {
        var q = flat(name || '');
        if (!q) {
            return 'need-name';
        }
        var sw = togEl(q);
        if (sw) {
            var was = swOn(sw);
            try {
                realClick(sw);
            } catch (e1) {
                try {
                    sw.click();
                } catch (e2) {
                }
            }
            var now = swOn(sw);
            return 'toggled "' + q + '" ' + (was ? 'on' : 'off') + ' -> ' + (now ? 'on' : 'off');
        }
        var hit = findFeat(q);
        var target = null;
        if (hit) {
            var b0 = boxOf();
            var scope = hit.z === 'bar' && b0 ? b0 : document;
            var pool = scope.querySelectorAll('button, [role="button"], [role="switch"], [aria-pressed], [class*="toggle"], label, [class*="trigger"], [class*="Trigger"], [class*="menu__row"], [class*="menu-item"], [role="menuitemradio"], [role="menuitem"], [role="option"]');
            for (var i = 0; i < pool.length; i++) {
                var nm = featName(pool[i]);
                if (nm === hit.t || (nm.length > 0 && nm.indexOf(q) >= 0)) {
                    target = pool[i];
                    break;
                }
            }
        }
        if (!target) {
            var op = toggleOpen(q);
            if (op.indexOf('opened') !== 0) {
                var cyc = cycleTarget(q);
                if (cyc) {
                    var t0 = flat(cyc.innerText || cyc.getAttribute('aria-label') || '').slice(0, 22);
                    try {
                        realClick(cyc);
                    } catch (e3) {
                        try {
                            cyc.click();
                        } catch (e4) {
                        }
                    }
                    return 'cycled [' + t0 + '] -> ' + modeText();
                }
                return 'not-found';
            }
            window.__tyxyTapKw = q;
            return op + '|need-open';
        }
        var before = String(target.getAttribute('aria-checked') || target.getAttribute('aria-selected') || target.getAttribute('data-state') || '');
        var openBefore = document.querySelectorAll('[role="menuitemradio"], [role="menuitem"], [role="option"]').length;
        try {
            realClick(target);
        } catch (e1) {
            try {
                target.click();
            } catch (e2) {
            }
        }
        window.__tyxyTapKw = '';
        var after = String(target.getAttribute('aria-checked') || target.getAttribute('aria-selected') || target.getAttribute('data-state') || '');
        return 'tapped [' + flat(target.innerText || target.getAttribute('aria-label') || '').slice(0, 22) + '] '
            + (before || '?') + ' -> ' + (after || '?') + ' panel ' + openBefore + ' -> '
            + document.querySelectorAll('[role="menuitemradio"], [role="menuitem"], [role="option"]').length;
    }

    function togOn(k) {
        var ns = [];
        try {
            ns = document.querySelectorAll('.ds-toggle-button,[class*="toggle-button"],[role="switch"],[aria-pressed]');
        } catch (e) {
            return null;
        }
        for (var i = 0; i < ns.length; i++) {
            var e = ns[i];
            var t = flat((e.innerText || '') + ' ' + (e.getAttribute('aria-label') || ''));
            if (t.indexOf(k) < 0) {
                continue;
            }
            var ap = e.getAttribute('aria-pressed');
            if (ap === null) {
                ap = e.getAttribute('aria-checked');
            }
            if (ap === 'true') {
                return true;
            }
            if (ap === 'false') {
                return false;
            }
            var c = (e.className || '').toString();
            return c.indexOf('selected') >= 0 || c.indexOf('active') >= 0;
        }
        return null;
    }

    var TOG_NOISE = ['发送', '发送消息', '添加', '更多', '上传', '语音', '语音输入', '表情', '收起', '展开', '关闭', '最小化', '复制', '分享', '点赞', '踩', '重新生成', '停止', '新建', '新对话'];

    function togScan() {
        var out = [];
        var seen = {};
        var ip = inputEl0();
        var ir = ip ? rectOf(ip) : null;
        var pool = document.querySelectorAll('[aria-pressed], [role="switch"], [class*="toggle"], [class*="Toggle"], [class*="switch"], [class*="Switch"], [class*="chip"], [class*="Chip"], [class*="tab"]');
        for (var i = 0; i < pool.length && out.length < 14; i++) {
            var n = pool[i];
            if (!n || n.offsetParent === null) {
                continue;
            }
            var r = n.getBoundingClientRect();
            if (r.width < 12 || r.height < 10) {
                continue;
            }
            if (ir && (r.top < ir.top - 300 || r.top > ir.bottom + 300)) {
                continue;
            }
            var t = flat((n.innerText || '') + ' ' + (n.getAttribute('aria-label') || '') + ' ' + (n.getAttribute('title') || ''));
            if (t.length < 1 || t.length > 14) {
                continue;
            }
            var bad = false;
            for (var q = 0; q < TOG_NOISE.length; q++) {
                if (t === TOG_NOISE[q]) {
                    bad = true;
                }
            }
            if (bad || seen[t]) {
                continue;
            }
            seen[t] = 1;
            out.push({n: t, k: t, on: swOn(n), src: 'page'});
        }
        return out;
    }

    function togs() {
        var p = presetOf();
        var out = [];
        var seen = {};
        var pg = [];
        try {
            pg = togScan();
        } catch (e) {
            pg = [];
        }
        for (var j = 0; j < pg.length; j++) {
            seen[pg[j].k] = 1;
            out.push(pg[j]);
        }
        if (p && p.tog) {
            for (var i = 0; i < p.tog.length; i++) {
                var k = p.tog[i].k;
                if (seen[k]) {
                    continue;
                }
                var on = togOn(k);
                out.push({n: p.tog[i].n, k: k, on: on, src: 'preset'});
            }
        }
        return out;
    }

    var TAIL_NOISE = ['复制', '点赞', '点踩', '分享', '重新生成', '停止生成', '收起', '展开', '换一换',
        '深度思考', '联网搜索', '新对话', '登录', '注册', '语音输入', '上传文件', '发送'];

    function cleanTail(t) {
        var out = String(t || '');
        var lines = out.split('\n');
        var keep = [];
        for (var j = 0; j < lines.length; j++) {
            var l = lines[j].trim();
            if (l.length === 0) {
                continue;
            }
            if (l.length <= 6) {
                var skip = false;
                for (var i = 0; i < TAIL_NOISE.length; i++) {
                    if (l === TAIL_NOISE[i]) {
                        skip = true;
                        break;
                    }
                }
                if (skip) {
                    continue;
                }
            }
            if (l.indexOf('内容由AI生成') >= 0 || l.indexOf('仅供参考') >= 0) {
                continue;
            }
            keep.push(l);
        }
        return keep.join('\n').trim();
    }

    function rawTail() {
        var t = '';
        try {
            t = String(document.body.innerText || document.body.textContent || '');
        } catch (e) {
            return '';
        }
        if (t.length === 0) {
            return '';
        }
        var sent = String(window.__tyxySent || '').trim();
        if (sent.length >= 4) {
            var key = sent.slice(0, 60);
            var i = t.lastIndexOf(key);
            if (i >= 0) {
                t = t.slice(i + key.length);
            }
        }
        t = cleanTail(t);
        if (t.length === 0) {
            return '';
        }
        if (t.length > 3000) {
            var hasTag = /<[a-zA-Z][a-zA-Z0-9]{1,20}[\s\/>]/.test(t.slice(t.length - 3000));
            t = hasTag ? t.slice(t.length - 3000) : t.slice(t.length - 1200);
        }
        return t;
    }

    function guessReply() {
        var ip = null;
        try {
            ip = inputEl0();
        } catch (e) {
            ip = null;
        }
        var nodes = null;
        try {
            nodes = document.querySelectorAll('div,article,section');
        } catch (e2) {
            return '';
        }
        var best = '';
        var bestLen = 0;
        var bestDepth = -1;
        var bestEl = null;
        for (var i = 0; i < nodes.length; i++) {
            var e = nodes[i];
            var rr = null;
            try {
                rr = e.getBoundingClientRect();
            } catch (e5) {
                rr = null;
            }
            if (!rr || rr.width < 2 || rr.height < 2) {
                continue;
            }
            if (e.children.length > 60) {
                continue;
            }
            if (ip && (e === ip || (e.contains && e.contains(ip)))) {
                continue;
            }
            var na = 0;
            try {
                na = e.querySelectorAll('a').length;
            } catch (e3) {
                na = 0;
            }
            if (na > 6) {
                continue;
            }
            var t = '';
            try {
                t = String(e.innerText || '').trim();
            } catch (e4) {
                t = '';
            }
            if (t.length < 16 || t.length > 9000) {
                continue;
            }
            if (isUserNode(e)) {
                continue;
            }
            var depth = 0;
            var q = e;
            while (q) {
                depth++;
                q = q.parentElement;
            }
            if (t.length > bestLen * 1.15 || (t.length >= bestLen * 0.85 && depth > bestDepth)) {
                best = t;
                bestLen = t.length;
                bestDepth = depth;
                bestEl = e;
            }
        }
        try {
            window.__tyxyBestEl = bestEl;
        } catch (e6) {
        }
        if (best.length >= 16) {
            return best;
        }
        return rawTail();
    }

    function cycleTarget(q) {
        var p = presetOf();
        var sels = [];
        if (p && p.model) {
            sels.push(p.model);
        }
        if (p && p.mode) {
            sels.push(p.mode);
        }
        for (var i = 0; i < sels.length; i++) {
            try {
                var e = document.querySelector(sels[i]);
                if (e && e.offsetParent !== null) {
                    var t = flat(e.innerText || e.getAttribute('aria-label') || '');
                    if (t && t.indexOf(q) >= 0) {
                        return e;
                    }
                }
            } catch (er) {
            }
        }
        return null;
    }

    function flat(s) {
        return String(s === null || s === undefined ? '' : s).replace(/\s+/g, ' ').trim();
    }

    function val(el) {
        if (!el) {
            return '';
        }
        if (el.value !== null && el.value !== undefined) {
            return String(el.value);
        }
        return String(el.textContent || '');
    }

    var _btAt = 0;
    var _btVal = '';

    function bodyText() {
        var now = Date.now();
        if (_btAt > 0 && now - _btAt < 220) {
            return _btVal;
        }
        try {
            _btVal = flat(document.body ? document.body.innerText : '');
            _btAt = now;
            return _btVal;
        } catch (e) {
            return '';
        }
    }

    function piecesOf(text) {
        var t = String(text).replace(/```[\s\S]*?```/g, ' ').replace(/[*_`#>~\[\]()|]/g, ' ');
        var out = [];
        var re = /[A-Za-z0-9\u4e00-\u9fa5]{6,40}/g;
        var m;
        while ((m = re.exec(t)) && out.length < 4) {
            var p = m[0].length > 18 ? m[0].substring(0, 18) : m[0];
            if (out.indexOf(p) < 0) {
                out.push(p);
            }
        }
        if (!out.length) {
            var f = t.replace(/\s+/g, '');
            if (f.length) {
                out.push(f.substring(0, Math.min(12, f.length)));
            }
        }
        return out;
    }

    function sampleOf(text) {
        var t = flat(text);
        return t.length <= 24 ? t : t.substring(0, 24);
    }

    function countOf(hay, needle) {
        if (!hay || !needle) {
            return 0;
        }
        var n = 0;
        var i = 0;
        while (true) {
            var j = hay.indexOf(needle, i);
            if (j < 0) {
                break;
            }
            n++;
            i = j + needle.length;
        }
        return n;
    }

    function modalEls() {
        var out = [];
        try {
            var sels = ['[role="dialog"]', '[class*="modal"]', '[class*="Modal"]', '[class*="dialog"]',
                '[class*="Dialog"]', '[class*="mask"]', '[class*="Mask"]', '[class*="overlay"]', '[class*="Overlay"]'];
            for (var s = 0; s < sels.length; s++) {
                var ns = document.querySelectorAll(sels[s]);
                for (var i = 0; i < ns.length; i++) {
                    var n = ns[i];
                    if (n.offsetParent === null) {
                        continue;
                    }
                    var r = n.getBoundingClientRect();
                    if (r.width < 200 || r.height < 200) {
                        continue;
                    }
                    var dup = false;
                    for (var j = 0; j < out.length; j++) {
                        if (out[j] === n) {
                            dup = true;
                            break;
                        }
                    }
                    if (!dup) {
                        out.push(n);
                    }
                }
            }
        } catch (e) {
        }
        return out;
    }

    function dismissModal() {
        var ms = modalEls();
        if (!ms.length) {
            return 'none';
        }
        for (var i = 0; i < ms.length; i++) {
            var tt = flat(ms[i].textContent || '').slice(0, 300);
            if (/登录|登陆|验证码|人机验证|安全验证|扫码|sign in|log in|verify/i.test(tt)) {
                log('弹层像是登录/验证，不自动关');
                return 'need-login';
            }
        }
        for (var i = 0; i < ms.length; i++) {
            var root = ms[i];
            var btns = root.querySelectorAll('button,[role="button"],span,div');
            for (var j = 0; j < btns.length; j++) {
                var t = flat(btns[j].textContent || '');
                if (t === '取消' || t === '关闭' || t === 'Cancel' || t === 'Close' || t === '×' || t === '取消选择' || t === '跳过' || t === 'Skip' || t === 'skip' || t === '知道了' || t === 'Got it') {
                    realClick(btns[j]);
                    log('关掉了弹层（点了「' + t + '」）');
                    return 'closed';
                }
            }
        }
        try {
            var ev = new KeyboardEvent('keydown', {key: 'Escape', code: 'Escape', keyCode: 27, which: 27, bubbles: true});
            (document.activeElement || document.body).dispatchEvent(ev);
            document.dispatchEvent(ev);
            log('发了 ESC，试着关弹层');
            return 'closed';
        } catch (e) {
        }
        return 'failed';
    }

    var JUNK_WORDS = ['仅限必要项', '只接受必要项', '仅必要', '全部接受', '全部同意', '接受全部', '接受并关闭',
        '同意并继续', '我同意', '不同意', '取消', '关闭', '跳过', '以后再说', '稍后再说', '稍后', '知道了',
        '明白了', '好的', '好', '不用了', '不需要', '我再看看', '×', '✕', '✖',
        'Accept all', 'Reject all', 'Accept', 'Reject', 'Close', 'Skip', 'Cancel', 'Got it', 'Dismiss',
        'No thanks', 'Later', 'Decline', 'OK', 'Okay'];

    var JUNK_BAD = /删除|支付|付款|购买|下单|订阅|退出登录|注销|清空|重置|发送验证码|确认支付|开会员|升级|充值/;

    var OVERLAY_HINT = /cookie|consent|gdpr|privacy|notice|banner|guide|tour|onboard|welcome|sticker|emoji|ads|advert|promo|mask|backdrop/i;

    function inOverlay(n) {
        var p = n;
        for (var d = 0; d < 9 && p; d++) {
            try {
                var st = window.getComputedStyle(p);
                if (st.position === 'fixed' || st.position === 'absolute') {
                    var z = parseInt(st.zIndex, 10);
                    if (!isNaN(z) && z >= 5) {
                        return true;
                    }
                }
            } catch (e) {
            }
            try {
                var cls = String(p.className || '') + ' ' + String(p.id || '') + ' ' + String(p.getAttribute ? (p.getAttribute('role') || '') : '');
                if (OVERLAY_HINT.test(cls)) {
                    return true;
                }
            } catch (e2) {
            }
            p = p.parentElement;
        }
        return false;
    }

    function clearBlockers(limit, dry) {
        var done = [];
        var words = JUNK_WORDS.slice(0);
        try {
            var sj = window.__tyxySite && window.__tyxySite.junk;
            if (sj && sj.length) {
                words = words.concat(sj);
            }
            var se = window.__tyxySite && window.__tyxySite.enter;
            if (se && se.length) {
                for (var se1 = 0; se1 < se.length; se1++) {
                    var sw = String(se[se1] || '');
                    if (/^(跳过|开始|进入|立即|免费|打开对话)/.test(sw)) {
                        words.push(sw);
                    }
                }
            }
        } catch (e0) {
        }
        try {
            var uj = window.__tyxyJunk;
            if (uj && uj.length) {
                words = words.concat(uj);
            }
        } catch (e0j) {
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
            var allTxt = flat((e.innerText || '') + ' ' + (e.getAttribute('aria-label') || '') + ' ' + (e.title || ''));
            if (!allTxt) {
                continue;
            }
            if (JUNK_BAD.test(allTxt)) {
                continue;
            }
            var hit = '';
            var candsT = [];
            candsT.push(flat(e.innerText || ''));
            candsT.push(flat(e.getAttribute('aria-label') || ''));
            candsT.push(flat(e.title || ''));
            for (var c0 = 0; c0 < candsT.length && !hit; c0++) {
                var one0 = candsT[c0];
                if (!one0 || one0.length > 12) {
                    continue;
                }
                for (var k = 0; k < words.length; k++) {
                    if (one0 === words[k]) {
                        hit = one0;
                        break;
                    }
                }
            }
            if (!hit) {
                continue;
            }
            if (!inOverlay(e)) {
                continue;
            }
            try {
                if (blockedClick(e)) {
                    continue;
                }
            } catch (e2) {
            }
            if (dry) {
                done.push(hit);
                continue;
            }
            try {
                realClick(e);
                done.push(hit);
            } catch (e3) {
            }
        }
        if (done.length && !dry) {
            log('清掉挡路的浮层：' + done.join(' / '));
        }
        return done;
    }

    var nukeAt = 0;
    var wT = 0;
    var wOff = false;
    var wTimer = 0;

    var shareAt = 0;
    var shareHit = null;

    function shareFeature(n) {
        try {
            var s = String(n.className || '') + ' ' + (n.getAttribute('aria-label') || '') + ' '
                + (n.getAttribute('title') || '') + ' ' + (n.getAttribute('data-testid') || '');
            if (/share|分享|create.?share|创建链接/i.test(s)) {
                return true;
            }
            var u = n.querySelector ? n.querySelector('use') : null;
            if (u) {
                var h = u.getAttribute('xlink:href') || u.getAttribute('href') || '';
                if (/share/i.test(h)) {
                    return true;
                }
            }
        } catch (e) {
        }
        return false;
    }

    function findShare() {
        try {
            var ms = modalEls();
            for (var i = 0; i < ms.length; i++) {
                var t = flat(ms[i].textContent || '');
                if (t.indexOf('创建分享链接') >= 0 || t.indexOf('分享对话') >= 0) {
                    return ms[i];
                }
                if (t.indexOf('选择对话') >= 0 && t.indexOf('全选') >= 0) {
                    return ms[i];
                }
            }
        } catch (e) {
        }
        try {
            var body = document.body;
            if (!body) {
                return null;
            }
            var all = flat(body.innerText || '');
            if (all.indexOf('创建分享链接') < 0 && !(all.indexOf('选择对话') >= 0 && all.indexOf('全选') >= 0)) {
                return null;
            }
            var ns = document.querySelectorAll('div,section,main,form,article');
            var best = null;
            for (var i = 0; i < ns.length; i++) {
                var n = ns[i];
                if (n.offsetParent === null) {
                    continue;
                }
                if (n.getBoundingClientRect().width < innerWidth * 0.6) {
                    continue;
                }
                var tx = flat(n.textContent || '');
                if (tx.length > 30000) {
                    continue;
                }
                if (tx.indexOf('创建分享链接') >= 0 || (tx.indexOf('选择对话') >= 0 && tx.indexOf('全选') >= 0)) {
                    best = n;
                }
            }
            if (best) {
                return best;
            }
            var bs = body.querySelectorAll('*');
            for (var j = 0; j < bs.length; j++) {
                var m = bs[j];
                if (m.children.length > 0 || m.offsetParent === null) {
                    continue;
                }
                var tt = flat(m.textContent || '');
                if (tt === '创建分享链接' || tt === '选择对话') {
                    var up = m.parentNode;
                    for (var d = 0; d < 6 && up && up !== body; d++) {
                        if (up.getBoundingClientRect().width > innerWidth * 0.8) {
                            return up;
                        }
                        up = up.parentNode;
                    }
                }
            }
        } catch (e2) {
        }
        return null;
    }

    function sharePanel(fresh) {
        var now = Date.now();
        if (!fresh && now - shareAt < 280) {
            return shareHit;
        }
        shareAt = now;
        shareHit = findShare();
        return shareHit;
    }

    function injectShareCss() {
        try {
            if (document.getElementById('tyxy-share-css')) {
                return;
            }
            var st = document.createElement('style');
            st.id = 'tyxy-share-css';
            st.textContent = 'button[aria-label*="分享"],button[aria-label*="share"],[role="button"][aria-label*="分享"],[role="button"][aria-label*="share"],button[class*="share"],[role="button"][class*="share"],a[href*="/share"]{display:none !important;}';
            (document.head || document.documentElement).appendChild(st);
        } catch (e) {
        }
    }

    function nukeShare() {
        var now = Date.now();
        if (now - nukeAt < 1400) {
            return 0;
        }
        nukeAt = now;
        injectShareCss();
        var n0 = 0;
        try {
            var ns = document.querySelectorAll('button,[role="button"],a');
            for (var i = 0; i < ns.length; i++) {
                var n = ns[i];
                if (n.__tyxyOff) {
                    continue;
                }
                if (n.offsetParent === null) {
                    continue;
                }
                var tx = flat(n.innerText || n.textContent || '');
                if (tx.length > 12) {
                    continue;
                }
                if (shareFeature(n) || tx === '分享' || tx === 'Share') {
                    n.__tyxyOff = 1;
                    n.style.setProperty('display', 'none', 'important');
                    n.style.setProperty('pointer-events', 'none', 'important');
                    n.setAttribute('aria-hidden', 'true');
                    try {
                        if (n.tagName === 'A' && /share|分享/i.test(n.getAttribute('href') || '')) {
                            n.removeAttribute('href');
                        }
                    } catch (e5) {
                    }
                    n0++;
                }
            }
        } catch (e) {
        }
        return n0;
    }

    function killShare() {
        var p = null;
        try {
            p = sharePanel();
        } catch (e) {
            return 'err';
        }
        if (!p) {
            return 'none';
        }
        var btns = p.querySelectorAll('button,[role="button"],span,div,a');
        for (var i = 0; i < btns.length; i++) {
            var b = btns[i];
            if (!isCloseBtn(b)) {
                continue;
            }
            var r = b.getBoundingClientRect();
            if (r.width < 4 || r.height < 4) {
                continue;
            }
            tap(b);
            return 'closed';
        }
        try {
            document.dispatchEvent(new KeyboardEvent('keydown', {key: 'Escape', code: 'Escape', keyCode: 27, which: 27, bubbles: true}));
        } catch (e2) {
        }
        return forceShare();
    }

    function forceShare() {
        var p = null;
        try {
            p = sharePanel();
        } catch (e) {
            return 'tried';
        }
        if (!p) {
            return 'closed';
        }
        try {
            if (!p.__tyxyOld) {
                p.__tyxyOld = p.getAttribute('style') || '';
            }
            p.style.pointerEvents = 'none';
            p.style.opacity = '0';
            p.style.visibility = 'hidden';
        } catch (e) {
        }
        try {
            var m = p.parentNode;
            for (var d = 0; d < 5 && m && m !== document.body; d++) {
                var st = null;
                try {
                    st = window.getComputedStyle(m);
                } catch (e) {
                }
                if (!st) {
                    break;
                }
                var r = m.getBoundingClientRect();
                var tx = flat(m.textContent || '');
                if ((st.position === 'fixed' || st.position === 'absolute') && r.width > window.innerWidth * 0.9 && tx.length < 80) {
                    m.style.pointerEvents = 'none';
                }
                m = m.parentNode;
            }
        } catch (e) {
        }
        return 'forced';
    }

    function shareTextEl(n) {
        try {
            var t = flat(n.textContent || '');
            if (t.length > 60000) {
                return false;
            }
            if (t.indexOf('创建分享链接') >= 0) {
                return true;
            }
            if (t.indexOf('分享对话') >= 0) {
                return true;
            }
            if (t.indexOf('选择对话') >= 0 && t.indexOf('全选') >= 0) {
                return true;
            }
        } catch (e) {
        }
        return false;
    }

    function smashShare(muts) {
        var hit = 0;
        try {
            for (var i = 0; i < muts.length; i++) {
                var ad = muts[i].addedNodes;
                for (var j = 0; j < ad.length; j++) {
                    var n = ad[j];
                    if (!n || n.nodeType !== 1 || n.__tyxyDead) {
                        continue;
                    }
                    if (!shareTextEl(n)) {
                        continue;
                    }
                    var r = null;
                    try {
                        r = n.getBoundingClientRect();
                    } catch (e3) {
                    }
                    if (r && r.width < window.innerWidth * 0.5) {
                        continue;
                    }
                    n.__tyxyDead = 1;
                    try {
                        n.style.setProperty('display', 'none', 'important');
                        n.style.setProperty('pointer-events', 'none', 'important');
                        n.setAttribute('aria-hidden', 'true');
                    } catch (e4) {
                    }
                    hit++;
                }
            }
        } catch (e5) {
        }
        if (hit > 0) {
            window.__tyxyShareBlock = (window.__tyxyShareBlock || 0) + hit;
            log('秒杀分享面板 ' + hit + ' 个（第 ' + window.__tyxyShareBlock + ' 次），在你看到之前就隐藏了');
            var tl = window.__tyxyTapLog || [];
            if (tl.length > 0) {
                log('最近点击：' + tl.slice(-4).join(' | '));
            }
        }
        return hit;
    }

    function watchModals() {
        if (wOff) {
            return;
        }
        try {
            var ob = new MutationObserver(function (muts) {
                var killed = smashShare(muts);
                var now = Date.now();
                if (now - wT < 260) {
                    return;
                }
                wT = now;
                var r = killShare();
                if (r !== 'none' && r !== 'err') {
                    log('守护：自动收起分享面板（' + r + '）');
                }
                nukeShare();
            });
            ob.observe(document.body, {childList: true, subtree: true, characterData: true, attributes: false});
        } catch (e) {
        }
        try {
            if (wTimer) {
                clearInterval(wTimer);
            }
            if (window.__tyxyWeb) {
                wTimer = 0;
            } else {
                wTimer = setInterval(function () {
                    try {
                        var r = killShare();
                        if (r !== 'none' && r !== 'err') {
                            log('轮询：收起分享面板（' + r + '）');
                        }
                        nukeShare();
                    } catch (e) {
                    }
                }, 500);
            }
        } catch (e) {
        }
        try {
            document.addEventListener('click', function (ev) {
                try {
                    var n = ev.target;
                    var d = '';
                    for (var i = 0; i < 4 && n && n.nodeType === 1; i++) {
                        var lab = n.getAttribute('aria-label') || n.getAttribute('data-testid') || '';
                        var cn = '';
                        try {
                            cn = String(n.className || '').slice(0, 36);
                        } catch (e6) {
                        }
                        d += n.tagName + '[' + lab + '|' + cn + ']';
                        n = n.parentNode;
                    }
                    window.__tyxyTapLog = window.__tyxyTapLog || [];
                    window.__tyxyTapLog.push(flat(d).slice(0, 130));
                    while (window.__tyxyTapLog.length > 12) {
                        window.__tyxyTapLog.shift();
                    }
                } catch (e7) {
                }
            }, true);
        } catch (e8) {
        }
        try {
            var evs = ['pointerdown', 'pointerup', 'mousedown', 'mouseup', 'click', 'touchstart', 'touchend', 'contextmenu'];
            for (var k = 0; k < evs.length; k++) {
                document.addEventListener(evs[k], function (ev) {
                    var n = ev.target;
                    try {
                        var fr = n && n.getBoundingClientRect ? n.getBoundingClientRect() : null;
                        if (fr && fr.width > 0 && fr.height > 0 && fr.top + fr.height / 2 < window.innerHeight * 0.13) {
                            var txt = flat(n.innerText || n.textContent || '');
                            var iconish = txt.length <= 2 || n.tagName === 'svg' || n.tagName === 'SVG';
                            if (iconish || shareFeature(n)) {
                                ev.preventDefault();
                                if (ev.stopImmediatePropagation) {
                                    ev.stopImmediatePropagation();
                                }
                                ev.stopPropagation();
                                window.__tyxyShareBlock = (window.__tyxyShareBlock || 0) + 1;
                                log('拦下一次顶栏图标点击（第 ' + window.__tyxyShareBlock + ' 次）');
                                return false;
                            }
                        }
                    } catch (e9) {
                    }
                    for (var d = 0; d < 10 && n && n !== document.body; d++) {
                        if (n.nodeType === 1 && shareFeature(n)) {
                            ev.preventDefault();
                            ev.stopPropagation();
                            if (ev.stopImmediatePropagation) {
                                ev.stopImmediatePropagation();
                            }
                            window.__tyxyShareBlock = (window.__tyxyShareBlock || 0) + 1;
                            log('拦下一次点分享入口（第 ' + window.__tyxyShareBlock + ' 次）');
                            return false;
                        }
                        n = n.parentNode;
                    }
                }, {capture: true, passive: false});
            }
        } catch (e2) {
        }
        try {
            var op = window.open;
            window.open = function (u) {
                if (u && /share|分享/i.test(String(u))) {
                    window.__tyxyShareBlock = (window.__tyxyShareBlock || 0) + 1;
                    log('拦下一个分享页窗口');
                    return null;
                }
                return op.apply(window, arguments);
            };
        } catch (e3) {
        }
        try {
            var ps = history.pushState;
            var rs = history.replaceState;
            var wrapH = function (fn, tag) {
                return function (a, b2, u) {
                    if (u && /\/share|share\/|shared/i.test(String(u)) && !/\/a\/chat\/s\//i.test(String(u))) {
                        window.__tyxyShareBlock = (window.__tyxyShareBlock || 0) + 1;
                        log('拦下一次分享页地址变化（' + tag + '）');
                        return undefined;
                    }
                    return fn.apply(history, arguments);
                };
            };
            history.pushState = wrapH(ps, 'push');
            history.replaceState = wrapH(rs, 'replace');
        } catch (e4) {
        }
    }

    function candidates() {
        var ta = inputEl();
        var tr = ta ? ta.getBoundingClientRect() : null;
        var host = null;
        try {
            var up = ta;
            for (var hh = 0; hh < 7 && up; hh++) {
                up = up.parentElement;
                if (!up) {
                    break;
                }
                var tg = (up.tagName || '').toUpperCase();
                if (tg === 'FORM' || tg === 'SECTION' || tg === 'MAIN') {
                    host = up;
                    break;
                }
                if (tg === 'DIV') {
                    var hr = up.getBoundingClientRect();
                    if (hr.width > (tr ? tr.width * 0.7 : 200) && hr.height > 30 && hr.height < 320) {
                        host = up;
                        break;
                    }
                }
            }
        } catch (e0) {
            host = null;
        }
        var all = document.querySelectorAll('button,[role="button"]');
        var out = [];
        var seen = [];
        for (var i = 0; i < all.length; i++) {
            var n = all[i];
            if (n.offsetParent === null || n.__tyxyBad) {
                continue;
            }
            var dup = false;
            for (var k = 0; k < seen.length; k++) {
                if (seen[k] === n) {
                    dup = true;
                    break;
                }
            }
            if (dup) {
                continue;
            }
            if (!boxOk(n)) {
                continue;
            }
            var r = n.getBoundingClientRect();
            if (r.width < 12 || r.width > 96 || r.height < 12 || r.height > 96) {
                continue;
            }
            var lab = flat((n.getAttribute('aria-label') || '') + ' ' + (n.getAttribute('title') || '') + ' ' + (n.getAttribute('data-testid') || ''));
            var score = 0;
            if (/发送|send|submit/i.test(lab)) {
                score += 100;
            }
            if (/上传|附件|attach|文件|file|语音|voice|mic|录音|深度|思考|think|联网|搜索|search|工具|tool|停止|stop|more|更多/i.test(lab)) {
                score -= 200;
            }
            if (/分享|share|发布|publish|删除|delete|点赞|like|不喜欢|重新生成|regenerate/i.test(lab)) {
                continue;
            }
            if (shareFeature(n)) {
                continue;
            }
            var rawc = typeof n.className === 'string' ? n.className : (n.getAttribute('class') || '');
            if (/iconLabelTertiary|sidebar|sider|header|toolbar|navItem|menuItem/i.test(rawc) && !/发送|send|submit/i.test(lab)) {
                continue;
            }
            var sv0 = null;
            try {
                sv0 = n.querySelector ? n.querySelector('svg') : null;
            } catch (e1) {
                sv0 = null;
            }
            var svc = sv0 ? (typeof sv0.className === 'string' ? sv0.className : (sv0.getAttribute('class') || '')) : '';
            if (/share|分享/i.test(rawc + ' ' + svc)) {
                continue;
            }
            var href0 = '';
            try {
                var uu = n.querySelector ? n.querySelector('use') : null;
                if (uu) {
                    href0 = String(uu.getAttribute('xlink:href') || uu.getAttribute('href') || '');
                }
            } catch (e2) {
                href0 = '';
            }
            if (/share|分享/i.test(href0)) {
                continue;
            }
            var inHost = !!(host && host.contains(n));
            if (!inHost) {
                if (!tr) {
                    if (r.top < window.innerHeight * 0.55) {
                        continue;
                    }
                } else {
                    var cy0 = r.top + r.height / 2;
                    var iy0 = tr.top + tr.height / 2;
                    if (Math.abs(cy0 - iy0) > 130 || r.left < tr.left - 80) {
                        continue;
                    }
                }
            }
            if (inHost) {
                score += 40;
            }
            if (tr) {
                var dx = r.left - tr.right;
                if (dx > -90 && dx < 240) {
                    score += 30;
                }
                if (Math.abs((r.top + r.height / 2) - (tr.top + tr.height / 2)) < 44) {
                    score += 20;
                }
            }
            var cn = String(n.className || '') + ' ' + String((n.parentElement && n.parentElement.className) || '');
            if (/primary|send|submit/i.test(cn)) {
                score += 15;
            }
            if (n.querySelector('svg')) {
                score += 10;
            }
            if (n.querySelector('img')) {
                score -= 5;
            }
            if (!usable(n)) {
                score -= 60;
            }
            if (score > 0) {
                seen.push(n);
                out.push({el: n, w: score});
            }
        }
        out.sort(function (a, b) {
            return b.w - a.w;
        });
        if (out.length === 0) {
            var fb = sendBtn();
            if (fb) {
                log('候选为空，改用兜底发送键');
                out.push({el: fb, w: 1});
            }
        }
        return out;
    }

    function delivered(hay0, sample, chip0) {
        var hay = bodyText();
        if (sample) {
            var ps = sample instanceof Array ? sample : [sample];
            for (var i = 0; i < ps.length; i++) {
                if (ps[i] && countOf(hay, ps[i]) > countOf(hay0, ps[i])) {
                    return true;
                }
            }
        }
        var box = val(inputEl());
        var empty = flat(box).length === 0;
        if (empty) {
            var b = sendBtn();
            if (b && !usable(b)) {
                return true;
            }
            if (chip0 > 0 && chips() < chip0) {
                return true;
            }
        }
        return false;
    }

    async function waitDelivered(hay0, sample, ms, chip0) {
        var t0 = Date.now();
        while (Date.now() - t0 < ms) {
            if (delivered(hay0, sample, chip0)) {
                return true;
            }
            await sleep(300);
        }
        return delivered(hay0, sample, chip0);
    }

    function nativeSet(el, v) {
        try {
            if (el._valueTracker) {
                el._valueTracker.setValue('');
            }
        } catch (e0) {
        }
        var tag = el.tagName;
        var proto = tag === 'TEXTAREA' ? window.HTMLTextAreaElement.prototype
                : (tag === 'INPUT' ? window.HTMLInputElement.prototype : null);
        var ok = false;
        if (proto) {
            try {
                var d = Object.getOwnPropertyDescriptor(proto, 'value');
                if (d && d.set) {
                    d.set.call(el, v);
                    ok = true;
                }
            } catch (e) {
            }
        }
        if (!ok) {
            try {
                el.value = v;
                ok = true;
            } catch (e2) {
            }
        }
        return ok;
    }

    function fire(el, type, data) {
        try {
            if (type === 'input' && typeof InputEvent === 'function') {
                el.dispatchEvent(new InputEvent('input', {bubbles: true, cancelable: true, inputType: 'insertText', data: data == null ? null : data}));
                return;
            }
        } catch (e) {
        }
        try {
            el.dispatchEvent(new Event(type, {bubbles: true, cancelable: true}));
        } catch (e2) {
        }
    }

    function setValue(el, v) {
        if (el.tagName === 'TEXTAREA' || el.tagName === 'INPUT') {
            nativeSet(el, v);
            fire(el, 'input', v);
            fire(el, 'change');
            return;
        }
        try {
            el.focus();
            var sel = window.getSelection();
            var range = document.createRange();
            range.selectNodeContents(el);
            sel.removeAllRanges();
            sel.addRange(range);
            document.execCommand('insertText', false, v);
        } catch (e) {
        }
    }

    function clearInput(el0) {
        var el = el0 || inputEl();
        if (!el) {
            return false;
        }
        try {
            if (el.tagName === 'TEXTAREA' || el.tagName === 'INPUT') {
                setValue(el, '');
            } else {
                el.focus();
                var sel = window.getSelection();
                var range = document.createRange();
                range.selectNodeContents(el);
                sel.removeAllRanges();
                sel.addRange(range);
                var done = false;
                try {
                    done = document.execCommand('delete', false, null);
                } catch (e) {
                }
                if (!done) {
                    el.innerHTML = '';
                    try {
                        el.dispatchEvent(new InputEvent('input', {bubbles: true, inputType: 'deleteContentBackward', data: null}));
                    } catch (e2) {
                        el.dispatchEvent(new Event('input', {bubbles: true}));
                    }
                }
            }
        } catch (e) {
        }
        var left = flat(val(inputEl() || el));
        if (left.length > 0) {
            setValue(el, '');
        }
        return flat(val(inputEl() || el)).length === 0;
    }

    function key(el, type, k, code, ctrl) {
        try {
            el.dispatchEvent(new KeyboardEvent(type, {
                bubbles: true,
                cancelable: true,
                key: k,
                code: k.length > 1 ? k : 'Key' + k.toUpperCase(),
                keyCode: code,
                which: code,
                ctrlKey: !!ctrl,
                metaKey: !!ctrl
            }));
        } catch (e) {
        }
    }

    function norm(t) {
        return String(t).replace(/\r\n/g, '\n').replace(/\u200b/g, '');
    }

    function tailOk(el, t) {
        if (!el) {
            return false;
        }
        var cur = val(el);
        var tail = t.slice(-20).trim();
        if (tail.length === 0) {
            return cur.length > 0;
        }
        return cur.indexOf(tail) >= 0;
    }

    function prog(kind, a, b) {
        try {
            if (window.TyxyAgent && window.TyxyAgent.progress) {
                window.TyxyAgent.progress(kind + '|' + a + '|' + b);
            }
        } catch (e) {
        }
    }

    async function typeText(text) {
        aborted = false;
        var el = inputEl();
        if (!el) {
            log('没找到输入框，先修一遍网页再试');
            try {
                repair();
            } catch (e) {
            }
            await sleep(500);
            el = inputEl();
        }
        if (!el) {
            throw new Error('找不到输入框');
        }
        var t = norm(text);
        try {
            el.focus();
            el.click();
        } catch (e) {
        }
        await sleep(110);
        clearInput(el);
        await sleep(70);
        var n = t.length;
        setValue(el, t);
        await sleep(130);
        prog('type', n, n);
        if (!tailOk(inputEl(), t)) {
            log('一次灌入没被接受，改分块灌（每块 ' + (n > 1500 ? 300 : 150) + ' 字）');
            var step = n > 1500 ? 300 : 150;
            var i = 0;
            var stall = 0;
            while (i < n) {
                if (aborted) {
                    throw new Error('已中断');
                }
                i = Math.min(n, i + step);
                setValue(el, t.slice(0, i));
                prog('type', i, n);
                await sleep(70 + Math.random() * 70);
                var b = inputEl();
                var got = b ? flat(val(b)).length : 0;
                if (got < Math.min(i, n) - 3) {
                    stall++;
                    if (stall >= 8) {
                        log('分块灌到第 ' + i + '/' + n + ' 字就不动了，停下来走兜底');
                        break;
                    }
                } else {
                    stall = 0;
                }
            }
            await sleep(120);
        }
        var now = inputEl();
        if (!now) {
            throw new Error('输入框消失了');
        }
        if (!tailOk(now, t)) {
            try {
                now.focus();
                var sel = window.getSelection();
                var range = document.createRange();
                range.selectNodeContents(now);
                sel.removeAllRanges();
                sel.addRange(range);
                document.execCommand('insertText', false, t);
            } catch (e) {
            }
            await sleep(260);
            now = inputEl();
            if (!tailOk(now, t)) {
                var have = flat(val(now || el)).length;
                throw new Error('输入没落进输入框（只进去了 ' + have + '/' + n + ' 字，可能是页面改版或输入框被锁定）');
            }
            log('原生 setter 不被接受，已用 execCommand 兜底');
        }
        prog('type', n, n);
        return n;
    }

    function loginish() {
        var out = {pw: 0, word: false, noInput: true, hit: false};
        try {
            out.pw = document.querySelectorAll('input[type="password"]').length;
            var body = document.body ? (document.body.innerText || '') : '';
            var t = body.substring(0, 3000);
            out.word = /登录|登入|sign\s*in|log\s*in|login|扫码登录|手机号登录|密码/.test(t);
            out.noInput = !inputEl();
            out.hit = out.noInput && (out.pw > 0 || out.word);
        } catch (e) {
        }
        return out;
    }

    function boxOk(el) {
        if (!el) {
            return false;
        }
        try {
            if (el.offsetParent === null && getComputedStyle(el).position !== 'fixed') {
                return false;
            }
            var r = el.getBoundingClientRect();
            if (r.width < 2 || r.height < 2) {
                return false;
            }
            var cs = getComputedStyle(el);
            if (cs.visibility === 'hidden' || cs.display === 'none') {
                return false;
            }
            var op = parseFloat(cs.opacity);
            if (!isNaN(op) && op <= 0.05) {
                return false;
            }
            if (el.getAttribute('aria-hidden') === 'true') {
                return false;
            }
            return true;
        } catch (e) {
            return false;
        }
    }

    function usable(b) {
        if (!b) {
            return false;
        }
        if (!boxOk(b)) {
            return false;
        }
        if (b.disabled) {
            return false;
        }
        if (b.getAttribute('aria-disabled') === 'true') {
            return false;
        }
        var cn = String(b.className || '');
        if (/(^|\s)disabled(\s|$)/.test(cn)) {
            return false;
        }
        if (b.getAttribute('data-disabled') === 'true') {
            return false;
        }
        return true;
    }

    async function sendReady() {
        for (var i = 0; i < 60; i++) {
            var b = sendBtn();
            if (usable(b)) {
                return b;
            }
            await sleep(250);
        }
        return sendBtn();
    }

    function uploading() {
        var root = composer();
        var list = root.querySelectorAll('[class*="upload"],[class*="progress"],[class*="spin"],[class*="pending"],[class*="attachment"]');
        for (var i = 0; i < list.length; i++) {
            var el = list[i];
            var r = el.getBoundingClientRect();
            if (r.width > 2 && r.height > 2 && r.width < 600) {
                var t = (el.innerText || '').trim();
                if (t.length > 0 || el.tagName === 'svg' || el.className.indexOf('progress') >= 0) {
                    return true;
                }
            }
        }
        return false;
    }

    async function settle() {
        for (var i = 0; i < 48; i++) {
            if (!uploading()) {
                break;
            }
            await sleep(250);
        }
        await sleep(320 + Math.random() * 680);
    }

    function findToggle(word) {
        var els = document.querySelectorAll('div,button,span');
        var best = null;
        for (var i = 0; i < els.length; i++) {
            var e = els[i];
            if (e.offsetParent === null || e.children.length > 3) {
                continue;
            }
            var t = (e.innerText || '').trim();
            if (t.length === 0 || t.length > 16) {
                continue;
            }
            if (t.indexOf(word) < 0) {
                continue;
            }
            var p = e;
            for (var k = 0; k < 4 && p; k++) {
                if (p.getAttribute && (p.getAttribute('role') === 'button' || p.tagName === 'BUTTON' || p.className && /chip|toggle|switch|tag/i.test(String(p.className)))) {
                    best = p;
                    break;
                }
                p = p.parentElement;
            }
            if (!best) {
                best = e;
            }
            if (best) {
                return best;
            }
        }
        return null;
    }

    function modeState() {
        var w = findToggle('联网');
        var t = findToggle('深度思考');
        function on(el) {
            if (!el) {
                return null;
            }
            var c = String(el.className || '');
            if (el.getAttribute('aria-pressed') === 'true') {
                return true;
            }
            if (/active|selected|checked|on/i.test(c)) {
                return true;
            }
            return false;
        }
        return {web: on(w), think: on(t)};
    }

    function setMode(web, think) {
        var changed = [];
        function apply(word, want) {
            if (want === null || want === undefined || want === '') {
                return;
            }
            var el = findToggle(word);
            if (!el) {
                changed.push(word + ':没找到');
                return;
            }
            var cur = modeState();
            var isOn = word.indexOf('联网') >= 0 ? cur.web : cur.think;
            if (isOn === null) {
                realClick(el);
                changed.push(word + ':盲点了一次');
                return;
            }
            if ((want === 'on' || want === true) !== isOn) {
                realClick(el);
                changed.push(word + ':' + (want === 'on' ? '打开' : '关闭'));
            } else {
                changed.push(word + ':本来就是' + (isOn ? '开' : '关'));
            }
        }
        apply('联网', web);
        apply('深度思考', think);
        return changed.join(' · ');
    }

    function generating() {
        var els = document.querySelectorAll('[role="button"],button,[class*="stop"],[class*="Stop"],[class*="abort"],[class*="Abort"]');
        for (var i = 0; i < els.length && i < 260; i++) {
            var e = els[i];
            if (!boxOk(e)) {
                continue;
            }
            var a = (e.getAttribute('aria-label') || '') + ' ' + (e.title || '') + ' ' + (e.innerText || '');
            if (/停止生成|停止输出|停止回答|stop generating|stop responding/i.test(a)) {
                if (!e.disabled) {
                    return true;
                }
            }
        }
        var busy = document.querySelector('[aria-busy="true"],[class*="is-loading"],[class*="isLoading"],[class*="typing"]');
        if (busy && boxOk(busy)) {
            return true;
        }
        return false;
    }

    async function refill() {
        var el = inputEl();
        if (!el) {
            return false;
        }
        var cur = flat(val(el));
        try {
            el.focus();
            if (el.tagName === 'TEXTAREA' || el.tagName === 'INPUT') {
                setValue(el, '');
                await sleep(140);
                setValue(el, cur);
            } else {
                document.execCommand('insertText', false, ' ');
                await sleep(70);
                clearInput(el);
                await sleep(90);
                setValue(el, cur);
            }
        } catch (e) {
        }
        await sleep(180);
        try {
            el = inputEl();
            if (el) {
                el.dispatchEvent(new Event('input', {bubbles: true}));
                el.dispatchEvent(new Event('change', {bubbles: true}));
            }
        } catch (e2) {
        }
        return usable(sendBtn());
    }

    async function send() {
        if (aborted) {
            throw new Error('已中断');
        }
        var bad1 = badPage();
        if (bad1) {
            throw new Error(bad1);
        }
        var ch0 = challenge();
        if (ch0) {
            throw new Error(ch0);
        }
        if (navigator.onLine === false) {
            throw new Error('设备没联网，先连上网络再发');
        }
        try {
            if (generating()) {
                log('页面还在生成，等它停一下再发');
                for (var gw = 0; gw < 12; gw++) {
                    await sleep(500);
                    if (aborted) {
                        throw new Error('已中断');
                    }
                    if (!generating()) {
                        break;
                    }
                }
            }
        } catch (eg) {
            if (String(eg && eg.message) === '已中断') {
                throw eg;
            }
        }
        try {
            if (sharePanel(1)) {
                log('发现分享面板，先点「取消」退出来');
                await escapeShare(1500);
                await sleep(200);
            }
        } catch (e) {
        }
        if (sharePanel(1)) {
            throw new Error('页面停在「选择对话」分享面板，我没能退出来。点右上「网页」，手动按一下左上角取消，再让我发');
        }
        if (modalEls().length > 0) {
            var dm = dismissModal();
            if (dm === 'need-login') {
                throw new Error('页面弹的是登录/验证层，得你自己登一下，我不替你关');
            }
            await sleep(300);
            var blockLeft = modalEls().length > 0 && !sharePanel();
            if (blockLeft) {
                try {
                    clearBlockers(3);
                } catch (eB0) {
                }
                await sleep(420);
                blockLeft = modalEls().length > 0 && !sharePanel();
            }
            if (blockLeft) {
                throw new Error('页面被弹层挡住了，自动关不掉。点右上「网页」手动点「取消」，或直接说 <dismiss/>');
            }
        }
        try {
            var need0 = false;
            try {
                var el0 = inputEl();
                if (el0 && !hitOK(el0)) {
                    need0 = true;
                }
                if (!need0) {
                    var sb0 = sendBtn0();
                    if (sb0 && !hitOK(sb0)) {
                        need0 = true;
                    }
                }
            } catch (en0) {
            }
            if (!need0 && modalEls().length > 0) {
                need0 = true;
            }
            if (need0) {
                var cb0 = clearBlockers(3);
                if (cb0.length > 0) {
                    await sleep(420);
                }
            }
        } catch (eb0) {
        }
        var ta0 = inputEl();
        if (!ta0) {
            throw new Error('页面上找不到输入框，先确认停在对话页——点右上「网页」看一眼');
        }
        var draft = val(ta0);
        var chip0 = chips();
        if (flat(draft).length === 0 && chip0 === 0) {
            throw new Error('输入框是空的，也没有附件（上一步没写进去）');
        }
        var sample = piecesOf(draft);
        window.__tyxyDraft = {len: flat(draft).length, pieces: sample};
        window.__tyxySent = flat(draft).slice(0, 300);
        var hay0 = bodyText();
        var waited = 0;
        while (generating() && waited < 20000) {
            await sleep(400);
            waited += 400;
        }
        if (generating()) {
            stopGen();
            log('上一轮还在生成，已先停掉再发');
            await sleep(1100);
        }
        await settle();
        try {
            var ta1 = inputEl();
            if (ta1) {
                ta1.dispatchEvent(new Event('input', {bubbles: true}));
                ta1.dispatchEvent(new Event('change', {bubbles: true}));
            }
        } catch (e) {
        }
        await sleep(320);
        hay0 = bodyText();
        var ctx = {user: userBubbles(), conv: convKey()};
        var tried = [];
        var list = candidates();
        var fixed = false;
        var kicked = false;
        for (var i = 0; i < list.length && i < 3; i++) {
            var b = list[i].el;
            var lab = flat((b.getAttribute('aria-label') || '') + ' ' + String(b.className || '') + ' ' + b.tagName);
            tried.push(lab.length > 44 ? lab.substring(0, 44) : lab);
            if (!hitOK(b)) {
                if (!fixed) {
                    fixed = true;
                    try {
                        clearBlockers(2);
                    } catch (ec0) {
                    }
                    log('发送键中心点被别的元素压着（' + (window.__tyxyCover || '?') + '），先修一遍网页，然后照点');
                    try {
                        repair();
                    } catch (e) {
                    }
                    await sleep(420);
                    list = candidates();
                    if (list[i] && list[i].el) {
                        b = list[i].el;
                    }
                } else {
                    log('发送键还压着（' + (window.__tyxyCover || '?') + '），照点：程序化点击不吃遮挡');
                }
            }
            if (!usable(b)) {
                if (!kicked) {
                    kicked = true;
                    log('发送键还是灰的（多半是输入没同步给页面），重灌一次再试');
                    var nowOk = await refill();
                    await sleep(420);
                    list = candidates();
                    i = -1;
                    if (!nowOk) {
                        log('重灌后发送键仍是灰的');
                    }
                    continue;
                }
                continue;
            }
            realClick(b);
            await sleep(240);
            if (sharePanel(1)) {
                b.__tyxyBad = 1;
                log('这个按钮是分享入口，退回并换下一个候选');
                await escapeShare(1400);
                continue;
            }
            if (await waitDelivered(hay0, sample, 1800, chip0)) {
                window.__tyxyLastSend = {at: Date.now(), via: 'btn' + i + ':' + tried[tried.length - 1]};
                log('已发送（点按钮 ' + i + '：' + tried[tried.length - 1] + '）');
                return true;
            }
        }
        var ta = inputEl();
        if (ta) {
            try {
                ta.focus();
            } catch (e) {
            }
            key(ta, 'keydown', 'Enter', 13, false);
            key(ta, 'keypress', 'Enter', 13, false);
            key(ta, 'keyup', 'Enter', 13, false);
            if (await waitDelivered(hay0, sample, 1800, chip0)) {
                window.__tyxyLastSend = {at: Date.now(), via: 'enter'};
                log('已发送（回车）');
                return true;
            }
            key(ta, 'keydown', 'Enter', 13, true);
            key(ta, 'keyup', 'Enter', 13, true);
            if (await waitDelivered(hay0, sample, 1500, chip0)) {
                window.__tyxyLastSend = {at: Date.now(), via: 'ctrl-enter'};
                log('已发送（Ctrl+回车）');
                return true;
            }
        }
        var tf = inputEl();
        if (tf) {
            try {
                var fm = tf.form || (tf.closest ? tf.closest('form') : null);
                if (fm && fm.requestSubmit) {
                    fm.requestSubmit();
                    if (await waitDelivered(hay0, sample, 1600, chip0)) {
                        window.__tyxyLastSend = {at: Date.now(), via: 'form'};
                        log('已发送（提交表单）');
                        return true;
                    }
                }
            } catch (e) {
            }
        }
        var cbN = 0;
        try {
            cbN = clearBlockers(2).length;
        } catch (eCb) {
            cbN = 0;
        }
        if (cbN > 0) {
            await sleep(460);
            var b2 = sendBtn();
            if (b2 && usable(b2)) {
                realClick(b2);
                if (await waitDelivered(hay0, sample, 1800, chip0)) {
                    window.__tyxyLastSend = {at: Date.now(), via: 'afterClear'};
                    log('清掉' + cbN + '个挡路浮层后再点一次，发出去了');
                    return true;
                }
            }
            var ta3 = inputEl();
            if (ta3) {
                try {
                    ta3.focus();
                } catch (eF) {
                }
                key(ta3, 'keydown', 'Enter', 13, false);
                key(ta3, 'keypress', 'Enter', 13, false);
                key(ta3, 'keyup', 'Enter', 13, false);
                if (await waitDelivered(hay0, sample, 1800, chip0)) {
                    window.__tyxyLastSend = {at: Date.now(), via: 'afterClearEnter'};
                    log('清掉' + cbN + '个挡路浮层后按回车，发出去了');
                    return true;
                }
            }
        }
        var blockWhy = blockText();
        if (blockWhy) {
            throw new Error(blockWhy + '：这条先别硬发，越试越糟。' + blockWhy + '时要你处理一下（登录 / 过验证 / 等几分钟）。');
        }
        if (flat(val(inputEl())).length > 0) {
            throw new Error('这条没发出去：消息还留在输入框（点了 ' + list.length + ' 个候选按钮又试了回车都没生效，发送键可能换了位置）。候选：' + tried.join(' | '));
        }
        var deep = await deliverDeep(hay0, sample, chip0, ctx, siteWait());
        if (deep) {
            window.__tyxyLastSend = {at: Date.now(), via: 'late:' + deep};
            log('回执来得慢，但确实送到了（信号：' + deep + '）');
            return true;
        }
        var rk = await recheck(ctx, hay0, sample, chip0);
        if (rk) {
            window.__tyxyLastSend = {at: Date.now(), via: 'recheck:' + rk};
            log('复核一遍：其实已经送到了（信号：' + rk + '），不重发也不清框');
            return true;
        }
        var why2 = blockText();
        if (why2) {
            throw new Error('这条没发出去，' + why2 + '：别硬试，等你处理完再发。');
        }
        var re = await resendSame(text, sample, ctx);
        if (re) {
            window.__tyxyLastSend = {at: Date.now(), via: 'resend:' + re};
            log('重发一次成功了（信号：' + re + '）');
            return true;
        }
        var diag = '用户气泡 ' + ctx.user + '→' + userBubbles()
                + '，附件块 ' + chip0 + '→' + chips()
                + '，正文 ' + hay0.length + '→' + bodyText().length + ' 字'
                + '，生成中 ' + (generating() ? '是' : '否')
                + '，输入框剩 ' + flat(val(inputEl())).length + ' 字';
        throw new Error('这条没发出去：输入框清空了，对话里也没有（' + diag + '）。已经重填重发一次、也复核过。别急，我接着刷新这个会话再补一次。');
    }

    async function typeAndSend(text) {
        var bad0 = badPage();
        if (bad0) {
            throw new Error(bad0);
        }
        try {
            if (sharePanel(1)) {
                await escapeShare(1500);
            }
        } catch (e) {
        }
        if (modalEls().length > 0) {
            var dm0 = dismissModal();
            if (dm0 === 'need-login') {
                throw new Error('页面在登录/验证，写不进去，先手动登录');
            }
            await sleep(520);
        }
        var n = await typeText(text);
        prog('type', n, n);
        var wait = 900 + Math.round(Math.random() * 2200);
        prog('wait', wait, 0);
        while (wait > 0) {
            await sleep(100);
            wait -= 100;
            prog('wait', wait > 0 ? wait : 0, 0);
        }
        prog('send', 0, 0);
        learn('input', inputEl());
        learn('send', sendBtn());
        await send();
        log('已发送 ' + n + ' 字');
        return n;
    }


    function hitOK(n) {
        try {
            var r = n.getBoundingClientRect();
            var cx = r.left + r.width / 2;
            var cy = r.top + r.height / 2;
            if (cx < 0 || cy < 0 || cx > innerWidth || cy > innerHeight) {
                window.__tyxyCover = 'out-of-view';
                return false;
            }
            var hit = document.elementFromPoint(cx, cy);
            if (!hit) {
                window.__tyxyCover = 'none';
                return false;
            }
            if (hit === n || n.contains(hit) || hit.contains(n)) {
                return true;
            }
            window.__tyxyCover = (hit.tagName || '') + '#' + String(hit.className || '').slice(0, 36);
            var st = null;
            try {
                st = getComputedStyle(hit);
            } catch (e) {
            }
            if (st && (st.visibility === 'hidden' || st.pointerEvents === 'none')) {
                return true;
            }
            var tg = String(hit.tagName || '').toLowerCase();
            if (tg === 'textarea' || tg === 'input' || tg === 'svg' || tg === 'path' || tg === 'use') {
                return true;
            }
            try {
                if (hit.closest && hit.closest('[class*="composer"],[class*="Composer"],[class*="chat-input"],[class*="scroll-area"],[class*="ds-scroll"]')) {
                    return true;
                }
            } catch (e) {
            }
            return false;
        } catch (e) {
            return true;
        }
    }

    var SHARE_WORDS = /分享|创建分享|全选|选择对话|share|发布到|复制链接/i;
    var CLOSE_WORDS = /^(取消|关闭|取消选择|Cancel|Close|×|关闭面板)$/;

    function isCloseBtn(n) {
        try {
            var t = flat(n.textContent || '').replace(/\s+/g, '');
            if (t.length <= 4 && CLOSE_WORDS.test(t)) {
                return true;
            }
            return CLOSE_WORDS.test(flat(n.getAttribute('aria-label') || ''));
        } catch (e) {
            return false;
        }
    }

    function blockedClick(n) {
        try {
            var p0 = sharePanel();
            if (p0 && (p0 === n || p0.contains(n)) && isCloseBtn(n)) {
                return false;
            }
            var cur = n;
            for (var d = 0; d < 6 && cur && cur !== document.body; d++) {
                var lab = flat((cur.getAttribute('aria-label') || '') + ' ' + (cur.getAttribute('title') || '') + ' ' + (cur.getAttribute('data-testid') || '') + ' ' + String(cur.className || ''));
                if (/share|分享/i.test(lab)) {
                    return true;
                }
                try {
                    var u = cur.querySelector ? cur.querySelector('use') : null;
                    if (u) {
                        var h = u.getAttribute('xlink:href') || u.getAttribute('href') || '';
                        if (/share/i.test(h)) {
                            return true;
                        }
                    }
                } catch (e2) {
                }
                var tag = (cur.tagName || '').toUpperCase();
                if (tag === 'BUTTON' || tag === 'A' || cur.getAttribute('role') === 'button') {
                    var tx = flat(cur.innerText || cur.textContent || '');
                    if (tx.length > 24) {
                        tx = tx.substring(0, 24);
                    }
                    if (SHARE_WORDS.test(lab) || SHARE_WORDS.test(tx)) {
                        return true;
                    }
                }
                cur = cur.parentNode;
            }
            if (p0) {
                return true;
            }
        } catch (e) {
        }
        return false;
    }

    function tap(n) {
        var seq = ['pointerdown', 'mousedown', 'pointerup', 'mouseup', 'click'];
        for (var i = 0; i < seq.length; i++) {
            var ty = seq[i];
            try {
                var ev;
                if (ty.indexOf('pointer') === 0) {
                    ev = new PointerEvent(ty, {bubbles: true, cancelable: true, view: window, pointerType: 'mouse', button: 0});
                } else {
                    ev = new MouseEvent(ty, {bubbles: true, cancelable: true, view: window, button: 0});
                }
                n.dispatchEvent(ev);
            } catch (e) {
                try {
                    if (ty === 'click') {
                        n.click();
                    }
                } catch (e2) {
                }
            }
        }
        return true;
    }

    function realClick(n) {
        if (!n) {
            return false;
        }
        if (blockedClick(n)) {
            log('这次点击会碰到分享面板，已拦下');
            return false;
        }
        return tap(n);
    }

    async function escapeShare(budget) {
        var lim = budget || 1400;
        var t0 = Date.now();
        while (Date.now() - t0 < lim) {
            var p = null;
            try {
                p = sharePanel();
            } catch (e) {
                p = null;
            }
            if (!p) {
                return true;
            }
            var hit = false;
            var btns = p.querySelectorAll('button,[role="button"],span,div,a');
            for (var i = 0; i < btns.length; i++) {
                var b = btns[i];
                if (!isCloseBtn(b)) {
                    continue;
                }
                var r = b.getBoundingClientRect();
                if (r.width < 4 || r.height < 4) {
                    continue;
                }
                tap(b);
                hit = true;
                break;
            }
            if (!hit) {
                try {
                    if (history.length > 1) {
                        history.back();
                        log('分享页退不掉，退回上一页');
                        await sleep(280);
                        if (!sharePanel()) {
                            return true;
                        }
                    }
                } catch (e4) {
                }
                try {
                    var sp = p.parentNode;
                    if (sp && sp !== document.body) {
                        var rr = sp.getBoundingClientRect();
                        var cx = Math.min(8, Math.max(1, rr.left + 4));
                        var cy = rr.top + 8;
                        sp.dispatchEvent(new MouseEvent('mousedown', {bubbles: true, cancelable: true, clientX: cx, clientY: cy}));
                        sp.dispatchEvent(new MouseEvent('mouseup', {bubbles: true, cancelable: true, clientX: cx, clientY: cy}));
                        sp.dispatchEvent(new MouseEvent('click', {bubbles: true, cancelable: true, clientX: cx, clientY: cy}));
                    }
                    document.dispatchEvent(new KeyboardEvent('keydown', {key: 'Escape', code: 'Escape', keyCode: 27, which: 27, bubbles: true}));
                } catch (e3) {
                }
            }
            await sleep(200);
        }
        if (sharePanel(1)) {
            forceShare();
            log('分享面板关不掉，先把它藏起来（设置里能关掉这个兜底）');
            return false;
        }
        return true;
    }

    function clickTextBtn(words) {
        var list = document.querySelectorAll('button,[role="button"],div,span');
        for (var i = 0; i < list.length; i++) {
            var n = list[i];
            if (n.offsetParent === null) {
                continue;
            }
            var lab = flat((n.getAttribute('aria-label') || '') + ' ' + (n.getAttribute('title') || ''));
            var tx = flat(n.innerText || '');
            var hit = false;
            for (var k = 0; k < words.length; k++) {
                if (lab.indexOf(words[k]) >= 0 || (tx.length <= 12 && tx.indexOf(words[k]) >= 0)) {
                    hit = true;
                    break;
                }
            }
            if (!hit) {
                continue;
            }
            var cur = n;
            for (var d = 0; d < 4 && cur; d++) {
                if (cur.getAttribute && (cur.getAttribute('role') === 'button' || cur.tagName === 'BUTTON')) {
                    if (realClick(cur)) {
                        return true;
                    }
                    return false;
                }
                cur = cur.parentElement;
            }
            return realClick(n);
        }
        return false;
    }

    async function regen() {
        window.__tyxyRegen = null;
        var before = bodyText();
        var ok = clickTextBtn(['重新生成', '重新回答', 'Regenerate', 'regenerate']);
        if (!ok) {
            log('没找到「重新生成」按钮，可能这轮还没有可重生成的消息');
            return false;
        }
        for (var i = 0; i < 20; i++) {
            await sleep(400);
            if (generating() || bodyText() !== before) {
                window.__tyxyRegen = 1;
                return true;
            }
        }
        window.__tyxyRegen = generating() ? 1 : 0;
        return generating();
    }

    function seenCount(text) {
        try {
            var f = flat(norm(String(text || '')));
            f = f.replace(/<result[^>]*>/g, ' ').replace(/<\/result>/g, ' ').replace(/\s+/g, ' ').trim();
            if (f.length < 12) {
                return 0;
            }
            var hay = flat(document.body ? document.body.innerText : '');
            if (!hay) {
                return 0;
            }
            if (f.length <= 60) {
                return countOf(hay, f);
            }
            return countOf(hay, f.substring(f.length - 24));
        } catch (e) {
            return 0;
        }
    }

    function seen(text) {
        try {
            var f = flat(norm(String(text || '')));
            if (f.length < 12) {
                return false;
            }
            var hay = bodyText();
            if (!hay) {
                return false;
            }
            if (f.length <= 60) {
                return countOf(hay, f) > 0;
            }
            var tail = f.substring(f.length - 24);
            if (countOf(hay, tail) === 0) {
                return false;
            }
            var head = f.substring(0, 24);
            var mid = f.substring(Math.floor(f.length / 2), Math.floor(f.length / 2) + 24);
            return countOf(hay, head) > 0 || countOf(hay, mid) > 0;
        } catch (e) {
            return false;
        }
    }

    function sweepDraft(keep) {
        try {
            if (!keep) {
                return '';
            }
            var el = inputEl();
            if (!el) {
                return '';
            }
            var cur = flat(val(el));
            if (cur.length === 0) {
                return '';
            }
            var k = flat(norm(String(keep)));
            if (k.length < 12) {
                return '';
            }
            var hit = cur === k || (k.indexOf(cur) === 0 && cur.length >= 12) || (cur.indexOf(k) === 0 && k.length >= 12);
            if (!hit) {
                return 'keep';
            }
            if (window.__tyxyTyping) {
                return 'typing';
            }
            clearInput(el);
            log('输入框里还留着上次那段的残字（' + cur.length + ' 字），已清空');
            return 'cleared';
        } catch (e) {
            return '';
        }
    }

    async function sendResult(text) {
        window.__tyxyBusy = 1;
        window.__tyxyAck = {ok: null, msg: 'running'};
        var hay0 = bodyText();
        var smp = sampleOf(text);
        try {
            var n = await typeAndSend(text);
            window.__tyxyAck = {ok: true, msg: 'sent ' + n};
        } catch (e) {
            var after = countOf(bodyText(), smp);
            var before = countOf(hay0, smp);
            if (after > before) {
                window.__tyxyAck = {ok: true, msg: 'sent-unconfirmed: ' + e.message};
                log('虽然报了错，但这条已经出现在对话里：' + e.message);
            } else {
                window.__tyxyAck = {ok: false, msg: e.message};
                log('回填失败：' + e.message);
            }
        }
        try {
            await sleep(180);
            var f = flat(norm(String(text || '')));
            var cur = inputEl();
            var left = cur ? flat(val(cur)) : '';
            if (left.length > 0 && (f.length === 0 || left === f.substring(0, left.length) || f.indexOf(left) === 0)) {
                clearInput(cur);
                log('发送后输入框还残留这段字，已清掉');
            }
        } catch (e2) {
        }
        window.__tyxyBusy = 0;
    }

    function b64ToFile(b64, name, mime) {
        var bin = atob(b64);
        var n = bin.length;
        var u8 = new Uint8Array(n);
        for (var i = 0; i < n; i++) {
            u8[i] = bin.charCodeAt(i);
        }
        return new File([u8], name || 'screen.jpg', {type: mime || 'image/jpeg'});
    }

    function thumbs() {
        return document.querySelectorAll('img[src^="blob:"]').length;
    }

    function siteP() {
        try {
            return window.__tyxySite || null;
        } catch (e0) {
            return null;
        }
    }

    function siteList(k) {
        var p = siteP();
        if (!p) {
            return [];
        }
        var a = p[k];
        return a instanceof Array ? a : [];
    }

    function siteMax() {
        var p = siteP();
        return p && p.max > 0 ? p.max : 16000;
    }

    function siteWait() {
        var p = siteP();
        return p && p.wait > 0 ? p.wait : 12000;
    }

    function siteFiles() {
        var p = siteP();
        return p && p.files > 0 ? p.files : 8;
    }

    function userBubbles() {
        var sels = siteList('user');
        for (var i = 0; i < sels.length; i++) {
            var c = 0;
            try {
                c = document.querySelectorAll(sels[i]).length;
            } catch (e1) {
                c = 0;
            }
            if (c > 0 && c < 400) {
                return c;
            }
        }
        return 0;
    }

    function convKey() {
        var p = siteP();
        if (!p || !p.conv) {
            return '';
        }
        try {
            var m = String(location.href).match(new RegExp(p.conv));
            return m ? m[0] : '';
        } catch (e2) {
            return '';
        }
    }

    function quotaNow() {
        var sels = siteList('quota');
        var i;
        for (i = 0; i < sels.length; i++) {
            try {
                var e = document.querySelector(sels[i]);
                if (!e) {
                    continue;
                }
                var t = flat(e.textContent || '');
                var m = t.match(/(\d+)/);
                if (m) {
                    return {n: parseInt(m[1], 10), t: t.slice(0, 42)};
                }
            } catch (e1) {
            }
        }
        try {
            var body = document.body ? (document.body.innerText || '') : '';
            var mm = body.match(/(?:还剩|剩余|还有|剩)\s*(\d+)\s*(?:条|次)/);
            if (mm) {
                return {n: parseInt(mm[1], 10), t: mm[0]};
            }
        } catch (e2) {
        }
        return null;
    }

    function blockText() {
        try {
            var t = document.body ? (document.body.innerText || '') : '';
            if (/请求过于频繁|发送太频繁|操作太频繁|稍后再试|too many requests|rate limit|请求被拒绝|服务繁忙|访问异常/i.test(t)) {
                return '页面在提示限流或繁忙';
            }
            if (/请先登录|扫码登录|登录后继续|please sign in|log in to continue/i.test(t.slice(0, 2600))) {
                return '页面在提示未登录';
            }
            if (/验证码|人机验证|拖动滑块|captcha|verify you are human/i.test(t)) {
                return '页面弹了人机验证';
            }
            var q = quotaNow();
            if (q && q.n <= 0) {
                return '免费额度已经用完（页面显示「' + q.t + '」），换个站或等额度恢复';
            }
        } catch (e3) {
        }
        return '';
    }

    async function deliverDeep(hay0, sample, chip0, ctx, ms) {
        var t0 = Date.now();
        var tick = 0;
        while (Date.now() - t0 < ms) {
            if (ctx && ctx.user >= 0 && userBubbles() > ctx.user) {
                return 'user';
            }
            if (ctx && ctx.conv && convKey() && convKey() !== ctx.conv) {
                return 'url';
            }
            if (tick % 3 === 0 && delivered(hay0, sample, chip0)) {
                return 'text';
            }
            if (flat(val(inputEl())).length === 0 && generating()) {
                return 'gen';
            }
            tick++;
            await sleep(700);
        }
        return delivered(hay0, sample, chip0) ? 'text' : '';
    }

    async function recheck(ctx, hay0, sample, chip0) {
        await sleep(1500);
        if (ctx && ctx.user >= 0 && userBubbles() > ctx.user) {
            return 'user';
        }
        if (ctx && ctx.conv && convKey() && convKey() !== ctx.conv) {
            return 'url';
        }
        if (delivered(hay0, sample, chip0)) {
            return 'text';
        }
        if (generating()) {
            return 'gen';
        }
        return '';
    }

    async function resendSame(text, sample, ctx) {
        var ta = inputEl();
        if (!ta) {
            return '';
        }
        log('没拿到回执，先当它没发出去：清一下挡路浮层，再把同一段重新放进输入框发一次');
        try {
            clearBlockers(2);
        } catch (eBL) {
        }
        await sleep(280);
        try {
            clearInput(ta);
        } catch (e4) {
        }
        await sleep(280);
        await typeText(text);
        await sleep(460);
        var hay1 = bodyText();
        var chip1 = chips();
        var b1 = sendBtn();
        if (b1 && usable(b1)) {
            realClick(b1);
        } else {
            var ta2 = inputEl();
            if (ta2) {
                try {
                    ta2.focus();
                } catch (e5) {
                }
                key(ta2, 'keydown', 'Enter', 13, false);
                key(ta2, 'keypress', 'Enter', 13, false);
                key(ta2, 'keyup', 'Enter', 13, false);
            }
        }
        return await deliverDeep(hay1, sample, chip1, ctx, Math.round(siteWait() * 0.8));
    }

    function chips() {
        var sel = '[class*="file-item"],[class*="fileItem"],[class*="attachment"],[class*="ds-file"],[class*="upload-item"]';
        return document.querySelectorAll(sel).length;
    }

    function hasName(name) {
        try {
            var t = document.body ? (document.body.innerText || '') : '';
            return t.indexOf(name) >= 0;
        } catch (e) {
            return false;
        }
    }

    function evidence(before, name) {
        return {thumb: thumbs() > before.thumb, chip: chips() > before.chip, name: hasName(name)};
    }

    function pushChunk(i, total, data) {
        if (i === 0) {
            chunks = [];
            chunkTotal = total;
        }
        chunks[i] = data;
        var got = 0;
        for (var k = 0; k < chunks.length; k++) {
            if (chunks[k]) {
                got++;
            }
        }
        return got;
    }

    function fileFromChunks(name, mime) {
        var b64 = chunks.join('');
        chunks = [];
        return b64ToFile(b64, name, mime);
    }

    async function attachImage(b64, name, mime) {
        window.__tyxyAttach = {ok: null, msg: 'running'};
        var file;
        try {
            file = b64ToFile(b64, name, mime);
        } catch (e) {
            window.__tyxyAttach = {ok: false, msg: '解码失败 ' + e.message};
            log('图片解码失败：' + e.message);
            return false;
        }
        return attachFile(file, name);
    }

    async function attachFile(file, name) {
        var before = {thumb: thumbs(), chip: chips()};
        var fi = document.querySelector('input[type="file"]');
        if (fi) {
            try {
                var dt = new DataTransfer();
                dt.items.add(file);
                fi.files = dt.files;
                fi.dispatchEvent(new Event('input', {bubbles: true}));
                fi.dispatchEvent(new Event('change', {bubbles: true}));
                log('已塞进 file input，' + Math.round(file.size / 1024) + 'KB');
            } catch (e) {
                log('file input 失败：' + e.message);
            }
        }
        for (var t = 0; t < 12; t++) {
            await sleep(500);
            var ev0 = evidence(before, name);
            if (ev0.thumb || ev0.chip || ev0.name) {
                await sleep(1200);
                window.__tyxyAttach = {ok: true, msg: 'input ' + JSON.stringify(evidence(before, name))};
                log('附件已挂上：' + JSON.stringify(evidence(before, name)));
                return true;
            }
        }
        var target = inputEl();
        for (var i = 0; i < 4 && target; i++) {
            try {
                var dt2 = new DataTransfer();
                dt2.items.add(file);
                ['dragenter', 'dragover', 'drop'].forEach(function (ty) {
                    target.dispatchEvent(new DragEvent(ty, {bubbles: true, cancelable: true, dataTransfer: dt2}));
                });
            } catch (e) {
            }
            await sleep(160);
            target = target.parentElement;
        }
        await sleep(1200);
        if (evidence(before, name).thumb || evidence(before, name).chip || evidence(before, name).name) {
            window.__tyxyAttach = {ok: true, msg: 'drag'};
            log('拖拽挂上了附件');
            return true;
        }
        try {
            var dt3 = new DataTransfer();
            dt3.items.add(file);
            var el = inputEl();
            el.focus();
            var ev = new ClipboardEvent('paste', {bubbles: true, cancelable: true, clipboardData: dt3});
            el.dispatchEvent(ev);
            await sleep(1500);
        } catch (e) {
            log('paste 兜底不可用：' + e.message);
        }
        var ev = evidence(before, name);
        var ok = ev.thumb || ev.chip || ev.name;
        window.__tyxyAttach = {ok: ok, msg: ok ? 'paste' : 'no evidence ' + JSON.stringify(ev)};
        log(ok ? '粘贴事件挂上了附件' : '页面没接这个附件（三种方式都试过）');
        return ok;
    }

    async function finishAttach(name, mime) {
        window.__tyxyAttach = {ok: null, msg: 'running'};
        var file;
        try {
            file = fileFromChunks(name, mime);
        } catch (e) {
            window.__tyxyAttach = {ok: false, msg: '分块拼装失败 ' + e.message};
            return false;
        }
        return attachFile(file, name);
    }

    var lastText = '';
    var lastSent = '';
    var timer = null;
    var baseline = '';

    function latest() {
        var els = document.querySelectorAll('.ds-markdown.ds-assistant-message-main-content');
        if (els.length > 0) {
            return els[els.length - 1];
        }
        var all = document.querySelectorAll('.ds-markdown');
        for (var i = all.length - 1; i >= 0; i--) {
            var m = all[i].closest ? all[i].closest('.ds-message') : null;
            if (m && m.className && String(m.className).indexOf('user') >= 0) {
                continue;
            }
            return all[i];
        }
        var pool = null;
        try {
            pool = replyPool();
        } catch (e1) {
            pool = null;
        }
        if (pool && pool.length) {
            for (var k = pool.length - 1; k >= 0; k--) {
                var n = pool[k];
                var r = null;
                try {
                    r = n.getBoundingClientRect();
                } catch (e2) {
                    r = null;
                }
                if (!r || r.width < 2 || r.height < 2) {
                    continue;
                }
                if (isUserNode(n)) {
                    continue;
                }
                var tt = flat(n.innerText || '');
                if (tt.length < 2) {
                    continue;
                }
                return n;
            }
        }
        try {
            var be = window.__tyxyBestEl;
            if (be && be.isConnected) {
                return be;
            }
        } catch (e3) {
        }
        try {
            guessReply();
            var be2 = window.__tyxyBestEl;
            if (be2 && be2.isConnected) {
                return be2;
            }
        } catch (e4) {
        }
        return null;
    }

    function scrollToEnd(el) {
        try {
            var p = el;
            for (var i = 0; i < 8 && p; i++) {
                if (p.scrollHeight > p.clientHeight + 40) {
                    p.scrollTop = p.scrollHeight;
                    return;
                }
                p = p.parentElement;
            }
        } catch (e) {
        }
    }

    function textOf(el) {
        if (!el) {
            return '';
        }
        var t = el.innerText || el.textContent || '';
        return t.replace(/\u200b/g, '').trim();
    }

    var LANDING_ANCHORS = ["常见问题", "另请参阅", "如何免费使用", "AI 聊天功能", "AI 聊天使用场景", "回答模式", "AI 工具", "免费 AI 聊天如何运作", "AI 聊天是免费的吗", "如何免费使用 AI 聊天"];
    var LANDING_MARKET = ["无需注册", "无需邮箱", "无需翻墙", "无付费墙", "起始积分", "24 小时可用", "免费试用", "付费墙", "隐藏收费", "海外账号", "免费提供"];

    function looksLikeLanding(t) {
        if (!t) {
            return false;
        }
        var s = String(t);
        var low = s.toLowerCase();
        var comment = 0;
        if (/用户\s*#/.test(s)) { comment++; }
        if (/★/.test(s)) { comment++; }
        if (/google\s*play/.test(low)) { comment++; }
        if (/web\s*·/.test(low)) { comment++; }
        if (/\d\.\d\d?\s*评分|评分\s*\d/.test(low)) { comment++; }
        if (comment >= 1) { return true; }
        var anchor = 0;
        for (var i = 0; i < LANDING_ANCHORS.length; i++) {
            if (s.indexOf(LANDING_ANCHORS[i]) >= 0) { anchor++; }
        }
        if (anchor >= 2) { return true; }
        var market = 0;
        for (var j = 0; j < LANDING_MARKET.length; j++) {
            if (s.indexOf(LANDING_MARKET[j]) >= 0) { market++; }
        }
        if (market >= 3) { return true; }
        return false;
    }

    function scan() {
        var el = latest();
        if (!el) {
            return;
        }
        var t = textOf(el);
        if (!t || t === lastText) {
            return;
        }
        lastText = t;
        scrollToEnd(el);
        clearTimeout(timer);
        timer = setTimeout(function () {
            var e2 = latest();
            var now = textOf(e2);
            if (!now || now === lastSent || now === baseline) {
                return;
            }
            if (looksLikeLanding(now)) {
                lastSent = now;
                return;
            }
            lastSent = now;
            try {
                TyxyAgent.onReply(now);
            } catch (e) {
            }
        }, 1700);
    }

    baseline = textOf(latest());

    function resetSeen() {
        lastText = '';
        lastSent = '';
        baseline = textOf(latest());
    }

    try {
        var rawPush = history.pushState;
        history.pushState = function () {
            var r = rawPush.apply(history, arguments);
            setTimeout(resetSeen, 400);
            return r;
        };
        var rawReplace = history.replaceState;
        history.replaceState = function () {
            var r = rawReplace.apply(history, arguments);
            setTimeout(resetSeen, 400);
            return r;
        };
    } catch (e) {
    }
    window.addEventListener('popstate', function () {
        setTimeout(resetSeen, 400);
    });

    var scanLast = 0;
    var scanTid = 0;
    function scanQueued() {
        var now = Date.now();
        if (now - scanLast >= 700) {
            scanLast = now;
            scan();
            return;
        }
        if (scanTid) {
            return;
        }
        scanTid = setTimeout(function () {
            scanTid = 0;
            scanLast = Date.now();
            scan();
        }, 700 - (now - scanLast));
    }
    if (!window.__tyxyWeb) {
        try {
            new MutationObserver(scanQueued).observe(document.body, {subtree: true, childList: true, characterData: true});
        } catch (e) {
        }
        setInterval(scan, 1500);
    }

    if (!window.__tyxyWeb) {
        setInterval(function () {
            try {
                window.scrollBy(0, Math.round(Math.random() * 40 - 20));
                document.dispatchEvent(new MouseEvent('mousemove', {
                    bubbles: true,
                    clientX: Math.round(Math.random() * window.innerWidth),
                    clientY: Math.round(Math.random() * window.innerHeight)
                }));
            } catch (e) {
            }
        }, 23000 + Math.round(Math.random() * 17000));
    }


    function lastState() {
        return JSON.stringify({g: generating(), t: lastReply(), on: navigator.onLine !== false});
    }

    var REPLY_SEL = ['.ds-markdown', '[data-testid="message_text_content"]', '[class*="markdown-body"]',
        '[class*="hyc-content"]', '[class*="agent-chat__bubble"]', '[class*="chat-bubble"]',
        '[class*="message-content"]', '[class*="message_content"]', '[class*="assistant-message"]',
        '[class*="answer-content"]', '[class*="reply-content"]', '[class*="markdown"]',
        '[class*="answer"]', '[class*="md-content"]', '[class*="ai-content"]', '[class*="bot-content"]',
        '[class*="assistant-content"]', '[class*="chat-content"]', '[class*="content-block"]'];

    function replyPool() {
        var p = presetOf();
        var sels = [];
        var m0 = learnedAll()[storeHost()];
        if (m0 && m0.reply) {
            sels.push(m0.reply);
        }
        var sa = siteList('ai');
        for (var si = 0; si < sa.length; si++) {
            sels.push(sa[si]);
        }
        if (p && p.reply) {
            sels.push(p.reply);
        }
        var m = m0;
        for (var i = 0; i < REPLY_SEL.length; i++) {
            sels.push(REPLY_SEL[i]);
        }
        for (var s = 0; s < sels.length; s++) {
            var ns = null;
            try {
                ns = document.querySelectorAll(sels[s]);
            } catch (e) {
                continue;
            }
            if (!ns || !ns.length) {
                continue;
            }
            var live = 0;
            var lmax = 0;
            for (var j = 0; j < ns.length; j++) {
                var rj = null;
                try {
                    rj = ns[j].getBoundingClientRect();
                } catch (ej) {
                    rj = null;
                }
                if (!rj || rj.width < 2 || rj.height < 2) {
                    continue;
                }
                live++;
                var tj = flat(ns[j].innerText || '');
                if (tj.length > lmax) {
                    lmax = tj.length;
                }
            }
            if (live < 1) {
                continue;
            }
            if (s < 2 && lmax < 8) {
                continue;
            }
            lastReplySel = sels[s];
            return ns;
        }
        return null;
    }

    function learnStr(kind, sel) {
        if (!sel || sel.length < 3) {
            return;
        }
        var m = learnedAll();
        var host = storeHost();
        if (!m[host]) {
            m[host] = {};
        }
        if (m[host][kind] === sel) {
            return;
        }
        m[host][kind] = sel;
        try {
            localStorage.setItem(LEARN, JSON.stringify(m));
        } catch (e) {
        }
    }

    function togEl(k) {
        var pool = [];
        try {
            pool = document.querySelectorAll('.ds-toggle-button,[class*="toggle-button"],[role="switch"],[aria-pressed],[class*="switch"],[class*="chip"],[class*="Chip"],[class*="tab"]');
        } catch (e) {
            return null;
        }
        var hit = null;
        for (var i = 0; i < pool.length; i++) {
            var e = pool[i];
            if (e.offsetParent === null) {
                continue;
            }
            var t = flat((e.innerText || '') + ' ' + (e.getAttribute('aria-label') || '') + ' ' + (e.title || ''));
            if (t.indexOf(k) >= 0) {
                hit = e;
                break;
            }
        }
        return hit;
    }

    function swOn(e) {
        var ap = e.getAttribute('aria-pressed');
        if (ap === null) {
            ap = e.getAttribute('aria-checked');
        }
        if (ap === 'true') {
            return true;
        }
        if (ap === 'false') {
            return false;
        }
        var c = (e.className || '').toString();
        return c.indexOf('selected') >= 0 || c.indexOf('active') >= 0;
    }

    function isUserNode(e) {
        var p = e;
        for (var d = 0; d < 4 && p; d++) {
            var c = (p.className || '').toString();
            if (/user|self|right|outgoing|human|query|mine|question/i.test(c)) {
                return true;
            }
            p = p.parentElement;
        }
        return false;
    }

    var lastReplySel = '';

    function autoLearn(txt) {
        var el = null;
        try {
            el = window.__tyxyBestEl;
        } catch (e0) {
            el = null;
        }
        if (!el || !el.isConnected) {
            return '';
        }
        if (!txt || txt.length < 20) {
            return '';
        }
        if (isUserNode(el)) {
            return '';
        }
        var s = selOf(el);
        if (!s || s.length < 3) {
            return '';
        }
        var hits = null;
        try {
            hits = document.querySelectorAll(s);
        } catch (e1) {
            return '';
        }
        if (!hits || hits.length < 1 || hits.length > 3) {
            return '';
        }
        var chk = flat(hits[hits.length - 1].innerText || '');
        if (chk.length < txt.length * 0.5) {
            return '';
        }
        try {
            var m = learnedAll();
            var host = storeHost();
            if (m[host] && m[host].reply) {
                return '';
            }
        } catch (e2) {
        }
        learnStr('reply', s);
        try {
            window.__tyxyAutoSel = s;
        } catch (e3) {
        }
        return s;
    }

    var rcText = '';
    var rcLen = -1;
    var rcAt = 0;
    var rcSent = '';

    function lastReply() {
        var L0 = 0;
        try {
            L0 = document.body ? String(document.body.innerText || '').length : 0;
        } catch (eL) {
            L0 = 0;
        }
        var sn0 = '';
        try {
            sn0 = String(window.__tyxySent || '');
        } catch (eS) {
            sn0 = '';
        }
        var nw0 = Date.now();
        if (rcLen === L0 && rcSent === sn0 && nw0 - rcAt < 4000 && rcText.length > 0) {
            return rcText;
        }
        var best = '';
        var ns = null;
        var pooled = false;
        try {
            ns = replyPool();
        } catch (e) {
            ns = null;
        }
        if (ns && ns.length) {
            for (var i = ns.length - 1; i >= 0 && i >= ns.length - 4; i--) {
                var n = ns[i];
                var rn = null;
                try {
                    rn = n.getBoundingClientRect();
                } catch (en) {
                    rn = null;
                }
                if (!rn || rn.width < 2 || rn.height < 2) {
                    continue;
                }
                if (isUserNode(n)) {
                    continue;
                }
                var t = flat(n.innerText || n.textContent || '');
                if (t.length > best.length) {
                    best = t;
                }
            }
        }
        if (best.length >= 8) {
            pooled = true;
        }
        if (best.length < 8) {
            best = guessReply();
        }
        if (!pooled) {
            autoLearn(best);
        }
        if (best.length < 8) {
            var busyNow = false;
            try {
                busyNow = generating();
            } catch (e7) {
                busyNow = false;
            }
            if (!busyNow) {
                var tailLen = 0;
                try {
                    tailLen = rawTail().length;
                } catch (e8) {
                    tailLen = 0;
                }
                if (tailLen > 30) {
                    window.__tyxyEmpty = (window.__tyxyEmpty || 0) + 1;
                    if (window.__tyxyEmpty >= 3) {
                        window.__tyxyEmpty = 0;
                        try {
                            var m2 = learnedAll();
                            var h2 = storeHost();
                            if (m2 && m2[h2] && m2[h2].reply) {
                                delete m2[h2].reply;
                                localStorage.setItem(LEARN, JSON.stringify(m2));
                                window.__tyxyAutoSel = '';
                            }
                        } catch (e9) {
                        }
                    }
                }
            }
        } else {
            window.__tyxyEmpty = 0;
        }
        var out0 = best.length > 4000 ? best.substring(best.length - 4000) : best;
        rcText = out0;
        rcLen = L0;
        rcAt = nw0;
        rcSent = sn0;
        return out0;
    }

    function chats() {
        var out = [];
        var seen = {};
        function add(t, h) {
            if (!h || seen[h]) {
                return;
            }
            var s = flat(t).slice(0, 60);
            if (!s) {
                return;
            }
            seen[h] = 1;
            out.push({t: s, h: h});
        }
        var sels = ['a[href*="/a/chat/s/"]', 'a[href*="/chat/s/"]', '[data-chat-id]'];
        for (var s = 0; s < sels.length; s++) {
            var ns = document.querySelectorAll(sels[s]);
            for (var i = 0; i < ns.length && out.length < 80; i++) {
                var n = ns[i];
                var h = n.getAttribute('href') || n.getAttribute('data-chat-id') || '';
                if (h && h.indexOf('/') < 0) {
                    h = location.origin + '/a/chat/s/' + h;
                } else if (h && h.charAt(0) === '/') {
                    h = location.origin + h;
                }
                add(n.innerText || n.textContent, h);
            }
        }
        return JSON.stringify(out);
    }

    function chatsPrep() {
        var sels = ['[aria-label*="历史"]', '[aria-label*="侧边"]', '[aria-label*="history"]', '[aria-label*="sidebar"]',
            'button[title*="历史"]', 'button[aria-label*="菜单"]'];
        for (var s = 0; s < sels.length; s++) {
            try {
                var n = document.querySelector(sels[s]);
                if (n && n.offsetParent !== null) {
                    realClick(n);
                    return 'clicked-' + s;
                }
            } catch (e) {
            }
        }
        try {
            var all = document.querySelectorAll('button,[role="button"]');
            for (var i = 0; i < all.length; i++) {
                var a = (all[i].getAttribute('aria-label') || '') + ' ' + (all[i].title || '') + ' ' + (all[i].innerText || '');
                if (/历史|会话|侧栏|侧边|history|sidebar/i.test(a) && all[i].offsetParent !== null) {
                    realClick(all[i]);
                    return 'clicked-by-text';
                }
            }
        } catch (e) {
        }
        return 'not-found';
    }

    function selOf(e) {
        if (!e) {
            return '';
        }
        var tag = String(e.tagName || '').toLowerCase();
        if (tag.length === 0 || tag === 'html' || tag === 'body') {
            return '';
        }
        var id = String(e.getAttribute && (e.getAttribute('id') || '') || '');
        if (id.length >= 4 && id.length <= 40 && !/[0-9]{5,}/.test(id)) {
            return '#' + id;
        }
        var cl = '';
        try {
            cl = String(e.className || '');
        } catch (e2) {
            cl = '';
        }
        var parts = cl.split(/\s+/);
        var keep = [];
        for (var i = 0; i < parts.length && keep.length < 2; i++) {
            var c = parts[i];
            if (c.length < 3 || c.length > 40) {
                continue;
            }
            if (/^[0-9]/.test(c)) {
                continue;
            }
            if (/^(active|open|show|on|off|selected|focus|hover)$/i.test(c)) {
                continue;
            }
            keep.push(c);
        }
        if (keep.length === 0) {
            return '';
        }
        return tag + '.' + keep.join('.');
    }

    function learningAny(x, y, kind) {
        var px = Number(x);
        var py = Number(y);
        var k = kind || 'reply';
        if (!(px > 0) || !(py > 0)) {
            px = Math.round(innerWidth * 0.5);
            py = Math.round(innerHeight * 0.55);
        }
        var e = null;
        try {
            e = document.elementFromPoint(px, py);
        } catch (e0) {
            e = null;
        }
        if (!e) {
            return '那个位置没点到东西，换一个位置再点';
        }
        var ip = null;
        try {
            ip = inputEl0();
        } catch (e1) {
            ip = null;
        }
        var hit = null;
        var probe = e;
        var d = 0;
        if (k === 'input') {
            for (d = 0; d < 8 && probe; d++) {
                var tg = null;
                try {
                    tg = editableNode(probe);
                } catch (e2) {
                    tg = null;
                }
                if (tg && !isSearchBox(tg)) {
                    hit = probe;
                    break;
                }
                probe = probe.parentElement;
            }
            if (!hit) {
                return '这个点附近没找到输入框，点输入框本体或它的边框再试';
            }
        } else if (k === 'send') {
            for (d = 0; d < 8 && probe; d++) {
                var nm = String(probe.tagName || '').toLowerCase();
                var role = probe.getAttribute ? String(probe.getAttribute('role') || '') : '';
                var svg = false;
                try {
                    svg = !!probe.querySelector('svg');
                } catch (e3) {
                    svg = false;
                }
                if (nm === 'button' || nm === 'img' || role === 'button' || svg) {
                    hit = probe;
                    break;
                }
                probe = probe.parentElement;
            }
            if (!hit) {
                return '这个点附近没找到按钮，点发送键本身再试';
            }
        } else if (k === 'reply') {
            for (d = 0; d < 8 && probe; d++) {
                if (ip && probe.contains && probe.contains(ip)) {
                    probe = probe.parentElement;
                    continue;
                }
                var t3 = '';
                try {
                    t3 = String(probe.innerText || '').trim();
                } catch (e4) {
                    t3 = '';
                }
                if (t3.length >= 20 && t3.length <= 8000 && !isUserNode(probe)) {
                    hit = probe;
                    break;
                }
                probe = probe.parentElement;
            }
            if (!hit) {
                return '这个位置往上没找到正文容器，点回复正文中间再试';
            }
        } else {
            for (d = 0; d < 6 && probe; d++) {
                var t4 = '';
                try {
                    t4 = flat(probe.innerText || (probe.getAttribute ? (probe.getAttribute('aria-label') || '') : ''));
                } catch (e5) {
                    t4 = '';
                }
                if (t4.length >= 2 && t4.length <= 40) {
                    hit = probe;
                    break;
                }
                probe = probe.parentElement;
            }
            if (!hit) {
                return '这个点附近没找到可记的小控件';
            }
        }
        var sel = selOf(hit);
        if (!sel || sel.length < 3) {
            return '取不到这个元素的稳定特征（id/类名），换一个位置再点';
        }
        learnStr(k, sel);
        var cnt = 0;
        try {
            cnt = document.querySelectorAll(sel).length;
        } catch (e6) {
            cnt = 0;
        }
        var head = '';
        try {
            head = flat(hit.innerText || hit.value || '').slice(0, 60);
        } catch (e7) {
            head = '';
        }
        var nm2 = k === 'input' ? '输入框' : (k === 'send' ? '发送键' : (k === 'reply' ? '回复区' : k));
        return '已记住这一站的' + nm2 + '：' + sel + '（当前匹配 ' + cnt + ' 个）' + (head ? '　开头「' + head + '」' : '');
    }

    function learning(x, y) {
        var px = Number(x);
        var py = Number(y);
        if (!(px > 0) || !(py > 0)) {
            var b = document.body;
            var mid = innerHeight * 0.55;
            px = Math.round(innerWidth * 0.5);
            py = Math.round(mid);
        }
        var e = null;
        try {
            e = document.elementFromPoint(px, py);
        } catch (e0) {
            e = null;
        }
        if (!e) {
            return '那个位置没点到东西，换回复正文中间的位置再试';
        }
        var ip = inputEl0();
        var hit = null;
        var probe = e;
        for (var d = 0; d < 8 && probe; d++) {
            if (ip && probe.contains && probe.contains(ip)) {
                break;
            }
            var t = '';
            try {
                t = String(probe.innerText || '').trim();
            } catch (e3) {
                t = '';
            }
            if (t.length >= 20 && t.length <= 8000) {
                hit = probe;
                break;
            }
            probe = probe.parentElement;
        }
        if (!hit) {
            return '这一块没有正文（往上找了 8 层也没有 20 字以上的文本），点在回复内容的中间再试';
        }
        var sel = selOf(hit);
        if (!sel) {
            var up = hit;
            for (var u = 0; u < 3 && up; u++) {
                sel = selOf(up);
                if (sel) {
                    break;
                }
                up = up.parentElement;
            }
        }
        if (!sel) {
            return '这块没有可用的类名或 id，学不了。换个位置点：点回复正文里的一段字上';
        }
        learnStr('reply', sel);
        var t2 = '';
        try {
            t2 = String(hit.innerText || '').trim();
        } catch (e4) {
            t2 = '';
        }
        var cnt = 0;
        try {
            cnt = document.querySelectorAll(sel).length;
        } catch (e5) {
            cnt = 0;
        }
        return '记住了这一站的回复区：' + sel + '（现在这一页匹配到 ' + cnt + ' 块）\n读到的开头：'
            + t2.slice(0, 60) + (t2.length > 60 ? '…' : '');
    }

    function diagPage() {
        var o = [];
        o.push('地址：' + String(location.href || '').slice(0, 130));
        o.push('标题：' + String(document.title || '').slice(0, 60));
        var ip = null;
        try {
            ip = inputEl0();
        } catch (e1) {
            ip = null;
        }
        if (ip) {
            var r1 = rectOf(ip);
            o.push('输入框：有　' + String(ip.tagName || '').toLowerCase()
                + ' id=' + String(ip.id || '-')
                + ' class=' + String(ip.className || '').slice(0, 36)
                + '　' + Math.round(r1.width) + 'x' + Math.round(r1.height));
        } else {
            o.push('输入框：没找到（这一站可能停在列表/首页，或结构变了）');
        }
        var bp = '';
        try {
            bp = badPage();
        } catch (e2) {
            bp = '';
        }
        o.push('页面判定：' + (bp ? bp.slice(0, 70) : '正常，不是错误页/搜索页/落地页'));
        var gn = false;
        try {
            gn = generating();
        } catch (e3) {
            gn = false;
        }
        o.push('生成中：' + (gn ? '是（等它停）' : '否'));
        var pool = null;
        try {
            pool = replyPool();
        } catch (e4) {
            pool = null;
        }
        if (pool && pool.length) {
            var mx = 0;
            for (var i = 0; i < pool.length; i++) {
                var t2 = String(pool[i].innerText || '');
                if (t2.length > mx) {
                    mx = t2.length;
                }
            }
            o.push('回复选择器：命中 ' + lastReplySel + '（' + pool.length + ' 个元素，最长 ' + mx + ' 字）');
        } else {
            o.push('回复选择器：一个都没中（全靠整页兜底）');
        }
        var g1 = '';
        try {
            g1 = guessReply();
        } catch (e5) {
            g1 = '';
        }
        o.push('整页兜底：' + g1.length + ' 字' + (g1.length > 0 ? '　开头「' + g1.slice(0, 80).replace(/\n/g, ' ') + '」' : ''));
        var g2 = '';
        try {
            g2 = rawTail();
        } catch (e6) {
            g2 = '';
        }
        o.push('整页差集：' + g2.length + ' 字' + (g2.length > 0 ? '　开头「' + g2.slice(0, 80).replace(/\n/g, ' ') + '」' : ''));
        var top = [];
        try {
            var ds = document.querySelectorAll('div,article,section');
            for (var j = 0; j < ds.length; j++) {
                var e = ds[j];
                var rr = null;
                try {
                    rr = e.getBoundingClientRect();
                } catch (e7) {
                    rr = null;
                }
                if (!rr || rr.width < 2 || rr.height < 2) {
                    continue;
                }
                if (e.children.length > 30) {
                    continue;
                }
                var tt = String(e.innerText || '').trim();
                if (tt.length < 20 || tt.length > 9000) {
                    continue;
                }
                top.push({c: (String(e.className || '').slice(0, 40) || String(e.tagName || '')), n: tt.length});
            }
        } catch (e8) {
        }
        top.sort(function (a, b) {
            return b.n - a.n;
        });
        var tb = [];
        for (var k = 0; k < top.length && k < 3; k++) {
            tb.push(top[k].n + '字 ' + top[k].c);
        }
        var lr = '';
        try {
            var mm = learnedAll();
            var hh = storeHost();
            lr = mm && mm[hh] && mm[hh].reply ? mm[hh].reply : '';
        } catch (e9) {
            lr = '';
        }
        o.push('已学回复选择器：' + (lr || '还没学（会自动学一个，或你教它）'));
        var au = '';
        try {
            au = window.__tyxyAutoSel || '';
        } catch (ea) {
            au = '';
        }
        o.push('这次自动学：' + (au || '没学'));
        var lh = '';
        try {
            var le = latest();
            if (!le) {
                lh = '没命中（这一站没有原生推送，靠本机轮询读）';
            } else {
                var lt = flat(le.innerText || '');
                lh = '命中 ' + String(le.tagName || '').toLowerCase() + ' class=' + String(le.className || '').slice(0, 30)
                    + '　' + lt.length + ' 字';
            }
        } catch (el) {
            lh = '读不到';
        }
        o.push('推送链路：' + lh);
        o.push('页面最长三块：' + (tb.length ? tb.join('　|　') : '没有明显正文块'));
        o.push('提示：兜底和差集都能读到字就说明能读，只是选择器没配对；读不到就换个位置点一下回复正文，再用 site do=\"learn\" 教它。');
        return o.join('\n');
    }

    function rescue() {
        var out = {};
        try {
            out.kill = killShare();
        } catch (e) {
            out.kill = 'err';
        }
        try {
            out.modal = modalEls().length;
        } catch (e) {
            out.modal = -1;
        }
        try {
            out.gen = generating();
        } catch (e) {
            out.gen = false;
        }
        try {
            window.scrollTo(0, document.body.scrollHeight);
            var sv = document.querySelector('.ds-scroll-area,[class*="scroll"]');
            if (sv) {
                sv.scrollTop = sv.scrollHeight;
            }
            out.atBottom = true;
        } catch (e) {
            out.atBottom = false;
        }
        try {
            var ta = inputEl();
            out.input = ta ? flat(val(ta)).length : -1;
        } catch (e) {
            out.input = -1;
        }
        try {
            out.msgs = document.querySelectorAll('.ds-markdown.ds-assistant-message-main-content').length;
        } catch (e) {
            out.msgs = -1;
        }
        out.online = navigator.onLine !== false;
        try {
            if (window.TyxyAgent && window.TyxyAgent.onRescue) {
                window.TyxyAgent.onRescue(JSON.stringify(out));
            }
        } catch (e) {
        }
        return out;
    }

    function openChat(href) {
        if (!href) {
            return false;
        }
        if (/\/share|share\/|shared/i.test(href)) {
            log('这个链接是分享页，不点');
            return false;
        }
        var want = String(href).replace(/\/+$/, '');
        try {
            var as = document.querySelectorAll('a[href]');
            for (var i = 0; i < as.length; i++) {
                var h = (as[i].href || '').replace(/\/+$/, '');
                if (h && h === want) {
                    as[i].click();
                    return true;
                }
            }
        } catch (e) {
        }
        try {
            location.href = href;
            return true;
        } catch (e) {
            return false;
        }
    }

    function health() {
        var o = null;
        try {
            o = window.Tyxy.probe();
        } catch (e) {
            o = {err: String(e)};
        }
        try {
            var t = (document.title || '') + ' ' + (location.href || '');
            o.login = /\/sign_in|\/login|登录|登陆|sign in|log in/i.test(t) && !o.input;
            o.share = !!sharePanel();
            o.shareBlock = window.__tyxyShareBlock || 0;
            o.tapLog = (window.__tyxyTapLog || []).slice(-6);
            o.href = location.href;
            if (o.err) {
                o.state = 2;
                o.why = '脚本报错：' + o.err;
            } else if (o.login) {
                o.state = 3;
                o.why = '像是被退回登录页了';
            } else if (!o.input) {
                o.state = 2;
                var bp = badPage();
                o.why = bp ? bp : '页面上没有输入框';
            } else if (o.modal > 0 || o.share) {
                o.state = 1;
                o.why = '有弹层挡着（' + o.modal + ' 层）';
            } else if (!o.sendBtn || o.sendBtn.indexOf('ok') < 0) {
                o.state = 1;
                o.why = '发送键现在按不了（多半在生成中）';
            } else {
                o.state = 0;
                o.why = '正常';
            }
        } catch (e) {
            o.state = 2;
            o.why = '检查出错：' + e;
        }
        return o;
    }

    function repair() {
        var done = [];
        try {
            var f = forceShare();
            if (f !== 'none') {
                done.push('share:' + f);
            }
        } catch (e) {
        }
        try {
            var all = document.querySelectorAll('div,section');
            var vh = window.innerHeight;
            var hasShare = false;
            try {
                hasShare = !!sharePanel();
            } catch (e) {
            }
            for (var i = 0; i < all.length && i < 900; i++) {
                var n = all[i];
                var r = n.getBoundingClientRect();
                if (r.width < window.innerWidth * 0.8 || r.height < vh * 0.8) {
                    continue;
                }
                var t = flat(n.textContent || '');
                if (t.indexOf('创建分享链接') >= 0 || t.indexOf('选择对话') >= 0) {
                    n.style.visibility = 'hidden';
                    n.style.pointerEvents = 'none';
                    done.push('hide-share');
                    continue;
                }
                if (t.length === 0 && hasShare) {
                    var st = window.getComputedStyle(n);
                    if (st.position === 'fixed' || st.position === 'absolute') {
                        var zi = parseInt(st.zIndex, 10);
                        if (!isNaN(zi) && zi >= 50) {
                            n.style.pointerEvents = 'none';
                            n.style.visibility = 'hidden';
                            done.push('hide-mask');
                        }
                    }
                }
            }
        } catch (e) {
        }
        try {
            document.documentElement.style.overflow = '';
            document.body.style.overflow = '';
            document.body.style.pointerEvents = '';
            var rt = document.getElementById('root');
            if (rt) {
                rt.style.pointerEvents = '';
                rt.style.filter = '';
            }
        } catch (e) {
        }
        try {
            window.scrollTo(0, document.body.scrollHeight);
            var sv = document.querySelector('.ds-scroll-area,[class*="scroll"]');
            if (sv) {
                sv.scrollTop = sv.scrollHeight;
            }
        } catch (e) {
        }
        try {
            var ta = inputEl();
            if (ta) {
                ta.focus();
            }
        } catch (e) {
        }
        var r = JSON.stringify({ok: true, done: done.join(','), modal: modalEls().length});
        log('维修网页：' + r);
        return r;
    }

    function stopGen() {
        var els = document.querySelectorAll('div[role="button"],button');
        var best = null;
        for (var i = 0; i < els.length; i++) {
            var e = els[i];
            if (e.offsetParent === null) {
                continue;
            }
            var a = flat((e.getAttribute('aria-label') || '') + ' ' + (e.title || '') + ' ' + (e.getAttribute('data-testid') || ''));
            var t = flat(e.innerText || '');
            if (/停止生成|停止回答|停止输出|stop generating|stop streaming/i.test(a)) {
                best = e;
                break;
            }
            if (t === '停止' || t === 'Stop' || t === '停止生成') {
                best = e;
                break;
            }
        }
        if (!best) {
            log('没找到明确的停止按钮，不乱点');
            return false;
        }
        if (blockedClick(best)) {
            return false;
        }
        realClick(best);
        return true;
    }

    function domList(kw, max) {
        var k = flat(String(kw || '')).toLowerCase();
        var lim = max > 0 ? max : 40;
        var out = [];
        var all = document.querySelectorAll('button,[role="button"],a,[contenteditable="true"],input,textarea,[class*="btn"],[class*="item"],[class*="tab"],li');
        for (var i = 0; i < all.length && out.length < lim; i++) {
            var n = all[i];
            if (!n.offsetParent) {
                continue;
            }
            var r = n.getBoundingClientRect();
            if (r.width < 10 || r.height < 8) {
                continue;
            }
            if (r.bottom < 0 || r.top > window.innerHeight) {
                continue;
            }
            var t = flat(n.innerText || n.value || '');
            if (!t) {
                t = flat(n.getAttribute('aria-label') || n.getAttribute('placeholder') || n.getAttribute('title') || '');
            }
            if (!t) {
                continue;
            }
            if (k.length > 0 && t.toLowerCase().indexOf(k) < 0) {
                continue;
            }
            out.push({
                t: t.slice(0, 36),
                g: n.tagName,
                x: Math.round(r.left + r.width / 2),
                y: Math.round(r.top + r.height / 2),
                w: Math.round(r.width),
                h: Math.round(r.height)
            });
        }
        return JSON.stringify(out);
    }

    var FEAT_SAME = [['联网搜索', '联网', '智能搜索', '搜索', '联网搜索模式'], ['深度思考', '思考', 'R1', '深度思考模式']];

    function featKey(s) {
        var t = flat(String(s || ''));
        if (!t) {
            return '';
        }
        for (var i = 0; i < FEAT_SAME.length; i++) {
            for (var j = 0; j < FEAT_SAME[i].length; j++) {
                if (t === FEAT_SAME[i][j] || t.indexOf(FEAT_SAME[i][j]) >= 0) {
                    return FEAT_SAME[i][0];
                }
            }
        }
        return t;
    }

    function featAlias(s) {
        var t = flat(String(s || ''));
        var k = featKey(t);
        for (var i = 0; i < FEAT_SAME.length; i++) {
            if (FEAT_SAME[i][0] === k) {
                var out = [];
                for (var j = 0; j < FEAT_SAME[i].length; j++) {
                    out.push(FEAT_SAME[i][j]);
                }
                if (out.indexOf(t) < 0) {
                    out.unshift(t);
                }
                return out;
            }
        }
        return [t];
    }

    function challenge() {
        try {
            var t = String(document.title || '');
            var b = document.body ? String(document.body.innerText || '').slice(0, 500) : '';
            var hasInput = !!inputEl0();
            if (/Just a moment|Attention Required|Verify you are human|Checking your browser/i.test(t)) {
                return '这一站正在做人机验证（Cloudflare），等它自己过，最多 20 秒';
            }
            if (!hasInput && /正在进行安全验证|请稍候|Just a moment|安全服务防护/i.test(b)) {
                return '这一站正在做人机验证（Cloudflare），等它自己过，最多 20 秒';
            }
            if (/请按住滑块|拖动到最右边|滑动验证/.test(b)) {
                return '这一站要拖滑块验证（阿里云），得你自己拖一下，我拖会失败';
            }
            if (!hasInput && document.querySelector('#challenge-form,.cf-turnstile,iframe[src*="challenges.cloudflare.com"]')) {
                return '这一站有人机验证正在核对，等几秒';
            }
        } catch (e) {
        }
        return '';
    }

    function featbarJson() {
        var p = null;
        try {
            p = presetOf();
        } catch (e) {
        }
        var out = [];
        var seen = {};
        var ts = [];
        try {
            ts = togs();
        } catch (e2) {
            ts = [];
        }
        for (var i = 0; i < ts.length; i++) {
            var t = ts[i];
            if (!t || !t.k) {
                continue;
            }
            var fk = featKey(t.n || t.k);
            if (!fk || seen[fk]) {
                continue;
            }
            seen[fk] = 1;
            out.push({n: t.n || t.k, k: t.k, on: t.on === true ? 1 : (t.on === false ? 0 : -1)});
        }
        if (p && p.feat) {
            for (var j = 0; j < p.feat.length; j++) {
                var k2 = p.feat[j];
                if (!k2) {
                    continue;
                }
                var fk2 = featKey(k2);
                if (!fk2 || seen[fk2]) {
                    continue;
                }
                seen[fk2] = 1;
                var on2 = null;
                try {
                    on2 = togOn(k2);
                } catch (e3) {
                }
                out.push({n: k2, k: k2, on: on2 === true ? 1 : (on2 === false ? 0 : -1)});
            }
        }
        return JSON.stringify({site: p ? (p.n || '') : '', host: location.host, list: out});
    }

    function tapFeat(k) {
        var raw = flat(String(k || ''));
        if (!raw) {
            return 'no: 要功能名';
        }
        var names = featAlias(raw);
        for (var z = 0; z < names.length; z++) {
            var r0 = tapFeatOne(names[z]);
            if (r0.indexOf('ok') === 0) {
                return r0;
            }
        }
        return 'no: 页面上没找到「' + raw + '」这个开关（' + names.join(' / ') + '），可能这一站没这功能，或要先登录';
    }

    function tapFeatOne(key) {
        var pool = [];
        try {
            pool = document.querySelectorAll('[aria-pressed],[role="switch"],[class*="toggle"],[class*="Toggle"],[class*="switch"],[class*="Switch"],[class*="chip"],[class*="Chip"],[class*="tab"],[class*="Tab"]');
        } catch (e) {
            pool = [];
        }
        for (var i = 0; i < pool.length; i++) {
            var e1 = pool[i];
            if (!e1.offsetParent) {
                continue;
            }
            var r1 = e1.getBoundingClientRect();
            if (r1.width < 8 || r1.height < 8) {
                continue;
            }
            var t1 = flat((e1.innerText || '') + ' ' + (e1.getAttribute('aria-label') || '') + ' ' + (e1.getAttribute('title') || ''));
            if (t1.indexOf(key) < 0) {
                continue;
            }
            var now = swOn(e1);
            var okc = realClick(e1);
            if (okc) {
                var after = null;
                try {
                    after = swOn(e1);
                } catch (e2) {
                }
                return 'ok: 点了「' + flat(t1).slice(0, 16) + '」' + (now !== null && after !== null ? (now === after ? '（状态没变，可能已是当前）' : '，现在' + (after ? '开' : '关')) : '');
            }
        }
        return clickText(key, 0, false);
    }

    function clickText(t, nth, exact) {
        var k = flat(String(t || '')).toLowerCase();
        if (!k) {
            return 'no: 要文字';
        }
        var n = typeof nth === 'number' && nth >= 0 ? nth : 0;
        var hits = [];
        var all = document.querySelectorAll('button,[role="button"],a,[class*="btn"],[class*="item"],[class*="tab"],li,span,div');
        for (var i = 0; i < all.length && hits.length < 40; i++) {
            var e = all[i];
            if (!e.offsetParent) {
                continue;
            }
            var tt = flat(e.innerText || '');
            if (!tt || tt.length > 60) {
                continue;
            }
            var low = tt.toLowerCase();
            if (exact ? low === k : low.indexOf(k) >= 0) {
                hits.push(e);
            }
        }
        if (hits.length === 0) {
            return 'no: 页面上没有含“' + t + '”的可点元素';
        }
        var el = hits[Math.min(n, hits.length - 1)];
        try {
            el.scrollIntoView({block: 'center'});
        } catch (e2) {
        }
        var ok = realClick(el);
        return ok ? 'ok: 网页里点了“' + flat(el.innerText).slice(0, 20) + '”' : 'no: 点了但页面没反应';
    }

    function clickIdDom(kw, nth) {
        var k = flat(String(kw || ''));
        if (!k) {
            return 'no: 要 id';
        }
        var low = k.toLowerCase();
        var all = document.querySelectorAll('[id]');
        var hits = [];
        for (var i = 0; i < all.length && hits.length < 40; i++) {
            var e = all[i];
            if (!e.offsetParent) {
                continue;
            }
            if (String(e.id || '').toLowerCase().indexOf(low) < 0) {
                continue;
            }
            var r = e.getBoundingClientRect();
            if (r.width < 6 || r.height < 6) {
                continue;
            }
            hits.push(e);
        }
        if (hits.length === 0) {
            return 'no: 没有 id 含 ' + k + ' 的元素';
        }
        var n = typeof nth === 'number' && nth > 0 ? nth : 0;
        var el = hits[Math.min(n, hits.length - 1)];
        try {
            el.scrollIntoView({block: 'center'});
        } catch (e3) {
        }
        return realClick(el) ? ('ok: 网页里点了 id 含 ' + k) : 'no: 点了没反应';
    }

    function newChat() {
        location.href = (window.__tyxyHome || (location.origin + '/'));
        return true;
    }

    window.Tyxy = {
        pageText: function (max) {
            var cap = max && max > 200 ? Number(max) : 4000;
            var b = document.body;
            if (!b) {
                return '';
            }
            var t = String(b.innerText || '');
            if (t.length > cap) {
                t = t.slice(0, cap) + '\n（后面还有 ' + (t.length - cap) + ' 字，要更多就加 max）';
            }
            return t;
        },

        pageTitle: function () {
            try {
                return String(document.title || '') + ' | ' + location.href;
            } catch (e) {
                return '';
            }
        },

        pageLinks: function (max) {
            var cap = max && max > 5 ? Number(max) : 60;
            var out = [];
            var as = document.querySelectorAll('a[href]');
            for (var i = 0; i < as.length && out.length < cap; i++) {
                var a = as[i];
                var t = String(a.innerText || a.getAttribute('aria-label') || '').replace(/\s+/g, ' ').trim();
                var h = a.href || '';
                if (!h || h.indexOf('javascript:') === 0 || t.length === 0) {
                    continue;
                }
                out.push((out.length + 1) + '. ' + t.slice(0, 60) + ' → ' + h);
            }
            return out.join('\n');
        },

        pageHtml: function (sel, max) {
            var cap = max && max > 200 ? Number(max) : 3000;
            var el = null;
            try {
                el = sel ? document.querySelector(sel) : document.body;
            } catch (e) {
                return 'err:' + e;
            }
            if (!el) {
                return '没找到：' + sel;
            }
            var h = String(el.innerHTML || '');
            if (h.length > cap) {
                h = h.slice(0, cap) + '\n...(截断，全长 ' + h.length + ')';
            }
            return h;
        },

        clickAt: function (x, y) {
            var el = null;
            try {
                el = document.elementFromPoint(Number(x), Number(y));
            } catch (e) {
                return 'err:' + e;
            }
            if (!el) {
                return '这个位置没有元素';
            }
            var tag = String(el.tagName || '').toLowerCase();
            var txt = String(el.innerText || el.value || '').replace(/\s+/g, ' ').slice(0, 30);
            try {
                el.dispatchEvent(new MouseEvent('mousedown', {bubbles: true, clientX: Number(x), clientY: Number(y)}));
                el.dispatchEvent(new MouseEvent('mouseup', {bubbles: true, clientX: Number(x), clientY: Number(y)}));
                el.click();
            } catch (e2) {
                return 'err:' + e2;
            }
            return '点了 <' + tag + '> ' + txt;
        },

        typeInto: function (sel, text) {
            var el = null;
            try {
                el = sel ? document.querySelector(sel) : null;
            } catch (e) {
                return 'err:' + e;
            }
            if (!el) {
                el = inputEl0();
            }
            if (!el) {
                return '没找到可输入的框';
            }
            try {
                el.focus();
                clearInput(el);
                setValue(el, String(text == null ? '' : text));
            } catch (e3) {
                return 'err:' + e3;
            }
            return '已填入 ' + String(text == null ? '' : text).length + ' 字';
        },

        overlay: function (title, body) {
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
                        + 'font-family:system-ui,sans-serif;box-shadow:0 8px 32px rgba(0,0,0,0.55);'
                        + 'isolation:isolate;pointer-events:auto;');
                var hd = document.createElement('div');
                hd.setAttribute('style', 'font-weight:700;font-size:16px;margin-bottom:8px;color:#7dffcd;padding-right:70px;');
                hd.innerText = String(title || '译文');
                var bd = document.createElement('div');
                bd.setAttribute('style', 'white-space:pre-wrap;word-break:break-word;');
                bd.innerText = String(body == null ? '' : body);
                var cl = document.createElement('div');
                cl.setAttribute('style', 'position:absolute;right:10px;top:10px;padding:4px 10px;border-radius:8px;'
                        + 'background:rgba(255,255,255,0.12);color:#fff;font-size:13px;cursor:pointer;');
                cl.innerText = '缩';
                var cl2 = document.createElement('div');
                cl2.setAttribute('style', 'position:absolute;right:52px;top:10px;padding:4px 10px;border-radius:8px;'
                        + 'background:rgba(255,255,255,0.12);color:#fff;font-size:13px;cursor:pointer;');
                cl2.innerText = '关';
                var small = false;
                cl.onclick = function () {
                    try {
                        small = !small;
                        if (small) {
                            box.style.top = 'auto';
                            box.style.height = '42%';
                            cl.innerText = '展';
                        } else {
                            box.style.top = '64px';
                            box.style.height = '';
                            cl.innerText = '缩';
                        }
                    } catch (e) {
                    }
                };
                cl2.onclick = function () {
                    try {
                        box.parentNode.removeChild(box);
                    } catch (e) {
                    }
                };
                box.appendChild(hd);
                box.appendChild(bd);
                box.appendChild(cl);
                box.appendChild(cl2);
                document.body.appendChild(box);
                return '浮层已显示：' + String(title || '译文') + '（' + String(body == null ? '' : body).length + ' 字）';
            } catch (e) {
                return 'err:' + e;
            }
        },

        clearOverlay: function () {
            try {
                var old = document.getElementById('__tyxy_tr');
                if (old) {
                    old.parentNode.removeChild(old);
                    return '浮层已关';
                }
                return '没有浮层';
            } catch (e) {
                return 'err:' + e;
            }
        },

        lsDump: function () {
            var o = {};
            try {
                for (var i = 0; i < localStorage.length; i++) {
                    var k = localStorage.key(i);
                    if (k) {
                        o[k] = localStorage.getItem(k);
                    }
                }
            } catch (e) {
            }
            return o;
        },

        lsLoad: function (o) {
            var n = 0;
            try {
                if (!o) {
                    return 'no-data';
                }
                for (var k in o) {
                    if (!Object.prototype.hasOwnProperty.call(o, k)) {
                        continue;
                    }
                    try {
                        localStorage.setItem(k, o[k]);
                        n++;
                    } catch (e) {
                    }
                }
            } catch (e2) {
                return 'err';
            }
            return 'ok ' + n;
        },

        toggleOpen: function (kw) {
            try {
                return toggleOpen(kw);
            } catch (e) {
                return 'err:' + e;
            }
        },

        togglePick: function (kw) {
            try {
                return togglePick(kw);
            } catch (e) {
                return 'err:' + e;
            }
        },

        preset: function () {
            var p = presetOf();
            if (!p) {
                return '';
            }
            return p.n + '|' + p.m + '|' + (p.input || []).join(' ; ') + '|' + (p.send || []).join(' ; ');
        },

        modeNow: function () {
            try {
                return modeText();
            } catch (e) {
                return '';
            }
        },

        feats: function (json) {
            try {
                var list = feats();
                if (json) {
                    return JSON.stringify(list);
                }
                var b = [];
                for (var i = 0; i < list.length; i++) {
                    b.push((i + 1) + '.' + list[i].t + (list[i].z === 'menu' ? '[菜单]' : '') + (list[i].on ? '(' + list[i].on + ')' : ''));
                }
                return b.join(' | ');
            } catch (e) {
                return 'err:' + e;
            }
        },

        tap: tapFeat,
        autoFix: function () {
            var out = [];
            var ip = null;
            try {
                ip = inputEl0();
            } catch (e0) {
                ip = null;
            }
            if (ip) {
                var si = selOf(ip);
                if (si && si.length >= 3) {
                    learnStr('input', si);
                    out.push('输入框 → ' + si);
                } else {
                    out.push('输入框找到了，但取不到稳定特征（id/类名），只能继续靠通用规则');
                }
            } else {
                out.push('没找到输入框：这一站可能停在列表页，或要先点进一个对话');
            }
            var sb = null;
            try {
                sb = nearSend();
            } catch (e1) {
                sb = null;
            }
            if (sb) {
                var ss = selOf(sb);
                if (ss && ss.length >= 3) {
                    learnStr('send', ss);
                    out.push('发送键 → ' + ss);
                }
            } else if (ip) {
                out.push('没找到发送键：不影响你在软件里点发送（会按回车/通用键发），要更准就在网页里点一下发送键，再用 learn kind="send" 教一次');
            }
            var rp = '';
            try {
                rp = lastReply();
            } catch (e2) {
                rp = '';
            }
            var au = '';
            try {
                au = window.__tyxyAutoSel || '';
            } catch (e3) {
                au = '';
            }
            if (au) {
                out.push('回复区 → ' + au);
            } else if (rp && rp.length > 8) {
                out.push('回复区：现在能读到 ' + rp.length + ' 字，但没固定成选择器（不影响读，只是每次多扫一点）');
            } else {
                out.push('回复区：现在还读不到，等网页里有一条回复后再点一次校准');
            }
            return out.join('\n');
        },

        inputMax: function () {
            var e = null;
            try {
                e = inputEl0();
            } catch (e0) {
                e = null;
            }
            if (!e) {
                return 0;
            }
            var m = 0;
            try {
                m = parseInt(e.getAttribute('maxlength') || '0', 10) || 0;
            } catch (e1) {
                m = 0;
            }
            if (m > 0) {
                return m;
            }
            var p = null;
            try {
                p = presetOf();
            } catch (e2) {
                p = null;
            }
            if (p && p.maxlen) {
                var pm = Number(p.maxlen) || 0;
                if (pm > 0) {
                    return pm;
                }
            }
            return 0;
        },

        forgetReply: function () {
            var m = null;
            var h = '';
            var old = '';
            try {
                m = learnedAll();
                h = storeHost();
                old = m && m[h] && m[h].reply ? m[h].reply : '';
            } catch (e0) {
                old = '';
            }
            if (old) {
                try {
                    delete m[h].reply;
                    localStorage.setItem(LEARN, JSON.stringify(m));
                } catch (e1) {
                }
            }
            try {
                window.__tyxyAutoSel = '';
            } catch (e2) {
            }
            return old ? ('已忘掉这一站学过的回复位置：' + old + '　下次按通用规则重找；要更准就用 site do="learn" 点一下回复正文再教一次') : '这一站没学过回复位置，不用忘';
        },

        diag: function () {
            return diagPage();
        },

        learn: function (x, y, kind) {
            if (kind) {
                return learningAny(x, y, String(kind));
            }
            return learning(x, y);
        },

        replyFrom: function () {
            return lastReplySel || 'guess';
        },

        feat: function () {
            try {
                var p = presetOf();
                return JSON.stringify(p && p.feat ? p.feat : []);
            } catch (e) {
                return '[]';
            }
        },
        challenge: function () {
            try {
                return challenge();
            } catch (e) {
                return '';
            }
        },
        featbar: function () {
            try {
                return featbarJson();
            } catch (e) {
                return '{}';
            }
        },
        tapFeat: function (k) {
            try {
                return tapFeat(k);
            } catch (e) {
                return 'no: ' + e;
            }
        },
        presetName: function () {
            try {
                var p = presetOf();
                return p ? (p.n || '') : '';
            } catch (e) {
                return '';
            }
        },
        togs: function (json) {
            var a = togs();
            if (json) {
                return JSON.stringify(a);
            }
            var b = [];
            for (var i = 0; i < a.length; i++) {
                var on = a[i].on;
                b.push((i + 1) + '. ' + a[i].n + (on === true ? ' ● 开' : (on === false ? ' ○ 关' : '')));
            }
            return b.length ? b.join('\n') : '这一站没预置开关，用 feats 扫现场功能';
        },

        toggle: function (kw) {
            var q = flat(kw || '');
            if (!q) {
                return 'need-name';
            }
            var re = new RegExp(q.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'), 'i');
            var cands = document.querySelectorAll('[role="switch"], button, [role="button"], [class*="switch"], [class*="toggle"], [class*="chip"], label, [class*="tab"]');
            var best = null;
            var bestScore = -1e9;
            for (var i = 0; i < cands.length; i++) {
                var n = cands[i];
                if (!n || n.offsetParent === null) {
                    continue;
                }
                var r = n.getBoundingClientRect();
                if (r.width < 8 || r.height < 8) {
                    continue;
                }
                var lab = flat((n.getAttribute('aria-label') || '') + ' ' + (n.innerText || n.textContent || '') + ' ' + (n.className || ''));
                if (!re.test(lab)) {
                    continue;
                }
                var score = 1000 - Math.abs(r.top - innerHeight * 0.82) / 8 - Math.min(lab.length, 60);
                if (String(n.getAttribute('role') || '') === 'switch') {
                    score += 300;
                }
                if (n.closest && n.closest('[class*="composer"],[class*="Composer"],[class*="chat-input"]')) {
                    score += 200;
                }
                if (score > bestScore) {
                    bestScore = score;
                    best = n;
                }
            }
            if (!best) {
                var op = toggleOpen(q);
                if (op.indexOf('opened') === 0) {
                    return op + '|need-pick';
                }
                return 'not-found';
            }
            var before = String(best.getAttribute('aria-checked') || best.getAttribute('data-state') || '');
            try {
                realClick(best);
            } catch (e3) {
                try {
                    best.click();
                } catch (e4) {
                }
            }
            return 'clicked [' + flat(best.textContent || best.getAttribute('aria-label') || '').slice(0, 20)
                + '] ' + (before || '?') + ' -> ' + String(best.getAttribute('aria-checked') || best.getAttribute('data-state') || '?');
        },

        probe: function () {
            var e = null;
            var b = null;
            var why = '';
            try {
                e = inputEl();
            } catch (er) {
                why += 'input:' + er.message + ' ';
            }
            try {
                b = sendBtn();
            } catch (er2) {
                why += 'send:' + er2.message + ' ';
            }
            var lg = loginish();
            var o = {
                host: String(location.host || ''),
                url: String(location.href || '').slice(0, 160),
                title: String(document.title || '').slice(0, 60),
                login: lg,
                loginHit: !!lg.hit,
                inputLen: e ? val(e).length : 0,
                gen: false,
                input: e ? sigOf(e) : '',
                inputOk: !!e,
                inputReady: e ? !e.disabled && !e.readOnly : false,
                send: b ? sigOf(b) : '',
                sendOk: !!b,
                sendReady: b ? !b.disabled : false,
                boxes: document.querySelectorAll('textarea, [contenteditable="true"], [role="textbox"]').length,
                buttons: document.querySelectorAll('[role="button"], button').length,
                learned: learnedAll()[storeHost()] || {},
                err: flat(why)
            };
            try {
                o.gen = !!generating();
            } catch (er3) {
            }
            try {
                o.build = window.__tyxyBuild || '?';
                o.online = navigator.onLine !== false;
                o.textareas = document.querySelectorAll('textarea').length;
                o.editables = document.querySelectorAll('[contenteditable="true"]').length;
                if (e) {
                    var r1 = e.getBoundingClientRect();
                    o.inputBox = String(e.tagName || '') + ' ' + Math.round(r1.left) + ',' + Math.round(r1.top) + ' ' + Math.round(r1.width) + 'x' + Math.round(r1.height);
                    o.inputLen = flat(val(e)).length;
                }
                if (b) {
                    var r2 = b.getBoundingClientRect();
                    o.sendBtn = String(b.className || '').substring(0, 48) + ' @' + Math.round(r2.left) + ',' + Math.round(r2.top) + ' ' + Math.round(r2.width) + 'x' + Math.round(r2.height) + (usable(b) ? ' ok' : ' disabled');
                } else {
                    o.sendBtn = '';
                }
                o.modal = modalEls().length;
                o.ack = window.__tyxyAck || null;
                o.busy = !!window.__tyxyBusy;
                o.lastSend = window.__tyxyLastSend || '';
                o.messages = document.querySelectorAll('.ds-markdown.ds-assistant-message-main-content').length;
                o.files = document.querySelectorAll('input[type="file"]').length;
                o.thumbs = thumbs();
                o.chips = chips();
            } catch (er4) {
                o.extra = String(er4);
            }
            var pr = presetOf();
            o.preset = pr ? pr.n : '';
            o.presetHost = pr ? pr.m : '';
            o.attach = !!selHit('attach');
            o.modeSel = pr ? (pr.mode || '') : '';
            o.modelSel = pr ? (pr.model || '') : '';
            o.modeText = modeText();
            o.cand = [];
            try {
                var cl = candidates();
                for (var ci = 0; ci < cl.length && ci < 6; ci++) {
                    var cn = cl[ci].el;
                    var cr = cn.getBoundingClientRect();
                    o.cand.push(cl[ci].w + ' | ' + cn.tagName + ' | ' + (cn.getAttribute('aria-label') || cn.getAttribute('title') || '-')
                        + ' | ' + String(cn.className || '').substring(0, 40)
                        + ' | ' + Math.round(cr.left) + ',' + Math.round(cr.top) + ' ' + Math.round(cr.width) + 'x' + Math.round(cr.height)
                        + (usable(cn) ? '' : ' | disabled'));
                }
            } catch (er5) {
            }
            return o;
        },

        forgetPick: function () {
            try {
                var m = learnedAll();
                delete m[storeHost()];
                localStorage.setItem(LEARN, JSON.stringify(m));
            } catch (e) {
            }
            return 'ok';
        },

        typeText: typeText,
        send: send,
        typeAndSend: typeAndSend,
        site: siteP,
        siteMax: siteMax,
        siteWait: siteWait,
        siteFiles: siteFiles,
        userBubbles: userBubbles,
        convKey: convKey,
        pre: function () {
            var ta = inputEl();
            var b = sendBtn();
            var q = quotaNow();
            var o = {
                box: ta ? flat(val(ta)).length : -1,
                chip: chips(),
                quota: q ? q.n : -1,
                quotaText: q ? q.t : '',
                gen: generating() ? 1 : 0,
                send: usable(b) ? 1 : 0,
                user: userBubbles(),
                conv: convKey(),
                block: blockText(),
                files: siteFiles(),
                max: siteMax(),
                addr: String(location.href).slice(0, 120)
            };
            return JSON.stringify(o);
        },
        quota: function () {
            var q = quotaNow();
            return q ? String(q.n) + '（' + q.t + '）' : '';
        },
        deliverProbe: function () {
            return {user: userBubbles(), conv: convKey(), block: blockText(), gen: generating(), box: flat(val(inputEl())).length};
        },
        sendResult: sendResult,
        clearInput: clearInput,
        seen: seen,
        seenCount: seenCount,
        sweepDraft: sweepDraft,
        ack: function () {
            return window.__tyxyAck || null;
        },
        busy: function () {
            return !!window.__tyxyBusy;
        },
        draft: function () {
            var e = inputEl();
            return e ? flat(val(e)).length : -1;
        },
        attachImage: attachImage,
        pushChunk: pushChunk,
        finishAttach: finishAttach,
        abort: function () {
            aborted = true;
            return true;
        },
        stopGen: function () {
            try {
                stopGen();
                return true;
            } catch (e) {
                return false;
            }
        },
        scanNow: function () {
            try {
                scan();
            } catch (e) {
            }
            return true;
        },
        lastReply: lastReply,
        lastState: lastState,
        chats: chats,
        chatsPrep: chatsPrep,
        rescue: rescue,
        killShare: killShare,
        forceShare: forceShare,
        openChat: openChat,
        newChat: newChat,
        dom: domList,
        clickText: clickText,
        clickId: clickIdDom,
        stopGen: stopGen,
        repair: repair,
        escapeShare: function () {
            try {
                escapeShare(1500);
            } catch (e) {
            }
        },
        health: health,
        regen: regen,
        generating: generating,
        modeState: modeState,
        setMode: setMode,
        snap: function () {
            var o = {};
            try {
                o.url = location.href;
                o.title = document.title;
                o.chips = chips();
                o.thumbs = thumbs();
                var e = inputEl();
                o.ta = e ? flat(val(e)).length : -1;
                o.modal = !!document.querySelector('[role="dialog"],[class*="modal"],[class*="popover"]');
                o.stop = !!document.querySelector('[class*="stop"],[aria-label*="停止"]');
                return JSON.stringify(o);
            } catch (e1) {
                return '{"err":"' + String(e1) + '"}';
            }
        },
        clean: function () {
            var act = [];
            try {
                var r = dismissModal();
                if (r === 'closed') {
                    act.push('关了弹层');
                }
            } catch (e0) {
            }
            try {
                var sel = '[class*="file-item"],[class*="fileItem"],[class*="attachment"],[class*="ds-file"],[class*="upload-item"]';
                var ns = document.querySelectorAll(sel);
                var i;
                for (i = 0; i < ns.length && i < 6; i++) {
                    var box = ns[i];
                    var bs = box.querySelectorAll('button,[class*="close"],[class*="remove"],[class*="delete"]');
                    if (bs.length) {
                        try {
                            bs[0].click();
                            act.push('清掉一个附件卡片');
                        } catch (e2) {
                        }
                    }
                }
            } catch (e3) {
            }
            try {
                clearInput();
                act.push('清了输入框');
            } catch (e4) {
            }
            return act.length ? act.join('，') : '没有可清的东西';
        },
        dismiss: function () {
            try {
                return dismissModal();
            } catch (e) {
                return 'failed ' + e;
            }
        },
        blockers: function (n) {
            try {
                var c = clearBlockers(n);
                return JSON.stringify({ok: true, cleared: c.length, words: c});
            } catch (e) {
                return JSON.stringify({ok: false, err: String(e)});
            }
        },
        blockList: function () {
            try {
                var c = clearBlockers(9, true);
                return JSON.stringify({ok: true, count: c.length, words: c});
            } catch (e) {
                return JSON.stringify({ok: false, err: String(e)});
            }
        },
        clearJunk: function () {
            var act = [];
            try {
                var c = clearBlockers(3);
                if (c.length > 0) {
                    act.push('清掉挡路浮层 ' + c.length + ' 个（' + c.join(' / ') + '）');
                }
            } catch (e0) {
            }
            try {
                var r = repair();
                if (r) {
                    act.push('修了遮罩/滚动');
                }
            } catch (e1) {
            }
            try {
                if (window.Tyxy && window.Tyxy.clean) {
                    var t = window.Tyxy.clean();
                    if (t && t.indexOf('没有') < 0) {
                        act.push(t);
                    }
                }
            } catch (e2) {
            }
            return act.length ? act.join('；') : '没有可清的东西';
        }
    };
    window.__tyxy = 2;
    try {
        var pb0 = window.Tyxy.probe();
        log('脚本就绪 ' + (pb0.build || '?') + '：' + (pb0.input ? '输入框就绪' : '当前页没有输入框')
            + ' · 候选按钮 ' + (pb0.cand ? pb0.cand.length : 0) + ' 个 · 分享锁已开');
        if (!pb0.input) {
            watchInput(0);
        }
        injectShareCss();
        nukeShare();
        watchModals();
    } catch (e) {
        log('脚本就绪，但自检失败：' + e);
    }
})();