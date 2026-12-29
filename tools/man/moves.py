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
def solve(hip,pitch,spine=0,neck=0,ankle=None,foot=None,toe=None,knee=None,wrist=None,elbow=None,hand=None,clav=None,curl=12,twist=0,head=None,yaw=0,lean=0,hips=False):
    """hip: place of the hips; pitch: lean forward of the pelvis; spine, neck: extra lean spread over the bones.
    ankle/foot/knee, wrist/elbow/hand: one per side, made by a function of the sign (+1 his left)."""
    M={}; rp=pitch if isinstance(pitch,np.ndarray) else rot(UP,yaw)@rot(X,pitch)@rot(FWD,lean); c=(R['thigh.L'][0]+R['thigh.R'][0])/2; M['pelvis']=T(rp,c,hip)
    prev='pelvis'; ang=0
    sp=np.linspace(1,1,5)/5
    for k,n in enumerate(SPINE): ang+=spine*sp[k]; M[n]=T(rp@rot(X,ang),R[n][0],ap(M[prev],R[n][0])); prev=n
    for n in NECK+['head']:
        ang+=neck/4; M[n]=T(rp@rot(X,ang),R[n][0],ap(M[prev],R[n][0])); prev=n
    for s,g in SGN.items():
        a=ap(M['pelvis'],R['thigh'+s][0]); m,d1,d2,h=ik(a,ankle(g),LEN('thigh'+s),LEN('shin'+s),knee(g) if knee else FWD)
        M['thigh'+s]=T(frame(d1,h)@RF['thigh'+s].T,R['thigh'+s][0],a); M['shin'+s]=T(frame(d2,h)@RF['shin'+s].T,R['shin'+s][0],m)
        ff=foot(g); fp,fy=(0,0) if isinstance(ff,np.ndarray) else ff; r=ff if isinstance(ff,np.ndarray) else rot(UP,fy)@rot(X,fp); e=m+d2*LEN('shin'+s); M['foot'+s]=T(r,R['foot'+s][0],e)
        tp=toe(g) if toe else fp; M['toe'+s]=T(ff if isinstance(ff,np.ndarray) else rot(UP,fy)@rot(X,tp),R['toe'+s][0],ap(M['foot'+s],R['toe'+s][0]))
        cr=M['spine01'][:3,:3]@(clav(g) if clav else np.eye(3)); M['clav'+s]=T(cr,R['clav'+s][0],ap(M['spine01'],R['clav'+s][0]))
        a=ap(M['clav'+s],R['uarm'+s][0]); w=wrist(g,a) if not hips else ap(M['pelvis'],V3(g*.232,.05,1.075)) ; m,d1,d2,h=ik(a,w,LEN('uarm'+s),LEN('farm1'+s),elbow(g))
        ru=frame(d1,h)@RF['uarm'+s].T; M['uarm'+s]=T(ru,R['uarm'+s][0],a); rf=frame(d2,h)@RF['farm1'+s].T; M['farm1'+s]=T(rf,R['farm1'+s][0],m)
        e=m+d2*LEN('farm1'+s); hh=hand(g) if hand else (tuple(rp@v for v in HIPHAND(g)) if hips else None)
        rh=frame(*hh)@RF['hand'+s].T if hh else rot(d2,twist*g)@rf
        q=Matrix((rh@rf.T).tolist()).to_quaternion(); tw=2*math.atan2(np.array(q.axis)@d2*math.sin(q.angle/2),math.cos(q.angle/2)); tw=(tw+math.pi)%(2*math.pi)-math.pi
        M['farm2'+s]=T(rot(d2,math.degrees(tw)*.6)@rf,R['farm1'+s][0],m); M['hand'+s]=T(rh,R['hand'+s][0],e)
        # the elbow and shoulder share the turn, so the skin does not wring
        cu=curl(g) if callable(curl) else curl
        for k in range(1,6):
            pr='hand'+s; tot=0; ax=unit(np.cross(R['hand'+s][1]-R['hand'+s][0],RF['hand'+s][:,1]))
            if k==1: ax=ax*0+unit(R['hand'+s][1]-R['hand'+s][0])*0+ax
            for j in(1,2,3):
                tot+=(cu if k>1 else cu*.4); n=f'finger{k}-{j}{s}'; M[n]=T(rh@rot(ax,tot),R[n][0],ap(M[pr],R[n][0])); pr=n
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
def lowest(M,bones,n=V3(0,0,1)):
    """The lowest skin of these bones in this pose."""
    k=bones[0]
    if k not in _H:
        w=sum(W[b] for b in bones); used=np.zeros(len(P0),bool); used[[i for f in F for i in f]]=True; _H[k]=np.where((w>.9)&used)[0]
    I=_H[k]; q=np.zeros((len(I),3))
    for b in W:
        a=W[b][I]
        if a.max()>0: q+=a[:,None]*((M[b][:3,:3]@P0[I].T).T+M[b][:3,3])
    return (q@n).min()
