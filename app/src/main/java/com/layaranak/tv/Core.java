package com.layaranak.tv;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Semua aturan: PIN menu orang tua, daftar tontonan, batas waktu. Tidak bergantung pada Android. */
public class Core {
    public interface Store { String get(String key); void put(String key, String value); }
    public interface Clock { long now(); String day(); int menit(); }

    /** {lama, pengganti, nama}: kanal bawaan yang diganti. ARPO sempat menggantikan Dongeng Kita di draf 1.0. */
    private static final String[][] GANTI = {
        {"UUu0yQD7NFMyLu_-TmKa4Hqg", "UUoYh-X5duMgdW9-Y_EMtujg", "JunyTony"},
        {"UU0hukdG_9v876cFbk_bMNZA", "UUaMrqakJglh9VQItR50pQwA", "Dongeng Kita"},
    };

    /** Isi bawaan versi lama yang tidak dipakai lagi. */
    private static final java.util.Set<String> RETIRED = new java.util.HashSet<String>(java.util.Arrays.asList(
        GANTI[0][0], "UUmvt6nTpB0nOEtfZY1Jgp2g", "UUJbdY_Fwg5FCBexa6RkQ3vg", "UUNHOXLWFpOzW4_eqDWo7GjA",
        "PLgcy-23oZnOA4Z-bO4vQH02K0rGPF0TmJ", "eLBUZyz9t3g", "RpJtY7TIRyw",
        "AbRwjmfptbI", "Ah8na1jN_3g", "PLgcy-23oZnODTPj3J3m9q2oKbnBKXmlTq",
        "aqz-KE-bpKQ", "SkVqJ1SGeL0", "WhWc3b3KhnY"));

    private final Store s;
    private final Clock c;

    public Core(Store s, Clock c) {
        this.s = s; this.c = c;
        String ver = s.get("ver");
        // Pemasangan baru: 30 kanal bawaan belum tampil sampai orang tua memilihnya.
        if (ver == null && s.get("items") == null) { s.put("items", starter(true)); s.put("ver", "7"); s.put("kenal", "1.2"); }
        else if (!"3".equals(ver) && !"4".equals(ver) && !"5".equals(ver) && !"6".equals(ver) && !"7".equals(ver)) {
            JSONArray old = s.get("items") == null ? new JSONArray() : items();
            s.put("items", starter(false));
            try {
                // Tontonan yang ditambahkan orang tua di versi lama tetap dibawa; isi bawaan lama tidak.
                for (int i = 0; i < old.length(); i++) {
                    JSONObject o = old.getJSONObject(i);
                    if (!RETIRED.contains(o.getString("id")))
                        add(o.getString("type"), o.getString("id"), o.getString("title"), o.optString("thumb"));
                }
            } catch (JSONException e) { /* data lama rusak: pakai isi awal */ }
            s.put("ver", "4");
        } else if ("3".equals(ver)) {
            // Kanal bawaan yang dulu dihapus muncul lagi di "Atur kanal", tetapi tetap tersembunyi dari anak.
            try {
                JSONArray a = items();
                java.util.Set<String> ada = new java.util.HashSet<String>();
                for (int i = 0; i < a.length(); i++) ada.add(a.getJSONObject(i).getString("id"));
                for (String[] x : CHANNELS) if (!ada.contains("UU" + x[0])) a.put(bawaan(x, true));
                s.put("items", a.toString());
            } catch (JSONException e) { /* biarkan daftar lama */ }
            s.put("ver", "4");
        }
        ver = s.get("ver");
        if (!"7".equals(ver)) {
            ganti(GANTI[0][0], GANTI[0][1], GANTI[0][2]);
            if ("6".equals(ver)) ganti(GANTI[1][0], GANTI[1][1], GANTI[1][2]);
            s.put("ver", "7");
        }
    }

    private long num(String k, long d) {
        String v = s.get(k);
        try { return v == null ? d : Long.parseLong(v); } catch (NumberFormatException e) { return d; }
    }

    // ---- PIN, hanya untuk membuka menu orang tua. Kunci "pin3": PIN versi lama tidak berlaku lagi. ----
    public synchronized boolean hasPin() { return s.get("pin3") != null; }

