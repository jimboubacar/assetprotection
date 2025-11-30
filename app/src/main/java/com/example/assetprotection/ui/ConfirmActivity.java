package com.example.assetprotection.ui;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.assetprotection.R;
import com.example.assetprotection.core.ProtectionService;
import com.example.assetprotection.util.BaseActivity;
import com.example.assetprotection.util.Prefs;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

public class ConfirmActivity extends BaseActivity {

    private boolean needUsageAccess; // used across permission flow

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_confirm);

        MaterialToolbar tb = findViewById(R.id.topAppBar);
        wireCommonToolbar(tb, /*showUp=*/true);

        TextView tvSummary = findViewById(R.id.tvSummary);
        tvSummary.setText(Prefs.summary(this));

        //  Set a sane default on first launch
        if (Prefs.isFirstRun(this)) {
            Prefs.setMode(this, Prefs.MODE_BALANCED);
        }

        RadioGroup rg = findViewById(R.id.rgMode);
        RadioButton rbStrict = findViewById(R.id.rbStrict);
        RadioButton rbBalanced = findViewById(R.id.rbBalanced);
        RadioButton rbLight = findViewById(R.id.rbLight);

        String m = Prefs.getMode(this);
        rbStrict.setChecked(Prefs.MODE_STRICT.equals(m));
        rbBalanced.setChecked(Prefs.MODE_BALANCED.equals(m));
        rbLight.setChecked(Prefs.MODE_LIGHT.equals(m));

        MaterialButton start = findViewById(R.id.btnStart);
        start.setOnClickListener(v -> {
            // Save chosen mode
            String mode = Prefs.MODE_BALANCED;
            int id = rg.getCheckedRadioButtonId();
            if (id == R.id.rbStrict) mode = Prefs.MODE_STRICT;
            else if (id == R.id.rbLight) mode = Prefs.MODE_LIGHT;
            Prefs.setMode(this, mode);


            needUsageAccess = Prefs.protectApps(this) || Prefs.protectAll(this);

            // If Personal Data is enabled, request its permissions BEFORE starting the agent
            if (Prefs.protectPersonal(this) && maybeAskPersonalPermissions()) {
                // Wait for onRequestPermissionsResult
                return;
            }

            // Otherwise continue to Usage Access (if needed) or start agent
            proceedToUsageAccessOrStart();
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PD_PERMS) {
            proceedToUsageAccessOrStart();
        }
    }

    private void proceedToUsageAccessOrStart() {
        if (needUsageAccess) {
            new AlertDialog.Builder(this)
                    .setTitle(getString(R.string.grant_usage_access))
                    .setMessage(getString(R.string.usage_access_explain))
                    .setPositiveButton(getString(R.string.open_settings), (d, w) -> {
                        startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
                        startAgent();
                    })
                    .setNegativeButton(R.string.cancel, (d, w) -> startAgent())
                    .show();
        } else {
            startAgent();
        }
    }

    private void startAgent() {
        // Mark setup complete and enable only when we actually start the service
        Prefs.setFirstRun(this, false);
        Prefs.setEnabled(this, true);

        ProtectionService.start(this);
        startActivity(new Intent(this, DashboardActivity.class));
        finish();
    }
}