TIPS=[f'finger{k}-3.L' for k in(3,2,4)]
def flat(make,n=V3(0,0,1),at=None):
    """Finds the height and the tilt at which the palm and the fingertips both lie on the floor. make(height, tilt) gives the pose."""
    h,q=.071,0.
    for _ in range(6):
        M=make(h,q); c=G() if at is None else -at; a=lowest(M,['hand.L'],-n if at is not None else n)-c; b=lowest(M,TIPS,-n if at is not None else n)-c; q+=(b-a)/.16*.9; h-=a-.001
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

# ---- more exercises. The camera sees his right side (g = -1) first: that is the side that works when only one does.
near=lambda g:g<0
LEG=LEN('thigh.L')+LEN('shin.L'); UA=LEN('uarm.L'); FA=LEN('farm1.L')
def up(a): a=math.radians(a); return V3(0,-math.cos(a),math.sin(a))   # from the feet to the head, a above the floor
def fromball(b,fp):
    """Where the ankle is when the front of the foot is at b and the foot leans fp."""
    return b-rot(X,fp)@((R['toe.L'][0]-ANK)*V3(0,1,1))
FLOORHAND=lambda Q:(lambda g:(unit(V3(g*.06,-1,-Q)),unit(V3(0,Q,-1))))
def standarms(g,a): return a+V3(g*.09,-.04,-.50)
HANG=dict(wrist=standarms,elbow=lambda g:V3(g*.5,1,0),curl=14)
HIPS=dict(hips=True,elbow=lambda g:unit(V3(g*1,.75,0)),curl=16)
HIPHAND=lambda g:(unit(V3(-g*.30,-.80,-.50)),unit(V3(-g*.9,.25,.1)))
AHEAD=dict(wrist=lambda g,a:a+unit(V3(-g*.10,-1,0))*.545,elbow=lambda g:V3(g*.8,0,-.6),hand=lambda g:(unit(V3(-g*.05,-1,0)),unit(V3(-g*.75,0,-.65))),curl=9,clav=lambda g:rot(UP,-g*8))
def march(t):
    c=math.cos(math.pi*t); lift=lambda g:max(0,c if near(g) else -c)**1.4
    hip=V3(0,0,.925-.0*abs(c))
    def ank(g):
        l=lift(g); th=math.radians(82*l); j=hip+V3(g*.105,0,0); q=j+LEN('thigh.L')*V3(0,-math.sin(th),-math.cos(th))+LEN('shin.L')*.995*V3(0,math.sin(math.radians(12*l)),-math.cos(math.radians(12*l)))
        return q*(l>0)+(1-(l>0))*V3(g*.105,0,ANK[2]) if l>.12 else mix(V3(g*.105,0,ANK[2]),q,l/.12)
    sw=lambda g:math.radians((38*c if g>0 else -38*c)+4)
    def wr(g,a): s=sw(g); e=s+math.radians(82); return a+UA*.99*V3(g*.30,-math.sin(s),-math.cos(s))+FA*.97*V3(g*.02,-math.sin(e),-math.cos(e))
    return solve(hip,2,ankle=ank,foot=lambda g:(14*lift(g),g*5),knee=lambda g:V3(g*.05,-1,0),wrist=wr,elbow=lambda g:unit(V3(g*.12,math.cos(sw(g)),-math.sin(sw(g))-.35)),curl=55)
def arms(t):
    a=2*math.pi*t; d=lambda g:unit(V3(g*.34,math.sin(a),-math.cos(a)))   # down, back, up, ahead
    return solve(V3(0,0,.925),1,ankle=lambda g:V3(g*.13,0,ANK[2]),foot=lambda g:(0,g*8),knee=lambda g:V3(g*.1,-1,0),wrist=lambda g,s:s+.51*d(g),elbow=lambda g:V3(g,0,0),curl=8,
        clav=lambda g:rot(FWD,-g*10*(1-math.cos(a))))
