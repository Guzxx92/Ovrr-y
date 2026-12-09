package com.blok.web;

import android.content.Context;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.*;
import java.util.regex.Pattern;

public class Config {
    final Map<String, List<String>> data = new HashMap<String, List<String>>();
    final Map<String, List<Pattern>> pola = new HashMap<String, List<Pattern>>();
    final Map<String, String> opsi = new HashMap<String, String>();

    Config(Context c) {
        try {
            BufferedReader r = new BufferedReader(
                new InputStreamReader(c.getAssets().open("config.txt"), "UTF-8"));
            String sec = "";
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                if (line.startsWith("[") && line.endsWith("]")) {
                    sec = line.substring(1, line.length() - 1).trim().toLowerCase();
                    continue;
                }
                if (sec.equals("opsi")) {
                    int i = line.indexOf('=');
                    if (i > 0) {
                        opsi.put(line.substring(0, i).trim().toLowerCase(),
                                 line.substring(i + 1).trim());
                    }
                    continue;
                }
                String v = line.toLowerCase();
                List<String> l = data.get(sec);
                if (l == null) { l = new ArrayList<String>(); data.put(sec, l); }
                l.add(v);
                List<Pattern> pl = pola.get(sec);
                if (pl == null) { pl = new ArrayList<Pattern>(); pola.put(sec, pl); }
                pl.add(Pattern.compile(
                    "(?<![\\p{L}\\p{N}])" + Pattern.quote(v) + "(?![\\p{L}\\p{N}])"));
            }
            r.close();
        } catch (Exception e) {
        }
    }

    List<String> list(String sec) {
        List<String> l = data.get(sec);
        return l == null ? new ArrayList<String>() : l;
    }

    Set<String> set(String sec) {
        return new HashSet<String>(list(sec));
    }

    boolean cocok(String sec, String teks) {
        List<Pattern> pl = pola.get(sec);
        if (pl == null) return false;
        for (Pattern p : pl) {
            if (p.matcher(teks).find()) return true;
        }
        return false;
    }

    // true jika teks yang diketik adalah awalan kata terlarang dengan panjang >= rasio
    boolean awalan(String sec, String teks, double rasio) {
        String q = teks.trim();
        if (q.isEmpty()) return false;
        String[] tok = q.split("\\s+");
        for (String k : list(sec)) {
            int min = Math.max(3, (int) Math.ceil(k.length() * rasio));
            for (int i = 0; i < tok.length; i++) {
                StringBuilder sb = new StringBuilder(tok[i]);
                for (int j = i + 1; j < tok.length; j++) sb.append(' ').append(tok[j]);
                String s = sb.toString();
                if (s.length() >= min && k.startsWith(s)) return true;
            }
        }
        return false;
    }

    boolean bool(String k, boolean d) {
        String v = opsi.get(k);
        return v == null ? d : v.equalsIgnoreCase("true");
    }

    double angka(String k, double d) {
        try {
            return Double.parseDouble(opsi.get(k));
        } catch (Exception e) {
            return d;
        }
    }
}
