package local.srp;

import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

// Config entries use dimension and registry names, so they survive changes in numeric IDs.
final class EvolutionRules {
    static final List<String> STARTS = List.of(
        "minecraft:overworld;0;0", "minecraft:the_nether;-1;-50", "minecraft:the_end;-1;-100", "*;-1;-100");
    static final List<String> LOCKS = List.of(
        "minecraft:the_end;3;srparasites:sim_dragone",
        "minecraft:the_nether;7;srparasites:draconite",
        "minecraft:overworld;4;srparasites:pri_vermin");

    record Start(int phase, int points) {}
    record Lock(String dimension, int phase, String mob) {}

    static boolean dimension(Object value) {
        return value instanceof String id && id.indexOf(':')>0 && !id.endsWith(":") && ResourceLocation.tryParse(id)!=null;
    }
    private static String[] fields(Object value) {
        return value instanceof String row ? row.split(";",-1) : new String[0];
    }
    static boolean validStart(Object value) {
        String[] a=fields(value);
        if(a.length!=3 || !(a[0].equals("*") || dimension(a[0])))return false;
        try {
            int phase=Integer.parseInt(a[1]), points=Integer.parseInt(a[2]);
            if(phase==-2)return points==0;
            if(phase==-1)return points<=0 && points>=-Progress.LIMIT;
            if(phase<0 || phase>10)return false;
            return points>=Catalog.phases.get(phase).threshold() &&
                points<=(phase==10?Progress.LIMIT:Catalog.phases.get(phase+1).threshold());
        } catch(NumberFormatException ex) {return false;}
    }

    static Start start(ServerLevel level) {
        String dimension=level.dimension().location().toString();
        Start fallback=new Start(-1,-100);
        for(String row:Settings.STARTS.get()){
            var a=fields(row);
            if(!a[0].equals(dimension) && !a[0].equals("*"))continue;
            var result=new Start(Integer.parseInt(a[1]),Integer.parseInt(a[2]));
            if(a[0].equals(dimension))return result;
            fallback=result;
        }
        return fallback;
    }
    // Old lock 309 names Draconite in SRPConfigMobs. 1.9.21 does not include it
    // in CreateEntityMob. Preserve its unlock without substituting a different mob.
    static String mobName(String token) {
        if(token.equals("309"))return "draconite";
        if(token.startsWith("srparasites:"))token=token.substring("srparasites:".length());
        if(token.equals("draconite") || Catalog.mobs.containsKey(token))return token;
        try {
            int old=Integer.parseInt(token);
            for(var mob:Catalog.mobs.values())if(mob.oldId()==old)return mob.id();
        } catch(NumberFormatException ignored) {}
        return null;
    }
    static boolean validLock(Object value) {
        String[] a=fields(value);
        if(a.length!=3 || !dimension(a[0]) || mobName(a[2])==null)return false;
        try {
            int phase=Integer.parseInt(a[1]);
            return phase>=0 && phase<=10;
        } catch(NumberFormatException ex){return false;}
    }
    static Lock lock(String row) {
        var a=fields(row);
        return new Lock(a[0],Integer.parseInt(a[1]),mobName(a[2]));
    }
    static boolean permitted(ServerLevel level, boolean gain) {
        var list=(gain?Settings.GAIN_DIMS:Settings.LOSS_DIMS).get();
        boolean allowList=(gain?Settings.GAIN_WHITELIST:Settings.LOSS_WHITELIST).get();
        return list.contains(level.dimension().location().toString())==allowList;
    }
}