def split(z,front,backball,hy=0.,pitch=6,fb=52,arms=HIPS):
    ba=fromball(backball,fb)
    return solve(V3(0,hy,z),pitch,neck=-pitch*.5,ankle=lambda g:V3(-.085,front,ANK[2]) if near(g) else ba,foot=lambda g:(0,-3) if near(g) else (fb,0),toe=lambda g:0 if near(g) else 6,knee=lambda g:V3(-.08,-1,.1) if near(g) else V3(0,-1,-.3),**arms)
def splitsquat(t): return split(mix(.80,.525,t),-.44,V3(.09,.50,BALL[2]+.01),0.02,mix(4,9,t),mix(48,60,t))
def lunge(t):
    a=smooth(0,.62,t); d=smooth(.5,1,t); y=mix(0,-.50,a); h=.13*math.sin(math.pi*a)
    fb=mix(0,46,smooth(.35,.95,t)); ba=fromball(V3(.10,BALL[1],BALL[2]+.0*fb),fb)
    return solve(V3(0,mix(0,-.23,a),mix(.925,.70,smooth(.2,1,t))),mix(2,8,d),neck=mix(-1,-4,d),ankle=lambda g:V3(-.10,y,ANK[2]+h) if near(g) else ba,foot=lambda g:(-10*math.sin(math.pi*a),-3) if near(g) else (fb,0),toe=lambda g:-10*math.sin(math.pi*a) if near(g) else 2,
        knee=lambda g:V3(g*.06,-1,.1),**HIPS)
def splitchair(t):
    return solve(V3(0,mix(-.02,.04,t),mix(.83,.535,t)),mix(8,20,t),neck=mix(-4,-12,t),ankle=lambda g:V3(-.085,-.38,ANK[2]) if near(g) else V3(.10,.80,look.SOLE+SEAT+.075),foot=lambda g:(0,-3) if near(g) else (158,0),toe=lambda g:0 if near(g) else 172,
        knee=lambda g:V3(-.08,-1,.1) if near(g) else V3(0,-.7,-1),**HIPS)
def squatone(t):
    s=math.radians(mix(3,24,t)); th=math.radians(mix(3,77,t)); a,b=LEN('shin.L'),LEN('thigh.L')
    hip=V3(-.055,-a*math.sin(s)+b*math.sin(th),ANK[2]+a*math.cos(s)+b*math.cos(th)-.004); p=mix(3,mix(46,30,smooth(.75,1,t)),smooth(0,.8,t))
    j=hip+V3(.105,0,0); e=math.radians(mix(28,74,t)); far=j+LEG*.985*V3(0,-math.sin(e),-math.cos(e))
    return solve(hip,p,spine=mix(0,4,t),neck=-p*.6,ankle=lambda g:V3(-.085,0,ANK[2]) if near(g) else far,foot=lambda g:(0,-4) if near(g) else (mix(-10,-28,t),2),knee=lambda g:V3(g*.12,-1,.15),**AHEAD)
def prone(t,line,z,grip,neck,P=None,ela=.75,shrug=(-7,9)):
    """A push-up of any kind. line(angle) gives hips, pelvis, and the legs; the angle is found from the height of the shoulders."""
    def go(ph,H=.071,Q=0.,wy=None):
        hip,p,legs=line(ph); y=WYS.get(grip[0],0) if wy is None else wy
        return solve(hip,p,spine=2,neck=neck,wrist=lambda g,a:V3(g*grip[1],y,G()+H),elbow=lambda g:unit(V3(g*ela,.75,.25)),hand=FLOORHAND(Q),curl=-2,clav=lambda g:rot(UP,g*mix(*shrug,t)),**legs)
    ph=find(lambda q:shoulder(go(q))[2]-z,-60,62)
    return go,ph
WYS={}
def hands(name,line,zs,neck,w=.275,ahead=-.02,**k):
    """Puts the hands under the shoulders of the first moment."""
    def f(t):
        n=neck(t) if callable(neck) else neck
        if name not in WYS:
            go,ph=prone(0,lambda q:line(q,0),zs[0],(name,w),n,**k); WYS[name]=shoulder(go(ph))[1]+ahead
        go,ph=prone(t,lambda q:line(q,t),mix(zs[0],zs[1],t),(name,w),n,**k); return flat(lambda H,Q:go(ph,H,Q))
    return f
