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
import org.kde.ministro.QtProviderAssets;
import org.kde.ministro.QtProviderInfo;
import org.kde.ministro.QtPreloadActivity;

import android.system.Os;
import android.util.Log;

public class Example2Activity extends QtPreloadActivity
{
    private static final String TAG = "MinistroExample2";
    private static final String PROVIDER_NAME = "qt6_7";

    @Override
    protected String getProviderName()
    {
        return PROVIDER_NAME;
    }

    @Override
    protected Class<?> getNextActivityClass()
    {
        return QtExample2Activity.class;
    }

    @Override
    protected void onPreload(QtProviderInfo info, StringBuilder log) throws Throwable
    {
        long prepareStartNanos = System.nanoTime();
        log.append("Step: preparing QML assets...\n");
        Log.i(TAG, "provider: " + info.getPackageName()
                + " nativeDir=" + info.getNativeLibraryDir()
                + " libs=" + info.getLibraries().size());

        File qmlDir = new File(getFilesDir(), "qml");
        deleteRecursive(qmlDir);
        long extractStartNanos = System.nanoTime();
        int count = QtProviderAssets.extract(this, info, "qml", qmlDir);
        long extractNanos = System.nanoTime() - extractStartNanos;
        long prepareNanos = System.nanoTime() - prepareStartNanos;
        log.append("QML dir: ").append(qmlDir.getAbsolutePath()).append('\n');
        log.append("Extracted QML assets: ").append(count).append('\n');
        log.append("QML extract time: ").append(QtLoadTimer.formatMillis(extractNanos)).append('\n');
        log.append("Prepare time: ").append(QtLoadTimer.formatMillis(prepareNanos)).append('\n');
        Log.i(TAG, "extracted qml assets: " + count);
        if (count == 0)
            throw new IllegalStateException("Provider has no qml assets: " + info.getPackageName());

        setTimingEnv("MINISTRO_TIMING_PREPARE_MS", prepareNanos);
        setTimingEnv("MINISTRO_TIMING_EXTRACT_MS", extractNanos);
        log.append("Timing env: MINISTRO_TIMING_PREPARE_MS=")
                .append(QtLoadTimer.formatMillis(prepareNanos)).append('\n');
        log.append("Timing env: MINISTRO_TIMING_EXTRACT_MS=")
                .append(QtLoadTimer.formatMillis(extractNanos)).append('\n');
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
