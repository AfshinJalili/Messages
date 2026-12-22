# The bubble acting out four screens of the app. Same model, material and light as the icon.
import sys,math,numpy as np,bpy
import scene as S
from scene import *
from shape import EY
from skimage import measure
def light(k=1.):
    area((-3.0,4.4,5.8),(0,0,.5),2.8,560*k,'#FFF4E6'); area((4.6,-.6,2.2),(.3,0,.6),1.6,230,'#FF7A6A'); area((-1.8,-4.4,2.2),(0,0,.5),2.4,240,'#4AD0FF'); fill(95)
PEARL=[(0,'#BFC8FF'),(.42,'#F6F3FF'),(1,'#FFFFFF')]
def rbox(w,h,d,r,step=.03):
    a=np.arange(-w-.1,w+.1,step);b=np.arange(-h-.1,h+.1,step);c=np.arange(-d-.1,d+.1,step); X,Y,Z=np.meshgrid(a,b,c,indexing='ij')
    q=[np.abs(X)-w+r,np.abs(Y)-h+r,np.abs(Z)-d+r]; f=np.minimum(np.maximum(np.maximum(q[0],q[1]),q[2]),0)+np.sqrt(sum(np.maximum(t,0)**2 for t in q))-r
    v,F,_,_=measure.marching_cubes(f,0,spacing=(step,)*3); return v+np.array([a[0],b[0],c[0]]),F[:,::-1]
def pillow(w,h,d,step=.03):
    a=np.arange(-w-.1,w+.1,step);b=np.arange(-h-.1,h+.1,step);c=np.arange(-d-.1,d+.1,step); X,Y,Z=np.meshgrid(a,b,c,indexing='ij')
    f=(np.abs(X/w)**4+np.abs(Z/d)**4)**.5+np.abs(Y/h)**2-1
    v,F,_,_=measure.marching_cubes(f,0,spacing=(step,)*3); return v+np.array([a[0],b[0],c[0]]),F[:,::-1]
def tube(P,rad,m=24):
    P=np.asarray(P,float); T=np.gradient(P,axis=0); T/=np.linalg.norm(T,axis=1)[:,None]; N=np.array([0,0,1.]); B=np.cross(T,N); B/=np.linalg.norm(B,axis=1)[:,None]; M=np.cross(B,T); a=np.linspace(0,2*np.pi,m,endpoint=False)
    v=np.concatenate([p+rad*(np.cos(a)[:,None]*b+np.sin(a)[:,None]*n) for p,b,n in zip(P,B,M)]); F=[(i*m+j,i*m+(j+1)%m,(i+1)*m+(j+1)%m,(i+1)*m+j) for i in range(len(P)-1) for j in range(m)]
    F+= [tuple(range(m))[::-1],tuple((len(P)-1)*m+j for j in range(m))]; return v,F
def noise(loc,rot,s,tone=0):
    d=np.load('plain.npz'); v=d['v']; col=ramp(.5+.40*v[:,1]+.28*v[:,0],[(0,'#C00F48'),(.42,'#FF4A3C'),(1,'#FFC03A')])
    b=mesh('noise',v,d['f'],col,material('noise',Roughness=.24,Coat_Weight=.8,Coat_Roughness=.08,Subsurface_Weight=.25)); put([b],loc,rot,s)
def awake(cols,look=(0,0),**k):
    """Open eyes: upright enamel strokes, as in the website's storm."""
    v=np.load('plain.npz'); vv=v['v']; t=.5+.5*(vv[:,1]*.75-vv[:,0]*.45); col=ramp(t,cols)
    for s in (-1,1): r2=((vv[:,0]-s*.665)/.17)**2+((vv[:,1]+.20)/.125)**2; q=(.8*np.exp(-r2*1.2)*(vv[:,2]>0))[:,None]; col=col*(1-q)+np.array(lin('#FF8FA0'))*q
    m=material('pearl',Roughness=.24,Subsurface_Weight=.25,Coat_Weight=.6,Coat_Roughness=.12); b=m.node_tree.nodes['Principled BSDF']; b.inputs['Subsurface Radius'].default_value=(1,.55,.5); b.inputs['Subsurface Scale'].default_value=.12
    o=[mesh('bubble',vv,v['f'],col,m)]; em=material('enamel','#141E78',Roughness=.18,Coat_Weight=1.)
    from shape import dome
    for s in (-1,1):
        pv,pf=rbox(.066,.17,.07,.062,.0125); x,y=s*.40+look[0],.06+look[1]; pv=pv+np.array([x,y,.30+float(dome(np.array(x),np.array(y)))+.005]); o.append(mesh('eye',pv,pf,mat=em))
    return o
def cam(s,z=8.2,lens=66,y=-.55,to=(0,0,.4)): camera(s,(0,y,z),to,lens)
def inbox(res,spp,out):
    s=base(res,spp,'#8FA4FF',.7,transparent=True)
    v,f=pillow(1.75,.42,1.0); col=ramp(.5+.6*v[:,1]+.1*v[:,0],[(0,'#0E8C98'),(.5,'#35C9BE'),(1,'#9BF0E2')]); p=mesh('pillow',v,f,col,material('p',Roughness=.55,Subsurface_Weight=.2,Sheen_Weight=.5)); put([p],(0,-1.05,.35),(12,0,0),1.)
    sleeper(PEARL,scale=1.02,loc=(0,-.04,.72),rot=(-8,12,-9))
    v,f=tube([(1.18+.52*math.cos(t),1.12+.52*math.sin(t),.2) for t in np.linspace(.9,2*math.pi-.9,60)],.0001) if False else (None,None)
    light(); cam(s,lens=70,to=(0,-.22,.4)); render(s,out)
