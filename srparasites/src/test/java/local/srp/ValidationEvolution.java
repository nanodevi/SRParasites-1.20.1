package local.srp;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.level.SleepFinishedTimeEvent;

import static local.srp.Validation.check;

final class ValidationEvolution {
    static final int[] THRESHOLDS={0,400,800,1800,20000,200000,5000000,25000000,500000000,1000000000,1800000000};
    static final int[] SPAWNS={1,2,14,19,27,24,30,24,24,29,24};

    static void checkDimensions(ServerLevel world,boolean reload) {
        var nether=world.getServer().getLevel(Level.NETHER);
        var end=world.getServer().getLevel(Level.END);
        var n=Progress.get(nether);
        var e=Progress.get(end);
        var d=Progress.get(world);
        var locks=EvolutionLocks.get(world);
        Validation.note("Dimension starts: nether="+n.phase+"/"+n.points+" end="+e.phase+"/"+e.points);
        if(!reload) {
            check(d.phase==0&&d.points==0&&n.phase==-1&&n.points==-50&&e.phase==-1&&e.points==-100,"negative dimension starts");
            check(locks.locked("sim_dragone")&&locks.locked("pri_vermin")&&locks.locked("draconite"),"new world starts with the three original locks");
        }else{
            check(n.phase==-1&&n.points==-49&&e.phase==-1&&e.points==0,"signed debt and dormant zero survive restart");
            check(!locks.locked("sim_dragone")&&!locks.locked("pri_vermin")&&locks.locked("draconite"),"global unlocks survive rollback and restart");
            n.change(nether,49,false);
            check(n.phase==-1&&n.points==0&&e.phase==-1&&e.points==0,"zero remains dormant");
            n.change(nether,1,false);
            e.change(end,1,false);
            check(n.phase==0&&n.points==1&&e.phase==0&&e.points==1,"positive points activate both dimensions");
        }
        check(EvolutionRules.validStart("*;-1;-100")&&EvolutionRules.validStart("demo:off;-2;0")&&
            !EvolutionRules.validStart("minecraft:the_end;-1;100")&&!EvolutionRules.validStart("demo:bad;3;400")&&
            !EvolutionRules.validStart("demo:bad;11;0")&&!EvolutionRules.validStart("bad;0;0")&&
            !EvolutionRules.validLock("bad;;64")&&"sim_dragone".equals(EvolutionRules.mobName("64"))&&
            "pri_vermin".equals(EvolutionRules.mobName("92"))&&"draconite".equals(EvolutionRules.mobName("309"))&&
            EvolutionRules.mobName("another:rupter")==null,"validated dimension rules and original lock IDs 64, 92, 309");
        try{
            Settings.STARTS.set(List.of("*;-1;-300","minecraft:the_nether;-2;0"));
            check(EvolutionRules.start(nether).equals(new EvolutionRules.Start(-2,0))&&
                EvolutionRules.start(end).equals(new EvolutionRules.Start(-1,-300)),"exact rule precedes fallback without rewriting saved progress");
        }finally{Settings.STARTS.set(EvolutionRules.STARTS);}
        legacy(nether);
        boundaries(world);
        limits(world,nether);
        species(world,nether,end);
        n.setPhase(nether,-1);
        e.setPhase(end,-1);
        n.change(nether,1,false);
        e.change(end,99,false);
        check(n.phase==-1&&n.points==-49&&e.phase==-1&&e.points==-1,"negative progress survives ordinary gains");
        e.change(end,1,false);
        check(e.phase==-1&&e.points==0&&Ecology.spawnTable(end).isEmpty(),"end reaches zero without spawning");
        d.setPhase(world,0);
    }
    static void legacy(ServerLevel nether){
        var old=new CompoundTag();
        old.putInt("Phase",-1);old.putInt("Points",50);
        old.putLong("NextGain",123456L);old.putBoolean("PreventLoss",true);
        var data=Progress.load(old);
        check(data.phase==-1&&data.points==50&&data.save(new CompoundTag()).getBoolean("LegacyPositive"),
            "legacy positive start retained until explicit repair");
        data=Progress.load(data.save(new CompoundTag()));
        check(data.repairStart(nether)&&data.points==-50&&data.cooldown==123456L&&data.preventLoss,
            "explicit legacy repair preserves cooldown and switches");
        var tag=data.save(new CompoundTag());
        var backup=tag.getCompound("BeforeStartRepair");
        check(backup.getInt("Points")==50&&backup.getLong("NextGain")==123456L&&backup.getBoolean("PreventLoss")&&
            !Progress.load(tag).repairStart(nether),"repair records previous values once and survives reload");
        old.putInt("Phase",3);old.putInt("Points",2345);
        var active=Progress.load(old);
        check(!active.repairStart(nether)&&active.points==2345&&active.phase==3,"active old save cannot be reset by start repair");
    }
    static void boundaries(ServerLevel level){
        for(int phase=1;phase<=10;phase++){
            int at=THRESHOLDS[phase];
            if(SrpApi.threshold(phase)!=at)throw new AssertionError("phase table "+phase);
            for(int direction:new int[]{1,-1}){
                var d=new Progress();
                d.phase=direction==1?phase-1:phase;
                d.points=at-2*direction;
                for(int i=-1;i<=1;i++){
                    int want=(direction==1)==(i==1)?phase:phase-1;
                    if(!d.change(level,direction,false)||d.phase!=want||d.points!=at+i*direction)
                        throw new AssertionError("phase="+phase+" direction="+direction+" offset="+i+" got "+d.phase+"/"+d.points);
                }
            }
        }
        check(true,"60 signed boundary cases across all 10 thresholds, equality retains phase");
        var d=Progress.get(level);
        d.setPhase(level,0);
        d.change(level,-1,false);
        check(d.points==0&&d.phase==0,"active dimension has a zero floor");
        d.change(level,Integer.MAX_VALUE,false);
        check(d.points==Progress.LIMIT&&d.phase==10,"large positive delta crosses all phases and saturates");
        d.change(level,Integer.MIN_VALUE,true);
        check(d.points==0&&d.phase==0,"large negative delta cannot overflow");
        d.setPhase(level,-1);
        d.change(level,Integer.MIN_VALUE,false);
        check(d.phase==-1&&d.points==-Progress.LIMIT,"dormant negative delta saturates");
        d.setPhase(level,1);
        d.setPoints(level,400);
        check(d.phase==1&&d.points==400,"setpoints preserves upper side at exact threshold");
        d.setPoints(level,-8);
        d.change(level,8,false);
        check(d.phase==-1&&d.points==0,"negative administrative override retains activation boundary");
    }
    static void limits(ServerLevel level,ServerLevel nether){
        var d=Progress.get(level);
        d.setPoints(level,300);
        try{
            for(double multiplier:new double[]{0,.5,1,2}){
                Settings.GAIN.set(multiplier);
                int before=d.points;
                d.change(level,3,false);
                if(d.points!=before+Math.round(3*multiplier))throw new AssertionError("multiplier "+multiplier);
                d.change(level,-1,false);
                if(d.points!=before+Math.round(3*multiplier)-1)throw new AssertionError("scaled loss");
            }
            Settings.GAIN.set(10000d);
            d.change(level,Integer.MAX_VALUE,false);
            check(d.points==Progress.LIMIT,"gain multipliers 0, 0.5, 1, 2 and 10000, unscaled losses");
            d.setPoints(level,401);Settings.GAIN.set(1d);
            d.preventGain=true;
            check(!d.change(level,1,false)&&d.change(level,-1,false)&&d.points==400&&d.phase==1,"prevent gain leaves loss enabled");
            d.preventGain=false;d.preventLoss=true;
            check(!d.change(level,-1,false)&&d.change(level,1,false)&&d.points==401,"prevent loss leaves gain enabled");
            d.preventLoss=false;d.cooldown=level.getGameTime()+1;
            check(!d.change(level,1,false)&&!d.change(level,-1,false)&&d.points==401,"cooldown blocks gains and losses");
            d.cooldown=level.getGameTime();
            check(d.change(level,1,false)&&d.points==402,"cooldown expires on exact tick");
            Settings.EVOLUTION.set(false);
            check(!d.change(level,3,false)&&!d.change(level,-3,false)&&d.change(level,10,true)&&d.points==412,"evolution off blocks play, explicit administration bypasses it");
            Settings.EVOLUTION.set(true);Settings.REQUIRE_PLAYER.set(true);
            check(!Progress.get(nether).change(nether,1,false)&&d.change(level,1,false),"optional player requirement is per dimension");
            Settings.REQUIRE_PLAYER.set(false);
            Settings.GAIN_DIMS.set(List.of("minecraft:overworld"));Settings.LOSS_DIMS.set(List.of("minecraft:the_nether"));
            check(!d.permits(level,true)&&d.permits(level,false)&&EvolutionRules.permitted(nether,true)&&!EvolutionRules.permitted(nether,false),"separate gain and loss denylists");
            Settings.GAIN_WHITELIST.set(true);Settings.LOSS_WHITELIST.set(true);
            check(d.permits(level,true)&&!d.permits(level,false)&&!EvolutionRules.permitted(nether,true)&&EvolutionRules.permitted(nether,false),"inverted gain and loss allowlists");
            d.setPhase(level,-2);
            check(!d.setPoints(level,5)&&!d.change(level,100,true)&&!SrpApi.addPoints(level,1)&&!SrpApi.purifyPoints(level,10)&&
                Ecology.spawnTable(level).isEmpty()&&!Ecology.naturalAllowed(level,"buglin")&&d.phase==-2&&d.points==0,
                "disabled phase -2 rejects points and natural spawns");
        }finally{
            Settings.GAIN.set(1d);Settings.REQUIRE_PLAYER.set(false);Settings.EVOLUTION.set(true);
            Settings.GAIN_DIMS.set(List.of());Settings.LOSS_DIMS.set(List.of());
            Settings.GAIN_WHITELIST.set(false);Settings.LOSS_WHITELIST.set(false);
            d.preventGain=false;d.preventLoss=false;d.setPhase(level,0);
        }
    }
    static void species(ServerLevel world,ServerLevel nether,ServerLevel end){
        var locks=EvolutionLocks.get(world);
        var d=Progress.get(world);
        locks.reset();d.setPhase(world,2);
        var dragon=SRP.mobs.get("sim_dragone").get();
        check(locks==EvolutionLocks.get(nether)&&locks.locked("sim_dragone")&&Ecology.spawnTable(world).size()==13&&
            Ecology.spawnTable(world).stream().noneMatch(x->x.id().equals("sim_dragone"))&&
            !Ecology.naturalAllowed(world,"sim_dragone"),"independent spawner excludes the locked dragon");
        Settings.CUSTOM.set(false);
        try{
            var pos=world.getSharedSpawnPos();
            var event=new LevelEvent.PotentialSpawns(world,MobCategory.MONSTER,pos,WeightedRandomList.create());
            MinecraftForge.EVENT_BUS.post(event);
            check(event.getSpawnerDataList().size()==13&&event.getSpawnerDataList().stream().noneMatch(v->v.type==dragon),
                "vanilla spawn event excludes the same locked dragon");
            var mob=dragon.create(world);
            mob.moveTo(pos,0,0);
            net.minecraftforge.event.ForgeEventFactory.onFinalizeSpawn(mob,world,world.getCurrentDifficultyAt(pos),MobSpawnType.NATURAL,null,null);
            check(mob.isSpawnCancelled(),"natural finalization cannot bypass a species lock");
            var e=Progress.get(end);
            e.setPhase(end,2);e.change(end,1001,false);
            check(e.phase==3&&!locks.locked("sim_dragone")&&Ecology.spawnTable(world).size()==14,"end phase 3 unlocks dragon across dimensions");
            e.setPhase(end,-1);
            var unlocked=new LevelEvent.PotentialSpawns(world,MobCategory.MONSTER,pos,WeightedRandomList.create());
            MinecraftForge.EVENT_BUS.post(unlocked);
            check(unlocked.getSpawnerDataList().stream().anyMatch(v->v.type==dragon)&&Ecology.naturalAllowed(world,"sim_dragone"),
                "both spawn paths keep the unlock on phase rollback");
            Progress.get(nether).setPhase(nether,7);
            check(!locks.locked("draconite")&&!Catalog.mobs.containsKey("draconite"),"309 remains reserved without spawning another species");
            locks.reset();
            check(locks.locked("draconite")&&locks.locked("sim_dragone")&&Ecology.spawnTable(world).size()==13,"reset invalidates cached spawn tables");
            e.setPhase(end,5);e.setPhase(end,-1);
            d.setPhase(world,6);d.setPhase(world,2);
            check(!locks.locked("sim_dragone")&&!locks.locked("pri_vermin")&&locks.locked("draconite"),"multi-phase jump unlocks crossed species globally");
        }finally{Settings.CUSTOM.set(true);}
    }
    static InteractionResult lure(ServerLevel level,BlockPos pos,ServerPlayer player){
        return level.getBlockState(pos).use(level,player,InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false));
    }
    static void interactions(ServerLevel level,ServerPlayer player,BlockPos pos){
        var d=Progress.get(level);
        d.setPoints(level,650);
        var original=player.getMainHandItem();
        var corners=List.of(pos.offset(-3,0,-3),pos.offset(3,0,-3),pos.offset(-3,0,3),pos.offset(3,0,3));
        try{
            player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.STICK));
            level.setBlockAndUpdate(pos,SRP.block("evolutionlure_one").defaultBlockState());
            check(lure(level,pos,player)==InteractionResult.PASS&&!level.isEmptyBlock(pos),"lure requires empty main hand");
            player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            check(lure(level,pos,player).consumesAction()&&level.isEmptyBlock(pos)&&d.points==650&&d.cooldown==level.getGameTime()+200,"single lure sets cooldown without loss");
            var sleep=new SleepFinishedTimeEvent(level,24000L,12000L);
            var victim=SRP.mobs.get("pri_longarms").get().create(level);
            victim.moveTo(pos,0,0);
            var death=new LivingDeathEvent(victim,level.damageSources().magic());
            Ecology.skip(sleep);Ecology.died(death);
            var floor=pos.below();
            check(InfectedBlock.infest(level,floor)&&InfectedBlock.purify(level,floor,0)==1&&level.getBlockState(floor).is(Blocks.GRASS_BLOCK)&&d.points==650,
                "cooldown blocks sleep, death and purification points without blocking block restoration");
            level.setBlockAndUpdate(pos,SRP.block("evolutionlure_three").defaultBlockState());
            for(var b:corners)level.setBlockAndUpdate(b,SRP.block("evolutionlure_one").defaultBlockState());
            check(lure(level,pos,player)==InteractionResult.FAIL&&corners.stream().noneMatch(level::isEmptyBlock),"blocked five-lure pattern remains intact");
            d.cooldown=0;d.preventLoss=true;
            check(lure(level,pos,player)==InteractionResult.FAIL&&!level.isEmptyBlock(pos),"loss switch preserves lure pattern");
            d.preventLoss=false;
            check(lure(level,pos,player).consumesAction()&&d.points==600&&level.isEmptyBlock(pos)&&corners.stream().allMatch(level::isEmptyBlock),
                "five lures consume four corners and deduct the center tier");
            Ecology.skip(sleep);
            check(d.points==640,"sleep event awards phase-specific points");
            Ecology.died(death);
            check(d.points==630,"primitive death event deducts 10 points");
            check(InfectedBlock.infest(level,floor)&&InfectedBlock.purify(level,floor,0)==1&&d.points==625,"purification deducts five per restored block");
        }finally{
            player.setItemInHand(InteractionHand.MAIN_HAND,original);
            d.preventLoss=false;d.setPhase(level,0);
        }
    }
}
