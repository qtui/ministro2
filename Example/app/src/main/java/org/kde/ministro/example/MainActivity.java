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
import org.kde.ministro.QtLoadTimer;
import org.kde.ministro.QtProvider;
import org.kde.ministro.QtProviderHealth;
import org.kde.ministro.QtProviderInfo;
import org.kde.ministro.QtProviderInfoActivity;
import org.kde.ministro.QtRuntimeCheck;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity
{
    private static final String PROVIDER_NAME = "qt6_7";
    private static final int REQ_INSTALL_PROVIDER = 7001;
    private static final String MANAGER_PACKAGE = "org.kde.necessitas.ministro";
    private static final String ACTION_REQUEST_PROVIDER =
            "org.kde.ministro.action.REQUEST_PROVIDER";
    private static final String EXTRA_PROVIDER_NAME =
            "org.kde.ministro.extra.PROVIDER_NAME";
    private static final String EXTRA_PROVIDER_PACKAGE =
            "org.kde.ministro.extra.PROVIDER_PACKAGE";
    private static final String EXTRA_ABI =
            "org.kde.ministro.extra.ABI";
    private static final String EXTRA_CALLER_PACKAGE =
            "org.kde.ministro.extra.CALLER_PACKAGE";

    private TextView m_headline = null;
    private TextView m_status = null;
    private boolean m_nativeLoaded = false;
    private boolean mInstallRequested = false;

    private native String nativeQtVersion();

    @Override
    public void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        m_headline = (TextView) findViewById(R.id.status_headline);
        m_status = (TextView) findViewById(R.id.status);

        ((Button) findViewById(R.id.refresh)).setOnClickListener(new View.OnClickListener()
        {
            public void onClick(View v)
            {
                loadAndShow();
            }
        });
        ((Button) findViewById(R.id.copy)).setOnClickListener(new View.OnClickListener()
        {
            public void onClick(View v)
            {
                copyStatus();
            }
        });
        ((Button) findViewById(R.id.provider_info)).setOnClickListener(new View.OnClickListener()
        {
            public void onClick(View v)
            {
                QtProviderInfoActivity.start(MainActivity.this,
                        "org.kde.ministro.provider." + PROVIDER_NAME);
            }
        });

        loadAndShow();
    }

    private void setHeadline(int resId, int color)
    {
        m_headline.setText(resId);
        m_headline.setTextColor(color);
    }

    private void copyStatus()
    {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("Ministro Example",
                m_headline.getText() + "\n" + m_status.getText()));
        Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
    }

    private void loadAndShow()
    {
        long totalStartNanos = System.nanoTime();
        StringBuilder text = new StringBuilder();
        setHeadline(R.string.status_loading, Color.GRAY);

        long providerStartNanos = System.nanoTime();
        QtProviderInfo info = QtProvider.find(this, PROVIDER_NAME);
        long providerNanos = System.nanoTime() - providerStartNanos;
        if (info == null)
        {
            setHeadline(R.string.status_failed, Color.parseColor("#c62828"));
            text.append("Provider not installed:\n")
                .append("org.kde.ministro.provider.").append(PROVIDER_NAME).append('\n');
            text.append("Device ABI: ").append(Build.SUPPORTED_ABIS[0]).append('\n');
            text.append("Manager package: ").append(MANAGER_PACKAGE).append('\n');
            if (!mInstallRequested && requestProviderInstall(text))
            {
                mInstallRequested = true;
                text.append("\nStep: requesting Ministro Manager to install provider...\n");
                text.append("Waiting for install result, then retry.\n");
            }
            m_status.setText(text.toString());
            return;
        }

        text.append("Provider: ").append(info.getPackageName()).append('\n');
        text.append("Version: ").append(info.getVersionName()).append('\n');
        text.append("Native dir: ").append(info.getNativeLibraryDir()).append('\n');
        text.append("Libraries: ").append(info.getLibraries().size()).append('\n');
        for (String lib : info.getLibraries())
            text.append("  ").append(lib).append('\n');

        boolean coreOk = false;
        long coreNanos = 0;
        java.util.List<String> corePaths = new java.util.ArrayList<String>();
        try
        {
            long coreStartNanos = System.nanoTime();
            corePaths = QtLibraryLoader.loadCore(info);
            coreNanos = System.nanoTime() - coreStartNanos;
            text.append("Core libraries loaded\n");
            coreOk = true;
        }
        catch (Throwable t)
        {
            String message = t.getClass().getSimpleName() + ": " + t.getMessage();
            text.append("Error: ").append(message).append('\n');
        }

        long healthStartNanos = System.nanoTime();
        java.util.List<QtProviderHealth.Item> health = QtProviderHealth.check(this, info);
        long healthNanos = System.nanoTime() - healthStartNanos;
        boolean healthOk = QtProviderHealth.allOk(health);
        text.append("\nProvider health:\n");
        for (QtProviderHealth.Item item : health)
            text.append("  ").append(item.toString()).append('\n');

        boolean nativeLoadedNow = false;
        long nativeNanos = 0;
        if (!coreOk)
        {
            setHeadline(R.string.status_failed, Color.parseColor("#c62828"));
        }
        else if (healthOk)
        {
            try
            {
                if (!m_nativeLoaded)
                {
                    long nativeStartNanos = System.nanoTime();
                    File lib = new File(getApplicationInfo().nativeLibraryDir, "libexample.so");
                    System.load(lib.getAbsolutePath());
                    nativeNanos = System.nanoTime() - nativeStartNanos;
                    nativeLoadedNow = true;
                    m_nativeLoaded = true;
                }
                String version = nativeQtVersion();
                text.append("\nQt version: ").append(version);
                setHeadline(R.string.status_success, Color.parseColor("#2e7d32"));
            }
            catch (Throwable t)
            {
                text.append("\nError: ").append(t.getClass().getSimpleName())
                    .append(": ").append(t.getMessage());
                setHeadline(R.string.status_failed, Color.parseColor("#c62828"));
            }
        }
        else
        {
            setHeadline(R.string.status_partial, Color.parseColor("#ef6c00"));
        }

        text.append("\n\nTiming:\n");
        text.append("  provider lookup: ").append(QtLoadTimer.formatMillis(providerNanos)).append('\n');
        if (coreOk)
        {
            text.append("  core libraries: ").append(QtLoadTimer.formatMillis(coreNanos)).append('\n');
            for (QtLoadTimer.Entry entry : QtLoadTimer.getEntries())
                text.append("    ").append(entry.name).append(": ")
                    .append(QtLoadTimer.formatMillis(entry.nanos)).append('\n');
        }
        else
        {
            text.append("  core libraries: failed\n");
        }
        text.append("  native lib: ")
            .append(nativeLoadedNow ? QtLoadTimer.formatMillis(nativeNanos) : "cached")
            .append('\n');
        text.append("  health check: ").append(QtLoadTimer.formatMillis(healthNanos)).append('\n');
        text.append("  total: ").append(QtLoadTimer.formatMillis(System.nanoTime() - totalStartNanos));

        java.util.List<String> checkPaths = new java.util.ArrayList<String>(corePaths);
        if (m_nativeLoaded)
        {
            File ownLib = new File(getApplicationInfo().nativeLibraryDir, "libexample.so");
            if (ownLib.exists())
                checkPaths.add(ownLib.getAbsolutePath());
        }
        text.append("\n\n").append(QtRuntimeCheck.format(checkPaths));

        m_status.setText(text.toString());
    }

    private boolean requestProviderInstall(StringBuilder text)
    {
        String providerPackage = "org.kde.ministro.provider." + PROVIDER_NAME;
        Intent intent = new Intent(ACTION_REQUEST_PROVIDER);
        intent.setPackage(MANAGER_PACKAGE);
        intent.putExtra(EXTRA_PROVIDER_NAME, PROVIDER_NAME);
        intent.putExtra(EXTRA_PROVIDER_PACKAGE, providerPackage);
        intent.putExtra(EXTRA_CALLER_PACKAGE, getPackageName());
        if (Build.VERSION.SDK_INT >= 21 && Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0)
            intent.putExtra(EXTRA_ABI, Build.SUPPORTED_ABIS[0]);
        else
            intent.putExtra(EXTRA_ABI, Build.CPU_ABI);
        try
        {
            if (intent.resolveActivity(getPackageManager()) == null)
            {
                text.append("Ministro Manager not found: ").append(MANAGER_PACKAGE).append('\n');
                return false;
            }
            startActivityForResult(intent, REQ_INSTALL_PROVIDER);
            text.append("Started: ").append(intent).append('\n');
            return true;
        }
        catch (Throwable t)
        {
            text.append("Failed to start Ministro Manager: ").append(t).append('\n');
            return false;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data)
    {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_INSTALL_PROVIDER)
            return;
        loadAndShow();
    }
}
