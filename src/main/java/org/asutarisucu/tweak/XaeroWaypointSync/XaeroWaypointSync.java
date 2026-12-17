package org.asutarisucu.tweak.XaeroWaypointSync;

import com.mojang.brigadier.tree.CommandNode;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import org.asutarisucu.AsutanTweaks;
import org.asutarisucu.Configs.Feature;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongFunction;

//#if MC < 260100
import net.minecraft.client.MinecraftClient;
//#else
//$$ import net.minecraft.client.Minecraft;
//#endif

/**
 * Keeps the waypoints shared on a server with AsutanCarpet's xaeroWaypointSync rule
 * in Xaero's Minimap. See {@link SyncProtocol} for the messages.
 *
 * Once per connection, when the server's command tree has {@code xaeroWaypoint} and
 * Xaero's Minimap can take waypoints, {@code xaeroWaypoint sync} is sent and the
 * server answers with every record. Each record is tied to a waypoint in Xaero's
 * Minimap by its id. When a tied waypoint is deleted in Xaero's Minimap,
 * {@code xaeroWaypoint remove <id>} is sent so the server removes it for everyone.
 * Records removed while this client was away come with the answer to sync; the
 * untied waypoints with their name and x, y, z are deleted from Xaero's Minimap.
 */
public final class XaeroWaypointSync {

    private static final int CHECK_INTERVAL_TICKS = 20;

    /** Received messages, in order, until Xaero's Minimap can take them. */
    private static final List<SyncProtocol.Message> pending = new ArrayList<>();
    private static final Map<String, XaeroSharedWaypoints.Binding> bindings = new LinkedHashMap<>();
    private static boolean syncSent;
    /** The connection the state above belongs to. */
    private static Object connection;
    private static int checkCountdown;
    /** The answer to blockList being collected, or null when none was asked for. */
    private static SyncProtocol.BlockList blockList;

    private XaeroWaypointSync() {}

