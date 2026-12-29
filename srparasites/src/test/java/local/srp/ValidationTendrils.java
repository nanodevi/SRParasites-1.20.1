package local.srp;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.phys.*;
import static local.srp.Validation.*;

final class ValidationTendrils {
    static final String[] IDS={"ada_longarms","ada_reeker","ada_summoner","ada_bolster","marauder","vigilante"};
    static volatile int target;
    static volatile boolean sent,received;
    static MultipartParasite live;
    static float arrowHP;

    static int vertices(OldModel model,Parasite mob){
        var pose=new PoseStack();
        var vc=new Counter();
        model.setupAnim(mob,1,.5f,13,0,0);
        model.renderToBuffer(pose,vc,0,0,1,1,1,1);
        if(!pose.clear())throw new AssertionError("tendril pose");
        return vc.n;
    }
    static int models(Minecraft mc){
        for(String id:IDS){
            var p=SRP.mobs.get(id).get().create(mc.level);
            var model=Models.create(p.info.model());
            int all=vertices(model,p);
            p.getEntityData().set(Parasite.PARTS,6);
            int right=vertices(model,p);
            p.getEntityData().set(Parasite.PARTS,4);
            int neither=vertices(model,p);
            p.getEntityData().set(Parasite.PARTS,5);
            int left=vertices(model,p);
            p.getEntityData().set(Parasite.PARTS,7);
            if(neither<=0||all<=right||all<=left||neither>=right||neither>=left||
                all+neither!=right+left||vertices(model,p)!=all)
                throw new AssertionError("side visibility "+id+" "+all+"/"+left+"/"+right+"/"+neither);
        }
        note("OK six paired models hide each side independently and reset between renders");
        var dragon=SRP.mobs.get("sim_dragone").get().create(mc.level);
        var body=Models.create(dragon.info.model());
        int full=vertices(body,dragon);
        for(int mask:new int[]{3,5,6}){
            dragon.getEntityData().set(Parasite.PARTS,mask);
            if(vertices(body,dragon)>=full)throw new AssertionError("dragon part mask "+mask);
        }
        var pillar=SRP.mobs.get("dispatcher_siv").get().create(mc.level);
        var rendererHead=new Client.DispatcherHead((Client.Renderer)mc.getEntityRenderDispatcher().getRenderer(pillar));
        var poseHead=new PoseStack();var vcHead=new Counter();
        rendererHead.render(poseHead,rt->vcHead,0,pillar,0,0,.5f,7,0,0);
        check(poseHead.clear()&&vcHead.n>0&&mc.getResourceManager().getResource(Client.DispatcherHead.TEXTURE).isPresent(),
            "dispatcher IV head layer and dragon wing/head geometry");
        var drop=SRP.TENDRIL.get().create(mc.level);
        var renderer=(TendrilRenderer)mc.getEntityRenderDispatcher().getRenderer(drop);
        String[] textures={"shyco","nogla","canra","bano","esor","anged","dragonelw","dragonerw"};
        for(int i=0;i<textures.length;i++){
            drop.setSkin(i+1);
            var tex=renderer.getTextureLocation(drop);
            if(!tex.getPath().endsWith("/tendril"+textures[i]+".png")||mc.getResourceManager().getResource(tex).isEmpty())
                throw new AssertionError("tendril texture "+tex);
            for(int age:new int[]{6,50}){
                drop.tickCount=age;
                var pose=new PoseStack();var vc=new Counter();
                renderer.render(drop,0,.5f,pose,rt->vc,0);
                if(!pose.clear()||vc.n==0)throw new AssertionError("tendril render "+tex);
            }
        }
        return textures.length;
    }
    static void client(Minecraft mc){
        if(target==0||received||!(mc.level.getEntity(target) instanceof MultipartParasite p))return;
        var left=p.getParts()[0];var right=p.getParts()[1];
        if(!sent){
            if(p.tickCount<3||mc.screen!=null)return;
            var from=mc.player.getEyePosition();
            // Aim inside the exposed outer half, away from the parent's overlapping hitbox.
            var to=left.getBoundingBox().getCenter().add(left.position().subtract(p.position())
                .multiply(1,0,1).normalize().scale(.18));
            var ray=ProjectileUtil.getEntityHitResult(mc.player,from,to,new AABB(from,to).inflate(1),Entity::isPickable,16);
            if(ray==null||ray.getEntity()!=left)note("Ray "+from+" -> "+to+" hit "+(ray==null?"nothing":ray.getEntity())+" expected "+left);
            check(ray!=null&&ray.getEntity()==left&&left.getId()==target+1&&right.getId()==target+2,
                "client ray selects left tendril with server part ID");
            mc.gameMode.attack(mc.player,left);
            sent=true;
        }else if(!left.isPickable()&&right.isPickable()&&p.getParasiteStatus()==25){
            var nearby=mc.level.getEntitiesOfClass(Tendril.class,p.getBoundingBox().inflate(3));
            if(nearby.size()!=1)return;
            check(nearby.get(0).skin()==1&&p.getLeft()==0&&p.getRight()>0,
                "tracked severed side, stun and detached mob received by client");
            received=true;
        }
    }
    static MultipartParasite spawn(ServerLevel s,String id,Vec3 pos){
        var p=(MultipartParasite)Ecology.spawn(s,id,pos);
        p.setNoAi(true);p.setYRot(0);p.setYBodyRot(0);p.setYHeadRot(0);
        p.lastLearn=s.getGameTime();
        return p;
    }
    static void server(ServerLevel s,ServerPlayer player){
        var pos=at.add(-9,0,-9);
        var box=new AABB(pos,pos).inflate(5);
        var magic=s.damageSources().magic();
        for(int i=0;i<IDS.length;i++){
            String id=IDS[i];
            var p=spawn(s,id,pos);
            var left=p.getParts()[0];var right=p.getParts()[1];
            float half=p.getMaxHealth()*.5f;
            int cap=i<4?8:12;
            if(p.adaptationLimit()!=cap||left.health!=half||right.health!=half||
               s.getEntityOrPart(p.getId()+1)!=left||s.getEntityOrPart(p.getId()+2)!=right)
                throw new AssertionError("side initialization "+id);
            float offset=new float[]{.7f,.9f,.9f,1.1f,.9f,1.1f}[i];
            float elevation=new float[]{1.4f,.9f,1.8f,2.2f,1.5f,2.3f}[i];
            float height=new float[]{2,2,1.7f,1.1f,2,.9f}[i];
            float width=new float[]{.6f,.6f,.6f,.8f,.6f,.7f}[i];
            if(left.position().distanceTo(pos.add(offset,elevation,0))>.001||
                Math.abs(left.getBoundingBox().getYsize()-height)>.001||Math.abs(left.getBoundingBox().getXsize()-width)>.001)
                throw new AssertionError("side box "+id);
            p.setYRot(90);
            if(right.position().distanceTo(pos.add(0,elevation,-offset))>.001)throw new AssertionError("yaw "+id);
            p.adaptation.putInt("magic",10);
            if(left.hurt(magic,half)||left.health!=half||!p.hurt(s.damageSources().generic(),2)||right.health!=half||
                left.hurt(s.damageSources().generic(),1)||left.health!=half)throw new AssertionError("rejected/body hit "+id);
            p.invulnerableTime=0;
            if(!right.hurt(s.damageSources().generic(),3)||right.health!=half-3||left.health!=half)
                throw new AssertionError("partial right "+id);
            p.invulnerableTime=0;
            float before=p.getHealth();
            int hits=i<4?5:7;
            float maxHit=p.getMaxHealth()/hits+p.getMaxHealth()%hits*.5f;
            if(!left.hurt(s.damageSources().generic(),half)||Math.abs(before-p.getHealth()-maxHit)>.01||
                left.isPickable()||left.canBeHitByProjectile()||left.hurt(magic,half)||!right.isPickable()||
                p.adaptationLimit()!=cap/2||!p.adaptation.isEmpty()||p.getParasiteStatus()!=25||
                !p.hasEffect(SRP.effect("bleed"))||!p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)||
                p.getEffect(SRP.effect("rage")).getAmplifier()!=1||p.doHurtTarget(player))
                throw new AssertionError("first sever "+id+" lost "+(before-p.getHealth()));
            var drops=s.getEntitiesOfClass(Tendril.class,box);
            if(drops.size()!=1||drops.get(0).skin()!=i+1||p.prey(drops.get(0))||
                drops.get(0).position().distanceTo(left.position())>.001)throw new AssertionError("detached "+id);
            var nbt=p.saveWithoutId(new CompoundTag());
            var old=SRP.mobs.get(id).get().create(s);
            var legacy=nbt.copy();
            legacy.remove("parasiteleftTendril");legacy.remove("parasiterightTendril");legacy.remove("TendrilStun");
            old.load(legacy);
            if(old.getLeft()!=0||old.getRight()==0||old.adaptationLimit()!=cap/2)throw new AssertionError("legacy mask "+id);
            var copy=(MultipartParasite)SRP.mobs.get(id).get().create(s);
            copy.load(nbt);
            if(copy.getParts()[0].isPickable()||copy.getParts()[1].health!=half-3||copy.adaptationLimit()!=cap/2||
                copy.getParasiteStatus()!=25)throw new AssertionError("side NBT "+id);
            p.invulnerableTime=0;
            if(!right.hurt(s.damageSources().generic(),half-3)||p.adaptationLimit()!=0||right.isPickable()||
               s.getEntitiesOfClass(Tendril.class,box).size()!=2)throw new AssertionError("second sever "+id);
            p.invulnerableTime=0;p.adaptation.putInt("magic",10);p.lastLearn=-100;
            if(!p.hurt(magic,1)||p.adaptationLimit()!=0)throw new AssertionError("zero capacity "+id);
            p.discard();
            if(s.getEntityOrPart(left.getId())!=null||s.getEntityOrPart(right.getId())!=null)
                throw new AssertionError("leaked Forge parts "+id);
            for(var t:s.getEntitiesOfClass(Tendril.class,box))t.discard();
            note("OK paired hitboxes, two cuts, capacity "+cap+" -> "+cap/2+" -> 0, NBT and cleanup "+id);
        }
        var retained=spawn(s,"ada_longarms",pos);
        for(int i=0;i<5;i++)retained.adaptation.putInt("type"+i,2);
        retained.getParts()[0].hurt(magic,48);
        check(retained.adaptation.size()==5&&retained.adaptationLimit()==4,"positive cut keeps longer resistance list as in original bytecode");
        retained.discard();
        for(var t:s.getEntitiesOfClass(Tendril.class,box))t.discard();
        try{
            Settings.TENDRIL_HEALTH.set(.75);
            Settings.ADAPTATION.set(false);
            var configured=spawn(s,"ada_longarms",pos);
            configured.adaptation.putInt("magic",10);
            check(configured.getParts()[0].health==71.25f&&configured.getParts()[0].hurt(magic,10)&&
                configured.getParts()[0].health==61.25f,"custom tendril health and disabled adaptation");
            configured.discard();
        }finally{
            Settings.TENDRIL_HEALTH.set(.5);
            Settings.ADAPTATION.set(true);
        }

