package com.layaranak.tv;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONException;
import org.json.JSONObject;

/** Halaman di HP orang tua, untuk HP di Wi-Fi yang sama. Baru hidup setelah ada HP yang disambungkan, dan hanya selama KanalKu dibuka.
    Isi TV dan perintah hanya dilayani untuk HP yang lolos di Kendali. */
public class PhoneServer {
    public interface Titles { JSONObject lookup(String type, String id) throws IOException; JSONObject channel(String url) throws Exception;
        /** Ikon kanal yang tampil di TV. fresh = ikon yang baru didapat, atau kosong. */
        String icon(String id, String fresh);
        /** true bila tontonan ini belum ditandai untuk anak oleh YouTube. */
        boolean perluDicek(String type, String id); }

    /** Update aplikasi: folder penampung, pemeriksaan APK, dan pemasangan. */
    public interface Updater { java.io.File target(); JSONObject check(java.io.File apk) throws Exception; void install(java.io.File apk); String version(); }

    /** Layar TV: menerima perintah pemutar, dan memberi tahu keadaannya. */
    public interface Tv { void perintah(JSONObject o); JSONObject keadaan() throws JSONException;
        /** apa: "lihat", "unduh", "batal", atau "pasang". Hasilnya {ver, baru, isi, maju}. */
        JSONObject update(String apa) throws JSONException;
        /** 110 kanal pilihan. */
        org.json.JSONArray daftar() throws JSONException;
        /** Ikon PNG untuk layar utama HP. nama = tema dan ukuran, misalnya 2-512. */
        byte[] ikon(String nama) throws IOException;
        /** HP baru saja tersambung. */
        void tersambung(); }

    private final Core core;
    private final byte[] page;
    private final Titles titles;
    private final Runnable changed;
    private final Updater updater;
    /** Warna latar halaman HP di tiap tema. */
    private static final String[] DASAR = {"#00205e", "#a8195a", "#0f4a2c", "#43238a"};
    private static final int MAX_APK = 80000000;
    private final Kendali kendali;
    private final Tv tv;
    private ServerSocket ss;
    private final java.util.concurrent.atomic.AtomicInteger ramai = new java.util.concurrent.atomic.AtomicInteger();

    public PhoneServer(Core core, Kendali kendali, byte[] page, Titles titles, Runnable changed, Updater updater, Tv tv) {
        this.core = core; this.kendali = kendali; this.page = page; this.titles = titles; this.changed = changed; this.updater = updater; this.tv = tv;
    }

    public synchronized int start() throws IOException {
        if (ss != null) return ss.getLocalPort();
        ServerSocket t;
        try { t = new ServerSocket(8090); } catch (IOException e) { t = new ServerSocket(0); }
        ss = t;
        final ServerSocket me = t;
        Thread th = new Thread(new Runnable() { public void run() {
            while (!me.isClosed()) {
                try {
                    final Socket k = me.accept();
                    k.setSoTimeout(8000);
                    if (ramai.get() >= 16) { k.close(); continue; }
                    ramai.incrementAndGet();
                    new Thread(new Runnable() { public void run() {
                        try { serve(k); } catch (Exception e) { /* koneksi putus */ }
                        finally { ramai.decrementAndGet(); try { k.close(); } catch (IOException e) { /* abaikan */ } }
                    }}).start();
                } catch (IOException e) { /* ditutup */ }
            }
        }});
        th.setDaemon(true);
        th.start();
        return t.getLocalPort();
    }

    public synchronized void stop() {
        if (ss != null) try { ss.close(); } catch (IOException e) { /* abaikan */ }
        ss = null;
    }

    private static String line(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        int c;
        while ((c = in.read()) != -1 && c != '\n') {
            if (c != '\r') sb.append((char) c);
            if (sb.length() > 8192) throw new IOException("baris terlalu panjang");
        }
        return sb.toString();
    }

