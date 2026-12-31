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

package org.kde.ministro.example;

import java.io.File;

import org.kde.ministro.QtLibraryLoader;
import org.kde.ministro.QtProvider;
import org.kde.ministro.QtProviderInfo;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

public class MainActivity extends Activity
{
    private static final String PROVIDER_NAME = "qt6_7";

    private TextView m_status = null;
    private boolean m_nativeLoaded = false;

    private native String nativeQtVersion();

    @Override
    public void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        m_status = (TextView) findViewById(R.id.status);
        ((Button) findViewById(R.id.refresh)).setOnClickListener(new View.OnClickListener()
        {
            public void onClick(View v)
            {
                loadAndShow();
            }
        });

        loadAndShow();
    }

    private void loadAndShow()
    {
        StringBuilder text = new StringBuilder();

        QtProviderInfo info = QtProvider.find(this, PROVIDER_NAME);
        if (info == null)
        {
            text.append("Provider not installed:\n")
                .append("org.kde.ministro.provider.").append(PROVIDER_NAME);
            m_status.setText(text.toString());
            return;
        }

        text.append("Provider: ").append(info.getPackageName()).append('\n');
        text.append("Version: ").append(info.getVersionName()).append('\n');
        text.append("Native dir: ").append(info.getNativeLibraryDir()).append('\n');
        text.append("Libraries: ").append(info.getLibraries().size()).append('\n');
        for (String lib : info.getLibraries())
            text.append("  ").append(lib).append('\n');

        try
        {
            QtLibraryLoader.load(info);
            text.append("Qt libraries loaded\n");

            if (!m_nativeLoaded)
            {
                File lib = new File(getApplicationInfo().nativeLibraryDir, "libexample.so");
                System.load(lib.getAbsolutePath());
                m_nativeLoaded = true;
            }
            text.append("Qt version: ").append(nativeQtVersion());
        }
        catch (Throwable t)
        {
            text.append("Error: ").append(t.getClass().getSimpleName())
                .append(": ").append(t.getMessage());
        }

        m_status.setText(text.toString());
    }
}
