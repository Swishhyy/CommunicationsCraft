package io.github.swishhyy.communicationscraft.compat.journeymap;

import java.util.ArrayList;
import java.util.List;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.client.MapMarkers;
import io.github.swishhyy.communicationscraft.network.MapView.Blip;
import io.github.swishhyy.communicationscraft.network.MapView.Kind;
import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.IClientPlugin;
import journeymap.api.v2.client.display.MarkerOverlay;
import journeymap.api.v2.client.display.PolygonOverlay;
import journeymap.api.v2.client.model.MapImage;
import journeymap.api.v2.client.model.MapPolygon;
import journeymap.api.v2.client.model.ShapeProperties;
import journeymap.api.v2.common.JourneyMapPlugin;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/** Loaded by JourneyMap, so nothing else in the mod may refer to this class. */
@JourneyMapPlugin(apiVersion = IClientAPI.API_VERSION)
public final class JourneyMapCompat implements IClientPlugin {
    private static final ResourceLocation ICON = CommunicationsCraft.id("textures/gui/map_marker.png");
    private static final int CORNERS = 48;

    @Override
    public String getModId() {
        return CommunicationsCraft.ID;
    }

    @Override
    public void initialize(IClientAPI api) {
        MapMarkers.listen(markers -> show(api, markers));
        CommunicationsCraft.LOGGER.info("JourneyMap found, towers are shown on the map");
    }

    private static void show(IClientAPI api, List<Blip> markers) {
        api.removeAll(CommunicationsCraft.ID);
        ResourceKey<Level> dimension = Minecraft.getInstance().level.dimension();
        try {
            for (Blip blip : markers) {
                if (blip.radius() > 0) api.show(coverage(blip, dimension));
                MapImage icon = new MapImage(ICON, 16, 16).setColor(MapMarkers.color(blip)).centerAnchors();
                if (blip.kind() != Kind.TOWER) icon.setDisplayWidth(8).setDisplayHeight(8).centerAnchors();
                MarkerOverlay marker = new MarkerOverlay(CommunicationsCraft.ID, new BlockPos(blip.x(), 64, blip.z()), icon);
                marker.setDimension(dimension).setTitle(MapMarkers.label(blip));
                api.show(marker);
            }
        } catch (Exception e) {
            CommunicationsCraft.LOGGER.warn("JourneyMap did not accept a marker", e);
        }
    }

    private static PolygonOverlay coverage(Blip blip, ResourceKey<Level> dimension) {
        List<BlockPos> circle = new ArrayList<>();
        for (int i = 0; i < CORNERS; i++) {
            double angle = 2 * Math.PI * i / CORNERS;
            circle.add(new BlockPos((int) (blip.x() + blip.radius() * Math.cos(angle)), 64,
                    (int) (blip.z() + blip.radius() * Math.sin(angle))));
        }
        ShapeProperties shape = new ShapeProperties().setStrokeColor(MapMarkers.color(blip)).setStrokeWidth(2)
                .setStrokeOpacity(0.8F).setFillColor(MapMarkers.color(blip)).setFillOpacity(0.08F);
        return new PolygonOverlay(CommunicationsCraft.ID, dimension, shape, new MapPolygon(circle));
    }
}
