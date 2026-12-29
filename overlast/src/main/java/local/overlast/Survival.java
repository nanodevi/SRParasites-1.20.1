package local.overlast;

import java.io.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.registries.ForgeRegistries;
import static local.overlast.OverLast.*;

public final class Survival {
    private static final String ROOT="OverLast";
    static final Map<String,EntityType<?>> cures=Map.of(
        "sim_bigspider",EntityType.SPIDER,"sim_bear",EntityType.POLAR_BEAR,"sim_cow",EntityType.COW,
        "sim_enderman",EntityType.ENDERMAN,"sim_horse",EntityType.HORSE,"sim_human",EntityType.ZOMBIE,
        "sim_pig",EntityType.PIG,"sim_sheep",EntityType.SHEEP,"sim_villager",EntityType.VILLAGER,"sim_wolf",EntityType.WOLF);
    static final Map<String,String> families=new HashMap<>();
    static {
        try(var reader=new BufferedReader(new InputStreamReader(Survival.class.getResourceAsStream("/overlast-families.tsv")))){
            reader.lines().forEach(line->{String[] a=line.split("\t");families.put(a[0],a[1]);});
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    static CompoundTag stats(Player p){
        var data=p.getPersistentData();
        if(!data.contains(ROOT,10)){
            var tag=new CompoundTag();tag.putFloat("sanity",100);tag.putFloat("temperature",50);tag.putFloat("courage",0);
            data.put(ROOT,tag);
        }
        return data.getCompound(ROOT);
    }
    static void add(Player p,String name,float value){
        if(name.equals("sanity")&&!Config.sanity.get()||name.equals("courage")&&!Config.courage.get()||
            name.equals("temperature")&&!Config.temperature.get())return;
        var data=stats(p);boolean t=name.equals("temperature");
        data.putFloat(name,Mth.clamp(data.getFloat(name)+value,t?-20:0,t?120:100));
    }
    @SubscribeEvent public static void clone(PlayerEvent.Clone e){
        var tag=stats(e.getOriginal()).copy();
        if(e.isWasDeath()){tag.putInt("safe",0);tag.putFloat("temperature",50);tag.putFloat("courage",0);}
        e.getEntity().getPersistentData().put(ROOT,tag);
    }
    @SubscribeEvent public static void join(PlayerEvent.PlayerLoggedInEvent event){
        if(!(event.getEntity() instanceof ServerPlayer p))return;
        var l=p.serverLevel();int phase=Srp.phase(l);
        p.sendSystemMessage(Component.translatable("message.evopoint.login",phase,Srp.rate(phase)));
        if(phase==8)p.sendSystemMessage(Component.translatable("message.evopoint.eight"));
        var d=CalendarData.get(l);
        if(Config.seasons.get())p.sendSystemMessage(d.info("login"));
        Sync.send(p);
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e){
        if(e.isEndConquered()||!(e.getEntity() instanceof ServerPlayer p))return;
        if(Config.sanity.get()){
            var data=stats(p);float sanity=data.getFloat("sanity");int phase=Srp.phase(p.serverLevel());
            if(sanity<=30&&phase>=3){
                int delta=Srp.rate(phase)*20;
                p.sendSystemMessage(Component.translatable("message.lowsan.respawn1"));
                p.sendSystemMessage(Component.translatable("message.lowsan.respawn2",delta));
                Srp.change(p.serverLevel(),delta,false);
            }
            data.putFloat("sanity",sanity<=50?35:sanity>=80?80:50);
            buff(p,MobEffects.DAMAGE_RESISTANCE,100,4);buff(p,MobEffects.MOVEMENT_SPEED,600,1);
            p.getFoodData().setFoodLevel(8);
        }
        if(CalendarData.get(p.serverLevel()).state==3){
            give(p,"evil",p.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)?600:200,0);
            p.sendSystemMessage(Component.translatable("message.finalBattle.report5"));
        }
    }
    @SubscribeEvent public static void wake(PlayerWakeUpEvent e){
        if(e.getEntity() instanceof ServerPlayer p&&!e.updateLevel()&&p.level().getDayTime()%24000<=1000)add(p,"sanity",33);
    }
    @SubscribeEvent public static void consume(LivingEntityUseItemEvent.Finish e){
        if(!(e.getEntity() instanceof ServerPlayer p)||p.isCreative())return;
        var stack=e.getItem();
        if(stack.is(item("ice_sucker"))||stack.is(item("melon_ice")))add(p,"temperature",-10);
        if(stack.is(Items.MUSHROOM_STEW))add(p,"temperature",5);
        String key=ForgeRegistries.ITEMS.getKey(stack.getItem())+";";
        for(String row:Config.foods.get())if(row.startsWith(key)){
            add(p,"sanity",Float.parseFloat(row.substring(key.length())));return;
        }
        if(Config.autoFood.get()&&stack.isEdible())add(p,"sanity",stack.getFoodProperties(p).getNutrition()/2f);
    }
    static void buff(LivingEntity p,MobEffect ef,int duration,int level){
        p.addEffect(new MobEffectInstance(ef,duration,level,false,false));
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent e){
        if(e.phase!=TickEvent.Phase.END||!(e.player instanceof ServerPlayer p)||!p.isAlive())return;
        if(p.tickCount%10==0&&!p.isCreative()&&!p.isSpectator())update(p);
        if(p.tickCount%10==0)Sync.send(p);
    }
    static void update(ServerPlayer p){
        var l=p.serverLevel();var tag=stats(p);
        float san=tag.getFloat("sanity"),cour=tag.getFloat("courage");
        float scale=Config.sanRate.get().floatValue(),cScale=Config.courRate.get().floatValue();
        int phase=Srp.phase(l),y=p.getBlockY()-l.getSeaLevel();
        boolean day=l.isDay(),safe=true;
        float delta=0,charge=cour>5?(day?-.001f:-.002f):0;
        if(!day&&y>=0)delta-=.001f;
        if(y>=50)delta-=.0005f;
        if(y<=-15)delta-=.0015f;
        if(y<=-30)delta-=.0015f;
        if(l.dimension()==Level.NETHER||l.dimension()==Level.END)delta-=.002f;
        if(Config.light.get()&&!Config.blacklisted.get().contains(l.dimension().location().toString())){
            int b=l.getMaxLocalRawBrightness(p.blockPosition());
            if(!p.hasEffect(MobEffects.NIGHT_VISION)&&b<4)delta-=b<2?.02f:.01f;
            else if(b<7&&y<=0)delta-=.005f;
            else if(b==15)delta+=.001f;
        }
        if(p.isSleeping()){delta+=.01f;buff(p,MobEffects.HUNGER,20,5);}
        if(!p.hasEffect(MobEffects.FIRE_RESISTANCE)){
            if(p.hasEffect(effect("heat_radiation")))delta-=.002f;
            if(p.hasEffect(effect("over_heating")))delta-=.003f;
        }
        for(var other:l.getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(7,2,7),x->x!=p&&x.isAlive())){
            if(Srp.parasite(other)){
                safe=false;
                if(Config.courage.get()&&cour>1)charge-=.001f;
                else if(!Srp.id(other).equals("movingflesh"))delta-=.005f;
            }else if(other instanceof EnderMan)delta-=.005f;
            else if(other instanceof Wolf||other instanceof Ocelot||other instanceof Parrot)delta+=.003f;
            else if(other instanceof Sheep)delta+=.002f;
            else if(other instanceof Cow||other instanceof Villager||other instanceof Player)delta+=.001f;
        }
        if(Config.courage.get()){
            int ticks=safe?Math.min(400,tag.getInt("safe")+10):0;
            int rate=phase<0?0:phase/3+1;
            if(ticks>=400){
                if(san>=90&&cour<Math.max(15,rate*10))charge+=.005f*rate;
                if(cour>=10){buff(p,MobEffects.ABSORPTION,12000,Math.min(3,(int)cour/30));ticks=0;}
            }
            tag.putInt("safe",ticks);
            tag.putFloat("courage",Mth.clamp(cour+10*charge*cScale,0,san));
        }
        if(Config.temperature.get())temperature(p,tag,CalendarData.get(l).activeSeason(l));
        if(!Config.sanity.get()||p.hasEffect(effect("frosty")))return;
        add(p,"sanity",10*delta*scale);
        if(!p.hasEffect(effect("parasites_purify"))){
            String[] ids={"coth","fear","needler","corrosive"};float[] cost={1.5f,1,2,3};
            for(int i=0;i<4;i++){
                if(!p.hasEffect(Srp.effect(ids[i]))||i<2&&san<80)continue;
                if(Config.courage.get()&&cour>5)add(p,"courage",-cost[i]*scale);
                else if(i<2)add(p,"sanity",-2*cost[i]*scale);
                else continue;
                give(p,"parasites_purify",(int)(cost[i]*20),0);break;
            }
        }
        if(p.tickCount%20!=0)return;
        var infection=p.getEffect(effect("parasites_infect"));
        if(infection!=null&&!p.hasEffect(effect("parasites_purify"))){
            int grade=Math.min(1,infection.getAmplifier());
            add(p,"sanity",-.1f*(1+grade)*scale);buff(p,Srp.effect("coth"),1200,grade*2+1);
        }
        if(san>30)return;
        if(p.tickCount%1200==0&&phase>=3){
            Srp.change(l,Srp.rate(phase)*20,false);
            buff(p,MobEffects.BLINDNESS,60,0);buff(p,MobEffects.NIGHT_VISION,400,0);
        }
        lowBuffs(p,Config.lowEffects.get(),-1);
        if(infection!=null)lowBuffs(p,Config.infectionEffects.get(),infection.getAmplifier());
        if(l.random.nextFloat()<.1)p.sendSystemMessage(Component.translatable("message.lowsan.text"+l.random.nextInt(10)));
        if(l.getDifficulty()==net.minecraft.world.Difficulty.PEACEFUL||CalendarData.get(l).won)return;
        if(san<=25&&p.tickCount%300==0){
            for(String row:Config.pool.get()){
                String[] a=row.split(";");
                if(phase<Integer.parseInt(a[1])||l.random.nextDouble()>=Double.parseDouble(a[2]))continue;
                var type=ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.parse(a[0]));
                if(type==null||!(type.create(l) instanceof Mob mob))continue;
                int offset=(l.random.nextBoolean()?1:-1)*(3+l.random.nextInt(27));
                var pos=p.blockPosition().offset(offset,2,offset);
                if(!l.hasChunkAt(pos)||!l.getWorldBorder().isWithinBounds(pos))continue;
                mob.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
                if(l.noCollision(mob)){
                    mob.finalizeSpawn(l,l.getCurrentDifficultyAt(pos),MobSpawnType.EVENT,null,null);
                    l.addFreshEntity(mob);
                }
            }
        }else if(l.random.nextFloat()<.03)Battle.spawn(l,p.blockPosition(),"rupter",p,5,30);
    }
    static void lowBuffs(ServerPlayer p,List<? extends String> rows,int grade){
        for(String row:rows){
            String[] a=row.split(";");
            if(a.length==4&&Integer.parseInt(a[3])!=grade)continue;
            var eff=ForgeRegistries.MOB_EFFECTS.getValue(ResourceLocation.parse(a[0]));
            if(eff!=null)buff(p,eff,Integer.parseInt(a[1]),Integer.parseInt(a[2]));
        }
    }
    static void temperature(ServerPlayer p,CompoundTag data,int season){
        var l=p.serverLevel();var here=p.blockPosition();boolean sky=l.canSeeSky(here);
        boolean late=season>0&&CalendarData.get(l).day>Config.days[season-1].get()/2;
        float seasonal=switch(season){case 1->late?-.6f:-1;case 2->late?.2f:0;case 3->late?0:.5f;case 4->late?-.4f:-.3f;default->0;};
        float ambient=here.getY()<=l.getSeaLevel()-15?.7f:Mth.clamp(l.getBiome(here).value().getBaseTemperature()+seasonal,-.2f,1.5f);
        float target=70*ambient+(sky?(l.isDay()?10:-10):-5);
        if(season==3&&sky&&l.isDay())target=Math.min(120,target+10);
        if(season==1&&sky&&!l.isDay())target=-20;
        if(p.isInWaterOrRain())target-=15;
        if(p.isOnFire())target+=40;
        if(p.hasEffect(effect("cool")))target-=20;
        if(p.hasEffect(MobEffects.FIRE_RESISTANCE))target-=10;
        float heat=0;
        for(BlockPos pos:BlockPos.betweenClosed(here.offset(-2,-1,-2),here.offset(2,1,2))){
            var state=l.getBlockState(pos);
            boolean lit=state.hasProperty(BlockStateProperties.LIT)&&state.getValue(BlockStateProperties.LIT);
            if(state.is(Blocks.LAVA)||state.is(Blocks.FIRE)||state.is(Blocks.CAMPFIRE)&&lit)heat=45;
            else if(lit&&state.getBlock() instanceof AbstractFurnaceBlock)heat=Math.max(heat,30);
            else if(state.is(Blocks.MAGMA_BLOCK))heat=Math.max(heat,15);
        }
        target=Mth.clamp(target+heat,season==1?-20:20,season==3?120:80);
        float temp=data.getFloat("temperature");
        add(p,"temperature",(target-temp)*(float)(1-Math.pow(1-.005*Config.tempRate.get(),10)));
        if(p.tickCount%20!=0)return;
        if(season==3&&Config.summerPlayer.get()){
            if(temp>110){give(p,"over_heating",100,0);p.setSecondsOnFire(1);}
            else if(temp>80)give(p,"heat_radiation",100,0);
        }
        if(season==1&&Config.winterPlayer.get()&&temp<15)give(p,temp<5?"frosty":"hypothermia",100,0);
    }
    @SubscribeEvent(priority=EventPriority.HIGH) public static void living(LivingEvent.LivingTickEvent e){
        var v=e.getEntity();if(!(v.level() instanceof ServerLevel l)||!v.isAlive())return;
        var purify=v.getEffect(effect("parasites_purify"));
        if(purify!=null){
            if(v instanceof Player||v instanceof Villager||v instanceof Animal){
                for(var eff:List.copyOf(v.getActiveEffects())){
                    var id=ForgeRegistries.MOB_EFFECTS.getKey(eff.getEffect());
                    if(id!=null&&id.getNamespace().equals("srparasites")&&
                        (v instanceof Player||Set.of("coth","fear","bleed","corrosive","viral","repel").contains(id.getPath())))
                        v.removeEffect(eff.getEffect());
                }
                if(v instanceof ServerPlayer p&&v.tickCount%20==0)add(p,"sanity",.05f);
            }else if(purify.getDuration()<=40&&cures.containsKey(Srp.id(v))){
                Entity healed=cures.get(Srp.id(v)).create(l);
                if(healed!=null){
                    healed.moveTo(v.getX(),v.getY(),v.getZ(),v.getYRot(),0);
                    if(healed instanceof AgeableMob child)child.setBaby(true);
                    if(v.hasCustomName())healed.setCustomName(v.getCustomName());
                    if(l.addFreshEntity(healed))v.discard();
                }
                return;
            }
        }else if(v instanceof Player&&v.hasEffect(effect("evil"))){
            v.removeEffect(MobEffects.REGENERATION);v.removeEffect(MobEffects.HEAL);
        }
        if(v.tickCount%20==0&&Srp.parasite(v)){
            var d=CalendarData.get(l);int season=d.activeSeason(l);
            if(season==3&&Config.summerMob.get()&&l.isDay()&&l.canSeeSky(v.blockPosition())){
                v.setSecondsOnFire(2);
                long time=l.getDayTime()%24000;
                if(time>=3000&&time<=6000){buff(v,Srp.effect("repel"),100,0);buff(v,Srp.effect("antimall"),100,0);}
            }
            if(season==1&&Config.winterMob.get()&&v.getY()>=l.getSeaLevel()-15){
                buff(v,MobEffects.MOVEMENT_SPEED,100,0);buff(v,MobEffects.DAMAGE_BOOST,100,0);
            }
            if(d.wave>=1&&d.wave<=4&&Set.of("anc_dreadnaut","anc_overlord","beckon_siv").contains(Srp.id(v)))
                for(Player p:l.getEntitiesOfClass(Player.class,v.getBoundingBox().inflate(8,4,8)))give(p,"evil",200,0);
        }
    }
    @SubscribeEvent public static void heal(LivingHealEvent e){
        if(e.getEntity() instanceof ServerPlayer p&&p.hasEffect(effect("evil"))&&!p.hasEffect(effect("parasites_purify")))e.setAmount(e.getAmount()*.1f);
    }
    static int rank(Entity mob){
        return switch(families.getOrDefault(Srp.id(mob),"")){
            case "infected","crude","inborn","feral","head","hijacked" -> 1;
            case "primitive","deterrent","nexus" -> 2;
            case "adapted" -> 3;
            case "pure","preeminent" -> 4;
            case "ancient" -> 5;
            default -> 0;
        };
    }
    @SubscribeEvent public static void hurt(LivingHurtEvent e){
        Entity src=e.getSource().getEntity();
        if(e.getEntity().level().isClientSide||src==null||src!=e.getSource().getDirectEntity())return;
        if(Srp.parasite(e.getEntity())&&src instanceof LivingEntity attacker){
            int n=EnchantmentHelper.getItemEnchantmentLevel(KILLER.get(),attacker.getMainHandItem());
            if(n>0&&attacker.getRandom().nextFloat()<=.5+.1*n)e.setAmount(e.getAmount()*1.2f+1.25f+Config.damage.get().floatValue()*n);
        }
        if(!(e.getEntity() instanceof ServerPlayer p)||!(src instanceof Mob)||!Config.courage.get())return;
        var t=stats(p);int r=rank(src);
        if(t.getFloat("courage")>=5&&r>0){
            boolean gain=Set.of("crude","inborn","deterrent","nexus").contains(families.get(Srp.id(src)));
            add(p,"courage",gain?r:-r);
            e.setAmount(e.getAmount()*(r==1?.75f:r==2?.6f:r==3?.5f:.4f));
        }
        var resist=p.getEffect(MobEffects.DAMAGE_RESISTANCE);
        if(t.getFloat("courage")>=30&&t.getFloat("sanity")>=50&&e.getAmount()>p.getHealth()&&(resist==null||resist.getAmplifier()<5)){
            add(p,"courage",-30);e.setAmount(0);buff(p,MobEffects.ABSORPTION,100,4);buff(p,MobEffects.DAMAGE_RESISTANCE,100,5);
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void death(LivingDeathEvent e){
        var v=e.getEntity();
        if(v instanceof ServerPlayer p){
            for(var other:p.serverLevel().getEntitiesOfClass(ServerPlayer.class,p.getBoundingBox().inflate(48,5,48)))add(other,"sanity",-10);
            Battle.death(p);
        }else if(e.getSource().getEntity() instanceof ServerPlayer p&&Srp.parasite(v))add(p,"courage",rank(v));
    }
    @SubscribeEvent public static void drops(LivingDropsEvent e){
        var v=e.getEntity();
        if(e.getSource().getEntity() instanceof ServerPlayer&&Set.of("anc_dreadnaut","anc_overlord").contains(Srp.id(v))){
            e.getDrops().add(new ItemEntity(v.level(),v.getX(),v.getY(),v.getZ(),new ItemStack(item("boss_chip"))));
            // Alpha 2.2 registers the tier VI component but has no drop for it.
            var component=ForgeRegistries.ITEMS.getValue(Srp.key("lurecomponent6"));
            e.getDrops().add(new ItemEntity(v.level(),v.getX(),v.getY(),v.getZ(),new ItemStack(component,4)));
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void ore(BlockEvent.BreakEvent e){
        var p=e.getPlayer();var s=e.getState();
        if(!(p instanceof ServerPlayer sp)||p.isCreative()||!p.hasEffect(effect("fortunate"))||!s.is(Tags.Blocks.ORES)||
            !p.hasCorrectToolForDrops(s)||EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SILK_TOUCH,p.getMainHandItem())>0)return;
        var drops=Block.getDrops(s,sp.serverLevel(),e.getPos(),null,p,p.getMainHandItem());
        if(!drops.isEmpty())Block.popResource(sp.serverLevel(),e.getPos(),drops.get(0).copyWithCount(1));
    }
}
