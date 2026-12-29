package local.overlast;

import java.util.Locale;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid=OverLast.ID,value=Dist.CLIENT)
public final class Client {
    static final KeyMapping toggle=new KeyMapping("key.switchhud",GLFW.GLFW_KEY_COMMA,"key.overlast");
    static volatile Sync state;
    static boolean visible=true;
    static int draws;
    static void accept(Sync next){
        var mc=Minecraft.getInstance();
        if((state==null||state.season()!=next.season())&&mc.level!=null&&Config.foliage.get())mc.levelRenderer.allChanged();
        state=next;
    }
    @Mod.EventBusSubscriber(modid=OverLast.ID,bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
    public static final class Setup {
        static final ColorResolver winter=(b,x,z)->b.getBaseTemperature()<=.5f?6008466:b.getGrassColor(x,z);
        static final ColorResolver summer=(b,x,z)->b.getBaseTemperature()>=.8f?13296206:b.getGrassColor(x,z);
        static final ColorResolver autumn=(b,x,z)->b.getBaseTemperature()<=.8f?13925888:b.getGrassColor(x,z);
        @SubscribeEvent public static void resolvers(RegisterColorHandlersEvent.ColorResolvers e){
            e.register(winter);e.register(summer);e.register(autumn);
        }
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent e){e.register(toggle);}
        @SubscribeEvent public static void renderer(EntityRenderersEvent.RegisterRenderers e){
            e.registerEntityRenderer(OverLast.SPEAR.get(),ThrownItemRenderer::new);
        }
        @SubscribeEvent public static void overlay(RegisterGuiOverlaysEvent e){
            e.registerAboveAll("stats",(gui,g,partial,width,height)->draw(g,width,height));
        }
        @SubscribeEvent public static void colors(RegisterColorHandlersEvent.Block e){
            e.register((s,level,pos,index)->{
                if(level==null||pos==null)return s.is(Blocks.BIRCH_LEAVES)?0x80a755:0x48b518;
                Sync snapshot=state;
                if(snapshot!=null&&Config.foliage.get()&&!s.getValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT)){
                    if(snapshot.season()==1&&s.is(Blocks.OAK_LEAVES))return 0xadd1e3;
                    if(snapshot.season()==4){
                        if(s.is(Blocks.OAK_LEAVES))return 0xd45327;
                        if(s.is(Blocks.DARK_OAK_LEAVES))return 0xf69329;
                        if(s.is(Blocks.BIRCH_LEAVES))return 0xeec545;
                    }
                }
                return s.is(Blocks.BIRCH_LEAVES)?0x80a755:net.minecraft.client.renderer.BiomeColors.getAverageFoliageColor(level,pos);
            },Blocks.OAK_LEAVES,Blocks.DARK_OAK_LEAVES,Blocks.BIRCH_LEAVES);
            e.register((s,level,pos,index)->{
                if(level==null||pos==null)return 0x91bd59;
                Sync snapshot=state;
                if(snapshot!=null&&Config.foliage.get()){
                    if(snapshot.season()==1)return level.getBlockTint(pos,winter);
                    if(snapshot.season()==3)return level.getBlockTint(pos,summer);
                    if(snapshot.season()==4)return level.getBlockTint(pos,autumn);
                }
                return net.minecraft.client.renderer.BiomeColors.getAverageGrassColor(level,pos);
            },Blocks.GRASS_BLOCK,Blocks.GRASS,Blocks.FERN);
        }
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){state=null;}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(e.phase!=TickEvent.Phase.END)return;
        while(toggle.consumeClick())visible=!visible;
        var mc=Minecraft.getInstance();var p=mc.player;
        if(p==null||state==null||mc.isPaused()||p.isCreative()||p.isSpectator())return;
        if(state.wave()>=1&&state.wave()<=4&&p.tickCount%10==0){
            int left=Math.max(0,(Battle.ends[state.wave()]-state.clock())/5);
            p.displayClientMessage(Component.translatable("message.finalBattle.timing"+(state.wave()==4?2:1),state.wave(),4,left),true);
        }
        if(state.sanity()<=30&&(state.flags()&2)!=0&&p.tickCount%20==0&&p.getRandom().nextFloat()<.1f){
            if(Config.sounds.get())mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ENDERMAN_STARE,.8f,.25f));
            if(Config.visuals.get())for(int i=0;i<15;i++)p.level().addParticle(ParticleTypes.SMOKE,
                p.getX()+p.getRandom().nextGaussian(),p.getEyeY(),p.getZ()+p.getRandom().nextGaussian(),0,.01,0);
        }
    }
    static void draw(GuiGraphics g,int width,int height){
        var mc=Minecraft.getInstance();var s=state;
        if(s==null||!visible||mc.player==null||mc.options.hideGui||mc.options.renderDebug||mc.player.isSpectator())return;
        draws++;
        String pos=Config.position.get();
        int x=Mth.clamp((pos.endsWith("left")?47:width-115)+Config.dx.get(),0,Math.max(0,width-113));
        int y=Mth.clamp((pos.startsWith("top")?6:pos.startsWith("bottom")?height-100:height/2-56)+Config.dy.get(),0,Math.max(0,height-55));
        if((s.flags()&2)!=0){
            String san="sanitybar"+(s.sanity()>50?1:s.sanity()>30?2:3);
            bar(g,x,y,san,s.sanity()/100f,String.format(Locale.ROOT,"%.1f",s.sanity()));
            if(s.courage()>0)fill(g,x,y,"couragebar",s.courage()/100f);
            int t=s.temp()>100?2:s.temp()>80?1:s.temp()<5?4:s.temp()<15?3:0;
            if(t!=0)g.blit(OverLast.key("textures/gui/sanaddbar"+t+".png"),x,y,0,0,113,29);
            y+=25;
        }
        if((s.flags()&1)!=0){
            int phase=Mth.clamp(s.phase(),-2,10);
            float progress=phase<0?0:phase==10?1:(float)s.points()/Sync.levels[phase+1];
            String text=s.points()>=10000000?String.format(Locale.ROOT,"%.2fmP",s.points()/1e6):
                s.points()>=100000?String.format(Locale.ROOT,"%.2fkP",s.points()/1e3):s.points()+"P";
            bar(g,x,y,"evolutionbar"+phase,progress,text);
        }
    }
    static void fill(GuiGraphics g,int x,int y,String name,float ratio){
        g.blit(OverLast.key("textures/gui/"+name+".png"),x+23,y+3,23,32,Math.round(80*Mth.clamp(ratio,0,1)),29);
    }
    static void bar(GuiGraphics g,int x,int y,String name,float ratio,String label){
        fill(g,x,y,name,ratio);
        g.blit(OverLast.key("textures/gui/"+name+".png"),x,y,0,0,113,29);
        var font=Minecraft.getInstance().font;
        int start=Math.max(1,x-font.width(label)-3);
        g.fill(start-2,y+11,start+font.width(label)+1,y+22,0x77000000);
        g.drawString(font,label,start,y+13,0xffffff,true);
    }
}
