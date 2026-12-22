/*
 * Privacy PIN / Biometric unlock activity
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

import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;

/**
 * Full-screen local unlock gate supporting PIN verification and optional BiometricPrompt.
 * Blocks Back-button bypass by moving the task to background instead of closing the lock screen.
 */
public class LockScreenActivity extends BaseLocaleActivity {
    private EditText editPin;
    private TextView textError;
    private boolean biometricPromptShown = false;

    @Override
    protected boolean requiresPrivacyLockCheck() {
        return false;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lock_screen);

        applySystemBarInsets(findViewById(R.id.root_lock), null, findViewById(R.id.lock_container));

        editPin = findViewById(R.id.editLockPin);
        textError = findViewById(R.id.textLockError);
        Button btnUnlock = findViewById(R.id.buttonUnlockPin);
        Button btnBiometric = findViewById(R.id.buttonUnlockBiometric);

        btnUnlock.setOnClickListener(v -> attemptPinUnlock());
        editPin.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptPinUnlock();
                return true;
            }
            return false;
        });

        boolean canUseBiometric = PrivacyLockManager.isBiometricEnabled(this) && isBiometricAvailable();
        btnBiometric.setVisibility(canUseBiometric ? View.VISIBLE : View.GONE);
        btnBiometric.setOnClickListener(v -> showBiometricPrompt());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                moveTaskToBack(true);
            }
        });

        if (canUseBiometric && !biometricPromptShown) {
            biometricPromptShown = true;
            showBiometricPrompt();
        }
    }

    private void attemptPinUnlock() {
        String candidate = editPin.getText() != null ? editPin.getText().toString().trim() : "";
        if (PrivacyLockManager.verifyPin(this, candidate)) {
            PrivacyLockManager.markUnlocked();
            finish();
        } else {
            textError.setText(R.string.lock_wrong_pin);
            textError.setVisibility(View.VISIBLE);
            editPin.setText("");
        }
    }

    private boolean isBiometricAvailable() {
        BiometricManager bm = BiometricManager.from(this);
        int result = bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK);
        return result == BiometricManager.BIOMETRIC_SUCCESS;
    }

    private void showBiometricPrompt() {
        BiometricPrompt.AuthenticationCallback callback = new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                super.onAuthenticationSucceeded(result);
                PrivacyLockManager.markUnlocked();
                finish();
            }
        };

        BiometricPrompt prompt = new BiometricPrompt(
                this, ContextCompat.getMainExecutor(this), callback);
        BiometricPrompt.PromptInfo info = new BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.lock_biometric_title))
                .setSubtitle(getString(R.string.lock_biometric_subtitle))
                .setNegativeButtonText(getString(R.string.lock_biometric_negative))
                .build();
        prompt.authenticate(info);
    }
}
