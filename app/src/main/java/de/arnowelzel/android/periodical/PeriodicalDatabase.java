/*
 * Periodical database class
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
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.net.Uri;
import android.util.JsonReader;
import android.util.JsonWriter;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.arch.core.util.Function;
import androidx.documentfile.provider.DocumentFile;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.Vector;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import static java.lang.String.format;

/**
 * Database of the app (retains schema v6 & upstream backup compatibility while activating
 * eventtemp/eventcvx columns, pause-prediction mode, custom tags, and trend statistics).
 */
@SuppressLint("DefaultLocale")
class PeriodicalDatabase {
    public final Integer DEFAULT_PERIOD_LENGTH = 4;
    public final Integer DEFAULT_LUTEAL_LENGTH = 14;
    public final Integer DEFAULT_CYCLE_LENGTH = 183;
    public final Integer DEFAULT_START_OF_WEEK = 1;
    public final Boolean DEFAULT_DIRECT_DETAILS = false;
    public final Boolean DEFAULT_SHOW_CYCLE = true;
    public final Boolean DEFAULT_SHOW_FERTILITY = true;
    public final Integer DEFAULT_PREDICTED_CYCLES = 3;
    public final Boolean DEFAULT_CONTINUOUS_CYCLE_COUNT = false;
    public final Boolean DEFAULT_SHOW_STATUS_BANNER = true;
    public final Boolean DEFAULT_SHOW_LUNAR = false;
    public final Boolean DEFAULT_PAUSE_PREDICTION = false;
    public final Boolean DEFAULT_REMINDER_DISCREET = true;
    public final Boolean DEFAULT_WIDGET_DISCREET = true;
    public final Integer DEFAULT_REMINDER_DAYS_BEFORE = 2;
    public static final int DEFAULT_REMINDER_HOUR = 9;
    public static final int DEFAULT_REMINDER_MINUTE = 0;
    public final String DEFAULT_THEME_MODE = AppThemeManager.THEME_SYSTEM;

    public static final double BBT_MIN_CELSIUS = 34.0;
    public static final double BBT_MAX_CELSIUS = 42.0;

    private static final String UPSTREAM_PACKAGE_NAME = "de.arnowelzel.android.periodical";
    private final String fileNameBackup = "Periodical-backup.json.gz";
    private final String fileNameBackupTemp = "Periodical-backup.json.gz.tmp";

    /**
     * One historical cycle segment for trend charts and medical summary.
     */
    public static final class CycleRecord {
        public final GregorianCalendarExt startDate;
        public final int cycleLength;      // 0 if ongoing or excluded
        public final int periodDuration;   // consecutive bleeding days logged
        public final boolean excluded;

        public CycleRecord(@NonNull GregorianCalendarExt startDate, int cycleLength, int periodDuration, boolean excluded) {
            this.startDate = new GregorianCalendarExt();
            this.startDate.setTime(startDate.getTime());
            this.cycleLength = cycleLength;
            this.periodDuration = periodDuration;
            this.excluded = excluded;
        }
    }

    /**
     * One recorded basal body temperature (BBT) data point.
     */
    public static final class BbtPoint {
        public final GregorianCalendarExt date;
        public final double celsius;

        public BbtPoint(@NonNull GregorianCalendar date, double celsius) {
            this.date = new GregorianCalendarExt();
            this.date.setTime(date.getTime());
            this.celsius = celsius;
        }
    }

    private class PeriodicalDataOpenHelper extends SQLiteOpenHelper {
        final static String DATABASE_NAME = "main.db";
        final static int DATABASE_VERSION = 6;

        PeriodicalDataOpenHelper(Context context) {
            super(context, DATABASE_NAME, null, DATABASE_VERSION);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            db.beginTransaction();
            try {
                db.execSQL("create table data (" +
                        "eventtype integer(3), " +
                        "eventdate varchar(8), " +
                        "eventcvx integer(3), " +
                        "eventtemp real, " +
                        "intensity integer(3)" +
                        ");");
                db.execSQL("create table options (" +
                        "name varchar(100), " +
                        "value varchar(500)" +
                        ");");
                db.execSQL("create table notes (" +
                        "eventdate varchar(8), " +
                        "content text" +
                        ");");
                db.execSQL("create table symptoms (" +
                        "eventdate varchar(8), " +
                        "symptom integer(3)" +
                        ");");
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        }

        @SuppressLint("DefaultLocale")
        @Override
        public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            if (oldVersion < 2 && newVersion >= 2) {
                db.beginTransaction();
                try {
                    db.execSQL("alter table data add column eventcvx integer(3)");
                    db.execSQL("alter table data add column eventtemp real");
                    db.setTransactionSuccessful();
                } finally {
                    db.endTransaction();
                }
            }

            if (oldVersion < 3 && newVersion >= 3) {
                db.beginTransaction();
                try {
                    db.execSQL("create table options (" +
                            "name varchar(100), " +
                            "value varchar(500)" +
                            ");");
                    db.setTransactionSuccessful();
                } finally {
                    db.endTransaction();
                }
            }

            if (oldVersion < 4 && newVersion >= 4) {
                db.beginTransaction();
                try {
                    db.execSQL("create table notes (" +
                            "eventdate varchar(8), " +
                            "content text" +
                            ");");
                    db.execSQL("create table symptoms (" +
                            "eventdate varchar(8), " +
                            "symptom integer(3)" +
                            ");");

                    db.execSQL("alter table data add column intensity integer(3)");
                    db.execSQL("alter table data rename to data_old;");
                    db.execSQL("create table data (" +
                            "eventtype integer(3), " +
                            "eventdate varchar(8), " +
                            "eventcvx integer(3), " +
                            "eventtemp real, " +
                            "intensity integer(3) " +
                            ");");
                    db.execSQL("insert into data (eventtype, eventdate) " +
                            "select eventtype, eventdate from data_old;");
                    db.execSQL("drop table data_old;");

                    PreferenceUtils preferences = new PreferenceUtils(context);
                    int periodlength = preferences.getInt("period_length", DEFAULT_PERIOD_LENGTH);

                    String option = "maximum_cycle_length";
                    SharedPreferences.Editor editor = preferences.edit();
                    editor.putString(option, DEFAULT_CYCLE_LENGTH.toString());
                    editor.apply();
                    db.execSQL("delete from options where name = ?", new String[]{option});
                    db.execSQL("insert into options (name, value) values (?, ?)",
                            new String[]{option, DEFAULT_CYCLE_LENGTH.toString()});

                    try (Cursor result = db.rawQuery(
                            "select eventtype, eventdate from data order by eventdate desc", null)) {
                        while (result.moveToNext()) {
                            int eventtype = result.getInt(0);
                            String dbdate = result.getString(1);
                            if (dbdate == null || dbdate.length() < 8) continue;
                            int eventyear = Integer.parseInt(dbdate.substring(0, 4), 10);
                            int eventmonth = Integer.parseInt(dbdate.substring(4, 6), 10);
                            int eventday = Integer.parseInt(dbdate.substring(6, 8), 10);
                            GregorianCalendar eventdate = new GregorianCalendar(eventyear,
                                    eventmonth - 1, eventday);

                            int intensity = 2;
                            db.execSQL("update data set intensity = ? where eventdate = ?",
                                    new Object[]{intensity, formatDateKey(eventdate)});

                            if (eventtype == DayEntry.PERIOD_START) {
                                eventtype = DayEntry.PERIOD_CONFIRMED;
                                intensity = 4;

                                for (int day = 2; day <= periodlength; day++) {
                                    eventdate.add(GregorianCalendar.DATE, 1);
                                    db.execSQL(
                                            "insert into data (eventdate, eventtype, intensity) values (?, ?, ?)",
                                            new Object[]{formatDateKey(eventdate), eventtype, intensity});
                                    if (intensity > 1) intensity--;
                                }
                            }
                        }
                    }

                    db.setTransactionSuccessful();
                } finally {
                    db.endTransaction();
                }
            }

            if (oldVersion < 5 && newVersion >= 5) {
                db.beginTransaction();
                try {
                    try (Cursor resultSymptoms = db.rawQuery(
                            "select eventdate from symptoms group by eventdate", null)) {
                        while (resultSymptoms.moveToNext()) {
                            String dbdate = resultSymptoms.getString(0);
                            try (Cursor resultData = db.rawQuery(
                                    "select eventtype from data where eventdate = ?",
                                    new String[]{dbdate})) {
                                if (!resultData.moveToNext()) {
                                    db.execSQL(
                                            "insert into data (eventdate, eventtype, intensity) values (?, 0, 0)",
                                            new Object[]{dbdate});
                                }
                            }
                        }
                    }

                    db.execSQL("delete from notes where content=''");
                    db.setTransactionSuccessful();
                } finally {
                    db.endTransaction();
                }
            }

            if (oldVersion < 6 && newVersion >= 6) {
                db.beginTransaction();
                try {
                    try (Cursor resultCheck = db.rawQuery(
                            "select eventdate, count from (select eventdate, sum(1) as count from data group by eventdate) where count>1",
                            null)) {
                        while (resultCheck.moveToNext()) {
                            String dbdate = resultCheck.getString(0);
                            db.execSQL("delete from data where eventtype = 0 and eventdate = ?",
                                    new Object[]{dbdate});
                        }
                    }
                    db.setTransactionSuccessful();
                } finally {
                    db.endTransaction();
                }
            }
        }
    }

