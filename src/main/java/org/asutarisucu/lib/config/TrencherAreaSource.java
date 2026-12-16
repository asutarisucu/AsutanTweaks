package org.asutarisucu.lib.config;

/** Where the Trencher Verify area comes from. */
public enum TrencherAreaSource {
    /** The selected sub-region box of Litematica's current area selection. */
    LITEMATICA,
    /** The two corners typed into Trencher Pos 1 / Pos 2. */
    MANUAL,
    /** The blocks of the waypoints shared on the server, from AsutanCarpet's xaeroWaypointSyncBlocks. */
    WAYPOINT
}
