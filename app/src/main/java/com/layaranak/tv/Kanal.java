package com.layaranak.tv;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Daftar kanal anak yang resmi, supaya pencarian tidak memakai jatah YouTube. Isinya hanya ID dan nama yang ditulis sendiri.
 * Salinan di aplikasi dipakai sampai daftar yang lebih baru terbaca dari GitHub.
 */
public class Kanal {
    static final String SUMBER = "https://raw.githubusercontent.com/triresal/kanalku-app/main/app/src/main/assets/kanal.json";
    /** Satu kanal: id berawalan UU, nama, dan kata lain untuk mencarinya. */
    public static class Isi { String id, nama, kata; int urut, nilai, anak; boolean belum; }

    public static String nama(Isi k) { return k.nama; }
    public static int jumlah(String t) { return urai(t).size(); }

    private final Core.Store s;
    private List<Isi> isi;
    private List<String[]> awal;

    public Kanal(Core.Store s, String bawaan) {
        this.s = s;
        List<Isi> a = urai(bawaan), b = urai(s.get("kanalDb"));
        boolean baru = b.size() > 0 && versi(s.get("kanalDb")) >= versi(bawaan);
        isi = baru ? b : a;
        awal = susunan(baru ? s.get("kanalDb") : bawaan, isi);
    }

    private static int versi(String t) { try { return new JSONObject(t).optInt("versi"); } catch (Exception e) { return 0; } }

    /** 30 kanal untuk pemasangan baru: {"awal":["UC...", ...]}. Kosong bila tidak ditulis atau terlalu sedikit. */
    static List<String[]> susunan(String t, List<Isi> isi) {
        List<String[]> r = new ArrayList<String[]>();
        try {
            JSONArray a = new JSONObject(t).getJSONArray("awal");
            java.util.Set<String> ada = new java.util.HashSet<String>();
            for (int i = 0; i < a.length() && r.size() < 48; i++)
                for (Isi k : isi) if (a.getString(i).equals("UC" + k.id.substring(2)) && ada.add(k.id)) r.add(new String[]{k.id, k.nama});
        } catch (Exception e) { r.clear(); }
        if (r.size() < 6) r.clear();
        return r;
    }

    public synchronized List<String[]> awal() { return awal; }

    public synchronized boolean ada(String id) { for (Isi k : isi) if (k.id.equals(id)) return true; return false; }

    public synchronized List<String> ids() { List<String> r = new ArrayList<String>(); for (Isi k : isi) r.add(k.id); return r; }

    /** Semua kanal pilihan untuk layar Tambah kanal: [{id, title, kata, cek}]. */
    public synchronized JSONArray semua() throws JSONException {
        JSONArray r = new JSONArray();
        for (Isi k : isi) if (!k.belum) r.put(new JSONObject().put("id", k.id).put("title", k.nama).put("kata", k.kata).put("cek", k.anak == 2));
        return r;
    }

    /** 1 = sudah diperiksa dan untuk anak, 2 = perlu dicek orang tua, 0 = belum dikenal. */
    public synchronized int anak(String id) {
        for (Isi k : isi) if (k.id.equals(id)) return k.anak;
        return 0;
    }

    /** {"versi":1,"kanal":[["UC...","Nama","kata lain",0,1], ...]}. Angka pertama: 1 = belum dipastikan resmi.
        Angka kedua: 1 = untuk anak, 2 = perlu dicek orang tua. Keduanya boleh tidak ditulis. */
    static List<Isi> urai(String t) {
        List<Isi> r = new ArrayList<Isi>();
        if (t == null || t.length() > 60000) return r;
        try {
            JSONArray a = new JSONObject(t).getJSONArray("kanal");
            for (int i = 0; i < a.length() && r.size() < 500; i++) {
                JSONArray x = a.getJSONArray(i);
                if (!x.getString(0).matches("UC[\\w-]{22}") || x.getString(1).trim().isEmpty()) continue;
                Isi k = new Isi();
                k.id = "UU" + x.getString(0).substring(2);
                k.nama = x.getString(1).trim();
                k.kata = polos(k.nama + " " + x.optString(2));
                k.urut = i;
                k.belum = x.optInt(3) == 1;
                k.anak = x.optInt(4);
                r.add(k);
            }
        } catch (JSONException e) { r.clear(); }
        return r;
    }