    private void serve(Socket k) throws Exception {
        InputStream in = k.getInputStream();
        String[] req = line(in).split(" ");
        if (req.length < 2) return;
        int len = 0, n = 0;
        boolean ours = false, apel = false;
        String h, host = "", asal = "", id = "", nomor = "", bukti = "";
        while (!(h = line(in)).isEmpty()) {
            if (++n > 100) return;
            String l = h.toLowerCase(java.util.Locale.US);
            if (l.startsWith("content-length:")) len = Integer.parseInt(l.substring(15).trim());
            if (l.startsWith("x-layar-anak:")) ours = true;
            if (l.startsWith("user-agent:")) apel = l.matches(".*(iphone|ipad|ipod|macintosh).*");
            if (l.startsWith("host:")) host = l.substring(5).trim();
            if (l.startsWith("origin:")) asal = l.substring(7).trim();
            if (l.startsWith("x-id:")) id = l.substring(5).trim();
            if (l.startsWith("x-nomor:")) nomor = l.substring(8).trim();
            if (l.startsWith("x-bukti:")) bukti = l.substring(8).trim();
        }
        // Hanya alamat angka di Wi-Fi rumah, supaya situs lain tidak bisa menyamar sebagai halaman ini.
        if (!host.matches("[\\d.]{7,15}(:\\d{1,5})?") || !asal.isEmpty() && !asal.equals("http://" + host)) { json(k, 404, new JSONObject()); return; }
        // Halamannya langsung menunjuk ikon tema yang dipakai, karena browser membacanya saat halaman dibuka.
        if (req[0].equals("GET") && req[1].equals("/")) {
            int t = core.opt("tema");
            send(k, 200, "text/html", new String(page, "UTF-8").replace("/ikon-0-", "/ikon-" + t + "-").replace("/app-0.json", "/app-" + t + (apel ? "i" : "") + ".json").getBytes("UTF-8"));
            return;
        }
        if (req[0].equals("GET") && req[1].matches("/ikon-[0-3]-(192|512)\\.png")) { send(k, 200, "image/png", tv.ikon(req[1].substring(6, 11))); return; }
        // Android: pintasannya terbuka seperti aplikasi, tanpa bilah alamat. iPhone tetap di Safari, karena aplikasi web di sana punya simpanan sendiri sehingga sambungan HP hilang.
        if (req[0].equals("GET") && req[1].matches("/app-[0-3]i?\\.json")) {
            int t = req[1].charAt(5) - '0';
            org.json.JSONArray a = new org.json.JSONArray();
            for (String z : new String[]{"192", "512"}) for (String p : new String[]{"any", "maskable"})
                a.put(new JSONObject().put("src", "/ikon-" + t + "-" + z + ".png").put("sizes", z + "x" + z).put("type", "image/png").put("purpose", p));
            json(k, 200, new JSONObject().put("id", "/").put("name", "KanalKu").put("short_name", "KanalKu").put("description", "Kontrol KanalKu di TV dari HP orang tua").put("lang", "id").put("start_url", "/").put("scope", "/")
                .put("display", req[1].contains("i.json") ? "browser" : "standalone").put("theme_color", DASAR[t]).put("background_color", DASAR[t]).put("icons", a));
            return;
        }
        if (req[0].equals("POST") && req[1].equals("/update") && ours) { update(k, in, len, kendali.sah(id, nomor, "unggah|" + len, bukti)); kendali.disentuh(id); return; }
        // Tajuk khusus mencegah situs lain di peramban HP mengirim perintah ke TV.
        if (!req[0].equals("POST") || !ours || len < 0 || len > 16384) { json(k, 404, new JSONObject()); return; }
        byte[] b = new byte[len];
        for (int off = 0; off < len; ) {
            int r = in.read(b, off, len - off);
            if (r < 0) return;
            off += r;
        }
        Map<String, String> f = new HashMap<String, String>();
        // mentah: tanda tangan dihitung dari isi yang persis sama dengan yang dikirim.
        String mentah = "";
        for (String p : new String(b, "UTF-8").split("&")) {
            int i = p.indexOf('=');
            if (i > 0) f.put(p.substring(0, i), URLDecoder.decode(p.substring(i + 1), "UTF-8"));
            if (p.startsWith("c=")) mentah = p.substring(2);
        }
        JSONObject o = new JSONObject();
        if (req[1].equals("/sambung")) {
            boolean ok = kendali.sambung(f.get("id"), f.get("nama"), f.get("m"));
            if (ok) tv.tersambung();
            json(k, ok ? 200 : 403, ok ? o : o.put("error", "Kode ini sudah tidak berlaku. Pindai kode yang baru di TV."));
            return;
        }
        if (req[1].equals("/tantang")) {
            String r = kendali.tantang(f.get("id"));
            json(k, r == null ? 403 : 200, r == null ? o.put("asing", true) : o.put("r", r).put("tunggu", core.lockedFor()).put("tema", core.opt("tema")));
            return;
        }
        if (req[1].equals("/buka")) {
            int r = kendali.buka(f.get("id"), f.get("m"));
            json(k, r == 1 ? 200 : 403, r == 1 ? o : o.put("salah", r == 0).put("tunggu", core.lockedFor()));
            return;
        }
        if (!req[1].equals("/p")) { json(k, 404, o); return; }
        if (!kendali.sah(f.get("id"), f.get("n"), mentah, f.get("m"))) { json(k, 403, o.put("kunci", true)); return; }
        try { perintah(k, f.get("id"), f.get("n"), new JSONObject(f.get("c")), o); } catch (JSONException e) { json(k, 400, o.put("error", "Perintah tidak dikenal.")); }
    }


