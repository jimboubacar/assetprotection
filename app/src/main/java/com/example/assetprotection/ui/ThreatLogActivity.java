package com.example.assetprotection.ui;

import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.example.assetprotection.R;
import com.example.assetprotection.data.ThreatLogDbHelper;
import com.example.assetprotection.util.BaseActivity;
import com.google.android.material.appbar.MaterialToolbar;

import java.util.ArrayList;

public class ThreatLogActivity extends BaseActivity {

    private ArrayAdapter<String> adapter;
    private ThreatLogDbHelper db;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_threat_log);

        // Top app bar: back arrow + Dashboard action
        MaterialToolbar tb = findViewById(R.id.topAppBar);
        wireCommonToolbar(tb, /*showUp=*/true);
        if (tb != null) tb.setTitle(getString(R.string.threat_log));

        db = new ThreatLogDbHelper(this);

        ListView lv = findViewById(R.id.lvLog);

        //  Empty state view
        TextView empty = findViewById(R.id.emptyView);
        lv.setEmptyView(empty);

        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<>());
        lv.setAdapter(adapter);

        refreshLog();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshLog();
    }

    private void refreshLog() {
        // db is your ThreatLogDbHelper field
        db.getAllAsync(list -> {
            adapter.clear();
            adapter.addAll(list);
            adapter.notifyDataSetChanged();

        });
    }

}
