package local.srp;

import java.util.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.common.*;
import net.minecraftforge.event.entity.*;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.*;
import net.minecraft.core.registries.Registries;

@Mod(SRP.ID)
public final class SRP {
    public static final String ID="srparasites";
    static final DeferredRegister<EntityType<?>> TYPES=DeferredRegister.create(ForgeRegistries.ENTITY_TYPES,ID);
    static final DeferredRegister<Item> ITEMS=DeferredRegister.create(ForgeRegistries.ITEMS,ID);
    static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(ForgeRegistries.BLOCKS,ID);
    static final DeferredRegister<MobEffect> EFFECTS=DeferredRegister.create(ForgeRegistries.MOB_EFFECTS,ID);
    static final DeferredRegister<Potion> POTIONS=DeferredRegister.create(ForgeRegistries.POTIONS,ID);
    static final Map<String,RegistryObject<Potion>> potions=new LinkedHashMap<>();
    static final DeferredRegister<SoundEvent> SOUNDS=DeferredRegister.create(ForgeRegistries.SOUND_EVENTS,ID);
    static final DeferredRegister<CreativeModeTab> TABS=DeferredRegister.create(Registries.CREATIVE_MODE_TAB,ID);
    static final Map<String,RegistryObject<EntityType<Parasite>>> mobs=new LinkedHashMap<>();
    static final Map<String,RegistryObject<EntityType<Payload>>> aux=new LinkedHashMap<>();
    static final RegistryObject<EntityType<Tendril>> TENDRIL=TYPES.register("tendril",()->
        EntityType.Builder.of(Tendril::new,MobCategory.MISC).sized(1,1).clientTrackingRange(8).build(ID+":tendril"));
    static final Map<String,RegistryObject<SoundEvent>> sounds=new HashMap<>();
    static final Map<String,RegistryObject<MobEffect>> effects=new HashMap<>();
    static final Map<String,RegistryObject<Block>> blocks=new LinkedHashMap<>();
    static final Map<String,RegistryObject<Item>> items=new LinkedHashMap<>();
    static final DeferredRegister<BlockEntityType<?>> TILES=DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES,ID);
    static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(ForgeRegistries.MENU_TYPES,ID);
    static final RegistryObject<BlockEntityType<Cyst.Storage>> STORAGE=TILES.register("canisteractive",()->BlockEntityType.Builder.of(Cyst.Storage::new,block("canisteractive")).build(null));
    static final RegistryObject<BlockEntityType<Cyst.Nidus>> NIDUS=TILES.register("dodn",()->BlockEntityType.Builder.of(Cyst.Nidus::new,block("dodn")).build(null));
    static final RegistryObject<MenuType<Cyst.Menu>> CYST_MENU=MENUS.register("canisteractive",()->new MenuType<>(Cyst.Menu::new,net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));
    static ResourceLocation key(String s){return ResourceLocation.fromNamespaceAndPath(ID,s);}
    static MobEffect effect(String id){return effects.get(id).get();}
    static Item item(String id){return items.get(id).get();}
    static Block block(String id){return blocks.get(id).get();}
    static SoundEvent sound(String id){return sounds.containsKey(id)?sounds.get(id).get():null;}
    public SRP(FMLJavaModLoadingContext context){
        IEventBus bus=context.getModEventBus();
        context.registerConfig(net.minecraftforge.fml.config.ModConfig.Type.SERVER,Settings.SPEC,"srparasites-server.toml");
        Set<String> customEggs=new HashSet<>();
        for(var r:Catalog.table("eggs"))customEggs.add(r[0]);
        for(var m:Catalog.mobs.values()){
            String id=m.id();
            var layout=Catalog.parts.get(id);
            var type=TYPES.register(id,()->EntityType.Builder.<Parasite>of((t,l)->layout==null?new Parasite(t,l,m):new MultipartParasite(t,l,m,layout),MobCategory.MONSTER)
                .sized(m.width(),m.height()).clientTrackingRange(10).build(ID+":"+id));
            mobs.put(id,type);
            items.put(id+"_spawn_egg",ITEMS.register(id+"_spawn_egg",()->new ForgeSpawnEggItem(type,customEggs.contains(id)?0xffffff:m.primary(),customEggs.contains(id)?0xffffff:m.secondary(),new Item.Properties())));
        }
        for(String id:Catalog.projectiles)if(!id.equals("tendril"))aux.put(id,TYPES.register(id,()->EntityType.Builder.<Payload>of((t,l)->new Payload(t,l,id),MobCategory.MISC)
            .sized(.3f,.3f).clientTrackingRange(8).updateInterval(2).build(ID+":"+id)));
        for(var r:Catalog.table("sounds"))sounds.put(r[0],SOUNDS.register(r[0],()->SoundEvent.createVariableRangeEvent(key(r[0]))));
        for(var r:Catalog.table("effects"))effects.put(r[0],EFFECTS.register(r[0],()->new Disease(r[0])));
        for(var r:Catalog.table("potions"))potions.put(r[2],POTIONS.register(r[2],()->new Potion("srparasites."+r[0],new MobEffectInstance(effect(r[0]),Catalog.i(r[1])))));
        for(var r:Catalog.table("items"))items.put(r[0],ITEMS.register(r[0],()->Equipment.make(r[0])));
        for(var r:Catalog.table("blocks")){
            String id=r[0];
            RegistryObject<Block> b=BLOCKS.register(id,()->id.equals("canisteractive")||id.equals("dodn")?new Cyst(id):new InfectedBlock(id));
            blocks.put(id,b);
            items.put(id,ITEMS.register(id,()->new BlockItem(b.get(),new Item.Properties())));
        }
        TABS.register("parasites",()->CreativeModeTab.builder().title(Component.translatable("itemGroup.srparasites"))
            .icon(()->new ItemStack(item("itemtab"))).displayItems((params,out)->{
                items.values().forEach(x->out.accept(x.get()));
                for(var item:List.of(Items.POTION,Items.SPLASH_POTION,Items.LINGERING_POTION,Items.TIPPED_ARROW))
                    for(var potion:potions.values())out.accept(PotionUtils.setPotion(new ItemStack(item),potion.get()));
            }).build());
        TILES.register(bus);MENUS.register(bus);
        TYPES.register(bus);ITEMS.register(bus);BLOCKS.register(bus);EFFECTS.register(bus);POTIONS.register(bus);SOUNDS.register(bus);TABS.register(bus);
        bus.addListener(this::attributes);
        bus.addListener(this::placements);
        MinecraftForge.EVENT_BUS.register(Ecology.class);
        MinecraftForge.EVENT_BUS.register(Disease.class);
        MinecraftForge.EVENT_BUS.register(Nodes.class);
    }
    private void attributes(EntityAttributeCreationEvent e){
        e.put(TENDRIL.get(),Monster.createMonsterAttributes().build());
        mobs.forEach((id,t)->e.put(t.get(),Parasite.attributes(Catalog.mobs.get(id)).build()));
    }
    private void placements(SpawnPlacementRegisterEvent e){
        mobs.forEach((id,t)->e.register(t.get(),SpawnPlacements.Type.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            (type,level,reason,pos,random)->{
                var s=level.getLevel();
                if(reason==MobSpawnType.NATURAL&&!Ecology.naturalAllowed(s,id))return false;
                return Progress.get(s).phase>=8
                    ?Monster.checkAnyLightMonsterSpawnRules(type,level,reason,pos,random)
                    :Monster.checkMonsterSpawnRules(type,level,reason,pos,random);
            },SpawnPlacementRegisterEvent.Operation.REPLACE));
    }
}