    /** Paling sering 6 jam sekali, dari GitHub, supaya kanal yang baru ditambahkan bisa dicari tanpa rilis baru. Berkas yang rusak diabaikan. */
    public void segarkan(long now, Status st) {
        String k = s.get("kanalKapan");
        if (k != null && now - Long.parseLong(k) < 6 * 3600000L && now >= Long.parseLong(k)) return;
        try {
            String t = st.ambil(SUMBER);
            List<Isi> b = urai(t);
            s.put("kanalKapan", String.valueOf(now));
            if (b.size() < 20) return;
            s.put("kanalDb", t);
            synchronized (this) { isi = b; awal = susunan(t, b); }
        } catch (IOException e) { /* coba lagi pada pengecekan berikutnya */ }
    }

    static String polos(String t) {
        t = java.text.Normalizer.normalize(t.toLowerCase(java.util.Locale.US), java.text.Normalizer.Form.NFD);
        return t.replaceAll("\\p{M}", "").replaceAll("[^a-z0-9]+", " ").trim();
    }

    /** Beda paling banyak satu huruf: kurang, lebih, tertukar, atau salah ketik. */
    static boolean mirip(String a, String b) {
        int n = a.length(), m = b.length(), i = 0;
        if (Math.abs(n - m) > 1) return false;
        while (i < n && i < m && a.charAt(i) == b.charAt(i)) i++;
        if (i == n && i == m) return true;
        if (n == m) return a.substring(i + 1).equals(b.substring(i + 1))
            || i + 1 < n && a.charAt(i) == b.charAt(i + 1) && a.charAt(i + 1) == b.charAt(i) && a.substring(i + 2).equals(b.substring(i + 2));
        return n > m ? a.substring(i + 1).equals(b.substring(i)) : a.substring(i).equals(b.substring(i + 1));
    }

    /** Kanal yang cocok, paling mirip dulu, paling banyak 6. */
    public synchronized List<Isi> cari(String q) {
        q = polos(q);
        String rapat = q.replace(" ", "");
        List<Isi> r = new ArrayList<Isi>();
        if (rapat.length() < 2) return r;
        for (Isi k : isi) {
            String nama = polos(k.nama), semua = k.kata.replace(" ", "");
            int nilai = 0;
            if (nama.equals(q) || nama.replace(" ", "").equals(rapat)) nilai = 9;
            else if ((" " + k.kata + " ").contains(" " + q + " ")) nilai = 8;
            else if (nama.startsWith(q)) nilai = 7;
            else if (rapat.length() > 3 && semua.contains(rapat)) nilai = 6;
            else {
                nilai = 5;
                for (String t : q.split(" ")) {
                    int c = 0;
                    for (String w : k.kata.split(" ")) c = Math.max(c, w.startsWith(t) ? 2 : t.length() > 3 && mirip(t, w) ? 1 : 0);
                    nilai = c == 0 ? 0 : Math.min(nilai, 3 + c);
                    if (c == 0) break;
                }
            }
            if (nilai == 0) continue;
            // Kanal resmi didahulukan. Yang belum dipastikan hanya naik bila namanya diketik persis.
            k.nilai = k.belum && nilai < 9 ? 1 : nilai;
            r.add(k);
        }
        Collections.sort(r, new Comparator<Isi>() { public int compare(Isi a, Isi b) { return a.nilai != b.nilai ? b.nilai - a.nilai : a.urut - b.urut; } });
        return r.size() > 6 ? new ArrayList<Isi>(r.subList(0, 6)) : r;
    }
}
