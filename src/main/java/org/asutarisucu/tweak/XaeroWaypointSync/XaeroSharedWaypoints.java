package org.asutarisucu.tweak.XaeroWaypointSync;

import org.asutarisucu.AsutanTweaks;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Puts shared waypoints into Xaero's Minimap and finds them again. Its classes are
 * reached by reflection, so the mod builds and runs without Xaero's Minimap.
 *
 * Clicking [Add] on a shared waypoint makes Xaero's Minimap call
 * WaypointSharingHandler.onWaypointAdd, which opens the GuiAddWaypoint screen for
 * the player to confirm. That screen is not wanted here, so what onWaypointAdd and
 * the confirm button of GuiAddWaypoint do is done directly: new Waypoint(x, y, z,
 * name, initials, WaypointColor.fromIndex(color % WaypointColor.values().length),
 * WaypointPurpose.NORMAL, false, yIncluded) with setRotation and setYaw, the world
 * from the private WaypointSharingHandler.getReceivedDestinationWorld(destination,
 * MinimapWorldManager.getCurrentWorld()), WaypointSet.add on that world's
 * getCurrentWaypointSet(), then MinimapSession.getWorldManagerIO().saveWorld(world).
 * A destination of {@code Internal} is replaced first, as onWaypointReceived does,
 * with the private getSharedDestinationDetails(MinimapWorldManager.getWorldContainer(
 * MinimapWorldStateUpdater.getPotentialContainerPath())). The session comes from
 * BuiltInHudModules.MINIMAP.getCurrentSession() and the handler from
 * MinimapSession.getWaypointSession().getSharing(), as in
 * ClientEvents.handleClientSendChatEvent. onWaypointAdd gives up while
 * MinimapWorldState.getAutoWorldPath() is null, and so does this.
 *
 * Xaero's Minimap has no public source repository. The calls were read with javap
 * from the Modrinth jars xaerominimap-fabric-26.2-26.4.2.jar and
 * Xaeros_Minimap_25.0.0_Fabric_1.19.4.jar, in
 * xaero/hud/minimap/waypoint/WaypointSharingHandler.class,
 * xaero/common/events/ClientEvents.class, xaero/common/gui/GuiAddWaypoint.class,
 * xaero/common/gui/GuiWaypoints.class,
 * xaero/hud/minimap/BuiltInHudModules.class, xaero/hud/module/HudModule.class,
 * xaero/hud/minimap/module/MinimapSession.class,
 * xaero/hud/minimap/waypoint/WaypointSession.class,
 * xaero/hud/minimap/world/state/MinimapWorldState.class,
 * xaero/hud/minimap/world/state/MinimapWorldStateUpdater.class,
 * xaero/hud/minimap/world/MinimapWorldManager.class,
 * xaero/hud/minimap/world/MinimapWorld.class,
 * xaero/hud/minimap/world/MinimapDimensionHelper.class,
 * xaero/hud/minimap/world/container/MinimapWorldContainer.class,
 * xaero/hud/minimap/world/io/MinimapWorldManagerIO.class,
 * xaero/hud/minimap/waypoint/set/WaypointSet.class,
 * xaero/hud/minimap/waypoint/WaypointColor.class,
 * xaero/hud/minimap/waypoint/WaypointPurpose.class and
 * xaero/common/minimap/waypoints/Waypoint.class. The methods used here are the same
 * in both jars, and in xaerominimap-fabric-1.21.11-25.3.10.jar and
 * xaerominimap-fabric-26.1.2-26.1.4.jar. None of them take Minecraft types, so the
 * names are the same on every version.
 */
final class XaeroSharedWaypoints {

    /** A waypoint tied to a server record: the session and world it was found in. */
    record Binding(Object session, Object world, Object waypoint) {}

    /**
     * Where a waypoint shared now goes: the coordinate scale from the player's
     * dimension to the current waypoint world, a colour index, and the destination
     * part of the share text.
     */
    record ShareTarget(double scale, int color, String destination) {}

    /** What {@link #add} did: the waypoint it bound, and whether it had to make it. */
    record Added(Binding binding, boolean created) {}

    /** A shared waypoint read from its share text, and the world it goes to. */
    private record Destination(SyncProtocol.SharedWaypoint shared, Object world) {}

    enum State {
        /** The waypoint is still in one of its world's sets. */
        PRESENT,
        /**
         * The waypoint is in none of its world's sets, or is temporary. The Delete button of
         * GuiWaypoints only makes a waypoint temporary (it is then not saved), and takes it
         * out of its set only when pressed on one that is temporary already.
         */
        GONE,
        /** The session or world is no longer the one Xaero's Minimap uses, so nothing can be said. */
        STALE
    }

