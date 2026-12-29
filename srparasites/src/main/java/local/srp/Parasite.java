package local.srp;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.*;
import net.minecraft.world.entity.ai.navigation.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;

public class Parasite extends Monster {
    static final EntityDataAccessor<Integer> SKIN=SynchedEntityData.defineId(Parasite.class,EntityDataSerializers.INT);
    static final EntityDataAccessor<Integer> PARTS=SynchedEntityData.defineId(Parasite.class,EntityDataSerializers.INT);
    static final EntityDataAccessor<Integer> BURIED=SynchedEntityData.defineId(Parasite.class,EntityDataSerializers.INT);
    final Catalog.MobInfo info;
    final CombatAI combat;
    final Outbreak outbreak;
    final Siege siege;
    int bornPhase;
    final String id;
    int lived,growAt,kills,mass=1;
    boolean flying,stationary;
    int melting;
    double bonusKills;
    boolean seeking;
    int attackTicks;
    UUID summoner;
    CompoundTag adaptation=new CompoundTag();
    long lastLearn;
    static AttributeSupplier.Builder attributes(Catalog.MobInfo m){
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH,m.health()).add(Attributes.ARMOR,m.armor())
            .add(Attributes.ATTACK_DAMAGE,m.damage()).add(Attributes.MOVEMENT_SPEED,m.speed())
            .add(Attributes.KNOCKBACK_RESISTANCE,m.knockback()).add(Attributes.FLYING_SPEED,.32)
            .add(Attributes.FOLLOW_RANGE,Catalog.combat.get(m.id()).follow());
    }
    public Parasite(EntityType<? extends Parasite> type,Level world,Catalog.MobInfo m){
        super(type,world);
        info=m;id=m.id();combat=new CombatAI(this);outbreak=new Outbreak(this);siege=new Siege(this);
        flying=combat.spec.fly();stationary=m.speed()==0;
        if(world instanceof ServerLevel s){
            bornPhase=Progress.get(s).phase;
            if(bornPhase==10&&Settings.EVOLUTION.get()){
                for(var attr:List.of(Attributes.MAX_HEALTH,Attributes.ARMOR,Attributes.ATTACK_DAMAGE)){
                    var a=getAttribute(attr);a.setBaseValue(a.getBaseValue()*1.07);
                }
                setHealth(getMaxHealth());
            }
        }
        growAt=20*switch(id){
            case "buglin"->60+random.nextInt(60);
            case "beckon_si","dispatcher_si"->240+random.nextInt(60);
            case "beckon_sii","dispatcher_sii"->300+random.nextInt(60);
            case "beckon_siii","dispatcher_siii"->600+random.nextInt(600);
            default->100000000;
        };
        xpReward=switch(m.family()){case "primitive"->30;case "adapted"->55;case "ancient","preeminent"->100;default->5;};
        if(flying){moveControl=new FlyingMoveControl(this,20,true);navigation=new FlyingPathNavigation(this,world);setNoGravity(true);}
        if(stationary)setPersistenceRequired();
        if(!world.isClientSide)goals();
    }
    protected void defineSynchedData(){super.defineSynchedData();entityData.define(SKIN,0);entityData.define(PARTS,7);entityData.define(BURIED,0);}
    void goals(){
        if(id.equals("anc_pod"))return;
        if(!stationary){
            goalSelector.addGoal(0,new FloatGoal(this));
            if(id.equals("buglin"))goalSelector.addGoal(1,new AvoidEntityGoal<>(this,Player.class,8,1.2,1.5));
            if(combat.spec.leap()>0)goalSelector.addGoal(2,new LeapAtTargetGoal(this,combat.spec.leap()));
            if(!id.equals("movingflesh")&&!id.equals("buglin"))goalSelector.addGoal(3,combat.meleeGoal());
            if(!id.equals("movingflesh"))goalSelector.addGoal(5,flying?new WaterAvoidingRandomFlyingGoal(this,1):new WaterAvoidingRandomStrollGoal(this,.95));
        }
        goalSelector.addGoal(6,new LookAtPlayerGoal(this,Player.class,10));
        goalSelector.addGoal(7,new RandomLookAroundGoal(this));
        if(id.equals("movingflesh"))return;
        targetSelector.addGoal(0,new HurtByTargetGoal(this,Parasite.class).setAlertOthers());
        targetSelector.addGoal(1,new NearestAttackableTargetGoal<>(this,Player.class,10,true,false,this::prey));
        targetSelector.addGoal(2,new NearestAttackableTargetGoal<>(this,Mob.class,15,true,false,this::prey));
    }
    static boolean kin(Entity e){return e instanceof Parasite||e instanceof Tendril||e instanceof MultipartParasite.Part;}
    boolean prey(LivingEntity e){
        if(kin(e)||!e.isAlive()||e.hasEffect(SRP.effect("repel")))return false;
        if(id.equals("buglin"))return false;
        if(id.equals("rupter")&&e instanceof Player && level() instanceof ServerLevel s&&Progress.get(s).phase<2)return false;
        if(id.equals("rupter")&&e.hasEffect(SRP.effect("coth")))return false;
        return true;
    }
    static boolean immuneTo(MobEffect type){
        return type==SRP.effect("coth")||type==SRP.effect("viral")||type==SRP.effect("corrosive")||type==SRP.effect("needler")||type==MobEffects.POISON;
    }
    public boolean canBeAffected(MobEffectInstance effect){
        return !immuneTo(effect.getEffect())&&super.canBeAffected(effect);
    }
    public boolean isAlliedTo(Entity e){return kin(e)||super.isAlliedTo(e);}
    protected SoundEvent getAmbientSound(){return SRP.sound(info.voice());}
    protected SoundEvent getHurtSound(DamageSource d){return SRP.sound(info.hurt());}
    protected SoundEvent getDeathSound(){return SRP.sound(info.death());}
    public boolean causeFallDamage(float h,float m,DamageSource src){return !flying&&!id.equals("anc_pod")&&super.causeFallDamage(h,m,src);}
    public boolean canBreatheUnderwater(){return id.equals("sim_squid")||id.equals("pri_devourer");}
    public boolean isPushable(){return !stationary&&getFloorTimer()<0&&super.isPushable();}
    public boolean removeWhenFarAway(double d){return !stationary&&kills==0;}
    public boolean doHurtTarget(Entity target){
        if(kin(target)||outbreak.carrier||id.equals("anc_pod")||combat.charging>0)return false;
        if(combat.spec.area()>0&&target instanceof LivingEntity t)return combat.sweep(t);
        return strikeOne(target);
    }
    boolean strikeOne(Entity target){
        if(target instanceof LivingEntity v&&prey(v)){
            double chance=switch(info.family()){case "infected"->.7;case "primitive"->.6;case "adapted"->.5;case "pure"->.4;case "head"->1;default->0;};
            if(id.equals("rupter")||id.equals("buglin")||id.equals("mangler")||random.nextDouble()<chance)
                Ecology.infect(v,id.equals("buglin")?100:3600,this);
            if(id.equals("rupter"))v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,40,1));
            if(getSkin()==6||id.equals("mangler")||id.contains("manducater"))Disease.stack(v,"bleed",100,0);
            if(id.contains("reeker")||getSkin()==5)Disease.stack(v,"viral",100,0);
            if(id.contains("enderman")&&random.nextBoolean())randomTeleport(target.getX()+random.nextInt(5)-2,target.getY(),target.getZ()+random.nextInt(5)-2,true);
            level().broadcastEntityEvent(this,(byte)4);
        }
        boolean hit=super.doHurtTarget(target);
        if(hit&&combat.hidden)combat.reveal();
        return hit;
    }
    private record Adapt(float reduction,int cap,int types,float chance,float fire){}
    private static final Map<String,Adapt> rules=Map.of(
        "primitive",new Adapt(.05f,12,5,.7f,.7f),"adapted",new Adapt(.1f,10,8,.8f,.5f),
        "pure",new Adapt(.125f,8,12,.95f,.3f),"preeminent",new Adapt(.2f,5,20,1,.3f),
        "ancient",new Adapt(.1f,10,5,.9f,.1f),"deterrent",new Adapt(.16f,6,10,.85f,.5f));
    private static final Adapt[] towers={null,new Adapt(.07f,10,5,.7f,.7f),new Adapt(.125f,8,10,.8f,.5f),new Adapt(.17f,6,15,.9f,.3f),new Adapt(.25f,4,23,.9f,.1f)};
    private Adapt adaptRule(){return info.family().equals("nexus")?towers[stage()]:rules.get(info.family());}
    int adaptationLimit(){var rule=adaptRule();return rule==null?0:rule.types;}
    float limitHit(float amount){return amount;}
    void foster(){
        var rule=adaptRule();if(rule==null||adaptationLimit()==0||!Settings.ADAPTATION.get())return;
        for(String key:adaptation.getAllKeys())adaptation.putInt(key,Math.min(rule.cap,adaptation.getInt(key)+1));
    }
    public boolean hurt(DamageSource source,float amount){
        if(kin(source.getEntity()))return false;
        if(!level().isClientSide&&id.endsWith("manducater"))combat.reveal();
        if(!level().isClientSide&&!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)&&!hasEffect(SRP.effect("antimall"))){
            Adapt rule=adaptRule();
            int limit=adaptationLimit();
            if(rule!=null&&limit>0&&Settings.ADAPTATION.get()){
                String kind=source.getMsgId();
                if(source.getEntity() instanceof LivingEntity user&&source.getDirectEntity()==user&&!user.getMainHandItem().isEmpty())
                    kind=user.getMainHandItem().getDescriptionId();
                int count=adaptation.getInt(kind);
                if(count>0)amount*=Math.max(0,1-count*rule.reduction);
                if(amount<=0)return false;
                if(level().getGameTime()>=lastLearn+20&&(count>0||adaptation.size()<limit)&&random.nextFloat()<rule.chance&&(!isOnFire()||random.nextFloat()<rule.fire)){
                    adaptation.putInt(kind,Math.min(count+1,rule.cap));lastLearn=level().getGameTime();
                }
            }
        }
        if(!level().isClientSide&&!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY))amount=limitHit(amount);
        return super.hurt(source,amount);
    }
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor world,DifficultyInstance diff,MobSpawnType reason,SpawnGroupData group,CompoundTag data){
        var ret=super.finalizeSpawn(world,diff,reason,group,data);
        if(getSkin()==0&&(bornPhase>=8||random.nextFloat()<.33f)){
            var variants=Catalog.skins.get(id);
            if(variants!=null){
                var choices=variants.keySet().stream().filter(x->x<10).toList();
                if(!choices.isEmpty())entityData.set(SKIN,choices.get(random.nextInt(choices.size())));
                if(outbreak.carrier&&getSkin()==1&&!flying)getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(.3);
            }
        }
        return ret;
    }
    protected void tickDeath(){
        if(outbreak.carrier&&!isOnFire()&&!outbreak.spent){
            if(level() instanceof ServerLevel s)outbreak.fuse(s,true);
            return;
        }
        super.tickDeath();
    }
    public void tick(){
        super.tick();
        if(entityData.get(BURIED)>0)outbreak.emerge();
        if(attackTicks>0)attackTicks--;
    }
    protected void customServerAiStep(){
        super.customServerAiStep();
        if(!(level() instanceof ServerLevel s)||!isAlive())return;
        lived++;
        if(entityData.get(BURIED)>0)return;
        if(outbreak.update(s))return;
        siege.tick(s);combat.update(s);
        if(lived%20==0){
            int phase=Progress.get(s).phase;
            if(phase>=9)xpReward=0;

            if(lived%40==0&&Set.of("primitive","adapted","pure","preeminent","ancient").contains(info.family())&&getHealth()<getMaxHealth()&&!isOnFire())heal(.2f);
        }
        if(stationary)setDeltaMovement(0,getDeltaMovement().y,0);
        if(id.equals("movingflesh")){if(lived==1||lived%5==0)mergeFlesh(s);return;}
        if(lived%10==0){
            if(lived>=growAt&&next()!=null&&(!id.startsWith("beckon_")||Progress.get(s).phase>=3+stage())){
                if(id.equals("buglin")&&SRP.sound("lodo.mudo")!=null)playSound(SRP.sound("lodo.mudo"),1,1);
                evolve(next());return;
            }
            if(lived%20==0&&Progress.get(s).phase>2)bonusKills+=new double[]{0,0,0,.05,.075,.10,.15,.25,.35,.45,.55}[Progress.get(s).phase];
            if(id.equals("rupter")&&kills+bonusKills>30){evolve("mangler");return;}
            if(info.family().equals("primitive")&&kills+bonusKills>10&&next()!=null){evolve(next());return;}
            if(info.family().equals("infected")&&kills+bonusKills>60&&SRP.mobs.containsKey(id.replace("sim_","fer_"))){evolve(id.replace("sim_","fer_"));return;}
            if(melting>0){
                melting-=10;getNavigation().stop();
                if(melting<=0)evolve("movingflesh");
                return;
            }
            if(info.family().equals("infected")&&!id.equals("sim_bigspider")&&lived%20==0){
                if(kills+bonusKills>5)seeking=true;
                if(seeking&&getTarget()==null)seekMerge(s);
            }
            if(info.family().equals("infected")&&lived%80==0){
                for(var v:s.getEntitiesOfClass(Mob.class,getBoundingBox().inflate(2.5),x->!kin(x)&&hasLineOfSight(x)))
                    if(random.nextFloat()<.25)Ecology.infect(v,3600,this);
            }
            if(info.family().equals("nexus"))Ecology.nexus(s,this);
            if(id.endsWith("bolster")&&lived%60==0)
                for(Parasite ally:s.getEntitiesOfClass(Parasite.class,getBoundingBox().inflate(9)))ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST,100,1));
            LivingEntity t=getTarget();
            if(t!=null&&t.isAlive()&&hasLineOfSight(t)){
                if(id.endsWith("reeker")&&lived%40==0&&distanceToSqr(t)<25)Payload.cloud(s,position(),this,3);
            }
        }
    }
    void seekMerge(ServerLevel s){
        var neighbors=s.getEntitiesOfClass(Parasite.class,getBoundingBox().inflate(32),m->m!=this&&m.getTarget()==null&&m.melting==0&&m.isAlive()&&hasLineOfSight(m)&&(m.id.equals("movingflesh")||m.info.family().equals("infected")&&!m.id.equals("sim_bigspider")));
        boolean merging=neighbors.stream().anyMatch(p->p.id.equals("movingflesh"));
        if(!merging&&neighbors.size()<3)return;
        melting=70;
        if(!merging)for(int i=0;i<3;i++)neighbors.get(i).melting=70;
        var snd=SRP.sound("infected.melt");if(snd!=null)playSound(snd,1,1);
    }
    void mergeFlesh(ServerLevel s){
        var crowd=s.getEntitiesOfClass(Parasite.class,getBoundingBox().inflate(32),m->m!=this&&m.id.equals(id)&&m.isAlive()&&m.mass+mass<=4);
        crowd.sort(Comparator.comparingDouble(this::distanceToSqr));
        for(Parasite other:crowd){
            if(mass+other.mass>4||!hasLineOfSight(other))continue;
            if(distanceToSqr(other)>=2){navigation.moveTo(other,1.2);break;}
            mass+=other.mass;other.discard();
            if(mass==4)break;
        }
        if(mass>=4){
            var m=evolve(List.of("pri_summoner","pri_longarms","pri_reeker","pri_manducater","pri_yelloweye","pri_bolster","pri_arachnida","pri_vermin","pri_tozoon").get(random.nextInt(9)));
            if(m!=null){m.setHealth(m.getMaxHealth()*.5f);Progress.get(s).change(s,10,false);}
        }
    }
    int stage(){return id.endsWith("siv")?4:id.endsWith("siii")?3:id.endsWith("sii")?2:1;}
    String next(){
        String n=switch(id){
            case "buglin" -> "rupter";case "rupter" -> "mangler";
            case "beckon_si","beckon_sii","dispatcher_si","dispatcher_sii"->id+"i";
            case "beckon_siii","dispatcher_siii"->id.substring(0,id.length()-2)+"v";
            case "incompleteform_small"->"incompleteform_medium";case "incompleteform_medium"->"host";case "host"->"hostii";
            default->id.startsWith("pri_")?id.replace("pri_","ada_"):id.startsWith("sim_")?id.replace("sim_","fer_"):"";
        };
        return SRP.mobs.containsKey(n)?n:null;
    }
    Parasite evolve(String n){
        if(n==null||!(level() instanceof ServerLevel s))return null;
        Parasite p=Ecology.spawn(s,n,position());
        if(p!=null){
            p.siege.cargo=siege.cargo;siege.cargo=null;
            p.setYRot(getYRot());p.setTarget(getTarget());p.setCustomName(getCustomName());
            if(isPersistenceRequired())p.setPersistenceRequired();
            s.sendParticles(ParticleTypes.CRIMSON_SPORE,getX(),getY()+.4,getZ(),18,.4,.6,.4,.05);
            discard();
        }
        return p;
    }
    protected void dropCustomDeathLoot(DamageSource src,int luck,boolean recentlyHit){
        super.dropCustomDeathLoot(src,luck,recentlyHit);
        if(hasEffect(SRP.effect("debar")))return;
        List<String[]> exclusive=new ArrayList<>();
        for(String token:info.loot()){
            String[] a=token.split(";");
            if(a.length<4)continue;
            if(Boolean.parseBoolean(a[3]))roll(a);else exclusive.add(a);
        }
        if(!exclusive.isEmpty())roll(exclusive.get(random.nextInt(exclusive.size())));
    }
    private void roll(String[] a){
        if(SRP.items.containsKey(a[0])&&random.nextInt(100)<Integer.parseInt(a[1]))
            spawnAtLocation(new net.minecraft.world.item.ItemStack(SRP.item(a[0]),1+random.nextInt(Math.max(1,Integer.parseInt(a[2])))));
    }
    public void addAdditionalSaveData(CompoundTag t){
        Siege.save(t,siege.cargo);
        t.putInt("BornPhase",bornPhase);t.putInt("Buried",entityData.get(BURIED));combat.save(t);outbreak.save(t);
        super.addAdditionalSaveData(t);if(summoner!=null)t.putUUID("SRPSummoner",summoner);t.putInt("AgeSRP",lived);t.putInt("GrowAt",growAt);t.putInt("Kills",kills);
        t.putDouble("BonusKills",bonusKills);t.putInt("Melting",melting);t.putBoolean("Seeking",seeking);t.putInt("Mass",mass);t.put("Adaptation",adaptation);t.putInt("SkinSRP",getSkin());t.putInt("Parts",entityData.get(PARTS));
    }
    public void readAdditionalSaveData(CompoundTag t){
        siege.cargo=Siege.load(t);
        if(t.contains("BornPhase"))bornPhase=t.getInt("BornPhase");
        entityData.set(BURIED,Mth.clamp(t.getInt("Buried"),0,50));combat.load(t);outbreak.load(t);
        super.readAdditionalSaveData(t);summoner=t.hasUUID("SRPSummoner")?t.getUUID("SRPSummoner"):null;lived=t.getInt("AgeSRP");kills=t.getInt("Kills");
        if(t.contains("GrowAt"))growAt=t.getInt("GrowAt");
        bonusKills=t.getDouble("BonusKills");melting=t.getInt("Melting");seeking=t.getBoolean("Seeking");mass=Math.max(1,t.getInt("Mass"));adaptation=t.getCompound("Adaptation");entityData.set(SKIN,t.getInt("SkinSRP"));
        if(t.contains("Parts"))entityData.set(PARTS,t.getInt("Parts"));
    }
    public void handleEntityEvent(byte b){if(b==4)attackTicks=10;else super.handleEntityEvent(b);}
    public byte getParasiteStatus(){return (byte)(attackTicks>0?1:0);}
    public boolean getStillAni(){return isNoAi();}
    public float getFloorTimer(){int time=entityData.get(BURIED);return time==0?-1:time/50f;}
    public float getAttackTimer(){return attackTicks;}
    public float getAttackTimerR(){return attackTicks;}
    public float getAttackTimerM(){return attackTicks;}
    public float getBODY(){return getHealth();}
    public float getLeft(){return entityData.get(PARTS)&1;}
    public float getRight(){return entityData.get(PARTS)&2;}
    public float getHead(){return entityData.get(PARTS)&4;}
    public boolean getBack(){return true;}
    public float getBurrowTimer(){return 0;}
    public boolean getBurrowed(){return false;}
    public float getTHeigh(){return 0;}
    public boolean getOpen(){return attackTicks>0;}
    public boolean isScreaming(){return isAggressive();}
    public int getSkin(){return entityData.get(SKIN);}
    public boolean getFlyingState(){return flying;}
    public float getaaa(){return tickCount;}
    public LivingEntity getTargetedEntity(){return getTarget();}
    public boolean helmetSlot(){return !getItemBySlot(EquipmentSlot.HEAD).isEmpty();}
    public boolean livingTENUR(){return getRight()!=0;}
    public boolean livingTENLA(){return getLeft()!=0;}
    public boolean livingTENUL(){return getLeft()!=0;}
    public boolean livingTENRA(){return getRight()!=0;}
    public boolean isCrawling(){return isVisuallyCrawling();}
}
