/*
    Copyright (c) 2026, Ministro contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <http://www.gnu.org/licenses/>.
*/

package org.kde.ministro;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class QtProviderInfoActivity extends Activity
{
    public static final String EXTRA_PROVIDER_PACKAGE =
            "org.kde.ministro.extra.PROVIDER_PACKAGE";

    private TextView m_details;
    private boolean m_loading = false;

    public static Intent createIntent(Context context, String providerPackage)
    {
        Intent intent = new Intent(context, QtProviderInfoActivity.class);
        if (providerPackage != null && providerPackage.length() > 0)
            intent.putExtra(EXTRA_PROVIDER_PACKAGE, providerPackage);
        return intent;
    }

    public static void start(Context context)
    {
        context.startActivity(createIntent(context, null));
    }

    public static void start(Context context, String providerPackage)
    {
        context.startActivity(createIntent(context, providerPackage));
    }

    private boolean isNightMode()
    {
        if (Build.VERSION.SDK_INT < 8)
            return false;
        int mode = getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    @Override
    public void onCreate(Bundle savedInstanceState)
    {
        setTheme(isNightMode()
                ? android.R.style.Theme_DeviceDefault
                : android.R.style.Theme_DeviceDefault_Light);
        super.onCreate(savedInstanceState);
        setTitle("About Ministro / Provider");

        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (16 * density);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        TextView header = new TextView(this);
        header.setText("About Ministro / Qt Provider");
        header.setTextSize(22);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1);
        scrollParams.topMargin = pad / 2;
        root.addView(scroll, scrollParams);

        m_details = new TextView(this);
        m_details.setTypeface(Typeface.MONOSPACE);
        m_details.setTextSize(15);
        m_details.setTextIsSelectable(true);
        m_details.setText("Loading provider information...");
        scroll.addView(m_details);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams buttonsParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        buttonsParams.topMargin = pad / 2;
        root.addView(buttons, buttonsParams);

        Button refresh = new Button(this);
        refresh.setText("Refresh");
        buttons.addView(refresh, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        Button copy = new Button(this);
        copy.setText("Copy");
        buttons.addView(copy, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        Button close = new Button(this);
        close.setText("Close");
        buttons.addView(close, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        refresh.setOnClickListener(new View.OnClickListener()
        {
            public void onClick(View v)
            {
                loadReport();
            }
        });
        copy.setOnClickListener(new View.OnClickListener()
        {
            public void onClick(View v)
            {
                ClipboardManager cm = (ClipboardManager)
                        getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText(
                        "Ministro Provider Info", m_details.getText()));
                Toast.makeText(QtProviderInfoActivity.this,
                        "Copied to clipboard", Toast.LENGTH_SHORT).show();
            }
        });
        close.setOnClickListener(new View.OnClickListener()
        {
            public void onClick(View v)
            {
                finish();
            }
        });

        setContentView(root);
        loadReport();
    }

    private void loadReport()
    {
        if (m_loading)
            return;
        m_loading = true;
        final Context context = getApplicationContext();
        final String providerPackage = getIntent().getStringExtra(EXTRA_PROVIDER_PACKAGE);
        m_details.setText("Loading provider information...");

        new Thread(new Runnable()
        {
            public void run()
            {
                final String report = QtProviderReport.build(context, providerPackage);
                runOnUiThread(new Runnable()
                {
                    public void run()
                    {
                        m_loading = false;
                        m_details.setText(report);
                    }
                });
            }
        }).start();
    }
}
