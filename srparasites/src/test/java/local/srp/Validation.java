package local.srp;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.Difficulty;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.TickEvent;
import java.nio.file.*;
import java.util.*;
import java.io.*;

@Mod.EventBusSubscriber(modid="srparasites",value=Dist.CLIENT)
public class Validation {
    static volatile int tick;
    static int clientTicks;
    static boolean opened,models;
    static volatile boolean done,failed,shot,partShot,towerShot;
    static void note(String s){System.out.println("[VALIDATE] "+s);}
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);note("OK "+s);}
    static void fail(Throwable t){failed=true;note("FAILED "+t);t.printStackTrace();}
    static final String NAME="SRPValidation";
    @SubscribeEvent public static void client(TickEvent.ClientTickEvent e){
        if(e.phase!=TickEvent.Phase.END||!Boolean.getBoolean("srp.test"))return;
        var mc=Minecraft.getInstance();
        if(failed||done){if(++clientTicks>50)mc.stop();return;}
        try{
            if(!opened&&mc.screen instanceof TitleScreen&&mc.getOverlay()==null){
                opened=true; note("Title screen reached");var flows=mc.createWorldOpenFlows();
                if(Files.exists(Path.of("saves",NAME,"level.dat")))flows.loadLevel(mc.screen,NAME);
                else flows.createFreshLevel(NAME,new LevelSettings(NAME,GameType.CREATIVE,false,Difficulty.NORMAL,true,new GameRules(),WorldDataConfiguration.DEFAULT),new WorldOptions(19529L,false,false),WorldPresets::createNormalWorldDimensions);
            }
            if(mc.level!=null&&mc.player!=null&&tick>20&&!models){
                models=true;int count=0;int min=Integer.MAX_VALUE;
                for(var m:Catalog.mobs.values()){
                    var p=SRP.mobs.get(m.id()).get().create(mc.level);
                    var spec=Client.Renderer.visual(m);
                    if(mc.getResourceManager().getResource(SRP.key(spec.texture())).isEmpty())throw new AssertionError("No texture "+m.id());
                    OldModel mo=Models.create(spec.model());int n=0;
                    for(int t=0;t<2;t++){
                        p.attackTicks=t*5;var pose=new PoseStack();var vc=new Counter();
                        mo.setupAnim(p,1.3f,.6f,20f,15,5);
                        mo.renderToBuffer(pose,vc,0,0,1,1,1,1);n+=vc.n;
                        if(!pose.clear())throw new AssertionError("Pose mismatch "+m.id());
                    }
                    if(n==0)note("EMPTY "+m.id());min=Math.min(n,min);count++;
                }
                check(count==100&&min>0,"Rendered "+count+" mob test cases, min vertices per pair "+min);
                int bottles=0;
                for(var potion:SRP.potions.values()){
                    var effects=potion.get().getEffects();
                    if(effects.size()!=1||effects.get(0).getDuration()!=2400)throw new AssertionError("Effects "+potion.getId());
                    for(var item:List.of(net.minecraft.world.item.Items.POTION,net.minecraft.world.item.Items.SPLASH_POTION,net.minecraft.world.item.Items.LINGERING_POTION,net.minecraft.world.item.Items.TIPPED_ARROW)){
                        var stack=net.minecraft.world.item.alchemy.PotionUtils.setPotion(new net.minecraft.world.item.ItemStack(item),potion.get());
                        if(stack.getHoverName().getString().startsWith("item.minecraft."))throw new AssertionError("Potion translation "+stack.getHoverName().getString());
                        bottles++;
                    }
                }
                var inv=mc.player.getInventory();
                var cystMenu=new Cyst.Menu(20,inv);var screen=new CystScreen(cystMenu,inv,net.minecraft.network.chat.Component.translatable("srp.cyst.title"));
                check(cystMenu.slots.size()==76&&mc.getResourceManager().getResource(CystScreen.CHEST).isPresent(),"cyst screen texture and client slots");
                check(bottles==48,"12 original potions, 48 localized bottle and tipped arrow variants");
                int shapes=0,sprites=0;
                for(var entry:SRP.aux.entrySet()){
                    var entity=entry.getValue().get().create(mc.level);
                    var renderer=(PayloadRenderer)mc.getEntityRenderDispatcher().getRenderer(entity);
                    for(var v:renderer.shapes.values()){
                        if(mc.getResourceManager().getResource(v.tex()).isEmpty())throw new AssertionError("Missing "+v.tex());
                        var mo=v.model();mo.payloadSkin=v.variant();
                        for(float age:new float[]{6,50}){
                            mo.payloadGrow=Math.min(1,age/40f);
                            var pose=new PoseStack();var vc=new Counter();
                            mo.setupAnim(null,0,0,age,15,5);mo.renderToBuffer(pose,vc,0,0,1,1,1,1);
                            if(!pose.clear()||vc.n==0)throw new AssertionError("Geometry "+v.tex()+" age="+age);
                        }
                        shapes++;
                    }
                    if(PayloadRenderer.sprites.containsKey(entity.id)){
                        if(mc.getResourceManager().getResource(renderer.getTextureLocation(entity)).isEmpty())throw new AssertionError(entity.id);
                        sprites++;
                    }
                    if(!renderer.shapes.isEmpty()||PayloadRenderer.sprites.containsKey(entity.id)){
                        var pose=new PoseStack();var vc=new Counter();
                        renderer.render(entity,30,.5f,pose,rt->vc,0);
                        if(!pose.clear()||vc.n==0)throw new AssertionError("Renderer "+entity.id);
                    }
                }
                shapes+=ValidationTendrils.models(mc);
                check(shapes==17&&sprites==12,"17 auxiliary model variants and 12 projectile sprites");
            }
            if(mc.level!=null&&mc.player!=null&&mc.gameMode!=null)ValidationTendrils.client(mc);
            if(mc.level!=null&&mc.player!=null&&tick>50)mc.options.hideGui=true;
            if(mc.level!=null&&mc.player!=null&&tick>85&&!shot&&mc.screen==null){
                shot=true;Screenshot.grab(mc.gameDirectory,"srp-1.20.1.png",mc.getMainRenderTarget(),c->note("Screenshot saved"));
            }
            if(mc.level!=null&&mc.player!=null&&tick>254&&!partShot&&mc.screen==null){
                partShot=true;Screenshot.grab(mc.gameDirectory,"srp-tendrils.png",mc.getMainRenderTarget(),c->note("Tendril screenshot saved"));
            }
            if(mc.level!=null&&mc.player!=null&&tick>302&&!towerShot&&mc.screen==null){
                towerShot=true;Screenshot.grab(mc.gameDirectory,"srp-towers.png",mc.getMainRenderTarget(),c->note("Tower screenshot saved"));
            }
        }catch(Throwable t){fail(t);}
    }
    static Parasite larva,rupter;
    static Mob cow;
    static Vec3 at;
    static boolean reload;
    @SubscribeEvent public static void server(TickEvent.ServerTickEvent event){
        if(!Boolean.getBoolean("srp.test")||event.phase!=TickEvent.Phase.END||failed||done)return;
        var s=event.getServer().overworld();if(s.players().isEmpty())return;
        var player=s.players().get(0);
        if(++tick<10)return;
        try{
            if(tick==10){
                var d=Progress.get(s);
                reload=Files.exists(Path.of("saves",NAME,"srp.checked"));
                note("Loaded phase="+d.phase+" points="+d.points+" reload="+reload);
                if(reload)check(d.phase==2&&d.points==987,"persisted phase and points");
                boolean hasFixture=reload&&Files.readString(Path.of("saves",NAME,"srp.checked")).contains("tendrils");
                Files.deleteIfExists(Path.of("saves",NAME,"srp.checked"));
                check(s.getRecipeManager().getRecipes().stream().filter(r->r.getId().getNamespace().equals("srparasites")).count()==20,"20 recipes");
                d.setPhase(0);
                s.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,event.getServer());
                s.setDayTime(1000);s.setWeatherParameters(12000,0,false,false);
                var center=player.blockPosition();
                at=new Vec3(center.getX()+.5,170,center.getZ()+.5);
                for(int x=-14;x<=14;x++)for(int z=-16;z<=9;z++)
                    s.setBlockAndUpdate(BlockPos.containing(at.add(x,-1,z)),Blocks.GRASS_BLOCK.defaultBlockState());
                if(hasFixture)ValidationTendrils.reloaded(s);
                for(var v:s.getEntitiesOfClass(Mob.class,new AABB(BlockPos.containing(at)).inflate(30)))v.discard();
                player.teleportTo(s,at.x,at.y,at.z,180,7);
                larva=Ecology.spawn(s,"buglin",at.add(-3,0,-6));larva.growAt=10;larva.setPersistenceRequired();
                rupter=Ecology.spawn(s,"rupter",at.add(1,0,-6));
                cow=EntityType.COW.create(s);cow.moveTo(at.x+1,at.y,at.z-6.5);cow.setNoAi(true);s.addFreshEntity(cow);
                rupter.setTarget(cow);rupter.doHurtTarget(cow);check(cow.hasEffect(SRP.effect("coth")),"rupter infects cow");
                cow.hurt(s.damageSources().mobAttack(rupter),100);check(!cow.isAlive(),"cow death");
                check(!s.getEntitiesOfClass(Parasite.class,cow.getBoundingBox().inflate(3),m->m.id.equals("sim_cow")).isEmpty(),"assimilated cow");
                check(d.points==1,"rupter kill earns 1 EP without double-counting infection");
                infectionTests(s,player);
                d.change(s,395,false);check(d.phase==1,"phase threshold");
                d.change(s,2000,false);check(d.phase==1&&d.points==402,"phase cooldown");
                d.setPhase(0);
                var b=BlockPos.containing(at.add(7,-1,0));check(InfectedBlock.infest(s,b),"infest grass");
                check(InfectedBlock.purify(s,b,1)==1&&s.getBlockState(b).is(Blocks.GRASS_BLOCK),"purify original grass block");
                var node=b.above();
                var previous=s.getBiome(node);
                s.setBlockAndUpdate(node,SRP.block("biomeheart").defaultBlockState());
                check(Nodes.get(s).nearest(node)!=null,"registered node");
                check(s.getChunkAt(node).getNoiseBiome(node.getX()>>2,node.getY()>>2,node.getZ()>>2).is(Nodes.PARASITE),"biome conversion");
                s.removeBlock(node,false);
                check(!s.getChunkAt(node).getNoiseBiome(node.getX()>>2,node.getY()>>2,node.getZ()>>2).is(Nodes.PARASITE),"biome reversal");
                for(int i=0;i<4;i++)Ecology.spawn(s,"movingflesh",at.add(-5,0,-3));
                var adapted=Ecology.spawn(s,"pri_longarms",at.add(5,0,-3));adapted.kills=11;
                for(var t:SRP.aux.values())if(t.get().create(s)==null)throw new AssertionError("auxiliary");
                check(SRP.aux.size()==24&&SRP.TENDRIL.get().create(s)!=null,"25 auxiliary entity constructors OK");
                for(var m:Catalog.mobs.values()){
                    var p=SRP.mobs.get(m.id()).get().create(s);
                    if(Math.abs(p.getMaxHealth()-m.health())>.1)note("Health diff "+m.id()+" expected "+m.health()+" got "+p.getMaxHealth());
                }
                note("100 living entity constructors OK");
            }
            if(tick==32){
                check(larva.isRemoved(),"buglin matured");
                var crowd=s.getEntitiesOfClass(Parasite.class,new AABB(BlockPos.containing(at)).inflate(20));
                check(crowd.stream().filter(p->p.id.equals("rupter")).count()>=2,"rupter created by growth");
                check(crowd.stream().anyMatch(p->p.id.equals("ada_longarms")),"primitive to adapted");
                var evolved=crowd.stream().filter(p->p.id.equals("ada_longarms")).findFirst().orElseThrow();
                check(evolved.isMultipartEntity()&&evolved.getParts().length==2&&
                    s.getEntities(evolved,evolved.getBoundingBox().inflate(2),part->part instanceof net.minecraftforge.entity.PartEntity<?> t&&t.getParent()==evolved&&part.isPickable()).size()==2,
                    "evolved longarms exposes two pickable Forge parts");
                check(crowd.stream().anyMatch(p->p.info.family().equals("primitive")),"four moving flesh merged");
                for(var p:crowd)p.discard();
                scenarios(s);lateGame(s,player);cystTests(s,player);player.removeAllEffects();
                ValidationTendrils.server(s,player);
                mcCleanup(s,at);
                int i=0;for(String id:List.of("sim_cow","rupter","buglin","sim_human","pri_longarms")){
                    var p=Ecology.spawn(s,id,at.add(3.8-i*1.9,0,-6.5));p.setNoAi(true);p.setYRot(0);p.setYBodyRot(0);p.setYHeadRot(0);i++;
                }
                Progress.get(s).setPhase(2);Progress.get(s).change(s,187,true);
            }
            if(tick==125){
                ValidationTendrils.finish(s);
                ValidationTendrils.lineup(s,player);
            }
            if(tick==275)ValidationTendrils.towers(s,player);
            if(tick==325){
                for(var p:s.getEntitiesOfClass(Parasite.class,new AABB(at,at).inflate(18)))p.discard();
                var d=Progress.get(s);
                check(Settings.CUSTOM.get(),"phase spawner defaults to independent mode");
                var natural=new net.minecraftforge.event.level.LevelEvent.PotentialSpawns(s,MobCategory.MONSTER,player.blockPosition(),net.minecraft.util.random.WeightedRandomList.create());
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(natural);
                check(natural.getSpawnerDataList().isEmpty(),"independent spawner avoids duplicate vanilla entries");
                Settings.CUSTOM.set(false);
                try{for(int phase=0;phase<=10;phase++){
                    d.setPhase(phase);
                    var e=new net.minecraftforge.event.level.LevelEvent.PotentialSpawns(s,MobCategory.MONSTER,player.blockPosition(),net.minecraft.util.random.WeightedRandomList.create());
                    net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(e);
                    if(e.getSpawnerDataList().size()!=d.current().choices().size())throw new AssertionError("Spawn table phase "+phase);
                }
                }finally{Settings.CUSTOM.set(true);}
                note("Spawn event matched all 11 phase lists in vanilla mode");
                d.setPhase(0);
                for(int x=-47;x<=47;x++)for(int z=-47;z<=47;z++){
                    if(Math.max(Math.abs(x),Math.abs(z))<23)continue;
                    var tile=BlockPos.containing(at.add(x,-1,z));
                    if(s.hasChunkAt(tile))s.setBlock(tile,Blocks.GRASS_BLOCK.defaultBlockState(),2);
                }
                s.setDayTime(18000);
                s.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(true,event.getServer());
                var m=Ecology.spawn(s,"ada_longarms",at.add(8,0,0));m.setNoAi(true);
                m.adaptation.putInt("magic",10);
                check(!m.hurt(s.damageSources().magic(),4),"full adaptation against magic");
                var cold=Ecology.spawn(s,"ada_longarms",at.add(9,0,0));cold.setNoAi(true);
                check(cold.hurt(s.damageSources().magic(),4),"unadapted control takes magic damage");
                m.discard();cold.discard();
                var b=Ecology.spawn(s,"beckon_si",at.add(6,0,3));
                b.lived=195;
                var weapon=new net.minecraft.world.item.ItemStack(SRP.item("weapon_lance_sentient"));
                var modifiers=weapon.getAttributeModifiers(EquipmentSlot.MAINHAND);
                check(!modifiers.get(net.minecraftforge.common.ForgeMod.ENTITY_REACH.get()).isEmpty(),"sentient lance reach");
                check(s.getRecipeManager().byKey(SRP.key("wsword")).isPresent(),"living sword recipe");
            }
            if(tick==365){
                var area=new AABB(BlockPos.containing(at)).inflate(15);
                check(!s.getEntitiesOfClass(Parasite.class,area,p->p.id.equals("rupter")&&!p.isNoAi()&&p.summoner!=null).isEmpty(),"stage I beckon spawned rupter");
            }
            if(tick>565&&models&&shot&&partShot&&towerShot){
                int wild=s.getEntitiesOfClass(Parasite.class,new AABB(BlockPos.containing(at)).inflate(135),p->p.id.equals("buglin")&&!p.isNoAi()).size();
                note("Wild buglins nearby: "+wild);
                check(wild>0,"live natural spawn in darkness");
                s.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,event.getServer());
                for(var v:s.getEntitiesOfClass(Parasite.class,new AABB(BlockPos.containing(at)).inflate(150)))v.discard();
                for(var v:s.getEntitiesOfClass(Tendril.class,new AABB(BlockPos.containing(at)).inflate(30)))v.discard();
                var d=Progress.get(s);d.setPhase(2);d.change(s,187,true);
                d.cooldown=s.getGameTime()+200;d.setDirty();
                ValidationTendrils.saveFixture(s);
                Files.writeString(Path.of("saves",NAME,"srp.checked"),"987 tendrils");
                note("PASS integrated test, reload="+reload);
                done=true;
            }
        }catch(Throwable t){fail(t);}
    }
    static void infectionTests(ServerLevel s,ServerPlayer player){
        var v=at.add(10,0,-11);var d=Progress.get(s);
        var host=EntityType.COW.create(s);host.moveTo(v);host.setNoAi(true);s.addFreshEntity(host);
        var nearby=EntityType.SHEEP.create(s);nearby.moveTo(v.add(1,0,0));nearby.setNoAi(true);s.addFreshEntity(nearby);
        var type=SRP.effect("coth");Ecology.infect(host,199,null);
        Disease.progress(s,host,host.getEffect(type));
        check(host.getEffect(type).getAmplifier()==1&&host.getEffect(type).getDuration()==3600,"COTH I advances to II");
        host.removeEffect(type);host.addEffect(new net.minecraft.world.effect.MobEffectInstance(type,199,1));
        host.tickCount=20;Disease.progress(s,host,host.getEffect(type));
        check(nearby.hasEffect(type)&&nearby.getEffect(type).getDuration()==4800,"COTH aura spreads to adjacent sheep");
        check(host.getEffect(type).getAmplifier()==2&&d.points==7,"COTH II advances to III and awards 6 EP");
        host.discard();nearby.discard();
    }
    static void lateGame(ServerLevel s,ServerPlayer player){
        var v=at.add(-8,0,-8);var d=Progress.get(s);
        d.setPhase(6);
        var cow=EntityType.COW.create(s);cow.moveTo(v);s.addFreshEntity(cow);
        var feral=Ecology.assimilate(s,cow,true);
        check(feral!=null&&feral.id.equals("fer_cow")&&cow.isRemoved(),"phase 6 directly converts cow to feral");
        feral.discard();
        d.setPhase(9);
        var g=EntityType.IRON_GOLEM.create(s);g.moveTo(v);s.addFreshEntity(g);g.setHealth(30);g.heal(10);
        check(g.getHealth()==35,"phase 9 halves ordinary healing");g.discard();
        d.setPhase(10);
        var p=Ecology.spawn(s,"pri_longarms",v);
        check(Math.abs(p.getMaxHealth()-45*1.07)<.01&&Math.abs(p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)-15*1.07)<.01,"phase 10 stats increase once at birth");
        p.adaptation.putInt("magic",2);p.foster();
        check(p.adaptation.getInt("magic")==3,"foster strengthens existing resistance");
        check(!p.addEffect(new net.minecraft.world.effect.MobEffectInstance(SRP.effect("needler"),200))&&!p.addEffect(new net.minecraft.world.effect.MobEffectInstance(SRP.effect("corrosive"),200)),"parasite status immunities");
        d.setPhase(0);
        var weapon=new net.minecraft.world.item.ItemStack(SRP.item("weapon_sword"));
        p.setHealth(0);weapon.hurtEnemy(p,player);
        check(weapon.getOrCreateTag().getInt("Biomass")==48,"living weapon counts a parasite kill");p.discard();
        weapon.getOrCreateTag().putInt("Biomass",50001);
        int ticks=player.tickCount;
        try{player.tickCount=80;weapon.inventoryTick(s,player,1,true);}finally{player.tickCount=ticks;}
        check(weapon.isEmpty()&&!s.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,player.getBoundingBox().inflate(3),x->x.getItem().is(SRP.item("weapon_sword_sentient"))).isEmpty(),"living weapon yields sentient drop over threshold");
        for(var x:s.getEntitiesOfClass(net.minecraft.world.entity.LightningBolt.class,player.getBoundingBox().inflate(4)))x.discard();
        var a=EntityType.COW.create(s);a.moveTo(v);s.addFreshEntity(a);
        Disease.stack(a,"viral",100,0);Disease.stack(a,"viral",100,0);
        check(a.getEffect(SRP.effect("viral")).getAmplifier()==1,"stacked viral amplifier");
        a.hurt(s.damageSources().magic(),2);check(a.getHealth()==6,"viral II doubles incoming damage");
        Scent.follow(s,a);Scent.follow(s,a);
        var marks=s.getEntitiesOfClass(Payload.class,a.getBoundingBox().inflate(4),x->x.id.equals("scent")&&x.getOwner()==a);
        check(marks.size()==1,"prey effect creates one following scent");
        for(var mark:marks)mark.discard();a.discard();
    }
    static void cystTests(ServerLevel s,ServerPlayer player){
        var v=at.add(-8,0,3);var b=BlockPos.containing(v);var area=new AABB(b).inflate(8);
        var d=Progress.get(s);d.setPhase(0);
        var mob=Ecology.spawn(s,"pri_longarms",v);var pos=b.east().above();
        s.setBlockAndUpdate(pos,Blocks.DIRT.defaultBlockState());s.setBlockAndUpdate(pos.above(),Blocks.CHEST.defaultBlockState());
        var grief=s.getGameRules().getRule(GameRules.RULE_MOBGRIEFING);
        grief.set(false,s.getServer());mob.siege.breach(s,player);
        check(s.getBlockState(pos).is(Blocks.DIRT)&&mob.siege.cargo==null,"mobGriefing false prevents breach");
        grief.set(true,s.getServer());mob.siege.breach(s,player);
        check(s.isEmptyBlock(pos)&&s.getBlockState(pos.above()).is(Blocks.CHEST)&&mob.siege.cargo!=null,"breach takes dirt and leaves chest intact");
        s.removeBlock(pos.above(),false);
        mob.siege.release(s);
        var sac=s.getEntitiesOfClass(Payload.class,area,x->x.id.equals("gore")).get(0);
        Siege.unpack(s,sac,b);sac.discard();mob.discard();
        Cyst.Storage box=null;
        for(var x:BlockPos.betweenClosed(b.offset(-1,0,-1),b.offset(1,1,1)))if(s.getBlockEntity(x) instanceof Cyst.Storage c)box=c;
        check(box!=null&&box.getContainerSize()==40&&box.getItem(0).is(net.minecraft.world.item.Items.DIRT),"breach cargo lands in 40-slot active cyst");
        var where=box.getBlockPos();
        box.setItem(39,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK,3));
        box.age=499;
        var copy=new Cyst.Storage(where,box.getBlockState());copy.load(box.saveWithoutMetadata());
        check(copy.getItem(39).getCount()==3&&copy.age==499,"cyst inventory and delay persist through NBT");
        var menu=box.createMenu(9,player.getInventory(),player);
        check(menu.slots.size()==76,"40 cyst slots plus 36 player slots");menu.removed(player);
        box.removeItemNoUpdate(39);box.tick(s);
        check(box.getItem(0).getCount()==1,"digest delay protects initial contents");
        box.age=519;box.tick(s);
        check(box.isEmpty()&&d.points==2,"digesting one item grants 2 EP");
        box.age=539;box.tick(s);
        check(s.getBlockState(where).is(SRP.block("parasitecanister_cyst")),"empty active cyst becomes dormant");
        s.removeBlock(where,false);
        s.setBlockAndUpdate(b,SRP.block("dodn").defaultBlockState());
        var nidus=(Cyst.Nidus)s.getBlockEntity(b);
        var feeder=Ecology.spawn(s,"rupter",v.add(3,0,0));feeder.kills=41;
        nidus.ticks=19;nidus.tick(s);
        check(s.isEmptyBlock(b)&&feeder.kills==0&&d.points==125,"nidus converts collected kills to points at phase 0");
        d.setPhase(3);s.setBlockAndUpdate(b,SRP.block("dodn").defaultBlockState());
        nidus=(Cyst.Nidus)s.getBlockEntity(b);feeder.kills=41;nidus.ticks=19;nidus.tick(s);
        check(s.isEmptyBlock(b)&&!s.getEntitiesOfClass(Parasite.class,area,x->x.id.equals("dispatcher_si")).isEmpty(),"nidus creates stage I dispatcher at phase 3");
        clear(s,area);
        var dummy=EntityType.COW.create(s);dummy.moveTo(v);dummy.tickCount=20;s.addFreshEntity(dummy);
        s.setBlockAndUpdate(b,SRP.block("web_two").defaultBlockState());var web=s.getBlockState(b);
        web.entityInside(s,b,dummy);web.randomTick(s,b,s.random);
        check(dummy.getHealth()==6&&s.isEmptyBlock(b),"toxic web damages then disappears on random tick");dummy.discard();
        var jumper=Ecology.spawn(s,"rupter",v);jumper.setOnGround(true);jumper.siege.ready=39;jumper.setTarget(player);
        jumper.siege.tick(s);
        check(jumper.siege.jumping&&jumper.getDeltaMovement().horizontalDistance()>2,"rupter leaps at a distant target");jumper.discard();
        d.setPhase(0);
    }
    static void scenarios(ServerLevel s){
        var b=BlockPos.containing(at.add(4,0,-8));
        var v=Vec3.atBottomCenterOf(b);
        var area=new AABB(b).inflate(15);
        var d=Progress.get(s);d.setPhase(0);
        var r=Ecology.spawn(s,"rupter",v);r.kills=4;
        check(!r.outbreak.tunnel(s),"rupter tunnel cost enforced");
        r.kills=5;
        check(r.outbreak.tunnel(s)&&r.kills==0&&s.getBlockState(b).is(SRP.block("tunnel")),"rupter spends 5 kills to place tunnel");
        var block=s.getBlockState(b);
        check(block.isRandomlyTicking()&&block.getCollisionShape(s,b).isEmpty(),"randomly ticking tunnel without collision");
        block.randomTick(s,b,s.random);block.randomTick(s,b,s.random);
        var bugs=s.getEntitiesOfClass(Parasite.class,area,x->x.id.equals("buglin"));
        check(bugs.size()==1&&bugs.get(0).getFloorTimer()==1,"tunnel hatches one burrowing buglin");
        var larva=bugs.get(0);
        for(int i=0;i<50;i++)larva.outbreak.emerge();
        check(larva.getFloorTimer()<0,"buglin emerges in 50 ticks");
        s.removeBlock(b,false);larva.discard();r.discard();
        d.setPhase(3);r=Ecology.spawn(s,"rupter",v);r.kills=5;d.setPhase(0);
        check(!r.outbreak.tunnel(s),"tunnel restriction uses original spawn phase");r.discard();
        check(Catalog.combat.values().stream().filter(Catalog.Combat::fly).count()==14&&!Catalog.combat.get("anc_overlord").fly()&&Catalog.combat.get("pri_yelloweye").fly(),"14 original flight goals");
        check(Catalog.mobs.get("ada_longarms").health()==95&&Catalog.mobs.get("ada_manducater").health()==45&&Catalog.mobs.get("ada_yelloweye").damage()==17,"adapted health and melee include base stats");
        for(String id:List.of("carrier_heavy","carrier_light","carrier_flying")){
            var carrier=Ecology.spawn(s,id,v);
            carrier.outbreak.burst(s);carrier.outbreak.burst(s);
            int total=0;
            for(String row:Catalog.carriers.get(id)){
                String[] a=row.split(";");
                var n=s.getEntitiesOfClass(Parasite.class,area,j->j.id.equals(a[0])&&j.isAlive()).size();
                if(n<Catalog.i(a[2])||n>Catalog.i(a[1]))throw new AssertionError("Release "+row+" actual="+n);
                total+=n;
            }
            check(s.getEntitiesOfClass(Parasite.class,area,Entity::isAlive).size()==total,"single release "+id+" ("+total+")");
            clear(s,area);
        }
        var variant=Ecology.spawn(s,"carrier_heavy",v);variant.getEntityData().set(Parasite.SKIN,1);
        variant.outbreak.burst(s);
        check(s.getEntitiesOfClass(Parasite.class,area,Entity::isAlive).isEmpty(),"viral carrier skips brood");clear(s,area);
        var ash=Ecology.spawn(s,"carrier_light",v);ash.setSecondsOnFire(30);
        ash.hurt(s.damageSources().magic(),1000);ash.tickDeath();
        check(ash.outbreak.fuse==0&&!ash.outbreak.spent,"burning carrier death bypasses fuse");ash.discard();
        var dying=Ecology.spawn(s,"carrier_light",v);dying.hurt(s.damageSources().magic(),1000);
        for(int i=0;i<35;i++)dying.tickDeath();
        check(dying.outbreak.spent&&dying.isRemoved(),"lethal damage triggers delayed release");clear(s,area);
        var stealth=Ecology.spawn(s,"ada_manducater",v);
        for(int i=0;i<8;i++)stealth.combat.stalk(s);
        check(stealth.combat.hidden&&stealth.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY),"adapted manducater cloak");
        var dummy=EntityType.IRON_GOLEM.create(s);dummy.moveTo(v.add(1,0,0));dummy.setNoAi(true);s.addFreshEntity(dummy);
        stealth.doHurtTarget(dummy);
        check(!stealth.combat.hidden&&dummy.getHealth()<=dummy.getMaxHealth()-40,"cloaked strike doubles damage and reveals");
        for(int i=0;i<8;i++)stealth.combat.stalk(s);
        stealth.hurt(s.damageSources().magic(),2);
        check(!stealth.combat.hidden&&!stealth.hasEffect(net.minecraft.world.effect.MobEffects.INVISIBILITY),"incoming damage breaks cloak");
        stealth.discard();dummy.discard();
        var longarms=Ecology.spawn(s,"pri_longarms",v);
        var a=EntityType.COW.create(s);a.moveTo(v.add(1,0,0));s.addFreshEntity(a);
        var other=EntityType.COW.create(s);other.moveTo(v.add(1,0,1));s.addFreshEntity(other);
        var ally=Ecology.spawn(s,"rupter",v.add(1,0,-1));
        longarms.doHurtTarget(a);
        check(a.getHealth()<10&&other.getHealth()<10&&ally.getHealth()==ally.getMaxHealth(),"longarms sweep hits both cows and spares parasite");
        a.discard();other.discard();ally.discard();
        dummy=EntityType.IRON_GOLEM.create(s);dummy.moveTo(v.add(7,0,0));dummy.setNoAi(true);s.addFreshEntity(dummy);
        Payload.shock(longarms,dummy);
        var wave=s.getEntitiesOfClass(Payload.class,area,x->x.id.equals("waveshock")).get(0);
        for(int i=0;i<24&&!wave.isRemoved();i++)wave.quake(s);
        check(dummy.getHealth()<dummy.getMaxHealth()&&wave.isRemoved(),"traveling shockwave hits distant target and terminates");
        longarms.discard();
        var shooter=Ecology.spawn(s,"pri_yelloweye",v);
        for(int j=0;j<400;j++)shooter.combat.shoot(dummy,49);
        var volley=s.getEntitiesOfClass(Payload.class,area,x->!x.isRemoved());
        check(volley.stream().filter(x->x.id.equals("spineball")).count()==3&&volley.stream().filter(x->x.id.equals("nadeball")).count()==1,"yelloweye three spines then grenade");
        for(var ball:volley)ball.discard();shooter.discard();
        var ancient=Ecology.spawn(s,"anc_dreadnaut",v);ancient.setTarget(dummy);ancient.outbreak.charge=239;
        dummy.setOnGround(true);
        for(int i=0;i<120;i++)ancient.outbreak.barrage(s);
        var pods=s.getEntitiesOfClass(Parasite.class,area.inflate(20),x->x.id.equals("anc_pod")&&ancient.getUUID().equals(x.summoner));
        check(pods.size()==5,"ancient dreadnaut drops five pods in one salvo");
        dummy.discard();ancient.discard();
        for(var pod:pods)pod.discard();
        var pod=Ecology.spawn(s,"anc_pod",v);pod.setOnGround(true);
        for(int i=0;i<40;i++)pod.outbreak.update(s);
        check(pod.isRemoved()&&s.getEntitiesOfClass(Parasite.class,area,x->x.isAlive()&&(x.id.equals("rupter")||x.id.equals("grunt"))).size()==1,"grounded pod releases one parasite");
        clear(s,area);
    }
    static void clear(ServerLevel s,AABB area){
        for(var m:s.getEntitiesOfClass(Parasite.class,area))m.discard();
        for(var m:s.getEntitiesOfClass(AreaEffectCloud.class,area))m.discard();
        for(var m:s.getEntitiesOfClass(Payload.class,area))m.discard();
    }
    static void mcCleanup(ServerLevel s,Vec3 at){
        for(var x:s.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(BlockPos.containing(at)).inflate(15)))x.discard();
    }
    static class Counter implements VertexConsumer {
        int n;
        public VertexConsumer vertex(double x,double y,double z){if(!Double.isFinite(x+y+z))throw new AssertionError("NaN");return this;}
        public VertexConsumer color(int r,int g,int b,int a){return this;}
        public VertexConsumer uv(float x,float y){return this;}
        public VertexConsumer overlayCoords(int x,int y){return this;}
        public VertexConsumer uv2(int x,int y){return this;}
        public VertexConsumer normal(float x,float y,float z){return this;}
        public void endVertex(){n++;}
        public void defaultColor(int a,int b,int c,int d){}
        public void unsetDefaultColor(){}
    }
}
