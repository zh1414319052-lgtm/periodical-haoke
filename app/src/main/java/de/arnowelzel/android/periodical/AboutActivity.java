/*
 * Periodical "about" activity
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
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.MenuItem;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.widget.Toolbar;

import org.json.JSONObject;

/**
 * Activity to handle the "About" command
 */
public class AboutActivity extends BaseLocaleActivity {

    private static final String TRANSLATORS =
            "Albert Kannemeyer, Sébastien Gravier, Primokorn, Valerio Bozzolan, Ingrid Spangler, " +
                    "Wjatscheslaw Stoljarski, Pander, Laura Arjona Reina, Naofumi Fukue, Tomasz Terka, " +
                    "Nikoletta Karasmani, Yaron Shahrabani, Inbar Gover, Turan Guliyeva, Enara Larraitz, " +
                    "Rza Sharifi, Mevlüt Erdem Güven, Stanislav Zinchenko";

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.webview);
        // Restore resolved locale in case first WebView creation reset Chromium's locale (Issue 37113860)
        AppLocaleManager.applyLocaleToResources(this);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        ActionBar actionBar = getSupportActionBar();
        assert actionBar != null;
        actionBar.setDisplayHomeAsUpEnabled(true);
        actionBar.setTitle(R.string.about_title);

        applySystemBarInsets(findViewById(R.id.root_webview), toolbar, findViewById(R.id.content_container));

        final boolean isNight = AppThemeManager.isNightModeActive(this);

        WebView view = findViewById(R.id.webView);
        view.setBackgroundColor(Color.TRANSPARENT);
        WebSettings settings = view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowContentAccess(false);

        view.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                PreferenceUtils preferences = new PreferenceUtils(AboutActivity.this);
                String backupUriString = preferences.getString("backup_uri", "");
                if (backupUriString == null || backupUriString.isEmpty()) {
                    backupUriString = "(" + getString(R.string.backup_noruiyet) + ")";
                }

                // Use JSONObject.quote + textContent to prevent JS/HTML escaping issues
                String js = "setDarkMode(" + isNight + ");"
                        + "replace('version', " + JSONObject.quote(BuildConfig.VERSION_NAME) + ");"
                        + "replace('upstream_version', " + JSONObject.quote(BuildConfig.UPSTREAM_VERSION) + ");"
                        + "replace('year', " + JSONObject.quote(BuildConfig.VERSION_YEAR) + ");"
                        + "replace('backupfolder', " + JSONObject.quote(backupUriString) + ");"
                        + "replace('translation', " + JSONObject.quote(TRANSLATORS) + ");";
                view.evaluateJavascript(js, null);
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                openExternalUrl(Uri.parse(url));
                return true;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                openExternalUrl(request.getUrl());
                return true;
            }
        });
        view.loadUrl("file:///android_asset/" + getString(R.string.asset_about));
    }

    private void openExternalUrl(Uri uri) {
        if (uri == null) return;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, uri);
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.browser_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
