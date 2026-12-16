package org.asutarisucu.tweak.XaeroWaypointSync;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SyncProtocolTest {

    /** Shape of what WaypointSharingHandler.onShareConfirmationResult sends, for "My-Base_1" in the Nether. */
    private static final String SHARE = "xaero-waypoint:My^min^Base-1:M:100:64:-200:3:false:0:Internal-the-nether";

    private static String b64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void prefixIsChecked() {
        assertTrue(SyncProtocol.isSyncMessage("asutan_carpet:xaero_waypoint remove 3"));
        assertFalse(SyncProtocol.isSyncMessage("<Steve> asutan_carpet:xaero_waypoint remove 3"));
        assertFalse(SyncProtocol.isSyncMessage("asutan_carpet:xaero_waypointremove 3"));
        assertNull(SyncProtocol.parse("hello"));
    }

    @Test
    void addIsDecoded() {
        SyncProtocol.Message m = SyncProtocol.parse("asutan_carpet:xaero_waypoint add 7 " + b64(SHARE));
        assertTrue(m.isAdd());
        assertEquals("7", m.id());
        assertEquals(SHARE, m.text());
    }

    @Test
    void addKeepsUtf8() {
        String text = "xaero_waypoint:拠点:拠:1:2:3:0:false:0";
        SyncProtocol.Message m = SyncProtocol.parse("asutan_carpet:xaero_waypoint add a-1 " + b64(text));
        assertEquals(text, m.text());
    }

    @Test
    void removeIsRead() {
        SyncProtocol.Message m = SyncProtocol.parse("asutan_carpet:xaero_waypoint remove 12");
        assertFalse(m.isAdd());
        assertEquals("12", m.id());
        assertEquals("xaeroWaypoint remove 12", SyncProtocol.removeCommand("12"));
    }

    @Test
    void malformedMessagesGiveNull() {
        assertNull(SyncProtocol.parse("asutan_carpet:xaero_waypoint add 7"));
        assertNull(SyncProtocol.parse("asutan_carpet:xaero_waypoint add 7 !!!notbase64"));
        assertNull(SyncProtocol.parse("asutan_carpet:xaero_waypoint add 7 " + b64("just text")));
        assertNull(SyncProtocol.parse("asutan_carpet:xaero_waypoint remove"));
        assertNull(SyncProtocol.parse("asutan_carpet:xaero_waypoint remove 1 2"));
        assertNull(SyncProtocol.parse("asutan_carpet:xaero_waypoint move 1"));
    }

    @Test
    void addArgsMatchTheAddLine() {
        String[] args = SyncProtocol.toAddArgs(SHARE, () -> { throw new AssertionError(); });
        // "xaero_waypoint_add:My-Base_1:M:..." split at ':', as handleClientSendChatEvent does
        assertArrayEquals(new String[] {"xaero_waypoint_add", "My-Base_1", "M", "100", "64", "-200", "3",
                "false", "0", "Internal-the-nether"}, args);
    }

    @Test
    void internalIsReplaced() {
        String[] args = SyncProtocol.toAddArgs("xaero-waypoint:A:A:1:~:2:0:true:90:Internal", () -> "Internal-overworld");
        assertEquals("Internal-overworld", args[9]);
    }

    @Test
    void oldPrefixKeepsFormattingAndColoursAreStripped() {
        String[] args = SyncProtocol.toAddArgs("§a[x] xaero_waypoint:a-b:A:1:2:3:0:false:0", () -> null);
        assertArrayEquals(new String[] {"xaero_waypoint_add", "a-b", "A", "1", "2", "3", "0", "false", "0"}, args);
    }

    @Test
    void shortTextGivesNull() {
        assertNull(SyncProtocol.toAddArgs("xaero-waypoint:A:A:1:2:3:0:false", () -> null));
    }

    @Test
    void addArgsAreRead() {
        SyncProtocol.SharedWaypoint w = SyncProtocol.parseAddArgs(SyncProtocol.toAddArgs(SHARE, () -> null));
        assertEquals(new SyncProtocol.SharedWaypoint("My-Base_1", "M", 100, 64, -200, true, 3, false, 0,
                "Internal-the-nether"), w);
    }

    @Test
    void tildeYAndColonInName() {
        SyncProtocol.SharedWaypoint w = SyncProtocol.parseAddArgs(
                SyncProtocol.toAddArgs("xaero-waypoint:a^col^b:AB:1:~:2:-4:true:180", () -> null));
        assertEquals(new SyncProtocol.SharedWaypoint("a:b", "AB", 1, 0, 2, false, 0, true, 180, null), w);
    }

    @Test
    void badArgsGiveNull() {
        assertNull(SyncProtocol.parseAddArgs(new String[] {"xaero_waypoint_add", "", "A", "1", "2", "3", "0", "false", "0"}));
        assertNull(SyncProtocol.parseAddArgs(new String[] {"xaero_waypoint_add", "n", "ABCD", "1", "2", "3", "0", "false", "0"}));
        assertNull(SyncProtocol.parseAddArgs(new String[] {"xaero_waypoint_add", "n", "A", "x", "2", "3", "0", "false", "0"}));
        assertNull(SyncProtocol.parseAddArgs(new String[] {"xaero_waypoint_add", "n", "A", "1", "2", "3", "0", "false", "12345"}));
        assertNull(SyncProtocol.parseAddArgs(new String[] {"xaero_waypoint_add", "n".repeat(33), "A", "1", "2", "3", "0", "false", "0"}));
    }
}
