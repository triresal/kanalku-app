"""Membuat app/src/main/assets dan gambar di res dari sumber di folder desain/.

Jalankan dari folder utama proyek: python3 alat/buat_aset.py"""
import os
os.chdir(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import base64,json,re,random
from PIL import Image
f={n:base64.b64encode(open('desain/huruf/%s.woff2'%n,'rb').read()).decode() for n in('kanalku-400','kanalku-700','fredoka-sisa-500','fredoka-sisa-700')}
d=json.load(open('desain/desain.json')); S=d['SPACE']
svg=lambda c,b,st='':'<svg class="%s" style="%s" width="1280" height="720" viewBox="0 0 1280 720" overflow="visible">%s</svg>'%(c,st,b)
g=re.findall(r'<g class="kedip" fill="(#\w+)"[^>]*>(.*?)</g>',S)
statis=S[S.index('<g fill="none"'):S.index('<g class="bumi"')]
apung=[re.sub(r'^<g[^>]*>|</g>$','',x) for x in re.findall(r'<g class="apung".*?</g>\n',S.replace('</svg>','')) for x in [x.strip()]]
sky='<div id="bg"><div class="t0">'+''.join(svg('kedip','<g fill="%s">%s</g>'%x,'animation-delay:-%.1fs'%(i*1.7)) for i,x in enumerate(g))+svg('',statis)+svg('bumi','<g fill="#3bb605">%s</g>'%d['land'])+\
 svg('or1','<g transform="rotate(-4 640 1290)">%s</g>'%d['ROK'])+svg('or2','<g transform="rotate(35 640 1290)">%s</g>'%d['SAT'])+\
 svg('jatuh','<path d="M1180 20L1270 -20" stroke="#fff" stroke-width="4" stroke-linecap="round"/><circle cx="1180" cy="20" r="6" fill="#fed505"/>')+''.join(svg('apung',x,'animation-delay:-%ds'%(3*i)) for i,x in enumerate(apung))+'</div><div class="t1">'+d['T1']['sky']+'</div></div>'
# Jalur roket dan kupu-kupu diturunkan, dan bintang di belakang jam, nama, timer, dan Orang tua dihilangkan supaya tulisannya bersih.
def bersih(s):
    s=s.replace('translate(640 50)','translate(640 262)'); s=re.sub(r'<circle cx="640" cy="1290" r="1240"/>','',s)
    def q(m): x,y=float(m.group(1)),float(m.group(2)); return '' if 50<y<185 and (60<x<270 or 460<x<820 or 830<x<1215) and float(m.group(3) or 0)<9 else m.group(0)
    i=s.index('class="bumi') if 'class="bumi' in s else len(s); return re.sub(r'<(?:circle|ellipse) cx="([\d.]+)" cy="([\d.]+)" r[x]?="([\d.]+)"[^>]*/>',q,s[:i])+s[i:]
B=lambda p:base64.b64encode(open(p,'rb').read()).decode()
import io
_o=io.BytesIO(); Image.open('desain/gambar/ikon.png').resize((168,168),Image.LANCZOS).save(_o,'WEBP',quality=90); IK=base64.b64encode(_o.getvalue()).decode()
# Roket, satelit, dan kupu-kupu lama diganti hiasan di desain/gerak.json.
sky=re.sub(r'<svg class="(?:or1|or2|jatuh|apung)".*?</svg>','',sky,flags=re.S)
i0=sky.index('<div class="t1">'); sky=bersih(sky[:i0])+bersih(sky[i0:])
random.seed(5)
star=lambda n,w,h:''.join('<circle cx="%d" cy="%d" r="%s" fill="%s"/>'%(random.randint(6,w),random.randint(6,h),random.choice([1.6,2.2,3]),random.choice(['#fff','#ffe88a','#a9d8f8'])) for _ in range(n))
hero='<svg class="t0" width="1280" height="272" viewBox="0 0 1280 272">'+star(46,1270,262)+'<circle cx="1010" cy="452" r="290" fill="#013a96"/><circle cx="1010" cy="452" r="268" fill="#008ff9"/><path d="M842 262c30-40 96-66 150-62c20 14-10 30-34 34s-30 34-60 38zM1060 214c40 4 100 30 130 58h-86c-30-10-56-34-44-58z" fill="#3bb605"/><circle cx="164" cy="136" r="118" fill="none" stroke="#5a86d8" stroke-width="3" stroke-dasharray="3 12" stroke-linecap="round"/></svg><svg class="putar t0" style="left:28px;top:0;transform-origin:136px 136px" width="272" height="272"><circle cx="136" cy="18" r="12" fill="#fed505"/><circle cx="136" cy="254" r="7" fill="#fb0628"/></svg>'
hpbg='<svg class="t0" viewBox="0 0 1280 720" preserveAspectRatio="xMidYMax slice">'+star(34,1270,96)+'<circle cx="640" cy="1890" r="1250" fill="#013a96"/><circle cx="640" cy="1890" r="1230" fill="#0261cf"/><circle cx="640" cy="1890" r="1212" fill="#008ff9"/></svg>'
rok='<g transform="translate(318 52) rotate(62) scale(.62)">'+re.sub(r'^<g[^>]*>','',d['ROK'],count=1)
hhero='<svg class="t0" width="390" height="150" viewBox="0 0 390 150">'+star(20,386,18)+'<circle cx="195" cy="640" r="532" fill="#013a96"/><circle cx="195" cy="640" r="523" fill="#0261cf"/><circle cx="195" cy="640" r="515" fill="#008ff9"/><g fill="#3bb605"><rect x="96" y="132" width="84" height="40" rx="20"/><rect x="236" y="136" width="90" height="40" rx="20"/></g><path d="M196 74Q262 40 392 62" fill="none" stroke="#5a86d8" stroke-width="2" stroke-dasharray="2 9" stroke-linecap="round"/>'+rok+'</svg>'
hud='<svg class="t0" width="1280" height="190">'+star(26,1270,180)+'</svg>'
CM={('Kastari Sentra' if a=='Kastari' else a):b for a,b in d['CH']}
def tanpa_bumi(s):
    i=s.index('</svg>'); a,b=s[:i],s[i:]
    a=re.sub(r'<circle cx="1010" cy="452"[^>]*/>|<path d="M842 262c[^>]*/>','',a)
    a=re.sub(r'<g transform="translate\([^"]*"><g fill="[^"]*">(?:<circle[^>]*/>)+</g><circle[^>]*/></g>','',a)
    return a+b
_bm=json.load(open('desain/gerak.json'))['bumi']; hero=tanpa_bumi(hero)+'<div class="b8 t0">'+_bm[0]+'</div>'
hero+=tanpa_bumi(d['T1']['hero'])+'<div class="b8 t1">'+_bm[1]+'</div>'; hud+=d['T1']['hud']; hpbg+=d['T1']['starhp']; hhero+=d['T1']['hhero']
# ---- Warna tema. Aturan CSS ditulis sekali dengan tanda ~n~, lalu halaman mengisinya dengan warna tema yang dipakai (tema 1 sampai 3).
W=['#012f84','#00205e','#013083','#012b78','#013a96','#c9dcff','#5a86d8','#1d468f','#fb0628','#fa0550','#4a5f8f','rgba(0,18,56,.75)']
PAL=[None,
 ['#b02a66','#a8195a','#a8195a','#b5245f','#c93a7c','#ffd9e8','#e58bb3','#c93a7c','#fed505','#5b1fa0','#8a4a66','rgba(70,8,38,.75)','#d63f7e','#4a0626','#8f1249','#ffc4dc','#f7bfd6'],
 ['#12502f','#0f4a2c','#0e4428','#115030','#1f7a48','#d3f5d8','#7cc795','#1f7a48','#fb0628','#fa0550','#4f6f5c','rgba(4,32,18,.75)','#14603a','#08301b','#0b3820','#c4f0cd','#b5e6c1'],
 ['#4a2790','#43238a','#4f2a9c','#4a2790','#6440b4','#eadcff','#b193ec','#6440b4','#fb0628','#fa0550','#65508f','rgba(32,10,70,.75)','#6a3fb8','#2a1259','#3c1f80','#e3d3ff','#dccbfa']]
# ~12~ latar halaman, ~13~ tinta di atas kuning, ~14~ lembar gelap, ~15~ ubin terpilih, ~16~ tulisan redup
KHUSUS={'#home .kps':'background:~1~','.b.pk':'background:#fff;color:~1~','#home .pk svg':'background:~1~','#home .pk.f svg':'box-shadow:0 0 0 5px ~12~,0 0 0 12px #fed505','#tkb':'box-shadow:0 0 0 4px ~12~','.b.sel':'color:~13~','#btns .hi svg':'stroke:~13~','.wk':'background:~14~','.ch .b svg':'stroke:~13~','#btns .hi.kc2':'color:~13~','.k.pl,#editG .k.pl.on':'background:~15~'}
# Halaman HP: lembar bawah dibuat lebih gelap supaya tombol di dalamnya tetap terlihat.
HP1={'#lb>div':'background:~14~','nav button':'color:~16~','.ub small':'color:~5~'}
def warnai(s,app):
    """Seluruh aturan disalin dengan tanda warna, supaya urutan prioritasnya tetap sama."""
    css=re.sub(r'/\*.*?\*/|@font-face\{[^}]*\}|@keyframes \w+\{(?:[^{}]*\{[^}]*\})*\}','',s[s.index('<style>')+7:s.index('</style>')],flags=re.S); out=''; K=dict(KHUSUS if app else HP1); pakai=set()
    for sel,body in re.findall(r'([^{}]+)\{([^{}]*)\}',css):
        sel=sel.strip(); v=re.sub('|'.join(map(re.escape,W)),lambda m:'~%d~'%W.index(m.group(0)),body)
        if sel in K: v+=';'+K[sel]; pakai.add(sel)
        if re.search(r'\.t[0-3]\b',sel) or sel.startswith('@') or sel=='[hidden]' or (sel=='*' and not app): continue
        if app and sel=='html,body': continue
        q=','.join(('body' if x in('html','body') else x.replace('#app','#app.tm') if x.startswith('#app') else '#app.tm '+x) if app else ('body.tm' if x=='body' else 'body.tm '+x) for x in sel.split(','))
        out+=q+'{'+v+'}'+chr(10)
    assert pakai==set(K),set(K)-pakai
    if app: out+='#app.tm.sky,#app.tm .hero{background:~12~}'
    return s.replace('/*TEMA*/','</style><style id="tg"></style><style>'),out
DN=json.load(open('desain/dunia.json'))
sky=sky[:-6]+''.join('<div class="t%d">%s</div>'%(n,bersih(DN['sky'][str(n)])) for n in(2,3))+'</div>'
for n in '23': hero+=DN['hero'][n]+'<div class="b8 t%s">%s</div>'%(n,DN['bumi'][n]); hpbg+=DN['starhp'][n]; hhero+=DN['hhero'][n]
KONTAK=re.search(r'^KONTAK=(.*)$',open('gradle.properties').read(),re.M).group(1).strip()
T=lambda n:open('desain/karakter/'+n).read()
J=lambda o:json.dumps(o,ensure_ascii=False).replace('</','<\\/')
G12=json.load(open('desain/gerak.json')); KN=('astronot','hijab','dino','putri'); POSE=('melambai','tidur','istirahat','menunggu','bingung')
BARU=['UU'+x['id'][2:] for x in json.load(open('docs/kanal-1.2.json'))['kanal'] if x['baru']]
KAR=dict(__KL__=J({n:{q:T('lingkaran/%s-%s.svg'%(n,q)).strip() for q in POSE} for n in KN}),__KW__=J({n:T('lingkaran/wajah-%s.svg'%n).strip() for n in KN}),__GR__=J({k:G12[k] for k in('ikon','buka','hias','terbang','adegan','huruf')}),__BARU__=J(BARU))
KAR['/*GERAK*/']=G12['css']
def qr_halaman():
    """Keempat QR bentuknya sama, jadi bentuknya disimpan sekali dan warnanya per tema."""
    A=[re.split(r'(#[0-9a-f]{6}|qk-\w+)',open('desain/gambar/qr/qr-%s.svg'%n).read().strip()) for n in('angkasa','bunga','dino','putri')]
    assert all(x[0::2]==A[0][0::2] for x in A),'bentuk QR berbeda'
    B=[k for k in range(1,len(A[0]),2) if len({x[k] for x in A})>1]
    return [''.join('~%d~'%B.index(k) if k in B else v for k,v in enumerate(A[0])),[[x[k] for k in B] for x in A]]
KAR['__QRH__']=J(qr_halaman())
KAR['__KM__']=J({n:T('lingkaran/%s-melambai.svg'%n).strip() for n in KN})
def r(s):
    for k,v in KAR.items(): s=s.replace(k,v)
    for k,v in dict(__K400__=f['kanalku-400'],__K700__=f['kanalku-700'],__KONTAK__=KONTAK,__IKON__=IK,__F500__=f['fredoka-sisa-500'],__F700__=f['fredoka-sisa-700'],__SKY__=sky,__HERO__=hero,__HUD__=hud,__STARHP__=hpbg,__HHERO__=hhero,__CC1__=json.dumps(d['T1']['CC']),__PAL__=json.dumps(PAL),__TG__=TG[0],__MOTIF__=json.dumps(d['M']).replace('</','<\\/'),__CM__=json.dumps(CM,ensure_ascii=False),__CC__=json.dumps(d['CC'])).items(): s=s.replace(k,v)
    return s
TG=['']
def tulis(nama,s,app):
    s,TG[0]=warnai(s,app); TG[0]=J(TG[0]); open('app/src/main/assets/'+nama,'w').write(r(s))
tulis('app.html',open('desain/app.src.html').read().replace('__KARAKTER__',T('karakter.css')),True); tulis('hp.html',open('desain/hp.src.html').read(),False)
import os
# Banner disimpan utuh supaya perpaduan warnanya tetap halus.
for t,p,z in(('xhdpi/banner','desain/gambar/banner.png',(640,360)),('xxxhdpi/icon','desain/gambar/ikon.png',(192,192)),('xxxhdpi/ikon_latar','desain/gambar/adaptif.png',(432,432))):
    os.makedirs('app/src/main/res/drawable-'+t.split('/')[0],exist_ok=True); im=Image.open(p).convert('RGBA').resize(z,Image.LANCZOS); im=im.convert('RGB') if 'banner' in t else (im.quantize(256,method=Image.Quantize.FASTOCTREE,dither=Image.Dither.NONE) if 'latar' not in t else im.convert('RGB').quantize(256,dither=Image.Dither.NONE)); im.save('app/src/main/res/drawable-%s.png'%t,optimize=True)
# Lisensi huruf Fredoka wajib ikut di dalam aplikasi.
import shutil; shutil.copyfile('desain/huruf/OFL.txt','app/src/main/assets/lisensi-fredoka.txt')
