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

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.os.Build;

public class QtProviderReport
{
    private static final String PROVIDER_PREFIX = "org.kde.ministro.provider.";

    private static boolean isAbiSupported(String abi)
    {
        for (String supported : Build.SUPPORTED_ABIS)
            if (supported.equals(abi))
                return true;
        return false;
    }

    private static void appendLibInfo(StringBuilder sb, String path,
                                      int deviceApi, String indent)
    {
        QtElfInspector.Info info = QtElfInspector.inspect(path);
        sb.append(indent).append(info.name).append('\n');
        if (info.hasError())
        {
            sb.append(indent).append("  inspect error: ").append(info.error).append('\n');
            return;
        }
        boolean abiOk = isAbiSupported(info.abi);
        boolean apiOk = info.minApi <= 0 || deviceApi >= info.minApi;
        sb.append(indent).append("  ABI=").append(info.abi)
            .append(abiOk ? " OK" : " FAIL")
            .append(", API=").append(info.minApi > 0
                    ? String.valueOf(info.minApi) : "unknown")
            .append(apiOk ? " OK" : " FAIL")
            .append(", align=0x").append(Long.toHexString(info.minLoadAlign))
            .append(info.minLoadAlign == info.maxLoadAlign ? ""
                    : "-0x" + Long.toHexString(info.maxLoadAlign))
            .append(", 16K=").append(info.isAligned16K() ? "OK" : "FAIL")
            .append('\n');
    }

    private static List<File> listNativeLibraries(String dirPath)
    {
        List<File> files = new ArrayList<File>();
        if (dirPath == null || dirPath.length() == 0)
            return files;
        File dir = new File(dirPath);
        File[] list = dir.listFiles();
        if (list == null)
            return files;
        for (File f : list)
        {
            String name = f.getName();
            if (name.startsWith("lib") && name.endsWith(".so"))
                files.add(f);
        }
        Collections.sort(files, new Comparator<File>()
        {
            public int compare(File a, File b)
            {
                return a.getName().compareTo(b.getName());
            }
        });
        return files;
    }

    private static String resolveProviderName(String providerPackageOrName)
    {
        if (providerPackageOrName == null)
            return "";
        if (providerPackageOrName.startsWith(PROVIDER_PREFIX))
            return providerPackageOrName.substring(PROVIDER_PREFIX.length());
        return providerPackageOrName;
    }

    private static void appendProvider(StringBuilder sb, Context context,
                                       QtProviderInfo info, int deviceApi, int index)
    {
        sb.append("Provider #").append(index).append('\n');
        sb.append("  Package: ").append(info.getPackageName()).append('\n');
        sb.append("  Version: ").append(info.getVersionName()).append('\n');
        sb.append("  Native dir: ").append(info.getNativeLibraryDir()).append('\n');
        sb.append("  Signature SHA256: ").append(info.getSignerSha256()).append('\n');
        List<String> libs = info.getLibraries();
        sb.append("  Libraries: ").append(libs.size()).append('\n');
        if (!libs.isEmpty())
        {
            QtElfInspector.Info first = QtElfInspector.inspect(info.getLibraryPath(libs.get(0)));
            sb.append("  ABI: ").append(first.abi).append('\n');
        }

        sb.append("  Health:\n");
        List<QtProviderHealth.Item> health = QtProviderHealth.check(context, info);
        for (QtProviderHealth.Item item : health)
            sb.append("    ").append(item.toString()).append('\n');

        sb.append("  Library details:\n");
        for (String lib : libs)
            appendLibInfo(sb, info.getLibraryPath(lib), deviceApi, "    ");
        sb.append('\n');
    }

    public static String build(Context context, String providerPackageOrName)
    {
        StringBuilder sb = new StringBuilder();
        sb.append("About Ministro / Qt Provider\n\n");

        ApplicationInfo appInfo = context.getApplicationInfo();
        String appVersion = "";
        try
        {
            PackageInfo pi = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0);
            appVersion = pi.versionName == null ? "" : pi.versionName;
        }
        catch (Exception ignored)
        {
        }

        sb.append("App\n");
        sb.append("  Package: ").append(context.getPackageName()).append('\n');
        if (appVersion.length() > 0)
            sb.append("  Version: ").append(appVersion).append('\n');
        sb.append("  Native dir: ").append(appInfo.nativeLibraryDir).append('\n');

        long pageSize = QtRuntimeCheck.devicePageSize();
        sb.append("\nDevice\n");
        sb.append("  Android version: ").append(Build.VERSION.RELEASE).append('\n');
        sb.append("  API level: ").append(Build.VERSION.SDK_INT).append('\n');
        if (pageSize > 0)
            sb.append("  Device page size: ").append(pageSize)
                .append(" bytes (").append(pageSize / 1024).append(" KB)\n");
        else
            sb.append("  Device page size: unknown\n");
        sb.append("  Required 16K alignment: 16384 bytes (0x4000)\n");

        sb.append("\nApp native libraries\n");
        List<File> appLibs = listNativeLibraries(appInfo.nativeLibraryDir);
        if (appLibs.isEmpty())
            sb.append("  (none)\n");
        for (File lib : appLibs)
            appendLibInfo(sb, lib.getAbsolutePath(), Build.VERSION.SDK_INT, "  ");

        sb.append("\nProviders\n");
        String resolvedName = resolveProviderName(providerPackageOrName);
        List<QtProviderInfo> providers = new ArrayList<QtProviderInfo>();
        if (resolvedName.length() > 0)
        {
            QtProviderInfo info = QtProvider.find(context, resolvedName);
            if (info == null)
                sb.append("  Provider not installed: ")
                    .append(providerPackageOrName).append('\n');
            else
                providers.add(info);
        }
        else
        {
            providers = QtProvider.findAll(context);
            if (providers.isEmpty())
                sb.append("  No Provider installed\n");
        }

        int index = 0;
        for (QtProviderInfo info : providers)
            appendProvider(sb, context, info, Build.VERSION.SDK_INT, ++index);

        return sb.toString();
    }

    public static String build(Context context)
    {
        return build(context, null);
    }
}