    /** Hanya boleh saat belum ada PIN, atau bila PIN lama benar. */
    public synchronized boolean setPin(String old, String pin) {
        if (pin == null || !pin.matches("[0-9]{4}")) return false;
        if (hasPin() && !check(old)) return false;
        s.put("pin3", pin);
        return true;
    }

    /** Hanya dipanggil setelah PIN lama terbukti. */
    synchronized boolean pinBaru(String pin) { if (!pin.matches("[0-9]{4}")) return false; s.put("pin3", pin); return true; }
    /** Untuk membuka menu di TV dari HP yang sudah memasukkan PIN. */
    synchronized String pin() { return s.get("pin3"); }

    public synchronized long lockedFor() { return Math.max(0, (num("lockUntil", 0) - c.now() + 999) / 1000); }

    /** Pemeriksa PIN tanpa menerima PIN-nya, dipakai untuk bukti dari HP. */
    public interface Bukti { boolean cocok(String pin); }

    public synchronized boolean check(final String pin) { return buktikan(new Bukti() { public boolean cocok(String x) { return x.equals(pin); } }); }

    /** Lima kali salah = terkunci 60 detik. Hitungannya sama untuk TV dan HP. */
    public synchronized boolean buktikan(Bukti b) {
        if (!hasPin() || lockedFor() > 0) return false;
        if (b.cocok(s.get("pin3"))) { s.put("fails", "0"); return true; }
        long f = num("fails", 0) + 1;
        if (f >= 5) { s.put("lockUntil", String.valueOf(c.now() + 60000)); f = 0; }
        s.put("fails", String.valueOf(f));
        return false;
    }

    // ---- Batas waktu ----
    private void roll() {
        String d = c.day();
        if (!d.equals(s.get("day"))) { s.put("day", d); s.put("used", "0"); s.put("extra", "0"); }
    }

    public synchronized int limitMin() { return (int) num("limit", 60); }

    public synchronized void setLimit(int min) {
        s.put("limit", String.valueOf(Math.max(0, Math.min(600, min))));
    }

    /** Sisa detik hari ini; -1 = tanpa batas. */
    public synchronized long left() {
        roll();
        if (limitMin() == 0) return -1;
        return Math.max(0, limitMin() * 60L + num("extra", 0) - num("used", 0));
    }

    /** Seluruh jatah detik hari ini, untuk menggambar timer. */
    public synchronized long total() { roll(); return limitMin() * 60L + num("extra", 0); }

    public synchronized long tick(int sec) {
        roll();
        if (limitMin() > 0)
            s.put("used", String.valueOf(num("used", 0) + Math.max(0, Math.min(30, sec))));
        return left();
    }

    // ---- Jam tidur: 0 = mati, selain itu menit sejak tengah malam (18.00 sampai 23.45). Berlaku sampai pukul 5 pagi. ----
    /** Versi 1.0 menyimpannya sebagai jam (19, 20, 21). */
    public synchronized int bed() { int b = (int) num("bed", 0); return b < 24 ? b * 60 : b; }

    public synchronized void setBed(int menit) { s.put("bed", String.valueOf(menit >= 18 * 60 && menit < 24 * 60 ? menit : 0)); s.put("awake", "0"); }

    public synchronized boolean sleeping() {
        int b = bed(), m = c.menit();
        return b > 0 && (m >= b || m < 5 * 60) && c.now() >= num("awake", 0);
    }

    /** Menambah waktu dari sekarang, bukan dari batas lama. */
    public synchronized void addTime(int min) {
        roll();
        long over = Math.max(0, num("used", 0) - limitMin() * 60L - num("extra", 0));
        // Hanya saat sudah masuk jam tidur. Tambahan waktu sebelumnya tidak memundurkan jam tidur.
        if (sleeping()) s.put("awake", String.valueOf(c.now() + Math.max(0, min) * 60000L));
        s.put("extra", String.valueOf(num("extra", 0) + over + Math.max(0, min) * 60L));
    }