    private SQLiteDatabase db;

    public static class DayEntry {
        final static int EMPTY = 0;
        final static int PERIOD_START = 1;
        final static int PERIOD_CONFIRMED = 2;
        final static int PERIOD_PREDICTED = 3;
        final static int FERTILITY_PREDICTED = 4;
        final static int OVULATION_PREDICTED = 5;
        final static int FERTILITY_FUTURE = 6;
        final static int OVULATION_FUTURE = 7;
        final static int INFERTILE_PREDICTED = 8;
        final static int INFERTILE_FUTURE = 9;
        final static int FERTILITY_STANDARD_PREDICTED = 10;
        final static int FERTILITY_STANDARD_FUTURE = 11;
        final static int PERIOD_START_NOCALC = 12;

        int type;
        final GregorianCalendarExt date;
        int dayofcycle;
        int intensity;
        double bbt;          // Basal body temperature in °C (0.0 if unrecorded)
        int cervicalMucus;   // 0=none, 1=dry, 2=sticky, 3=creamy, 4=egg-white, 5=watery
        String notes;
        List<Integer> symptoms;

        DayEntry(int type, GregorianCalendar date, int dayofcycle, int intensity) {
            this.type = type;
            this.date = new GregorianCalendarExt();
            this.date.setTime(date.getTime());
            this.dayofcycle = dayofcycle;
            this.intensity = intensity;
            this.bbt = 0.0;
            this.cervicalMucus = 0;
            this.notes = "";
            this.symptoms = new ArrayList<>();
        }

        DayEntry() {
            this.type = EMPTY;
            this.date = new GregorianCalendarExt();
            this.dayofcycle = 0;
            this.intensity = 1;
            this.bbt = 0.0;
            this.cervicalMucus = 0;
            this.notes = "";
            this.symptoms = new ArrayList<>();
        }

        static boolean isConfirmedPeriodType(int type) {
            return type == PERIOD_START
                    || type == PERIOD_START_NOCALC
                    || type == PERIOD_CONFIRMED;
        }
    }

    final Vector<DayEntry> dayEntries;
    private final HashMap<String, DayEntry> dayEntriesByDate;

    int cycleCount;
    boolean hasCycleStats;
    int cycleAverage;
    int cycleMedian;
    int cycleLongest;
    int cycleShortest;
    int averagePeriodDuration;
    boolean predictionPaused;

    final List<CycleRecord> cycleRecords = new ArrayList<>();
    final List<BbtPoint> recentBbtPoints = new ArrayList<>();
    @Nullable
    GregorianCalendarExt latestPeriodStartDate;

    private final Context context;

    PeriodicalDatabase(Context context) {
        this.context = context;
        this.dayEntries = new Vector<>();
        this.dayEntriesByDate = new HashMap<>();
        open();
    }

    static String formatDateKey(@NonNull GregorianCalendar cal) {
        return format(Locale.ENGLISH, "%04d%02d%02d",
                cal.get(GregorianCalendar.YEAR),
                cal.get(GregorianCalendar.MONTH) + 1,
                cal.get(GregorianCalendar.DAY_OF_MONTH));
    }

    static String formatDateKey(int year, int month1Based, int dayOfMonth) {
        return format(Locale.ENGLISH, "%04d%02d%02d", year, month1Based, dayOfMonth);
    }

