package org.asutarisucu.tweak.XaeroWaypointSync;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import org.asutarisucu.AsutanTweaks;

import java.lang.reflect.Method;
import java.util.List;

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
 * fabric-networking-api-v1.
 *
 * AsutanCarpet also runs on the client for singleplayer, and from 1.20.5 on
 * PayloadTypeRegistry throws when one id is registered twice. So when AsutanCarpet
 * is loaded it owns the payload type: nothing is registered here and the payload
 * is made by its XaeroWaypointBlocksNetworking.createPayload(String, long[], String[]),
 * called by reflection, which gives a CustomPayload / CustomPacketPayload, or a
 * PacketByteBuf before 1.20.5. Without AsutanCarpet the type is registered here
 * and the body comes from {@link SyncProtocol#encodeBlocks}, which writes the same
 * bytes as writeString, writeVarInt and writeLong.
 *
 * The API was read with javap from the fabric-networking-api-v1 jars in the Gradle
 * cache. Before 1.20.5 (1.3.6, 1.3.11, 3.1.9) ClientPlayNetworking has
 * canSend(Identifier) and send(Identifier, PacketByteBuf). From 1.20.5 to 1.21.11
 * (4.2.0 to 5.1.5) it has send(CustomPayload), with PayloadTypeRegistry.playC2S().
 * From 26.1 (6.3.x, 6.4.2) it has send(CustomPacketPayload), with
 * PayloadTypeRegistry.serverboundPlay(). canSend(Identifier) is in all of them.
 */
final class BlocksChannel {

    private static final String CARPET_ID = "asutan_carpet";
    private static final String CARPET_NETWORKING = "org.asutarisucu.AsutanCarpet.Utiles.XaeroWaypointBlocksNetworking";

    private static Method createPayload;
    /** False when this mod's own payload type could not be registered. */
    private static boolean registered = true;
    /** Set once AsutanCarpet's createPayload is found missing or fails; the warning is logged then. */
    private static boolean carpetFailed;

    private BlocksChannel() {}

    private static boolean carpetLoaded() {
        return FabricLoader.getInstance().isModLoaded(CARPET_ID);
    }

    /** Whether payloads can be made: always without AsutanCarpet, and while its createPayload works with it. */
    static boolean canMake() {
        if (!carpetLoaded()) return registered;
        if (carpetFailed) return false;
        if (createPayload == null) {
            try {
                createPayload = Class.forName(CARPET_NETWORKING)
                        .getMethod("createPayload", String.class, long[].class, String[].class);
            } catch (ReflectiveOperationException | LinkageError e) {
                carpetFailed(e);
                return false;
            }
        }
        return true;
    }

    /** The payload for the text and blocks, or null when AsutanCarpet's createPayload failed. */
    static Object make(String text, List<SyncProtocol.BlockEntry> entries) {
        if (!carpetLoaded()) return registered ? ownPayload(SyncProtocol.encodeBlocks(text, entries)) : null;
        if (!canMake()) return null;
        long[] positions = new long[entries.size()];
        String[] blocks = new String[entries.size()];
        for (int i = 0; i < entries.size(); i++) {
            positions[i] = entries.get(i).pos();
            blocks[i] = entries.get(i).block();
        }
        try {
            Object payload = createPayload.invoke(null, text, positions, blocks);
            if (payload == null) throw new IllegalStateException("createPayload returned null");
            checkType(payload);
            return payload;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            carpetFailed(e);
            return null;
        }
    }

    private static void carpetFailed(Throwable e) {
        if (carpetFailed) return;
        carpetFailed = true;
        AsutanTweaks.LOGGER.warn("[XaeroWaypointSync] Could not make the {} payload with AsutanCarpet", CHANNEL, e);
    }

    private static final String CHANNEL = SyncProtocol.BLOCKS_NAMESPACE + ":" + SyncProtocol.BLOCKS_PATH;

//#if MC < 12005
    private static final Identifier ID = new Identifier(SyncProtocol.BLOCKS_NAMESPACE, SyncProtocol.BLOCKS_PATH);

    static void register() {}

    static boolean canSend() {
        return ClientPlayNetworking.canSend(ID);
    }

    private static Object ownPayload(byte[] body) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeBytes(body);
        return buf;
    }

    private static void checkType(Object payload) {
        if (!(payload instanceof PacketByteBuf)) throw new ClassCastException(payload.getClass().getName());
    }

    static void send(Object payload) {
        ClientPlayNetworking.send(ID, (PacketByteBuf) payload);
    }

    /** Registry id of the block at the position in the client's world, or null outside a world. */
    static String blockId(long pos) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return null;
        return Registries.BLOCK.getId(mc.world.getBlockState(BlockPos.fromLong(pos)).getBlock()).toString();
    }