        otherParts(s,pos);
        live=spawn(s,"ada_longarms",at.add(0,0,2.45));
        var arrow=new Arrow(s,live.getX()-.95,live.getY()+2,live.getZ()-2);
        arrow.setDeltaMovement(0,0,2);arrow.setBaseDamage(2);s.addFreshEntity(arrow);arrow.tick();
        arrowHP=live.getParts()[1].health;
        check(arrow.isRemoved()&&arrowHP==43.5f&&live.getParts()[0].health==47.5f,"arrow collision only damages the right tendril and parent");
        live.invulnerableTime=0;
        check(live.getParts()[0].hurt(magic,47.4f),"prepare client melee target");
        live.invulnerableTime=0;
        target=live.getId();
    }
    static void otherParts(ServerLevel s,Vec3 pos){
        check(Catalog.parts.size()==16&&Catalog.parts.values().stream().mapToInt(java.util.List::size).sum()==27,
            "27 original hitboxes on 16 registered mobs");
        var magic=s.damageSources().magic();
        int weak=0,body=0;
        for(String id:new String[]{"beckon_siv","dispatcher_siv","heed","ada_arachnida","overseer","warden","haunter","carrier_colony","anc_overlord"}){
            var p=spawn(s,id,pos);
            for(var part:p.getParts()){
                float before=p.getHealth();
                p.invulnerableTime=0;
                boolean normal=id.equals("haunter")||id.equals("anc_overlord");
                if(s.getEntityOrPart(part.getId())!=part||!part.hurt(magic,2)||before-p.getHealth()!=(normal?2:6)||
                    !part.isPickable()||part.detachable)throw new AssertionError("weak point "+id+"/"+part.box.name());
                if(normal)body++;else weak++;
            }
            p.discard();
        }
        check(weak==8&&body==4,"eight triple-damage weak points and four normal body regions");
        var box=new AABB(pos,pos).inflate(7);
        for(int index=0;index<2;index++){
            var d=spawn(s,"sim_dragone",pos);
            d.dragonFlight(true);
            var wing=d.getParts()[index];
            if(!d.isNoGravity()||!"missile".equals(d.combat.missile())||!wing.hurt(magic,130))throw new AssertionError("wing hit");
            d.dragonFlight(true);
            var debris=s.getEntitiesOfClass(Tendril.class,box);
            check(!d.flying&&!d.isNoGravity()&&d.combat.missile()==null&&d.getParts()[1-index].isPickable()&&
                !wing.isPickable()&&debris.size()==1&&debris.get(0).skin()==7+index,"dragon wing "+index+" grounds body and blocks takeoff");
            d.discard();debris.get(0).discard();
        }
        var dragon=spawn(s,"sim_dragone",pos);dragon.dragonFlight(true);
        var head=dragon.getParts()[2];
        check(Math.abs(head.getZ()-pos.z-4*Math.cos(Math.toRadians(10)))<.001&&head.hurt(magic,130)&&!head.hurt(magic,130)&&
            dragon.flying&&dragon.combat.missile()==null,"dragon head hit disables aerial missiles without removing wings");
        var heads=s.getEntitiesOfClass(Parasite.class,box,m->m.id.equals("sim_dragonehead"));
        var copy=(MultipartParasite)SRP.mobs.get("sim_dragone").get().create(s);
        copy.load(dragon.saveWithoutId(new CompoundTag()));
        check(heads.size()==1&&heads.get(0).getSkin()==5&&copy.getHead()==0&&copy.flying&&
            copy.getParts()[0].isPickable()&&!copy.getParts()[2].isPickable(),"single detached dragon head and NBT restore");
        dragon.discard();heads.get(0).discard();
    }
    static void lineup(ServerLevel s,ServerPlayer player){
        for(var v:s.getEntitiesOfClass(Parasite.class,new AABB(at,at).inflate(12),m->m.isNoAi()&&m.getZ()<at.z-3))v.discard();
        player.teleportTo(s,at.x,at.y,at.z,180,-1);
        for(int i=0;i<3;i++){
            var p=spawn(s,"ada_longarms",at.add(-3.8+3.8*i,0,-6.5));
            for(int j=0;j<i;j++){
                p.invulnerableTime=0;
                if(!p.getParts()[j].hurt(s.damageSources().magic(),48))throw new AssertionError("lineup");
            }
        }
    }
    static void towers(ServerLevel s,ServerPlayer player){
        var area=new AABB(at,at).inflate(18);
        for(var v:s.getEntitiesOfClass(Parasite.class,area))v.discard();
        for(var v:s.getEntitiesOfClass(Tendril.class,area))v.discard();
        player.teleportTo(s,at.x,at.y,at.z,180,-14);
        spawn(s,"dispatcher_siv",at.add(-4,0,-11));
        spawn(s,"beckon_siv",at.add(4,0,-11));
    }
    static void finish(ServerLevel s){
        check(sent&&received&&live.getLeft()==0&&live.getParts()[1].health==arrowHP&&live.adaptationLimit()==4,
              "client melee packet severs exactly one side on integrated server");
        check(live.getParasiteStatus()!=25,"stun expires on a tracked mob");
        var drops=s.getEntitiesOfClass(Tendril.class,live.getBoundingBox().inflate(4));
        check(drops.size()==1&&drops.get(0).isAlive()&&drops.get(0).onGround()&&drops.get(0).getTarget()==null,
              "detached tendril lands and remains passive");
        target=0;
        live.discard();
        for(var drop:drops)drop.discard();
    }
    static void saveFixture(ServerLevel s){
        var p=spawn(s,"ada_summoner",at.add(4,0,3));
        p.addTag("srp.fixture");p.setPersistenceRequired();
        p.getParts()[1].hurt(s.damageSources().magic(),3);
        p.invulnerableTime=0;
        p.getParts()[0].hurt(s.damageSources().magic(),50);
        var drop=s.getEntitiesOfClass(Tendril.class,p.getBoundingBox().inflate(3)).get(0);
        drop.addTag("srp.fixture");drop.setPersistenceRequired();
        check(p.getLeft()==0&&p.getParts()[1].health==47&&drop.skin()==3,"save severed summoner and skin 3 for restart");
    }
    static void reloaded(ServerLevel s){
        var area=new AABB(at,at).inflate(20);
        var parents=s.getEntitiesOfClass(MultipartParasite.class,area,p->p.getTags().contains("srp.fixture"));
        var drops=s.getEntitiesOfClass(Tendril.class,area,t->t.getTags().contains("srp.fixture"));
        check(parents.size()==1&&drops.size()==1&&drops.get(0).skin()==3,"world reload restores one detached Canra without duplicates");
        var p=parents.get(0);
        check(!p.getParts()[0].isPickable()&&p.getParts()[1].health==47&&p.adaptationLimit()==4&&
            s.getEntityOrPart(p.getId()+2)==p.getParts()[1],"world reload preserves severed side, partial HP and resistance limit");
    }
}
