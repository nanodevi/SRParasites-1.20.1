package local.srp;

import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class Disease extends MobEffect {
    final String id;
    Disease(String id){
        super(switch(id){case "repel","rage","senses","foster","link"->MobEffectCategory.BENEFICIAL;default->MobEffectCategory.HARMFUL;},0x8a1725);
        this.id=id;
        if(id.equals("rage")){
            addAttributeModifier(Attributes.MOVEMENT_SPEED,"96ddc6ac-3f89-490d-b137-3fc45535c94e",.1,AttributeModifier.Operation.MULTIPLY_TOTAL);
            addAttributeModifier(Attributes.ATTACK_DAMAGE,"2c05a7bc-8087-4478-8660-9bf2b452cc3e",.1,AttributeModifier.Operation.MULTIPLY_TOTAL);
        }else if(id.equals("senses")){
            addAttributeModifier(Attributes.FOLLOW_RANGE,"a1182e07-b5a5-4a21-89e8-6301ec695bd1",.1,AttributeModifier.Operation.MULTIPLY_TOTAL);
        }
    }
    public java.util.List<ItemStack> getCurativeItems(){return new java.util.ArrayList<>();}
    static void stack(LivingEntity e,String id,int duration,int level){
        var type=SRP.effect(id);
        var old=e.getEffect(type);
        if(old!=null&&old.getAmplifier()>=level){
            level=Math.min(255,old.getAmplifier()+1);
            if(old.getDuration()+40>duration)duration=old.getDuration()+10;
        }
        e.addEffect(new MobEffectInstance(type,duration,level,false,false));
    }
    public boolean isDurationEffectTick(int duration,int amplifier){
        return switch(id){
            case "bleed","corrosive","foster"->duration%Math.max(1,25>>Math.min(5,amplifier))==0;
            case "prey"->duration%40==0;
            default->false;
        };
    }
    public void applyEffectTick(LivingEntity e,int level){
        if(!(e.level() instanceof ServerLevel s)||e.isDeadOrDying())return;
        switch(id){
            case "bleed"->{
                float mult=e.getX()!=e.xo||e.getZ()!=e.zo?level+1:1;
                e.hurt(e.damageSources().magic(),Math.min(100,e.getMaxHealth()*.02f*mult));
            }
            case "corrosive"->{
                for(ItemStack a:e.getArmorSlots())if(a.isDamageableItem()&&a.getMaxDamage()-a.getDamageValue()>=a.getMaxDamage()*.1)a.hurtAndBreak(3,e,u->{});
            }
            case "foster"->{if(e instanceof Parasite p)p.foster();}
            case "prey"->Scent.follow(s,e);
        }
    }
    // Replace effects outside the active-effect iterator to keep transitions safe.
    @SubscribeEvent public static void status(LivingEvent.LivingTickEvent event){
        LivingEntity e=event.getEntity();
        if(!(e.level() instanceof ServerLevel s)||!e.isAlive()||e instanceof Parasite)return;
        var coth=e.getEffect(SRP.effect("coth"));
        if(coth!=null&&e instanceof Mob&&Settings.INFECTION.get())progress(s,e,coth);
        var spike=e.getEffect(SRP.effect("needler"));
        if(spike!=null&&spike.getAmplifier()>=7&&e.isAlive()){
            e.removeEffect(SRP.effect("needler"));
            e.addEffect(new MobEffectInstance(SRP.effect("needler"),400,spike.getAmplifier()-7,false,false));
            e.hurt(s.damageSources().magic(),.4f*e.getMaxHealth());
            s.explode(e,e.getX(),e.getY(),e.getZ(),4,net.minecraft.world.level.Level.ExplosionInteraction.NONE);
        }
    }
    static void progress(ServerLevel s,LivingEntity host,MobEffectInstance active){
        var type=SRP.effect("coth");
        if(Ecology.immune.contains(Ecology.key(host))){host.removeEffect(type);return;}
        var tag=host.getPersistentData();
        var d=Progress.get(s);int stage=active.getAmplifier();
        if(stage>0&&host.tickCount%20==0){
            for(var v:s.getEntitiesOfClass(LivingEntity.class,host.getBoundingBox().inflate(3),x->x!=host&&!(x instanceof Parasite)&&!x.hasEffect(type)&&host.hasLineOfSight(x)))
                Ecology.infect(v,4800,host);
            boolean wounded=host.getHealth()<host.getMaxHealth()*.3;
            if(wounded||stage>=2&&tag.getBoolean("SRPExposed")){
                if(stage>=2&&(d.phase>=6||tag.getBoolean("SRPExposed"))||stage==1&&tag.getBoolean("SRPExposed")){
                    Parasite m=stage>=2?Ecology.assimilate(s,host,true):null;
                    if(m==null&&host.isAlive()&&Ecology.room(s,host.blockPosition(),10,48)){
                        String kind=host.getBbWidth()*host.getBbWidth()*host.getBbHeight()>.517?"incompleteform_medium":"incompleteform_small";
                        if(Ecology.spawn(s,kind,host.position())!=null)host.discard();
                    }
                    return;
                }
                tag.putBoolean("SRPExposed",true);
                host.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,100,3,false,false));
                s.sendParticles(ParticleTypes.CRIMSON_SPORE,host.getX(),host.getY()+.5,host.getZ(),14,.4,.6,.4,.02);
            }
        }
        if(active.getDuration()>=200||active.getDuration()<0)return;
        host.removeEffect(type);
        host.addEffect(new MobEffectInstance(type,3600,Math.min(2,stage+1),false,false));
        if(stage==0)tag.remove("SRPExposed");
        if(stage==1)d.change(s,6,false);
        if(stage>=1&&d.phase>=5)tag.putBoolean("SRPExposed",true);
    }
}
