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
    void removedIsDecoded() {
        SyncProtocol.Message m = SyncProtocol.parse("asutan_carpet:xaero_waypoint removed 9 " + b64(SHARE));
        assertEquals(SyncProtocol.Kind.REMOVED, m.kind());
        assertFalse(m.isAdd());
        assertEquals("9", m.id());
        assertEquals(SHARE, m.text());
        assertEquals(SyncProtocol.Kind.ADD, SyncProtocol.parse("asutan_carpet:xaero_waypoint add 9 " + b64(SHARE)).kind());
        assertEquals(SyncProtocol.Kind.REMOVE, SyncProtocol.parse("asutan_carpet:xaero_waypoint remove 9").kind());
    }

    @Test
    void malformedMessagesGiveNull() {
        assertNull(SyncProtocol.parse("asutan_carpet:xaero_waypoint add 7"));
        assertNull(SyncProtocol.parse("asutan_carpet:xaero_waypoint add 7 !!!notbase64"));
        assertNull(SyncProtocol.parse("asutan_carpet:xaero_waypoint add 7 " + b64("just text")));
        assertNull(SyncProtocol.parse("asutan_carpet:xaero_waypoint remove"));
        assertNull(SyncProtocol.parse("asutan_carpet:xaero_waypoint remove 1 2"));
        assertNull(SyncProtocol.parse("asutan_carpet:xaero_waypoint move 1"));
        assertNull(SyncProtocol.parse("asutan_carpet:xaero_waypoint removed 7"));
        assertNull(SyncProtocol.parse("asutan_carpet:xaero_waypoint removed  " + b64(SHARE)));
        assertNull(SyncProtocol.parse("asutan_carpet:xaero_waypoint removed 7 !!!notbase64"));
        assertNull(SyncProtocol.parse("asutan_carpet:xaero_waypoint removed 7 " + b64("just text")));
        assertNull(SyncProtocol.parse("asutan_carpet:xaero_waypoint removed 7 " + b64(SHARE) + " x"));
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

    // ── Trencher Verify blocks ───────────────────────────────────

    private static SyncProtocol.SharedWaypoint roundTrip(String text) {
        return SyncProtocol.parseAddArgs(SyncProtocol.toAddArgs(text, () -> { throw new AssertionError(); }));
    }

    @Test
    void shareTextHasXaerosShape() {
        assertEquals("xaero-waypoint:Obsidian (3):O:10:-59:-20:4:false:0:Internal-overworld",
                SyncProtocol.shareText("Obsidian (3)", "O", 10, -59, -20, 4, "Internal-overworld"));
    }

    @Test
    void shareTextReadsBack() {
        String text = SyncProtocol.shareText("Obsidian (3)", "O", 10, -59, -20, 4, "Internal-overworld");
        assertEquals(new SyncProtocol.SharedWaypoint("Obsidian (3)", "O", 10, -59, -20, true, 4, false, 0,
                "Internal-overworld"), roundTrip(text));
    }

    @Test
    void colonsDashesAndUnderscoresSurvive() {
        String name = "a:b-c_d*e (2)";
        String text = SyncProtocol.shareText(name, "A:", 1, 2, 3, 0, "External");
        SyncProtocol.SharedWaypoint w = roundTrip(text);
        assertEquals(name, w.name());
        assertEquals("A:", w.initials());
        assertEquals(1, w.x());
        assertEquals(2, w.y());
        assertEquals(3, w.z());
        assertEquals("External", w.destination());
    }

    @Test
    void formattingCodesAreDropped() {
        // onWaypointReceived removes "§." from the whole text, so the name is sent without them.
        String text = SyncProtocol.shareText("§cRed (5)§", "R§", 7, 8, 9, 1, "External");
        assertFalse(text.contains("§"));
        SyncProtocol.SharedWaypoint w = roundTrip(text);
        assertEquals("Red (5)", w.name());
        assertEquals("R", w.initials());
        assertEquals(7, w.x());
        assertEquals("External", w.destination());
    }

    @Test
    void namesFitXaerosLimit() {
        assertEquals("Obsidian (3)", SyncProtocol.waypointName("Obsidian", 3));
        String name = SyncProtocol.waypointName("Waxed Weathered Cut Copper Stairs", 12345);
        assertEquals(32, name.length());
        assertTrue(name.endsWith(" (12345)"));
        assertTrue(roundTrip(SyncProtocol.shareText(name, "W", 0, 0, 0, 0, "External")) != null);
        assertEquals("O", SyncProtocol.initials("obsidian"));
        assertEquals("T", SyncProtocol.initials(""));
    }

    @Test
    void encodingMatchesPacketByteBuf() {
        byte[] body = SyncProtocol.encodeBlocks("ab", java.util.List.of(new SyncProtocol.BlockEntry(1L, "x")));
        assertArrayEquals(new byte[] {2, 'a', 'b', 1, 0, 0, 0, 0, 0, 0, 0, 1, 1, 'x'}, body);
        byte[] many = SyncProtocol.encodeBlocks("", java.util.Collections.nCopies(300, new SyncProtocol.BlockEntry(-1L, "")));
        // VarInt 300 = 0xAC 0x02
        assertEquals((byte) 0xAC, many[1]);
        assertEquals(2, many[2]);
    }

    @Test
    void blocksAreSplitUnderTheLimit() {
        String text = SyncProtocol.shareText("Obsidian (40000)", "O", 1, 2, 3, 0, "Internal-overworld");
        java.util.List<SyncProtocol.BlockEntry> entries = new java.util.ArrayList<>();
        for (int i = 0; i < 40000; i++) {
            entries.add(new SyncProtocol.BlockEntry(i * 31L - 7, i % 3 == 0 ? "#lava" : "minecraft:waxed_weathered_cut_copper_stairs"));
        }
        java.util.List<java.util.List<SyncProtocol.BlockEntry>> parts = SyncProtocol.splitBlocks(text, entries);
        assertTrue(parts.size() > 1);
        java.util.List<SyncProtocol.BlockEntry> joined = new java.util.ArrayList<>();
        for (java.util.List<SyncProtocol.BlockEntry> part : parts) {
            byte[] body = SyncProtocol.encodeBlocks(text, part);
            assertTrue(body.length <= SyncProtocol.MAX_PAYLOAD_BYTES, "payload of " + body.length + " bytes");
            assertFalse(part.isEmpty());
            // Every part starts with the same text.
            byte[] head = SyncProtocol.encodeBlocks(text, java.util.List.of());
            assertArrayEquals(java.util.Arrays.copyOf(head, head.length - 1), java.util.Arrays.copyOf(body, head.length - 1));
            joined.addAll(part);
        }
        assertEquals(entries, joined);
    }

    @Test
    void smallGroupIsOnePayload() {
        java.util.List<SyncProtocol.BlockEntry> entries = java.util.List.of(
                new SyncProtocol.BlockEntry(5L, "minecraft:obsidian"), new SyncProtocol.BlockEntry(6L, "#lava"));
        assertEquals(java.util.List.of(entries), SyncProtocol.splitBlocks("xaero-waypoint:a:A:1:2:3:0:false:0:External", entries));
        assertTrue(SyncProtocol.splitBlocks("t", java.util.List.of()).isEmpty());
    }

    @Test
    void badArgsGiveNull() {
        assertNull(SyncProtocol.parseAddArgs(new String[] {"xaero_waypoint_add", "", "A", "1", "2", "3", "0", "false", "0"}));
        assertNull(SyncProtocol.parseAddArgs(new String[] {"xaero_waypoint_add", "n", "ABCD", "1", "2", "3", "0", "false", "0"}));
        assertNull(SyncProtocol.parseAddArgs(new String[] {"xaero_waypoint_add", "n", "A", "x", "2", "3", "0", "false", "0"}));
        assertNull(SyncProtocol.parseAddArgs(new String[] {"xaero_waypoint_add", "n", "A", "1", "2", "3", "0", "false", "12345"}));
        assertNull(SyncProtocol.parseAddArgs(new String[] {"xaero_waypoint_add", "n".repeat(33), "A", "1", "2", "3", "0", "false", "0"}));
    }

    // ── Trencher Verify waypoint area ────────────────────────────

    @Test
    void blockListLinesAreRecognised() {
        assertTrue(SyncProtocol.isBlockListMessage("asutan_carpet:xaero_waypoint blocks 1 " + b64("5 minecraft:obsidian")));
        assertTrue(SyncProtocol.isBlockListMessage("asutan_carpet:xaero_waypoint blocksEnd"));
        assertFalse(SyncProtocol.isBlockListMessage("asutan_carpet:xaero_waypoint add 1 " + b64(SHARE)));
        assertFalse(SyncProtocol.isBlockListMessage("asutan_carpet:xaero_waypoint blocksEnd 2"));
        assertEquals("xaeroWaypoint blockList", SyncProtocol.BLOCK_LIST_COMMAND);
    }

    @Test
    void splitLinesAreJoined() {
        SyncProtocol.BlockList list = new SyncProtocol.BlockList();
        assertTrue(list.add("asutan_carpet:xaero_waypoint blocks 3 " + b64("-7 #lava\n8 minecraft:obsidian\n")));
        assertTrue(list.add("asutan_carpet:xaero_waypoint blocks 3 " + b64("9 minecraft:obsidian\n")));
        assertFalse(list.done());
        assertTrue(list.add("asutan_carpet:xaero_waypoint blocks 4 " + b64("274877906944 minecraft:crying_obsidian\n")));
        assertTrue(list.add("asutan_carpet:xaero_waypoint blocksEnd"));
        assertTrue(list.done());
        assertEquals(java.util.List.of(
                new SyncProtocol.BlockEntry(-7L, "#lava"),
                new SyncProtocol.BlockEntry(8L, "minecraft:obsidian"),
                new SyncProtocol.BlockEntry(9L, "minecraft:obsidian"),
                new SyncProtocol.BlockEntry(274877906944L, "minecraft:crying_obsidian")), list.entries());
    }

    @Test
    void emptyListEndsWithNoBlocks() {
        SyncProtocol.BlockList list = new SyncProtocol.BlockList();
        assertTrue(list.add("asutan_carpet:xaero_waypoint blocksEnd"));
        assertTrue(list.done());
        assertTrue(list.entries().isEmpty());
    }

    @Test
    void malformedBlockLinesAreLeftOut() {
        SyncProtocol.BlockList list = new SyncProtocol.BlockList();
        assertFalse(list.add("asutan_carpet:xaero_waypoint blocks 1"));
        assertFalse(list.add("asutan_carpet:xaero_waypoint blocks 1 !!!notbase64"));
        assertFalse(list.add("asutan_carpet:xaero_waypoint blocks  " + b64("1 minecraft:stone")));
        assertFalse(list.add("asutan_carpet:xaero_waypoint blocks 1 " + b64("x minecraft:stone")));
        // One bad entry drops its whole line, the good one before it included.
        assertFalse(list.add("asutan_carpet:xaero_waypoint blocks 1 " + b64("2 minecraft:stone\n3")));
        assertFalse(list.add("asutan_carpet:xaero_waypoint add 1 " + b64(SHARE)));
        assertTrue(list.add("asutan_carpet:xaero_waypoint blocks 1 " + b64("4 minecraft:dirt")));
        assertFalse(list.done());
        assertTrue(list.add("asutan_carpet:xaero_waypoint blocksEnd"));
        assertEquals(java.util.List.of(new SyncProtocol.BlockEntry(4L, "minecraft:dirt")), list.entries());
    }
}
