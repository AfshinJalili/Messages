import bpy,numpy as np,sys,math
from mathutils import Euler,Vector
from shape import eye_mesh,EY
def lin(h): 
    c=[int(h[i:i+2],16)/255 for i in (1,3,5)]; return [((x+.055)/1.055)**2.4 if x>.04045 else x/12.92 for x in c]
def ramp(t,stops):
    t=np.clip(t,0,1); ps=[s[0] for s in stops]; cs=np.array([lin(s[1]) for s in stops]); return np.stack([np.interp(t,ps,cs[:,i]) for i in range(3)],-1)
def mesh(name,v,f,col=None,mat=None,smooth=True):
    m=bpy.data.meshes.new(name); m.from_pydata(np.asarray(v).tolist(),[],[tuple(map(int,q)) for q in f]); m.update()
    if col is not None:
        a=m.color_attributes.new('Col','FLOAT_COLOR','POINT'); a.data.foreach_set('color',np.concatenate([col,np.ones((len(col),1))],1).astype(np.float32).ravel())
    if smooth: m.shade_smooth()
    o=bpy.data.objects.new(name,m); bpy.context.collection.objects.link(o)
    if mat: m.materials.append(mat)
    return o
def material(name,color=None,**k):
    m=bpy.data.materials.new(name); m.use_nodes=True; b=m.node_tree.nodes['Principled BSDF']
    if color: b.inputs['Base Color'].default_value=(*lin(color),1)
    else:
        n=m.node_tree.nodes.new('ShaderNodeVertexColor'); n.layer_name='Col'; m.node_tree.links.new(n.outputs[0],b.inputs['Base Color'])
        if k.pop('emit_col',None): m.node_tree.links.new(n.outputs[0],b.inputs['Emission Color'])
    for a,v in k.items(): b.inputs[a.replace('_',' ')].default_value=v
    return m
def area(loc,to,size,power,color):
    l=bpy.data.lights.new('a','AREA'); l.shape='DISK'; l.size=size; l.energy=power; l.color=lin(color)
    o=bpy.data.objects.new('a',l); o.location=loc; o.rotation_euler=(Vector(to)-Vector(loc)).to_track_quat('-Z','Y').to_euler(); bpy.context.collection.objects.link(o); return o
def fill(p): o=area((0,0,9),(0,0,0),3.5,p,'#FFFFFF'); o.visible_glossy=False
def base(res,spp,bg='#0A0F4F',amb=.35,exposure=0,transparent=False):
    bpy.ops.wm.read_factory_settings(use_empty=True); s=bpy.context.scene; s.render.engine='CYCLES'; c=s.cycles; c.device='CPU'; c.samples=spp; c.use_denoising=True; c.max_bounces=6; c.caustics_reflective=False; c.caustics_refractive=False
    s.render.resolution_x=s.render.resolution_y=res; s.render.film_transparent=transparent; s.view_settings.view_transform='Standard'; s.view_settings.exposure=exposure
    w=bpy.data.worlds.new('w'); s.world=w; w.use_nodes=True; w.node_tree.nodes['Background'].inputs[0].default_value=(*lin(bg),1); w.node_tree.nodes['Background'].inputs[1].default_value=amb
    return s
def camera(s,loc,to,lens): 
    c=bpy.data.cameras.new('c'); c.lens=lens; o=bpy.data.objects.new('c',c); o.location=loc; o.rotation_euler=(Vector(to)-Vector(loc)).to_track_quat('-Z','Y').to_euler(); bpy.context.collection.objects.link(o); s.camera=o
def grid(n,size,zf,cf):
    g=np.linspace(-size,size,n); X,Y=np.meshgrid(g,g,indexing='ij'); Z=zf(X,Y); v=np.stack([X,Y,Z],-1).reshape(-1,3); I=np.arange(n*n).reshape(n,n)
    f=np.stack([I[:-1,:-1],I[1:,:-1],I[1:,1:],I[:-1,1:]],-1).reshape(-1,4); return v,f,cf(X,Y).reshape(-1,3)
def put(objs,loc,rot,scale):
    for o in objs: o.location=loc; o.rotation_euler=Euler([math.radians(a) for a in rot],'XYZ'); o.scale=(scale,)*3
def sleeper(cols,scale=1.,loc=(0,0,.75),rot=(0,0,0),cheek='#FF8FA0',eye='#141E78',rough=.28,sss=.25,coat=.6):
    d=np.load('bub.npz'); v=d['v']; t=.5+.5*(v[:,1]*.75-v[:,0]*.45); col=ramp(t,cols)
    for s in (-1,1):
        r2=((v[:,0]-s*.665)/.17)**2+((v[:,1]+.20)/.125)**2; k=(.80*np.exp(-r2*1.2)*(v[:,2]>0))[:,None]; col=col*(1-k)+np.array(lin(cheek))*k
    m=material('pearl',Roughness=rough,Subsurface_Weight=sss,Coat_Weight=coat,Coat_Roughness=.12); b=m.node_tree.nodes['Principled BSDF']; b.inputs['Subsurface Radius'].default_value=(1,.55,.5); b.inputs['Subsurface Scale'].default_value=.12
    o=[mesh('bubble',v,d['f'],col,m)]; em=material('enamel',eye,Roughness=.18,Coat_Weight=1.)
    for s in (-1,1): o.append(mesh('eye',*eye_mesh(s*EY['cx']),mat=em))
    put(o,loc,rot,scale); return o
