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

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity
{
    private TextView m_status = null;

    @Override
    public void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        m_status = (TextView) findViewById(R.id.main_status);
        updateStatus();

        ((Button) findViewById(R.id.install_provider)).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                startActivity(new Intent(MainActivity.this, ProviderInstallActivity.class));
            }
        });

        ((Button) findViewById(R.id.install_qt_libs)).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                startActivity(new Intent(MainActivity.this, MinistroActivity.class));
            }
        });

        ((Button) findViewById(R.id.manage_providers)).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                startActivity(new Intent(MainActivity.this, ProviderListActivity.class));
            }
        });

        ((Button) findViewById(R.id.open_settings)).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                startActivity(new Intent(MainActivity.this, MinistroConfigActivity.class));
            }
        });

        ((Button) findViewById(R.id.show_about)).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                showAbout();
            }
        });
    }

    private void updateStatus()
    {
        try
        {
            String version = getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName;
            m_status.setText(getString(R.string.main_status, version));
        }
        catch (PackageManager.NameNotFoundException e)
        {
            m_status.setText(R.string.main_status_unknown);
        }
    }

    private void showAbout()
    {
        new AlertDialog.Builder(this)
            .setTitle(R.string.main_about)
            .setMessage(R.string.main_about_message)
            .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener()
            {
                @Override
                public void onClick(DialogInterface dialog, int which)
                {
                    dialog.dismiss();
                }
            })
            .show();
    }
}