def onknees(ph,t):
    k=V3(0,0,G()+.068); hip=k+LEN('thigh.L')*up(ph); sh=math.radians(22)
    return hip,90-ph+1,dict(ankle=lambda g:k+V3(g*.10,LEN('shin.L')*math.cos(sh),LEN('shin.L')*math.sin(sh)),foot=lambda g:(128,0),knee=lambda g:V3(0,-.1,-1))
def onfeet(z0,fp,lift=None):
    def f(ph,t):
        fq=fp(ph) if callable(fp) else fp; b=V3(0,0,BALL[2]+.012+z0); a0=fromball(b,fq); hip=a0+LEG*.988*up(ph)
        def ank(g):
            e=lift(t) if lift and near(g) else 0
            return hip+V3(g*.08,0,0)-LEG*.988*up(ph-e) if e else a0+V3(g*.075,0,0)
        return hip,90-ph+1,dict(ankle=ank,foot=lambda g:(fq,0),toe=lambda g:(4 if not(lift and near(g)) else mix(4,fq-25,smooth(0,.3,t))),knee=lambda g:V3(0,-.2,-1))
    return f
pushknees=hands('knees',onknees,(.513,.225),-28)
pushfeet=hands('feet',onfeet(SEAT,80),(.513,.225),-24)
def bent(z0,Ps,fp):
    def f(ph,t):
        b=V3(0,0,BALL[2]+.012+z0); a0=fromball(b,fp); hip=a0+LEG*.985*up(ph)
        return hip,mix(*Ps,t),dict(ankle=lambda g:a0+V3(g*.10,0,0),foot=lambda g:(fp,0),toe=lambda g:4,knee=lambda g:V3(0,-1,-.3))
    return f
def pikes(name,z0,Ps,fp,zs,neck,ahead): 
    return hands(name,bent(z0,Ps,fp),zs,neck,w=.27,ahead=ahead,ela=.8,shrug=(-2,-2))
pike=pikes('pike',0,(133,155),42,(.49,.325),lambda t:mix(-6,-22,t),-.15)
pikefeet=pikes('pikefeet',SEAT,(150,164),55,(.50,.345),lambda t:mix(-6,-22,t),-.10)
ELB=lambda:G()+.052
def forearms(line,neck=-26):
    def f(t):
        def go(ph):
            hip,p,legs=line(ph,t)
            return solve(hip,p,spine=0,neck=neck,wrist=lambda g,a:V3(a[0]-g*.03,a[1]-FA+.004,ELB()-.012),elbow=lambda g:V3(0,.7,-1),hand=lambda g:(unit(V3(-g*.12,-1,-.02)),unit(V3(-g*.55,-.02,-.8))),curl=16,clav=lambda g:np.eye(3),**legs)
        return go(find(lambda q:shoulder(go(q))[2]-(ELB()+UA*.985),-30,40))
    return f
plank=forearms(onfeet(0,72)); plankknees=forearms(onknees); plankleg=forearms(onfeet(0,72,lambda t:9.5*t))
def bridges(foot,be1,one=False,fp=0,bend=1.):
    def f(t):
        be=mix(0,be1,t); sh=V3(0,.52,G()+mix(.135,.15,t)); r=rot(X,fp)
        heel=V3(0,.055,-ANK[2]+0.0)
        def go(hip,H=.071,Q=0.):
            j=hip+V3(.105,0,0); el=math.radians(mix(52,be1*.92,t)); far=j+LEG*.985*V3(0,-math.cos(el),math.sin(el))
            return solve(hip,-90-be,spine=be*.45,neck=be*.55+mix(8,14,t),ankle=lambda g:(V3(g*(.09 if one else .13),foot,ANK[2]+(.006 if fp else 0)) if near(g) or not one else far),
              foot=lambda g:((fp,g*6) if near(g) or not one else (-90+math.degrees(el)+6,0)),knee=lambda g:V3(g*.10,-.3,1),
              wrist=lambda g,a:V3(g*.29,a[1]-.51,G()+H),elbow=lambda g:unit(V3(g*.9,.0,.45)),hand=lambda g:(unit(V3(g*.1,-1,-Q)),unit(V3(0,Q,-1))),curl=2,clav=lambda g:np.eye(3))
        M=go(V3(0,0,.3)); at=V3(0,0,.3)+sh-shoulder(M); return flat(lambda H,Q:go(at,H,Q))
    return f
