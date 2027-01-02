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

package org.kde.necessitas.ministro;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import org.json.JSONArray;
import org.json.JSONObject;

import android.content.Context;
import android.os.Build;

public class ProviderIndex
{
    public static final String PROVIDERS_JSON_GITHUB =
            "https://github.com/qtui/ministro2/releases/download/provider-index/providers.json";

    public static class Entry
    {
        public String name = "";
        public String packageName = "";
        public String qtVersion = "";
        public int versionCode = 0;
        public int revision = 0;
        public String abi = "";
        public String fileName = "";
        public String downloadUrl = "";
        public String sha256 = "";
        public long fileSize = 0;
    }

    public interface LogCallback
    {
        void onLog(String line);
    }

    public static List<String> buildCandidates(String githubUrl)
    {
        ArrayList<String> bases = new ArrayList<String>();
        // 两个域名切换：gh-proxy.com / gh-proxy.org
        bases.add("https://gh-proxy.com/");
        bases.add("https://gh-proxy.org/");
        Collections.shuffle(bases, new Random(System.currentTimeMillis()));
        ArrayList<String> out = new ArrayList<String>();
        for (String base : bases)
            out.add(base + githubUrl);
        return out;
    }

    public static String deviceAbi()
    {
        if (Build.VERSION.SDK_INT >= 21)
        {
            String[] abis = Build.SUPPORTED_ABIS;
            if (abis != null && abis.length > 0)
                return abis[0];
        }
        return Build.CPU_ABI;
    }

    public static boolean abiSupported(String abi)
    {
        if (abi == null || abi.length() == 0)
            return false;
        if (Build.VERSION.SDK_INT >= 21)
        {
            String[] abis = Build.SUPPORTED_ABIS;
            if (abis != null)
            {
                for (String a : abis)
                    if (abi.equals(a))
                        return true;
            }
        }
        return abi.equals(Build.CPU_ABI);
    }

    public static List<Entry> parse(String json) throws Exception
    {
        ArrayList<Entry> out = new ArrayList<Entry>();
        JSONObject root = new JSONObject(json);
        JSONArray providers = root.optJSONArray("providers");
        if (providers == null)
            return out;
        for (int i = 0; i < providers.length(); i++)
        {
            JSONObject o = providers.optJSONObject(i);
            if (o == null)
                continue;
            Entry e = new Entry();
            e.name = o.optString("name", "");
            e.packageName = o.optString("package", "");
            e.qtVersion = o.optString("qt_version", "");
            e.versionCode = o.optInt("version_code", 0);
            e.revision = o.optInt("revision", 0);
            e.abi = o.optString("abi", "");
            e.fileName = o.optString("file_name", "");
            e.downloadUrl = o.optString("download_url", "");
            e.sha256 = o.optString("sha256", "");
            e.fileSize = o.optLong("file_size", 0);
            out.add(e);
        }
        return out;
    }

    public static Entry select(List<Entry> entries, String providerName, String abi)
    {
        Entry best = null;
        for (Entry e : entries)
        {
            if (providerName != null && providerName.length() > 0 && !providerName.equals(e.name))
                continue;
            if (abi != null && abi.length() > 0 && !abi.equals(e.abi))
                continue;
            if (best == null || e.versionCode > best.versionCode)
                best = e;
        }
        return best;
    }

    public static List<Entry> filter(List<Entry> entries, String providerName, String abi)
    {
        ArrayList<Entry> out = new ArrayList<Entry>();
        if (entries == null)
            return out;
        for (Entry e : entries)
        {
            if (providerName != null && providerName.length() > 0
                    && !providerName.equals(e.name))
                continue;
            if (abi != null && abi.length() > 0 && !abi.equals(e.abi))
                continue;
            out.add(e);
        }
        Collections.sort(out, new Comparator<Entry>()
        {
            public int compare(Entry a, Entry b)
            {
                int c = a.name.compareTo(b.name);
                if (c != 0)
                    return c;
                if (a.versionCode != b.versionCode)
                    return b.versionCode - a.versionCode;
                return a.abi.compareTo(b.abi);
            }
        });
        return out;
    }

