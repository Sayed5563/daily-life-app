from man import *
def region(p,side_free=True):
    pass
def masks(p,w):
    """Where each muscle lies, from the body at rest. p: points."""
    out={}
    ax=np.abs(p[:,0]); 
    def along(b):
        a,c=R[b]; a=a*V3(1,1,1); d=c-a; q=p.copy(); q[:,0]=ax; t=((q-a)@d)/(d@d); r=q-(a+t[:,None]*d); r/= (np.linalg.norm(r,axis=1)[:,None]+1e-9); return t,r
    legs=(p[:,2]<R['thigh.L'][0][2]+.13)
    band=lambda t,a,b,c,d: smooth(a,b,t)*(1-smooth(c,d,t))
    t,r=along('thigh.L'); f=-r[:,1]
    arm=np.clip(sum(w[b] for b in w if b[:4] in('uarm','farm','hand','fing')),0,1)
    out['quads']=band(t,.10,.34,.78,.93)*smooth(.35,.8,f)*(1-arm)*(ax>.02)
    out['hams']=band(t,.22,.38,.80,.95)*smooth(.3,.75,-f)*(1-arm)
    hip=R['thigh.L'][0]
    c=V3(hip[0]*.95,hip[1]+.10,hip[2]-.005); q=p.copy(); q[:,0]=ax
    e=np.sqrt((((q-c)/V3(.105,.12,.115))**2).sum(1)); out['glutes']=(1-smooth(.72,1.05,e))*smooth(.015,.045,p[:,1]-hip[1])*(1-arm)
    sh=R['uarm.L'][0]; 
    c=V3(sh[0]*.55,sh[1]-.12,sh[2]-.075); e=np.sqrt((((q-c)/V3(.105,.12,.07))**2).sum(1)); front=smooth(.0,.04,sh[1]-p[:,1]); out['chest']=(1-smooth(.72,1.05,e))*front*(1-.0*arm)
    t,r=along('uarm.L'); 
    out['shoulder']=np.maximum(0,(1-smooth(.25,.45,t))*smooth(-.35,-.12,t)*smooth(.0,.45,-r[:,1]*.8+r[:,2]*.55+.2))*smooth(.1,.5,arm+smooth(sh[0]-.06,sh[0]-.02,ax))
    out['triceps']=band(t,.18,.32,.78,.92)*smooth(.1,.5,r[:,1]*.9-r[:,2]*.2)*smooth(.3,.8,arm)
    return out
