# Fades the shadow out towards the edges and packs the pictures for the app.
import sys,glob,os,numpy as np
from PIL import Image
src,dst=sys.argv[1:3]; os.makedirs(dst,exist_ok=True); tot=0
for f in sorted(glob.glob(src+'/*.png')):
    a=np.asarray(Image.open(f).convert('RGBA')).astype(float); h,w=a.shape[:2]
    y,x=np.mgrid[0:h,0:w]; d=np.minimum(np.minimum(x,w-1-x)/(w*.12),np.minimum(y,h-1-y)/(h*.07)); e=np.clip(d,0,1); e=e*e*(3-2*e)
    dark=(a[...,:3].max(-1)<12)&(a[...,3]<200)  # only shadow
    k=np.where(dark,e,1); al=a[...,3]*k; al[dark&(al<3)]=0; a[...,3]=al
    o=f'{dst}/{os.path.basename(f)[:-4]}.webp'; Image.fromarray(a.round().astype('uint8')).save(o,quality=80,alpha_quality=80,method=6); tot+=os.path.getsize(o)
print(round(tot/1e6,2),'MB')
