package tw.teamradar;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.WaypointPurpose;
import xaero.hud.minimap.waypoint.set.WaypointSet;
import java.util.HashMap;
import java.util.Map;
/** Runs exclusively on the Minecraft client thread. Only owns its own waypoint objects. */
public final class XaeroBridge {
    private WaypointSet current;
    private final Map<String, Waypoint> owned = new HashMap<>();
    public boolean sync(Map<String, Wire.Target> targets, net.minecraft.registry.RegistryKey<net.minecraft.world.World> dimension) {
        var session = BuiltInHudModules.MINIMAP.getCurrentSession();
        var world = session == null ? null : session.getWorldManager().getCurrentWorld();
        WaypointSet next = world == null || !dimension.equals(world.getDimId()) ? null : world.getCurrentWaypointSet();
        if (next != current) { clear(); current = next; }
        if (current == null) return false;
        owned.entrySet().removeIf(e -> { if (targets.containsKey(e.getKey())) return false; current.remove(e.getValue()); return true; });
        for (var e : targets.entrySet()) {
            Wire.Target t = e.getValue();
            Waypoint w = owned.get(e.getKey());
            String name = "[MQTT] " + t.name() + " " + Math.round(t.hp()) + "hp";
            if (w == null) {
                w = new Waypoint((int)Math.floor(t.x()), (int)Math.floor(t.y()), (int)Math.floor(t.z()), name, "!", WaypointColor.fromIndex(12), WaypointPurpose.NORMAL);
                w.setTemporary(true); w.setYIncluded(true);
                current.add(w); owned.put(e.getKey(), w);
            }
            w.setX((int)Math.floor(t.x())); w.setY((int)Math.floor(t.y())); w.setZ((int)Math.floor(t.z())); w.setName(name);
        }
        return true;
    }
    public void clear() {
        if (current != null) for (Waypoint w : owned.values()) current.remove(w);
        owned.clear(); current = null;
    }
}
