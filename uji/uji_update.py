#!/usr/bin/env python3
"""Mencoba update dari dalam aplikasi di emulator Android, dengan tombol remote seperti pengguna.

Butuh: emulator yang sudah menyala, build/update/KanalKu-1.{1,2,3}.apk dari alat/apk_uji_update.sh,
dan pip install websocket-client.

Urutannya: pasang 1.1 (dari kode rilis v1.1), pilih kanal, buat PIN, ganti tema dan waktu, buka Update, unduh 1.2 (sekali terputus,
lalu diulang), beri izin memasang di pengaturan Android, pasang, lalu pastikan versinya naik dan semua pengaturan
tetap ada. Setelah itu 1.3 dikirim lewat halaman HP, GitHub yang sebenarnya dicoba, dan 1.2 dipasang baru
untuk memeriksa langkah pertamanya: tema, persetujuan, PIN, lalu kanal.
GAMBAR=1 menulis tangkapan layar ke catatan sebagai base64.

Dengan argumen "github", yang diperiksa adalah apakah KanalKu 1.0, 1.1, dan 1.2 bisa membaca status dari GitHub di Android ini,
dan apa yang tampil sehari kemudian bila tidak bisa.
"""
import base64, hashlib, hmac, http.server, json, os, re, subprocess, sys, threading, time, urllib.parse, urllib.request
import xml.etree.ElementTree as ET
import websocket

P, DIR, PORT = 'com.layaranak.tv', 'build/update', 8123
LAYAR = os.path.join(DIR, 'layar'); os.makedirs(LAYAR, exist_ok=True)
gagal, nomor, SDK, hilang = [], [0], [0], []
SABAR = float(os.environ.get('SABAR', '1'))  # emulator yang lambat butuh waktu lebih lama


def adb(*a, t=90):
    r = subprocess.run(['adb', *a], capture_output=True, timeout=t)
    return (r.stdout + r.stderr).decode(errors='replace').replace('\r', '').strip()


def sh(*a, **k): return adb('shell', *a, **k)


def ok(x, n):
    print(('ok ' if x else 'GAGAL ') + n, flush=True)
    if not x: gagal.append(n)
    return x


def potret(n, jadi=None):
    nomor[0] += 1
    f = '%s/%02d_%s.png' % (LAYAR, nomor[0], n)
    try:
        if jadi: jadi.save(f)
        else: sh('screencap', '-p', '/data/local/tmp/l.png'); adb('pull', '/data/local/tmp/l.png', f)
    except subprocess.TimeoutExpired: return
    if os.environ.get('GAMBAR') and os.path.exists(f):
        import io
        from PIL import Image
        try: im = Image.open(f).convert('RGB')
        except Exception: return
        im.thumbnail((640, 640)); b = io.BytesIO(); im.save(b, 'JPEG', quality=45); t = base64.b64encode(b.getvalue()).decode()
        for i in range(0, len(t), 4000): print('GBR:%02d_%s:%s' % (nomor[0], n, t[i:i + 4000]), flush=True)


# ---- Server pengganti GitHub: mengalihkan seperti rilis GitHub, dan memutus unduhan pertama di tengah jalan ----
isi = {v: open('%s/KanalKu-%s.apk' % (DIR, v), 'rb').read() for v in ('1.2', '1.3')} if 'github' not in sys.argv else {}
sidik = {v: hashlib.sha256(b).hexdigest() for v, b in isi.items()}
kabar = {'status': 'aktif', 'terbaru': None, 'minimal': None, 'cari': {'luas': False, 'batas': 3}, 'threads': '', 'kabar': []}
minta, putus = [], [True]


def tawarkan(kode, nama, url, sha):
    kabar['terbaru'] = dict(kode=kode, nama=nama, apk=url, sha256=sha, persen=100, isi=['Contoh isi pertama', 'Contoh isi kedua'])


