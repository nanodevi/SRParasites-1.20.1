package local.srp;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

// Server-side extension API. SavedData and mutable collections stay inside SRP.
// Call level operations on the server thread. Thresholds and families are read-only.
public final class SrpApi {
    private SrpApi() {}
    public static int version(){return 1;}
    public record Evolution(int phase,int points,int nextThreshold,long cooldownTicks,boolean preventGain,boolean preventLoss){}
    public record Node(BlockPos position,int tier){}

    public static int threshold(int phase){return Catalog.phases.get(phase).threshold();}
    public static String family(String path){
        var mob=Catalog.mobs.get(path);
        return mob==null?"":mob.family();
    }
    public static Evolution evolution(ServerLevel level) {
        var d=Progress.get(level);
        return new Evolution(d.phase,d.points,d.nextThreshold(),Math.max(0,d.cooldown-level.getGameTime()),d.preventGain,d.preventLoss);
    }
    public static boolean addPoints(ServerLevel level,int amount) {
        return Progress.get(level).change(level,amount,false);
    }
    // Only a scripted purification can bypass cooldown, scaling and the loss switch.
    public static boolean purifyPoints(ServerLevel level,int amount) {
        if(amount<0)throw new IllegalArgumentException("Purification amount cannot be negative");
        var d=Progress.get(level);
        if(amount==0||d.phase==-2)return false;
        d.cooldown=0;
        return d.change(level,-amount,true);
    }
    public static void finishEvolution(ServerLevel level) {
        var d=Progress.get(level);
        if(d.phase==-2)return;
        d.setPoints(level,0);
        d.preventGain=true;
        d.setDirty();
    }
    public static List<Node> nodes(ServerLevel level) {
        return Nodes.get(level).hearts.stream().filter(h->!h.colony)
            .map(h->new Node(h.pos,h.tier(level))).toList();
    }
    public static void clearNodes(ServerLevel level) {
        var nodes=Nodes.get(level);
        for(var h:List.copyOf(nodes.hearts)){
            if(h.colony)continue;
            if(level.hasChunkAt(h.pos)&&level.getBlockState(h.pos).is(SRP.block("biomeheart")))
                level.removeBlock(h.pos,false);
            else nodes.remove(level,h.pos);
        }
    }
    public static void restoreBiomes(ServerLevel level,BlockPos center,int radius) {
        Nodes.get(level).change(level,center,radius,false);
    }
    public static BlockState restoreBlock(ServerLevel level,BlockPos pos,Block fallback) {
        return Nodes.get(level).restore(level,pos,fallback);
    }
}
