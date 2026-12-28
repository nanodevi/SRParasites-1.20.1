package local.srp;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;

/** Detached tissue is a living, non-pursuing mob in the supplied JAR. */
final class Tendril extends Monster {
    private static final EntityDataAccessor<Integer> SKIN=SynchedEntityData.defineId(Tendril.class,EntityDataSerializers.INT);
    Tendril(EntityType<? extends Tendril> type,Level world){
        super(type,world);
        xpReward=0;
    }
    @Override protected void defineSynchedData(){super.defineSynchedData();entityData.define(SKIN,1);}
    void setSkin(int skin){entityData.set(SKIN,skin>=1&&skin<=8?skin:1);}
    int skin(){return entityData.get(SKIN);}
    @Override public boolean isAlliedTo(Entity e){return Parasite.kin(e)||super.isAlliedTo(e);}
    @Override public boolean hurt(DamageSource source,float amount){
        return !Parasite.kin(source.getEntity())&&super.hurt(source,amount);
    }
    @Override public boolean canBeAffected(MobEffectInstance effect){
        return !Parasite.immuneTo(effect.getEffect())&&super.canBeAffected(effect);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);
        tag.putInt("SkinSRP",skin());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        setSkin(tag.getInt("SkinSRP"));
    }
}
