package local.overlast;

import java.util.*;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.*;

final class Config {
    private static final ForgeConfigSpec.Builder b=new ForgeConfigSpec.Builder();
    static final BooleanValue sanity=b.define("mechanics.enableSanity",true), courage=b.define("mechanics.enableCourage",true),
        temperature=b.define("mechanics.enableTemperature",true), light=b.define("mechanics.enableLightEffect",true),
        radio=b.define("mechanics.enableRadio",true), boss=b.define("mechanics.enableDailyBOSS",true),
        needsClock=b.define("mechanics.showRequestDirtyClock",false), autoFood=b.define("custom.enableAutoFoodSan",false),
        seasons=b.define("seasons.enableSeasons",true), summerPlayer=b.define("seasons.enableSummerPlayerEffect",true),
        winterPlayer=b.define("seasons.enableWinterPlayerEffect",true), summerMob=b.define("seasons.enableSummerParasiteEffect",true),
        winterMob=b.define("seasons.enableWinterParasiteEffect",true);
    static final DoubleValue evolution=b.defineInRange("mechanics.naturalEvolutionScale",1d,0d,100d),
        sanRate=b.defineInRange("mechanics.sanityScale",1d,.1,10d), courRate=b.defineInRange("mechanics.courageScale",1d,.1,10d),
        tempRate=b.defineInRange("mechanics.temperatureScale",1d,.1,10d), damage=b.defineInRange("custom.SRPEnchantBaseDamage",.75d,0d,100d);
    static final IntValue first=b.defineInRange("seasons.defaultSeason",0,0,4);
    static final IntValue[] days=Arrays.stream(new String[]{"winter","spring","summer","autumn"})
        .map(s->b.defineInRange("seasons."+s+"Length",3,0,3650)).toArray(IntValue[]::new);
    static final ConfigValue<List<? extends Integer>> hide=b.defineListAllowEmpty(List.of("custom","hideUI"),List::of,x->x instanceof Integer);
    static final ConfigValue<List<? extends String>> foods=b.defineList("custom.foodSanity",List.of(
        "minecraft:chicken;-3","minecraft:beef;-5","minecraft:rabbit;-3","minecraft:mutton;-3","minecraft:porkchop;-5",
        "minecraft:cod;-3","minecraft:rotten_flesh;-10","minecraft:potato;-1","minecraft:poisonous_potato;-5",
        "overlast:pollute_bowl_herbal;-5","minecraft:cooked_chicken;3","minecraft:bread;1.5","minecraft:cooked_beef;5",
        "minecraft:cooked_rabbit;3","minecraft:cooked_mutton;3","minecraft:cooked_porkchop;3","minecraft:baked_potato;1.5",
        "minecraft:cooked_cod;3","minecraft:pumpkin_pie;10","minecraft:cookie;1.5","minecraft:rabbit_stew;3",
        "minecraft:mushroom_stew;1.5","overlast:chocolate_smoothie;5","overlast:beef_pickaxe;5","overlast:bowl_herbal;5",
        "overlast:dumpling;5"),x->x instanceof String s&&s.matches("[a-z0-9_.-]+:[a-z0-9_./-]+;-?[0-9]+([.][0-9]+)?"));
    static final ConfigValue<String> dimension=b.define("custom.finalBattleDimension","minecraft:overworld");
    static final ConfigValue<List<? extends String>> blacklisted=b.defineListAllowEmpty(List.of("custom","sanityDimBlacklist"),
        ()->List.of("minecraft:the_nether","minecraft:the_end"),x->x instanceof String s&&net.minecraft.resources.ResourceLocation.tryParse(s)!=null);
    static final ConfigValue<List<? extends String>> lowEffects=b.comment("Effect ID;duration in ticks;amplifier")
        .defineListAllowEmpty(List.of("custom","lowSanityPotion"),()->List.of("minecraft:speed;100;1","minecraft:invisibility;100;0",
            "minecraft:resistance;100;0","srparasites:coth;100;3"),x->x instanceof String s&&s.matches("[a-z0-9_.-]+:[a-z0-9_./-]+;[0-9]{1,7};[0-9]{1,2}"));
    static final ConfigValue<List<? extends String>> infectionEffects=b.comment("Effect ID;duration in ticks;amplifier;infection amplifier")
        .defineListAllowEmpty(List.of("custom","lowSanityParasites"),()->List.of("minecraft:speed;600;2;0","minecraft:resistance;600;1;0",
            "minecraft:strength;1200;2;0","minecraft:speed;600;3;1","minecraft:resistance;600;3;1","minecraft:strength;1200;3;1"),
            x->x instanceof String s&&s.matches("[a-z0-9_.-]+:[a-z0-9_./-]+;[0-9]{1,7};[0-9]{1,2};[0-9]{1,2}"));
    static final ConfigValue<List<? extends String>> pool=b.comment("Entity ID;minimum evolution phase;probability")
        .defineListAllowEmpty(List.of("custom","lowSanityPools"),()->List.of("srparasites:movingflesh;1;1"),
            x->x instanceof String s&&s.matches("[a-z0-9_.-]+:[a-z0-9_./-]+;[0-9]{1,2};(0([.][0-9]+)?|1([.]0+)?)"));
    static final ConfigValue<List<? extends String>> rewards=b.defineListAllowEmpty(List.of("custom","finalBattleRewards"),List::of,
        x->x instanceof String s&&s.matches("[a-z0-9_.-]+:[a-z0-9_./-]+;[1-9][0-9]{0,2}"));
    static final ForgeConfigSpec SERVER=b.build();
    private static final ForgeConfigSpec.Builder c=new ForgeConfigSpec.Builder();
    static final ConfigValue<String> position=c.define("barPositions","middle right");
    static final IntValue dx=c.defineInRange("Xoffset",0,-4096,4096),dy=c.defineInRange("Yoffset",0,-4096,4096);
    static final BooleanValue sounds=c.define("enableSound",true), visuals=c.define("enableEffect",false), foliage=c.define("seasonalLeaves",true);
    static final ForgeConfigSpec CLIENT=c.build();
}
