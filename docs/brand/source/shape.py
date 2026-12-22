# The app's own bubble (three soft corners, one square corner) as a real solid: pillowed, with sleeping eyes pressed into it.
import numpy as np
from skimage import measure
W,H=1.0,.82
RAD=dict(tr=.52,br=.52,tl=.52,bl=.13)
def bub2(x,y,w=W,h=H,rad=RAD):
    r=np.where(x>0,np.where(y>0,rad['tr'],rad['br']),np.where(y>0,rad['tl'],rad['bl']))
    qx=np.abs(x)-w+r; qy=np.abs(y)-h+r
    return np.minimum(np.maximum(qx,qy),0)+np.hypot(np.maximum(qx,0),np.maximum(qy,0))-r
def smax(a,b,k): h=np.clip(.5-.5*(b-a)/k,0,1); return a*h+b*(1-h)+k*h*(1-h)
EY=dict(cx=.40,cy=.05,w=.205,d=.135)
def eye_curve(cx,n=60):
    t=np.linspace(-1,1,n); return cx+EY['w']*t, EY['cy']-EY['d']*(1-np.abs(t)**2)+EY['d']*.35
def dome(x,y): # how far the front swells
    return .20*np.clip(1-(x/1.08)**2,0,1)*np.clip(1-(y/.92)**2,0,1)
def soft(d,step):
    from scipy.ndimage import gaussian_filter
    g=gaussian_filter(d,.075/step); k=np.clip((-d-.02)/.16,0,1); return d*(1-k)+g*k
def eye_dist(X,Y):
    d=np.full(X.shape,9.)
    for c in (-EY['cx'],EY['cx']):
        ex,ey=eye_curve(c)
        for a,b in zip(ex,ey): d=np.minimum(d,np.hypot(X-a,Y-b))
    return d
def bubble_mesh(step=.0125,hz=.30,r=.285,eyes=True):
    xs=np.arange(-1.15,1.15,step); ys=np.arange(-.97,.97,step); zs=np.arange(-.45,.66,step)
    X,Y=np.meshgrid(xs,ys,indexing='ij'); d2=soft(bub2(X,Y),step); dm=dome(X,Y); ed=eye_dist(X,Y) if eyes else None
    V=np.empty((len(xs),len(ys),len(zs)),np.float32)
    front=hz+dm
    for i,z in enumerate(zs):
        zz=np.where(z>0,z*hz/front,z)
        a=d2+r; b=np.abs(zz)-hz+r
        f=np.minimum(np.maximum(a,b),0)+np.hypot(np.maximum(a,0),np.maximum(b,0))-r
        if eyes:
            t=np.hypot(ed,z-front)-.068
            f=smax(f,-t,.035)
        V[:,:,i]=f
    v,F,_,_=measure.marching_cubes(V,0,spacing=(step,)*3); v+=np.array([xs[0],ys[0],zs[0]])
    return v,F[:,::-1]
def eye_mesh(cx,rad=.052,hz=.30,n=60,m=20):
    ex,ey=eye_curve(cx,n); ez=hz+dome(ex,ey)-.034
    P=np.stack([ex,ey,ez],1); T=np.gradient(P,axis=0); T/=np.linalg.norm(T,axis=1)[:,None]
    N=np.array([0,0,1.]); B=np.cross(T,N); B/=np.linalg.norm(B,axis=1)[:,None]; N2=np.cross(B,T)
    a=np.linspace(0,2*np.pi,m,endpoint=False); rings=[]
    caps=[(-1,k) for k in np.linspace(np.pi/2,0,8)[:-1]]
    def ring(p,t,b,nn,r): return p+r*(np.cos(a)[:,None]*b+np.sin(a)[:,None]*nn)
    for k in np.linspace(np.pi/2*.98,0,8)[:-1]: rings.append(ring(P[0]-T[0]*rad*np.sin(k),T[0],B[0],N2[0],rad*np.cos(k)))
    for i in range(n): rings.append(ring(P[i],T[i],B[i],N2[i],rad))
    for k in np.linspace(0,np.pi/2*.98,8)[1:]: rings.append(ring(P[-1]+T[-1]*rad*np.sin(k),T[-1],B[-1],N2[-1],rad*np.cos(k)))
    v=np.concatenate(rings); F=[]
    for i in range(len(rings)-1):
        for j in range(m): F.append((i*m+j,i*m+(j+1)%m,(i+1)*m+(j+1)%m,(i+1)*m+j))
    F.append(tuple(range(m))[::-1]); F.append(tuple((len(rings)-1)*m+j for j in range(m)))
    return v,F
if __name__=='__main__':
    v,f=bubble_mesh(); print(v.shape,f.shape,v.min(0),v.max(0)); np.savez('bub.npz',v=v,f=f)
    v2,f2=bubble_mesh(eyes=False); np.savez('plain.npz',v=v2,f=f2)
