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

package org.kde.ministro.example2;

import java.io.File;

import org.kde.ministro.QtLoadTimer;
import org.kde.ministro.QtProvider;
import org.kde.ministro.QtProviderAssets;
import org.kde.ministro.QtProviderHealth;
import org.kde.ministro.QtProviderInfo;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.system.Os;
import android.util.Log;
import android.widget.TextView;

public class Example2Activity extends Activity
{
    private static final String TAG = "MinistroExample2";
    private static final String PROVIDER_NAME = "qt6_7";

    @Override
    public void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        try
        {
            prepareQml();
        }
        catch (Throwable t)
        {
            Log.e(TAG, "prepareQml failed", t);
            setContentView(R.layout.example2_error);
            TextView error = (TextView) findViewById(R.id.error);
            error.setText("Provider setup failed:\n\n"
                    + t.getClass().getSimpleName() + ": " + t.getMessage()
                    + "\n\n" + describe(t)
                    + "\nFiles dir: " + getFilesDir()
                    + "\nNative dir: " + getApplicationInfo().nativeLibraryDir);
            return;
        }
        startActivity(new Intent(this, QtExample2Activity.class));
        finish();
    }

    private String describe(Throwable t)
    {
        StringBuilder sb = new StringBuilder();
        sb.append("Provider: ").append(PROVIDER_NAME).append('\n');
        QtProviderInfo info = QtProvider.find(this, PROVIDER_NAME);
        if (info == null)
        {
            sb.append("Provider not found\n");
            return sb.toString();
        }
        sb.append("Package: ").append(info.getPackageName()).append('\n');
        sb.append("Version: ").append(info.getVersionName()).append('\n');
        sb.append("Libs: ").append(info.getLibraries().size()).append('\n');
        java.util.List<QtProviderHealth.Item> health = QtProviderHealth.check(this, info);
        sb.append("\nHealth:\n");
        for (QtProviderHealth.Item item : health)
            sb.append("  ").append(item.toString()).append('\n');
        sb.append('\n');
        return sb.toString();
    }

    private void prepareQml() throws Exception
    {
        long prepareStartNanos = System.nanoTime();
        QtProviderInfo info = QtProvider.find(this, PROVIDER_NAME);
        if (info == null)
            throw new IllegalStateException("Provider not installed: org.kde.ministro.provider." + PROVIDER_NAME);
        Log.i(TAG, "provider: " + info.getPackageName()
                + " nativeDir=" + info.getNativeLibraryDir()
                + " libs=" + info.getLibraries().size());

        File qmlDir = new File(getFilesDir(), "qml");
        deleteRecursive(qmlDir);
        long extractStartNanos = System.nanoTime();
        int count = QtProviderAssets.extract(this, info, "qml", qmlDir);
        long extractNanos = System.nanoTime() - extractStartNanos;
        long prepareNanos = System.nanoTime() - prepareStartNanos;
        Log.i(TAG, "extracted qml assets: " + count);
        if (count == 0)
            throw new IllegalStateException("Provider has no qml assets: " + info.getPackageName());

        setTimingEnv("MINISTRO_TIMING_PREPARE_MS", prepareNanos);
        setTimingEnv("MINISTRO_TIMING_EXTRACT_MS", extractNanos);
    }

    private static void setTimingEnv(String key, long nanos)
    {
        try
        {
            Os.setenv(key, QtLoadTimer.formatMillis(nanos), true);
        }
        catch (Exception e)
        {
            Log.w(TAG, "set timing env failed: " + key, e);
        }
    }

    private static void deleteRecursive(File f)
    {
        if (f == null || !f.exists())
            return;
        File[] children = f.isDirectory() ? f.listFiles() : null;
        if (children != null)
        {
            for (File c : children)
                deleteRecursive(c);
        }
        f.delete();
    }
}
