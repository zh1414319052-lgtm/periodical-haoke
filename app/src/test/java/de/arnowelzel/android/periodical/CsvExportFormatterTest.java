package de.arnowelzel.android.periodical;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for RFC-4180 CSV export formatter including BBT and cervical mucus columns.
 */
public class CsvExportFormatterTest {

    @Test
    public void formatsBomHeaderBbtMucusEscapedNotesAndBinarySymptomColumns() {
        int[] symptomIds = new int[]{1, 17, 101};
        String[] headers = new String[]{"Intercourse", "Headache, severe", "Ibuprofen"};

        CsvExportFormatter.ExportRow row = new CsvExportFormatter.ExportRow(
                "2026-12-01",
                1,
                "period has started",
                1,
                3,
                36.65,
                "Egg-white",
                "Line 1\nLine \"2\", cramps",
                Arrays.asList(17, 101)
        );

        String csv = CsvExportFormatter.format(Collections.singletonList(row), symptomIds, headers);
        assertTrue(csv.startsWith(CsvExportFormatter.UTF8_BOM));
        String[] lines = csv.substring(1).split("\r\n");
        assertEquals(2, lines.length);
        assertEquals("date,type,type_label,day_of_cycle,intensity,bbt_c,cervical_mucus,notes,Intercourse,\"Headache, severe\",Ibuprofen", lines[0]);
        assertEquals("2026-12-01,1,period has started,1,3,36.65,Egg-white,\"Line 1 Line \"\"2\"\", cramps\",0,1,1", lines[1]);
    }
}
