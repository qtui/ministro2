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

import android.content.Context;

public class QtProviderHealth
{
    public static class Item
    {
        public final String name;
        public final boolean ok;
        public final String detail;

        public Item(String name, boolean ok, String detail)
        {
            this.name = name;
            this.ok = ok;
            this.detail = detail == null ? "" : detail;
        }

        public String toString()
        {
            return (ok ? "[OK] " : "[FAIL] ") + name
                    + (detail.length() > 0 ? ": " + detail : "");
        }
    }

    private static boolean hasLib(List<String> libs, String token)
    {
        for (String lib : libs)
            if (lib.contains(token))
                return true;
        return false;
    }

    public static List<Item> check(Context context, QtProviderInfo info)
    {
        List<Item> items = new ArrayList<Item>();
        items.add(new Item("Provider", true, info.getPackageName() + " " + info.getVersionName()));
        items.add(new Item("Native dir", info.getNativeLibraryDir().length() > 0,
                info.getNativeLibraryDir()));
        items.add(new Item("Signature SHA256", info.getSignerSha256().length() > 0,
                info.getSignerSha256()));

        List<String> libs = info.getLibraries();
        items.add(new Item("libc++_shared", hasLib(libs, "libc++_shared.so"), ""));
        items.add(new Item("QtCore", hasLib(libs, "Core"), ""));
        items.add(new Item("QtGui", hasLib(libs, "Gui"), ""));
        items.add(new Item("QtWidgets", hasLib(libs, "Widgets"), ""));
        items.add(new Item("QtNetwork", hasLib(libs, "Network"), ""));
        items.add(new Item("QtOpenGL", hasLib(libs, "OpenGL"), ""));

        boolean qml = false;
        boolean qmlModels = false;
        boolean qmlWorker = false;
        boolean quick = false;
        boolean platform = false;
        for (String lib : libs)
        {
            if (lib.contains("QmlModels"))
                qmlModels = true;
            else if (lib.contains("QmlWorkerScript"))
                qmlWorker = true;
            else if (lib.contains("Qml"))
                qml = true;
            if (lib.contains("Quick"))
                quick = true;
            if (lib.startsWith("libplugins_platforms_"))
                platform = true;
        }
        items.add(new Item("QtQml", qml, ""));
        items.add(new Item("QtQmlModels", qmlModels, ""));
        items.add(new Item("QtQmlWorkerScript", qmlWorker, ""));
        items.add(new Item("QtQuick", quick, ""));
        items.add(new Item("Qt platform plugin", platform, ""));

        String[] qmlPlugins = {
            "libqml_QtQuick_qtquick2plugin",
            "libqml_QtQuick_Window_quickwindowplugin",
            "libqml_QtQuick_tooling_quicktoolingplugin",
            "libqml_QtQml_qmlmetaplugin",
            "libqml_QtQml_Base_qmlplugin",
            "libqml_QtQml_Models_modelsplugin",
            "libqml_QtQml_WorkerScript_workerscriptplugin",
            "libqml_QtQml_XmlListModel_qmlxmllistmodelplugin"
        };
        for (String plugin : qmlPlugins)
            items.add(new Item("QML plugin " + plugin, hasLib(libs, plugin), ""));

        String[] markers = {
            "qml/QtQuick/qmldir",
            "qml/QtQuick/Window/qmldir",
            "qml/QtQml/qmldir",
            "qml/QtQml/Base/qmldir",
            "qml/QtQml/Models/qmldir",
            "qml/QtQml/WorkerScript/qmldir"
        };
        for (String marker : markers)
        {
            boolean ok = false;
            try
            {
                ok = QtProviderAssets.hasAsset(context, info, marker);
            }
            catch (Exception e)
            {
                ok = false;
            }
            items.add(new Item("asset " + marker, ok, ""));
        }

        return items;
    }

    public static boolean allOk(List<Item> items)
    {
        for (Item item : items)
            if (!item.ok)
                return false;
        return true;
    }
}
