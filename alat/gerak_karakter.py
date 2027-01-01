"""Memberi gerak pada karakter di layar keterangan (desain/karakter/lingkaran). Aman dijalankan berulang."""
import re,glob,os
for f in sorted(glob.glob('desain/karakter/lingkaran/*-*.svg')):
    pose=os.path.basename(f)[:-4].split('-')[1]; t=open(f).read()
    if 'wajah' in f or 'g-napas' in t: continue
    n=0
    if pose=='melambai':
        # Lengan bawah dan tangan berputar di siku; lengan atas tetap di bahu.
        m=re.search(r'<path d="M-52 130L-112 158L(\S+ \S+)"([^>]*)/>(<g transform="translate\(-150 88\).*?</g>)(<circle cx="-150" cy="88"[^>]*/><path [^>]*/>)',t); n=1
        t=t.replace(m.group(0),f'<path d="M-52 130L-112 158"{m.group(2)}/><g transform="translate(-112 158)"><g class="g-lambai"><g transform="translate(112 -158)"><path d="M-112 158L{m.group(1)}"{m.group(2)}/>{m.group(3)}{m.group(4)}</g></g></g>')
        t,k=re.subn(r'<g fill="none" stroke="#ffb700"[^>]*><path d="M-186 58[^>]*/></g>','',t); n+=k; assert n==2,f
    if pose=='tidur':
        i=[0]
        def z(m): i[0]+=1; return f'<g class="g-z g-z{i[0]}">{m.group(0)}</g>'
        t=re.sub(r'<path transform="translate\([^)]*\) scale\([^)]*\)" d="M-14 -14H14L-14 14H14"[^>]*/>',z,t); assert i[0]==2,f
    if pose=='bingung':
        t,k=re.subn(r'<g transform="translate\(-140 -80\)">(.*?)</g>',r'<g transform="translate(-140 -80)"><g class="g-tanya">\1</g></g>',t); assert k==1,f
    a='<g transform="translate(200 176) scale(.94)">'; assert t.count(a)==1,f
    i=t.index(a)+len(a); j=t.rindex('</g></g></svg>'); t=t[:i]+f'<g class="g-napas g-{pose}">'+t[i:j]+'</g>'+t[j:]
    open(f,'w').write(t); print('ok',f)