    /** Perintahnya daftar tetap. Yang tidak ada di sini ditolak. */
    private void perintah(Socket k, String id, String nomor, JSONObject c, JSONObject o) throws Exception {
        String a = c.getString("a");
        if (c.optBoolean("s", true)) kendali.disentuh(id);
        if (a.equals("lihat")) { json(k, 200, keadaan(o)); return; }
        if (a.equals("kunci")) { kendali.kunci(id); json(k, 200, o); return; }
        if (a.matches("jeda|lompat|geser|vol|bisu|kec|menu|akhir|lanjut")) {
            JSONObject p = new JSONObject().put("a", a);
            if (c.has("v")) p.put("v", a.equals("akhir") ? c.getString("v").replaceAll("\\W", "") : c.getDouble("v"));
            if (a.equals("menu")) p.put("p", core.pin());
            if (a.equals("lanjut")) core.akhiri(false);
            tv.perintah(p);
            json(k, 200, keadaan(o));
            return;
        }
        // Remote: hanya tombol arah, OK, Kembali, dan Beranda di dalam KanalKu.
        if (a.equals("tombol") && c.getString("v").matches("up|down|left|right|ok|back|home")) { tv.perintah(new JSONObject().put("a", a).put("v", c.getString("v"))); json(k, 200, keadaan(o)); return; }
        // Tulisan untuk kotak pencarian yang sedang terbuka di TV. b = tombol Cari di keyboard HP.
        if (a.equals("teks")) { String v = c.getString("v").replaceAll("[\\p{Cntrl}<>]", " "); tv.perintah(new JSONObject().put("a", a).put("v", v.length() > 40 ? v.substring(0, 40) : v).put("b", c.optBoolean("b"))); json(k, 200, keadaan(o)); return; }
        if (a.equals("sisa")) { core.aturSisa(c.getInt("v")); ubah("waktu"); json(k, 200, keadaan(o)); return; }
        if (a.equals("waktu")) { core.ubahWaktu(Math.max(-60, Math.min(60, c.getInt("v")))); if (c.getInt("v") > 0) core.akhiri(false); ubah("waktu"); json(k, 200, keadaan(o)); return; }
        if (a.equals("limit")) { core.setLimit(c.getInt("v")); ubah("atur"); json(k, 200, keadaan(o)); return; }
        if (a.equals("bed")) { core.setBed(c.getInt("v")); ubah("atur"); json(k, 200, keadaan(o)); return; }
        if (a.equals("tema")) { core.setOpt("tema", c.getInt("v")); ubah("atur"); json(k, 200, keadaan(o)); return; }
        if (a.equals("kanal")) { json(k, 200, state(o)); return; }
        if (a.equals("daftar")) { json(k, 200, o.put("daftar", tv.daftar())); return; }
        if (a.equals("link")) { add(k, c.getString("v"), o); return; }
        if (a.equals("tambah")) {
            org.json.JSONArray d = tv.daftar();
            String x = c.getString("v");
            for (int i = 0; i < d.length(); i++) if (d.getJSONObject(i).getString("id").equals(x)) core.add("list", x, d.getJSONObject(i).getString("title"), "");
            changed.run();
            json(k, 200, state(o));
            return;
        }
        if (a.equals("hapus")) { core.remove(c.getString("v")); changed.run(); json(k, 200, state(o)); return; }
        if (a.equals("urut")) {
            java.util.List<String> l = new java.util.ArrayList<String>();
            for (int i = 0; i < c.getJSONArray("v").length(); i++) l.add(c.getJSONArray("v").getString(i));
            core.urutkan(l);
            changed.run();
            json(k, 200, state(o));
            return;
        }
        if (a.equals("pin")) { int r = kendali.gantiPin(id, nomor, c.getString("lama"), c.getString("baru")); json(k, 200, o.put("pin", r).put("tunggu", core.lockedFor())); return; }
        if (a.equals("hp")) { if (c.has("v")) kendali.putus(c.getString("v")); json(k, 200, o.put("hp", kendali.daftar(id))); return; }
        if (a.equals("update")) { json(k, 200, o.put("update", tv.update(c.optString("v", "lihat")))); return; }
        json(k, 400, o.put("error", "Perintah tidak dikenal."));
    }

