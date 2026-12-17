package com.blok.web;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.IntentFilter;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    private WebView webView;
    private SharedPreferences prefs;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private static final String DEFAULT_MODEL = "gemini-2.5-flash";
    private static final String PERM_TERMUX = "com.termux.permission.RUN_COMMAND";
    private static final int REQ_TERMUX = 77;
    private static final String BOOTSTRAP =
            "mkdir -p ~/.termux; "
            + "grep -q '^allow-external-apps *= *true' ~/.termux/termux.properties 2>/dev/null || "
            + "echo \"allow-external-apps=true\" >> ~/.termux/termux.properties; "
            + "termux-reload-settings";
    private String pendingCmd = null;
    private static final String ACT_HASIL = "com.blok.web.HASIL_TERMUX";
    private int nomorCmd = 0;
    private final java.util.Map<Integer, String> cmdMap = new java.util.HashMap<Integer, String>();
    private final BroadcastReceiver hasilReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent in) {
            int nomor = in.getIntExtra("nomor", 0);
            String cmd = cmdMap.remove(nomor);
            Bundle r = in.getBundleExtra("result");
            if (r == null) r = in.getExtras();
            String out = "", err = "", errmsg = "";
            int kode = -1;
            if (r != null) {
                out = r.getString("stdout", "");
                err = r.getString("stderr", "");
                errmsg = r.getString("errmsg", "");
                kode = r.getInt("exitCode", -1);
            }
            StringBuilder sb = new StringBuilder();
            sb.append("$ ").append(cmd == null ? "" : cmd).append("\n");
            if (out != null && out.trim().length() > 0) sb.append(out.trim()).append("\n");
            if (err != null && err.trim().length() > 0) sb.append(err.trim()).append("\n");
            if (errmsg != null && errmsg.trim().length() > 0) sb.append(errmsg.trim()).append("\n");
            sb.append("[exit ").append(kode).append("]");
            String teks = sb.toString();
            if (teks.length() > 4000) teks = teks.substring(0, 4000) + "\n...(dipotong)";
            panggilJS("tambahPesanBot(" + q(teks) + ", null)");
        }
    };

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Watchdog.jadwal(this);

        if (!BlokService.hidup) {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            finish();
            return;
        }

        prefs = getSharedPreferences("BlokPrefs", MODE_PRIVATE);
        registerReceiver(hasilReceiver, new IntentFilter(ACT_HASIL));

        if (Build.VERSION.SDK_INT >= 23 && termuxTerpasang() && !punyaIzinTermux()) {
            requestPermissions(new String[]{PERM_TERMUX}, REQ_TERMUX);
        }

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#07080d"));
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);

        webView.addJavascriptInterface(new Bridge(), "Android");
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                perbaruiStatusHeader();
                boolean punyaKey = !prefs.getString("gemini_key", "").isEmpty();
                String model = getModelAktif();
                String salam = "BlokWeb AI Assistant siap.\n"
                        + "• Proteksi: " + (isSedangJeda() ? "DIJEDA" : "AKTIF") + "\n"
                        + "• Gemini API: " + (punyaKey ? "Terhubung" : "Belum diatur (/key API_KEY)") + "\n"
                        + "• Model: " + model + "\n\n"
                        + "Ketuk badge model di kanan atas atau ketik /model nama-model untuk mengganti.";
                panggilJS("tambahPesanBot(" + q(salam) + ", null)");
            }
        });

        setContentView(webView);
        webView.loadUrl("file:///android_asset/ui.html");
    }

    private String getModelAktif() {
        return prefs.getString("gemini_model", DEFAULT_MODEL);
    }

    private boolean isSedangJeda() {
        return System.currentTimeMillis() < prefs.getLong("jeda_sampai", 0L);
    }

    private void perbaruiStatusHeader() {
        panggilJS("setStatus(" + isSedangJeda() + ", " + q(getModelAktif()) + ")");
    }

    private String q(String s) {
        if (s == null) return "null";
        return JSONObject.quote(s);
    }

    private void panggilJS(final String js) {
        uiHandler.post(new Runnable() {
            @Override
            public void run() {
                if (webView != null) {
                    webView.evaluateJavascript(js, null);
                }
            }
        });
    }

    class Bridge {
        @JavascriptInterface
        public void kirimPesan(final String teks) {
            uiHandler.post(new Runnable() {
                @Override
                public void run() {
                    prosesInputUser(teks == null ? "" : teks.trim());
                }
            });
        }

        @JavascriptInterface
        public void jalankanTermux(final String cmd) {
            uiHandler.post(new Runnable() {
                @Override
                public void run() {
                    jalankanDiTermux(cmd);
                }
            });
        }
    }

    private void prosesInputUser(String teks) {
        if (teks.isEmpty()) return;
        String clean = teks.trim();
        String lower = clean.toLowerCase(Locale.ROOT);

        if (lower.equals("/key") || lower.startsWith("/key ")) {
            String key = clean.length() > 4 ? clean.substring(4).trim() : "";
            if (key.isEmpty()) {
                panggilJS("tambahPesanUser(" + q("/key") + ")");
                panggilJS("tambahPesanBot(" + q("Format: /key API_KEY_GEMINI_KAMU") + ", null)");
                return;
            }
            prefs.edit().putString("gemini_key", key).apply();
            panggilJS("tambahPesanUser(" + q("/key ********") + ")");
            panggilJS("tambahPesanBot(" + q("API Key Gemini berhasil disimpan.") + ", null)");
            return;
        }

        if (lower.equals("/termux reset")) {
            prefs.edit().putBoolean("termux_siap", false).apply();
            panggilJS("tambahPesanUser(" + q(clean) + ")");
            panggilJS("tambahPesanBot(" + q("Setup Termux direset. Tombol ▶ berikutnya akan mengulang bootstrap (tekan Enter sekali di Termux).") + ", null)");
            return;
        }

        if (lower.equals("/model") || lower.startsWith("/model ")) {
            String modelBaru = clean.length() > 6 ? clean.substring(6).trim() : "";
            if (modelBaru.startsWith("models/")) {
                modelBaru = modelBaru.substring(7).trim();
            }
            modelBaru = modelBaru.replaceAll("\\s+", "");
            panggilJS("tambahPesanUser(" + q(clean) + ")");
            if (modelBaru.isEmpty()) {
                panggilJS("tambahPesanBot(" + q("Model aktif sekarang: " + getModelAktif()
                        + "\n\nUntuk mengganti, ketik:\n/model gemini-2.5-pro\n/model gemini-2.5-flash") + ", null)");
                return;
            }
            prefs.edit().putString("gemini_model", modelBaru).apply();
            perbaruiStatusHeader();
            panggilJS("tambahPesanBot(" + q("Model berhasil diubah ke: " + modelBaru) + ", null)");
            return;
        }

        panggilJS("tambahPesanUser(" + q(clean) + ")");

        if (lower.equals("aktifkan") || lower.equals("on") || lower.equals("nyalakan")) {
            prefs.edit().putLong("jeda_sampai", 0L).apply();
            perbaruiStatusHeader();
            panggilJS("tambahPesanBot(" + q("Pemblokiran telah DIAKTIFKAN kembali sepenuhnya.") + ", null)");
            return;
        }

        if (lower.equals("status")) {
            perbaruiStatusHeader();
            if (isSedangJeda()) {
                long sisaDetik = (prefs.getLong("jeda_sampai", 0L) - System.currentTimeMillis()) / 1000;
                String alasan = prefs.getString("jeda_alasan", "-");
                panggilJS("tambahPesanBot(" + q("Status: DIJEDA\nAlasan: " + alasan
                        + "\nSisa waktu: " + (sisaDetik / 60) + " menit " + (sisaDetik % 60) + " detik.\nModel: " + getModelAktif()) + ", null)");
            } else {
                String terakhir = prefs.getString("jeda_alasan", "Belum ada riwayat jeda");
                panggilJS("tambahPesanBot(" + q("Status: AKTIF\nModel: " + getModelAktif()
                        + "\nCatatan jeda terakhir: " + terakhir) + ", null)");
            }
            return;
        }

        if (lower.startsWith("jeda")) {
            String alasan = clean.length() > 4 ? clean.substring(4).trim() : "";
            if (alasan.length() < 6) {
                panggilJS("tambahPesanBot(" + q("Permintaan jeda ditolak. Tuliskan alasan yang jelas (minimal 6 karakter) setelah kata 'jeda'.") + ", null)");
                return;
            }
            long sampai = System.currentTimeMillis() + (10 * 60 * 1000L);
            String waktuStr = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(sampai));
            prefs.edit().putLong("jeda_sampai", sampai).putString("jeda_alasan", alasan).apply();
            perbaruiStatusHeader();
            panggilJS("tambahPesanBot(" + q("Izin jeda disetujui selama 10 menit (hingga pukul " + waktuStr + ").\nAlasan: \"" + alasan + "\"") + ", null)");
            return;
        }

        String apiKey = prefs.getString("gemini_key", "");
        if (apiKey.isEmpty()) {
            panggilJS("tambahPesanBot(" + q("API Key Gemini belum diatur. Ketik:\n/key API_KEY_KAMU") + ", null)");
            return;
        }

        kirimKeGemini(apiKey, getModelAktif(), clean);
    }

    private void kirimKeGemini(final String apiKey, final String model, final String promptUser) {
        panggilJS("mulaiLoading()");

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/"
                            + model + ":generateContent?key=" + apiKey;
                    URL url = new URL(endpoint);
                    HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("POST");
                    conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(25000);
                    conn.setDoOutput(true);

                    String systemInstruction =
                            "Kamu adalah asisten teknis untuk proyek Android 'BlokWeb' yang dikelola lewat Termux di HP Android (tanpa PC). "
                            + "Direktori proyek: ~/BlokWeb. File konfigurasi: ~/BlokWeb/app/src/main/assets/config.txt. "
                            + "Bagian di config.txt meliputi [opsi], [domain], [app], [kata_store], [kata_proteksi], [app_nama], dll. "
                            + "Jawab dengan bahasa Indonesia yang ringkas dan jelas. "
                            + "Jika pengguna meminta melakukan aksi pada file, git, atau sistem di Termux, sertakan perintah shell bash yang siap dijalankan "
                            + "di dalam tag [CMD]perintah_bash_disini[/CMD]. Pastikan perintah non-interaktif dan berjalan di ~/BlokWeb. "
                            + "Perintah akan langsung dieksekusi di Termux, jadi jangan sertakan perintah destruktif (rm -rf, format, dll) kecuali diminta jelas.";

                    JSONObject sysText = new JSONObject().put("text", systemInstruction);
                    JSONObject sysPart = new JSONObject().put("parts", new JSONArray().put(sysText));

                    JSONObject userText = new JSONObject().put("text", promptUser);
                    JSONObject userContent = new JSONObject().put("parts", new JSONArray().put(userText));

                    JSONObject body = new JSONObject();
                    body.put("system_instruction", sysPart);
                    body.put("contents", new JSONArray().put(userContent));

                    OutputStream os = conn.getOutputStream();
                    os.write(body.toString().getBytes("UTF-8"));
                    os.close();

                    int code = conn.getResponseCode();
                    InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
                    BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                    br.close();

                    panggilJS("hapusLoading()");

                    if (code >= 200 && code < 300) {
                        JSONObject res = new JSONObject(sb.toString());
                        String rawText = res.getJSONArray("candidates")
                                .getJSONObject(0)
                                .getJSONObject("content")
                                .getJSONArray("parts")
                                .getJSONObject(0)
                                .getString("text");

                        String cmdEkstrak = null;
                        String pesanBersih = rawText;
                        int start = rawText.indexOf("[CMD]");
                        int end = rawText.indexOf("[/CMD]");
                        if (start >= 0 && end > start) {
                            cmdEkstrak = rawText.substring(start + 5, end).trim();
                            pesanBersih = (rawText.substring(0, start) + rawText.substring(end + 6)).trim();
                        }

                        String finalPesan = pesanBersih.isEmpty() ? "Perintah Termux siap dijalankan:" : pesanBersih;
                        panggilJS("tambahPesanBot(" + q(finalPesan) + ", " + q(cmdEkstrak) + ")");
                    } else {
                        String err = "Gagal terhubung ke model '" + model + "' (" + code + "): " + sb.toString();
                        panggilJS("tambahPesanBot(" + q(err) + ", null)");
                    }
                } catch (Exception e) {
                    panggilJS("hapusLoading()");
                    panggilJS("tambahPesanBot(" + q("Error jaringan: " + e.getMessage()) + ", null)");
                }
            }
        }).start();
    }

    // ---------- Termux ----------

    private boolean termuxTerpasang() {
        try {
            getPackageManager().getPackageInfo("com.termux", 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean punyaIzinTermux() {
        if (Build.VERSION.SDK_INT < 23) return true;
        return checkSelfPermission(PERM_TERMUX) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_TERMUX) return;
        boolean ok = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        String cmd = pendingCmd;
        pendingCmd = null;
        if (cmd == null) return;
        if (ok) {
            jalankanDiTermux(cmd);
        } else {
            panggilJS("tambahPesanBot(" + q("Izin Termux ditolak, memakai mode salin/tempel.") + ", null)");
            tempelKeTermux(cmd);
        }
    }

    private void jalankanDiTermux(String cmd) {
        if (cmd == null || cmd.trim().isEmpty()) return;
        if (!termuxTerpasang()) {
            panggilJS("tambahPesanBot(" + q("Aplikasi Termux tidak ditemukan di perangkat ini.") + ", null)");
            return;
        }
        if (!punyaIzinTermux()) {
            pendingCmd = cmd;
            panggilJS("tambahPesanBot(" + q("Izinkan akses 'Run commands in Termux' pada dialog yang muncul.") + ", null)");
            requestPermissions(new String[]{PERM_TERMUX}, REQ_TERMUX);
            return;
        }
        if (!prefs.getBoolean("termux_siap", false)) {
            prefs.edit().putBoolean("termux_siap", true).apply();
            panggilJS("tambahPesanBot(" + q("Setup pertama: Termux akan terbuka, perintah ditempel otomatis. Tekan ENTER sekali. Setelah ini semua perintah jalan langsung.") + ", null)");
            tempelKeTermux(BOOTSTRAP + "\n" + cmd);
            return;
        }
        if (!runCommand(cmd)) {
            panggilJS("tambahPesanBot(" + q("RUN_COMMAND gagal, memakai mode salin/tempel.") + ", null)");
            tempelKeTermux(cmd);
        } else {
            panggilJS("tambahPesanBot(" + q("Menjalankan di Termux...") + ", null)");
        }
    }

    private boolean runCommand(String cmd) {
        try {
            int nomor = ++nomorCmd;
            cmdMap.put(nomor, cmd);
            Intent hasil = new Intent(ACT_HASIL);
            hasil.setPackage(getPackageName());
            hasil.putExtra("nomor", nomor);
            int fl = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 31) fl |= PendingIntent.FLAG_MUTABLE;
            PendingIntent pi = PendingIntent.getBroadcast(this, nomor, hasil, fl);

            Intent i = new Intent("com.termux.RUN_COMMAND");
            i.setClassName("com.termux", "com.termux.app.RunCommandService");
            i.putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash");
            i.putExtra("com.termux.RUN_COMMAND_ARGUMENTS", new String[]{"-c", cmd});
            i.putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/com.termux/files/home/BlokWeb");
            i.putExtra("com.termux.RUN_COMMAND_BACKGROUND", true);
            i.putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", pi);
            startService(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void tempelKeTermux(String teks) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("BlokWeb CMD", teks));
            }
            prefs.edit()
                    .putBoolean("auto_paste_termux", true)
                    .putLong("auto_paste_waktu", System.currentTimeMillis())
                    .apply();
            Intent launch = getPackageManager().getLaunchIntentForPackage("com.termux");
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(launch);
            } else {
                prefs.edit().putBoolean("auto_paste_termux", false).apply();
                panggilJS("tambahPesanBot(" + q("Aplikasi Termux tidak ditemukan.") + ", null)");
            }
        } catch (Exception e) {
            prefs.edit().putBoolean("auto_paste_termux", false).apply();
            panggilJS("tambahPesanBot(" + q("Gagal membuka Termux: " + e.getMessage()) + ", null)");
        }
    }

    @Override
    protected void onDestroy() {
        try { unregisterReceiver(hasilReceiver); } catch (Exception e) {}
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
