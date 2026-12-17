package com.blok.web;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

public class TermuxPaste {

    static boolean jadwal = false;

    static void cek(final BlokService svc, String pkg) {
        if (!"com.termux".equals(pkg) || jadwal) return;
        final SharedPreferences p = svc.getSharedPreferences("BlokPrefs", Context.MODE_PRIVATE);
        if (!p.getBoolean("auto_paste_termux", false)) return;
        if (System.currentTimeMillis() - p.getLong("auto_paste_waktu", 0L) > 20000) {
            p.edit().putBoolean("auto_paste_termux", false).apply();
            return;
        }
        jadwal = true;
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                jadwal = false;
                p.edit().putBoolean("auto_paste_termux", false).apply();
                boolean ok = false;
                try {
                    AccessibilityNodeInfo r = svc.getRootInActiveWindow();
                    if (r != null) {
                        AccessibilityNodeInfo f = r.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                        if (f != null && f.performAction(AccessibilityNodeInfo.ACTION_PASTE)) ok = true;
                        if (!ok) ok = dfs(r, 0);
                    }
                } catch (Exception e) {
                }
                if (!ok) {
                    Toast.makeText(svc, "Tempel manual: tekan lama layar Termux lalu Paste", Toast.LENGTH_LONG).show();
                }
            }
        }, 450);
    }

    static boolean dfs(AccessibilityNodeInfo n, int d) {
        if (n == null || d > 12) return false;
        if (n.isVisibleToUser() && n.performAction(AccessibilityNodeInfo.ACTION_PASTE)) return true;
        int c = n.getChildCount();
        for (int i = 0; i < c; i++) {
            if (dfs(n.getChild(i), d + 1)) return true;
        }
        return false;
    }
}