bridgefar=bridges(-.55,21,fp=-22); bridgeone=bridges(-.33,28,True); bridgeonefar=bridges(-.55,21,True,fp=-22)
def rows(dy,z,d0=.785,d1=.45):
    """He hangs from the pole at y = 0 with straight arms and pulls himself to it. The towel stays as long as it is."""
    def f(t):
        def go(th):
            r=math.radians(th); ax=V3(0,math.sin(r),math.cos(r)); hip=V3(0,dy,ANK[2])+LEG*.995*ax
            tow=.20
            def wr(g,a):
                w=V3(g*mix(.10,.215,t),0,0); to=a+V3(0,0,mix(0,-.24,t))-V3(0,0,z); h=to*V3(0,1,1); h=unit(h)*(tow+.0); return V3(w[0],h[1]+.07,z+h[2]*(1+.07/tow))
            return solve(hip,-th,neck=th*.35,ankle=lambda g:V3(g*.12,dy,ANK[2]),foot=lambda g:(0,g*8),knee=lambda g:V3(0,-1,.2),wrist=wr,elbow=lambda g:unit(V3(g*mix(.45,.22,t),mix(.2,1,t),-.9)),hand=lambda g:(unit(V3(-g*.15,-1,0)),V3(-g,0,0)),curl=62,
                clav=lambda g:rot(UP,g*mix(-9,12,t)))
        return go(find(lambda q:shoulder(go(q))[1]-mix(f.y0,d1,t),0,60)) if t>0 else go(find(lambda q:np.hypot(*(shoulder(go(q))-V3(0,0,z))[1:])-d0,0,60))
    f.y0=0.; f.y0=shoulder(f(0))[1]
    return f
row=rows(.13,1.08); rowfar=rows(-.06,.98)
WALL=-.47
def calf(f0,f1,one=False,bend=False,step=0.):
    def f(t):
        fp=mix(f0,f1,t); x=.06 if one else .10; b=V3(0,BALL[1],BALL[2]+step); a0=fromball(b,fp)
        if bend: s,th=math.radians(30),math.radians(24); hip=a0+V3(0,-LEN('shin.L')*math.sin(s)+LEN('thigh.L')*math.sin(th),LEN('shin.L')*math.cos(s)+LEN('thigh.L')*math.cos(th))
        else: hip=a0+LEG*.998*unit(V3(0,-.035,1))
        if one: hip=hip+V3(-.03,0,0)
        ank=lambda g:a0+V3(g*x,0,0) if near(g) or not one else hip+V3(.105,.30 if not bend else .33,-.60 if not bend else -.53)
        def go(H,Q): return solve(hip,5 if bend else 2,neck=0,ankle=ank,foot=lambda g:(fp,g*3) if near(g) or not one else (58,0),toe=lambda g:0 if near(g) or not one else 70,knee=lambda g:V3(g*.05,-1,-.1),
            wrist=lambda g,a:V3(g*.21,WALL+H,WZ+step),elbow=lambda g:unit(V3(g*.8,.3,-1)),hand=lambda g:(unit(V3(-g*.05,-Q,1)),unit(V3(0,-1,-Q))),curl=-2)
        return flat(go,V3(0,-1,0),-WALL)
    return f
WZ=1.24
def snow(t):
    a=math.radians(mix(168,14,t)); hip=V3(0,0,G()+.18)
    d=lambda g:unit(V3(g*math.sin(a),-math.cos(a),.03))
    return solve(hip,91,spine=-20,neck=-6,ankle=lambda g:V3(g*.13,LEG*.985,G()+.075),foot=lambda g:(150,g*0),toe=lambda g:165,knee=lambda g:V3(0,-.1,-1),
        wrist=lambda g,s:s+d(g)*.511+V3(0,0,.0),elbow=lambda g:unit(V3(g*.6*abs(math.cos(a)),0,1)),hand=lambda g:(d(g),unit(V3(0,0,-1))),curl=(lambda g:BOTTLE and 66 or 5),clav=lambda g:rot(UP,g*0)@rot(FWD if False else UP,-g*mix(-4,14,t)))
BOTTLE=0
def side(b):
    a=math.radians(b); return np.stack([V3(0,-math.sin(a),-math.cos(a)),V3(1,0,0),V3(0,-math.cos(a),math.sin(a))],1)
