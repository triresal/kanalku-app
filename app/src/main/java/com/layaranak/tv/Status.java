package com.layaranak.tv;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Kabar dari pembuat KanalKu, dibaca dari satu berkas publik: aplikasi aktif atau berhenti, versi terbaru,
 * versi minimal, pesan untuk orang tua, dan batas pencarian. Tidak ada data perangkat yang dikirim.
 * Versi 1.0 membaca status.txt, jadi keduanya bisa dihentikan sendiri-sendiri.
 */
public class Status {
    /** Dua jalur ke berkas yang sama, untuk berjaga bila salah satunya diblokir penyedia internet. */
    static final String[] SUMBER = {
        "https://raw.githubusercontent.com/triresal/kanalku-status/main/kabar.json",
        "https://api.github.com/repos/triresal/kanalku-status/contents/kabar.json"};
    static final Pattern APK = Pattern.compile("https://github\\.com/triresal/kanalku-app/releases/download/v[\\w.]{1,12}/KanalKu-[\\w.]{1,12}\\.apk");
    /** Berkas yang tidak terbaca padahal internet jalan masih ditoleransi selama ini. */
    static final long TOLERANSI = 3 * 86400000L;
    static final long NANTI = 3 * 86400000L;

    private final Core.Store s;
    private volatile boolean gagal;
    private JSONObject kabar;

    /** Salinan pribadi pembuat (assets/pribadi.txt ada di APK) tidak mengikuti sakelar. APK di GitHub tidak pernah memuatnya. */
    private final boolean pribadi;

    public Status(Core.Store s) { this(s, false); }
    public Status(Core.Store s, boolean pribadi) {
        this.s = s; this.pribadi = pribadi;
        kabar = urai(s.get("kbIsi"));
        if (kabar == null) kabar = new JSONObject();
    }

    private long num(String k) { try { return Long.parseLong(s.get(k)); } catch (NumberFormatException e) { return 0; } }

    /** Isi berkas, atau null bila bukan kabar yang dikenal. */
    public static JSONObject urai(String t) {
        if (t == null || t.length() > 30000) return null;
        try {
            JSONObject o = new JSONObject(t.replace("\uFEFF", "").trim());
            String k = o.optString("status");
            return k.equals("aktif") || k.equals("berhenti") ? o : null;
        } catch (JSONException e) { return null; }
    }

    private static String potong(String t, int n) {
        t = t.trim().replaceAll("\\s+", " ");
        return t.length() > n ? t.substring(0, n) : t;
    }

    /** Perangkat pembuat yang sudah dikecualikan sejak sebelum versi publik. Tidak ada cara menambah perangkat lain. */
    private boolean pemilik() { return pribadi || "1".equals(s.get("pemilik")); }

    private boolean dihentikan() { return "berhenti".equals(kabar.optString("status")); }

    public synchronized boolean berhenti(long now) {
        if (pemilik()) return false;
        if (dihentikan()) return true;
        long sejak = num("kbGagal");
        return sejak > 0 && num("kbKali") >= 6 && now - sejak >= TOLERANSI;
    }

    public synchronized String pesan() { return dihentikan() ? potong(kabar.optString("pesan"), 140) : ""; }

    private void simpan(String t, JSONObject o, long now) {
        kabar = o;
        s.put("kbIsi", t);
        s.put("kbGagal", "0");
        s.put("kbKali", "0");
        s.put("kbKapan", String.valueOf(now));
        gagal = false;
    }

    /** Isi berkas yang dibaca lewat WebView, dipakai bila jalur biasa gagal. */
    public synchronized String teks(String t, long now) {
        JSONObject o = urai(t);
        if (o == null) return "";
        simpan(t, o, now);
        return "ok";
    }

    /** Membaca kabar terbaru, lalu menyimpannya. Tanpa internet, keadaan terakhir tetap berlaku. */
    public void cek(long now) {
        String t = null;
        JSONObject o = null;
        for (int i = 0; i < SUMBER.length && o == null; i++)
            try { t = ambil(SUMBER[i]); o = urai(t); } catch (IOException e) { /* coba jalur berikutnya */ }
        boolean net = o != null || internet();
        synchronized (this) {
            gagal = o == null;
            if (o != null) simpan(t, o, now);
            else if (net) {
                if (num("kbGagal") <= 0 || num("kbGagal") > now) s.put("kbGagal", String.valueOf(now));
                s.put("kbKali", String.valueOf(num("kbKali") + 1));
            }
        }
    }

    // ---- Versi baru ----
    /** Angka tetap 0-99 per perangkat, supaya versi baru bisa ditawarkan bertahap. Tidak pernah dikirim. */
    private int undian() {
        String v = s.get("undian");
        if (v == null) { v = String.valueOf((int) (Math.random() * 100)); s.put("undian", v); }
        return (int) num("undian");
    }

