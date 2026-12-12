package dev.anvilcraft.aerospace.network;

import dev.anvilcraft.aerospace.AerospaceAnvil;
import dev.anvilcraft.aerospace.mixin.accessor.GravityFieldsAccess;
import dev.anvilcraft.aerospace.physics.GravityOwnership;
import dev.dubhe.anvilcraft.network.GravitySourcesSyncPacket;
import dev.dubhe.anvilcraft.util.GravityManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 将上游引力源更新与船体身份放进同一个客户端任务，避免姿态包与区块加载顺序改变归属。 */
@EventBusSubscriber(modid = AerospaceAnvil.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public record GravityShipPacket(GravitySourcesSyncPacket update, Map<BlockPos, UUID> owners) implements CustomPacketPayload {
    private static final Type<GravityShipPacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(
        AerospaceAnvil.MOD_ID, "gravity_ships"
    ));
    public static final StreamCodec<FriendlyByteBuf, GravityShipPacket> CODEC = StreamCodec.composite(
        GravitySourcesSyncPacket.STREAM_CODEC, GravityShipPacket::update,
        ByteBufCodecs.map(HashMap::new, BlockPos.STREAM_CODEC, UUIDUtil.STREAM_CODEC), GravityShipPacket::owners,
        GravityShipPacket::new
    );

    public GravityShipPacket {
        owners = Map.copyOf(owners);
    }

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(TYPE, CODEC, (packet, context) -> packet.apply(context.player().level()));
    }

    @Override
    public Type<GravityShipPacket> type() {
        return TYPE;
    }

    public static CustomPacketPayload attach(Level level, CustomPacketPayload payload) {
        if (!(payload instanceof GravitySourcesSyncPacket packet)
            || !(GravityFieldsAccess.aerospace$fields().get(level) instanceof GravityOwnership fields)) {
            return payload;
        }
        Map<BlockPos, UUID> owners = new HashMap<>();
        for (var source : packet.sources()) {
            UUID owner = fields.aerospace$owner(source.id());
            if (owner != null) {
                owners.put(source.id(), owner);
            }
        }
        return owners.isEmpty() ? payload : new GravityShipPacket(packet, owners);
    }

    public static CustomPacketPayload forPlayer(ServerPlayer player, CustomPacketPayload payload) {
        if (payload instanceof GravityShipPacket packet && !NetworkRegistry.hasChannel(player.connection, TYPE.id())) {
            return packet.update();
        }
        return payload;
    }

    public void send(ServerLevel level, CustomPacketPayload... extras) {
        for (var player : level.players()) {
            PacketDistributor.sendToPlayer(player, forPlayer(player, this), extras);
        }
    }

    public void apply(Level level) {
        GravityManager.applyNetworkSync(level, this.update.replace(), this.update.sources(), this.update.removed());
        if (GravityFieldsAccess.aerospace$fields().get(level) instanceof GravityOwnership fields) {
            this.owners.forEach(fields::aerospace$bind);
        }
    }
}
