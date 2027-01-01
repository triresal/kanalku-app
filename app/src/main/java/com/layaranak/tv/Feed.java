package com.layaranak.tv;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Daftar video, nama, dan ikon kanal lewat YouTube Data API v3 yang resmi.
    Data dari YouTube disimpan paling lama 30 hari sesuai kebijakannya. */
public class Feed {
    private static final long HARI = 86400000L;
    private final Core.Store s;
    private final String kunci, paket, sidik;

    /** kunci = kunci API, paket dan sidik = identitas aplikasi untuk pembatasan kunci. */
    public Feed(Core.Store s, String kunci, String paket, String sidik) {
        this.s = s; this.kunci = kunci; this.paket = paket; this.sidik = sidik;
    }

    private String simpanan(String key, long now, long max) {
        String v = s.get(key);
        if (v == null) return null;
        int i = v.indexOf(' ');
        return now - Long.parseLong(v.substring(0, i)) > max ? null : v.substring(i + 1);
    }

    public String cached(String id, long now) { return simpanan("daftar7:" + id, now, simpan); }

    public String cachedIcon(String id, long now) { return simpanan("icon:" + id, now, 25 * HARI); }

    /** Ikon tersimpan; fresh disimpan bila ada. */
    public String icon(String id, String fresh, long now) {
        if (fresh != null && fresh.startsWith("https://")) { s.put("icon:" + id, now + " " + fresh); return fresh; }
        String v = simpanan("icon:" + id, now, 30 * HARI);
        return v == null ? "" : v;
    }

