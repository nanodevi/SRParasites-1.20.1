from project import *
from collections import Counter
out=work/'generated'
assets=out/'assets/srparasites'
data=out/'data/srparasites'
gen=work/'generated-src/local/srp'
for d in (out,gen):
 if d.exists():shutil.rmtree(d)
 d.mkdir(parents=True)
def src(f):return (ref/(f+'.java')).read_text('utf8')
def get(p,s,default=None):
 m=re.search(p,s)
 return m[1] if m else default
def lines(p,rows):
 (out/p).write_text(''.join('\t'.join(map(str,r))+'\n' for r in rows),'utf8')
def num(s):return round(float(s.strip('fFdD')),5)
def vals(s):
 return {k:num(v) for k,v in re.findall(r'\b(\w+) = (?:\(byte\))?(-?[\d.]+[fFdD]?);',s)}
def array(s,k):return re.findall(r'"([^"]+)"',get(r'\b'+k+r' = new String\[\]\{(.*?)\}',s,''))
cfg=src('util/config/SRPConfig')
systems=src('util/config/SRPConfigSystems')
mobs=src('util/config/SRPConfigMobs')
attrs=src('util/SRPAttributes')
a=vals(attrs);mm=vals(mobs);sysv=vals(systems);cv=vals(cfg)
sounds=dict(re.findall(r'(\w+) = SRPSounds\.createSound\("(.+?)"\)',src('init/SRPSounds')))
render=dict(re.findall(r'registerEntityRenderingHandler\((\w+)\.class,[\s\S]*?return new (\w+)\(',src('util/handlers/SRPRenderHandler')))
classes={f.stem:f for f in ref.rglob('*.java')}
entities=re.findall(r'CreateEntityMob\("(\w+)", (\w+)\.class, (-?\w+), (-?\w+), (\d+), (.*?)\)',src('init/SRPEntities'))
aux=re.findall(r'CreateEntityProjectile\("(\w+)", (\w+)\.class',src('init/SRPEntities'))
assert len(entities)==100 and len(aux)==25
words='Zero One Two Three Four Five Six Seven Eight Nine Ten'.split()
phases=[]
for n,w in enumerate(words):
 row=[n]+[int(sysv.get(k+w,0)) for k in ('phaseKills','sleepPenalty','phaseDelayTicks','luredValue','luredValue')][:4]+[sysv.get('reinforcementSystemChance'+w,0),sysv.get('mobSpawningCOTHChance'+w,0),sysv.get('cropGrowStunned'+w,0)]
 phases.append(row+['|'.join(e.replace('srparasites:','') for e in array(systems,'phaseSpawnEntry'+w))])
lines('srp-phases.tsv',phases)
z=zipfile.ZipFile(orig)
def obj(n):return json.loads(z.read('assets/srparasites/'+n+'.json').decode('utf-8-sig').replace('SRParasites:','srparasites:'))
texture={n.lower().split('srparasites/')[-1] for n in z.namelist() if n.lower().endswith('.png')}
drops=src('util/handlers/SRPEventHandlerBus').split('public void setLoot(')[1].split('void loot(')[0]
lootKey=dict(re.findall(r'case (\d+): \{\s*this\.loot\(event, SRPConfigMobs\.(\w+)\)',drops))
# The adapted stats are additions to the base attributes, not absolute values.
for field,param in re.findall(r'\b(\w+_A_\w+) = SRPConfigMobs\.(\w+) \*',attrs):
 if param in mm:a[field]=mm[param]
for field,baseattr,config in re.findall(r'(\w+_HEAD(?:HEALTH|DAMAGE)) = \((\w+) \*= [^\n;]+?SRPConfigMobs\.(\w+Head);',attrs):
 if baseattr in a and config in mm:a[field]=round(a[baseattr]*mm[config],5)
def fields(code):
 body=get(r'void func_110147_ax\(\) \{([\s\S]*?)\n    }',code,'')
 return dict(re.findall(r'Attributes\.field_(\w+)\).func_111128_a\((.*?)\);',body))
def value(expr,default):
 expr=expr.replace('(double)','').replace('SRPAttributes.','').strip()
 if ' + ' in expr:return sum(value(x,0) for x in expr.split(' + '))
 if ' * ' in expr:
  x,y=expr.split(' * ');return value(x,0)*value(y,1)
 if expr.startswith('SRPConfig.'):return cv.get(expr.split('.')[1],default)
 if expr.startswith('SRPConfigMobs.'):return mm.get(expr.split('.')[1],default)
 if re.fullmatch(r'[\d.]+[fFdD]?',expr):return num(expr)
 return a.get(expr,default)
