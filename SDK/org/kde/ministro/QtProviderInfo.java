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
import java.util.Collections;
import java.util.List;

public class QtProviderInfo
{
    private final String m_packageName;
    private final String m_versionName;
    private final String m_nativeLibraryDir;
    private final String m_signerSha256;
    private final List<String> m_libraries;

    public QtProviderInfo(String packageName, String versionName,
                          String nativeLibraryDir, String signerSha256,
                          List<String> libraries)
    {
        m_packageName = packageName;
        m_versionName = versionName == null ? "" : versionName;
        m_nativeLibraryDir = nativeLibraryDir == null ? "" : nativeLibraryDir;
        m_signerSha256 = signerSha256 == null ? "" : signerSha256;
        m_libraries = Collections.unmodifiableList(new ArrayList<String>(libraries));
    }

    public String getPackageName() { return m_packageName; }
    public String getVersionName() { return m_versionName; }
    public String getNativeLibraryDir() { return m_nativeLibraryDir; }
    public String getSignerSha256() { return m_signerSha256; }
    public List<String> getLibraries() { return m_libraries; }

    public boolean matchesSigner(String expectedSha256)
    {
        if (expectedSha256 == null || expectedSha256.length() == 0)
            return true;
        return m_signerSha256.equalsIgnoreCase(expectedSha256.replace(":", ""));
    }

    public String getLibraryPath(String libraryName)
    {
        if (m_nativeLibraryDir.length() == 0)
            return "";
        if (!m_nativeLibraryDir.endsWith("/"))
            return m_nativeLibraryDir + "/" + libraryName;
        return m_nativeLibraryDir + libraryName;
    }
}
