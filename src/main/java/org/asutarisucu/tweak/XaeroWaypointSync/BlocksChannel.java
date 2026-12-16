package org.asutarisucu.tweak.XaeroWaypointSync;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.asutarisucu.AsutanTweaks;

//#if MC < 12005
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
//#elseif MC < 260100
//$$ import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
//$$ import net.minecraft.client.MinecraftClient;
//$$ import net.minecraft.network.PacketByteBuf;
//$$ import net.minecraft.network.codec.PacketCodec;
//$$ import net.minecraft.network.packet.CustomPayload;
//$$ import net.minecraft.registry.Registries;
//$$ import net.minecraft.util.Identifier;
//$$ import net.minecraft.util.math.BlockPos;
//#else
//$$ import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
//$$ import net.minecraft.client.Minecraft;
//$$ import net.minecraft.core.BlockPos;
//$$ import net.minecraft.core.registries.BuiltInRegistries;
//$$ import net.minecraft.network.FriendlyByteBuf;
//$$ import net.minecraft.network.codec.StreamCodec;
//$$ import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//$$ import net.minecraft.resources.Identifier;
//#endif

/**
 * The {@code asutan_carpet:xaero_waypoint_blocks} payload, sent with
 * fabric-networking-api-v1. The body is made by {@link SyncProtocol#encodeBlocks},
 * which writes the same bytes as writeString, writeVarInt and writeLong.
 *
 * The API was read with javap from the fabric-networking-api-v1 jars in the Gradle
 * cache. Before 1.20.5 (1.3.6, 1.3.11, 3.1.9) ClientPlayNetworking has
 * canSend(Identifier) and send(Identifier, PacketByteBuf). From 1.20.5 to 1.21.11
 * (4.2.0 to 5.1.5) it has canSend(CustomPayload.Id) and send(CustomPayload), with
 * PayloadTypeRegistry.playC2S(). From 26.1 (6.3.x, 6.4.2) it has
 * canSend(CustomPacketPayload.Type) and send(CustomPacketPayload), with
 * PayloadTypeRegistry.serverboundPlay().
 */
final class BlocksChannel {

    private BlocksChannel() {}

//#if MC < 12005
    private static final Identifier ID = new Identifier(SyncProtocol.BLOCKS_NAMESPACE, SyncProtocol.BLOCKS_PATH);

    static void register() {}

    static boolean canSend() {
        return ClientPlayNetworking.canSend(ID);
    }

    static void send(byte[] body) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeBytes(body);
        ClientPlayNetworking.send(ID, buf);
    }

    /** Registry id of the block at the position in the client's world, or null outside a world. */
    static String blockId(long pos) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return null;
        return Registries.BLOCK.getId(mc.world.getBlockState(BlockPos.fromLong(pos)).getBlock()).toString();
    }
//#elseif MC < 260100
//$$ record Payload(byte[] body) implements CustomPayload {
//$$     static final CustomPayload.Id<Payload> ID = new CustomPayload.Id<>(
//#if MC < 12100
//$$             new Identifier(SyncProtocol.BLOCKS_NAMESPACE, SyncProtocol.BLOCKS_PATH));
//#else
//$$             Identifier.of(SyncProtocol.BLOCKS_NAMESPACE, SyncProtocol.BLOCKS_PATH));
//#endif
//$$     static final PacketCodec<PacketByteBuf, Payload> CODEC = CustomPayload.codecOf(
//$$             (value, buf) -> buf.writeBytes(value.body()),
//$$             buf -> {
//$$                 byte[] bytes = new byte[buf.readableBytes()];
//$$                 buf.readBytes(bytes);
//$$                 return new Payload(bytes);
//$$             });
//$$
//$$     @Override
//$$     public CustomPayload.Id<? extends CustomPayload> getId() { return ID; }
//$$ }
//$$
//$$ static void register() {
//$$     try {
//$$         PayloadTypeRegistry.playC2S().register(Payload.ID, Payload.CODEC);
//$$     } catch (RuntimeException e) {
//$$         AsutanTweaks.LOGGER.warn("[XaeroWaypointSync] Could not register {}", Payload.ID.id(), e);
//$$     }
//$$ }
//$$
//$$ static boolean canSend() {
//$$     return ClientPlayNetworking.canSend(Payload.ID);
//$$ }
//$$
//$$ static void send(byte[] body) {
//$$     ClientPlayNetworking.send(new Payload(body));
//$$ }
//$$
//$$ static String blockId(long pos) {
//$$     MinecraftClient mc = MinecraftClient.getInstance();
//$$     if (mc.world == null) return null;
//$$     return Registries.BLOCK.getId(mc.world.getBlockState(BlockPos.fromLong(pos)).getBlock()).toString();
//$$ }
//#else
//$$ record Payload(byte[] body) implements CustomPacketPayload {
//$$     static final CustomPacketPayload.Type<Payload> TYPE = new CustomPacketPayload.Type<>(
//$$             Identifier.fromNamespaceAndPath(SyncProtocol.BLOCKS_NAMESPACE, SyncProtocol.BLOCKS_PATH));
//$$     static final StreamCodec<FriendlyByteBuf, Payload> CODEC = CustomPacketPayload.codec(
//$$             (value, buf) -> buf.writeBytes(value.body()),
//$$             buf -> {
//$$                 byte[] bytes = new byte[buf.readableBytes()];
//$$                 buf.readBytes(bytes);
//$$                 return new Payload(bytes);
//$$             });
//$$
//$$     @Override
//$$     public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return TYPE; }
//$$ }
//$$
//$$ static void register() {
//$$     try {
//$$         PayloadTypeRegistry.serverboundPlay().register(Payload.TYPE, Payload.CODEC);
//$$     } catch (RuntimeException e) {
//$$         AsutanTweaks.LOGGER.warn("[XaeroWaypointSync] Could not register {}", Payload.TYPE.id(), e);
//$$     }
//$$ }
//$$
//$$ static boolean canSend() {
//$$     return ClientPlayNetworking.canSend(Payload.TYPE);
//$$ }
//$$
//$$ static void send(byte[] body) {
//$$     ClientPlayNetworking.send(new Payload(body));
//$$ }
//$$
//$$ static String blockId(long pos) {
//$$     Minecraft mc = Minecraft.getInstance();
//$$     if (mc.level == null) return null;
//$$     return BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(BlockPos.of(pos)).getBlock()).toString();
//$$ }
//#endif
}