rows=[]; models=set(); issues=[]
for id,cl,c1,c2,oldid,flag in entities:
 t=classes[cl].read_text('utf8')
 r=classes[render[cl]].read_text('utf8') if cl in render else ''
 model=get(r'new (Model\w+)\(',r,'Model'+cl[6:])
 tex=re.findall(r'"srparasites:(textures/.*?\.png)"',r)
 tex=next((v.lower() for v in tex if v.lower() in texture),'')
 if model not in classes or not tex:issues.append((id,cl,model,tex,render.get(cl)))
 if model in classes:models.add(model)
 k=cl[6:].lower()
 pre=get(r'SRPAttributes\.([A-Z0-9_]+)_HEALTH\b',t,k.upper())
 size=re.search(r'func_70105_a\(([\d.]+)f?, ([\d.]+)f?\)',t)
 width,height=(num(size[1]),num(size[2])) if size else (.6,1.8)
 speed=num(get(r'field_111263_d\).func_111128_a\(([\d.]+)',t,'.25'))
 attrsForMob=fields(t)
 stat=[round(value(attrsForMob.get(field,''),d),5) for field,d in [('111267_a',20),('188791_g',0),('111264_e',2),('111266_c',0)]] if id!='anc_pod' else [45,5,0,1]
 if id=='anc_pod':speed=0
 if stat[0]<=0:issues.append(('stats',id,pre));stat[0]=20
 stat[3]=min(1,stat[3])
 snd=[sounds.get(get(r'return SRPSounds\.(\w+_'+s+r');',t,pre+'_'+s),'') for s in ('GROWL','HURT','DEATH')]
 k={'pri_bolster':'zetmo','pri_arachnida':'arachnida','ada_bolster':'zetmoadapted','ada_arachnida':'arachnidaadapted'}.get(id,k)
 loot=array(mobs,lootKey[oldid]) if oldid in lootKey else []
 rows.append([id,cl,model,tex,int(c1,0),int(c2,0),width,height,speed,*stat,*snd,'|'.join(loot).replace('srparasites:',''),int(oldid),classes[cl].parent.name])
print('Mob diagnostics',issues)
lines('srp-mobs.tsv',rows)
lines('srp-aux.tsv',aux)
# Only include registered 1.9.21 mobs. EntityBody.damageMultiplier is never consumed
# by EntityBody.hurt; the actual multiplier and bleeding live in the parent's handler.
parts=[]
for row in rows:
 id,cl=row[:2]
 code=classes[cl].read_text('utf8')
 handler=get(r'public boolean attackEntityBodyFrom\([^{]+\{([\s\S]*?)\n    \}',code)
 if not handler:continue
 boxes=re.findall(r'this\.(\w+) = new EntityBody(?:Model)?\(this, ([^;]+)\);',code)
 assert boxes,id
 skins=list(map(int,re.findall(r'EntityTendril tendril = new EntityTendril\([^;]+;\s*tendril.setSkin\((\d+)\)',handler)))
 for index,(name,args) in enumerate(boxes,1):
  w,h,_,offset,y,inv,part,side,*rest=args.split(', ')
  assert int(part)==index and side in ('true','false'),(id,name)
  skin=skins[index-1] if index<=len(skins) else 0
  if id=='sim_dragone':kind='WING' if skin else 'HEAD'
  elif skin:kind='TENDRIL'
  elif 'amount * 3.0f' in handler:kind='BLEED' if 'BLEED_E' in handler else 'WEAK'
  else:kind='BODY'
  cap='nexussiv' if row[-1]=='nexus' else row[-1]
  parts.append([id,name,num(w),num(h),num(offset)*int(inv),num(y),int(side=='true'),kind,skin,int(cv.get(cap+'Cap',1))])
