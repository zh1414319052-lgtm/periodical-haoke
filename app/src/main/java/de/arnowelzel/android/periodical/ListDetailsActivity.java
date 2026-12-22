/*
 * Periodical "list with details" activity with search and quick filter chips (Issue #62)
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
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import de.arnowelzel.android.periodical.PeriodicalDatabase.DayEntry;

/**
 * Activity to browse and filter detailed period, note, mood, and symptom entries.
 */
public class ListDetailsActivity extends BaseLocaleActivity implements AdapterView.OnItemClickListener {
    private static final int FILTER_ALL = 0;
    private static final int FILTER_PERIOD = 1;
    private static final int FILTER_NOTES = 2;
    private static final int FILTER_INTERCOURSE = 3;
    private static final int FILTER_SYMPTOMS = 4;
    private static final long SEARCH_DEBOUNCE_MS = 150L;

    private PeriodicalDatabase dbMain;
    private final ArrayList<DayEntry> allEntriesDesc = new ArrayList<>();
    private final ArrayList<DayEntry> filteredEntries = new ArrayList<>();
    private final Map<Integer, String> symptomLabelsLower = new HashMap<>();
    private String[] mucusLabelsLower = new String[0];

    private DayEntryAdapter adapter;
    private TextView emptyView;
    private TextView[] filterChips;
    private int activeFilter = FILTER_ALL;
    private String searchQuery = "";

    private final Handler filterHandler = new Handler(Looper.getMainLooper());
    private final Runnable applyFilterRunnable = this::applyFilters;

    @SuppressLint("NewApi")
    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final Context appContext = getApplicationContext();
        assert appContext != null;

        setContentView(R.layout.activity_list_details);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        ActionBar actionBar = getSupportActionBar();
        assert actionBar != null;
        actionBar.setDisplayHomeAsUpEnabled(true);
        actionBar.setTitle(R.string.list_details_title);

        applySystemBarInsets(findViewById(R.id.root_list_details), toolbar, findViewById(R.id.content_container));

        for (SymptomCatalog.Item item : SymptomCatalog.ITEMS) {
            symptomLabelsLower.put(item.id, getString(item.labelRes).toLowerCase(Locale.ROOT));
        }

        String[] mucusRaw = getResources().getStringArray(R.array.list_cervical_mucus);
        mucusLabelsLower = new String[mucusRaw.length];
        for (int i = 0; i < mucusRaw.length; i++) {
            mucusLabelsLower[i] = mucusRaw[i].toLowerCase(Locale.ROOT);
        }

        dbMain = new PeriodicalDatabase(appContext);
        dbMain.loadRawDataWithDetails();
        List<CustomSymptomManager.CustomTag> customTags = dbMain.getCustomTags();
        for (CustomSymptomManager.CustomTag tag : customTags) {
            symptomLabelsLower.put(tag.id, tag.name.toLowerCase(Locale.ROOT));
        }

        // Newest first
        for (int i = dbMain.dayEntries.size() - 1; i >= 0; i--) {
            allEntriesDesc.add(dbMain.dayEntries.get(i));
        }

        ListView listView = findViewById(R.id.listview_details);
        emptyView = findViewById(R.id.empty_details_view);
        listView.setEmptyView(emptyView);

        adapter = new DayEntryAdapter(this, filteredEntries, getResources(), customTags);
        listView.setAdapter(adapter);
        listView.setOnItemClickListener(this);

        TextView chipAll = findViewById(R.id.chipFilterAll);
        TextView chipPeriod = findViewById(R.id.chipFilterPeriod);
        TextView chipNotes = findViewById(R.id.chipFilterNotes);
        TextView chipIntercourse = findViewById(R.id.chipFilterIntercourse);
        TextView chipSymptoms = findViewById(R.id.chipFilterSymptoms);
        filterChips = new TextView[]{chipAll, chipPeriod, chipNotes, chipIntercourse, chipSymptoms};

        for (int i = 0; i < filterChips.length; i++) {
            final int filterMode = i;
            filterChips[i].setOnClickListener(v -> {
                activeFilter = filterMode;
                updateChipStyles();
                applyFilters();
            });
        }

