package local.srp;

import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.*;
import java.util.*;

class InfectedBlock extends Block {
    final String id;
    static final List<String> lures=List.of("one","two","three","four","five","six","seven","eight","nine","ten");
    private static final int[] LURE_LOSS={0,10,20,50,500,4000,80000,350000,6250000,50000000,72000000};
    private static final int[] LURE_SCENT={0,1,1,1,2,3,4,5,6,7,8};
    static boolean thin(String id){return id.equals("tunnel")||id.startsWith("gore")||id.contains("bush")||id.startsWith("web")||id.contains("sapling")||id.contains("fog")||id.contains("thin");}
    static Properties props(String id){
        Properties p=Properties.of().strength(id.endsWith("heart")?60:id.contains("stain")?.7f:2.2f).sound(SoundType.WART_BLOCK);
        if(id.startsWith("web_")||id.equals("tunnel")||id.startsWith("infested")||id.startsWith("parasitecanister"))p.randomTicks();
        if(id.startsWith("evolutionlure")||id.equals("biomepurifier")||thin(id))p.noOcclusion();
        if(thin(id))p.noCollission().instabreak();
        if(id.endsWith("heart")||id.startsWith("evolutionlure"))p.lightLevel(st->6);
        return p;
    }
    InfectedBlock(String id){super(props(id));this.id=id;}
    public VoxelShape getShape(BlockState state,BlockGetter l,BlockPos b,CollisionContext ctx){
        if(id.equals("tunnel"))return box(0,0,0,16,2,16);
        if(id.startsWith("evolutionlure")||id.startsWith("gore"))return box(0,0,0,16,6,16);
        if(id.endsWith("slab_bottom"))return box(0,0,0,16,8,16);
        return super.getShape(state,l,b,ctx);
    }
    static boolean infest(ServerLevel s,BlockPos b){
        if(!Settings.INFESTATION.get()||!s.hasChunkAt(b)||!s.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING))return false;
        BlockState state=s.getBlockState(b);
        if(state.hasBlockEntity()||!state.getFluidState().isEmpty())return false;
        String type=state.is(BlockTags.DIRT)?"infestedstain":state.is(BlockTags.LOGS)?"infestedtrunk":
          state.is(Blocks.STONE)||state.is(Blocks.COBBLESTONE)||state.is(Blocks.DEEPSLATE)?"infestedrubble":null;
        if(type==null||!s.setBlockAndUpdate(b,SRP.block(type).defaultBlockState()))return false;
        Nodes.get(s).remember(b,state);return true;
    }
    static int purify(ServerLevel s,BlockPos b,int r){
        int n=0;
        for(var p:BlockPos.betweenClosed(b.offset(-r,-r,-r),b.offset(r,r,r))){
            if(!s.hasChunkAt(p)||!(s.getBlockState(p).getBlock() instanceof InfectedBlock ib))continue;
            Block clean=switch(ib.id){case "infestedrubble"->Blocks.STONE;case "infestedtrunk"->Blocks.OAK_LOG;case "infestedstain"->Blocks.DIRT;default->null;};
            if(clean!=null&&s.setBlockAndUpdate(p,Nodes.get(s).restore(s,p,clean)))n++;
        }
        Nodes.get(s).change(s,b,r,false);
        if(n>0)Progress.get(s).change(s,-n*5,false);
        return n;
    }
    public void onPlace(BlockState state,Level l,BlockPos p,BlockState old,boolean moving){
        super.onPlace(state,l,p,old,moving);
        if(!old.is(this)&&l instanceof ServerLevel s&&(id.equals("biomeheart")||id.equals("colonyheart")))Nodes.get(s).add(s,p,id.equals("colonyheart"));
    }
    public void onRemove(BlockState state,Level l,BlockPos p,BlockState next,boolean moving){
        super.onRemove(state,l,p,next,moving);
        if(next.is(this)||!(l instanceof ServerLevel s))return;
        if(id.equals("biomeheart")||id.equals("colonyheart"))Nodes.get(s).remove(s,p);
        if(id.startsWith("infested")&&Nodes.get(s).states.remove(p.asLong())!=null)Nodes.get(s).setDirty();
    }
    public void randomTick(BlockState state,ServerLevel s,BlockPos pos,RandomSource random){
        if(id.equals("tunnel")){
            if(s.getDifficulty()==net.minecraft.world.Difficulty.PEACEFUL||!s.hasChunksAt(pos.offset(-3,-3,-3),pos.offset(3,3,3)))return;
            if(!s.getEntitiesOfClass(Parasite.class,new net.minecraft.world.phys.AABB(pos).inflate(1),p->p.id.equals("buglin")).isEmpty()||!Ecology.room(s,pos,11))return;
            var larva=Ecology.spawn(s,"buglin",net.minecraft.world.phys.Vec3.atBottomCenterOf(pos));
            if(larva!=null)larva.getEntityData().set(Parasite.BURIED,50);
            return;
        }
        if(id.startsWith("web_")||id.equals("parasitecanister_cyst")&&s.isEmptyBlock(pos.below())){
            s.removeBlock(pos,false);return;
        }
        if(!id.startsWith("infested")||!random.nextBoolean())return;
        var next=pos.offset(random.nextInt(3)-1,random.nextInt(3)-1,random.nextInt(3)-1);
        if(s.hasChunkAt(next)&&s.isEmptyBlock(next.above())&&!s.getEntitiesOfClass(Parasite.class,new net.minecraft.world.phys.AABB(next).inflate(24),e->e.info.family().equals("nexus")).isEmpty())infest(s,next);
    }
    public void stepOn(Level level,BlockPos pos,BlockState state,Entity e){
        if(!level.isClientSide&&e instanceof LivingEntity v&&!Parasite.kin(e)&&id.startsWith("infested")&&e.tickCount%20==0)v.hurt(level.damageSources().magic(),2);
    }
    public void entityInside(BlockState st,Level level,BlockPos pos,Entity e){
        if(id.startsWith("web")&&!Parasite.kin(e)){
            e.makeStuckInBlock(st,new net.minecraft.world.phys.Vec3(.25,.05,.25));
            if(!level.isClientSide&&e instanceof LivingEntity v&&v.tickCount%20==0&&!id.endsWith("one"))
                v.hurt(level.damageSources().cactus(),id.endsWith("two")?4:8);
        }
    }
    private boolean useLure(ServerLevel s,BlockPos pos,Player p,Progress d){
        if(!Settings.EVOLUTION.get()||d.phase==-2||!p.mayBuild()||p.isSpectator())return false;
        int tier=lures.indexOf(id.substring("evolutionlure_".length()))+1;
        if(tier==0)return false;
        var corners=List.of(pos.offset(-3,0,-3),pos.offset(3,0,-3),pos.offset(-3,0,3),pos.offset(3,0,3));
        if(!corners.stream().allMatch(s::hasChunkAt))return false;
        boolean array=corners.stream().allMatch(at->s.getBlockState(at).getBlock() instanceof InfectedBlock b
            &&b.id.startsWith("evolutionlure_"));
        if(array){
            // Five lures reduce points. Never consume the pattern for a blocked loss.
            if(!d.change(s,-LURE_LOSS[tier],false))return false;
            for(var corner:corners)s.removeBlock(corner,false);
            Scent.lure(s,p,LURE_SCENT[tier]);
            var bolt=EntityType.LIGHTNING_BOLT.create(s);
            if(bolt!=null){
                bolt.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
                bolt.setVisualOnly(true);
                s.addFreshEntity(bolt);
            }
        }else{
            // A single lure sets the duration, it does not also subtract points.
            if(d.phase<0)return false;
            d.cooldown=s.getGameTime()+20L*Catalog.phases.get(tier).lure();
            d.setDirty();
        }
        s.removeBlock(pos,false);
        return true;
    }
    public InteractionResult use(BlockState state,Level level,BlockPos pos,Player p,InteractionHand hand,BlockHitResult hit){
        if(!id.startsWith("evolutionlure_")&&!id.equals("biomepurifier"))return InteractionResult.PASS;
        if(id.startsWith("evolutionlure_")&&(hand!=InteractionHand.MAIN_HAND||!p.getMainHandItem().isEmpty()))return InteractionResult.PASS;
        if(level instanceof ServerLevel s){
            Progress d=Progress.get(s);
            if(id.startsWith("evolutionlure_")){
                if(!useLure(s,pos,p,d)){
                    p.displayClientMessage(d.info(s),true);
                    return InteractionResult.FAIL;
                }
            }else purify(s,pos,5);
            p.displayClientMessage(d.info(s),true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
