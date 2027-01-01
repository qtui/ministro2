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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class QtLoadTimer
{
    public static class Entry
    {
        public final String name;
        public final long nanos;

        public Entry(String name, long nanos)
        {
            this.name = name;
            this.nanos = nanos;
        }
    }

    private static final List<Entry> s_entries = new ArrayList<Entry>();

    public static void reset()
    {
        s_entries.clear();
    }

    public static void record(String name, long nanos)
    {
        s_entries.add(new Entry(name, nanos));
    }

    public static List<Entry> getEntries()
    {
        return new ArrayList<Entry>(s_entries);
    }

    public static String formatMillis(long nanos)
    {
        return String.format(Locale.US, "%.1f ms", nanos / 1000000.0);
    }
}
