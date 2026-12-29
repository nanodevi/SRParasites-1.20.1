package local.overlast;

import local.srp.SrpApi;

import java.nio.file.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.level.BlockEvent;
import static local.overlast.OverLast.*;

@Mod.EventBusSubscriber(modid=ID,value=Dist.CLIENT)
public class Validation {
    static final String NAME="OverLastValidation";
    static final boolean enabled=Boolean.getBoolean("overlast.test");
    static boolean opened,reload,cleared,toggled;
    static volatile boolean done,failed,shot,clientOK;
    static volatile int tick;
    static int wait;
    static BlockPos at;
    static Mob cow;
    static void note(String s){System.out.println("[OVERLAST] "+s);}
    static void check(boolean ok,String s){if(!ok)throw new AssertionError(s);note("OK "+s);}
    static void fail(Throwable e){failed=true;note("FAILED "+e);e.printStackTrace();}
    @SubscribeEvent public static void client(TickEvent.ClientTickEvent e){
        if(!enabled||e.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();
        if(done||failed){if(++wait>35)mc.stop();return;}
        try{
            if(!opened&&mc.screen instanceof TitleScreen&&mc.getOverlay()==null){
                opened=true;reload=Files.isRegularFile(Path.of("saves",NAME,"level.dat"));note("Title screen, reload="+reload);
                var flows=mc.createWorldOpenFlows();
                if(reload)flows.loadLevel(mc.screen,NAME);
                else flows.createFreshLevel(NAME,new LevelSettings(NAME,GameType.CREATIVE,false,Difficulty.NORMAL,true,new GameRules(),WorldDataConfiguration.DEFAULT),
                    new WorldOptions(19529L,false,false),WorldPresets::createNormalWorldDimensions);
            }
            if(mc.player==null||mc.level==null||mc.screen!=null||tick<25)return;
            if(!clientOK){
                int count=0;
                for(var ref:ITEMS.getEntries()){
                    ItemStack s=new ItemStack(ref.get());
                    if(mc.getItemRenderer().getModel(s,mc.level,mc.player,0)==mc.getModelManager().getMissingModel()||
                        s.getHoverName().getString().contains(".overlast."))throw new AssertionError("client model or translation "+ref.getId());
                    count++;
                }
                check(count==30,"30 item/block models and names");
                for(var ref:POTIONS.getEntries())for(var i:List.of(Items.POTION,Items.LINGERING_POTION,Items.SPLASH_POTION,Items.TIPPED_ARROW)){
                    var s=PotionUtils.setPotion(new ItemStack(i),ref.get());
                    if(s.getHoverName().getString().contains(".overlast."))throw new AssertionError("potion text "+s.getHoverName());
                }
                check(POTIONS.getEntries().size()==9,"36 potion forms with localized names");
                check(mc.getEntityRenderDispatcher().getRenderer(SPEAR.get().create(mc.level))!=null,"ice spear renderer");
                clientOK=true;
            }
            if(!toggled&&tick>55){
                toggled=true;
                boolean old=Client.visible;
                KeyMapping.click(Client.toggle.getKey());Client.tick(e);
                check(old!=Client.visible,"HUD key hides overlay");
                KeyMapping.click(Client.toggle.getKey());Client.tick(e);
                check(old==Client.visible,"HUD key restores overlay");
            }
            if(!cleared&&tick>72){mc.gui.getChat().clearMessages(true);cleared=true;}
            if(!shot&&tick>121&&Client.draws>0&&Client.state!=null&&Client.state.phase()==3){
                check(Client.state.points()==2345&&Client.state.nextThreshold()==20000,"HUD received server points and threshold");
                shot=true;note("HUD renders="+Client.draws+" "+Client.state);
                Screenshot.grab(mc.gameDirectory,"overlast.png",mc.getMainRenderTarget(),c->note("screenshot saved"));
            }
        }catch(Throwable t){fail(t);}
    }
    static ItemStack stack(String id){return new ItemStack(item(id));}
    static ItemStack srp(String id){return new ItemStack(ForgeRegistries.ITEMS.getValue(Srp.key(id)));}
    static void recipes(ServerLevel l,ServerPlayer p){
        var mgr=l.getRecipeManager();
        int n=0;
        for(var recipe:mgr.getRecipes())if(recipe.getId().getNamespace().equals(ID)){
            for(var ingredient:recipe.getIngredients())if(!ingredient.isEmpty()&&ingredient.getItems().length==0)
                throw new AssertionError("empty ingredient "+recipe.getId());
            n++;
        }
        check(n==19,"19 recipes loaded by server");
        var grid=new TransientCraftingContainer(p.inventoryMenu,2,2);
        grid.setItem(0,srp("evolutionlure_three"));grid.setItem(1,srp("ada_manducater_drop"));
        grid.setItem(2,srp("biomepurifier"));grid.setItem(3,stack("drinking_potion"));
        var first=(Refill)mgr.byKey(key("drinking_potion_1")).orElseThrow();
        check(first.matches(grid,l),"refill matches converted lure metadata");
        var output=first.assemble(grid,l.registryAccess());
        check(Gear.Bottle.sips(output)==2,"empty bottle + ingredients produces two doses");
        p.setGameMode(GameType.SURVIVAL);
        var data=Survival.stats(p);data.putFloat("sanity",60);
        output=output.finishUsingItem(l,p);
        check(data.getFloat("sanity")==70&&p.hasEffect(effect("parasites_purify"))&&Gear.Bottle.durability(output)==29,"drink +10 sanity and purify, durability 29");
        grid.setItem(3,output);
        var refill=(Refill)mgr.byKey(key("drinking_potion_1_2")).orElseThrow();
        var re=refill.assemble(grid,l.registryAccess());
        check(refill.matches(grid,l)&&Gear.Bottle.sips(re)==3&&Gear.Bottle.durability(re)==29,"refill preserves durability and partial doses");
        output=output.finishUsingItem(l,p);
        check(output.is(item("drinking_potion"))&&Gear.Bottle.durability(output)==28,"empty bottle returned");
        p.removeEffect(effect("parasites_purify"));p.setGameMode(GameType.CREATIVE);
        p.getInventory().clearContent();
        p.getInventory().setItem(0,stack("specimen_cell"));
        check(!Specimens.craft(p,"final_specimen",Specimens.recipes.get("final_specimen"))&&!p.getInventory().getItem(0).isEmpty(),"insufficient materials consume nothing");
        p.getInventory().setItem(1,stack("specimen_farm"));p.getInventory().setItem(2,stack("specimen_infect"));
        check(Specimens.craft(p,"final_specimen",Specimens.recipes.get("final_specimen"))&&p.getInventory().contains(stack("final_specimen")),"three specimens craft core");
        p.getInventory().clearContent();
    }
    static void survival(ServerLevel l,ServerPlayer p,CalendarData d){
        p.setGameMode(GameType.SURVIVAL);p.removeAllEffects();
        var data=Survival.stats(p);data.putFloat("sanity",60);data.putFloat("courage",40);
        var mob=Srp.spawn(l,"ada_longarms",at.offset(6,0,2),null);
        var hit=new LivingHurtEvent(p,l.damageSources().mobAttack(mob),10);
        MinecraftForge.EVENT_BUS.post(hit);
        check(hit.getAmount()==5&&data.getFloat("courage")==37,"adapted melee consumes 3 courage and halves damage");
        var fatal=new LivingHurtEvent(p,l.damageSources().mobAttack(mob),80);
        MinecraftForge.EVENT_BUS.post(fatal);
        check(fatal.getAmount()==0&&data.getFloat("courage")==4&&p.hasEffect(MobEffects.ABSORPTION),"courage prevents lethal hit");
        p.removeAllEffects();mob.discard();
        var boss=Srp.spawn(l,"anc_overlord",at.offset(-6,0,2),null);
        var drops=new LivingDropsEvent(boss,l.damageSources().playerAttack(p),new ArrayList<>(),0,true);
        MinecraftForge.EVENT_BUS.post(drops);
        check(drops.getDrops().stream().anyMatch(i->i.getItem().is(item("boss_chip")))&&
            drops.getDrops().stream().anyMatch(i->i.getItem().is(srp("lurecomponent6").getItem())&&i.getItem().getCount()==4),"ancient drop event: chip and tier VI components");
        boss.discard();
        var eaten=new LivingEntityUseItemEvent.Finish(p,new ItemStack(Items.COOKED_BEEF),32,ItemStack.EMPTY);
        MinecraftForge.EVENT_BUS.post(eaten);
        check(data.getFloat("sanity")==65,"food sanity from server configuration");
        stack("drinking_potion_3").finishUsingItem(l,p);
        check(data.getFloat("sanity")==50&&p.getEffect(effect("parasites_infect")).getAmplifier()==1,"concentrated infection flask");
        int age=p.tickCount;p.tickCount=20;data.putFloat("sanity",29);
        Survival.update(p);
        check(p.hasEffect(Srp.effect("coth"))&&p.hasEffect(MobEffects.DAMAGE_BOOST)&&p.getEffect(MobEffects.DAMAGE_BOOST).getAmplifier()==3,"low sanity infection and strength IV");
        p.tickCount=age;p.removeAllEffects();
        var crop=new BlockEvent.CropGrowEvent.Pre(l,at,Blocks.WHEAT.defaultBlockState());
        CalendarData.crops(crop);check(crop.getResult()==net.minecraftforge.eventbus.api.Event.Result.DENY,"winter blocks crop growth");
        d.set(3,0);CalendarData.crops(crop);
        check(crop.getResult()==net.minecraftforge.eventbus.api.Event.Result.ALLOW,"summer accelerates crop growth");
        d.set(1,0);p.setGameMode(GameType.CREATIVE);
        Config.needsClock.set(true);
        check((Sync.snapshot(p).flags()&1)==0,"clock setting hides evolution");
        p.setItemInHand(InteractionHand.OFF_HAND,srp("evclock"));
        check((Sync.snapshot(p).flags()&1)==1,"off-hand dirty clock reveals evolution");
        p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        Config.needsClock.set(false);
    }
    static void init(ServerLevel l,ServerPlayer p,CalendarData d){
        check(l.getServer().getWorldData().getLevelName().equals(NAME),"disposable validation world");
        if(reload&&p.getPersistentData().getBoolean("OverLastFrozenFixture")){
            check(d.state==3&&d.wave==2&&d.score==87&&d.origin.getY()==190,"battle and score persisted");
            check(Srp.phase(l)==3&&Srp.points(l)==2345,"SRP evolution persisted: "+Srp.phase(l)+"/"+Srp.points(l));
            check(Math.abs(Survival.stats(p).getFloat("sanity")-74)<.01,"player stats persisted");
            l.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2),"srpevolution toggle_evolutiongaining");
        }
        p.getPersistentData().remove("OverLastFrozenFixture");
        d.set(2,0);d.wave=0;d.timer=0;d.text=0;d.won=false;
        Device.jobs(l).queue.clear();Device.jobs(l).offset=0;
        l.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,l.getServer());
        l.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,l.getServer());
        l.getGameRules().getRule(GameRules.RULE_MOBGRIEFING).set(false,l.getServer());
        l.setDayTime(3200);l.setWeatherParameters(8000,0,false,false);
        at=new BlockPos(p.getBlockX(),190,p.getBlockZ());
        for(var v:l.getEntitiesOfClass(Mob.class,new AABB(at).inflate(180)))v.discard();
        for(var pos:BlockPos.betweenClosed(at.offset(-11,-2,-11),at.offset(11,7,11)))
            l.setBlockAndUpdate(pos.immutable(),pos.getY()==188?Blocks.COBBLESTONE.defaultBlockState():Blocks.AIR.defaultBlockState());
        p.teleportTo(l,at.getX()+.5,189,at.getZ()+.5,0,7);p.setGameMode(GameType.CREATIVE);p.removeAllEffects();
        l.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2),"srpevolution setpoints 2345");
        ValidationEvolution.run(l,p,d,reload);
        check(Srp.phase(l)==3&&Srp.points(l)==2345&&Srp.rate(3)==4,"SRP API 1, phase 3, 2345 P, +4 P/min");
        SrpApi.addPoints(l,4);check(Srp.points(l)==2349,"natural gain goes through SRP");
        SrpApi.purifyPoints(l,4);
        recipes(l,p);
        var cmd=l.getServer().getCommands();cmd.performPrefixedCommand(p.createCommandSourceStack().withPermission(2),"ol setseason winter");
        check(d.season==1,"/ol setseason winter");
        survival(l,p,d);
        var data=Survival.stats(p);data.putFloat("temperature",50);data.putFloat("sanity",74);data.putFloat("courage",26);
        l.setDayTime(16000);
        Survival.temperature(p,data,1);
        check(data.getFloat("temperature")<50,"outdoor winter night cools player");
        l.setBlockAndUpdate(at.above(3),Blocks.STONE.defaultBlockState());
        l.setBlockAndUpdate(at.offset(1,-1,0),Blocks.CAMPFIRE.defaultBlockState());
        data.putFloat("temperature",2);Survival.temperature(p,data,1);
        check(data.getFloat("temperature")>2,"shelter and campfire rewarm player");
        l.removeBlock(at.above(3),false);l.removeBlock(at.offset(1,-1,0),false);l.setDayTime(3200);
        d.day=3;d.lastDay=0;d.morning(l,1);check(d.season==2&&d.day==1,"natural winter to spring boundary");
        cmd.performPrefixedCommand(p.createCommandSourceStack().withPermission(2),"overlast setseason autumn");
        check(d.season==4,"/overlast setseason autumn");
        data.putFloat("temperature",50);
        var heart=at.offset(6,-1,5);
        l.setBlockAndUpdate(heart,ForgeRegistries.BLOCKS.getValue(Srp.key("biomeheart")).defaultBlockState());
        check(!Srp.nodes(l).isEmpty(),"node detector sees SRP biome heart");
        stack("evo_device").finishUsingItem(l,p);
        l.removeBlock(heart,false);check(Srp.nodes(l).isEmpty(),"removed node disappears");
        var infected=at.offset(-2,-2,0);
        l.setBlockAndUpdate(infected,ForgeRegistries.BLOCKS.getValue(Srp.key("infestedstain")).defaultBlockState());
        var dev=at.offset(2,-1,0);l.setBlockAndUpdate(dev,block("blockpurifier").defaultBlockState());
        l.getBlockState(dev).use(l,p,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(dev),Direction.UP,dev,false));
        check(l.isEmptyBlock(dev),"empty-hand purifier activates");
        cow=Srp.spawn(l,"sim_cow",at.offset(1,-1,1),null);cow.setNoAi(true);
        stack("injected_potion").finishUsingItem(l,p);
        check(cow.hasEffect(effect("parasites_purify")),"injection reaches assimilated cow");
        cow.removeEffect(effect("parasites_purify"));give(cow,"parasites_purify",38,0);
        p.addEffect(new MobEffectInstance(Srp.effect("coth"),600));give(p,"parasites_purify",60,0);
        Sync.send(p);
    }
    static void showcase(ServerLevel l,ServerPlayer p){
        for(var v:l.getEntitiesOfClass(Cow.class,new AABB(at).inflate(12)))v.discard();
        for(int x=-11;x<=11;x++)for(int z=-2;z<=11;z++)
            if(z!=0)l.setBlockAndUpdate(at.offset(x,-2,z),(z==3||z==4?Blocks.POLISHED_ANDESITE:Blocks.GRASS_BLOCK).defaultBlockState());
        String[] row={"winter_core","specimen_farm","specimen_cell","final_specimen","specimen_infect","blockpurifier","summer_core"};
        for(int i=0;i<row.length;i++)l.setBlockAndUpdate(at.offset(3-i,-1,4),block(row[i]).defaultBlockState());
        String[] leaves={"red_leaves","orange_leaves","yellow_leaves","brown_leaves","blue_leaves"};
        for(int i=0;i<5;i++){
            int x=8-4*i;
            for(int y=-1;y<3;y++)l.setBlockAndUpdate(at.offset(x,y,9),Blocks.OAK_LOG.defaultBlockState());
            for(int j=-2;j<=2;j++)for(int k=-2;k<=2;k++)for(int y=2;y<=4;y++)
                if(j*j+k*k+(y-2)*(y-2)<=6)l.setBlockAndUpdate(at.offset(x+j,y,9+k),block(leaves[i]).defaultBlockState());
        }
        String[] hand={"evo_device","drinking_potion_1","drinking_potion_2","drinking_potion_3","injected_potion","boss_chip","bowl_herbal","beef_pickaxe","ice_spear"};
        for(int i=0;i<hand.length;i++)p.getInventory().setItem(i,stack(hand[i]));
        p.getInventory().selected=5;
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(5));
    }
    static void battle(ServerLevel l,ServerPlayer p,CalendarData d){
        for(int i=-3;i<=3;i++)l.removeBlock(at.offset(i,-1,4),false);
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)l.setBlockAndUpdate(at.offset(x,-1,z),Blocks.IRON_BLOCK.defaultBlockState());
        l.setBlockAndUpdate(at,Blocks.BEACON.defaultBlockState());
        check(!Battle.valid(l,at,d,true),"ordinary beacon cannot trigger battle");
        l.setBlockAndUpdate(at.offset(2,-1,0),block("final_specimen").defaultBlockState());
        check(Battle.valid(l,at,d,true),"valid core and 3x3 beacon base");
        l.removeBlock(at,false);
        p.teleportTo(l,at.getX()+.5,190,at.getZ()-1.5,0,20);
        var beacon=new ItemStack(Items.BEACON);p.setItemInHand(InteractionHand.MAIN_HAND,beacon);
        p.gameMode.useItemOn(p,l,beacon,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atBottomCenterOf(at),Direction.UP,at.below(),false));
        check(d.state==3&&d.origin.equals(at),"Forge beacon placement starts final battle");
        int loops=0;
        while(d.wave==0&&++loops<1400)Battle.tick(l,d);
        check(loops==1350,"opening radio and preparation period");
        check(d.wave==1&&!l.getEntitiesOfClass(Mob.class,new AABB(at).inflate(80),Srp::parasite).isEmpty(),"wave 1 spawns SRP mobs");
        l.removeBlock(at.below(),false);int now=d.timer;for(int i=0;i<5;i++)Battle.tick(l,d);
        check(d.disrupted&&d.timer==now,"broken beacon pauses transmission");
        l.setBlockAndUpdate(at.below(),Blocks.IRON_BLOCK.defaultBlockState());for(int i=0;i<5;i++)Battle.tick(l,d);
        check(!d.disrupted&&d.timer==now+1,"repair resumes transmission");
        for(int i=1;i<=4;i++){
            int budget=7300;
            while(d.wave==i&&--budget>0)Battle.tick(l,d);
            check(d.wave==i+1,"passed wave boundary "+i);
        }
        check(d.elapsed==25360,"complete countdown with 5 paused ticks: "+d.elapsed);
        check(Srp.nodes(l).isEmpty(),"victory clears active biome nodes");
        for(int i=0;i<3800&&d.state==3;i++)Battle.tick(l,d);
        check(d.state==4&&Srp.points(l)==0,"victory and evolution reset");
        SrpApi.addPoints(l,100);check(Srp.points(l)==0,"victory locks evolution gains");
        d.set(2,3);d.wave=1;d.score=2;d.won=false;Battle.death(p);d.elapsed=29;Battle.tick(l,d);
        check(d.wave==6,"death and negative score trigger bad ending");
        for(int i=0;i<1500&&d.state==3;i++)Battle.tick(l,d);check(d.state==4,"bad ending completed");
        for(var mob:l.getEntitiesOfClass(Mob.class,new AABB(at).inflate(180)))mob.discard();
        p.teleportTo(l,at.getX()+.5,190,at.getZ()+.5,0,10);
    }
    @SubscribeEvent public static void server(TickEvent.ServerTickEvent e){
        if(!enabled||e.phase!=TickEvent.Phase.END||failed||done)return;
        var l=e.getServer().overworld();if(l.players().isEmpty())return;
        try{
            var p=l.players().get(0);var d=CalendarData.get(l);
            ++tick;
            if(tick==1)init(l,p,d);
            if(tick==15){
                check(cow.isRemoved()&&!l.getEntitiesOfClass(Cow.class,new AABB(at).inflate(6)).isEmpty(),"restored living cow");
                check(!p.hasEffect(Srp.effect("coth")),"purification removes COTH");
            }
            if(tick==48)showcase(l,p);
            if(tick>=155&&shot&&clientOK){
                check(l.getBlockState(at.offset(-2,-2,0)).is(Blocks.DIRT),"queued full-height block purification");
                battle(l,p,d);
                d.set(2,3);d.wave=2;d.timer=1500;d.score=87;d.text=10;d.origin=at;d.elapsed=0;
                l.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2),"srpevolution setpoints 2345");
                p.removeAllEffects();Survival.stats(p).putFloat("sanity",74);p.getPersistentData().putBoolean("OverLastFrozenFixture",true);
                l.removeBlock(at,false);
                done=true;note("PASS integrated Forge validation, reload="+reload);
            }
            if(tick>500)throw new AssertionError("timeout waiting for HUD or client");
        }catch(Throwable t){fail(t);}
    }
}
