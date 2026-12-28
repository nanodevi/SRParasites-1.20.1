package local.srp;

import java.util.Locale;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class TendrilRenderer extends MobRenderer<Tendril,TendrilRenderer.Model> {
    // Indexed by EntityTendril skin (1..8). Canra is 3, Bano is 4.
    static final String[] SKINS={"Shyco","Nogla","Canra","Bano","Esor","Anged","DragonELW","DragonERW"};
    private final ResourceLocation[] textures=new ResourceLocation[SKINS.length];
    TendrilRenderer(EntityRendererProvider.Context context){
        super(context,new Model(),.3f);
        for(int i=0;i<SKINS.length;i++)
            textures[i]=SRP.key("textures/entity/monster/tendril"+SKINS[i].toLowerCase(Locale.ROOT)+".png");
    }
    @Override public ResourceLocation getTextureLocation(Tendril e){return textures[e.skin()-1];}
    static final class Model extends EntityModel<Tendril> {
        private final OldModel[] variants=new OldModel[SKINS.length];
        private OldModel current;
        Model(){
            for(int i=0;i<SKINS.length;i++)variants[i]=Models.create("ModelTendril"+SKINS[i]);
        }
        @Override public void setupAnim(Tendril e,float swing,float amount,float age,float yaw,float pitch){
            current=variants[e.skin()-1];
            current.setupAnim(null,swing,amount,age,yaw,pitch);
        }
        @Override public void renderToBuffer(PoseStack pose,VertexConsumer sink,int light,int overlay,float r,float g,float b,float a){
            current.renderToBuffer(pose,sink,light,overlay,r,g,b,a);
        }
    }
}