def sideplank(knees=False,leg=0):
    def f(t):
        def go(b):
            B_=side(b); h=B_[:,2]; low=V3(0,0,G()+(.095 if knees else .062))
            jl=low+h*(LEN('thigh.L') if knees else LEG*.995); hip=jl-B_@V3(.105,0,0)
            if knees: ank=lambda g:hip+B_@V3(g*.105,0,-LEN('thigh.L'))+LEN('shin.L')*.99*unit(V3(1,0,0)); ft=lambda g:B_@rot(X,95)
            else:
                ang=math.radians(leg); ank=lambda g:hip+B_@(V3(g*.105,0,0)+LEG*.99*(V3(-math.sin(ang),0,-math.cos(ang)) if g<0 and leg else V3(-.03*g if g>0 else .055,0,-1))); ft=lambda g:B_@(rot(FWD,-leg) if g<0 else np.eye(3))
            return solve(hip,B_,ankle=ank,foot=ft,knee=lambda g:V3(-1,0,0),
                wrist=lambda g,s:V3(s[0]-FA*.74,s[1]-FA*.66,ELB()-.012) if g>0 else s+V3(-.03,.03,.52),elbow=lambda g:V3(.5,.45,-1) if g>0 else V3(1,.3,0),
                hand=lambda g:(unit(V3(-.76,-.65,0)),V3(0,0,-1)) if g>0 else (V3(0,.05,1),V3(-1,0,0)),curl=6)
        z=lambda M:ap(M['clav.L'],R['uarm.L'][0])[2]
        return go(find(lambda q:z(go(q))-(ELB()+UA*.985),-10,50))
    return f
# ---- what moves with him
def towel(M,z):
    """Two ends of it, from the hands to the pole and around."""
    c=bpy.data.curves.get('towel')
    if c is None:
        c=bpy.data.curves.new('towel','CURVE'); c.dimensions='3D'; c.bevel_depth=.017; c.bevel_resolution=4; o=bpy.data.objects.new('towel',c); bpy.context.collection.objects.link(o); c.materials.append(plain('towel',(.80,.78,.72),.95)); c.use_fill_caps=True
    c.splines.clear(); at=lambda s:ap(M['hand'+s],(R['finger3-1'+s][0]*.75+R['hand'+s][0]*.25)-RF['hand'+s][:,1]*-.022)
    l,r=at('.L'),at('.R'); r0=.073; pts=[l+unit(l-V3(r0,0,z))*.13+V3(0,0,-.05),l,V3(r0,0,z)]+[V3(r0*math.cos(a),-r0*math.sin(a),z) for a in np.linspace(.4,math.pi-.4,6)]+[V3(-r0,0,z),r,r+unit(r-V3(-r0,0,z))*.13+V3(0,0,-.05)]
    s=c.splines.new('POLY'); s.points.add(len(pts)-1)
    for k,p in enumerate(pts): s.points[k].co=(*p,1)
def bottles(M):
    for s in SGN:
        n='bottle'+s; o=bpy.data.objects.get(n)
        if o is None:
            o=rod(n,.029,.17,material(n,None,(.25,.55,.80),.15)); k=rod('cap'+s,.013,.03,plain('cap',(.9,.9,.92))); k.parent=o; k.location=(0,0,.10)
        f=M['hand'+s][:3,:3]@RF['hand'+s]; p=ap(M['hand'+s],R['finger3-1'+s][0]*.8+R['hand'+s][0]*.2)+f[:,1]*.036
        ax=f[:,2]*(-1 if s=='.L' else 1); q=frame(ax,f[:,1]); m=np.eye(4); m[:3,:3]=np.stack([q[:,1],q[:,2],q[:,0]],1); m[:3,3]=p; o.matrix_world=Matrix(m.tolist())
