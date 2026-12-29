package local.srp;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

final class Outbreak {
    final Parasite p;
    final boolean carrier;
    int fuse,charge,volley;
    boolean spent;
    Vec3 mark=Vec3.ZERO;
    Outbreak(Parasite owner){p=owner;carrier=Catalog.carriers.containsKey(p.id);}
    boolean update(ServerLevel s){
        if(carrier){fuse(s,false);return spent||fuse>0;}
        switch(p.id){
            case "rupter"->{if(p.lived%21==10&&p.kills+p.bonusKills>=5&&p.getRandom().nextInt(30)==0)tunnel(s);}
            case "carrier_colony"->{
                if(p.lived%25==0)for(Parasite other:s.getEntitiesOfClass(Parasite.class,p.getBoundingBox().inflate(32))){
                    other.addEffect(new MobEffectInstance(SRP.effect("link"),6666));
                    other.addEffect(new MobEffectInstance(SRP.effect("foster"),6666));
                }
            }
            case "anc_dreadnaut"->barrage(s);
            case "anc_pod"->{
                if(p.onGround()){if((fuse+=2)>=80)burst(s);}
                else if(p.lived%2==0)s.sendParticles(ParticleTypes.SMOKE,p.getX(),p.getY()+1,p.getZ(),4,.35,.5,.35,0);
                return true;
            }
        }
        return false;
    }
    boolean tunnel(ServerLevel s){
        var b=p.blockPosition();
        if(p.bornPhase>=3||p.getTarget()!=null||p.kills+p.bonusKills<5||!s.isEmptyBlock(b)
            ||!s.getBlockState(b.below()).isSolidRender(s,b.below())||!s.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING))return false;
        if(!s.setBlockAndUpdate(b,SRP.block("tunnel").defaultBlockState()))return false;
        int cost=Math.min(p.kills,5);p.kills-=cost;p.bonusKills-=5-cost;
        return true;
    }
    void emerge(){
        p.setDeltaMovement(0,p.getDeltaMovement().y,0);
        if(p.level() instanceof ServerLevel){
            p.getNavigation().stop();p.setPos(p.xo,p.getY(),p.zo);
            p.getEntityData().set(Parasite.BURIED,p.getEntityData().get(Parasite.BURIED)-1);
        }else{
            var ground=p.level().getBlockState(p.blockPosition().below());
            if(!ground.isAir())for(int i=0;i<2;i++)p.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK,ground),
                p.getRandomX(1),p.getY(),p.getRandomZ(1),0,.03,0);
        }
    }
    void fuse(ServerLevel s,boolean dying){
        if(spent||p.isRemoved())return;
        var target=p.getTarget();
        boolean lit=dying||p.getHealth()<p.getMaxHealth()*.05||target!=null&&target.isAlive()
                &&p.distanceToSqr(target)<(fuse>0?49:9)&&p.hasLineOfSight(target);
        if(lit){
            p.getNavigation().stop();fuse+=2;
            if(fuse>=(p.flying?30:70))burst(s);
        }else fuse=Math.max(0,fuse-2);
    }
    void burst(ServerLevel s){
        if(spent||p.isRemoved())return;
        spent=true;
        boolean variant=carrier&&p.getSkin()==1;
        Vec3 center=p.position();
        p.playSound(SRP.sound("rathol.boom"),carrier?2:1,1);
        p.discard();
        s.explode(p,center.x,center.y,center.z,4,Level.ExplosionInteraction.NONE);
        if(carrier){
            int r=p.flying?4:variant?11:7;
            for(var v:s.getEntitiesOfClass(LivingEntity.class,new AABB(p.blockPosition()).inflate(r),v->!(v instanceof Parasite)&&v.isAlive())){
                if(variant)v.hurt(s.damageSources().magic(),(float)p.info.damage());
                v.addEffect(new MobEffectInstance(SRP.effect("viral"),400,p.flying?1:variant?4:2));
            }
        }
        AreaEffectCloud c=new AreaEffectCloud(s,center.x,center.y,center.z);
        c.setRadius(p.getBbWidth()*2);c.setWaitTime(carrier?10:5);c.setDuration(carrier?1200:600);
        c.setRadiusPerTick(-c.getRadius()/c.getDuration());
        c.addEffect(new MobEffectInstance(MobEffects.POISON,300));
        c.addEffect(new MobEffectInstance(SRP.effect("coth"),3600,0,false,false));
        if(carrier)c.addEffect(new MobEffectInstance(SRP.effect("viral"),3600,variant?2:0,false,false));
        s.addFreshEntity(c);
        if(variant)return;
        if(!carrier){
            int start=s.random.nextInt(Catalog.pods.size());
            for(int i=0;i<Catalog.pods.size();i++){
                var spec=Catalog.pods.get((start+i)%Catalog.pods.size());
                if(s.random.nextFloat()<Catalog.f(spec[1])){child(s,spec[0],center);break;}
            }
            return;
        }
        for(String entry:Catalog.carriers.get(p.id)){
            String[] x=entry.split(";");
            int count=s.random.nextIntBetweenInclusive(Catalog.i(x[2]),Catalog.i(x[1]));
            for(int i=0;i<count;i++)child(s,x[0],center.add(0,p.getBbHeight()/2+.5,0));
        }
    }
    void child(ServerLevel s,String id,Vec3 pos){
        var m=Ecology.spawn(s,id,pos);
        if(m!=null){
            m.finalizeSpawn(s,s.getCurrentDifficultyAt(m.blockPosition()),MobSpawnType.MOB_SUMMONED,null,null);
            if(p.getTarget()!=null&&p.getTarget().isAlive())m.setTarget(p.getTarget());
        }
    }
    void barrage(ServerLevel s){
        if(volley==0){
            var t=p.getTarget();
            if(t==null||!t.isAlive()||!p.hasLineOfSight(t)||p.distanceToSqr(t)>=2500){charge=0;return;}
            if((t.onGround()||s.random.nextBoolean())&&++charge>=240){
                mark=new Vec3(t.getX(),Math.min(s.getMaxBuildHeight()-3,p.getY()+25),t.getZ());
                volley=1;charge=0;
            }
            return;
        }
        if(++volley==2)p.playSound(SRP.sound("ancient.pod"),5,1);
        if(volley>=40&&volley%20==0){
            Vec3 where=mark.add(s.random.nextInt(19)-9,0,s.random.nextInt(19)-9);
            if(s.hasChunkAt(BlockPos.containing(where))&&s.getWorldBorder().isWithinBounds(BlockPos.containing(where))){
                var pod=Ecology.spawn(s,"anc_pod",where);
                if(pod!=null){pod.summoner=p.getUUID();pod.setTarget(p.getTarget());}
            }
            if(volley>=120)volley=0;
        }
    }
    void save(CompoundTag t){
        t.putInt("Fuse",fuse);t.putInt("PodCharge",charge);t.putInt("Salvo",volley);
        if(volley>0){t.putDouble("DropX",mark.x);t.putDouble("DropY",mark.y);t.putDouble("DropZ",mark.z);}
    }
    void load(CompoundTag t){
        fuse=t.getInt("Fuse");charge=t.getInt("PodCharge");volley=t.getInt("Salvo");
        mark=new Vec3(t.getDouble("DropX"),t.getDouble("DropY"),t.getDouble("DropZ"));
    }
}
