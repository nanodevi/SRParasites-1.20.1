package local.srp;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;

final class Scent {
    static final List<String[]> levels=Catalog.table("scents");
    static final int[] bonus={-200,5,20,50,90,150,240,360,500,600,800};
    static void death(ServerLevel s,Parasite v){
        var d=Progress.get(s);
        if(!Settings.SCENTS.get()||d.phase<=0||v.getRandom().nextDouble()>=.07)return;
        var nearby=s.getEntitiesOfClass(Payload.class,v.getBoundingBox().inflate(40),p->p.id.equals("scent"));
        if(!nearby.isEmpty()){
            var mark=nearby.get(0);mark.life=Math.max(0,mark.life-100);mark.power+=5;return;
        }
        var mark=SRP.aux.get("scent").get().create(s);
        mark.setPos(v.position());mark.setNoGravity(true);mark.setInvisible(true);mark.power=bonus[d.phase];
        s.addFreshEntity(mark);
    }
    static void follow(ServerLevel s,net.minecraft.world.entity.LivingEntity target){
        follow(s,target,bonus[Math.max(0,Progress.get(s).phase)]);
    }
    static void lure(ServerLevel s,Player target,int tier){
        follow(s,target,Integer.parseInt(levels.get(tier)[1]));
    }
    private static void follow(ServerLevel s,net.minecraft.world.entity.LivingEntity target,int power){
        if(!Settings.SCENTS.get()||target instanceof Player pl&&(pl.isCreative()||pl.isSpectator()))return;
        var nearby=s.getEntitiesOfClass(Payload.class,target.getBoundingBox().inflate(64),a->a.id.equals("scent"));
        if(nearby.size()>=3||nearby.stream().anyMatch(x->x.getOwner()==target))return;
        var mark=SRP.aux.get("scent").get().create(s);
        mark.setOwner(target);mark.setPos(target.position());mark.setNoGravity(true);mark.setInvisible(true);
        mark.power=power;
        s.addFreshEntity(mark);
    }
    static void update(Payload scent,ServerLevel s){
        if(++scent.life>1200){scent.discard();return;}
        if(scent.life%20!=0)return;
        var random=s.random;
        s.sendParticles(ParticleTypes.CRIMSON_SPORE,scent.getX(),scent.getY()+.5,scent.getZ(),4,.5,.8,.5,.02);
        var target=scent.getOwner() instanceof net.minecraft.world.entity.LivingEntity v?v:s.getNearestPlayer(scent,40);
        if(target==null||!target.isAlive()||target instanceof Player pl&&(pl.isCreative()||pl.isSpectator()))return;
        if(scent.getOwner()==target)scent.setPos(target.position());
        if(scent.life%100!=0||!Ecology.room(s,scent.blockPosition(),16))return;
        String[] row=levels.get(0);
        for(String[] t:levels)if(scent.power>=Integer.parseInt(t[1]))row=t;
        if(scent.waves==0)scent.waves=random.nextIntBetweenInclusive(Integer.parseInt(row[4]),Integer.parseInt(row[5]));
        String[] pool=row[6].split("\\|");
        int size=random.nextIntBetweenInclusive(Integer.parseInt(row[2]),Integer.parseInt(row[3]));
        for(int i=0;i<size;i++){
            double theta=random.nextFloat()*Math.PI*2;
            int r=random.nextIntBetweenInclusive(7,40);
            BlockPos p=scent.blockPosition().offset((int)(Math.sin(theta)*r),0,(int)(Math.cos(theta)*r));
            if(!s.hasChunkAt(p))continue;
            p=s.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,p);
            if(Math.abs(p.getY()-scent.getY())>20)continue;
            var m=Ecology.spawn(s,pool[random.nextInt(pool.length)],Vec3.atBottomCenterOf(p));if(m!=null)m.setTarget(target);
        }
        if(SRP.sound("scent.wave")!=null)scent.playSound(SRP.sound("scent.wave"),1,1);
        if(--scent.waves==0)scent.discard();
    }
}