def render(s,out): s.render.filepath=out; s.render.image_settings.file_format='PNG'; bpy.ops.render.render(write_still=True)

def moon(res,spp,out):
    s=base(res,spp,'#1B2A9A',.45)
    c0=np.array([0,.06])
    def z(X,Y): r=np.hypot(X-c0[0],Y-c0[1]); return .060*np.cos((r-.35)*2*np.pi/.46)*np.exp(-r*.20)+.10*r**2*.55
    def c(X,Y): r=np.hypot(X-c0[0],Y-c0[1]); return ramp(r/2.5,[(0,'#4FE0E0'),(.30,'#2F8CF0'),(.55,'#2438C8'),(.8,'#171C8C'),(1,'#2A1270')])
    mesh('pool',*grid(520,3.4,z,c),mat=material('pool',Roughness=.30,Coat_Weight=.5,Coat_Roughness=.15))
    sleeper([(0,'#C9D2FF'),(.45,'#FFFFFF'),(1,'#FFF3E6')],scale=1.02,loc=(0,.02,.80),rot=(-9,15,3))
    area((-3.2,4.2,5.2),(0,0,.5),2.4,520,'#FFF1DC'); area((4.5,-1.6,2.2),(.3,0,.6),1.6,260,'#FF6FA8'); area((-1,-4.5,2.),(0,0,.5),2.4,200,'#3FE6E0'); fill(95)
    camera(s,(0,-.55,8.2),(0,.0,.45),92); render(s,out)
def layers(res,spp,out,part='all'):
    s=base(res,spp,'#2A3FC8',.55,transparent=part=='fg')
    ctr=(-.12,-.06)
    def z(X,Y): r=np.hypot(X-ctr[0],Y-ctr[1]); return .017*np.cos((r-1.02)*2*np.pi/.86)*np.clip((r-.45)/.7,0,1)*np.exp(-r*.10)+.030*r**2
    def c(X,Y):
        r=np.hypot(X-ctr[0],Y-ctr[1]); a=ramp(.5+.17*(Y*.9-X*.75),[(0,'#2A0F78'),(.38,'#1F2BB4'),(.68,'#2A62F2'),(1,'#35C6F0')]); g=np.exp(-(r/1.25)**2)[...,None]*.35; return a*(1-g)+np.array(lin('#4C8BFF'))*g
    if part!='fg': mesh('wall',*grid(520,3.6,z,c),mat=material('wall',Roughness=.46,Coat_Weight=.12,Coat_Roughness=.35))
    if part!='bg':
        d=np.load('plain.npz'); v=d['v']; col=ramp(.5+.40*v[:,1]+.28*v[:,0],[(0,'#C00F48'),(.42,'#FF4A3C'),(1,'#FFC03A')])
        b=mesh('noise',v*np.array([-1,1,1]),d['f'][:,::-1],col,material('noise',Roughness=.24,Coat_Weight=.8,Coat_Roughness=.08,Subsurface_Weight=.25)); put([b],(.42,.40,.52),(-8,14,-10),.80)
        sleeper([(0,'#BFC8FF'),(.42,'#F6F3FF'),(1,'#FFFFFF')],scale=.92,loc=(-.20,-.19,1.14),rot=(-10,17,3),rough=.24)
    area((-3.0,4.4,5.8),(0,0,.5),2.8,590,'#FFF4E6'); area((4.6,-.6,2.2),(.3,0,.6),1.6,250,'#FF7A6A'); area((-1.8,-4.4,2.2),(0,0,.5),2.4,240,'#4AD0FF'); fill(95)
    camera(s,(0,-.55,8.2),(.0,.02,.5),69); render(s,out)
def dawn(res,spp,out):
    s=base(res,spp,'#FFC2B0',.55)
    def z(X,Y): r=np.hypot(X,Y-.06); return .045*np.cos((r-.35)*2*np.pi/.52)*np.exp(-r*.2)+.05*r**2
    def c(X,Y): return ramp(.5+.20*Y-.06*X,[(0,'#FFD9A8'),(.35,'#FF9E9C'),(.68,'#B77BE8'),(1,'#5A56E0')])
    mesh('sky',*grid(520,3.4,z,c),mat=material('sky',Roughness=.38,Coat_Weight=.35))
    sleeper([(0,'#FFC9D8'),(.5,'#FFFFFF'),(1,'#FFFFFF')],scale=1.02,loc=(0,.02,.80),rot=(-9,15,3),cheek='#FF7C92',eye='#3A1470')
    area((-3.2,4.2,5.2),(0,0,.5),2.4,430,'#FFF1DC'); area((4.5,-1.6,2.2),(.3,0,.6),1.6,170,'#8A7CFF'); area((-1,-4.5,2.),(0,0,.5),2.4,130,'#FFC27A')
    camera(s,(0,-.55,8.2),(0,.0,.45),92); render(s,out)
if __name__=='__main__':
    n,res,spp,out=sys.argv[1],int(sys.argv[2]),int(sys.argv[3]),sys.argv[4]; globals()[n](res,spp,out,*sys.argv[5:])
