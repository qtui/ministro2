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

import android.os.Build;
import android.system.Os;
import android.system.OsConstants;

public class QtRuntimeCheck
{
    public static class Result
    {
        public final String androidVersion;
        public final int apiLevel;
        public final long pageSize;
        public final List<QtElfInspector.Info> libs;

        public Result(String androidVersion, int apiLevel, long pageSize,
                      List<QtElfInspector.Info> libs)
        {
            this.androidVersion = androidVersion;
            this.apiLevel = apiLevel;
            this.pageSize = pageSize;
            this.libs = libs;
        }

        private static boolean isAbiSupported(String abi)
        {
            for (String supported : Build.SUPPORTED_ABIS)
                if (supported.equals(abi))
                    return true;
            return false;
        }

        public String format()
        {
            int bad16k = 0;
            int badApi = 0;
            int badAbi = 0;
            for (QtElfInspector.Info info : libs)
            {
                if (info.hasError())
                    continue;
                if (!info.isAligned16K())
                    ++bad16k;
                if (info.minApi > 0 && apiLevel < info.minApi)
                    ++badApi;
                if (!isAbiSupported(info.abi))
                    ++badAbi;
            }

            StringBuilder sb = new StringBuilder();
            sb.append("Runtime check\n");
            sb.append("  Android version: ").append(androidVersion).append('\n');
            sb.append("  API level: ").append(apiLevel).append('\n');
            if (pageSize > 0)
                sb.append("  Device page size: ").append(pageSize)
                    .append(" bytes (").append(pageSize / 1024).append(" KB)\n");
            else
                sb.append("  Device page size: unknown\n");
            sb.append("  Required 16K alignment: 16384 bytes (0x4000)\n");
            sb.append("  Loaded libs: ").append(libs.size())
                .append(", 16K bad: ").append(bad16k)
                .append(", API bad: ").append(badApi)
                .append(", ABI bad: ").append(badAbi).append('\n');

            for (QtElfInspector.Info info : libs)
            {
                if (info.hasError())
                {
                    sb.append("  ").append(info.name)
                        .append(": inspect error: ").append(info.error).append('\n');
                    continue;
                }
                boolean abiOk = isAbiSupported(info.abi);
                boolean apiOk = info.minApi <= 0 || apiLevel >= info.minApi;
                sb.append("  ").append(info.name)
                    .append(": ABI=").append(info.abi).append(abiOk ? " OK" : " FAIL")
                    .append(", API=")
                    .append(info.minApi > 0 ? String.valueOf(info.minApi) : "unknown")
                    .append(apiOk ? " OK" : " FAIL")
                    .append(", align=0x").append(Long.toHexString(info.minLoadAlign))
                    .append(info.minLoadAlign == info.maxLoadAlign ? ""
                            : "-0x" + Long.toHexString(info.maxLoadAlign))
                    .append(", 16K=").append(info.isAligned16K() ? "OK" : "FAIL")
                    .append('\n');
            }
            return sb.toString();
        }
    }

    public static long devicePageSize()
    {
        try
        {
            return Os.sysconf(OsConstants._SC_PAGESIZE);
        }
        catch (Exception e)
        {
            return -1;
        }
    }

    public static Result inspect(List<String> paths)
    {
        List<QtElfInspector.Info> libs = new ArrayList<QtElfInspector.Info>();
        for (String path : paths)
            libs.add(QtElfInspector.inspect(path));
        String androidVersion = Build.VERSION.RELEASE;
        if (androidVersion == null || androidVersion.length() == 0)
            androidVersion = Build.VERSION.CODENAME;
        return new Result(androidVersion, Build.VERSION.SDK_INT,
                devicePageSize(), libs);
    }

    public static String format(List<String> paths)
    {
        return inspect(paths).format();
    }
}
