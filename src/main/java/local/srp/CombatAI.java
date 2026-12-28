package local.srp;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.phys.*;
import net.minecraft.core.particles.ParticleTypes;

final class CombatAI {
    final Parasite p;
    final Catalog.Combat spec;
    int shots,cycle,aim,quiet,jump,summon,skill,charging;
    boolean hidden,airborne;
    CombatAI(Parasite p){this.p=p;spec=Catalog.combat.get(p.id);}
    MeleeAttackGoal meleeGoal(){
        return new MeleeAttackGoal(p,spec.speed(),true){
            protected double getAttackReachSqr(LivingEntity target){
                return spec.reach()>0?spec.reach()*spec.reach():super.getAttackReachSqr(target);
            }
            public boolean canUse(){return charging==0&&p.getFloorTimer()<0&&super.canUse();}
            public boolean canContinueToUse(){return charging==0&&p.getFloorTimer()<0&&super.canContinueToUse();}
        };
    }
    boolean sweep(LivingEntity target){
        double r=spec.area();
        var area=new AABB(target.blockPosition()).inflate(r,Math.min(3,r),r);
        boolean hit=false;
        p.playSound(SRP.sound("mob.swipe"),2,1);
        for(var v:p.level().getEntitiesOfClass(LivingEntity.class,area,v->p.prey(v)&&p.hasLineOfSight(v)&&p.canAttack(v)))
            hit|=p.strikeOne(v);
        return hit;
    }
    void reveal(){
        quiet=0;
        if(!hidden)return;
        hidden=false;
        for(var effect:new MobEffect[]{MobEffects.INVISIBILITY,MobEffects.MOVEMENT_SLOWDOWN}){
            var instance=p.getEffect(effect);
            if(instance!=null&&instance.getDuration()<=25&&!instance.isVisible())p.removeEffect(effect);
        }
    }
    void stalk(ServerLevel s){
        boolean adapted=p.id.startsWith("ada_");
        if(p.getHealth()/p.getMaxHealth()<(adapted?.4f:.7f)){reveal();return;}
        if(!hidden&&++quiet>(adapted?7:15)){
            hidden=true;quiet=0;
            s.sendParticles(ParticleTypes.SMOKE,p.getX(),p.getY()+.5,p.getZ(),20,.4,.6,.4,.05);
        }
        if(hidden){
            p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,25,0,false,false));
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,25,2,false,false));
            p.playSound(SRP.sound("hull.c"),.2f,1);
        }
    }
    void update(ServerLevel s){
        if(p.id.endsWith("manducater")&&p.lived%21==10)stalk(s);
        LivingEntity t=p.getTarget();
        if(spec.liquidDelay()>0)leap(s,t);
        if(t==null||!t.isAlive()){shots=aim=charging=0;return;}
        boolean visible=p.hasLineOfSight(t);
        double d=p.distanceToSqr(t);
        if(p.flying&&visible&&d>4){
            double height=p.outbreak.carrier?.25:p.id.equals("anc_dreadnaut")?9:5;
            p.getMoveControl().setWantedPosition(t.getX(),t.getY()+height,t.getZ(),1.15);
        }
        if(p.id.endsWith("longarms")||p.id.equals("warden")){
            if(shock(s,t,d,visible))return;
        }
        if(!visible){aim=Math.max(0,aim-1);return;}
        if(p.id.equals("seizer")&&d<25)t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,80,2,false,false));
        if(p.stationary&&p.lived%20==0&&d<(spec.reach()>0?spec.reach()*spec.reach():9))p.doHurtTarget(t);
        if((p.id.endsWith("_summoner")&&d<256)||p.id.equals("overseer"))reinforce(s);
        if(d<spec.range()*spec.range())shoot(t,d);
    }
    void leap(ServerLevel s,LivingEntity target){
        if(airborne){
            if(!p.onGround())return;
            airborne=false;jump=0;
            if(spec.splash()>0)for(var v:s.getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(spec.splash(),2,spec.splash()),p::prey)){
                v.knockback(2.5,p.getX()-v.getX(),p.getZ()-v.getZ());p.strikeOne(v);
            }
        }
        if(target==null||!p.isInWater()&&!p.isInLava()){jump=0;return;}
        if(++jump>=spec.liquidDelay()&&p.onGround()){
            var delta=target.position().subtract(p.position());
            var dir=new Vec3(delta.x,0,delta.z).normalize().scale(.9*spec.liquidSpeed());
            p.getNavigation().stop();
            p.setDeltaMovement(dir.x,spec.liquidY()+Math.max(0,delta.y*.07),dir.z);p.hasImpulse=true;
            airborne=true;
        }
    }
    void reinforce(ServerLevel s){
        boolean air=p.id.equals("overseer"),adapted=p.id.equals("ada_summoner");
        if(++summon<(adapted?160:200))return;
        summon=0;
        var n=s.getEntitiesOfClass(Parasite.class,p.getBoundingBox().inflate(48),a->p.getUUID().equals(a.summoner)).size();
        int free=Math.min(air?6:adapted?1:2,(adapted||air?6:4)-n);
        for(int i=0;i<free&&Ecology.room(s,p.blockPosition(),14);i++)Ecology.summon(s,p);
    }
    boolean shock(ServerLevel s,LivingEntity t,double d,boolean visible){
        boolean ward=p.id.equals("warden");
        if(charging==0){
            int range=(int)(spec.follow()*.7);
            if(d>=4&&d<range*range&&p.onGround()&&++skill>=(ward?40:p.id.startsWith("ada_")?80:100)){
                charging=1;skill=0;p.getNavigation().stop();
                p.playSound(SRP.sound("shyco.special"),2,1);
            }
            return charging>0;
        }
        if(!p.onGround()||!visible||t.getY()>=p.getY()+4||t.getY()<p.getY()-2){charging=0;return false;}
        p.getNavigation().stop();p.getLookControl().setLookAt(t,30,30);
        if(++charging==60){
            Payload.shock(p,t);p.playSound(SRP.sound("mob.swipe"),2,1);
            s.broadcastEntityEvent(p,(byte)4);
        }
        if(charging>=100)charging=0;
        return true;
    }
    String missile(){
        return switch(p.id){
            case "pri_yelloweye","ada_yelloweye"->cycle>=(p.id.startsWith("ada_")?3:4)?"nadeball":"spineball";
            case "pri_vermin","bomber_heavy","bomber_light","host"->"bomb";
            case "sentry"->"spineball";
            case "hostii"->cycle%2==0?"spineball":"bomb";
            case "overseer"->"salivaball";
            case "vigilante"->"ballball";
            case "sim_dragone"->p.getFlyingState()&&p.getHead()>0?"missile":null;
            case "sim_dragonehead"->"missile";
            case "anc_overlord","haunter"->"homming";
            case "anc_dreadnaut"->"ancientball";
            case "wraith"->cycle>0?"nadeball":"balltall";
            case "bogle"->"ballmall";
            case "pri_arachnida","ada_arachnida"->"pullingball";
            case "monarch","sim_bigspider"->"webball";
            default->null;
        };
    }
    void shoot(LivingEntity t,double d){
        if(missile()==null)return;
        boolean pull=p.id.endsWith("arachnida");
        if(pull&&d<49)return;
        int delay=pull?10:spec.coolMin()+(int)((spec.coolMax()-spec.coolMin())*Math.min(1,Math.sqrt(d)/spec.range()));
        int step=p.hasEffect(SRP.effect("rage"))?2:1;
        for(int i=0;i<step;i++){
            if(++aim==Math.max(1,delay-10)){
                cycle++;
                String snd=switch(p.id){
                    case "pri_yelloweye"->"emana.shootingpost";case "ada_yelloweye"->"aemana.shootingpost";
                    case "sentry"->"unvo.shooting";case "overseer"->"alafha.shootingpost";
                    case "anc_dreadnaut"->"oronco.shooting";case "vigilante"->"anged.shootingpost";default->"";
                };
                if(!snd.isEmpty())p.playSound(SRP.sound(snd),2,1);
            }
            if(aim<=delay||spec.interval()>0&&aim%spec.interval()!=0)continue;
            var kind=missile();
            Payload.fire(p,t,kind);if(kind.equals("nadeball"))cycle=0;
            if(++shots>=spec.shots()){aim=shots=0;break;}
        }
    }
    void save(CompoundTag t){
        t.putInt("Quiet",quiet);t.putBoolean("HiddenSRP",hidden);t.putInt("ShotCycle",cycle);
        t.putInt("SkillTicks",skill);t.putInt("SummonTicks",summon);
    }
    void load(CompoundTag t){
        quiet=t.getInt("Quiet");hidden=t.getBoolean("HiddenSRP");cycle=t.getInt("ShotCycle");
        skill=t.getInt("SkillTicks");summon=t.getInt("SummonTicks");
    }
}
