package local.srp;

import java.util.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;

final class PayloadRenderer extends EntityRenderer<Payload> {
    record Visual(OldModel model,ResourceLocation tex,int variant){}
    static final Map<String,ResourceLocation> sprites=new HashMap<>();
    static {for(var r:Catalog.table("sprites"))sprites.put(r[0],SRP.key(r[1]));}
    final Map<String,Visual> shapes=new LinkedHashMap<>();
    final String id;
    PayloadRenderer(EntityRendererProvider.Context context,String id){
        super(context);this.id=id;
        switch(id){
            case "homming"->add("", "ProjectileHomming","../projectile/projectileh",0);
            case "bomb"->{add("","BombOmboo","bombo",0);add("bomber_heavy","BombJinjo","bombj",1);add("host","BombHost","bombh",2);}
            case "nade"->add("","Nade","nade",0);
            case "orb"->add("","ScaryOrb","orb",0);
            case "biomass"->{add("","BiomassVenkrol","biomassvenkrol",1);add("pri_summoner","BiomassPod","biomasspod",5);}
            case "gore"->add("","Gore","gore",1);
            case "tendril"->{
                String[] skins={"Shyco","Nogla","Bano","Canra","Esor","Anged","DragonELW","DragonERW"};
                String[] owners={"","ada_reeker","ada_bolster","ada_summoner","marauder","vigilante","sim_dragone","dragon_right"};
                for(int i=0;i<skins.length;i++)add(owners[i],"Tendril"+skins[i],"tendril"+skins[i].toLowerCase(Locale.ROOT),i+1);
            }
        }
    }
    private void add(String owner,String model,String tex,int variant){
        String loc=tex.startsWith("../")?tex.substring(3):"monster/"+tex;
        shapes.put(owner,new Visual(Models.create("Model"+model),SRP.key("textures/entity/"+loc+".png"),variant));
    }
    private Visual select(Payload e){
        String key=e.getOwner() instanceof Parasite m?m.id:e.shooter;
        if(id.equals("bomb")&&(key.equals("hostii")||key.equals("pri_vermin")))key="host";
        return shapes.getOrDefault(key,shapes.get(""));
    }
    public ResourceLocation getTextureLocation(Payload p){
        if(!shapes.isEmpty())return select(p).tex;
        return sprites.getOrDefault(id,SRP.key("textures/entity/monster/gore.png"));
    }
    public void render(Payload e,float yaw,float partial,PoseStack stack,MultiBufferSource buf,int light){
        if(e.isInvisible()||shapes.isEmpty()&&!sprites.containsKey(id))return;
        stack.pushPose();
        if(!shapes.isEmpty()){
            Visual v=select(e);var model=v.model;
            stack.mulPose(Axis.YP.rotationDegrees(180-yaw));
            stack.scale(-1,-1,1);
            if(id.equals("homming")){stack.translate(0,-.15,0);stack.scale(.5f,.5f,.5f);}
            else stack.translate(0,-1.501,0);
            model.payloadSkin=v.variant;model.payloadGrow=Math.min(1,(e.tickCount+partial)/40f);
            model.setupAnim(null,0,0,e.tickCount+partial,yaw,e.getXRot());
            model.renderToBuffer(stack,buf.getBuffer(RenderType.entityCutoutNoCull(v.tex)),light,OverlayTexture.NO_OVERLAY,1,1,1,1);
        }else{
            stack.mulPose(entityRenderDispatcher.cameraOrientation());
            stack.mulPose(Axis.YP.rotationDegrees(180));stack.scale(.5f,.5f,.5f);
            VertexConsumer vc=buf.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(e)));
            vertex(stack.last(),vc,-.5f,-.5f,0,1,light);vertex(stack.last(),vc,.5f,-.5f,1,1,light);
            vertex(stack.last(),vc,.5f,.5f,1,0,light);vertex(stack.last(),vc,-.5f,.5f,0,0,light);
        }
        stack.popPose();
    }
    static void vertex(PoseStack.Pose p,VertexConsumer vc,float x,float y,float u,float v,int l){
        vc.vertex(p.pose(),x,y,0).color(255,255,255,255).uv(u,v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(l).normal(p.normal(),0,1,0).endVertex();
    }
}
