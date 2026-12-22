/*
 * Custom symptom tags & pinned quick-access symptom manager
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

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Persists user-defined custom tags (IDs >= 101) and pinned quick-access symptom IDs
 * in the existing Periodical `options` table so they automatically survive backups & restores
 * with zero SQLite schema changes.
 */
public final class CustomSymptomManager {
    public static final String OPTION_CUSTOM_SYMPTOMS = "custom_symptoms";
    public static final String OPTION_PINNED_SYMPTOMS = "pinned_symptoms";
    public static final int FIRST_CUSTOM_ID = 101;

    public static final class CustomTag {
        public final int id;
        public final String name;

        public CustomTag(int id, @NonNull String name) {
            this.id = id;
            this.name = name;
        }
    }

    private CustomSymptomManager() {
    }

    @NonNull
    public static List<CustomTag> parseCustomTags(@Nullable String json) {
        List<CustomTag> list = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) {
            return list;
        }
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj == null) continue;
                int id = obj.optInt("id", 0);
                String name = obj.optString("name", "").trim();
                if (id >= FIRST_CUSTOM_ID && !name.isEmpty()) {
                    list.add(new CustomTag(id, name));
                }
            }
        } catch (JSONException ignored) {
        }
        return list;
    }

    @NonNull
    public static String serializeCustomTags(@NonNull List<CustomTag> tags) {
        JSONArray arr = new JSONArray();
        for (CustomTag tag : tags) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("id", tag.id);
                obj.put("name", tag.name);
                arr.put(obj);
            } catch (JSONException ignored) {
            }
        }
        return arr.toString();
    }

    public static int allocateNextCustomId(@NonNull List<CustomTag> existing) {
        int maxId = FIRST_CUSTOM_ID - 1;
        for (CustomTag tag : existing) {
            if (tag.id > maxId) {
                maxId = tag.id;
            }
        }
        return maxId + 1;
    }

    @NonNull
    public static Set<Integer> parsePinnedIds(@Nullable String raw) {
        Set<Integer> ids = new LinkedHashSet<>();
        if (raw == null || raw.trim().isEmpty()) {
            return ids;
        }
        String[] parts = raw.split(",");
        for (String p : parts) {
            String trimmed = p.trim();
            if (trimmed.isEmpty()) continue;
            try {
                int id = Integer.parseInt(trimmed);
                if (id > 0) {
                    ids.add(id);
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return ids;
    }

    @NonNull
    public static String serializePinnedIds(@NonNull Set<Integer> ids) {
        StringBuilder sb = new StringBuilder();
        for (Integer id : ids) {
            if (id == null || id <= 0) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(id);
        }
        return sb.toString();
    }
}