    /** Orang tua membuka Update: versi baru langsung ditawarkan, tidak menunggu giliran bertahap. */
    private volatile boolean diminta;
    public void minta() { diminta = true; }

    /** Versi yang ditawarkan untuk aplikasi berkode ini, atau null. */
    public synchronized JSONObject baru(int kode) {
        JSONObject t = kabar.optJSONObject("terbaru"), m = kabar.optJSONObject("minimal");
        if (pribadi || t == null || t.optInt("kode") <= kode || !APK.matcher(t.optString("apk")).matches()
            || !t.optString("sha256").matches("[0-9a-f]{64}")) return null;
        boolean tua = m != null && kode < m.optInt("kode");
        int persen = t.optInt("persen", 100);
        return tua || (diminta ? persen > 0 : undian() < persen) ? t : null;
    }

    public synchronized boolean wajib(int kode, String hari) {
        JSONObject m = kabar.optJSONObject("minimal");
        return m != null && kode < m.optInt("kode") && hari.compareTo(m.optString("mulai")) >= 0 && !pemilik() && baru(kode) != null;
    }

    public synchronized void nanti(int kode, long now) { s.put("nanti", kode + " " + now); }

    private boolean ditunda(JSONObject b, long now) {
        String[] v = String.valueOf(s.get("nanti")).split(" ");
        return v.length == 2 && v[0].equals(b.optString("kode")) && now - Long.parseLong(v[1]) < NANTI;
    }

    // ---- Pesan untuk orang tua: 8 terakhir yang masih berlaku, 2 per halaman ----
    private boolean dibaca(String id) { return (" " + s.get("kbBaca") + " ").contains(" " + id + " "); }

    /** Pesan yang dibawa aplikasi (assets/pesan.json), tampil sesudah pesan dari GitHub. */
    private JSONArray bawaan = new JSONArray();
    public synchronized void bawaan(JSONArray a) { bawaan = a; }
    /** Pesan khusus 1.1, tidak ditampilkan lagi di versi ini. */
    private static final java.util.List<String> LAMA = java.util.Arrays.asList("m261229130417", "m261229130401", "m261229130348");

