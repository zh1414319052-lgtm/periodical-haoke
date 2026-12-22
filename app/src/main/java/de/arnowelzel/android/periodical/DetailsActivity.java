/*
 * Periodical "details" activity with BBT, cervical mucus, pinned & custom tags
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

import android.app.backup.BackupManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.MultiAutoCompleteTextView;
import android.widget.RadioButton;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.AppCompatCheckBox;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static de.arnowelzel.android.periodical.PeriodicalDatabase.DayEntry.PERIOD_CONFIRMED;
import static de.arnowelzel.android.periodical.PeriodicalDatabase.DayEntry.PERIOD_START;
import static de.arnowelzel.android.periodical.PeriodicalDatabase.DayEntry.PERIOD_START_NOCALC;

/**
 * Activity to view and edit details for a specific calendar day, including period status,
 * flow intensity, BBT, cervical mucus, notes, built-in tags, pinned tags, and custom tags.
 */
public class DetailsActivity extends BaseLocaleActivity implements View.OnClickListener {
    private static final long SAVE_DEBOUNCE_MS = 300L;

    private PeriodicalDatabase dbMain;
    private PeriodicalDatabase.DayEntry entry;
    private RadioButton buttonPeriodIntensity1;
    private RadioButton buttonPeriodIntensity2;
    private RadioButton buttonPeriodIntensity3;
    private RadioButton buttonPeriodIntensity4;
    private MultiAutoCompleteTextView editNotes;
    private EditText editBbt;
    private Spinner spinnerMucus;

    private TextView labelPinned;
    private LinearLayout groupPinned;
    private LinearLayout groupCustom;
    private LinearLayout groupEvents;
    private LinearLayout groupMood;
    private LinearLayout groupSymptoms;

    private List<CustomSymptomManager.CustomTag> customTags = new ArrayList<>();
    private Set<Integer> pinnedIds;
    private final Map<Integer, List<AppCompatCheckBox>> checkboxesById = new HashMap<>();

    private boolean spinnerInitialized = false;
    private final Handler saveHandler = new Handler(Looper.getMainLooper());
    private boolean pendingTextSave = false;
    private final Runnable saveTextRunnable = this::flushPendingTextSave;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final Context appContext = getApplicationContext();
        assert appContext != null;

        setContentView(R.layout.activity_details);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        ActionBar actionBar = getSupportActionBar();
        assert actionBar != null;
        actionBar.setDisplayHomeAsUpEnabled(true);
        actionBar.setTitle(R.string.details_title);

        applySystemBarInsets(findViewById(R.id.root_details), toolbar, findViewById(R.id.detailsview));

        Intent intent = getIntent();
        int year = intent.getIntExtra("year", 1970);
        int month = intent.getIntExtra("month", 1);
        int day = intent.getIntExtra("day", 1);

        dbMain = new PeriodicalDatabase(appContext);
        dbMain.loadCalculatedData();
        entry = dbMain.getEntryWithDetails(year, month, day);
        customTags = dbMain.getCustomTags();
        pinnedIds = dbMain.getPinnedSymptomIds();

        TextView header = findViewById(R.id.labelDetailsHeader);
        header.setText(AppLocaleManager.formatDateLong(this, entry.date.getTime()));

        RadioButton buttonPeriodYes = findViewById(R.id.periodYes);
        RadioButton buttonPeriodYesNoCalc = findViewById(R.id.periodYesNoCalc);
        RadioButton buttonPeriodNo = findViewById(R.id.periodNo);
        boolean intensityEnabled = false;

        switch (entry.type) {
            case PERIOD_START:
            case PERIOD_CONFIRMED:
                buttonPeriodYes.setChecked(true);
                intensityEnabled = true;
                break;
            case PERIOD_START_NOCALC:
                buttonPeriodYesNoCalc.setChecked(true);
                intensityEnabled = true;
                break;
            default:
                buttonPeriodNo.setChecked(true);
                entry.intensity = 2;
                break;
        }

        buttonPeriodNo.setOnClickListener(this);
        buttonPeriodYes.setOnClickListener(this);
        buttonPeriodYesNoCalc.setOnClickListener(this);

        buttonPeriodIntensity1 = findViewById(R.id.periodIntensity1);
        buttonPeriodIntensity2 = findViewById(R.id.periodIntensity2);
        buttonPeriodIntensity3 = findViewById(R.id.periodIntensity3);
        buttonPeriodIntensity4 = findViewById(R.id.periodIntensity4);

