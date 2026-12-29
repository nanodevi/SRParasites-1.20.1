package local.overlast;

import local.srp.SrpApi;

import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.*;

public final class CalendarData extends SavedData {
    static final String[] SEASONS={"error","winter","spring","summer","fall"};
    int season,day=1,state,wave,timer,text,score,difficulty,elapsed;
    long lastDay=Long.MIN_VALUE,lastBoss=Long.MIN_VALUE;
    boolean disrupted,won,thunder;
    int rainAt=-1,rainDuration;
    BlockPos origin=BlockPos.ZERO;
    String battleLevel="minecraft:overworld";
    static CalendarData get(ServerLevel l){
        return l.getServer().overworld().getDataStorage().computeIfAbsent(CalendarData::load,()->{
            var d=new CalendarData();
            d.season=Config.first.get()==0?(l.random.nextBoolean()?2:4):Config.first.get();
            if(Config.days[d.season-1].get()==0)d.next();
            d.setDirty();return d;
        },"overlast_calendar");
    }
    static CalendarData load(CompoundTag t){
        var d=new CalendarData();
        d.season=t.getInt("Season");d.day=t.getInt("Day");d.state=t.getInt("State");
        d.lastDay=t.getLong("LastDay");d.lastBoss=t.getLong("LastBoss");d.battleLevel=t.getString("Dimension");
        d.wave=t.getInt("Wave");d.timer=t.getInt("Timer");d.text=t.getInt("Text");d.score=t.getInt("Score");
        d.difficulty=t.getInt("Difficulty");d.elapsed=t.getInt("Elapsed");d.disrupted=t.getBoolean("Disrupted");
        d.won=t.getBoolean("Won");d.thunder=t.getBoolean("Thunder");
        d.rainAt=t.contains("RainAt")?t.getInt("RainAt"):-1;d.rainDuration=t.getInt("RainDuration");
        d.origin=BlockPos.of(t.getLong("Origin"));return d;
    }
    public CompoundTag save(CompoundTag t){
        t.putInt("Season",season);t.putInt("Day",day);t.putInt("State",state);
        t.putLong("LastDay",lastDay);t.putLong("LastBoss",lastBoss);t.putString("Dimension",battleLevel);
        t.putInt("Wave",wave);t.putInt("Timer",timer);t.putInt("Text",text);t.putInt("Score",score);
        t.putInt("Difficulty",difficulty);t.putInt("Elapsed",elapsed);t.putBoolean("Disrupted",disrupted);
        t.putBoolean("Won",won);t.putBoolean("Thunder",thunder);t.putInt("RainAt",rainAt);t.putInt("RainDuration",rainDuration);
        t.putLong("Origin",origin.asLong());return t;
    }
    int activeSeason(ServerLevel l){return Config.seasons.get()&&l.dimension()==Level.OVERWORLD?season:0;}
    Component info(String key){return Component.translatable("message.seasons."+key,Component.translatable("message.seasons."+SEASONS[season]),day);}
    void set(int s,int mode){season=s;state=mode;day=1;setDirty();}
    void next(){
        for(int i=0;i<4;i++){
            season=season%4+1;
            if(Config.days[season-1].get()>0){day=1;return;}
        }
        season=0;
    }
    void morning(ServerLevel l,long today){
        if(lastDay==today)return;
        int phase=Srp.phase(l);
        if(lastDay!=Long.MIN_VALUE&&today>lastDay&&Config.seasons.get()&&state<3){
            if(phase<6)state=0;
            if(season==0||++day>Config.days[season-1].get()){
                if(state==1||state==2){season=state==1?1:3;day=1;}else next();
            }
        }
        lastDay=today;setDirty();
        if(state>=3)return;
        if(Config.seasons.get()&&season!=0){
            if(Config.radio.get())broadcast(l,info("forecast0"));
            if(l.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE)&&l.getDayTime()%24000<200){
                float chance=switch(season){case 1->.6f;case 2->.7f;case 3->.4f;default->.5f;};
                boolean rain=l.random.nextFloat()<chance;
                rainAt=rain?42+l.random.nextInt(9000):-1;
                rainDuration=9000+l.random.nextInt(9000);
                thunder=l.random.nextFloat()<(season==2||season==3?.5f:.3f);
                l.setWeatherParameters(24000,0,false,false);
                if(Config.radio.get())broadcast(l,Component.translatable("message.weather."+(rain?(thunder?"isThunder":"noThunder"):"sunny"),
                    rainAt/1000,rainDuration/1000));
            }
        }
        if(!Config.radio.get())return;
        String prefix="message.seasons.daily";
        broadcast(l,Component.translatable(prefix+(phase>=7?"End":"")+l.random.nextInt(20)));
        if(phase<7&&Config.seasons.get()&&season!=0){
            int[] counts={0,8,7,5,6};String s=SEASONS[season];
            broadcast(l,Component.translatable(prefix+Character.toUpperCase(s.charAt(0))+s.substring(1)+l.random.nextInt(counts[season])));
        }
    }
    static void broadcast(ServerLevel l,Component msg){l.getServer().getPlayerList().broadcastSystemMessage(msg,false);}
    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event){
        if(event.phase!=TickEvent.Phase.END||!(event.level instanceof ServerLevel l))return;
        Device.jobs(l).run(l);
        if(l.players().isEmpty())return;
        var d=get(l);
        // One settlement per occupied dimension, independent of the number of players.
        if(l.getGameTime()%1200==0&&l.players().stream().anyMatch(p->!p.isSpectator()))
            SrpApi.addPoints(l,Srp.rate(Srp.phase(l)));
        if(d.state==3&&d.battleLevel.equals(l.dimension().location().toString()))Battle.tick(l,d);
        if(l.dimension()!=Level.OVERWORLD)return;
        long time=l.getDayTime(),today=time/24000;
        if(time%24000>=41)d.morning(l,today);
        if(d.rainAt>=0&&d.lastDay==today&&time%24000>=d.rainAt&&Config.seasons.get()&&l.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE)){
            l.setWeatherParameters(0,d.rainDuration,true,d.thunder);d.rainAt=-1;d.setDirty();
        }
        if(time%24000==100&&d.lastBoss!=today&&d.state<3&&Config.boss.get()&&Srp.phase(l)==8){
            d.lastBoss=today;d.setDirty();
            var players=l.players().stream().filter(p->!p.isSpectator()&&!p.isCreative()).toList();
            if(!players.isEmpty()){
                var p=players.get(l.random.nextInt(players.size()));
                String[] mobs={"beckon_siv","anc_overlord","anc_dreadnaut"};
                Battle.spawn(l,p.blockPosition(),mobs[l.random.nextInt(3)],p,12,36);
                broadcast(l,Component.translatable("message.seasons.forecast1"));
            }
        }
        if(l.getGameTime()%20==0&&Config.seasons.get())d.weather(l);
    }
    void weather(ServerLevel l){
        if(season!=1&&season!=2||season==1&&!l.isRaining())return;
        for(var player:l.players())for(int n=0;n<12;n++){
            var p=player.blockPosition().offset(l.random.nextInt(49)-24,0,l.random.nextInt(49)-24);
            if(!l.hasChunkAt(p))continue;
            var at=l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,p);
            if(l.getBiome(at).value().coldEnoughToSnow(at))continue;
            if(season==1&&l.isEmptyBlock(at)&&l.getBrightness(LightLayer.BLOCK,at)<10&&Blocks.SNOW.defaultBlockState().canSurvive(l,at))
                l.setBlockAndUpdate(at,Blocks.SNOW.defaultBlockState());
            if(season==2&&l.getBlockState(at).is(Blocks.SNOW))l.removeBlock(at,false);
        }
    }
    @SubscribeEvent public static void crops(BlockEvent.CropGrowEvent.Pre e){
        if(!(e.getLevel() instanceof ServerLevel l))return;
        int s=get(l).activeSeason(l);
        if(s==1)e.setResult(Event.Result.DENY);
        if(s==3)e.setResult(Event.Result.ALLOW);
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent e){
        var root=Commands.literal("overlast").requires(s->s.hasPermission(2));
        root.then(Commands.literal("getseason").executes(ctx->{
            var d=get(ctx.getSource().getLevel());ctx.getSource().sendSuccess(()->d.info("forecast0"),false);return 1;
        }));
        var change=Commands.literal("setseason");
        for(int i=1;i<=4;i++){
            final int s=i;
            change.then(Commands.literal(s==4?"autumn":SEASONS[s]).executes(ctx->{
                var d=get(ctx.getSource().getLevel());if(d.state==3)return 0;
                d.set(s,d.state==4?4:0);ctx.getSource().sendSuccess(()->d.info("login"),true);return 1;
            }));
        }
        root.then(change);
        root.then(Commands.literal("status").executes(ctx->{
            var p=ctx.getSource().getPlayerOrException();var d=get(p.serverLevel());var t=Survival.stats(p);
            ctx.getSource().sendSuccess(()->Component.literal(String.format(Locale.ROOT,
                "理智 %.1f · 勇气 %.1f · 体温 %.1f · 阶段 %d · %d P · 决战 %d/4 · %d 分",
                t.getFloat("sanity"),t.getFloat("courage"),t.getFloat("temperature"),Srp.phase(p.serverLevel()),Srp.points(p.serverLevel()),d.wave,d.score)),false);
            return 1;
        }));
        var node=e.getDispatcher().register(root);
        e.getDispatcher().register(Commands.literal("ol").requires(s->s.hasPermission(2)).redirect(node));
    }
}