    /** Dari HP: menambah atau mengurangi waktu hari ini. Paling sedikit menjadi habis. */
    public synchronized void ubahWaktu(int min) {
        if (min >= 0) { addTime(min); return; }
        roll();
        if (limitMin() > 0) s.put("extra", String.valueOf(Math.max(num("used", 0) - limitMin() * 60L, num("extra", 0) + min * 60L)));
    }

    /** Dari HP: sisa waktu hari ini digeser langsung ke menit yang dipilih, paling banyak sebesar waktu nonton per hari. */
    public synchronized void aturSisa(int min) {
        long dulu = left(), baru = Math.max(0, Math.min(limitMin(), min)) * 60L;
        if (dulu < 0) return;
        s.put("extra", String.valueOf(num("used", 0) + baru - limitMin() * 60L));
        if (baru > 0 && sleeping()) s.put("awake", String.valueOf(c.now() + baru * 1000L));
        if (baru > dulu) akhiri(false);
    }

    /** Orang tua mengakhiri tontonan dari HP. Berlaku sampai dibuka lagi dengan PIN, atau sampai hari berganti. */
    public synchronized boolean diakhiri() { return c.day().equals(s.get("akhir")); }
    public synchronized void akhiri(boolean on) { s.put("akhir", on ? c.day() : ""); }

    /** Jam tidur sudah lewat, waktunya habis, atau diakhiri orang tua. */
    public synchronized boolean habis() { return sleeping() || left() == 0 || diakhiri(); }

    // ---- Daftar tontonan ----
    private static final Pattern VIDEO = Pattern.compile(
        "(?:[?&]v=|youtu\\.be/|/embed/|/live/)([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])");
    private static final Pattern LIST = Pattern.compile("[?&]list=([A-Za-z0-9_-]{12,64})");
    private static final Pattern CHANNEL = Pattern.compile("/channel/UC([A-Za-z0-9_-]{22})");
    private static final Pattern HOST = Pattern.compile(
        "^(?:https?://)?(?:[a-z]+\\.)?(?:youtube\\.com|youtu\\.be|youtubekids\\.com)/", Pattern.CASE_INSENSITIVE);

    /** {type:"video"|"list", id} atau null bila tautan tidak dikenali. */
    public static JSONObject parse(String url) {
        if (url == null) return null;
        url = url.trim();
        if (!HOST.matcher(url).find()) return null;
        try {
            Matcher m = VIDEO.matcher(url);
            if (m.find()) return new JSONObject().put("type", "video").put("id", m.group(1));
            m = LIST.matcher(url);
            // RD.. = mix otomatis: isinya dipilih YouTube, bukan orang tua.
            if (m.find()) return m.group(1).startsWith("RD") ? null
                : new JSONObject().put("type", "list").put("id", m.group(1));
            m = CHANNEL.matcher(url);
            if (m.find()) return new JSONObject().put("type", "list").put("id", "UU" + m.group(1));
        } catch (JSONException e) { throw new RuntimeException(e); }
        return null;
    }

    private static final Pattern PAGE = Pattern.compile(
        "(?:youtube|youtubekids)\\.com/(@[\\w.%\\-]{1,120}|(?:c|user)/[\\w.%\\-]{1,120}|channel/UC[\\w-]{22})", Pattern.CASE_INSENSITIVE);

    /** Alamat halaman kanal (@nama, /c/, /user/, /channel/), atau null bila bukan tautan kanal. */
    public static String channelPage(String url) {
        if (url == null || !HOST.matcher(url.trim()).find()) return null;
        Matcher m = PAGE.matcher(url.trim());
        return m.find() ? "https://www.youtube.com/" + m.group(1) : null;
    }

    // ---- Pilihan pemutar: cc = subtitle (0/1), vol = volume (0-100),
    // tema = 0 luar angkasa, 1 taman bunga, 2 dunia dino, 3 istana putri. Tiap tema punya satu karakter ----
    public synchronized int opt(String k) { return (int) num("opt:" + k, k.equals("vol") || k.equals("kec") ? 100 : 0); }
    public synchronized void setOpt(String k, int v) {
        if (k.equals("kec") && v != 50 && v != 75 && v != 100) return;
        int max = k.equals("kec") ? 100 : k.equals("cc") ? 1 : k.equals("tema") ? 3 : k.equals("vol") ? 100 : -1;
        if (max > 0) s.put("opt:" + k, String.valueOf(Math.max(0, Math.min(max, v))));
    }