    private void ubah(String a) throws JSONException { tv.perintah(new JSONObject().put("a", a)); }

    private JSONObject keadaan(JSONObject o) throws JSONException {
        return o.put("tv", tv.keadaan()).put("left", core.left()).put("total", core.total()).put("limit", core.limitMin()).put("bed", core.bed()).put("tidur", core.sleeping())
            .put("akhir", core.diakhiri()).put("tema", core.opt("tema")).put("ver", updater.version());
    }

    private void add(Socket k, String url, JSONObject o) throws Exception {
        JSONObject p = Core.parse(url), t = null;
        String title = "", thumb = "";
        String page = Core.channelPage(url);
        if (page != null && page.contains("/c/")) {
            json(k, 400, o.put("error", "Tautan lama ini tidak didukung. Buka kanalnya di YouTube, lalu salin tautan yang ada tanda @."));
            return;
        }
        if (page != null) {
            try { t = titles.channel(page); } catch (Exception e) { /* tanpa judul otomatis */ }
            if (p == null && t != null && t.optString("id").startsWith("UC"))
                p = new JSONObject().put("type", "list").put("id", "UU" + t.getString("id").substring(2));
            if (p == null) {
                json(k, 400, o.put("error", "Kanal ini belum bisa dibuka. Periksa tautan dan internet TV, lalu coba lagi."));
                return;
            }
        }
        if (p == null) {
            json(k, 400, o.put("error", url.contains("/shorts/") ? "Video Shorts tidak dipakai di KanalKu. Pilih video biasa atau kanalnya."
                : "Tautan ini belum bisa dipakai. Salin tautan kanal, playlist, atau video YouTube."));
            return;
        }
        if (page == null) try {
            t = titles.lookup(p.getString("type"), p.getString("id"));
            if (t == null) {
                json(k, 400, o.put("error", "YouTube tidak mengizinkan tontonan ini diputar di aplikasi lain. Coba yang lain."));
                return;
            }
            thumb = t.optString("thumbnail_url");
            if (!thumb.startsWith("https://")) thumb = "";
        } catch (IOException e) { /* tanpa judul otomatis */ }
        if (title.isEmpty() && t != null) title = t.optString("title");
        if (title.isEmpty()) title = page != null ? "Kanal" : p.getString("type").equals("list") ? "Playlist" : "Video";
        if (title.length() > 90) title = title.substring(0, 90);
        if (core.dilarang(p.getString("id"))) {
            json(k, 400, o.put("error", "Tontonan ini sedang diblokir KanalKu karena isinya belum cocok untuk anak."));
            return;
        }
        if (!core.add(p.getString("type"), p.getString("id"), title, thumb)) {
            json(k, 400, o.put("error", "Tontonan ini sudah ada di daftar."));
            return;
        }
        if (page != null && t != null) titles.icon(p.getString("id"), t.optString("icon"));
        changed.run();
        o.put("cek", titles.perluDicek(p.getString("type"), p.getString("id")));
        json(k, 200, state(o));
    }

