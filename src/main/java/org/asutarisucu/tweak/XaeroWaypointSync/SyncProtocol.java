package org.asutarisucu.tweak.XaeroWaypointSync;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.function.Supplier;

/**
 * Text handled by Xaero Waypoint Sync, with no Minecraft or Xaero's Minimap types.
 *
 * The server side is the xaeroWaypointSync rule of AsutanCarpet. This client sends
 * {@code xaeroWaypoint sync} and {@code xaeroWaypoint remove <id>} as commands, and
 * the server answers with system chat lines
 * {@code asutan_carpet:xaero_waypoint add <id> <base64>} and
 * {@code asutan_carpet:xaero_waypoint remove <id>}. The base64 part is the UTF-8
 * share text that Xaero's Minimap sends to chat when a waypoint is shared.
 *
 * {@link #toAddArgs} and {@link #parseAddArgs} follow what Xaero's Minimap does
 * with that share text in WaypointSharingHandler.onWaypointReceived,
 * ClientEvents.handleClientSendChatEvent and WaypointSharingHandler.onWaypointAdd,
 * read with javap from xaerominimap-fabric-26.2-26.4.2.jar and
 * Xaeros_Minimap_25.0.0_Fabric_1.19.4.jar. Both jars do the same there.
 */
public final class SyncProtocol {

    public static final String COMMAND = "xaeroWaypoint";
    public static final String SYNC_COMMAND = COMMAND + " sync";
    public static final String MESSAGE_PREFIX = "asutan_carpet:xaero_waypoint ";

    /** WaypointSharingHandler.WAYPOINT_SHARE_PREFIX, WAYPOINT_OLD_SHARE_PREFIX and WAYPOINT_ADD_PREFIX. */
    static final String SHARE_PREFIX = "xaero-waypoint:";
    static final String OLD_SHARE_PREFIX = "xaero_waypoint:";
    static final String ADD_PREFIX = "xaero_waypoint_add:";

    /** An add (text is the share text) or a remove (text is null). */
    public record Message(String id, String text) {
        public boolean isAdd() {
            return text != null;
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

    /** The add or remove in a sync message, or null when it is not one or is malformed. */
    public static Message parse(String message) {
        if (!isSyncMessage(message)) return null;
        String[] words = message.substring(MESSAGE_PREFIX.length()).split(" ");
        if (words.length == 3 && words[0].equals("add") && !words[1].isEmpty()) {
            String text = decode(words[2]);
            return text == null ? null : new Message(words[1], text);
        }
        if (words.length == 2 && words[0].equals("remove") && !words[1].isEmpty()) {
            return new Message(words[1], null);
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
}
