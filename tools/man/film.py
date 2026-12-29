import sys,time; sys.path.insert(0,sys.argv[1]); from moves import *; import look
# How many pictures: fewer where little moves. The arm circles go round, so their last picture leads to the first.
NUM=dict(calf=11,calfone=11,calfstep=13,calfbent=11,calfbentone=11,plankleg=11,bridgefar=17,bridgeone=19,bridgeonefar=17,arms=40,snow=31,snowbottles=31,march=25)
for n in sys.argv[3].split(','):
    t0=time.time(); to,N=ready(n,(720,540),int(sys.argv[4]) if len(sys.argv)>4 else 40); N=NUM.get(n,N)
    for k in range(N): to(k/N if n=='arms' else k/(N-1) if N>1 else 1.); shot(f'{sys.argv[2]}/../frames/{n}-{k:02d}.png')
    print(n,N,round(time.time()-t0),'s',flush=True)
