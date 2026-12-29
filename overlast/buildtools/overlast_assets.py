"""Port only the resources actually used by the addon. Do not apply global SRP language overrides."""
import re, json, zipfile
from project import save

def modern(o):
    if isinstance(o,list):
        if o and isinstance(o[0],dict) and o[0].get('item')=='minecraft:planks':return {'tag':'minecraft:planks'}
        return [modern(i) for i in o]
    if not isinstance(o,dict):return o
    if 'item' not in o:return {k:modern(v) for k,v in o.items()}
    item,meta=o['item'],o.pop('data',0)
    if item=='srparasites:evolutionlure':item+='_'+{2:'three',3:'four'}[meta]
    if item=='overlast:drinking_potion' and meta:item+='_'+str(meta)
    o['item']={'minecraft:melon':'minecraft:melon_slice','minecraft:reeds':'minecraft:sugar_cane',
               'minecraft:yellow_flower':'minecraft:dandelion','minecraft:dye':'minecraft:cocoa_beans',
               'minecraft:stained_glass':'minecraft:light_blue_stained_glass'}.get(item,item)
    return o

def lang(raw):
    d={}
    for line in raw.splitlines():
        if '=' not in line or line.startswith('#'):continue
        k,v=line.split('=',1)
        k=k.strip().replace('tile.overlast.','block.overlast.').removesuffix('.name')
        k=k.replace('mob_effect.overlast:','effect.overlast.').replace('item.spartanshields:','item.overlast.')
        for potion in ('potion','splash_potion','lingering_potion','tipped_arrow'):
            if k.startswith(potion+'.effect.overlast:'):
                k='item.minecraft.'+k.replace('overlast:','overlast.')
        if k.startswith('config.'):continue
        d[k]=v.replace('%d','%s').replace('\\n','\n')
        if k.startswith('effect.overlast.'):
            for p in ('potion','splash_potion','lingering_potion','tipped_arrow'):
                d.setdefault('item.minecraft.'+p+'.'+k,v)
    return d

def convert(original,srp,dest):
    assets=dest/'assets/overlast'
    data=dest/'data/overlast'
    with zipfile.ZipFile(original) as z,zipfile.ZipFile(srp) as parent:
        def get(n):return z.read('assets/overlast/'+n).decode('utf-8-sig')
        blocks=[]
        for key in z.namelist():
            if not key.startswith('assets/overlast/'):continue
            path=key[16:]
            stem=path.rsplit('/',1)[-1].split('.')[0]
            if path.startswith('textures/') and path.endswith(('.png','.mcmeta')):
                if '/entity/' in path:continue
                path=path.replace('items/','item/').replace('blocks/','block/').replace('potions/','mob_effect/')
                p=assets/path
                p.parent.mkdir(parents=True,exist_ok=True)
                p.write_bytes(z.read(key))
            if not path.endswith('.json'):continue
            if path.startswith('models/item/') and stem not in ('wooden_fan','hero_shield','hero_shield_blocking','fissionpotion','potion_of_mooten_lava'):
                save(assets/path,json.loads(get(path).replace('overlast:items/','overlast:item/')))
            if path.startswith('blockstates/') and stem!='workbench':
                blocks.append(stem)
                model='overlast:block/'+stem
                save(assets/path,{'variants':{'':{'model':model}}})
                save(assets/('models/item/'+stem+'.json'),{'parent':model})
                obj={'parent':'minecraft:block/cube_all','textures':{'all':model}}
                if stem in ('blockpurifier','crops'):
                    obj=json.loads(get('models/block/'+stem+'.json').replace('overlast:blocks/','overlast:block/'))
                    obj['parent']='minecraft:block/cube'
                if stem.endswith('_leaves'):obj['render_type']='minecraft:cutout_mipped'
                save(assets/('models/block/'+stem+'.json'),obj)
                save(data/('loot_tables/blocks/'+stem+'.json'),{'type':'minecraft:block','pools':[{'rolls':1,'entries':[
                    {'type':'minecraft:item','name':'overlast:'+stem}],'conditions':[{'condition':'minecraft:survives_explosion'}]}]})
            if path.startswith('recipes/') and stem!='_factories':
                recipe=modern(json.loads(get(path)))
                save(data/path,recipe)
        assert len(blocks)==13
        texts=lang(get('lang/zh_cn.lang'))
        en=lang(get('lang/en_us.lang'))
        texts.update({'message.overlast.missing':'制作样本还缺 %s × %s','message.winter_core_block.active':'永冻核心已启动！'})
        en.update({'message.overlast.missing':'Missing %s × %s','message.winter_core_block.active':'Winter core activated!'})
        for locale,d in [('zh_cn',texts),('en_us',{**texts,**en})]:
            save(assets/('lang/'+locale+'.json'),d)
        # Use the exact thresholds packaged with the port that supplies the evolution data.
        levels=[int(l.split('\t')[1]) for l in parent.read('srp-phases.tsv').decode().splitlines()]
        assert len(levels)==11 and levels==sorted(levels)
        with (dest/'overlast-families.tsv').open('w',encoding='utf8') as f:
            for line in parent.read('srp-mobs.tsv').decode().splitlines():
                row=line.split('\t')
                print(row[0],row[-1],sep='\t',file=f)
        (dest/'overlast-phases.txt').write_text(' '.join(map(str,levels)),'ascii')
        known=set()
        for name in ('items','blocks'):
            known.update(parent.read('srp-'+name+'.tsv').decode().splitlines())
        recipes=list((data/'recipes').glob('*.json'))
        assert len(recipes)==19
        for p in recipes:
            for dep in re.findall(r'"srparasites:(\w+)"',p.read_text('utf8')):assert dep in known,dep
        for p in (assets/'models').rglob('*.json'):
            for tex in json.loads(p.read_text('utf8')).get('textures',{}).values():
                if tex.startswith('overlast:'):assert (assets/'textures'/(tex[9:]+'.png')).exists(),tex
        print('OverLast:',len(blocks),'blocks,',len(recipes),'recipes,',len(texts),'zh_cn strings',flush=True)
