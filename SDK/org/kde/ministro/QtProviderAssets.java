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
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;
import android.content.res.Resources;

public class QtProviderAssets
{
    public static boolean hasAsset(Context context, QtProviderInfo info, String assetPath)
            throws Exception
    {
        Resources res;
        try
        {
            res = context.getPackageManager().getResourcesForApplication(info.getPackageName());
        }
        catch (PackageManager.NameNotFoundException e)
        {
            return false;
        }
        InputStream in = null;
        try
        {
            in = res.getAssets().open(assetPath);
            return true;
        }
        catch (IOException e)
        {
            return false;
        }
        finally
        {
            if (in != null)
                in.close();
        }
    }

    public static int extract(Context context, QtProviderInfo info,
                              String assetDir, File destDir) throws IOException
    {
        Resources res;
        try
        {
            res = context.getPackageManager().getResourcesForApplication(info.getPackageName());
        }
        catch (PackageManager.NameNotFoundException e)
        {
            throw new IOException("Provider not found: " + info.getPackageName(), e);
        }
        AssetManager am = res.getAssets();
        if (!destDir.exists() && !destDir.mkdirs())
            throw new IOException("Cannot create " + destDir);
        return copyDir(am, assetDir, destDir);
    }

    private static int copyDir(AssetManager am, String assetPath, File destDir)
            throws IOException
    {
        int count = 0;
        String[] children = am.list(assetPath);
        if (children == null)
            return 0;
        if (children.length == 0)
        {
            copyFile(am, assetPath, new File(destDir, new File(assetPath).getName()));
            return 1;
        }
        for (String child : children)
        {
            if (child.endsWith(".so"))
                continue;
            String childPath = assetPath + "/" + child;
            String[] sub = am.list(childPath);
            if (sub != null && sub.length > 0)
            {
                File subDir = new File(destDir, child);
                if (!subDir.exists())
                    subDir.mkdirs();
                count += copyDir(am, childPath, subDir);
            }
            else
            {
                copyFile(am, childPath, new File(destDir, child));
                count++;
            }
        }
        return count;
    }

    private static void copyFile(AssetManager am, String assetPath, File dest)
            throws IOException
    {
        InputStream in = am.open(assetPath);
        try
        {
            File parent = dest.getParentFile();
            if (parent != null && !parent.exists())
                parent.mkdirs();
            OutputStream out = new FileOutputStream(dest);
            try
            {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) != -1)
                    out.write(buf, 0, n);
            }
            finally
            {
                out.close();
            }
        }
        finally
        {
            in.close();
        }
        dest.setReadOnly();
    }
}