    // ---- Layar "Yang baru di 1.2", sekali saja dan hanya untuk yang memperbarui dari versi lama ----
    public synchronized boolean baru12() { return s.get("kenal") == null; }
    public synchronized void kenal() { s.put("kenal", "1.2"); }

    // ---- Latar bergerak ----
    /** Tanpa pilihan orang tua, latar hanya bergerak di perangkat yang kuat. */
    private boolean lemah;
    public synchronized void setLemah(boolean x) { lemah = x; }
    public synchronized boolean lemah() { return lemah; }
    public synchronized boolean anim() { return s.get("anim") == null ? !lemah : !"0".equals(s.get("anim")); }
    /** Animasi dimatikan sendiri oleh orang tua: videonya ikut diringankan. */
    public synchronized boolean ringan() { return "0".equals(s.get("anim")); }
    public synchronized void setAnim(boolean on) { s.put("anim", on ? "1" : "0"); }

    public synchronized JSONArray items() {
        try { return new JSONArray(s.get("items")); } catch (JSONException e) { return new JSONArray(); }
    }

    public synchronized java.util.List<String> ids() {
        java.util.List<String> r = new java.util.ArrayList<String>();
        JSONArray a = items();
        for (int i = 0; i < a.length(); i++) r.add(a.optJSONObject(i).optString("id"));
        return r;
    }

