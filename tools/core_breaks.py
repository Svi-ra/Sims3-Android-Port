"""Breaks the core on purpose in three copies at once. args: file with R=[(file,old,new)...] and P='parts'.
A file with a slash in its name is taken from the root of the project. With P='' the scenarios of PLAY_ONLY (from the environment) are played instead of the comparison."""
import subprocess,os,sys,shutil,threading
exec(open(sys.argv[1],encoding='utf8').read())
D='core/src/main/kotlin/port/sims3/core/'; N=int(os.environ.get("COPIES","3")); out={}
def copy(n):
    w=f'work/brk{n}'; os.makedirs(w+'/work/oracle/core',exist_ok=True)
    for d in ('core','importer','j2me','app'):
        if d in('j2me','app'):
            os.makedirs(f'{w}/{d}',exist_ok=True); continue
        shutil.copytree(f'{d}/src',f'{w}/{d}/src',dirs_exist_ok=True); shutil.copy(f'{d}/build.gradle.kts',f'{w}/{d}/')
    for f in ('gradlew.bat','settings.gradle.kts','build.gradle.kts','gradle.properties','local.properties'):
        if os.path.exists(f): shutil.copy(f,w)
    shutil.copytree('gradle',w+'/gradle',dirs_exist_ok=True)
    if not os.path.exists(w+'/work/oracle/res'): shutil.copytree('work/oracle/res',w+'/work/oracle/res')
    if not P: os.makedirs(w+'/work/oracle/save-load',exist_ok=True); shutil.copy('work/oracle/save-load/sdk.rms',w+'/work/oracle/save-load/')
    for p in filter(None,P.split(',')): shutil.copy(f'work/oracle/core/{p}.txt',w+'/work/oracle/core/')
def work(n):
    w=f'work/brk{n}'
    for k in range(n,len(R),N):
        f,a,b=R[k]; p=f'{w}/{f}' if '/' in f else f'{w}/{D}{f}'; s=open(p,encoding='utf8').read()
        if s.count(a)!=1: out[k]=f'BAD PATTERN x{s.count(a)}'; continue
        open(p,'w',encoding='utf8',newline='\n').write(s.replace(a,b))
        o=subprocess.run(['cmd','/c',r'.\gradlew.bat','-q',':importer:coreCheck' if P else ':importer:play'],cwd=w,env={**os.environ,'CORE_ONLY':P},stdout=-1,stderr=-2,text=True,encoding='utf8',errors='replace').stdout
        open(p,'w',encoding='utf8',newline='\n').write(s)
        out[k]=' | '.join(l[:50] for l in o.split('\n') if l.startswith(('PASS','FAIL'))) or 'ERR '+o[:300]
for n in range(N): copy(n)
t=[threading.Thread(target=work,args=(n,)) for n in range(N)]
[x.start() for x in t]; [x.join() for x in t]
bad=0
for k in range(len(R)):
    c=out[k].startswith(('PASS','FAIL')) and 'FAIL' in out[k]; bad+=not c # a copy that does not compile proves nothing
    if not c: print('NOT CAUGHT',R[k][1][:70].strip(),'->',out[k])
print(len(R)-bad,'of',len(R),'caught')
