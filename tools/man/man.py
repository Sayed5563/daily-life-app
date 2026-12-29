# Puts the man together from the free MakeHuman parts (CC0) and renders him.
import bpy, json, math, numpy as np, os
from mathutils import Matrix, Vector
G=os.environ['MAKEHUMAN']+'/'
D=os.environ['MAKEHUMAN_ASSETS']+'/'
V3=lambda *a: np.array(a,float)
def unit(v): return v/np.linalg.norm(v)
def smooth(a,b,x): t=np.clip((x-a)/(b-a),0,1); return t*t*(3-2*t)

# ---- shape
def load_base():
    v=[];vt=[];f=[];ft=[];g=''
    for l in open(G+'3dobjs/base.obj'):
        p=l.split()
        if not p: continue
        if p[0]=='v': v.append([float(x) for x in p[1:4]])
        elif p[0]=='vt': vt.append([float(x) for x in p[1:3]])
        elif p[0]=='g': g=p[1]
        elif p[0]=='f' and g=='body':
            q=[x.split('/') for x in p[1:]]; f.append([int(x[0])-1 for x in q]); ft.append([int(x[1])-1 for x in q])
    return np.array(v),np.array(vt),f,ft
def target(v,name,w):
    for l in open(G+'targets/macrodetails/'+name+'.target'):
        if l[0]=='#' or not l.strip(): continue
        p=l.split(); v[int(p[0])]+=w*np.array([float(x) for x in p[1:4]])
B,VT,F,FT=load_base()
for n,w in (('caucasian',.55),('african',.2),('asian',.25)): target(B,n+'-male-young',w)
MUS=.62
for m,w in (('maxmuscle',MUS),('averagemuscle',1-MUS)):
    target(B,f'universal-male-young-{m}-averageweight',w)
    target(B,f'proportions/male-young-{m}-averageweight-idealproportions',w*.6)
def conv(a): a=np.asarray(a,float); return np.stack([a[...,0],-a[...,2],a[...,1]],-1)/10

# ---- skeleton
sk=json.load(open(G+'rigs/default.mhskel')); wt=json.load(open(G+'rigs/default_weights.mhw'))['weights']
J=lambda n: conv(B[sk['joints'][n]].mean(0))
def head(b): return J(sk['bones'][b]['head'])
def tail(b): return J(sk['bones'][b]['tail'])
def owner(b):
    s=b[-2:] if b[-2:] in('.L','.R') else ''; n=b[:-2] if s else b
    if n in('root','pelvis'): return 'pelvis'
    if n.startswith('spine') or n.startswith('neck'): return n
    if n=='breast': return 'spine02'
    if n in('clavicle','shoulder01'): return 'clav'+s
    if n.startswith('upperarm'): return 'uarm'+s
    if n.startswith('lowerarm'): return n.replace('lowerarm0','farm')+s
    if n=='wrist' or n.startswith('metacarpal'): return 'hand'+s
    if n.startswith('finger'): return n+s
    if n.startswith('upperleg'): return 'thigh'+s
    if n.startswith('lowerleg'): return 'shin'+s
    if n=='foot': return 'foot'+s
    if n.startswith('toe'): return 'toe'+s
    return 'head'
W={}
for b,l in wt.items():
    a=W.setdefault(owner(b),np.zeros(len(B)))
    for i,w in l: a[i]+=w
tot=sum(W.values()); tot[tot==0]=1
for b in W: W[b]=W[b]/tot
P0=conv(B); FLOOR=P0[[i for f in F for i in f],2].min(); P0[:,2]-=FLOOR
_J=J; J=lambda n: _J(n)-V3(0,0,FLOOR)

def proxy(path):
    """Fits clothes, hair and eyes to the body."""
    sc={}; rows=[]; dele=[]; mode=None; zd=0
    for l in open(path):
        p=l.split()
        if not p or p[0][0]=='#': continue
        if p[0] in('x_scale','y_scale','z_scale'): sc[p[0][0]]=(int(p[1]),int(p[2]),float(p[3]))
        elif p[0]=='verts': mode='v'
        elif p[0]=='delete_verts': mode='d'
        elif mode=='v' and (p[0].isdigit()):
            if len(p)==1: rows.append(([int(p[0])]*3,[1,0,0],[0,0,0]))
            else: rows.append(([int(x) for x in p[:3]],[float(x) for x in p[3:6]],[float(x) for x in p[6:9]]))
        elif mode=='d' and p[0].isdigit():
            i=0
            while i<len(p):
                if i+2<len(p) and p[i+1]=='-': dele+=range(int(p[i]),int(p[i+2])+1); i+=3
                else: dele.append(int(p[i])); i+=1
    S=V3(*[abs(B[sc[a][0],k]-B[sc[a][1],k])/sc[a][2] if a in sc else 1 for k,a in enumerate('xyz')])
    I=np.array([r[0] for r in rows]);w=np.array([r[1] for r in rows]);o=np.array([r[2] for r in rows])
    pos=(B[I]*w[...,None]).sum(1)+o*S
    pos=conv(pos)-V3(0,0,FLOOR)
    ww={b:np.clip((a[I]*w).sum(1),0,None) for b,a in W.items()}
    t=sum(ww.values()); t[t==0]=1
    return pos,{b:a/t for b,a in ww.items()},dele
def geo(npz):
    z=np.load(npz,allow_pickle=False) if False else np.load(npz)
    f=[];ft=[]
    for a,b in zip(z['fvert'],z['fuvs']):
        k=4 if len(set(a))==4 else 3
        f.append([int(x) for x in a[:k]]); ft.append([int(x) for x in b[:k]])
    return f,ft,z['texco']

