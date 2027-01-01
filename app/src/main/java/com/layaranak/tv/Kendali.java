package com.layaranak.tv;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * HP orang tua yang boleh mengontrol TV ini, lewat Wi-Fi rumah tanpa server lain.
 * Kunci sambungan berpindah lewat kamera (kode QR), tidak pernah lewat jaringan. PIN juga tidak pernah dikirim:
 * HP hanya mengirim buktinya. Setiap perintah ditandatangani dan bernomor, jadi tidak bisa dipalsukan atau diputar ulang.
 */
public class Kendali {
    static final int MAKS = 4;
    /** Kode QR sekali pakai, berlaku 2 menit. Tantangan PIN 1 menit. Terkunci lagi setelah 2 menit tidak disentuh. */
    static final long KODE = 120000L, TANTANG = 60000L, DIAM = 120000L;

    private static class Sesi { String kunci, tantang; long nomor, tantangKapan, sentuh; }

    private final Core.Store s;
    private final Core.Clock c;
    private final Core core;
    private final Map<String, Sesi> sesi = new HashMap<String, Sesi>();
    private final SecureRandom acak = new SecureRandom();
    private String kode;
    private long kodeKapan;

    public Kendali(Core.Store s, Core.Clock c, Core core) { this.s = s; this.c = c; this.core = core; }

    static String hex(byte[] b) { StringBuilder r = new StringBuilder(); for (byte x : b) r.append(String.format("%02x", x & 255)); return r.toString(); }

    public static String mac(String kunci, String isi) {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(kunci.getBytes("UTF-8"), "HmacSHA256"));
            return hex(m.doFinal(isi.getBytes("UTF-8")));
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    static boolean sama(String a, String b) { return a != null && b != null && MessageDigest.isEqual(a.getBytes(), b.getBytes()); }

    private String baru(int n) { byte[] b = new byte[n]; acak.nextBytes(b); return hex(b); }

    // ---- HP yang tersambung ----
    private JSONArray semua() { try { return new JSONArray(s.get("hpk") == null ? "[]" : s.get("hpk")); } catch (JSONException e) { return new JSONArray(); } }

