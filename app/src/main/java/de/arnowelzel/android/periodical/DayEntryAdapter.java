/*
 * Custom adapter for calendar entry list view (ViewHolder + zero reflection)
 * Copyright (C) 2012-2025 Arno Welzel
 * Copyright (C) 2026 Haoke Community Optimization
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

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.Resources;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

import static java.lang.String.format;

/**
 * Custom adapter to populate calendar entry detail list items smoothly using ViewHolder,
 * pre-resolved SymptomCatalog strings, BBT/cervical mucus readings, and custom user tags.
 */
class DayEntryAdapter extends ArrayAdapter<PeriodicalDatabase.DayEntry> {
    private final Context context;
    private final List<PeriodicalDatabase.DayEntry> entryList;
    private final Resources resources;
    private final String[] resolvedLabels;
    private final String[] mucusLabels;
    private final List<CustomSymptomManager.CustomTag> customTags;

    private static final class ViewHolder {
        final TextView itemDate;
        final View blockIntensity;
        final TextView itemIntensity;
        final TextView itemBbtMucus;
        final TextView labelNotes;
        final TextView itemNotes;
        final TextView labelEvents;
        final TextView itemEvents;
        final TextView labelMood;
        final TextView itemMood;
        final TextView labelSymptoms;
        final TextView itemSymptoms;
        final TextView labelCustom;
        final TextView itemCustom;

        ViewHolder(View root) {
            itemDate = root.findViewById(R.id.item_date);
            blockIntensity = root.findViewById(R.id.block_intensity);
            itemIntensity = root.findViewById(R.id.item_intensity);
            itemBbtMucus = root.findViewById(R.id.item_bbt_mucus);
            labelNotes = root.findViewById(R.id.label_item_notes);
            itemNotes = root.findViewById(R.id.item_notes);
            labelEvents = root.findViewById(R.id.label_item_events);
            itemEvents = root.findViewById(R.id.item_event);
            labelMood = root.findViewById(R.id.label_item_mood);
            itemMood = root.findViewById(R.id.item_mood);
            labelSymptoms = root.findViewById(R.id.label_item_symptoms);
            itemSymptoms = root.findViewById(R.id.item_symptom);
            labelCustom = root.findViewById(R.id.label_item_custom);
            itemCustom = root.findViewById(R.id.item_custom);
        }
    }

    public DayEntryAdapter(
            Context context,
            List<PeriodicalDatabase.DayEntry> list,
            Resources resources,
            @Nullable List<CustomSymptomManager.CustomTag> customTags
    ) {
        super(context, 0, list);
        this.context = context;
        this.resources = resources;
        this.entryList = list;
        this.customTags = customTags != null ? customTags : Collections.emptyList();
        this.resolvedLabels = new String[SymptomCatalog.ITEMS.length];
        for (int i = 0; i < SymptomCatalog.ITEMS.length; i++) {
            this.resolvedLabels[i] = resources.getString(SymptomCatalog.ITEMS[i].labelRes);
        }
        this.mucusLabels = resources.getStringArray(R.array.list_cervical_mucus);
    }

    @SuppressLint({"DefaultLocale", "SetTextI18n"})
    @NonNull
    @Override
    public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
        View listItem = convertView;
        ViewHolder holder;
        if (listItem == null) {
            listItem = LayoutInflater.from(context).inflate(R.layout.listdetailsitem, parent, false);
            holder = new ViewHolder(listItem);
            listItem.setTag(holder);
        } else {
            holder = (ViewHolder) listItem.getTag();
        }

        PeriodicalDatabase.DayEntry currentEntry = entryList.get(position);

        StringBuilder textEvents = new StringBuilder();
        StringBuilder textMood = new StringBuilder();
        StringBuilder textSymptoms = new StringBuilder();
        StringBuilder textCustom = new StringBuilder();

