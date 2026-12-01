"""Gerador dos modelos 3D das runas: atlas pintado (estático + animado) + elementos JSON."""
import numpy as np, json, math, random, os
from PIL import Image
OUT='/home/claude/base/assets/rptag/'
RES=16            # px por unidade de uv (16 uv = 256 px)
NF=8              # quadros da textura animada
rng0=random.Random(7)

def lerp(a,b,t): return a+(b-a)*t
def col(c): return np.array(c,float)

def vnoise(x,y,seed=0,scale=1.0):
    """ruído de valor suave (periódico em ~64 células), x,y arrays."""
    x=x*scale; y=y*scale
    xi=np.floor(x).astype(int); yi=np.floor(y).astype(int); xf=x-xi; yf=y-yi
    def h(i,j): 
        n=(i*374761393+j*668265263+seed*1442695041)&0xffffffff
        n=((n^(n>>13))*1274126177)&0xffffffff
        return (n&0xffff)/65535.0
    u=xf*xf*(3-2*xf); v=yf*yf*(3-2*yf)
    a=h(xi,yi);b=h(xi+1,yi);c=h(xi,yi+1);d=h(xi+1,yi+1)
    return lerp(lerp(a,b,u),lerp(c,d,u),v)

class Atlas:
    def __init__(s,frames=1):
        s.frames=frames; s.px=16*RES; s.x=0.0; s.y=0.0; s.rh=0.0; s.items=[]
    def alloc(s,w,h,paint):
        w=max(w,0.5); h=max(h,0.5)
        if s.x+w>16: s.x=0; s.y+=s.rh+0.15; s.rh=0
        assert s.y+h<=16.01, "atlas cheio"
        r=(round(s.x,3),round(s.y,3),round(s.x+w,3),round(s.y+h,3))
        s.items.append((r,paint)); s.x+=w+0.15; s.rh=max(s.rh,h); return r
    def save(s,path):
        if s.frames==1:
            im=np.zeros((s.px,s.px,4),np.uint8)
            for r,p in s.items: s._blit(im,r,p,None)
            Image.fromarray(im,'RGBA').save(path)
        else:
            ims=[]
            for f in range(s.frames):
                im=np.zeros((s.px,s.px,4),np.uint8)
                for r,p in s.items: s._blit(im,r,p,f/s.frames)
                ims.append(im)
            Image.fromarray(np.concatenate(ims,0),'RGBA').save(path)
            json.dump({"animation":{"frametime":2,"interpolate":True}},open(path+'.mcmeta','w'))
    @staticmethod
    def _blit(im,r,p,phase):
        x0,y0,x1,y1=[int(round(v*RES)) for v in r]
        w,h=x1-x0,y1-y0
        arr=p(w,h,phase)
        im[y0:y1,x0:x1]=np.clip(arr,0,255).astype(np.uint8)

def grid(w,h):
    """coordenadas em unidades, centradas, y para cima."""
    xs=(np.arange(w)+.5)/RES-w/RES/2; ys=-((np.arange(h)+.5)/RES-h/RES/2)
    return np.meshgrid(xs,ys)

def rgba(rgb,alpha):
    a=np.zeros(rgb.shape[:2]+(4,)); a[...,:3]=rgb; a[...,3]=alpha*255; return a

def bands(rho,X,Y,outer,spec,phase=None,glow=None,seed=1,inner=0.0):
    """spec: lista de (r0,r1,corA,corB,ruido). Cada faixa pinta com gradiente r0->r1 (corA->corB)."""
    rgb=np.zeros(rho.shape+(3,))+spec[0][2]
    for (r0,r1,ca,cb,nz) in spec:
        m=((rho>=r0)&(rho<r1)).astype(float)[...,None]
        t=np.clip((rho-r0)/max(r1-r0,1e-6),0,1)[...,None]
        c=lerp(col(ca),col(cb),t)
        if nz: c=c*(1+nz*(vnoise(X,Y,seed,2.3)[...,None]-.5)*2)
        rgb=rgb*(1-m)+c*m
    if glow is not None and phase is not None:
        wave=0.5+0.5*np.sin(2*math.pi*(rho*glow-phase))
        rgb=rgb*(0.85+0.3*wave[...,None])
    alpha=np.clip((outer-rho)*RES*0.7,0,1)*(np.clip((rho-inner)*RES*0.7,0,1) if inner>0 else 1.0)
    return rgb,alpha

