package local.srp;

import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BowItem;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid=SRP.ID,bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class Client {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event){
        SRP.mobs.forEach((id,t)->event.registerEntityRenderer(t.get(),ctx->new Renderer(ctx,Catalog.mobs.get(id))));
        SRP.aux.forEach((id,t)->event.registerEntityRenderer(t.get(),ctx->new PayloadRenderer(ctx,id)));
    }
    @SubscribeEvent public static void setup(FMLClientSetupEvent e){
        e.enqueueWork(()->{
            net.minecraft.client.gui.screens.MenuScreens.register(SRP.CYST_MENU.get(),CystScreen::new);
            for(String id:new String[]{"weapon_bow","weapon_bow_sentient"}){
                ItemProperties.register(SRP.item(id),ResourceLocation.withDefaultNamespace("pulling"),(s,l,u,n)->u!=null&&u.isUsingItem()&&u.getUseItem()==s?1:0);
                ItemProperties.register(SRP.item(id),ResourceLocation.withDefaultNamespace("pull"),(s,l,u,n)->u==null||u.getUseItem()!=s?0:(s.getUseDuration()-u.getUseItemRemainingTicks())/20f);
            }
        });
    }
    static final class Renderer extends MobRenderer<Parasite,OldModel> {
        final ResourceLocation tex;
        static Catalog.MobInfo visual(Catalog.MobInfo m){
            if(!m.texture().isEmpty())return m;
            return Catalog.mobs.get(switch(m.id()){
                case "fer_wolf" -> "sim_wolf";case "hi_blaze"->"carrier_flying"; case "hi_skeleton"->"sim_human";default->"overseer";
            });
        }
        Renderer(EntityRendererProvider.Context context,Catalog.MobInfo m){
            super(context,Models.create(visual(m).model()),Math.min(2,m.width()*.5f));tex=SRP.key(visual(m).texture());
        }
        public ResourceLocation getTextureLocation(Parasite mob){var variants=Catalog.skins.get(mob.id);return variants==null?tex:variants.getOrDefault(mob.getSkin(),tex);}
    }
}
