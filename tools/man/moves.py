from look import *
import look
SGN={'.L':1,'.R':-1}
RF={}   # rest frames
for s in SGN:
    RF['thigh'+s]=frame(R['thigh'+s][1]-R['thigh'+s][0],np.cross(FWD,-UP)); RF['shin'+s]=frame(R['shin'+s][1]-R['shin'+s][0],np.cross(FWD,-UP))
    u=R['uarm'+s][1]-R['uarm'+s][0]; f=R['farm1'+s][1]-R['farm1'+s][0]; h=np.cross(u,f)
    RF['uarm'+s]=frame(u,h); RF['farm1'+s]=frame(f,h)
    d=R['hand'+s][1]-R['hand'+s][0]; ac=R['finger2-1'+s][0]-R['finger5-1'+s][0]; n=unit(np.cross(d,ac)); th=R['finger1-3'+s][1]-R['hand'+s][0]
    if n@th<0: n=-n
    RF['hand'+s]=frame(d,n)
def ik(a,b,l1,l2,pole):
    """Where the middle joint goes, and the two directions."""
    v=b-a; L=min(np.linalg.norm(v),(l1+l2)*.9995); t=unit(v); p=unit(pole-t*(pole@t)); x=(l1*l1-l2*l2+L*L)/(2*L); y=math.sqrt(max(l1*l1-x*x,0)); m=a+t*x+p*y
    return m,unit(m-a),unit(a+t*L-m),np.cross(p,t)
LEN=lambda b: np.linalg.norm(R[b][1]-R[b][0])
def solve(hip,pitch,spine=0,neck=0,ankle=None,foot=None,toe=None,knee=None,wrist=None,elbow=None,hand=None,clav=None,curl=12,twist=0,head=None,yaw=0,lean=0):
    """hip: place of the hips; pitch: lean forward of the pelvis; spine, neck: extra lean spread over the bones.
    ankle/foot/knee, wrist/elbow/hand: one per side, made by a function of the sign (+1 his left)."""
    M={}; rp=rot(UP,yaw)@rot(X,pitch)@rot(FWD,lean); c=(R['thigh.L'][0]+R['thigh.R'][0])/2; M['pelvis']=T(rp,c,hip)
    prev='pelvis'; ang=0
    sp=np.linspace(1,1,5)/5
    for k,n in enumerate(SPINE): ang+=spine*sp[k]; M[n]=T(rp@rot(X,ang),R[n][0],ap(M[prev],R[n][0])); prev=n
    for n in NECK+['head']:
        ang+=neck/4; M[n]=T(rp@rot(X,ang),R[n][0],ap(M[prev],R[n][0])); prev=n
    for s,g in SGN.items():
        a=ap(M['pelvis'],R['thigh'+s][0]); m,d1,d2,h=ik(a,ankle(g),LEN('thigh'+s),LEN('shin'+s),knee(g) if knee else FWD)
        M['thigh'+s]=T(frame(d1,h)@RF['thigh'+s].T,R['thigh'+s][0],a); M['shin'+s]=T(frame(d2,h)@RF['shin'+s].T,R['shin'+s][0],m)
        fp,fy=foot(g); r=rot(UP,fy)@rot(X,fp); e=m+d2*LEN('shin'+s); M['foot'+s]=T(r,R['foot'+s][0],e)
        tp=toe(g) if toe else fp; M['toe'+s]=T(rot(UP,fy)@rot(X,tp),R['toe'+s][0],ap(M['foot'+s],R['toe'+s][0]))
        cr=M['spine01'][:3,:3]@(clav(g) if clav else np.eye(3)); M['clav'+s]=T(cr,R['clav'+s][0],ap(M['spine01'],R['clav'+s][0]))
        a=ap(M['clav'+s],R['uarm'+s][0]); w=wrist(g,a) ; m,d1,d2,h=ik(a,w,LEN('uarm'+s),LEN('farm1'+s),elbow(g))
        ru=frame(d1,h)@RF['uarm'+s].T; M['uarm'+s]=T(ru,R['uarm'+s][0],a); rf=frame(d2,h)@RF['farm1'+s].T; M['farm1'+s]=T(rf,R['farm1'+s][0],m)
        e=m+d2*LEN('farm1'+s); hh=hand(g) if hand else None
        rh=frame(*hh)@RF['hand'+s].T if hh else rot(d2,twist*g)@rf
        q=Matrix((rh@rf.T).tolist()).to_quaternion(); tw=2*math.atan2(np.array(q.axis)@d2*math.sin(q.angle/2),math.cos(q.angle/2)); tw=(tw+math.pi)%(2*math.pi)-math.pi
        M['farm2'+s]=T(rot(d2,math.degrees(tw)*.6)@rf,R['farm1'+s][0],m); M['hand'+s]=T(rh,R['hand'+s][0],e)
        # the elbow and shoulder share the turn, so the skin does not wring
        nrm=-RF['hand'+s][:,1]; 
        for k in range(1,6):
            pr='hand'+s; tot=0; ax=unit(np.cross(R['hand'+s][1]-R['hand'+s][0],RF['hand'+s][:,1]))
            if k==1: ax=ax*0+unit(R['hand'+s][1]-R['hand'+s][0])*0+ax
            for j in(1,2,3):
                tot+=(curl if k>1 else curl*.4); n=f'finger{k}-{j}{s}'; M[n]=T(rh@rot(ax,tot),R[n][0],ap(M[pr],R[n][0])); pr=n
    return M
