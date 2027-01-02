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

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class QtPreloadActivity extends Activity
{
    public static final String EXTRA_ERROR_TITLE =
            "org.kde.ministro.extra.ERROR_TITLE";
    public static final String EXTRA_ERROR_DETAIL =
            "org.kde.ministro.extra.ERROR_DETAIL";
    public static final String EXTRA_PROVIDER_PACKAGE =
            "org.kde.ministro.extra.PROVIDER_PACKAGE";

    public static final String ACTION_REQUEST_PROVIDER =
            "org.kde.ministro.action.REQUEST_PROVIDER";
    public static final String EXTRA_PROVIDER_NAME =
            "org.kde.ministro.extra.PROVIDER_NAME";
    public static final String EXTRA_ABI =
            "org.kde.ministro.extra.ABI";
    public static final String EXTRA_CALLER_PACKAGE =
            "org.kde.ministro.extra.CALLER_PACKAGE";
    public static final String EXTRA_RESULT =
            "org.kde.ministro.extra.RESULT";
    public static final String EXTRA_RESULT_MESSAGE =
            "org.kde.ministro.extra.RESULT_MESSAGE";
    private static final int REQ_INSTALL_PROVIDER = 7001;
    private static final String MANAGER_PACKAGE = "org.kde.necessitas.ministro";

    private TextView mStatus;
    private TextView mDetail;
    private ProgressBar mProgress;
    private final StringBuilder mLog = new StringBuilder();
    private boolean mInstallRequested = false;

    public static void showError(Context context, String title, String detail,
                                 String providerPackage)
    {
        Intent intent = new Intent(context, QtPreloadActivity.class);
        intent.putExtra(EXTRA_ERROR_TITLE, title);
        intent.putExtra(EXTRA_ERROR_DETAIL, detail);
        if (providerPackage != null && providerPackage.length() > 0)
            intent.putExtra(EXTRA_PROVIDER_PACKAGE, providerPackage);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }

    protected String getProviderName()
    {
        return null;
    }

    protected Class<?> getNextActivityClass()
    {
        return null;
    }

    protected Intent createNextIntent(QtProviderInfo provider)
    {
        Class<?> cls = getNextActivityClass();
        if (cls == null)
            return null;
        return new Intent(this, cls);
    }

    protected void onPreload(QtProviderInfo provider, StringBuilder log) throws Throwable
    {
    }

    @Override
    public void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        buildUi();

        String errorDetail = getIntent().getStringExtra(EXTRA_ERROR_DETAIL);
        if (errorDetail != null)
        {
            String title = getIntent().getStringExtra(EXTRA_ERROR_TITLE);
            if (title == null || title.length() == 0)
                title = "Qt load failed";
            showErrorState(title, errorDetail);
            return;
        }

        mStatus.setText("Loading Qt libraries...");
        appendLog("Status: loading");
        appendLog("App: " + getPackageName());
        appendLog("Files dir: " + getFilesDir());
        appendLog("Native dir: " + getApplicationInfo().nativeLibraryDir);
        appendLog("");

        // UI 线程 post：先让加载页绘制出来，不是工作线程。
        mDetail.post(new Runnable()
        {
            public void run()
            {
                runPreload();
            }
        });
    }

    private void buildUi()
    {
        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (16 * density);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        mStatus = new TextView(this);
        mStatus.setTextSize(20);
        mStatus.setTypeface(Typeface.DEFAULT_BOLD);
        mStatus.setText("Loading...");
        root.addView(mStatus);

        mProgress = new ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        mProgress.setIndeterminate(true);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        progressParams.topMargin = pad / 2;
        root.addView(mProgress, progressParams);

        ScrollView scroll = new ScrollView(this);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1);
        scrollParams.topMargin = pad / 2;
        root.addView(scroll, scrollParams);

        mDetail = new TextView(this);
        mDetail.setTypeface(Typeface.MONOSPACE);
        mDetail.setTextSize(13);
        mDetail.setTextIsSelectable(true);
        scroll.addView(mDetail);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams buttonsParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        buttonsParams.topMargin = pad / 2;
        root.addView(buttons, buttonsParams);

        Button copy = new Button(this);
        copy.setText("Copy");
        buttons.addView(copy, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        copy.setOnClickListener(new View.OnClickListener()
        {
            public void onClick(View v)
            {
                ClipboardManager cm = (ClipboardManager)
                        getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("Qt preload",
                        mStatus.getText() + "\n\n" + mDetail.getText()));
                Toast.makeText(QtPreloadActivity.this,
                        "Copied", Toast.LENGTH_SHORT).show();
            }
        });

        final String providerPackage = getIntent().getStringExtra(EXTRA_PROVIDER_PACKAGE);
        if (providerPackage != null && providerPackage.length() > 0)
        {
            Button info = new Button(this);
            info.setText("Provider Info");
            buttons.addView(info, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            info.setOnClickListener(new View.OnClickListener()
            {
                public void onClick(View v)
                {
                    QtProviderInfoActivity.start(QtPreloadActivity.this, providerPackage);
                }
            });
        }

        Button close = new Button(this);
        close.setText("Close");
        buttons.addView(close, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        close.setOnClickListener(new View.OnClickListener()
        {
            public void onClick(View v)
            {
                finish();
            }
        });

        setContentView(root);
    }

    private void appendLog(String line)
    {
        mLog.append(line).append('\n');
        mDetail.setText(mLog.toString());
    }

    private void runPreload()
    {
        try
        {
            String providerName = getProviderName();
            appendLog("Provider name: " + providerName);
            if (providerName == null || providerName.length() == 0)
                throw new IllegalStateException("Provider name is not configured");

            appendLog("Step: finding provider...");
            QtProviderInfo provider = QtProvider.find(this, providerName);
            if (provider == null)
            {
                String providerPackage = "org.kde.ministro.provider." + providerName;
                appendLog("Provider not installed: " + providerPackage);
                appendLog("Device ABI: " + (Build.VERSION.SDK_INT >= 21 && Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0
                        ? Build.SUPPORTED_ABIS[0] : Build.CPU_ABI));
                appendLog("Manager package: " + MANAGER_PACKAGE);
                if (!mInstallRequested && requestProviderInstall(providerName, providerPackage))
                {
                    mInstallRequested = true;
                    mStatus.setText("Requesting Ministro Manager...");
                    appendLog("");
                    appendLog("Step: requesting Ministro Manager to install provider...");
                    appendLog("Waiting for install result, then retry.");
                    mDetail.setText(mLog.toString());
                    return;
                }
                throw new IllegalStateException("Provider not installed: " + providerPackage);
            }

            appendLog("Provider package: " + provider.getPackageName());
            appendLog("Provider version: " + provider.getVersionName());
            appendLog("Provider native dir: " + provider.getNativeLibraryDir());
            appendLog("Provider libraries: " + provider.getLibraries().size());
            for (String lib : provider.getLibraries())
                appendLog("  lib: " + lib);

            appendLog("");
            appendLog("Provider health:");
            List<QtProviderHealth.Item> health = QtProviderHealth.check(this, provider);
            for (QtProviderHealth.Item item : health)
                appendLog("  " + item.toString());
            appendLog("");

            appendLog("Step: preparing...");
            onPreload(provider, mLog);
            mDetail.setText(mLog.toString());

            appendLog("");
            appendLog("Runtime check:");
            appendLog(QtRuntimeCheck.format(new ArrayList<String>()));

            Intent next = createNextIntent(provider);
            if (next == null)
                throw new IllegalStateException("Next activity is not configured");

            appendLog("Step: starting " + next.getComponent());
            mStatus.setText("Starting...");
            mDetail.setText(mLog.toString());
            startActivity(next);
            finish();
        }
        catch (Throwable t)
        {
            fail("Qt preload failed", t);
        }
    }

    private boolean requestProviderInstall(String providerName, String providerPackage)
    {
        Intent intent = new Intent(ACTION_REQUEST_PROVIDER);
        intent.setPackage(MANAGER_PACKAGE);
        intent.putExtra(EXTRA_PROVIDER_NAME, providerName);
        intent.putExtra(EXTRA_PROVIDER_PACKAGE, providerPackage);
        intent.putExtra(EXTRA_CALLER_PACKAGE, getPackageName());
        if (Build.VERSION.SDK_INT >= 21 && Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0)
            intent.putExtra(EXTRA_ABI, Build.SUPPORTED_ABIS[0]);
        else
            intent.putExtra(EXTRA_ABI, Build.CPU_ABI);
        try
        {
            if (intent.resolveActivity(getPackageManager()) == null)
            {
                appendLog("Ministro Manager not found: " + MANAGER_PACKAGE);
                return false;
            }
            startActivityForResult(intent, REQ_INSTALL_PROVIDER);
            appendLog("Started: " + intent);
            return true;
        }
        catch (Throwable t)
        {
            appendLog("Failed to start Ministro Manager: " + t);
            return false;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data)
    {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_INSTALL_PROVIDER)
            return;

        String result = data != null ? data.getStringExtra(EXTRA_RESULT) : null;
        String message = data != null ? data.getStringExtra(EXTRA_RESULT_MESSAGE) : null;
        appendLog("");
        appendLog("Manager resultCode: " + resultCode);
        appendLog("Manager result: " + String.valueOf(result));
        appendLog("Manager message: " + String.valueOf(message));
        appendLog("Step: retrying provider lookup...");
        mStatus.setText("Loading Qt libraries...");
        mProgress.setIndeterminate(true);
        mProgress.setVisibility(View.VISIBLE);
        mDetail.setText(mLog.toString());
        runPreload();
    }

    private void fail(String title, Throwable t)
    {
        appendLog("");
        appendLog("ERROR: " + t.getClass().getName() + ": " + t.getMessage());
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        appendLog(sw.toString());
        appendLog("Files dir: " + getFilesDir());
        appendLog("Native dir: " + getApplicationInfo().nativeLibraryDir);
        showErrorState(title, mLog.toString());
    }

    private void showErrorState(String title, String detail)
    {
        mStatus.setText(title);
        mProgress.setIndeterminate(false);
        mProgress.setVisibility(View.GONE);
        mDetail.setText(detail);
    }
}
