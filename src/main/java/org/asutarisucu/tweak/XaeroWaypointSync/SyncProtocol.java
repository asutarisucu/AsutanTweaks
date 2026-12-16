package org.asutarisucu.tweak.XaeroWaypointSync;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Text handled by Xaero Waypoint Sync, with no Minecraft or Xaero's Minimap types.
 *
 * The server side is the xaeroWaypointSync rule of AsutanCarpet. This client sends
 * {@code xaeroWaypoint sync} and {@code xaeroWaypoint remove <id>} as commands, and
 * the server answers with system chat lines
 * {@code asutan_carpet:xaero_waypoint add <id> <base64>},
 * {@code asutan_carpet:xaero_waypoint remove <id>} and
 * {@code asutan_carpet:xaero_waypoint removed <id> <base64>}. The base64 part is the UTF-8
 * share text that Xaero's Minimap sends to chat when a waypoint is shared. The answer
 * to sync starts with a removed for each record the server has removed, for a player
 * who was away when it was removed, and goes on with an add for each record it keeps.
 *
 * {@link #toAddArgs} and {@link #parseAddArgs} follow what Xaero's Minimap does
 * with that share text in WaypointSharingHandler.onWaypointReceived,
 * ClientEvents.handleClientSendChatEvent and WaypointSharingHandler.onWaypointAdd,
 * read with javap from xaerominimap-fabric-26.2-26.4.2.jar and
 * Xaeros_Minimap_25.0.0_Fabric_1.19.4.jar. Both jars do the same there.
 * {@link #shareText} makes the text the way WaypointSharingHandler.onShareConfirmationResult
 * does in the same jars.
 *
 * Trencher Verify sends its groups of blocks to the xaeroWaypointSyncBlocks rule
 * in the custom payload {@code asutan_carpet:xaero_waypoint_blocks}: a share text and
 * the blocks to be removed, see {@link #encodeBlocks}. The server sends the waypoint
 * back to everyone with an add, and removes it once all the blocks are gone.
 */
public final class SyncProtocol {

    public static final String COMMAND = "xaeroWaypoint";
    public static final String SYNC_COMMAND = COMMAND + " sync";
    public static final String MESSAGE_PREFIX = "asutan_carpet:xaero_waypoint ";

    /** WaypointSharingHandler.WAYPOINT_SHARE_PREFIX, WAYPOINT_OLD_SHARE_PREFIX and WAYPOINT_ADD_PREFIX. */
    static final String SHARE_PREFIX = "xaero-waypoint:";
    static final String OLD_SHARE_PREFIX = "xaero_waypoint:";
    static final String ADD_PREFIX = "xaero_waypoint_add:";

    public enum Kind {
        ADD,
        REMOVE,
        /** A record the server removed, perhaps while this client was away. */
        REMOVED
    }

    /** text is the share text, or null for a remove. */
    public record Message(Kind kind, String id, String text) {
        public boolean isAdd() {
            return kind == Kind.ADD;
        }
    }

    /** A waypoint read from the arguments Xaero's Minimap passes to onWaypointAdd. */
    public record SharedWaypoint(String name, String initials, int x, int y, int z, boolean yIncluded,
                                 int color, boolean rotation, int yaw, String destination) {}

    private SyncProtocol() {}

    public static String removeCommand(String id) {
        return COMMAND + " remove " + id;
    }

    public static boolean isSyncMessage(String message) {
        return message.startsWith(MESSAGE_PREFIX);
    }

    /** The add, remove or removed in a sync message, or null when it is not one or is malformed. */
    public static Message parse(String message) {
        if (!isSyncMessage(message)) return null;
        String[] words = message.substring(MESSAGE_PREFIX.length()).split(" ");
        if (words.length == 3 && (words[0].equals("add") || words[0].equals("removed")) && !words[1].isEmpty()) {
            String text = decode(words[2]);
            if (text == null) return null;
            return new Message(words[0].equals("add") ? Kind.ADD : Kind.REMOVED, words[1], text);
        }
        if (words.length == 2 && words[0].equals("remove") && !words[1].isEmpty()) {
            return new Message(Kind.REMOVE, words[1], null);
        }
        return null;
    }

    /** The share text in base64, or null when it is not base64 or not a share text. */
    static String decode(String base64) {
        String text;
        try {
            text = new String(Base64.getDecoder().decode(base64), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return null;
        }
        return text.startsWith(SHARE_PREFIX) || text.startsWith(OLD_SHARE_PREFIX) ? text : null;
    }

    /**
     * The array that onWaypointAdd gets when the [Add] of this share text is clicked.
     * onWaypointReceived makes the {@code xaero_waypoint_add:} line from the text and
     * handleClientSendChatEvent splits that line at {@code :}.
     *
     * @param internalDestination called when the destination is {@code Internal}, as
     *                            onWaypointReceived then asks getSharedDestinationDetails
     *                            for this client's own container
     * @return null where Xaero's Minimap stops with "Incorrect format of the shared waypoint"
     */
    public static String[] toAddArgs(String text, Supplier<String> internalDestination) {
        text = text.replaceAll("§.", "");
        boolean isNew = text.contains(SHARE_PREFIX);
        int start = text.indexOf(isNew ? SHARE_PREFIX : OLD_SHARE_PREFIX);
        if (start < 0) return null;
        String[] parts = text.substring(start).split(":");
        if (parts.length < 9) return null;
        if (isNew) {
            parts[1] = restoreFormatting(parts[1]);
            parts[2] = restoreFormatting(parts[2]);
        }
        if (parts.length > 9 && parts[9].equals("Internal")) {
            parts[9] = internalDestination.get();
        }
        StringBuilder line = new StringBuilder(ADD_PREFIX).append(parts[1]);
        for (int i = 2; i < parts.length; i++) line.append(':').append(parts[i]);
        return line.toString().split(":");
    }

    /** WaypointSharingHandler.restoreFormatting. */
    static String restoreFormatting(String s) {
        return s.replace("^ast^", "*").replace("-", "_").replace("^min^", "-");
    }

    /** WaypointSharingHandler.removeFormatting. */
    static String removeFormatting(String s) {
        return s.replace("-", "^min^").replace("_", "-").replace("*", "^ast^");
    }

    // ── Trencher Verify blocks ───────────────────────────────────

    /** The custom payload AsutanCarpet's xaeroWaypointSyncBlocks rule takes. */
    public static final String BLOCKS_NAMESPACE = "asutan_carpet";
    public static final String BLOCKS_PATH = "xaero_waypoint_blocks";
    public static final String BLOCKS_SUBCOMMAND = "blocks";
    /** Block id sent for a position found as lava; the server checks the fluid there instead. */
    public static final String LAVA = "#lava";
    public static final int MAX_PAYLOAD_BYTES = 30000;
    /** onWaypointAdd refuses longer names. */
    static final int MAX_NAME_LENGTH = 32;

    /** A position, packed as BlockPos.asLong, and the registry id of the block there. */
    public record BlockEntry(long pos, String block) {}

    /**
     * The share text WaypointSharingHandler.onShareConfirmationResult sends for a
     * waypoint with these values, with rotation off and yaw 0:
     * {@code xaero-waypoint:<name>:<initials>:<x>:<y>:<z>:<colour>:false:0:<destination>},
     * the name and initials put through Waypoint.getNameSafe("^col^") and
     * removeFormatting. Formatting codes are dropped from the name and initials
     * first, since onWaypointReceived drops them on the receiving side.
     *
     * @param destination what getSharedDestinationDetails gives for the waypoint's world
     */
    public static String shareText(String name, String initials, int x, int y, int z, int color, String destination) {
        return SHARE_PREFIX + safe(name) + ":" + safe(initials) + ":" + x + ":" + y + ":" + z + ":" + color
                + ":false:0:" + destination;
    }

    private static String safe(String s) {
        return removeFormatting(stripFormattingCodes(s).replace(":", "^col^"));
    }

    static String stripFormattingCodes(String s) {
        return s.replaceAll("§.", "").replace("§", "");
    }

    /**
     * "Obsidian (3)", the way Trencher Verify names its waypoints, with the card name
     * cut so the whole fits the 32 characters onWaypointAdd takes.
     */
    public static String waypointName(String card, int count) {
        card = stripFormattingCodes(card);
        String suffix = " (" + count + ")";
        int room = MAX_NAME_LENGTH - suffix.length();
        if (card.length() > room) {
            int end = Math.max(room, 0);
            if (end > 0 && Character.isHighSurrogate(card.charAt(end - 1))) end--;
            card = card.substring(0, end);
        }
        return card + suffix;
    }

    /** First letter of the card name, upper-cased, or "T"; the same as Trencher Verify's own waypoints. */
    public static String initials(String card) {
        card = stripFormattingCodes(card);
        return card.isEmpty() ? "T" : card.substring(0, card.offsetByCodePoints(0, 1)).toUpperCase();
    }

    /**
     * The payload body: writeString(text), writeVarInt(n), then n times writeLong(pos)
     * and writeString(block), in the encoding PacketByteBuf / FriendlyByteBuf uses
     * (a string is its UTF-8 length as a VarInt, then the bytes; a long is 8 bytes,
     * big-endian).
     */
    public static byte[] encodeBlocks(String text, List<BlockEntry> entries) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeString(out, text);
        writeVarInt(out, entries.size());
        for (BlockEntry e : entries) {
            for (int shift = 56; shift >= 0; shift -= 8) out.write((int) (e.pos() >>> shift));
            writeString(out, e.block());
        }
        return out.toByteArray();
    }

    /**
     * Splits the entries into payloads of at most {@link #MAX_PAYLOAD_BYTES} each, all
     * with the same text. The order of the entries is kept.
     */
    public static List<List<BlockEntry>> splitBlocks(String text, List<BlockEntry> entries) {
        int textBytes = stringSize(text);
        List<List<BlockEntry>> out = new ArrayList<>();
        List<BlockEntry> current = new ArrayList<>();
        int currentBytes = 0;
        for (BlockEntry e : entries) {
            int size = 8 + stringSize(e.block());
            if (!current.isEmpty()
                    && textBytes + varIntSize(current.size() + 1) + currentBytes + size > MAX_PAYLOAD_BYTES) {
                out.add(current);
                current = new ArrayList<>();
                currentBytes = 0;
            }
            current.add(e);
            currentBytes += size;
        }
        if (!current.isEmpty()) out.add(current);
        return out;
    }

    private static int stringSize(String s) {
        int n = s.getBytes(StandardCharsets.UTF_8).length;
        return varIntSize(n) + n;
    }

    private static int varIntSize(int value) {
        int size = 1;
        while ((value & ~0x7F) != 0) {
            value >>>= 7;
            size++;
        }
        return size;
    }

    private static void writeString(ByteArrayOutputStream out, String s) {
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        writeVarInt(out, bytes.length);
        out.write(bytes, 0, bytes.length);
    }

    private static void writeVarInt(ByteArrayOutputStream out, int value) {
        while ((value & ~0x7F) != 0) {
            out.write((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.write(value);
    }

    /**
     * Reads the arguments the way onWaypointAdd does. The colour is the index before
     * onWaypointAdd takes it modulo the number of WaypointColor values.
     *
     * @return null where onWaypointAdd stops with "Incorrect format of the shared waypoint"
     */
    public static SharedWaypoint parseAddArgs(String[] args) {
        if (args.length < 9) return null;
        // Waypoint.getStringFromStringSafe(s, "^col^")
        String name = args[1].replace("^col^", ":");
        if (name.isEmpty() || name.length() > 32) return null;
        String initials = args[2].replace("^col^", ":");
        if (initials.isEmpty() || initials.length() > 3) return null;
        boolean yIncluded = !args[4].equals("~");
        int x, y, z, color, yaw;
        try {
            x = Integer.parseInt(args[3]);
            y = yIncluded ? Integer.parseInt(args[4]) : 0;
            z = Integer.parseInt(args[5]);
            color = Math.max(Integer.parseInt(args[6]), 0);
            if (args[8].length() > 4) return null;
            yaw = Integer.parseInt(args[8]);
        } catch (NumberFormatException e) {
            return null;
        }
        boolean rotation = args[7].equals("true");
        String destination = args.length > 9 ? args[9] : null;
        return new SharedWaypoint(name, initials, x, y, z, yIncluded, color, rotation, yaw, destination);
    }

    // ── Trencher Verify waypoint area ────────────────────────────

    /** AsutanCarpet's {@code xaeroWaypoint blockList}, there while xaeroWaypointSyncBlocks is on. */
    public static final String BLOCK_LIST_SUBCOMMAND = "blockList";
    public static final String BLOCK_LIST_COMMAND = COMMAND + " " + BLOCK_LIST_SUBCOMMAND;
    static final String BLOCKS_MESSAGE = MESSAGE_PREFIX + "blocks ";
    static final String BLOCKS_END_MESSAGE = MESSAGE_PREFIX + "blocksEnd";

    /** Whether the message is one of the lines blockList is answered with. */
    public static boolean isBlockListMessage(String message) {
        return message.startsWith(BLOCKS_MESSAGE) || message.equals(BLOCKS_END_MESSAGE);
    }

    /**
     * Collects the answer to blockList: lines {@code blocks <id> <base64>}, one or more
     * per waypoint with blocks in the player's dimension, then {@code blocksEnd}. The
     * base64 holds UTF-8 lines {@code <pos> <block>}, pos packed as BlockPos.asLong and
     * block a registry id or {@link #LAVA}. A waypoint with many blocks is split over
     * several lines, each of which reads on its own.
     */
    public static final class BlockList {
        private final Map<Long, String> blocks = new LinkedHashMap<>();
        private boolean done;

        /** @return false when the line is malformed; it is then left out */
        public boolean add(String message) {
            if (message.equals(BLOCKS_END_MESSAGE)) {
                done = true;
                return true;
            }
            if (!message.startsWith(BLOCKS_MESSAGE)) return false;
            String[] words = message.substring(BLOCKS_MESSAGE.length()).split(" ");
            if (words.length != 2 || words[0].isEmpty()) return false;
            String body;
            try {
                body = new String(Base64.getDecoder().decode(words[1]), StandardCharsets.UTF_8);
            } catch (IllegalArgumentException e) {
                return false;
            }
            Map<Long, String> read = new LinkedHashMap<>();
            for (String line : body.split("\n")) {
                String[] entry = line.split(" ");
                if (entry.length != 2 || entry[1].isEmpty()) return false;
                try {
                    read.putIfAbsent(Long.parseLong(entry[0]), entry[1]);
                } catch (NumberFormatException e) {
                    return false;
                }
            }
            read.forEach(blocks::putIfAbsent);
            return true;
        }

        /** Whether blocksEnd has come. */
        public boolean done() {
            return done;
        }

        /** Every block read so far, in the order they came. */
        public List<BlockEntry> entries() {
            List<BlockEntry> out = new ArrayList<>(blocks.size());
            blocks.forEach((pos, block) -> out.add(new BlockEntry(pos, block)));
            return out;
        }
    }
}