def search(res,spp,out):
    s=base(res,spp,'#8FA4FF',.7,transparent=True)
    o=awake(PEARL,look=(.03,-.02)); put(o,(-.22,.12,.55),(-8,14,3),.98)
    ring=[(.62*math.cos(t),.62*math.sin(t),0) for t in np.linspace(0,2*math.pi,90)]
    gold=material('gold','#FFB02E',Roughness=.22,Coat_Weight=.8,Metallic=.15)
    r=mesh('ring',*tube(ring,.085),mat=gold); h=mesh('handle',*tube([(.50+t,-.50-t,0) for t in np.linspace(0,.78,12)],.105),mat=material('h','#D81E4A',Roughness=.3,Coat_Weight=.8))
    n=48; a=np.linspace(0,2*np.pi,n,endpoint=False); lens=bpy.data.materials.new('lens'); lens.use_nodes=True; nt=lens.node_tree; nt.nodes.clear(); out_=nt.nodes.new('ShaderNodeOutputMaterial'); mix=nt.nodes.new('ShaderNodeMixShader'); tr=nt.nodes.new('ShaderNodeBsdfTransparent'); gl=nt.nodes.new('ShaderNodeBsdfPrincipled'); gl.inputs['Base Color'].default_value=(*lin('#BFF4FF'),1); gl.inputs['Roughness'].default_value=.05; mix.inputs[0].default_value=.22; nt.links.new(tr.outputs[0],mix.inputs[1]); nt.links.new(gl.outputs[0],mix.inputs[2]); nt.links.new(mix.outputs[0],out_.inputs[0])
    disc=mesh('lens',np.stack([.6*np.cos(a),.6*np.sin(a),0*a],1),[tuple(range(n))],mat=lens,smooth=False)
    # the eye seen through the glass is bigger than the one behind it
    ev,ef=rbox(.125,.30,.09,.11,.0125); e=mesh('big',ev,ef,mat=material('enamel2','#141E78',Roughness=.18,Coat_Weight=1.)); 
    pv,pf=rbox(.56,.56,.02,.02,.04) if False else (np.stack([.575*np.cos(a),.575*np.sin(a),0*a-.06],1),[tuple(range(n))]); w=mesh('white',pv,pf,mat=material('w','#F6F3FF',Roughness=.4),smooth=False)
    put([r,h,disc,w],(.34,.10,1.52),(-8,10,0),.92); put([e],(.34,.12,1.50),(-8,10,3),.92)
    light(); cam(s,lens=72,to=(.22,-.14,.5)); render(s,out)
def spam(res,spp,out):
    s=base(res,spp,'#8FA4FF',.7,transparent=True)
    sleeper(PEARL,scale=.92,loc=(0,-.02,.55),rot=(-8,14,3))
    g=bpy.data.materials.new('glass'); g.use_nodes=True; nt=g.node_tree; nt.nodes.clear(); o=nt.nodes.new('ShaderNodeOutputMaterial'); mix=nt.nodes.new('ShaderNodeMixShader'); tr=nt.nodes.new('ShaderNodeBsdfTransparent'); gl=nt.nodes.new('ShaderNodeBsdfPrincipled'); gl.inputs['Base Color'].default_value=(*lin('#8FD8FF'),1); gl.inputs['Roughness'].default_value=.08; gl.inputs['Emission Color'].default_value=(*lin('#58B8FF'),1); gl.inputs['Emission Strength'].default_value=.35
    lw=nt.nodes.new('ShaderNodeLayerWeight'); lw.inputs[0].default_value=.22; nt.links.new(lw.outputs[1],mix.inputs[0]); nt.links.new(tr.outputs[0],mix.inputs[1]); nt.links.new(gl.outputs[0],mix.inputs[2]); nt.links.new(mix.outputs[0],o.inputs[0])
    bpy.ops.mesh.primitive_uv_sphere_add(segments=96,ring_count=48,radius=1.36,location=(0,-.02,.45)); b=bpy.context.object; b.data.materials.append(g); b.data.shade_smooth()
    for l,r,k in [((-1.62,.92,.5),(-10,24,22),.30),((1.60,.98,.4),(-10,-20,-18),.34),((1.72,-.62,.6),(-6,-24,14),.27),((-1.70,-.72,.6),(-6,26,-16),.32)]: noise(l,r,k)
    light(); cam(s,lens=62,to=(-.02,.02,.45)); render(s,out)
def privacy(res,spp,out):
    s=base(res,spp,'#8FA4FF',.7,transparent=True)
    U=[(-.52,y,0) for y in np.linspace(-.2,.62,10)]+[(-.52*math.cos(t),.62+.52*math.sin(t),0) for t in np.linspace(0,math.pi,40)[1:-1]]+[(.52,y,0) for y in np.linspace(.62,-.2,10)]
    sh=mesh('shackle',*tube(U,.135),mat=material('gold','#FFB02E',Roughness=.20,Coat_Weight=.9,Metallic=.15)); put([sh],(.05,.42,.42),(-9,16,3),.98)
    sleeper(PEARL,scale=.98,loc=(0,-.28,.62),rot=(-9,16,3))
    light(); cam(s,lens=76,to=(0,.17,.4)); render(s,out)
if __name__=='__main__':
    for n in sys.argv[3].split(','): globals()[n](int(sys.argv[1]),int(sys.argv[2]),f'b_{n}.png')
