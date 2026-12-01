import json, math, numpy as np, sys
from PIL import Image, ImageDraw
A='/home/claude/base/assets/rptag/'
def rot(axis,ang):
    a=math.radians(ang);c,s=math.cos(a),math.sin(a)
    return {'x':np.array([[1,0,0],[0,c,-s],[0,s,c]]),'y':np.array([[c,0,s],[0,1,0],[-s,0,c]]),'z':np.array([[c,-s,0],[s,c,0],[0,0,1]])}[axis]
def load(slug,frame=2):
    p=Image.open(A+f'textures/item/rune_{slug}.png').convert('RGBA')
    f=Image.open(A+f'textures/item/rune_{slug}_fx.png').convert('RGBA')
    w=f.size[0]; fr=f.crop((0,w*frame,w,w*(frame+1)))
    return {'p':p,'fx':fr}
def render(slug,size=420,yaw=28,pitch=16,back=False,frame=2,bg=(34,36,48)):
    j=json.load(open(A+f'models/item/rune_{slug}.json')); T=load(slug,frame)
    V=rot('x',-pitch)@rot('y',yaw+(180 if back else 0)); faces=[]
    for e in j['elements']:
        f=np.array(e['from'],float);t=np.array(e['to'],float);R=np.eye(3)
        if 'rotation' in e: R=rot(e['rotation']['axis'],e['rotation']['angle'])
        o=np.array([8,8,8.]); P=lambda p:V@(R@(np.array(p)-o))
        x0,y0,z0=f;x1,y1,z1=t
        D={'south':([x0,y1,z1],[x1,y1,z1],[x1,y0,z1],[x0,y0,z1],(0,0,1)),'north':([x1,y1,z0],[x0,y1,z0],[x0,y0,z0],[x1,y0,z0],(0,0,-1)),
           'east':([x1,y1,z1],[x1,y1,z0],[x1,y0,z0],[x1,y0,z1],(1,0,0)),'west':([x0,y1,z0],[x0,y1,z1],[x0,y0,z1],[x0,y0,z0],(-1,0,0)),
           'up':([x0,y1,z0],[x1,y1,z0],[x1,y1,z1],[x0,y1,z1],(0,1,0)),'down':([x0,y0,z1],[x1,y0,z1],[x1,y0,z0],[x0,y0,z0],(0,-1,0))}
        for k,(tl,tr,br,bl,n) in D.items():
            n=V@(R@np.array(n,float))
            if n[2]<=0.001: continue
            fc=e['faces'][k]; img=T['fx' if fc['texture']=='#fx' else 'p']; S=img.size[0]/16
            u0,v0,u1,v1=fc['uv']; reg=img.crop((int(u0*S)+1,int(v0*S)+1,int(u1*S)-1,int(v1*S)-1))
            if fc.get('rotation',0): reg=reg.rotate(-fc['rotation'],expand=True)
            pts=[P(q) for q in (tl,tr,br,bl)]
            lit=0.62+0.38*max(0,float(np.dot(n,[-0.3,0.6,0.75]))); emis='neoforge_data' in fc
            faces.append((sum(p[2] for p in pts)/4,pts,reg,1.0 if emis else lit))
    faces.sort(key=lambda f:f[0]); S=size; im=Image.new('RGBA',(S,S),bg+(255,)); sc=S/17.5
    for _,pts,reg,lit in faces:
        sp=[(S/2+p[0]*sc,S/2-p[1]*sc) for p in pts]
        TL,TR,BR,BL=sp; M=np.array([[TR[0]-TL[0],BL[0]-TL[0]],[TR[1]-TL[1],BL[1]-TL[1]]])
        if abs(np.linalg.det(M))<1e-4: continue
        Mi=np.linalg.inv(M); w,h=reg.size
        a,b=Mi[0]*w; c,d=Mi[1]*h
        cx=-(a*TL[0]+b*TL[1]); cy=-(c*TL[0]+d*TL[1])
        layer=reg.transform((S,S),Image.AFFINE,(a,b,cx,c,d,cy),resample=Image.BILINEAR)
        arr=np.array(layer).astype(float); arr[...,:3]*=lit; layer=Image.fromarray(np.clip(arr,0,255).astype(np.uint8),'RGBA')
        mask=Image.new('L',(S,S),0); ImageDraw.Draw(mask).polygon(sp,fill=255)
        al=np.array(layer.split()[3]); al=(np.array(mask)>0)*(al>40)*255
        layer.putalpha(Image.fromarray(al.astype(np.uint8))); im=Image.alpha_composite(im,layer)
    return im.convert('RGB')
if __name__=='__main__':
    sl='origin blood pride memory conflict sacrifice eternity'.split()
    out=sys.argv[1] if len(sys.argv)>1 else '/tmp/relics_prev.png'
    W=Image.new('RGB',(420*4,420*2),(34,36,48))
    for i,s in enumerate(sl): W.paste(render(s),((i%4)*420,(i//4)*420))
    W.save(out)
