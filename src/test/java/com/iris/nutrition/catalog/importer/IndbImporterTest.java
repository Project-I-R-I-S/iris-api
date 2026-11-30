package com.iris.nutrition.catalog.importer;

import com.iris.nutrition.catalog.model.Food;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IndbImporterTest {

    /** Writes a tiny .xlsx (shared strings + one sheet) like INDB.xlsx. */
    static Path xlsx(Path dir, String sheetXml, String sharedXml) throws IOException {
        Path file = dir.resolve("t.xlsx");
        try (OutputStream out = Files.newOutputStream(file); ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("xl/sharedStrings.xml"));
            zip.write(sharedXml.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
            zip.write(sheetXml.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        return file;
    }

    private static final String SHARED = """
            <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <si><t>food_code</t></si><si><t>food_name</t></si><si><t>energy_kcal</t></si>
              <si><t>protein_g</t></si><si><t>servings_unit</t></si><si><t>unit_serving_energy_kcal</t></si>
              <si><t>ASC010</t></si><si><t>Dal tadka (Arhar dal)</t></si><si><t>katori</t></si>
            </sst>""";

    private static final String SHEET = """
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>
              <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c><c r="C1" t="s"><v>2</v></c>
                <c r="D1" t="s"><v>3</v></c><c r="E1" t="s"><v>4</v></c><c r="F1" t="s"><v>5</v></c></row>
              <row r="2"><c r="A2" t="s"><v>6</v></c><c r="B2" t="s"><v>7</v></c><c r="C2"><v>120.456</v></c>
                <c r="D2"><v>6.2</v></c><c r="E2" t="s"><v>8</v></c><c r="F2"><v>180.684</v></c></row>
            </sheetData></worksheet>""";

    @Test
    void readsHeaderKeyedRows(@TempDir Path dir) throws IOException {
        List<Map<String, String>> rows = XlsxReader.readFirstSheet(xlsx(dir, SHEET, SHARED));

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0)).containsEntry("food_code", "ASC010").containsEntry("energy_kcal", "120.456");
    }

    @Test
    void mapsRowAndDerivesServingWeight(@TempDir Path dir) throws IOException {
        Map<String, String> row = XlsxReader.readFirstSheet(xlsx(dir, SHEET, SHARED)).get(0);

        Food food = IndbImporter.toFood(row).orElseThrow();

        assertThat(food.getSourceCode()).isEqualTo("ASC010");
        assertThat(food.getBasisAmount()).isEqualByComparingTo("100");
        assertThat(food.getCalories()).isEqualByComparingTo("120.46");
        assertThat(food.getServingLabel()).isEqualTo("katori");
        assertThat(food.getServingAmount()).isEqualByComparingTo("150"); // 180.684 / 120.456 x 100
    }

    @Test
    void rejectsDoctypesSoXxeIsImpossible(@TempDir Path dir) throws IOException {
        String evil = "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]>"
                + "<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><si><t>&e;</t></si></sst>";

        assertThatThrownBy(() -> XlsxReader.readFirstSheet(xlsx(dir, SHEET, evil))).isInstanceOf(IOException.class);
    }

    @Test
    void columnLettersMapToIndexes() {
        assertThat(XlsxReader.columnIndex("A1")).isEqualTo(0);
        assertThat(XlsxReader.columnIndex("Z9")).isEqualTo(25);
        assertThat(XlsxReader.columnIndex("AA10")).isEqualTo(26);
    }
}
