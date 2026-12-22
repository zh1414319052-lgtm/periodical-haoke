/*
 * Periodical "list" activity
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
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.widget.Toolbar;

import java.util.Calendar;
import java.util.Iterator;

import de.arnowelzel.android.periodical.PeriodicalDatabase.DayEntry;

/**
 * Activity to handle the "List" command
 */
public class ListActivity extends BaseLocaleActivity implements AdapterView.OnItemClickListener {
    private PeriodicalDatabase dbMain;

    @SuppressLint("NewApi")
    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final Context appContext = getApplicationContext();
        assert appContext != null;

        PreferenceUtils preferences = new PreferenceUtils(this);
        int maximumcyclelength = preferences.getInt("maximum_cycle_length", 183);

        dbMain = new PeriodicalDatabase(appContext);
        dbMain.loadRawData();

        String[] entries = new String[dbMain.dayEntries.size()];
        Iterator<DayEntry> dayIterator = dbMain.dayEntries.iterator();
        int pos = 0;
        DayEntry dayPrevious = null;
        DayEntry day = null;
        boolean isFirst = true;
        while (dayIterator.hasNext()) {
            if (isFirst) {
                isFirst = false;
            } else {
                dayPrevious = day;
            }
            day = dayIterator.next();

            entries[pos] = AppLocaleManager.formatDateMedium(this, day.date.getTime());
            if (day.type == DayEntry.PERIOD_START || day.type == DayEntry.PERIOD_START_NOCALC) {
                entries[pos] = entries[pos] + " — ";
                if (day.type == DayEntry.PERIOD_START) {
                    entries[pos] = entries[pos] + getString(R.string.event_periodstart);
                } else {
                    entries[pos] = entries[pos] + getString(R.string.event_periodstart_nocalc);
                }
                if (dayPrevious != null) {
                    int length = day.date.diffDayPeriods(dayPrevious.date);
                    if (length <= maximumcyclelength) {
                        entries[pos - 1] += "\n"
                                + String.format(
                                getString(R.string.event_periodlength),
                                Integer.toString(length));
                    } else {
                        entries[pos - 1] +=
                                String.format("\n%s", getString(R.string.event_ignored));
                    }
                }
            }
            pos++;
        }
        if (pos > 0) {
            entries[pos - 1] += "\n" + getString(R.string.event_periodfirst);
        }

        setContentView(R.layout.activity_list);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        ActionBar actionBar = getSupportActionBar();
        assert actionBar != null;
        actionBar.setDisplayHomeAsUpEnabled(true);
        actionBar.setTitle(R.string.list_title);

        ListView listView = findViewById(R.id.listview);
        TextView emptyView = findViewById(R.id.empty_list_view);
        listView.setEmptyView(emptyView);
        listView.setAdapter(new ArrayAdapter<>(this, R.layout.listitem, entries));
        listView.setOnItemClickListener(this);

        applySystemBarInsets(findViewById(R.id.root_list), toolbar, findViewById(R.id.content_container));
    }

    @Override
    protected void onDestroy() {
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
        if (dbMain != null && position >= 0 && position < dbMain.dayEntries.size()) {
            DayEntry selectedEntry = dbMain.dayEntries.get(position);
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
