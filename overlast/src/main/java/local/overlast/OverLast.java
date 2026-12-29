package local.overlast;

import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.block.*;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.*;

@Mod(OverLast.ID)
public final class OverLast {
    static final String ID="overlast";
    static ResourceLocation key(String id){return ResourceLocation.fromNamespaceAndPath(ID,id);}
    static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(ForgeRegistries.BLOCKS,ID);
    static final DeferredRegister<Item> ITEMS=DeferredRegister.create(ForgeRegistries.ITEMS,ID);
    static final DeferredRegister<MobEffect> EFFECTS=DeferredRegister.create(ForgeRegistries.MOB_EFFECTS,ID);
    static final DeferredRegister<Potion> POTIONS=DeferredRegister.create(ForgeRegistries.POTIONS,ID);
    static final DeferredRegister<Enchantment> ENCHANTS=DeferredRegister.create(ForgeRegistries.ENCHANTMENTS,ID);
    static final DeferredRegister<CreativeModeTab> TABS=DeferredRegister.create(Registries.CREATIVE_MODE_TAB,ID);
    static final DeferredRegister<EntityType<?>> TYPES=DeferredRegister.create(ForgeRegistries.ENTITY_TYPES,ID);
    static final DeferredRegister<RecipeSerializer<?>> RECIPES=DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS,ID);
    static final Map<String,RegistryObject<Item>> items=new LinkedHashMap<>();
    static final Map<String,RegistryObject<Block>> blocks=new LinkedHashMap<>();
    static final Map<String,RegistryObject<MobEffect>> effects=new LinkedHashMap<>();
    static final RegistryObject<Enchantment> KILLER=ENCHANTS.register("srpkiller",Killer::new);
    static final RegistryObject<EntityType<Gear.Spear>> SPEAR=TYPES.register("ice_spear",()->
        EntityType.Builder.<Gear.Spear>of(Gear.Spear::new,MobCategory.MISC).sized(.25f,.25f)
        .clientTrackingRange(4).updateInterval(2).build("overlast:ice_spear"));
    static final RegistryObject<RecipeSerializer<Refill>> REFILL=RECIPES.register("canteen_shapeless",Refill.Serializer::new);
    static Item item(String id){return items.get(id).get();}
    static Block block(String id){return blocks.get(id).get();}
    static MobEffect effect(String id){return effects.get(id).get();}
    static void give(LivingEntity e,String id,int ticks,int level){
        e.addEffect(new MobEffectInstance(effect(id),ticks,level,false,false,true));
    }

    public OverLast(FMLJavaModLoadingContext context){
        var bus=context.getModEventBus();
        bus.addListener((net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent event)->Srp.checkApi());
        context.registerConfig(ModConfig.Type.SERVER,Config.SERVER);
        context.registerConfig(ModConfig.Type.CLIENT,Config.CLIENT);
        for(String name:("red_leaves yellow_leaves orange_leaves blue_leaves brown_leaves blockpurifier winter_core summer_core "+
            "specimen_farm specimen_cell specimen_infect final_specimen crops").split(" ")){
            RegistryObject<Block> ref=BLOCKS.register(name,()->new Device(name));
            blocks.put(name,ref);
            items.put(name,ITEMS.register(name,()->new BlockItem(ref.get(),new Item.Properties())));
        }
        for(String name:("beef_pickaxe wooden_sword_plus baseball_pole chocolate_smoothie ice_spear pollute_bowl_herbal "+
            "bowl_herbal melon_ice drinking_potion drinking_potion_1 drinking_potion_2 drinking_potion_3 injected_potion "+
            "ice_sucker dumpling evo_device boss_chip").split(" ")){
            items.put(name,ITEMS.register(name,()->Gear.make(name)));
        }
        registerEffect("heat_radiation",0xff4500,600,true);
        registerEffect("over_heating",0xe2110c,600,true);
        registerEffect("hypothermia",0x00bfff,1800,true);
        registerEffect("frosty",0x000080,600,true);
        registerEffect("parasites_purify",0xfffacd,1800,false);
        registerEffect("parasites_infect",0xc71585,600,true);
        registerEffect("cool",0x87ceeb,600,false);
        registerEffect("fortunate",0xdc143c,600,false);
        registerEffect("evil",0x1c1c1c,600,true);
        TABS.register("overlast",()->CreativeModeTab.builder().title(Component.translatable("itemGroup.overlast"))
            .icon(()->new ItemStack(item("evo_device"))).displayItems((params,out)->{
                items.forEach((id,ref)->{
                    ItemStack stack=new ItemStack(ref.get());
                    if(id.equals("wooden_sword_plus"))stack.enchant(Enchantments.SHARPNESS,18);
                    if(id.equals("baseball_pole"))stack.enchant(Enchantments.KNOCKBACK,10);
                    out.accept(stack);
                });
                for(var p:POTIONS.getEntries())for(Item i:List.of(Items.POTION,Items.SPLASH_POTION,Items.LINGERING_POTION,Items.TIPPED_ARROW))
                    out.accept(PotionUtils.setPotion(new ItemStack(i),p.get()));
            }).build());
        BLOCKS.register(bus); ITEMS.register(bus); EFFECTS.register(bus); POTIONS.register(bus);
        ENCHANTS.register(bus); TABS.register(bus); TYPES.register(bus); RECIPES.register(bus);
        Sync.register();
        MinecraftForge.EVENT_BUS.register(Survival.class);
        MinecraftForge.EVENT_BUS.register(CalendarData.class);
        MinecraftForge.EVENT_BUS.register(Battle.class);
        MinecraftForge.EVENT_BUS.register(Specimens.class);
    }

    static void registerEffect(String id,int color,int duration,boolean harmful){
        effects.put(id,EFFECTS.register(id,()->new Status(id,color,harmful)));
        POTIONS.register(id,()->new Potion("overlast."+id,new MobEffectInstance(effect(id),duration)));
    }

    static class Status extends MobEffect {
        final String id;
        Status(String id,int color,boolean harmful){
            super(harmful?MobEffectCategory.HARMFUL:MobEffectCategory.BENEFICIAL,color);
            this.id=id;
            if(id.equals("frosty")||id.equals("hypothermia"))addAttributeModifier(Attributes.MOVEMENT_SPEED,
                UUID.nameUUIDFromBytes(("overlast:"+id).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString(),
                id.equals("frosty")?-.05:-.1,AttributeModifier.Operation.MULTIPLY_TOTAL);
        }
        @Override public boolean isDurationEffectTick(int ticks,int amp){return id.equals("frosty")||id.equals("hypothermia");}
        @Override public void applyEffectTick(LivingEntity e,int amp){
            if(e instanceof net.minecraft.server.level.ServerPlayer p)p.causeFoodExhaustion((amp+1)*(id.equals("frosty")?.01f:.005f));
        }
    }
    static class Killer extends Enchantment {
        Killer(){super(Rarity.VERY_RARE,EnchantmentCategory.WEAPON,new EquipmentSlot[]{EquipmentSlot.MAINHAND});}
        public int getMaxLevel(){return 3;}
        public int getMinCost(int lvl){return 16+5*lvl;}
        public int getMaxCost(int lvl){return 21+5*lvl;}
        protected boolean checkCompatibility(Enchantment e){return e!=Enchantments.SWEEPING_EDGE&&super.checkCompatibility(e);}
    }
}