class Server(http.server.BaseHTTPRequestHandler):
    def log_message(self, *a): pass

    def do_GET(self):
        u = self.path.split('?')[0]; minta.append(u)
        if u == '/kabar.json':
            b = json.dumps(kabar).encode()
            self.send_response(200); self.send_header('Access-Control-Allow-Origin', '*'); self.send_header('Content-Length', str(len(b))); self.end_headers(); self.wfile.write(b)
        elif u.endswith('/KanalKu-1.2.apk'):
            self.send_response(302); self.send_header('Location', '/aset/1.2.apk'); self.send_header('Content-Length', '0'); self.end_headers()
        elif u == '/aset/1.2.apk':
            b = isi['1.2']; self.send_response(200); self.send_header('Content-Length', str(len(b))); self.end_headers()
            if putus: putus.clear(); self.wfile.write(b[:len(b) * 2 // 5]); self.wfile.flush(); time.sleep(1); self.connection.close(); return
            for i in range(0, len(b), 65536): self.wfile.write(b[i:i + 65536]); time.sleep(.05)
        else:
            self.send_response(404); self.send_header('Content-Length', '0'); self.end_headers()


# ---- Aplikasinya: keadaan dibaca lewat DevTools, semua tindakan memakai tombol sungguhan ----
ws = [None]


def pid():
    for l in sh('ps').split('\n') + sh('ps -A').split('\n'):
        k = l.split()
        if len(k) > 2 and k[-1] == P: return k[1]
    return ''


def sambung(batas=60):
    akhir = time.time() + batas
    while time.time() < akhir:
        try:
            if ws[0]: ws[0].close(); ws[0] = None  # DevTools hanya melayani satu sambungan
            n = pid()
            if n:
                adb('forward', 'tcp:9222', 'localabstract:webview_devtools_remote_' + n)
                l = [x for x in json.load(urllib.request.urlopen('http://127.0.0.1:9222/json', timeout=5)) if x.get('type', 'page') == 'page']
                ws[0] = websocket.create_connection(l[0]['webSocketDebuggerUrl'], timeout=20, suppress_origin=True)
                if ev('!!(window.App&&document.querySelector(".s"))'): return True
        except Exception as e: terakhir = e
        time.sleep(1)
    print('tidak tersambung', locals().get('terakhir'), '| proses:', pid() or 'TIDAK ADA', '| tampil:', depan())
    if not hilang and not pid():
        hilang.append(1); potret('proses_hilang'); print('--- catatan Android'); print('\n'.join([x for x in adb('logcat', '-d', '-t', '4000').split('\n') if re.search('FATAL|AndroidRuntime|libc  |DEBUG   |layaranak|lowmemorykiller|lmkd|am_kill|chromium|RenderProcess', x)][-60:])[-9000:])
    return False


def ev(js):
    for i in (0, 1):
        try:
            ws[0].send(json.dumps({'id': 1, 'method': 'Runtime.evaluate', 'params': {'expression': js, 'returnByValue': True}}))
            while True:
                r = json.loads(ws[0].recv())
                if r.get('id') == 1: return r['result'].get('result', {}).get('value')
        except Exception:
            if i or not sambung(20): return None


layar = lambda: ev("(document.querySelector('.s.on')||{}).id")
fokus = lambda: ev("(document.querySelector('.f')||{}).textContent") or ''
teks = lambda q: ev("(document.querySelector(%s)||{}).innerText||''" % json.dumps(q)) or ''


def tunggu(f, batas=30, n=''):
    akhir = time.time() + batas * SABAR
    while time.time() < akhir:
        if f(): return True
        time.sleep(.4)
    if n: print('  belum:', n, '| layar', layar(), '| fokus', fokus()[:60])
    return False


TOMBOL = dict(up=19, down=20, left=21, right=22, ok=23, back=4)


def tekan(*a):
    for x in a: sh('input', 'keyevent', str(TOMBOL[x] if x in TOMBOL else 7 + int(x))); time.sleep(.25)


def ke(q, batas=45):
    """Berjalan dengan panah sampai fokus ada di elemen itu."""
    lama = None
    for _ in range(batas):
        r = ev("(function(){var f=document.querySelector('.f'),t=document.querySelector(%s);if(!f||!t)return 'tidak ada';if(f===t)return 'ok';var a=f.getBoundingClientRect(),b=t.getBoundingClientRect();return [b.left+b.width/2-a.left-a.width/2,b.top+b.height/2-a.top-a.height/2,a.height,f.textContent]})()" % json.dumps(q))
        if r == 'ok': return True
        if not isinstance(r, list): time.sleep(.5); continue
        dx, dy, t, n = r
        tegak = abs(dy) > max(20, t * .45)
        if (dx, dy) == lama: tegak = not tegak  # mentok: coba arah lain
        lama = (dx, dy)
        tekan(('down' if dy > 0 else 'up') if tegak else ('right' if dx > 0 else 'left'))
    return False


def versi():
    m = re.search(r'versionCode=(\d+)', sh('dumpsys', 'package', P)); return int(m.group(1)) if m else 0


# ---- Layar Android di luar aplikasi: pemasang dan izinnya ----
def simpul():
    sh('uiautomator', 'dump', '/data/local/tmp/ui.xml'); x = sh('cat', '/data/local/tmp/ui.xml'); r = []
    try: pohon = ET.fromstring(x[x.index('<?xml'):])
    except Exception: return r
    for n in pohon.iter('node'):
        b = list(map(int, re.findall(r'-?\d+', n.get('bounds', '')))) or [0, 0, 0, 0]
        r.append(dict(t=(n.get('text') or n.get('content-desc') or '').strip(), p=n.get('package'), x=(b[0] + b[2]) // 2, y=(b[1] + b[3]) // 2, c=n.get('checkable') == 'true', on=n.get('checked') == 'true', e=n.get('enabled') == 'true', k=n.get('class', '')))
    return r


def sentuh(n): sh('input', 'tap', str(n['x']), str(n['y'])); time.sleep(1.5)


def depan():
    """Paket yang sedang tampil di layar."""
    m = re.search(r'(?:mResumedActivity|topResumedActivity|ResumedActivity)[^\n]*? ([\w.]+)/', sh('dumpsys', 'activity', 'activities')); return m.group(1) if m else ''


def boleh(): return 'allow' in sh('cmd', 'appops', 'get', P, 'REQUEST_INSTALL_PACKAGES') if SDK[0] >= 26 else sh('settings', 'get', 'secure', 'install_non_market_apps') == '1'


def beri_izin(batas=90):
    """Menghidupkan KanalKu di pengaturan "Install unknown apps", lalu Kembali, seperti petunjuk di layar."""
    akhir = time.time() + batas * SABAR
    if SDK[0] < 26: ok(tunggu(lambda: 'settings' in depan(), 15), 'pengaturan keamanan terbuka'); potret('pengaturan_lama'); sh('settings', 'put', 'secure', 'install_non_market_apps', '1'); return boleh()
    while time.time() < akhir and not boleh():
        L = simpul(); print('  pengaturan:', ' | '.join(n['t'] for n in L if n['t'])[:600], flush=True)
        nama = [n for n in L if n['t'] == P or n['t'] == 'KanalKu']; saklar = [n for n in L if n['c'] and not n['on']]
        if not L or not (nama or saklar): time.sleep(2); continue
        potret('pengaturan_izin')
        if len(saklar) == 1: sentuh(saklar[0])
        elif nama: sentuh(nama[0])
        time.sleep(1.5)
    potret('izin_diberikan'); return boleh()


def pasang(kode, batas=240):
    """Mengikuti pemasang Android sampai versinya naik. Mengembalikan langkah yang dilalui."""
    akhir, langkah, lalu, diam = time.time() + batas * SABAR, [], '', 0
    while time.time() < akhir:
        if versi() == kode: return langkah
        L = simpul(); T = [n for n in L if n['t']]
        def ada(p): return next((n for n in T if re.fullmatch(p, n['t'], re.I)), None)
        semua = ' | '.join(n['t'] for n in T)
        if semua != lalu: print('  layar Android:', depan(), semua[:300], flush=True); diam = 0
        lalu = semua; diam += 1
        tombol = ada('INSTALL|UPDATE|Install anyway|Continue')
        if tombol and tombol['p'] != P: potret('pemasang'); sentuh(tombol); langkah.append('pasang')
        elif depan() != P and diam == 8:
            potret('tertutup'); langkah.append('KanalKu dibuka lagi'); sh('am', 'start', '-n', P + '/.MainActivity')
        time.sleep(1.5)
    potret('tidak_terpasang'); return langkah + ['WAKTU HABIS']


def izin_lalu_pasang(kode, sdk):
    if not boleh():
        ok(tunggu(lambda: 'Izinkan memasang' in teks('#vbx'), 60, 'halaman izin'), 'halaman izin memasang tampil di TV'); potret('halaman_izin'); lama = pid()
        ok(fokus() == 'Buka pengaturan', 'fokus di Buka pengaturan'); tekan('ok'); time.sleep(2); ok(beri_izin(), 'izin diberikan di pengaturan Android'); sh('input', 'keyevent', '4'); time.sleep(2)
        print('  sesudah izin: proses', 'sama' if pid() == lama else 'ditutup Android', '| tampil:', depan(), flush=True)
    l = pasang(kode); print('  langkah:', l); return versi() == kode


def tutup_macet():
    """Emulator yang lambat menampilkan kotak "isn't responding" milik aplikasi lain di atas KanalKu."""
    for _ in range(6):
        if 'Application Not Responding' not in sh('dumpsys', 'window', 'windows'): return
        n = next((x for x in simpul() if re.fullmatch('Close app|Tutup aplikasi|Wait', x['t'], re.I)), None); print('  kotak macet milik aplikasi lain ditutup')
        sentuh(n) if n else sh('input', 'keyevent', '66'); time.sleep(4)


def buka():
    sh('am', 'start', '-n', P + '/.MainActivity')
    siap = sambung(90) and tunggu(lambda: layar() not in (None, '', 'buka'), 40, 'aplikasi terbuka')
    tutup_macet(); tekan('up'); return siap  # sesudah layar disentuh, Android menelan satu tombol panah pertama


def warna_awal():
    """Tema Taman bunga: dari ikon ditekan sampai pembuka, tidak boleh ada layar biru."""
    from PIL import Image
    sh('input', 'keyevent', '3'); time.sleep(2); sh('am', 'force-stop', P); time.sleep(2); C = []
    sh('rm -f /data/local/tmp/w*.png; i=100; while [ $i -lt 130 ]; do screencap -p /data/local/tmp/w$i.png; [ $i = 100 ] && am start -n %s/.MainActivity >/dev/null; i=$((i+1)); done' % P, t=240)
    for i in range(100, 130):
        f = '%s/awal_%d.png' % (LAYAR, i); adb('pull', '/data/local/tmp/w%d.png' % i, f)
        if os.path.exists(f): C.append(Image.open(f).convert('RGB').resize((160, 90)))
    def jenis(im):
        D = im.tobytes(); n = len(D) / 3.0; b = k = 0
        for q in range(0, len(D), 3):
            r, g, u = D[q], D[q + 1], D[q + 2]; b += u > r + 40 and r < 40 and g < 60; k += r > 180 and g < 110 and 90 < u < 180
        return 'biru' if b / n > .5 else 'pink' if k / n > .4 else 'lain'
    J = [jenis(c) for c in C]; print('  warna awal per potret:', ' '.join(J)); m = Image.new('RGB', (6 * 160, 5 * 90))
    for i, c in enumerate(C): m.paste(c, ((i % 6) * 160, i // 6 * 90))
    potret('warna_awal', m); ok('pink' in J and 'biru' not in J, 'warna awal pink, tanpa layar biru')


def masuk_menu(baru=False):
    """baru = layar "Yang baru" harus tampil. Hanya sekali, saat menu pertama dibuka sesudah update dari 1.1."""
    ok(ke('#home .pk'), 'tombol Orang tua tercapai dengan panah'); tekan('ok'); tunggu(lambda: layar() == 'pin', 10, 'PIN'); tekan(*'1234')
    tunggu(lambda: layar() in ('parent', 'baru12'), 15, 'menu'); ada = layar() == 'baru12'
    if baru or ada: ok(ada == baru, 'layar Yang baru ' + ('tampil sekali sesudah update' if baru else 'tidak tampil lagi'))
    if ada: potret('yang_baru'); ok(ke('#baru12 [data-f=b12n]'), 'Nanti tercapai'); tekan('ok')
    return ok(tunggu(lambda: layar() == 'parent', 15, 'menu'), 'menu orang tua terbuka dengan PIN 1234')


def main():
    sdk = SDK[0] = int(sh('getprop', 'ro.build.version.sdk') or 0); print('Android', sh('getprop', 'ro.build.version.release'), 'API', sdk, sh('getprop', 'ro.product.model'))
    print('WebView', re.findall(r'(?:Current WebView package|versionName)[^\n]*', sh('dumpsys', 'webviewupdate') + '\n' + sh('dumpsys', 'package', 'com.android.webview') + '\n' + sh('dumpsys', 'package', 'com.google.android.webview'))[:3])
    s = http.server.ThreadingHTTPServer(('0.0.0.0', PORT), Server); threading.Thread(target=s.serve_forever, daemon=True).start()
    sh('settings', 'put', 'global', 'window_animation_scale', '0'); sh('settings', 'put', 'global', 'hide_error_dialogs', '1'); sh('settings', 'put', 'secure', 'immersive_mode_confirmations', 'confirmed'); sh('settings', 'put', 'system', 'screen_off_timeout', '1800000')
    if sdk < 26: sh('settings', 'put', 'secure', 'install_non_market_apps', '0')
    adb('uninstall', P); print(adb('install', DIR + '/KanalKu-1.1.apk', t=240)); ok(versi() == 31, '1.1 terpasang')

    # Pertama dibuka
    if sdk >= 35: time.sleep(60)  # tunggu emulator selesai menyiapkan diri
    if not ok(buka(), 'aplikasi terbuka'): potret('tidak_terbuka'); print(adb('logcat', '-d', '-t', '300')[-6000:]); return
    print('WebView', ev('navigator.userAgent')); ok(layar() == 'awal', 'layar persetujuan'); potret('persetujuan'); tekan('ok')
    ok(tunggu(lambda: layar() == 'pin', 10, 'pin'), 'membuat PIN'); tekan(*'12341234'); ok(tunggu(lambda: layar() == 'edit', 15, 'edit'), 'memilih kanal')
    ok(ke('[data-f=semua]'), 'Pilih semua tercapai'); tekan('ok'); ok(ke('[data-f=selesai]'), 'Selesai tercapai'); tekan('ok'); ok(tunggu(lambda: layar() == 'home', 10, 'home'), 'halaman utama'); potret('halaman_utama')
    # Layar pembuka ditahan sebentar supaya sempat dipotret di mesin web lama
    ev("(function(){var S=window.setTimeout;window.setTimeout=function(f,t){return S(f,t===2400||t===1500?9000:t)};App.mulai();window.setTimeout=S;return 1})()"); time.sleep(3); potret('pembuka'); ok(layar() == 'buka', 'layar pembuka'); tekan('ok'); ok(tunggu(lambda: layar() == 'home', 10, 'home'), 'pembuka dilewati dengan tombol'); tekan('up')

    # Pengaturan yang harus tetap ada sesudah update
    masuk_menu(); ok(ke('[data-f=limit][data-a="120"]'), '2 jam tercapai'); tekan('ok'); ok(ke('[data-f=tema]'), 'Tampilan tercapai'); tekan('ok'); tunggu(lambda: layar() == 'tema', 5); tekan('right', 'ok', 'back')
    ok(tunggu(lambda: layar() == 'parent', 5) and ev("document.getElementById('app').className.indexOf('bunga')>=0"), 'tema Taman bunga dipilih')
    warna_awal()
    ok(buka(), 'aplikasi terbuka lagi'); masuk_menu()
    ok(teks('#uu') == 'Versi 1.1', 'ubin Update: ' + teks('#uu')); ok(ke('[data-f=versi]'), 'ubin Update tercapai dengan panah'); tekan('ok')
    ok(tunggu(lambda: 'sudah versi terbaru' in teks('#vbx'), 25, 'periksa versi'), 'belum ada versi baru: ' + teks('#vbx h1')); potret('sudah_terbaru')

    # 1.2 terbit
    tawarkan(32, '1.2', 'http://10.0.2.2:%d/triresal/kanalku-app/releases/download/v1.2/KanalKu-1.2.apk' % PORT, sidik['1.2'])
    tekan('back'); tunggu(lambda: layar() == 'parent', 5); ke('[data-f=versi]'); tekan('ok'); ok(tunggu(lambda: 'Versi 1.2 sudah ada' in teks('#vbx'), 25, 'versi baru'), 'versi 1.2 ditemukan'); potret('versi_baru')
    ok(fokus() == 'Perbarui', 'fokus di Perbarui'); tekan('ok'); ok(tunggu(lambda: 'Belum berhasil' in teks('#vbx'), 60, 'putus'), 'unduhan terputus dijelaskan'); potret('terputus')
    ok(fokus() == 'Coba lagi', 'fokus di Coba lagi'); tekan('ok'); ok(tunggu(lambda: re.search('siap dipasang|Izinkan memasang', teks('#vbx')) or versi() == 32, 90, 'unduh'), 'unduhan ulang selesai dan sidiknya cocok')
    ok(izin_lalu_pasang(32, sdk), 'UPDATE 1.1 KE 1.2 TERPASANG DARI DALAM APLIKASI'); time.sleep(3); potret('terpasang')

    # Sesudah update
    sh('input', 'keyevent', '3'); time.sleep(2); ok(buka() and tunggu(lambda: layar() == 'home', 20, 'home'), '1.2 terbuka langsung di halaman utama, tidak mengulang persetujuan'); potret('sesudah_update')
    ok(ev("document.querySelectorAll('#homeG .k').length") == 30 and ev("document.getElementById('app').className.indexOf('bunga')>=0"), '30 kanal dan tema tetap ada'); masuk_menu(True)
    ok(teks('#uu') == 'Versi 1.2' and ev("document.querySelector('[data-f=limit].sel').textContent") == '2 jam', 'versi 1.2, waktu 2 jam tetap ada'); potret('menu_1.2')

    # 1.3 dikirim lewat halaman HP, dengan izin yang dicabut dulu
    if sdk >= 26: sh('cmd', 'appops', 'set', P, 'REQUEST_INSTALL_PACKAGES', 'default'); time.sleep(2); sh('input', 'keyevent', '3'); time.sleep(1); buka(); tunggu(lambda: layar() == 'home', 20); masuk_menu()
    ok(ke('#parent [data-f=phone]'), 'Lewat HP tercapai')
    # Alamat di kode QR hanya ada sebagai gambar, jadi dicatat saat TV membuatnya.
    ev("(function(){var L=window.Layar;window.Layar={call:function(k,c,a,b){var r=L.call(k,c,a,b);if(c==='phoneOn')window.__alamat=r;return r}};return 1})()"); tekan('ok'); tunggu(lambda: layar() == 'phone', 10); time.sleep(1); alamat = ev('window.__alamat') or ''; m = re.fullmatch(r'http://[\d.]+:(\d{4,5})/?#([0-9a-f]{32})', alamat); ok(m, 'kode QR berisi alamat dan kunci')
    po, kode = m.groups() if m else ('8090', ''); adb('forward', 'tcp:8099', 'tcp:' + po)
    def kirim(jalur, b, h): return json.load(urllib.request.urlopen(urllib.request.Request('http://127.0.0.1:8099' + jalur, b, dict(h, **{'X-Layar-Anak': '1'})), timeout=90))
    def mac(k, x): return hmac.new(k.encode(), x.encode(), hashlib.sha256).hexdigest()
    def borang(jalur, **f): return kirim(jalur, urllib.parse.urlencode(f).encode(), {'Content-Type': 'application/x-www-form-urlencoded'})
    # Sama seperti desain/hp.src.html: sambungkan dengan kunci QR, buktikan PIN, lalu tanda tangani kirimannya.
    try:
        hid = '0123456789abcdef'; k = mac(kode, 'hp|' + hid); borang('/sambung', id=hid, nama='HP Uji', m=mac(k, 'sambung'))
        acak = borang('/tantang', id=hid)['r']; borang('/buka', id=hid, m=mac(k, 'pin|%s|1234' % acak)); ok(True, 'HP tersambung dan PIN diterima')
        r = kirim('/update', isi['1.3'], {'X-Id': hid, 'X-Nomor': '1', 'X-Bukti': mac(mac(k, 'sesi|' + acak), '1|unggah|%d' % len(isi['1.3'])), 'Content-Type': 'application/octet-stream'})
    except Exception as e: r = {'error': repr(e)}
    ok(r.get('ver') == '1.3', 'APK 1.3 diterima dari HP ' + json.dumps(r)); ok(izin_lalu_pasang(33, sdk), 'UPDATE 1.2 KE 1.3 TERPASANG LEWAT HP')

    # Mesin web dimatikan paksa, seperti saat RAM habis: KanalKu harus terbuka lagi sendiri
    if sdk >= 26:
        sh('input', 'keyevent', '3'); time.sleep(2); buka(); tunggu(lambda: layar() == 'home', 20); lama = pid()
        for m in ({'method': 'Page.crash'}, {'method': 'Page.navigate', 'params': {'url': 'chrome://crash'}}):
            try: ws[0].send(json.dumps(dict(m, id=2)))
            except Exception: pass
        time.sleep(6); ok(pid() == lama and depan() == P and sambung(60) and tunggu(lambda: layar() == 'home', 40, 'home'), 'mesin web mati: KanalKu terbuka lagi sendiri'); potret('mesin_web')

    # Sakelar: dihentikan dari jauh, lalu dihidupkan lagi
    sh('input', 'keyevent', '3'); time.sleep(2); kabar.update(status='berhenti', pesan='Contoh pesan berhenti.'); buka()
    ok(tunggu(lambda: layar() == 'rehat' and 'Contoh pesan berhenti.' in teks('#rd'), 40, 'rehat'), 'sakelar: aplikasi berhenti dan pesannya tampil'); potret('berhenti'); kabar.update(status='aktif', pesan='')
    tekan('ok'); ok(tunggu(lambda: layar() == 'home', 40, 'home lagi'), 'sakelar: hidup lagi lewat Coba lagi'); ok(minta.count('/hitung/download/hitung/hadir-1.1.txt') == 1 and minta.count('/hitung/download/hitung/pasang-1.1.txt') == 1, 'perangkat ini dihitung tepat sekali')

    # GitHub yang sebenarnya: berkas rilis proyek lain, supaya hitungan unduhan KanalKu tidak berubah
    u, sha = os.environ.get('GITHUB_URL_UJI'), os.environ.get('GITHUB_SHA_UJI')
    if u:
        sh('input', 'keyevent', '3'); time.sleep(2); buka(); tunggu(lambda: layar() == 'home', 20); tawarkan(34, '1.4', u, sha); masuk_menu(); ke('[data-f=versi]'); tekan('ok'); ok(tunggu(lambda: 'Versi 1.4 sudah ada' in teks('#vbx'), 25), 'tawaran dari GitHub'); tekan('ok')
        ok(tunggu(lambda: 'Belum berhasil' in teks('#vbx'), 120, 'unduh github'), 'berkas yang bukan APK KanalKu ditolak')
        adb('root'); time.sleep(3); f = os.path.join(DIR, 'github.bin'); print([adb('pull', d % P, f)[-120:] for d in ('/data/data/%s/cache/update.apk', '/storage/emulated/0/Android/data/%s/cache/update.apk') if not os.path.exists(f)]); b = open(f, 'rb').read() if os.path.exists(f) else subprocess.run(['adb', 'exec-out', 'run-as', P, 'cat', 'cache/update.apk'], capture_output=True).stdout
        ok(hashlib.sha256(b).hexdigest() == sha, 'UNDUHAN DARI GITHUB UTUH DI ANDROID INI (%d byte)' % len(b)); potret('github')
    pasang_baru()


def pasang_baru():
    """1.2 di perangkat yang belum pernah memakai KanalKu: pilih tema, setuju, buat PIN, pilih kanal."""
    kabar['terbaru'] = None; adb('uninstall', P); print(adb('install', DIR + '/KanalKu-1.2.apk', t=240)); ok(versi() == 32, '1.2 terpasang baru')
    if not ok(buka(), '1.2 baru terbuka'): return
    ok(layar() == 'tema', 'langkah 1: pilih tema'); ok(ke('#tema [data-f=pt][data-a="2"]'), 'Dunia dino tercapai'); tekan('ok'); potret('langkah_tema')
    ok(ke('#tmb'), 'Lanjut tercapai'); tekan('ok'); ok(tunggu(lambda: layar() == 'awal', 10, 'awal'), 'langkah 2: persetujuan'); potret('langkah_setuju')
    ok(ke('#awal [data-f=setuju]'), 'Setuju tercapai'); tekan('ok'); ok(tunggu(lambda: layar() == 'pin', 10, 'pin'), 'langkah 3: PIN'); tekan(*'12341234')
    ok(tunggu(lambda: layar() == 'edit', 15, 'edit'), 'langkah 4: pilih kanal'); ok(ke('#edit [data-f=semua]'), 'Pilih semua tercapai'); tekan('ok'); ok(ke('#edit [data-f=selesai]'), 'Selesai tercapai'); tekan('ok')
    ok(tunggu(lambda: layar() == 'home', 10, 'home') and ev("document.querySelectorAll('#homeG .k').length") == 30 and ev("document.getElementById('app').classList.contains('dino')"), 'PASANG BARU 1.2: 30 kanal dengan tema Dunia dino'); potret('pasang_baru')
    masuk_menu()


def simpanan(k):
    m = re.search(r'<string name="%s">(.*?)</string>' % k, sh('run-as', P, 'cat', '/data/data/%s/shared_prefs/layar.xml' % P), re.S); return m.group(1) if m else ''


def jam(detik):
    """Memajukan jam perangkat. Cara menulisnya berbeda di tiap Android."""
    sh('settings', 'put', 'global', 'auto_time', '0'); t = time.gmtime(int(sh('date', '+%s') or time.time()) + detik); tuju = int(time.mktime(t) - time.timezone)
    for c in (['date', '-u', '@%d' % tuju], ['date', '-u', time.strftime('%m%d%H%M%Y.%S', t)], ['date', '-u', '-s', time.strftime('%Y%m%d.%H%M%S', t)]):
        sh(*c)
        if abs(int(sh('date', '+%s') or 0) - tuju) < 120: return True
    return False


def github():
    print('Android', sh('getprop', 'ro.build.version.release'), 'API', sh('getprop', 'ro.build.version.sdk')); adb('root'); time.sleep(4); adb('wait-for-device')
    for v, k in (('1.0', ('stIsi', 'stGagal', 'stKali')), ('1.1', ('kbIsi', 'kbGagal', 'kbKali')), ('1.2', ('kbIsi', 'kbGagal', 'kbKali'))):
        adb('uninstall', P); print(adb('install', '%s/asli-%s.apk' % (DIR, v), t=240)[-60:])
        for _ in range(8): sh('am', 'start', '-n', P + '/.MainActivity'); time.sleep(9); sh('input', 'keyevent', '3'); time.sleep(1.5)
        a, g, n = (simpanan(x) for x in k); print('KanalKu', v, '| status terbaca:', a[:60].replace('\n', ' ') or 'TIDAK', '| gagal sejak:', g, '| kali:', n)
        if v != '1.0': ok('aktif' in a, 'KANALKU %s MEMBACA STATUS DARI GITHUB DI ANDROID INI' % v)
        else: print('KETERANGAN 1.0:', 'terbaca' if 'aktif' in a else 'TIDAK TERBACA')
        print('jam maju 25 jam:', jam(25 * 3600)); sh('am', 'force-stop', P); sh('am', 'start', '-n', P + '/.MainActivity'); time.sleep(14); sambung(); s = layar(); print('KanalKu', v, 'sehari kemudian: layar', s, '|', teks('.s.on')[:120].replace('\n', ' ')); potret('sehari_%s' % v)
        if v != '1.0': ok(s and s != 'rehat', 'KANALKU %s TETAP BISA DIPAKAI SEHARI KEMUDIAN' % v)


try: github() if 'github' in sys.argv else main()
except Exception as e:
    import traceback; traceback.print_exc(); potret('galat'); gagal.append(repr(e))
print('permintaan:', {u: minta.count(u) for u in dict.fromkeys(minta)})
print('SEMUA LOLOS' if not gagal else 'GAGAL %d: %s' % (len(gagal), gagal)); sys.exit(bool(gagal))
