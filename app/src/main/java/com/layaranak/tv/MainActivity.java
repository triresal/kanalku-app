package com.layaranak.tv;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;
import org.json.JSONObject;

public class MainActivity extends Activity {
    /** YouTube meminta pemutar tertanam menyebut identitas aplikasinya lewat Referer. */
    private static final String ORIGIN = "https://com.layaranak.tv";
    private WebView web;
    private FrameLayout root;
    private Core core;
    private Feed feed;
    private Status status;
    private Kanal kanal;
    private Hadir hadir;
    private Core.Store store;
    private volatile Unduh unduh;
    private volatile boolean aktif;
    private final java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(3);
    private volatile PhoneServer server;
    /** HP orang tua yang boleh mengontrol TV ini. */
    private Kendali kendali;
    /** Keadaan pemutar, dikirim halaman TV tiap detik. Angka unduhan: -2 belum, -1 gagal, 0-100 jalan, 101 siap dipasang. */
    private volatile String layar = "{}";
    private volatile int maju = -2;
    /** Dibuka lagi sesudah dihentikan Android di latar belakang: langsung ke halaman utama, tanpa pembuka. */
    private volatile boolean lanjutan;
    private boolean perluWeb;
    /** Hanya halaman kita yang tahu kunci ini; iframe YouTube tidak bisa memanggil jembatan. */
    private final String key = UUID.randomUUID().toString();

