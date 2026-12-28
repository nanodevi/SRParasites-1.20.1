package local.srp;

import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.control.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.navigation.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.entity.PartEntity;

/** Forge tracks the child IDs. Only the parent owns saved state and applies damage. */
final class MultipartParasite extends Parasite {
    private static final EntityDataAccessor<Boolean> STUNNED=SynchedEntityData.defineId(MultipartParasite.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> AIRBORNE=SynchedEntityData.defineId(MultipartParasite.class,EntityDataSerializers.BOOLEAN);
    private final Part[] parts;
    private final boolean dragon,paired;
    private int stunTicks,airTicks;

    MultipartParasite(EntityType<? extends Parasite> type,Level world,Catalog.MobInfo info,List<Catalog.Hitbox> boxes){
        super(type,world,info);
        dragon=id.equals("sim_dragone");
        paired=boxes.get(0).region()==Catalog.Region.TENDRIL;
        parts=new Part[boxes.size()];
        for(int i=0;i<parts.length;i++)parts[i]=new Part(this,boxes.get(i),i);
        // Reserve one consecutive range as Forge does for the dragon. Spawn packets send only the parent ID.
        setId(ENTITY_COUNTER.getAndAdd(parts.length+1)+1);
        positionParts();
        if(dragon)applyFlight(false);
    }
    @Override protected void defineSynchedData(){
        super.defineSynchedData();
        entityData.define(STUNNED,false);
        entityData.define(AIRBORNE,false);
    }
    @Override public boolean isMultipartEntity(){return parts!=null;}
    @Override public Part[] getParts(){return parts;}
    @Override public void setId(int id){
        super.setId(id);
        if(parts!=null)for(int i=0;i<parts.length;i++)parts[i].setId(id+i+1);
    }
    @Override public void setPos(double x,double y,double z){
        super.setPos(x,y,z);
        positionParts();
    }
    @Override public void setYRot(float yaw){
        super.setYRot(yaw);
        positionParts();
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> data){
        super.onSyncedDataUpdated(data);
        if(PARTS.equals(data))positionParts();
        if(dragon&&AIRBORNE.equals(data))applyFlight(entityData.get(AIRBORNE));
    }
    private void positionParts(){
        if(parts==null)return;
        float yaw=getYRot()*Mth.DEG_TO_RAD;
        double sin=Mth.sin(yaw),cos=Mth.cos(yaw);
        for(Part part:parts){
            var box=part.box;
            double distance=box.offset()*(box.side()?1:Math.cos(Math.toRadians(10)));
            double x=distance*(box.side()?cos:sin),z=distance*(box.side()?sin:-cos);
            part.setPos(getX()+x,getY()+box.elevation(),getZ()+z);
            if(!part.attached())part.setBoundingBox(new AABB(part.position(),part.position()));
        }
    }
    @Override public AABB getBoundingBoxForCulling(){
        var bounds=super.getBoundingBoxForCulling();
        if(parts!=null)for(Part part:parts)if(part.attached())bounds=bounds.minmax(part.getBoundingBox());
        return bounds;
    }
    @Override public void tick(){
        for(Part part:parts)part.setOldPosAndRot();
        super.tick();
        positionParts();
        if(level().isClientSide||!isAlive())return;
        if(stunTicks>0&&--stunTicks==0)entityData.set(STUNNED,false);
        if(dragon&&!isNoAi()){
            if(flying){
                if(++airTicks>40&&onGround())dragonFlight(false);
            }else if(tickCount%21==10&&random.nextInt(9)==0)dragonFlight(true);
        }
    }
    void dragonFlight(boolean airborne){
        if(!dragon||flying==airborne||airborne&&(getLeft()==0||getRight()==0))return;
        entityData.set(AIRBORNE,airborne);
        if(airborne){setDeltaMovement(getDeltaMovement().add(0,1,0));hasImpulse=true;}
    }
    private void applyFlight(boolean airborne){
        setNoGravity(airborne);
        if(airborne==flying)return;
        flying=airborne;
        airTicks=0;
        navigation.stop();
        moveControl=flying?new FlyingMoveControl(this,20,true):new MoveControl(this);
        navigation=flying?new FlyingPathNavigation(this,level()):new GroundPathNavigation(this,level());
        if(!level().isClientSide){
            goalSelector.removeAllGoals(goal->goal instanceof WaterAvoidingRandomStrollGoal);
            goalSelector.addGoal(5,flying?new WaterAvoidingRandomFlyingGoal(this,1):new WaterAvoidingRandomStrollGoal(this,.95));
        }
    }
    @Override public boolean causeFallDamage(float height,float multiplier,DamageSource source){
        return !dragon&&super.causeFallDamage(height,multiplier,source);
    }
    @Override public boolean hurt(DamageSource source,float amount){
        boolean accepted=super.hurt(source,amount);
        if(accepted&&dragon&&isAlive()&&!isNoAi()&&!level().isClientSide&&!flying&&random.nextInt(12)==0)dragonFlight(true);
        return accepted;
    }
    @Override public byte getParasiteStatus(){return entityData.get(STUNNED)?25:super.getParasiteStatus();}
    @Override protected boolean isImmobile(){return stunTicks>0||super.isImmobile();}
    @Override protected void customServerAiStep(){
        if(stunTicks>0){getNavigation().stop();return;}
        super.customServerAiStep();
    }
    @Override public boolean doHurtTarget(Entity target){return stunTicks==0&&super.doHurtTarget(target);}
    @Override int adaptationLimit(){
        return paired?super.adaptationLimit()/2*Integer.bitCount(entityData.get(PARTS)&3):super.adaptationLimit();
    }
    @Override float limitHit(float amount){
        int hits=parts[0].box.hits();
        if(hits<=1)return amount;
        float cap=getMaxHealth()/hits+getMaxHealth()%hits*.5f;
        if(amount>=cap&&!hasEffect(SRP.effect("rage")))rage();
        return Math.min(amount,cap);
    }
    private void rage(){addEffect(new MobEffectInstance(SRP.effect("rage"),200,1,false,false));}
    private void sever(ServerLevel world,Part side){
        entityData.set(PARTS,entityData.get(PARTS)&~side.bit);
        if(side.box.region()==Catalog.Region.HEAD){
            Parasite head=Ecology.spawn(world,"sim_dragonehead",side.position());
            if(head!=null)head.getEntityData().set(SKIN,5);
            return;
        }
        Tendril drop=SRP.TENDRIL.get().create(world);
        if(drop!=null){
            drop.setSkin(side.box.skin());
            drop.moveTo(side.getX(),side.getY(),side.getZ(),getYRot(),0);
            world.addFreshEntity(drop);
        }
        if(dragon){dragonFlight(false);return;}
        // Original cutResistances clears short lists. For a positive cut the bytecode skips
        // the removal loop on a longer list. At zero capacity even retained entries are inert.
        if(adaptation.size()<=super.adaptationLimit()/2)adaptation=new CompoundTag();
        stunTicks+=40;
        entityData.set(STUNNED,true);
        combat.charging=0;
        getNavigation().stop();
        playSound(SRP.sound("mob.tendril"),3,1);
        addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,40,100,false,false));
        rage();
        Disease.stack(this,"bleed",100,0);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);
        for(Part part:parts)if(part.detachable)tag.putFloat(part.key,part.health);
        if(paired)tag.putInt("TendrilStun",stunTicks);
        if(dragon)tag.putBoolean("DragonFlight",flying);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        int mask=tag.contains("Parts",Tag.TAG_ANY_NUMERIC)?tag.getInt("Parts"):7;
        for(Part side:parts){
            if(!side.detachable)continue;
            float hp=tag.contains(side.key,Tag.TAG_ANY_NUMERIC)?tag.getFloat(side.key):side.initialHealth();
            if((mask&side.bit)==0||!Float.isFinite(hp)||hp<=0){
                mask&=~side.bit;
                hp=0;
            }
            side.health=hp;
        }
        // Capacity follows the two persistent bits, including old Alpha saves without HP tags.
        entityData.set(PARTS,mask);
        stunTicks=paired?Mth.clamp(tag.getInt("TendrilStun"),0,80):0;
        entityData.set(STUNNED,stunTicks>0);
        if(dragon){
            boolean air=tag.getBoolean("DragonFlight")&&(mask&3)==3;
            entityData.set(AIRBORNE,air);
            applyFlight(air);
        }
        positionParts();
    }

    // Forge indexes this stable array for the parent's entire tracking lifetime. A detached
    // side remains addressable until untracking but cannot be picked or damaged again.
    static final class Part extends PartEntity<MultipartParasite> {
        final Catalog.Hitbox box;
        final boolean detachable;
        final int bit;
        private final EntityDimensions size;
        private final String key;
        float health;
        Part(MultipartParasite parent,Catalog.Hitbox box,int index){
            super(parent);
            this.box=box;
            bit=1<<index;
            key="parasite"+box.name();
            detachable=switch(box.region()){case TENDRIL,WING,HEAD->true;default->false;};
            size=EntityDimensions.scalable(box.width(),box.height());
            if(detachable)health=initialHealth();
            refreshDimensions();
        }
        private float initialHealth(){
            // In the original the constructor runs before phase bonuses and variant changes.
            return (float)(getParent().info.health()*(level().isClientSide?.5:Settings.TENDRIL_HEALTH.get()));
        }
        private boolean attached(){return !detachable||(getParent().getEntityData().get(PARTS)&bit)!=0;}
        @Override public boolean isPickable(){return attached()&&getParent().isAlive();}
        @Override public boolean isAttackable(){return isPickable();}
        @Override public boolean is(Entity other){return other==this||other==getParent();}
        @Override public EntityDimensions getDimensions(Pose pose){return size==null?super.getDimensions(pose):size;}
        @Override public boolean hurt(DamageSource source,float amount){
            if(!(level() instanceof ServerLevel world)||!isPickable()||!Float.isFinite(amount)||amount<=0||kin(source.getEntity()))return false;
            if(!detachable){
                if(box.region()==Catalog.Region.BLEED&&random.nextBoolean())Disease.stack(getParent(),"bleed",80,0);
                return getParent().hurt(source,box.region()==Catalog.Region.BODY?amount:amount*3);
            }
            if(!getParent().hurt(source,amount))return false;
            // The parent's armor and hit cap do not reduce the damage to the side.
            health=Math.max(0,health-amount);
            if(health==0)getParent().sever(world,this);
            return true;
        }
        @Override public boolean shouldBeSaved(){return false;}
        @Override protected void defineSynchedData(){}
        @Override protected void addAdditionalSaveData(CompoundTag tag){}
        @Override protected void readAdditionalSaveData(CompoundTag tag){}
    }
}
