package local.srp;

import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.item.Item;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.*;
import net.minecraft.world.phys.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraftforge.network.NetworkHooks;

class Payload extends ThrowableItemProjectile {
    final String id;
    int life,waves,fuse=80,radius=4;
    float blast=1;
    String shooter="";
    Vec3 destination;
    net.minecraft.core.NonNullList<net.minecraft.world.item.ItemStack> cargo;
    float power=5;
    Payload(EntityType<? extends Payload> type,Level level,String id){super(type,level);this.id=id;}
    protected Item getDefaultItem(){return SRP.item(switch(id){
        case "antiinfestedblock"->"itemthrow";case "spineball","tendril"->"bone";
        case "webball"->"web_one";case "bomb","nade","nadeball"->"lurecomponent3";default->"assimilated_flesh";});}
    public Packet<ClientGamePacketListener> getAddEntityPacket(){return NetworkHooks.getEntitySpawningPacket(this);}
    static void fire(Parasite p,LivingEntity target,String type){
        var ball=SRP.aux.get(type).get().create(p.level());
        ball.setOwner(p);ball.setPos(p.getEyePosition());ball.power=(float)Math.max(3,p.info.damage()*.55);
        ball.shooter=p.id;
        ball.power=switch(type){
            case "webball"->4;
            case "spineball"->p.id.equals("sentry")?25:5;
            case "pullingball","nadeball"->0;
            default->ball.power;
        };
        if(type.equals("bomb")){
            switch(p.id){
                case "bomber_heavy"->{ball.radius=7;ball.blast=p.getRandom().nextBoolean()?4:8;ball.power=(float)p.info.damage()*6;}
                case "bomber_light"->ball.power=20;
                case "host"->{ball.power=7;ball.blast=0;}
                case "hostii"->{ball.fuse=40;ball.power=14;ball.radius=5;ball.blast=0;}
                case "pri_vermin"->{ball.fuse=60;ball.power=(float)p.info.damage();ball.radius=2;ball.blast=0;}
            }
        }
        Vec3 v=target.getEyePosition().subtract(ball.position());
        if(type.equals("bomb")){
            Vec3 horizontal=new Vec3(v.x,0,v.z);
            ball.setDeltaMovement(horizontal.normalize().scale(Math.min(.6,horizontal.length()*.05)).add(0,p.flying?-.1:.35,0));
        }else ball.shoot(v.x,v.y+v.horizontalDistance()*(type.equals("homming")?0:.025),v.z,1.15f,2);
        p.level().addFreshEntity(ball);
        p.level().broadcastEntityEvent(p,(byte)4);
    }
    static void cloud(ServerLevel s,Vec3 at,LivingEntity source,float radius){
        AreaEffectCloud c=new AreaEffectCloud(s,at.x,at.y,at.z);
        c.setOwner(source);c.setRadius(radius);c.setDuration(120);c.setWaitTime(5);
        c.addEffect(new MobEffectInstance(SRP.effect("corrosive"),60));c.addEffect(new MobEffectInstance(SRP.effect("viral"),100));
        c.setParticle(ParticleTypes.CRIMSON_SPORE);s.addFreshEntity(c);
    }
    protected float getGravity(){return id.equals("homming")||id.equals("missile")?0:.03f;}
    static void shock(Parasite p,LivingEntity t){
        var wave=SRP.aux.get("waveshock").get().create(p.level());
        wave.setOwner(p);wave.setPos(p.position());wave.shooter=p.id;
        wave.destination=new Vec3(t.getX(),p.getY(),t.getZ());
        wave.fuse=p.id.equals("pri_longarms")?240:1200;
        p.level().addFreshEntity(wave);
    }
    void quake(ServerLevel s){
        if(destination==null||!(getOwner() instanceof Parasite owner)||!owner.isAlive()||++life>fuse){discard();return;}
        Vec3 delta=destination.subtract(position());
        if(delta.horizontalDistanceSqr()<.36){discard();return;}
        var next=position().add(new Vec3(delta.x,0,delta.z).normalize().scale(.32));
        var pos=net.minecraft.core.BlockPos.containing(next);
        if(!s.hasChunkAt(pos)||!s.getFluidState(pos).isEmpty()){discard();return;}
        if(s.getBlockState(pos).isSolid())pos=pos.above();
        if(!s.getBlockState(pos.below()).isSolid())pos=pos.below();
        var floor=s.getBlockState(pos.below());
        if(!floor.isSolid()||s.getBlockState(pos).isSolid()){discard();return;}
        setPos(next.x,pos.getY(),next.z);
        s.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK,floor),getX(),getY()+.08,getZ(),25,1.2,.2,1.2,.18);
        for(var v:s.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(2.9,.2,2.9),x->owner.prey(x)&&owner.canAttack(x))){
            if(v.invulnerableTime<=10&&owner.strikeOne(v)){
                v.push(0,.64645,0);v.hurtMarked=true;
            }
        }
    }
    void timed(){
        baseTick();
        var v=getDeltaMovement().add(0,-.04,0);
        move(MoverType.SELF,v);
        setDeltaMovement(onGround()?v.multiply(.686,-.49,.686):v.scale(.98));
        if(!(level() instanceof ServerLevel s))return;
        if(id.equals("nade")){
            if(++life>fuse){discard();return;}
            if(life%5!=0||!(getOwner() instanceof Parasite p)||!p.isAlive())return;
            s.sendParticles(ParticleTypes.CRIMSON_SPORE,getX(),getY()+.3,getZ(),9,radius*.3,.3,radius*.3,.04);
            for(var a:s.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(radius*.5,.75,radius*.5),p::prey))
                a.hurt(damageSources().thrown(this,p),Math.max(1,(float)p.info.damage()));
            return;
        }
        if(++life<fuse)return;
        if(blast>0)s.explode(this,getX(),getY(),getZ(),blast,Level.ExplosionInteraction.NONE);
        else s.sendParticles(ParticleTypes.EXPLOSION,getX(),getY(),getZ(),2,.2,.2,.2,0);
        for(var a:s.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(radius),a->!(a instanceof Parasite)&&a.hasLineOfSight(this))){
            a.hurt(damageSources().thrown(this,getOwner()),power);
            a.addEffect(new MobEffectInstance(SRP.effect("viral"),300));
        }
        var c=new AreaEffectCloud(s,getX(),getY(),getZ());
        c.setRadius(radius);c.setWaitTime(5);c.setDuration(60);c.setRadiusPerTick(-radius/60f);
        c.addEffect(new MobEffectInstance(MobEffects.POISON,300));
        c.addEffect(new MobEffectInstance(SRP.effect("coth"),3600,0,false,false));
        c.addEffect(new MobEffectInstance(SRP.effect("viral"),3600,0,false,false));
        s.addFreshEntity(c);discard();
    }
    void web(ServerLevel s){
        if(!s.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING))return;
        int count=1+random.nextInt(3);
        for(int i=0;i<count;i++){
            var pos=blockPosition().offset(random.nextInt(3)-1,random.nextInt(3)-1,random.nextInt(3)-1);
            if(s.hasChunkAt(pos)&&s.isEmptyBlock(pos))s.setBlockAndUpdate(pos,SRP.block(shooter.equals("monarch")?"web_two":"web_one").defaultBlockState());
        }
    }
    public void tick(){
        if(id.equals("waveshock")){if(level() instanceof ServerLevel s)quake(s);return;}
        if(id.equals("bomb")||id.equals("nade")){timed();return;}
        if(id.equals("scent")){if(level() instanceof ServerLevel s)Scent.update(this,s);return;}
        if(id.equals("homming")&&getOwner() instanceof Parasite p&&p.getTarget()!=null){
            Vec3 aim=p.getTarget().getEyePosition().subtract(position()).normalize();
            setDeltaMovement(getDeltaMovement().scale(.84).add(aim.scale(.2)));
        }
        super.tick();if(level() instanceof ServerLevel s&&++life>200){Siege.unpack(s,this,blockPosition());discard();}
    }
    protected boolean canHitEntity(Entity e){return !(getOwner() instanceof Parasite&&e instanceof Parasite)&&super.canHitEntity(e);}
    protected void onHit(HitResult hit){
        super.onHit(hit);
        if(!(level() instanceof ServerLevel s))return;
        if(cargo!=null){
            var pos=hit instanceof BlockHitResult block?block.getBlockPos().relative(block.getDirection()):blockPosition();
            Siege.unpack(s,this,pos);discard();return;
        }
        if(hit instanceof EntityHitResult eh&&eh.getEntity() instanceof LivingEntity v){
            if(power>0)v.hurt(damageSources().thrown(this,getOwner()),power);
            switch(id){
                case "pullingball","tendril"->{v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,60,2));if(getOwner()!=null)v.setDeltaMovement(getOwner().position().subtract(v.position()).normalize().scale(1.4));v.hurtMarked=true;}
                case "spineball"->{
                    boolean a=shooter.equals("ada_yelloweye");
                    v.addEffect(new MobEffectInstance(MobEffects.POISON,shooter.equals("sentry")?140:a?120:60,a?1:0));
                    for(var item:v.getArmorSlots())if(item.isDamageableItem())item.hurtAndBreak((int)(item.getMaxDamage()*(a?.07:.04)),v,l->{});
                }
                case "webball"->v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,60*Math.max(1,s.getDifficulty().getId()),1));
                case "homming","salivaball","ancientball","ballmall","balltall"->v.addEffect(new MobEffectInstance(SRP.effect("viral"),100));
                default->{}
            }
        }
        switch(id){
            case "webball"->web(s);
            case "nadeball"->{
                var n=SRP.aux.get("nade").get().create(s);
                n.setOwner(getOwner());n.setPos(hit.getLocation());n.shooter=shooter;
                n.radius=shooter.equals("pri_yelloweye")?3:4;n.fuse=shooter.equals("ada_yelloweye")?100:60;
                s.addFreshEntity(n);
            }
            case "missile","ancientball"->s.explode(this,getX(),getY(),getZ(),2,Level.ExplosionInteraction.NONE);
            case "cloudtoxic","salivaball","orb"->cloud(s,position(),getOwner() instanceof LivingEntity v?v:null,3);
            case "antiinfestedblock"->InfectedBlock.purify(s,blockPosition(),3);
            case "biomass","biomassball"->Ecology.spawn(s,"movingflesh",position());
        }
        s.sendParticles(ParticleTypes.CRIMSON_SPORE,getX(),getY(),getZ(),12,.25,.25,.25,.03);discard();
    }
    public void addAdditionalSaveData(CompoundTag t){super.addAdditionalSaveData(t);Siege.save(t,cargo);t.putFloat("Power",power);t.putInt("Life",life);t.putInt("Waves",waves);
        t.putString("Shooter",shooter);t.putInt("Fuse",fuse);t.putInt("Radius",radius);t.putFloat("Blast",blast);
        if(destination!=null){t.putDouble("DestinationX",destination.x);t.putDouble("DestinationY",destination.y);t.putDouble("DestinationZ",destination.z);}
    }
    public void readAdditionalSaveData(CompoundTag t){super.readAdditionalSaveData(t);cargo=Siege.load(t);if(t.contains("Power"))power=t.getFloat("Power");life=t.getInt("Life");waves=t.getInt("Waves");shooter=t.getString("Shooter");
        if(t.contains("Fuse")){fuse=t.getInt("Fuse");radius=t.getInt("Radius");blast=t.getFloat("Blast");}
        if(t.contains("DestinationX"))destination=new Vec3(t.getDouble("DestinationX"),t.getDouble("DestinationY"),t.getDouble("DestinationZ"));
    }
}
