package local.srp;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class Nodes extends SavedData {
    static final ResourceKey<Biome> PARASITE=ResourceKey.create(Registries.BIOME,SRP.key("biome_parasite"));
    static final class Heart {
        BlockPos pos;long start;boolean colony;
        Heart(BlockPos p,long t,boolean c){pos=p.immutable();start=t;colony=c;}
        int tier(ServerLevel s){
            long days=(s.getGameTime()-start)/24000;
            return days>=58?3:days>=18?2:days>=8?1:0;
        }
        boolean exists(ServerLevel s){
            return !s.hasChunkAt(pos)||s.getBlockState(pos).is(SRP.block(colony?"colonyheart":"biomeheart"));
        }
    }
    final List<Heart> hearts=new ArrayList<>();
    final Map<Long,String> before=new HashMap<>();
    final Map<Long,CompoundTag> states=new HashMap<>();
    static Nodes get(ServerLevel s){return s.getDataStorage().computeIfAbsent(Nodes::load,Nodes::new,"srparasites_world");}
    static Nodes load(CompoundTag tag){
        Nodes data=new Nodes();
        for(Tag x:tag.getList("Hearts",Tag.TAG_COMPOUND)){
            var t=(CompoundTag)x;
            data.hearts.add(new Heart(BlockPos.of(t.getLong("Pos")),t.getLong("Time"),t.getBoolean("Colony")));
        }
        CompoundTag biomes=tag.getCompound("Biomes");
        for(String k:biomes.getAllKeys())data.before.put(Long.parseLong(k),biomes.getString(k));
        CompoundTag terrain=tag.getCompound("Blocks");
        for(String k:terrain.getAllKeys())data.states.put(Long.parseLong(k),terrain.getCompound(k));
        return data;
    }
    public CompoundTag save(CompoundTag tag){
        ListTag list=new ListTag();
        for(Heart h:hearts){
            CompoundTag t=new CompoundTag();t.putLong("Pos",h.pos.asLong());t.putLong("Time",h.start);t.putBoolean("Colony",h.colony);list.add(t);
        }
        tag.put("Hearts",list);CompoundTag biomes=new CompoundTag(),terrain=new CompoundTag();
        before.forEach((k,v)->biomes.putString(k.toString(),v));
        states.forEach((k,v)->terrain.put(k.toString(),v));
        tag.put("Biomes",biomes);tag.put("Blocks",terrain);return tag;
    }
    void remember(BlockPos p,BlockState old){
        states.putIfAbsent(p.asLong(),NbtUtils.writeBlockState(old));setDirty();
    }
    BlockState restore(ServerLevel s,BlockPos p,Block fallback){
        CompoundTag orig=states.remove(p.asLong());setDirty();
        return orig==null?fallback.defaultBlockState():NbtUtils.readBlockState(s.holderLookup(Registries.BLOCK),orig);
    }
    Heart nearest(BlockPos at){return hearts.stream().min(Comparator.comparingDouble(h->h.pos.distSqr(at))).orElse(null);}
    Component report(ServerLevel s,BlockPos at){
        Heart h=nearest(at);
        return h==null?Component.translatable("srp.none"):Component.translatable("srp.node",h.pos.toShortString(),h.tier(s),(int)Math.sqrt(h.pos.distSqr(at)));
    }
    void add(ServerLevel s,BlockPos p,boolean colony){
        if(hearts.stream().anyMatch(h->h.pos.equals(p)))return;
        hearts.add(new Heart(p,s.getGameTime(),colony));setDirty();
        if(!colony)change(s,p,4,true);
        for(Player v:s.players())v.sendSystemMessage(Component.translatable("srp.newnode"));
    }
    void remove(ServerLevel s,BlockPos p){
        if(hearts.removeIf(h->h.pos.equals(p))){setDirty();change(s,p,12,false);}
    }
    static void seed(ServerLevel s,Parasite m){
        if(!Settings.NODES.get()||!s.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)||Progress.get(s).phase<7)return;
        Nodes n=get(s);
        if(n.hearts.size()>=20||n.hearts.stream().anyMatch(h->h.pos.distSqr(m.blockPosition())<10000L*10000))return;
        for(int i=0;i<3;i++){
            BlockPos p=m.blockPosition().offset((5+s.random.nextInt(7))*(s.random.nextBoolean()?1:-1),3,(5+s.random.nextInt(7))*(s.random.nextBoolean()?1:-1));
            if(!s.hasChunkAt(p))continue;
            for(int k=0;k<10;k++,p=p.below())if(s.isEmptyBlock(p)&&s.getBlockState(p.below()).isFaceSturdy(s,p.below(),Direction.UP)){
                s.setBlockAndUpdate(p,SRP.block("biomeheart").defaultBlockState());return;
            }
        }
    }
    // Only rewrite already loaded quart cells and keep their original keys for the purifier.
    int change(ServerLevel s,BlockPos center,int radius,boolean add){
        var reg=s.registryAccess().registryOrThrow(Registries.BIOME);
        var target=reg.getHolderOrThrow(PARASITE);
        Set<ChunkAccess> changed=new HashSet<>();int total=0;
        for(int x=(center.getX()-radius)>>2;x<=(center.getX()+radius)>>2;x++)
        for(int z=(center.getZ()-radius)>>2;z<=(center.getZ()+radius)>>2;z++){
            var chunk=s.getChunkSource().getChunkNow(x>>2,z>>2);if(chunk==null)continue;
            for(int y=(center.getY()-radius)>>2;y<=(center.getY()+radius)>>2;y++){
                if(s.isOutsideBuildHeight(y<<2))continue;
                var key=new BlockPos(x<<2,y<<2,z<<2).asLong();
                var section=chunk.getSection(chunk.getSectionIndex(y<<2));
                if(!(section.getBiomes() instanceof PalettedContainer<Holder<Biome>> cells))continue;
                Holder<Biome> cur=cells.get(x&3,y&3,z&3);
                if(add){
                    if(cur.is(PARASITE))continue;
                    before.putIfAbsent(key,cur.unwrapKey().orElseThrow().location().toString());
                    cells.set(x&3,y&3,z&3,target);
                }else{
                    if(!before.containsKey(key)||!cur.is(PARASITE))continue;
                    var old=reg.getHolder(ResourceKey.create(Registries.BIOME,ResourceLocation.parse(before.get(key))));
                    if(old.isEmpty())continue;
                    cells.set(x&3,y&3,z&3,old.get());before.remove(key);
                }
                changed.add(chunk);total++;
            }
        }
        if(!changed.isEmpty()){
            changed.forEach(c->c.setUnsaved(true));s.getChunkSource().chunkMap.resendBiomesForChunks(new ArrayList<>(changed));setDirty();
        }
        return total;
    }
    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent event){
        if(event.phase!=TickEvent.Phase.END||!(event.level instanceof ServerLevel s)||s.getGameTime()%100!=0)return;
        Nodes n=get(s);
        if(n.hearts.removeIf(h->!h.exists(s)))n.setDirty();
        if(!Settings.NODES.get()||!s.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING))return;
        for(var h:n.hearts){
            if(!s.hasChunkAt(h.pos))continue;
            int tier=h.tier(s);
            int range=h.colony?60:new int[]{16,200,800,4000}[tier];
            int r=Math.min(range,8+(int)Math.min(4000,(s.getGameTime()-h.start)/1200));
            for(int k=0;k<=tier;k++){
                BlockPos sample=h.pos.offset(s.random.nextInt(2*r+1)-r,0,s.random.nextInt(2*r+1)-r);
                if(!s.hasChunkAt(sample))continue;
                BlockPos p=s.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,sample).below();
                if(Math.abs(p.getY()-h.pos.getY())>30)p=sample.below();
                if(!h.colony)n.change(s,p,4,true);
                if(InfectedBlock.infest(s,p)&&s.isEmptyBlock(p.above())&&s.random.nextInt(7)==0)
                    s.setBlockAndUpdate(p.above(),SRP.block(s.random.nextBoolean()?"parasitebush_eye":"parasitebush_pop").defaultBlockState());
            }
            if(s.getGameTime()%600==0&&Ecology.room(s,h.pos,8+tier*2))Ecology.spawn(s,h.colony?"worker":tier>0?"ada_longarms":"pri_longarms",Vec3.atBottomCenterOf(h.pos.above()));
        }
    }
}
