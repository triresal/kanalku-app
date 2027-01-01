"""Menambah, mengubah, atau menghapus kanal di daftar pencarian KanalKu (app/src/main/assets/kanal.json).

Dijalankan dari Actions → Daftar kanal. Isian dibaca dari variabel lingkungan AKSI, KANAL, NAMA, KATA, RESMI, dan URUTAN.
Aplikasi versi 1.1 ke atas membaca daftar ini dari GitHub beberapa kali sehari, jadi tidak perlu rilis baru.
Yang disimpan hanya ID kanal dan nama yang ditulis sendiri. Memakai sekitar 3 unit per kanal, tanpa jatah pencarian."""
import json, os, re, sys, urllib.error, urllib.parse, urllib.request

BERKAS = 'app/src/main/assets/kanal.json'
MAKS_KANAL, MAKS_HURUF, MAKS_AWAL = 500, 60000, 48  # batas yang sama dengan Kanal.java
LABEL = {1: 'Untuk anak', 2: 'Cek dulu isinya'}
TAJUK = {'X-Android-Package': 'com.layaranak.tv', 'X-Android-Cert': '7745ACA5B8AEE0A5EDEAC42007D515237DEFE8E2'}


def minta(q):
    r = urllib.request.Request('https://www.googleapis.com/youtube/v3/' + q + '&key=' + os.environ['KUNCI_API'].strip(), headers=TAJUK)
    try: return json.load(urllib.request.urlopen(r, timeout=20)).get('items', [])
    except urllib.error.HTTPError as e:
        if e.code == 404: return []
        raise ValueError('YouTube menolak permintaan (%d). Coba lagi setelah pukul 15.00 WIB.' % e.code)


def kueri(t):
    """Tautan, nama @, atau ID menjadi parameter channels.list."""
    t = urllib.parse.unquote(t.strip())
    m = re.search(r'(?:^|/channel/)(UC[\w-]{22})(?:$|[/?])', t)
    if m: return 'id=' + m.group(1)
    if re.search(r'/(watch|shorts|playlist|live)\b|youtu\.be/', t): raise ValueError('Ini tautan video atau playlist, bukan kanal: ' + t)
    m = re.search(r'/user/([^/?\s]+)', t)
    if m: return 'forUsername=' + urllib.parse.quote(m.group(1))
    m = re.search(r'(?:^|/)@([^/?\s]+)', t) or re.search(r'youtube\.com/(?:c/)?([^/?\s@]+)', t) or re.fullmatch(r'([^\s/?@]+)', t)
    if not m: raise ValueError('Tulis tautan kanal atau nama @ kanalnya: ' + t)
    return 'forHandle=' + urllib.parse.quote('@' + m.group(1))


def pisah(kanal, nama, kata):
    """[(kanal, nama, kata)]. Beberapa sekaligus: @satu=Nama Satu, @dua=Nama Dua."""
    r = []
    for x in re.split(r'[,\n]+', kanal):
        if not x.strip(): continue
        # Tanda = di dalam tautan (?si=...) bukan pemisah nama.
        m = re.fullmatch(r'\s*(\S+?)\s*=\s*(.+)', x) if '?' not in x.split('=')[0] else re.fullmatch(r'\s*(\S+)\s+=\s*(.+)', x)
        r.append((m.group(1), m.group(2), '') if m else (x.strip(), '', ''))
    if len(r) == 1: r = [(r[0][0], r[0][1] or nama, kata)]
    elif nama.strip() or kata.strip(): raise ValueError('Untuk beberapa kanal sekaligus, tulis namanya di kolom kanal: @satu=Nama Satu, @dua=Nama Dua')
    if not r: raise ValueError('Kolom kanal belum diisi')
    return r


def rapi(t): return ' '.join(t.replace('"', '').split())


def label(uc):
    """Bagian video terbaru yang ditandai untuk anak, sama seperti yang dihitung aplikasi."""
    p = minta('playlistItems?part=contentDetails&maxResults=15&playlistId=UULF' + uc[2:])
    v = minta('videos?part=status&maxResults=50&id=' + ','.join(x['contentDetails']['videoId'] for x in p)) if p else []
    return 'Untuk anak' if v and sum(bool(x['status'].get('madeForKids')) for x in v) >= len(v) * .8 else 'Cek dulu isinya'


def cari(o, t):
    """Kanal di daftar menurut nama, ID, atau nama @."""
    sama = [x for x in o['kanal'] if x[1].lower() == t.lower() or x[0] == t]
    if not sama:
        c = minta('channels?part=id&' + kueri(t))
        sama = [x for x in o['kanal'] if c and x[0] == c[0]['id']]
    if not sama: raise ValueError('Tidak ada di daftar: ' + t)
    return sama[0]


def pindah(l, x, urutan):
    """Menaruh x di nomor urut itu, mulai dari 1. Tanpa nomor: tetap di tempatnya, atau paling belakang kalau baru."""
    if urutan is None:
        if x not in l: l.append(x)
        return
    if x in l: l.remove(x)
    l.insert(max(0, min(len(l), urutan - 1)), x)