    private static final class Api {
        final Object minimapModule;
        final Method getCurrentSession, getWorldManager, getWorldState, getWorldStateUpdater,
                getWaypointSession, getWorldManagerIO, getSharing, getAutoWorldPath,
                getPotentialContainerPath, getCurrentWorld, getWorldContainer, getWorldContainerNullable,
                getSharedDestinationDetails, getReceivedDestinationWorld, getIterableWaypointSets,
                getCurrentWaypointSet, getContainer, getContainerPath, getWorlds, getWaypoints, setAdd,
                setRemove, getName, getX, getY, getZ, isTemporary, setRotation, setYaw, colorValues, colorFromIndex,
                colorGetRandom, saveWorld, getDimensionHelper, getDimCoordinateScale;
        final Constructor<?> newWaypoint;
        final Object normal;

        Api() throws ReflectiveOperationException {
            Class<?> modules = Class.forName("xaero.hud.minimap.BuiltInHudModules");
            Class<?> session = Class.forName("xaero.hud.minimap.module.MinimapSession");
            Class<?> waypointSession = Class.forName("xaero.hud.minimap.waypoint.WaypointSession");
            Class<?> sharing = Class.forName("xaero.hud.minimap.waypoint.WaypointSharingHandler");
            Class<?> worldState = Class.forName("xaero.hud.minimap.world.state.MinimapWorldState");
            Class<?> stateUpdater = Class.forName("xaero.hud.minimap.world.state.MinimapWorldStateUpdater");
            Class<?> manager = Class.forName("xaero.hud.minimap.world.MinimapWorldManager");
            Class<?> world = Class.forName("xaero.hud.minimap.world.MinimapWorld");
            Class<?> container = Class.forName("xaero.hud.minimap.world.container.MinimapWorldContainer");
            Class<?> path = Class.forName("xaero.hud.path.XaeroPath");
            Class<?> io = Class.forName("xaero.hud.minimap.world.io.MinimapWorldManagerIO");
            Class<?> set = Class.forName("xaero.hud.minimap.waypoint.set.WaypointSet");
            Class<?> waypoint = Class.forName("xaero.common.minimap.waypoints.Waypoint");
            Class<?> color = Class.forName("xaero.hud.minimap.waypoint.WaypointColor");
            Class<?> purpose = Class.forName("xaero.hud.minimap.waypoint.WaypointPurpose");

            minimapModule = modules.getField("MINIMAP").get(null);
            getCurrentSession = Class.forName("xaero.hud.module.HudModule").getMethod("getCurrentSession");
            getWorldManager = session.getMethod("getWorldManager");
            getWorldState = session.getMethod("getWorldState");
            getWorldStateUpdater = session.getMethod("getWorldStateUpdater");
            getWaypointSession = session.getMethod("getWaypointSession");
            getWorldManagerIO = session.getMethod("getWorldManagerIO");
            getSharing = waypointSession.getMethod("getSharing");
            getAutoWorldPath = worldState.getMethod("getAutoWorldPath");
            getPotentialContainerPath = stateUpdater.getMethod("getPotentialContainerPath");
            getCurrentWorld = manager.getMethod("getCurrentWorld");
            getWorldContainer = manager.getMethod("getWorldContainer", path);
            getWorldContainerNullable = manager.getMethod("getWorldContainerNullable", path);
            getSharedDestinationDetails = sharing.getDeclaredMethod("getSharedDestinationDetails", container);
            getSharedDestinationDetails.setAccessible(true);
            getReceivedDestinationWorld = sharing.getDeclaredMethod("getReceivedDestinationWorld", String.class, world);
            getReceivedDestinationWorld.setAccessible(true);
            getIterableWaypointSets = world.getMethod("getIterableWaypointSets");
            getCurrentWaypointSet = world.getMethod("getCurrentWaypointSet");
            getContainer = world.getMethod("getContainer");
            getContainerPath = container.getMethod("getPath");
            getWorlds = container.getMethod("getWorlds");
            getWaypoints = set.getMethod("getWaypoints");
            setAdd = set.getMethod("add", waypoint);
            setRemove = set.getMethod("remove", waypoint);
            getName = waypoint.getMethod("getName");
            getX = waypoint.getMethod("getX");
            getY = waypoint.getMethod("getY");
            getZ = waypoint.getMethod("getZ");
            isTemporary = waypoint.getMethod("isTemporary");
            setRotation = waypoint.getMethod("setRotation", boolean.class);
            setYaw = waypoint.getMethod("setYaw", int.class);
            colorValues = color.getMethod("values");
            colorFromIndex = color.getMethod("fromIndex", int.class);
            colorGetRandom = color.getMethod("getRandom");
            getDimensionHelper = session.getMethod("getDimensionHelper");
            getDimCoordinateScale = Class.forName("xaero.hud.minimap.world.MinimapDimensionHelper")
                    .getMethod("getDimCoordinateScale", world);
            saveWorld = io.getMethod("saveWorld", world);
            newWaypoint = waypoint.getConstructor(int.class, int.class, int.class, String.class, String.class,
                    color, purpose, boolean.class, boolean.class);
            normal = purpose.getField("NORMAL").get(null);
        }
    }

