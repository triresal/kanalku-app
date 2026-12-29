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
        if (ver == null && s.get("items") == null) { s.put("items", starter(true)); s.put("ver", "7"); }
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

    public synchronized long lockedFor() { return Math.max(0, (num("lockUntil", 0) - c.now() + 999) / 1000); }

    /** Lima kali salah = terkunci 60 detik. */
    public synchronized boolean check(String pin) {
        if (!hasPin() || lockedFor() > 0) return false;
        if (s.get("pin3").equals(pin)) { s.put("fails", "0"); return true; }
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

    public synchronized void setBed(int menit) { s.put("bed", String.valueOf(menit >= 18 * 60 && menit < 24 * 60 ? menit : 0)); }

    public synchronized boolean sleeping() {
        int b = bed(), m = c.menit();
        return b > 0 && (m >= b || m < 5 * 60) && c.now() >= num("awake", 0);
    }

    /** Menambah waktu dari sekarang, bukan dari batas lama. */
    public synchronized void addTime(int min) {
        roll();
        long over = Math.max(0, num("used", 0) - limitMin() * 60L - num("extra", 0));
        s.put("awake", String.valueOf(c.now() + Math.max(0, min) * 60000L));
        s.put("extra", String.valueOf(num("extra", 0) + over + Math.max(0, min) * 60L));
    }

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
    // tema = tampilan (0 luar angkasa, 1 taman bunga) ----
    public synchronized int opt(String k) { return (int) num("opt:" + k, k.equals("vol") ? 100 : 0); }
    public synchronized void setOpt(String k, int v) {
        int max = k.equals("cc") || k.equals("tema") ? 1 : k.equals("vol") ? 100 : -1;
        if (max > 0) s.put("opt:" + k, String.valueOf(Math.max(0, Math.min(max, v))));
    }

    // ---- Latar bergerak ----
    /** Tanpa pilihan orang tua, latar hanya bergerak di perangkat yang kuat. */
    private boolean lemah;
    public synchronized void setLemah(boolean x) { lemah = x; }
    public synchronized boolean lemah() { return lemah; }
    public synchronized boolean anim() { return s.get("anim") == null ? !lemah : !"0".equals(s.get("anim")); }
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

    /** Kanal bawaan hanya disembunyikan; tontonan tambahan benar-benar dihapus. */
    public synchronized void remove(String id) {
        if (bawaan(id)) { tampil(id, false); return; }
        try {
            JSONArray a = items(), b = new JSONArray();
            for (int i = 0; i < a.length(); i++)
                if (!a.getJSONObject(i).getString("id").equals(id)) b.put(a.getJSONObject(i));
            s.put("items", b.toString());
        } catch (JSONException e) { throw new RuntimeException(e); }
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
        {"HzkGRP2y-3QJQWzVkHNGgg", "Riko The Series"},
        {"V2jNjJEtO0Hr3b1Es3xPJg", "Nussa"},
        {"Fjhhxye7eGjWXHfvQIAH0Q", "Omar & Hana"},
        {"G1ziXB8Sk-soy8wcx1kAGA", "KABI"},
        {"aOx8yridM7ScMmdMKLxWGA", "Hafiz & Hafizah"},
        {"oYh-X5duMgdW9-Y_EMtujg", "JunyTony"},
        {"mPQg5UG8YpnkdeixjgwKsg", "Domikado"},
        {"dd9POu1PHwW7k8oiuWPweQ", "Kinderflix"},
        {"qjySA1xjDeJXXFrFgOiihQ", "Bing"},
        {"IOO268dRFA8Gae-ksXrpvw", "Blippi"},
        {"wAvDg6rCh6LMNUh6cZSk8A", "Yufid Kids"},
        {"aMrqakJglh9VQItR50pQwA", "Dongeng Kita"},
        {"RYSgpMg1QwAPIGcWps0kJw", "Syamil Dodo"},
        {"G9eNeLwgczW2cI1X51y1fw", "Diva The Series"},
        {"MTkiQTmwbAqZtUDpyXqs2A", "Kastari Sentra"},
        {"4aA3ynqA-96tIFzyx3SRZg", "Robocar Poli"},
        {"UaZwCnn6Z-16BmkKngSs0g", "Tayo"},
        {"5v3gjCQLFeg8eBXO7ShdpQ", "BabyBus"},
        {"7GZguUCh8gdEs-VKhWqkWA", "Riri"},
        {"Tu0mh8zi8kb5V_9E1y2FCQ", "Shimajiro"},
        {"7YHMGElI5sFPtx4fW19pvA", "Uwa and Friends"},
        {"5Tg_aUYKBtpnGipTVqDDuQ", "Baba Lili Tata"},
        {"KTVJSs20FKNkhEfvGumzuw", "Cocobi"},
        {"C-Z1Qiy8F1HiEDfoH1hgHQ", "Pocoyo"},
        {"mWO8UBYtkmbUI_kQIduOQg", "Pororo"},
        {"XwsMF9YYVHiTaIDKyHV8bw", "Baby Shark"},
        {"nImJ6VETEXrs7I6XANukGQ", "Super Wings"},
        {"6aqjgudZf5zpVx9-58SvDg", "Polisi Labrador"},
        {"ThGxJL5WSueW8Y3kA2qBNA", "Leo si Truk"},
        {"XVCgDuD_QCkI7gTKU7-tpg", "Nat Geo Kids"}};

    /** Kanal bawaan sudah diperiksa orang, jadi selalu berlabel "Untuk anak". */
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