    public static String fetchIndex(Context context, LogCallback log) throws Exception
    {
        Exception last = null;
        for (String url : buildCandidates(PROVIDERS_JSON_GITHUB))
        {
            if (log != null)
                log.onLog("Trying source: " + url);
            try
            {
                return downloadText(url);
            }
            catch (Exception e)
            {
                last = e;
                if (log != null)
                    log.onLog("Source failed: " + e);
            }
        }
        try
        {
            if (log != null)
                log.onLog("Trying asset: providers.json");
            InputStream in = context.getAssets().open("providers.json");
            try
            {
                return readAllText(in);
            }
            finally
            {
                in.close();
            }
        }
        catch (Exception e)
        {
            if (last != null)
                throw last;
            throw e;
        }
    }

    public static File downloadApk(Context context, Entry entry, LogCallback log) throws Exception
    {
        File out = new File(context.getCacheDir(), entry.fileName);
        Exception last = null;
        for (String url : buildCandidates(entry.downloadUrl))
        {
            if (log != null)
                log.onLog("Trying source: " + url);
            try
            {
                downloadToFile(url, out, log);
                String got = sha256(out);
                if (log != null)
                    log.onLog("SHA256: " + got);
                if (entry.sha256 != null && entry.sha256.length() > 0
                        && !entry.sha256.equalsIgnoreCase(got))
                    throw new IllegalStateException("SHA256 mismatch: expected " + entry.sha256 + " got " + got);
                return out;
            }
            catch (Exception e)
            {
                last = e;
                if (out.exists())
                    out.delete();
                if (log != null)
                    log.onLog("Source failed: " + e);
            }
        }
        if (last != null)
            throw last;
        throw new IllegalStateException("No download source");
    }

    private static String downloadText(String urlStr) throws Exception
    {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setInstanceFollowRedirects(true);
        try
        {
            int code = conn.getResponseCode();
            if (code != 200)
                throw new IllegalStateException("HTTP " + code + " for " + urlStr);
            return readAllText(conn.getInputStream());
        }
        finally
        {
            conn.disconnect();
        }
    }

    private static void downloadToFile(String urlStr, File out, LogCallback log) throws Exception
    {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setInstanceFollowRedirects(true);
        try
        {
            int code = conn.getResponseCode();
            if (code != 200)
                throw new IllegalStateException("HTTP " + code + " for " + urlStr);
            int total = conn.getContentLength();
            InputStream in = new BufferedInputStream(conn.getInputStream());
            FileOutputStream fos = new FileOutputStream(out);
            try
            {
                byte[] buf = new byte[8192];
                int n;
                int got = 0;
                while ((n = in.read(buf)) >= 0)
                {
                    fos.write(buf, 0, n);
                    got += n;
                    if (total > 0 && log != null)
                        log.onLog("PROGRESS " + (got * 100 / total));
                }
            }
            finally
            {
                fos.close();
                in.close();
            }
        }
        finally
        {
            conn.disconnect();
        }
    }

    private static String readAllText(InputStream in) throws Exception
    {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) >= 0)
            bos.write(buf, 0, n);
        return new String(bos.toByteArray(), "UTF-8");
    }

    private static String sha256(File file) throws Exception
    {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        InputStream in = new BufferedInputStream(new java.io.FileInputStream(file));
        try
        {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) >= 0)
                md.update(buf, 0, n);
        }
        finally
        {
            in.close();
        }
        byte[] digest = md.digest();
        StringBuilder sb = new StringBuilder();
        for (byte b : digest)
            sb.append(String.format(Locale.US, "%02x", b & 0xff));
        return sb.toString();
    }
}