    private static String text(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0 && o.size() < 6000000) o.write(b, 0, n);
            return o.toString("UTF-8");
        } finally { in.close(); }
    }

    private static JSONObject page(JSONArray items, String next) throws JSONException {
        return new JSONObject().put("items", items).put("next", next);
    }

    /** Satu permintaan ke API. Dibuat terpisah supaya bisa diuji tanpa internet. */
    protected String api(String q) throws IOException {
        if (kunci.isEmpty()) throw new IOException("APK ini dibuat tanpa kunci API");
        HttpURLConnection c = (HttpURLConnection) new URL("https://www.googleapis.com/youtube/v3/" + q + "&key=" + URLEncoder.encode(kunci, "UTF-8")).openConnection();
        catatUnit();
        c.setConnectTimeout(8000);
        c.setReadTimeout(10000);
        c.setRequestProperty("User-Agent", paket);
        c.setRequestProperty("X-Android-Package", paket);
        c.setRequestProperty("X-Android-Cert", sidik);
        int r = c.getResponseCode();
        if (r == 404) throw new java.io.FileNotFoundException();
        if (r != 200) throw new IOException(String.valueOf(r));
        return text(c.getInputStream());
    }

    // ---- Batas harian per perangkat, supaya satu perangkat tidak menghabiskan jatah bersama ----
    // Membuka kanal punya hitungan sendiri, jadi kanal pilihan orang tua tidak terhalang guliran atau pencarian.
    // Angkanya bisa diubah dari kabar.json tanpa update aplikasi.
    private int batasBuka = 60, batasLain = 60;
    private long simpan = HARI;
    /** Orang tua masih bisa mencari kanal sesudah guliran video lama berhenti. */
    private static final int ORTU = 40;
    private final ThreadLocal<Boolean> membuka = new ThreadLocal<Boolean>();

    public synchronized void jatah(int buka, int lain, int jam) { batasBuka = buka; batasLain = lain; simpan = jam * 3600000L; }

    private synchronized int hitung(String k) {
        String v = s.get(k), h = kini() / HARI + " ";
        return v != null && v.startsWith(h) ? Integer.parseInt(v.substring(h.length())) : 0;
    }

    private synchronized void tambah(String k) { s.put(k, kini() / HARI + " " + (hitung(k) + 1)); }

    protected void catatUnit() { if (membuka.get() == null) tambah("unit"); }

    private synchronized void cekLain(int tambahan) throws IOException { if (hitung("unit") >= batasLain + tambahan) throw new IOException("batas"); }

    private static String e(String x) throws IOException { return URLEncoder.encode(x, "UTF-8"); }

    public String load(String id, long now) {
        for (String lama : new String[]{"daftar3:", "daftar4:", "daftar5:", "mfk:"}) s.put(lama + id, null);
        if (!"4".equals(s.get("saring"))) { buang("hal:"); buang("hal4:"); buang("hal5:"); buang("hal6:"); s.put("saring", "4"); }
        // UULF = unggahan tanpa Shorts. Satu halaman sudah penuh video biasa, jadi hemat jatah harian.
        String isi = id.startsWith("UU") ? "UULF" + id.substring(2) : id;
        try {
            if (hitung("buka") >= batasBuka) throw new IOException("batas");
            membuka.set(true);
            JSONArray a = new JSONArray();
            JSONObject r = null;
            String next = "", awal = "";
            // Tanpa daftar UULF, halaman awal bisa berisi Shorts saja, jadi dilanjutkan sampai ada video biasa.
            for (int i = 0; i < 4 && a.length() < 12; i++) {
                try { r = halaman(isi, next); } catch (java.io.FileNotFoundException e) {
                    if (i > 0 || isi.equals(id)) break;
                    r = halaman(isi = id, next);
                } catch (IOException e) { if (i == 0) throw e; break; }
                if (i == 0) awal = r.optString("awal");
                JSONArray b = r.getJSONArray("items");
                for (int j = 0; j < b.length(); j++) a.put(b.get(j));
                next = r.getString("next").isEmpty() ? "" : token(r.getString("next"));
                if (next.isEmpty()) break;
            }
            tambah("buka");
            JSONObject o = page(a, next.isEmpty() ? "" : penanda(isi, next));
            // Daftar kosong juga disimpan, supaya kanal tanpa video anak tidak menghabiskan jatah berulang kali.
            s.put("daftar7:" + id, now + " " + o);
            s.put("daftar6:" + id, null);
            if (!awal.isEmpty()) {
                // Ada unggahan baru: urutan berikutnya bergeser, jadi halaman lanjutan yang tersimpan dibuang.
                if (!awal.equals(s.get("awal:" + id))) { buang("hal7:" + isi + ":"); s.put("awal:" + id, awal); }
            }
            return o.toString();
        } catch (Exception e) { return lama(id, now, sebab(e)); } finally { membuka.remove(); }
    }

    /** batas = perangkat ini, kuota = jatah semua pengguna, yt = YouTube menolak, net = tidak tersambung. */
    private static String sebab(Exception e) {
        String m = String.valueOf(e.getMessage());
        return m.equals("batas") ? "batas" : m.equals("403") || m.equals("429") ? "kuota" : m.matches("\\d{3}") || e instanceof JSONException ? "yt" : "net";
    }

    /** Gagal mengambil daftar: pakai yang tersimpan. Bila tidak ada, sebabnya dikirim supaya tidak disangka kanalnya kosong. */
    private String lama(String id, long now, String sebab) {
        String v = simpanan("daftar7:" + id, now, 30 * HARI);
        if (v == null) v = simpanan("daftar6:" + id, now, 30 * HARI); // daftar dari versi 1.1
        return v == null ? "{\"items\":[],\"next\":\"\",\"gagal\":\"" + sebab + "\"}" : v;
    }

    private static String penanda(String id, String t) { return "api:" + id + ":" + t; }
    private static String token(String next) { return next.substring(next.indexOf(':', 4) + 1); }

    /** Halaman berikutnya. Bila gagal, penandanya dikembalikan supaya bisa dicoba lagi nanti. */
    public String more(String next) {
        try {
            String id = next.substring(4, next.indexOf(':', 4)), k = "hal7:" + id + ":" + token(next);
            long now = kini();
            String v = simpanan(k, now, 7 * HARI);
            if (v != null) return v;
            cekLain(0);
            v = halaman(id, token(next)).toString();
            catat(k);
            s.put(k, now + " " + v);
            return v;
        } catch (Exception e) { return "{\"items\":[],\"next\":" + JSONObject.quote(next) + ",\"gagal\":true}"; }
    }

    protected long kini() { return System.currentTimeMillis(); }

    // ---- Halaman lanjutan yang tersimpan, paling banyak 60 supaya penyimpanan tidak membengkak ----
    private static final int BATAS = 60;

    private synchronized void catat(String k) {
        String l = s.get("halaman");
        StringBuilder b = new StringBuilder();
        String[] x = l == null || l.isEmpty() ? new String[0] : l.split("\n");
        int lebih = x.length + 1 - BATAS;
        for (String y : x) {
            if (y.equals(k)) continue;
            if (lebih-- > 0) { s.put(y, null); continue; }
            b.append(y).append('\n');
        }
        s.put("halaman", b.append(k).toString());
    }

    private synchronized void buang(String awalan) {
        String l = s.get("halaman");
        if (l == null) return;
        StringBuilder b = new StringBuilder();
        for (String y : l.split("\n")) {
            if (y.startsWith(awalan)) s.put(y, null);
            else if (!y.isEmpty()) b.append(b.length() == 0 ? "" : "\n").append(y);
        }
        s.put("halaman", b.toString());
    }

    /** '1' ditandai dibuat untuk anak, '0' tidak, 'x' tidak ditampilkan: khusus dewasa, privat, tidak boleh disematkan, atau di bawah 1 menit. */
    private static char nilai(JSONObject v) {
        JSONObject st = v.optJSONObject("status"), d = v.optJSONObject("contentDetails"), r = d == null ? null : d.optJSONObject("contentRating");
        if (st == null || !st.optBoolean("embeddable", true) || "private".equals(st.optString("privacyStatus"))) return 'x';
        if (r != null && "ytAgeRestricted".equals(r.optString("ytRating"))) return 'x';
        // Di bawah 1 menit kebanyakan cuplikan. Siaran langsung tidak menulis lamanya seperti ini.
        if (d != null && d.optString("duration").matches("PT[1-5]?\\dS")) return 'x';
        return st.optBoolean("madeForKids") ? '1' : '0';
    }

    /** Status "dibuat untuk anak" diperiksa untuk setiap video sebelum disematkan, sesuai aturan YouTube (III.E.4.j).
        Hasilnya disimpan 25 hari, jadi hanya video baru yang ditanyakan lagi. */
    private synchronized JSONArray utamakan(String id, JSONArray a) throws IOException, JSONException {
        long hari = kini() / HARI;
        java.util.LinkedHashMap<String, String> m = new java.util.LinkedHashMap<String, String>();
        String v = s.get("mfk2:" + id);
        if (v != null) for (String x : v.split(" ")) if (x.length() > 12 && hari - Long.parseLong(x.substring(12)) < 25) m.put(x.substring(0, 11), x.substring(11));
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < a.length(); i++) {
            String x = a.getJSONObject(i).getString("id");
            if (!m.containsKey(x)) b.append(b.length() == 0 ? "" : ",").append(x);
        }
        if (b.length() > 0) {
            JSONArray d = new JSONObject(api("videos?part=status,contentDetails&maxResults=50&id=" + e(b.toString()))).optJSONArray("items");
            // Yang tidak dijawab YouTube berarti sudah tidak tersedia.
            for (String x : b.toString().split(",")) m.put(x, "x" + hari);
            for (int i = 0; d != null && i < d.length(); i++) m.put(d.getJSONObject(i).getString("id"), nilai(d.getJSONObject(i)) + "" + hari);
            StringBuilder o = new StringBuilder();
            int lebih = m.size() - 300;
            for (java.util.Map.Entry<String, String> x : m.entrySet()) if (lebih-- <= 0) o.append(o.length() == 0 ? "" : " ").append(x.getKey()).append(x.getValue());
            s.put("mfk2:" + id, o.toString());
        }
        JSONArray r = new JSONArray();
        for (char c : new char[]{'1', '0'})
            for (int i = 0; i < a.length(); i++) if (m.get(a.getJSONObject(i).getString("id")).charAt(0) == c) r.put(a.get(i));
        return r;
    }

    private JSONObject halaman(String id, String t) throws IOException, JSONException {
        JSONObject o = new JSONObject(api("playlistItems?part=snippet&maxResults=50&playlistId=" + e(id) + (t.isEmpty() ? "" : "&pageToken=" + e(t))));
        JSONArray x = o.optJSONArray("items"), out = new JSONArray();
        StringBuilder ids = new StringBuilder();
        // Orang tua sudah memilih kanalnya, jadi semua videonya tampil dan yang ditandai untuk anak didahulukan.
        // Daftar UULF sudah tanpa Shorts, jadi hanya status video yang belum dikenal yang ditanyakan.
        boolean hemat = id.startsWith("UULF");
        Set<String> ada = new HashSet<String>();
        for (int i = 0; x != null && i < x.length(); i++) {
            JSONObject n = x.getJSONObject(i).optJSONObject("snippet"), r = n == null ? null : n.optJSONObject("resourceId");
            String v = r == null ? "" : r.optString("videoId");
            if (!v.matches("[\\w-]{11}")) continue;
            ids.append(ids.length() == 0 ? "" : ",").append(v);
            if (!hemat) continue;
            // Video privat atau terhapus tidak punya gambar.
            String judul = n.optString("title");
            JSONObject g = n.optJSONObject("thumbnails");
            if (!judul.isEmpty() && g != null && g.length() > 0 && !judul.toLowerCase().contains("#short") && ada.add(v))
                out.put(new JSONObject().put("id", v).put("title", judul));
        }
        if (hemat) out = utamakan(id, out);
        if (ids.length() > 0 && !hemat) {
            // Ukuran pemutar menunjukkan video tegak (Shorts). Yang tidak boleh disematkan juga dibuang.
            JSONArray d = new JSONObject(api("videos?part=snippet,status,player,contentDetails&maxWidth=640&maxHeight=640&id=" + e(ids.toString()))).optJSONArray("items");
            Set<String> seen = new HashSet<String>();
            JSONArray lain = new JSONArray();
            for (int i = 0; d != null && i < d.length(); i++) {
                JSONObject v = d.getJSONObject(i), n = v.optJSONObject("snippet"), st = v.optJSONObject("status"), p = v.optJSONObject("player");
                String title = n == null ? "" : n.optString("title");
                if (title.isEmpty() || title.toLowerCase().contains("#short") || "upcoming".equals(n.optString("liveBroadcastContent"))) continue;
                char c = nilai(v);
                if (c == 'x') continue;
                if (p != null && angka(p, "embedHeight") > angka(p, "embedWidth")) continue;
                if (seen.add(v.optString("id"))) (c == '1' ? out : lain).put(new JSONObject().put("id", v.getString("id")).put("title", title));
            }
            for (int i = 0; i < lain.length(); i++) out.put(lain.get(i));
        }
        String next = o.optString("nextPageToken");
        // awal = unggahan teratas sebelum disaring, untuk mengenali unggahan baru.
        return page(out, next.isEmpty() ? "" : penanda(id, next)).put("awal", ids.length() < 11 ? "" : ids.substring(0, 11));
    }

    private static int angka(JSONObject o, String k) {
        try { return Integer.parseInt(o.optString(k, "0")); } catch (NumberFormatException e) { return 0; }
    }

    // ---- Mencari kanal baru dari menu orang tua ----
    /** Label yang sudah diperiksa pembuat KanalKu: 1 = untuk anak, 2 = perlu dicek, 0 = ditanyakan ke YouTube. */
    private int tanda(String id) {
        int n = kanal == null ? 0 : kanal.anak(id);
        return n > 0 ? n : !Core.bawaan(id) ? 0 : Core.anak(id) ? 1 : 2;
    }

    private final java.util.Map<String, String> temuan = new java.util.HashMap<String, String>();

    /** Kanal yang muncul di layar pencarian; hanya ini yang boleh ditambahkan dari TV. */
    private final Set<String> lolos = new HashSet<String>();
    public synchronized boolean lolos(String id) { return Core.bawaan(id) || lolos.contains(id) || kanal != null && kanal.ada(id); }

    /** Daftar yang minimal 80% dari 15 video terbarunya ditandai "dibuat untuk anak" oleh YouTube.
        Penanda kanal saja tidak cukup: banyak kanal anak hanya menandai videonya. */
    private Set<String> untukAnak(List<String> daftar) throws IOException, JSONException {
        java.util.Map<String, List<String>> isi = new java.util.HashMap<String, List<String>>();
        List<String> semua = new java.util.ArrayList<String>();
        for (String d : daftar) {
            List<String> v = new java.util.ArrayList<String>();
            try {
                JSONArray a = new JSONObject(api("playlistItems?part=contentDetails&maxResults=15&playlistId=" + e(d))).optJSONArray("items");
                for (int i = 0; a != null && i < a.length(); i++) {
                    JSONObject c = a.getJSONObject(i).optJSONObject("contentDetails");
                    String x = c == null ? "" : c.optString("videoId");
                    if (x.matches("[\\w-]{11}")) v.add(x);
                }
            } catch (java.io.FileNotFoundException x) { /* tidak punya video biasa */ }
            isi.put(d, v);
            for (String x : v) if (!semua.contains(x)) semua.add(x);
        }
        Set<String> anak = videoAnak(semua), r = new HashSet<String>();
        for (String d : daftar) {
            int n = 0;
            for (String x : isi.get(d)) if (anak.contains(x)) n++;
            int m = isi.get(d).size();
            if (m >= (d.startsWith("UULF") ? 3 : 1) && n * 5 >= m * 4) r.add(d);
        }
        return r;
    }

    private Set<String> videoAnak(List<String> v) throws IOException, JSONException {
        Set<String> r = new HashSet<String>();
        for (int i = 0; i < v.size(); i += 50) {
            StringBuilder b = new StringBuilder();
            for (String x : v.subList(i, Math.min(v.size(), i + 50))) b.append(b.length() == 0 ? "" : ",").append(x);
            JSONArray a = new JSONObject(api("videos?part=status&maxResults=50&id=" + e(b.toString()))).optJSONArray("items");
            for (int j = 0; a != null && j < a.length(); j++) {
                JSONObject t = a.getJSONObject(j).optJSONObject("status");
                if (t != null && t.optBoolean("madeForKids")) r.add(a.getJSONObject(j).optString("id"));
            }
        }
        return r;
    }

    /** Judul terbaru untuk paling banyak 50 video. */
    public java.util.Map<String, String> judul(List<String> ids) throws IOException, JSONException {
        cekLain(ORTU);
        StringBuilder b = new StringBuilder();
        for (String x : ids) b.append(b.length() == 0 ? "" : ",").append(x);
        java.util.Map<String, String> r = new java.util.HashMap<String, String>();
        JSONArray a = new JSONObject(api("videos?part=snippet&maxResults=50&id=" + e(b.toString()))).optJSONArray("items");
        for (int i = 0; a != null && i < a.length(); i++) r.put(a.getJSONObject(i).getString("id"), a.getJSONObject(i).getJSONObject("snippet").optString("title"));
        return r;
    }

    /** true bila tontonan dari HP belum ditandai untuk anak, supaya orang tua diingatkan. Tidak menolak. */
    public boolean perluDicek(String type, String id) {
        if (tanda(id) > 0) return tanda(id) == 2;
        try {
            cekLain(ORTU);
            List<String> satu = java.util.Collections.singletonList(type.equals("video") || !id.startsWith("UU") ? id : "UULF" + id.substring(2));
            return (type.equals("video") ? videoAnak(satu) : untukAnak(satu)).isEmpty();
        } catch (Exception e) { return true; }
    }

    // ---- Pencarian luas (search.list): hanya 100 kali sehari untuk semua pengguna, jadi dibatasi per perangkat ----
    private Kanal kanal;
    private int batasLuas = 3;
    public synchronized void atur(Kanal k, boolean luas, int batas) { kanal = k; batasLuas = luas ? batas : 0; }

    public synchronized int sisaLuas() {
        String v = s.get("luas"), h = kini() / HARI + " ";
        return Math.max(0, batasLuas - (v != null && v.startsWith(h) ? Integer.parseInt(v.substring(h.length())) : 0));
    }

    /** Hasil pencarian luas disimpan 7 hari, paling banyak 20 kata. */
    private JSONObject simpananLuas() throws JSONException {
        JSONObject o = s.get("cariL") == null ? new JSONObject() : new JSONObject(s.get("cariL")), r = new JSONObject();
        for (java.util.Iterator<String> i = o.keys(); i.hasNext();) { String q = i.next(); if (kini() - o.getJSONObject(q).getLong("kapan") < 7 * HARI) r.put(q, o.get(q)); }
        return r;
    }

    private void tambahKanal(JSONArray out, Set<String> ada, String q) throws IOException, JSONException {
        StringBuilder b = new StringBuilder();
        List<Kanal.Isi> l = kanal == null ? new java.util.ArrayList<Kanal.Isi>() : kanal.cari(q);
        for (Kanal.Isi k : l) b.append(b.length() == 0 ? "" : ",").append("UC").append(k.id.substring(2));
        if (b.length() == 0) return;
        JSONArray d;
        try { d = new JSONObject(api("channels?part=snippet,status&maxResults=50&id=" + e(b.toString()))).optJSONArray("items"); }
        catch (IOException x) {
            // Tanpa jawaban YouTube pun kanal di daftar tetap bisa ditambahkan; ikonnya menyusul.
            for (Kanal.Isi k : l) if (ada.add("UC" + k.id.substring(2))) out.put(new JSONObject().put("id", k.id).put("title", k.nama).put("handle", "").put("icon", "").put("anak", tanda(k.id) == 1));
            throw x;
        }
        for (Kanal.Isi k : l) for (int i = 0; d != null && i < d.length(); i++)
            if (d.getJSONObject(i).getString("id").equals("UC" + k.id.substring(2))) {
                int n = out.length();
                masuk(out, ada, new JSONArray().put(d.getJSONObject(i)));
                if (out.length() > n) out.getJSONObject(n).put("title", k.nama);
            }
    }

    /** {items:[{id, title, handle, icon, anak}], habis, gagal, sisa}. anak = ditandai untuk anak, hanya sebagai label.
        Biasa: daftar kanal KanalKu lalu nama @, tanpa jatah pencarian. luas = seluruh YouTube, memakai satu jatah. */
    public synchronized String cari(String q, boolean luas) {
        q = q.trim().toLowerCase(java.util.Locale.US).replaceAll("\\s+", " ");
        String kunciQ = (luas ? "L " : "B ") + q;
        boolean nama = q.startsWith("@"), habis = false, gagal = false;
        JSONArray out = new JSONArray();
        Set<String> ada = new HashSet<String>();
        String h = q.replaceAll("[@ ]", "");
        try {
            JSONObject lama = simpananLuas();
            if (temuan.containsKey(kunciQ)) return new JSONObject(temuan.get(kunciQ)).put("sisa", sisaLuas()).toString();
            if (luas && lama.has(q)) {
                JSONObject r = lama.getJSONObject(q).getJSONObject("r");
                for (int i = 0; i < r.getJSONArray("items").length(); i++) lolos.add(r.getJSONArray("items").getJSONObject(i).getString("id"));
                return r.put("sisa", sisaLuas()).toString();
            }
            try {
                if (!luas) {
                    if (!nama) tambahKanal(out, ada, q);
                    cekLain(ORTU);
                    if (h.length() > 2 && (nama || out.length() < 3)) masuk(out, ada, new JSONObject(api("channels?part=snippet,status&forHandle=" + e("@" + h))).optJSONArray("items"));
                } else {
                    cekLain(ORTU);
                    if (sisaLuas() <= 0) throw new IOException("batas");
                    JSONArray a = new JSONObject(api("search?part=snippet&type=channel&maxResults=6&safeSearch=strict&regionCode=ID&relevanceLanguage=id&q=" + e(q))).optJSONArray("items");
                    s.put("luas", kini() / HARI + " " + (batasLuas - sisaLuas() + 1));
                    StringBuilder b = new StringBuilder();
                    for (int i = 0; a != null && i < a.length(); i++) {
                        JSONObject x = a.getJSONObject(i).optJSONObject("id");
                        String c = x == null ? "" : x.optString("channelId");
                        if (c.matches("UC[\\w-]{22}")) b.append(b.length() == 0 ? "" : ",").append(c);
                    }
                    if (b.length() > 0) {
                        JSONArray d = new JSONObject(api("channels?part=snippet,status&maxResults=50&id=" + e(b.toString()))).optJSONArray("items");
                        // Jawaban channels tidak berurutan, jadi disusun lagi menurut hasil pencarian.
                        for (String c : b.toString().split(",")) for (int i = 0; d != null && i < d.length(); i++)
                            if (d.getJSONObject(i).getString("id").equals(c)) masuk(out, ada, new JSONArray().put(d.getJSONObject(i)));
                    }
                }
            } catch (IOException x) { habis = "403".equals(x.getMessage()) || "429".equals(x.getMessage()) || "batas".equals(x.getMessage()); gagal = !habis; }
            Set<String> ok = new HashSet<String>();
            try {
                List<String> cek = new java.util.ArrayList<String>();
                for (int i = 0; i < out.length(); i++) if (!out.getJSONObject(i).getBoolean("anak") && tanda(out.getJSONObject(i).getString("id")) == 0) cek.add("UULF" + out.getJSONObject(i).getString("id").substring(2));
                if (!cek.isEmpty() && !habis && !gagal) ok = untukAnak(cek);
            } catch (IOException x) { /* tidak bisa diperiksa: tetap berlabel "Cek dulu isinya" */ }
            for (int i = 0; i < out.length(); i++) {
                JSONObject x = out.getJSONObject(i);
                x.put("anak", x.getBoolean("anak") || ok.contains("UULF" + x.getString("id").substring(2)));
                lolos.add(x.getString("id"));
            }
            JSONObject r = new JSONObject().put("items", out).put("habis", habis).put("gagal", gagal);
            if (!habis && !gagal) {
                temuan.put(kunciQ, r.toString());
                if (luas) {
                    String tua = null;
                    if (lama.length() >= 20) for (java.util.Iterator<String> i = lama.keys(); i.hasNext();) { String x = i.next(); if (tua == null || lama.getJSONObject(x).getLong("kapan") < lama.getJSONObject(tua).getLong("kapan")) tua = x; }
                    if (tua != null) lama.remove(tua);
                    lama.put(q, new JSONObject().put("kapan", kini()).put("r", new JSONObject(r.toString())));
                }
            }
            s.put("cariL", lama.toString());
            return r.put("sisa", sisaLuas()).toString();
        } catch (JSONException x) { return "{\"items\":[],\"gagal\":true,\"sisa\":0}"; }
    }

    private void masuk(JSONArray out, Set<String> ada, JSONArray a) throws JSONException {
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject k = rapikan(a.getJSONObject(i));
            String id = k.getString("id");
            if (!id.matches("UC[\\w-]{22}") || !ada.add(id)) continue;
            JSONObject t = a.getJSONObject(i).optJSONObject("status");
            out.put(k.put("id", "UU" + id.substring(2)).put("anak", tanda("UU" + id.substring(2)) == 1 || tanda("UU" + id.substring(2)) == 0 && t != null && t.optBoolean("madeForKids")).put("handle", a.getJSONObject(i).getJSONObject("snippet").optString("customUrl")));
        }
    }

    private long ikonGagal;

    /** Ikon semua kanal yang belum tersimpan diambil sekaligus, paling banyak 50 dalam satu permintaan. */
    public synchronized String loadIcon(String id, List<String> semua, long now) {
        String c = cachedIcon(id, now);
        if (c != null) return c;
        if (ikonGagal > 0 && now - ikonGagal < 60000L) return icon(id, "", now);
        try {
            StringBuilder q = new StringBuilder("UC" + id.substring(2));
            int n = 1;
            for (String x : semua) if (n < 50 && x.startsWith("UU") && !x.equals(id) && cachedIcon(x, now) == null) { q.append(",UC").append(x.substring(2)); n++; }
            JSONArray a = new JSONObject(api("channels?part=snippet&maxResults=50&id=" + e(q.toString()))).optJSONArray("items");
            for (int i = 0; a != null && i < a.length(); i++) {
                JSONObject k = rapikan(a.getJSONObject(i));
                icon("UU" + k.getString("id").substring(2), k.getString("icon"), now);
            }
        } catch (Exception e) { ikonGagal = now; }
        return icon(id, "", now);
    }

    /** {id:"UC...", title, icon} dari tautan kanal. */
    public JSONObject channel(String url) throws Exception {
        String p = url.substring(url.indexOf(".com/") + 5);
        if (p.startsWith("channel/")) return kanal("id=" + e(p.substring(8)));
        if (p.startsWith("@")) return kanal("forHandle=" + e(URLDecoder.decode(p, "UTF-8")));
        if (p.startsWith("user/")) return kanal("forUsername=" + e(p.substring(5)));
        throw new IOException("Tautan /c/ tidak didukung API");
    }

    private JSONObject kanal(String q) throws IOException, JSONException {
        JSONArray a = new JSONObject(api("channels?part=snippet&" + q)).optJSONArray("items");
        if (a == null || a.length() == 0) throw new IOException("Kanal tidak ditemukan");
        return rapikan(a.getJSONObject(0));
    }

    private static JSONObject rapikan(JSONObject k) throws JSONException {
        JSONObject n = k.getJSONObject("snippet"), t = n.optJSONObject("thumbnails"), m = t == null ? null : t.optJSONObject("medium");
        if (m == null && t != null) m = t.optJSONObject("default");
        return new JSONObject().put("id", k.getString("id")).put("title", n.optString("title")).put("icon", m == null ? "" : m.optString("url"));
    }
}