# ---- blender
def clean():
    bpy.ops.wm.read_factory_settings(use_empty=True)
def mesh(name,pos,faces,uvf,uv,weights,arm,mat,muscle=None,sub=1):
    me=bpy.data.meshes.new(name)
    used=sorted({i for f in faces for i in f}); m={i:k for k,i in enumerate(used)}
    me.from_pydata([tuple(p) for p in pos[used]],[],[[m[i] for i in f] for f in faces]); 
    ul=me.uv_layers.new(name='uv'); k=0
    for f in uvf:
        for i in f: ul.data[k].uv=tuple(uv[i]); k+=1
    for p in me.polygons: p.use_smooth=True
    if muscle is not None:
        a=me.attributes.new('muscle','FLOAT','POINT'); a.data.foreach_set('value',muscle[used].astype(np.float32))
    o=bpy.data.objects.new(name,me); bpy.context.collection.objects.link(o); me.materials.append(mat)
    for b,w in weights.items():
        ids=[k for k,i in enumerate(used) if w[i]>.001]
        if not ids: continue
        vg=o.vertex_groups.new(name=b)
        for k in ids: vg.add([k],float(w[used[k]]),'REPLACE')
    a=o.modifiers.new('arm','ARMATURE'); a.object=arm; a.use_deform_preserve_volume=True
    s=o.modifiers.new('sub','SUBSURF'); s.levels=s.render_levels=sub
    return o
def material(name,tex=None,color=(1,1,1),rough=.6,normal=None,alpha=False,muscle=False,sss=0,tint=None,sheen=0):
    m=bpy.data.materials.new(name); m.use_nodes=True; nt=m.node_tree; n=nt.nodes; L=nt.links.new
    b=next(x for x in n if x.type=='BSDF_PRINCIPLED'); b.inputs['Roughness'].default_value=rough
    c=None
    if tex:
        t=n.new('ShaderNodeTexImage'); t.image=bpy.data.images.load(tex); c=t.outputs['Color']
        if alpha: L(t.outputs['Alpha'],b.inputs['Alpha'])
        if tint:
            h=n.new('ShaderNodeHueSaturation'); h.inputs['Hue'].default_value,h.inputs['Saturation'].default_value,h.inputs['Value'].default_value=tint; L(c,h.inputs['Color']); c=h.outputs['Color']
    if c is None:
        r=n.new('ShaderNodeRGB'); r.outputs[0].default_value=(*color,1); c=r.outputs[0]
    if muscle:
        a=n.new('ShaderNodeAttribute'); a.attribute_name='muscle'
        x=n.new('ShaderNodeMix'); x.data_type='RGBA'; L(a.outputs['Fac'],x.inputs['Factor']); L(c,x.inputs[6]); x.inputs[7].default_value=(.86,.095,.012,1); c=x.outputs[2]
    L(c,b.inputs['Base Color'])
    if normal:
        t=n.new('ShaderNodeTexImage'); t.image=bpy.data.images.load(normal); t.image.colorspace_settings.name='Non-Color'
        q=n.new('ShaderNodeNormalMap'); q.inputs['Strength'].default_value=.9; L(t.outputs['Color'],q.inputs['Color']); L(q.outputs['Normal'],b.inputs['Normal'])
    if sss: b.inputs['Subsurface Weight'].default_value=sss; b.inputs['Subsurface Radius'].default_value=(.012,.005,.003); b.inputs['Subsurface Scale'].default_value=1
    if sheen: b.inputs['Sheen Weight'].default_value=sheen
    return m

SPINE=['spine05','spine04','spine03','spine02','spine01']; NECK=['neck01','neck02','neck03']
def bones():
    """name -> (head, tail) at rest."""
    b={'pelvis':(J('root____head'),J('spine05____head'))}
    for n in SPINE+NECK+['head']: b[n]=(J(n+'____head'),J(n+'____tail'))
    for s in('.L','.R'):
        q=lambda n,e: J(f'{n}{s}____{e}')
        b['clav'+s]=(q('clavicle','head'),q('upperarm01','head'))
        b['uarm'+s]=(q('upperarm01','head'),q('lowerarm01','head'))
        b['farm1'+s]=(q('lowerarm01','head'),q('wrist','head')); b['farm2'+s]=b['farm1'+s]
        b['hand'+s]=(q('wrist','head'),q('finger3-1','head'))
        for k in range(1,6):
            for j in(1,2,3): b[f'finger{k}-{j}{s}']=(q(f'finger{k}-{j}','head'),q(f'finger{k}-{j}','tail'))
        b['thigh'+s]=(q('upperleg01','head'),q('lowerleg01','head')); b['shin'+s]=(q('lowerleg01','head'),q('foot','head'))
        b['foot'+s]=(q('foot','head'),q('toe2-1','head')); b['toe'+s]=(q('toe2-1','head'),q('toe2-3','tail'))
    return b
R=bones()
FWD=V3(0,-1,0); UP=V3(0,0,1); X=V3(1,0,0)
def frame(d,h):
    """Columns: along the bone, the hinge, the rest."""
    d=unit(d); h=unit(h-d*(h@d)); return np.stack([d,h,np.cross(d,h)],1)
def rot(axis,deg):
    a=unit(np.asarray(axis,float)); return np.array(Matrix.Rotation(math.radians(deg),3,Vector(a)))
def T(r,p0,p1):
    """Turn r about p0, then move p0 to p1."""
    m=np.eye(4); m[:3,:3]=r; m[:3,3]=p1-r@p0; return m
ap=lambda m,p: m[:3,:3]@p+m[:3,3]
