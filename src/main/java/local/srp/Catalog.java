package local.srp;

import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import net.minecraft.resources.ResourceLocation;

final class Catalog {
    record MobInfo(String id,String code,String model,String texture,int primary,int secondary,
        float width,float height,float speed,double health,double armor,double damage,double knockback,
        String voice,String hurt,String death,String[] loot,int oldId,String family){}
    record Combat(boolean fly,float follow,float leap,float liquidY,float liquidSpeed,int liquidDelay,int splash,
                  float speed,float reach,float area,int coolMin,int coolMax,float range,int interval,int shots){}
    static final Map<String,Combat> combat=new LinkedHashMap<>();
    enum Region { TENDRIL, WING, HEAD, WEAK, BLEED, BODY }
    record Hitbox(String name,float width,float height,float offset,float elevation,boolean side,Region region,int skin,int hits){}
    static final Map<String,List<Hitbox>> parts=new LinkedHashMap<>();
    static final List<String[]> pods=table("pods");
    record Spawn(String id,int min,int max,int weight){}
    record Phase(int number,int threshold,int sleep,int delay,int lure,double reinforce,double coth,double crop,List<Spawn> choices){}
    static final Map<String,TreeMap<Integer,ResourceLocation>> skins=new HashMap<>();
    static int nextSkin(String id,int value){
        var map=skins.get(id);if(map==null)return 0;
        var next=map.higherKey(value);return next==null?0:next;
    }
    static final Map<String,String[]> carriers=new HashMap<>();
    static final Map<String,String[]> summons=new HashMap<>();
    static final Map<String,MobInfo> mobs=new LinkedHashMap<>();
    static final List<Phase> phases=new ArrayList<>();
    static final List<String> projectiles=new ArrayList<>();
    static List<String[]> table(String name){
        try(var s=Catalog.class.getResourceAsStream("/srp-"+name+".tsv")){
            if(s==null)throw new IllegalStateException("Missing SRP table "+name);
            return new BufferedReader(new InputStreamReader(s,StandardCharsets.UTF_8)).lines().map(x->x.split("\t",-1)).toList();
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    static int i(String s){return Integer.parseInt(s);}
    static float f(String s){return Float.parseFloat(s);}
    static {
        for(var r:table("parts"))parts.computeIfAbsent(r[0],k->new ArrayList<>()).add(
            new Hitbox(r[1],f(r[2]),f(r[3]),f(r[4]),f(r[5]),r[6].equals("1"),Region.valueOf(r[7]),i(r[8]),i(r[9])));
        for(var r:table("mobs"))mobs.put(r[0],new MobInfo(r[0],r[1],r[2],r[3],i(r[4]),i(r[5]),f(r[6]),f(r[7]),f(r[8]),f(r[9]),f(r[10]),f(r[11]),f(r[12]),r[13],r[14],r[15],r[16].split("\\|"),i(r[17]),r[18]));
        for(var r:table("combat"))combat.put(r[0],new Combat(i(r[1])==1,f(r[2]),f(r[3]),f(r[4]),f(r[5]),(int)f(r[6]),(int)f(r[7]),f(r[8]),f(r[9]),f(r[10]),(int)f(r[11]),(int)f(r[12]),f(r[13]),i(r[14]),i(r[15])));
        for(var r:table("phases")){
            List<Spawn> choices=new ArrayList<>();
            for(String entry:r[8].split("\\|")){
                String[] t=entry.split(";");
                if(t.length==4 && mobs.containsKey(t[0])) choices.add(new Spawn(t[0],i(t[1]),i(t[2]),i(t[3])));
            }
            phases.add(new Phase(i(r[0]),i(r[1]),i(r[2]),i(r[3]),i(r[4]),f(r[5]),f(r[6]),f(r[7]),choices));
        }
        for(var r:table("skins"))skins.computeIfAbsent(r[0],k->new TreeMap<>()).put(i(r[1]),SRP.key(r[2]));
        for(var r:table("carriers"))carriers.put(r[0],r[1].split("\\|"));
        for(var r:table("summons"))summons.put(r[0],r[1].split("\\|"));
        for(var r:table("aux"))projectiles.add(r[0]);
    }
}
