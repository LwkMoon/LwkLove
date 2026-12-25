import numpy as np, random, math
from PIL import Image, ImageDraw, ImageFilter
rng=np.random.default_rng(11); R=random.Random(5)
def noise(w,h,fx,fy,o=6,g=.52):
    t=np.zeros((h,w));a=1;s=0
    for i in range(o):
        n=rng.random((max(2,int(fy*2**i)+2),max(2,int(fx*2**i)+2))).astype('float32')
        t+=a*np.asarray(Image.fromarray(n).resize((w,h),Image.BICUBIC));s+=a;a*=g
    return t/s
# clouds: how thick they are, and where light from below catches them
W,H=720,760
a=noise(W,H,2.2,5,7);warp=noise(W,H,3,4,4)
yy,xx=np.mgrid[0:H,0:W];xs=np.clip(xx+(warp-.5)*150,0,W-1).astype(int);ys=np.clip(yy+(warp-.5)*70,0,H-1).astype(int)
a=a[ys,xs];y=np.linspace(0,1,H)[:,None]
band=np.exp(-((y-.80)/.13)**2)*.20+np.exp(-((y-.46)/.12)**2)*.10*(np.abs(np.linspace(-1,1,W))[None,:]**.8)-.05
d=np.clip((a+band-.545)/.30,0,1);d=d*d*(3-2*d)
soft=np.asarray(Image.fromarray((d*255).astype('uint8')).filter(ImageFilter.GaussianBlur(16))).astype(float)/255
up=np.roll(soft,-20,0);rim=np.clip((d-up)*1.15+.22*d,0,1)*np.sqrt(d)
def alpha(m,name): Image.merge('LA',(Image.new('L',(m.shape[1],m.shape[0]),255),Image.fromarray((np.clip(m,0,1)*255).astype('uint8')))).save(name)
alpha(d*.92,'clouds.png');alpha(rim,'clouds_lit.png')
# stars and a faint milky way
S=np.zeros((900,720));mw=noise(720,900,9,12,7,.62);Y,X=np.mgrid[0:900,0:720]
dist=((X-470)*.86-(Y-420)*-.5)/1.0;core=np.exp(-(dist/95)**2);S+=np.clip((mw-.44)*2.4,0,1)*core*.17
for i in range(2100):
    x,y0=R.randrange(1,718),R.randrange(1,898)
    if R.random()>.42+.58*core[y0,x]: continue
    b=.10+.9*R.random()**7;S[y0,x]+=b
    if b>.42:
        for q,w in ((1,0),(-1,0),(0,1),(0,-1)): S[y0+q,x+w]+=b*.38
alpha(S,'stars.png')
# the city: a dark cut-out and a layer of lit windows
K=2;CW,CH=720*K,250*K
city=Image.new('L',(CW,CH),0);far=Image.new('L',(CW,CH),0);win=Image.new('L',(CW,CH),0)
D,F,L=ImageDraw.Draw(city),ImageDraw.Draw(far),ImageDraw.Draw(win)
hill=lambda x:CH-(236+22*math.sin(x/210+.6)+13*math.sin(x/83)+5*math.sin(x/31))*K/2*1.05
F.polygon([(0,CH)]+[(x,hill(x)) for x in range(0,CW+4,4)]+[(CW,CH)],fill=255)
for _ in range(120):
    x=R.randrange(-20,CW);w=R.randrange(12,46);t=hill(max(0,min(CW,x)))-R.randrange(2,34)-(R.random()<.09)*R.randrange(20,62);F.rectangle([x,t,x+w,CH],fill=255)
    if R.random()<.3:F.line([x+w/2,t,x+w/2,t-R.randrange(6,22)],fill=255,width=1)
x=-20
while x<CW:
    w=R.randrange(34,104);mid=abs(x/CW-.5)*2;top=CH-(R.randrange(150,214)+(R.random()<.15)*R.randrange(24,70)+mid*26)
    D.rectangle([x,top,x+w,CH],fill=255)
    if R.random()<.6:D.rectangle([x-2,top-3,x+w+2,top],fill=255)
    if R.random()<.55:
        q=x+R.randrange(4,max(5,w-20));k=R.randrange(9,22);D.rectangle([q,top-R.randrange(8,17),q+k,top],fill=255)
    if R.random()<.35:
        q=x+R.randrange(4,w-4);z=R.randrange(16,42);D.line([q,top,q,top-z],fill=255,width=2);D.line([q-5,top-z+5,q+5,top-z+5],fill=255,width=1);D.line([q-3,top-z+10,q+3,top-z+10],fill=255,width=1)
    for gy in range(int(top)+13,CH-60,21):
        for gx in range(int(x)+8,int(x+w)-11,15):
            if R.random()<.085:
                b=R.randrange(110,255);ww=R.choice([5,6,8]);L.rectangle([gx,gy,gx+ww,gy+R.choice([7,9])],fill=b)
                if ww==8:L.line([gx+4,gy,gx+4,gy+9],fill=0,width=1)
    x+=w+R.choice([-9,-3,0,0,5])
for _ in range(90):
    q=R.randrange(0,CW);z=int(hill(q))+R.randrange(4,40);L.ellipse([q,z,q+2,z+2],fill=R.randrange(60,190))
def tree(cx,base,s):
    D.line([cx,CH,cx,base-s*.5],fill=255,width=max(3,int(s*.07)))
    lobes=[(cx+R.gauss(0,s*.30),base-s*.62+R.gauss(0,s*.17),s*R.uniform(.14,.27)) for _ in range(13)]
    for lx,ly,lr in lobes:
        L.ellipse([lx-lr,ly-lr,lx+lr,ly+lr],fill=0);D.ellipse([lx-lr*.8,ly-lr*.8,lx+lr*.8,ly+lr*.8],fill=255)
        for _ in range(int(lr*lr*.42)):
            r=lr*(.62+.52*R.random());t=R.random()*6.283;px,py=lx+r*math.cos(t),ly+r*math.sin(t);k=R.uniform(1.2,3.1);D.ellipse([px-k,py-k*.7,px+k,py+k*.7],fill=255)
for cx,b,s in ((30,CH-140,230),(140,CH-120,140),(-14,CH-100,200),(CW-36,CH-140,250),(CW-160,CH-122,150),(CW-262,CH-120,96),(CW*.44,CH-118,84),(CW*.28,CH-120,70)): tree(cx,b,s)
L.bitmap((0,0),Image.new('L',(CW,CH),0),fill=0)
A=lambda m:np.asarray(m.resize((CW//2*2,CH//2*2),Image.LANCZOS)).astype(float)/255
alpha(A(city),'city.png');alpha(A(far.filter(ImageFilter.GaussianBlur(1.2))),'city_far.png');alpha(A(win.filter(ImageFilter.GaussianBlur(.6))),'windows.png')
