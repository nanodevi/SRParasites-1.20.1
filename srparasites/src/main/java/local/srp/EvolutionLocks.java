package local.srp;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

// Evolution is local to a dimension. As in SRPSaveData, the species unlocks
// are shared by the whole save and survive phase decreases.
final class EvolutionLocks extends SavedData {
    private final List<EvolutionRules.Lock> rules=Settings.LOCKS.get().stream().map(EvolutionRules::lock).toList();
    private final Set<String> unlocked=new TreeSet<>();
    private final Set<String> locked=new TreeSet<>();
    private final Map<Integer,List<Catalog.Spawn>> spawnTables=new HashMap<>();
    private boolean initialized;

    private EvolutionLocks() {
        for(var rule:rules)locked.add(rule.mob());
    }
    static EvolutionLocks get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
            EvolutionLocks::load,EvolutionLocks::new,"srparasites_unlocks");
    }
    private static EvolutionLocks load(CompoundTag tag) {
        var data=new EvolutionLocks();
        for(Tag name:tag.getList("Unlocked",Tag.TAG_STRING))data.unlocked.add(name.getAsString());
        data.locked.removeAll(data.unlocked);
        data.initialized=tag.getBoolean("Initialized");
        return data;
    }
    public CompoundTag save(CompoundTag tag) {
        var list=new ListTag();
        for(String name:unlocked)list.add(StringTag.valueOf(name));
        tag.put("Unlocked",list);
        tag.putBoolean("Initialized",initialized);
        return tag;
    }
    static void initialize(MinecraftServer server) {
        var data=get(server.overworld());
        if(data.initialized)return;
        // First run on an older world: only current phases are known.
        for(var level:server.getAllLevels())
            data.reached(level,-2,Progress.get(level).phase,false);
        data.initialized=true;
        data.setDirty();
    }
    void reached(ServerLevel level,int previous,int next,boolean announce) {
        if(locked.isEmpty()||next<0)return;
        String dim=level.dimension().location().toString();
        for(var rule:rules) {
            if(!rule.dimension().equals(dim) || next<rule.phase() ||
               (previous>=rule.phase() && next!=rule.phase()) || !locked.remove(rule.mob()))continue;
            unlocked.add(rule.mob());
            spawnTables.clear();
            setDirty();
            if(announce&&Catalog.mobs.containsKey(rule.mob())) {
                var mob=Component.translatable("entity.srparasites."+rule.mob());
                level.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("srp.unlocked",mob),false);
            }
        }
    }
    boolean locked(String id) {return locked.contains(id);}
    List<Catalog.Spawn> spawns(Catalog.Phase phase) {
        if(locked.isEmpty())return phase.choices();
        return spawnTables.computeIfAbsent(phase.number(),n->phase.choices().stream()
            .filter(v->!locked(v.id())).toList());
    }
    void reset() {
        spawnTables.clear();
        unlocked.clear();
        locked.clear();
        for(var rule:rules)locked.add(rule.mob());
        initialized=true;
        setDirty();
    }
    Component report() {
        var out=Component.translatable("srp.locks",locked.size());
        for(var rule:rules)if(locked.contains(rule.mob())) {
            out.append("\n"+rule.dimension()+" / "+rule.phase()+" → srparasites:"+rule.mob());
            if(!Catalog.mobs.containsKey(rule.mob()))out.append(Component.translatable("srp.reserved"));
        }
        return out;
    }
}
