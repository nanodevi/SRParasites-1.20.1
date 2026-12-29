"""Verify the release against the two isolated Forge runs. Pass 'install' to update only OverLast."""
from project import *

def sha(p):
    return hashlib.sha256(p.read_bytes()).hexdigest()

def require(condition,reason):
    if not condition:raise SystemExit(reason)

dist=base/'dist'
out=work
srp=srp_release
jar=dist/'OverLast-1.20.1-0.2.9B12-port-alpha.jar'
test=out/'test.jar'
report=['OverLast 0.2.9B12 · 1.20.1 Forge 47.4.16 · 单人客户端与集成服务器',
        '仅在隔离测试世界运行。决战逐次调用计时逻辑加速，未进行 20 分钟实时生存战斗。',
        'SHA-256 '+jar.name+' '+sha(jar)]
for file,reload in [('fresh.log','false'),('game.log','true')]:
    log=(out/file).read_text('utf8',errors='replace')
    for s in ['[OVERLAST] srp.jar '+sha(srp),'[OVERLAST] overlast.jar '+sha(test),
              'PASS integrated Forge validation, reload='+reload,'19 recipes loaded by server','HUD renders=',
              'Forge beacon placement','complete countdown','bad ending completed','queued full-height block purification',
              'SRP API 1 catalog and mob families','52 phase/scale combinations','paired signed dimension starts',
              'half-rate multiplies before the last truncation','low sanity respawn contributes 450',
              'forced battle deduction uses scale','HUD codec matches commands','HUD received server points and threshold',
              'victory locks evolution gains','All dimensions are saved']:
        require(s in log,file+' missing '+s)
    require(not any(marker in log for marker in ('[OVERLAST] FAILED','/ERROR]','/FATAL]','Missing textures in model overlast')),file+' failed')
    if reload=='true':
        for s in ('battle and score persisted','player stats persisted','SRP evolution persisted','paired signed dimension data survived reload','paired cross-dimension activation after reload'):
            require(s in log,'no reload assertion for '+s)
    report+=['',file]+[s for s in log.splitlines() if s.startswith('[OVERLAST]')]
with zipfile.ZipFile(jar) as release,zipfile.ZipFile(test) as validation:
    actual=set(release.namelist())
    require(not {'overlast-phases.txt','overlast-families.tsv'} & actual,'SRP tables must come from SrpApi')
    expected={k for k in validation.namelist() if not k.startswith('local/overlast/Validation')}
    require(expected==actual and not release.testzip(),'Incorrect archive contents')
    for key in sorted(actual):
        require(release.read(key)==validation.read(key),'Content mismatch: '+key)
        if key.endswith(('.json','.mcmeta')):json.loads(release.read(key))
    report+=['',f'核对通过，正式包内 {len(actual)} 个条目与测试包逐项一致，已排除测试类。']
shutil.copyfile(out/'client/screenshots/overlast.png',dist/'OverLast实测.png')
(dist/'OverLast实测.txt').write_text('\n'.join(report)+'\n','utf8')
print(report[-1],sha(jar))
if 'install' in sys.argv:
    mods=game/'mods'
    require(sha(mods/srp.name)==sha(srp),'Target SRP build does not match')
    target=mods/jar.name
    require(not any(p!=target for p in mods.glob('*[Oo]ver[Ll]ast*.jar')),'Found another OverLast jar, check installed versions')
    if target.exists() and sha(target)!=sha(jar):
        backup=out/'previous'/sha(target)/target.name
        backup.parent.mkdir(exist_ok=True,parents=True)
        shutil.copyfile(target,backup)
        require(sha(backup)==sha(target),'Backup mismatch')
    tmp=target.with_suffix('.jar.new')
    shutil.copyfile(jar,tmp)
    require(sha(tmp)==sha(jar),'Copy mismatch')
    tmp.replace(target)
    require(sha(target)==sha(jar),'Installation mismatch')
    print('Installed',target)
