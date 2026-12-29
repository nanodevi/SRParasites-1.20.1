package local.overlast;

import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.registries.ForgeRegistries;

// Alpha 2.2 keeps its SavedData types package-private. Resolve those members once.
// All changes run on the level thread through SRP's own methods. No second evolution file.
final class Srp {
    private static Method method(String type,String name,Class<?>... args){
        try{
            var m=Class.forName("local.srp."+type).getDeclaredMethod(name,args);
            m.setAccessible(true); return m;
        }catch(ReflectiveOperationException e){throw new IllegalStateException("Expected SRP port Alpha 2.2",e);}
    }
    private static Field field(String type,String name){
        try{
            var f=Class.forName("local.srp."+type).getDeclaredField(name);
            f.setAccessible(true);return f;
        }catch(ReflectiveOperationException e){throw new IllegalStateException("SRP "+type+"."+name,e);}
    }
    private static Object call(Method m,Object receiver,Object... args){
        try{return m.invoke(receiver,args);}catch(ReflectiveOperationException e){throw new IllegalStateException(m.toString(),e);}
    }
    private static Object read(Field f,Object o){
        try{return f.get(o);}catch(IllegalAccessException e){throw new IllegalStateException(e);}
    }
    private static final Method GET=method("Progress","get",ServerLevel.class),
        CHANGE=method("Progress","change",ServerLevel.class,int.class,boolean.class),
        NODES=method("Nodes","get",ServerLevel.class), TIER=method("Nodes$Heart","tier",ServerLevel.class),
        RESTORE=method("Nodes","restore",ServerLevel.class,BlockPos.class,Block.class),
        BIOME=method("Nodes","change",ServerLevel.class,BlockPos.class,int.class,boolean.class),
        REMOVE=method("Nodes","remove",ServerLevel.class,BlockPos.class);
    private static final Field PHASE=field("Progress","phase"),POINTS=field("Progress","points"),
        LOCK=field("Progress","preventGain"),HEARTS=field("Nodes","hearts"),POS=field("Nodes$Heart","pos"),
        COLONY=field("Nodes$Heart","colony");
    static int phase(ServerLevel l){return (int)read(PHASE,call(GET,null,l));}
    static int points(ServerLevel l){return (int)read(POINTS,call(GET,null,l));}
    static void change(ServerLevel l,int delta,boolean force){
        if(delta!=0)call(CHANGE,call(GET,null,l),l,delta,force);
    }
    static void finish(ServerLevel l){
        change(l,-points(l),true);
        var data=(SavedData)call(GET,null,l);
        try{LOCK.setBoolean(data,true);data.setDirty();}catch(IllegalAccessException e){throw new IllegalStateException(e);}
        var nodes=call(NODES,null,l);
        for(Object h:List.copyOf((List<?>)read(HEARTS,nodes))){
            if((boolean)read(COLONY,h))continue;
            BlockPos at=(BlockPos)read(POS,h);
            if(l.hasChunkAt(at)&&l.getBlockState(at).is(ForgeRegistries.BLOCKS.getValue(key("biomeheart"))))
                l.removeBlock(at,false);
            else call(REMOVE,nodes,l,at);
        }
    }
    static int rate(int phase){
        return phase<3||phase>7?0:(int)(((Sync.levels[phase+1]-Sync.levels[phase])/4000)*Config.evolution.get());
    }
    static List<String> nodes(ServerLevel l){
        var result=new ArrayList<String>();
        for(Object h:(List<?>)read(HEARTS,call(NODES,null,l))){
            if(!(boolean)read(COLONY,h))result.add("["+((BlockPos)read(POS,h)).toShortString()+", "+call(TIER,h,l)+"]");
        }
        return result;
    }
    static void biome(ServerLevel l,BlockPos p){call(BIOME,call(NODES,null,l),l,p,16,false);}
    static BlockState restore(ServerLevel l,BlockPos p,Block fallback){
        return (BlockState)call(RESTORE,call(NODES,null,l),l,p,fallback);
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
