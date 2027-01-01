"""Uji alat/kanal.py tanpa internet."""
import copy, json, os, sys
os.chdir(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))); sys.path.insert(0, 'alat')
import kanal
A = {'@baru': 'UC' + 'b' * 22, '@dua': 'UC' + 'd' * 22, '@nussaofficialseries': 'UCV2jNjJEtO0Hr3b1Es3xPJg'}; Q = []
def minta(q):
    Q.append(q)
    if q.startswith('channels'):
        k, v = q.split('&')[-1].split('=', 1); v = kanal.urllib.parse.unquote(v); i = v if k == 'id' else A.get(v.lower())
        return [{'id': i, 'snippet': {'customUrl': '@x'}, 'statistics': {'subscriberCount': '9'}}] if i else []
    if q.startswith('playlist'): return [{'contentDetails': {'videoId': str(i)}} for i in range(5)]
    return [{'status': {'madeForKids': i > 0}} for i in range(5)]
kanal.minta = minta; kanal.BERKAS = 'uji/kanal_contoh.json'; D = json.load(open(kanal.BERKAS, encoding='utf-8'))
def ok(c, m):
    print('ok' if c else 'GAGAL', m)
    if not c: sys.exit(1)
def gagal(*a):
    o = copy.deepcopy(D)
    try: kanal.ubah(o, *a); return False
    except ValueError: return o == D