def strip_paint(r_len,half_w,spec,outer,transpose=False,glow=None,seed=1,inner=0.0):
    def p(w,h,phase):
        X,Y=grid(w,h)
        if transpose: X,Y=Y,X     # tira vertical: u across, v along
        rho=np.sqrt(X*X+Y*Y)
        rgb,a=bands(rho,X,Y,outer,spec,phase,glow,seed,inner)
        return rgba(rgb,a)
    return p

def flat_paint(c0,c1=None,noise=0.0,vertical=True,sweep=False,glint=0.0,seed=2):
    """cor chapada/gradiente; com phase vira brilho animado (varredura diagonal)."""
    def p(w,h,phase):
        X,Y=grid(w,h); t=((Y-Y.min())/(Y.max()-Y.min()+1e-9)) if vertical else ((X-X.min())/(X.max()-X.min()+1e-9))
        c=lerp(col(c0)[None,None,:],col(c1 if c1 else c0)[None,None,:],t[...,None])
        if noise: c=c*(1+noise*(vnoise(X,Y,seed,2.0)[...,None]-.5)*2)
        if phase is not None:
            pulse=0.88+0.18*math.sin(2*math.pi*phase)
            c=c*pulse
            if glint>0:
                d=(X*0.7+Y*0.7)/ max(1e-6,(abs(X).max()+abs(Y).max())*0.7)
                pos=-1.3+2.6*phase
                c=c+glint*np.exp(-((d-pos)/0.22)**2)[...,None]*255*0.55
        return rgba(c,np.ones(t.shape))
    return p

def star_paint(c0,c1):
    def p(w,h,phase):
        X,Y=grid(w,h); rho=np.sqrt(X*X+Y*Y)
        c=lerp(col(c0)[None,None,:],col(c1)[None,None,:],np.clip(rho/ (max(w,h)/RES*0.5),0,1)[...,None])
        if phase is not None:
            c=c*(0.9+0.2*math.sin(2*math.pi*phase))
            sw=np.exp(-(((X+Y)/ (max(w,h)/RES)-(-0.6+1.2*phase))/0.18)**2)
            c=c+sw[...,None]*160
        return rgba(c,np.ones(rho.shape))
    return p

