package local.srp;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.effect.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.phys.*;
import net.minecraft.commands.Commands;
import net.minecraftforge.event.*;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.PlayerSleepInBedEvent;
import net.minecraftforge.event.level.*;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.registries.ForgeRegistries;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import static net.minecraft.commands.Commands.*;
import static com.mojang.brigadier.arguments.IntegerArgumentType.*;

public final class Ecology {
    static final Map<String,String> victims=Map.ofEntries(
        Map.entry("cow","sim_cow"),Map.entry("sheep","sim_sheep"),Map.entry("wolf","sim_wolf"),
        Map.entry("pig","sim_pig"),Map.entry("horse","sim_horse"),Map.entry("husk","sim_human"),
        Map.entry("zombie","sim_human"),Map.entry("zombie_villager","sim_villager"),Map.entry("villager","sim_villager"),
        Map.entry("polar_bear","sim_bear"),Map.entry("enderman","sim_enderman"),Map.entry("squid","sim_squid"),Map.entry("player","sim_adventurer"));
    static final Set<String> immune=Set.of("iron_golem","vex","creeper","slime","blaze","guardian","elder_guardian","stray","skeleton","skeleton_horse","wither_skeleton","magma_cube","ghast","shulker","snow_golem");
    static String key(LivingEntity e){return ForgeRegistries.ENTITY_TYPES.getKey(e.getType()).getPath();}
    static Parasite spawn(ServerLevel s,String id,Vec3 at){
        if(!SRP.mobs.containsKey(id)||!s.hasChunkAt(BlockPos.containing(at)))return null;
        Parasite p=SRP.mobs.get(id).get().create(s);
        if(p==null)return null;
        p.moveTo(at.x,at.y,at.z,s.random.nextFloat()*360,0);
        return s.addFreshEntity(p)?p:null;
    }
    static boolean room(ServerLevel s,BlockPos at,int limit){
        return room(s,at,limit,16);
    }
    static boolean room(ServerLevel s,BlockPos at,int limit,int r){
        return s.getEntitiesOfClass(Parasite.class,new AABB(at).inflate(r)).size()<limit;
    }
    static void infect(LivingEntity e,int time,LivingEntity source){
        if(!Settings.INFECTION.get()||Parasite.kin(e)||e.isDeadOrDying()||immune.contains(key(e))||e.hasEffect(SRP.effect("coth"))||e.hasEffect(SRP.effect("repel"))&&e.getRandom().nextFloat()<.7)return;
        e.addEffect(new MobEffectInstance(SRP.effect("coth"),time,0,false,false,true),source);
    }
    static Parasite assimilate(ServerLevel s,LivingEntity v,boolean alive){
        if(Parasite.kin(v)||v.isRemoved()||alive&&v instanceof Player)return null;
        String id=victims.get(key(v));
        if(id==null)return null;
        if(Progress.get(s).phase>=6&&SRP.mobs.containsKey(id.replace("sim_","fer_")))id=id.replace("sim_","fer_");
        Parasite p=spawn(s,id,v.position());
        if(p!=null){
            p.setCustomName(v instanceof Player?v.getName():v.getCustomName());
            if(alive)v.discard();
            p.finalizeSpawn(s,s.getCurrentDifficultyAt(p.blockPosition()),MobSpawnType.CONVERSION,null,null);
            s.sendParticles(ParticleTypes.CRIMSON_SPORE,p.getX(),p.getY()+.7,p.getZ(),26,.45,.4,.45,.08);
        }
        return p;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void died(LivingDeathEvent e){
        LivingEntity victim=e.getEntity();
        if(!(victim.level() instanceof ServerLevel s))return;
        Progress d=Progress.get(s);
        if(victim instanceof Tendril)return;
        if(victim instanceof Parasite p){
            int loss=switch(p.info.family()){
                case "infected","ancient"->1;case "feral"->5;case "primitive"->10;case "adapted"->200;
                case "pure","deterrent"->1000;case "preeminent"->30000;
                case "nexus"->new int[]{0,3,15,150,20000}[p.stage()];default->0;};
            if(loss>0&&!p.hasEffect(SRP.effect("debar")))d.change(s,-loss,false);
            p.siege.release(s);Scent.death(s,p);
            if(p.info.family().equals("infected")&&!p.id.equals("sim_dragone")&&SRP.mobs.containsKey(p.id+"head")&&s.random.nextBoolean())spawn(s,p.id+"head",p.position());
            if(Settings.REINFORCEMENTS.get()&&s.random.nextFloat()<d.current().reinforce()&&room(s,p.blockPosition(),18)&&s.getEntitiesOfClass(Parasite.class,p.getBoundingBox().inflate(18),v->v.info.family().equals("nexus")).isEmpty())spawn(s,"beckon_si",p.position());
            return;
        }
        if(e.getSource().getEntity() instanceof Parasite p){
            p.kills++;var pivot=p.getEffect(SRP.effect("pivot"));
            d.change(s,pivot==null||p.id.equals("rupter")?1:2*(1+pivot.getAmplifier()),false);
            if(Settings.INFECTION.get()&&!immune.contains(key(victim))&&(p.id.equals("rupter")||victim.hasEffect(SRP.effect("coth"))&&(victim instanceof Player||s.random.nextFloat()<.3)))
                assimilate(s,victim,false);
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION,80,0,false,false));
        }
    }
    @SubscribeEvent public static void loot(LivingDropsEvent e){
        if(!(e.getEntity() instanceof Player)&&e.getEntity().hasEffect(SRP.effect("coth"))&&e.getEntity().level() instanceof ServerLevel s&&Progress.get(s).phase>=3)e.getDrops().clear();
    }
    // SRP has a separate spawn pass so vanilla monster saturation cannot stall an outbreak.
    @SubscribeEvent public static void started(net.minecraftforge.event.server.ServerStartedEvent event){
        EvolutionLocks.initialize(event.getServer());
    }
    static boolean naturalAllowed(ServerLevel level,String id){
        return Settings.NATURAL.get()&&Progress.get(level).phase>=0&&!EvolutionLocks.get(level).locked(id);
    }
    static List<Catalog.Spawn> spawnTable(ServerLevel level){
        var progress=Progress.get(level);
        if(progress.phase<0||!Settings.NATURAL.get())return List.of();
        return EvolutionLocks.get(level).spawns(progress.current());
    }
    @SubscribeEvent public static void customSpawn(TickEvent.LevelTickEvent event){
        if(event.phase!=TickEvent.Phase.END||!(event.level instanceof ServerLevel s)
           ||s.getGameTime()%100!=0||!Settings.CUSTOM.get()||!Settings.NATURAL.get()||!s.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
           ||s.getDifficulty()==net.minecraft.world.Difficulty.PEACEFUL||s.players().isEmpty())return;
        var d=Progress.get(s);
        var table=spawnTable(s);
        int weight=table.stream().mapToInt(Catalog.Spawn::weight).sum();
        if(weight<=0)return;
        for(var player:s.players()){
            if(player.isSpectator()||!room(s,player.blockPosition(),Settings.CAP.get()+5*(s.players().size()-1),128))continue;
            int value=s.random.nextInt(weight);
            var entry=table.get(0);
            for(var candidate:table)if((value-=candidate.weight())<0){entry=candidate;break;}
            int remaining=Settings.CAP.get()+5*(s.players().size()-1)-s.getEntitiesOfClass(Parasite.class,new AABB(player.blockPosition()).inflate(128)).size();
            int size=Math.min(remaining,s.random.nextIntBetweenInclusive(entry.min(),entry.max()));
            var type=SRP.mobs.get(entry.id()).get();
            for(int attempt=0;attempt<16;attempt++){
                double angle=s.random.nextDouble()*2*Math.PI;int dist=26+s.random.nextInt(64);
                BlockPos sample=player.blockPosition().offset((int)(Math.cos(angle)*dist),0,(int)(Math.sin(angle)*dist));
                if(!s.hasChunkAt(sample)||!s.getWorldBorder().isWithinBounds(sample))continue;
                var center=s.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,sample);
                if(Math.abs(center.getY()-player.getY())>36){
                    center=sample.above(4);
                    for(int dy=0;dy<10&&!s.getBlockState(center.below()).isSolid();dy++)center=center.below();
                }
                if(d.phase<8&&s.getMaxLocalRawBrightness(center)>7)continue;
                int count=0;
                for(int n=0;n<size*2&&count<size;n++){
                    var pos=center.offset(s.random.nextInt(9)-4,0,s.random.nextInt(9)-4);
                    if(!s.hasChunkAt(pos)||!s.getWorldBorder().isWithinBounds(pos)||s.getSharedSpawnPos().distSqr(pos)<576
                       ||s.hasNearbyAlivePlayer(pos.getX()+.5,pos.getY(),pos.getZ()+.5,24)
                       ||!s.getBlockState(pos.below()).isValidSpawn(s,pos.below(),type)
                       ||!SpawnPlacements.checkSpawnRules(type,s,MobSpawnType.NATURAL,pos,s.random))continue;
                    Parasite m=type.create(s);m.moveTo(pos,s.random.nextFloat()*360,0);
                    if(!s.noCollision(m)||!m.checkSpawnObstruction(s))continue;
                    ForgeEventFactory.onFinalizeSpawn(m,s,s.getCurrentDifficultyAt(pos),MobSpawnType.NATURAL,null,null);
                    if(!m.isSpawnCancelled()&&s.addFreshEntity(m))count++;
                }
                if(count>0)break;
            }
        }
    }
    @SubscribeEvent public static void spawning(LevelEvent.PotentialSpawns e){
        if(e.getMobCategory()!=MobCategory.MONSTER||!(e.getLevel() instanceof ServerLevel s))return;
        if(Settings.CUSTOM.get())return;
        for(var v:spawnTable(s))e.addSpawnerData(new SpawnerData(SRP.mobs.get(v.id()).get(),v.weight(),v.min(),v.max()));
    }
    @SubscribeEvent public static void finalizeSpawn(MobSpawnEvent.FinalizeSpawn e){
        if(e.getSpawnType()!=MobSpawnType.NATURAL)return;
        if(e.getEntity() instanceof Parasite m){
            ServerLevel s=e.getLevel().getLevel();
            if(!naturalAllowed(s,m.id)||!Ecology.room(s,m.blockPosition(),Settings.CAP.get()+Math.max(0,s.players().size()-1)*5,128)){
                e.setSpawnCancelled(true);return;
            }

            return;
        }
        var d=Progress.get(e.getLevel().getLevel());
        if(d.phase>=10&&Settings.EVOLUTION.get()){e.setSpawnCancelled(true);return;}
        if(d.phase>=6&&e.getEntity().getRandom().nextDouble()<d.current().coth())infect(e.getEntity(),3600,null);
    }
    @SubscribeEvent public static void crop(BlockEvent.CropGrowEvent.Pre e){
        if(e.getLevel() instanceof ServerLevel s&&s.random.nextDouble()<Progress.get(s).current().crop())e.setResult(Event.Result.DENY);
    }
    @SubscribeEvent public static void fishing(net.minecraftforge.event.entity.player.ItemFishedEvent e){
        if(e.getEntity().level() instanceof ServerLevel s&&Progress.get(s).phase>=4)e.setCanceled(true);
    }
    @SubscribeEvent public static void strike(net.minecraftforge.event.entity.EntityStruckByLightningEvent e){
        if(e.getEntity() instanceof Parasite m)m.bonusKills=1000000;
    }
    @SubscribeEvent public static void sleep(PlayerSleepInBedEvent e){
        if(e.getEntity().level() instanceof ServerLevel s&&Progress.get(s).phase>=6)e.setResult(Player.BedSleepingProblem.NOT_SAFE);
    }
    @SubscribeEvent public static void skip(SleepFinishedTimeEvent e){
        if(e.getLevel() instanceof ServerLevel s){Progress d=Progress.get(s);d.change(s,d.current().sleep(),false);}
    }
    @SubscribeEvent public static void arrow(net.minecraftforge.event.entity.EntityJoinLevelEvent event){
        if(event.getLevel().isClientSide||!(event.getEntity() instanceof net.minecraft.world.entity.projectile.AbstractArrow a))return;
        var tag=a.getPersistentData();
        if(!tag.contains("SRPDraw"))return;
        int bonus=tag.getInt("SRPDraw");tag.remove("SRPDraw");
        a.setBaseDamage(a.getBaseDamage()*bonus+1);
        a.setDeltaMovement(a.getDeltaMovement().scale(4.4/3.0));
    }
    @SubscribeEvent public static void heal(LivingHealEvent e){
        var v=e.getEntity();if(!(v.level() instanceof ServerLevel s))return;
        if(s.getBiome(v.blockPosition()).is(Nodes.PARASITE)){
            if(Parasite.kin(v)||v.getType()==EntityType.IRON_GOLEM)return;
            e.setAmount(e.getAmount()*.5f);
        }
        if(Settings.EVOLUTION.get()&&Progress.get(s).phase>=9)e.setAmount(e.getAmount()*.5f);
    }
    @SubscribeEvent public static void prevent(net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteract e){
        if(!(e.getTarget() instanceof LivingEntity target)||!(e.getLevel() instanceof ServerLevel s)||!Settings.INFECTION.get())return;
        var item=e.getItemStack();boolean apple=item.is(net.minecraft.world.item.Items.GOLDEN_APPLE);
        if(!apple&&!item.is(net.minecraft.world.item.Items.GOLDEN_CARROT))return;
        if(!e.getEntity().isCreative())item.shrink(1);
        if(e.getEntity().isCreative()||s.random.nextFloat()<(apple?.1f:.03f)){
            target.addEffect(new MobEffectInstance(SRP.effect("repel"),apple?6000:3000));
            s.sendParticles(ParticleTypes.HAPPY_VILLAGER,target.getX(),target.getY()+.5,target.getZ(),10,.4,.4,.4,.02);
        }
        e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);e.setCanceled(true);
    }
    @SubscribeEvent public static void damage(LivingHurtEvent e){
        var v=e.getEntity();
        var viral=v.getEffect(SRP.effect("viral"));
        if(viral!=null)e.setAmount(e.getAmount()*(1+.5f*(viral.getAmplifier()+1)));
        if(e.getSource().getEntity() instanceof LivingEntity a){
            if(a instanceof Parasite m&&m.combat.hidden&&e.getSource().getDirectEntity()==m)e.setAmount(e.getAmount()*2);
        }
        var fear=v.getEffect(SRP.effect("fear"));
        if(fear!=null&&(!v.onGround()||e.getSource().is(net.minecraft.tags.DamageTypeTags.IS_FALL))){
            e.setAmount(e.getAmount()*1.5f*(fear.getAmplifier()+1));
        }
        if(v instanceof Player p)Equipment.protect(p,e);
    }
    static void summon(ServerLevel s,Parasite p){
        var table=Catalog.summons.get(p.id);if(table==null)return;
        int start=s.random.nextInt(table.length);
        for(int i=0;i<table.length;i++){
            String[] t=table[(i+start)%table.length].split(";");
            if(t.length<3||!SRP.mobs.containsKey(t[0])||s.random.nextFloat()>Float.parseFloat(t[1]))continue;
            for(int tries=0;tries<6;tries++){
                var pos=p.blockPosition().offset(s.random.nextInt(9)-4,2,s.random.nextInt(9)-4);
                if(!s.hasChunkAt(pos))continue;
                if(p.id.equals("overseer"))pos=p.blockPosition().below();
                else for(int j=0;j<5&&s.isEmptyBlock(pos.below());j++)pos=pos.below();
                if(!s.isEmptyBlock(pos)||!p.id.equals("overseer")&&s.isEmptyBlock(pos.below()))continue;
                var spawned=spawn(s,t[0],Vec3.atBottomCenterOf(pos));
                if(spawned!=null){spawned.summoner=p.getUUID();spawned.setTarget(p.getTarget());return;}
            }
        }
    }
    static void nexus(ServerLevel s,Parasite p){
        int stage=p.stage();var d=Progress.get(s);
        if(p.id.equals("beckon_siv")&&p.lived>=1200&&p.lived%200==0)Nodes.seed(s,p);
        if(p.lived%new int[]{0,60,55,50,50}[stage]==0&&s.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)){
            int range=stage>=3?32:stage*8;
            for(int i=0;i<stage*2;i++){
                var b=p.blockPosition().offset(s.random.nextInt(2*range+1)-range,2,s.random.nextInt(2*range+1)-range);
                if(!s.hasChunkAt(b))continue;
                for(int h=0;h<7;h++,b=b.below())if(InfectedBlock.infest(s,b)){d.change(s,50,false);break;}
            }
        }
        if(p.lived%(20*new int[]{0,10,12,14,8}[stage])==0&&room(s,p.blockPosition(),Settings.CAP.get())
                &&s.getEntitiesOfClass(Parasite.class,p.getBoundingBox().inflate(48),minion->p.getUUID().equals(minion.summoner)).size()<new int[]{0,4,9,12,12}[stage]){
            if(p.id.startsWith("dispatcher")){
                var servant=spawn(s,stage>=3?"worker":"dispatcherten",p.position().add(1.5,0,0));
                if(servant!=null)servant.summoner=p.getUUID();
            }
            else summon(s,p);
        }
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent e){
        var root=literal("srpevolution").executes(c->report(c.getSource(),null,0));
        root.then(literal("getphase").executes(c->report(c.getSource(),null,0)));
        root.then(literal("getpoints").executes(c->report(c.getSource(),null,0)));
        for(String op:List.of("setphase","setpoints","addpoints"))
            root.then(literal(op).requires(s->s.hasPermission(2)).then(argument("value",op.equals("setphase")?integer(-2,10):integer())
                .executes(c->report(c.getSource(),op,getInteger(c,"value")))));
        for(String op:List.of("evolutionlock_getlist","evolutionlock_reset"))
            root.then(literal(op).requires(s->s.hasPermission(2)).executes(c->{
                var locks=EvolutionLocks.get(c.getSource().getLevel());
                if(op.equals("evolutionlock_reset"))locks.reset();
                c.getSource().sendSuccess(locks::report,false);return 1;
            }));
        root.then(literal("repair_start").requires(s->s.hasPermission(2)).executes(c->{
            var level=c.getSource().getLevel();
            if(!Progress.get(level).repairStart(level)){
                c.getSource().sendFailure(Component.translatable("srp.no_repair"));return 0;
            }
            return report(c.getSource(),null,0);
        }));
        for(String key:List.of("toggle_evolutionloss","toggle_evolutiongaining")){
            root.then(literal(key).requires(src->src.hasPermission(2)).executes(c->{
                var d=Progress.get(c.getSource().getLevel());boolean stop;
                if(key.endsWith("loss"))stop=d.preventLoss=!d.preventLoss;else stop=d.preventGain=!d.preventGain;
                d.setDirty();c.getSource().sendSuccess(()->Component.literal(key+" = "+!stop),false);return 1;}));
        }
        root.then(literal("setcooldown").requires(src->src.hasPermission(2)).then(argument("seconds",integer(0)).executes(c->{
            var s=c.getSource().getLevel();var d=Progress.get(s);
            d.cooldown=s.getGameTime()+getInteger(c,"seconds")*20L;d.setDirty();return report(c.getSource(),null,0);})));
        e.getDispatcher().register(root);
        e.getDispatcher().register(literal("srpnodes").requires(src->src.hasPermission(2))
          .then(literal("viewall").executes(c->{
              var s=c.getSource().getLevel();var d=Nodes.get(s);
              if(d.hearts.isEmpty())c.getSource().sendSuccess(()->Component.translatable("srp.none"),false);
              for(var h:d.hearts)c.getSource().sendSuccess(()->d.report(s,h.pos),false);
              return d.hearts.size();}))
          .then(literal("setnode").executes(c->{
              var s=c.getSource().getLevel();var pos=BlockPos.containing(c.getSource().getPosition()).above(2);
              return s.isEmptyBlock(pos)&&s.setBlockAndUpdate(pos,SRP.block("biomeheart").defaultBlockState())?1:0;}))
          .then(literal("removenode").executes(c->{
              var s=c.getSource().getLevel();var h=Nodes.get(s).nearest(BlockPos.containing(c.getSource().getPosition()));
              return h!=null&&s.hasChunkAt(h.pos)&&h.exists(s)&&s.removeBlock(h.pos,false)?1:0;})));
    }
    static int report(net.minecraft.commands.CommandSourceStack source,String op,int value){
        ServerLevel s=source.getLevel();var d=Progress.get(s);
        if("setphase".equals(op))d.setPhase(s,value);
        if(d.phase==-2&&("setpoints".equals(op)||"addpoints".equals(op))){
            source.sendFailure(Component.translatable("srp.disabled"));return 0;
        }
        if("setpoints".equals(op))d.setPoints(s,value);
        if("addpoints".equals(op))d.change(s,value,true);
        source.sendSuccess(()->d.info(s),false);return 1;
    }
}