    private JSONObject cari(String id) {
        JSONArray a = semua();
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optString("id").equals(id)) return a.optJSONObject(i);
        return null;
    }

    public synchronized int jumlah() { return semua().length(); }

    /** [{id, nama, kapan, ini, aktif}] tanpa kuncinya. aktif = sedang terbuka dengan PIN. */
    public synchronized JSONArray daftar(String ini) throws JSONException {
        JSONArray a = semua(), r = new JSONArray();
        for (int i = 0; i < a.length(); i++) r.put(new JSONObject().put("id", a.getJSONObject(i).getString("id")).put("nama", a.getJSONObject(i).optString("nama")).put("kapan", a.getJSONObject(i).optLong("kapan")).put("ini", a.getJSONObject(i).getString("id").equals(ini)).put("aktif", terbuka(a.getJSONObject(i).getString("id"))));
        return r;
    }

    private boolean terbuka(String id) { Sesi x = sesi.get(id); return x != null && x.kunci != null && !lewat(x.sentuh, DIAM); }

    /** kecuali = HP yang tetap tersambung. Kosong berarti semua diputus. */
    public synchronized void putuskan(String kecuali) {
        JSONArray a = semua(), r = new JSONArray();
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optString("id").equals(kecuali)) r.put(a.optJSONObject(i)); else sesi.remove(a.optJSONObject(i).optString("id"));
        s.put("hpk", r.toString());
    }

    public synchronized void putus(String id) {
        JSONArray a = semua(), r = new JSONArray();
        for (int i = 0; i < a.length(); i++) if (!a.optJSONObject(i).optString("id").equals(id)) r.put(a.optJSONObject(i));
        s.put("hpk", r.toString());
        sesi.remove(id);
    }

    /** Kunci 128 bit untuk kode QR. Kode sebelumnya langsung tidak berlaku. */
    public synchronized String kodeBaru() { kode = baru(16); kodeKapan = c.now(); return kode; }
    public synchronized void tutupKode() { kode = null; }

    private boolean lewat(long kapan, long lama) { return c.now() - kapan > lama || c.now() < kapan; }

    /** HP membuktikan sudah memindai kode. Kunci HP dihitung di kedua sisi, tidak dikirim. */
    public synchronized boolean sambung(String id, String nama, String bukti) throws JSONException {
        if (kode == null || lewat(kodeKapan, KODE) || id == null || !id.matches("[0-9a-f]{16}")) return false;
        String k = mac(kode, "hp|" + id);
        if (!sama(mac(k, "sambung"), bukti)) return false;
        kode = null;
        JSONArray a = semua(), r = new JSONArray();
        // Paling banyak 4 HP. Yang paling lama tidak dipakai digantikan.
        int buang = -1;
        if (a.length() >= MAKS) for (int i = 0; i < a.length(); i++) if (buang < 0 || a.getJSONObject(i).optLong("kapan") < a.getJSONObject(buang).optLong("kapan")) buang = i;
        for (int i = 0; i < a.length(); i++) if (i != buang && !a.getJSONObject(i).getString("id").equals(id)) r.put(a.get(i)); else sesi.remove(a.getJSONObject(i).getString("id"));
        nama = nama == null ? "" : nama.replaceAll("[^\\w .-]", "").trim();
        r.put(new JSONObject().put("id", id).put("k", k).put("nama", nama.length() > 20 ? nama.substring(0, 20) : nama).put("kapan", c.now()));
        s.put("hpk", r.toString());
        return true;
    }

    // ---- PIN diminta setiap kali halamannya dibuka ----
    /** Angka acak untuk membuktikan PIN, atau null bila HP ini tidak tersambung. */
    public synchronized String tantang(String id) {
        if (id == null || cari(id) == null) return null;
        Sesi x = new Sesi();
        x.tantang = baru(16);
        x.tantangKapan = c.now();
        sesi.put(id, x);
        return x.tantang;
    }

    /** 1 = benar, 0 = salah, -1 = terkunci sementara, -2 = mulai lagi dari awal. */
    public synchronized int buka(String id, final String bukti) throws JSONException {
        final Sesi x = sesi.get(id);
        JSONObject h = id == null ? null : cari(id);
        if (h == null || x == null || x.tantang == null || lewat(x.tantangKapan, TANTANG)) return -2;
        final String k = h.getString("k"), r = x.tantang;
        x.tantang = null;
        if (core.lockedFor() > 0) return -1;
        if (!core.buktikan(new Core.Bukti() { public boolean cocok(String pin) { return sama(mac(k, "pin|" + r + "|" + pin), bukti); } })) return core.lockedFor() > 0 ? -1 : 0;
        x.kunci = mac(k, "sesi|" + r);
        x.nomor = 0;
        x.sentuh = c.now();
        JSONArray a = semua();
        for (int i = 0; i < a.length(); i++) if (a.getJSONObject(i).getString("id").equals(id)) a.getJSONObject(i).put("kapan", c.now());
        s.put("hpk", a.toString());
        return 1;
    }

    /** true bila perintah ini benar dari HP itu, belum pernah dikirim, dan sesinya masih terbuka. */
    public synchronized boolean sah(String id, String nomor, String isi, String bukti) {
        Sesi x = id == null ? null : sesi.get(id);
        if (x == null || x.kunci == null || nomor == null || !nomor.matches("\\d{1,15}") || cari(id) == null) return false;
        if (lewat(x.sentuh, DIAM)) { sesi.remove(id); return false; }
        long n = Long.parseLong(nomor);
        if (n <= x.nomor || !sama(mac(x.kunci, n + "|" + isi), bukti)) return false;
        x.nomor = n;
        return true;
    }

    /** Hanya sentuhan orang tua yang memperpanjang sesi, bukan pembaruan otomatis halamannya. */
    public synchronized void disentuh(String id) { Sesi x = sesi.get(id); if (x != null) x.sentuh = c.now(); }
    public synchronized void kunci(String id) { sesi.remove(id); }

    /** PIN baru dikirim tersandi, dan PIN lama hanya buktinya. HP lain diputus. Hasilnya sama seperti buka(). */
    public synchronized int gantiPin(String id, String nomor, final String lama, String sandi) {
        final Sesi x = sesi.get(id);
        if (x == null || x.kunci == null || sandi == null || !sandi.matches("[0-9a-f]{8}")) return -2;
        if (core.lockedFor() > 0) return -1;
        final String n = nomor;
        if (!core.buktikan(new Core.Bukti() { public boolean cocok(String pin) { return sama(mac(x.kunci, "lama|" + n + "|" + pin), lama); } })) return core.lockedFor() > 0 ? -1 : 0;
        String alir = mac(x.kunci, "baru|" + n);
        StringBuilder p = new StringBuilder();
        for (int i = 0; i < 4; i++) p.append((char) (Integer.parseInt(sandi.substring(i * 2, i * 2 + 2), 16) ^ Integer.parseInt(alir.substring(i * 2, i * 2 + 2), 16)));
        if (!core.pinBaru(p.toString())) return -2;
        putuskan(id);
        return 1;
    }
}