    private JSONObject state(JSONObject o) throws Exception {
        org.json.JSONArray semua = core.tampilan(), a = new org.json.JSONArray();
        for (int i = 0; i < semua.length(); i++) {
            JSONObject x = semua.getJSONObject(i);
            if (x.optBoolean("sembunyi")) continue;
            a.put(x);
            String id = x.getString("id"), u = x.optString("thumb");
            if (x.getString("type").equals("video")) u = "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg";
            x.put("icon", u.isEmpty() ? titles.icon(id, "") : u);
        }
        return o.put("items", a).put("ver", updater.version()).put("tema", core.opt("tema"));
    }

    /** Menerima APK dari HP. Hanya KanalKu yang tidak lebih lama dari versi terpasang yang diteruskan ke Android. */
    private void update(Socket k, InputStream in, int len, boolean sah) throws Exception {
        JSONObject o = new JSONObject();
        if (!sah) { json(k, 403, o.put("kunci", true)); return; }
        if (len <= 0 || len > MAX_APK) { json(k, 400, o.put("error", "File ini bukan APK KanalKu.")); return; }
        final java.io.File f = updater.target();
        OutputStream out = new java.io.FileOutputStream(f);
        int left = len;
        try {
            byte[] b = new byte[32768];
            for (int r; left > 0 && (r = in.read(b, 0, Math.min(b.length, left))) > 0; left -= r) out.write(b, 0, r);
        } finally { out.close(); }
        if (left > 0) { f.delete(); return; }
        o = updater.check(f);
        if (o.has("error")) { f.delete(); json(k, 400, o); return; }
        json(k, 200, o);
        updater.install(f);
    }

    private static void json(Socket k, int code, JSONObject o) throws IOException {
        send(k, code, "application/json", o.toString().getBytes("UTF-8"));
    }

    private static void send(Socket k, int code, String type, byte[] body) throws IOException {
        OutputStream out = k.getOutputStream();
        out.write(("HTTP/1.1 " + code + " X\r\nContent-Type: " + type + (type.startsWith("image") ? "" : "; charset=utf-8") + "\r\nContent-Length: "
            + body.length + "\r\nCache-Control: no-store\r\nX-Frame-Options: DENY\r\nConnection: close\r\n\r\n").getBytes("UTF-8"));
        out.write(body);
        out.flush();
    }

    /** Judul dan gambar dari oEmbed resmi YouTube. null = tidak boleh disematkan / tidak ada. */
    public static class YouTubeTitles implements Titles {
        private final Feed feed;
        public YouTubeTitles(Feed feed) { this.feed = feed; }
        public JSONObject channel(String url) throws Exception { return feed.channel(url); }
        public boolean perluDicek(String type, String id) { return feed.perluDicek(type, id); }
        public String icon(String id, String fresh) { return feed.icon(id, fresh, System.currentTimeMillis()); }
        public JSONObject lookup(String type, String id) throws IOException {
            String u = "https://www.youtube.com/" + (type.equals("list") ? "playlist?list=" : "watch?v=") + id;
            HttpURLConnection c = (HttpURLConnection) new URL("https://www.youtube.com/oembed?format=json&url="
                + URLEncoder.encode(u, "UTF-8")).openConnection();
            c.setConnectTimeout(6000);
            c.setReadTimeout(6000);
            try {
                int r = c.getResponseCode();
                if (r == 400 || r == 401 || r == 403 || r == 404) return type.equals("list") ? new JSONObject() : null;
                if (r != 200) throw new IOException("HTTP " + r);
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] b = new byte[4096];
                int n;
                InputStream in = c.getInputStream();
                while ((n = in.read(b)) > 0) o.write(b, 0, n);
                return new JSONObject(o.toString("UTF-8"));
            } catch (org.json.JSONException e) { throw new IOException(e); }
            finally { c.disconnect(); }
        }
    }
}
