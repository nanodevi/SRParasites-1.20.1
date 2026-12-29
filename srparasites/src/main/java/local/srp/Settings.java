package local.srp;

import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;
final class Settings {
    static final ForgeConfigSpec SPEC;
    static final ForgeConfigSpec.BooleanValue NATURAL,CUSTOM,GRIEF,CYSTS,INFECTION,EVOLUTION,INFESTATION,ADAPTATION,NODES,SCENTS,REINFORCEMENTS;
    static final ForgeConfigSpec.IntValue CAP,CYST_DELAY;
    static final ForgeConfigSpec.DoubleValue GAIN,TENDRIL_HEALTH;
    static final ForgeConfigSpec.ConfigValue<List<? extends String>> STARTS,LOCKS,GAIN_DIMS,LOSS_DIMS;
    static final ForgeConfigSpec.BooleanValue GAIN_WHITELIST,LOSS_WHITELIST,REQUIRE_PLAYER;
    static {
        var b=new ForgeConfigSpec.Builder();
        b.push("parasites");
        NATURAL=b.comment("Use the spawn tables for the current evolution phase.").define("naturalSpawning",true);
        CUSTOM=b.comment("Separate phase spawner. Disable to use vanilla monster spawning with the same lists.").define("phaseCustomSpawner",true);
        GRIEF=b.comment("Allow listed parasites to break obstructions during pursuit. Also requires mobGriefing.").define("parasiteGriefing",true);
        CYSTS=b.comment("Allow active cysts to digest stored items.").define("cystActive",true);
        CYST_DELAY=b.comment("Seconds before an active cyst begins digesting stored items.").defineInRange("cystDelay",25,0,86400);
        CAP=b.comment("Maximum natural parasites within 128 blocks, plus 5 per additional player.").defineInRange("mobCap",40,1,500);
        INFECTION=b.define("callOfTheHive",true);
        ADAPTATION=b.define("damageAdaptation",true);
        TENDRIL_HEALTH=b.comment("Health of each new side tendril as a multiple of base maximum health.").defineInRange("tendrilHealth",.5d,.5d,100d);
        EVOLUTION=b.define("evolution",true);
        GAIN=b.comment("Multiplier for evolution points earned through play.").defineInRange("pointMultiplier",1d,0d,10000d);
        REINFORCEMENTS=b.define("reinforcements",true);
        INFESTATION=b.comment("Block spread also respects mobGriefing.").define("blockInfestation",true);
        SCENTS=b.define("scentWaves",true);
        NODES=b.define("nodeSpread",true);
        b.pop();
        b.push("evolutionRules");
        STARTS=b.comment("New dimensions only. dimension;phase;points. * is the fallback.",
            "Phase -2 disables evolution, -1 uses a signed starting debt. First exact match wins.")
            .worldRestart().defineListAllowEmpty(List.of("dimensionStarts"),()->EvolutionRules.STARTS,EvolutionRules::validStart);
        LOCKS=b.comment("Unlock natural spawns worldwide at dimension;phase;mob. Use registry names or SRP 1.9.21 IDs.",
            "Draconite (309) is reserved. Changing the list does not revoke recorded unlocks.")
            .worldRestart().defineListAllowEmpty(List.of("parasiteLocks"),()->EvolutionRules.LOCKS,EvolutionRules::validLock);
        GAIN_DIMS=b.comment("Block ordinary gains here, or restrict gains to this list if inverted.")
            .defineListAllowEmpty(List.of("gainDimensions"),List::of,EvolutionRules::dimension);
        GAIN_WHITELIST=b.define("gainDimensionsInverted",false);
        LOSS_DIMS=b.comment("Block ordinary losses here, or restrict losses to this list if inverted.")
            .defineListAllowEmpty(List.of("lossDimensions"),List::of,EvolutionRules::dimension);
        LOSS_WHITELIST=b.define("lossDimensionsInverted",false);
        REQUIRE_PLAYER=b.comment("Ignore ordinary changes in dimensions without players.")
            .define("requirePlayer",false);
        b.pop();SPEC=b.build();
    }
}
