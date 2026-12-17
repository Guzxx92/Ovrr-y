package com.blok.web;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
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

    private LinearLayout chatContainer;
    private ScrollView scrollView;
    private EditText inputPesan;
    private TextView statusSub;
    private SharedPreferences prefs;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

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
        bangunUI();
        perbaruiStatusHeader();

        boolean punyaKey = !prefs.getString("gemini_key", "").isEmpty();
        tambahPesanBot("BlokWeb AI Assistant siap.\n"
                + "• Pemblokiran: " + (isSedangJeda() ? "SEDANG DIJEDA" : "AKTIF penuh") + "\n"
                + "• Gemini API: " + (punyaKey ? "Terhubung" : "Belum diatur (ketik: /key API_KEY_KAMU)") + "\n\n"
                + "Kamu bisa meminta bantuan untuk mengedit config.txt, push git di Termux, atau mengatur jeda sementara.", null);
    }

    private void bangunUI() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#121212"));

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setBackgroundColor(Color.parseColor("#1E1E1E"));
        header.setPadding(dp(16), dp(14), dp(16), dp(14));

        TextView title = new TextView(this);
        title.setText("BlokWeb AI + Termux");
        title.setTextColor(Color.WHITE);
        title.setTextSize(18);

        statusSub = new TextView(this);
        statusSub.setTextColor(Color.parseColor("#4CAF50"));
        statusSub.setTextSize(12);

        header.addView(title);
        header.addView(statusSub);
        root.addView(header);

        // Area daftar chat
        scrollView = new ScrollView(this);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f);
        scrollView.setLayoutParams(scrollParams);

        chatContainer = new LinearLayout(this);
        chatContainer.setOrientation(LinearLayout.VERTICAL);
        chatContainer.setPadding(dp(12), dp(12), dp(12), dp(12));
        scrollView.addView(chatContainer);
        root.addView(scrollView);

        // Tombol cepat (Quick Replies)
        HorizontalScrollView quickScroll = new HorizontalScrollView(this);
        quickScroll.setHorizontalScrollBarEnabled(false);
        quickScroll.setPadding(dp(10), dp(4), dp(10), dp(4));

        LinearLayout quickRow = new LinearLayout(this);
        quickRow.setOrientation(LinearLayout.HORIZONTAL);
        quickRow.addView(buatChip("Status", "status"));
        quickRow.addView(buatChip("Aktifkan Blokir", "aktifkan"));
        quickRow.addView(buatChip("Git Status & Log", "Cek git status dan 3 log terakhir di repo BlokWeb"));
        quickRow.addView(buatChip("Push ke GitHub", "Jalankan git add, commit update, dan git push di folder BlokWeb"));
        quickScroll.addView(quickRow);
        root.addView(quickScroll);

        // Bar input bawah
        LinearLayout inputBar = new LinearLayout(this);
        inputBar.setOrientation(LinearLayout.HORIZONTAL);
        inputBar.setBackgroundColor(Color.parseColor("#1E1E1E"));
        inputBar.setPadding(dp(10), dp(8), dp(10), dp(8));
        inputBar.setGravity(Gravity.CENTER_VERTICAL);

        inputPesan = new EditText(this);
        inputPesan.setHint("Perintah AI atau /key ...");
        inputPesan.setHintTextColor(Color.parseColor("#888888"));
        inputPesan.setTextColor(Color.WHITE);
        inputPesan.setTextSize(14);
        inputPesan.setBackground(buatKotak(Color.parseColor("#2C2C2C"), dp(20)));
        inputPesan.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams etParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
        etParams.setMargins(0, 0, dp(8), 0);
        inputPesan.setLayoutParams(etParams);

        Button btnKirim = new Button(this);
        btnKirim.setText("Kirim");
        btnKirim.setTextColor(Color.WHITE);
        btnKirim.setBackground(buatKotak(Color.parseColor("#2962FF"), dp(20)));
        btnKirim.setPadding(dp(16), dp(8), dp(16), dp(8));
        btnKirim.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String teks = inputPesan.getText().toString().trim();
                if (!teks.isEmpty()) {
                    inputPesan.setText("");
                    prosesInputUser(teks);
                }
            }
        });

        inputBar.addView(inputPesan);
        inputBar.addView(btnKirim);
        root.addView(inputBar);

        setContentView(root);
    }

    private View buatChip(String label, final String perintah) {
        TextView chip = new TextView(this);
        chip.setText(label);
        chip.setTextColor(Color.parseColor("#E0E0E0"));
        chip.setTextSize(12);
        chip.setBackground(buatKotak(Color.parseColor("#2A2A2A"), dp(16)));
        chip.setPadding(dp(12), dp(6), dp(12), dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, dp(8), 0);
        chip.setLayoutParams(lp);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prosesInputUser(perintah);
            }
        });
        return chip;
    }

    private void prosesInputUser(String teks) {
        String cmd = teks.toLowerCase(Locale.ROOT).trim();

        if (cmd.startsWith("/key ")) {
            String key = teks.substring(5).trim();
            prefs.edit().putString("gemini_key", key).apply();
            tambahPesanUser("/key ********");
            tambahPesanBot("API Key Gemini berhasil disimpan. Sekarang kamu bisa memberi perintah bahasa alami untuk Termux.", null);
            return;
        }

        tambahPesanUser(teks);

        if (cmd.equals("aktifkan") || cmd.equals("on") || cmd.equals("nyalakan")) {
            prefs.edit().putLong("jeda_sampai", 0L).apply();
            perbaruiStatusHeader();
            tambahPesanBot("Pemblokiran telah DIAKTIFKAN kembali sepenuhnya.", null);
            return;
        }

        if (cmd.equals("status")) {
            perbaruiStatusHeader();
            if (isSedangJeda()) {
                long sisaDetik = (prefs.getLong("jeda_sampai", 0L) - System.currentTimeMillis()) / 1000;
                String alasan = prefs.getString("jeda_alasan", "-");
                tambahPesanBot("Status: DIJEDA\nAlasan: " + alasan
                        + "\nSisa waktu: " + (sisaDetik / 60) + " menit " + (sisaDetik % 60) + " detik.", null);
            } else {
                String terakhir = prefs.getString("jeda_alasan", "Belum ada riwayat jeda");
                tambahPesanBot("Status: AKTIF\nCatatan jeda terakhir: " + terakhir, null);
            }
            return;
        }

        if (cmd.startsWith("jeda")) {
            String alasan = teks.length() > 4 ? teks.substring(4).trim() : "";
            if (alasan.length() < 6) {
                tambahPesanBot("Permintaan jeda ditolak. Tuliskan alasan yang jelas (minimal 6 karakter) setelah kata 'jeda'.", null);
                return;
            }
            long sampai = System.currentTimeMillis() + (10 * 60 * 1000L);
            String waktuStr = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(sampai));
            prefs.edit().putLong("jeda_sampai", sampai).putString("jeda_alasan", alasan).apply();
            perbaruiStatusHeader();
            tambahPesanBot("Izin jeda disetujui selama 10 menit (hingga pukul " + waktuStr + ").\nAlasan: \"" + alasan + "\"", null);
            return;
        }

        String apiKey = prefs.getString("gemini_key", "");
        if (apiKey.isEmpty()) {
            tambahPesanBot("API Key Gemini belum diatur. Ketik:\n/key API_KEY_KAMU\n\nAtau gunakan perintah lokal: status, aktifkan, jeda [alasan]", null);
            return;
        }

        kirimKeGemini(apiKey, teks);
    }

    private void kirimKeGemini(final String apiKey, final String promptUser) {
        final TextView loadingView = tambahPesanBot("Sedang berpikir...", null);

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=" + apiKey;
                    URL url = new URL(endpoint);
                    HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("POST");
                    conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(20000);
                    conn.setDoOutput(true);

                    String systemInstruction =
                            "Kamu adalah asisten teknis untuk proyek Android 'BlokWeb' yang dikelola lewat Termux di HP Android (tanpa PC). "
                            + "Direktori proyek: ~/BlokWeb. File konfigurasi: ~/BlokWeb/app/src/main/assets/config.txt. "
                            + "Bagian di config.txt meliputi [opsi], [domain], [app], [kata_store], [kata_proteksi], [app_nama], dll. "
                            + "Jawab dengan bahasa Indonesia yang ringkas dan jelas. "
                            + "Jika pengguna meminta melakukan aksi pada file, git, atau sistem di Termux, sertakan perintah shell bash yang siap dijalankan "
                            + "di dalam tag [CMD]perintah_bash_disini[/CMD]. Pastikan perintah aman, non-interaktif, dan berjalan di ~/BlokWeb.";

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

                        final String finalPesan = pesanBersih.isEmpty() ? "Perintah Termux siap dijalankan:" : pesanBersih;
                        final String finalCmd = cmdEkstrak;

                        uiHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                chatContainer.removeView((View) loadingView.getParent());
                                tambahPesanBot(finalPesan, finalCmd);
                            }
                        });
                    } else {
                        final String err = "Gagal terhubung ke API (" + code + "): " + sb.toString();
                        uiHandler.post(new Runnable() {
                            @Override
                            public void run() {
                                loadingView.setText(err);
                            }
                        });
                    }
                } catch (final Exception e) {
                    uiHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            loadingView.setText("Error jaringan: " + e.getMessage());
                        }
                    });
                }
            }
        }).start();
    }

    private void jalankanDiTermux(String perintahBash) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("BlokWeb CMD", perintahBash));
            }

            prefs.edit()
                    .putBoolean("auto_paste_termux", true)
                    .putLong("auto_paste_waktu", System.currentTimeMillis())
                    .apply();

            Intent launch = getPackageManager().getLaunchIntentForPackage("com.termux");
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(launch);
                tambahPesanBot("Perintah disalin & membuka Termux untuk auto-paste...", null);
            } else {
                prefs.edit().putBoolean("auto_paste_termux", false).apply();
                tambahPesanBot("Aplikasi Termux tidak ditemukan di perangkat ini.", null);
            }
        } catch (Exception e) {
            prefs.edit().putBoolean("auto_paste_termux", false).apply();
            tambahPesanBot("Gagal membuka Termux: " + e.getMessage(), null);
        }
    }

    private boolean isSedangJeda() {
        return System.currentTimeMillis() < prefs.getLong("jeda_sampai", 0L);
    }

    private void perbaruiStatusHeader() {
        if (isSedangJeda()) {
            statusSub.setText("● Mode Jeda Sementara");
            statusSub.setTextColor(Color.parseColor("#FFB300"));
        } else {
            statusSub.setText("● Proteksi Aktif");
            statusSub.setTextColor(Color.parseColor("#4CAF50"));
        }
    }

    private TextView tambahPesanBot(String teks, final String cmdTermux) {
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.VERTICAL);
        baris.setGravity(Gravity.START);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowParams.setMargins(0, dp(4), 0, dp(4));
        baris.setLayoutParams(rowParams);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(10), dp(14), dp(10));
        box.setBackground(buatKotak(Color.parseColor("#252525"), dp(16)));
        LinearLayout.LayoutParams boxParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        box.setLayoutParams(boxParams);

        TextView bubble = new TextView(this);
        bubble.setText(teks);
        bubble.setTextColor(Color.WHITE);
        bubble.setTextSize(14);
        bubble.setMaxWidth(dp(275));
        box.addView(bubble);

        if (cmdTermux != null && !cmdTermux.isEmpty()) {
            TextView codeView = new TextView(this);
            codeView.setText("$ " + cmdTermux);
            codeView.setTextColor(Color.parseColor("#80CBC4"));
            codeView.setTypeface(Typeface.MONOSPACE);
            codeView.setTextSize(12);
            codeView.setBackground(buatKotak(Color.parseColor("#161616"), dp(8)));
            codeView.setPadding(dp(10), dp(8), dp(10), dp(8));
            codeView.setMaxWidth(dp(265));
            LinearLayout.LayoutParams codeLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            codeLp.setMargins(0, dp(8), 0, dp(6));
            codeView.setLayoutParams(codeLp);
            box.addView(codeView);

            Button btnRun = new Button(this);
            btnRun.setText("▶ Jalankan di Termux");
            btnRun.setTextColor(Color.WHITE);
            btnRun.setTextSize(12);
            btnRun.setBackground(buatKotak(Color.parseColor("#00897B"), dp(10)));
            btnRun.setPadding(dp(12), dp(6), dp(12), dp(6));
            btnRun.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    jalankanDiTermux(cmdTermux);
                }
            });
            box.addView(btnRun);
        }

        baris.addView(box);
        chatContainer.addView(baris);
        scrollKeBawah();
        return bubble;
    }

    private void tambahPesanUser(String teks) {
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        baris.setGravity(Gravity.END);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowParams.setMargins(0, dp(4), 0, dp(4));
        baris.setLayoutParams(rowParams);

        TextView bubble = new TextView(this);
        bubble.setText(teks);
        bubble.setTextColor(Color.WHITE);
        bubble.setTextSize(14);
        bubble.setMaxWidth(dp(270));
        bubble.setPadding(dp(14), dp(10), dp(14), dp(10));
        bubble.setBackground(buatKotak(Color.parseColor("#2962FF"), dp(16)));

        baris.addView(bubble);
        chatContainer.addView(baris);
        scrollKeBawah();
    }

    private void scrollKeBawah() {
        scrollView.post(new Runnable() {
            @Override
            public void run() {
                scrollView.fullScroll(View.FOCUS_DOWN);
            }
        });
    }

    private GradientDrawable buatKotak(int warna, int radius) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(warna);
        gd.setCornerRadius(radius);
        return gd;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
