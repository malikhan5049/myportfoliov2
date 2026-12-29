package com.okta.developer.mfg.service.matching;

import com.okta.developer.mfg.repository.GeoBox;
import com.okta.developer.mfg.repository.GridCoordinate;
import java.util.ArrayList;
import java.util.List;

/**
 * 0.05 degree grid cells used as the Overpass cache key. A cell is identified by the floored longitude
 * ({@code gridX}) and floored latitude ({@code gridY}) indices; every cell intersecting a bounding box is covered so
 * a cached lookup can require all of them to be fresh before serving without a provider request.
 */
public final class NearbyGrid {

    public static final double CELL_DEGREES = 0.05;

    private NearbyGrid() {}

    public record GridCell(int gridX, int gridY) implements GridCoordinate {}

    public static GridCell cellFor(double latitude, double longitude) {
        return new GridCell((int) Math.floor(longitude / CELL_DEGREES), (int) Math.floor(latitude / CELL_DEGREES));
    }

    public static List<GridCell> cellsFor(GeoBox box) {
        GridCell min = cellFor(box.minLat(), box.minLon());
        GridCell max = cellFor(box.maxLat(), box.maxLon());
        List<GridCell> cells = new ArrayList<>();
        for (int x = min.gridX(); x <= max.gridX(); x++) {
            for (int y = min.gridY(); y <= max.gridY(); y++) {
                cells.add(new GridCell(x, y));
            }
        }
        return cells;
    }
}
