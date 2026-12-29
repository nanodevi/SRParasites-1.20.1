package local.srp;

import java.nio.file.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

// The opt-in multiplayer fixture is excluded from the release. Only a local
// test server and a specifically named target are eligible for the melee test.
@Mod.EventBusSubscriber(modid="srparasites",value=Dist.CLIENT)
public final class ValidationNetwork {
    private static final boolean ENABLED=Boolean.getBoolean("srp.networkTest");
    private static String previous="";
    private static int ticks;
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event)throws java.io.IOException{
        if(!ENABLED||event.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();
        if(Files.isRegularFile(Path.of("network.quit"))){mc.stop();return;}
        if(mc.level==null||mc.player==null||mc.gameMode==null||mc.getCurrentServer()==null||
            !mc.getCurrentServer().ip.startsWith("127.0.0.1:")||++ticks%5!=0)return;
        String state="dimension="+mc.level.dimension().location()+" ready="+(mc.screen==null)+" tick="+mc.level.getGameTime();
        var area=mc.player.getBoundingBox().inflate(24);
        for(var p:mc.level.getEntitiesOfClass(MultipartParasite.class,area)){
            if(!p.id.equals("ada_longarms")||p.getCustomName()==null||!p.getCustomName().getString().equals("StageProbe"))continue;
            var left=p.getParts()[0];var right=p.getParts()[1];
            state+=" parent="+p.getId()+" left="+left.getId()+"/"+left.isPickable()+" right="+right.getId()+"/"+right.isPickable();
            if(mc.screen==null&&p.tickCount>=4&&left.isPickable()&&Files.isRegularFile(Path.of("network.attack"))){
                var from=mc.player.getEyePosition();
                var to=left.getBoundingBox().getCenter().add(left.position().subtract(p.position()).multiply(1,0,1).normalize().scale(.18));
                var hit=ProjectileUtil.getEntityHitResult(mc.player,from,to,new AABB(from,to).inflate(1),Entity::isPickable,16);
                if(hit!=null&&hit.getEntity()==left&&Files.deleteIfExists(Path.of("network.attack"))){
                    System.out.println("[SRP-NET] melee="+left.getId());
                    mc.gameMode.attack(mc.player,left);
                }
            }
        }
        state+=" detached="+mc.level.getEntitiesOfClass(Tendril.class,area).size();
        String key=state.replaceFirst(" tick=[0-9]+","");
        if(!key.equals(previous)||ticks%40==0){
            System.out.println("[SRP-NET] "+state);
            previous=key;
        }
        if(mc.screen==null&&Files.deleteIfExists(Path.of("network.capture")))
            Screenshot.grab(mc.gameDirectory,"stage-"+ticks+".png",mc.getMainRenderTarget(),c->System.out.println("[SRP-NET] captured"));
    }
}
