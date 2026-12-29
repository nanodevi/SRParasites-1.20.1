package local.overlast;

import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import static local.overlast.OverLast.*;

final class Gear {
    static Item make(String id){
        var props=new Item.Properties();
        return switch(id){
            case "beef_pickaxe" -> new Beef();
            case "baseball_pole","wooden_sword_plus" -> new Weapon(id);
            case "chocolate_smoothie" -> new Snack(id,4,.6f,8);
            case "pollute_bowl_herbal","bowl_herbal" -> new Snack(id,1,.1f,8);
            case "melon_ice","ice_sucker","dumpling" -> new Snack(id,id.equals("ice_sucker")?1:4,.2f,id.equals("dumpling")?64:32);
            case "drinking_potion" -> new Bottle(0);
            case "drinking_potion_1","drinking_potion_2","drinking_potion_3" -> new Bottle(Integer.parseInt(id.substring(id.length()-1)));
            case "injected_potion","evo_device" -> new Tool(id.equals("evo_device"));
            case "ice_spear" -> new Item(props.stacksTo(8)){
                public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand hand){
                    var stack=p.getItemInHand(hand);
                    if(!l.isClientSide){
                        var shot=new Spear(SPEAR.get(),l);
                        shot.setOwner(p);shot.setPos(p.getX(),p.getEyeY()-.1,p.getZ());
                        shot.shootFromRotation(p,p.getXRot(),p.getYRot(),0,1.5f,1);
                        if(l.addFreshEntity(shot)&&!p.isCreative())stack.shrink(1);
                    }
                    return InteractionResultHolder.sidedSuccess(stack,l.isClientSide);
                }
            };
            case "boss_chip" -> new Item(props);
            default -> throw new IllegalArgumentException(id);
        };
    }
    static class Spear extends ThrowableItemProjectile {
        Spear(EntityType<? extends Spear> type,Level l){super(type,l);}
        protected Item getDefaultItem(){return item("ice_spear");}
        protected void onHit(HitResult hit){
            super.onHit(hit);
            if(level().isClientSide)return;
            if(hit instanceof EntityHitResult h)h.getEntity().hurt(damageSources().thrown(this,getOwner()),6);
            discard();
        }
    }
    static InteractionResultHolder<ItemStack> start(Player p,InteractionHand hand){
        p.startUsingItem(hand);return InteractionResultHolder.consume(p.getItemInHand(hand));
    }
    static class Beef extends PickaxeItem {
        Beef(){super(Tiers.IRON,1,-2.8f,new Properties());}
        public UseAnim getUseAnimation(ItemStack s){return UseAnim.EAT;}
        public int getUseDuration(ItemStack s){return 32;}
        public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand h){
            return p.canEat(false)?start(p,h):InteractionResultHolder.fail(p.getItemInHand(h));
        }
        public ItemStack finishUsingItem(ItemStack s,Level l,LivingEntity entity){
            if(entity instanceof ServerPlayer p){
                p.getFoodData().eat(2*(s.getMaxDamage()-s.getDamageValue())/s.getMaxDamage(),.3f);
                if(!p.isCreative())s.shrink(1);
            }
            return s;
        }
    }
    static class Weapon extends SwordItem {
        final String id;
        Weapon(String id){super(Tiers.WOOD,0,id.equals("baseball_pole")?-.8f:-2,new Properties());this.id=id;}
        public void appendHoverText(ItemStack stack,Level l,List<Component> text,TooltipFlag flag){
            text.add(Component.translatable("item.overlast."+id+".tooltip"));
        }
        public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand h){
            return id.equals("baseball_pole")?start(p,h):InteractionResultHolder.pass(p.getItemInHand(h));
        }
        public int getUseDuration(ItemStack s){return 20;}
        public UseAnim getUseAnimation(ItemStack s){return UseAnim.BOW;}
        public ItemStack finishUsingItem(ItemStack s,Level l,LivingEntity e){
            if(e instanceof ServerPlayer p&&s.getDamageValue()<53){
                for(Mob mob:l.getEntitiesOfClass(Mob.class,p.getBoundingBox().inflate(64),Srp::parasite))
                    mob.addEffect(new MobEffectInstance(MobEffects.GLOWING,300));
                s.hurtAndBreak(5,p,v->v.broadcastBreakEvent(p.getUsedItemHand()));
            }
            return s;
        }
    }
    static class Snack extends Item {
        final String id;
        static FoodProperties food(String id,int nutrition,float sat){
            var b=new FoodProperties.Builder().nutrition(nutrition).saturationMod(sat);
            if(id.equals("dumpling")||id.equals("melon_ice"))b.alwaysEat();
            return b.build();
        }
        Snack(String id,int nutrition,float sat,int count){super(new Properties().food(food(id,nutrition,sat)).stacksTo(count));this.id=id;}
        public int getUseDuration(ItemStack s){return id.equals("dumpling")?10:32;}
        public ItemStack finishUsingItem(ItemStack stack,Level l,LivingEntity e){
            if(e instanceof ServerPlayer p)switch(id){
                case "bowl_herbal" -> {
                    p.removeEffect(Srp.effect("coth"));p.removeEffect(Srp.effect("viral"));
                    p.addEffect(new MobEffectInstance(MobEffects.REGENERATION,100,1));
                }
                case "pollute_bowl_herbal" -> {
                    p.removeEffect(Srp.effect("coth"));
                    p.addEffect(new MobEffectInstance(MobEffects.CONFUSION,100));
                    p.addEffect(new MobEffectInstance(MobEffects.POISON,100));
                }
                case "chocolate_smoothie" -> p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,2000,1));
                case "dumpling" -> {
                    give(p,"fortunate",600,0);
                    if(l.random.nextFloat()<.06f)p.addEffect(new MobEffectInstance(MobEffects.SATURATION,20));
                }
            }
            return super.finishUsingItem(stack,l,e);
        }
    }
    static class Bottle extends Item {
        final int kind;
        Bottle(int kind){super(new Properties().stacksTo(1));this.kind=kind;}
        static int sips(ItemStack s){
            if(!(s.getItem() instanceof Bottle b)||b.kind==0)return 0;
            return s.hasTag()&&s.getTag().contains("sips")?s.getTag().getInt("sips"):6;
        }
        static int durability(ItemStack s){return s.hasTag()&&s.getTag().contains("durability")?s.getTag().getInt("durability"):30;}
        static ItemStack fill(ItemStack s,int n,int d){
            s.getOrCreateTag().putInt("sips",n);s.getOrCreateTag().putInt("durability",d);return s;
        }
        public int getUseDuration(ItemStack s){return 32;}
        public UseAnim getUseAnimation(ItemStack s){return UseAnim.DRINK;}
        public boolean isBarVisible(ItemStack s){return sips(s)>0;}
        public int getBarWidth(ItemStack s){return Math.round(13*sips(s)/6f);}
        public int getBarColor(ItemStack s){return kind==1?0x69e8c0:0xdd437f;}
        public void appendHoverText(ItemStack stack,Level l,List<Component> text,TooltipFlag flag){
            text.add(Component.literal(sips(stack)+"/6").append(Component.translatable("item.overlast.drinking_potion.tooltip")));
            text.add(Component.literal(durability(stack)+"/30").append(Component.translatable("item.overlast.drinking_potion.durability")));
        }
        public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand h){
            var s=p.getItemInHand(h);
            return sips(s)>0&&durability(s)>0?start(p,h):InteractionResultHolder.pass(s);
        }
        public ItemStack finishUsingItem(ItemStack s,Level l,LivingEntity e){
            if(!(e instanceof ServerPlayer p)||sips(s)<=0||durability(s)<=0)return s;
            give(p,kind==1?"parasites_purify":"parasites_infect",kind==3?3600:1800,kind==3?1:0);
            Survival.add(p,"sanity",kind==1?10:kind==2?-10:-15);
            if(p.isCreative())return s;
            int n=sips(s)-1,d=durability(s)-1;
            if(d<=0)return ItemStack.EMPTY;
            return fill(n==0?new ItemStack(item("drinking_potion")):s,n,d);
        }
    }
    static class Tool extends Item {
        final boolean detector;
        Tool(boolean detector){super(new Properties().stacksTo(detector?1:6));this.detector=detector;}
        public int getUseDuration(ItemStack s){return 20;}
        public UseAnim getUseAnimation(ItemStack s){return UseAnim.BOW;}
        public InteractionResultHolder<ItemStack> use(Level l,Player p,InteractionHand h){return start(p,h);}
        public ItemStack finishUsingItem(ItemStack s,Level level,LivingEntity user){
            if(!(user instanceof ServerPlayer p)||!(level instanceof ServerLevel l))return s;
            if(detector){
                var nodes=Srp.nodes(l);int phase=Srp.phase(l);
                boolean fail=phase==7&&l.random.nextFloat()<.5||phase==8&&l.random.nextFloat()<.8;
                p.sendSystemMessage(Component.translatable("message.evodevice."+(nodes.isEmpty()?"normal":fail?"fail":"success")));
                if(!fail&&!nodes.isEmpty())p.sendSystemMessage(Component.literal(String.join(" ",nodes)));
            }else{
                var box=p.getBoundingBox().inflate(2);
                l.getEntitiesOfClass(Mob.class,box,x->Survival.cures.containsKey(Srp.id(x))).stream().findFirst()
                    .ifPresent(x->give(x,"parasites_purify",600,0));
                l.getEntitiesOfClass(Animal.class,box).stream().findFirst().ifPresent(x->give(x,"parasites_purify",18000,0));
                l.getEntitiesOfClass(Villager.class,box).stream().findFirst().ifPresent(x->give(x,"parasites_purify",6000,0));
            }
            if(!p.isCreative())s.shrink(1);
            return s;
        }
    }
}
