package local.srp;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.network.chat.Component;

final class Progress extends SavedData {
    int phase,points;
    boolean preventGain,preventLoss;
    long cooldown;
    static Progress get(ServerLevel level){
        return level.getDataStorage().computeIfAbsent(Progress::load,()->{
            var d=new Progress();
            if(level.dimension()!=Level.OVERWORLD){d.phase=-1;d.points=level.dimension()==Level.END?100:50;}
            return d;
        },"srparasites_evolution");
    }
    static Progress load(CompoundTag t){
        var d=new Progress();
        d.phase=t.getInt("Phase");d.points=t.getInt("Points");d.cooldown=t.getLong("NextGain");
        d.preventGain=t.getBoolean("PreventGain");d.preventLoss=t.getBoolean("PreventLoss");return d;
    }
    public CompoundTag save(CompoundTag t){
        t.putBoolean("PreventGain",preventGain);t.putBoolean("PreventLoss",preventLoss);t.putInt("Phase",phase);t.putInt("Points",points);t.putLong("NextGain",cooldown);return t;
    }
    Catalog.Phase current(){return Catalog.phases.get(Math.max(0,phase));}
    void setPhase(int p){phase=p;points=current().threshold();cooldown=0;setDirty();}
    void change(ServerLevel level,int delta,boolean command){
        if(!command&&(!Settings.EVOLUTION.get()||(delta>0&&(preventGain||level.getGameTime()<cooldown))||(delta<0&&preventLoss)))return;
        if(!command&&delta>0)delta=(int)Math.min(2100000000.0,Math.round(delta*Settings.GAIN.get()));
        points=(int)Math.max(0,Math.min(2100000000L,(long)points+delta));
        int old=phase;
        if(phase<0){if(points>0)phase=0;}
        else{
            while(phase<10&&points>Catalog.phases.get(phase+1).threshold())phase++;
            while(phase>0&&points<current().threshold())phase--;
        }
        if(phase!=old){
            cooldown=level.getGameTime()+(command?0:20L*current().delay());
            String[] names={"zero","one","two","three","four","five","six","seven","eight","nine","ten"};
            var sound=SRP.sound("evolution.phase"+names[Math.max(phase,0)]);
            for(var p:level.players()){
                p.sendSystemMessage(Component.translatable("srp.phase",phase,points));
                if(sound!=null)p.playNotifySound(sound,net.minecraft.sounds.SoundSource.HOSTILE,1,1);
            }
        }
        setDirty();
    }
    Component info(ServerLevel level){
        return Component.translatable("srp.report",phase,points,phase<10?Catalog.phases.get(phase+1).threshold():"MAX",Math.max(0,(cooldown-level.getGameTime())/20));
    }
}
