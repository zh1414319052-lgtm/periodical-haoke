/*
 * Shared catalog of events, moods, and symptoms (single source of truth)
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

import androidx.annotation.StringRes;

/**
 * Strongly-typed catalog for Periodical's event/mood/symptom identifiers,
 * avoiding fragile runtime Resources.getIdentifier lookups and guaranteeing
 * identical ordering across DetailsActivity, DayEntryAdapter, and CSV export.
 */
public final class SymptomCatalog {
    public static final int CATEGORY_EVENT = 0;
    public static final int CATEGORY_MOOD = 1;
    public static final int CATEGORY_SYMPTOM = 2;

    public static final int ID_INTERCOURSE = 1;

    public static final class Item {
        public final int id;
        public final int category;
        @StringRes
        public final int labelRes;

        Item(int id, int category, @StringRes int labelRes) {
            this.id = id;
            this.category = category;
            this.labelRes = labelRes;
        }
    }

    /**
     * Ordered catalog matching upstream display grouping:
     * Events (1, 18, 24), Moods (20, 21, 22, 14, 23), Symptoms (19, 9, 2, 17, 3..8, 10..13, 15, 16).
     */
    public static final Item[] ITEMS = new Item[]{
            // Events
            new Item(1, CATEGORY_EVENT, R.string.label_details_ev1),   // Intercourse
            new Item(18, CATEGORY_EVENT, R.string.label_details_ev18), // Contraceptive pill
            new Item(24, CATEGORY_EVENT, R.string.label_details_ev24), // Other contraception
            // Moods
            new Item(20, CATEGORY_MOOD, R.string.label_details_ev20),  // Tired
            new Item(21, CATEGORY_MOOD, R.string.label_details_ev21),  // Energized
            new Item(22, CATEGORY_MOOD, R.string.label_details_ev22),  // Sad
            new Item(14, CATEGORY_MOOD, R.string.label_details_ev14),  // Grumpiness
            new Item(23, CATEGORY_MOOD, R.string.label_details_ev23),  // Edgy
            // Symptoms
            new Item(19, CATEGORY_SYMPTOM, R.string.label_details_ev19), // Spotting
            new Item(9, CATEGORY_SYMPTOM, R.string.label_details_ev9),   // Intense bleeding
            new Item(2, CATEGORY_SYMPTOM, R.string.label_details_ev2),   // Cramps
            new Item(17, CATEGORY_SYMPTOM, R.string.label_details_ev17), // Headache/migraine
            new Item(3, CATEGORY_SYMPTOM, R.string.label_details_ev3),   // Back pain
            new Item(4, CATEGORY_SYMPTOM, R.string.label_details_ev4),   // Middle pain left
            new Item(5, CATEGORY_SYMPTOM, R.string.label_details_ev5),   // Middle pain right
            new Item(6, CATEGORY_SYMPTOM, R.string.label_details_ev6),   // Breast pain/dragging pain
            new Item(7, CATEGORY_SYMPTOM, R.string.label_details_ev7),   // Thrush/candida
            new Item(8, CATEGORY_SYMPTOM, R.string.label_details_ev8),   // Discharge
            new Item(10, CATEGORY_SYMPTOM, R.string.label_details_ev10), // Temperature fluctuations
            new Item(11, CATEGORY_SYMPTOM, R.string.label_details_ev11), // Pimples
            new Item(12, CATEGORY_SYMPTOM, R.string.label_details_ev12), // Bloating
            new Item(13, CATEGORY_SYMPTOM, R.string.label_details_ev13), // Fainting
            new Item(15, CATEGORY_SYMPTOM, R.string.label_details_ev15), // Nausea
            new Item(16, CATEGORY_SYMPTOM, R.string.label_details_ev16), // Cravings
    };

    private SymptomCatalog() {
    }
}