    public synchronized JSONArray pesanan(String hari) throws JSONException {
        JSONArray k = kabar.optJSONArray("kabar"), a = new JSONArray(), r = new JSONArray();
        for (int i = 0; k != null && i < k.length(); i++) if (k.optJSONObject(i) != null && !LAMA.contains(k.optJSONObject(i).optString("id"))) a.put(k.get(i));
        for (int i = 0; i < bawaan.length(); i++) a.put(bawaan.get(i));
        for (int i = 0; i < a.length() && r.length() < 8; i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null || !x.optString("id").matches("[\\w-]{1,24}") || x.optString("judul").trim().isEmpty()) continue;
            if (!x.optString("sampai").isEmpty() && hari.compareTo(x.optString("sampai")) > 0) continue;
            r.put(new JSONObject().put("id", x.getString("id")).put("judul", potong(x.getString("judul"), 40)).put("isi", potong(x.optString("isi"), 160))
                .put("tgl", potong(x.optString("tgl"), 10)).put("penting", "penting".equals(x.optString("jenis"))).put("baru", !dibaca(x.getString("id"))));
        }
        return r;
    }

    /** id kosong = semua yang sedang tampil. */
    public synchronized void baca(String id, String hari) throws JSONException {
        JSONArray a = pesanan(hari);
        String v = s.get("kbBaca") == null ? "" : s.get("kbBaca");
        for (int i = 0; i < a.length(); i++) {
            String x = a.getJSONObject(i).getString("id");
            if ((id.isEmpty() || id.equals(x)) && !dibaca(x)) v = (v + " " + x).trim();
        }
        String[] l = v.split(" ");
        StringBuilder b = new StringBuilder();
        for (int i = Math.max(0, l.length - 40); i < l.length; i++) b.append(b.length() == 0 ? "" : " ").append(l[i]);
        s.put("kbBaca", b.toString());
    }

    // ---- Batas harian per perangkat: {"kanal":60,"lain":60,"jam":24}. Bagian yang tidak ditulis memakai angka bawaan. ----
    private int angka(String k, int bawaan, int min, int max) { JSONObject c = kabar.optJSONObject("jatah"); return c == null ? bawaan : Math.max(min, Math.min(max, c.optInt(k, bawaan))); }
    /** Kanal yang bisa dibuka sehari. */
    public synchronized int batasBuka() { return angka("kanal", 60, 10, 300); }
    /** Permintaan lain sehari: video lama dan pencarian. */
    public synchronized int batasLain() { return angka("lain", 60, 10, 300); }
    /** Berapa jam daftar video disimpan sebelum diambil lagi. */
    public synchronized int jamSimpan() { return angka("jam", 24, 6, 168); }

    // ---- Blokir, sakelar, dan kanal pilihan, semuanya dari kabar.json ----
    /** {"blokir":{"kanal":["UC..."],"video":["..."]}}: paling banyak 100 kanal dan 500 video. Kanal ditulis sebagai UU... */
    public synchronized java.util.Set<String> larang() {
        java.util.Set<String> r = new java.util.HashSet<String>();
        JSONObject b = kabar.optJSONObject("blokir");
        JSONArray k = b == null ? null : b.optJSONArray("kanal"), v = b == null ? null : b.optJSONArray("video");
        for (int i = 0; k != null && i < k.length() && i < 100; i++) if (k.optString(i).matches("UC[\\w-]{22}")) r.add("UU" + k.optString(i).substring(2));
        for (int i = 0; v != null && i < v.length() && i < 500; i++) if (v.optString(i).matches("[\\w-]{11}")) r.add(v.optString(i));
        return r;
    }

    public synchronized JSONArray videoLarang() {
        JSONArray r = new JSONArray();
        for (String x : larang()) if (x.length() == 11) r.put(x);
        return r;
    }

    /** {"fitur":{"hp":false}} mematikan satu bagian saja. Yang tidak ditulis tetap hidup. */
    public synchronized boolean fitur(String k) { JSONObject f = kabar.optJSONObject("fitur"); return f == null || f.optBoolean(k, true); }

    /** {"pilihan":[{"id":"UC...","nama":"...","sampai":"2027-02-28","list":"PL..."}]}: paling banyak 6, tanpa sampai berarti terus tampil. */
    public synchronized JSONArray pilihan(String hari) throws JSONException {
        JSONArray a = fitur("pilihan") ? kabar.optJSONArray("pilihan") : null, r = new JSONArray();
        for (int i = 0; a != null && i < a.length() && r.length() < 6; i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null || !x.optString("id").matches("UC[\\w-]{22}") || potong(x.optString("nama"), 40).isEmpty()) continue;
            if (!x.optString("sampai").isEmpty() && hari.compareTo(x.optString("sampai")) > 0) continue;
            String uu = "UU" + x.getString("id").substring(2), l = x.optString("list");
            r.put(new JSONObject().put("id", l.matches("PL[\\w-]{10,60}") ? l : uu).put("ikon", uu).put("title", potong(x.getString("nama"), 40)));
        }
        return r;
    }

    // ---- Pencarian luas ----
    public synchronized boolean luas() { JSONObject c = kabar.optJSONObject("cari"); return c == null || c.optBoolean("luas", true); }
    public synchronized int batasLuas() { JSONObject c = kabar.optJSONObject("cari"); return c == null ? 3 : Math.max(0, Math.min(20, c.optInt("batas", 3))); }

    public synchronized JSONObject isi(long now, int kode, String hari) throws JSONException {
        JSONObject o = new JSONObject().put("stop", berhenti(now)).put("pesan", pesan())
            .put("gagal", gagal).put("isi", kabar.optString("status")).put("kapan", num("kbKapan"))
            .put("sumber", new JSONArray(java.util.Arrays.asList(SUMBER))).put("kabar", pesanan(hari)).put("wajib", wajib(kode, hari))
            .put("threads", kabar.optString("threads").matches("https://www\\.threads\\.(com|net)/@[\\w.]{1,16}") ? kabar.optString("threads") : "");
        JSONObject b = baru(kode), m = kabar.optJSONObject("minimal");
        if (b != null) {
            JSONArray l = b.optJSONArray("isi"), r = new JSONArray();
            for (int i = 0; l != null && i < l.length() && r.length() < 3; i++) r.put(potong(l.optString(i), 48));
            o.put("baru", new JSONObject().put("kode", b.optInt("kode")).put("nama", potong(b.optString("nama"), 8)).put("isi", r).put("ditunda", ditunda(b, now))
                .put("sebelum", m != null && kode < m.optInt("kode") ? m.optString("mulai") : ""));
        }
        return o;
    }

    protected String ambil(String u) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(u + "?t=" + System.currentTimeMillis() / 60000).openConnection();
        try {
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setUseCaches(false);
            c.setRequestProperty("User-Agent", "KanalKu");
            c.setRequestProperty("Accept", "application/vnd.github.raw, text/plain");
            if (c.getResponseCode() != 200) throw new IOException("kode " + c.getResponseCode());
            InputStream in = c.getInputStream();
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while (o.size() < 65536 && (n = in.read(b)) > 0) o.write(b, 0, n);
            return o.toString("UTF-8");
        } finally { c.disconnect(); }
    }

    protected boolean internet() {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL("https://www.youtube.com/generate_204").openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            return c.getResponseCode() == 204;
        } catch (IOException e) { return false; } finally { if (c != null) c.disconnect(); }
    }
}
