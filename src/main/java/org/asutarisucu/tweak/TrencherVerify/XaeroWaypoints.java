package org.asutarisucu.tweak.TrencherVerify;

import org.asutarisucu.AsutanTweaks;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Adds temporary waypoints to Xaero's Minimap. Its classes are reached by
 * reflection, so the mod builds and runs without Xaero's Minimap.
 *
 * Does what Xaero's own temporary waypoint key does
 * (TemporaryWaypointHandler.createTemporaryWaypoint), with a name of its own:
 * BuiltInHudModules.MINIMAP.getCurrentSession(), the HudMod.INSTANCE settings'
 * waypointsGUI(session) check, getWorldManager().getCurrentWorld(), the
 * coordinate scale between the player's dimension and that waypoint world,
 * then new Waypoint(x, y, z, name, initials, color, WaypointPurpose.NORMAL,
 * temporary, yIncluded) added to getCurrentWaypointSet().
 *
 * A group of blocks next to a waypoint made here earlier does not get one of
 * its own: the card is added to that waypoint's name with Waypoint.setName.
 * Adding a card again counts it anew, and a waypoint left with no blocks is
 * taken out with WaypointSet.remove. A block removed from the world is taken
 * off its waypoint the same way, through {@link #blockGone}.
 *
 * Xaero's Minimap has no public source repository. The calls were read with
 * javap from the Modrinth jars xaerominimap-fabric-1.21.1-26.6.0.jar and
 * Xaeros_Minimap_25.2.10_Fabric_1.19.4.jar, in
 * xaero/hud/minimap/waypoint/TemporaryWaypointHandler.class,
 * xaero/hud/minimap/controls/key/function/TemporaryWaypointFunction.class,
 * xaero/hud/minimap/BuiltInHudModules.class, xaero/hud/module/HudModule.class,
 * xaero/hud/minimap/module/MinimapSession.class, xaero/common/HudMod.class,
 * xaero/common/settings/ModSettings.class,
 * xaero/hud/minimap/world/MinimapWorldManager.class,
 * xaero/hud/minimap/world/MinimapWorld.class,
 * xaero/hud/minimap/world/MinimapDimensionHelper.class,
 * xaero/hud/minimap/waypoint/set/WaypointSet.class,
 * xaero/hud/minimap/waypoint/WaypointColor.class,
 * xaero/hud/minimap/waypoint/WaypointPurpose.class and
 * xaero/common/minimap/waypoints/Waypoint.class. Both jars have the same calls.
 * None of them take Minecraft types, so the names are the same on every version.
 */
final class XaeroWaypoints {

    /**
     * Blocks that share one waypoint as packed positions, with the cubes they lie
     * in and those cubes plus the cubes around them, as packed cube coordinates.
     */
    record Group(int x, int y, int z, Set<Long> blocks, Set<Long> cells, Set<Long> near) {}

    /**
     * A waypoint made here: the waypoint set it is in, the name last given to it,
     * and for each card on it the block count, the list of found positions the
     * card came from, its blocks, the cubes they lie in and those cubes with the
     * ones around them.
     */
    private static final class Made {
        final Object waypoint, set;
        String name = "";
        final Map<String, Integer> cards = new LinkedHashMap<>();
        final Map<String, Object> sources = new HashMap<>();
        final Map<String, Set<Long>> blocks = new HashMap<>(), cells = new HashMap<>(), near = new HashMap<>();

        Made(Object waypoint, Object set) {
            this.waypoint = waypoint;
            this.set = set;
        }

        /** 2 when the group shares a cube with this waypoint's blocks, 1 when it is next to them, else 0. */
        int closeness(Group g) {
            int best = 0;
            for (Long c : g.cells()) {
                for (Set<Long> s : cells.values()) {
                    if (s.contains(c)) return 2;
                }
                for (Set<Long> s : near.values()) {
                    if (s.contains(c)) best = 1;
                }
            }
            return best;
        }

        void put(String card, Object source, Group g) {
            sources.put(card, source);
            Set<Long> b = blocks.computeIfAbsent(card, k -> new HashSet<>());
            b.addAll(g.blocks());
            cells.computeIfAbsent(card, k -> new HashSet<>()).addAll(g.cells());
            near.computeIfAbsent(card, k -> new HashSet<>()).addAll(g.near());
            cards.put(card, b.size());
        }

        /** Sets the card's count to 0, keeping its place in the name, and forgets its cubes. */
        void reset(String card) {
            cards.put(card, 0);
            sources.remove(card);
            blocks.remove(card);
            cells.remove(card);
            near.remove(card);
        }
    }

    private static final List<Made> made = new ArrayList<>();
    /** WaypointSet.remove and Waypoint.setName, kept from the last {@link #add} for {@link #blockGone}. */
    private static Method removeMethod, setNameMethod;

    private XaeroWaypoints() {}

    /**
     * @param source   the list of found positions the groups came from, matched in {@link #blockGone}
     * @param dimScale coordinate scale of the player's dimension
     */
    static TrencherVerifier.WaypointResult add(List<Group> groups, Object source, String name, double dimScale) {
        Class<?> modules;
        try {
            modules = Class.forName("xaero.hud.minimap.BuiltInHudModules");
        } catch (ClassNotFoundException e) {
            return TrencherVerifier.WAYPOINTS_MISSING;
        }
        try {
            Class<?> sessionClass = Class.forName("xaero.hud.minimap.module.MinimapSession");
            Class<?> worldClass = Class.forName("xaero.hud.minimap.world.MinimapWorld");
            Class<?> hudMod = Class.forName("xaero.common.HudMod");
            Class<?> colorClass = Class.forName("xaero.hud.minimap.waypoint.WaypointColor");
            Class<?> purposeClass = Class.forName("xaero.hud.minimap.waypoint.WaypointPurpose");
            Class<?> waypointClass = Class.forName("xaero.common.minimap.waypoints.Waypoint");
            Class<?> setClass = Class.forName("xaero.hud.minimap.waypoint.set.WaypointSet");

            Object session = Class.forName("xaero.hud.module.HudModule").getMethod("getCurrentSession")
                    .invoke(modules.getField("MINIMAP").get(null));
            if (session == null) return TrencherVerifier.WAYPOINTS_UNAVAILABLE;
            Object settings = hudMod.getMethod("getSettings").invoke(hudMod.getField("INSTANCE").get(null));
            boolean allowed = (Boolean) Class.forName("xaero.common.settings.ModSettings")
                    .getMethod("waypointsGUI", sessionClass).invoke(settings, session);
            if (!allowed) return TrencherVerifier.WAYPOINTS_UNAVAILABLE;
            Object world = Class.forName("xaero.hud.minimap.world.MinimapWorldManager").getMethod("getCurrentWorld")
                    .invoke(sessionClass.getMethod("getWorldManager").invoke(session));
            if (world == null) return TrencherVerifier.WAYPOINTS_UNAVAILABLE;
            double worldScale = (Double) Class.forName("xaero.hud.minimap.world.MinimapDimensionHelper")
                    .getMethod("getDimCoordinateScale", worldClass)
                    .invoke(sessionClass.getMethod("getDimensionHelper").invoke(session), world);
            Object set = worldClass.getMethod("getCurrentWaypointSet").invoke(world);
            Method add = setClass.getMethod("add", waypointClass);
            Method remove = setClass.getMethod("remove", waypointClass);
            Method getWaypoints = setClass.getMethod("getWaypoints");
            Method setName = waypointClass.getMethod("setName", String.class);
            removeMethod = remove;
            setNameMethod = setName;
            Constructor<?> waypoint = waypointClass.getConstructor(int.class, int.class, int.class, String.class,
                    String.class, colorClass, purposeClass, boolean.class, boolean.class);

            // Forget waypoints that were deleted in Xaero's Minimap.
            Map<Object, Set<Object>> inSets = new IdentityHashMap<>();
            for (Made m : made) {
                if (inSets.containsKey(m.set)) continue;
                Set<Object> ws = Collections.newSetFromMap(new IdentityHashMap<>());
                for (Object w : (Iterable<?>) getWaypoints.invoke(m.set)) ws.add(w);
                inSets.put(m.set, ws);
            }
            made.removeIf(m -> !inSets.get(m.set).contains(m.waypoint));
            List<Made> here = new ArrayList<>();
            for (Made m : made) {
                if (m.set == set) here.add(m);
            }

            // Groups go to the waypoint whose blocks share a cube with them, else one
            // next to them, preferring one that had the card. The cubes the card had
            // count for that choice, then the card is counted from scratch.
            Set<Made> hadCard = Collections.newSetFromMap(new IdentityHashMap<>());
            for (Made m : here) {
                if (m.cards.containsKey(name)) hadCard.add(m);
            }
            Map<Group, Made> picks = new IdentityHashMap<>();
            List<Group> fresh = new ArrayList<>();
            for (Group g : groups) {
                Made pick = null;
                int pickScore = 0;
                for (Made m : here) {
                    int closeness = m.closeness(g);
                    int score = closeness * 2 + (hadCard.contains(m) ? 1 : 0);
                    if (closeness > 0 && score > pickScore) {
                        pick = m;
                        pickScore = score;
                    }
                }
                if (pick == null) fresh.add(g);
                else picks.put(g, pick);
            }
            for (Made m : hadCard) m.reset(name);
            for (Map.Entry<Group, Made> e : picks.entrySet()) e.getValue().put(name, source, e.getKey());
            for (Made m : hadCard) {
                if (m.cards.get(name) == 0) m.cards.remove(name);
            }

            int renamed = 0, removed = 0;
            for (Made m : here) {
                if (m.cards.isEmpty()) {
                    // No blocks of any card are left on it.
                    remove.invoke(set, m.waypoint);
                    made.remove(m);
                    removed++;
                    continue;
                }
                String newName = nameOf(m.cards);
                if (!newName.equals(m.name)) {
                    setName.invoke(m.waypoint, newName);
                    m.name = newName;
                    renamed++;
                }
            }

            if (!fresh.isEmpty()) {
                Object color = colorClass.getMethod("getRandom").invoke(null);
                Object normal = purposeClass.getField("NORMAL").get(null);
                double scale = dimScale / worldScale;
                String initials = name.isEmpty() ? "T" : name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase();
                for (Group g : fresh) {
                    Made m = new Made(waypoint.newInstance((int) Math.floor(g.x() * scale), g.y(),
                            (int) Math.floor(g.z() * scale), "", initials, color, normal, true, true), set);
                    m.put(name, source, g);
                    m.name = nameOf(m.cards);
                    setName.invoke(m.waypoint, m.name);
                    add.invoke(set, m.waypoint);
                    made.add(m);
                }
            }
            return new TrencherVerifier.WaypointResult(fresh.size(), renamed, removed);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            AsutanTweaks.LOGGER.warn("Could not add Xaero's Minimap waypoints", e);
            return TrencherVerifier.WAYPOINTS_UNAVAILABLE;
        }
    }

    /**
     * Takes a block that is no longer in the world off the cards that came from
     * {@code source}. A card left with no blocks is dropped from the name, and a
     * waypoint left with no cards is taken out.
     */
    /** Whether a waypoint made here still has blocks from {@code source}. */
    static boolean watches(Object source) {
        for (Made m : made) {
            for (Object s : m.sources.values()) {
                if (s == source) return true;
            }
        }
        return false;
    }

    static void blockGone(Object source, long pos) {
        if (made.isEmpty() || removeMethod == null) return;
        try {
            for (int i = made.size() - 1; i >= 0; i--) {
                Made m = made.get(i);
                boolean changed = false;
                for (Map.Entry<String, Object> e : new ArrayList<>(m.sources.entrySet())) {
                    String card = e.getKey();
                    if (e.getValue() != source || !m.blocks.get(card).remove(pos)) continue;
                    changed = true;
                    int left = m.blocks.get(card).size();
                    if (left == 0) {
                        m.cards.remove(card);
                        m.sources.remove(card);
                        m.blocks.remove(card);
                        m.cells.remove(card);
                        m.near.remove(card);
                    } else {
                        m.cards.put(card, left);
                    }
                }
                if (!changed) continue;
                if (m.cards.isEmpty()) {
                    removeMethod.invoke(m.set, m.waypoint);
                    made.remove(i);
                    continue;
                }
                String newName = nameOf(m.cards);
                if (!newName.equals(m.name)) {
                    setNameMethod.invoke(m.waypoint, newName);
                    m.name = newName;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            AsutanTweaks.LOGGER.warn("Could not update Xaero's Minimap waypoints", e);
        }
    }

    /** "Obsidian (3) / Grass Block (2)" */
    private static String nameOf(Map<String, Integer> cards) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : cards.entrySet()) {
            if (sb.length() > 0) sb.append(" / ");
            sb.append(e.getKey()).append(" (").append(e.getValue()).append(')');
        }
        return sb.toString();
    }
}
