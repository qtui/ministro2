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
        return 4;
    }

    public static List<String> load(QtProviderInfo info)
    {
        List<String> ordered = new ArrayList<String>(info.getLibraries());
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
        for (String lib : ordered)
        {
            String path = info.getLibraryPath(lib);
            File file = new File(path);
            if (!file.exists())
                throw new IllegalStateException("Missing library: " + path);
            System.load(path);
            loaded.add(path);
        }
        return loaded;
    }
}