    static int computeMedian(@NonNull List<Integer> lengths) {
        if (lengths.isEmpty()) {
            return 0;
        }
        List<Integer> sorted = new ArrayList<>(lengths);
        Collections.sort(sorted);
        int n = sorted.size();
        if ((n & 1) == 1) {
            return sorted.get(n / 2);
        }
        return Math.round((sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2.0f);
    }

    static int computeFutureOvulationDay(int cycleAverage, int lutealLength) {
        return cycleAverage - lutealLength;
    }

    static int clampPredictedCycles(int raw) {
        if (raw < 2) return 2;
        if (raw > 6) return 6;
        return raw;
    }

    static boolean isValidBbt(double value) {
        return value >= BBT_MIN_CELSIUS && value <= BBT_MAX_CELSIUS;
    }

    private void open() {
        PeriodicalDataOpenHelper dataOpenHelper = new PeriodicalDataOpenHelper(context);
        db = dataOpenHelper.getWritableDatabase();
        assert db != null;
    }

    void close() {
        if (db != null && db.isOpen()) {
            db.close();
        }
    }

    private void clearEntries() {
        dayEntries.removeAllElements();
        dayEntriesByDate.clear();
        cycleRecords.clear();
        recentBbtPoints.clear();
        latestPeriodStartDate = null;
    }

    private void appendEntry(@NonNull DayEntry entry) {
        dayEntries.add(entry);
        dayEntriesByDate.put(formatDateKey(entry.date), entry);
    }

    private void insertEntryAt(int index, @NonNull DayEntry entry) {
        dayEntries.insertElementAt(entry, index);
        dayEntriesByDate.put(formatDateKey(entry.date), entry);
    }

    void addPeriod(GregorianCalendar date) {
        addPeriod(date, 0);
    }

    void addPeriod(@NonNull GregorianCalendar date, int setType) {
        GregorianCalendar dateLocal = new GregorianCalendar();
        dateLocal.setTime(date.getTime());
        dateLocal.add(GregorianCalendar.DATE, -1);
        int prevType = getEntryType(dateLocal);

        if (setType == 0 && DayEntry.isConfirmedPeriodType(prevType)) {
            String datestring = formatDateKey(date);
            upsertDataEventType(datestring, DayEntry.PERIOD_CONFIRMED, 1);
            return;
        }

        String dateString = formatDateKey(date);
        dateLocal.setTime(date.getTime());
        dateLocal.add(GregorianCalendar.DATE, 1);
        int nextType = getEntryType(dateLocal);

        if (setType == 0 && (nextType == DayEntry.PERIOD_START || nextType == DayEntry.PERIOD_START_NOCALC)) {
            String nextDateString = formatDateKey(dateLocal);
            db.beginTransaction();
            try {
                upsertDataEventTypeInTx(dateString, nextType, 2);
                db.execSQL(
                        "update data set eventtype = ? where eventdate = ?",
                        new Object[]{DayEntry.PERIOD_CONFIRMED, nextDateString});
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
            return;
        }

        PreferenceUtils preferences = new PreferenceUtils(context);
        int periodLength = preferences.getInt("period_length", DEFAULT_PERIOD_LENGTH);
        if (periodLength < 1) periodLength = 1;
        if (periodLength > 14) periodLength = 14;

        int type = (setType == DayEntry.PERIOD_START_NOCALC)
                ? DayEntry.PERIOD_START_NOCALC
                : DayEntry.PERIOD_START;

        int existingCurrentType = getEntryType(date);
        if (setType != 0 && DayEntry.isConfirmedPeriodType(existingCurrentType)) {
            db.beginTransaction();
            try {
                db.execSQL(
                        "update data set eventtype = ? where eventdate = ?",
                        new Object[]{type, dateString});
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
            return;
        }

        dateLocal.setTime(date.getTime());
        int intensity = 2;

        db.beginTransaction();
        try {
            for (int day = 0; day < periodLength; day++) {
                String datestringlocal = formatDateKey(dateLocal);
                upsertDataEventTypeInTx(datestringlocal, type, intensity);

                type = DayEntry.PERIOD_CONFIRMED;
                if (day == 0) {
                    intensity = 4;
                } else if (intensity > 1) {
                    intensity--;
                }
                dateLocal.add(GregorianCalendar.DATE, 1);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /**
     * Preserve existing eventtemp / eventcvx columns when setting or updating a period day.
     */
    private void upsertDataEventType(String dateKey, int eventType, int intensity) {
        db.beginTransaction();
        try {
            upsertDataEventTypeInTx(dateKey, eventType, intensity);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private void upsertDataEventTypeInTx(String dateKey, int eventType, int intensity) {
        double existingTemp = 0.0;
        int existingCvx = 0;
        try (Cursor c = db.rawQuery(
                "select eventtemp, eventcvx from data where eventdate = ?",
                new String[]{dateKey})) {
            if (c.moveToNext()) {
                existingTemp = c.isNull(0) ? 0.0 : c.getDouble(0);
                existingCvx = c.isNull(1) ? 0 : c.getInt(1);
            }
        }
        db.execSQL("delete from data where eventdate = ?", new Object[]{dateKey});
        db.execSQL(
                "insert into data (eventdate, eventtype, eventcvx, eventtemp, intensity) values (?, ?, ?, ?, ?)",
                new Object[]{dateKey, eventType, existingCvx, existingTemp > 0.0 ? existingTemp : null, intensity});
    }

    void removePeriod(@NonNull GregorianCalendar date) {
        GregorianCalendar dateLocal = new GregorianCalendar();
        dateLocal.setTime(date.getTime());

        db.beginTransaction();
        try {
            while (true) {
                DayEntry day = getEntry(dateLocal);
                if (null == day) {
                    break;
                }
                if (day.type == DayEntry.EMPTY || DayEntry.isConfirmedPeriodType(day.type)) {
                    String dateKey = formatDateKey(dateLocal);
                    boolean hasExtraDetails = !day.notes.isEmpty()
                            || !day.symptoms.isEmpty()
                            || day.bbt > 0.0
                            || day.cervicalMucus > 0;
                    if (!hasExtraDetails) {
                        db.execSQL("delete from data where eventdate = ?", new Object[]{dateKey});
                    } else {
                        db.execSQL("update data set eventtype = 0, intensity = 0 where eventdate = ?",
                                new Object[]{dateKey});
                    }
                    dateLocal.add(GregorianCalendar.DATE, 1);
                } else {
                    break;
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    @SuppressWarnings("ConstantConditions")
    @SuppressLint("DefaultLocale")
    void loadCalculatedData() {
        DayEntry entry = null;
        DayEntry entryPrevious = null;
        DayEntry entryPreviousStart = null;
        boolean isFirst = true;
        int count = 0;
        int countlimit = 1;
        this.cycleCount = 0;
        this.hasCycleStats = false;
        this.cycleAverage = 0;
        this.cycleMedian = 0;
        this.cycleLongest = 0;
        this.cycleShortest = 0;
        this.averagePeriodDuration = 0;
        int ovulationday;
        int dayofcycle = 1;
        String dbdateCurrent = "";
        List<Integer> validCycleLengths = new ArrayList<>();
        List<Integer> periodDurations = new ArrayList<>();

        PreferenceUtils preferences = new PreferenceUtils(context);
        int periodlength = preferences.getInt("period_length", DEFAULT_PERIOD_LENGTH);
        int luteallength = preferences.getInt("luteal_length", DEFAULT_LUTEAL_LENGTH);
        int maximumcyclelength = preferences.getInt("maximum_cycle_length", DEFAULT_CYCLE_LENGTH);
        int predictedCycles = clampPredictedCycles(
                preferences.getInt("predicted_cycles", DEFAULT_PREDICTED_CYCLES));
        boolean continuousCycleCount = preferences.getBoolean(
                "continuous_cycle_count", DEFAULT_CONTINUOUS_CYCLE_COUNT);
        this.predictionPaused = preferences.getBoolean(
                "pause_prediction", DEFAULT_PAUSE_PREDICTION);

        if (periodlength < 1) periodlength = 1;
        if (luteallength < 1) luteallength = 1;
        if (maximumcyclelength < 60) maximumcyclelength = 60;

        clearEntries();

        try (Cursor result = db.rawQuery(
                format(Locale.ENGLISH, "select count(*) from data where eventtype = %d", DayEntry.PERIOD_START),
                null)) {
            if (result.moveToNext()) {
                countlimit = result.getInt(0);
                countlimit -= 13;
                if (countlimit < 1) countlimit = 1;
            }
        }

        // Track duration of each period run for average period duration & trend records
        int currentRunDuration = 0;
        boolean currentRunExcluded = false;
        GregorianCalendarExt currentRunStartDate = null;

        try (Cursor result = db.rawQuery(
                format(Locale.ENGLISH,
                        "select eventdate, eventtype, intensity, eventtemp, eventcvx from data " +
                                "where eventtype in(%d, %d, %d) order by eventdate",
                        DayEntry.PERIOD_START, DayEntry.PERIOD_CONFIRMED, DayEntry.PERIOD_START_NOCALC),
                null)) {
            while (result.moveToNext()) {
                String dbdate = result.getString(0);
                if (dbdate == null || dbdate.length() < 8) continue;
                int eventtype = result.getInt(1);
                int intensity = result.getInt(2);
                double bbtVal = result.isNull(3) ? 0.0 : result.getDouble(3);
                int cvxVal = result.isNull(4) ? 0 : result.getInt(4);

                int eventyear = Integer.parseInt(dbdate.substring(0, 4), 10);
                int eventmonth = Integer.parseInt(dbdate.substring(4, 6), 10);
                int eventday = Integer.parseInt(dbdate.substring(6, 8), 10);
                GregorianCalendar eventdate = new GregorianCalendar(eventyear, eventmonth - 1, eventday);

                if (dbdateCurrent.equals(dbdate)) {
                    continue;
                }
                dbdateCurrent = dbdate;

                switch (eventtype) {
                    case DayEntry.PERIOD_START:
                        this.cycleCount++;

                        if (isFirst) {
                            dayofcycle = 1;
                            entryPrevious = new DayEntry(eventtype, eventdate, 1, intensity);
                            entryPrevious.bbt = bbtVal;
                            entryPrevious.cervicalMucus = cvxVal;
                            entryPreviousStart = entryPrevious;
                            entry = entryPrevious;
                            appendEntry(entryPrevious);
                            isFirst = false;

                            currentRunStartDate = entryPrevious.date;
                            currentRunDuration = 1;
                            currentRunExcluded = false;
                            latestPeriodStartDate = entryPrevious.date;
                        } else {
                            entry = new DayEntry(eventtype, eventdate, 1, intensity);
                            entry.bbt = bbtVal;
                            entry.cervicalMucus = cvxVal;
                            int length = entryPreviousStart.date.diffDayPeriods(entry.date);

                            if (currentRunStartDate != null && currentRunDuration > 0) {
                                boolean recExcluded = currentRunExcluded || length <= 0 || length > maximumcyclelength;
                                cycleRecords.add(new CycleRecord(
                                        currentRunStartDate,
                                        recExcluded ? 0 : length,
                                        currentRunDuration,
                                        recExcluded));
                                if (!currentRunExcluded) {
                                    periodDurations.add(currentRunDuration);
                                }
                            }

                            if (length > 0 && length <= maximumcyclelength) {
                                count++;
                                validCycleLengths.add(length);

                                if (count == countlimit) {
                                    this.cycleShortest = length;
                                    this.cycleLongest = length;
                                } else if (count > countlimit) {
                                    if (length < this.cycleShortest)
                                        this.cycleShortest = length;
                                    if (length > this.cycleLongest)
                                        this.cycleLongest = length;
                                } else if (this.cycleShortest == 0) {
                                    this.cycleShortest = length;
                                    this.cycleLongest = length;
                                }

                                this.cycleAverage += length;
                                ovulationday = length - luteallength;

                                GregorianCalendar datePrevious = new GregorianCalendar();
                                datePrevious.setTime(entryPrevious.date.getTime());
                                for (int day = dayofcycle; day < length; day++) {
                                    datePrevious.add(GregorianCalendar.DATE, 1);
                                    dayofcycle++;

                                    int type;
                                    if (dayofcycle == ovulationday) {
                                        type = DayEntry.OVULATION_PREDICTED;
                                    } else if (dayofcycle >= this.cycleShortest - luteallength - 4
                                            && dayofcycle <= this.cycleLongest - luteallength + 3) {
                                        type = DayEntry.FERTILITY_PREDICTED;
                                    } else {
                                        type = DayEntry.INFERTILE_PREDICTED;
                                    }

                                    appendEntry(new DayEntry(type, datePrevious, dayofcycle, 1));
                                }
                            }

                            dayofcycle = 1;
                            entryPrevious = entry;
                            entryPreviousStart = entry;
                            appendEntry(entry);

                            currentRunStartDate = entry.date;
                            currentRunDuration = 1;
                            currentRunExcluded = false;
                            latestPeriodStartDate = entry.date;
                        }
                        break;

                    case DayEntry.PERIOD_START_NOCALC:
                        if (currentRunStartDate != null && currentRunDuration > 0) {
                            cycleRecords.add(new CycleRecord(currentRunStartDate, 0, currentRunDuration, true));
                            if (!currentRunExcluded) {
                                periodDurations.add(currentRunDuration);
                            }
                        }
                        dayofcycle = 1;
                        entry = new DayEntry(eventtype, eventdate, dayofcycle, intensity);
                        entry.bbt = bbtVal;
                        entry.cervicalMucus = cvxVal;
                        entryPrevious = entry;
                        entryPreviousStart = entry;
                        appendEntry(entry);

                        currentRunStartDate = entry.date;
                        currentRunDuration = 1;
                        currentRunExcluded = true;
                        latestPeriodStartDate = entry.date;
                        break;

                    case DayEntry.PERIOD_CONFIRMED:
                        dayofcycle++;
                        entry = new DayEntry(eventtype, eventdate, dayofcycle, intensity);
                        entry.bbt = bbtVal;
                        entry.cervicalMucus = cvxVal;
                        appendEntry(entry);
                        entryPrevious = entry;
                        currentRunDuration++;
                        break;
                }
            }
        }

        // Record the latest ongoing period run
        if (currentRunStartDate != null && currentRunDuration > 0) {
            cycleRecords.add(new CycleRecord(currentRunStartDate, 0, currentRunDuration, currentRunExcluded));
            if (!currentRunExcluded) {
                periodDurations.add(currentRunDuration);
            }
        }

        if (!periodDurations.isEmpty()) {
            int sumDur = 0;
            for (int d : periodDurations) sumDur += d;
            this.averagePeriodDuration = Math.round((float) sumDur / (float) periodDurations.size());
        }

        // Compute cycle statistics and (unless paused) future predictions
        if (count > 0 && entryPrevious != null) {
            this.hasCycleStats = true;
            this.cycleAverage = Math.round((float) this.cycleAverage / (float) count);
            if (this.cycleAverage < 1) {
                this.cycleAverage = 1;
            }
            this.cycleMedian = computeMedian(validCycleLengths);

            if (!this.predictionPaused) {
                int futureOvulationDay = computeFutureOvulationDay(this.cycleAverage, luteallength);

                GregorianCalendar datePredicted = new GregorianCalendar();
                datePredicted.setTime(entryPrevious.date.getTime());

                int displayDayOfCycle = dayofcycle + 1;
                int cyclePhaseStart = dayofcycle + 1;

                for (int cycles = 0; cycles < predictedCycles; cycles++) {
                    int startDayInCycle = (cycles == 0) ? cyclePhaseStart : 1;
                    for (int day = startDayInCycle; day <= this.cycleAverage; day++) {
                        datePredicted.add(GregorianCalendar.DATE, 1);

                        int type;
                        if (day <= periodlength) {
                            type = DayEntry.PERIOD_PREDICTED;
                        } else if (day == futureOvulationDay) {
                            type = DayEntry.OVULATION_FUTURE;
                        } else if (day >= this.cycleShortest - luteallength - 4
                                && day <= this.cycleLongest - luteallength + 3) {
                            type = DayEntry.FERTILITY_FUTURE;
                        } else {
                            type = DayEntry.INFERTILE_FUTURE;
                        }

                        appendEntry(new DayEntry(type, datePredicted, displayDayOfCycle, 1));
                        displayDayOfCycle++;
                    }
                    if (!continuousCycleCount) {
                        displayDayOfCycle = 1;
                    }
                }
            }
        }

        // Overlay non-period BBT & cervical mucus rows from data table
        fillBbtAndMucusFromData();
        // Overlay symptoms and notes
        fillDetailsFromResult("select eventdate, symptom from symptoms order by eventdate", false);
        fillDetailsFromResult("select eventdate, content from notes order by eventdate", true);
    }

    private void fillBbtAndMucusFromData() {
        List<BbtPoint> allBbt = new ArrayList<>();
        try (Cursor result = db.rawQuery(
                "select eventdate, eventtemp, eventcvx from data " +
                        "where (eventtemp is not null and eventtemp > 0) or (eventcvx is not null and eventcvx > 0) " +
                        "order by eventdate", null)) {
            int searchHint = 0;
            String lastDate = "";
            while (result.moveToNext()) {
                String dbdate = result.getString(0);
                if (dbdate == null || dbdate.length() < 8 || dbdate.equals(lastDate)) continue;
                lastDate = dbdate;

                double bbtVal = result.isNull(1) ? 0.0 : result.getDouble(1);
                int cvxVal = result.isNull(2) ? 0 : result.getInt(2);

                DayEntry target = dayEntriesByDate.get(dbdate);
                if (target == null) {
                    int y = Integer.parseInt(dbdate.substring(0, 4), 10);
                    int m = Integer.parseInt(dbdate.substring(4, 6), 10);
                    int d = Integer.parseInt(dbdate.substring(6, 8), 10);
                    GregorianCalendar cal = new GregorianCalendar(y, m - 1, d);
                    target = new DayEntry(DayEntry.EMPTY, cal, 0, 0);

                    long targetMillis = target.date.getTimeInMillis();
                    while (searchHint < dayEntries.size()
                            && dayEntries.get(searchHint).date.getTimeInMillis() < targetMillis) {
                        searchHint++;
                    }
                    if (searchHint < dayEntries.size()) {
                        insertEntryAt(searchHint, target);
                    } else {
                        appendEntry(target);
                    }
                }

                if (bbtVal > 0.0) {
                    target.bbt = bbtVal;
                    allBbt.add(new BbtPoint(target.date, bbtVal));
                }
                if (cvxVal > 0) {
                    target.cervicalMucus = cvxVal;
                }
            }
        }

        int startIdx = Math.max(0, allBbt.size() - 30);
        recentBbtPoints.addAll(allBbt.subList(startIdx, allBbt.size()));
    }

    /**
     * Compute today's live cycle status summary using the already loaded calculated data.
     */
    @NonNull
    CycleStatusSummary getTodayStatusSummary() {
        GregorianCalendar now = new GregorianCalendar();
        GregorianCalendarExt today = new GregorianCalendarExt();
        today.clear();
        today.set(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH));

        DayEntry todayEntry = getEntry(today);
        boolean todayIsPeriod = todayEntry != null && DayEntry.isConfirmedPeriodType(todayEntry.type);
        int todayPeriodDay = 0;
        if (todayIsPeriod) {
            // Walk backward to count consecutive confirmed period days ending today
            GregorianCalendar walk = new GregorianCalendar(
                    today.get(Calendar.YEAR), today.get(Calendar.MONTH), today.get(Calendar.DAY_OF_MONTH));
            while (true) {
                DayEntry e = getEntry(walk);
                if (e != null && DayEntry.isConfirmedPeriodType(e.type)) {
                    todayPeriodDay++;
                    walk.add(Calendar.DATE, -1);
                } else {
                    break;
                }
            }
        }

        return CycleStatusSummary.compute(
                predictionPaused,
                today,
                latestPeriodStartDate,
                todayIsPeriod,
                todayPeriodDay,
                hasCycleStats,
                cycleAverage
        );
    }

    /**
     * Find the next estimated ovulation date on or after today (for local ovulation reminders).
     */
    @Nullable
    GregorianCalendar getNextEstimatedOvulationDate() {
        if (predictionPaused) return null;
        GregorianCalendar now = new GregorianCalendar();
        GregorianCalendarExt today = new GregorianCalendarExt();
        today.clear();
        today.set(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH));

        for (DayEntry e : dayEntries) {
            if (e.type == DayEntry.OVULATION_FUTURE || e.type == DayEntry.OVULATION_PREDICTED) {
                if (today.diffDayPeriods(e.date) >= 0) {
                    GregorianCalendar copy = new GregorianCalendar();
                    copy.setTime(e.date.getTime());
                    return copy;
                }
            }
        }
        return null;
    }

    void fillDetailsFromResult(String query, boolean isNotes) {
        try (Cursor result = db.rawQuery(query, null)) {
            int searchHint = 0;
            while (result.moveToNext()) {
                String dbdate = result.getString(0);
                if (dbdate == null || dbdate.length() < 8) continue;

                String notes = "";
                int symptom = 0;
                if (isNotes) {
                    notes = result.getString(1);
                    if (notes == null) notes = "";
                } else {
                    symptom = result.getInt(1);
                }

                DayEntry entryTarget = dayEntriesByDate.get(dbdate);
                if (entryTarget == null) {
                    int eventyear = Integer.parseInt(dbdate.substring(0, 4), 10);
                    int eventmonth = Integer.parseInt(dbdate.substring(4, 6), 10);
                    int eventday = Integer.parseInt(dbdate.substring(6, 8), 10);
                    GregorianCalendar eventdate = new GregorianCalendar(eventyear, eventmonth - 1, eventday);
                    entryTarget = new DayEntry(DayEntry.EMPTY, eventdate, 0, 0);

                    long targetMillis = entryTarget.date.getTimeInMillis();
                    while (searchHint < dayEntries.size()
                            && dayEntries.get(searchHint).date.getTimeInMillis() < targetMillis) {
                        searchHint++;
                    }
                    if (searchHint < dayEntries.size()) {
                        insertEntryAt(searchHint, entryTarget);
                    } else {
                        appendEntry(entryTarget);
                    }
                }

                if (isNotes) {
                    entryTarget.notes = notes;
                } else if (symptom != 0 && !entryTarget.symptoms.contains(symptom)) {
                    entryTarget.symptoms.add(symptom);
                }
            }
        }
    }

    void loadRawData() {
        String dbdateCurrent = "";
        clearEntries();

        String statement = format(Locale.ENGLISH,
                "select eventtype, eventdate from data where eventtype in (%d, %d) order by eventdate desc",
                DayEntry.PERIOD_START, DayEntry.PERIOD_START_NOCALC);
        try (Cursor result = db.rawQuery(statement, null)) {
            while (result.moveToNext()) {
                int eventtype = result.getInt(0);
                String dbdate = result.getString(1);
                if (dbdate == null || dbdate.length() < 8) continue;

                if (dbdateCurrent.equals(dbdate)) {
                    continue;
                }
                dbdateCurrent = dbdate;

                int eventyear = Integer.parseInt(dbdate.substring(0, 4), 10);
                int eventmonth = Integer.parseInt(dbdate.substring(4, 6), 10);
                int eventday = Integer.parseInt(dbdate.substring(6, 8), 10);
                GregorianCalendar eventdate = new GregorianCalendar(eventyear, eventmonth - 1, eventday);
                appendEntry(new DayEntry(eventtype, eventdate, 1, 0));
            }
        }
    }

    @SuppressLint("DefaultLocale")
    void loadRawDataWithDetails() {
        clearEntries();

        String statement = "select data.eventdate, eventtype, intensity, content, symptom, eventtemp, eventcvx from " +
                "data " +
                "left outer join notes on data.eventdate=notes.eventdate " +
                "left outer join symptoms on data.eventdate=symptoms.eventdate " +
                "order by data.eventdate";
        DayEntry entry = null;
        String dbdate = "";
        List<Integer> symptoms = new ArrayList<>();
        int dayofcycle = 1;

        try (Cursor result = db.rawQuery(statement, null)) {
            while (result.moveToNext()) {
                String rowDate = result.getString(0);
                if (rowDate == null || rowDate.length() < 8) continue;

                if (!dbdate.equals(rowDate)) {
                    if (entry != null) {
                        entry.dayofcycle = dayofcycle;
                        entry.symptoms = symptoms;
                        if (hasAnyVisibleData(entry)) {
                            appendEntry(entry);
                        }
                    }

                    dbdate = rowDate;
                    int eventtype = result.getInt(1);
                    int eventyear = Integer.parseInt(dbdate.substring(0, 4), 10);
                    int eventmonth = Integer.parseInt(dbdate.substring(4, 6), 10);
                    int eventday = Integer.parseInt(dbdate.substring(6, 8), 10);
                    GregorianCalendar eventdate = new GregorianCalendar(eventyear, eventmonth - 1, eventday);
                    int intensity = result.getInt(2);
                    String notes = result.getString(3);
                    if (notes == null) notes = "";
                    double bbtVal = result.isNull(5) ? 0.0 : result.getDouble(5);
                    int cvxVal = result.isNull(6) ? 0 : result.getInt(6);

                    entry = new DayEntry();
                    entry.type = eventtype;
                    entry.date.setTime(eventdate.getTime());
                    entry.intensity = intensity > 0 ? intensity : 1;
                    entry.notes = notes;
                    entry.bbt = bbtVal;
                    entry.cervicalMucus = cvxVal;

                    symptoms = new ArrayList<>();
                    int sym = result.getInt(4);
                    if (sym != 0) {
                        symptoms.add(sym);
                    }

                    if (eventtype == DayEntry.PERIOD_START || eventtype == DayEntry.PERIOD_START_NOCALC) {
                        dayofcycle = 1;
                    } else {
                        dayofcycle++;
                    }
                } else {
                    int sym = result.getInt(4);
                    if (sym != 0 && !symptoms.contains(sym)) {
                        symptoms.add(sym);
                    }
                }
            }
        }

        if (entry != null) {
            entry.symptoms = symptoms;
            entry.dayofcycle = dayofcycle;
            if (hasAnyVisibleData(entry)) {
                appendEntry(entry);
            }
        }
    }

    private static boolean hasAnyVisibleData(DayEntry entry) {
        return entry.type != DayEntry.EMPTY
                || !entry.notes.isEmpty()
                || !entry.symptoms.isEmpty()
                || entry.bbt > 0.0
                || entry.cervicalMucus > 0;
    }

    int getEntryType(GregorianCalendar date) {
        DayEntry entry = getEntry(date);
        return entry != null ? entry.type : DayEntry.EMPTY;
    }

    @Nullable
    private DayEntry getEntry(int year, int month, int day) {
        return dayEntriesByDate.get(formatDateKey(year, month, day));
    }

    @Nullable
    DayEntry getEntry(GregorianCalendar date) {
        if (date == null) return null;
        return dayEntriesByDate.get(formatDateKey(date));
    }

    DayEntry getEntryWithDetails(int year, int month, int day) {
        DayEntry entry = getEntry(year, month, day);

        if (entry == null) {
            entry = new DayEntry();
            GregorianCalendar date = new GregorianCalendar(year, month - 1, day);
            entry.date.setTime(date.getTime());
        }

        String dateKey = formatDateKey(year, month, day);

        try (Cursor c = db.rawQuery(
                "select eventtemp, eventcvx from data where eventdate = ?", new String[]{dateKey})) {
            if (c.moveToNext()) {
                entry.bbt = c.isNull(0) ? 0.0 : c.getDouble(0);
                entry.cervicalMucus = c.isNull(1) ? 0 : c.getInt(1);
            }
        }

        try (Cursor resultNotes = db.rawQuery(
                "select content from notes where eventdate = ?", new String[]{dateKey})) {
            if (resultNotes.moveToNext()) {
                String n = resultNotes.getString(0);
                entry.notes = n != null ? n : "";
            } else {
                entry.notes = "";
            }
        }

        List<Integer> symptoms = new ArrayList<>();
        try (Cursor resultSymptoms = db.rawQuery(
                "select symptom from symptoms where eventdate = ?", new String[]{dateKey})) {
            while (resultSymptoms.moveToNext()) {
                int s = resultSymptoms.getInt(0);
                if (s != 0 && !symptoms.contains(s)) {
                    symptoms.add(s);
                }
            }
        }
        entry.symptoms = symptoms;

        return entry;
    }

    @SuppressLint("DefaultLocale")
    void addEntryDetails(DayEntry entry) {
        String dateString = formatDateKey(entry.date);
        String notes = entry.notes != null ? entry.notes : "";
        boolean isConfirmedPeriod = DayEntry.isConfirmedPeriodType(entry.type);
        boolean hasBbtOrMucus = entry.bbt > 0.0 || entry.cervicalMucus > 0;

        db.beginTransaction();
        try {
            db.execSQL("delete from notes where eventdate = ?", new Object[]{dateString});
            db.execSQL("delete from symptoms where eventdate = ?", new Object[]{dateString});

            if (!isConfirmedPeriod && notes.isEmpty() && entry.symptoms.isEmpty() && !hasBbtOrMucus) {
                db.execSQL("delete from data where eventdate = ?", new Object[]{dateString});
            } else {
                boolean addNew;
                try (Cursor result = db.rawQuery(
                        "select eventtype from data where eventdate = ?", new String[]{dateString})) {
                    addNew = !result.moveToNext();
                }
                if (addNew) {
                    int insertType = isConfirmedPeriod ? entry.type : DayEntry.EMPTY;
                    db.execSQL(
                            "insert into data (eventdate, eventtype, eventcvx, eventtemp, intensity) values (?, ?, ?, ?, ?)",
                            new Object[]{
                                    dateString,
                                    insertType,
                                    entry.cervicalMucus,
                                    entry.bbt > 0.0 ? entry.bbt : null,
                                    isConfirmedPeriod ? entry.intensity : 0
                            });
                } else {
                    if (isConfirmedPeriod) {
                        db.execSQL(
                                "update data set intensity = ?, eventcvx = ?, eventtemp = ? where eventdate = ?",
                                new Object[]{
                                        entry.intensity,
                                        entry.cervicalMucus,
                                        entry.bbt > 0.0 ? entry.bbt : null,
                                        dateString
                                });
                    } else {
                        db.execSQL(
                                "update data set eventcvx = ?, eventtemp = ? where eventdate = ?",
                                new Object[]{
                                        entry.cervicalMucus,
                                        entry.bbt > 0.0 ? entry.bbt : null,
                                        dateString
                                });
                    }
                }

                if (!notes.isEmpty()) {
                    db.execSQL(
                            "insert into notes (eventdate, content) values (?, ?)",
                            new Object[]{dateString, notes});
                }

                for (int symptomId : entry.symptoms) {
                    db.execSQL(
                            "insert into symptoms (eventdate, symptom) values (?, ?)",
                            new Object[]{dateString, symptomId});
                }
            }

            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /**
     * Count frequency of symptoms recorded within the past {@code daysBack} days (for medical summary).
     */
    @NonNull
    HashMap<Integer, Integer> getRecentSymptomFrequencies(int daysBack) {
        HashMap<Integer, Integer> freq = new HashMap<>();
        GregorianCalendar cutoff = new GregorianCalendar();
        cutoff.add(Calendar.DATE, -daysBack);
        String cutoffKey = formatDateKey(cutoff);

        try (Cursor c = db.rawQuery(
                "select symptom, count(*) from symptoms where eventdate >= ? group by symptom order by count(*) desc",
                new String[]{cutoffKey})) {
            while (c.moveToNext()) {
                int sym = c.getInt(0);
                int cnt = c.getInt(1);
                if (sym > 0 && cnt > 0) {
                    freq.put(sym, cnt);
                }
            }
        }
        return freq;
    }

    @NonNull
    List<CustomSymptomManager.CustomTag> getCustomTags() {
        return CustomSymptomManager.parseCustomTags(
                getOption(CustomSymptomManager.OPTION_CUSTOM_SYMPTOMS, ""));
    }

    void saveCustomTags(@NonNull List<CustomSymptomManager.CustomTag> tags) {
        setOption(CustomSymptomManager.OPTION_CUSTOM_SYMPTOMS,
                CustomSymptomManager.serializeCustomTags(tags));
    }

    @NonNull
    Set<Integer> getPinnedSymptomIds() {
        return CustomSymptomManager.parsePinnedIds(
                getOption(CustomSymptomManager.OPTION_PINNED_SYMPTOMS, ""));
    }

    void savePinnedSymptomIds(@NonNull Set<Integer> ids) {
        setOption(CustomSymptomManager.OPTION_PINNED_SYMPTOMS,
                CustomSymptomManager.serializePinnedIds(ids));
    }

    private String getOption(String name, String defaultvalue) {
        String value = defaultvalue;
        try (Cursor result = db.rawQuery("select value from options where name = ?", new String[]{name})) {
            if (result.moveToNext()) {
                value = result.getString(0);
            }
        }
        return value;
    }

    private int getOption(String name, int defaultvalue) {
        int value = defaultvalue;
        try (Cursor result = db.rawQuery("select value from options where name = ?", new String[]{name})) {
            if (result.moveToNext()) {
                try {
                    value = Integer.parseInt(result.getString(0));
                } catch (NumberFormatException ignored) {
                    value = result.getInt(0);
                }
            }
        }
        return value;
    }

    private boolean getOption(String name, boolean defaultvalue) {
        boolean value = defaultvalue;
        try (Cursor result = db.rawQuery("select value from options where name = ?", new String[]{name})) {
            if (result.moveToNext()) {
                String raw = result.getString(0);
                value = "1".equals(raw) || "true".equalsIgnoreCase(raw);
            }
        }
        return value;
    }

    public void setOption(String name, String value) {
        db.beginTransaction();
        try {
            db.execSQL("delete from options where name = ?", new String[]{name});
            db.execSQL("insert into options (name, value) values (?, ?)",
                    new String[]{name, value == null ? "" : value});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void setOption(String name, Integer value) {
        setOption(name, value.toString());
    }

    public void setOption(String name, boolean value) {
        setOption(name, value ? "1" : "0");
    }

    void restorePreferences() {
        int period_length = getOption("period_length", DEFAULT_PERIOD_LENGTH);
        int luteal_length = getOption("luteal_length", DEFAULT_LUTEAL_LENGTH);
        int startofweek = getOption("startofweek", DEFAULT_START_OF_WEEK);
        if (startofweek < 0 || startofweek > 6) {
            startofweek = DEFAULT_START_OF_WEEK;
        }
        int maximum_cycle_length = getOption("maximum_cycle_length", DEFAULT_CYCLE_LENGTH);
        int predicted_cycles = clampPredictedCycles(getOption("predicted_cycles", DEFAULT_PREDICTED_CYCLES));
        boolean direct_details = getOption("direct_details", DEFAULT_DIRECT_DETAILS);
        boolean show_cycle = getOption("show_cycle", DEFAULT_SHOW_CYCLE);
        boolean show_fertility = getOption("show_fertility", DEFAULT_SHOW_FERTILITY);
        boolean continuous_cycle_count = getOption("continuous_cycle_count", DEFAULT_CONTINUOUS_CYCLE_COUNT);
        boolean show_status_banner = getOption("show_status_banner", DEFAULT_SHOW_STATUS_BANNER);
        boolean show_lunar = getOption("show_lunar", DEFAULT_SHOW_LUNAR);
        boolean pause_prediction = getOption("pause_prediction", DEFAULT_PAUSE_PREDICTION);
        boolean reminder_period = getOption("reminder_period_enabled", false);
        int reminder_days = getOption("reminder_period_days_before", DEFAULT_REMINDER_DAYS_BEFORE);
        boolean reminder_ovulation = getOption("reminder_ovulation_enabled", false);
        boolean reminder_pill = getOption("reminder_pill_enabled", false);
        int reminder_hour = getOption("reminder_hour", DEFAULT_REMINDER_HOUR);
        int reminder_minute = getOption("reminder_minute", DEFAULT_REMINDER_MINUTE);
        boolean reminder_discreet = getOption("reminder_discreet", DEFAULT_REMINDER_DISCREET);
        boolean widget_discreet = getOption("widget_discreet", DEFAULT_WIDGET_DISCREET);
        String theme_mode = AppThemeManager.normalizeThemeMode(getOption("theme_mode", DEFAULT_THEME_MODE));
        String backup_uri = getOption("backup_uri", null);

        PreferenceUtils preferences = new PreferenceUtils(context);
        SharedPreferences.Editor editor = preferences.edit();

        editor.putString("period_length", Integer.toString(period_length));
        editor.putString("luteal_length", Integer.toString(luteal_length));
        editor.putString("startofweek", Integer.toString(startofweek));
        editor.putString("maximum_cycle_length", Integer.toString(maximum_cycle_length));
        editor.putString("predicted_cycles", Integer.toString(predicted_cycles));
        editor.putBoolean("direct_details", direct_details);
        editor.putBoolean("show_cycle", show_cycle);
        editor.putBoolean("show_fertility", show_fertility);
        editor.putBoolean("continuous_cycle_count", continuous_cycle_count);
        editor.putBoolean("show_status_banner", show_status_banner);
        editor.putBoolean("show_lunar", show_lunar);
        editor.putBoolean("pause_prediction", pause_prediction);
        editor.putBoolean("reminder_period_enabled", reminder_period);
        editor.putString("reminder_period_days_before", Integer.toString(reminder_days));
        editor.putBoolean("reminder_ovulation_enabled", reminder_ovulation);
        editor.putBoolean("reminder_pill_enabled", reminder_pill);
        editor.putString("reminder_hour", Integer.toString(reminder_hour));
        editor.putString("reminder_minute", Integer.toString(reminder_minute));
        editor.putBoolean("reminder_discreet", reminder_discreet);
        editor.putBoolean("widget_discreet", widget_discreet);
        editor.putString("theme_mode", theme_mode);
        if (backup_uri != null) {
            editor.putString("backup_uri", backup_uri);
        } else {
            editor.remove("backup_uri");
        }

        editor.apply();
    }

    boolean backupToUri(Context context, @Nullable Uri uri) {
        if (uri == null) return false;

        DocumentFile directory;
        try {
            directory = DocumentFile.fromTreeUri(context, uri);
        } catch (IllegalArgumentException | SecurityException e) {
            return false;
        }
        if (directory == null || !directory.isDirectory() || !directory.canWrite()) {
            return false;
        }

        byte[] payload;
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            try (GZIPOutputStream gzipOut = new GZIPOutputStream(buffer);
                 JsonWriter writer = new JsonWriter(new OutputStreamWriter(gzipOut, StandardCharsets.UTF_8))) {
                writeBackup(writer, this.db);
                writer.flush();
            }
            payload = buffer.toByteArray();
            if (payload.length == 0) return false;
        } catch (IOException | RuntimeException e) {
            return false;
        }

        boolean written = false;
        try {
            DocumentFile existing = directory.findFile(this.fileNameBackup);
            DocumentFile oldTemp = directory.findFile(this.fileNameBackupTemp);
            if (oldTemp != null) oldTemp.delete();

            if (existing == null) {
                DocumentFile created = directory.createFile("application/gzip", this.fileNameBackup);
                if (created == null) {
                    created = directory.createFile("application/octet-stream", this.fileNameBackup);
                }
                if (created != null) {
                    written = writeBytesToDocument(context, created.getUri(), payload, "wt");
                }
            } else {
                written = writeBytesToDocument(context, existing.getUri(), payload, "wt");
                if (!written) {
                    DocumentFile tempFile = directory.createFile("application/octet-stream", this.fileNameBackupTemp);
                    if (tempFile != null && writeBytesToDocument(context, tempFile.getUri(), payload, "wt")) {
                        existing.delete();
                        if (tempFile.renameTo(this.fileNameBackup)) {
                            written = true;
                        } else {
                            DocumentFile recreated = directory.createFile("application/octet-stream", this.fileNameBackup);
                            if (recreated != null && writeBytesToDocument(context, recreated.getUri(), payload, "wt")) {
                                tempFile.delete();
                                written = true;
                            }
                        }
                    } else if (tempFile != null) {
                        tempFile.delete();
                    }
                }
            }
        } catch (RuntimeException e) {
            return false;
        }

        if (!written) return false;

        cleanupLegacyBackupSubfolder(directory, context.getPackageName());
        if (!UPSTREAM_PACKAGE_NAME.equals(context.getPackageName())) {
            cleanupLegacyBackupSubfolder(directory, UPSTREAM_PACKAGE_NAME);
        }
        return true;
    }

    private boolean writeBytesToDocument(Context context, Uri uri, byte[] bytes, String mode) {
        try (OutputStream out = context.getContentResolver().openOutputStream(uri, mode)) {
            if (out == null) return false;
            out.write(bytes);
            out.flush();
            return true;
        } catch (IOException | SecurityException e) {
            return false;
        }
    }

    private void cleanupLegacyBackupSubfolder(DocumentFile directory, String subfolderName) {
        try {
            DocumentFile oldDir = directory.findFile(subfolderName);
            if (oldDir != null && oldDir.isDirectory()) {
                String dbFileName = new File(db.getPath()).getName();
                DocumentFile f1 = oldDir.findFile(dbFileName);
                if (f1 != null) f1.delete();
                DocumentFile f2 = oldDir.findFile(dbFileName + "-journal");
                if (f2 != null) f2.delete();
                DocumentFile f3 = oldDir.findFile("backup.json.gz");
                if (f3 != null) f3.delete();
                oldDir.delete();
            }
        } catch (RuntimeException ignored) {
        }
    }

    boolean restoreFromUri(Context context, @Nullable Uri uri) {
        if (uri == null) return false;

        DocumentFile directory;
        try {
            directory = DocumentFile.fromTreeUri(context, uri);
        } catch (IllegalArgumentException | SecurityException e) {
            return false;
        }
        if (directory == null || !directory.isDirectory() || !directory.canRead()) {
            return false;
        }

        DocumentFile sourceFileBackup = directory.findFile(this.fileNameBackup);
        if (sourceFileBackup == null) {
            DocumentFile sourceDirectory = findLegacyBackupSubfolder(directory, context.getPackageName());
            if (sourceDirectory != null) {
                File destinationFile = new File(db.getPath());
                String destinationFileName = destinationFile.getName();
                DocumentFile sourceDbFile = sourceDirectory.findFile(destinationFileName);
                if (sourceDbFile != null) {
                    return restoreLegacySqliteBackup(context, sourceDirectory, sourceDbFile, destinationFile, uri);
                }
                sourceFileBackup = sourceDirectory.findFile("backup.json.gz");
            }
        }

        if (sourceFileBackup == null) return false;

        try (InputStream sourceStream = context.getContentResolver().openInputStream(sourceFileBackup.getUri())) {
            if (sourceStream == null) return false;
            try (GZIPInputStream in = new GZIPInputStream(sourceStream);
                 JsonReader reader = new JsonReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                readBackupAtomic(reader, this.db);
            }
            setOption("backup_uri", uri.toString());
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    @Nullable
    private DocumentFile findLegacyBackupSubfolder(DocumentFile directory, String currentPkg) {
        DocumentFile sub = directory.findFile(currentPkg);
        if (sub != null && sub.isDirectory()) return sub;
        if (!UPSTREAM_PACKAGE_NAME.equals(currentPkg)) {
            DocumentFile upstreamSub = directory.findFile(UPSTREAM_PACKAGE_NAME);
            if (upstreamSub != null && upstreamSub.isDirectory()) return upstreamSub;
        }
        return null;
    }

    private boolean restoreLegacySqliteBackup(
            Context context,
            DocumentFile sourceDirectory,
            DocumentFile sourceDbFile,
            File destinationFile,
            Uri backupTreeUri
    ) {
        boolean result = false;
        String dbPath = db.getPath();
        db.close();

        try (InputStream sourceStream = context.getContentResolver().openInputStream(sourceDbFile.getUri());
             FileOutputStream destinationStream = new FileOutputStream(destinationFile)) {
            if (sourceStream != null) {
                byte[] buffer = new byte[8192];
                int bytesRead;
                while ((bytesRead = sourceStream.read(buffer)) != -1) {
                    destinationStream.write(buffer, 0, bytesRead);
                }
                result = true;
            }
        } catch (IOException | SecurityException ignored) {
            result = false;
        }

        File destinationFileJournal = new File(dbPath + "-journal");
        String journalName = destinationFile.getName() + "-journal";
        DocumentFile sourceFileJournal = sourceDirectory.findFile(journalName);
        if (result && sourceFileJournal != null) {
            try (InputStream sourceStreamJournal = context.getContentResolver().openInputStream(sourceFileJournal.getUri());
                 FileOutputStream destinationStreamJournal = new FileOutputStream(destinationFileJournal)) {
                if (sourceStreamJournal != null) {
                    byte[] buffer = new byte[8192];
                    int bytesRead;
                    while ((bytesRead = sourceStreamJournal.read(buffer)) != -1) {
                        destinationStreamJournal.write(buffer, 0, bytesRead);
                    }
                }
            } catch (IOException | SecurityException ignored) {
                result = false;
            }
        } else if (destinationFileJournal.exists()) {
            //noinspection ResultOfMethodCallIgnored
            destinationFileJournal.delete();
        }

        open();
        if (result) {
            setOption("backup_uri", backupTreeUri.toString());
        }
        return result;
    }

    boolean exportCsvToUri(@NonNull Context context, @NonNull Uri targetUri) {
        loadCalculatedData();
        if (dayEntries.isEmpty()) return false;

        Resources res = context.getResources();
        List<CustomSymptomManager.CustomTag> customTags = getCustomTags();
        String[] mucusLabels = res.getStringArray(R.array.list_cervical_mucus);

        int totalCols = SymptomCatalog.ITEMS.length + customTags.size();
        int[] symptomIds = new int[totalCols];
        String[] symptomHeaders = new String[totalCols];
        for (int i = 0; i < SymptomCatalog.ITEMS.length; i++) {
            symptomIds[i] = SymptomCatalog.ITEMS[i].id;
            symptomHeaders[i] = res.getString(SymptomCatalog.ITEMS[i].labelRes);
        }
        for (int i = 0; i < customTags.size(); i++) {
            symptomIds[SymptomCatalog.ITEMS.length + i] = customTags.get(i).id;
            symptomHeaders[SymptomCatalog.ITEMS.length + i] = customTags.get(i).name;
        }

        List<CsvExportFormatter.ExportRow> rows = new ArrayList<>(dayEntries.size());
        for (DayEntry e : dayEntries) {
            String isoDate = CsvExportFormatter.formatIsoDate(
                    e.date.get(GregorianCalendar.YEAR),
                    e.date.get(GregorianCalendar.MONTH) + 1,
                    e.date.get(GregorianCalendar.DAY_OF_MONTH));
            int intensity = DayEntry.isConfirmedPeriodType(e.type) ? e.intensity : 0;
            String mucusLabel = (e.cervicalMucus > 0 && e.cervicalMucus < mucusLabels.length)
                    ? mucusLabels[e.cervicalMucus]
                    : "";
            rows.add(new CsvExportFormatter.ExportRow(
                    isoDate,
                    e.type,
                    getLocalizedTypeLabel(res, e.type),
                    e.dayofcycle,
                    intensity,
                    e.bbt,
                    mucusLabel,
                    e.notes,
                    e.symptoms
            ));
        }

        String csv = CsvExportFormatter.format(rows, symptomIds, symptomHeaders);
        return writeBytesToDocument(context, targetUri, csv.getBytes(StandardCharsets.UTF_8), "wt");
    }

    @NonNull
    private static String getLocalizedTypeLabel(@NonNull Resources res, int type) {
        switch (type) {
            case DayEntry.PERIOD_START:
                return res.getString(R.string.label_period_started);
            case DayEntry.PERIOD_START_NOCALC:
                return res.getString(R.string.label_period_started_nocalc);
            case DayEntry.PERIOD_CONFIRMED:
                return res.getString(R.string.label_period);
            case DayEntry.PERIOD_PREDICTED:
                return res.getString(R.string.label_period_predicted);
            case DayEntry.FERTILITY_PREDICTED:
            case DayEntry.FERTILITY_FUTURE:
                return res.getString(R.string.label_fertile);
            case DayEntry.OVULATION_PREDICTED:
            case DayEntry.OVULATION_FUTURE:
                return res.getString(R.string.label_ovulation);
            case DayEntry.INFERTILE_PREDICTED:
            case DayEntry.INFERTILE_FUTURE:
                return res.getString(R.string.label_infertile);
            case DayEntry.FERTILITY_STANDARD_PREDICTED:
            case DayEntry.FERTILITY_STANDARD_FUTURE:
                return res.getString(R.string.label_fertile_standard);
            default:
                return "";
        }
    }

    private void writeBackup(final JsonWriter writer, final SQLiteDatabase db) throws IOException {
        writer.beginArray();
        writer.beginObject();
        writer.name("version").value(PeriodicalDataOpenHelper.DATABASE_VERSION);
        writer.endObject();
        writeTable(writer, db, "data", new String[]{"eventtype", "eventdate", "eventcvx", "eventtemp", "intensity"});
        writeTable(writer, db, "options", new String[]{"name", "value"});
        writeTable(writer, db, "notes", new String[]{"eventdate", "content"});
        writeTable(writer, db, "symptoms", new String[]{"eventdate", "symptom"});
        writer.endArray();
    }

    private void writeTable(final JsonWriter writer, final SQLiteDatabase db, String tableName, String[] fieldList) throws IOException {
        writer.beginObject();
        writer.name(tableName);
        writer.beginArray();
        DatabaseHelper.iterateOverCursor(db.query(tableName, null, null, null, null, null, null), new Function<Cursor, Void>() {
            @SuppressLint("Range")
            @Override
            public Void apply(Cursor cursor) {
                try {
                    writer.beginObject();
                    for (String field : fieldList) {
                        int colIdx = cursor.getColumnIndex(field);
                        String fieldValue = colIdx >= 0 ? cursor.getString(colIdx) : "";
                        if (fieldValue == null) fieldValue = "";
                        writer.name(field).value(fieldValue);
                    }
                    writer.endObject();
                    return null;
                } catch (IOException e) {
                    throw new RuntimeException(e);
                }
            }
        });
        writer.endArray();
        writer.endObject();
    }

    private void readBackupAtomic(final JsonReader reader, final SQLiteDatabase db) throws IOException {
        db.beginTransaction();
        try {
            reader.beginArray();
            reader.beginObject();
            String versionKey = reader.nextName();
            if (!"version".equals(versionKey)) {
                throw new IOException("Invalid backup header");
            }
            int version = reader.nextInt();
            if (version != 6) {
                throw new IOException("Version of this backup is not supported");
            }
            reader.endObject();

            boolean restoredAnyTable = false;
            while (reader.hasNext()) {
                reader.beginObject();
                String tableName = reader.nextName();
                switch (tableName) {
                    case "data":
                        readTableInTransaction(reader, db, "data",
                                new String[]{"eventtype", "eventdate", "eventcvx", "eventtemp", "intensity"});
                        restoredAnyTable = true;
                        break;
                    case "options":
                        readTableInTransaction(reader, db, "options",
                                new String[]{"name", "value"});
                        restoredAnyTable = true;
                        break;
                    case "notes":
                        readTableInTransaction(reader, db, "notes",
                                new String[]{"eventdate", "content"});
                        restoredAnyTable = true;
                        break;
                    case "symptoms":
                        readTableInTransaction(reader, db, "symptoms",
                                new String[]{"eventdate", "symptom"});
                        restoredAnyTable = true;
                        break;
                    default:
                        reader.skipValue();
                        break;
                }
                reader.endObject();
            }
            reader.endArray();

            if (!restoredAnyTable) {
                throw new IOException("Backup contained no recognized tables");
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private void readTableInTransaction(
            final JsonReader reader,
            final SQLiteDatabase db,
            String tableName,
            String[] allowedFields
    ) throws IOException {
        Set<String> allowedSet = new HashSet<>(Arrays.asList(allowedFields));
        db.execSQL("delete from " + tableName);
        reader.beginArray();
        while (reader.hasNext()) {
            reader.beginObject();
            StringBuilder statementFields = new StringBuilder();
            StringBuilder statementPlaceholders = new StringBuilder();
            ArrayList<String> statementValues = new ArrayList<>();
            while (reader.hasNext()) {
                String jsonFieldName = reader.nextName();
                if (!allowedSet.contains(jsonFieldName)) {
                    reader.skipValue();
                    continue;
                }
                String jsonFieldValue = reader.nextString();
                if (statementFields.length() > 0) {
                    statementFields.append(",");
                    statementPlaceholders.append(",");
                }
                statementFields.append(jsonFieldName);
                statementPlaceholders.append("?");
                statementValues.add(jsonFieldValue);
            }
            reader.endObject();

            if (statementValues.isEmpty()) continue;
            String statement = "insert into " + tableName
                    + " (" + statementFields + ") values ("
                    + statementPlaceholders + ")";
            db.execSQL(statement, statementValues.toArray());
        }
        reader.endArray();
    }
}
