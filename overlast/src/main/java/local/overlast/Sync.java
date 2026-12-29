package local.overlast;

import java.io.*;
import java.util.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.registries.ForgeRegistries;

record Sync(float sanity,float courage,float temp,int phase,int points,int season,int flags,int wave,int clock) {
    static final int[] levels=load();
    private static int[] load(){
        try(var in=Sync.class.getResourceAsStream("/overlast-phases.txt")){
            return Arrays.stream(new String(in.readAllBytes(),java.nio.charset.StandardCharsets.US_ASCII).split(" ")).mapToInt(Integer::parseInt).toArray();
        }catch(IOException e){throw new UncheckedIOException(e);}
    }
    static final SimpleChannel CHANNEL=NetworkRegistry.newSimpleChannel(OverLast.key("hud"),()->"1","1"::equals,"1"::equals);
    static void register(){
        CHANNEL.messageBuilder(Sync.class,0,NetworkDirection.PLAY_TO_CLIENT)
            .encoder(Sync::write).decoder(Sync::decode).consumerMainThread((msg,ctx)->{
                Client.accept(msg);ctx.get().setPacketHandled(true);
            }).add();
    }
    static Sync decode(FriendlyByteBuf b){
        return new Sync(b.readFloat(),b.readFloat(),b.readFloat(),b.readByte(),b.readVarInt(),b.readByte(),b.readByte(),b.readByte(),b.readVarInt());
    }
    void write(FriendlyByteBuf b){
        b.writeFloat(sanity);b.writeFloat(courage);b.writeFloat(temp);b.writeByte(phase);b.writeVarInt(points);
        b.writeByte(season);b.writeByte(flags);b.writeByte(wave);b.writeVarInt(clock);
    }
    static Sync snapshot(ServerPlayer p){
        var l=p.serverLevel();var d=CalendarData.get(l);var tag=Survival.stats(p);int phase=Srp.phase(l);
        boolean show=!Config.hide.get().contains(phase)&&(!Config.needsClock.get()||p.isHolding(ForgeRegistries.ITEMS.getValue(Srp.key("evclock"))));
        int flags=(show?1:0)|(Config.sanity.get()?2:0);
        return new Sync(tag.getFloat("sanity"),Config.courage.get()?tag.getFloat("courage"):0,
            Config.temperature.get()?tag.getFloat("temperature"):50,phase,Srp.points(l),d.activeSeason(l),flags,d.wave,d.timer);
    }
    static void send(ServerPlayer p){
        CHANNEL.send(PacketDistributor.PLAYER.with(()->p),snapshot(p));
    }
}
