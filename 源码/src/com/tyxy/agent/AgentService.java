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