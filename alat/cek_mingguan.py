"""Memeriksa semua kanal di kanal.json seminggu sekali, lalu menulis LAPORAN-KANAL.md. Daftar kanalnya tidak diubah.

Yang dicek: kanalnya masih ada, punya video, videonya boleh diputar di luar YouTube, dan kapan unggahan terakhirnya.
Memakai sekitar 130 unit, tanpa jatah pencarian."""
import json, os, sys
from datetime import datetime, timedelta, timezone
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import kanal

WIB = timezone(timedelta(hours=7))
BANYAK, LAMA = 10, 365


def periksa(daftar, kini):
    """{jenis: [(nama, id, keterangan)]}"""
    r = {k: [] for k in ('hilang', 'kosong', 'terkunci', 'berubah', 'lama')}
    ada, video, semua = set(), {}, {}
    for i in range(0, len(daftar), 50):
        ada |= {x['id'] for x in kanal.minta('channels?part=id&maxResults=50&id=' + ','.join(x[0] for x in daftar[i:i + 50]))}
    for x in daftar:
        if x[0] in ada: video[x[0]] = [(v['contentDetails']['videoId'], v['contentDetails'].get('videoPublishedAt', '')) for v in kanal.minta('playlistItems?part=contentDetails&maxResults=%d&playlistId=UULF%s' % (BANYAK, x[0][2:]))]
    ids = [v for l in video.values() for v, _ in l]
    for i in range(0, len(ids), 50):
        semua.update({v['id']: v['status'] for v in kanal.minta('videos?part=status&maxResults=50&id=' + ','.join(ids[i:i + 50]))})
    for x in daftar:
        k = (x[1], x[0])
        if x[0] not in ada: r['hilang'].append(k + ('Kanalnya tidak ditemukan',)); continue
        l = video[x[0]]
        if not l: r['kosong'].append(k + ('Tidak ada video biasa',)); continue
        s = [semua[v] for v, _ in l if v in semua]
        bisa = sum(bool(v.get('embeddable')) and v.get('privacyStatus') == 'public' for v in s)
        if bisa * 2 < len(l): r['terkunci'].append(k + ('%d dari %d video bisa diputar' % (bisa, len(l)),))
        anak = sum(bool(v.get('madeForKids')) for v in s)
        if (x + [0, 0])[4] == 1 and anak * 2 < len(s): r['berubah'].append(k + ('Hanya %d dari %d video bertanda untuk anak' % (anak, len(s)),))
        t = max(d for _, d in l)
        if t and (kini - datetime.fromisoformat(t.replace('Z', '+00:00'))).days > LAMA: r['lama'].append(k + ('Unggahan terakhir %s' % t[:10],))
    return r


JUDUL = {'hilang': 'Kanal hilang', 'terkunci': 'Videonya kebanyakan tidak bisa diputar', 'kosong': 'Tidak punya video', 'berubah': 'Berlabel "Untuk anak", tetapi tandanya berkurang', 'lama': 'Tidak ada video baru lebih dari setahun'}


def laporan(r, n, kini):
    penting = sum(len(r[k]) for k in ('hilang', 'terkunci', 'kosong', 'berubah'))
    b = ['# Laporan kanal', '', 'Diperiksa otomatis setiap Senin. Terakhir: %s WIB, %d kanal.' % (kini.astimezone(WIB).strftime('%d-%m-%Y pukul %H.%M'), n), '',
         '**%s**' % ('%d kanal perlu dilihat.' % penting if penting else 'Semua kanal baik.'), '']
    for k, j in JUDUL.items():
        if not r[k]: continue
        b += ['## ' + j, '', '| Kanal | Keterangan |', '| --- | --- |'] + ['| [%s](https://www.youtube.com/channel/%s) | %s |' % x for x in r[k]] + ['']
    b += ['Daftar kanal tidak diubah otomatis. Untuk menghapus atau mengganti kanal, buka [Daftar kanal](https://github.com/triresal/kanalku-app/actions/workflows/daftar-kanal.yml).', '']
    return '\n'.join(b), penting


if __name__ == '__main__':
    kini = datetime.now(timezone.utc)
    d = json.load(open(kanal.BERKAS, encoding='utf-8'))['kanal']
    try: r = periksa(d, kini)
    except ValueError as x: print('::error title=Belum bisa memeriksa::%s' % x); sys.exit(1)
    t, n = laporan(r, len(d), kini)
    with open('LAPORAN-KANAL.md', 'w', encoding='utf-8') as f: f.write(t)
    if os.environ.get('GITHUB_STEP_SUMMARY'): open(os.environ['GITHUB_STEP_SUMMARY'], 'a', encoding='utf-8').write(t)
    print('::%s title=Cek kanal::%s' % ('warning' if n else 'notice', '%d kanal perlu dilihat, buka LAPORAN-KANAL.md' % n if n else 'Semua kanal baik'))