def ubah(o, aksi, kanal, nama='', kata='', resmi=True, urutan=''):
    """Mengubah o di tempat dan mengembalikan baris ringkasan."""
    urutan = (urutan or '').strip()
    if urutan and (not urutan.isdigit() or not 1 <= int(urutan) <= MAKS_KANAL): raise ValueError('Nomor urut harus angka, mulai dari 1')
    n0 = int(urutan) if urutan else None
    hasil, awal = [], json.dumps(o)
    for t, n, k in pisah(kanal, nama, kata):
        n, k = rapi(n), rapi(k)
        u0 = None if n0 is None else n0 + len(hasil)
        if aksi != 'Tambah atau ubah':
            x = cari(o, t); a = o.setdefault('awal', [])
            if aksi == 'Hapus':
                o['kanal'].remove(x)
                if x[0] in a: a.remove(x[0])
                hasil.append((x[1], '-', '-', '-', 'Dihapus'))
            elif aksi == 'Jadikan kanal awal':
                pindah(a, x[0], u0)
                hasil.append((x[1], '-', '-', LABEL.get((x + [0, 0])[4], '-'), 'Kanal awal nomor %d' % (a.index(x[0]) + 1)))
            elif aksi == 'Keluarkan dari kanal awal':
                if x[0] not in a: raise ValueError('%s bukan kanal awal' % x[1])
                a.remove(x[0]); hasil.append((x[1], '-', '-', '-', 'Keluar dari kanal awal'))
            else: raise ValueError('Pilihan tidak dikenal: ' + aksi)
            continue
        c = minta('channels?part=snippet,status,statistics&' + kueri(t))
        if not c: raise ValueError('Kanal tidak ditemukan: %s. Buka kanalnya di YouTube, lalu salin nama @ atau tautannya.' % t)
        c = c[0]; ada = next((x for x in o['kanal'] if x[0] == c['id']), None)
        if not n and not ada: raise ValueError('Nama yang tampil belum ditulis untuk %s' % t)
        if len(n) > 40 or len(k) > 80: raise ValueError('Nama paling panjang 40 huruf dan kata lain 80 huruf')
        # Angka pertama 1 = belum dipastikan resmi, jadi muncul setelah kanal resmi. Angka kedua: 1 = untuk anak, 2 = perlu dicek.
        # Label yang sudah ditentukan pembuat KanalKu tidak diganti.
        l = ada[4] if ada and len(ada) > 4 else 0
        l = l or (1 if label(c['id']) == LABEL[1] else 2)
        tanda = [0 if resmi else 1, l]
        if ada: ada[1:] = [n or ada[1], k or ada[2]] + tanda; x = ada
        else: x = [c['id'], n, k] + tanda
        pindah(o['kanal'], x, u0)
        hasil.append((x[1], '[%s](https://www.youtube.com/channel/%s)' % (c['snippet'].get('customUrl') or 'buka', c['id']), c.get('statistics', {}).get('subscriberCount', '-'), LABEL[l], '%s, nomor %d' % ('Diperbarui' if ada else 'Ditambahkan', o['kanal'].index(x) + 1)))
    if o.get('awal') and not 6 <= len(o['awal']) <= MAKS_AWAL: raise ValueError('Kanal awal harus 6 sampai %d kanal' % MAKS_AWAL)
    if json.dumps(o) != awal: o['versi'] += 1
    if len(o['kanal']) > MAKS_KANAL or len(teks(o)) > MAKS_HURUF: raise ValueError('Daftarnya sudah penuh')
    return hasil


def teks(o): return '{"versi":%d,%s"kanal":[\n%s\n]}\n' % (o['versi'], '"awal":%s,' % json.dumps(o['awal']) if 'awal' in o else '', ',\n'.join(json.dumps(x, ensure_ascii=False) for x in o['kanal']))


if __name__ == '__main__':
    e = os.environ
    o = json.load(open(BERKAS, encoding='utf-8'))
    try: h = ubah(o, e['AKSI'], e.get('KANAL', ''), e.get('NAMA', ''), e.get('KATA', ''), e.get('RESMI') != 'Belum yakin', e.get('URUTAN', ''))
    except ValueError as x: print('::error title=Daftar belum diubah::%s' % x); sys.exit(1)
    with open(BERKAS, 'w', encoding='utf-8') as f: f.write(teks(o))
    r = '## %d kanal di daftar pencarian\n\n| Kanal | YouTube | Pelanggan | Label di aplikasi | Hasil |\n| --- | --- | ---: | --- | --- |\n' % len(o['kanal'])
    r += ''.join('| %s |\n' % ' | '.join(str(y).replace('|', '/') for y in x) for x in h) + '\nSampai ke aplikasi paling lama 6 jam. Buka tautannya dan pastikan itu kanal resminya.\n'
    if e.get('GITHUB_STEP_SUMMARY'): open(e['GITHUB_STEP_SUMMARY'], 'a', encoding='utf-8').write(r)
    for x in h: print('::notice title=%s::%s, %s' % (x[4], x[0], x[3]))
