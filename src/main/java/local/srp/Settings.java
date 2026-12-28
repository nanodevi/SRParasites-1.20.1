package local.srp;

import net.minecraftforge.common.ForgeConfigSpec;
final class Settings {
    static final ForgeConfigSpec SPEC;
    static final ForgeConfigSpec.BooleanValue NATURAL,CUSTOM,GRIEF,CYSTS,INFECTION,EVOLUTION,INFESTATION,ADAPTATION,NODES,SCENTS,REINFORCEMENTS;
    static final ForgeConfigSpec.IntValue CAP,CYST_DELAY;
    static final ForgeConfigSpec.DoubleValue GAIN,TENDRIL_HEALTH;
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
        b.pop();SPEC=b.build();
    }
}
