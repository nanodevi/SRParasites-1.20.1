package local.srp;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.ForgeEventFactory;

final class Siege {
    record Rule(float hardness,int cooldown,int range){}
    record Leap(double height,double speed,int splash,int cooldown,int max,int min){}
    static final Map<String,Rule> rules=new HashMap<>();
    static final Map<String,Leap> jumps=new HashMap<>();
    static {
        for(var r:Catalog.table("grief"))rules.put(r[0],new Rule(Catalog.f(r[1]),Catalog.i(r[2]),Catalog.i(r[3])));
        for(var r:Catalog.table("leaps"))jumps.put(r[0],new Leap(Catalog.f(r[1]),Catalog.f(r[2]),Catalog.i(r[3]),Catalog.i(r[4]),Catalog.i(r[5]),Catalog.i(r[6])));
    }
    static NonNullList<ItemStack> slots(){return NonNullList.withSize(Cyst.Storage.SIZE,ItemStack.EMPTY);}
    final Parasite p;
    final Rule rule;
    final Leap leap;
    int delay,ready;
    boolean jumping;
    NonNullList<ItemStack> cargo;
    Siege(Parasite p){this.p=p;rule=rules.get(p.id);leap=jumps.get(p.id);}
    void tick(ServerLevel s){
        if(cargo!=null&&p.lived%21==0&&s.random.nextInt(50)==0)release(s);
        var target=p.getTarget();
        if(jumping&&p.onGround()){
            jumping=false;
            if(leap.splash()>0)for(var v:s.getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(leap.splash(),2,leap.splash()),x->p.prey(x)&&p.canAttack(x))){
                v.knockback(2.5,p.getX()-v.getX(),p.getZ()-v.getZ());p.strikeOne(v);
            }
        }
        if(target==null||!target.isAlive())return;
        double d=p.distanceToSqr(target);
        if(rule!=null&&!p.stationary&&d<4096&&++delay>=rule.cooldown()){
            delay=0;
            if(p.horizontalCollision||!p.hasLineOfSight(target)||Math.abs(p.getY()-target.getY())>2)breach(s,target);
        }
        if(leap==null||jumping||!p.onGround()||p.combat.charging>0||d<leap.min()*leap.min()||d>=leap.max()*leap.max()||!p.hasLineOfSight(target))return;
        if(++ready<leap.cooldown())return;
        ready=0;
        if(p.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN))return;
        var dir=new Vec3(target.getX()-p.getX(),0,target.getZ()-p.getZ()).normalize().scale(leap.speed()*.9);
        p.getNavigation().stop();p.setDeltaMovement(dir.x,leap.height(),dir.z);p.hasImpulse=true;jumping=true;
        s.broadcastEntityEvent(p,(byte)4);
    }
    void breach(ServerLevel s,LivingEntity t){
        if(rule==null||!Settings.GRIEF.get()||!ForgeEventFactory.getMobGriefingEvent(s,p))return;
        var center=p.blockPosition();
        int radius=rule.range(),offset=0;
        if(t.position().subtract(p.position()).horizontalDistanceSqr()<9){
            if(t.getY()<p.getY()-1)offset=p.onGround()?-2:-3;
            else if(t.getY()>p.getY()+2){offset=1;radius=0;}
        }
        float hard=rule.hardness()*(p.getSkin()==7?2:p.getSkin()==120?1.5f:1);
        int height=(int)Math.ceil(p.getBbHeight());
        for(var b:BlockPos.betweenClosed(center.offset(-radius,offset+1,-radius),center.offset(radius,offset+height,radius))){
            if(!s.hasChunkAt(b)||!s.getWorldBorder().isWithinBounds(b))continue;
            var st=s.getBlockState(b);
            if(st.isAir()||st.hasBlockEntity()||st.getBlock() instanceof InfectedBlock||!st.getFluidState().isEmpty())continue;
            float h=st.getDestroySpeed(s,b);
            if(h<=0||h>hard||!st.canEntityDestroy(s,b,p)||!ForgeEventFactory.onEntityDestroyBlock(p,b,st))continue;
            boolean store=Settings.CYSTS.get()&&s.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS);
            var stack=new ItemStack(st.getBlock());
            if(!s.destroyBlock(b.immutable(),!store,p)||!store||stack.isEmpty())continue;
            if(cargo==null)cargo=slots();
            for(int i=0;i<cargo.size();i++){
                var current=cargo.get(i);
                if(current.isEmpty()){cargo.set(i,stack);stack=ItemStack.EMPTY;break;}
                if(ItemStack.isSameItemSameTags(current,stack)&&current.getCount()<current.getMaxStackSize()){
                    current.grow(1);stack=ItemStack.EMPTY;break;
                }
            }
            if(!stack.isEmpty())p.spawnAtLocation(stack);
        }
    }
    void release(ServerLevel s){
        if(cargo==null)return;
        var sac=SRP.aux.get("gore").get().create(s);
        sac.setOwner(p);sac.setPos(p.position().add(0,.5,0));sac.cargo=cargo;
        sac.setDeltaMovement((s.random.nextDouble()-.5)*.5,.45,(s.random.nextDouble()-.5)*.5);
        if(s.addFreshEntity(sac))cargo=null;
    }
    static void unpack(ServerLevel s,Payload sac,BlockPos where){
        if(sac.cargo==null)return;
        if(Settings.CYSTS.get()&&s.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)){
            for(var b:BlockPos.betweenClosed(where.offset(-1,0,-1),where.offset(1,1,1))){
                if(!s.hasChunkAt(b)||!s.isEmptyBlock(b)||!s.getBlockState(b.below()).isSolid()||!s.getWorldBorder().isWithinBounds(b))continue;
                if(s.setBlockAndUpdate(b.immutable(),SRP.block("canisteractive").defaultBlockState())&&s.getBlockEntity(b) instanceof Cyst.Storage c){
                    c.setItems(sac.cargo);c.setChanged();sac.cargo=null;return;
                }
            }
        }
        Containers.dropContents(s,where,sac.cargo);sac.cargo=null;
    }
    static void save(CompoundTag tag,NonNullList<ItemStack> list){
        if(list!=null)tag.put("CystCargo",ContainerHelper.saveAllItems(new CompoundTag(),list));
    }
    static NonNullList<ItemStack> load(CompoundTag tag){
        if(!tag.contains("CystCargo"))return null;
        var out=slots();ContainerHelper.loadAllItems(tag.getCompound("CystCargo"),out);return out;
    }
}
