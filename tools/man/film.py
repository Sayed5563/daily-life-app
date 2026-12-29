import sys,time; sys.path.insert(0,sys.argv[1]); from moves import *; import look
n=sys.argv[3]; N=25; f,work,eye,at,sc=MOVES[n]; arm=build(work); stage(eye,at,sc,(720,540),40)
for k in range(N):
    t=k/(N-1); M=f(t); pose(arm,M)
    print(n,k,'palm',round(lowest(M,['hand.L'])-look.SOLE,3),flush=True); shot(f'{sys.argv[2]}/../frames/{n}-{k:02d}.png')