        EditText searchInput = findViewById(R.id.editFilterSearch);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                filterHandler.removeCallbacks(applyFilterRunnable);
                filterHandler.postDelayed(applyFilterRunnable, SEARCH_DEBOUNCE_MS);
            }
        });

        updateChipStyles();
        applyFilters();
    }

    private void updateChipStyles() {
        int normalText = ContextCompat.getColor(this, R.color.colorChipText);
        int selectedText = ContextCompat.getColor(this, R.color.colorChipSelectedText);
        for (int i = 0; i < filterChips.length; i++) {
            boolean selected = (i == activeFilter);
            filterChips[i].setBackgroundResource(
                    selected ? R.drawable.bg_chip_selected : R.drawable.bg_chip_normal);
            filterChips[i].setTextColor(selected ? selectedText : normalText);
            filterChips[i].setSelected(selected);
        }
    }

    private void applyFilters() {
        filteredEntries.clear();
        for (DayEntry entry : allEntriesDesc) {
            if (!matchesChipFilter(entry, activeFilter)) {
                continue;
            }
            if (!searchQuery.isEmpty() && !matchesSearchQuery(entry, searchQuery)) {
                continue;
            }
            filteredEntries.add(entry);
        }

        if (allEntriesDesc.isEmpty()) {
            emptyView.setText(R.string.list_empty_details);
        } else {
            emptyView.setText(R.string.list_empty_filtered);
        }
        adapter.notifyDataSetChanged();
    }

    private boolean matchesChipFilter(DayEntry entry, int filterMode) {
        switch (filterMode) {
            case FILTER_PERIOD:
                return DayEntry.isConfirmedPeriodType(entry.type);
            case FILTER_NOTES:
                return entry.notes != null && !entry.notes.trim().isEmpty();
            case FILTER_INTERCOURSE:
                return entry.symptoms != null && entry.symptoms.contains(SymptomCatalog.ID_INTERCOURSE);
            case FILTER_SYMPTOMS:
                return hasNonIntercourseSymptomOrMood(entry.symptoms)
                        || entry.bbt > 0.0
                        || entry.cervicalMucus > 0;
            case FILTER_ALL:
            default:
                return true;
        }
    }

    private boolean hasNonIntercourseSymptomOrMood(List<Integer> symptoms) {
        if (symptoms == null || symptoms.isEmpty()) {
            return false;
        }
        for (int id : symptoms) {
            if (id != SymptomCatalog.ID_INTERCOURSE) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesSearchQuery(DayEntry entry, String queryLower) {
        if (entry.notes != null && entry.notes.toLowerCase(Locale.ROOT).contains(queryLower)) {
            return true;
        }
        String formattedDate = AppLocaleManager.formatDateMedium(this, entry.date.getTime())
                .toLowerCase(Locale.ROOT);
        if (formattedDate.contains(queryLower)) {
            return true;
        }
        if (entry.bbt > 0.0) {
            String bbtStr = String.format(Locale.ENGLISH, "%.2f", entry.bbt);
            if (bbtStr.contains(queryLower)) {
                return true;
            }
        }
        if (entry.cervicalMucus > 0 && entry.cervicalMucus < mucusLabelsLower.length) {
            if (mucusLabelsLower[entry.cervicalMucus].contains(queryLower)) {
                return true;
            }
        }
        if (entry.symptoms != null) {
            for (int symptomId : entry.symptoms) {
                String label = symptomLabelsLower.get(symptomId);
                if (label != null && label.contains(queryLower)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    protected void onDestroy() {
        filterHandler.removeCallbacks(applyFilterRunnable);
        if (dbMain != null) {
            dbMain.close();
            dbMain = null;
        }
        super.onDestroy();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public void onItemClick(AdapterView<?> adapterView, View v, int position, long id) {
        if (position >= 0 && position < filteredEntries.size()) {
            DayEntry selectedEntry = filteredEntries.get(position);
            int month = selectedEntry.date.get(Calendar.MONTH);
            int year = selectedEntry.date.get(Calendar.YEAR);

            Intent intent = getIntent();
            intent.putExtra("month", Integer.toString(month));
            intent.putExtra("year", Integer.toString(year));

            setResult(RESULT_OK, intent);
            finish();
        }
    }
}