        for (int i = 0; i < SymptomCatalog.ITEMS.length; i++) {
            SymptomCatalog.Item item = SymptomCatalog.ITEMS[i];
            if (currentEntry.symptoms.contains(item.id)) {
                StringBuilder target;
                if (item.category == SymptomCatalog.CATEGORY_EVENT) {
                    target = textEvents;
                } else if (item.category == SymptomCatalog.CATEGORY_MOOD) {
                    target = textMood;
                } else {
                    target = textSymptoms;
                }
                if (target.length() > 0) target.append("\n");
                target.append("• ").append(resolvedLabels[i]);
            }
        }

        for (CustomSymptomManager.CustomTag tag : customTags) {
            if (currentEntry.symptoms.contains(tag.id)) {
                if (textCustom.length() > 0) textCustom.append("\n");
                textCustom.append("• ").append(tag.name);
            }
        }

        String formattedDate = AppLocaleManager.formatDateMedium(context, currentEntry.date.getTime());
        switch (currentEntry.type) {
            case PeriodicalDatabase.DayEntry.PERIOD_START:
                holder.itemDate.setText(formattedDate + " — " + resources.getString(R.string.event_periodstart));
                break;
            case PeriodicalDatabase.DayEntry.PERIOD_START_NOCALC:
                holder.itemDate.setText(formattedDate + " — " + resources.getString(R.string.event_periodstart_nocalc));
                break;
            case PeriodicalDatabase.DayEntry.PERIOD_CONFIRMED:
                holder.itemDate.setText(formattedDate + " — "
                        + format(resources.getString(R.string.label_period_day), currentEntry.dayofcycle));
                break;
            default:
                holder.itemDate.setText(formattedDate);
                break;
        }

        if (PeriodicalDatabase.DayEntry.isConfirmedPeriodType(currentEntry.type)) {
            String intensity = "?";
            switch (currentEntry.intensity) {
                case 1:
                    intensity = resources.getString(R.string.label_details_intensity1);
                    break;
                case 2:
                    intensity = resources.getString(R.string.label_details_intensity2);
                    break;
                case 3:
                    intensity = resources.getString(R.string.label_details_intensity3);
                    break;
                case 4:
                    intensity = resources.getString(R.string.label_details_intensity4);
                    break;
            }
            holder.itemIntensity.setText(intensity);
            holder.blockIntensity.setVisibility(View.VISIBLE);
        } else {
            holder.itemIntensity.setText("—");
            holder.blockIntensity.setVisibility(View.GONE);
        }

        StringBuilder bbtMucus = new StringBuilder();
        if (currentEntry.bbt > 0.0) {
            bbtMucus.append(String.format(Locale.getDefault(),
                    resources.getString(R.string.label_bbt_short), currentEntry.bbt));
        }
        if (currentEntry.cervicalMucus > 0 && currentEntry.cervicalMucus < mucusLabels.length) {
            if (bbtMucus.length() > 0) {
                bbtMucus.append("   ·   ");
            }
            bbtMucus.append(resources.getString(R.string.label_mucus_short, mucusLabels[currentEntry.cervicalMucus]));
        }
        if (bbtMucus.length() > 0) {
            holder.itemBbtMucus.setText(bbtMucus.toString());
            holder.itemBbtMucus.setVisibility(View.VISIBLE);
        } else {
            holder.itemBbtMucus.setText("");
            holder.itemBbtMucus.setVisibility(View.GONE);
        }

        bindSection(holder.labelNotes, holder.itemNotes, currentEntry.notes);
        bindSection(holder.labelEvents, holder.itemEvents, textEvents.toString());
        bindSection(holder.labelMood, holder.itemMood, textMood.toString());
        bindSection(holder.labelSymptoms, holder.itemSymptoms, textSymptoms.toString());
        bindSection(holder.labelCustom, holder.itemCustom, textCustom.toString());

        return listItem;
    }

    private static void bindSection(TextView labelView, TextView contentView, String content) {
        if (content == null || content.isEmpty()) {
            contentView.setText("—");
            contentView.setVisibility(View.GONE);
            labelView.setVisibility(View.GONE);
        } else {
            contentView.setText(content);
            contentView.setVisibility(View.VISIBLE);
            labelView.setVisibility(View.VISIBLE);
        }
    }
}
