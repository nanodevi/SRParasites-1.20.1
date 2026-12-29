package local.overlast;

import com.google.gson.JsonObject;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

final class Refill extends ShapelessRecipe {
    private Refill(ShapelessRecipe recipe){
        super(recipe.getId(),recipe.getGroup(),recipe.category(),recipe.getResultItem(RegistryAccess.EMPTY),recipe.getIngredients());
    }
    public RecipeSerializer<?> getSerializer(){return OverLast.REFILL.get();}
    static ItemStack bottle(CraftingContainer inv){
        for(int i=0;i<inv.getContainerSize();i++)if(inv.getItem(i).getItem() instanceof Gear.Bottle)return inv.getItem(i);
        return ItemStack.EMPTY;
    }
    public boolean matches(CraftingContainer inv,Level l){
        return super.matches(inv,l)&&Gear.Bottle.sips(bottle(inv))<6&&Gear.Bottle.durability(bottle(inv))>0;
    }
    public ItemStack assemble(CraftingContainer inv,RegistryAccess registry){
        ItemStack old=bottle(inv);
        return Gear.Bottle.fill(super.assemble(inv,registry),Math.min(Gear.Bottle.sips(old)+2,6),Gear.Bottle.durability(old));
    }
    static final class Serializer implements RecipeSerializer<Refill>{
        public Refill fromJson(ResourceLocation id,JsonObject obj){return new Refill(RecipeSerializer.SHAPELESS_RECIPE.fromJson(id,obj));}
        public Refill fromNetwork(ResourceLocation id,FriendlyByteBuf buf){return new Refill(RecipeSerializer.SHAPELESS_RECIPE.fromNetwork(id,buf));}
        public void toNetwork(FriendlyByteBuf buf,Refill recipe){RecipeSerializer.SHAPELESS_RECIPE.toNetwork(buf,recipe);}
    }
}