    private static Api api;
    /** Set once Xaero's Minimap is found missing or a call fails; the warning is logged then. */
    private static boolean unavailable;

    private XaeroSharedWaypoints() {}

    static boolean isUnavailable() {
        return unavailable;
    }

    /** The minimap session when a waypoint can be added now, else null. */
    static Object usableSession() {
        Api a = api();
        if (a == null) return null;
        try {
            Object session = a.getCurrentSession.invoke(a.minimapModule);
            if (session == null) return null;
            if (a.getAutoWorldPath.invoke(a.getWorldState.invoke(session)) == null) return null;
            if (a.getCurrentWorld.invoke(a.getWorldManager.invoke(session)) == null) return null;
            return session;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            fail(e);
            return null;
        }
    }

    /**
     * Binds the shared waypoint to a waypoint in its destination world: one already
     * there with the same name and x, y, z that is neither in {@code bound} nor temporary, else a new one
     * added to the world's current set. The world is not saved here.
     *
     * @return null when the text is malformed, Xaero's Minimap refuses the destination,
     *         or a call fails
     */
    static Added add(Object session, String text, Set<Object> bound) {
        Api a = api();
        if (a == null) return null;
        try {
            Destination destination = destination(a, session, text);
            if (destination == null) return null;
            SyncProtocol.SharedWaypoint shared = destination.shared();
            Object world = destination.world();

            for (Object set : (Iterable<?>) a.getIterableWaypointSets.invoke(world)) {
                for (Object w : (Iterable<?>) a.getWaypoints.invoke(set)) {
                    if (bound.contains(w) || (Boolean) a.isTemporary.invoke(w)) continue;
                    if (sameNameAndPosition(a, w, shared)) {
                        return new Added(new Binding(session, world, w), false);
                    }
                }
            }

            int colors = ((Object[]) a.colorValues.invoke(null)).length;
            Object color = a.colorFromIndex.invoke(null, shared.color() % colors);
            Object w = a.newWaypoint.newInstance(shared.x(), shared.y(), shared.z(), shared.name(),
                    shared.initials(), color, a.normal, false, shared.yIncluded());
            a.setRotation.invoke(w, shared.rotation());
            a.setYaw.invoke(w, shared.yaw());
            a.setAdd.invoke(a.getCurrentWaypointSet.invoke(world), w);
            return new Added(new Binding(session, world, w), true);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            fail(e);
            return null;
        }
    }

    /**
     * Takes every waypoint with the shared waypoint's name and x, y, z that is not in
     * {@code bound} out of its destination world, the world {@link #add} would put it in.
     * The world is not saved here.
     *
     * @return the world when a waypoint was taken out of it, so it needs saving, else null
     */
    static Object removeUnbound(Object session, String text, Set<Object> bound) {
        Api a = api();
        if (a == null) return null;
        try {
            Destination destination = destination(a, session, text);
            if (destination == null) return null;
            boolean removed = false;
            for (Object set : (Iterable<?>) a.getIterableWaypointSets.invoke(destination.world())) {
                List<Object> found = new ArrayList<>();
                for (Object w : (Iterable<?>) a.getWaypoints.invoke(set)) {
                    if (!bound.contains(w) && sameNameAndPosition(a, w, destination.shared())) found.add(w);
                }
                // Taken out after the loop: the set's waypoints are an ArrayList.
                for (Object w : found) a.setRemove.invoke(set, w);
                if (!found.isEmpty()) removed = true;
            }
            return removed ? destination.world() : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            fail(e);
            return null;
        }
    }

