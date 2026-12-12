package com.animerpg;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public class Net {
    public static final int VOID = 0, SHRINE = 1, TIME = 2, PUNCH = 3, SUSANOO = 4, NOTE = 5, SLASH = 6;

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(AnimeRpg.ID, "main"), () -> "6", "6"::equals, "6"::equals);

    /** Копия данных игрока на стороне клиента (для экрана). */
    public static CompoundTag client = new CompoundTag();

    public record Sync(CompoundTag data) {}
    public record Use(int slot) {}
    public record Equip(int slot, int ability) {}
    public record Buy(int skill) {}
    public record Dash() {}
    public record Jump() {}
    public record Release() {}
    public record Upgrade(int stat) {}
    public record Write(java.util.UUID target) {}
    public record Fx(int type, Vec3 pos, Vec3 dir, float radius, int ticks, int caster) {}
    public record Tint(int ticks) {}

    public static void register() {
        CHANNEL.registerMessage(0, Sync.class,
                (m, b) -> b.writeNbt(m.data()),
                (FriendlyByteBuf b) -> new Sync(b.readNbt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> client = m.data());
                    ctx.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(1, Use.class,
                (m, b) -> b.writeInt(m.slot()),
                b -> new Use(b.readInt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> ServerEvents.use(ctx.get().getSender(), m.slot()));
                    ctx.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(2, Equip.class,
                (m, b) -> { b.writeInt(m.slot()); b.writeInt(m.ability()); },
                b -> new Equip(b.readInt(), b.readInt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> ServerEvents.equip(ctx.get().getSender(), m.slot(), m.ability()));
                    ctx.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(6, Buy.class,
                (m, b) -> b.writeInt(m.skill()),
                b -> new Buy(b.readInt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> Progress.buy(ctx.get().getSender(), m.skill()));
                    ctx.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(7, Dash.class,
                (m, b) -> {},
                b -> new Dash(),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> Progress.dash(ctx.get().getSender()));
                    ctx.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(10, Release.class,
                (m, b) -> {},
                b -> new Release(),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> ServerEvents.releaseCut(ctx.get().getSender()));
                    ctx.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(9, Tint.class,
                (m, b) -> b.writeInt(m.ticks()),
                b -> new Tint(b.readInt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientFx.tint(m.ticks())));
                    ctx.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(8, Jump.class,
                (m, b) -> {},
                b -> new Jump(),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> Progress.doubleJump(ctx.get().getSender()));
                    ctx.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(5, Upgrade.class,
                (m, b) -> b.writeInt(m.stat()),
                b -> new Upgrade(b.readInt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> Progress.upgrade(ctx.get().getSender(), m.stat()));
                    ctx.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(3, Write.class,
                (m, b) -> b.writeUUID(m.target()),
                b -> new Write(b.readUUID()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> ServerEvents.write(ctx.get().getSender(), m.target()));
                    ctx.get().setPacketHandled(true);
                });
        CHANNEL.registerMessage(4, Fx.class,
                (m, b) -> {
                    b.writeInt(m.type());
                    b.writeDouble(m.pos().x); b.writeDouble(m.pos().y); b.writeDouble(m.pos().z);
                    b.writeDouble(m.dir().x); b.writeDouble(m.dir().y); b.writeDouble(m.dir().z);
                    b.writeFloat(m.radius());
                    b.writeInt(m.ticks());
                    b.writeInt(m.caster());
                },
                b -> new Fx(b.readInt(), new Vec3(b.readDouble(), b.readDouble(), b.readDouble()),
                        new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), b.readFloat(), b.readInt(), b.readInt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(
                            net.minecraftforge.api.distmarker.Dist.CLIENT, () -> () -> ClientFx.add(m)));
                    ctx.get().setPacketHandled(true);
                });
    }

    public static void fx(ServerPlayer player, Fx fx) {
        CHANNEL.send(PacketDistributor.DIMENSION.with(() -> player.level().dimension()), fx);
    }

    /** Красный экран у одного игрока (кровь Дьяволо). */
    public static void sendTint(ServerPlayer player, int ticks) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Tint(ticks));
    }

    public static void send(Object message) {
        CHANNEL.sendToServer(message);
    }

    public static void sync(ServerPlayer player) {
        CompoundTag data = Data.get(player);
        CompoundTag copy = data.copy();
        copy.remove("seen");
        for (int i = 0; i <= 3; i++) {
            long left = data.getLong("cd" + data.getInt("slot" + i)) - player.level().getGameTime();
            copy.putInt("left" + i, (int) Math.max(0, (left + 19) / 20));
        }
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Sync(copy));
    }
}
