package com.okta.developer.mfg.service.matching;

import static org.assertj.core.api.Assertions.assertThat;

import com.okta.developer.mfg.repository.GeoBox;
import java.util.List;
import org.junit.jupiter.api.Test;

class NearbyGridTest {

    @Test
    void cell_degrees_is_0_05() {
        assertThat(NearbyGrid.CELL_DEGREES).isEqualTo(0.05);
    }

    @Test
    void cell_for_riyadh_is_x933_y494() {
        NearbyGrid.GridCell cell = NearbyGrid.cellFor(24.7136, 46.6753);

        assertThat(cell.gridX()).isEqualTo(933);
        assertThat(cell.gridY()).isEqualTo(494);
        assertThat(cell).isEqualTo(new NearbyGrid.GridCell(933, 494));
    }

    @Test
    void cells_for_box_covers_every_intersected_cell() {
        GeoBox tiny = new GeoBox(24.710, 24.714, 46.670, 46.674);

        assertThat(NearbyGrid.cellsFor(tiny)).containsExactly(new NearbyGrid.GridCell(933, 494));

        GeoBox box = new GeoBox(24.71, 24.78, 46.66, 46.74);
        List<NearbyGrid.GridCell> cells = NearbyGrid.cellsFor(box);

        assertThat(cells).containsExactlyInAnyOrder(
            new NearbyGrid.GridCell(933, 494),
            new NearbyGrid.GridCell(933, 495),
            new NearbyGrid.GridCell(934, 494),
            new NearbyGrid.GridCell(934, 495)
        );
    }
}