assert len(parts)==27 and len({r[0] for r in parts})==16,parts
assert Counter(p[7] for p in parts)==dict(TENDRIL=12,WING=2,HEAD=1,BLEED=7,WEAK=1,BODY=4)
lines('srp-parts.tsv',parts)
# Build movement and combat profiles from each original goal list.
def profile(id,cl,group):
 code=classes[cl].read_text('utf8')
 def number(v):
  if v.startswith('SRPConfig.'):return cv[v.split('.')[1]]
  return num(v)
 flight=get(r'new EntityAIFlightAttack\(this, ([\w.]+)',code)
 follow=value(fields(code).get('111265_b',''),number(flight) if flight else cv.get(group+'Follow',32))
 leap=get(r'new EntityAILeapAtTarget\([^,]+, ([\d.f]+)',code,'0')
 liquid=re.search(r'new EntityAIWaterLeapAtTargetStatus\(this, ([\d.f]+), ([\d.]+), \d+, (\d+), (\d+)',code)
 area=re.search(r'new EntityAIAttackMeleeStatusAOE\([^,]+, ([\d.]+), (?:false|true), [\d.]+, ([\d.]+)',code)
 body=get(r'public boolean attackEntityAsMobAOE\(([\s\S]*?)\n    }',code,'')
 radius=get(r'func_(?:186662_g|72314_b)\(([\d.]+)',body,'0')
 ranged=get(r'new EntityAIAttackRangedStatus\(this, [\d.]+, ([\d.f, ]+)\)',code)
 timing=[num(t.strip()) for t in ranged.split(',')] if ranged else [60,60,32]
 if len(timing)==2:timing.insert(0,timing[0])
 burst=re.search(r'new EntityAIAttackProjectile\(this, (\d+), (\d+), (\d+)',code)
 if burst:timing=[int(burst[1]),int(burst[1]),65]
 return [id,int(bool(flight)),follow,num(leap),*([num(x) for x in liquid.groups()] if liquid else [0]*4),*([num(x) for x in area.groups()] if area else [1.12,0]),num(radius),*timing,int(burst[2]) if burst else 0,int(burst[3]) if burst else 1]
lines('srp-combat.tsv',[profile(r[0],r[1],r[-1]) for r in rows])
lines('srp-pods.tsv',[v.replace('srparasites:','').split(';') for v in array(mobs,'oroncoMobList')])
print('Phases',[(r[0],r[1],len(r[-1].split('|'))) for r in phases])
print('Unknown tokens',set(x.split(';')[0] for p in phases for x in p[-1].split('|'))-set(r[0] for r in rows))
def legacy(s):
 s=re.sub(r'^[\s\S]*?(?=public (?:abstract )?class )','',s)
 s=re.sub(r'\bEntity\w*\b','Parasite',s)
 s=s.replace('ModelBase','OldModel').replace('ModelBiped','OldModel').replace('SRPModelArmorBase','ModelSRP')
 s=s.replace('MathHelper.func_76134_b','Mth.cos').replace('MathHelper.func_76126_a','Mth.sin')
 s=s.replace('GlStateManager.', 'this.').replace('field_70173_aa','tickCount')
 s=s.replace('func_70093_af()', 'isCrouching()').replace('field_70169_q','xo').replace('field_70166_s','zo').replace('field_70165_t','getX()').replace('field_70161_v','getZ()')
 return 'package local.srp;\nimport net.minecraft.util.Mth;\n'+s
extraModels={f.stem for f in (ref/'client/model/entity/misc').glob('Model*.java') if f.stem!='ModelNULL'}|{'ModelProjectileHomming'}
models.update(extraModels|{'ModelDodSIVH'})
for name in models|{'ModelSRP','ModelEffect'}:
 s=legacy(classes[name].read_text('utf8'))
 if name in extraModels:
  s=s.replace("in.getSkin()","payloadSkin").replace("pod.getSkin()","payloadSkin").replace("pod.getGrowW()","payloadGrow").replace("pod.getGrowHeight()","payloadGrow")
 (gen/(name+'.java')).write_text(s,'utf8')
(gen/'Models.java').write_text('package local.srp;\nclass Models {static OldModel create(String id){return switch(id){\n'+''.join('case "'+n+'" -> new '+n+'();\n' for n in sorted(models))+'default -> throw new IllegalArgumentException(id);};}}','utf8')
print('Models',len(models))
print('Weapon info',[(k,v) for k,v in cv.items() if k.startswith('weapon_') and k.endswith('damage')])
print('Projectiles',aux)

