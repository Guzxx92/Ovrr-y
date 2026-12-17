package com.blok.web;

import android.accessibilityservice.AccessibilityService;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Rect;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.*;

public class BlokService extends AccessibilityService {

    static class Snap {
        StringBuilder semua = new StringBuilder();
        StringBuilder atas = new StringBuilder();
        StringBuilder input = new StringBuilder();
        String url = null;
        String urlCadangan = null;
        int node = 0;
        int tombol = 0;
        boolean iklanAtas = false;
        List<AccessibilityNodeInfo> tombolBatal = new ArrayList<AccessibilityNodeInfo>();
    }

    public static volatile boolean hidup = false;

    Config cfg;
    Set<String> appBlok, chrome, play, installer, pengaturan, tombolInstall, tombolBatalKata, iklan;
    Set<String> vpnPaket, tombolOk, shadePaket;
    Set<String> launcher = new HashSet<String>();
    Set<String> labelApp = new HashSet<String>();
    long labelWaktu = 0;
    boolean installerTotal, installerPaksa, installerIzinUpdate, blokInfoApp;
    boolean vpnBlok, vpnUninstall;
    boolean debug, playDetail, playAbaikanIklan, playBatalUnduh;
    double playAtas, playPrefix;
    int tinggi, maksDalam, maksNode, maksStabil, pollMs, minScanMs;
    int installerPollMs, rondaMs, copotMaks;
    long copotTimeout;

    final ArrayDeque<String> antrianCopot = new ArrayDeque<String>();
    final Map<String, String> labelCopot = new HashMap<String, String>();
    final Map<String, Integer> percobaan = new HashMap<String, Integer>();
    String sedangCopot = null;
    long copotMulai = 0, copotTunggu = 0, lastBack = 0;
    boolean copotTerlihat = false;
    String lastDepanCopot = "";
    AccessibilityNodeInfo curRoot = null;
    ConnectivityManager cm;
    ConnectivityManager.NetworkCallback vpnCb;
    boolean vpnTertunda = false, shadeAktif = false;
    long shadeMulai = 0;

    final Handler h = new Handler(Looper.getMainLooper());
    final Rect rc = new Rect();
    boolean polling = false, depan = false;
    String target = "";
    int sigTerakhir = 0, stabil = 0, luar = 0;
    long lastScan = 0, lastHome = 0, lastBatal = 0;
    String lastLayarLog = "", lastHomeLog = "", lastKlikLog = "";

    final Runnable cek = new Runnable() {
        @Override
        public void run() {
            polling = false;
            if (cfg != null && target.length() > 0) proses(target);
        }
    };

    final Runnable ronda = new Runnable() {
        @Override
        public void run() {
            try {
                if (cfg != null) {
                    PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                    if (pm == null || pm.isInteractive()) {
                        tickCopot();
                        if (vpnTertunda && !shadeAktif) {
                            if (sedangCopot != null || !antrianCopot.isEmpty()) {
                                vpnTertunda = false;
                            } else {
                                mulaiShade();
                            }
                        }
                        AccessibilityNodeInfo r = getRootInActiveWindow();
                        if (r != null && r.getPackageName() != null) {
                            String p = r.getPackageName().toString().toLowerCase();
                            TermuxPaste.cek(BlokService.this, p);
                            if (appBlok.contains(p) && !vpnPaket.contains(p)) {
                                home("app " + p);
                            } else if (installer.contains(p) && installerTotal && sedangCopot == null) {
                                home("installer total");
                            } else if ((installer.contains(p) || chrome.contains(p)
                                    || vpnPaket.contains(p) || play.contains(p)) && !polling) {
                                if (!p.equals(target)) {
                                    target = p;
                                    sigTerakhir = 0;
                                    stabil = 0;
                                    luar = 0;
                                }
                                proses(p);
                            }
                        }
                    }
                }
            } catch (Exception e) {
            }
            if (rondaMs > 0) h.postDelayed(this, rondaMs);
        }
    };