class Model:
    def __init__(s,P,F): s.e=[]; s.P=P; s.F=F; s.reg={}
    def region(s,key,atlas,w,h,paint):
        r=atlas.alloc(w,h,paint); s.reg[key]=(atlas,r); return r
    def _face(s,key):
        atlas,r=s.reg[key]; return {"uv":[r[0],r[1],r[2],r[3]],"texture":"#fx" if atlas is s.F else "#p"}
    def box(s,f,t,front,side=None,rot=None,both=True,emit=False,back=None,flip_back=True,frot=0,nfront=False):
        """front: chave de região (south/north/up/down). side: chave p/ leste/oeste. emit: faces em brilho total."""
        side=side or front
        def mk(f,t,mirror):
            ff={}
            ff['south' if not mirror else 'north']=s._face(front if not mirror else (back or front))
            if frot: ff['south' if not mirror else 'north']['rotation']=frot
            ff['north' if not mirror else 'south']=s._face(front if (nfront and not mirror) else side)
            if nfront and not mirror and frot: ff['north']['rotation']=frot
            for k in ('east','west','up','down'): ff[k]=s._face(side)
            if emit:
                for k in ff: ff[k]["neoforge_data"]={"block_light":15,"sky_light":15,"ambient_occlusion":False}
            el={"from":[round(v,3) for v in f],"to":[round(v,3) for v in t],"faces":ff}
            if rot: assert rot[1] in (-45,-22.5,22.5,45,0); el["rotation"]={"angle":rot[1],"axis":rot[0],"origin":[8,8,8]}
            return el
        s.e.append(mk(f,t,False))
        if both and (f[2]+t[2])/2>8.2:
            s.e.append(mk([f[0],f[1],16-t[2]],[t[0],t[1],16-f[2]],True))
    # --- disco de 16 lados (8 barras com o mesmo recorte radial; simétrico, então o sinal da rotação não importa)
    def disc(s,name,r,z0,z1,spec,rim,outer=None,emit=False,glow=None,atlas=None,both=True,seed=1,inner=0.0):
        a=r*math.tan(math.radians(11.25)); atlas=atlas or (s.F if emit else s.P)
        outer=outer or r
        s.region(name+'_h',atlas,2*r,2*a,strip_paint(r,a,spec,outer,False,glow,seed,inner))
        s.region(name+'_s',s.P if not emit else s.F,2.0,1.0,rim)
        nfront=z0<8.2
        if nfront: z0=min(z0,16-z1)
        k=0
        for (orient,rot) in (('h',None),('v',None),('h',('z',45)),('h',('z',-45)),('h',('z',22.5)),('h',('z',-22.5)),('v',('z',22.5)),('v',('z',-22.5))):
            dz=0.015*k; k+=1
            if orient=='h': f=[8-r,8-a,z0]; t=[8+r,8+a,z1-dz]
            else: f=[8-a,8-r,z0]; t=[8+a,8+r,z1-dz]
            s.box(f,t,name+'_h',name+'_s',rot,both,emit,frot=(90 if orient=='v' else 0),nfront=nfront)
    def prism(s,r,y0,y1,facets,emit=True,both=False):
        """nível octogonal de cristal (4 barras: 0°, 90°, ±45° em torno do eixo y). facets: 2 chaves de região (claro/escuro)."""
        a=r*math.tan(math.radians(22.5))
        for k,(orient,rot) in enumerate((('h',None),('v',None),('h',('y',45)),('h',('y',-45)))):
            fc=facets[k%2]; dy=0.012*k
            if orient=='h': f=[8-r,y0,8-a]; t=[8+r,y1-dy,8+a]
            else: f=[8-a,y0,8-r]; t=[8+a,y1-dy,8+r]
            s.box(f,t,fc,fc,rot,False,emit)
    def ray(s,name_reg,phi,r0,r1,w,z0,z1,both=True,emit=False,thick=None):
        """barra radial no ângulo phi (múltiplo de 22.5), de r0 a r1 a partir do centro (8,8)."""
        c=round(phi/90.0)*90 % 360; rot=phi-round(phi/90.0)*90
        dx,dy={0:(1,0),90:(0,1),180:(-1,0),270:(0,-1)}[int(c)]
        if dx!=0: f=[8+min(dx*r0,dx*r1),8-w/2,z0]; t=[8+max(dx*r0,dx*r1),8+w/2,z1]
        else: f=[8-w/2,8+min(dy*r0,dy*r1),z0]; t=[8+w/2,8+max(dy*r0,dy*r1),z1]
        s.box(f,t,name_reg,None,('z',rot) if abs(rot)>1e-6 else None,both,emit)
    def save(s,slug,display):
        j={"gui_light":"front","textures":{"p":"rptag:item/rune_%s"%slug,"fx":"rptag:item/rune_%s_fx"%slug,"particle":"rptag:item/rune_%s"%slug},"elements":s.e,"display":display}
        json.dump(j,open(OUT+f'models/item/rune_{slug}.json','w'))
        s.P.save(OUT+f'textures/item/rune_{slug}.png'); s.F.save(OUT+f'textures/item/rune_{slug}_fx.png')

DISP={"gui":{"rotation":[16,-28,0],"translation":[0,0,0],"scale":[1.15,1.15,1.15]},
"ground":{"rotation":[0,0,0],"translation":[0,3,0],"scale":[0.65,0.65,0.65]},
"head":{"rotation":[0,180,0],"translation":[0,13,7],"scale":[1,1,1]},
"fixed":{"rotation":[0,180,0],"translation":[0,0,0],"scale":[1.15,1.15,1.15]},
"thirdperson_righthand":{"rotation":[0,0,0],"translation":[0,3,1],"scale":[0.62,0.62,0.62]},
"thirdperson_lefthand":{"rotation":[0,0,0],"translation":[0,3,1],"scale":[0.62,0.62,0.62]},
"firstperson_righthand":{"rotation":[0,-90,25],"translation":[1.13,3.2,1.13],"scale":[0.75,0.75,0.75]},
"firstperson_lefthand":{"rotation":[0,-90,25],"translation":[1.13,3.2,1.13],"scale":[0.75,0.75,0.75]}}
