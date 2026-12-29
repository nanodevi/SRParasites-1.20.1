"""Publish a local alpha only if it matches the validated classes and resources."""
from env import *
from collections import Counter
import csv, datetime
log=(work/'game.log').read_text('utf8',errors='replace')
assert '[VALIDATE] PASS integrated test, reload=true' in log, 'Rerun local forge regression test twice'
assert '[VALIDATE] FAILED' not in log and 'Missing textures in model srparasites' not in log
assert not any('srparasites:' in line and 'ERROR' in line for line in log.splitlines())
for testfile in (work/'validation-fresh.log',work/'game.log'):
 checklog=testfile.read_text('utf8',errors='replace')
 for marker in ['[VALIDATE] PASS integrated test','17 auxiliary model variants and 12 projectile sprites','12 original potions, 48 localized','COTH II advances to III','living weapon yields sentient drop','ancient dreadnaut drops five pods','live natural spawn in darkness','independent spawner avoids duplicate','40-slot active cyst','nidus creates stage I','rupter leaps at a distant target']:
  assert marker in checklog,(testfile,marker)
 assert not any(tag in checklog for tag in ['[VALIDATE] FAILED','[VALIDATE] EMPTY','Health diff','Missing textures in model srparasites'])
dist=base/'dist';dist.mkdir(exist_ok=True)
release=work/'SRParasites-1.20.1-1.9.21-port-alpha.jar'
with zipfile.ZipFile(release) as prod, zipfile.ZipFile(work/'test.jar') as test:
 assert prod.testzip()==None
 names=set(prod.namelist())
 assert not any(k.startswith(('net/minecraft/','com/dhanantry/','local/srp/Validation')) for k in names)
 assert names=={k for k in test.namelist() if not k.startswith('local/srp/Validation')}
 changed=[k for k in names if prod.read(k)!=test.read(k)]
 if changed:print('Mismatch:',changed[:14])
 assert not changed
 def table(name):return [r.split('\t') for r in prod.read('srp-'+name+'.tsv').decode().splitlines()]
 mobs=table('mobs')
 profiles={r[0]:r for r in table('combat')}
 assert len(profiles)==100 and len(table('eggs'))==93 and len(table('sprites'))==12
 for _,path in table('sprites'):assert 'assets/srparasites/'+path in names,path
 assert len(mobs)==100 and len(table('aux'))==25 and len(table('phases'))==11
 lang=json.loads(prod.read('assets/srparasites/lang/zh_cn.json'))
 for f in names:
  if f.endswith(('.json','.mcmeta')):json.loads(prod.read(f))
 for k,ev in json.loads(prod.read('assets/srparasites/sounds.json')).items():
  for entry in ev['sounds']:assert 'assets/srparasites/sounds/'+entry.split(':')[-1]+'.ogg' in names,entry
 for m in mobs:
  if m[3]:assert 'assets/srparasites/'+m[3] in names,m[3]
  assert 'assets/srparasites/models/item/'+m[0]+'_spawn_egg.json' in names
 with (dist/'生物核对表.csv').open('w',encoding='utf-8-sig',newline='') as f:
  writer=csv.writer(f)
  writer.writerow(['注册名','名称','1.9.21 对应类','模型','生命值','护甲','基础伤害','移速','外观来源','飞行任务','追踪距离','范围近战距离','连射发数（原投射物 AI）','行为核对'])
  for m in mobs:
   writer.writerow(['srparasites:'+m[0],lang.get('entity.srparasites.'+m[0],m[0]),m[1],m[2] if m[3] else '',m[9],m[10],m[11],m[8],'原模型适配' if m[3] else '借用其他生物外观','是' if profiles[m[0]][1]=='1' else '否',profiles[m[0]][2],profiles[m[0]][9],profiles[m[0]][15] if profiles[m[0]][14]!='0' else '', '已读取原版参数，行为未逐项验证'])
 print(len(names),'entries. Production classes and resources match the tested build.')
 print({k:len(table(k)) for k in ('blocks','items','sounds','effects','mobs','aux','skins','potions','eggs','sprites','leaps','grief')})
assert hashlib.sha256(orig.read_bytes()).hexdigest()=='f803ab3882bc8047858a23e2376aaa8fb87d7e54a324b9183b4a033ee076ddea'
assert game.parent==versions and read(game/(profile+'.json'))['id']==profile
installed=game/'mods'/release.name
others=[k.name for k in (game/'mods').glob('*.jar') if k!=installed]
if others:print('Other user mods left unchanged:',others)
if installed.exists() and digest(installed)!=digest(release):
 backup=work/'previous-builds'/digest(installed)
 backup.mkdir(parents=True,exist_ok=True)
 for f in dist.iterdir():
  if f.is_file():shutil.copyfile(f,backup/f.name)
 shutil.copyfile(installed,backup/installed.name)
 assert digest(backup/installed.name)==digest(installed)
 print('Previous build saved to',backup)
for target in [dist/release.name,installed]:
 staged=target.with_suffix('.jar.new')
 shutil.copyfile(release,staged);assert digest(staged)==digest(release)
 staged.replace(target);assert digest(target)==digest(release)
shutil.copyfile(base/'buildtools/使用说明.md',dist/'使用说明.md')
shutil.copyfile(work/'client/screenshots/srp-1.20.1.png',dist/'游戏实测.png')
shutil.copyfile(work/'client/saves/SRPValidation/serverconfig/srparasites-server.toml',dist/'srparasites-server.example.toml')
summary=[]
for f in (work/'validation-fresh.log',work/'game.log'):
 summary.extend(l for l in f.read_text('utf8',errors='replace').splitlines() if l.startswith('[VALIDATE]'))
summary+=['','Validation.class excluded. Other files identical to the validated JAR entries.','SHA-256 '+hashlib.sha256(release.read_bytes()).hexdigest()]
(dist/'Forge实测.txt').write_text('\n'.join(summary)+'\n','utf8')
print('Installed and verified:',release.name,summary[-1])
