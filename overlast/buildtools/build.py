"""Build OverLast against the SRP release in srparasites/dist."""
from project import *
import tomllib
from overlast_assets import convert
src = base/'src'
out = work
out.mkdir(parents=True,exist_ok=True)
srp = srp_release
name = 'OverLast-1.20.1-0.2.9B12-port-alpha.jar'
if hashlib.sha256(original.read_bytes()).hexdigest()!='d4bf0b2fb283e1af9feff8ca47ca001da35636f5febc02dfa216a282279f1011':
    raise ValueError('OverLast input does not match the 0.2.9B12 reference')
# Catch an obsolete paired release at build time, before loading the game.
with zipfile.ZipFile(srp) as parent:
    meta = tomllib.loads(parent.read('META-INF/mods.toml').decode())['mods'][0]
    expected = tomllib.loads((src/'main/resources/META-INF/mods.toml').read_text('utf8'))
    requirement = next(d for d in expected['dependencies']['overlast'] if d['modId']=='srparasites')
    if (meta['modId']!='srparasites' or not requirement['mandatory'] or
        requirement['versionRange']!='['+meta['version']+']' or 'local/srp/SrpApi.class' not in parent.namelist()):
        raise ValueError('SRP dist must supply SrpApi and the exact version required in OverLast mods.toml')
test = 'test' in sys.argv
j = read(game/(profile+'.json'))
classpath = [tools/'named.jar',srp,*packages(j),*(libs/'net/minecraftforge').glob('*/'+ver+'/*-'+ver+'.jar')]
classes = out/'classes'
assets = out/'generated'
for folder in (classes,assets):
    if folder.exists(): shutil.rmtree(folder)
    folder.mkdir()
convert(original, srp, assets)
sources = list((src/'main/java').rglob('*.java'))
if test: sources.extend((src/'test/java').rglob('*.java'))
compile_result=subprocess.run([jdk/'javac.exe','-J-Duser.language=en','-J-Xmx2g','-encoding','UTF-8','--release','17','-g','-proc:none',
    '-cp',os.pathsep.join(map(str,classpath)),'-d',classes,*sources])
if compile_result.returncode:sys.exit(compile_result.returncode)
if 'check' in sys.argv:sys.exit()
dev = out/'dev.jar'
prod = out/('test.jar' if test else name)
with zipfile.ZipFile(dev,'w',zipfile.ZIP_DEFLATED) as z:
    for p in sorted(classes.rglob('*.class')):z.write(p,p.relative_to(classes).as_posix())
with (out/'remap.log').open('w') as log:
    run(java,'-Xmx3G','-jar',fart,'--input',dev,'--output',prod,'--names',mappings,'--threads','8',
        '--reverse','--lib',tools/'named.jar',stdout=log,stderr=subprocess.STDOUT)
with zipfile.ZipFile(prod,'a',zipfile.ZIP_DEFLATED) as z:
    for folder in (src/'main/resources',assets):
        for p in sorted(folder.rglob('*')):
            if p.is_file():z.write(p,p.relative_to(folder).as_posix())
with zipfile.ZipFile(prod) as z:
    assert not z.testzip()
    assert len(z.namelist())==len(set(z.namelist()))
    assert all(k.startswith('local/overlast/') for k in z.namelist() if k.endswith('.class'))
    assert ('local/overlast/Validation.class' in z.namelist())==test
print(prod,hashlib.sha256(prod.read_bytes()).hexdigest(),flush=True)
if not test:
    (base/'dist').mkdir(exist_ok=True)
    shutil.copyfile(prod,base/'dist'/name)
if 'launch' in sys.argv:
    if not test:raise ValueError('Use test launch to run validation')
    run(sys.executable,shared/'launch.py','overlast')
    log=(out/'game.log').read_text('utf8',errors='replace')
    if '[OVERLAST] PASS' not in log or '[OVERLAST] FAILED' in log:sys.exit(f'Validation failed, see {out/"game.log"}')
