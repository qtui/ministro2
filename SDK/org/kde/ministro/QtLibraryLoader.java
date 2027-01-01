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

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class QtLibraryLoader
{
    private static int priority(String name)
    {
        if (name.equals("libc++_shared.so"))
            return 0;
        if (name.contains("Qt") && name.contains("Core"))
            return 1;
        if (name.contains("Qt") && name.contains("Gui"))
            return 2;
        if (name.contains("Qt") && name.contains("Widgets"))
            return 3;
        if (name.contains("Qt") && name.contains("Network"))
            return 4;
        if (name.contains("Qt") && name.contains("OpenGL"))
            return 5;
        if (name.contains("Qt") && name.contains("QmlModels"))
            return 7;
        if (name.contains("Qt") && name.contains("QmlWorkerScript"))
            return 8;
        if (name.contains("Qt") && name.contains("Qml"))
            return 6;
        if (name.contains("Qt") && name.contains("Quick"))
            return 9;
        return 10;
    }

    private static boolean isPlugin(String name)
    {
        return name.startsWith("libplugins_");
    }

    private static boolean isCore(String name)
    {
        if (name.equals("libc++_shared.so"))
            return true;
        if (isPlugin(name))
            return false;
        if (name.contains("Qt") && name.contains("Core"))
            return true;
        if (name.contains("Qt") && name.contains("Gui"))
            return true;
        if (name.contains("Qt") && name.contains("Widgets"))
            return true;
        return false;
    }

    public static List<String> loadCore(QtProviderInfo info)
    {
        List<String> selected = new ArrayList<String>();
        for (String lib : info.getLibraries())
            if (isCore(lib))
                selected.add(lib);
        return loadSelected(info, selected);
    }

    public static List<String> load(QtProviderInfo info)
    {
        return loadCore(info);
    }

    public static List<String> load(QtProviderInfo info, String... names)
    {
        List<String> selected = new ArrayList<String>();
        for (String n : names)
            if (info.getLibraries().contains(n))
                selected.add(n);
        return loadSelected(info, selected);
    }

    public static List<String> loadAll(QtProviderInfo info)
    {
        List<String> selected = new ArrayList<String>();
        for (String lib : info.getLibraries())
            if (!isPlugin(lib))
                selected.add(lib);
        return loadSelected(info, selected);
    }

    private static List<String> loadSelected(QtProviderInfo info, List<String> selected)
    {
        List<String> ordered = new ArrayList<String>(selected);
        Collections.sort(ordered, new Comparator<String>()
        {
            public int compare(String a, String b)
            {
                int pa = priority(a);
                int pb = priority(b);
                if (pa != pb)
                    return pa - pb;
                return a.compareTo(b);
            }
        });

        List<String> loaded = new ArrayList<String>();
        QtLoadTimer.reset();
        for (String lib : ordered)
        {
            String path = info.getLibraryPath(lib);
            File file = new File(path);
            if (!file.exists())
                throw new IllegalStateException("Missing library: " + path);
            long startNanos = System.nanoTime();
            System.load(path);
            long elapsedNanos = System.nanoTime() - startNanos;
            QtLoadTimer.record(lib, elapsedNanos);
            loaded.add(path);
        }
        return loaded;
    }
}
