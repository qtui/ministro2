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

import java.io.File;
import java.util.List;

import org.kde.ministro.QtProvider;
import org.kde.ministro.QtProviderInfo;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

public class ProviderInstallActivity extends Activity
{
    public static final String ACTION_REQUEST_PROVIDER =
            "org.kde.ministro.action.REQUEST_PROVIDER";
    public static final String EXTRA_PROVIDER_NAME =
            "org.kde.ministro.extra.PROVIDER_NAME";
    public static final String EXTRA_PROVIDER_PACKAGE =
            "org.kde.ministro.extra.PROVIDER_PACKAGE";
    public static final String EXTRA_ABI =
            "org.kde.ministro.extra.ABI";
    public static final String EXTRA_CALLER_PACKAGE =
            "org.kde.ministro.extra.CALLER_PACKAGE";
    public static final String EXTRA_RESULT =
            "org.kde.ministro.extra.RESULT";
    public static final String EXTRA_RESULT_MESSAGE =
            "org.kde.ministro.extra.RESULT_MESSAGE";

    private static final int REQ_INSTALL = 1001;

    private TextView mStatus;
    private TextView mDetail;
    private ProgressBar mProgress;
    private Button mAction;
    private final StringBuilder mLog = new StringBuilder();

    private String mProviderName;
    private String mAbi;
    private ProviderIndex.Entry mSelected;
    private boolean mBusy = false;

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.provider_install);

        mStatus = (TextView) findViewById(R.id.provider_install_status);
        mDetail = (TextView) findViewById(R.id.provider_install_detail);
        mProgress = (ProgressBar) findViewById(R.id.provider_install_progress);
        mAction = (Button) findViewById(R.id.provider_install_action);

        ((Button) findViewById(R.id.provider_install_copy)).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("Provider install", mDetail.getText()));
                Toast.makeText(ProviderInstallActivity.this, R.string.provider_copy, Toast.LENGTH_SHORT).show();
            }
        });
        ((Button) findViewById(R.id.provider_install_close)).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                finishWith("canceled", "Canceled by user");
                finish();
            }
        });
        mAction.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                if (mSelected != null && !mBusy)
                    startDownload();
                else if (!mBusy)
                    loadIndex();
            }
        });

        Intent intent = getIntent();
        mProviderName = intent.getStringExtra(EXTRA_PROVIDER_NAME);
        if (mProviderName == null || mProviderName.length() == 0)
        {
            String pkg = intent.getStringExtra(EXTRA_PROVIDER_PACKAGE);
            if (pkg != null && pkg.startsWith("org.kde.ministro.provider."))
                mProviderName = pkg.substring("org.kde.ministro.provider.".length());
        }
        mAbi = intent.getStringExtra(EXTRA_ABI);
        if (mAbi == null || mAbi.length() == 0)
            mAbi = ProviderIndex.deviceAbi();

        appendLog(getString(R.string.provider_request, String.valueOf(mProviderName)));
        appendLog(getString(R.string.provider_device_abi, mAbi));
        appendLog("Caller: " + String.valueOf(intent.getStringExtra(EXTRA_CALLER_PACKAGE)));
        appendLog("");
        loadIndex();
    }

    private void appendLog(String line)
    {
        mLog.append(line).append('\n');
        mDetail.setText(mLog.toString());
    }

    private void setBusy(boolean busy, String status)
    {
        mBusy = busy;
        mAction.setEnabled(!busy);
        mStatus.setText(status);
    }

    private void loadIndex()
    {
        setBusy(true, getString(R.string.provider_loading_index));
        mProgress.setIndeterminate(true);
        new AsyncTask<Void, String, Object[]>()
        {
            @Override
            protected Object[] doInBackground(Void... params)
            {
                try
                {
                    String json = ProviderIndex.fetchIndex(ProviderInstallActivity.this,
                            new ProviderIndex.LogCallback()
                            {
                                @Override
                                public void onLog(String line)
                                {
                                    publishProgress(line);
                                }
                            });
                    List<ProviderIndex.Entry> entries = ProviderIndex.parse(json);
                    ProviderIndex.Entry selected = ProviderIndex.select(entries, mProviderName, mAbi);
                    return new Object[] { selected, null };
                }
                catch (Exception e)
                {
                    return new Object[] { null, e };
                }
            }

            @Override
            protected void onProgressUpdate(String... values)
            {
                if (values != null && values.length > 0)
                    appendLog(values[0]);
            }

            @Override
            protected void onPostExecute(Object[] result)
            {
                mProgress.setIndeterminate(false);
                setBusy(false, getString(R.string.provider_install_title));
                Exception e = (Exception) result[1];
                if (e != null)
                {
                    appendLog(getString(R.string.provider_index_failed));
                    appendLog(String.valueOf(e));
                    finishWith("network_error", String.valueOf(e));
                    return;
                }
                mSelected = (ProviderIndex.Entry) result[0];
                if (mSelected == null)
                {
                    appendLog(getString(R.string.provider_not_found));
                    finishWith("not_found", "No matching provider for " + mProviderName + " / " + mAbi);
                    return;
                }
                appendLog(getString(R.string.provider_selected,
                        mSelected.packageName, mSelected.name, mSelected.qtVersion, mSelected.abi));
                appendLog("versionCode: " + mSelected.versionCode + " revision: " + mSelected.revision);
                appendLog("file: " + mSelected.fileName + " size: " + mSelected.fileSize);
                appendLog("sha256: " + mSelected.sha256);
                appendLog(getString(R.string.provider_download_url, mSelected.downloadUrl));
                appendLog("");
                appendLog(getString(R.string.provider_install_ready));
                mAction.setText(R.string.provider_install_update);
            }
        }.execute();
    }

    private void startDownload()
    {
        final ProviderIndex.Entry entry = mSelected;
        setBusy(true, getString(R.string.provider_downloading));
        mProgress.setIndeterminate(false);
        mProgress.setProgress(0);
        new AsyncTask<Void, String, Object[]>()
        {
            @Override
            protected Object[] doInBackground(Void... params)
            {
                try
                {
                    File apk = ProviderIndex.downloadApk(ProviderInstallActivity.this, entry,
                            new ProviderIndex.LogCallback()
                            {
                                @Override
                                public void onLog(String line)
                                {
                                    publishProgress(line);
                                }
                            });
                    return new Object[] { apk, null };
                }
                catch (Exception e)
                {
                    return new Object[] { null, e };
                }
            }

            @Override
            protected void onProgressUpdate(String... values)
            {
                if (values == null || values.length == 0)
                    return;
                String line = values[0];
                if (line.startsWith("PROGRESS "))
                {
                    try
                    {
                        int p = Integer.parseInt(line.substring("PROGRESS ".length()).trim());
                        mProgress.setProgress(p);
                        mStatus.setText(getString(R.string.provider_download_progress, p));
                    }
                    catch (Exception ignored)
                    {
                    }
                    return;
                }
                appendLog(line);
            }

            @Override
            protected void onPostExecute(Object[] result)
            {
                setBusy(false, getString(R.string.provider_install_title));
                Exception e = (Exception) result[1];
                if (e != null)
                {
                    appendLog("ERROR: " + e);
                    finishWith("network_error", String.valueOf(e));
                    return;
                }
                File apk = (File) result[0];
                appendLog(getString(R.string.provider_installing));
                startInstaller(apk);
            }
        }.execute();
    }

    private void startInstaller(File apk)
    {
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(Uri.fromFile(apk), "application/vnd.android.package-archive");
        intent.putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try
        {
            startActivityForResult(intent, REQ_INSTALL);
        }
        catch (Exception e)
        {
            appendLog("ERROR: " + e);
            finishWith("install_failed", String.valueOf(e));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data)
    {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_INSTALL)
            return;
        QtProviderInfo installed = null;
        if (mProviderName != null)
            installed = QtProvider.find(this, mProviderName);
        if (installed != null)
        {
            appendLog("Installed: " + installed.getPackageName() + " " + installed.getVersionName());
            finishWith("installed", "Installed " + installed.getPackageName());
        }
        else
        {
            appendLog(getString(R.string.provider_install_result, "not installed"));
            finishWith("canceled", "Provider not installed after installer returned");
        }
    }

    private void finishWith(String result, String message)
    {
        appendLog("RESULT: " + result + " (" + message + ")");
        Intent data = new Intent();
        data.putExtra(EXTRA_RESULT, result);
        data.putExtra(EXTRA_RESULT_MESSAGE, message);
        if (mProviderName != null)
            data.putExtra(EXTRA_PROVIDER_NAME, mProviderName);
        if (mSelected != null)
            data.putExtra(EXTRA_PROVIDER_PACKAGE, mSelected.packageName);
        setResult("installed".equals(result) ? RESULT_OK : RESULT_CANCELED, data);
        mStatus.setText(getString(R.string.provider_install_result, result));
    }
}
