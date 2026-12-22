# Wordmark: one continuous outline whose weight falls from 900 (right, loud) to 100 (left, silent).
import uharfbuzz as hb, io, pathlib, sys
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from fontTools.pens.recordingPen import DecomposingRecordingPen
P=str(pathlib.Path(__file__).resolve().parents[3]/'site/assets/fonts/vazirmatn.woff2')
def master(w):
    f=TTFont(P); f=instantiateVariableFont(f,{'wght':w},overlap=0); f.flavor=None
    b=io.BytesIO(); f.save(b); return f,b.getvalue()
M={w:master(w) for w in (900,100)}
def layout(w,text):
    f,data=M[w]; font=hb.Font(hb.Face(data)); buf=hb.Buffer(); buf.add_str(text); buf.guess_segment_properties()
    hb.shape(font,buf,{}); gs=f.getGlyphSet(); order=f.getGlyphOrder(); x=0; out=[]
    for i,p in zip(buf.glyph_infos,buf.glyph_positions):
        pen=DecomposingRecordingPen(gs); gs[order[i.codepoint]].draw(pen)
        out.append((order[i.codepoint],x+p.x_offset,p.y_offset,p.x_advance,pen.value)); x+=p.x_advance
    return out,x
def word(text,fn,scale=.1):
    A,wa=layout(900,text); B,wb=layout(100,text)
    assert [a[0] for a in A]==[b[0] for b in B]
    d=[]
    for (n,xa,ya,aa,pa),(_,xb,yb,ab,pb) in zip(A,B):
        assert len(pa)==len(pb),n
        for (op,ca),(op2,cb) in zip(pa,pb):
            pts=[]
            for (ax,ay),(bx,by) in zip([c for c in ca if c],[c for c in cb if c]):
                u=((ax+xa)/wa+(bx+xb)/wb)/2        # 0 = left end, 1 = right start
                t=fn(max(0,min(1,u)))              # 1 = loud
                pts.append(((ax+xa)*t+(bx+xb)*(1-t),-((ay+ya)*t+(by+yb)*(1-t))))
            f=lambda p:'%.1f %.1f'%(p[0]*scale,p[1]*scale)
            if op=='moveTo': d.append('M'+f(pts[0]))
            elif op=='lineTo': d.append('L'+f(pts[0]))
            elif op=='qCurveTo':
                off,on=pts[:-1],pts[-1]
                for i,o in enumerate(off):
                    e=on if i==len(off)-1 else ((o[0]+off[i+1][0])/2,(o[1]+off[i+1][1])/2)
                    d.append('Q'+f(o)+' '+f(e))
            elif op=='curveTo': d.append('C'+' '.join(map(f,pts)))
            else: d.append('Z')
    return ''.join(d),wa*scale,wb*scale
if __name__=='__main__':
    s='<svg xmlns="http://www.w3.org/2000/svg" viewBox="-20 -20 1000 900" width="1000" height="900"><rect x="-20" y="-20" width="1000" height="900" fill="#fff"/>'
    y=150
    for txt,fn in [('هیسمس',lambda u:u),('هیسمس',lambda u:u**.8),('هیـسمس',lambda u:u),('هیـــسمس',lambda u:max(0,(u-.12)/.88))]:
        d,a,b=word(txt,fn); s+=f'<path transform="translate(40 {y})" d="{d}" fill="#14207a"/>'; y+=200; print(txt,a,b,len(d))
    open('word.svg','w').write(s+'</svg>')
    import cairosvg; cairosvg.svg2png(bytestring=(s+'</svg>').encode(),write_to='word.png')