    /**
     * Reads the share text and finds the world it goes to, as onWaypointAdd does.
     *
     * @return null when the text is malformed or Xaero's Minimap refuses the destination
     */
    private static Destination destination(Api a, Object session, String text) throws ReflectiveOperationException {
        Object manager = a.getWorldManager.invoke(session);
        Object sharing = a.getSharing.invoke(a.getWaypointSession.invoke(session));
        String[] args = SyncProtocol.toAddArgs(text, () -> {
            try {
                Object path = a.getPotentialContainerPath.invoke(a.getWorldStateUpdater.invoke(session));
                return (String) a.getSharedDestinationDetails.invoke(sharing,
                        a.getWorldContainer.invoke(manager, path));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        SyncProtocol.SharedWaypoint shared = args == null ? null : SyncProtocol.parseAddArgs(args);
        if (shared == null) {
            AsutanTweaks.LOGGER.info("[XaeroWaypointSync] Ignoring a malformed shared waypoint: {}", text);
            return null;
        }
        Object world = a.getCurrentWorld.invoke(manager);
        if (shared.destination() != null) {
            // Logs why itself when it returns null.
            world = a.getReceivedDestinationWorld.invoke(sharing, shared.destination(), world);
            if (world == null) return null;
        }
        return new Destination(shared, world);
    }

    private static boolean sameNameAndPosition(Api a, Object waypoint, SyncProtocol.SharedWaypoint shared)
            throws ReflectiveOperationException {
        return shared.name().equals(a.getName.invoke(waypoint))
                && (Integer) a.getX.invoke(waypoint) == shared.x()
                && (Integer) a.getY.invoke(waypoint) == shared.y()
                && (Integer) a.getZ.invoke(waypoint) == shared.z();
    }

    /**
     * The values a waypoint made now in the current waypoint world would be shared
     * with. The scale and colour are chosen as Trencher Verify's own waypoints
     * choose them (MinimapDimensionHelper.getDimCoordinateScale and
     * WaypointColor.getRandom), and the destination is what onShareConfirmationResult
     * puts in the share text: getSharedDestinationDetails(world.getContainer()).
     *
     * @param dimScale coordinate scale of the player's dimension
     * @return null when a call fails
     */
    static ShareTarget shareTarget(Object session, double dimScale) {
        Api a = api();
        if (a == null) return null;
        try {
            Object world = a.getCurrentWorld.invoke(a.getWorldManager.invoke(session));
            double worldScale = (Double) a.getDimCoordinateScale.invoke(a.getDimensionHelper.invoke(session), world);
            int color = ((Enum<?>) a.colorGetRandom.invoke(null)).ordinal();
            Object sharing = a.getSharing.invoke(a.getWaypointSession.invoke(session));
            String destination = (String) a.getSharedDestinationDetails.invoke(sharing, a.getContainer.invoke(world));
            return new ShareTarget(dimScale / worldScale, color, destination);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            fail(e);
            return null;
        }
    }

    /**
     * Takes the waypoint out of whichever set of its world holds it.
     *
     * @return whether it was found, so its world needs saving
     */
    static boolean remove(Binding binding) {
        Api a = api();
        if (a == null) return false;
        try {
            for (Object set : (Iterable<?>) a.getIterableWaypointSets.invoke(binding.world())) {
                for (Object w : (Iterable<?>) a.getWaypoints.invoke(set)) {
                    if (w == binding.waypoint()) {
                        a.setRemove.invoke(set, w);
                        return true;
                    }
                }
            }
            return false;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            fail(e);
            return false;
        }
    }

    static void save(Object session, Object world) {
        Api a = api();
        if (a == null) return;
        try {
            a.saveWorld.invoke(a.getWorldManagerIO.invoke(session), world);
        } catch (InvocationTargetException e) {
            // saveWorld throws IOException.
            AsutanTweaks.LOGGER.warn("[XaeroWaypointSync] Could not save Xaero's Minimap waypoints", e.getCause());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            fail(e);
        }
    }

    /**
     * Whether the bound waypoint is still in a set of its world. The world counts only
     * while it is the one {@code session} keeps at its container's path, so a world
     * Xaero's Minimap read again, with new waypoint objects, gives STALE, not GONE.
     */
    static State stateOf(Binding binding, Object session) {
        Api a = api();
        if (a == null) return State.STALE;
        if (binding.session() != session) return State.STALE;
        try {
            Object container = a.getContainer.invoke(binding.world());
            Object path = a.getContainerPath.invoke(container);
            if (a.getWorldContainerNullable.invoke(a.getWorldManager.invoke(session), path) != container) {
                return State.STALE;
            }
            boolean inContainer = false;
            for (Object w : (Iterable<?>) a.getWorlds.invoke(container)) {
                if (w == binding.world()) inContainer = true;
            }
            if (!inContainer) return State.STALE;
            for (Object set : (Iterable<?>) a.getIterableWaypointSets.invoke(binding.world())) {
                for (Object w : (Iterable<?>) a.getWaypoints.invoke(set)) {
                    if (w == binding.waypoint()) {
                        return (Boolean) a.isTemporary.invoke(w) ? State.GONE : State.PRESENT;
                    }
                }
            }
            return State.GONE;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            fail(e);
            return State.STALE;
        }
    }

    private static Api api() {
        if (unavailable) return null;
        if (api == null) {
            try {
                api = new Api();
            } catch (ClassNotFoundException e) {
                unavailable = true;
                AsutanTweaks.LOGGER.warn("[XaeroWaypointSync] Xaero's Minimap is not installed");
                return null;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                fail(e);
                return null;
            }
        }
        return api;
    }

    private static void fail(Throwable e) {
        if (unavailable) return;
        unavailable = true;
        AsutanTweaks.LOGGER.warn("[XaeroWaypointSync] Could not use Xaero's Minimap", e);
    }
}
