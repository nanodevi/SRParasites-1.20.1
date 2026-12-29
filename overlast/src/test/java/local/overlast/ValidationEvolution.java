package local.overlast;

import io.netty.buffer.Unpooled;
import local.srp.SrpApi;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.player.PlayerEvent;

import static local.overlast.Validation.check;

final class ValidationEvolution {
    private static void command(ServerLevel level,String args){
        var server=level.getServer();
        var source=server.createCommandSourceStack().withLevel(level).withSuppressedOutput();
        if(server.getCommands().performPrefixedCommand(source,"srpevolution "+args)!=1)
            throw new AssertionError("Command failed: "+args);
    }
    private static void packet(ServerPlayer player,int phase,int points,int next){
        var snapshot=Sync.snapshot(player);
        var buffer=new FriendlyByteBuf(Unpooled.buffer());
        try{
            snapshot.write(buffer);
            var result=Sync.decode(buffer);
            if(!snapshot.equals(result)||buffer.isReadable()||result.phase()!=phase||
               result.points()!=points||result.nextThreshold()!=next)throw new AssertionError("HUD mismatch: "+result);
        }finally{buffer.release();}
    }
    static void run(ServerLevel l,ServerPlayer p,CalendarData calendar,boolean reload){
        Srp.checkApi();
        check(SrpApi.family("ada_longarms").equals("adapted")&&SrpApi.family("unknown").isEmpty(),"SRP API 1 catalog and mob families");
        var n=l.getServer().getLevel(Level.NETHER);
        var e=l.getServer().getLevel(Level.END);
        if(reload){
            check(Srp.phase(n)==-1&&Srp.points(n)==-49&&Srp.phase(e)==-1&&Srp.points(e)==0,"paired signed dimension data survived reload");
            SrpApi.addPoints(n,49);
            check(Srp.phase(n)==-1&&Srp.points(n)==0,"paired zero debt stays inactive");
            SrpApi.addPoints(n,1);SrpApi.addPoints(e,1);
            check(Srp.phase(n)==0&&Srp.points(n)==1&&Srp.phase(e)==0&&Srp.points(e)==1,"paired cross-dimension activation after reload");
            command(n,"setphase -1");command(e,"setphase -1");
        }
        check(Srp.phase(n)==-1&&Srp.points(n)==-50&&Srp.phase(e)==-1&&Srp.points(e)==-100,"paired signed dimension starts");
        SrpApi.addPoints(n,1);SrpApi.addPoints(e,99);SrpApi.addPoints(e,1);
        check(Srp.points(n)==-49&&Srp.points(e)==0&&Srp.phase(e)==-1&&Srp.points(l)==2345,"paired dimensions evolve independently");
        int[] units={0,0,0,4,45,1200,5000,118750,0,0,0};
        int oldAge=p.tickCount,oldFood=p.getFoodData().getFoodLevel();
        var previous=Survival.stats(p).copy();
        try{
            for(double scale:new double[]{0,.5,1,2}){
                Config.evolution.set(scale);
                for(int phase=-2;phase<=10;phase++){
                    int unit=phase<0?0:units[phase];
                    if(Srp.rate(phase)!=(int)(unit*scale)||Srp.rate(phase,20)!=(int)(unit*20*scale))
                        throw new AssertionError("rate mismatch "+phase+" x "+scale);
                }
            }
            check(true,"52 phase/scale combinations, base rates 4 / 45 / 1200 / 5000 / 118750 and 20x events");
            command(l,"setphase -2");packet(p,-2,0,0);
            check(!SrpApi.addPoints(l,10)&&!SrpApi.purifyPoints(l,100)&&Srp.phase(l)==-2,"paired disabled dimension blocks both kinds of change");
            command(l,"setphase -1");command(l,"setpoints -50");packet(p,-1,-50,0);
            command(l,"setpoints 400");packet(p,0,400,400);
            command(l,"addpoints 1");packet(p,1,401,800);
            command(l,"addpoints -1");packet(p,1,400,800);
            command(l,"setpoints 2100000000");packet(p,10,2100000000,2100000000);
            check(true,"HUD codec matches commands for off, signed debt, both sides of equality and max");
            command(l,"setpoints 22000");Config.evolution.set(.5d);
            check(Srp.rate(4)==22&&Srp.rate(4,20)==450,"half-rate multiplies before the last truncation");
            var stats=Survival.stats(p);
            stats.putFloat("sanity",29);p.tickCount=1200;
            Survival.update(p);
            check(Srp.points(l)==22450,"low sanity event contributes 450 at half rate");
            stats.putFloat("sanity",29);
            Survival.respawn(new PlayerEvent.PlayerRespawnEvent(p,false));
            check(Srp.points(l)==22900&&stats.getFloat("sanity")==35,"low sanity respawn contributes 450 at half rate");
            stats.putFloat("sanity",29);
            Survival.respawn(new PlayerEvent.PlayerRespawnEvent(p,true));
            check(Srp.points(l)==22900&&stats.getFloat("sanity")==29,"end return is not a death");
            command(l,"setcooldown 60");Survival.update(p);
            Survival.respawn(new PlayerEvent.PlayerRespawnEvent(p,false));
            check(!SrpApi.addPoints(l,Srp.rate(4))&&Srp.points(l)==22900,"cooldown blocks minute, low sanity and respawn gains");
            command(l,"toggle_evolutionloss");
            calendar.timer=4563;Battle.cleanse(l,calendar);
            check(Srp.points(l)==19600&&Srp.phase(l)==3&&SrpApi.evolution(l).cooldownTicks()==0&&SrpApi.evolution(l).preventLoss(),
                "forced battle deduction uses scale and clears cooldown without changing loss switch");
            command(l,"toggle_evolutionloss");command(l,"toggle_evolutiongaining");
            check(!SrpApi.addPoints(l,2)&&Srp.points(l)==19600,"gain switch blocks the extension");
            command(l,"addpoints 2");check(Srp.points(l)==19602,"explicit admin override bypasses gain switch");
            command(l,"toggle_evolutiongaining");
            Config.evolution.set(0d);Battle.cleanse(l,calendar);
            check(Srp.points(l)==19602,"zero extension scale disables periodic battle deduction");
            Config.evolution.set(1d);command(l,"setpoints 1000000001");calendar.timer=1442;Battle.cleanse(l,calendar);
            check(Srp.phase(l)==8&&Srp.points(l)==995000001,"battle rechecks phase between consecutive high-tier deductions");
            boolean refused=false;
            try{SrpApi.purifyPoints(l,-1);}catch(IllegalArgumentException expected){refused=true;}
            check(refused&&Srp.points(l)==995000001,"purification API cannot grant points");
        }finally{
            Config.evolution.set(1d);calendar.timer=0;
            p.tickCount=oldAge;p.getFoodData().setFoodLevel(oldFood);p.removeAllEffects();
            p.getPersistentData().put("OverLast",previous);
            command(l,"setpoints 2345");
        }
        packet(p,3,2345,20000);
    }
}