//#elseif MC < 260100
//$$ private static final Identifier ID =
//#if MC < 12100
//$$         new Identifier(SyncProtocol.BLOCKS_NAMESPACE, SyncProtocol.BLOCKS_PATH);
//#else
//$$         Identifier.of(SyncProtocol.BLOCKS_NAMESPACE, SyncProtocol.BLOCKS_PATH);
//#endif
//$$
//$$ /** This mod's payload type, registered only without AsutanCarpet. */
//$$ record Payload(byte[] body) implements CustomPayload {
//$$     static final CustomPayload.Id<Payload> PAYLOAD_ID = new CustomPayload.Id<>(ID);
//$$     static final PacketCodec<PacketByteBuf, Payload> CODEC = CustomPayload.codecOf(
//$$             (value, buf) -> buf.writeBytes(value.body()),
//$$             buf -> {
//$$                 byte[] bytes = new byte[buf.readableBytes()];
//$$                 buf.readBytes(bytes);
//$$                 return new Payload(bytes);
//$$             });
//$$
//$$     @Override
//$$     public CustomPayload.Id<? extends CustomPayload> getId() { return PAYLOAD_ID; }
//$$ }
//$$
//$$ static void register() {
//$$     if (carpetLoaded()) return;
//$$     try {
//$$         PayloadTypeRegistry.playC2S().register(Payload.PAYLOAD_ID, Payload.CODEC);
//$$     } catch (RuntimeException e) {
//$$         registered = false;
//$$         AsutanTweaks.LOGGER.warn("[XaeroWaypointSync] Could not register {}", CHANNEL, e);
//$$     }
//$$ }
//$$
//$$ static boolean canSend() {
//$$     return ClientPlayNetworking.canSend(ID);
//$$ }
//$$
//$$ private static Object ownPayload(byte[] body) {
//$$     return new Payload(body);
//$$ }
//$$
//$$ private static void checkType(Object payload) {
//$$     if (!(payload instanceof CustomPayload)) throw new ClassCastException(payload.getClass().getName());
//$$ }
//$$
//$$ static void send(Object payload) {
//$$     ClientPlayNetworking.send((CustomPayload) payload);
//$$ }
//$$
//$$ static String blockId(long pos) {
//$$     MinecraftClient mc = MinecraftClient.getInstance();
//$$     if (mc.world == null) return null;
//$$     return Registries.BLOCK.getId(mc.world.getBlockState(BlockPos.fromLong(pos)).getBlock()).toString();
//$$ }
//#else
//$$ private static final Identifier ID =
//$$         Identifier.fromNamespaceAndPath(SyncProtocol.BLOCKS_NAMESPACE, SyncProtocol.BLOCKS_PATH);
//$$
//$$ /** This mod's payload type, registered only without AsutanCarpet. */
//$$ record Payload(byte[] body) implements CustomPacketPayload {
//$$     static final CustomPacketPayload.Type<Payload> TYPE = new CustomPacketPayload.Type<>(ID);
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
//$$     if (carpetLoaded()) return;
//$$     try {
//$$         PayloadTypeRegistry.serverboundPlay().register(Payload.TYPE, Payload.CODEC);
//$$     } catch (RuntimeException e) {
//$$         registered = false;
//$$         AsutanTweaks.LOGGER.warn("[XaeroWaypointSync] Could not register {}", CHANNEL, e);
//$$     }
//$$ }
//$$
//$$ static boolean canSend() {
//$$     return ClientPlayNetworking.canSend(ID);
//$$ }
//$$
//$$ private static Object ownPayload(byte[] body) {
//$$     return new Payload(body);
//$$ }
//$$
//$$ private static void checkType(Object payload) {
//$$     if (!(payload instanceof CustomPacketPayload)) throw new ClassCastException(payload.getClass().getName());
//$$ }
//$$
//$$ static void send(Object payload) {
//$$     ClientPlayNetworking.send((CustomPacketPayload) payload);
//$$ }
//$$
//$$ static String blockId(long pos) {
//$$     Minecraft mc = Minecraft.getInstance();
//$$     if (mc.level == null) return null;
//$$     return BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(BlockPos.of(pos)).getBlock()).toString();
//$$ }
//#endif
}
