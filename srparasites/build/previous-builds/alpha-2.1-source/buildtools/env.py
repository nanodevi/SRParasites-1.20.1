from pathlib import Path
import os, subprocess, json, hashlib, shutil, zipfile, re, sys
base = Path(__file__).resolve().parents[1]
os.chdir(base)
mc=Path(r'D:\file\game\PCL 正式版 2.12.8.2\.minecraft')
libs=mc/'libraries'
versions=mc/'versions'
profile='SRParasites-1.20.1-Forge'
game=versions/profile
ver='1.20.1-47.4.16'
jdk=Path.home()/'.jdks/ms-17.0.18/bin'
java=jdk/'java.exe'
tools=base/'_tools'
work=base/'build'
orig=base/'SRParasites-1.12.2v1.9.21.jar'
ref=tools/'reference/com/dhanantry/scapeandrunparasites'
fart=next((libs/'net/minecraftforge/ForgeAutoRenamingTool').rglob('*-all.jar'))
mappings=tools/'names.tsrg'
def read(p):return json.loads(p.read_text('utf-8-sig'))
def save(p,obj):p.parent.mkdir(exist_ok=True,parents=True);p.write_text(json.dumps(obj,ensure_ascii=False,indent=2),'utf8')
def run(*args,**kwargs):return subprocess.run([str(a) for a in args],check=True,**kwargs)
def digest(p):return hashlib.sha1(p.read_bytes()).hexdigest()
def packages(j):
 for a in j['libraries']:
  if 'rules' in a and not any(x['action']=='allow' and x.get('os',{}).get('name','windows')=='windows' for x in a['rules']):continue
  if a['name'].endswith(('windows-arm64','windows-x86')):continue
  parts=a['name'].split(':')
  org,name,v=parts[:3]
  f=libs/org.replace('.','/')/name/v/('-'.join(parts[1:])+'.jar')
  if f.is_file():yield f
  else:print('Missing',f)
def remap(inp,out,*opts):
 with (tools/(out.stem+'.log')).open('w') as log:
  run(java,'-Xmx4G','-jar',fart,'--input',inp,'--output',out,'--names',mappings,'--threads','8',*opts,stdout=log,stderr=subprocess.STDOUT)