    private boolean pribadi() {
        try { getAssets().open("pribadi.txt").close(); return true; } catch (java.io.IOException e) { return false; }
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) { // HP berponi: latar mengisi seluruh layar, tanpa garis hitam di sisinya.
            WindowManager.LayoutParams l = getWindow().getAttributes();
            l.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(l);
        }
        lanjutan = b != null;
        final SharedPreferences p = getSharedPreferences("layar", MODE_PRIVATE);
        // Layar pertama langsung sewarna tema. Mesin web yang berat baru dibuat sesudah warnanya tampil.
        root = new FrameLayout(this);
        warnai(nomor(p.getString("opt:tema", "0")));
        setContentView(root);
        store = new Core.Store() {
            public String get(String k) { return p.getString(k, null); }
            public void put(String k, String v) { p.edit().putString(k, v).apply(); }
        };
        if (Build.VERSION.SDK_INT < 26) try {
            javax.net.ssl.HttpsURLConnection.setDefaultSSLSocketFactory(Sertifikat.pabrik(new String(asset("akar.pem"), "UTF-8")));
        } catch (Exception e) { /* tetap memakai daftar bawaan Android */ }
        feed = new Feed(store, kunciApi(), getPackageName(), sidik());
        status = new Status(store, pribadi());
        try { status.bawaan(new org.json.JSONArray(new String(asset("pesan.json"), "UTF-8"))); } catch (Exception e) { /* hanya pesan dari GitHub */ }
        String db = "";
        try { db = new String(asset("kanal.json"), "UTF-8"); } catch (IOException e) { /* hanya nama @ dan pencarian luas */ }
        kanal = new Kanal(store, db);
        hadir = new Hadir(store, namaVersi());
        core = new Core(store, new Core.Clock() {
            public long now() { return System.currentTimeMillis(); }
            public int menit() { java.util.Calendar k = java.util.Calendar.getInstance(); return k.get(java.util.Calendar.HOUR_OF_DAY) * 60 + k.get(java.util.Calendar.MINUTE); }
            public String day() { return hari(); }
        });
        kendali = new Kendali(store, new Core.Clock() {
            public long now() { return System.currentTimeMillis(); }
            public int menit() { return 0; }
            public String day() { return hari(); }
        }, core);
        terapkan();
        core.awal(kanal.awal());
        // Bila aplikasi mati dalam semenit pertama, anggap perangkatnya tidak kuat dan mulai dengan latar diam.
        if ("1".equals(p.getString("mulai", "0"))) p.edit().putString("lemah", "1").apply();
        core.setLemah(kecil() || "1".equals(p.getString("lemah", "0")));
        p.edit().putString("mulai", "1").commit();
        aman = new Runnable() { public void run() { p.edit().putString("mulai", "0").apply(); } };
        utas.postDelayed(aman, 60000);
        pool.execute(new Runnable() { public void run() { new Updates().bersihkan(); }});
        final Runnable buat = new Runnable() { public void run() { utas.removeCallbacks(this); if (web == null && !isFinishing()) buatWeb(p); } };
        root.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            public boolean onPreDraw() {
                root.getViewTreeObserver().removeOnPreDrawListener(this);
                utas.post(buat);
                return true;
            }
        });
        utas.postDelayed(buat, 1000);
    }

    /** Pengaturan dari kabar.json: batas, blokir darurat, dan kanal pilihan. */
    private void terapkan() {
        feed.atur(kanal, status.luas(), status.batasLuas());
        feed.jatah(status.batasBuka(), status.batasLain(), status.jamSimpan());
        try { core.jarakJauh(status.larang(), status.pilihan(hari())); } catch (org.json.JSONException e) { /* tetap memakai yang lama */ }
    }

    /** Warna layar sebelum halamannya tampil: Luar angkasa, Taman bunga, Dunia dino, Istana putri. */
    private static final int[] WARNA = {0xFF00205E, 0xFFD63F7E, 0xFF14603A, 0xFF6A3FB8};
    private static final String[] KELAS = {"", "tm bunga ", "tm dino ", "tm istana "};
    private static int nomor(String s) { return s.matches("[0-3]") ? s.charAt(0) - '0' : 0; }
    private void warnai(int tema) {
        int w = WARNA[tema];
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(w));
        root.setBackgroundColor(w);
        if (web != null) web.setBackgroundColor(w);
        // Android 12 ke atas: layar ikon dari Android ikut tema mulai pembukaan berikutnya.
        if (Build.VERSION.SDK_INT >= 31) getSplashScreen().setSplashScreenTheme(new int[]{R.style.App, R.style.AppBunga, R.style.AppDino, R.style.AppIstana}[tema]);
    }

    @android.annotation.SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void buatWeb(final SharedPreferences p) {
        int tema = core.opt("tema");
        try { web = new WebView(this); } catch (RuntimeException e) {
            android.widget.TextView t = new android.widget.TextView(this);
            t.setTextSize(24);
            t.setPadding(64, 64, 64, 64);
            t.setText("TV ini belum punya Android System WebView. Pasang atau perbarui lewat Play Store, lalu buka lagi KanalKu.");
            setContentView(t);
            return;
        }
        web.setBackgroundColor(WARNA[tema]);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSupportMultipleWindows(false);
        s.setTextZoom(100); // Ukuran huruf besar di setelan Android tidak menggeser tulisan dari tombolnya.
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            // Tidak ada tautan yang boleh membawa anak keluar dari aplikasi.
            // Iframe pemutar YouTube tetap boleh dimuat.
            @SuppressWarnings("deprecation")
            @Override public boolean shouldOverrideUrlLoading(WebView v, String u) {
                return !u.startsWith("https://www.youtube.com/embed/")
                    && !u.startsWith("https://www.youtube-nocookie.com/embed/");
            }
            // Mesin web dihentikan Android, biasanya karena RAM habis. Layarnya dibuka ulang, aplikasinya tidak ikut tertutup.
            @Override public boolean onRenderProcessGone(WebView v, android.webkit.RenderProcessGoneDetail d) {
                if (v != web) return true;
                // Di latar belakang itu wajar: Android sedang butuh RAM. Mesinnya dibuat lagi saat layarnya dibuka.
                if (!aktif) {
                    root.removeAllViews();
                    web = null;
                    v.destroy();
                    stopServer();
                    perluWeb = true;
                    return true;
                }
                boolean lagi = System.currentTimeMillis() - p.getLong("mesin", 0) < 60000L;
                p.edit().putLong("mesin", System.currentTimeMillis()).putString("lemah", "1").putString("mulai", "0").commit();
                root.removeAllViews();
                web = null;
                v.destroy();
                stopServer();
                if (lagi) finish(); else if (!isFinishing()) recreate();
                return true;
            }
        });
        // Tekan lama ditangani halaman sendiri, bukan menu bawaan WebView.
        web.setHapticFeedbackEnabled(false);
        web.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { return true; } });
        web.addJavascriptInterface(new Bridge(), "Layar");
        root.addView(web);
        try {
            String html = new String(asset("app.html"), "UTF-8").replace("__KEY__", key);
            if (tema > 0) html = html.replace("<body><div id=\"app\">", String.format("<body style=\"background:#%06x\"><div id=\"app\" class=\"%ssky\">", WARNA[tema] & 0xFFFFFF, KELAS[tema]));
            web.loadDataWithBaseURL(ORIGIN + "/", html, "text/html", "UTF-8", null);
        } catch (IOException e) { throw new RuntimeException(e); }
    }

    private final android.os.Handler utas = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable aman;

    private static String hari() { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date()); }

    /** RAM sampai sekitar 1,5 GB: gerakan latar dimatikan dari awal, tetap bisa dinyalakan orang tua. */
    private boolean kecil() {
        android.app.ActivityManager m = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
        android.app.ActivityManager.MemoryInfo i = new android.app.ActivityManager.MemoryInfo();
        m.getMemoryInfo(i);
        return m.isLowRamDevice() || i.totalMem < 1600L * 1024 * 1024;
    }

    @SuppressWarnings("deprecation")
    private int kode() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode; } catch (Exception e) { return 0; } }
    private String namaVersi() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; } }

    private void lapor(int p) { maju = p; js("App.unduhan(" + p + ")"); }

    /** Mengunduh versi baru. Pemasangannya tetap dikonfirmasi di layar Android. */
    private void unduhBaru() {
        final JSONObject b = status.baru(kode());
        if (b == null) { lapor(-1); return; }
        if (unduh != null) return;
        final Unduh u = unduh = new Unduh();
        new Thread(new Runnable() { public void run() {
            try {
                Updates up = new Updates();
                File f = up.berkas();
                if (u.ambil(b.getString("apk"), b.getString("sha256"), f, new Unduh.Lapor() { public void maju(int p) { lapor(p); } })
                    && !up.check(f).has("error")) {
                    if (unduh == u) { unduh = null; lapor(101); up.install(f); }
                    return;
                }
            } catch (Exception e) { /* tampil sebagai gagal */ }
            if (unduh == u) { unduh = null; lapor(-1); }
        }}).start();
    }

    /** Kunci YouTube Data API dipasang saat APK dibuat (assets/kunci-api.txt), bukan disimpan di repositori. */
    private String kunciApi() {
        try { return new String(asset("kunci-api.txt"), "UTF-8").trim(); } catch (IOException e) { return ""; }
    }

    /** Sidik SHA-1 tanda tangan APK, supaya kunci API bisa dibatasi hanya untuk aplikasi ini. */
    @SuppressWarnings("deprecation")
    private String sidik() {
        try {
            byte[] d = java.security.MessageDigest.getInstance("SHA-1").digest(getPackageManager()
                .getPackageInfo(getPackageName(), PackageManager.GET_SIGNATURES).signatures[0].toByteArray());
            StringBuilder b = new StringBuilder();
            for (byte x : d) b.append(String.format("%02X", x & 255));
            return b.toString();
        } catch (Exception e) { return ""; }
    }

    private byte[] asset(String n) throws IOException {
        InputStream in = getAssets().open(n);
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int r;
            while ((r = in.read(b)) > 0) o.write(b, 0, r);
            return o.toByteArray();
        } finally { in.close(); }
    }

    private void js(final String code) {
        runOnUiThread(new Runnable() { public void run() { if (web != null) web.evaluateJavascript(code, null); } });
    }

    private static String ip() {
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces()))
                if (n.isUp() && !n.isLoopback())
                    for (InetAddress a : Collections.list(n.getInetAddresses()))
                        if (a instanceof Inet4Address && a.isSiteLocalAddress()) return a.getHostAddress();
        } catch (Exception e) { /* tidak ada jaringan */ }
        return null;
    }

    /** Halaman HP baru hidup setelah ada HP yang disambungkan, dan hanya selama KanalKu tampil di TV. */
    private synchronized boolean hidupkan(boolean paksa) throws IOException {
        if (!status.fitur("hp") || !paksa && kendali.jumlah() == 0) { stopServer(); return false; }
        if (server == null) server = new PhoneServer(core, kendali, asset("hp.html"), new PhoneServer.YouTubeTitles(feed),
            new Runnable() { public void run() { js("App.refresh()"); } }, new Updates(), new Tv());
        return server.start() > 0;
    }

    private void hidupkanNanti() {
        pool.execute(new Runnable() { public void run() { try { if (aktif) hidupkan(false); } catch (IOException e) { /* coba lagi saat dibuka berikutnya */ } } });
    }

    /** Perintah dari HP, diteruskan ke halaman TV. */
    class Tv implements PhoneServer.Tv {
        /** Menunggu halaman TV selesai menjalankannya, supaya HP langsung menerima keadaan yang baru. */
        public void perintah(final JSONObject o) {
            final java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1);
            runOnUiThread(new Runnable() { public void run() {
                if (web == null) { l.countDown(); return; }
                if (o.optString("a").equals("atur")) warnai(core.opt("tema"));
                web.evaluateJavascript("window.App&&App.hp(" + o + ")", new android.webkit.ValueCallback<String>() { public void onReceiveValue(String v) { l.countDown(); } });
            }});
            try { l.await(1500, java.util.concurrent.TimeUnit.MILLISECONDS); } catch (InterruptedException e) { /* pakai keadaan terakhir */ }
        }

        public JSONObject keadaan() throws org.json.JSONException { return new JSONObject(layar); }

        public JSONObject update(String apa) throws org.json.JSONException {
            final Updates up = new Updates();
            JSONObject b = status.baru(kode());
            if (apa.equals("unduh") && b != null && unduh == null) { maju = 0; unduhBaru(); }
            if (apa.equals("batal")) { Unduh u = unduh; unduh = null; maju = -2; if (u != null) u.batalkan(); }
            if (apa.equals("pasang")) ulangPasang();
            return new JSONObject().put("ver", up.version()).put("baru", b == null ? "" : b.optString("nama")).put("isi", b == null || b.optJSONArray("isi") == null ? new org.json.JSONArray() : b.optJSONArray("isi")).put("maju", maju);
        }

        public org.json.JSONArray daftar() throws org.json.JSONException {
            org.json.JSONArray a = kanal.semua();
            for (int i = 0; i < a.length(); i++) { String c = feed.cachedIcon(a.getJSONObject(i).getString("id"), System.currentTimeMillis()); if (c != null) a.getJSONObject(i).put("icon", c); }
            return a;
        }

        public byte[] ikon(String nama) throws IOException { return asset("ikon" + nama + ".png"); }

        public void tersambung() { js("App.sambung()"); }
    }

    private void ulangPasang() {
        pool.execute(new Runnable() { public void run() {
            Updates u = new Updates();
            File f = u.berkas();
            try { if (f.exists() && !u.check(f).has("error")) { u.install(f); return; } } catch (Exception e) { /* unduh ulang */ }
            unduhBaru();
        }});
    }

    private synchronized void stopServer() { if (server != null) { server.stop(); server = null; } }

    class Bridge {
        @JavascriptInterface public String call(String k, String cmd, String a, String b) {
            if (!key.equals(k)) return "";
            try { return run(cmd, a, b); } catch (Exception e) { return "{\"error\":true}"; }
        }
    }

    /** Ikon kanal di daftar orang tua dan di Tambah kanal diminta bersama, 50 sekali jalan. */
    private java.util.List<String> semuaId() {
        java.util.List<String> r = core.ids();
        for (String x : kanal.ids()) if (!r.contains(x)) r.add(x);
        return r;
    }

    private synchronized String run(String cmd, String a, String b) throws Exception {
        final Updates up = new Updates();
        if (cmd.equals("state")) return new JSONObject().put("items", core.tampilan()).put("blokir", core.idBlokir()).put("larang", status.videoLarang()).put("left", core.left()).put("total", core.total()).put("limit", core.limitMin()).put("bed", core.bed()).put("lemah", core.lemah()).put("ringan", core.ringan()).put("anim", core.anim() && status.fitur("anim")).put("cc", core.opt("cc")).put("vol", core.opt("vol")).put("kec", core.opt("kec")).put("tema", core.opt("tema")).put("baru12", core.baru12()).put("hasPin", core.hasPin()).put("hp", status.fitur("hp") ? kendali.jumlah() : 0).put("akhir", core.diakhiri()).put("setuju", core.setuju()).put("sleep", core.sleeping()).put("layanan", status.isi(System.currentTimeMillis(), kode(), hari())).put("tunggu", up.tunggu()).put("boleh", up.boleh()).put("lama", Build.VERSION.SDK_INT < 26).put("depan", aktif).put("lanjutan", lanjutan).put("ver", new Updates().version() + (pribadi() ? " (pribadi)" : "")).toString();
        if (cmd.equals("tick")) { long l = core.tick(Integer.parseInt(a)); return core.sleeping() ? "0" : String.valueOf(l); }
        if (cmd.equals("habis")) return core.habis() ? "1" : "0";
        if (cmd.equals("limit")) { core.setLimit(Integer.parseInt(a)); return "true"; }
        if (cmd.equals("addTime")) { core.addTime(Integer.parseInt(a)); return "true"; }
        if (cmd.equals("remove")) { core.remove(a); return "true"; }
        if (cmd.equals("setuju")) { core.setujui(); return "true"; }
        if (cmd.equals("carikanal")) {
            final String q = a;
            final boolean luas = b.equals("1");
            pool.execute(new Runnable() { public void run() {
                js("App.temuan(" + JSONObject.quote(q) + "," + JSONObject.quote(feed.cari(q, luas)) + "," + (luas ? 1 : 0) + ")");
            }});
            return "true";
        }
        if (cmd.equals("tambah")) {
            JSONObject o = new JSONObject(b);
            if (!a.matches("UU[\\w-]{22}") || !feed.lolos(a) || core.dilarang(a)) return "false";
            String t = o.optString("title").trim();
            boolean ok = core.add("list", a, t.isEmpty() ? "Kanal" : t.length() > 90 ? t.substring(0, 90) : t, "");
            feed.icon(a, o.optString("icon"), System.currentTimeMillis());
            return String.valueOf(ok);
        }
        if (cmd.equals("daftar")) return new JSONObject().put("kanal", kanal.semua()).put("sisa", feed.sisaLuas()).toString();
        if (cmd.equals("kenal")) { core.kenal(); return "true"; }
        if (cmd.equals("tampil")) {
            if (a.isEmpty()) store.put("pilih0", "");
            return String.valueOf(core.tampil(a, b.equals("1")) || core.tampilPilihan(a, b.equals("1")));
        }
        if (cmd.equals("blokir")) { JSONObject o = new JSONObject(b); return String.valueOf(core.blokir(a, o.optString("title"), o.optString("kanal"))); }
        if (cmd.equals("buka")) { core.bukaBlokir(a); return "true"; }
        if (cmd.equals("blokiran")) {
            final java.util.List<String> l = core.judulLama();
            if (!l.isEmpty()) pool.execute(new Runnable() { public void run() {
                try { core.judulBaru(l, feed.judul(l)); js("App.blokiran()"); } catch (Exception e) { /* coba lagi nanti */ }
            }});
            return core.blokiran().toString();
        }
        if (cmd.equals("bed")) { core.setBed(Integer.parseInt(a)); return "true"; }
        if (cmd.equals("mark")) { int i = b.indexOf(' '); core.mark(a, b.substring(0, i), Integer.parseInt(b.substring(i + 1))); return "true"; }
        if (cmd.equals("last")) return core.last(a);
        if (cmd.equals("anim")) { core.setAnim(a.equals("1")); return "true"; }
        if (cmd.equals("check")) return new JSONObject().put("ok", core.check(a)).put("wait", core.lockedFor()).toString();
        if (cmd.equals("setPin")) { boolean ok = core.setPin(a, b); if (ok) kendali.putuskan(""); return String.valueOf(ok); }
        if (cmd.equals("teks")) return status.teks(a, System.currentTimeMillis());
        if (cmd.equals("cek")) {
            if ("1".equals(a)) status.minta();
            pool.execute(new Runnable() { public void run() {
                long t = System.currentTimeMillis();
                status.cek(t);
                terapkan();
                hidupkanNanti();
                js("App.layanan()");
                if (!pribadi()) hadir.lapor(hari(), t);
                kanal.segarkan(t, status);
                core.awal(kanal.awal());
            }});
            return "true";
        }
        if (cmd.equals("baca")) { status.baca(a, hari()); return "true"; }
        if (cmd.equals("nanti")) { status.nanti(Integer.parseInt(a), System.currentTimeMillis()); return "true"; }
        if (cmd.equals("unduh")) { unduhBaru(); return "true"; }
        if (cmd.equals("izin")) { runOnUiThread(new Runnable() { public void run() { new Updates().bukaIzin(); }}); return "true"; }
        if (cmd.equals("tungguBatal")) { store.put("tunggu", ""); return "true"; }
        if (cmd.equals("pasang")) { ulangPasang(); return "true"; }
        if (cmd.equals("unduhBatal")) { Unduh u = unduh; unduh = null; maju = -2; if (u != null) u.batalkan(); return "true"; }
        if (cmd.equals("opt")) { core.setOpt(a, Integer.parseInt(b)); if (a.equals("tema")) runOnUiThread(new Runnable() { public void run() { warnai(core.opt("tema")); } }); return "true"; }
        if (cmd.equals("nyala")) {
            final boolean n = "1".equals(a);
            runOnUiThread(new Runnable() { public void run() {
                if (n) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }});
            return "true";
        }
        if (cmd.equals("icon")) {
            final String id = a;
            String c = feed.cachedIcon(id, System.currentTimeMillis());
            if (c != null) return c;
            pool.execute(new Runnable() { public void run() {
                js("App.icon(" + JSONObject.quote(id) + "," + JSONObject.quote(feed.loadIcon(id, semuaId(), System.currentTimeMillis())) + ")");
            }});
            return "";
        }
        if (cmd.equals("more")) {
            final String id = a, next = b;
            pool.execute(new Runnable() { public void run() {
                js("App.more(" + JSONObject.quote(id) + "," + JSONObject.quote(feed.more(next)) + ")");
            }});
            return "true";
        }
        if (cmd.equals("feed")) {
            final String id = a;
            String c = feed.cached(id, System.currentTimeMillis());
            if (c != null) return c;
            pool.execute(new Runnable() { public void run() {
                String r = feed.load(id, System.currentTimeMillis());
                js("App.feed(" + JSONObject.quote(id) + "," + JSONObject.quote(r) + ")");
            }});
            return "";
        }
        if (cmd.equals("tv")) { layar = a; return "true"; }
        if (cmd.equals("akhir")) { core.akhiri(a.equals("1")); return "true"; }
        if (cmd.equals("hp")) { if (a.equals("putus1")) kendali.putus(b); if (a.equals("putus")) { kendali.putuskan(""); if (!b.equals("1")) hidupkan(false); } return kendali.daftar("").toString(); }
        if (cmd.equals("phoneOn")) {
            String ip = ip();
            if (!status.fitur("hp")) return "mati";
            if (ip == null || !hidupkan(true)) return "";
            return "http://" + ip + ":" + server.start() + "/#" + kendali.kodeBaru();
        }
        if (cmd.equals("phoneOff")) { kendali.tutupKode(); hidupkan(false); return "true"; }
        if (cmd.equals("exit")) {
            runOnUiThread(new Runnable() { public void run() { finish(); } });
            return "true";
        }
        return "";
    }

    /** Update dari HP. Pemasangannya tetap dikonfirmasi di layar Android. */
    class Updates implements PhoneServer.Updater {
        @SuppressWarnings("deprecation") private static final int SIG = PackageManager.GET_SIGNATURES;

        public File target() {
            js("App.status('Menerima file dari HP...')");
            return berkas();
        }

        File berkas() {
            // Android 6 ke bawah hanya bisa memasang dari alamat file biasa.
            File ext = Build.VERSION.SDK_INT < 24 ? getExternalCacheDir() : null;
            return ext != null ? new File(ext, "update.apk") : ApkProvider.file(MainActivity.this);
        }

        public String version() {
            try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; }
        }

        @SuppressWarnings("deprecation")
        public JSONObject check(File f) throws Exception {
            PackageManager m = getPackageManager();
            PackageInfo me = m.getPackageInfo(getPackageName(), SIG), p = m.getPackageArchiveInfo(f.getPath(), SIG);
            String no = null;
            if (p == null || !getPackageName().equals(p.packageName)) no = "File ini bukan APK KanalKu.";
            else if (p.signatures != null && p.signatures.length > 0 && !java.util.Arrays.equals(p.signatures, me.signatures)) no = "APK ini bukan buatan yang sama, jadi ditolak.";
            else if (p.versionCode < me.versionCode) no = "Versi " + p.versionName + " lebih lama dari yang ada di TV.";
            js("App.status(" + JSONObject.quote(no == null ? "Versi " + p.versionName + " diterima. Membuka pemasang..." : no) + ")");
            return no == null ? new JSONObject().put("ver", p.versionName) : new JSONObject().put("error", no);
        }

        /** Izin memasang aplikasi, cukup sekali: per aplikasi di Android 8 ke atas, "Sumber tidak dikenal" untuk semua di bawahnya. */
        @SuppressWarnings("deprecation")
        boolean boleh() {
            return Build.VERSION.SDK_INT >= 26 ? getPackageManager().canRequestPackageInstalls()
                : android.provider.Settings.Secure.getInt(getContentResolver(), "install_non_market_apps", 1) == 1;
        }

        /** Versi yang sudah siap tetapi masih menunggu izin. Dicatat, karena Android 11 ke atas menutup aplikasi saat izinnya diberikan. */
        String tunggu() {
            String[] v = String.valueOf(store.get("tunggu")).split(" ");
            if (v.length != 3) return "";
            try {
                long k = System.currentTimeMillis() - Long.parseLong(v[2]);
                return k >= 0 && k < 30 * 60000L && Integer.parseInt(v[0]) >= kode() && berkas().exists() ? v[1] : "";
            } catch (NumberFormatException e) { return ""; }
        }

        @SuppressWarnings("deprecation")
        public void install(File f) {
            maju = 101;
            PackageInfo p = getPackageManager().getPackageArchiveInfo(f.getPath(), 0);
            if (!boleh() && p != null) {
                store.put("tunggu", p.versionCode + " " + String.valueOf(p.versionName).replace(" ", "") + " " + System.currentTimeMillis());
                js("App.izin()");
            } else buka(f);
        }

        /** Membuka layar izinnya. Bila layar itu tidak ada, pemasang Android sendiri yang menanyakannya. */
        void bukaIzin() {
            aman.run();
            try {
                startActivity(Build.VERSION.SDK_INT >= 26 ? new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", Uri.parse("package:" + getPackageName()))
                    : new Intent("android.settings.SECURITY_SETTINGS"));
            }
            catch (RuntimeException e) { buka(berkas()); }
        }

        /** Berkas lama yang sudah terpasang atau tidak jadi dipasang. */
        void bersihkan() {
            File f = berkas();
            if (tunggu().isEmpty() && f.exists() && System.currentTimeMillis() - f.lastModified() > 3600000L) f.delete();
        }

        void buka(final File f) {
            store.put("tunggu", "");
            utas.postDelayed(new Runnable() { public void run() {
                Intent i = new Intent(Intent.ACTION_VIEW) // CLEAR_TASK: layar "Aplikasi terpasang" dari update sebelumnya tidak ikut muncul lagi.
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                f.setReadable(true, false);
                i.setDataAndType(Build.VERSION.SDK_INT >= 24 ? ApkProvider.URI : Uri.fromFile(f), "application/vnd.android.package-archive");
                aman.run(); // Android menutup aplikasi saat memasang; itu bukan tanda perangkatnya tidak kuat.
                try { startActivity(i); } catch (RuntimeException e) { js("App.status('Pemasang Android tidak bisa dibuka di perangkat ini.')"); lapor(102); }
            }}, server != null ? 1500 : 300); // Halaman HP perlu waktu untuk menerima jawabannya.
        }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int c = e.getKeyCode();
        String k = null;
        if (c == KeyEvent.KEYCODE_DPAD_UP) k = "up";
        else if (c == KeyEvent.KEYCODE_DPAD_DOWN) k = "down";
        else if (c == KeyEvent.KEYCODE_DPAD_LEFT || c == KeyEvent.KEYCODE_MEDIA_REWIND) k = "left";
        else if (c == KeyEvent.KEYCODE_DPAD_RIGHT || c == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) k = "right";
        else if (c == KeyEvent.KEYCODE_DPAD_CENTER || c == KeyEvent.KEYCODE_ENTER
              || c == KeyEvent.KEYCODE_NUMPAD_ENTER || c == KeyEvent.KEYCODE_BUTTON_A) k = "ok";
        else if (c == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || c == KeyEvent.KEYCODE_MEDIA_PLAY
              || c == KeyEvent.KEYCODE_MEDIA_PAUSE) k = "play";
        else if (c == KeyEvent.KEYCODE_BACK || c == KeyEvent.KEYCODE_ESCAPE || c == KeyEvent.KEYCODE_BUTTON_B) k = "back";
        else if (c >= KeyEvent.KEYCODE_0 && c <= KeyEvent.KEYCODE_9) k = String.valueOf(c - KeyEvent.KEYCODE_0);
        if (k == null || web == null) return super.dispatchKeyEvent(e);
        boolean arrow = k.equals("up") || k.equals("down") || k.equals("left") || k.equals("right");
        // Tombol OK dibedakan antara tekan biasa dan tekan lama.
        if (k.equals("ok")) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) web.evaluateJavascript("window.App&&App.tekan()", null);
            else if (e.getAction() == KeyEvent.ACTION_UP) web.evaluateJavascript("window.App&&App.lepas()", null);
            return true;
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN && (arrow || e.getRepeatCount() == 0))
            web.evaluateJavascript("window.App&&App.key('" + k + "')", null);
        return true;
    }

    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        if (f) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    // Keluar lewat tombol Home: video berhenti, dan area orang tua tertutup lagi.
    @Override protected void onStop() {
        super.onStop();
        if (web == null) return;
        final android.graphics.Bitmap f = foto;
        foto = null;
        web.evaluateJavascript("window.App&&App.pause()", new android.webkit.ValueCallback<String>() { public void onReceiveValue(String v) {
            if (!aktif && web != null && "1".equals(v)) tutupi(f);
        }});
        stopServer();
        web.onPause();
        aman.run();
    }

    /** Gambar layar terakhir. Android membuang gambar WebView di latar belakang, jadi saat kembali gambar ini menutupi sampai WebView selesai menggambar ulang. */
    private android.graphics.Bitmap foto;
    private android.widget.ImageView tirai;

    private void ambilFoto() {
        foto = null;
        if (Build.VERSION.SDK_INT < 26 || web == null || core.lemah() || root.getWidth() <= root.getHeight()) return;
        try {
            final android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(root.getWidth(), root.getHeight(), android.graphics.Bitmap.Config.RGB_565);
            android.view.PixelCopy.request(getWindow(), b, new android.view.PixelCopy.OnPixelCopyFinishedListener() {
                public void onPixelCopyFinished(int hasil) { if (hasil == android.view.PixelCopy.SUCCESS && !aktif) foto = b; }
            }, utas);
        } catch (RuntimeException e) { /* tanpa gambar penutup */ } catch (OutOfMemoryError e) { /* RAM sempit: tanpa gambar penutup */ }
    }
    private void tutupi(android.graphics.Bitmap b) {
        bukaTirai();
        if (b == null) return;
        tirai = new android.widget.ImageView(this);
        tirai.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        tirai.setImageBitmap(b);
        root.addView(tirai, new FrameLayout.LayoutParams(-1, -1));
    }
    private void bukaTirai() { if (tirai != null) { root.removeView(tirai); tirai = null; } }
    private void bukaTiraiNanti() {
        if (tirai == null) return;
        final android.widget.ImageView t = tirai;
        final Runnable buka = new Runnable() { public void run() { if (tirai == t) bukaTirai(); } };
        utas.postDelayed(buka, 1200); // Cadangan bila WebView tidak pernah mengabari.
        web.postVisualStateCallback(1, new WebView.VisualStateCallback() { public void onComplete(long id) { utas.postDelayed(buka, 150); } });
    }
    // RAM hampir habis: pemutar yang sedang tidak dipakai dibuang dulu.
    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (web != null && (level == TRIM_MEMORY_RUNNING_CRITICAL || level >= TRIM_MEMORY_BACKGROUND)) js("window.App&&App.hemat()");
    }
    @Override protected void onStart() {
        super.onStart();
        if (web == null && perluWeb) { perluWeb = false; lanjutan = true; buatWeb(getSharedPreferences("layar", MODE_PRIVATE)); return; }
        if (web == null) return;
        web.onResume();
        web.evaluateJavascript("window.App&&App.bangun()", null);
        bukaTiraiNanti();
    }
    // Kembali dari pengaturan izin: update yang tadi menunggu dilanjutkan. Di TV pengaturannya hanya panel di samping, jadi onStart tidak dipanggil.
    @Override protected void onResume() {
        super.onResume();
        aktif = true;
        hidupkanNanti();
        if (web != null) web.evaluateJavascript("window.App&&App.lanjut();window.App&&App.tenang&&App.tenang(0)", null);
    }
    @Override protected void onPause() {
        aktif = false;
        ambilFoto();
        if (web != null) web.evaluateJavascript("window.App&&App.tenang&&App.tenang(1)", null);
        super.onPause();
    }
    @Override protected void onDestroy() { utas.removeCallbacksAndMessages(null); pool.shutdownNow(); stopServer(); if (web != null) web.destroy(); super.onDestroy(); }
}
