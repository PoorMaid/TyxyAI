package com.tyxy.agent.site;

public final class SiteUi {

    public static void apply(SiteBook.P p) {
        if (p == null) {
            return;
        }
        String k = p.key;
        if ("a1".equals(k)) {
            set(p, "#user-input|textarea.input-box", "button.send-btn|.send-btn", "button.trigger-btn", "button.model-btn", "#select_datasets", "button.new-chat", ".session-item", "普通对话|简单搜索|联网搜索|深度调研|知识库");
        } else if ("cw".equals(k)) {
            set(p, "#textbox|textarea[placeholder*=\"回车发送\"]|textarea", "#__tyxy_enter_only__", "", "select#qa_type", "#fileupload_btn", "", "", "联网&深度调研|免费模型|文件上传");
        } else if ("hw".equals(k)) {
            set(p, "#message-input|textarea.comp-ta", "#send-message-button|button.btn-generate", "", "", "button[aria-label=\"附加照片\"]", "", "", "标准|高·深度回答|附加照片");
        } else if ("gm".equals(k)) {
            set(p, "#cg-input|textarea#cg-input", "button.cg-send|button#cg-send|#cg-send|button[aria-label=\"发送\"]", "#cg-think", "#cg-model", "#cg-attach", "#cg-new", ".cg-hist-item,.cg-item", "思考|GPT-6 Luna|GPT-6.1 Terra|GPT-6 Sol|添加图片");
        } else if ("cg".equals(k)) {
            set(p, "#chat-input|textarea#chat-input|div[contenteditable=\"true\"]", "button[aria-label=\"发送\"]|button[type=\"submit\"]", "", "", "", "", "", "停止生成");
        } else if ("db".equals(k)) {
            set(p, "textarea[data-testid=\"chat_input_input\"]|[data-testid=\"chat_input_input\"] [contenteditable=\"true\"]|div.tiptap.ProseMirror", "[data-testid=\"chat_input_send_button\"]|[data-testid=\"chat_input\"] button[aria-label=\"发送\"]|button[aria-label=\"发送\"]", "[data-testid=\"chat_input_action_mode\"]", "[data-testid=\"chat_input_action_model\"]", "[data-testid=\"upload_file_button\"]", "[data-testid=\"create_conversation_button\"]", "[data-testid=\"conversation-list-v2-item\"]", "深度思考|联网搜索|技能|本地电脑|云电脑");
        } else if ("km".equals(k)) {
            set(p, "#chat-input-editor|div.chat-input-editor|div.chat-input-editor[contenteditable=\"true\"]", "div.send-button|[class*=\"send-button\"]|[class*=\"sendButton\"]", "", "", "", "", "", "深度思考|联网搜索|文件上传");
        } else if ("ty".equals(k)) {
            set(p, "[data-placeholder*=\"向千问提问\"]|div[contenteditable=\"true\"]|textarea", "[class*=\"send\"]|button[aria-label*=\"发送\"]", "", "", "", "", "", "深度思考|联网搜索|研究");
        } else if ("yb".equals(k)) {
            set(p, ".ql-editor|div.ql-editor[contenteditable=\"true\"]|div[contenteditable=\"true\"]", "div[aria-label=\"发送\"]|button[aria-label=\"发送\"]|[class*=\"SendButton_sendButton\"]", "", "[aria-label=\"切换模型\"]", "[aria-label=\"添加\"]", "", "", "快速回答|深度思考|专家模式|AI 生图|深度研究|PPT 生成");
        } else if ("tg".equals(k)) {
            set(p, ".tiptap.ProseMirror|div.tiptap[contenteditable=\"true\"]|div.ProseMirror[contenteditable=\"true\"]", "[class*=\"send\"]|button[aria-label*=\"发送\"]", "", "", "", "", "", "深度思考|联网搜索|AI搜索");
        } else if ("qw".equals(k)) {
            set(p, "textarea.message-input-textarea|textarea.chat-input|textarea[placeholder]", "[class*=\"send\"]|button[aria-label*=\"发送\"]|button[aria-label*=\"Send\"]", "", "", "[class*=\"upload\"]", "", "", "深度思考|联网搜索|图片生成");
        } else if ("ds".equals(k)) {
            set(p, "textarea#chat-input|textarea[placeholder]", "[class*=\"send-btn\"]|div[role=\"button\"][aria-disabled=\"false\"]|div[role=\"button\"]", "", "", "", "", "", "深度思考|智能搜索");
        } else if ("zp".equals(k)) {
            set(p, "textarea.el-textarea__inner|textarea[placeholder]|textarea", "button.send-button|[aria-label=\"发送\"]|[class*=\"send-button\"]", ".mode-switch__item", "button.think-mode-button", "[aria-label=\"添加\"]", "", "", "GLM-5.3|GLM-5.3-Flash|思考·快速|思考·深度|思考·极致");
        } else if ("wx".equals(k)) {
            set(p, "textarea#chat-textarea|textarea.ci-textarea|textarea", "img#ci-submit-button-ai|span.ci-submit-button|.ci-submit-button-ai-active|[class*=\"submit-button\"]", ".ci-input-mode-wrapper", "[class*=\"ci-input-mode\"]", "", "", "", "深度思考|联网|对话|任务|知识库");
        } else if ("hy".equals(k)) {
            set(p, ".ql-editor|textarea[placeholder]|div[contenteditable=\"true\"]", "[class*=\"send\"]|button[aria-label*=\"发送\"]", "", "", "", "", "", "深度思考|联网搜索");
        } else if ("nm".equals(k)) {
            set(p, "[class*=\"chat-input\"]|textarea[placeholder]|div[contenteditable=\"true\"]", "[class*=\"send\"]|button[aria-label*=\"发送\"]", "", "", "", "", "", "深度思考|联网|智能体");
        } else if ("mx".equals(k)) {
            set(p, "div[data-testid=\"message-textarea\"]|div.tiptap.ProseMirror|div[contenteditable=\"true\"]", "[class*=\"send\"]|button[aria-label*=\"发送\"]", "", "", "", "", "", "深度思考|联网");
        } else if ("xh".equals(k)) {
            set(p, "textarea[placeholder]|div[contenteditable=\"true\"]", "[class*=\"send\"]|button[aria-label*=\"发送\"]", "", "", "", "", "", "深度思考|联网搜索");
        } else if ("st".equals(k)) {
            set(p, "textarea[placeholder]|div[contenteditable=\"true\"]", "[class*=\"send\"]|button[aria-label*=\"发送\"]", "", "", "", "", "", "深度思考|联网");
        } else if ("zd".equals(k)) {
            set(p, "textarea[placeholder]|div[contenteditable=\"true\"]", "[class*=\"send\"]|button[aria-label*=\"发送\"]", "", "", "", "", "", "深度思考|搜索");
        } else if ("nk".equals(k)) {
            set(p, "textarea.prompt-box__field|textarea[placeholder*=\"想问\"]", "button.send-pill|.send-pill|button[type=\"submit\"]", "", "", "button.plus-btn", "button.app-sidebar-new|button.app-header-new", "button.app-chat-row", "临时对话|资料库|语音输入|添加到消息");
        } else if ("yw".equals(k)) {
            set(p, "textarea[placeholder]|div[contenteditable=\"true\"]", "[class*=\"send\"]|button[aria-label*=\"发送\"]", "", "", "", "", "", "深度思考|联网搜索");
        } else if ("qk".equals(k)) {
            set(p, "input[type=\"search\"]|textarea|input", "[class*=\"send\"]|[class*=\"search-btn\"]", "", "", "", "", "", "深度思考|AI搜索");
        } else if ("gpt".equals(k)) {
            set(p, "#prompt-textarea|div[contenteditable=\"true\"]", "[data-testid=\"send-button\"]|button[aria-label*=\"Send\"]", "", "", "", "", "", "深度思考|联网搜索");
        } else if ("cl".equals(k)) {
            set(p, "div[contenteditable=\"true\"]|fieldset div[contenteditable=\"true\"]", "button[aria-label*=\"Send\"]|button[type=\"submit\"]", "", "", "", "", "", "深度思考|联网搜索");
        } else if ("gmi".equals(k)) {
            set(p, "div.ql-editor|rich-textarea div[contenteditable=\"true\"]", "button[aria-label*=\"Send\"]|button.send-button", "", "", "", "", "", "深度思考|联网");
        } else if ("gk".equals(k)) {
            set(p, "textarea|div[contenteditable=\"true\"]", "button[type=\"submit\"]|button[aria-label*=\"Submit\"]", "", "", "", "", "", "深度思考|联网");
        } else if ("px".equals(k)) {
            set(p, "textarea|div[contenteditable=\"true\"]", "button[aria-label*=\"Submit\"]|button[type=\"submit\"]", "", "", "", "", "", "Pro搜索|深度研究|推理");
        } else if ("cp".equals(k)) {
            set(p, "textarea|div[contenteditable=\"true\"]", "button[aria-label*=\"Submit\"]|button[aria-label*=\"Send\"]", "", "", "", "", "", "深度思考|联网");
        } else if ("po".equals(k)) {
            set(p, "textarea|div[contenteditable=\"true\"]", "button[aria-label*=\"Send\"]|button[type=\"submit\"]", "", "", "", "", "", "推理|联网");
        } else if ("mi".equals(k)) {
            set(p, "textarea|div[contenteditable=\"true\"]", "button[type=\"submit\"]|button[aria-label*=\"Send\"]", "", "", "", "", "", "推理|联网");
        }
    }

    static void set(SiteBook.P p, String input, String send, String mode, String model, String attach, String newChat, String item, String feat) {
        p.input = arr(input);
        p.send = arr(send);
        p.mode = mode == null ? "" : mode;
        p.model = model == null ? "" : model;
        p.attach = attach == null ? "" : attach;
        p.newChat = newChat == null ? "" : newChat;
        p.item = item == null ? "" : item;
        p.feat = arr(feat);
    }

    static String[] arr(String s) {
        if (s == null || s.length() == 0) {
            return new String[0];
        }
        String[] raw = s.split("\\|");
        java.util.ArrayList<String> out = new java.util.ArrayList<String>();
        for (int i = 0; i < raw.length; i++) {
            String one = raw[i].trim();
            if (one.length() > 0) {
                out.add(one);
            }
        }
        return out.toArray(new String[0]);
    }
}