    /** Mengembalikan false bila sudah ada. */
    public synchronized boolean add(String type, String id, String title, String thumb) {
        if (dilarang(id)) return false;
        try {
            JSONArray a = items();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (!o.getString("id").equals(id)) continue;
                if (!o.optBoolean("sembunyi")) return false;
                return tampil(id, true);
            }
            a.put(new JSONObject().put("type", type).put("id", id)
                .put("title", title).put("thumb", thumb == null ? "" : thumb));
            s.put("items", a.toString());
            return true;
        } catch (JSONException e) { throw new RuntimeException(e); }
    }

    // ---- Video yang diblokir dari halaman kanal, terbaru di depan, paling banyak 1000: [{id, title, kanal, hari}] ----
    // Judul dari YouTube hanya boleh disimpan 30 hari, jadi harinya dicatat supaya bisa diperbarui.
    static final int MAKS_BLOKIR = 1000;

    private long hari() { return c.now() / 86400000L; }

    public synchronized JSONArray blokiran() {
        String v = s.get("blokir");
        try {
            JSONArray a = v == null ? new JSONArray() : new JSONArray(v);
            for (int i = 0; i < a.length(); i++) if (hari() - a.getJSONObject(i).optLong("hari") >= 30) a.getJSONObject(i).put("title", "");
            return a;
        } catch (JSONException e) { return new JSONArray(); }
    }

    public synchronized JSONArray idBlokir() {
        JSONArray a = blokiran(), r = new JSONArray();
        for (int i = 0; i < a.length(); i++) r.put(a.optJSONObject(i).optString("id"));
        return r;
    }

    public synchronized boolean blokir(String id, String title, String kanal) throws JSONException {
        if (!id.matches("[\\w-]{11}")) return false;
        JSONArray a = blokiran(), r = new JSONArray().put(new JSONObject().put("id", id)
            .put("title", title.length() > 120 ? title.substring(0, 120) : title).put("kanal", kanal).put("hari", hari()));
        for (int i = 0; i < a.length() && r.length() < MAKS_BLOKIR; i++) if (!a.getJSONObject(i).getString("id").equals(id)) r.put(a.get(i));
        s.put("blokir", r.toString());
        return true;
    }

    /** id kosong = tampilkan semua lagi. */
    public synchronized void bukaBlokir(String id) throws JSONException {
        JSONArray a = blokiran(), r = new JSONArray();
        for (int i = 0; !id.isEmpty() && i < a.length(); i++) if (!a.getJSONObject(i).getString("id").equals(id)) r.put(a.get(i));
        s.put("blokir", r.toString());
    }

    /** Video yang judulnya sudah disimpan 25 hari atau lebih, paling banyak 50. */
    public synchronized java.util.List<String> judulLama() {
        java.util.List<String> r = new java.util.ArrayList<String>();
        JSONArray a = blokiran();
        for (int i = 0; i < a.length() && r.size() < 50; i++) if (hari() - a.optJSONObject(i).optLong("hari") >= 25) r.add(a.optJSONObject(i).optString("id"));
        return r;
    }

    public synchronized void judulBaru(java.util.List<String> ids, java.util.Map<String, String> judul) throws JSONException {
        JSONArray a = blokiran();
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.getJSONObject(i);
            if (ids.contains(x.getString("id"))) x.put("title", judul.containsKey(x.getString("id")) ? judul.get(x.getString("id")) : "").put("hari", hari());
        }
        s.put("blokir", a.toString());
    }

    // ---- Persetujuan orang tua, sekali saja saat pertama dibuka ----
    public synchronized boolean setuju() { return "1".equals(s.get("setuju")); }
    public synchronized void setujui() { s.put("setuju", "1"); }

    /** Menampilkan atau menyembunyikan kanal. id kosong = semua kanal. false bila tidak ada. */
    public synchronized boolean tampil(String id, boolean on) {
        try {
            JSONArray a = items();
            boolean ada = false;
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (!id.isEmpty() && !o.getString("id").equals(id)) continue;
                ada = true;
                if (on) o.remove("sembunyi"); else o.put("sembunyi", true);
            }
            if (ada) s.put("items", a.toString());
            return ada;
        } catch (JSONException e) { throw new RuntimeException(e); }
    }

    /** Mengurutkan kanal yang tampil sesuai urutan ids. Yang tersembunyi tetap di belakang. */
    public synchronized void urutkan(java.util.List<String> ids) throws JSONException {
        JSONArray a = items(), r = new JSONArray();
        java.util.Map<String, JSONObject> m = new java.util.LinkedHashMap<String, JSONObject>();
        for (int i = 0; i < a.length(); i++) if (!a.getJSONObject(i).optBoolean("sembunyi")) m.put(a.getJSONObject(i).getString("id"), a.getJSONObject(i));
        for (String x : ids) if (m.containsKey(x)) r.put(m.remove(x));
        for (JSONObject x : m.values()) r.put(x);
        for (int i = 0; i < a.length(); i++) if (a.getJSONObject(i).optBoolean("sembunyi")) r.put(a.get(i));
        s.put("items", r.toString());
    }

    /** Kanal bawaan hanya disembunyikan; tontonan tambahan benar-benar dihapus. */
    public synchronized void remove(String id) {
        if (bawaan(id)) { tampil(id, false); return; }
        try {
            if (!ids().contains(id)) { tampilPilihan(id, false); return; }
            JSONArray a = items(), b = new JSONArray();
            for (int i = 0; i < a.length(); i++)
                if (!a.getJSONObject(i).getString("id").equals(id)) b.put(a.getJSONObject(i));
            s.put("items", b.toString());
        } catch (JSONException e) { throw new RuntimeException(e); }
    }

    /** Susunan kanal awal dari GitHub, hanya sebelum orang tua menyetujui dan memilih kanal. {id, nama} per baris. */
    public synchronized void awal(java.util.List<String[]> l) {
        if (l.isEmpty() || setuju() || hasPin()) return;
        try {
            JSONArray a = items(), b = new JSONArray();
            for (int i = 0; i < a.length(); i++) if (!a.getJSONObject(i).optBoolean("sembunyi")) return;
            for (String[] x : l) b.put(bawaan(new String[]{x[0].substring(2), x[1]}, true));
            s.put("items", b.toString());
        } catch (JSONException e) { /* tetap memakai bawaan aplikasi */ }
    }

    // ---- Blokir darurat dan kanal pilihan dari GitHub (Status). Pilihan orang tua yang tersimpan tidak ikut diubah. ----
    private java.util.Set<String> larang = new java.util.HashSet<String>();
    private JSONArray pilihan = new JSONArray();

    /** larang = kanal (UU...) dan video yang diblokir. pilihan = [{id, title, ikon}], paling atas di halaman utama. */
    public synchronized void jarakJauh(java.util.Set<String> larang, JSONArray pilihan) { this.larang = larang; this.pilihan = pilihan; }

    public synchronized boolean dilarang(String id) { return larang.contains(id) || id.startsWith("UULF") && larang.contains("UU" + id.substring(4)); }

    private boolean pilihanMati(String id) { return (" " + s.get("pilih0") + " ").contains(" " + id + " "); }

    /** Orang tua menyembunyikan atau menampilkan kanal pilihan. false bila bukan kanal pilihan. */
    public synchronized boolean tampilPilihan(String id, boolean on) throws JSONException {
        boolean ada = false;
        for (int i = 0; i < pilihan.length(); i++) ada |= pilihan.getJSONObject(i).getString("id").equals(id);
        if (!ada) return false;
        StringBuilder b = new StringBuilder();
        for (String x : String.valueOf(s.get("pilih0")).split(" ")) if (x.length() > 11 && !x.equals(id)) b.append(b.length() == 0 ? "" : " ").append(x);
        if (!on) b.append(b.length() == 0 ? "" : " ").append(id);
        s.put("pilih0", b.toString());
        return true;
    }

    /** Daftar untuk layar: kanal pilihan di depan, yang diblokir dari GitHub dibuang. */
    public synchronized JSONArray tampilan() {
        JSONArray a = items(), r = new JSONArray();
        try {
            java.util.Map<String, JSONObject> punya = new java.util.HashMap<String, JSONObject>();
            boolean siap = false;
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                punya.put(o.getString("id"), o);
                siap |= !o.optBoolean("sembunyi");
            }
            java.util.Set<String> ada = new java.util.HashSet<String>();
            // Saat pertama dipasang, orang tua memilih kanalnya sendiri dulu.
            for (int i = 0; siap && i < pilihan.length(); i++) {
                JSONObject p = pilihan.getJSONObject(i), o = punya.get(p.getString("id"));
                String id = p.getString("id");
                if (dilarang(id) || dilarang(p.optString("ikon")) || !ada.add(id)) continue;
                // Kanal yang sudah ada di daftar orang tua mengikuti pilihan mereka, dan tidak tampil dua kali.
                JSONObject x = o != null ? new JSONObject(o.toString()) : new JSONObject().put("type", "list").put("id", id).put("title", p.getString("title")).put("thumb", "");
                if (o == null && pilihanMati(id)) x.put("sembunyi", true);
                r.put(x.put("ikon", p.optString("ikon")).put("pilihan", true));
            }
            for (int i = 0; i < a.length(); i++) {
                String id = a.getJSONObject(i).getString("id");
                if (!ada.contains(id) && !dilarang(id)) r.put(a.get(i));
            }
            return r;
        } catch (JSONException e) { return a; }
    }

    // ---- Lanjutkan menonton ----
    public synchronized void mark(String item, String video, int sec) {
        s.put("last:" + item, video + " " + Math.max(0, sec));
    }

    public synchronized String last(String item) {
        String v = s.get("last:" + item);
        return v == null ? "" : v;
    }

    /** 30 kanal pilihan orang tua, sesuai urutan di halaman depan. */
    private static final String[][] CHANNELS = {
        {"qjySA1xjDeJXXFrFgOiihQ", "Bing"},
        {"HzkGRP2y-3QJQWzVkHNGgg", "Riko The Series"},
        {"V2jNjJEtO0Hr3b1Es3xPJg", "Nussa"},
        {"dd9POu1PHwW7k8oiuWPweQ", "Kinderflix"},
        {"IOO268dRFA8Gae-ksXrpvw", "Blippi"},
        {"G2CL6EUjG8TVT1Tpl9nJdg", "Ms Rachel"},
        {"Fjhhxye7eGjWXHfvQIAH0Q", "Omar & Hana"},
        {"MoDJvH7Dput6rWdurkNZRg", "Minivila"},
        {"mWO8UBYtkmbUI_kQIduOQg", "Pororo"},
        {"UaZwCnn6Z-16BmkKngSs0g", "Tayo"},
        {"5v3gjCQLFeg8eBXO7ShdpQ", "BabyBus"},
        {"XwsMF9YYVHiTaIDKyHV8bw", "Baby Shark"},
        {"G1ziXB8Sk-soy8wcx1kAGA", "KABI"},
        {"wAvDg6rCh6LMNUh6cZSk8A", "Yufid Kids"},
        {"dQae5ByavDzmFFt-BbuXuQ", "Rodja Ceria"},
        {"aOx8yridM7ScMmdMKLxWGA", "Hafiz & Hafizah"},
        {"YmUY_xLf1hiMEHvFrbcajA", "Sarah Playschool"},
        {"S8fPh9NsZbNO6bOUzojhjg", "Winikidi"},
        {"Xns7yQ3LRweX5EbxJ7Qs0g", "Jalan Sesama"},
        {"G9eNeLwgczW2cI1X51y1fw", "Diva The Series"},
        {"TyyNmUWA4tDaipkUwbX0xA", "WakaKibo Kids"},
        {"Tu0mh8zi8kb5V_9E1y2FCQ", "Shimajiro"},
        {"PlwvN0w4qFSP1FllALB92w", "Numberblocks"},
        {"VzLLZkDuFGAE2BGdBuBNBg", "Bluey"},
        {"khrIdBSuQCNSZxIqdLl_lA", "PAW Patrol"},
        {"6aqjgudZf5zpVx9-58SvDg", "Polisi Labrador"},
        {"ThGxJL5WSueW8Y3kA2qBNA", "Leo si Truk"},
        {"5Tg_aUYKBtpnGipTVqDDuQ", "Baba Lili Tata"},
        {"hmxIPmTY59W9qJ936uGelg", "BabyZu"},
        {"_xQFGYS4Z2XBZWyxpCEhRQ", "Morphle"}};

    /** Kanal bawaan yang hanya sebagian videonya ditandai untuk anak. */
    private static final java.util.Set<String> CEK = new java.util.HashSet<String>(java.util.Arrays.asList("UUV2jNjJEtO0Hr3b1Es3xPJg"));

    /** Kanal bawaan yang sudah diperiksa dan berlabel "Untuk anak". */
    static boolean anak(String id) { return bawaan(id) && !CEK.contains(id); }

    static boolean bawaan(String id) {
        for (String[] x : CHANNELS) if (("UU" + x[0]).equals(id)) return true;
        return false;
    }

    /** Pengganti menempati urutan yang sama, dengan pilihan tampil yang sama. */
    private void ganti(String dulu, String baru, String nama) {
        try {
            JSONArray a = items(), b = new JSONArray();
            JSONObject lama = null;
            boolean ada = false;
            for (int i = 0; i < a.length(); i++) {
                String id = a.getJSONObject(i).getString("id");
                if (id.equals(dulu)) lama = a.getJSONObject(i);
                if (id.equals(baru) && !a.getJSONObject(i).optBoolean("sembunyi")) ada = true;
            }
            for (int i = 0; i < a.length(); i++) {
                String id = a.getJSONObject(i).getString("id");
                if (id.equals(baru) && !ada && lama != null) continue;
                if (!id.equals(dulu)) { b.put(a.getJSONObject(i)); continue; }
                if (!ada) b.put(bawaan(new String[]{baru.substring(2), nama}, lama.optBoolean("sembunyi")));
            }
            s.put("items", b.toString());
        } catch (JSONException e) { /* biarkan daftar lama */ }
    }

    private static JSONObject bawaan(String[] x, boolean sembunyi) throws JSONException {
        JSONObject o = new JSONObject().put("type", "list").put("id", "UU" + x[0]).put("title", x[1]).put("thumb", "");
        return sembunyi ? o.put("sembunyi", true) : o;
    }

    private static String starter(boolean sembunyi) {
        try {
            JSONArray a = new JSONArray();
            for (String[] x : CHANNELS) a.put(bawaan(x, sembunyi));
            return a.toString();
        } catch (JSONException e) { throw new RuntimeException(e); }
    }
}
