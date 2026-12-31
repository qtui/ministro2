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
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;

public class QtProvider
{
    private static final Pattern PROVIDER_PACKAGE =
            Pattern.compile("^org\\.kde\\.ministro\\.provider\\.qt[0-9]+_[0-9]+$");

    public static QtProviderInfo find(Context context, String name)
    {
        String packageName = "org.kde.ministro.provider." + name;
        if (!PROVIDER_PACKAGE.matcher(packageName).matches())
            return null;
        return findPackage(context, packageName);
    }

    public static List<QtProviderInfo> findAll(Context context)
    {
        List<QtProviderInfo> result = new ArrayList<QtProviderInfo>();
        PackageManager pm = context.getPackageManager();
        List<PackageInfo> packages = pm.getInstalledPackages(0);
        for (PackageInfo pi : packages)
        {
            if (pi.packageName == null || !PROVIDER_PACKAGE.matcher(pi.packageName).matches())
                continue;
            QtProviderInfo info = buildInfo(context, pi);
            if (info != null)
                result.add(info);
        }
        Collections.sort(result, new java.util.Comparator<QtProviderInfo>()
        {
            public int compare(QtProviderInfo a, QtProviderInfo b)
            {
                return a.getPackageName().compareTo(b.getPackageName());
            }
        });
        return result;
    }

    private static QtProviderInfo findPackage(Context context, String packageName)
    {
        try
        {
            PackageManager pm = context.getPackageManager();
            PackageInfo pi = pm.getPackageInfo(packageName, signatureFlags());
            return buildInfo(context, pi);
        }
        catch (PackageManager.NameNotFoundException e)
        {
            return null;
        }
    }

    private static int signatureFlags()
    {
        if (Build.VERSION.SDK_INT >= 28)
            return PackageManager.GET_SIGNING_CERTIFICATES;
        return PackageManager.GET_SIGNATURES;
    }

    private static QtProviderInfo buildInfo(Context context, PackageInfo pi)
    {
        ApplicationInfo ai = pi.applicationInfo;
        if (ai == null)
            return null;

        String libDir = ai.nativeLibraryDir == null ? "" : ai.nativeLibraryDir;
        List<String> libs = new ArrayList<String>();
        if (libDir.length() > 0)
        {
            File[] files = new File(libDir).listFiles();
            if (files != null)
            {
                for (File f : files)
                {
                    String n = f.getName();
                    if (n.startsWith("lib") && n.endsWith(".so"))
                        libs.add(n);
                }
            }
        }
        Collections.sort(libs);
        return new QtProviderInfo(pi.packageName, pi.versionName, libDir,
                signerSha256(pi), libs);
    }

    private static String signerSha256(PackageInfo pi)
    {
        try
        {
            Signature[] signatures;
            if (Build.VERSION.SDK_INT >= 28)
            {
                if (pi.signingInfo == null)
                    return "";
                signatures = pi.signingInfo.hasMultipleSigners()
                        ? pi.signingInfo.getApkContentsSigners()
                        : pi.signingInfo.getSigningCertificateHistory();
            }
            else
            {
                signatures = pi.signatures;
            }
            if (signatures == null || signatures.length == 0)
                return "";
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(signatures[0].toByteArray());
            StringBuilder sb = new StringBuilder();
            for (byte b : digest)
                sb.append(String.format("%02X", b & 0xff));
            return sb.toString();
        }
        catch (Exception e)
        {
            return "";
        }
    }
}
