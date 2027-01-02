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
import org.kde.ministro.QtProviderInfo;
import org.kde.ministro.QtProviderInfoActivity;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;

public class ProviderListActivity extends Activity
{
    private TextView mStatus;
    private ArrayAdapter<String> mAdapter;
    private final ArrayList<String> mItems = new ArrayList<String>();
    private final ArrayList<QtProviderInfo> mProviders = new ArrayList<QtProviderInfo>();

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.provider_list);

        mStatus = (TextView) findViewById(R.id.provider_status);
        ListView list = (ListView) findViewById(R.id.provider_list);
        mAdapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, mItems);
        list.setAdapter(mAdapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener()
        {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id)
            {
                if (position < 0 || position >= mProviders.size())
                    return;
                QtProviderInfo info = mProviders.get(position);
                startActivity(QtProviderInfoActivity.createIntent(ProviderListActivity.this, info.getPackageName()));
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
                Intent i = new Intent(ProviderListActivity.this, ProviderInstallActivity.class);
                startActivity(i);
            }
        });
    }

    @Override
    protected void onResume()
    {
        super.onResume();
        refresh();
    }

    private void refresh()
    {
        mItems.clear();
        mProviders.clear();
        List<QtProviderInfo> providers = QtProvider.findAll(this);
        mProviders.addAll(providers);
        if (providers.isEmpty())
        {
            mStatus.setText(R.string.provider_none_installed);
        }
        else
        {
            mStatus.setText(getString(R.string.qt_libs_loaded, providers.size()));
            for (QtProviderInfo p : providers)
            {
                StringBuilder sb = new StringBuilder();
                sb.append(p.getPackageName());
                sb.append("\n").append(p.getVersionName());
                sb.append("  libs=").append(p.getLibraries().size());
                sb.append("\n").append(p.getNativeLibraryDir());
                mItems.add(sb.toString());
            }
        }
        mAdapter.notifyDataSetChanged();
    }
}
