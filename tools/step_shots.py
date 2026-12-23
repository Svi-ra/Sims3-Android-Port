"""Both pictures of steps of the game side by side: the original left. args: numbers of steps as the check counts them"""
import subprocess,os,sys
from PIL import Image
O='work/oracle'; want=[int(a) for a in sys.argv[1:]]; at=0; jobs=[]
for k in range(4):
    n=sum(l.startswith('step ') for l in open(f'{O}/core-play{k}/play.txt',encoding='utf8'))
    mine=[w-at for w in want if at<w<=at+n]
    if mine: jobs.append((k,at,mine))
    at+=n
run=[]
for k,_,m in jobs:
    os.makedirs(f'work/shot{k}',exist_ok=True)
    run.append(subprocess.Popen(['java','-Djava.awt.headless=true','-cp',f'{O}/play-classes;{O}/classes;{O}/game.jar','oracle.CoreDump',f'{O}/res',f'work/shot{k}'],env={**os.environ,'CORE_PART':'play','PLAY_FROM':str(k),'PLAY_STEP':'4','SHOTS':','.join(map(str,m))},stdout=-3,stderr=-3))
run.append(subprocess.Popen(['cmd','/c',r'.\gradlew.bat','-q',':importer:coreCheck'],env={**os.environ,'CORE_ONLY':'play','SHOTS':','.join(map(str,want))},stdout=-3,stderr=-3))
[r.wait() for r in run]
im=Image.new('RGB',(490*len(want),320),(255,0,255)); i=0
for k,at,m in jobs:
    for w in m:
        a=Image.open(f'work/shot{k}/screen{w}.png').convert('RGB'); b=Image.open(f'{O}/core/play{w+at}.core.png').convert('RGB')
        im.paste(a,(i*490,0)); im.paste(b,(i*490+242,0)); i+=1
im.save('work/shots.png')