# Flatten metadata variants into separate registry names.
blocks={}
item={}
def copyfile(p,b):p.parent.mkdir(parents=True,exist_ok=True);p.write_bytes(b)
def ident(n):return 'srparasites:'+n
for n in z.namelist():
 if not n.startswith('assets/srparasites/') or n.endswith('/'):continue
 p=n.split('/',2)[-1].lower().replace('fog (3)','fog_3').replace('textures/items/','textures/item/').replace('textures/blocks/','textures/block/')
 if p.endswith(('.png','.mcmeta','.ogg')):
  copyfile(assets/p,z.read(n))
  if 'potion_' in p and p.endswith('png'):copyfile(assets/'textures/mob_effect'/p.split('potion_')[-1],z.read(n))
 if p.startswith('structures/'):copyfile(data/p,z.read(n))
 if p.startswith('models/'):
  try:j=obj(p[:-5])
  except Exception as e:print('invalid old json',p,e);continue
  j=json.loads(json.dumps(j).replace('srparasites:items/','srparasites:item/').replace('srparasites:blocks/','srparasites:block/').replace('"blocks/vine"','"minecraft:block/vine"').replace('block/half_slab','block/slab').replace('block/upper_slab','block/slab_top'))
  key=Path(p).stem
  if 'overrides'in j:
   j['overrides']=[ov for ov in j['overrides'] if not any('vinni' in pred for pred in ov['predicate'])]
  if p.startswith('models/block/'):
   if j.get('parent')=='block/cube_all' and 'all' not in j.get('textures',{}) and 'down' in j.get('textures',{}):j['parent']='block/cube'
   if not re.search('(_inner|_outer|slab_top|_base|cysta|slabdown|12|vine2|spine2|_nesw|treenesw)$',key):
    blocks[key]=key
   if any(x in key for x in ['bush','tree','web','fog','sapling','tunnel','gore','tendril','lure','mouth','thin']):j['render_type']='minecraft:cutout'
  else:item[key]=j
  save(assets/p,j)
 if p.startswith('recipes/'):
  j=obj(p[:-5]);o=j['result']
  if o['item']=='srparasites:evolutionlure':o['item']+='_'+words[o['data']+1].lower()
  if o['item']=='srparasites:parasitecanister':o['item']+='_bag'
  o.pop('data',None)
  save(data/p,j)
 if p.startswith('lang/'):
  d={}
  for l in z.read(n).decode('utf-8-sig',errors='replace').splitlines():
   if l.startswith(('#','//')) or '=' not in l:continue
   k,v=l.split('=',1)
   k=k.replace('tile.srparasites.','block.srparasites.').replace('mob_effect.srparasites:','effect.srparasites.').removesuffix('.name')
   d[k]=v.replace('\\n','\n')
  for r in rows:
   name=d.get('entity.srparasites.'+r[0],r[0].replace('_',' ').title())
   if p.endswith(('zh_cn.lang','en_us.lang')):d['item.srparasites.'+r[0]+'_spawn_egg']=name+('刷怪蛋' if p.endswith('zh_cn.lang') else ' Spawn Egg')
  d['itemGroup.srparasites']='逃逸：寄生体' if p.endswith('zh_cn.lang') else 'Scape and Run: Parasites'
  save(assets/p.replace('.lang','.json'),d)
blocks["canisteractive"]="parasitecanister_cysta"
for id in blocks:
 b=ident('block/'+blocks[id])
 save(assets/('blockstates/'+id+'.json'),{'variants':{'':{'model':b}}})
 save(assets/('models/item/'+id+'.json'),{'parent':b})
 if id in ('tunnel','canisteractive'):continue
 if id=='parasitecanister_sac':
  save(data/('loot_tables/blocks/'+id+'.json'),{'type':'minecraft:block','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':ident("lurecomponent6")}],'conditions':[{'condition':'minecraft:random_chance','chance':0.05}]}]})
  continue
 save(data/('loot_tables/blocks/'+id+'.json'),{'type':'minecraft:block','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':ident(id)}],'conditions':[{'condition':'minecraft:survives_explosion'}]}]})
eggs=[]
for r in rows:
 alias={'anc_pod':'pod','crux':'cruxa'}.get(r[0],r[1][6:].lower())
 key='itemmobspawner_'+alias
 original=item.get(key)
 if original and 'srparasites:item/'+key in original.get('textures',{}).values() and 'textures/items/'+key+'.png' in texture:eggs.append([r[0]])
 else:original=None
 save(assets/('models/item/'+r[0]+'_spawn_egg.json'),original or {'parent':'minecraft:item/template_spawn_egg'})
lines('srp-eggs.tsv',eggs)
print('Original egg textures',len(eggs))
snd=obj('sounds')
for entry in snd.values():entry['sounds']=[k.lower() for k in entry['sounds']]
save(assets/'sounds.json',snd)
lines('srp-sounds.tsv',[[k] for k in snd])
effects=re.findall(r'new SRPEffectBase\("([a-z]+)"',src('init/SRPPotions'))
lines('srp-effects.tsv',[[k] for k in effects])
lines('srp-blocks.tsv',[[k] for k in sorted(blocks)])
items=[]
for k,j in sorted(item.items()):
 if k in blocks or re.search(r'spawner|_v$|_pulling_|\d\d$|^rubble|^stain_|^trunk_|^sapling_|^canister_|^lure_',k):continue
 if ':block/' in j.get('parent',''):continue
 items.append(k)
