package com.example.assetprotection.ui;

import android.os.Bundle;
import android.widget.RadioButton;
import android.widget.RadioGroup;

import androidx.annotation.Nullable;

import com.example.assetprotection.R;
import com.example.assetprotection.core.ProtectionService;
import com.example.assetprotection.util.BaseActivity;
import com.example.assetprotection.util.Prefs;
import com.google.android.material.appbar.MaterialToolbar;

public class SecurityModeActivity extends BaseActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_security_mode);

        // Top app bar: back arrow + Dashboard action
        MaterialToolbar topAppBar = findViewById(R.id.topAppBar);
        wireCommonToolbar(topAppBar, /*showUp=*/true);
        if (topAppBar != null) {
            topAppBar.setTitle(getString(R.string.mode_title));
        }

        RadioGroup modeRadioGroup = findViewById(R.id.rgMode2);
        RadioButton strictModeRadioButton = findViewById(R.id.rbStrict2);
        RadioButton balancedModeRadioButton = findViewById(R.id.rbBalanced2);
        RadioButton lightModeRadioButton = findViewById(R.id.rbLight2);

        // Preselect current mode
        String currentMode = Prefs.getMode(this);
        strictModeRadioButton.setChecked(Prefs.MODE_STRICT.equals(currentMode));
        balancedModeRadioButton.setChecked(Prefs.MODE_BALANCED.equals(currentMode));
        lightModeRadioButton.setChecked(Prefs.MODE_LIGHT.equals(currentMode));

        modeRadioGroup.setOnCheckedChangeListener((radioGroup, checkedRadioButtonId) -> {
            if (checkedRadioButtonId == R.id.rbStrict2) {
                Prefs.setMode(this, Prefs.MODE_STRICT);
            } else if (checkedRadioButtonId == R.id.rbLight2) {
                Prefs.setMode(this, Prefs.MODE_LIGHT);
            } else {
                Prefs.setMode(this, Prefs.MODE_BALANCED);
            }

            // Apply immediately: restart agent if protection is enabled
            if (Prefs.isEnabled(this)) {
                ProtectionService.start(this);
            }

            finish();
        });
    }
}
