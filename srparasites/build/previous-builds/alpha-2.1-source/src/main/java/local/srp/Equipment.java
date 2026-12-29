package local.srp;

import java.util.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.sounds.*;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.TooltipFlag;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

final class Equipment extends Item {
    final String id;
    Equipment(String id){super(new Properties().stacksTo(id.startsWith("item")&&!id.equals("itemthrow")||id.endsWith("compass")||id.equals("evclock")?1:16));this.id=id;}
    static Item make(String id){
        boolean sentient=id.endsWith("_sentient");
        if(id.startsWith("weapon_bow"))return new LivingBow();
        if(id.startsWith("weapon_"))return new LivingWeapon(id,sentient);
        if(id.startsWith("armor_")){
            ArmorItem.Type slot=switch(id.split("_")[1]){
                case "helm"->ArmorItem.Type.HELMET;case "chest"->ArmorItem.Type.CHESTPLATE;case "pants"->ArmorItem.Type.LEGGINGS;default->ArmorItem.Type.BOOTS;};
            return new ArmorItem(new Skin(sentient),slot,new Properties());
        }
        return new Equipment(id);
    }
    public InteractionResultHolder<ItemStack> use(Level level,Player p,InteractionHand hand){
        ItemStack stack=p.getItemInHand(hand);
        if(id.equals("evclock")||id.equals("nodecompass")){
            if(level instanceof ServerLevel s)p.displayClientMessage(id.equals("nodecompass")?Nodes.get(s).report(s,p.blockPosition()):Progress.get(s).info(s),true);
        }else if(id.equals("itemthrow")){
            if(level instanceof ServerLevel s){
                var projectile=SRP.aux.get("antiinfestedblock").get().create(s);
                projectile.setOwner(p);projectile.setPos(p.getEyePosition());projectile.shootFromRotation(p,p.getXRot(),p.getYRot(),0,1.4f,.75f);
                s.addFreshEntity(projectile);if(!p.isCreative())stack.shrink(1);
            }
        }else return InteractionResultHolder.pass(stack);
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }
    public InteractionResult interactLivingEntity(ItemStack stack,Player player,LivingEntity target,InteractionHand hand){
        if(!player.isCreative()||!id.startsWith("item"))return InteractionResult.PASS;
        if(target.level() instanceof ServerLevel s){
            if(id.equals("itemassimilate"))Ecology.assimilate(s,target,true);
            else if(target instanceof Parasite m){
                if(id.equals("itemevolve"))m.evolve(m.next());
                if(id.equals("itemdevolve")){
                    String prev=switch(m.id){
                        case "rupter"->"buglin";case "mangler"->"rupter";
                        case "beckon_siv"->"beckon_siii";case "beckon_siii"->"beckon_sii";case "beckon_sii"->"beckon_si";
                        default->m.id.replace("ada_","pri_").replace("fer_","sim_");};
                    if(!prev.equals(m.id)&&SRP.mobs.containsKey(prev))m.evolve(prev);
                }
                if(id.equals("itemvariant"))m.getEntityData().set(Parasite.SKIN,Catalog.nextSkin(m.id,m.getSkin()));
            }
        }
        return InteractionResult.sidedSuccess(target.level().isClientSide);
    }
    static void protect(Player p,LivingHurtEvent e){
        for(ItemStack stack:p.getArmorSlots())if(stack.getItem() instanceof ArmorItem armor&&armor.getMaterial() instanceof Skin skin){
            var tag=stack.getOrCreateTagElement("Adaptation");String id=e.getSource().getMsgId();
            int count=tag.getInt(id);
            e.setAmount(e.getAmount()*(1-(skin.sentient?.018f:.0125f)*count));
            if((count>0||tag.size()<(skin.sentient?7:4))&&p.getRandom().nextFloat()<(skin.sentient?.5f:.2f))
                tag.putInt(id,Math.min(skin.sentient?13:18,count+1));
        }
    }
    static class LivingBow extends BowItem {
        LivingBow(){super(new Properties().durability(1000));}
        private final ThreadLocal<Integer> seconds=new ThreadLocal<>();
        public void releaseUsing(ItemStack stack,Level level,LivingEntity user,int left){
            seconds.set(Math.min(2,(getUseDuration(stack)-left)/20));
            try{super.releaseUsing(stack,level,user,left);}finally{seconds.remove();}
        }
        public net.minecraft.world.entity.projectile.AbstractArrow customArrow(net.minecraft.world.entity.projectile.AbstractArrow arrow){
            if(seconds.get()!=null)arrow.getPersistentData().putInt("SRPDraw",seconds.get());
            return arrow;
        }
    }
    static class LivingWeapon extends SwordItem {
        public com.google.common.collect.Multimap<net.minecraft.world.entity.ai.attributes.Attribute,net.minecraft.world.entity.ai.attributes.AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot){
            var defaults=super.getDefaultAttributeModifiers(slot);
            if(slot!=EquipmentSlot.MAINHAND||name==null)return defaults;
            double reach=switch(name.split("_")[1]){case "lance"->sentient?7:5;case "sword","cleaver"->sentient?6:4.5;default->sentient?5:4;};
            var extra=com.google.common.collect.LinkedHashMultimap.create(defaults);
            extra.put(net.minecraftforge.common.ForgeMod.ENTITY_REACH.get(),new net.minecraft.world.entity.ai.attributes.AttributeModifier(UUID.fromString("ee877d7a-338e-4594-b866-4a95d48bc18b"),"SRP reach",reach-3,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));
            return extra;
        }
        final String name;final boolean sentient;
        static int damage(String kind){return switch(kind){case "axe","maul"->21;case "sword","cleaver"->19;default->17;};}
        LivingWeapon(String id,boolean evolved){
            super(Tiers.NETHERITE,damage(id.split("_")[1])*(evolved?2:1)-5,evolved?-3.3f:-3.1f,new Properties().durability(1000));
            name=id;sentient=evolved;
        }
        public void inventoryTick(ItemStack stack,Level l,Entity owner,int slot,boolean selected){
            super.inventoryTick(stack,l,owner,slot,selected);
            if(!(l instanceof ServerLevel s)||!(owner instanceof Player p))return;
            if(sentient){
                if(Settings.SCENTS.get()&&p.tickCount%40==0&&p.getRandom().nextInt(100)==0)
                    p.addEffect(new MobEffectInstance(SRP.effect("prey"),1200,0,false,false));
                return;
            }
            if(p.tickCount%80!=0||!stack.hasTag()||stack.getTag().getFloat("Biomass")<=50000)return;
            var upgrade=new ItemStack(SRP.item(name+"_sentient"));
            upgrade.setTag(stack.getTag().copy());upgrade.getTag().remove("Biomass");upgrade.setDamageValue(0);
            var drop=new net.minecraft.world.entity.item.ItemEntity(s,p.getX(),p.getY(),p.getZ(),upgrade);
            drop.setNoPickUpDelay();drop.setTarget(p.getUUID());
            if(!s.addFreshEntity(drop))return;
            stack.shrink(1);
            var bolt=EntityType.LIGHTNING_BOLT.create(s);bolt.moveTo(p.position());bolt.setVisualOnly(true);s.addFreshEntity(bolt);
        }
        public boolean hurtEnemy(ItemStack stack,LivingEntity victim,LivingEntity attacker){
            if(!attacker.level().isClientSide&&!sentient&&victim.isDeadOrDying()){
                var data=stack.getOrCreateTag();
                data.putInt("Biomass",(int)(data.getFloat("Biomass")+victim.getMaxHealth()));
            }
            boolean lance=name.contains("lance");
            if(!attacker.level().isClientSide&&attacker.getRandom().nextFloat()<(lance?(sentient?.25:.1):(sentient?.5:.25))){
                if(name.contains("sword"))Disease.stack(victim,"bleed",100,sentient?1:0);
                if(name.contains("cleaver"))Disease.stack(victim,"viral",100,sentient?1:0);
                if(name.contains("axe"))Disease.stack(victim,"corrosive",100,sentient?1:0);
                if(lance)Disease.stack(victim,"needler",200,sentient?1:0);
            }
            boolean scythe=name.contains("scythe");
            if(attacker instanceof Player player&&(scythe||name.contains("maul")&&victim.isDeadOrDying())&&attacker.level() instanceof ServerLevel s){
                double range=scythe?(sentient?8:4):(sentient?13:6);
                float power=(float)player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
                var area=victim.getBoundingBox().inflate(range);
                if(scythe)area=area.minmax(player.getBoundingBox().inflate(range));
                for(Mob other:s.getEntitiesOfClass(Mob.class,area,m->m!=victim&&m.isAlive()&&!m.isAlliedTo(player)&&m.isAttackable()))
                    other.hurt(player.damageSources().playerAttack(player),power*(scythe?1:(sentient?5:2)));
            }
            return super.hurtEnemy(stack,victim,attacker);
        }
        public void appendHoverText(ItemStack stack,Level l,List<Component> tooltip,TooltipFlag f){
            if(!sentient)tooltip.add(Component.translatable("srp.biomass",stack.hasTag()?(int)stack.getTag().getFloat("Biomass"):0));
        }
    }
    record Skin(boolean sentient) implements ArmorMaterial {
        public int getDurabilityForType(ArmorItem.Type type){return (sentient?1500:1000)*switch(type){case HELMET->11;case CHESTPLATE->16;case LEGGINGS->15;case BOOTS->13;};}
        public int getDefenseForType(ArmorItem.Type t){return switch(t){case HELMET,BOOTS->sentient?5:4;case CHESTPLATE->sentient?12:10;case LEGGINGS->sentient?10:8;};}
        public int getEnchantmentValue(){return 1;}
        public SoundEvent getEquipSound(){return SoundEvents.ARMOR_EQUIP_LEATHER;}
        public Ingredient getRepairIngredient(){return Ingredient.of(SRP.item("assimilated_flesh"));}
        public String getName(){return sentient?"srparasites:sentients":"srparasites:livings";}
        public float getToughness(){return sentient?4:3;}
        public float getKnockbackResistance(){return 0;}
    }
}