lines('srp-items.tsv',[[k] for k in items])
print(len(snd),'sounds',len(blocks),'blocks',len(items),'items')
print('Missing loot',set(t.split(';')[0] for r in rows for t in r[16].split('|') if t)-set(items)-set(blocks))
print('Item ids:',items)
for k in ('en_us','zh_cn'):
 p=assets/f'lang/{k}.json';d=read(p)
 for b in blocks:
  key='block.srparasites.'+b
  d.setdefault(key,d.get('block.srparasites.'+b.split('_')[0],b.replace('_',' ').title()))
 for a in items:d.setdefault('item.srparasites.'+a,a.replace('_',' ').title())
 save(p,d)
for k in ('en_us','zh_cn'):
 p=assets/f'lang/{k}.json';d=read(p)
 d.update({'srp.phase':'进化阶段已变为 %s，进化点数 %s','srp.report':'阶段 %s   进化点数 %s / %s   冷却 %s 秒','srp.biomass':'已吸收生命值 %s / 50000'} if k=='zh_cn' else {'srp.phase':'Evolution phase %s (%s points)','srp.report':'Phase %s   Points %s / %s   Cooldown %s s','srp.biomass':'Absorbed health %s / 50000'})
 save(p,d)


skins=[]
for id,cl,*_ in entities:
 if cl not in render:continue
 r=classes[render[cl]].read_text('utf8')
 tx=dict(re.findall(r'ResourceLocation (\w+)\s*=\s*new ResourceLocation\("srparasites:([^"]+)"\)',r))
 if 'getSkin()' not in r:continue
 for k,v in re.findall(r'case (\d+):\s*\{?\s*return (\w+);',r):
  if tx.get(v,'').lower() in texture:skins.append([id,k,tx[v].lower()])
lines('srp-skins.tsv',skins)
lines('srp-summons.tsv',[[id,'|'.join(t.replace('srparasites:','').replace('ground;','').replace('air;','') for t in array(mobs,k))] for id,k in [('beckon_si','venkrolmoblist'),('beckon_sii','venkrolsiimoblist'),('beckon_siii','venkrolsiiimoblist'),('beckon_siv','venkrolsivmoblist'),('pri_summoner','canraMobList'),('ada_summoner','canraadaptedmoblist'),('overseer','alafhaMobList')]])
lines('srp-scents.tsv',[[i,*[int(sysv.get(field+w,0)) for field in ['scentLevelPoints','scentWaveMinMobWave','scentWaveMaxMobWave','scentWaveMinimum','scentWaveMaximum']], '|'.join(t.replace('srparasites:','') for t in array(systems,'scentLevel'+w) if t.replace('srparasites:','') in {r[0] for r in rows})] for i,w in enumerate(words[:9])])
save(data/'worldgen/biome/biome_parasite.json',{'has_precipitation':False,'temperature':.8,'downfall':0,'effects':{'sky_color':0x2F0000,'water_fog_color':0x260024,'fog_color':0x262424,'water_color':0xA60000,'grass_color':0xA60000,'foliage_color':0xA60000,'particle':{'options':{'type':'minecraft:crimson_spore'},'probability':.024}},'spawners':{},'spawn_costs':{},'carvers':{},'features':[]})
for k in ('en_us','zh_cn'):
 p=assets/f'lang/{k}.json';d=read(p)
 d.update({'biome.srparasites.biome_parasite':'寄生虫群系','srp.node':'附近节点坐标 %s，等级 %s，距离 %s 米','srp.none':'当前维度暂无节点','srp.newnode':'寄生节点已经形成。'} if k=='zh_cn' else {'biome.srparasites.biome_parasite':'Parasite Biome','srp.node':'Nearest node at %s, tier %s, distance %s m','srp.none':'No nodes in this dimension','srp.newnode':'A parasitic node has formed.'})
 save(p,d)


