package com.example.assetprotection.ui;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.assetprotection.R;
import com.example.assetprotection.model.AppInfo;
import com.example.assetprotection.util.BaseActivity;
import com.example.assetprotection.util.Prefs;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

public class AppSelectionActivity extends BaseActivity {

    private final List<AppInfo> allApps = new ArrayList<>();
    private AppListAdapter adapter;

    private RecyclerView rv;
    private TextView empty;
    private MaterialButton btnSave;

    private final Executor io = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_app_selection);

        MaterialToolbar tb = findViewById(R.id.topAppBar);
        if (tb != null) tb.setTitle(getString(R.string.app_selection_title));
        wireCommonToolbar(tb, /*showUp=*/true);

        rv = findViewById(R.id.rvApps);
        empty = findViewById(R.id.emptyView);
        btnSave = findViewById(R.id.btnSave);

        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setHasFixedSize(true);

        adapter = new AppListAdapter(() -> {
            updateSaveLabel();
            updateEmptyState();
        });
        rv.setAdapter(adapter);

        EditText search = findViewById(R.id.etSearch);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                adapter.filter(s.toString());
                updateEmptyState();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        btnSave.setOnClickListener(v -> {
            // Save using the full (unfiltered) list so filtered selections aren’t lost
            Set<String> sel = new java.util.HashSet<>();
            for (AppInfo ai : adapter.getAllItems()) {
                if (ai.selected) sel.add(ai.pkg);
            }
            Prefs.setSelectedApps(this, sel);
            startActivity(new Intent(this, ConfirmActivity.class));
            finish();
        });

        loadAppsAsync();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Lock rows if “Protect All” is ON
        if (adapter != null) {
            adapter.setProtectAllLocked(Prefs.protectAll(this));
        }
        updateSaveLabel();
        updateEmptyState();
    }

    //Load app list off the main thread; icons are deferred (adapter lazy loads/caches).
    private void loadAppsAsync() {
        io.execute(() -> {
            PackageManager pm = getPackageManager();

            // 1) Query all launcher activities
            Intent query = new Intent(Intent.ACTION_MAIN, null);
            query.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> ris = pm.queryIntentActivities(query, 0);


            LinkedHashSet<String> pkgs = new LinkedHashSet<>();
            for (ResolveInfo ri : ris) pkgs.add(ri.activityInfo.packageName);

            // 3) Sort by label (safe)
            List<String> sorted = new ArrayList<>(pkgs);
            sorted.sort((a, b) -> labelOf(pm, a).compareToIgnoreCase(labelOf(pm, b)));

            // 4) Build lightweight list (icon = null; adapter will load lazylly)
            Set<String> already = Prefs.getSelectedApps(this);
            boolean protectAll = Prefs.protectAll(this);

            List<AppInfo> tmp = new ArrayList<>(sorted.size());
            for (String pkg : sorted) {
                String label = labelOf(pm, pkg);
                boolean prechecked = protectAll || already.contains(pkg);
                tmp.add(new AppInfo( /*icon*/));
            }

            runOnUiThread(() -> {
                allApps.clear();
                allApps.addAll(tmp);
                adapter.setItems(allApps);
                adapter.setProtectAllLocked(protectAll);
                updateSaveLabel();     // uses getAllItems()
                updateEmptyState();    // uses getItems()
            });
        });
    }

    // Safe label lookup for a package.
    private static String labelOf(PackageManager pm, String pkg) {
        try {
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            CharSequence l = pm.getApplicationLabel(ai);
            return l.toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg; // fallback
        }
    }

    private void updateEmptyState() {
        boolean isEmpty = adapter.getItems().isEmpty(); // filtered/visible list
        rv.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        if (empty != null) empty.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
    }

    private void updateSaveLabel() {
        int selected = 0;
        for (AppInfo a : adapter.getAllItems()) { // full/unfiltered list
            if (a.selected) selected++;
        }
        btnSave.setText(getString(R.string.save_count, selected));
    }
}