SOLE=0
def build(work,shirt=(.09,.19,.36),shorts=(.05,.062,.09)):
    clean()
    a=bpy.data.armatures.new('a'); arm=bpy.data.objects.new('arm',a); bpy.context.collection.objects.link(arm); bpy.context.view_layer.objects.active=arm
    bpy.ops.object.mode_set(mode='EDIT')
    for n,(h,t) in R.items():
        b=a.edit_bones.new(n); b.head=h; b.tail=t if np.linalg.norm(t-h)>.004 else h+V3(0,0,.02)
    bpy.ops.object.mode_set(mode='OBJECT')
    def mus(p,w):
        m=masks(p,w); return np.max([m[w] for w in work],0) if work else np.zeros(len(p))
    skin=material('skin',D+'skins/textures/young_lightskinned_male_diffuse2.png',rough=.52,muscle=True,sss=.12,tint=(.5,.92,.9))
    c=D+'clothes/male_casualsuit06/male_casualsuit06'
    cp,cw,cd=proxy(c+'.mhclo'); f,ft,uv=geo(c+'.npz')
    # The suit is a shirt and jeans in loose parts. The jeans are cut above the knee.
    par=list(range(len(cp)))
    def fd(i):
        while par[i]!=i: par[i]=par[par[i]]; i=par[i]
        return i
    for q in f:
        for i in q[1:]: par[fd(i)]=fd(q[0])
    parts={}
    for k,q in enumerate(f): parts.setdefault(fd(q[0]),[]).append(k)
    info=[(len(v),round(min(cp[i,2] for k in v for i in f[k]),2),round(max(cp[i,2] for k in v for i in f[k]),2)) for v in parts.values()]
    print('parts',info)
    knee=R['shin.L'][0][2]; hem=knee+.10
    top=[];low=[]
    for v in parts.values():
        lo=min(cp[i,2] for k in v for i in f[k]); hi=max(cp[i,2] for k in v for i in f[k])
        if hi>1.2: top+=v
        elif lo<knee or hi>.8: low+=v
    legz=cp.copy()
    keep=[k for k in low if min(cp[i,2] for i in f[k])>hem-.045]
    shirtm=material('shirt',None,shirt,.85,c+'_normal.png',muscle=True,sheen=.2); shortm=material('shorts',None,shorts,.8,muscle=True,sheen=.15)
    # shorts hang a little wider at the hem
    n=smooth(R['thigh.L'][0][2]-.02,hem,legz[:,2]); 
    for i in {i for k in keep for i in f[k]}:
        s='L' if cp[i,0]>0 else 'R'; a0,a1=R['thigh.'+s]; d=a1-a0; t=((cp[i]-a0)@d)/(d@d); ctr=a0+t*d; o=cp[i]-ctr; cp[i]=cp[i]+unit(o)*(.012*n[i]+.002)
        if cp[i,2]<hem+.02: cp[i,2]=hem
    sh=mesh('shirt',cp,[f[k] for k in top],[ft[k] for k in top],uv,cw,arm,shirtm,mus(cp,cw),1)
    so=mesh('shorts',cp,[f[k] for k in keep],[ft[k] for k in keep],uv,cw,arm,shortm,mus(cp,cw),1)
    for o in(sh,so):
        s=o.modifiers.new('thick','SOLIDIFY'); s.thickness=.004; s.offset=1
    gone=set(cd)
    zmin=hem+.05
    c=D+'clothes/shoes05/shoes05'; sp,sw,sd=proxy(c+'.mhclo'); g,gt,guv=geo(c+'.npz')
    mesh('shoes',sp,g,gt,guv,sw,arm,material('shoes',c+'_diffuse.png',rough=.6),None,1)
    foot=set(sd); global SOLE; SOLE=float(sp[:,2].min())
    hide=lambda i:(i in gone and P0[i,2]>zmin) or i in foot
    keepf=[k for k,q in enumerate(F) if not all(hide(i) for i in q)]
    body=mesh('body',P0,[F[k] for k in keepf],[FT[k] for k in keepf],VT,W,arm,skin,mus(P0,W),1)
    c=D+'hair/short04/short04'; hp,hw,_=proxy(c+'.mhclo'); g,gt,guv=geo(c+'.npz')
    mesh('hair',hp,g,gt,guv,hw,arm,material('hair',c+'_diffuse.png',rough=.55,alpha=True,tint=(.5,.8,1.6)),None,1)
    c=D+'eyebrows/eyebrow001/eyebrow001'; hp,hw,_=proxy(c+'.mhclo'); g,gt,guv=geo(c+'.npz')
    mesh('brow',hp,g,gt,guv,hw,arm,material('brow',c+'.png',rough=.7,alpha=True),None,1)
    c=D+'eyes/low-poly/low-poly'; hp,hw,_=proxy(c+'.mhclo'); g,gt,guv=geo(c+'.npz')
    mesh('eyes',hp,g,gt,guv,hw,arm,material('eyes',D+'eyes/materials/brown_eye.png',rough=.15),None,1)
    return arm
def stage(eye,at,scale,px=(640,480),samples=48):
    sc=bpy.context.scene; sc.render.engine='CYCLES'; sc.cycles.device='CPU'; sc.cycles.samples=samples; sc.cycles.use_denoising=True; sc.cycles.max_bounces=4
    sc.render.resolution_x,sc.render.resolution_y=px; sc.render.film_transparent=True; sc.render.image_settings.file_format='PNG'; sc.render.image_settings.color_mode='RGBA'
    sc.view_settings.view_transform='AgX' if False else 'Standard'; sc.render.use_persistent_data=True
    w=bpy.data.worlds.new('w'); sc.world=w; w.use_nodes=True; w.node_tree.nodes['Background'].inputs[0].default_value=(.9,.94,1,1); w.node_tree.nodes['Background'].inputs[1].default_value=.55
    def area(p,e,s,col=(1,1,1)):
        l=bpy.data.lights.new('l','AREA'); l.energy=e; l.size=s; l.color=col; o=bpy.data.objects.new('l',l); o.location=p; o.rotation_euler=(Vector(at)-Vector(p)).to_track_quat('-Z','Y').to_euler(); bpy.context.collection.objects.link(o)
    area((-2.2,-1.6,3.0),62,1.6,(1,.97,.93)); area((-1.5,2.6,1.6),24,2,(.9,.95,1)); area((2.4,-.6,2.2),30,1.2)
    c=bpy.data.cameras.new('c'); c.type='PERSP'; c.lens=85; o=bpy.data.objects.new('c',c); o.location=eye; o.rotation_euler=(Vector(at)-Vector(eye)).to_track_quat('-Z','Y').to_euler(); bpy.context.collection.objects.link(o); sc.camera=o
    d=(Vector(at)-Vector(eye)).length; c.sensor_width=36; c.lens=36*d/scale
    bpy.ops.mesh.primitive_plane_add(size=12,location=(0,0,SOLE)); bpy.context.object.is_shadow_catcher=True
def shot(path): bpy.context.scene.render.filepath=path; bpy.ops.render.render(write_still=True)
def pose(arm,M):
    for n,m in M.items():
        pb=arm.pose.bones[n]; pb.matrix_basis=arm.data.bones[n].matrix_local.inverted()@Matrix(m.tolist())@arm.data.bones[n].matrix_local
    bpy.context.view_layer.update()
