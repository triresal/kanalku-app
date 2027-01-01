"""Ikon halaman HP untuk tiap tema, supaya bisa dijadikan pintasan di layar utama HP. Hasilnya app/src/main/assets/ikon0..3-192.png dan -512.png."""
import io,re
from PIL import Image
from playwright.sync_api import sync_playwright as P
KN=('astronot','hijab','dino','putri'); L=('#00205e','#d63f7e','#14603a','#6a3fb8'); B=('#0261cf','#ef6fa5','#2c9157','#9468de')
with P() as p:
    g=p.chromium.launch().new_page(viewport={'width':512,'height':512})
    for i,n in enumerate(KN):
        s=open(f'desain/karakter/lingkaran/{n}-melambai.svg').read().replace('<circle cx="200" cy="200" r="200" fill="#fff"/>','',1); s=re.sub(r' clip-path="[^"]*"','',s,count=1)
        y,z=((74,384),(74,384),(84,376),(92,372))[i]
        g.set_content(f'<style>body{{margin:0;background:{L[i]}}}i{{position:absolute;left:46px;top:46px;width:420px;height:420px;border-radius:50%;background:{B[i]}}}svg{{position:absolute;left:{256-z//2+8}px;top:{y}px;width:{z}px;height:{z}px;overflow:visible}}u{{position:absolute;left:0;top:0;width:512px;height:512px;overflow:hidden;clip-path:path("M0 0H512V256H466A210 210 0 0 1 46 256H0Z")}}</style><i></i><u>{s}</u>')
        m=Image.open(io.BytesIO(g.screenshot())).convert('RGB')
        for z,c in((192,128),(512,64)): m.resize((z,z),Image.LANCZOS).quantize(c,dither=Image.Dither.NONE).save(f'app/src/main/assets/ikon{i}-{z}.png',optimize=True)
