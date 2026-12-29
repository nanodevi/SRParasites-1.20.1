from env import *
if 'convert' in sys.argv:run(sys.executable,'buildtools/convert.py')
j=read(game/(profile+'.json'))
signature=work/'forge-api'
sigclass=signature/'net/minecraft/world/level/block/entity/BlockEntityType$BlockEntitySupplier.class'
if not sigclass.exists() or sigclass.stat().st_mtime<max(Path('buildtools/ForgeAccess.java').stat().st_mtime,(tools/'named.jar').stat().st_mtime):
 asm=next(p for p in packages(j) if re.fullmatch(r'asm-[0-9.]+\.jar',p.name))
 run(java,'-cp',asm,'buildtools/ForgeAccess.java',tools/'named.jar',signature)
classpath=[signature,tools/'named.jar',*packages(j),*(libs/'net/minecraftforge').glob('*/'+ver+'/*-'+ver+'.jar')]
dest=work/'classes'
if dest.exists():shutil.rmtree(dest)
dest.mkdir(parents=True)
sources=[*Path('src/main/java').rglob('*.java'),*(work/'generated-src').rglob('*.java')]
if 'test' in sys.argv:sources.extend(Path('src/test/java').rglob('*.java'))
argfile=work/'sources.txt'
argfile.write_text('\n'.join('"'+p.as_posix()+'"' for p in sources),'ascii')
with (work/'compile.log').open('wb') as f:
 ret=subprocess.run([jdk/'javac.exe','-J-Duser.language=en','-J-Xmx3g','-encoding','UTF-8','--release','17','-g','-proc:none','-Xmaxerrs','400','-cp',os.pathsep.join(map(str,classpath)),'-d',dest,'@'+str(argfile)],stdout=f,stderr=subprocess.STDOUT)
if ret.returncode!=0:
 print((work/'compile.log').read_text('utf8',errors='replace')[:3200]);sys.exit(ret.returncode)
print('Compiled',len(sources),'sources',flush=True)
if 'check' in sys.argv:sys.exit()
with zipfile.ZipFile(work/'dev.jar','w',zipfile.ZIP_DEFLATED) as z:
 for p in dest.rglob('*.class'):z.write(p,p.relative_to(dest).as_posix())
remap(work/'dev.jar',work/'prod.jar','--reverse','--lib',tools/'named.jar')
artifact=work/('test.jar' if 'test' in sys.argv else 'SRParasites-1.20.1-1.9.21-port-alpha.jar')
shutil.copyfile(work/'prod.jar',artifact)
with zipfile.ZipFile(artifact,'a',zipfile.ZIP_DEFLATED) as z:
 for folder in (Path('src/main/resources'),work/'generated'):
  for p in folder.rglob('*'):
   if p.is_file():z.write(p,p.relative_to(folder).as_posix())
print(artifact,artifact.stat().st_size)
if 'install' in sys.argv:
 assert 'test' not in sys.argv
 target=game/'mods'/artifact.name
 shutil.copyfile(artifact,target)
 assert digest(artifact)==digest(target)
 print('Installed',target)
