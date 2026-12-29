package local.srp;

import java.util.*;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import com.mojang.blaze3d.vertex.*;

// Compatibility bridge for the geometry and rotation functions of the supplied models.
abstract class OldModel extends EntityModel<Parasite> {
    int payloadSkin; float payloadGrow;
    ModelRenderer jointH;
    int field_78090_t=64,field_78089_u=32;
    PoseStack stack; VertexConsumer vertices; int light,overlay;
    float red,green,blue,alpha;
    private Parasite subject;
    private float swing,amount,age,yaw,pitch;
    private final List<ModelRenderer> all = new ArrayList<>();
    void add(ModelRenderer cube){all.add(cube);}
    void func_78086_a(Parasite e,float a,float b,float c){}
    void func_78088_a(Parasite e,float a,float b,float c,float d,float f,float g){}
    void func_78087_a(float a,float b,float c,float d,float f,float g,Parasite e){}
    void func_179109_b(float x,float y,float z){stack.translate(x,y,z);}
    void func_179139_a(double x,double y,double z){stack.scale((float)x,(float)y,(float)z);}
    void func_179094_E(){stack.pushPose();}
    void func_179121_F(){stack.popPose();}
    public void setupAnim(Parasite e,float a,float b,float c,float d,float f){
        subject=e;swing=a;amount=b;age=c;yaw=d;pitch=f;
    }
    public void renderToBuffer(PoseStack pose,VertexConsumer vc,int l,int o,float r,float g,float b,float a){
        stack=pose;vertices=vc;light=l;overlay=o;red=r;green=g;blue=b;alpha=a;
        pose.pushPose();
        for(ModelRenderer part:all)part.reset();
        func_78086_a(subject,swing,amount,subject==null?0:age-subject.tickCount);
        func_78087_a(swing,amount,age,yaw,pitch,1/16f,subject);
        func_78088_a(subject,swing,amount,age,yaw,pitch,1/16f);
        pose.popPose();
        stack=null;vertices=null;subject=null;
    }
}

class ModelRenderer {
    static final Set<Direction> SIDES=EnumSet.allOf(Direction.class);
    final OldModel owner;
    int u,v;
    float field_78795_f,field_78796_g,field_78808_h,field_78800_c,field_78797_d,field_78798_e;
    float field_82906_o,field_82908_p,field_82907_q;
    boolean field_78809_i,field_78807_k,field_78806_j=true;
    private float[] defaults;
    final List<ModelPart.Cube> cubes=new ArrayList<>(1);
    final List<ModelRenderer> children=new ArrayList<>(2);
    final ModelPart part=new ModelPart(cubes,Map.of());
    ModelRenderer(OldModel owner,int u,int v){this.owner=owner;this.u=u;this.v=v;owner.add(this);}
    ModelRenderer(OldModel owner){this(owner,0,0);}
    ModelRenderer func_78784_a(int u,int v){this.u=u;this.v=v;return this;}
    void func_78793_a(float x,float y,float z){field_78800_c=x;field_78797_d=y;field_78798_e=z;}
    void func_78790_a(float x,float y,float z,int w,int h,int d,float inflate){
        cubes.add(new ModelPart.Cube(u,v,x,y,z,w,h,d,inflate,inflate,inflate,field_78809_i,owner.field_78090_t,owner.field_78089_u,SIDES));
    }
    void func_78792_a(ModelRenderer child){children.add(child);}
    void reset(){
        if(defaults==null)defaults=new float[]{field_78795_f,field_78796_g,field_78808_h,field_78800_c,field_78797_d,field_78798_e,field_82906_o,field_82908_p,field_82907_q};
        else{field_78795_f=defaults[0];field_78796_g=defaults[1];field_78808_h=defaults[2];field_78800_c=defaults[3];field_78797_d=defaults[4];field_78798_e=defaults[5];field_82906_o=defaults[6];field_82908_p=defaults[7];field_82907_q=defaults[8];}
    }
    void func_78785_a(float scale){
        if(field_78807_k||!field_78806_j)return;
        var s=owner.stack;
        s.pushPose();
        s.translate(field_82906_o,field_82908_p,field_82907_q);
        part.setPos(field_78800_c*scale*16,field_78797_d*scale*16,field_78798_e*scale*16);
        part.setRotation(field_78795_f,field_78796_g,field_78808_h);
        part.translateAndRotate(s);
        for(var c:cubes)c.compile(s.last(),owner.vertices,owner.light,owner.overlay,owner.red,owner.green,owner.blue,owner.alpha);
        for(var child:children)child.func_78785_a(scale);
        s.popPose();
    }
}