payloadTextures=dict(re.findall(r'registerEntityRenderingHandler\((\w+)\.class,[^}]*?new SRPProjectile\(manager.*?"textures/entity/projectile/([^"]+)"',src('util/handlers/SRPRenderHandler')))
lines('srp-sprites.tsv',[[id,'textures/entity/projectile/'+payloadTextures[c]] for id,c in aux if c in payloadTextures])
lines('srp-carriers.tsv',[[id,'|'.join(t.replace('srparasites:','') for t in array(mobs,k))] for id,k in [('carrier_heavy','ratholMobs'),('carrier_light','gotholMobs'),('carrier_flying','butholMobs')]])

# Registry IDs differ from effect names for three of the original potions.
potions=re.findall(r'new PotionType\("srparasites:(\w+)", .*?new PotionEffect\(\w+, (\d+)\)\}\).setRegistryName\("srparasites:(\w+)"\)',src('init/SRPPotions'))
assert len(potions)==12,potions
lines('srp-potions.tsv',potions)
for path in (assets/'lang').glob('*.json'):
 d=read(path)
 for effect,length,reg in potions:
  for kind in ['potion','splash_potion','lingering_potion','tipped_arrow']:
   old=kind+'.effect.srparasites:'+effect
   if old in d:d['item.minecraft.'+kind+'.effect.srparasites.'+effect]=d[old]
 save(path,d)

# Several serialized model names differ from the keys in the original language packs.
for path in (assets/'lang').glob('*.json'):
 d=read(path)
 for new,old in {'web_one':'srpweb_one','web_two':'srpweb_two','web_three':'srpweb_three','dodn':'dispatchern','parasite_fog':'parasitefog','parasiterubble_boneslab_bottom':'parasiterubble_slabhalf'}.items():
  key='block.srparasites.'+old
  if key in d:d['block.srparasites.'+new]=d[key]
 if 'block.srparasites.parasitetendril' in d:d['item.srparasites.parasitetendril']=d['block.srparasites.parasitetendril']
 if path.stem in ('zh_cn','en_us'):
  zh=path.stem=='zh_cn'
  d['srp.unlocked']='已解锁自然生成：%s' if zh else 'Natural spawns unlocked: %s'
  d['srp.locks']='尚未解锁的自然生成规则（%s）' if zh else 'Locked natural spawn rules (%s)'
  d['srp.reserved']='（预留，当前版本未注册）' if zh else ' (reserved, not registered)'
  d['srp.legacy_start']='。检测到旧档休眠正值，请管理员核对后按需使用 /srpevolution repair_start' if zh else '. Legacy positive dormant points. Review before /srpevolution repair_start'
  d['srp.no_repair']='当前维度没有可修复的旧版休眠正值。' if zh else 'No legacy dormant start to repair in this dimension.'
  d['srp.disabled']='本维度处于禁用阶段，请先用 setphase 选择阶段。' if zh else 'Evolution disabled in this dimension. Use setphase first.'
  d['srp.cyst.title']='纳物囊包（会消耗物品）' if zh else 'Cyst (consumes items)'
  for id,name in {'anc_dreadnaut_ten':'远古惧魔触须' if zh else 'Ancient Dreadnaut Tentacle','seeker':'搜寻者' if zh else 'Seeker','architect':'建筑师' if zh else 'Architect'}.items():
   d['entity.srparasites.'+id]=name
   d['item.srparasites.'+id+'_spawn_egg']=name+('刷怪蛋' if zh else ' Spawn Egg')
  for id,n in [('nine',9),('ten',10)]:d['block.srparasites.evolutionlure_'+id]=f'诱饵（{n} 级）' if zh else f'Lure (Tier {n})'
  if zh:
   d['effect.srparasites.pivot']='§e枢纽'
   for key,name in [('potion','§e枢纽§f药水'),('splash_potion','喷溅型§e枢纽§f药水'),('lingering_potion','滞留型§e枢纽§f药水'),('tipped_arrow','§e枢纽§f之箭')]:
    d['item.minecraft.'+key+'.effect.srparasites.pivot']=name
 save(path,d)

leaps=[]
for id,cl,*rest in entities:
 t=classes[cl].read_text('utf8')
 attack=re.search(r'setskillLeapValues\(([\d.f]+), ([\d.]+), (\d+)\)',t)
 if not attack:continue
 gate=re.search(r'new EntityAISkill\(this, (\d+), (\d+), (\d+), true, 14\)',t)
 assert gate,id
 leaps.append([id,num(attack[1]),num(attack[2]),attack[3],*gate.groups()])
lines('srp-leaps.tsv',leaps)
lines('srp-grief.tsv',[row.replace('srparasites:','').split(';') for row in array(cfg,'parasiteGriefing')])