def _bottle(v): global BOTTLE; BOTTLE=v
SIDE=(-3.9,-2.4); BACK=(-3.7,2.1)
def cam(at,scale,side=SIDE,h=1.2): return (side[0],at[1]+side[1],h),at,scale
P3=['chest','triceps','shoulder']
# name: what he does, what works, camera, what stands there, what moves with him, how many pictures
MOVES={'squat':(squat,['quads','glutes'],(-3.9,-2.3,1.25),(0,-.16,.865),2.5),
 'push':(push,P3,(-3.9,-2.7,1.05),(0,-.72,.37),2.12),
 'bridge':(bridge,['glutes','hams'],(-4.0,-1.7,1.1),(0,.13,.36),1.85),
 'march':(march,[],*cam((0,-.05,.87),2.5)), 'arms':(arms,[],*cam((0,0,1.06),3.0)), 'lunge':(lunge,['quads.R','glutes.R'],*cam((0,-.20,.83),2.6)),
 'squatone':(squatone,['quads.R','glutes.R'],*cam((0,-.05,.865),2.5),lambda:chair(.13)),
 'pushknees':(pushknees,P3,*cam((0,-.36,.34),1.85,h=1.05)), 'pushfeet':(pushfeet,P3,*cam((0,-.60,.44),2.4,h=1.05),lambda:chair(-.13)),
 'bridgefar':(bridgefar,['glutes','hams'],*cam((0,.05,.36),1.95,(-4,-1.8),1.1)),
 'bridgeone':(bridgeone,['glutes.R','hams.R'],*cam((0,.02,.44),2.05,(-4,-1.8),1.1)), 'bridgeonefar':(bridgeonefar,['glutes.R','hams.R'],*cam((0,.02,.42),2.05,(-4,-1.8),1.1)),
 'row':(row,['back','upback','reardelt','biceps'],*cam((0,.33,.87),2.5,BACK,1.4),lambda:pole(0),lambda M:towel(M,1.08)), 'rowfar':(rowfar,['back','upback','reardelt','biceps'],*cam((0,.33,.87),2.5,BACK,1.4),lambda:pole(0),lambda M:towel(M,.98)),
 'calf':(calf(0,38),['calves','soleus'],*cam((0,-.05,.88),2.6,BACK,1.0),lambda:wall(WALL)), 'calfone':(calf(0,38,True),['calves.R','soleus.R'],*cam((0,-.05,.88),2.6,BACK,1.0),lambda:wall(WALL)),
 'calfstep':(calf(-20,36,True,step=.18),['calves.R','soleus.R'],*cam((0,-.05,.96),2.8,BACK,1.0),lambda:(wall(WALL),stair(WALL,.18,BALL[1]+.045))),
 'calfbent':(calf(0,34,bend=True),['soleus'],*cam((0,-.05,.88),2.6,BACK,1.0),lambda:wall(WALL)), 'calfbentone':(calf(0,34,True,True),['soleus.R'],*cam((0,-.05,.88),2.6,BACK,1.0),lambda:wall(WALL)),
 'plankknees':(plankknees,['abs'],*cam((0,-.42,.32),1.85,h=.62),None,None,1), 'plank':(plank,['abs'],*cam((0,-.75,.36),2.12,h=.62),None,None,1), 'plankleg':(plankleg,['abs','glutes.R'],*cam((0,-.75,.36),2.12,h=.62)),
 'split':(splitsquat,['quads.R','glutes.R'],*cam((0,-.06,.80),2.6)), 'splitchair':(splitchair,['quads.R','glutes.R'],*cam((0,.12,.79),2.65),lambda:chair(.66)),
 'pike':(pike,['shoulder','triceps'],*cam((0,-.60,.50),1.95)), 'pikefeet':(pikefeet,['shoulder','triceps'],*cam((0,-.45,.62),2.2),lambda:chair(-.13)),
 'snow':(snow,['upback','reardelt'],(-2.6,-1.6,3.0),(0,-.18,.1),2.7), 'snowbottles':(snow,['upback','reardelt'],(-2.6,-1.6,3.0),(0,-.18,.1),2.7,lambda:_bottle(1),bottles),
 'sideknees':(sideplank(True),['obliques.L','hip.L'],*cam((0,-.42,.55),2.1,(-3.7,-.9),1.9),None,None,1), 'side':(sideplank(),['obliques.L','hip.L'],*cam((0,-.72,.56),2.45,(-3.7,-.9),1.9),None,None,1),
 'sideleg':(sideplank(leg=27),['obliques.L','hip'],*cam((0,-.72,.56),2.45,(-3.7,-.9),1.9),None,None,1)}
def ready(n,px,samples):
    """The man, the things around him and the camera of one exercise. Gives what sets him to a moment, and how many pictures it takes."""
    f,work,eye,at,sc=MOVES[n][:5]; around,along,N=(list(MOVES[n][5:])+[None,None,25][len(MOVES[n])-5:])[:3]
    arm=build(work); 
    if around: around()
    stage(eye,at,sc,px,samples)
    def to(t):
        M=f(t); pose(arm,M)
        if along: along(M)
        return M
    return to,N
