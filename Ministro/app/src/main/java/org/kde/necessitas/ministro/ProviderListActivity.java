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

import java.util.ArrayList;
import java.util.List;

import org.kde.ministro.QtProvider;
import org.kde.ministro.QtProviderHealth;
import org.kde.ministro.QtProviderInfo;
import org.kde.ministro.QtProviderInfoActivity;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;

public class ProviderListActivity extends Activity
{
    private static final String PROVIDER_PREFIX = "org.kde.ministro.provider.";

    private static class ProviderRow
    {
        QtProviderInfo info;
        String name;
        String abi;
        boolean healthOk;
    }

    private TextView mStatus;
    private ListView mList;
    private ProviderAdapter mAdapter;
    private final ArrayList<ProviderRow> mRows = new ArrayList<ProviderRow>();

    private class ProviderAdapter extends BaseAdapter
    {
        public int getCount() { return mRows.size(); }

        public Object getItem(int position) { return mRows.get(position); }

        public long getItemId(int position) { return position; }

        public View getView(int position, View convertView, ViewGroup parent)
        {
            View rowView = convertView;
            if (rowView == null)
            {
                rowView = LayoutInflater.from(ProviderListActivity.this)
                        .inflate(R.layout.provider_list_item, parent, false);
            }

            final ProviderRow row = mRows.get(position);

            TextView name = (TextView) rowView.findViewById(R.id.provider_item_name);
            TextView pkg = (TextView) rowView.findViewById(R.id.provider_item_package);
            TextView version = (TextView) rowView.findViewById(R.id.provider_item_version);
            TextView abi = (TextView) rowView.findViewById(R.id.provider_item_abi);
            TextView libs = (TextView) rowView.findViewById(R.id.provider_item_libs);
            TextView health = (TextView) rowView.findViewById(R.id.provider_item_health);
            Button infoButton = (Button) rowView.findViewById(R.id.provider_item_info);
            Button updateButton = (Button) rowView.findViewById(R.id.provider_item_update);

            name.setText(row.name);
            pkg.setText(row.info.getPackageName());
            version.setText(row.info.getVersionName());
            abi.setText(row.abi);
            libs.setText(String.valueOf(row.info.getLibraries().size()));
            health.setText(row.healthOk
                    ? R.string.provider_health_ok : R.string.provider_health_fail);
            health.setTextColor(getResources().getColor(
                    row.healthOk ? R.color.provider_health_ok : R.color.provider_health_fail));

            infoButton.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    QtProviderInfoActivity.start(ProviderListActivity.this,
                            row.info.getPackageName());
                }
            });
            updateButton.setOnClickListener(new View.OnClickListener()
            {
                @Override
                public void onClick(View v)
                {
                    Intent i = new Intent(ProviderListActivity.this,
                            ProviderInstallActivity.class);
                    i.putExtra(ProviderInstallActivity.EXTRA_PROVIDER_NAME, row.name);
                    i.putExtra(ProviderInstallActivity.EXTRA_PROVIDER_PACKAGE,
                            row.info.getPackageName());
                    i.putExtra(ProviderInstallActivity.EXTRA_ABI, row.abi);
                    startActivity(i);
                }
            });
            return rowView;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.provider_list);

        mStatus = (TextView) findViewById(R.id.provider_status);
        ListView list = (ListView) findViewById(R.id.provider_list);
        mList = list;
        mAdapter = new ProviderAdapter();
        list.setAdapter(mAdapter);
        list.setEmptyView(findViewById(R.id.provider_empty));
        list.setOnItemClickListener(new AdapterView.OnItemClickListener()
        {
            @Override
            public void onItemClick(AdapterView<?> parent, View view,
                                    int position, long id)
            {
                if (position < 0 || position >= mRows.size())
                    return;
                QtProviderInfoActivity.start(ProviderListActivity.this,
                        mRows.get(position).info.getPackageName());
            }
        });

        ((Button) findViewById(R.id.provider_refresh)).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                refresh();
            }
        });
        ((Button) findViewById(R.id.provider_install)).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                startActivity(new Intent(ProviderListActivity.this,
                        ProviderInstallActivity.class));
            }
        });
    }

    @Override
    protected void onResume()
    {
        super.onResume();
        refresh();
    }

    private static String providerName(String packageName)
    {
        if (packageName != null && packageName.startsWith(PROVIDER_PREFIX))
            return packageName.substring(PROVIDER_PREFIX.length());
        return String.valueOf(packageName);
    }

    private static String providerAbi(QtProviderInfo info)
    {
        String version = info.getVersionName();
        if (version != null)
        {
            int dash = version.lastIndexOf('-');
            if (dash >= 0 && dash + 1 < version.length())
            {
                String abi = version.substring(dash + 1);
                if (abi.equals("armeabi-v7a") || abi.equals("arm64-v8a")
                        || abi.equals("x86") || abi.equals("x86_64"))
                    return abi;
            }
        }
        return "unknown";
    }

    private static boolean providerHealth(Context context, QtProviderInfo info)
    {
        try
        {
            return QtProviderHealth.allOk(QtProviderHealth.check(context, info));
        }
        catch (Throwable t)
        {
            return false;
        }
    }

    private void refresh()
    {
        mRows.clear();
        List<QtProviderInfo> providers = QtProvider.findAll(this);
        for (QtProviderInfo p : providers)
        {
            ProviderRow row = new ProviderRow();
            row.info = p;
            row.name = providerName(p.getPackageName());
            row.abi = providerAbi(p);
            row.healthOk = providerHealth(this, p);
            mRows.add(row);
        }
        if (providers.isEmpty())
        {
            mStatus.setText(R.string.provider_none_installed);
        }
        else
        {
            mStatus.setText(getString(R.string.provider_count, providers.size()));
        }
        mAdapter.notifyDataSetChanged();
    }
}
