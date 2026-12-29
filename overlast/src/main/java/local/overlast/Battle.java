package local.overlast;

import local.srp.SrpApi;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.registries.ForgeRegistries;
import static local.overlast.OverLast.*;

// One battle per save. Advance the transmission only while its beacon and defence zone are occupied and intact.
public final class Battle {
    static final int[] ends={0,1442,2882,4322,4802};
    static final String[] intro={"","vigilante warden haunter bogle wraith bomber_heavy monarch",
        "beckon_siv anc_dreadnaut anc_overlord dispatcher_siv","ada_summoner ada_yelloweye","sim_enderman crux host"};
    static final String[] extra={"","bomber_light grunt ada_arachnida carrier_flying carrier_heavy haunter bogle wraith bomber_heavy monarch",
        "beckon_siv anc_dreadnaut anc_overlord dispatcher_siv","ada_arachnida ada_bolster ada_reeker ada_manducater ada_longarms",
        "sim_dragone sim_bear sim_adventurer sim_bigspider rupter"};
    static final String[] more={"","ada_arachnida ada_yelloweye kyphosis sentry bomber_light",
        "ada_arachnida ada_yelloweye kyphosis sentry bomber_light","kyphosis sentry bomber_light sim_bigspider sim_enderman",
        "sim_bigspider sim_enderman sim_dragone"};
    static final String[][] reinforcements={{},
        {"overseer","vigilante","warden","bomber_light","marauder","grunt"},
        {"ada_longarms","ada_arachnida","ada_bolster","ada_yelloweye","ada_manducater","ada_reeker"},
        {"ada_arachnida","ada_bolster","ada_summoner","ada_yelloweye","ada_reeker","ada_manducater","ada_longarms"},
        {"rupter","sim_bigspider","sim_enderman","sim_bear","host","sim_adventurer"}};
    static final String[] names={"start","rankOne","rankTwo","rankThree","rankFour","end","bad"};
    static final int[][] cues={
        {5,17,29,49,89,129,161,181,201,221,261},
        {40,80,120,160,240},{5,21,41,101,181,261,341,401,481,561,641,721,801,881,921,1390},
        {21,61,101},{21,61,101,440},
        {21,61,101,141,181,221,261,301,341,381,425,465,501,541,561,573,593,613,633,653,673,693,743},
        {41,61,81,101,121,181,201,221,245,265,283}
    };
    static final Set<Block> metals=Set.of(Blocks.IRON_BLOCK,Blocks.GOLD_BLOCK,Blocks.EMERALD_BLOCK,Blocks.DIAMOND_BLOCK);
    static final String PREFIX="message.finalBattle.";
    static void say(ServerLevel l,String key,Object... args){CalendarData.broadcast(l,Component.translatable(PREFIX+key,args));}
    static boolean floor(Block b){return b==Blocks.OBSIDIAN||b==Blocks.COBBLESTONE||metals.contains(b)||b==block("final_specimen");}
    static boolean core(ServerLevel l,BlockPos p){
        for(var pos:BlockPos.betweenClosed(p.offset(-3,-3,-3),p.offset(3,3,3)))
            if(l.getBlockState(pos).is(block("final_specimen")))return true;
        return false;
    }
    static boolean valid(ServerLevel l,BlockPos p,CalendarData data,boolean starting){
        if(!l.hasChunksAt(p.offset(-5,-3,-5),p.offset(5,6,5))||!l.getBlockState(p).is(Blocks.BEACON)||!core(l,p))return false;
        int adjustment=0;
        for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++){
            var here=p.offset(x,0,z);
            if(!l.canSeeSky(here.above()))return false;
            var base=l.getBlockState(here.below()).getBlock();
            if(Math.abs(x)<=1&&Math.abs(z)<=1&&!metals.contains(base))return false;
            var under=l.getBlockState(here.below(2));
            if(starting){
                if(under.hasBlockEntity()||under.getDestroySpeed(l,here.below(2))<0)return false;
            }else if(!floor(under.getBlock()))return false;
            for(int y=-1;y<=6;y++){
                var s=l.getBlockState(here.above(y));var b=s.getBlock();
                if(b==block("specimen_cell"))adjustment--;
                else if(b==block("specimen_infect"))adjustment++;
                else if(!(s.isAir()||metals.contains(b)||b==Blocks.BEACON||b==Blocks.GLASS||b==block("final_specimen")||
                    b==block("specimen_farm")||y==-1&&floor(b)))return false;
            }
        }
        data.difficulty=adjustment;return true;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void place(BlockEvent.EntityPlaceEvent e){
        if(!(e.getLevel() instanceof ServerLevel l)||!e.getPlacedBlock().is(Blocks.BEACON)||!(e.getEntity() instanceof ServerPlayer p))return;
        if(!Config.dimension.get().equals(l.dimension().location().toString()))return;
        var pos=e.getPos().immutable();
        if(!core(l,pos))return;
        var d=CalendarData.get(l);
        if(d.state==3)return;
        if(d.state==4){p.sendSystemMessage(Component.translatable(PREFIX+"prepare3"));return;}
        if(!valid(l,pos,d,true)){p.sendSystemMessage(Component.translatable(PREFIX+"prepare1"));return;}
        start(l,d,pos);
    }
    static void start(ServerLevel l,CalendarData d,BlockPos pos){
        d.set(2,3);d.origin=pos.immutable();d.battleLevel=l.dimension().location().toString();
        d.timer=0;d.wave=0;d.score=100;d.elapsed=0;d.text=1;d.disrupted=false;d.won=false;
        for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++){
            var at=pos.offset(x,-2,z);var b=l.getBlockState(at).getBlock();
            if(metals.contains(b)||b==block("final_specimen"))continue;
            var fill=(Math.abs(x)==5||Math.abs(z)==5)?Blocks.OBSIDIAN:Blocks.COBBLESTONE;
            l.setBlockAndUpdate(at,fill.defaultBlockState());
        }
        say(l,"prepare0");
    }
    static int humans(ServerLevel l){return (int)l.players().stream().filter(p->!p.isSpectator()&&!p.isCreative()).count();}
    static int modifier(ServerLevel l,CalendarData d){return d.difficulty+(l.getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)?2:0);}
    static boolean ready(ServerLevel l,CalendarData d){
        var players=l.getEntitiesOfClass(ServerPlayer.class,new AABB(d.origin).inflate(5,2,5),p->p.isAlive()&&!p.isSpectator());
        if(players.isEmpty()||!valid(l,d.origin,d,false))return false;
        for(var p:players)give(p,"parasites_purify",100,0);
        return true;
    }
    static Mob spawn(ServerLevel l,BlockPos center,String id,ServerPlayer target,int min,int max){
        for(int attempt=0;attempt<6;attempt++){
            double angle=l.random.nextDouble()*Math.PI*2,r=min+l.random.nextInt(max-min+1);
            var p=center.offset((int)Math.round(r*Math.cos(angle)),0,(int)Math.round(r*Math.sin(angle)));
            if(!l.hasChunkAt(p)||!l.getWorldBorder().isWithinBounds(p))continue;
            var at=l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,p);
            if(at.getY()<=l.getMinBuildHeight()||at.getY()>=l.getMaxBuildHeight()-8||Math.abs(at.getY()-center.getY())>14)at=p.above(2);
            if(id.equals("anc_dreadnaut")||id.equals("sim_dragone"))at=at.above(10);
            var mob=Srp.spawn(l,id,at,target);if(mob!=null)return mob;
        }
        return null;
    }
    static void group(ServerLevel l,CalendarData d,String list,int count){
        var pool=list.split(" ");int existing=l.getEntitiesOfClass(Mob.class,new AABB(d.origin).inflate(64),Srp::parasite).size();
        var players=l.players().stream().filter(p->p.isAlive()&&!p.isSpectator()).toList();
        if(players.isEmpty())return;
        for(int i=0;i<count&&existing<96;i++){
            var target=players.get(l.random.nextInt(players.size()));
            var mob=spawn(l,d.origin,pool[i%pool.length],target,9,24);
            if(mob!=null){
                mob.addTag("overlast.wave");existing++;
                String id=Srp.id(mob);
                Survival.buff(mob,MobEffects.MOVEMENT_SPEED,10000,id.equals("sim_bear")?3:id.equals("rupter")?2:1);
                if(id.startsWith("sim_")||id.equals("rupter")||id.equals("crux")||id.equals("host")){
                    Survival.buff(mob,MobEffects.DAMAGE_RESISTANCE,10000,2);
                    if(!id.equals("sim_dragone"))Survival.buff(mob,MobEffects.DAMAGE_BOOST,10000,id.equals("sim_enderman")?5:id.equals("host")?1:2);
                }
            }
        }
    }
    static void enter(ServerLevel l,CalendarData d,int wave){
        d.wave=wave;d.text=1;d.setDirty();
        if(wave>=1&&wave<=4){
            say(l,"initWave"+wave);
            group(l,d,intro[wave],intro[wave].split(" ").length);
            int count=humans(l)+modifier(l,d);
            group(l,d,extra[wave],Math.max(0,count)*(wave==1?4:1));
        }
        if(wave==5){Srp.finish(l);d.won=true;}
    }
    @SubscribeEvent public static void natural(MobSpawnEvent.FinalizeSpawn e){
        if(e.getSpawnType()!=MobSpawnType.NATURAL||!Srp.parasite(e.getEntity()))return;
        var l=e.getLevel().getLevel();var d=CalendarData.get(l);
        if(d.won&&d.battleLevel.equals(l.dimension().location().toString()))e.setSpawnCancelled(true);
    }
    static void strike(ServerLevel l,CalendarData d){
        for(Mob mob:l.getEntitiesOfClass(Mob.class,new AABB(d.origin).inflate(64),m->m.getTags().contains("overlast.wave"))){
            var bolt=EntityType.LIGHTNING_BOLT.create(l);
            if(bolt!=null){bolt.moveTo(mob.position());bolt.setVisualOnly(true);l.addFreshEntity(bolt);}
            mob.setHealth(mob.getHealth()-50);
        }
        for(var p:l.players())if(Config.sanity.get()&&Survival.stats(p).getFloat("sanity")<=35)
            p.sendSystemMessage(Component.translatable(PREFIX+"report6"));
    }
    static void death(ServerPlayer p){
        var d=CalendarData.get(p.serverLevel());
        if(d.state!=3||d.wave>=5||!d.battleLevel.equals(p.level().dimension().location().toString()))return;
        d.score-=3;d.setDirty();say(p.serverLevel(),"death"+p.getRandom().nextInt(10));
    }
    static void dialogue(ServerLevel l,CalendarData d){
        int t=d.text,w=d.wave;int line=Arrays.binarySearch(cues[w],t);
        if(line>=0){
            if(w==0&&line==3)say(l,"start3",d.origin.getX(),d.origin.getY(),d.origin.getZ());
            else if(w!=5||line!=12)say(l,names[w]+line);
        }
        if(w==0){
            if(t==241)say(l,"report1");
            if(t==251)say(l,"report2",humans(l)/4,modifier(l,d),humans(l)/4+modifier(l,d));
            if(line>=4||t==241||t==251)for(var p:l.players()){
                Survival.add(p,"sanity",line==10?20:10);Survival.add(p,"courage",line==10?20:10);
            }
            if(t>=271){d.timer=1;enter(l,d,1);}
        }
        if(w==1&&t==200){
            // Keep the event near the beacon. Never generate or load distant chunks.
            var heart=ForgeRegistries.BLOCKS.getValue(Srp.key("biomeheart"));
            for(int i=0;i<12;i++){
                var sample=d.origin.offset(l.random.nextInt(61)-30,0,l.random.nextInt(61)-30);
                if(!l.hasChunkAt(sample)||sample.distSqr(d.origin)<18*18)continue;
                var at=l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,sample);
                if(l.isEmptyBlock(at)&&l.getBlockState(at.below()).isSolid()&&l.setBlockAndUpdate(at,heart.defaultBlockState()))break;
            }
        }
        if(w==2&&t==1410||w==4&&t==460)strike(l,d);
        if(w==5&&t==501||w==6&&t==141)for(int i=0;i<6;i++)say(l,"end12-"+i);
        if(w==5&&t==713)say(l,"report3");
        if(w==5&&t==723)say(l,"report4",d.score);
        if(w==5&&t==733)say(l,"report7");
        if(w==5&&t>=743||w==6&&t>=283){
            if(w==5)for(var p:l.players())for(String row:Config.rewards.get()){
                var kv=row.split(";");var item=ForgeRegistries.ITEMS.getValue(ResourceLocation.parse(kv[0]));
                if(item!=null&&item!=Items.AIR)Specimens.give(p,new ItemStack(item,Integer.parseInt(kv[1])));
            }
            d.state=4;d.wave=0;d.timer=0;d.text=0;d.setDirty();
        }
    }
    static void tick(ServerLevel l,CalendarData d){
        d.elapsed++;
        if(d.elapsed%5!=0)return;
        d.setDirty();
        if(d.score<0&&d.wave<5){enter(l,d,6);return;}
        if(d.wave==0||d.wave>=5){d.text++;dialogue(l,d);return;}
        if(d.wave==3&&d.elapsed%40==0)for(var p:l.players())give(p,"evil",100,0);
        boolean ok=ready(l,d);
        if(d.disrupted==ok){say(l,ok?"repaired":"disrupted");d.disrupted=!ok;}
        if(!ok){if(d.elapsed%1200==0)d.score-=2;return;}
        if(d.elapsed%1200==0){
            int n=humans(l);var pool=reinforcements[d.wave];
            group(l,d,more[d.wave],n);
            group(l,d,pool[l.random.nextInt(pool.length)],Math.max(0,n/4+modifier(l,d)));
        }
        if(d.elapsed%3000==0&&(d.wave==2||d.wave==3))group(l,d,l.random.nextBoolean()?"anc_dreadnaut":"anc_overlord",1);
        cleanse(l,d);
        d.text++;dialogue(l,d);
        if(++d.timer>=ends[d.wave])enter(l,d,d.wave+1);
    }
    private static void deduct(ServerLevel level,int points){
        SrpApi.purifyPoints(level,(int)(points*Config.evolution.get()));
    }
    static void cleanse(ServerLevel l,CalendarData d){
        int t=d.timer;if(t<1442)return;
        int phase=Srp.phase(l);
        // Each high-phase payment can lower the phase before the next one.
        if(t<=2162){
            if(phase>=8)deduct(l,5000000);
            if(Srp.phase(l)>=9)deduct(l,8000000);
            if(Srp.phase(l)==10)deduct(l,10000000);
        }else if(t<=2882){if(phase>=7)deduct(l,1500000);}
        else if(t<=3602){if(phase>=6)deduct(l,120000);}
        else if(t<=4322){if(phase>=5)deduct(l,60000);}
        else if(t<=4562){if(phase>=4)deduct(l,6000);}
        else if(phase>=3){
            deduct(l,600);
            if(phase>=4)deduct(l,6000);
        }
        if(t>=4322&&t<=4482&&(t-4322)%20==0){
            int[][] offsets={{0,0},{1,0},{-1,0},{0,1},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1}};
            var offset=offsets[(t-4322)/20];Device.jobs(l).enqueue(d.origin.offset(32*offset[0],0,32*offset[1]));
        }
    }
}
