"""Layar istirahat: muncul sesudah 5 menit didiamkan, kembali dengan tombol apa saja, lalu aplikasi menutup sendiri."""
import os,sys
sys.path.insert(0,'uji')
from playwright.sync_api import sync_playwright as P
src=open('uji/uji_tampilan.py').read(); exec(src[:src.index('with P() as p:')])
O='build/uji/'
def ok(x,t): print('ok ' if x else 'GAGAL ',t)
with P() as p:
    b=p.chromium.launch()
    for t in range(4):
        g=b.new_page(viewport={'width':1280,'height':720}); er=[]; g.on('pageerror',lambda e:er.append(str(e))); g.add_init_script(MOCK+';__s.pin="1234";__s.setuju=true;__s.tema=%d;'%t)
        def rt(r):
            x=r.request.url
            if x=='https://com.layaranak.tv/': r.fulfill(body=open('app/src/main/assets/app.html').read(),content_type='text/html')
            elif 'iframe_api' in x: r.fulfill(body=YT,content_type='text/javascript')
            elif 'ytimg' in x or 'yt3' in x: r.fulfill(body=pic(x),content_type='image/jpeg')
            else: r.abort()
        g.route('**/*',rt); g.goto('https://com.layaranak.tv/'); W=g.wait_for_timeout; W(4800); E=g.evaluate; cur=lambda:E("document.querySelector('.s.on').id"); k=lambda *a:[E("App.key('%s')"%c) for c in a]; E('App.start()')
        k('right','right'); f=E("document.querySelector('.f').getAttribute('data-i')"); E('App.diam(290)'); ok(cur()=='santai' or E('App.diam(295)') or cur()=='santai','istirahat sesudah 5 menit'); W(9000); g.screenshot(path=O+'santai%d.png'%t)
        ok(':' in E("document.getElementById('snJ').textContent") or '.' in E("document.getElementById('snJ').textContent"),'jam tampil'); ok(E("document.querySelector('#snK svg')")is not None,'karakter')
        x=E('__s.exit'); k('ok'); ok(cur()=='home' and E("document.querySelector('.f').getAttribute('data-i')")==f,'tombol pertama hanya kembali, pilihan tetap'); ok(E("document.getElementById('snK').innerHTML")=='','gambar dilepas')
        E('App.diam(280)'); k('left'); E('App.diam(0)'); ok(cur()=='home','tombol mengulang hitungan'); E('App.diam(299)'); ok(cur()=='santai','istirahat lagi'); g.mouse.click(300,300); W(200); ok(cur()=='home','klik: kembali, tidak membuka kanal')
        E('App.diam(299)'); E('App.diam(580)'); ok(E('__s.exit')==x and cur()=='santai','belum 10 menit: tetap terbuka'); ok(E("document.getElementById('santai').className").find('hm')>0 and E("document.getElementById('snN').textContent") in('15','14'),'hitung mundur'); W(2300); ok(E("document.getElementById('snN').textContent") in('13','12'),'berkurang tiap detik'); ok('2027' in E("document.getElementById('snT').textContent") or str(__import__('datetime').date.today().year) in E("document.getElementById('snT').textContent"),'tanggal dengan tahun'); k('ok'); ok(cur()=='home' and ' hm' not in E("document.getElementById('santai').className"),'tombol membatalkan'); W(1500); ok(E('__s.exit')==x,'tidak jadi menutup'); E('App.diam(299)'); E('App.diam(555)'); W(5000); g.screenshot(path=O+'mundur%d.png'%t); E('App.diam(599)'); ok(E('__s.exit')==(x or 0)+1,'10 menit: aplikasi menutup')
        k('back'); ok(cur()=='home','bangun'); k('ok'); W(600); k('down','right'); j=E("document.querySelector('.f').outerHTML"); y=E("document.getElementById('detailG').style.transform"); E('App.diam(299)'); ok(cur()=='santai','istirahat dari halaman kanal'); k('ok'); ok(cur()=='detail' and E("document.querySelector('.f').outerHTML")==j and E("document.getElementById('detailG').style.transform")==y,'kembali ke video yang sama di halaman kanal')
        k('ok'); W(900); z=cur(); E('App.diam(5000)'); ok(z=='play' and cur()=='play','video tidak diganggu'); k('back'); W(300); [k('back') for _ in range(3) if cur()!='home' and cur()!='ask']; E('App.start()'); E('App.diam(299)'); E("App.hp({a:'tombol',v:'right'})"); ok(cur()=='home','remote HP membangunkan'); E('App.diam(299)'); E("__s.left=0;App.start()"); ok(cur()=='over','waktu habis'); print(t,er)