    public static void register() {
        BlocksChannel.register();
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> !onMessage(message.getString()));
        ClientTickEvents.END_CLIENT_TICK.register(client -> tick(client.player != null));
    }

    /** @return whether the message belongs to the sync, which keeps it out of chat even while the feature is off */
    private static boolean onMessage(String text) {
        if (!SyncProtocol.isSyncMessage(text)) return false;
        if (SyncProtocol.isBlockListMessage(text)) {
            if (blockList != null && !blockList.add(text)) {
                AsutanTweaks.LOGGER.info("[XaeroWaypointSync] Ignoring a malformed message: {}", text);
            }
            return true;
        }
        if (!Feature.XAERO_WAYPOINT_SYNC.isEnabled() || XaeroSharedWaypoints.isUnavailable()) return true;
        SyncProtocol.Message message = SyncProtocol.parse(text);
        if (message == null) {
            AsutanTweaks.LOGGER.info("[XaeroWaypointSync] Ignoring a malformed message: {}", text);
            return true;
        }
        if (message.kind() == SyncProtocol.Kind.REMOVE) pending.removeIf(m -> m.isAdd() && m.id().equals(message.id()));
        pending.add(message);
        return true;
    }

    private static void tick(boolean inWorld) {
        // Not ClientPlayConnectionEvents.DISCONNECT: it fires on the Netty IO thread, and the
        // task it hands to the client can be dropped by the dropAllTasks of Minecraft.disconnect.
        Object current = currentConnection();
        if (current != connection) {
            reset();
            connection = current;
        }
        if (!Feature.XAERO_WAYPOINT_SYNC.isEnabled()) {
            // Records shared while it was off are fetched again when it is turned on.
            syncSent = false;
            return;
        }
        if (!inWorld) return;
        Object session = XaeroSharedWaypoints.usableSession();
        if (session == null) return;
        if (!syncSent && hasServerCommand()) {
            sendCommand(SyncProtocol.SYNC_COMMAND);
            syncSent = true;
        }
        if (!pending.isEmpty()) applyPending(session);
        if (--checkCountdown <= 0) {
            checkCountdown = CHECK_INTERVAL_TICKS;
            sendRemoved(session);
        }
    }

    private static void applyPending(Object session) {
        Set<Object> bound = Collections.newSetFromMap(new IdentityHashMap<>());
        for (XaeroSharedWaypoints.Binding b : bindings.values()) bound.add(b.waypoint());
        Set<Object> changed = Collections.newSetFromMap(new IdentityHashMap<>());
        for (SyncProtocol.Message message : pending) {
            if (message.isAdd()) {
                if (bindings.containsKey(message.id())) continue;
                XaeroSharedWaypoints.Added added = XaeroSharedWaypoints.add(session, message.text(), bound);
                if (added == null) continue;
                bindings.put(message.id(), added.binding());
                bound.add(added.binding().waypoint());
                if (added.created()) changed.add(added.binding().world());
            } else if (message.kind() == SyncProtocol.Kind.REMOVE) {
                XaeroSharedWaypoints.Binding binding = bindings.remove(message.id());
                if (binding == null) continue;
                bound.remove(binding.waypoint());
                if (XaeroSharedWaypoints.remove(binding)) changed.add(binding.world());
            } else {
                Object world = XaeroSharedWaypoints.removeUnbound(session, message.text(), bound);
                if (world != null) changed.add(world);
            }
        }
        pending.clear();
        for (Object world : changed) XaeroSharedWaypoints.save(session, world);
    }

    /** Tells the server about tied waypoints that were deleted in Xaero's Minimap. */
    private static void sendRemoved(Object session) {
        for (Iterator<Map.Entry<String, XaeroSharedWaypoints.Binding>> it = bindings.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, XaeroSharedWaypoints.Binding> e = it.next();
            switch (XaeroSharedWaypoints.stateOf(e.getValue(), session)) {
                case PRESENT -> {}
                case STALE -> it.remove();
                case GONE -> {
                    it.remove();
                    if (hasServerCommand()) sendCommand(SyncProtocol.removeCommand(e.getKey()));
                }
            }
        }
    }

    // ── Trencher Verify blocks ───────────────────────────────────

    /** {@link #shareBlocks} could not make a payload; the caller makes its waypoints itself. */
    public static final int PAYLOAD_FAILED = -2;

    /** A group of blocks for one waypoint, and the block its waypoint sits on. */
    public record BlockGroup(int x, int y, int z, Iterable<Long> blocks) {}

    /**
     * Whether waypoints should go to the server with their blocks instead of being
     * made here: the feature is on, the server has {@code xaeroWaypoint blocks}, and
     * it takes the payload, which can be made here (with AsutanCarpet loaded, its
     * createPayload is found).
     */
    public static boolean canShareBlocks() {
        return Feature.XAERO_WAYPOINT_SYNC.isEnabled()
                && hasServerCommand(SyncProtocol.BLOCKS_SUBCOMMAND)
                && BlocksChannel.canSend()
                && BlocksChannel.canMake();
    }

    /**
     * Sends each group with blocks to the server, named like Trencher Verify's own
     * waypoints, e.g. "Obsidian (3)". The waypoints come back with the server's add.
     *
     * @param blockOf  the block id sent for each position, {@link SyncProtocol#LAVA} for lava. It is the
     *                 block Trencher Verify found there, not read again from the world: a chunk the
     *                 client has dropped since reads as air, and the server would then take the block as gone.
     * @param dimScale coordinate scale of the player's dimension
     * @return how many groups were sent, -1 when Xaero's Minimap cannot say where they go,
     *         or {@link #PAYLOAD_FAILED} when a payload could not be made and nothing was sent
     */
    public static int shareBlocks(List<BlockGroup> groups, LongFunction<String> blockOf, String card, double dimScale) {
        Object session = XaeroSharedWaypoints.usableSession();
        XaeroSharedWaypoints.ShareTarget target =
                session == null ? null : XaeroSharedWaypoints.shareTarget(session, dimScale);
        if (target == null) return -1;
        String initials = SyncProtocol.initials(card);
        // Every payload is made before any is sent, so a failure sends nothing.
        List<Object> payloads = new ArrayList<>();
        int groupCount = 0;
        for (BlockGroup g : groups) {
            List<SyncProtocol.BlockEntry> entries = new ArrayList<>();
            for (long pos : g.blocks()) {
                String block = blockOf.apply(pos);
                if (block == null) return -1;
                entries.add(new SyncProtocol.BlockEntry(pos, block));
            }
            if (entries.isEmpty()) continue;
            String text = SyncProtocol.shareText(SyncProtocol.waypointName(card, entries.size()), initials,
                    (int) Math.floor(g.x() * target.scale()), g.y(), (int) Math.floor(g.z() * target.scale()),
                    target.color(), target.destination());
            for (List<SyncProtocol.BlockEntry> part : SyncProtocol.splitBlocks(text, entries)) {
                Object payload = BlocksChannel.make(text, part);
                if (payload == null) return PAYLOAD_FAILED;
                payloads.add(payload);
            }
            groupCount++;
        }
        for (Object payload : payloads) BlocksChannel.send(payload);
        return groupCount;
    }

    // ── Trencher Verify waypoint area ────────────────────────────

    /**
     * Asks the server for the blocks of the waypoints shared in the player's dimension.
     * Works while the feature is off too.
     *
     * @return false when the server has no {@code xaeroWaypoint blockList}; nothing is sent then
     */
    public static boolean requestBlockList() {
        if (!hasServerCommand(SyncProtocol.BLOCK_LIST_SUBCOMMAND)) return false;
        blockList = new SyncProtocol.BlockList();
        sendCommand(SyncProtocol.BLOCK_LIST_COMMAND);
        return true;
    }

    /** The blocks from {@link #requestBlockList} once all have come, else null. */
    public static List<SyncProtocol.BlockEntry> takeBlockList() {
        if (blockList == null || !blockList.done()) return null;
        List<SyncProtocol.BlockEntry> entries = blockList.entries();
        blockList = null;
        return entries;
    }

    private static void reset() {
        pending.clear();
        blockList = null;
        bindings.clear();
        syncSent = false;
        checkCountdown = 0;
    }

    /**
     * The command tree the server sends holds only what this player may run, and has
     * {@code xaeroWaypoint} only while the rule is on, so nothing is sent to a server
     * without it. {@code children} are looked for under {@code xaeroWaypoint}.
     */
    private static boolean hasChildren(CommandNode<?> root, String... children) {
        CommandNode<?> node = root.getChild(SyncProtocol.COMMAND);
        for (String child : children) {
            if (node == null) return false;
            node = node.getChild(child);
        }
        return node != null;
    }

//#if MC < 260100
    private static Object currentConnection() {
        return MinecraftClient.getInstance().getNetworkHandler();
    }

    private static boolean hasServerCommand(String... children) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.player.networkHandler == null) return false;
        return hasChildren(mc.player.networkHandler.getCommandDispatcher().getRoot(), children);
    }

    private static void sendCommand(String command) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null && mc.player.networkHandler != null) mc.player.networkHandler.sendChatCommand(command);
    }
//#else
//$$ private static Object currentConnection() {
//$$     return Minecraft.getInstance().getConnection();
//$$ }
//$$
//$$ private static boolean hasServerCommand(String... children) {
//$$     Minecraft mc = Minecraft.getInstance();
//$$     if (mc.player == null || mc.player.connection == null) return false;
//$$     return hasChildren(mc.player.connection.getCommands().getRoot(), children);
//$$ }
//$$
//$$ private static void sendCommand(String command) {
//$$     Minecraft mc = Minecraft.getInstance();
//$$     if (mc.player != null && mc.player.connection != null) mc.player.connection.sendCommand(command);
//$$ }
//#endif
}
