package com.blok.web;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.io.File;
import java.io.FileWriter;
import java.util.*;

public class BlokService extends AccessibilityService {

    Config cfg;
    Set<String> appBlok, chrome, play, installer, pengaturan;
    boolean installerTotal, debug;
    double playAtas;
    int tinggi;

    final Handler h = new Handler(Looper.getMainLooper());
    boolean polling = false;
    int kosong = 0;
    String lastLog = "";

    final Runnable cek = new Runnable() {
        @Override
        public void run() {
            polling = false;
            if (cfg == null) return;
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null || root.getPackageName() == null) {
                if (kosong++ < 8) mulaiPoll();
                return;
            }
            kosong = 0;
            String p = root.getPackageName().toString().toLowerCase();
            if (!dipantau(p)) return;
            periksa(p, root);
            mulaiPoll();
        }
    };

    void mulaiPoll() {
        if (polling) return;
        polling = true;
        h.postDelayed(cek, 400);
    }

    @Override
    protected void onServiceConnected() {
        cfg = new Config(this);
        appBlok = cfg.set("app");
        chrome = cfg.set("chrome");
        play = cfg.set("play");
        installer = cfg.set("installer");
        pengaturan = cfg.set("pengaturan");
        installerTotal = cfg.bool("installer_total", false);
        debug = cfg.bool("debug", false);
        playAtas = cfg.angka("play_atas", 0.45);
        tinggi = getResources().getDisplayMetrics().heightPixels;
    }

    boolean dipantau(String p) {
        return chrome.contains(p) || play.contains(p)
                || installer.contains(p) || pengaturan.contains(p);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (cfg == null || e.getPackageName() == null) return;
        String p = e.getPackageName().toString().toLowerCase();

        if (appBlok.contains(p)) { home("app " + p); return; }
        if (!dipantau(p)) return;

        AccessibilityNodeInfo root = cariRoot(p);
        if (root != null) periksa(p, root);
        mulaiPoll();
    }

    AccessibilityNodeInfo cariRoot(String p) {
        AccessibilityNodeInfo r = getRootInActiveWindow();
        if (r != null && r.getPackageName() != null
                && p.equals(r.getPackageName().toString().toLowerCase())) {
            return r;
        }
        List<AccessibilityWindowInfo> ws = getWindows();
        if (ws != null) {
            for (AccessibilityWindowInfo w : ws) {
                AccessibilityNodeInfo wr = w.getRoot();
                if (wr != null && wr.getPackageName() != null
                        && p.equals(wr.getPackageName().toString().toLowerCase())) {
                    return wr;
                }
            }
        }
        return null;
    }

    void periksa(String p, AccessibilityNodeInfo root) {
        if (installer.contains(p) && installerTotal) { home("installer total"); return; }

        if (pengaturan.contains(p)) {
            if (adaTeks(root, 0, "kata_proteksi", -1)) home("pengaturan proteksi");
            return;
        }

        if (play.contains(p)) {
            logLayar(p, root);
            StringBuilder sb = new StringBuilder();
            kumpulInput(root, 0, sb);
            if (cfg.cocok("kata_store", sb.toString().toLowerCase())) {
                home("play pencarian");
                return;
            }
            if (adaTeks(root, 0, "penanda_detail", -1)
                    && adaTeks(root, 0, "kata_store", playAtas)) {
                home("play detail");
            }
            return;
        }

        if (installer.contains(p)) {
            logLayar(p, root);
            if (adaTeks(root, 0, "kata_store", -1)) { home("installer kata_store"); return; }
            if (adaTeks(root, 0, "kata_proteksi", -1)) home("installer proteksi");
            return;
        }

        // Chrome
        if (adaTeks(root, 0, "kata_dns_browser", -1)) { home("dns browser"); return; }
        String url = cariUrl(root);
        if (url != null && cocokDomain(url)) home("url");
    }

    void home(String alasan) {
        log("HOME: " + alasan);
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

    void semuaTeks(AccessibilityNodeInfo n, int d, StringBuilder sb) {
        if (n == null || d > 20 || sb.length() > 400) return;
        if (!n.isVisibleToUser()) return;
        CharSequence t = n.getText();
        if (t != null && t.length() > 0) sb.append(t).append(" | ");
        for (int i = 0; i < n.getChildCount(); i++) {
            semuaTeks(n.getChild(i), d + 1, sb);
        }
    }

    void logLayar(String p, AccessibilityNodeInfo root) {
        if (!debug) return;
        StringBuilder sb = new StringBuilder();
        semuaTeks(root, 0, sb);
        log("LAYAR " + p + " :: " + sb);
    }

    void log(String s) {
        if (!debug || s.equals(lastLog)) return;
        lastLog = s;
        try {
            File dir = getExternalFilesDir(null);
            if (dir == null) return;
            File f = new File(dir, "log.txt");
            if (f.length() > 200000) f.delete();
            FileWriter w = new FileWriter(f, true);
            w.write(new java.text.SimpleDateFormat("HH:mm:ss").format(new Date())
                    + " " + s + "\n");
            w.close();
        } catch (Exception e) {
        }
    }

    @Override
    public void onInterrupt() {}
}
