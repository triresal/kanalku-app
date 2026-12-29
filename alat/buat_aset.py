"""Membuat app/src/main/assets dan gambar di res dari sumber di folder desain/.

Jalankan dari folder utama proyek: python3 alat/buat_aset.py"""
import os
os.chdir(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import base64,json,re,random
from playwright.sync_api import sync_playwright as P
from PIL import Image
f={w:base64.b64encode(open('desain/huruf/fredoka-latin-%d-normal.woff2'%w,'rb').read()).decode() for w in(400,500,700)}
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
i0=sky.index('<div class="t1">'); sky=bersih(sky[:i0])+bersih(sky[i0:])
random.seed(5)
star=lambda n,w,h:''.join('<circle cx="%d" cy="%d" r="%s" fill="%s"/>'%(random.randint(6,w),random.randint(6,h),random.choice([1.6,2.2,3]),random.choice(['#fff','#ffe88a','#a9d8f8'])) for _ in range(n))
hero='<svg class="t0" width="1280" height="272" viewBox="0 0 1280 272">'+star(46,1270,262)+'<circle cx="1010" cy="452" r="290" fill="#013a96"/><circle cx="1010" cy="452" r="268" fill="#008ff9"/><path d="M842 262c30-40 96-66 150-62c20 14-10 30-34 34s-30 34-60 38zM1060 214c40 4 100 30 130 58h-86c-30-10-56-34-44-58z" fill="#3bb605"/><circle cx="164" cy="136" r="118" fill="none" stroke="#5a86d8" stroke-width="3" stroke-dasharray="3 12" stroke-linecap="round"/></svg><svg class="putar t0" style="left:28px;top:0;transform-origin:136px 136px" width="272" height="272"><circle cx="136" cy="18" r="12" fill="#fed505"/><circle cx="136" cy="254" r="7" fill="#fb0628"/></svg>'
hpbg='<svg class="t0" viewBox="0 0 1280 720" preserveAspectRatio="xMidYMax slice">'+star(34,1270,96)+'<circle cx="640" cy="1890" r="1250" fill="#013a96"/><circle cx="640" cy="1890" r="1230" fill="#0261cf"/><circle cx="640" cy="1890" r="1212" fill="#008ff9"/></svg>'
rok='<g transform="translate(318 52) rotate(62) scale(.62)">'+re.sub(r'^<g[^>]*>','',d['ROK'],count=1)
hhero='<svg class="t0" width="390" height="150" viewBox="0 0 390 150">'+star(20,386,18)+'<circle cx="195" cy="640" r="532" fill="#013a96"/><circle cx="195" cy="640" r="523" fill="#0261cf"/><circle cx="195" cy="640" r="515" fill="#008ff9"/><g fill="#3bb605"><rect x="96" y="132" width="84" height="40" rx="20"/><rect x="236" y="136" width="90" height="40" rx="20"/></g><path d="M196 74Q262 40 392 62" fill="none" stroke="#5a86d8" stroke-width="2" stroke-dasharray="2 9" stroke-linecap="round"/>'+rok+'</svg>'
hud='<svg class="t0" width="1280" height="190">'+star(26,1270,180)+'</svg>'
CM={('Kastari Sentra' if a=='Kastari' else a):b for a,b in d['CH']}
hero+=d['T1']['hero']; hud+=d['T1']['hud']; hpbg+=d['T1']['starhp']; hhero+=d['T1']['hhero']
W={'#00205e':'#a8195a','#013083':'#a8195a','#012b78':'#b5245f','#013a96':'#c93a7c','#c9dcff':'#ffd9e8','#5a86d8':'#e58bb3','#1d468f':'#c93a7c','#fb0628':'#fed505','#fa0550':'#5b1fa0','#4a5f8f':'#8a4a66','rgba(0,18,56,.75)':'rgba(70,8,38,.75)'}
KHUSUS={'#home .kps':'background:#a8195a','#home .kps .mt':'display:none','#home.mlm .kps .bl':'display:none','#home .kps .bg':'display:inline-block','#home .sl':'color:#fff','.b.pk':'background:#fff;color:#a8195a','#home .pk svg':'background:#a8195a','#home .pk.f svg':'box-shadow:0 0 0 5px #d63f7e,0 0 0 12px #fed505','#tkb':'box-shadow:0 0 0 4px #d63f7e','.b.sel':'color:#4a0626','#btns .hi svg':'stroke:#4a0626','.kt.x b:before':'border-color:#4a0626','.wk':'background:#8f1249','.ch .b svg':'stroke:#4a0626','#btns .hi.kc2':'color:#4a0626','header':'background:#d63f7e'}
def bunga(s,app):
    """Seluruh aturan disalin dengan warna tema bunga, supaya urutan prioritasnya tetap sama."""
    css=re.sub(r'/\*.*?\*/|@font-face\{[^}]*\}|@keyframes \w+\{(?:[^{}]*\{[^}]*\})*\}','',s[s.index('<style>')+7:s.index('</style>')],flags=re.S); out=''
    for sel,body in re.findall(r'([^{}]+)\{([^{}]*)\}',css):
        sel=sel.strip(); v=re.sub('|'.join(map(re.escape,W)),lambda m:W[m.group(0)],body)+(';'+KHUSUS[sel] if sel in KHUSUS else '')
        if '.t0' in sel or '.t1' in sel or sel.startswith('@') or sel=='[hidden]' or (sel=='*' and not app): continue
        if app: q=','.join('body' if x in('html','body') else x.replace('#app','#app.bunga') if x.startswith('#app') else '#app.bunga '+x for x in sel.split(',')); 
        else: q=','.join('body.bunga' if x=='body' else 'body.bunga '+x for x in sel.split(','))
        if app and sel=='html,body': continue
        out+=q+'{'+v+'}'+chr(10)
    if app: out+='#app.bunga.sky,#app.bunga .hero{background:#d63f7e}'
    return s.replace('/*TEMA*/',out)
PV=['','']
KONTAK=re.search(r'^KONTAK=(.*)$',open('gradle.properties').read(),re.M).group(1).strip()
T=lambda n:open('desain/karakter/'+n).read()
KAR=dict(__KR__=json.dumps({k:[T(k+'-astronot.svg').strip(),T(k+'-hijab.svg').strip()] for k in('melambai','menunggu','tidur')}).replace('</','<\\/'),__BUKA0__=T('pembuka-angkasa.html'),__BUKA1__=T('pembuka-bunga.html'),__SETUJU__=T('persetujuan-astronot.html'))
def r(s):
    for k,v in KAR.items(): s=s.replace(k,v)
    for k,v in dict(__F400__=f[400],__KONTAK__=KONTAK,__IKON__=IK,__F500__=f[500],__F700__=f[700],__SKY__=sky,__HERO__=hero,__HUD__=hud,__STARHP__=hpbg,__HHERO__=hhero,__CC1__=json.dumps(d['T1']['CC']),__PV0__=PV[0],__PV1__=PV[1],__MOTIF__=json.dumps(d['M']).replace('</','<\\/'),__CM__=json.dumps(CM,ensure_ascii=False),__CC__=json.dumps(d['CC'])).items(): s=s.replace(k,v)
    return s
open('app/src/main/assets/app.html','w').write(r(bunga(open('desain/app.src.html').read().replace('__KARAKTER__',T('karakter.css')),True))); open('app/src/main/assets/hp.html','w').write(r(bunga(open('desain/hp.src.html').read(),False)))
import os
for t,p,z in(('xhdpi/banner','desain/gambar/banner.png',(640,360)),('xxxhdpi/icon','desain/gambar/ikon.png',(192,192)),('xxxhdpi/ikon_latar','desain/gambar/adaptif.png',(432,432))):
    os.makedirs('app/src/main/res/drawable-'+t.split('/')[0],exist_ok=True); Image.open(p).convert('RGBA').resize(z,Image.LANCZOS).quantize(256,method=Image.Quantize.FASTOCTREE,dither=Image.Dither.NONE).save('app/src/main/res/drawable-%s.png'%t,optimize=True)

# Gambar contoh di layar Pilih tema: dipotret dari halaman depan yang sebenarnya.
import io
IT=[dict(type='list',id='UU'+a,title=b,thumb='') for a,b in re.findall(r'\{"([\w-]{22})", "([^"]+)"\}',open('app/src/main/java/com/layaranak/tv/Core.java').read())]
with P() as p:
    b=p.chromium.launch()
    for t in(0,1):
        g=b.new_page(viewport={'width':1280,'height':720}); g.add_init_script("window.Layar={call:function(k,c){return c=='state'?JSON.stringify(%s):''}}"%json.dumps(dict(items=IT,left=-1,limit=0,bed=0,sleep=False,anim=True,tema=t)))
        g.route('**/*',lambda q:q.fulfill(body=open('app/src/main/assets/app.html').read(),content_type='text/html') if q.request.url=='https://com.layaranak.tv/' else q.abort()); g.goto('https://com.layaranak.tv/'); g.evaluate('App.start()'); g.wait_for_timeout(700); g.evaluate("document.querySelector('.f').classList.remove('f')"); im=Image.open(io.BytesIO(g.screenshot())).convert('RGB').resize((780,438),Image.LANCZOS); o=io.BytesIO(); im.save(o,'JPEG',quality=82); PV[t]=base64.b64encode(o.getvalue()).decode(); g.close()
open('app/src/main/assets/app.html','w').write(r(bunga(open('desain/app.src.html').read().replace('__KARAKTER__',T('karakter.css')),True)))
