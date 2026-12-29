package local.srp;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

final class CystScreen extends AbstractContainerScreen<Cyst.Menu> {
    static final ResourceLocation CHEST=ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    CystScreen(Cyst.Menu menu,Inventory inv,Component title){
        super(menu,inv,title);imageHeight=204;inventoryLabelY=110;
    }
    protected void renderBg(GuiGraphics g,float partial,int mouseX,int mouseY){
        int x=leftPos,y=topPos;
        g.blit(CHEST,x,y,0,0,176,17);
        g.blit(CHEST,x,y+17,0,17,7,90);
        g.blit(CHEST,x+169,y+17,169,17,7,90);
        g.fill(x+7,y+17,x+169,y+107,0xffc6c6c6);
        g.blit(CHEST,x+16,y+17,7,17,144,90);
        g.blit(CHEST,x,y+107,0,125,176,97);
    }
    public void render(GuiGraphics g,int mouseX,int mouseY,float partial){
        renderBackground(g);super.render(g,mouseX,mouseY,partial);renderTooltip(g,mouseX,mouseY);
    }
}
