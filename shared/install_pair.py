"""Verify the two published jars together. Pass "install" to back up and update PCL."""
import hashlib
from pathlib import Path
import shutil
import sys
import tempfile
import tomllib
import zipfile

from env import addon_base, game, profile, read, root, srp_base, srp_release, versions

addon = addon_base/'dist/OverLast-1.20.1-0.2.9B12-port-alpha.jar'

def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

def metadata(path):
    with zipfile.ZipFile(path) as archive:
        if archive.testzip() or any(name.startswith(('local/srp/Validation','local/overlast/Validation'))
                                    for name in archive.namelist()):
            raise ValueError(f'Invalid release or test code in {path.name}')
        return tomllib.loads(archive.read('META-INF/mods.toml').decode('utf8'))

def verify():
    base = metadata(srp_release)['mods'][0]
    ext = metadata(addon)
    dependency = next(d for d in ext['dependencies']['overlast'] if d['modId']=='srparasites')
    if (base['modId']!='srparasites' or ext['mods'][0]['modId']!='overlast' or
        not dependency['mandatory'] or dependency['versionRange']!='['+base['version']+']'):
        raise ValueError('OverLast requires a different SRP release')
    srp_log = (srp_base/'dist/Forge实测.txt').read_text('utf8')
    ol_log = (addon_base/'dist/OverLast实测.txt').read_text('utf8')
    if ('SHA-256 '+sha(srp_release) not in srp_log or
        'SHA-256 '+addon.name+' '+sha(addon) not in ol_log or
        ol_log.count('[OVERLAST] srp.jar '+sha(srp_release))!=2):
        raise ValueError('Run both publish checks for this pair first')
    print('Verified',base['version'],'+',ext['mods'][0]['version'])

def install(mods,backup_root):
    releases = (srp_release,addon)
    targets = {mods/f.name:f for f in releases}
    for path in mods.glob('*.jar'):
        if path not in targets and path.name.lower().startswith(('srparasites','overlast')):
            raise ValueError(f'Conflicting mod file: {path.name}')
    previous = {target:sha(target) for target in targets if target.is_file()}
    if all(previous.get(target)==sha(src) for target,src in targets.items()):
        print('Pair already installed')
        return
    backup_root.mkdir(exist_ok=True,parents=True)
    backup = Path(tempfile.mkdtemp(prefix='before-update-',dir=backup_root))
    for target,digest in previous.items():
        copy = backup/target.name
        shutil.copy2(target,copy)
        if sha(copy)!=digest:raise IOError(f'Backup mismatch: {target.name}')
    print('Backup:',backup)
    # Replacements are atomic per file. Roll back the first on a failed second copy.
    with tempfile.TemporaryDirectory(prefix='stage-',dir=mods) as tmp:
        staged = Path(tmp)
        for target,src in targets.items():
            shutil.copyfile(src,staged/target.name)
            if sha(staged/target.name)!=sha(src):raise IOError(f'Staging mismatch: {src.name}')
        replaced = []
        try:
            for target,src in targets.items():
                if (sha(target) if target.exists() else None)!=previous.get(target):
                    raise IOError(f'Target changed while preparing: {target.name}')
                (staged/target.name).replace(target)
                replaced.append(target)
                if sha(target)!=sha(src):raise IOError(f'Installation mismatch: {target.name}')
        except BaseException:
            for target in reversed(replaced):
                if target in previous:
                    shutil.copyfile(backup/target.name,staged/target.name)
                    (staged/target.name).replace(target)
                    if sha(target)!=previous[target]:raise IOError(f'Restore mismatch. Backup: {backup}')
                else:
                    target.unlink()
            raise
    print('Installed',mods)

if __name__=='__main__':
    verify()
    if sys.argv[1:]==['install']:
        if game.parent!=versions or read(game/(profile+'.json'))['id']!=profile:
            raise ValueError('Unexpected PCL profile')
        install(game/'mods',root/'.work/previous-pairs')
    elif sys.argv[1:]:
        raise SystemExit('Usage: py shared/install_pair.py [install]')
