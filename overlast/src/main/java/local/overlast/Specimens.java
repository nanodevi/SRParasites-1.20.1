package local.overlast;

import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;

// CGM used stacks of several hundred. Consume from inventory atomically at a vanilla workbench.
public final class Specimens {
    record Cost(String item,int count){}
    static final Map<String,List<Cost>> recipes=Map.of(
        "specimen_farm",List.of(new Cost("overlast:crops",640),new Cost("minecraft:pumpkin",192)),
        "specimen_cell",List.of(new Cost("overlast:boss_chip",8),new Cost("srparasites:lurecomponent4",64),
            new Cost("srparasites:lurecomponent5",32),new Cost("srparasites:lurecomponent6",32)),
        "specimen_infect",List.of(new Cost("srparasites:parasitesapling_flowertall",16),new Cost("srparasites:parasiterubble_stone",320),
            new Cost("srparasites:parasitestain_dirt",320),new Cost("srparasites:parasitethin_treebase",32),
            new Cost("srparasites:parasitecanister_lump",32),new Cost("srparasites:parasitestain_feeler",320),
            new Cost("srparasites:parasitemouth",32),new Cost("srparasites:parasiterubble_bone",64)),
        "final_specimen",List.of(new Cost("overlast:specimen_cell",1),new Cost("overlast:specimen_farm",1),new Cost("overlast:specimen_infect",1))
    );
    static final List<Cost> alternative=List.of(new Cost("srparasites:infestedrubble",384),new Cost("srparasites:infestedstain",640),
        new Cost("srparasites:infestedtrunk",48),new Cost("srparasites:assimilated_flesh",64));
    @SubscribeEvent public static void interact(PlayerInteractEvent.RightClickBlock e){
        if(e.getHand()!=InteractionHand.MAIN_HAND||!e.getEntity().isShiftKeyDown()||!e.getLevel().getBlockState(e.getPos()).is(Blocks.CRAFTING_TABLE))return;
        var key=ForgeRegistries.ITEMS.getKey(e.getItemStack().getItem());if(key==null)return;
        String result=switch(key.toString()){
            case "overlast:crops" -> "specimen_farm";
            case "overlast:boss_chip" -> "specimen_cell";
            case "srparasites:parasitesapling_flowertall","srparasites:infestedrubble" -> "specimen_infect";
            case "overlast:specimen_cell" -> "final_specimen";
            default -> "";
        };
        if(result.isEmpty())return;
        e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
        if(e.getEntity() instanceof ServerPlayer p)craft(p,result,key.equals(Srp.key("infestedrubble"))?alternative:recipes.get(result));
    }
    static boolean craft(ServerPlayer p,String result,List<Cost> costs){
        var inv=p.getInventory();var plan=new LinkedHashMap<ItemStack,Integer>();
        for(Cost c:costs){
            var item=ForgeRegistries.ITEMS.getValue(ResourceLocation.parse(c.item));
            if(item==null||item==Items.AIR)return false;
            int left=c.count;
            for(ItemStack stack:inv.items)if(stack.is(item)&&!stack.hasTag()){
                int take=Math.min(stack.getCount(),left);
                plan.put(stack,take);left-=take;
                if(left==0)break;
            }
            if(left!=0){
                p.sendSystemMessage(Component.translatable("message.overlast.missing",item.getDescription(),left));return false;
            }
        }
        plan.forEach(ItemStack::shrink);
        give(p,new ItemStack(OverLast.item(result)));inv.setChanged();return true;
    }
    static void give(ServerPlayer p,ItemStack stack){if(!p.addItem(stack))p.drop(stack,false);}
}
