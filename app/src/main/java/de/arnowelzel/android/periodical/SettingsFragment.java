/*
 * Periodical settings fragment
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

import android.Manifest;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.format.DateFormat;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.preference.CheckBoxPreference;
import androidx.preference.EditTextPreference;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import java.util.Locale;

public class SettingsFragment extends PreferenceFragmentCompat {
    private PeriodicalDatabase dbMain;
    @Nullable
    private String pendingReminderKey;

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                String key = pendingReminderKey;
                pendingReminderKey = null;
                Context ctx = getContext();
                if (key == null || ctx == null) {
                    return;
                }
                CheckBoxPreference pref = findPreference(key);
                if (isGranted) {
                    if (pref != null) {
                        pref.setChecked(true);
                    }
                    if (dbMain != null) {
                        dbMain.setOption(key, true);
                    }
                    new PreferenceUtils(ctx).edit().putBoolean(key, true).apply();
                    ReminderScheduler.rescheduleAll(ctx);
                } else {
                    if (pref != null) {
                        pref.setChecked(false);
                    }
                    if (dbMain != null) {
                        dbMain.setOption(key, false);
                    }
                    new PreferenceUtils(ctx).edit().putBoolean(key, false).apply();
                    Toast.makeText(ctx, R.string.reminder_permission_denied, Toast.LENGTH_LONG).show();
                }
            });

    @Override
    public void onCreatePreferences(@Nullable Bundle savedInstanceState, @Nullable String rootKey) {
        final Context appContext = requireActivity().getApplicationContext();
        assert appContext != null;

        dbMain = new PeriodicalDatabase(appContext);

        addPreferencesFromResource(R.xml.preferences);

        // 1. Display & Calendar
        ListPreference settingsLanguage = findPreference(AppLocaleManager.PREF_KEY_LOCALE);
        if (settingsLanguage != null) {
            String normalizedLocale = AppLocaleManager.getStoredLocalePreference(requireContext());
            settingsLanguage.setValue(normalizedLocale);
            settingsLanguage.setOnPreferenceChangeListener((preference, newValue) -> {
                String localeValue = newValue.toString();
                writePrefValue(preference, localeValue);
                AppLocaleManager.applyLocaleToResources(appContext);
                PeriodicalWidgetProvider.requestUpdate(appContext);
                requireActivity().recreate();
                return true;
            });
            updatePrefSummary(settingsLanguage);
        }

        ListPreference settingsTheme = findPreference(AppThemeManager.PREF_KEY_THEME);
        if (settingsTheme != null) {
            String normalizedTheme = AppThemeManager.getSavedThemeMode(requireContext());
            settingsTheme.setValue(normalizedTheme);
            settingsTheme.setOnPreferenceChangeListener((preference, newValue) -> {
                String mode = AppThemeManager.normalizeThemeMode(newValue.toString());
                dbMain.setOption(AppThemeManager.PREF_KEY_THEME, mode);
                writePrefValue(preference, mode);
                updatePrefSummaryNew(preference, mode);
                AppThemeManager.applyThemeMode(mode);
                requireActivity().recreate();
                return true;
            });
            updatePrefSummary(settingsTheme);
        }

        ListPreference settingsStartOfWeek = findPreference("startofweek");
        if (settingsStartOfWeek != null) {
            settingsStartOfWeek.setOnPreferenceChangeListener(this::storeSetting);
            updatePrefSummary(settingsStartOfWeek);
        }

        bindSimpleCheckbox("show_status_banner");
        bindSimpleCheckbox("show_lunar");
        bindSimpleCheckbox("direct_details");
        bindSimpleCheckbox("show_cycle");
        bindSimpleCheckbox("show_fertility");

        // 2. Cycle & Prediction
        CheckBoxPreference settingsPausePrediction = findPreference("pause_prediction");
        if (settingsPausePrediction != null) {
            settingsPausePrediction.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean stored = storeSetting(preference, newValue);
                writePrefValue(preference, newValue);
                ReminderScheduler.rescheduleAll(appContext);
                PeriodicalWidgetProvider.requestUpdate(appContext);
                return stored;
            });
        }

        EditTextPreference settingsPeriodLength = findPreference("period_length");
        if (settingsPeriodLength != null) {
            bindNumericInput(settingsPeriodLength);
            settingsPeriodLength.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean ok = validateAndStoreNumericalSetting(
                        preference, newValue, 1, 14, R.string.invalid_period_length);
                if (ok) {
                    writePrefValue(preference, newValue.toString().trim());
                    ReminderScheduler.rescheduleAll(appContext);
                    PeriodicalWidgetProvider.requestUpdate(appContext);
                }
                return ok;
            });
            updatePrefSummary(settingsPeriodLength);
        }

        EditTextPreference settingsLutealLength = findPreference("luteal_length");
        if (settingsLutealLength != null) {
            bindNumericInput(settingsLutealLength);
            settingsLutealLength.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean ok = validateAndStoreNumericalSetting(
                        preference, newValue, 1, null, R.string.invalid_luteal_length);
                if (ok) {
                    writePrefValue(preference, newValue.toString().trim());
                    ReminderScheduler.rescheduleAll(appContext);
                    PeriodicalWidgetProvider.requestUpdate(appContext);
                }
                return ok;
            });
            updatePrefSummary(settingsLutealLength);
        }

        EditTextPreference settingsMaximumCycleLength = findPreference("maximum_cycle_length");
        if (settingsMaximumCycleLength != null) {
            bindNumericInput(settingsMaximumCycleLength);
            settingsMaximumCycleLength.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean ok = validateAndStoreNumericalSetting(
                        preference, newValue, 60, null, R.string.invalid_maximum_cycle_length);
                if (ok) {
                    writePrefValue(preference, newValue.toString().trim());
                    ReminderScheduler.rescheduleAll(appContext);
                    PeriodicalWidgetProvider.requestUpdate(appContext);
                }
                return ok;
            });
            updatePrefSummary(settingsMaximumCycleLength);
        }

        ListPreference settingsPredictedCycles = findPreference("predicted_cycles");
        if (settingsPredictedCycles != null) {
            settingsPredictedCycles.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean stored = storeSetting(preference, newValue);
                try {
                    int cycles = Integer.parseInt(newValue.toString());
                    if (cycles > 3 && getContext() != null) {
                        Toast.makeText(getContext(),
                                R.string.pref_predicted_cycles_warning,
                                Toast.LENGTH_LONG).show();
                    }
                } catch (NumberFormatException ignored) {
                }
                return stored;
            });
            updatePrefSummary(settingsPredictedCycles);
        }

        bindSimpleCheckbox("continuous_cycle_count");

        // 3. Local Reminders
        bindReminderToggle("reminder_period_enabled", appContext);
        bindReminderToggle("reminder_ovulation_enabled", appContext);
        bindReminderToggle("reminder_pill_enabled", appContext);

        ListPreference settingsReminderDays = findPreference("reminder_period_days_before");
        if (settingsReminderDays != null) {
            settingsReminderDays.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean stored = storeSetting(preference, newValue);
                writePrefValue(preference, newValue);
                ReminderScheduler.rescheduleAll(appContext);
                return stored;
            });
            updatePrefSummary(settingsReminderDays);
        }

        Preference settingsReminderTime = findPreference("reminder_time");
        if (settingsReminderTime != null) {
            updateReminderTimeSummary(settingsReminderTime);
            settingsReminderTime.setOnPreferenceClickListener(preference -> {
                showReminderTimePicker(preference, appContext);
                return true;
            });
        }

        CheckBoxPreference settingsReminderDiscreet = findPreference("reminder_discreet");
        if (settingsReminderDiscreet != null) {
            settingsReminderDiscreet.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean stored = storeSetting(preference, newValue);
                writePrefValue(preference, newValue);
                ReminderScheduler.rescheduleAll(appContext);
                return stored;
            });
        }

        // 4. Privacy & Security (PIN / Biometric / FLAG_SECURE stay local-only, never in backup DB)
        CheckBoxPreference settingsPrivacyLock = findPreference(PrivacyLockManager.PREF_LOCK_ENABLED);
        Preference settingsChangePin = findPreference("privacy_change_pin");
        CheckBoxPreference settingsBiometric = findPreference(PrivacyLockManager.PREF_BIOMETRIC_ENABLED);

        if (settingsPrivacyLock != null) {
            boolean lockActive = PrivacyLockManager.isLockEnabled(requireContext());
            settingsPrivacyLock.setChecked(lockActive);
            updatePrivacyDependentState(lockActive, settingsBiometric);

            settingsPrivacyLock.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean enable = Boolean.TRUE.equals(newValue);
                Context ctx = requireContext();
                if (enable) {
                    if (!PrivacyLockManager.hasPin(ctx)) {
                        showSetPinDialog(settingsPrivacyLock, settingsBiometric);
                        return false;
                    }
                    writePrefValue(preference, Boolean.TRUE);
                    PrivacyLockManager.markUnlocked();
                    updatePrivacyDependentState(true, settingsBiometric);
                    return true;
                } else {
                    PrivacyLockManager.disableLock(ctx);
                    updatePrivacyDependentState(false, settingsBiometric);
                    Toast.makeText(ctx, R.string.pin_disabled, Toast.LENGTH_SHORT).show();
                    return true;
                }
            });
        }

        if (settingsChangePin != null) {
            settingsChangePin.setOnPreferenceClickListener(preference -> {
                showSetPinDialog(settingsPrivacyLock, settingsBiometric);
                return true;
            });
        }

        CheckBoxPreference settingsScreenSecure = findPreference(PrivacyLockManager.PREF_SCREEN_SECURE);
        if (settingsScreenSecure != null) {
            settingsScreenSecure.setOnPreferenceChangeListener((preference, newValue) -> {
                writePrefValue(preference, newValue);
                PrivacyLockManager.applyScreenSecurity(requireActivity());
                return true;
            });
        }

        CheckBoxPreference settingsWidgetDiscreet = findPreference("widget_discreet");
        if (settingsWidgetDiscreet != null) {
            settingsWidgetDiscreet.setOnPreferenceChangeListener((preference, newValue) -> {
                boolean stored = storeSetting(preference, newValue);
                writePrefValue(preference, newValue);
                PeriodicalWidgetProvider.requestUpdate(appContext);
                return stored;
            });
        }

        // 5. About & Signed Haoke Update Check
        Preference settingsCheckUpdate = findPreference("check_haoke_update");
        if (settingsCheckUpdate != null) {
            settingsCheckUpdate.setOnPreferenceClickListener(preference -> {
                HaokeUpdateManager.checkManually(requireActivity());
                return true;
            });
        }
    }

    private void bindSimpleCheckbox(@NonNull String key) {
        CheckBoxPreference pref = findPreference(key);
        if (pref != null) {
            pref.setOnPreferenceChangeListener(this::storeSetting);
        }
    }

    private void bindReminderToggle(@NonNull String key, @NonNull Context appContext) {
        CheckBoxPreference pref = findPreference(key);
        if (pref == null) {
            return;
        }
        pref.setOnPreferenceChangeListener((preference, newValue) -> {
            boolean enable = Boolean.TRUE.equals(newValue);
            if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
                    pendingReminderKey = key;
                    PrivacyLockManager.suppressNextLockOnce();
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
                    return false;
                }
            }
            boolean stored = storeSetting(preference, enable);
            writePrefValue(preference, enable);
            ReminderScheduler.rescheduleAll(appContext);
            return stored;
        });
    }

    private void updateReminderTimeSummary(@NonNull Preference pref) {
        PreferenceUtils prefs = new PreferenceUtils(requireContext());
        int hour = clamp(prefs.getInt("reminder_hour", PeriodicalDatabase.DEFAULT_REMINDER_HOUR), 0, 23);
        int minute = clamp(prefs.getInt("reminder_minute", PeriodicalDatabase.DEFAULT_REMINDER_MINUTE), 0, 59);
        pref.setSummary(String.format(Locale.ENGLISH, "%02d:%02d", hour, minute));
    }

    private void showReminderTimePicker(@NonNull Preference pref, @NonNull Context appContext) {
        PreferenceUtils prefs = new PreferenceUtils(requireContext());
        int hour = clamp(prefs.getInt("reminder_hour", PeriodicalDatabase.DEFAULT_REMINDER_HOUR), 0, 23);
        int minute = clamp(prefs.getInt("reminder_minute", PeriodicalDatabase.DEFAULT_REMINDER_MINUTE), 0, 59);

        TimePickerDialog dialog = new TimePickerDialog(
                requireContext(),
                (view, selectedHour, selectedMinute) -> {
                    if (dbMain != null) {
                        dbMain.setOption("reminder_hour", selectedHour);
                        dbMain.setOption("reminder_minute", selectedMinute);
                    }
                    prefs.edit()
                            .putString("reminder_hour", Integer.toString(selectedHour))
                            .putString("reminder_minute", Integer.toString(selectedMinute))
                            .apply();
                    pref.setSummary(String.format(Locale.ENGLISH, "%02d:%02d", selectedHour, selectedMinute));
                    ReminderScheduler.rescheduleAll(appContext);
                },
                hour,
                minute,
                DateFormat.is24HourFormat(requireContext())
        );
        dialog.show();
    }

    private void showSetPinDialog(
            @Nullable CheckBoxPreference lockPref,
            @Nullable CheckBoxPreference biometricPref
    ) {
        Context ctx = requireContext();
        int padH = dpToPx(ctx, 20);
        int padV = dpToPx(ctx, 8);

        LinearLayout container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(padH, padV, padH, padV);

        EditText editPin = new EditText(ctx);
        editPin.setHint(R.string.lock_pin_hint);
        editPin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        editPin.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8)});
        container.addView(editPin);

        EditText editConfirm = new EditText(ctx);
        editConfirm.setHint(R.string.dialog_confirm_pin_hint);
        editConfirm.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        editConfirm.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8)});
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dpToPx(ctx, 10);
        editConfirm.setLayoutParams(lp);
        container.addView(editConfirm);

        AlertDialog dialog = new AlertDialog.Builder(ctx)
                .setTitle(R.string.dialog_set_pin_title)
                .setMessage(R.string.dialog_set_pin_message)
                .setView(container)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();

        dialog.setOnShowListener(d -> {
            Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            positive.setOnClickListener(v -> {
                String pin = editPin.getText() != null ? editPin.getText().toString().trim() : "";
                String confirm = editConfirm.getText() != null ? editConfirm.getText().toString().trim() : "";
                if (!PrivacyLockManager.isValidPinFormat(pin)) {
                    editPin.setError(getString(R.string.pin_too_short));
                    return;
                }
                if (!pin.equals(confirm)) {
                    editConfirm.setError(getString(R.string.pin_mismatch));
                    return;
                }
                PrivacyLockManager.savePin(ctx, pin);
                if (lockPref != null) {
                    lockPref.setChecked(true);
                }
                updatePrivacyDependentState(true, biometricPref);
                Toast.makeText(ctx, R.string.pin_saved, Toast.LENGTH_SHORT).show();
                dialog.dismiss();
            });
        });
        dialog.show();
    }

    private static void updatePrivacyDependentState(boolean lockEnabled, @Nullable CheckBoxPreference biometricPref) {
        if (biometricPref != null) {
            biometricPref.setEnabled(lockEnabled);
        }
    }

    private static void writePrefValue(@NonNull Preference preference, @Nullable Object value) {
        SharedPreferences sp = preference.getSharedPreferences();
        if (sp == null || preference.getKey() == null) {
            return;
        }
        SharedPreferences.Editor editor = sp.edit();
        if (value instanceof Boolean) {
            editor.putBoolean(preference.getKey(), (Boolean) value);
        } else if (value != null) {
            editor.putString(preference.getKey(), value.toString());
        }
        editor.apply();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static int dpToPx(@NonNull Context context, int dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    @Override
    public void onDestroy() {
        if (dbMain != null) {
            dbMain.close();
            dbMain = null;
        }
        super.onDestroy();
    }

    private static void bindNumericInput(EditTextPreference pref) {
        pref.setOnBindEditTextListener(editText -> {
            editText.setInputType(InputType.TYPE_CLASS_NUMBER);
            if (editText.getText() != null) {
                editText.setSelection(editText.getText().length());
            }
        });
    }

    private static void updatePrefSummary(Preference p) {
        if (p instanceof ListPreference) {
            ListPreference listPref = (ListPreference) p;
            p.setSummary(listPref.getEntry());
        } else if (p instanceof EditTextPreference) {
            EditTextPreference editTextPref = (EditTextPreference) p;
            p.setSummary(editTextPref.getText());
        }
    }

    /**
     * Safely resolve ListPreference entry label via findIndexOfValue() (avoids Integer.parseInt crash).
     */
    private static void updatePrefSummaryNew(Preference p, Object newValue) {
        String value = newValue != null ? newValue.toString() : "";
        if (p instanceof ListPreference) {
            ListPreference listPref = (ListPreference) p;
            int index = listPref.findIndexOfValue(value);
            CharSequence[] entries = listPref.getEntries();
            if (index >= 0 && entries != null && index < entries.length) {
                p.setSummary(entries[index]);
            }
        } else if (p instanceof EditTextPreference) {
            p.setSummary(value);
        }
    }

    private boolean validateAndStoreNumericalSetting(
            Preference preference,
            Object newValue,
            Integer minValue,
            Integer maxValue,
            @StringRes int idErrorMessage
    ) {
        int value;
        try {
            value = Integer.parseInt(newValue.toString().trim());
        } catch (NumberFormatException e) {
            value = 0;
        }

        if ((minValue != null && value < minValue) || (maxValue != null && value > maxValue)) {
            if (getContext() != null) {
                Toast.makeText(getContext(), idErrorMessage, Toast.LENGTH_SHORT).show();
            }
            return false;
        }

        String key = preference.getKey();
        if (dbMain != null) {
            dbMain.setOption(key, value);
        }
        updatePrefSummaryNew(preference, value);
        return true;
    }

    private boolean storeSetting(Preference preference, Object newValue) {
        String key = preference.getKey();
        if (dbMain != null) {
            if (newValue instanceof Boolean) {
                dbMain.setOption(key, (Boolean) newValue);
            } else if (newValue instanceof Integer) {
                dbMain.setOption(key, (Integer) newValue);
            } else if (newValue instanceof String) {
                dbMain.setOption(key, (String) newValue);
            }
        }
        updatePrefSummaryNew(preference, newValue);
        return true;
    }
}
