package com.blok.web;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.*;

public class BlokService extends AccessibilityService {

    Config cfg;
    Set<String> appBlok, chrome, play, installer, pengaturan;
    boolean installerTotal;
    double playAtas;
    int tinggi;

    @Override
    protected void onServiceConnected() {
        cfg = new Config(this);
        appBlok = cfg.set("app");
        chrome = cfg.set("chrome");
        play = cfg.set("play");
        installer = cfg.set("installer");
        pengaturan = cfg.set("pengaturan");
        installerTotal = cfg.bool("installer_total", false);
        playAtas = cfg.angka("play_atas", 0.45);
        tinggi = getResources().getDisplayMetrics().heightPixels;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (cfg == null || e.getPackageName() == null) return;
        String p = e.getPackageName().toString().toLowerCase();

        if (appBlok.contains(p)) { home(); return; }

        boolean isChrome = chrome.contains(p);
        boolean isPlay = play.contains(p);
        boolean isInst = installer.contains(p);
        boolean isSet = pengaturan.contains(p);
        if (!isChrome && !isPlay && !isInst && !isSet) return;

        if (isInst && installerTotal) { home(); return; }

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || root.getPackageName() == null) return;
        if (!p.equals(root.getPackageName().toString().toLowerCase())) return;

        if (isSet) {
            if (adaTeks(root, 0, "kata_proteksi", -1)) home();
            return;
        }

        if (isPlay) {
            StringBuilder sb = new StringBuilder();
            kumpulInput(root, 0, sb);
            if (cfg.cocok("kata_store", sb.toString().toLowerCase())) { home(); return; }
            if (adaTeks(root, 0, "penanda_detail", -1)
                    && adaTeks(root, 0, "kata_store", playAtas)) {
                home();
            }
            return;
        }

        if (isInst) {
            if (adaTeks(root, 0, "kata_store", -1)
                    || adaTeks(root, 0, "kata_proteksi", -1)) {
                home();
            }
            return;
        }

        // Chrome
        if (adaTeks(root, 0, "kata_dns_browser", -1)) { home(); return; }
        String url = cariUrl(root);
        if (url != null && cocokDomain(url)) home();
    }

    void home() {
        performGlobalAction(GLOBAL_ACTION_HOME);
    }

    boolean adaTeks(AccessibilityNodeInfo n, int depth, String sec, double atas) {
        if (n == null || depth > 20) return false;
        if (!n.isVisibleToUser()) return false;
        if (atas > 0) {
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            if (r.top > tinggi * atas) return false;
        }
        CharSequence t = n.getText();
        CharSequence c = n.getContentDescription();
        String s = ((t == null ? "" : t.toString()) + " "
                + (c == null ? "" : c.toString())).toLowerCase();
        if (cfg.cocok(sec, s)) return true;
        for (int i = 0; i < n.getChildCount(); i++) {
            if (adaTeks(n.getChild(i), depth + 1, sec, atas)) return true;
        }
        return false;
    }

    void kumpulInput(AccessibilityNodeInfo n, int depth, StringBuilder sb) {
        if (n == null || depth > 20) return;
        CharSequence cls = n.getClassName();
        if (cls != null && cls.toString().contains("EditText") && n.getText() != null) {
            sb.append(n.getText()).append(' ');
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            kumpulInput(n.getChild(i), depth + 1, sb);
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

    boolean cocokDomain(String url) {
        String u = url.toLowerCase().trim();
        for (String d : cfg.list("domain")) {
            if (u.contains(d)) return true;
        }
        return false;
    }

    @Override
    public void onInterrupt() {}
}