for t, h in {'https://www.youtube.com/@Baru?si=abc': 'forHandle=%40Baru', '@baru': 'forHandle=%40baru', 'baru': 'forHandle=%40baru', 'https://m.youtube.com/@baru/videos': 'forHandle=%40baru', 'https://www.youtube.com/channel/UC' + 'z' * 22 + '/videos': 'id=UC' + 'z' * 22, 'UC' + 'z' * 22: 'id=UC' + 'z' * 22, 'https://youtube.com/c/NamaLama': 'forHandle=%40NamaLama', 'https://www.youtube.com/user/lama': 'forUsername=lama'}.items(): ok(kanal.kueri(t) == h, 'tautan ' + t)
o = copy.deepcopy(D); r = kanal.ubah(o, 'Tambah atau ubah', 'https://www.youtube.com/@baru?si=ab=c', ' Kanal  "Baru" ', 'nama lain'); ok(o['kanal'][-1] == [A['@baru'], 'Kanal Baru', 'nama lain', 0, 1] and o['versi'] == D['versi'] + 1 and r[0][3:] == ('Untuk anak', 'Ditambahkan, nomor %d' % len(o['kanal'])), 'menambah satu kanal'); ok(json.loads(kanal.teks(o)) == o and kanal.teks(D) == open(kanal.BERKAS, encoding='utf-8').read(), 'bentuk berkas tetap sama')
r = kanal.ubah(o, 'Tambah atau ubah', '@baru', 'Kanal Ganti'); ok(o['kanal'][-1] == [A['@baru'], 'Kanal Ganti', 'nama lain', 0, 1] and len(o['kanal']) == len(D['kanal']) + 1 and r[0][4].startswith('Diperbarui'), 'mengubah nama tanpa dobel')
o = copy.deepcopy(D); kanal.ubah(o, 'Tambah atau ubah', '@baru=Nama Satu, @dua = Nama Dua'); ok([x[1] for x in o['kanal'][-2:]] == ['Nama Satu', 'Nama Dua'] and o['versi'] == D['versi'] + 1, 'dua sekaligus')
o = copy.deepcopy(D); kanal.ubah(o, 'Tambah atau ubah', '@baru', 'Kanal Baru', '', False); a = o['kanal'][-1][:]; kanal.ubah(o, 'Tambah atau ubah', '@baru', 'Kanal Baru'); ok(a[3:] == [1, 1] and o['kanal'][-1][3:] == [0, 1], 'tanda belum resmi bisa dipasang dan dilepas')
o = copy.deepcopy(D); kanal.ubah(o, 'Hapus', 'bluey'); kanal.ubah(o, 'Hapus', '@nussaofficialseries'); ok(len(o['kanal']) == len(D['kanal']) - 2 and not any(x[1] in ('Bluey', 'Nussa') for x in o['kanal']), 'menghapus lewat nama atau @')
N = 'UCV2jNjJEtO0Hr3b1Es3xPJg'; E = json.load(open('app/src/main/assets/kanal.json', encoding='utf-8')); ok(len(E['kanal']) >= 20 and 6 <= len(E['awal']) <= 48 and {*E['awal']} <= {x[0] for x in E['kanal']} and kanal.teks(E) == open('app/src/main/assets/kanal.json', encoding='utf-8').read(), 'daftar kanal utuh: %d kanal, %d kanal awal' % (len(E['kanal']), len(E['awal'])))
o = copy.deepcopy(E); r = kanal.ubah(o, 'Tambah atau ubah', '@baru', 'Kanal Baru', '', True, '31'); ok(o['kanal'][30][0] == A['@baru'] and len(o['kanal']) == len(E['kanal']) + 1 and r[0][4].endswith('nomor 31'), 'kanal baru di nomor urut 31'); kanal.ubah(o, 'Tambah atau ubah', '@baru', '', '', True, '2'); ok(o['kanal'][1][0] == A['@baru'] and len(o['kanal']) == len(E['kanal']) + 1, 'nomor urut bisa dipindah'); kanal.ubah(o, 'Tambah atau ubah', '@baru, @dua=Nama Dua', '', '', True, '5'); ok([x[0] for x in o['kanal'][4:6]] == [A['@baru'], A['@dua']], 'dua kanal berurutan')
o = copy.deepcopy(E); kanal.ubah(o, 'Tambah atau ubah', '@nussaofficialseries', 'Nussa Baru'); ok([x for x in o['kanal'] if x[0] == N][0][1:] == ['Nussa Baru', 'rara official', 0, 2], 'label yang sudah ditentukan tidak diganti')
o = copy.deepcopy(E); kanal.ubah(o, 'Jadikan kanal awal', 'Peppa Pig', '', '', True, '3'); ok(len(o['awal']) == len(E['awal']) + 1 and o['awal'][2] == [x[0] for x in E['kanal'] if x[1] == 'Peppa Pig'][0] and o['kanal'] == E['kanal'] and o['versi'] == E['versi'] + 1, 'menambah kanal awal'); kanal.ubah(o, 'Keluarkan dari kanal awal', 'nussa'); ok(N not in o['awal'] and len(o['awal']) == len(E['awal']) and len(o['kanal']) == len(E['kanal']), 'mengeluarkan kanal awal'); kanal.ubah(o, 'Hapus', 'Bing'); ok(len(o['awal']) == len(E['awal']) - 1 and len(o['kanal']) == len(E['kanal']) - 1, 'dihapus dari daftar: ikut keluar dari kanal awal')
D0, D = D, E; ok(gagal('Keluarkan dari kanal awal', 'Peppa Pig') and gagal('Jadikan kanal awal', 'tidak ada') and gagal('Tambah atau ubah', '@baru', 'X', '', True, 'atas') and gagal('Tambah atau ubah', '@baru', 'X', '', True, '0'), 'isian urutan yang salah ditolak'); D = D0
ok(gagal('Tambah atau ubah', '@tidakada', 'X') and gagal('Tambah atau ubah', '@baru') and gagal('Tambah atau ubah', '') and gagal('Tambah atau ubah', 'https://youtu.be/abcdefghijk', 'X') and gagal('Tambah atau ubah', '@baru', 'x' * 41) and gagal('Hapus', '@baru') and gagal('Tambah atau ubah', '@baru, @dua', 'Satu nama'), 'isian salah ditolak, daftar tidak berubah'); ok(not any('search' in q for q in Q), 'tanpa jatah pencarian')
import cek_mingguan as cm
from datetime import datetime, timezone
U = lambda c: 'UC' + c * 22; BIDANG = {'a': ('2027-01-01', 1, 1), 'b': ('2025-01-01', 1, 1), 'c': ('2027-01-01', 0, 1), 'd': ('2027-01-01', 1, 0)}
def minta2(q):
    v = q.split('&')[-1].split('=', 1)[1]
    if q.startswith('channels'): return [{'id': x} for x in v.split(',') if x != U('h')]
    if q.startswith('playlist'): return [{'contentDetails': {'videoId': '%svideo%05d' % (v[4], i), 'videoPublishedAt': BIDANG[v[4]][0] + 'T00:00:00Z'}} for i in range(10)] if v[4] in BIDANG else []
    return [{'id': x, 'status': {'embeddable': bool(BIDANG[x[0]][1]), 'privacyStatus': 'public', 'madeForKids': bool(BIDANG[x[0]][2])}} for x in v.split(',')]
kanal.minta = minta2; KN = datetime(2027, 1, 11, tzinfo=timezone.utc); R = cm.periksa([[U(c), c, '', 0, 1] for c in 'abcdhk'], KN); ok({k: [x[0] for x in v] for k, v in R.items()} == {'hilang': ['h'], 'kosong': ['k'], 'terkunci': ['c'], 'berubah': ['d'], 'lama': ['b']}, 'cek mingguan menemukan kanal bermasalah')
TX, NP = cm.laporan(R, 6, KN); ok(NP == 4 and '4 kanal perlu dilihat' in TX and 'Kanal hilang' in TX, 'laporan kanal'); ok('Semua kanal baik' in cm.laporan(cm.periksa([[U('a'), 'a', '', 0, 1]], KN), 1, KN)[0], 'semua kanal baik')
