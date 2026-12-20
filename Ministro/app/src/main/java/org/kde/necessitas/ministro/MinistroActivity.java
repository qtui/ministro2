/*
    Copyright (c) 2011-2014, BogDan Vatra <bogdan@kde.org>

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

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLConnection;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.concurrent.Semaphore;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.app.ProgressDialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.AsyncTask;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.PowerManager.WakeLock;
import android.os.StatFs;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

@SuppressLint("Wakelock")
public class MinistroActivity extends Activity
{
    // 20 seconds for connection timeout
    public static final int CONNECTION_TIMEOUT = 20000;

    // 10 seconds for read timeout
    public static final int READ_TIMEOUT = 10000;

    public native static int nativeChmode(String filepath, int mode);

    private int m_id = -1;
    private Session m_session = null;
    private String m_rootPath = null;
    private WakeLock m_wakeLock = null;

    private boolean m_userMode = false;
    private TextView m_status = null;
    private TextView m_info = null;
    private TextView m_error = null;
    private TextView m_confirmInfo = null;
    private LinearLayout m_confirmButtons = null;
    private Button m_confirmDownload = null;
    private Button m_confirmCancel = null;
    private ProgressBar m_progress = null;
    private ListView m_versions = null;
    private Button m_download = null;
    private ArrayAdapter<String> m_adapter = null;
    private final ArrayList<VersionInfo> m_versionItems = new ArrayList<VersionInfo>();
    private String m_selectedVersion = null;
    private int m_selectedIndex = -1;
    private String m_apiAbiPath = null;
    private HashMap<String, Library> m_pendingLibraries = null;

    private static class VersionInfo
    {
        String version;
        String changelog;
        String abi;
        int api;
        String lastModified;
        boolean latest;
    }

    private void checkNetworkAndDownload(final boolean update, boolean checkOnline)
    {
        if (!checkOnline || isOnline(this))
            new CheckLibraries().execute(update);
        else if (m_userMode)
            setError(getString(R.string.ministro_network_access_msg));
        else
        {
            AlertDialog.Builder builder = new AlertDialog.Builder(MinistroActivity.this);
            builder.setMessage(getResources().getString(R.string.ministro_network_access_msg));
            builder.setCancelable(true);
            builder.setNeutralButton(getResources().getString(R.string.settings_msg), new DialogInterface.OnClickListener()
            {
                public void onClick(DialogInterface dialog, int id)
                {
                    final ProgressDialog m_dialog = ProgressDialog.show(MinistroActivity.this, null, getResources().getString(R.string.wait_for_network_connection_msg), true, true,
                            new DialogInterface.OnCancelListener()
                            {
                                public void onCancel(DialogInterface dialog)
                                {
                                    finishMe(Session.Result.Canceled);
                                }
                            });
                    getApplication().registerReceiver(new BroadcastReceiver()
                    {
                        @Override
                        public void onReceive(Context context, Intent intent)
                        {
                            if (isOnline(MinistroActivity.this))
                            {
                                try
                                {
                                    getApplication().unregisterReceiver(this);
                                }
                                catch (Exception e)
                                {
                                    e.printStackTrace();
                                }
                                runOnUiThread(new Runnable()
                                {
                                    public void run()
                                    {
                                        m_dialog.dismiss();
                                        new CheckLibraries().execute(update);
                                    }
                                });
                            }
                        }
                    }, new IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION));
                    try
                    {
                        startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS));
                    }
                    catch (Exception e)
                    {
                        e.printStackTrace();
                        try
                        {
                            startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));
                        }
                        catch (Exception e1)
                        {

                            e1.printStackTrace();
                        }
                    }
                    dialog.dismiss();
                }
            });
            builder.setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener()
            {
                public void onClick(DialogInterface dialog, int id)
                {
                    dialog.cancel();
                }
            });
            builder.setOnCancelListener(new DialogInterface.OnCancelListener()
            {
                public void onCancel(DialogInterface dialog)
                {
                    finishMe(Session.Result.Canceled);
                }
            });
            AlertDialog alert = builder.create();
            alert.show();
        }
    }

    private AlertDialog m_distSpaceDialog = null;
    private final int freeSpaceCode = 0xf3ee500;
    private Semaphore m_diskSpaceSemaphore = new Semaphore(0);

    @SuppressLint("InlinedApi")
    private boolean checkFreeSpace(final long size) throws InterruptedException
    {
        final StatFs stat = new StatFs(m_rootPath);
        if (stat.getAvailableBlocks() < (size/stat.getBlockSize() + 1))
        {
            if (m_userMode)
            {
                final String message = getResources().getString(R.string.ministro_disk_space_msg,
                        (size/stat.getBlockSize() - stat.getAvailableBlocks()) * stat.getBlockSize() / 1024 + "Kb");
                runOnUiThread(new Runnable()
                {
                    public void run()
                    {
                        setError(message);
                    }
                });
                return false;
            }

            runOnUiThread(new Runnable()
            {
                public void run()
                {

                    AlertDialog.Builder builder = new AlertDialog.Builder(MinistroActivity.this);
                    builder.setMessage(getResources().getString(R.string.ministro_disk_space_msg, (size/stat.getBlockSize() - stat.getAvailableBlocks()) * stat.getBlockSize() / 1024 + "Kb"));
                    builder.setCancelable(true);
                    builder.setNeutralButton(getResources().getString(R.string.settings_msg), new DialogInterface.OnClickListener()
                    {
                        public void onClick(DialogInterface dialog, int id)
                        {
                            try
                            {
                                startActivityForResult(new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS), freeSpaceCode);
                            }
                            catch (Exception e)
                            {
                                e.printStackTrace();
                                try
                                {
                                    startActivityForResult(new Intent(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS), freeSpaceCode);
                                }
                                catch (Exception e1)
                                {

                                    e1.printStackTrace();
                                }
                            }
                        }
                    });
                    builder.setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener()
                    {
                        public void onClick(DialogInterface dialog, int id)
                        {
                            dialog.dismiss();
                            m_diskSpaceSemaphore.release();
                        }
                    });
                    builder.setOnCancelListener(new DialogInterface.OnCancelListener()
                    {
                        public void onCancel(DialogInterface dialog)
                        {
                            dialog.dismiss();
                            m_diskSpaceSemaphore.release();
                        }
                    });
                    m_distSpaceDialog = builder.create();
                    m_distSpaceDialog.show();
                }
            });
            m_diskSpaceSemaphore.acquire();
        }
        else
            return true;

        return stat.getAvailableBlocks() > (size/stat.getBlockSize() + 1);
    }

    protected void onActivityResult(int requestCode, int resultCode, Intent data)
    {
        if (requestCode == freeSpaceCode)
        {
            m_diskSpaceSemaphore.release();
            try
            {
                if (m_distSpaceDialog != null)
                {
                    m_distSpaceDialog.dismiss();
                    m_distSpaceDialog = null;
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }
    }

    private ServiceConnection m_ministroConnection = new ServiceConnection()
    {
        public void onServiceConnected(ComponentName name, IBinder service)
        {
            if (getIntent().hasExtra("id"))
            {
                m_id = getIntent().getExtras().getInt("id");
                m_session = MinistroService.instance().getSession(m_id);
                if (m_session != null)
                {
                    if (m_session.onlyExtractStyleAndSsl())
                    {
                        checkNetworkAndDownload(false, false);
                    }
                    else
                    {
                        AlertDialog.Builder builder = new AlertDialog.Builder(MinistroActivity.this);
                        builder.setMessage(getResources().getString(R.string.download_app_libs_msg, m_session.getApplicationName())).setCancelable(false)
                                .setPositiveButton(android.R.string.yes, new DialogInterface.OnClickListener()
                                {
                                    public void onClick(DialogInterface dialog, int id)
                                    {
                                        dialog.dismiss();
                                        checkNetworkAndDownload(false, true);
                                    }
                                }).setNegativeButton(android.R.string.no, new DialogInterface.OnClickListener()
                                {
                                    public void onClick(DialogInterface dialog, int id)
                                    {
                                        dialog.cancel();
                                        finishMe(Session.Result.Canceled);
                                    }
                                });
                        AlertDialog alert = builder.create();
                        try
                        {
                            alert.show();
                        }
                        catch (Exception e)
                        {
                            e.printStackTrace();
                            checkNetworkAndDownload(false, true);
                        }
                    }
                }
                else
                {
                    m_id = -1;
                    finishMe(Session.Result.Canceled);
                }
            }
            else
            {
                m_id = -1;
                m_session = MinistroService.instance().getUpdateSession();
                if (m_session != null)
                {
                    if (m_userMode)
                        new LoadVersions().execute();
                    else
                        checkNetworkAndDownload(true, true);
                }
                else if (m_userMode)
                    setError(getString(R.string.qt_libs_check_failed));
                else
                {
                    Toast.makeText(MinistroActivity.this,
                            R.string.no_qt_libs_update,
                            Toast.LENGTH_SHORT).show();
                    finish();
                }
            }
        }

        public void onServiceDisconnected(ComponentName name)
        {
            m_ministroConnection = null;
        }
    };

    void finishMe(Session.Result res)
    {
        if (-1 != m_id && null != MinistroService.instance())
            MinistroService.instance().retrievalFinished(m_id, res);
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        nm.cancelAll();
        finish();
    }

    public static boolean isOnline(Context c)
    {
        ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo netInfo = cm.getActiveNetworkInfo();
        if (netInfo != null && netInfo.isConnectedOrConnecting())
            return true;
        return false;
    }

    private static String deviceSupportedFeatures(String supportedFeatures)
    {
        if (null == supportedFeatures)
            return "";
        String[] serverFeaturesList = supportedFeatures.trim().split(" ");
        String[] deviceFeaturesList = null;
        try
        {
            FileInputStream fstream = new FileInputStream("/proc/cpuinfo");
            DataInputStream in = new DataInputStream(fstream);
            BufferedReader br = new BufferedReader(new InputStreamReader(in));
            String strLine;
            while ((strLine = br.readLine()) != null)
            {
                if (strLine.startsWith("Features"))
                {
                    deviceFeaturesList = strLine.substring(strLine.indexOf(":") + 1).trim().split(" ");
                    break;
                }
            }
            br.close();
        }
        catch (Exception e)
        {
            e.printStackTrace();
            return "";
        }

        String features = "";
        for (String sfeature : serverFeaturesList)
            for (String dfeature : deviceFeaturesList)
                if (sfeature.equals(dfeature))
                    features += "_" + dfeature;

        return features;
    }

    public double downloadVersionXmlFile(Integer sourceId, boolean checkOnly)
    {
        if (!isOnline(this))
            return -1;
        try
        {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            DocumentBuilder builder = factory.newDocumentBuilder();
            Document dom = null;
            Element root = null;
            URLConnection connection = m_session.getVersionsFileUrl(sourceId).openConnection();
            connection.setConnectTimeout(CONNECTION_TIMEOUT);
            connection.setReadTimeout(READ_TIMEOUT);
            dom = builder.parse(connection.getInputStream());
            root = dom.getDocumentElement();
            root.normalize();
            double version = Double.valueOf(root.getAttribute("latest"));
            if (m_selectedVersion != null && m_selectedVersion.length() > 0)
                version = Double.valueOf(m_selectedVersion);
            double sver = m_session.getVersion(sourceId);
            if ((m_selectedVersion == null || m_selectedVersion.length() == 0) && sver >= version)
                return sver;

            if (checkOnly)
                return version;
            String supportedFeatures = null;
            if (root.hasAttribute("features"))
                supportedFeatures = root.getAttribute("features");
            String libsVersion = version + ((m_selectedVersion == null || m_selectedVersion.length() == 0)
                    ? deviceSupportedFeatures(supportedFeatures) : "");
            connection = m_session.getLibsXmlUrl(sourceId, libsVersion).openConnection();
            connection.setConnectTimeout(CONNECTION_TIMEOUT);
            connection.setReadTimeout(READ_TIMEOUT);
            String xmlFilePath = MinistroService.instance().getVersionXmlFile(sourceId, m_session.getRepository());
            new File(xmlFilePath).delete();
            FileOutputStream outstream = new FileOutputStream(xmlFilePath);
            InputStream instream = connection.getInputStream();
            byte[] tmp = new byte[2048];
            int downloaded;
            while ((downloaded = instream.read(tmp)) != -1)
                outstream.write(tmp, 0, downloaded);

            outstream.close();
            MinistroService.instance().createSourcePath(sourceId, m_session.getRepository());
            return version;
        }
        catch (IOException e)
        {
            e.printStackTrace();
        }
        catch (ParserConfigurationException e)
        {
            e.printStackTrace();
        }
        catch (IllegalStateException e)
        {
            e.printStackTrace();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        return -1;
    }

    private class DownloadManager extends AsyncTask<Library, Integer, Long>
    {
        private ProgressDialog m_dialog = null;
        private String m_status = getResources().getString(R.string.start_downloading_msg);
        private int m_totalSize = 0, m_totalProgressSize = 0;
        private String m_lastError = null;

        @Override
        protected void onPreExecute()
        {
            if (m_userMode)
            {
                showProgress(100);
                setStatus(m_status);
                clearError();
                m_lastError = null;
                super.onPreExecute();
                return;
            }
            m_dialog = new ProgressDialog(MinistroActivity.this);
            m_dialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
            m_dialog.setTitle(getResources().getString(R.string.downloading_qt_libraries_msg));
            m_dialog.setMessage(m_status);
            m_dialog.setCancelable(true);
            m_dialog.setCanceledOnTouchOutside(false);
            m_dialog.setOnCancelListener(new DialogInterface.OnCancelListener()
            {
                public void onCancel(DialogInterface dialog)
                {
                    DownloadManager.this.cancel(false);
                }
            });
            try
            {
                m_dialog.show();
            }
            catch (Exception e)
            {
                e.printStackTrace();
                m_dialog = null;
            }
            super.onPreExecute();
        }

        private boolean DownloadItem(String url, String rootPath, String file, long size, String fileSha1) throws NoSuchAlgorithmException, MalformedURLException, IOException
        {
            for (int i = 0; i < 2; i++)
            {
                MessageDigest digester = MessageDigest.getInstance("SHA-1");
                HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
                connection.setConnectTimeout(CONNECTION_TIMEOUT);
                connection.setReadTimeout(READ_TIMEOUT);
                Library.mkdirParents(rootPath, file, 1);
                String filePath = rootPath + file;
                int progressSize = 0;
                try
                {
                    int code = connection.getResponseCode();
                    if (code != HttpURLConnection.HTTP_OK)
                    {
                        m_lastError = "HTTP " + code;
                        continue;
                    }
                    FileOutputStream outstream = new FileOutputStream(filePath);
                    InputStream instream = connection.getInputStream();
                    int downloaded;
                    byte[] tmp = new byte[2048];
                    int oldProgress = -1;
                    while ((downloaded = instream.read(tmp)) != -1)
                    {
                        if (isCancelled())
                            break;
                        progressSize += downloaded;
                        m_totalProgressSize += downloaded;
                        digester.update(tmp, 0, downloaded);
                        outstream.write(tmp, 0, downloaded);
                        int progress = (int) (progressSize * 100 / size);
                        if (progress != oldProgress)
                        {
                            publishProgress(progress, m_totalProgressSize);
                            oldProgress = progress;
                        }
                    }
                    String sha1 = Library.convertToHex(digester.digest());
                    if (sha1.equalsIgnoreCase(fileSha1))
                    {
                        outstream.close();
                        nativeChmode(filePath, filePath.endsWith(".so") ? 0755 : 0644);
                        return true;
                    }
                    else
                    {
                        Log.e("Ministro", "sha1 mismatch, the file:" + file + " will be removed, expected sha1:" + fileSha1 + " got sha1:" + sha1 + " file was downloaded from " + url);
                        m_lastError = "SHA-1 mismatch"
                                + "\nexpected: " + fileSha1
                                + "\nactual:   " + sha1;
                    }
                    outstream.close();
                    File f = new File(filePath);
                    f.delete();
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                    m_lastError = e.getClass().getSimpleName() + ": " + e.getMessage();
                    File f = new File(filePath);
                    f.delete();
                }
                finally
                {
                    connection.disconnect();
                }
                m_totalProgressSize -= progressSize;
            }
            return false;
        }

        @Override
        protected Long doInBackground(Library... params)
        {
            boolean success = true;
            try
            {
                for (int i = 0; i < params.length; i++)
                {
                    m_totalSize += params[i].size;
                    if (null != params[i].needs)
                        for (int j = 0; j < params[i].needs.length; j++)
                            m_totalSize += params[i].needs[j].size;
                }
                if (m_dialog != null)
                    m_dialog.setMax(m_totalSize);
                if (!checkFreeSpace(m_totalSize))
                    return -1L;

                for (int i = 0; i < params.length && success; i++)
                {
                    if (isCancelled())
                    {
                        success = false;
                        break;
                    }

                    synchronized (m_status)
                    {
                        m_status = params[i].name + " ";
                    }
                    publishProgress(0, m_totalProgressSize);
                    String rootPath = MinistroService.instance().getLibsRootPath(params[i].sourceId, m_session.getRepository());
                    if (!DownloadItem(params[i].url, rootPath, params[i].filePath, params[i].size, params[i].sha1))
                    {
                        if (m_lastError != null)
                            m_lastError = params[i].name + "\n"
                                    + params[i].filePath + "\n"
                                    + params[i].url + "\n"
                                    + m_lastError;
                        success = false;
                        break;
                    }

                    if (null != params[i].needs)
                        for (int j = 0; j < params[i].needs.length; j++)
                        {
                            synchronized (m_status)
                            {
                                m_status = params[i].needs[j].name + " ";
                            }
                            publishProgress(0, m_totalProgressSize);
                            if (!DownloadItem(params[i].needs[j].url, rootPath, params[i].needs[j].filePath, params[i].needs[j].size, params[i].needs[j].sha1))
                            {
                                for (int k = 0; k < j; k++)
                                    // remove previous needed files
                                    new File(rootPath + params[i].needs[k].filePath).delete();
                                // remove the parent
                                new File(rootPath + params[i].filePath).delete();
                                if (m_lastError != null)
                                    m_lastError = params[i].needs[j].name + "\n"
                                            + params[i].needs[j].filePath + "\n"
                                            + params[i].needs[j].url + "\n"
                                            + m_lastError;
                                success = false;
                                break;
                            }
                        }
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
                success = false;
            }

            if (isCancelled() && !m_userMode)
                finishMe(Session.Result.Canceled);

            return success ? (long) m_totalProgressSize : -1L;
        }

        @Override
        protected void onProgressUpdate(Integer... values)
        {
            if (m_userMode)
            {
                if (m_progress != null && values.length > 1)
                    m_progress.setProgress(values[0]);
                if (values.length > 0)
                    setStatus(m_status + values[0] + "%");
                return;
            }
            try
            {
                if (m_dialog != null)
                {
                    synchronized (m_status)
                    {
                        m_dialog.setMessage(m_status + values[0] + "%");
                        m_dialog.setProgress(values[1]);
                    }
                }
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
            super.onProgressUpdate(values);
        }

        @Override
        protected void onPostExecute(Long result)
        {
            super.onPostExecute(result);
            if (m_userMode)
            {
                hideProgress();
                if (result != null && result >= 0)
                    setStatus(R.string.download_complete);
                else if (m_lastError != null)
                    setError(getString(R.string.download_failed)
                            + "\n" + getString(R.string.qt_libs_confirm_package, m_selectedVersion)
                            + "\n" + getString(R.string.qt_libs_path, m_apiAbiPath)
                            + "\n\n" + m_lastError);
                else
                    setStatus(R.string.download_failed);
                m_download.setEnabled(true);
                return;
            }
            if (m_dialog != null)
            {
                m_dialog.dismiss();
                m_dialog = null;
            }
            finishMe(Session.Result.Completed);
        }
    }

    private class CheckLibraries extends AsyncTask<Boolean, String, Boolean>
    {
        private ProgressDialog m_dialog = null;
        private final HashMap<String, Library> newLibs = new HashMap<String, Library>();
        private String m_message;
        private int m_sourceId = -1;

        @Override
        protected void onPreExecute()
        {
            if (m_userMode)
            {
                showIndeterminateProgress();
                setStatus(R.string.checking_libraries_msg);
                clearError();
                super.onPreExecute();
                return;
            }
            try
            {
                m_dialog = ProgressDialog.show(MinistroActivity.this, null, getResources().getString(R.string.checking_libraries_msg), true, true);
            }
            catch (Exception e)
            {
                e.printStackTrace();
                m_dialog = null;
            }
            super.onPreExecute();
        }

        @Override
        protected Boolean doInBackground(Boolean... update)
        {
            try
            {
                SharedPreferences preferences = m_session.getPreferences();
                // extract device look&feel
                String _style = "style/" + m_session.getDisplayDPI();
                if (m_session.extractStyle())
                {
                    m_message = getResources().getString(R.string.extracting_look_n_feel_msg);
                    publishProgress(m_message);
                    String path = Library.mkdirParents(m_rootPath, _style, 0);
                    if (!(new File(path + "/style.json").exists()))
                    {
                        // Extract default (dark) theme
                        setTheme(android.R.style.Theme);
                        new ExtractStyle(MinistroActivity.this, path);
                    }
                    String stylePath = path;
                    String[] neededThemes = m_session.getThemes();
                    if (neededThemes != null) {
                        for (String theme: neededThemes) {
                            try {
                                path = Library.mkdirParents(stylePath, theme, 0);
                                if (!(new File(path + "/style.json").exists())) {
                                    setTheme(android.R.style.class.getDeclaredField(theme).getInt(null));
                                    new ExtractStyle(MinistroActivity.this, path);
                                }
                            } catch(Exception e) {
                                e.printStackTrace();
                            }
                        }
                    }
                    setTheme(android.R.style.Theme);

                    SharedPreferences.Editor editor = preferences.edit();
                    editor.putString(Session.MINISTRO_VERSION, getPackageManager().getPackageInfo(getPackageName(), 0).versionName);
                    editor.commit();
                }

                // extract device root certificates
                if (!(new File(m_session.getMinistroSslRootPath()).exists()))
                {
                    m_message = getResources().getString(R.string.extracting_SSL_msg);
                    publishProgress(m_message);
                    String path = Library.mkdirParents(m_rootPath, "ssl", 0);
                    Library.removeAllFiles(path, true);
                    try
                    {
                        KeyStore ks = null;
                        if (Build.VERSION.SDK_INT > 13)
                        {
                            ks = KeyStore.getInstance("AndroidCAStore");
                            ks.load(null, null);
                        }
                        else
                        {
                            ks = KeyStore.getInstance(KeyStore.getDefaultType());
                            String cacertsPath = System.getProperty("javax.net.ssl.trustStore");
                            if (null == cacertsPath)
                                cacertsPath = "/system/etc/security/cacerts.bks";
                            FileInputStream instream = new FileInputStream(new File(cacertsPath));
                            ks.load(instream, null);
                        }

                        for (Enumeration<String> aliases = ks.aliases(); aliases.hasMoreElements();)
                        {
                            String aName = aliases.nextElement();
                            try
                            {
                                X509Certificate cert = (X509Certificate) ks.getCertificate(aName);
                                if (null == cert)
                                    continue;
                                String filePath = path + "/" + cert.getType() + "_" + cert.hashCode() + ".der";
                                FileOutputStream outstream = new FileOutputStream(new File(filePath));
                                byte buff[] = cert.getEncoded();
                                outstream.write(buff, 0, buff.length);
                                outstream.close();
                                nativeChmode(filePath, 0644);
                            }
                            catch (KeyStoreException e)
                            {
                                e.printStackTrace();
                            }
                            catch (Exception e)
                            {
                                e.printStackTrace();
                            }
                        }
                    }
                    catch (KeyStoreException e)
                    {
                        e.printStackTrace();
                    }
                    catch (IOException e)
                    {
                        e.printStackTrace();
                    }
                    catch (NoSuchAlgorithmException e)
                    {
                        e.printStackTrace();
                    }
                    catch (CertificateException e)
                    {
                        e.printStackTrace();
                    }
                    SharedPreferences.Editor editor = preferences.edit();
                    editor.putString("CODENAME", android.os.Build.VERSION.CODENAME);
                    editor.putString("INCREMENTAL", android.os.Build.VERSION.INCREMENTAL);
                    editor.putString("RELEASE", android.os.Build.VERSION.RELEASE);
                    editor.commit();
                }

                if (m_session.onlyExtractStyleAndSsl())
                    return false;

                boolean refreshLibraries = false;
                boolean failed = false;
                for (Integer sourceId : m_session.getSourcesIds())
                {
                    // if is an update command or the xml file doesn't exists
                    if (update[0] || m_session.getVersion(sourceId) < 0)
                    {
                        if (downloadVersionXmlFile(sourceId, false) < 0)
                        {
                            failed = true;
                            continue;
                        }
                        m_sourceId = sourceId;
                        // get the old libraries
                        HashMap<String, Library> oldLibs = m_session.getChangedLibraries(sourceId);
                        if (oldLibs != null)
                            newLibs.putAll(oldLibs);
                        HashMap<String, Library> missingLibs = m_session.getMissingLibraries(sourceId);
                        if (missingLibs != null)
                            newLibs.putAll(missingLibs);
                        refreshLibraries = true;
                        synchronized (SourcesCache.sync)
                        {
                            SourcesCache.s_sourcesCache.remove(sourceId);
                        }
                    }
                }

                if (refreshLibraries)
                    m_session.refreshLibraries(false);

                if (!update[0])
                    m_session.checkModules(newLibs);
                if (failed)
                    return false;
                return true;
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
            return false;
        }

        @Override
        protected void onProgressUpdate(String... messages)
        {
            if (m_userMode)
            {
                if (messages.length > 0)
                    setStatus(messages[0]);
                return;
            }
            try
            {
                if (null != m_dialog)
                    m_dialog.setMessage(messages[0]);
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
            super.onProgressUpdate(messages);
        }

        @Override
        protected void onPostExecute(Boolean result)
        {
            if (m_userMode)
            {
                hideProgress();
                if (!result)
                {
                    setError(getString(R.string.qt_libs_check_failed));
                    m_download.setEnabled(true);
                }
                else if (newLibs.size() > 0)
                {
                    m_pendingLibraries = new HashMap<String, Library>(newLibs);
                    showDownloadConfirmation(m_sourceId);
                }
                else
                {
                    setStatus(R.string.qt_libs_up_to_date);
                    m_download.setEnabled(true);
                }
                super.onPostExecute(result);
                return;
            }
            if (newLibs.size() > 0 && result)
            {
                try
                {
                    if (null != m_dialog)
                    {
                        m_dialog.dismiss();
                        m_dialog = null;
                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }

                Library[] libs = new Library[newLibs.size()];
                libs = newLibs.values().toArray(libs);
                new DownloadManager().execute(libs);
            }
            else
            {
                if (null != m_dialog)
                {
                    m_dialog.setMessage(result
                            ? getString(R.string.no_qt_libs_update)
                            : getString(R.string.qt_libs_check_failed));
                }

                new Handler().postDelayed(new Runnable()
                {
                    public void run()
                    {
                        if (!isFinishing())
                            finishMe(Session.Result.Completed);
                    }
                }, 9000);
            }
            super.onPostExecute(result);
        }
    }

    private void showDownloadConfirmation(int sourceId)
    {
        String[] path = m_apiAbiPath.split("/android-");
        int api = Integer.parseInt(path[1]);
        String deviceAbi = android.os.Build.CPU_ABI;
        int deviceApi = android.os.Build.VERSION.SDK_INT;

        String qtVersion = "?";
        String loader = "?";
        String libAbi = "";
        try
        {
            File file = new File(MinistroService.instance().getVersionXmlFile(
                    sourceId, m_session.getRepository()));
            DocumentBuilder builder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
            Document dom = builder.parse(file);
            Element root = dom.getDocumentElement();
            int qt = Integer.parseInt(root.getAttribute("qtVersion"));
            qtVersion = ((qt >> 16) & 0xff) + "." + ((qt >> 8) & 0xff) + "." + (qt & 0xff);
            loader = root.getAttribute("loaderClassName");
            NodeList libs = root.getElementsByTagName("lib");
            for (int i = 0; i < libs.getLength() && libAbi.length() == 0; i++)
            {
                String url = ((Element) libs.item(i)).getAttribute("url");
                for (String name : new String[] { "arm64-v8a", "armeabi-v7a", "x86_64", "x86" })
                    if (url.contains(name))
                    {
                        libAbi = name;
                        break;
                    }
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        boolean abiOk = libAbi.length() == 0 || libAbi.equals(deviceAbi);
        boolean apiOk = api <= deviceApi;
        boolean qtOk = qtVersion.startsWith("5.") || qtVersion.startsWith("6.");
        String ok = getString(R.string.qt_libs_ok);
        String bad = getString(R.string.qt_libs_incompatible);

        StringBuilder text = new StringBuilder();
        text.append(getString(R.string.qt_libs_confirm_package, m_selectedVersion)).append('\n');
        text.append(getString(R.string.qt_libs_confirm_abi,
                libAbi.length() == 0 ? "?" : libAbi, deviceAbi, abiOk ? ok : bad)).append('\n');
        text.append(getString(R.string.qt_libs_confirm_api,
                api, deviceApi, apiOk ? ok : bad)).append('\n');
        text.append(getString(R.string.qt_libs_confirm_qt,
                qtVersion, loader, qtOk ? ok : bad));

        m_confirmInfo.setText(text.toString());
        m_confirmInfo.setVisibility(View.VISIBLE);
        m_confirmDownload.setText(abiOk && apiOk && qtOk
                ? R.string.download_selected
                : R.string.download_anyway);
        m_confirmButtons.setVisibility(View.VISIBLE);
        m_download.setEnabled(false);
    }

    private void initUserInterface()
    {
        m_status = (TextView) findViewById(R.id.status);
        m_info = (TextView) findViewById(R.id.info);
        m_error = (TextView) findViewById(R.id.error);
        m_progress = (ProgressBar) findViewById(R.id.progress);
        m_versions = (ListView) findViewById(R.id.versions);
        m_download = (Button) findViewById(R.id.download);
        m_confirmInfo = (TextView) findViewById(R.id.confirm_info);
        m_confirmButtons = (LinearLayout) findViewById(R.id.confirm_buttons);
        m_confirmDownload = (Button) findViewById(R.id.confirm_download);
        m_confirmCancel = (Button) findViewById(R.id.confirm_cancel);

        m_adapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_single_choice);
        m_versions.setAdapter(m_adapter);
        m_versions.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
        m_versions.setOnItemClickListener(new AdapterView.OnItemClickListener()
        {
            public void onItemClick(AdapterView<?> parent, View view, int position, long id)
            {
                m_selectedIndex = position;
                m_download.setEnabled(true);
            }
        });

        m_download.setEnabled(false);
        m_download.setOnClickListener(new View.OnClickListener()
        {
            public void onClick(View v)
            {
                if (m_selectedIndex < 0 || m_selectedIndex >= m_versionItems.size() || m_session == null)
                    return;
                m_selectedVersion = m_versionItems.get(m_selectedIndex).version;
                m_download.setEnabled(false);
                checkNetworkAndDownload(true, true);
            }
        });

        m_confirmDownload.setOnClickListener(new View.OnClickListener()
        {
            public void onClick(View v)
            {
                if (m_pendingLibraries == null)
                    return;
                Library[] libs = new Library[m_pendingLibraries.size()];
                libs = m_pendingLibraries.values().toArray(libs);
                m_pendingLibraries = null;
                m_confirmInfo.setVisibility(View.GONE);
                m_confirmButtons.setVisibility(View.GONE);
                new DownloadManager().execute(libs);
            }
        });

        m_confirmCancel.setOnClickListener(new View.OnClickListener()
        {
            public void onClick(View v)
            {
                m_pendingLibraries = null;
                m_confirmInfo.setVisibility(View.GONE);
                m_confirmButtons.setVisibility(View.GONE);
                m_download.setEnabled(true);
                setStatus(R.string.ministro_canceled);
            }
        });

        ((Button) findViewById(R.id.refresh)).setOnClickListener(new View.OnClickListener()
        {
            public void onClick(View v)
            {
                if (MinistroService.instance() != null)
                    new LoadVersions().execute();
            }
        });

        ((Button) findViewById(R.id.settings)).setOnClickListener(new View.OnClickListener()
        {
            public void onClick(View v)
            {
                startActivity(new Intent(MinistroActivity.this, MinistroConfigActivity.class));
            }
        });
    }

    private String getAbiDir()
    {
        String abi = android.os.Build.CPU_ABI;
        if ("x86_64".equals(abi))
            return "x86-64";
        return abi;
    }

    private String formatHttpDate(String value)
    {
        if (value == null)
            return "-";
        try
        {
            SimpleDateFormat in = new SimpleDateFormat(
                    "EEE, dd MMM yyyy HH:mm:ss zzz", java.util.Locale.US);
            SimpleDateFormat out = new SimpleDateFormat(
                    "yyyy-MM-dd", java.util.Locale.US);
            return out.format(in.parse(value));
        }
        catch (Exception e)
        {
            return "-";
        }
    }

    private void setStatus(int resId)
    {
        if (m_status != null)
            m_status.setText(resId);
    }

    private void setStatus(String text)
    {
        if (m_status != null)
            m_status.setText(text);
    }

    private void clearError()
    {
        if (m_error != null)
        {
            m_error.setText("");
            m_error.setVisibility(View.GONE);
        }
    }

    private void setError(String text)
    {
        if (m_error != null)
        {
            m_error.setText(text);
            m_error.setVisibility(View.VISIBLE);
        }
    }

    private void showIndeterminateProgress()
    {
        if (m_progress != null)
        {
            m_progress.setIndeterminate(true);
            m_progress.setVisibility(View.VISIBLE);
        }
    }

    private void showProgress(int max)
    {
        if (m_progress != null)
        {
            m_progress.setIndeterminate(false);
            m_progress.setMax(max);
            m_progress.setProgress(0);
            m_progress.setVisibility(View.VISIBLE);
        }
    }

    private void hideProgress()
    {
        if (m_progress != null)
            m_progress.setVisibility(View.GONE);
    }

    private void setInfo(String path, String latest, String updated)
    {
        String[] parts = path.split("/android-");
        StringBuilder text = new StringBuilder();
        text.append(getString(R.string.qt_libs_arch, parts[0])).append('\n');
        int api = Integer.parseInt(parts[1]);
        if (api == android.os.Build.VERSION.SDK_INT)
            text.append(getString(R.string.qt_libs_api, api)).append('\n');
        else
            text.append(getString(R.string.qt_libs_api_fallback, api, android.os.Build.VERSION.SDK_INT)).append('\n');
        text.append(getString(R.string.qt_libs_repository, MinistroService.instance().getRepository())).append('\n');
        text.append(getString(R.string.qt_libs_path, path)).append('\n');
        text.append(getString(R.string.qt_libs_updated, updated)).append('\n');
        text.append(getString(R.string.qt_libs_latest, latest));
        m_info.setText(text.toString());
    }

    private class LoadVersions extends AsyncTask<Void, Void, Boolean>
    {
        private final StringBuilder m_errors = new StringBuilder();
        private Element m_root = null;
        private String m_path = null;
        private String m_repositoryUpdated = "-";

        @Override
        protected void onPreExecute()
        {
            setStatus(R.string.qt_libs_loading);
            clearError();
            m_adapter.clear();
            m_versionItems.clear();
            m_selectedIndex = -1;
            m_download.setEnabled(false);
            showIndeterminateProgress();
        }

        @Override
        protected Boolean doInBackground(Void... params)
        {
            try
            {
                java.util.Collection<Integer> ids = MinistroService.instance().getSourcesIds();
                if (ids.isEmpty())
                    ids = MinistroService.instance().getSourcesIds(Session.NECESSITAS_SOURCE);
                if (ids.isEmpty())
                    throw new IllegalStateException("No sources configured");
                int sourceId = ids.iterator().next();
                String source = MinistroService.instance().getSource(sourceId);
                String repository = MinistroService.instance().getRepository();
                String abi = getAbiDir();
                int sdk = android.os.Build.VERSION.SDK_INT;
                int[] levels = { sdk, 25, 21, 19, 15 };

                for (int i = 0; i < levels.length; i++)
                {
                    int api = levels[i];
                    if (i > 0 && api == levels[0])
                        continue;
                    String path = abi + "/android-" + api;
                    String url = source + repository + "/" + path + "/versions.xml";
                    java.net.HttpURLConnection connection = (java.net.HttpURLConnection) new URL(url).openConnection();
                    connection.setConnectTimeout(CONNECTION_TIMEOUT);
                    connection.setReadTimeout(READ_TIMEOUT);
                    try
                    {
                        int code = connection.getResponseCode();
                        if (code == java.net.HttpURLConnection.HTTP_OK)
                        {
                            m_repositoryUpdated = formatHttpDate(
                                    connection.getHeaderField("Last-Modified"));
                            DocumentBuilder builder = DocumentBuilderFactory.newInstance().newDocumentBuilder();
                            Document dom = builder.parse(connection.getInputStream());
                            m_root = dom.getDocumentElement();
                            m_path = path;
                            m_apiAbiPath = path;
                            m_session.setApiAbiPath(path);
                            buildVersionItems(sourceId);
                            return true;
                        }
                        m_errors.append(path).append("  HTTP ").append(code).append('\n');
                    }
                    finally
                    {
                        connection.disconnect();
                    }
                }
            }
            catch (Exception e)
            {
                m_errors.append(e.getClass().getSimpleName()).append(": ").append(e.getMessage());
            }
            return false;
        }

        @Override
        protected void onPostExecute(Boolean result)
        {
            hideProgress();
            if (isFinishing())
                return;
            if (!result || m_root == null)
            {
                setError(getString(R.string.qt_libs_none_found, m_errors.toString()));
                return;
            }

            String latest = m_root.getAttribute("latest");
            for (VersionInfo info : m_versionItems)
            {
                String label = info.latest
                        ? getString(R.string.qt_libs_latest_label)
                        : info.changelog;
                m_adapter.add(info.version + "  " + label + "\n"
                        + getString(R.string.version_meta,
                                info.abi, info.api, info.lastModified));
            }

            if (m_versionItems.isEmpty())
            {
                setError(getString(R.string.qt_libs_empty_list));
                return;
            }

            m_versions.setItemChecked(0, true);
            m_selectedIndex = 0;
            m_download.setEnabled(true);
            setInfo(m_path, latest, m_repositoryUpdated);
            setStatus(getString(R.string.qt_libs_loaded, m_versionItems.size()));
        }

        private void buildVersionItems(int sourceId)
        {
            String[] parts = m_path.split("/android-");
            String abi = parts[0];
            int api = Integer.parseInt(parts[1]);

            String latest = m_root.getAttribute("latest");
            if (latest.length() > 0)
                addVersion(sourceId, latest, null, true, abi, api);

            NodeList list = m_root.getElementsByTagName("changelog");
            for (int i = 0; i < list.getLength(); i++)
            {
                Node node = list.item(i);
                if (node.getNodeType() != Node.ELEMENT_NODE)
                    continue;
                Element e = (Element) node;
                String version = e.getAttribute("version");
                if (version.equals(latest))
                    continue;
                addVersion(sourceId, version, e.getTextContent(), false, abi, api);
            }
        }

        private void addVersion(int sourceId, String version, String changelog,
                boolean latest, String abi, int api)
        {
            VersionInfo info = new VersionInfo();
            info.version = version;
            info.changelog = changelog;
            info.latest = latest;
            info.abi = abi;
            info.api = api;
            info.lastModified = getLastModified(sourceId, version);
            m_versionItems.add(info);
        }

        private String getLastModified(int sourceId, String version)
        {
            java.net.HttpURLConnection connection = null;
            try
            {
                String url = m_session.getLibsXmlUrl(sourceId, version).toString();
                connection = (java.net.HttpURLConnection) new URL(url).openConnection();
                connection.setRequestMethod("HEAD");
                connection.setConnectTimeout(CONNECTION_TIMEOUT);
                connection.setReadTimeout(READ_TIMEOUT);
                String value = connection.getHeaderField("Last-Modified");
                return formatHttpDate(value);
            }
            catch (Exception e)
            {
                return "-";
            }
            finally
            {
                if (connection != null)
                    connection.disconnect();
            }
        }
    }

    @Override
    public void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        m_userMode = !getIntent().hasExtra("id");
        if (m_userMode)
        {
            setContentView(R.layout.qt_libraries);
            initUserInterface();
        }
        else
            setContentView(R.layout.main);
        m_rootPath = getFilesDir().getAbsolutePath() + "/dl/";
        File dir = new File(m_rootPath);
        dir.mkdirs();
        nativeChmode(m_rootPath, 0755);
        bindService(new Intent(this, MinistroService.class), m_ministroConnection, Context.BIND_AUTO_CREATE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON, WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override
    protected void onDestroy()
    {
        super.onDestroy();
        unbindService(m_ministroConnection);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig)
    {
        // Avoid activity from being destroyed/created
        super.onConfigurationChanged(newConfig);
    }

    static
    {
        System.loadLibrary("ministro");
    }
}
