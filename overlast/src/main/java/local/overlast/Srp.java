package local.overlast;

import local.srp.SrpApi;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

final class Srp {
    static void checkApi(){
        if(SrpApi.version()!=1||SrpApi.threshold(0)!=0||SrpApi.family("rupter").isEmpty())
            throw new IllegalStateException("OverLast requires SRP API 1 and the SRP 1.9.21 catalog");
        for(int i=1;i<=10;i++)if(SrpApi.threshold(i)<=SrpApi.threshold(i-1))
            throw new IllegalStateException("Invalid SRP evolution threshold at phase "+i);
    }
    static int phase(ServerLevel l){return SrpApi.evolution(l).phase();}
    static int points(ServerLevel l){return SrpApi.evolution(l).points();}
    static void finish(ServerLevel l){
        SrpApi.finishEvolution(l);
        SrpApi.clearNodes(l);
    }
    static int rate(int phase){return rate(phase,1);}
    static int rate(int phase,int factor){
        if(phase<3||phase>7)return 0;
        // OverUtil first divides the phase interval, then scales the entire event.
        int unit=(SrpApi.threshold(phase+1)-SrpApi.threshold(phase))/4000;
        return (int)((long)unit*factor*Config.evolution.get());
    }
    static List<String> nodes(ServerLevel l){
        return SrpApi.nodes(l).stream().map(h->"["+h.position().toShortString()+", "+h.tier()+"]").toList();
    }
    static void biome(ServerLevel l,BlockPos p){SrpApi.restoreBiomes(l,p,16);}
    static BlockState restore(ServerLevel l,BlockPos p,Block fallback){
        return SrpApi.restoreBlock(l,p,fallback);
    }
    static ResourceLocation key(String s){return ResourceLocation.fromNamespaceAndPath("srparasites",s);}
    static MobEffect effect(String id){return ForgeRegistries.MOB_EFFECTS.getValue(key(id));}
    static String id(Entity e){
        if(e==null)return "";
        var id=ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
        return id!=null&&id.getNamespace().equals("srparasites")?id.getPath():"";
    }
    static boolean parasite(Entity e){return e instanceof Mob&&!id(e).isEmpty();}
    static Mob spawn(ServerLevel l,String id,BlockPos p,ServerPlayer target){
        var type=ForgeRegistries.ENTITY_TYPES.getValue(key(id));
        if(type==null||!(type.create(l) instanceof Mob mob))return null;
        mob.moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,l.random.nextFloat()*360,0);
        for(int i=0;i<6&&!l.noCollision(mob);i++)mob.setPos(mob.position().add(0,1,0));
        if(!l.noCollision(mob))return null;
        mob.finalizeSpawn(l,l.getCurrentDifficultyAt(p),MobSpawnType.EVENT,null,null);
        if(target!=null&&!target.isCreative()&&!target.isSpectator())mob.setTarget(target);
        return l.addFreshEntity(mob)?mob:null;
    }
}
