package com.okta.developer.mfg.service.importer.csv;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CsvTableTest {

    @TempDir
    Path dir;

    private CsvTable read(String content) throws Exception {
        Path file = dir.resolve("sample.csv");
        Files.writeString(file, content, StandardCharsets.UTF_8);
        return CsvTable.read(file);
    }

    @Test
    void keeps_commas_inside_quotes() throws Exception {
        CsvTable table = read("key,text\nseed-a,\"25% off, all day\"\n");
        assertThat(table.rows().getFirst().get("text")).isEqualTo("25% off, all day");
    }

    @Test
    void unescapes_doubled_quotes() throws Exception {
        CsvTable table = read("key,text\nseed-a,\"he said \"\"no\"\" twice\"\n");
        assertThat(table.rows().getFirst().get("text")).isEqualTo("he said \"no\" twice");
    }

    @Test
    void keeps_arabic_text_intact() throws Exception {
        CsvTable table = read("key,address_ar\nseed-a,\"شارع التحلية، الرياض\"\n");
        assertThat(table.rows().getFirst().get("address_ar")).isEqualTo("شارع التحلية، الرياض");
    }

    @Test
    void returns_empty_string_for_empty_cells_and_absent_columns() throws Exception {
        CsvTable table = read("a,b\n,,\n");
        CsvRow row = table.rows().getFirst();
        assertThat(row.get("a")).isEmpty();
        assertThat(row.get("missing")).isEmpty();
    }

    @Test
    void keeps_pipe_lists_unsplit() throws Exception {
        CsvTable table = read("key,card_keys\nseed-a,sab-cashback-visa|sab-noon-visa\n");
        assertThat(table.rows().getFirst().get("card_keys")).isEqualTo("sab-cashback-visa|sab-noon-visa");
    }

    @Test
    void numbers_rows_from_one_and_strips_a_bom() throws Exception {
        CsvTable table = read("\uFEFFkey,text\nseed-a,first\nseed-b,second\n");
        assertThat(table.headers()).containsExactly("key", "text");
        assertThat(table.rows()).extracting(CsvRow::rowNumber).containsExactly(1, 2);
    }
}
