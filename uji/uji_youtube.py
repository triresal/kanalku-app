# Mengukur pemutar YouTube yang sebenarnya, dengan prosesor diperlambat seperti head unit.
# Dijalankan dari tab Actions (uji-youtube.yml), karena butuh internet ke YouTube.
import re,sys,time
from playwright.sync_api import sync_playwright
src=open('uji/uji_tampilan.py').read()
exec(src[:src.index("YT='''")])
HTML=open('app/src/main/assets/app.html').read(); gagal=0
def coba(p,nama,siap,lemah,lambat):
    global gagal
    b=p.chromium.launch(args=['--autoplay-policy=no-user-gesture-required']); g=b.new_page(viewport={'width':1024,'height':600})
    g.add_init_script(MOCK); h=HTML if siap else HTML.replace('near();siapkan()}','near()}')
    g.route('https://com.layaranak.tv/',lambda r:r.fulfill(body=h,content_type='text/html')); g.goto('https://com.layaranak.tv/')
    g.context.new_cdp_session(g).send('Emulation.setCPUThrottlingRate',{'rate':lambat})
    # Video resmi contoh dari dokumentasi YouTube, supaya tidak tergantung kanal tertentu.
    g.evaluate("l=>{__s.lemah=l;__s.setuju=true;__s.left=3600;__s.limit=60;var F=App.feed;App.feed=function(i,r){var f=JSON.parse(r);f.items.forEach(function(v,n){v.id=['M7lc1UVf-VE','aqz-KE-bpKQ'][n%2]});F(i,JSON.stringify(f))};App.start()}",lemah)
    g.evaluate("window.__w=[];addEventListener('message',function(e){if(!/youtube/.test(e.origin))return;try{var d=JSON.parse(e.data)}catch(x){return}if(/^(onReady|onError|onStateChange)$/.test(d.event))__w.push([d.event,d.info,Date.now()])})")
    g.wait_for_timeout(1500); g.evaluate("document.querySelectorAll('#homeG .k')[2].click()"); g.wait_for_timeout(6000)
    kota=[f.url[:70] for f in g.frames[1:]]
    t=time.time(); g.evaluate("window.__t=Date.now();App.key('right');App.key('ok')"); mulai=None
    while time.time()-t<40:
        if g.evaluate("document.getElementById('wait').style.display==='none'"): mulai=time.time()-t; break
        if g.evaluate("document.querySelector('.s.on').id")!='play': break
        g.wait_for_timeout(100)
    teks=[]
    for f in g.frames[1:]:
        try: teks.append(f.evaluate("document.body.innerText.slice(0,160)"))
        except Exception: pass
    print('  kejadian (ms sejak dipilih):',g.evaluate("__w.map(function(x){return x[0]+' '+x[1]+' '+(x[2]-__t)}).join(' | ')"),teks)
    g.wait_for_timeout(8000); v=None
    for f in g.frames[1:]:
        try: v=f.evaluate("(function(){var v=document.querySelector('video'),q=v&&v.getVideoPlaybackQuality();return v&&[v.videoWidth,v.videoHeight,q.totalVideoFrames,q.droppedVideoFrames,(document.querySelector('.ytp-error')||{}).textContent||'']})()") or v
        except Exception as e: print(e)
    print('%-28s mulai=%s video=%s layar=%s sebelum=%s'%(nama,mulai and round(mulai,1),v,g.evaluate("document.querySelector('.s.on').id"),kota)); sys.stdout.flush()
    g.screenshot(path='build/uji/yt_%s.png'%re.sub(r'\W+','_',nama)); b.close(); return mulai
import os; os.makedirs('build/uji',exist_ok=True)
with sync_playwright() as p:
    for k in range(2):
        for a in(('lama',False,False),('siap lebih awal',True,False),('siap dan ringan',True,True)): coba(p,'%s %d'%(a[0],k),a[1],a[2],6)
