package com.frozendragon.thelasthorizon.network;

import com.frozendragon.thelasthorizon.Constants;
import com.frozendragon.thelasthorizon.apocalypse.ImpactSequence;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Server authoritative state; client-specific code is registered on the client only. */
public final class ImpactNetwork {
    private static final String PROTOCOL = "2";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(Constants.MOD_ID, "impact"), () -> PROTOCOL,
            PROTOCOL::equals, PROTOCOL::equals);
    private static volatile Consumer<ImpactSequence.Snapshot> receiver = ignored -> {};

    private ImpactNetwork() {}

    public static void register() {
        CHANNEL.registerMessage(0, ImpactSequence.Snapshot.class,
                ImpactNetwork::encode, ImpactNetwork::decode, ImpactNetwork::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
    public static void setClientReceiver(Consumer<ImpactSequence.Snapshot> listener) {
        receiver = listener;
    }
    private static void encode(ImpactSequence.Snapshot state, FriendlyByteBuf buf) {
        buf.writeEnum(state.phase());
        buf.writeVarInt(state.elapsed());
    }
    private static ImpactSequence.Snapshot decode(FriendlyByteBuf buf) {
        return new ImpactSequence.Snapshot(buf.readEnum(ImpactSequence.Phase.class), buf.readVarInt());
    }
    private static void handle(ImpactSequence.Snapshot state, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context ctx = supplier.get();
        ctx.enqueueWork(() -> receiver.accept(state));
        ctx.setPacketHandled(true);
    }
    public static void send(ServerPlayer player, ImpactSequence.Snapshot snapshot) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), snapshot);
    }
}
