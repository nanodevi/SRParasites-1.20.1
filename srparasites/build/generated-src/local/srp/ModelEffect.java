package local.srp;
import net.minecraft.util.Mth;
public abstract class ModelEffect
extends ModelSRP {
    public void renderTwo(ModelRenderer in, float ageInTicks, float f5, float width, float height, double n1, float n2, double n3, double n4) {
        double f1 = n1 + (double)Mth.sin((float)(ageInTicks * n2)) * n3 + n4;
        this.func_179094_E();
        this.func_179109_b((float)in.field_82906_o, (float)in.field_82908_p, (float)in.field_82907_q);
        this.func_179109_b((float)(in.field_78800_c * f5), (float)(in.field_78797_d * f5), (float)(in.field_78798_e * f5));
        this.func_179139_a((double)(f1 + (double)width), (double)(f1 + (double)height), (double)(f1 + (double)width));
        this.func_179109_b((float)(-in.field_82906_o), (float)(-in.field_82908_p), (float)(-in.field_82907_q));
        this.func_179109_b((float)(-in.field_78800_c * f5), (float)(-in.field_78797_d * f5), (float)(-in.field_78798_e * f5));
        in.func_78785_a(f5);
        this.func_179121_F();
    }
}