mix=lambda a,b,t:a+(b-a)*t
def shoulder(M): return (ap(M['clav.L'],R['uarm.L'][0])+ap(M['clav.R'],R['uarm.R'][0]))/2
def find(f,lo,hi):
    a=f(lo)
    for _ in range(40):
        m=(lo+hi)/2; v=f(m)
        if (v>0)==(a>0): lo=m
        else: hi=m
    return (lo+hi)/2
ANK=R['foot.L'][0]
def G(): return look.SOLE
def squat(t):
    w=.17; ank=lambda g:V3(g*w,0,ANK[2]); s=math.radians(mix(3,31,t)); th=math.radians(mix(3,86,t))
    a,b=LEN('shin.L')*mix(1,.965,t),LEN('thigh.L')*mix(1,.93,t)
    hip=V3(0,-a*math.sin(s)+b*math.sin(th),ANK[2]+a*math.cos(s)+b*math.cos(th))
    p=mix(2,40,t)
    return solve(hip,p,spine=mix(0,-6,t),neck=-p*.62,ankle=ank,foot=lambda g:(0,g*12),knee=lambda g:unit(V3(g*mix(.2,.42,t),-1,0)),
        wrist=lambda g,a:a+unit(V3(-g*.10,-1,mix(-.05,.06,t)))*.545,elbow=lambda g:V3(g*.8,0,-.6),hand=lambda g:(unit(V3(-g*.05,-1,0)),unit(V3(-g*.75,0,-.65))),curl=9,clav=lambda g:rot(UP,-g*8))
BALL=R['toe.L'][0]
_H={}
def lowest(M,bones):
    """The lowest skin of these bones in this pose."""
    k=bones[0]
    if k not in _H:
        w=sum(W[b] for b in bones); used=np.zeros(len(P0),bool); used[[i for f in F for i in f]]=True; _H[k]=np.where((w>.9)&used)[0]
    I=_H[k]; q=np.zeros((len(I),3))
    for b in W:
        a=W[b][I]
        if a.max()>0: q+=a[:,None]*((M[b][:3,:3]@P0[I].T).T+M[b][:3,3])
    return q[:,2].min()
TIPS=[f'finger{k}-3.L' for k in(3,2,4)]
def flat(make):
    """Finds the height and the tilt at which the palm and the fingertips both lie on the floor. make(height, tilt) gives the pose."""
    h,q=.071,0.
    for _ in range(6):
        M=make(h,q); a=lowest(M,['hand.L'])-G(); b=lowest(M,TIPS)-G(); q+=(b-a)/.16*.9; h-=a-.001
    return make(h,q)
def push(t):
    z=mix(.513,.225,t)
    def go(ph,H=.071,Q=0.):
        fp=mix(66,72,t); r=rot(X,fp); ball=lambda g:V3(g*.075,.0,BALL[2]+.012)
        ank=lambda g:ball(g)-r@((R['toe.L'][0]-ANK)*V3(0,1,1)); f=math.radians(ph); L=(LEN('thigh.L')+LEN('shin.L'))*.988
        hip=ank(0)*V3(0,1,1)+L*V3(0,-math.cos(f),math.sin(f))
        return solve(hip,90-ph+1,spine=2,neck=-30,ankle=ank,foot=lambda g:(fp,0),toe=lambda g:4,knee=lambda g:V3(0,-.2,-1),
          wrist=lambda g,a:V3(g*.275,WY,G()+H),elbow=lambda g:unit(V3(g*.75,.75,.25)),hand=lambda g:(unit(V3(g*.06,-1,-Q)),unit(V3(0,Q,-1))),curl=-2,clav=lambda g:rot(UP,g*mix(-7,9,t)))
    ph=find(lambda q:shoulder(go(q))[2]-z,-8,40); return flat(lambda H,Q:go(ph,H,Q))
WY=-1.31
def bridge(t):
    be=mix(0,28,t)
    sh=V3(0,.52,G()+mix(.135,.15,t)); ank=lambda g:V3(g*.13,-.33,ANK[2])
    def go(hip,H=.071,Q=0.): return solve(hip,-90-be,spine=be*.45,neck=be*.55+mix(8,14,t),ankle=ank,foot=lambda g:(0,g*6),knee=lambda g:V3(g*.12,-.3,1),
        wrist=lambda g,a:V3(g*.29,a[1]-.51,G()+H),elbow=lambda g:unit(V3(g*.9,.0,.45)),hand=lambda g:(unit(V3(g*.1,-1,-Q)),unit(V3(0,Q,-1))),curl=2,clav=lambda g:np.eye(3))
    M=go(V3(0,0,.3)); at=V3(0,0,.3)+sh-shoulder(M); return flat(lambda H,Q:go(at,H,Q))
MOVES={'squat':(squat,['quads','glutes'],(-3.9,-2.3,1.25),(0,-.16,.865),2.5),
       'push':(push,['chest','triceps','shoulder'],(-3.9,-2.7,1.05),(0,-.72,.37),2.12),
       'bridge':(bridge,['glutes','hams'],(-4.0,-1.7,1.1),(0,.13,.36),1.85)}
