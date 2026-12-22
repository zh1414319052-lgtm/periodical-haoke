/*
 * Periodical main activity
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
import android.app.Activity;
import android.app.backup.BackupManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.GestureDetector;
import android.view.GestureDetector.SimpleOnGestureListener;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ViewFlipper;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;

import com.google.android.material.navigation.NavigationView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static de.arnowelzel.android.periodical.PeriodicalDatabase.DayEntry.PERIOD_CONFIRMED;
import static de.arnowelzel.android.periodical.PeriodicalDatabase.DayEntry.PERIOD_START;
import static de.arnowelzel.android.periodical.PeriodicalDatabase.DayEntry.PERIOD_START_NOCALC;

/**
 * The main activity of the app
 */
public class MainActivityApp extends BaseLocaleActivity
        implements NavigationView.OnNavigationItemSelectedListener {
    private final int[] calButtonIds = {R.id.cal01, R.id.cal02, R.id.cal03,
            R.id.cal04, R.id.cal05, R.id.cal06, R.id.cal07, R.id.cal08,
            R.id.cal09, R.id.cal10, R.id.cal11, R.id.cal12, R.id.cal13,
            R.id.cal14, R.id.cal15, R.id.cal16, R.id.cal17, R.id.cal18,
            R.id.cal19, R.id.cal20, R.id.cal21, R.id.cal22, R.id.cal23,
            R.id.cal24, R.id.cal25, R.id.cal26, R.id.cal27, R.id.cal28,
            R.id.cal29, R.id.cal30, R.id.cal31, R.id.cal32, R.id.cal33,
            R.id.cal34, R.id.cal35, R.id.cal36, R.id.cal37, R.id.cal38,
            R.id.cal39, R.id.cal40, R.id.cal41, R.id.cal42};
    private final int[] calButtonIds_2 = {R.id.cal01_2, R.id.cal02_2, R.id.cal03_2,
            R.id.cal04_2, R.id.cal05_2, R.id.cal06_2, R.id.cal07_2,
            R.id.cal08_2, R.id.cal09_2, R.id.cal10_2, R.id.cal11_2,
            R.id.cal12_2, R.id.cal13_2, R.id.cal14_2, R.id.cal15_2,
            R.id.cal16_2, R.id.cal17_2, R.id.cal18_2, R.id.cal19_2,
            R.id.cal20_2, R.id.cal21_2, R.id.cal22_2, R.id.cal23_2,
            R.id.cal24_2, R.id.cal25_2, R.id.cal26_2, R.id.cal27_2,
            R.id.cal28_2, R.id.cal29_2, R.id.cal30_2, R.id.cal31_2,
            R.id.cal32_2, R.id.cal33_2, R.id.cal34_2, R.id.cal35_2,
            R.id.cal36_2, R.id.cal37_2, R.id.cal38_2, R.id.cal39_2,
            R.id.cal40_2, R.id.cal41_2, R.id.cal42_2};

    private static final String STATE_MONTH = "month";
    private static final String STATE_YEAR = "year";

    private GestureDetector gestureDetector;
    private int viewCurrent = R.id.calendar;
    private int monthCurrent, yearCurrent;
    private int firstDayOfWeek;

    private PeriodicalDatabase dbMain;
    private final ExecutorService storageExecutor = Executors.newSingleThreadExecutor();
    private volatile boolean storageOpInProgress = false;
    private boolean navigationDrawerActive = false;

    private ActivityResultLauncher<Intent> pickDateResultLauncher;
    private ActivityResultLauncher<Intent> setOptionsResultLauncher;
    private ActivityResultLauncher<Intent> detailsResultLauncher;
    private ActivityResultLauncher<Intent> setOptionsResultStorageAccessSelectBackup;
    private ActivityResultLauncher<Intent> setOptionsResultStorageAccessSelectRestore;
    private ActivityResultLauncher<Intent> exportCsvResultLauncher;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final Context appContext = getApplicationContext();
        assert appContext != null;

        setContentView(R.layout.activity_main);

        View rootMain = findViewById(R.id.root_main);
        View headerBar = findViewById(R.id.header_bar);
        View mainView = findViewById(R.id.mainview);
        applySystemBarInsets(rootMain, headerBar, mainView);

        DrawerLayout drawer = findViewById(R.id.drawer_layout);
        drawer.setScrimColor(ContextCompat.getColor(this, R.color.colorDrawerScrim));

        View buttonMenu = findViewById(R.id.buttonMenu);
        if (buttonMenu != null) {
            buttonMenu.setOnClickListener(v -> drawer.openDrawer(GravityCompat.START));
            AnimationHelper.attachTactilePress(buttonMenu);
        }

        View buttonInfo = findViewById(R.id.buttoninfo);
        if (buttonInfo != null) {
            buttonInfo.setOnClickListener(this::showInfo);
            AnimationHelper.attachTactilePress(buttonInfo);
        }

        View buttonPrev = findViewById(R.id.buttonprev);
        if (buttonPrev != null) {
            buttonPrev.setOnClickListener(this::goPrev);
        }
        View buttonNext = findViewById(R.id.buttonnext);
        if (buttonNext != null) {
            buttonNext.setOnClickListener(this::goNext);
        }
        View buttonToday = findViewById(R.id.buttontoday);
        if (buttonToday != null) {
            buttonToday.setOnClickListener(this::goCurrent);
            AnimationHelper.attachTactilePress(buttonToday);
        }
        View statusBannerCard = findViewById(R.id.statusBannerCard);
        if (statusBannerCard != null) {
            statusBannerCard.setOnClickListener(this::showInfo);
            AnimationHelper.attachTactilePress(statusBannerCard);
        }
        View buttonLogToday = findViewById(R.id.buttonLogToday);
        if (buttonLogToday != null) {
            buttonLogToday.setOnClickListener(v -> {
                GregorianCalendar now = new GregorianCalendar();
                showDetailsActivity(
                        now.get(Calendar.YEAR),
                        now.get(Calendar.MONTH) + 1,
                        now.get(Calendar.DAY_OF_MONTH)
                );
            });
            AnimationHelper.attachTactilePress(buttonLogToday);
        }
        View buttonStatsBottom = findViewById(R.id.buttonStatsBottom);
        if (buttonStatsBottom != null) {
            buttonStatsBottom.setOnClickListener(this::showInfo);
            AnimationHelper.attachTactilePress(buttonStatsBottom);
        }

        drawer.addDrawerListener(new DrawerLayout.DrawerListener() {
            @Override
            public void onDrawerSlide(@NonNull View drawerView, float slideOffset) {
                navigationDrawerActive = true;
            }

            @Override
            public void onDrawerOpened(@NonNull View drawerView) {
                navigationDrawerActive = true;
            }

            @Override
            public void onDrawerClosed(@NonNull View drawerView) {
                navigationDrawerActive = false;
            }

            @Override
            public void onDrawerStateChanged(int newState) {
            }
        });

        NavigationView navigationView = findViewById(R.id.nav_view);
        navigationView.setNavigationItemSelectedListener(this);
        if (navigationView.getHeaderCount() > 0) {
            View headerView = navigationView.getHeaderView(0);
            TextView navSub = headerView.findViewById(R.id.navHeaderSubtitle);
            if (navSub != null) {
                navSub.setText(String.format(Locale.US, "Periodical · %s", BuildConfig.VERSION_NAME));
            }
        }

        gestureDetector = new GestureDetector(this, new CalendarGestureDetector());
        setupCalendarLongClickListeners();

        dbMain = new PeriodicalDatabase(appContext);
        dbMain.restorePreferences();

        if (savedInstanceState == null) {
            initMonth();
        } else {
            monthCurrent = savedInstanceState.getInt(STATE_MONTH);
            yearCurrent = savedInstanceState.getInt(STATE_YEAR);
        }

        dbMain.loadCalculatedData();

        pickDateResultLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        handleActivityResultPickDate(result.getData());
                    }
                });
        setOptionsResultLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> loadOptions());
        detailsResultLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> updateCalendarView());
        setOptionsResultStorageAccessSelectBackup = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK) {
                        handleActivityResultStorageAccessSelectBackup(result.getData());
                    }
                });
        setOptionsResultStorageAccessSelectRestore = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK) {
                        handleActivityResultStorageAccessSelectRestore(result.getData());
                    }
                });
        exportCsvResultLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri targetUri = result.getData().getData();
                        if (targetUri != null) {
                            runCsvExportAsync(targetUri);
                        }
                    }
                });

        getSupportFragmentManager().setFragmentResultListener(
                BackupConfirmationDialogFragment.RESULT_BUNDLE_KEY,
                this,
                (requestKey, bundle) -> handleBackupConfirmation(
                        bundle.getInt(BackupConfirmationDialogFragment.RESULT_CHOICE)));
        getSupportFragmentManager().setFragmentResultListener(
                BackupSelectLocationDialogFragment.RESULT_BUNDLE_KEY,
                this,
                (requestKey, bundle) -> handleBackupSelectLocation(
                        bundle.getInt(BackupSelectLocationDialogFragment.RESULT_CHOICE)));
        getSupportFragmentManager().setFragmentResultListener(
                RestoreConfirmationDialogFragment.RESULT_BUNDLE_KEY,
                this,
                (requestKey, bundle) -> handleRestoreConfirmation(
                        bundle.getInt(RestoreConfirmationDialogFragment.RESULT_CHOICE)));
        getSupportFragmentManager().setFragmentResultListener(
                RestoreSelectLocationDialogFragment.RESULT_BUNDLE_KEY,
                this,
                (requestKey, bundle) -> handleRestoreSelectLocation(
                        bundle.getInt(RestoreSelectLocationDialogFragment.RESULT_CHOICE)));
        getSupportFragmentManager().setFragmentResultListener(
                EditCalendarEntryDialogFragment.RESULT_BUNDLE_KEY,
                this,
                (requestKey, bundle) -> handleEditCalendarEntry(
                        bundle.getInt(EditCalendarEntryDialogFragment.RESULT_TYPE),
                        bundle.getInt(EditCalendarEntryDialogFragment.RESULT_CHOICE),
                        bundle.getInt(EditCalendarEntryDialogFragment.RESULT_YEAR),
                        bundle.getInt(EditCalendarEntryDialogFragment.RESULT_MONTH),
                        bundle.getInt(EditCalendarEntryDialogFragment.RESULT_DAY)));
    }

    /**
     * Long-pressing any visible calendar date jumps straight into DetailsActivity.
     */
    private void setupCalendarLongClickListeners() {
        View.OnLongClickListener listener = v -> {
            int day = resolveDayForButton(v);
            if (day >= 1 && day <= 31) {
                showDetailsActivity(yearCurrent, monthCurrent, day);
                return true;
            }
            return false;
        };
        for (int id : calButtonIds) {
            View cell = findViewById(id);
            if (cell != null) cell.setOnLongClickListener(listener);
        }
        for (int id : calButtonIds_2) {
            View cell = findViewById(id);
            if (cell != null) cell.setOnLongClickListener(listener);
        }
    }

    private int resolveDayForButton(View v) {
        if (v == null || v.getVisibility() != View.VISIBLE) {
            return -1;
        }
        int idButton = v.getId();
        int[] activeButtonIds = (viewCurrent == R.id.calendar) ? this.calButtonIds : calButtonIds_2;
        for (int i = 0; i < 42; i++) {
            if (activeButtonIds[i] == idButton) {
                return i - firstDayOfWeek + 2;
            }
        }
        return -1;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!isFinishing() && !isDestroyed()) {
            calendarUpdate();
            if (!PrivacyLockManager.shouldRequireUnlock(this)) {
                HaokeUpdateManager.onHomeForegroundSettled(this);
            }
        }
    }

    @Override
    protected void onPause() {
        HaokeUpdateManager.cancelForegroundWork();
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_MONTH, monthCurrent);
        outState.putInt(STATE_YEAR, yearCurrent);
    }

    @Override
    protected void onDestroy() {
        HaokeUpdateManager.cancelForegroundWork();
        storageExecutor.shutdown();
        if (dbMain != null) {
            dbMain.close();
        }
        super.onDestroy();
    }

    @Override
    public boolean onNavigationItemSelected(@NonNull MenuItem item) {
        DrawerLayout drawer = findViewById(R.id.drawer_layout);
        drawer.closeDrawer(GravityCompat.START);

        int id = item.getItemId();
        if (id == R.id.list) {
            showList();
        } else if (id == R.id.listdetails) {
            showListDetails();
        } else if (id == R.id.help) {
            showHelp();
        } else if (id == R.id.about) {
            showAbout();
        } else if (id == R.id.copy) {
            doBackup();
        } else if (id == R.id.restore) {
            doRestore();
        } else if (id == R.id.export_csv) {
            doExportCsv();
        } else if (id == R.id.options) {
            showOptions();
        } else if (id == R.id.check_update) {
            HaokeUpdateManager.checkManually(this);
        } else if (id == R.id.exit) {
            finishAndRemoveTask();
        }

        return true;
    }

    private void showHelp() {
        startActivity(new Intent(MainActivityApp.this, HelpActivity.class));
    }

    private void showAbout() {
        startActivity(new Intent(MainActivityApp.this, AboutActivity.class));
    }

    private void showList() {
        pickDateResultLauncher.launch(new Intent(MainActivityApp.this, ListActivity.class));
    }

    private void showListDetails() {
        pickDateResultLauncher.launch(new Intent(MainActivityApp.this, ListDetailsActivity.class));
    }

    private void showOptions() {
        setOptionsResultLauncher.launch(new Intent(MainActivityApp.this, SettingsActivity.class));
    }

    private String formatShortMonthDay(GregorianCalendar date) {
        if (date == null) {
            return "—";
        }
        if (AppLocaleManager.isChinese(this)) {
            return String.format(Locale.CHINA, "%d月%d日",
                    date.get(Calendar.MONTH) + 1, date.get(Calendar.DAY_OF_MONTH));
        }
        return new SimpleDateFormat("MMM d", Locale.US).format(date.getTime());
    }

    private void updateStatusBanner(PreferenceUtils preferences) {
        View bannerCard = findViewById(R.id.statusBannerCard);
        if (bannerCard == null) return;

        boolean showBanner = preferences.getBoolean("show_status_banner", true);
        if (!showBanner) {
            bannerCard.setVisibility(View.GONE);
            return;
        }
        bannerCard.setVisibility(View.VISIBLE);

        CycleRingView ringView = findViewById(R.id.cycleRingView);
        TextView headlineView = findViewById(R.id.statusHeadline);
        TextView subtitleView = findViewById(R.id.statusSubtitle);

        CycleStatusSummary summary = dbMain.getTodayStatusSummary();
        int avg = dbMain.cycleAverage > 0 ? dbMain.cycleAverage : 28;
        String unitDay = getString(R.string.hero_unit_day);

        String ringNum;
        String ringUnit;
        float ringProgress;
        String headline;
        String subtitle;

        switch (summary.state) {
            case CycleStatusSummary.STATE_PAUSED:
                ringNum = "||";
                ringUnit = "";
                ringProgress = 0f;
                headline = getString(R.string.hero_headline_paused);
                subtitle = getString(R.string.hero_sub_paused);
                break;
            case CycleStatusSummary.STATE_IN_PERIOD:
                ringNum = String.valueOf(summary.periodDay);
                ringUnit = unitDay;
                ringProgress = Math.min(1f, summary.cycleDay / (float) avg);
                headline = getString(R.string.hero_headline_period_day, summary.periodDay);
                subtitle = (dbMain.hasCycleStats && dbMain.cycleAverage > 0)
                        ? getString(R.string.hero_sub_period, summary.cycleDay, dbMain.cycleAverage)
                        : getString(R.string.hero_sub_period_no_avg, summary.cycleDay);
                break;
            case CycleStatusSummary.STATE_COUNTDOWN:
                ringNum = String.valueOf(summary.cycleDay);
                ringUnit = unitDay;
                ringProgress = Math.min(1f, summary.cycleDay / (float) avg);
                headline = getString(R.string.hero_headline_countdown, summary.daysUntilNextPeriod);
                subtitle = getString(R.string.hero_sub_countdown,
                        summary.cycleDay, formatShortMonthDay(summary.estimatedNextPeriodStart), avg);
                break;
            case CycleStatusSummary.STATE_DUE_TODAY:
                ringNum = String.valueOf(summary.cycleDay);
                ringUnit = unitDay;
                ringProgress = 1f;
                headline = getString(R.string.hero_headline_due_today);
                subtitle = getString(R.string.hero_sub_period, summary.cycleDay, avg);
                break;
            case CycleStatusSummary.STATE_DELAYED:
                ringNum = "+" + summary.daysDelayed;
                ringUnit = unitDay;
                ringProgress = 1f;
                headline = getString(R.string.hero_headline_delayed, summary.daysDelayed);
                subtitle = getString(R.string.hero_sub_period, summary.cycleDay, avg);
                break;
            case CycleStatusSummary.STATE_NEED_MORE:
                ringNum = String.valueOf(summary.cycleDay);
                ringUnit = unitDay;
                ringProgress = Math.min(1f, summary.cycleDay / 28f);
                headline = getString(R.string.hero_headline_need_more, summary.cycleDay);
                subtitle = getString(R.string.hero_sub_need_more);
                break;
            case CycleStatusSummary.STATE_NO_DATA:
            default:
                ringNum = "—";
                ringUnit = "";
                ringProgress = 0f;
                headline = getString(R.string.hero_headline_no_data);
                subtitle = getString(R.string.hero_sub_no_data);
                break;
        }

        if (ringView != null) {
            ringView.setRingState(ringNum, ringUnit, ringProgress);
        }
        if (headlineView != null) {
            headlineView.setText(headline);
        }
        if (subtitleView != null) {
            subtitleView.setText(subtitle);
        }
    }

    private static int resolveBandGroup(PeriodicalDatabase.DayEntry entry, boolean showFertility) {
        if (entry == null) {
            return 0;
        }
        if (PeriodicalDatabase.DayEntry.isConfirmedPeriodType(entry.type)) {
            return 1;
        }
        if (entry.type == PeriodicalDatabase.DayEntry.PERIOD_PREDICTED) {
            return 2;
        }
        if (showFertility && (
                entry.type == PeriodicalDatabase.DayEntry.FERTILITY_PREDICTED
                        || entry.type == PeriodicalDatabase.DayEntry.FERTILITY_FUTURE
                        || entry.type == PeriodicalDatabase.DayEntry.FERTILITY_STANDARD_PREDICTED
                        || entry.type == PeriodicalDatabase.DayEntry.FERTILITY_STANDARD_FUTURE
                        || entry.type == PeriodicalDatabase.DayEntry.OVULATION_PREDICTED
                        || entry.type == PeriodicalDatabase.DayEntry.OVULATION_FUTURE
        )) {
            return 3;
        }
        return 0;
    }

    @SuppressWarnings("WrongConstant")
    @SuppressLint("DefaultLocale")
    private void calendarUpdate() {
        int[] calendarCells = (viewCurrent == R.id.calendar) ? calButtonIds : calButtonIds_2;

        PreferenceUtils preferences = new PreferenceUtils(this);
        int startOfWeek = preferences.getInt("startofweek", 1);
        if (startOfWeek < 0 || startOfWeek > 6) {
            startOfWeek = 1;
        }
        boolean showCycle = preferences.getBoolean("show_cycle", true);
        boolean showFertility = preferences.getBoolean("show_fertility", true);
        boolean showLunar = preferences.getBoolean("show_lunar", false);

        updateStatusBanner(preferences);

        int[] dayLabels = {
                R.string.main_calday_su,
                R.string.main_calday_mo,
                R.string.main_calday_tu,
                R.string.main_calday_we,
                R.string.main_calday_th,
                R.string.main_calday_fr,
                R.string.main_calday_sa
        };
        int[] dayDescriptions = {
                R.string.main_calday_su_description,
                R.string.main_calday_mo_description,
                R.string.main_calday_tu_description,
                R.string.main_calday_we_description,
                R.string.main_calday_th_description,
                R.string.main_calday_fr_description,
                R.string.main_calday_sa_description
        };
        int[][] dayIds = {
                {R.id.daylabel0_0, R.id.daylabel1_0},
                {R.id.daylabel0_1, R.id.daylabel1_1},
                {R.id.daylabel0_2, R.id.daylabel1_2},
                {R.id.daylabel0_3, R.id.daylabel1_3},
                {R.id.daylabel0_4, R.id.daylabel1_4},
                {R.id.daylabel0_5, R.id.daylabel1_5},
                {R.id.daylabel0_6, R.id.daylabel1_6}
        };

        int dayIndex = startOfWeek;
        for (int column = 0; column < 7; column++) {
            TextView view1 = findViewById(dayIds[column][0]);
            TextView view2 = findViewById(dayIds[column][1]);
            view1.setText(dayLabels[dayIndex]);
            view2.setText(dayLabels[dayIndex]);
            String desc = getString(dayDescriptions[dayIndex]);
            view1.setContentDescription(desc);
            view2.setContentDescription(desc);
            dayIndex = (dayIndex + 1) % 7;
        }

        GregorianCalendar cal = new GregorianCalendar(yearCurrent, monthCurrent - 1, 1);

        TextView displayDate = findViewById(R.id.displaydate);
        String formatted = AppLocaleManager.formatMonthYear(this, cal);
        displayDate.setText(formatted);
        displayDate.setContentDescription(formatted);

        firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK);
        int daysCount = cal.getActualMaximum(Calendar.DAY_OF_MONTH);

        firstDayOfWeek -= startOfWeek;
        if (firstDayOfWeek <= 0) {
            firstDayOfWeek += 7;
        }

        boolean needsRow6 = (firstDayOfWeek - 1 + daysCount) > 35;
        View row6Active = findViewById(viewCurrent == R.id.calendar ? R.id.rowcal3642 : R.id.rowcal3642_2);
        if (row6Active != null) {
            row6Active.setVisibility(needsRow6 ? View.VISIBLE : View.GONE);
        }

        GregorianCalendar calToday = new GregorianCalendar();
        int dayToday = calToday.get(GregorianCalendar.DATE);
        int monthToday = calToday.get(GregorianCalendar.MONTH) + 1;
        int yearToday = calToday.get(GregorianCalendar.YEAR);

        PeriodicalDatabase.DayEntry[] slotEntries = new PeriodicalDatabase.DayEntry[42];
        int[] slotDays = new int[42];
        int[] bandGroups = new int[42];

        for (int idx = 0; idx < 42; idx++) {
            int pos = idx + 1;
            if (pos >= firstDayOfWeek && pos < firstDayOfWeek + daysCount) {
                slotDays[idx] = pos - firstDayOfWeek + 1;
                PeriodicalDatabase.DayEntry entry = dbMain.getEntry(cal);
                slotEntries[idx] = entry;
                bandGroups[idx] = resolveBandGroup(entry, showFertility);
                cal.add(GregorianCalendar.DATE, 1);
            }
        }

        for (int idx = 0; idx < 42; idx++) {
            CalendarCell cell = findViewById(calendarCells[idx]);
            cell.setShowCycle(showCycle);
            cell.setShowFertility(showFertility);

            int day = slotDays[idx];
            if (day <= 0) {
                cell.setVisibility(View.INVISIBLE);
                cell.setDay(0);
                cell.setLunarLabel("");
                cell.setBandPosition(CalendarCell.BAND_NONE);
            } else {
                cell.setText(String.format(Locale.ENGLISH, "%d", day));
                cell.setVisibility(View.VISIBLE);
                cell.setLunarLabel(showLunar
                        ? ChineseLunarCalendar.getCompactLabel(yearCurrent, monthCurrent, day)
                        : "");

                int g = bandGroups[idx];
                if (g == 0) {
                    cell.setBandPosition(CalendarCell.BAND_NONE);
                } else {
                    int col = idx % 7;
                    boolean sameLeft = col > 0 && bandGroups[idx - 1] == g;
                    boolean sameRight = col < 6 && bandGroups[idx + 1] == g;
                    if (sameLeft && sameRight) {
                        cell.setBandPosition(CalendarCell.BAND_MIDDLE);
                    } else if (sameLeft) {
                        cell.setBandPosition(CalendarCell.BAND_END);
                    } else if (sameRight) {
                        cell.setBandPosition(CalendarCell.BAND_START);
                    } else {
                        cell.setBandPosition(CalendarCell.BAND_SINGLE);
                    }
                }

                PeriodicalDatabase.DayEntry entry = slotEntries[idx];
                boolean current = day == dayToday && monthCurrent == monthToday && yearCurrent == yearToday;

                cell.setYear(yearCurrent);
                cell.setMonth(monthCurrent);
                cell.setDay(day);
                cell.setCurrent(current);
                cell.setIntercourse(false);
                cell.setNotes(false);

                if (entry != null) {
                    cell.setType(entry.type);
                    cell.setDayofcycle(showCycle ? entry.dayofcycle : 0);
                    cell.setIntensity(entry.intensity);

                    for (int s : entry.symptoms) {
                        if (s == SymptomCatalog.ID_INTERCOURSE) {
                            cell.setIntercourse(true);
                        } else {
                            cell.setNotes(true);
                        }
                    }

                    if (!entry.notes.isEmpty() || entry.bbt > 0.0 || entry.cervicalMucus > 0) {
                        cell.setNotes(true);
                    }
                } else {
                    cell.setType(PeriodicalDatabase.DayEntry.EMPTY);
                    cell.setDayofcycle(0);
                    cell.setIntensity(0);
                }

                cell.updateContentDescription();
                cell.invalidate();
            }
        }
    }

    @SuppressWarnings({"UnusedParameters", "SameParameterValue"})
    public void goPrev(View v) {
        monthCurrent--;
        if (monthCurrent < 1) {
            monthCurrent = 12;
            yearCurrent--;
        }

        viewCurrent = (viewCurrent == R.id.calendar) ? R.id.calendar_2 : R.id.calendar;
        calendarUpdate();

        ViewFlipper flipper = findViewById(R.id.mainwidget);
        flipper.setInAnimation(AnimationHelper.inFromLeftAnimation());
        flipper.setOutAnimation(AnimationHelper.outToRightAnimation());
        flipper.showNext();
    }

    @SuppressWarnings({"UnusedParameters", "SameParameterValue"})
    public void goNext(View v) {
        monthCurrent++;
        if (monthCurrent > 12) {
            monthCurrent = 1;
            yearCurrent++;
        }

        viewCurrent = (viewCurrent == R.id.calendar) ? R.id.calendar_2 : R.id.calendar;
        calendarUpdate();

        ViewFlipper flipper = findViewById(R.id.mainwidget);
        flipper.setInAnimation(AnimationHelper.inFromRightAnimation());
        flipper.setOutAnimation(AnimationHelper.outToLeftAnimation());
        flipper.showPrevious();
    }

    @SuppressWarnings({"UnusedParameters", "SameParameterValue"})
    public void goCurrent(View v) {
        initMonth();
        calendarUpdate();
    }

    @SuppressWarnings({"UnusedParameters", "SameParameterValue"})
    public void showInfo(View v) {
        pickDateResultLauncher.launch(new Intent(MainActivityApp.this, InfoActivity.class));
    }

    private void initMonth() {
        Calendar cal = new GregorianCalendar();
        monthCurrent = cal.get(Calendar.MONTH) + 1;
        yearCurrent = cal.get(Calendar.YEAR);
    }

    private Intent createOpenDocumentTreeIntent() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        return intent;
    }

    private void launchDocumentTreePicker(ActivityResultLauncher<Intent> launcher) {
        try {
            PrivacyLockManager.suppressNextLockOnce();
            launcher.launch(createOpenDocumentTreeIntent());
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.storage_picker_unavailable, Toast.LENGTH_LONG).show();
        }
    }

    private void doBackup() {
        Uri uriBackup = getUriBackup(this);
        if (uriBackup != null) {
            new BackupConfirmationDialogFragment().show(
                    getSupportFragmentManager(), BackupConfirmationDialogFragment.TAG);
        } else {
            new BackupSelectLocationDialogFragment().show(
                    getSupportFragmentManager(), BackupSelectLocationDialogFragment.TAG);
        }
    }

    private void handleBackupConfirmation(int choice) {
        Uri uriBackup = getUriBackup(this);
        switch (choice) {
            case BackupConfirmationDialogFragment.CHOICE_OK:
                runBackupAsync(uriBackup);
                break;

            case BackupConfirmationDialogFragment.CHOICE_NEW_LOCATION:
                dbMain.setOption("backup_uri", "");
                dbMain.restorePreferences();
                doBackup();
                break;
        }
    }

    private void runBackupAsync(Uri uriBackup) {
        if (storageOpInProgress) return;
        storageOpInProgress = true;
        final Context appContext = getApplicationContext();
        storageExecutor.execute(() -> {
            boolean ok = false;
            try {
                ok = dbMain.backupToUri(appContext, uriBackup);
            } finally {
                storageOpInProgress = false;
            }
            final boolean resultOk = ok;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(this,
                        resultOk ? R.string.backup_finished : R.string.backup_failed,
                        resultOk ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
                if (!resultOk) {
                    launchDocumentTreePicker(setOptionsResultStorageAccessSelectBackup);
                }
            });
        });
    }

    private void handleBackupSelectLocation(int choice) {
        switch (choice) {
            case BackupSelectLocationDialogFragment.CHOICE_OK:
                launchDocumentTreePicker(setOptionsResultStorageAccessSelectBackup);
                break;
            case BackupSelectLocationDialogFragment.CHOICE_HELP:
                showHelp();
                break;
        }
    }

    private void doRestore() {
        Uri uriBackup = getUriBackup(this);
        if (uriBackup != null) {
            new RestoreConfirmationDialogFragment().show(
                    getSupportFragmentManager(), RestoreConfirmationDialogFragment.TAG);
        } else {
            new RestoreSelectLocationDialogFragment().show(
                    getSupportFragmentManager(), RestoreSelectLocationDialogFragment.TAG);
        }
    }

    private void handleRestoreConfirmation(int choice) {
        Uri uriBackup = getUriBackup(this);
        switch (choice) {
            case RestoreConfirmationDialogFragment.CHOICE_OK:
                runRestoreAsync(uriBackup);
                break;

            case RestoreConfirmationDialogFragment.CHOICE_NEW_LOCATION:
                dbMain.setOption("backup_uri", "");
                dbMain.restorePreferences();
                doRestore();
                break;
        }
    }

    private void runRestoreAsync(Uri uriBackup) {
        if (storageOpInProgress) return;
        storageOpInProgress = true;
        final Context appContext = getApplicationContext();
        storageExecutor.execute(() -> {
            boolean ok = false;
            try {
                ok = dbMain.restoreFromUri(appContext, uriBackup);
                if (ok) {
                    dbMain.restorePreferences();
                    dbMain.loadCalculatedData();
                }
            } finally {
                storageOpInProgress = false;
            }
            final boolean resultOk = ok;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (resultOk) {
                    AppThemeManager.applySavedTheme(this);
                    calendarUpdate();
                    ReminderScheduler.rescheduleAll(this);
                    PeriodicalWidgetProvider.requestUpdate(this);
                }
                Toast.makeText(this,
                        resultOk ? R.string.restore_finished : R.string.restore_failed,
                        resultOk ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
                if (!resultOk) {
                    launchDocumentTreePicker(setOptionsResultStorageAccessSelectRestore);
                }
            });
        });
    }

    private void handleRestoreSelectLocation(int choice) {
        switch (choice) {
            case RestoreSelectLocationDialogFragment.CHOICE_OK:
                launchDocumentTreePicker(setOptionsResultStorageAccessSelectRestore);
                break;
            case RestoreSelectLocationDialogFragment.CHOICE_HELP:
                showHelp();
                break;
        }
    }

    private void doExportCsv() {
        if (dbMain.dayEntries.isEmpty()) {
            Toast.makeText(this, R.string.export_csv_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        String stamp = new SimpleDateFormat("yyyyMMdd", Locale.ENGLISH).format(new Date());
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/csv");
        intent.putExtra(Intent.EXTRA_TITLE, "Periodical-export-" + stamp + ".csv");
        try {
            PrivacyLockManager.suppressNextLockOnce();
            exportCsvResultLauncher.launch(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.storage_picker_unavailable, Toast.LENGTH_LONG).show();
        }
    }

    private void runCsvExportAsync(@NonNull Uri targetUri) {
        if (storageOpInProgress) return;
        storageOpInProgress = true;
        final Context localizedContext = AppLocaleManager.wrapContext(getApplicationContext());
        storageExecutor.execute(() -> {
            boolean ok = false;
            try {
                ok = dbMain.exportCsvToUri(localizedContext, targetUri);
            } finally {
                storageOpInProgress = false;
            }
            final boolean resultOk = ok;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(this,
                        resultOk ? R.string.export_csv_finished : R.string.export_csv_failed,
                        Toast.LENGTH_SHORT).show();
            });
        });
    }

    public void handleCalendarButton(View v) {
        final int day = resolveDayForButton(v);
        if (day < 1 || day > 31) {
            return;
        }

        PreferenceUtils preferences = new PreferenceUtils(this);
        if (preferences.getBoolean("direct_details", false)) {
            showDetailsActivity(yearCurrent, monthCurrent, day);
        } else {
            final GregorianCalendar date = new GregorianCalendar(yearCurrent, monthCurrent - 1, day);
            int type = dbMain.getEntryType(date);
            if (type != PERIOD_START && type != PERIOD_START_NOCALC && type != PERIOD_CONFIRMED) {
                EditCalendarEntryDialogFragment.newInstance(
                        EditCalendarEntryDialogFragment.TYPE_ADD, yearCurrent, monthCurrent, day
                ).show(getSupportFragmentManager(), EditCalendarEntryDialogFragment.TAG);
            } else if (type == PERIOD_START || type == PERIOD_START_NOCALC) {
                EditCalendarEntryDialogFragment.newInstance(
                        EditCalendarEntryDialogFragment.TYPE_REMOVE_PERIOD, yearCurrent, monthCurrent, day
                ).show(getSupportFragmentManager(), EditCalendarEntryDialogFragment.TAG);
            } else {
                EditCalendarEntryDialogFragment.newInstance(
                        EditCalendarEntryDialogFragment.TYPE_REMOVE, yearCurrent, monthCurrent, day
                ).show(getSupportFragmentManager(), EditCalendarEntryDialogFragment.TAG);
            }
        }
    }

    private void handleEditCalendarEntry(int type, int choice, int year, int month, int day) {
        final GregorianCalendar date = new GregorianCalendar(year, month - 1, day);

        if (choice == EditCalendarEntryDialogFragment.CHOICE_DETAILS) {
            showDetailsActivity(year, month, day);
            return;
        }

        if (choice == EditCalendarEntryDialogFragment.CHOICE_OK) {
            if (type == EditCalendarEntryDialogFragment.TYPE_ADD) {
                dbMain.addPeriod(date);
                databaseChanged();
            } else if (type == EditCalendarEntryDialogFragment.TYPE_REMOVE
                    || type == EditCalendarEntryDialogFragment.TYPE_REMOVE_PERIOD) {
                dbMain.removePeriod(date);
                databaseChanged();
            }
        }
    }

    private void showDetailsActivity(int year, int month, int day) {
        Intent details = new Intent(MainActivityApp.this, DetailsActivity.class);
        details.putExtra("year", year);
        details.putExtra("month", month);
        details.putExtra("day", day);
        detailsResultLauncher.launch(details);
    }

    private void databaseChanged() {
        dbMain.loadCalculatedData();
        calendarUpdate();

        BackupManager bm = new BackupManager(this);
        bm.dataChanged();

        ReminderScheduler.rescheduleAll(this);
        PeriodicalWidgetProvider.requestUpdate(this);
    }

    private Uri getUriBackup(Context context) {
        PreferenceUtils preferences = new PreferenceUtils(context);
        String backupUriString = preferences.getString("backup_uri", "");
        if (backupUriString == null || backupUriString.isEmpty()) {
            return null;
        }
        return Uri.parse(backupUriString);
    }

    protected void handleActivityResultPickDate(Intent data) {
        Bundle extras = data.getExtras();
        if (extras != null) {
            String monthStr = extras.getString("month");
            String yearStr = extras.getString("year");
            if (monthStr != null && yearStr != null) {
                monthCurrent = Integer.parseInt(Objects.requireNonNull(monthStr)) + 1;
                yearCurrent = Integer.parseInt(Objects.requireNonNull(yearStr));
                calendarUpdate();
            }
        }
    }

    protected void loadOptions() {
        dbMain.restorePreferences();
        dbMain.loadCalculatedData();
        AppThemeManager.applySavedTheme(this);
        ReminderScheduler.rescheduleAll(this);
        PeriodicalWidgetProvider.requestUpdate(this);
        this.recreate();
    }

    protected void updateCalendarView() {
        dbMain.loadCalculatedData();
        calendarUpdate();
        ReminderScheduler.rescheduleAll(this);
        PeriodicalWidgetProvider.requestUpdate(this);
    }

    private boolean takePersistableTreePermission(@NonNull Uri storageUri, int intentFlags) {
        int takeFlags = intentFlags & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        if (takeFlags == 0) {
            takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        }
        try {
            getContentResolver().takePersistableUriPermission(storageUri, takeFlags);
            return true;
        } catch (SecurityException e) {
            try {
                getContentResolver().takePersistableUriPermission(
                        storageUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                return false;
            } catch (SecurityException ignored) {
                return false;
            }
        }
    }

    protected void handleActivityResultStorageAccessSelectBackup(Intent data) {
        if (data == null || data.getData() == null) return;
        Uri storageUri = data.getData();
        boolean granted = takePersistableTreePermission(storageUri, data.getFlags());
        if (!granted) {
            Toast.makeText(this, R.string.storage_permission_denied, Toast.LENGTH_LONG).show();
            return;
        }
        dbMain.setOption("backup_uri", storageUri.toString());
        dbMain.restorePreferences();
        doBackup();
    }

    protected void handleActivityResultStorageAccessSelectRestore(Intent data) {
        if (data == null || data.getData() == null) return;
        Uri storageUri = data.getData();
        takePersistableTreePermission(storageUri, data.getFlags());
        dbMain.setOption("backup_uri", storageUri.toString());
        dbMain.restorePreferences();
        doRestore();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        boolean result = super.dispatchTouchEvent(e);
        if (!navigationDrawerActive) {
            return gestureDetector.onTouchEvent(e);
        }
        return result;
    }

    private class CalendarGestureDetector extends SimpleOnGestureListener {
        private static final int SWIPE_MIN_DISTANCE = 120;
        private static final int SWIPE_MAX_OFF_PATH = 250;
        private static final int SWIPE_THRESHOLD_VELOCITY = 200;

        @Override
        public boolean onFling(MotionEvent e1, @NonNull MotionEvent e2, float velocityX, float velocityY) {
            try {
                if (e1 == null || Math.abs(e1.getY() - e2.getY()) > SWIPE_MAX_OFF_PATH) {
                    return false;
                }
                if (e1.getX() - e2.getX() > SWIPE_MIN_DISTANCE
                        && Math.abs(velocityX) > SWIPE_THRESHOLD_VELOCITY) {
                    goNext(null);
                } else if (e2.getX() - e1.getX() > SWIPE_MIN_DISTANCE
                        && Math.abs(velocityX) > SWIPE_THRESHOLD_VELOCITY) {
                    goPrev(null);
                }
            } catch (Exception ignored) {
            }
            return false;
        }
    }
}
