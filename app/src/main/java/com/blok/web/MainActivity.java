package com.blok.web;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.TextView;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Watchdog.jadwal(this);
        if (BlokService.hidup) {
            TextView tv = new TextView(this);
            tv.setText("BlokWeb aktif");
            tv.setTextSize(22);
            tv.setGravity(Gravity.CENTER);
            setContentView(tv);
        } else {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            finish();
        }
    }
}
