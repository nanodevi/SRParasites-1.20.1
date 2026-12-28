package local.srp;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

final class Cyst extends InfectedBlock implements EntityBlock {
    Cyst(String id){super(id);}
    public BlockEntity newBlockEntity(BlockPos pos,BlockState st){
        return id.equals("dodn")?new Nidus(pos,st):new Storage(pos,st);
    }
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState st,BlockEntityType<T> type){
        if(level.isClientSide)return null;
        return (l,pos,state,be)->{
            if(be instanceof Storage storage)storage.tick((ServerLevel)l);
            if(be instanceof Nidus nidus)nidus.tick((ServerLevel)l);
        };
    }
    public InteractionResult use(BlockState st,Level level,BlockPos pos,Player p,InteractionHand hand,BlockHitResult hit){
        if(!id.equals("canisteractive"))return InteractionResult.PASS;
        if(!level.isClientSide&&level.getBlockEntity(pos) instanceof Storage storage)p.openMenu(storage);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    public void onRemove(BlockState st,Level l,BlockPos pos,BlockState next,boolean moving){
        if(!next.is(this)&&!l.isClientSide&&l.getBlockEntity(pos) instanceof Storage storage){
            Containers.dropContents(l,pos,storage);
            l.updateNeighbourForOutputSignal(pos,this);
        }
        super.onRemove(st,l,pos,next,moving);
    }
    public boolean hasAnalogOutputSignal(BlockState st){return id.equals("canisteractive");}
    public int getAnalogOutputSignal(BlockState st,Level level,BlockPos pos){
        return AbstractContainerMenu.getRedstoneSignalFromBlockEntity(level.getBlockEntity(pos));
    }
    static final class Storage extends RandomizableContainerBlockEntity {
        static final int SIZE=40;
        private NonNullList<ItemStack> items=NonNullList.withSize(SIZE,ItemStack.EMPTY);
        int age;
        Storage(BlockPos pos,BlockState st){super(SRP.STORAGE.get(),pos,st);}
        public int getContainerSize(){return SIZE;}
        protected NonNullList<ItemStack> getItems(){return items;}
        protected void setItems(NonNullList<ItemStack> list){items=list;}
        protected Component getDefaultName(){return Component.translatable("srp.cyst.title");}
        protected AbstractContainerMenu createMenu(int id,Inventory inv){return new Menu(id,inv,this);}
        protected void saveAdditional(CompoundTag t){
            super.saveAdditional(t);t.putInt("Age",age);
            if(!trySaveLootTable(t))ContainerHelper.saveAllItems(t,items);
        }
        public void load(CompoundTag t){
            super.load(t);age=t.getInt("Age");items=NonNullList.withSize(SIZE,ItemStack.EMPTY);
            if(!tryLoadLootTable(t))ContainerHelper.loadAllItems(t,items);
        }
        void tick(ServerLevel s){
            if(++age%20!=0)return;
            setChanged();
            if(age<=20*Settings.CYST_DELAY.get()||!Settings.CYSTS.get())return;
            for(var stack:items){
                if(stack.isEmpty())continue;
                if(!stack.isDamageableItem()||stack.hurt(5,s.random,null)){
                    stack.shrink(1);Progress.get(s).change(s,2,false);
                }
                if(s.random.nextBoolean())s.playSound(null,worldPosition,SRP.sound("cyst.eating"),SoundSource.HOSTILE,.25f,1);
                s.sendParticles(ParticleTypes.CRIMSON_SPORE,worldPosition.getX()+.5,worldPosition.getY()+.7,worldPosition.getZ()+.5,8,.3,.3,.3,.02);
                s.updateNeighbourForOutputSignal(worldPosition,getBlockState().getBlock());
                return;
            }
            if(s.isEmptyBlock(worldPosition.below()))s.removeBlock(worldPosition,false);
            else s.setBlockAndUpdate(worldPosition,SRP.block("parasitecanister_cyst").defaultBlockState());
        }
    }
    static final class Menu extends AbstractContainerMenu {
        final Container box;
        Menu(int id,Inventory inv){this(id,inv,new SimpleContainer(Storage.SIZE));}
        Menu(int id,Inventory inv,Container box){
            super(SRP.CYST_MENU.get(),id);
            this.box=box;box.startOpen(inv.player);
            for(int y=0;y<5;y++)for(int x=0;x<8;x++)addSlot(new Slot(box,y*8+x,17+x*18,18+y*18));
            for(int y=0;y<3;y++)for(int x=0;x<9;x++)addSlot(new Slot(inv,9+y*9+x,8+x*18,121+y*18));
            for(int x=0;x<9;x++)addSlot(new Slot(inv,x,8+x*18,179));
        }
        public boolean stillValid(Player p){return box.stillValid(p);}
        public void removed(Player p){super.removed(p);box.stopOpen(p);}
        public ItemStack quickMoveStack(Player p,int index){
            if(index<0||index>=slots.size())return ItemStack.EMPTY;
            Slot slot=getSlot(index);if(!slot.hasItem())return ItemStack.EMPTY;
            var stack=slot.getItem();var result=stack.copy();
            if(index<Storage.SIZE?!moveItemStackTo(stack,Storage.SIZE,slots.size(),true):!moveItemStackTo(stack,0,Storage.SIZE,false))return ItemStack.EMPTY;
            if(stack.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();
            slot.onTake(p,stack);return result;
        }
    }
    static final class Nidus extends BlockEntity {
        int collected,ticks;
        Nidus(BlockPos pos,BlockState st){super(SRP.NIDUS.get(),pos,st);}
        protected void saveAdditional(CompoundTag t){super.saveAdditional(t);t.putInt("parasitekillc",collected);}
        public void load(CompoundTag t){super.load(t);collected=t.getInt("parasitekillc");}
        void tick(ServerLevel s){
            if(++ticks%20!=0)return;
            double total=0;
            for(var p:s.getEntitiesOfClass(Parasite.class,new AABB(worldPosition).inflate(16),e->e.isAlive()&&e.kills+e.bonusKills>1)){
                total+=p.kills+p.bonusKills;p.kills=0;p.bonusKills=0;
            }
            if(total>0){collected+=(int)total;setChanged();}
            if(collected<=40)return;
            var d=Progress.get(s);
            var near=s.getEntitiesOfClass(Parasite.class,new AABB(worldPosition).inflate(32),p->p.info.family().equals("nexus"));
            if(near.stream().noneMatch(p->p.id.startsWith("dispatcher_"))){
                if(d.current().reinforce()==0||near.stream().anyMatch(p->p.chunkPosition().equals(new ChunkPos(worldPosition))))d.change(s,3*collected,false);
                else{
                    var pos=Vec3.atBottomCenterOf(worldPosition.above());
                    var type=SRP.mobs.get("dispatcher_si").get();
                    if(s.noCollision(type.getDimensions().makeBoundingBox(pos))){
                        var mob=Ecology.spawn(s,"dispatcher_si",pos);
                        if(mob!=null)mob.playSound(SRP.sound("dod.si"),4,1);
                    }
                }
            }
            s.removeBlock(worldPosition,false);
        }
    }
}
