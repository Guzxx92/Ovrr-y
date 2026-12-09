package com.blok.web;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.*;

public class BlokService extends AccessibilityService {

    // domain yg d blok
    static final String[] BLOK = { "tiktok" };
    static final boolean BLOK_INSTALLER_TOTAL = false;

    // lempar user ke home
    static final Set<String> APP_BLOK = new HashSet<>(Arrays.asList(
        // TikTok
        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
        "com.zhiliaoapp.musically.go",
        // Browser selain Chrome
        "org.mozilla.firefox", "org.mozilla.fenix", "org.mozilla.firefox_beta",
        "com.brave.browser", "com.microsoft.emmx", "com.opera.browser",
        "com.opera.mini.native", "com.sec.android.app.sbrowser",
        "com.duckduckgo.mobile.android", "com.kiwibrowser.browser",
        "com.vivaldi.browser", "com.UCMobile.intl", "com.android.browser",
        "org.torproject.torbrowser", "com.yandex.browser", "mark.via.gp",
        // Toko aplikasi selain Play Store
        "com.apkpure.aegon", "cm.aptoide.pt", "org.fdroid.fdroid",
        "com.sec.android.app.samsungapps", "com.huawei.appmarket"
    ));

    static final Set<String> CHROME = new HashSet<>(Arrays.asList(
        "com.android.chrome", "com.chrome.beta",
        "com.chrome.dev", "com.chrome.canary"
    ));

    static final Set<String> PLAY = new HashSet<>(Arrays.asList(
        "com.android.vending"
    ));

    static final Set<String> INSTALLER = new HashSet<>(Arrays.asList(
        "com.google.android.packageinstaller", "com.android.packageinstaller"
    ));

    static final String SETTINGS = "com.android.settings";

    // apk dilarang
    static final String[] KATA_STORE = {
        "firefox", "brave", "opera", "microsoft edge", "duckduckgo",
        "kiwi browser", "vivaldi", "samsung internet", "uc browser",
        "tor browser", "yandex", "via browser", "puffin", "tiktok",
        "apkpure", "aptoide", "f-droid"
    };

    static final String[] PROTEKSI = {
        "blokweb", "private dns", "dns pribadi", "nextdns"
    };

    static final String[] PROTEKSI_BROWSER = { "secure dns", "dns aman" };

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getPackageName() == null) return;
        String p = e.getPackageName().toString();

        if (APP_BLOK.contains(p)) { home(); return; }

        boolean chrome = CHROME.contains(p);
        boolean play = PLAY.contains(p);
        boolean inst = INSTALLER.contains(p);
        boolean set = SETTINGS.equals(p);
        if (!chrome && !play && !inst && !set) return;

        if (inst && BLOK_INSTALLER_TOTAL) { home(); return; }

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;

        if (set) {
            if (adaTeks(root, 0, PROTEKSI)) home();
            return;
        }
        if (play) {
            if (adaTeks(root, 0, KATA_STORE)) home();
            return;
        }
        if (inst) {
            if (adaTeks(root, 0, KATA_STORE) || adaTeks(root, 0, PROTEKSI)) home();
            return;
        }

        if (adaTeks(root, 0, PROTEKSI_BROWSER)) { home(); return; }
        String url = cariUrl(root);
        if (url != null && cocok(url)) home();
    }

    void home() {
        performGlobalAction(GLOBAL_ACTION_HOME);
    }

    boolean adaTeks(AccessibilityNodeInfo n, int depth, String[] kata) {
        if (n == null || depth > 15) return false;
        CharSequence t = n.getText();
        CharSequence c = n.getContentDescription();
        String s = ((t == null ? "" : t.toString()) + " "
                + (c == null ? "" : c.toString())).toLowerCase();
        for (String k : kata) {
            if (s.contains(k)) return true;
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            if (adaTeks(n.getChild(i), depth + 1, kata)) return true;
        }
        return false;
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
