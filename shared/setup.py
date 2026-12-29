from env import *
van=versions/'1.20.1/1.20.1.jar'
j=read(van.with_suffix('.json'))
assert digest(van)==j['downloads']['client']['sha1']
# Reuse only PCL's standard Forge loader metadata. No pack content or launch options.
for p in versions.iterdir():
 f=p/(p.name+'.json')
 if p==game or not f.is_file():continue
 t=read(f)
 if '47.4.16' in t.get('arguments',{}).get('game',[]) and t.get('clientVersion')=='1.20.1':break
else:raise RuntimeError('Local Forge loader not found')
assert t['mainClass']=='cpw.mods.bootstraplauncher.BootstrapLauncher'
j.update(id=profile,mainClass=t['mainClass'])
for key in ('game','jvm'):
 a=t['arguments'][key]
 suffix=a[len(j['arguments'][key]):]
 assert suffix[0] == ('--launchTarget' if key=='game' else '-Djava.net.preferIPv6Addresses=system')
 j['arguments'][key].extend(suffix)
assert t['libraries'][:len(j['libraries'])]==j['libraries']
j['libraries']=t['libraries']
assert j['libraries'][-1]['name']=='net.minecraftforge:fmlearlydisplay:'+ver
if not game.exists():
 game.mkdir()
 for sub in ('mods','PCL','resourcepacks','config','saves'):(game/sub).mkdir()
 shutil.copyfile(van,game/(profile+'.jar'))
 save(game/(profile+'.json'),j)
 (game/'PCL/Setup.ini').write_text('VersionArgumentIndieV2:True\n','utf-8')
print('Profile',game,len(list(packages(j))),flush=True)
assert digest(game/(profile+'.jar'))==digest(van)
mp=libs/'de/oceanlabs/mcp/mcp_config/1.20.1-20230612.114412'
client=libs/'net/minecraft/client/1.20.1-20230612.114412'
forge=libs/'net/minecraftforge/forge'/ver
tools.mkdir(exist_ok=True)
run(java,'-cp',fart,shared/'Names.java',next(mp.glob('*merged.txt')),next(client.glob('*mappings.txt')),mappings)
with zipfile.ZipFile(tools/'srg.jar','w',zipfile.ZIP_DEFLATED) as z:
 seen=set()
 for f in [next(forge.glob('*client.jar')),next(forge.glob('*universal.jar')),next(client.glob('*srg.jar'))]:
  with zipfile.ZipFile(f) as src:
   for n in src.namelist():
    if n.endswith('.class') and n not in seen:
     z.writestr(n,src.read(n));seen.add(n)
remap(tools/'srg.jar',tools/'named.jar')
print('Development jar ready')