    @Override
    protected void onServiceConnected() {
        cfg = new Config(this);
        appBlok = cfg.set("app");
        chrome = cfg.set("chrome");
        play = cfg.set("play");
        installer = cfg.set("installer");
        pengaturan = cfg.set("pengaturan");
        tombolInstall = cfg.set("install_tombol");
        tombolBatalKata = cfg.set("batal_tombol");
        if (tombolBatalKata.isEmpty()) {
            tombolBatalKata.add("batal");
            tombolBatalKata.add("cancel");
            tombolBatalKata.add("batalkan");
        }
        iklan = cfg.set("iklan");
        vpnPaket = cfg.set("vpn_paket");
        tombolOk = cfg.set("tombol_ok");
        shadePaket = cfg.set("shade_paket");
        installerTotal = cfg.bool("installer_total", false);
        installerPaksa = cfg.bool("installer_paksa", true);
        installerIzinUpdate = cfg.bool("installer_izinkan_update", true);
        blokInfoApp = cfg.bool("blok_info_app", false);
        vpnBlok = cfg.bool("vpn_blok", true);
        vpnUninstall = cfg.bool("vpn_uninstall", true);
        debug = cfg.bool("debug", false);
        playDetail = cfg.bool("play_detail", true);
        playAbaikanIklan = cfg.bool("play_abaikan_iklan", true);
        playBatalUnduh = cfg.bool("play_batal_unduh", true);
        playAtas = cfg.angka("play_atas", 0.45);
        playPrefix = cfg.angka("play_prefix", 0.8);
        pollMs = (int) cfg.angka("poll_ms", 120);
        minScanMs = (int) cfg.angka("min_scan_ms", 40);
        maksStabil = (int) cfg.angka("stabil_maks", 20);
        maksDalam = (int) cfg.angka("maks_kedalaman", 16);
        maksNode = (int) cfg.angka("maks_node", 250);
        installerPollMs = (int) cfg.angka("installer_poll_ms", 300);
        rondaMs = (int) cfg.angka("ronda_ms", 600);
        copotTimeout = (long) cfg.angka("copot_timeout_ms", 15000);
        copotMaks = (int) cfg.angka("copot_maks", 5);
        tinggi = getResources().getDisplayMetrics().heightPixels;

        bangunLauncher();
        bangunLabel();
        pasangVpnCallback();

        hidup = true;
        try {
            Notif.kanal(this);
            if (cfg.bool("foreground", false)) {
                startForeground(1, Notif.buat(this, "BlokWeb aktif", false, Notif.FG));
            }
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(2);
            Watchdog.jadwal(this);
        } catch (Exception e) {
        }

        h.removeCallbacks(ronda);
        if (rondaMs > 0) h.postDelayed(ronda, rondaMs);
    }

    // ---------- VPN ----------