        switch (entry.intensity) {
            case 1:
                buttonPeriodIntensity1.setChecked(true);
                break;
            case 2:
                buttonPeriodIntensity2.setChecked(true);
                break;
            case 3:
                buttonPeriodIntensity3.setChecked(true);
                break;
            case 4:
                buttonPeriodIntensity4.setChecked(true);
                break;
            default:
                buttonPeriodIntensity2.setChecked(true);
                entry.intensity = 2;
                break;
        }

        setIntensityButtonsEnabled(intensityEnabled);
        buttonPeriodIntensity1.setOnClickListener(this);
        buttonPeriodIntensity2.setOnClickListener(this);
        buttonPeriodIntensity3.setOnClickListener(this);
        buttonPeriodIntensity4.setOnClickListener(this);

        // Basal Body Temperature input (existing eventtemp column)
        editBbt = findViewById(R.id.editBbt);
        if (entry.bbt > 0.0) {
            editBbt.setText(String.format(Locale.ENGLISH, "%.2f", entry.bbt));
        }
        editBbt.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                scheduleTextSave();
            }
        });
        editBbt.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) {
                validateAndApplyBbt(true);
            }
        });

        // Cervical Mucus selector (existing eventcvx column)
        spinnerMucus = findViewById(R.id.spinnerMucus);
        String[] mucusOptions = getResources().getStringArray(R.array.list_cervical_mucus);
        ArrayAdapter<String> mucusAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, mucusOptions);
        mucusAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerMucus.setAdapter(mucusAdapter);
        int initialMucus = (entry.cervicalMucus >= 0 && entry.cervicalMucus < mucusOptions.length)
                ? entry.cervicalMucus : 0;
        spinnerMucus.setSelection(initialMucus, false);
        spinnerMucus.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (!spinnerInitialized) {
                    spinnerInitialized = true;
                    return;
                }
                if (entry.cervicalMucus != position) {
                    entry.cervicalMucus = position;
                    saveEntryDetailsOnly();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        // Mark initialized after layout pass if selection callback didn't fire synchronously
        spinnerMucus.post(() -> spinnerInitialized = true);

        // Notes input
        editNotes = findViewById(R.id.editNotes);
        editNotes.setText(entry.notes);
        editNotes.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable editable) {
                entry.notes = editable != null ? editable.toString() : "";
                scheduleTextSave();
            }
        });

        labelPinned = findViewById(R.id.labelPinned);
        groupPinned = findViewById(R.id.groupPinned);
        groupCustom = findViewById(R.id.groupCustom);
        groupEvents = findViewById(R.id.groupEvents);
        groupMood = findViewById(R.id.groupMood);
        groupSymptoms = findViewById(R.id.groupSymptoms);

        Button btnAddCustom = findViewById(R.id.buttonAddCustomTag);
        btnAddCustom.setOnClickListener(v -> showAddCustomTagDialog());

        rebuildAllTagGroups();
    }

    private void rebuildAllTagGroups() {
        checkboxesById.clear();
        groupPinned.removeAllViews();
        groupCustom.removeAllViews();
        groupEvents.removeAllViews();
        groupMood.removeAllViews();
        groupSymptoms.removeAllViews();

        Map<Integer, String> idToName = new HashMap<>();
        for (SymptomCatalog.Item item : SymptomCatalog.ITEMS) {
            String label = getString(item.labelRes);
            idToName.put(item.id, label);
            AppCompatCheckBox cb = createTagCheckbox(item.id, label, false);
            if (item.category == SymptomCatalog.CATEGORY_EVENT) {
                groupEvents.addView(cb);
            } else if (item.category == SymptomCatalog.CATEGORY_MOOD) {
                groupMood.addView(cb);
            } else {
                groupSymptoms.addView(cb);
            }
        }

        for (CustomSymptomManager.CustomTag tag : customTags) {
            idToName.put(tag.id, tag.name);
            AppCompatCheckBox cb = createTagCheckbox(tag.id, tag.name, true);
            groupCustom.addView(cb);
        }

        // Populate pinned quick section
        int pinnedCount = 0;
        for (Integer pinnedId : pinnedIds) {
            String name = idToName.get(pinnedId);
            if (name == null) continue;
            boolean isCustom = pinnedId >= CustomSymptomManager.FIRST_CUSTOM_ID;
            AppCompatCheckBox cb = createTagCheckbox(pinnedId, "★ " + name, isCustom);
            groupPinned.addView(cb);
            pinnedCount++;
        }

        int pinnedVis = pinnedCount > 0 ? View.VISIBLE : View.GONE;
        labelPinned.setVisibility(pinnedVis);
        groupPinned.setVisibility(pinnedVis);
    }

    private AppCompatCheckBox createTagCheckbox(int tagId, String label, boolean isCustom) {
        float density = getResources().getDisplayMetrics().density;
        int marginHoriz = (int) (12 * density);
        int minHeight = (int) (44 * density);
        int textColor = ContextCompat.getColor(this, R.color.colorTextPrimary);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(marginHoriz, 0, marginHoriz, 0);

        AppCompatCheckBox cb = new AppCompatCheckBox(this);
        cb.setLayoutParams(lp);
        cb.setMinHeight(minHeight);
        cb.setTextSize(16);
        cb.setTextColor(textColor);
        cb.setText(label);
        cb.setChecked(entry.symptoms.contains(tagId));

        cb.setOnClickListener(v -> {
            boolean checked = cb.isChecked();
            if (checked) {
                if (!entry.symptoms.contains(tagId)) {
                    entry.symptoms.add(tagId);
                }
            } else {
                entry.symptoms.remove(Integer.valueOf(tagId));
            }
            // Keep duplicate checkbox (pinned + original category) in sync
            List<AppCompatCheckBox> linked = checkboxesById.get(tagId);
            if (linked != null) {
                for (AppCompatCheckBox other : linked) {
                    if (other != cb) {
                        other.setChecked(checked);
                    }
                }
            }
            saveEntryDetailsOnly();
        });

        cb.setOnLongClickListener(v -> {
            if (isCustom) {
                showCustomTagActionsDialog(tagId);
            } else {
                togglePinTag(tagId);
            }
            return true;
        });

        List<AppCompatCheckBox> group = checkboxesById.get(tagId);
        if (group == null) {
            group = new ArrayList<>();
            checkboxesById.put(tagId, group);
        }
        group.add(cb);
        return cb;
    }

    private void togglePinTag(int tagId) {
        boolean nowPinned;
        if (pinnedIds.contains(tagId)) {
            pinnedIds.remove(tagId);
            nowPinned = false;
        } else {
            pinnedIds.add(tagId);
            nowPinned = true;
        }
        if (dbMain != null) {
            dbMain.savePinnedSymptomIds(pinnedIds);
        }
        Toast.makeText(this,
                nowPinned ? R.string.toast_symptom_pinned : R.string.toast_symptom_unpinned,
                Toast.LENGTH_SHORT).show();
        rebuildAllTagGroups();
    }

    private void showAddCustomTagDialog() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setHint(R.string.dialog_add_custom_tag_hint);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(this);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_add_custom_tag_title)
                .setView(container)
                .setPositiveButton(R.string.backup_ok, (dialog, which) -> {
                    String name = input.getText() != null ? input.getText().toString().trim() : "";
                    if (name.isEmpty()) {
                        Toast.makeText(this, R.string.custom_tag_empty_error, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    for (CustomSymptomManager.CustomTag existing : customTags) {
                        if (existing.name.equalsIgnoreCase(name)) {
                            Toast.makeText(this, R.string.custom_tag_duplicate_error, Toast.LENGTH_SHORT).show();
                            return;
                        }
                    }
                    int nextId = CustomSymptomManager.allocateNextCustomId(customTags);
                    customTags.add(new CustomSymptomManager.CustomTag(nextId, name));
                    if (dbMain != null) {
                        dbMain.saveCustomTags(customTags);
                    }
                    Toast.makeText(this, R.string.custom_tag_added, Toast.LENGTH_SHORT).show();
                    rebuildAllTagGroups();
                })
                .setNegativeButton(R.string.backup_cancel, null)
                .show();
    }

    private void showCustomTagActionsDialog(int tagId) {
        CustomSymptomManager.CustomTag found = null;
        for (CustomSymptomManager.CustomTag t : customTags) {
            if (t.id == tagId) {
                found = t;
                break;
            }
        }
        if (found == null) return;
        final CustomSymptomManager.CustomTag target = found;
        boolean currentlyPinned = pinnedIds.contains(tagId);
        String pinAction = getString(currentlyPinned
                ? R.string.toast_symptom_unpinned
                : R.string.toast_symptom_pinned);
        String deleteAction = getString(R.string.dialog_delete_custom_tag_title);

        new AlertDialog.Builder(this)
                .setTitle(target.name)
                .setItems(new CharSequence[]{pinAction, deleteAction}, (dialog, which) -> {
                    if (which == 0) {
                        togglePinTag(tagId);
                    } else if (which == 1) {
                        confirmDeleteCustomTag(target);
                    }
                })
                .show();
    }

    private void confirmDeleteCustomTag(CustomSymptomManager.CustomTag target) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_delete_custom_tag_title)
                .setMessage(getString(R.string.dialog_delete_custom_tag_message, target.name))
                .setPositiveButton(R.string.backup_ok, (dialog, which) -> {
                    customTags.remove(target);
                    pinnedIds.remove(target.id);
                    entry.symptoms.remove(Integer.valueOf(target.id));
                    if (dbMain != null) {
                        dbMain.saveCustomTags(customTags);
                        dbMain.savePinnedSymptomIds(pinnedIds);
                        dbMain.addEntryDetails(entry);
                    }
                    Toast.makeText(this, R.string.custom_tag_deleted, Toast.LENGTH_SHORT).show();
                    rebuildAllTagGroups();
                })
                .setNegativeButton(R.string.backup_cancel, null)
                .show();
    }

    private void setIntensityButtonsEnabled(boolean enabled) {
        buttonPeriodIntensity1.setEnabled(enabled);
        buttonPeriodIntensity2.setEnabled(enabled);
        buttonPeriodIntensity3.setEnabled(enabled);
        buttonPeriodIntensity4.setEnabled(enabled);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            flushPendingTextSave();
            Intent intent = getIntent();
            setResult(RESULT_OK, intent);
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    public void onClick(View v) {
        int id = v.getId();
        if (id == R.id.periodYes) {
            flushPendingTextSave();
            entry.type = PERIOD_START;
            dbMain.addPeriod(entry.date, entry.type);
            dbMain.addEntryDetails(entry);
            notifyPeriodStructureChanged();
            setIntensityButtonsEnabled(true);
        } else if (id == R.id.periodYesNoCalc) {
            flushPendingTextSave();
            entry.type = PERIOD_START_NOCALC;
            dbMain.addPeriod(entry.date, entry.type);
            dbMain.addEntryDetails(entry);
            notifyPeriodStructureChanged();
            setIntensityButtonsEnabled(true);
        } else if (id == R.id.periodNo) {
            flushPendingTextSave();
            entry.type = PeriodicalDatabase.DayEntry.EMPTY;
            dbMain.removePeriod(entry.date);
            notifyPeriodStructureChanged();
            setIntensityButtonsEnabled(false);
        } else if (id == R.id.periodIntensity1) {
            entry.intensity = 1;
            saveEntryDetailsOnly();
        } else if (id == R.id.periodIntensity2) {
            entry.intensity = 2;
            saveEntryDetailsOnly();
        } else if (id == R.id.periodIntensity3) {
            entry.intensity = 3;
            saveEntryDetailsOnly();
        } else if (id == R.id.periodIntensity4) {
            entry.intensity = 4;
            saveEntryDetailsOnly();
        }
    }

    private void scheduleTextSave() {
        pendingTextSave = true;
        saveHandler.removeCallbacks(saveTextRunnable);
        saveHandler.postDelayed(saveTextRunnable, SAVE_DEBOUNCE_MS);
    }

    private void validateAndApplyBbt(boolean showToastOnInvalid) {
        if (editBbt == null) return;
        String raw = editBbt.getText() != null ? editBbt.getText().toString().trim() : "";
        if (raw.isEmpty()) {
            entry.bbt = 0.0;
            return;
        }
        try {
            double val = Double.parseDouble(raw.replace(',', '.'));
            if (PeriodicalDatabase.isValidBbt(val)) {
                entry.bbt = Math.round(val * 100.0) / 100.0;
            } else if (showToastOnInvalid) {
                Toast.makeText(this, R.string.invalid_bbt_value, Toast.LENGTH_SHORT).show();
            }
        } catch (NumberFormatException e) {
            if (showToastOnInvalid) {
                Toast.makeText(this, R.string.invalid_bbt_value, Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void flushPendingTextSave() {
        saveHandler.removeCallbacks(saveTextRunnable);
        if (pendingTextSave && dbMain != null) {
            pendingTextSave = false;
            if (editNotes != null && editNotes.getText() != null) {
                entry.notes = editNotes.getText().toString();
            }
            validateAndApplyBbt(false);
            saveEntryDetailsOnly();
        }
    }

    private void saveEntryDetailsOnly() {
        if (dbMain != null) {
            dbMain.addEntryDetails(entry);
            new BackupManager(this).dataChanged();
        }
    }

    private void notifyPeriodStructureChanged() {
        if (dbMain != null) {
            dbMain.loadCalculatedData();
            new BackupManager(this).dataChanged();
            ReminderScheduler.rescheduleAll(this);
            PeriodicalWidgetProvider.requestUpdate(this);
        }
    }

    @Override
    protected void onPause() {
        flushPendingTextSave();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        flushPendingTextSave();
        if (dbMain != null) {
            dbMain.close();
            dbMain = null;
        }
        super.onDestroy();
    }
}
