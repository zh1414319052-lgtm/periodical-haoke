/*
 * Pure CSV formatter for Periodical calendar data export (Issue #116)
 * Copyright (C) 2026 Haoke Community Optimization (based on Periodical by Arno Welzel)
 *
 * This code is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package de.arnowelzel.android.periodical;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * Formats Periodical day entries (including BBT, cervical mucus, notes, built-in and custom symptoms)
 * into RFC-4180 CSV with UTF-8 BOM support.
 */
public final class CsvExportFormatter {
    public static final String UTF8_BOM = "\uFEFF";

    public static final class ExportRow {
        public final String isoDate;
        public final int type;
        public final String typeLabel;
        public final int dayOfCycle;
        public final int intensity;
        public final double bbtCelsius;
        public final String cervicalMucusLabel;
        public final String notes;
        public final List<Integer> symptoms;

        public ExportRow(
                @NonNull String isoDate,
                int type,
                @NonNull String typeLabel,
                int dayOfCycle,
                int intensity,
                double bbtCelsius,
                @Nullable String cervicalMucusLabel,
                @Nullable String notes,
                @Nullable List<Integer> symptoms
        ) {
            this.isoDate = isoDate;
            this.type = type;
            this.typeLabel = typeLabel;
            this.dayOfCycle = dayOfCycle;
            this.intensity = intensity;
            this.bbtCelsius = bbtCelsius;
            this.cervicalMucusLabel = cervicalMucusLabel == null ? "" : cervicalMucusLabel;
            this.notes = notes == null ? "" : notes;
            this.symptoms = symptoms;
        }
    }

    private CsvExportFormatter() {
    }

    @NonNull
    public static String format(
            @NonNull List<ExportRow> rows,
            @NonNull int[] symptomIds,
            @NonNull String[] symptomHeaders
    ) {
        if (symptomIds.length != symptomHeaders.length) {
            throw new IllegalArgumentException("symptomIds and symptomHeaders length mismatch");
        }

        StringBuilder sb = new StringBuilder();
        sb.append(UTF8_BOM);
        sb.append("date,type,type_label,day_of_cycle,intensity,bbt_c,cervical_mucus,notes");
        for (String header : symptomHeaders) {
            sb.append(',').append(escapeCell(header));
        }
        sb.append("\r\n");

        for (ExportRow row : rows) {
            sb.append(escapeCell(row.isoDate)).append(',');
            sb.append(row.type).append(',');
            sb.append(escapeCell(row.typeLabel)).append(',');
            sb.append(row.dayOfCycle).append(',');
            sb.append(row.intensity).append(',');
            sb.append(row.bbtCelsius > 0.0
                    ? String.format(Locale.ENGLISH, "%.2f", row.bbtCelsius)
                    : "").append(',');
            sb.append(escapeCell(row.cervicalMucusLabel)).append(',');
            sb.append(escapeCell(sanitizeMultiline(row.notes)));

            for (int symptomId : symptomIds) {
                boolean present = row.symptoms != null && row.symptoms.contains(symptomId);
                sb.append(',').append(present ? '1' : '0');
            }
            sb.append("\r\n");
        }
        return sb.toString();
    }

    @NonNull
    public static String sanitizeMultiline(@Nullable String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        return text.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ').trim();
    }

    @NonNull
    public static String escapeCell(@Nullable String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        boolean needsQuotes = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == ',' || c == '"' || c == '\n' || c == '\r') {
                needsQuotes = true;
                break;
            }
        }
        if (!needsQuotes) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    @NonNull
    public static String formatIsoDate(int year, int month1Based, int dayOfMonth) {
        return String.format(Locale.ENGLISH, "%04d-%02d-%02d", year, month1Based, dayOfMonth);
    }
}