    void pasangVpnCallback() {
        lepasVpnCallback();
        if (!vpnUninstall) return;
        try {
            cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            NetworkRequest req = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                    .build();
            vpnCb = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network n) {
                    h.post(new Runnable() {
                        @Override
                        public void run() {
                            vpnTerdeteksi();
                        }
                    });
                }
            };
            cm.registerNetworkCallback(req, vpnCb);
        } catch (Exception e) {
            vpnCb = null;
        }
    }

    void lepasVpnCallback() {
        try {
            if (cm != null && vpnCb != null) cm.unregisterNetworkCallback(vpnCb);
        } catch (Exception e) {
        }
        vpnCb = null;
    }

    Map<String, String> petaVpn() {
        Map<String, String> m = new HashMap<String, String>();
        try {
            PackageManager pm = getPackageManager();
            Set<String> aman = cfg.set("vpn_aman");
            List<ResolveInfo> l = pm.queryIntentServices(new Intent("android.net.VpnService"), 0);
            for (ResolveInfo r : l) {
                if (r.serviceInfo == null) continue;
                String pkg = r.serviceInfo.packageName;
                if (pkg.equals(getPackageName()) || aman.contains(pkg.toLowerCase())) continue;
                try {
                    ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                    int sis = ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP;
                    if ((ai.flags & sis) != 0) continue;
                    if (ai.sourceDir == null || !ai.sourceDir.startsWith("/data/")) continue;
                    CharSequence lb = pm.getApplicationLabel(ai);
                    m.put(pkg, lb == null ? "" : lb.toString().trim().toLowerCase());
                } catch (Exception e) {
                }
            }
        } catch (Exception e) {
        }
        return m;
    }

    void antri(String pkg, String label) {
        if (pkg == null || pkg.equals(sedangCopot) || antrianCopot.contains(pkg)) return;
        antrianCopot.add(pkg);
        labelCopot.put(pkg, label == null ? "" : label);
        if (debug) tulis("ANTRI copot: " + pkg + " (" + label + ")");
    }

    void vpnTerdeteksi() {
        if (cfg == null || !vpnUninstall) return;
        if (debug) tulis("VPN aktif");
        vpnTertunda = true;
    }

    void tandaiVpnDariTeks(String semua) {
        for (Map.Entry<String, String> e : petaVpn().entrySet()) {
            String lb = e.getValue();
            if (lb.length() >= 3 && semua.contains(lb)) antri(e.getKey(), lb);
        }
    }

    void mulaiShade() {
        vpnTertunda = false;
        shadeAktif = true;
        shadeMulai = SystemClock.uptimeMillis();
        performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
        h.removeCallbacks(shadeCek);
        h.postDelayed(shadeCek, 400);
    }

    final Runnable shadeCek = new Runnable() {
        @Override
        public void run() {
            if (!shadeAktif) return;
            long now = SystemClock.uptimeMillis();
            try {
                AccessibilityNodeInfo r = getRootInActiveWindow();
                if (r != null && r.getPackageName() != null
                        && shadePaket.contains(r.getPackageName().toString().toLowerCase())) {
                    StringBuilder sb = new StringBuilder();
                    kumpulTeks(r, 0, sb);
                    String teks = sb.toString();
                    String nama = namaSesi(teks);
                    if (nama != null) {
                        String pkg = cocokkanVpn(nama);
                        if (debug) tulis("SHADE sesi: " + nama + " -> " + pkg);
                        if (pkg != null) antri(pkg, petaVpn().get(pkg));
                        selesaiShade(true);
                        return;
                    }
                    if (now - shadeMulai > 3500) {
                        if (debug) tulis("SHADE tidak ketemu: " + potong(teks, 400));
                        selesaiShade(true);
                        return;
                    }
                } else if (now - shadeMulai > 3500) {
                    if (debug) tulis("SHADE tidak terbuka");
                    selesaiShade(false);
                    return;
                }
            } catch (Exception e) {
                selesaiShade(false);
                return;
            }
            h.postDelayed(this, 250);
        }
    };

    void selesaiShade(boolean tutup) {
        shadeAktif = false;
        h.removeCallbacks(shadeCek);
        if (!tutup) return;
        try {
            AccessibilityNodeInfo r = getRootInActiveWindow();
            if (r != null && r.getPackageName() != null
                    && shadePaket.contains(r.getPackageName().toString().toLowerCase())) {
                performGlobalAction(GLOBAL_ACTION_BACK);
            }
        } catch (Exception e) {
        }
    }

    void kumpulTeks(AccessibilityNodeInfo n, int d, StringBuilder sb) {
        if (n == null || d > 25 || sb.length() > 6000) return;
        if (!n.isVisibleToUser()) return;
        CharSequence t = n.getText();
        CharSequence c = n.getContentDescription();
        if (t != null && t.length() > 0) sb.append(t.toString().toLowerCase()).append(" | ");
        if (c != null && c.length() > 0) sb.append(c.toString().toLowerCase()).append(" | ");
        int cnt = n.getChildCount();
        for (int i = 0; i < cnt; i++) kumpulTeks(n.getChild(i), d + 1, sb);
    }

    String namaSesi(String teks) {
        int base = -1;
        for (String k : cfg.list("kata_vpn_notif")) {
            int i = teks.indexOf(k);
            if (i >= 0 && (base < 0 || i < base)) base = i;
        }
        if (base < 0) return null;
        String seg = teks.substring(base, Math.min(teks.length(), base + 250));
        String[] frasa = {"tersambung dengan", "connected to", "connected with",
                "diaktifkan oleh", "activated by"};
        int mulai = -1;
        for (String f : frasa) {
            int i = seg.indexOf(f);
            if (i >= 0) {
                int e = i + f.length();
                if (mulai < 0 || e < mulai) mulai = e;
            }
        }
        if (mulai < 0) return seg;
        return seg.substring(mulai, Math.min(seg.length(), mulai + 80));
    }

    String kutip(String s) {
        int a = -1;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\u201c' || c == '\u201d') {
                if (a < 0) a = i;
                else return s.substring(a + 1, i).trim();
            }
        }
        return null;
    }

    String cocokkanVpn(String nama) {
        String sesi = kutip(nama);
        String best = null;
        int bl = 0;
        for (Map.Entry<String, String> e : petaVpn().entrySet()) {
            String lb = e.getValue();
            if (lb.length() < 3) continue;
            boolean cocok = nama.contains(lb)
                    || (sesi != null && sesi.length() >= 4 && lb.contains(sesi));
            if (cocok && lb.length() > bl) {
                best = e.getKey();
                bl = lb.length();
            }
        }
        return best;
    }

    boolean terpasang(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    void logDepanCopot() {
        try {
            AccessibilityNodeInfo fr = getRootInActiveWindow();
            String dp = (fr != null && fr.getPackageName() != null)
                    ? fr.getPackageName().toString() : "?";
            if (!dp.equals(lastDepanCopot)) {
                lastDepanCopot = dp;
                tulis("COPOT depan: " + dp);
            }
        } catch (Exception e) {
        }
    }

    void tickCopot() {
        if (!vpnUninstall) return;
        long now = SystemClock.uptimeMillis();

        if (sedangCopot != null) {
            boolean selesai = !terpasang(sedangCopot);
            boolean habis = now - copotMulai > copotTimeout;
            if (debug && !selesai) logDepanCopot();
            if (!selesai && !habis) return;
            String pkg = sedangCopot;
            sedangCopot = null;
            if (debug) {
                tulis("COPOT " + (selesai ? "selesai: "
                        : "habis waktu (dialog terlihat=" + copotTerlihat + "): ") + pkg);
            }
            if (selesai) {
                percobaan.remove(pkg);
            } else {
                int c = percobaan.containsKey(pkg) ? percobaan.get(pkg) : 0;
                c++;
                percobaan.put(pkg, c);
                if (c < copotMaks) antri(pkg, labelCopot.get(pkg));
            }
        }

        if (antrianCopot.isEmpty() || shadeAktif) {
            copotTunggu = 0;
            return;
        }

        if (copotTunggu == 0) {
            copotTunggu = now;
            performGlobalAction(GLOBAL_ACTION_HOME);
            return;
        }
        if (now - copotTunggu < 500) return;
        copotTunggu = 0;

        sedangCopot = antrianCopot.poll();
        copotMulai = now;
        copotTerlihat = false;
        lastDepanCopot = "";
        int c = percobaan.containsKey(sedangCopot) ? percobaan.get(sedangCopot) : 0;
        int v = c % 3;
        try {
            Uri uri = Uri.parse("package:" + sedangCopot);
            Intent i;
            if (v == 2) {
                i = new Intent(Intent.ACTION_UNINSTALL_PACKAGE, uri);
                i.setClassName("com.google.android.packageinstaller",
                        "com.android.packageinstaller.UninstallerActivity");
            } else {
                i = new Intent(v == 0 ? Intent.ACTION_UNINSTALL_PACKAGE : Intent.ACTION_DELETE, uri);
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            if (debug) {
                tulis("COPOT mulai: " + sedangCopot + " cara=" + v + " percobaan=" + (c + 1));
            }
        } catch (Exception e) {
            if (debug) tulis("COPOT gagal mulai: " + e);
            sedangCopot = null;
            percobaan.put(labelCopot.containsKey("x") ? "x" : "x", 0);
        }
    }

    boolean klikTombol(AccessibilityNodeInfo n, Set<String> teks, int d) {
        if (n == null || d > 14) return false;
        CharSequence t = n.getText();
        if (t != null && teks.contains(t.toString().trim().toLowerCase())) {
            AccessibilityNodeInfo x = n;
            for (int i = 0; i < 4 && x != null; i++) {
                if (x.isClickable() && x.isEnabled()) {
                    return x.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                }
                x = x.getParent();
            }
        }
        int cnt = n.getChildCount();
        for (int i = 0; i < cnt; i++) {
            if (klikTombol(n.getChild(i), teks, d + 1)) return true;
        }
        return false;
    }

    void kembali(String alasan) {
        long now = SystemClock.uptimeMillis();
        if (now - lastBack >= 250) {
            lastBack = now;
            performGlobalAction(GLOBAL_ACTION_BACK);
        }
        if (debug && !alasan.equals(lastHomeLog)) {
            lastHomeLog = alasan;
            tulis("BACK: " + alasan);
        }
    }

    // ---------- umum ----------

    void bangunLauncher() {
        launcher.clear();
        launcher.addAll(cfg.set("launcher_tambahan"));
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_HOME);
            for (ResolveInfo r : getPackageManager().queryIntentActivities(i, 0)) {
                launcher.add(r.activityInfo.packageName.toLowerCase());
            }
        } catch (Exception e) {
        }
    }

    void bangunLabel() {
        labelApp.clear();
        labelApp.addAll(cfg.set("app_nama"));
        try {
            PackageManager pm = getPackageManager();
            for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
                if (appBlok.contains(ai.packageName.toLowerCase())) {
                    CharSequence l = pm.getApplicationLabel(ai);
                    if (l != null) labelApp.add(l.toString().trim().toLowerCase());
                }
            }
        } catch (Exception e) {
        }
        labelWaktu = SystemClock.uptimeMillis();
    }

    boolean dipantau(String p) {
        return chrome.contains(p) || play.contains(p) || installer.contains(p)
                || pengaturan.contains(p) || vpnPaket.contains(p);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (cfg == null || e.getPackageName() == null) return;
        String p = e.getPackageName().toString().toLowerCase();
        TermuxPaste.cek(this, p);

        if (e.getEventType() == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            if (launcher.contains(p)) {
                if (SystemClock.uptimeMillis() - labelWaktu > 30000) {
                    bangunLauncher();
                    bangunLabel();
                }
                if (klikAppTerblokir(e)) home("klik app");
            }
            return;
        }

        if (appBlok.contains(p) && !vpnPaket.contains(p)) { home("app " + p); return; }

        if (!dipantau(p)) {
            if (e.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) reset();
            return;
        }

        if (installerTotal && installer.contains(p) && sedangCopot == null) {
            home("installer total");
            return;
        }

        if (!p.equals(target)) {
            target = p;
            sigTerakhir = 0;
            stabil = 0;
            luar = 0;
        }

        long now = SystemClock.uptimeMillis();
        if (now - lastScan >= minScanMs) proses(p);
        else jadwal(minScanMs);
    }

    boolean klikAppTerblokir(AccessibilityEvent e) {
        List<String> kand = new ArrayList<String>();
        for (CharSequence cs : e.getText()) {
            if (cs != null) kand.add(cs.toString());
        }
        if (e.getContentDescription() != null) kand.add(e.getContentDescription().toString());
        AccessibilityNodeInfo src = e.getSource();
        if (src != null) {
            tambahTeks(src, kand);
            int cnt = Math.min(src.getChildCount(), 4);
            for (int i = 0; i < cnt; i++) tambahTeks(src.getChild(i), kand);
        }
        if (debug) {
            String lg = "KLIK " + e.getPackageName() + " :: " + kand;
            if (!lg.equals(lastKlikLog)) {
                lastKlikLog = lg;
                tulis(lg);
            }
        }
        for (String k : kand) {
            String kk = k.trim().toLowerCase();
            if (kk.length() == 0) continue;
            if (labelApp.contains(kk)) return true;
            for (String lb : labelApp) {
                if (kk.startsWith(lb + ",")) return true;
            }
        }
        return false;
    }

    void tambahTeks(AccessibilityNodeInfo n, List<String> l) {
        if (n == null) return;
        if (n.getText() != null) l.add(n.getText().toString());
        if (n.getContentDescription() != null) l.add(n.getContentDescription().toString());
    }

    void jadwal(int ms) {
        if (polling) return;
        polling = true;
        h.postDelayed(cek, ms);
    }

    void reset() {
        h.removeCallbacks(cek);
        polling = false;
        target = "";
        sigTerakhir = 0;
        stabil = 0;
        luar = 0;
    }

    void proses(String t) {
        lastScan = SystemClock.uptimeMillis();
        AccessibilityNodeInfo root = cariRoot(t);

        if (depan) luar = 0;
        else if (++luar > 8) { reset(); return; }
        if (root == null) { jadwal(pollMs); return; }
        curRoot = root;

        Snap s = new Snap();
        boolean ringan = false;

        if (chrome.contains(t)) {
            String u = urlById(root);
            if (u != null) {
                s.url = u;
                ringan = true;
                if (cocokDomain(u)) { home("url " + u); return; }
            }
        }
        if (!ringan) kumpul(root, 0, s);

        String url = s.url != null ? s.url : s.urlCadangan;
        int hs = (t + "#" + s.semua + "#" + s.input + "#" + url + "#" + s.tombol
                + "#" + s.tombolBatal.size() + "#" + s.iklanAtas).hashCode();

        boolean selalu = installer.contains(t) || vpnPaket.contains(t);

        if (!selalu && hs == sigTerakhir) {
            stabil++;
        } else {
            sigTerakhir = hs;
            stabil = 0;
            String alasan = evaluasi(t, s, url);
            if (alasan != null) {
                if (alasan.startsWith("vpn")) {
                    kembali(alasan);
                    jadwal(pollMs);
                    return;
                }
                if (alasan.startsWith("play batal:")) {
                    homeTunda(alasan, 120);
                    return;
                }
                home(alasan);
                return;
            }
        }

        if (selalu) jadwal(vpnPaket.contains(t) ? pollMs : installerPollMs);
        else if (stabil < maksStabil) jadwal(pollMs);
    }

    String evaluasi(String t, Snap s, String url) {
        String semua = s.semua.toString();

        if (vpnPaket.contains(t)) {
            if (!vpnBlok) return null;
            if (semua.trim().length() < 3) return null;
            if (cfg.cocok("kata_vpn_putus", semua)) return null;
            if (vpnUninstall) tandaiVpnDariTeks(semua);
            return "vpn dialog";
        }

        if (pengaturan.contains(t)) {
            if (cfg.cocok("kata_proteksi", semua)) return "pengaturan proteksi";
            boolean diri = cfg.cocok("kata_diri", semua);
            if (diri && cfg.cocok("kata_aksesibilitas", semua)) {
                return "pengaturan aksesibilitas blokweb";
            }
            if (blokInfoApp && diri && cfg.cocok("kata_info_app", semua)) {
                return "info aplikasi blokweb";
            }
            return null;
        }

        if (play.contains(t)) {
            logLayar(t, semua);
            if (playBatalUnduh && !s.tombolBatal.isEmpty()
                    && (cfg.cocok("kata_store", s.atas.toString())
                        || cfg.cocok("kata_store", semua))) {
                if (klikNodeBatal(s.tombolBatal)) {
                    return "play batal: " + potong(s.atas.toString(), 60);
                }
            }
            for (String baris : s.input.toString().split("\n")) {
                if (baris.length() == 0) continue;
                if (cfg.cocok("kata_store", baris)
                        || cfg.awalan("kata_store", baris, playPrefix)) {
                    return "play pencarian: " + baris;
                }
            }
            if (playDetail && s.tombol == 1 && !s.iklanAtas
                    && cfg.cocok("kata_store", s.atas.toString())) {
                return "play detail: " + potong(s.atas.toString(), 80);
            }
            return null;
        }

        if (installer.contains(t)) {
            logLayar(t, semua);
            if (sedangCopot != null) copotTerlihat = true;
            if (sedangCopot != null && SystemClock.uptimeMillis() - copotMulai < copotTimeout
                    && cfg.cocok("kata_uninstall", semua)) {
                String lb = labelCopot.get(sedangCopot);
                if (lb != null && lb.length() > 0 && semua.contains(lb)) {
                    if (curRoot != null) klikTombol(curRoot, tombolOk, 0);
                    return null;
                }
            }
            if (installerPaksa) {
                if (semua.trim().length() < 5) return null;
                boolean copot = cfg.cocok("kata_uninstall", semua);
                boolean diri = cfg.cocok("kata_diri", semua);
                if (copot) return diri ? "copot blokweb" : null;
                if (diri && installerIzinUpdate) return null;
                return "installer paksa";
            }
            if (cfg.cocok("kata_store", semua)) return "installer kata_store";
            if (cfg.cocok("kata_proteksi", semua)) return "installer proteksi";
            return null;
        }

        if (chrome.contains(t)) {
            if (cfg.cocok("kata_dns_browser", semua)) return "dns browser";
            if (url != null && cocokDomain(url)) return "url " + url;
        }
        return null;
    }

    boolean klikNodeBatal(List<AccessibilityNodeInfo> daftar) {
        long now = SystemClock.uptimeMillis();
        if (now - lastBatal < 250) return false;
        boolean berhasil = false;
        for (AccessibilityNodeInfo n : daftar) {
            AccessibilityNodeInfo targetKlik = cariClickable(n);
            if (targetKlik != null && targetKlik.isEnabled()) {
                if (targetKlik.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    berhasil = true;
                    lastBatal = now;
                    break;
                }
            }
        }
        return berhasil;
    }

    AccessibilityNodeInfo cariClickable(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo cur = n;
        for (int i = 0; i < 4 && cur != null; i++) {
            if (cur.isClickable()) return cur;
            cur = cur.getParent();
        }
        return n;
    }

    String potong(String s, int n) {
        return s.length() > n ? s.substring(0, n) : s;
    }

    void homeTunda(final String alasan, int delayMs) {
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                home(alasan);
            }
        }, delayMs);
    }

    void home(String alasan) {
        long now = SystemClock.uptimeMillis();
        boolean paksa = alasan.startsWith("app ") || alasan.startsWith("klik ");
        if (paksa || now - lastHome >= 150) {
            lastHome = now;
            performGlobalAction(GLOBAL_ACTION_HOME);
        }
        if (debug && !alasan.equals(lastHomeLog)) {
            lastHomeLog = alasan;
            tulis("HOME: " + alasan);
        }
        reset();
    }

    AccessibilityNodeInfo cariRoot(String p) {
        AccessibilityNodeInfo r = getRootInActiveWindow();
        if (r != null && r.getPackageName() != null
                && p.equals(r.getPackageName().toString().toLowerCase())) {
            depan = true;
            return r;
        }
        depan = false;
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

    String urlById(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> l = root.findAccessibilityNodeInfosByViewId(
                root.getPackageName() + ":id/url_bar");
        if (l != null && !l.isEmpty() && l.get(0).getText() != null) {
            return l.get(0).getText().toString();
        }
        return null;
    }

    boolean isIklan(CharSequence cs) {
        if (cs == null) return false;
        String x = cs.toString().trim().toLowerCase();
        if (x.length() == 0 || x.length() > 40) return false;
        for (String m : iklan) {
            if (x.equals(m) || x.startsWith(m + " ")) return true;
        }
        return false;
    }

    boolean isTombolBatal(CharSequence t, CharSequence c) {
        String s1 = t == null ? "" : t.toString().trim().toLowerCase();
        String s2 = c == null ? "" : c.toString().trim().toLowerCase();
        if (s1.length() > 0 && tombolBatalKata.contains(s1)) return true;
        if (s2.length() > 0 && tombolBatalKata.contains(s2)) return true;
        return false;
    }

    void kumpul(AccessibilityNodeInfo n, int d, Snap s) {
        if (n == null || d > maksDalam || s.node >= maksNode) return;
        if (!n.isVisibleToUser()) return;
        s.node++;

        CharSequence t = n.getText();
        CharSequence c = n.getContentDescription();
        String txt = ((t == null ? "" : t.toString()) + " "
                + (c == null ? "" : c.toString())).trim().toLowerCase();

        if (txt.length() > 0) {
            s.semua.append(txt).append(" | ");
            n.getBoundsInScreen(rc);
            if (rc.top <= tinggi * playAtas) {
                s.atas.append(txt).append(" | ");
                if (playAbaikanIklan && (isIklan(t) || isIklan(c))) s.iklanAtas = true;
            }
        }

        if (t != null && tombolInstall.contains(t.toString().trim().toLowerCase())) {
            s.tombol++;
        }

        if (isTombolBatal(t, c)) {
            s.tombolBatal.add(n);
        }

        CharSequence cls = n.getClassName();
        if (t != null && cls != null && cls.toString().contains("EditText")) {
            s.input.append(t.toString().toLowerCase()).append('\n');
            if (s.urlCadangan == null) s.urlCadangan = t.toString();
        }

        String vid = n.getViewIdResourceName();
        if (t != null && vid != null) {
            if (vid.endsWith(":id/url_bar")) {
                if (s.url == null) s.url = t.toString();
            } else if (vid.contains("url") && s.urlCadangan == null) {
                s.urlCadangan = t.toString();
            }
        }

        int cnt = n.getChildCount();
        for (int i = 0; i < cnt; i++) {
            kumpul(n.getChild(i), d + 1, s);
        }
    }

    boolean cocokDomain(String url) {
        String u = url.toLowerCase().trim();
        for (String d : cfg.list("domain")) {
            if (u.contains(d)) return true;
        }
        return false;
    }

    void logLayar(String t, String semua) {
        if (!debug) return;
        String s = "LAYAR " + t + " :: " + potong(semua, 400);
        if (s.equals(lastLayarLog)) return;
        lastLayarLog = s;
        lastHomeLog = "";
        tulis(s);
    }

    void tulis(String s) {
        try {
            File dir = getExternalFilesDir(null);
            if (dir == null) return;
            File f = new File(dir, "log.txt");
            if (f.length() > 200000) f.delete();
            FileWriter w = new FileWriter(f, true);
            w.write(new SimpleDateFormat("HH:mm:ss").format(new Date()) + " " + s + "\n");
            w.close();
        } catch (Exception e) {
        }
    }

    @Override
    public void onInterrupt() {}

    @Override
    public boolean onUnbind(Intent i) {
        hidup = false;
        h.removeCallbacks(ronda);
        h.removeCallbacks(cek);
        h.removeCallbacks(shadeCek);
        lepasVpnCallback();
        return super.onUnbind(i);
    }

    @Override
    public void onDestroy() {
        hidup = false;
        h.removeCallbacks(ronda);
        h.removeCallbacks(cek);
        h.removeCallbacks(shadeCek);
        lepasVpnCallback();
        super.onDestroy();
    }
}
