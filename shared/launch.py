from env import *
# Local, disposable development client. Neither passwords nor PCL accounts are read.
addon='overlast' in sys.argv
work=(addon_base if addon else srp_base)/'build'
rundir=work/'client'
mods=rundir/'mods'
mods.mkdir(parents=True,exist_ok=True)
j=read(game/(profile+'.json'))
jar=work/('test.jar' if 'test' in sys.argv else srp_release.name)
if addon:
 jar=srp_release
 shutil.copyfile(work/'test.jar',mods/'overlast.jar')
shutil.copyfile(jar,mods/'srp.jar')
native=rundir/'natives';native.mkdir(exist_ok=True)
opts=rundir/'options.txt'
if not opts.exists():
 opts.write_text('version:3465\nlang:zh_cn\nrenderDistance:4\nsimulationDistance:5\nmaxFps:45\nskipMultiplayerWarning:true\nonboardAccessibility:false\npauseOnLostFocus:false\nsoundCategory_master:0.0\nsoundCategory_music:0.0\nenableVsync:false\n','utf8')
cp=[*packages(j),game/(profile+'.jar')]
if addon and 'tutorialStep:' not in opts.read_text('utf8'):
 with opts.open('a',encoding='utf8') as f:f.write('tutorialStep:none\nguiScale:2\nrenderClouds:"false"\n')
variables={'natives_directory':native,'library_directory':libs,'classpath_separator':os.pathsep,'classpath':os.pathsep.join(map(str,cp)),'version_name':profile,'launcher_name':'LocalPortTest','launcher_version':'1','auth_player_name':'SRPTest','game_directory':rundir,'assets_root':mc/'assets','assets_index_name':'5','auth_uuid':'00000000000000000000000000000121','auth_access_token':'0','clientid':'','auth_xuid':'','user_type':'legacy','version_type':'release'}
def expand(s):
 return re.sub(r'\$\{([^}]+)\}',lambda m:str(variables[m[1]]),s)
args=[jdk/'javaw.exe','-Xms512M','-Xmx4G','-Dfile.encoding=UTF-8','-Djava.net.preferIPv4Stack=true','-Dforge.logging.console.level=info','-Dsrp.test='+('true' if 'test' in sys.argv else 'false')]
if addon:args+=['-Doverlast.test=true']
args+=[expand(k) for k in j['arguments']['jvm'] if isinstance(k,str)]
args+=[j['mainClass']]+[expand(k) for k in j['arguments']['game'] if isinstance(k,str)]
args+=['--width','1280','--height','720'] if addon else ['--width','900','--height','520']
if 'world' in sys.argv:args+=['--quickPlaySingleplayer','SRPValidation']
with (work/'game.log').open('wb') as output:
 if addon:
  for mod in (mods/'srp.jar',mods/'overlast.jar'):
   output.write(('[OVERLAST] '+mod.name+' '+hashlib.sha256(mod.read_bytes()).hexdigest()+'\n').encode())
  output.flush()
 if 'test' in sys.argv:
  state='existing' if (rundir/'saves/SRPValidation/level.dat').exists() else 'new'
  output.write(('[VALIDATE] Test JAR SHA-256 '+hashlib.sha256((mods/'srp.jar').read_bytes()).hexdigest()+' world='+state+'\n').encode())
  output.flush()
 conf=subprocess.STARTUPINFO();conf.dwFlags|=subprocess.STARTF_USESHOWWINDOW;conf.wShowWindow=0
 p=subprocess.Popen(args,cwd=rundir,stdout=output,stderr=subprocess.STDOUT,startupinfo=conf,creationflags=subprocess.CREATE_NO_WINDOW)
 (work/'client.pid').write_text(str(p.pid))
 print('Client PID',p.pid,flush=True)
 print('Exit',p.wait())
 if addon and p.returncode:sys.exit(p.returncode)
