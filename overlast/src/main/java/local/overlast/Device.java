package local.overlast;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.network.chat.Component;

final class Device extends Block {
    final String id;
    static Properties props(String id){
        if(id.endsWith("_leaves"))return Properties.of().sound(SoundType.GRASS).strength(.2f).noOcclusion();
        if(id.equals("crops"))return Properties.of().strength(2).sound(SoundType.WOOD);
        if(id.equals("blockpurifier"))return Properties.of().strength(5);
        return Properties.of().strength(50,1200).sound(SoundType.METAL);
    }
    Device(String id){super(props(id));this.id=id;}
    public InteractionResult use(BlockState state,Level l,BlockPos pos,Player p,InteractionHand hand,BlockHitResult hit){
        if(hand!=InteractionHand.MAIN_HAND||!p.getMainHandItem().isEmpty()||!p.mayBuild()||
            !(id.equals("blockpurifier")||id.endsWith("_core")))return InteractionResult.PASS;
        if(l instanceof ServerLevel s){
            var d=CalendarData.get(s);
            if(id.equals("blockpurifier"))jobs(s).enqueue(pos);
            else{
                if(d.state>=3||s.dimension()!=Level.OVERWORLD)return InteractionResult.FAIL;
                boolean winter=id.equals("winter_core");d.set(winter?1:3,winter?1:2);
                CalendarData.broadcast(s,Component.translatable(winter?"message.winter_core_block.active":"message.summer_core_block.active"));
            }
            s.removeBlock(pos,false);
            s.sendParticles(ParticleTypes.HAPPY_VILLAGER,pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,50,.8,.6,.8,.1);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    static Jobs jobs(ServerLevel l){
        return l.getDataStorage().computeIfAbsent(Jobs::load,Jobs::new,"overlast_purification");
    }
    // Budget two 33x33 layers per tick instead of inspecting a whole 384-block column in one frame.
    static final class Jobs extends SavedData {
        final Deque<BlockPos> queue=new ArrayDeque<>();
        int offset;
        void enqueue(BlockPos pos){queue.add(pos.immutable());setDirty();}
        public CompoundTag save(CompoundTag t){
            t.putLongArray("Queue",queue.stream().mapToLong(BlockPos::asLong).toArray());t.putInt("Offset",offset);return t;
        }
        static Jobs load(CompoundTag t){
            var jobs=new Jobs();for(long p:t.getLongArray("Queue"))jobs.enqueue(BlockPos.of(p));
            jobs.offset=t.getInt("Offset");return jobs;
        }
        void run(ServerLevel l){
            if(queue.isEmpty())return;
            var pos=queue.peek();
            if(!l.hasChunkAt(pos)){
                if(queue.size()>1&&l.getGameTime()%40==0){queue.add(queue.remove());offset=0;setDirty();}
                return;
            }
            int y=l.getMinBuildHeight()+offset;var p=new BlockPos.MutableBlockPos();
            if(offset%32==0)Srp.biome(l,new BlockPos(pos.getX(),y+16,pos.getZ()));
            for(int i=0;i<2&&y+i<l.getMaxBuildHeight();i++)for(int x=-16;x<=16;x++)for(int z=-16;z<=16;z++){
                p.set(pos.getX()+x,y+i,pos.getZ()+z);
                if(!l.hasChunkAt(p))continue;
                var state=l.getBlockState(p);if(state.isAir()||state.hasBlockEntity())continue;
                var key=ForgeRegistries.BLOCKS.getKey(state.getBlock());
                if(key==null||!key.getNamespace().equals("srparasites"))continue;
                String id=key.getPath();Block clean=null;
                if(id.startsWith("infestedstain")||id.startsWith("parasitestain"))clean=Blocks.DIRT;
                else if(id.startsWith("infestedtrunk")||id.startsWith("parasitetrunk"))clean=Blocks.OAK_LOG;
                else if(id.startsWith("infestedrubble")||id.startsWith("parasiterubble"))clean=Blocks.STONE;
                else if(id.equals("infestremain")||id.startsWith("infestedbush")||id.startsWith("parasitebush")||
                    id.startsWith("parasitemouth")||id.startsWith("parasitecanister")||id.startsWith("parasitethin"))clean=Blocks.AIR;
                if(clean!=null)l.setBlockAndUpdate(p.immutable(),Srp.restore(l,p,clean));
            }
            offset+=2;
            if(offset>=l.getHeight()){queue.remove();offset=0;}
            setDirty();
        }
    }
}
