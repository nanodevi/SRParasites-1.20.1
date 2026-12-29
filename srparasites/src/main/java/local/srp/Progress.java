package local.srp;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.network.chat.Component;

final class Progress extends SavedData {
    static final int LIMIT=2_100_000_000;
    private static final String[] SOUNDS={"zero","one","two","three","four","five","six","seven","eight","nine","ten"};
    int phase,points;
    boolean preventGain,preventLoss;
    long cooldown;
    private boolean legacyPositive;
    private CompoundTag repairBackup;

    static Progress get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(tag->{
            var data=load(tag);
            if(data.legacyPositive)com.mojang.logging.LogUtils.getLogger().warn(
                "Preserved legacy dormant SRP points {} in {}. Review /srpevolution getpoints before using repair_start.",
                data.points,level.dimension().location());
            return data;
        },()->{
            var start=EvolutionRules.start(level);
            var data=new Progress();
            data.phase=start.phase();
            data.points=start.points();
            data.setDirty();
            return data;
        },"srparasites_evolution");
    }
    static Progress load(CompoundTag t) {
        var d=new Progress();
        d.phase=t.getInt("Phase");
        d.points=t.getInt("Points");
        d.cooldown=t.getLong("NextGain");
        d.preventGain=t.getBoolean("PreventGain");
        d.preventLoss=t.getBoolean("PreventLoss");
        d.legacyPositive=d.phase==-1&&d.points>0&&(!t.contains("DataVersionSRP")||t.getBoolean("LegacyPositive"));
        if(t.contains("BeforeStartRepair",10))d.repairBackup=t.getCompound("BeforeStartRepair").copy();
        return d;
    }
    public CompoundTag save(CompoundTag t) {
        t.putInt("DataVersionSRP",1);
        t.putBoolean("PreventGain",preventGain);
        t.putBoolean("PreventLoss",preventLoss);
        t.putInt("Phase",phase);
        t.putInt("Points",points);
        t.putLong("NextGain",cooldown);
        if(legacyPositive)t.putBoolean("LegacyPositive",true);
        if(repairBackup!=null)t.put("BeforeStartRepair",repairBackup.copy());
        return t;
    }
    boolean repairStart(ServerLevel level) {
        var start=EvolutionRules.start(level);
        if(!legacyPositive||phase!=-1||points<=0||start.phase()!=-1||start.points()>=0||repairBackup!=null)return false;
        repairBackup=save(new CompoundTag());
        points=start.points();
        legacyPositive=false;
        setDirty();
        return true;
    }
    Catalog.Phase current(){return Catalog.phases.get(Math.max(0,phase));}
    int nextThreshold(){return phase<0?0:phase==10?LIMIT:Catalog.phases.get(phase+1).threshold();}
    void setPhase(ServerLevel level,int value) {
        if(value< -2||value>10)throw new IllegalArgumentException("Invalid phase "+value);
        int old=phase;
        phase=value;
        var start=EvolutionRules.start(level);
        points=phase==-2?0:phase==-1?(start.phase()==-1?start.points():-10):current().threshold();
        cooldown=0;
        legacyPositive=false;
        setDirty();
        EvolutionLocks.get(level).reached(level,old,phase,true);
    }
    boolean setPoints(ServerLevel level,int value) {
        if(phase==-2)return false;
        int old=phase;
        points=Math.max(-LIMIT,Math.min(LIMIT,value));
        if(points<0)phase=-1;
        cooldown=0;
        legacyPositive=false;
        advance(level,old,true);
        return true;
    }
    boolean permits(ServerLevel level,boolean gain) {
        if(phase==-2||!Settings.EVOLUTION.get()||level.getGameTime()<cooldown)return false;
        if(Settings.REQUIRE_PLAYER.get()&&level.players().isEmpty())return false;
        if(gain?preventGain:preventLoss)return false;
        return EvolutionRules.permitted(level,gain);
    }
    boolean change(ServerLevel level,int delta,boolean forced) {
        if(phase==-2||delta==0||(!forced&&!permits(level,delta>0)))return false;
        long amount=delta;
        if(!forced&&delta>0)amount=Math.round(delta*Settings.GAIN.get());
        if(amount==0)return false;
        int old=phase;
        // Dormant worlds carry debt. Only an active dimension has a zero floor.
        points=(int)Math.max(phase==-1?-LIMIT:0,Math.min((long)LIMIT,points+amount));
        legacyPositive=false;
        advance(level,old,forced);
        return true;
    }
    private void advance(ServerLevel level,int old,boolean forced) {
        if(phase==-1&&points>0)phase=0;
        if(phase>=0) {
            // Equality deliberately keeps the current side of the boundary.
            while(phase<10&&points>nextThreshold())phase++;
            while(phase>0&&points<current().threshold())phase--;
        }
        if(phase!=old) {
            cooldown=forced?0:level.getGameTime()+20L*current().delay();
            EvolutionLocks.get(level).reached(level,old,phase,true);
            var sound=phase<0?null:SRP.sound("evolution.phase"+SOUNDS[phase]);
            for(var p:level.players()) {
                p.sendSystemMessage(Component.translatable("srp.phase",phase,points));
                if(sound!=null)p.playNotifySound(sound,net.minecraft.sounds.SoundSource.HOSTILE,1,1);
            }
        }
        setDirty();
    }
    Component info(ServerLevel level) {
        Object next=phase==-2?"OFF":phase==10?"MAX":nextThreshold();
        var out=Component.translatable("srp.report",phase,points,next,Math.max(0,(cooldown-level.getGameTime()+19)/20));
        if(legacyPositive)out.append(Component.translatable("srp.legacy_start"));
        return out;
    }
}
