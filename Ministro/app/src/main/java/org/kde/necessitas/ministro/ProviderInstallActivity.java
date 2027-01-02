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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.kde.ministro.QtProvider;
import org.kde.ministro.QtProviderInfo;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.AsyncTask;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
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
    private LinearLayout mEntriesContainer;
    private TextView mEntriesEmpty;
    private Button mReload;
    private Button mAction;
    private TextView mRequest;
    private TextView mCaller;
    private TextView mDeviceAbi;
    private TextView mProvider;
    private TextView mPackage;
    private TextView mQt;
    private TextView mAbiValue;
    private TextView mVersionCode;
    private TextView mRevision;
    private TextView mFile;
    private TextView mSize;
    private TextView mSha256;
    private TextView mUrl;
    private final StringBuilder mLog = new StringBuilder();

    private String mProviderName;
    private String mAbi;
    private EntryState mSelected;
    private boolean mBusy = false;

    private static class EntryState
    {
        ProviderIndex.Entry entry;
        Button button;
        long installedVersionCode = -1;
    }

    private final ArrayList<EntryState> mEntryStates = new ArrayList<EntryState>();

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.provider_install);

        mStatus = (TextView) findViewById(R.id.provider_install_status);
        mDetail = (TextView) findViewById(R.id.provider_install_detail);
        mProgress = (ProgressBar) findViewById(R.id.provider_install_progress);
        mEntriesContainer = (LinearLayout) findViewById(R.id.provider_install_entries);
        mEntriesEmpty = (TextView) findViewById(R.id.provider_install_entries_empty);
        mReload = (Button) findViewById(R.id.provider_install_reload);
        mAction = (Button) findViewById(R.id.provider_install_action);
        mRequest = (TextView) findViewById(R.id.provider_install_request);
        mCaller = (TextView) findViewById(R.id.provider_install_caller);
        mDeviceAbi = (TextView) findViewById(R.id.provider_install_device_abi);
        mProvider = (TextView) findViewById(R.id.provider_install_provider);
        mPackage = (TextView) findViewById(R.id.provider_install_package);
        mQt = (TextView) findViewById(R.id.provider_install_qt);
        mAbiValue = (TextView) findViewById(R.id.provider_install_abi);
        mVersionCode = (TextView) findViewById(R.id.provider_install_version_code);
        mRevision = (TextView) findViewById(R.id.provider_install_revision);
        mFile = (TextView) findViewById(R.id.provider_install_file);
        mSize = (TextView) findViewById(R.id.provider_install_size);
        mSha256 = (TextView) findViewById(R.id.provider_install_sha256);
        mUrl = (TextView) findViewById(R.id.provider_install_url);

        ((Button) findViewById(R.id.provider_install_copy)).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("Provider install",
                        buildCopyText()));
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
        mReload.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                if (!mBusy)
                {
                    clearEntries();
                    appendLog("");
                    appendLog("Reloading provider index...");
                    loadIndex();
                }
            }
        });
        mAction.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                if (mSelected != null && !mBusy)
                    startDownload();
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

        setText(mRequest, mProviderName);
        setText(mCaller, intent.getStringExtra(EXTRA_CALLER_PACKAGE));
        setText(mDeviceAbi, mAbi);
        clearSelectedFields();
        updateActionState();

        loadIndex();
    }

    private static String orDash(String value)
    {
        return value == null || value.length() == 0 ? "-" : value;
    }

    private static void setText(TextView view, String value)
    {
        view.setText(orDash(value));
    }

    private void clearSelectedFields()
    {
        setText(mProvider, null);
        setText(mPackage, null);
        setText(mQt, null);
        setText(mAbiValue, null);
        setText(mVersionCode, null);
        setText(mRevision, null);
        setText(mFile, null);
        setText(mSize, null);
        setText(mSha256, null);
        setText(mUrl, null);
    }

    private void populateSelectedFields(ProviderIndex.Entry e)
    {
        setText(mProvider, e.name);
        setText(mPackage, e.packageName);
        setText(mQt, e.qtVersion);
        setText(mAbiValue, e.abi);
        setText(mVersionCode, String.valueOf(e.versionCode));
        setText(mRevision, String.valueOf(e.revision));
        setText(mFile, e.fileName);
        setText(mSize, String.valueOf(e.fileSize));
        setText(mSha256, e.sha256);
        setText(mUrl, e.downloadUrl);
    }

    private static String formatSize(long bytes)
    {
        if (bytes <= 0)
            return "-";
        if (bytes < 1024)
            return bytes + " B";
        if (bytes < 1024 * 1024)
            return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    private long getInstalledVersionCode(String packageName)
    {
        if (packageName == null || packageName.length() == 0)
            return -1;
        try
        {
            PackageInfo pi = getPackageManager().getPackageInfo(packageName, 0);
            if (Build.VERSION.SDK_INT >= 28)
                return pi.getLongVersionCode();
            return pi.versionCode;
        }
        catch (PackageManager.NameNotFoundException e)
        {
            return -1;
        }
    }

    private static boolean isUpToDate(EntryState state)
    {
        return state != null && state.installedVersionCode >= 0
                && state.entry.versionCode <= state.installedVersionCode;
    }

    private void refreshInstalledStates()
    {
        for (int i = 0; i < mEntryStates.size(); i++)
            mEntryStates.get(i).installedVersionCode =
                    getInstalledVersionCode(mEntryStates.get(i).entry.packageName);
        updateActionState();
    }

    private void clearEntries()
    {
        mEntryStates.clear();
        mEntriesContainer.removeAllViews();
        mEntriesEmpty.setVisibility(View.GONE);
        mSelected = null;
        clearSelectedFields();
        updateActionState();
    }

    private void populateEntries(List<ProviderIndex.Entry> entries)
    {
        mEntryStates.clear();
        mEntriesContainer.removeAllViews();
        mEntriesEmpty.setText(R.string.provider_not_found);
        mEntriesEmpty.setVisibility(
                entries == null || entries.isEmpty() ? View.VISIBLE : View.GONE);

        LayoutInflater inflater = LayoutInflater.from(this);
        if (entries != null)
        {
            for (int i = 0; i < entries.size(); i++)
            {
                final ProviderIndex.Entry entry = entries.get(i);
                View row = inflater.inflate(R.layout.provider_index_item, mEntriesContainer, false);
                TextView name = (TextView) row.findViewById(R.id.provider_index_item_provider);
                TextView qt = (TextView) row.findViewById(R.id.provider_index_item_qt);
                TextView abi = (TextView) row.findViewById(R.id.provider_index_item_abi);
                TextView size = (TextView) row.findViewById(R.id.provider_index_item_size);
                Button select = (Button) row.findViewById(R.id.provider_index_item_select);

                final EntryState state = new EntryState();
                state.entry = entry;
                state.button = select;
                state.installedVersionCode = getInstalledVersionCode(entry.packageName);

                name.setText(orDash(entry.name));
                qt.setText(orDash(entry.qtVersion));
                abi.setText(orDash(entry.abi));
                size.setText(formatSize(entry.fileSize));
                select.setOnClickListener(new View.OnClickListener()
                {
                    @Override
                    public void onClick(View v)
                    {
                        if (!mBusy)
                            selectEntry(state);
                    }
                });
                mEntriesContainer.addView(row);
                mEntryStates.add(state);
            }
        }

        EntryState firstInstallable = null;
        for (int i = 0; i < mEntryStates.size(); i++)
        {
            if (!isUpToDate(mEntryStates.get(i)))
            {
                firstInstallable = mEntryStates.get(i);
                break;
            }
        }
        if (mProviderName != null && mProviderName.length() > 0 && firstInstallable != null)
        {
            selectEntry(firstInstallable);
        }
        else
        {
            mSelected = null;
            clearSelectedFields();
            if (mProviderName != null && mProviderName.length() > 0
                    && !mEntryStates.isEmpty())
                appendLog(getString(R.string.provider_install_already_installed,
                        mEntryStates.get(0).entry.packageName));
            updateActionState();
        }
    }

    private void selectEntry(EntryState state)
    {
        if (state == null)
            return;
        if (isUpToDate(state))
        {
            appendLog(getString(R.string.provider_install_already_installed,
                    state.entry.packageName));
            updateActionState();
            return;
        }
        mSelected = state;
        final ProviderIndex.Entry entry = state.entry;
        populateSelectedFields(entry);
        appendLog(getString(R.string.provider_selected,
                entry.packageName, entry.name, entry.qtVersion, entry.abi));
        appendLog("versionCode: " + entry.versionCode + " revision: " + entry.revision);
        appendLog("file: " + entry.fileName + " size: " + entry.fileSize);
        appendLog("sha256: " + entry.sha256);
        appendLog(getString(R.string.provider_download_url, entry.downloadUrl));
        if (state.installedVersionCode >= 0)
            appendLog("Installed versionCode: " + state.installedVersionCode
                    + ", available: " + entry.versionCode);
        else
            appendLog("Installed: not installed");
        appendLog("");
        appendLog(getString(R.string.provider_install_ready));
        updateActionState();
    }

    private String buildCopyText()
    {
        StringBuilder sb = new StringBuilder();
        sb.append("Request: ").append(mRequest.getText()).append('\n');
        sb.append("Caller: ").append(mCaller.getText()).append('\n');
        sb.append("Device ABI: ").append(mDeviceAbi.getText()).append('\n');
        sb.append("Provider: ").append(mProvider.getText()).append('\n');
        sb.append("Package: ").append(mPackage.getText()).append('\n');
        sb.append("Qt version: ").append(mQt.getText()).append('\n');
        sb.append("ABI: ").append(mAbiValue.getText()).append('\n');
        sb.append("Version code: ").append(mVersionCode.getText()).append('\n');
        sb.append("Revision: ").append(mRevision.getText()).append('\n');
        sb.append("File: ").append(mFile.getText()).append('\n');
        sb.append("Size: ").append(mSize.getText()).append('\n');
        sb.append("SHA256: ").append(mSha256.getText()).append('\n');
        sb.append("Download URL: ").append(mUrl.getText()).append("\n\n");
        sb.append(mDetail.getText());
        return sb.toString();
    }

    private void updateActionState()
    {
        mReload.setEnabled(!mBusy);
        mAction.setEnabled(!mBusy && mSelected != null && !isUpToDate(mSelected));
        for (int i = 0; i < mEntryStates.size(); i++)
        {
            EntryState state = mEntryStates.get(i);
            boolean upToDate = isUpToDate(state);
            boolean selected = state == mSelected && !upToDate;
            if (upToDate)
                state.button.setText(R.string.provider_index_installed);
            else if (selected)
                state.button.setText(R.string.provider_index_selected);
            else if (state.installedVersionCode >= 0)
                state.button.setText(R.string.provider_index_update);
            else
                state.button.setText(R.string.provider_index_select);
            state.button.setEnabled(!mBusy && !upToDate && !selected);
        }
    }

    @Override
    protected void onResume()
    {
        super.onResume();
        if (!mEntryStates.isEmpty())
            refreshInstalledStates();
    }

    private void appendLog(String line)
    {
        mLog.append(line).append('\n');
        mDetail.setText(mLog.toString());
    }

    private void setBusy(boolean busy, String status)
    {
        mBusy = busy;
        updateActionState();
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
                    List<ProviderIndex.Entry> matching =
                            ProviderIndex.filter(entries, mProviderName, mAbi);
                    return new Object[] { matching, null };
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
                mBusy = false;
                Exception e = (Exception) result[1];
                if (e != null)
                {
                    clearEntries();
                    mEntriesEmpty.setText(R.string.provider_index_failed);
                    mEntriesEmpty.setVisibility(View.VISIBLE);
                    appendLog(getString(R.string.provider_index_failed));
                    appendLog(String.valueOf(e));
                    setBusy(false, getString(R.string.provider_install_title));
                    finishWith("network_error", String.valueOf(e));
                    return;
                }
                List<ProviderIndex.Entry> entries = (List<ProviderIndex.Entry>) result[0];
                setBusy(false, getString(R.string.provider_install_title));
                appendLog("Matching providers: " + entries.size());
                populateEntries(entries);
                if (entries.isEmpty())
                {
                    appendLog(getString(R.string.provider_not_found));
                    finishWith("not_found", "No matching provider for " + mProviderName + " / " + mAbi);
                    return;
                }
            }
        }.execute();
    }

    private void startDownload()
    {
        if (mSelected == null || isUpToDate(mSelected))
        {
            if (mSelected != null)
                appendLog(getString(R.string.provider_install_already_installed,
                        mSelected.entry.packageName));
            updateActionState();
            return;
        }
        final ProviderIndex.Entry entry = mSelected.entry;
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
        String expectedName = mProviderName;
        if ((expectedName == null || expectedName.length() == 0) && mSelected != null)
            expectedName = mSelected.entry.name;
        if (expectedName != null)
            installed = QtProvider.find(this, expectedName);
        refreshInstalledStates();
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
            data.putExtra(EXTRA_PROVIDER_PACKAGE, mSelected.entry.packageName);
        setResult("installed".equals(result) ? RESULT_OK : RESULT_CANCELED, data);
        mStatus.setText(getString(R.string.provider_install_result, result));
    }
}
