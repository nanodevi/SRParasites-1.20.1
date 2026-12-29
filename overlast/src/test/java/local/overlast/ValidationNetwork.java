package local.overlast;

import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

// Record the state actually delivered to the remote HUD, including spectator
// suppression, without adding diagnostics to either release.
@Mod.EventBusSubscriber(modid="overlast",value=Dist.CLIENT)
public final class ValidationNetwork {
    private static final boolean ENABLED=Boolean.getBoolean("srp.networkTest");
    private static int ticks,draws;
    private static Sync last;
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(!ENABLED||e.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();
        if(mc.player==null||mc.level==null||mc.getCurrentServer()==null||
            !mc.getCurrentServer().ip.startsWith("127.0.0.1:")||Client.state==null)return;
        if(++ticks%20!=0&&Client.state.equals(last))return;
        last=Client.state;
        System.out.println("[OL-NET] dimension="+mc.level.dimension().location()+" tick="+mc.level.getGameTime()+
            " spectator="+mc.player.isSpectator()+" draws="+(Client.draws-draws)+" "+last);
        draws=Client.draws;
    }
}
