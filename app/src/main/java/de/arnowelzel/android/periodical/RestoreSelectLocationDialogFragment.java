/*
 * Periodical dialog fragment for restore location selection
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

import android.app.Dialog;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;

public class RestoreSelectLocationDialogFragment extends DialogFragment {
    public static final String TAG = "RestoreSelectLocationDialog";
    public static final String RESULT_BUNDLE_KEY = "resultRestoreSelectLocation";
    public static final String RESULT_CHOICE = "choice";
    public static final int CHOICE_CANCEL = 0;
    public static final int CHOICE_OK = 1;
    public static final int CHOICE_HELP = 2;

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        return new AlertDialog.Builder(requireContext())
                .setTitle(R.string.restore_title)
                .setMessage(R.string.restore_selectfolder)
                .setPositiveButton(R.string.restore_ok, (dialog, which) -> sendChoice(CHOICE_OK))
                .setNeutralButton(R.string.backup_help, (dialog, which) -> sendChoice(CHOICE_HELP))
                .setNegativeButton(R.string.restore_cancel, (dialog, which) -> sendChoice(CHOICE_CANCEL))
                .create();
    }

    private void sendChoice(int choice) {
        Bundle result = new Bundle();
        result.putInt(RESULT_CHOICE, choice);
        getParentFragmentManager().setFragmentResult(RESULT_BUNDLE_KEY, result);
    }
}
