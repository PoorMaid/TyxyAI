package com.tyxy.agent;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

public class AgentService extends AccessibilityService {

    public void onServiceConnected() {
        super.onServiceConnected();
        Screen.SVC = this;
        try {
            com.tyxy.agent.core.Health.setA11y(true);
        } catch (Throwable t) {
        }
        try {
            Agent.log("无障碍服务已连接，读屏/点击可用");
        } catch (Throwable t) {
        }
    }

    public void onAccessibilityEvent(AccessibilityEvent e) {
        try {
            if (e == null) {
                return;
            }
            CharSequence p = e.getPackageName();
            if (p == null || p.length() == 0) {
                return;
            }
            String now = p.toString();
            if (now.equals(com.tyxy.agent.core.Health.forePkg)) {
                return;
            }
            com.tyxy.agent.core.Apps.Info fi = com.tyxy.agent.core.Apps.byPkg(this, now);
            com.tyxy.agent.core.Health.setPkg(now, fi == null ? "" : fi.label);
        } catch (Throwable t) {
        }
    }

    public void onInterrupt() {
    }

    public boolean onUnbind(android.content.Intent intent) {
        Screen.SVC = null;
        return super.onUnbind(intent);
    }

    public void onDestroy() {
        Screen.SVC = null;
        try {
            com.tyxy.agent.core.Health.setA11y(false);
        } catch (Throwable t) {
        }
        super.onDestroy();
    }
}