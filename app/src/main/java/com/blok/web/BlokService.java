package com.blok.web;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.*;

public class BlokService extends AccessibilityService {

    static final String[] BLOK = {
        "tiktok.com"
    };

    static final Set<String> BROWSER = new HashSet<>(Arrays.asList(
        "com.android.chrome", "com.chrome.beta",
        "com.chrome.dev", "com.chrome.canary"
    ));

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getPackageName() == null) return;
        if (!BROWSER.contains(e.getPackageName().toString())) return;

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;

        String url = cariUrl(root);
        if (url != null && cocok(url)) {
            performGlobalAction(GLOBAL_ACTION_HOME);
        }
    }

    String cariUrl(AccessibilityNodeInfo root) {
        String id = root.getPackageName() + ":id/url_bar";
        List<AccessibilityNodeInfo> l = root.findAccessibilityNodeInfosByViewId(id);
        if (l != null && !l.isEmpty() && l.get(0).getText() != null) {
            return l.get(0).getText().toString();
        }
        return scan(root, 0);
    }

    String scan(AccessibilityNodeInfo n, int depth) {
        if (n == null || depth > 12) return null;
        CharSequence cls = n.getClassName();
        String vid = n.getViewIdResourceName();
        if (cls != null && cls.toString().contains("EditText") && n.getText() != null) {
            return n.getText().toString();
        }
        if (vid != null && vid.contains("url") && n.getText() != null) {
            return n.getText().toString();
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            String r = scan(n.getChild(i), depth + 1);
            if (r != null) return r;
        }
        return null;
    }

    boolean cocok(String url) {
        String u = url.toLowerCase().trim();
        for (String d : BLOK) {
            if (u.contains(d)) return true;
        }
        return false;
    }

    @Override
    public void onInterrupt() {}
}
