package io.github.swishhyy.communicationscraft.compat.xaero;

import java.util.List;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.client.MapMarkers;
import io.github.swishhyy.communicationscraft.network.MapView.Blip;
import io.github.swishhyy.communicationscraft.network.MapView.Kind;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.resources.ResourceLocation;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.minimap.waypoint.WaypointColor;

/** Only loaded when Xaero's Minimap is installed. Uses waypoints that are never saved to the player's list. */
public final class XaeroCompat {
    private static final ResourceLocation KEY = CommunicationsCraft.id("towers");
    private static final int WAYPOINT_Y = 64;

    private XaeroCompat() {}

    public static void register() {
        MapMarkers.listen(XaeroCompat::show);
        CommunicationsCraft.LOGGER.info("Xaero's Minimap found, towers are shown as waypoints");
    }

    private static void show(List<Blip> markers) {
        MinimapSession session = BuiltInHudModules.MINIMAP.getCurrentSession();
        if (session == null) return;
        Int2ObjectMap<Waypoint> waypoints = session.getWorldManager().getCustomWaypoints(KEY);
        waypoints.clear();
        for (Blip blip : markers) {
            String label = MapMarkers.label(blip);
            Waypoint waypoint = new Waypoint(blip.x(), WAYPOINT_Y, blip.z(), label, label.substring(0, 1), color(blip.kind()));
            waypoint.setYIncluded(false);
            waypoints.put(waypoints.size(), waypoint);
        }
    }

    private static WaypointColor color(Kind kind) {
        return switch (kind) {
            case TOWER -> WaypointColor.GOLD;
            case PLAYER -> WaypointColor.BLUE;
            case MONSTER -> WaypointColor.RED;
            default -> WaypointColor.GREEN;
        };
    }
}
