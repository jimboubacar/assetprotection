package com.example.assetprotection.ui;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.CompoundButton;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;

import com.example.assetprotection.R;
import com.example.assetprotection.util.BaseActivity;
import com.example.assetprotection.util.Prefs;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.switchmaterial.SwitchMaterial;

public class SetupActivity extends BaseActivity {

    private static final int REQ_DEVICE_CRED = 43;

    private boolean suppress; // prevents listener loops when programmatically flipping toggles

    private BiometricPrompt biometricPrompt;
    private BiometricPrompt.PromptInfo promptInfo;
    private Runnable pendingAuthSuccess;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_setup);

        MaterialToolbar tb = findViewById(R.id.topAppBar);
        wireCommonToolbar(tb, /*showUp=*/true); //set showup to true
        if (tb != null) tb.setTitle(getString(R.string.welcome_title));

        setupAuthPrompt();

        SwitchMaterial swPersonal = findViewById(R.id.swPersonal);
        SwitchMaterial swApps = findViewById(R.id.swApps);
        SwitchMaterial swSystem = findViewById(R.id.swSystem);
        MaterialCheckBox cbProtectAll = findViewById(R.id.cbProtectAll);
        MaterialButton btnNext = findViewById(R.id.btnNext);

        // seed UI from prefs
        suppress = true;
        swPersonal.setChecked(Prefs.protectPersonal(this));
        swApps.setChecked(Prefs.protectApps(this));
        swSystem.setChecked(Prefs.protectSystem(this));
        cbProtectAll.setChecked(Prefs.protectAll(this));
        suppress = false;

        // gate OFF actions with strong auth
        swPersonal.setOnCheckedChangeListener(authOnDisable(enabled -> Prefs.setProtectPersonal(this, enabled)));
        swApps.setOnCheckedChangeListener(authOnDisable(enabled -> Prefs.setProtectApps(this, enabled)));
        swSystem.setOnCheckedChangeListener(authOnDisable(enabled -> Prefs.setProtectSystem(this, enabled)));
        cbProtectAll.setOnCheckedChangeListener(authOnDisable(enabled -> Prefs.setProtectAll(this, enabled)));

        btnNext.setOnClickListener(v -> {
            startActivity(new Intent(this, ConfirmActivity.class));
            finish();
        });
    }

    // Wrap a toggle so that turning it OFF requires strong authentication.
    private CompoundButton.OnCheckedChangeListener authOnDisable(ToggleApplier applier) {
        return (button, isChecked) -> {
            if (suppress) return;

            if (isChecked) {
                // Turning ON is allowed immediately
                applier.apply(true);
                return;
            }

            // User attempted to turn OFF; revert UI to ON until auth succeeds
            suppress = true;
            button.setChecked(true);
            suppress = false;

            if (!isDeviceSecure()) {
                // Absolute block: no screen lock; cannot disable
                new android.app.AlertDialog.Builder(this)
                        .setTitle(R.string.confirm_disable_title)
                        .setMessage(R.string.confirm_disable_fallback)
                        .setPositiveButton(R.string.open_settings, (d, w) ->
                                startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS)))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
                return;
            }

            // Device is secure; require biometric or device credential
            requestStrongAuth(() -> runOnUiThread(() -> {
                suppress = true;
                button.setChecked(false);
                suppress = false;
                applier.apply(false);
            }));
        };
    }



    private void setupAuthPrompt() {
        biometricPrompt = new BiometricPrompt(
                this,
                ContextCompat.getMainExecutor(this),
                new BiometricPrompt.AuthenticationCallback() {
                    @Override public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                        if (pendingAuthSuccess != null) pendingAuthSuccess.run();
                        pendingAuthSuccess = null;
                    }
                    @Override public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                        // If hardware/biometrics unavailable but device is secure, fall back to device credential screen
                        if (isDeviceSecure()
                                && errorCode != BiometricPrompt.ERROR_USER_CANCELED
                                && errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                            launchDeviceCredential();
                        }
                        pendingAuthSuccess = null;
                    }
                });

        promptInfo = new BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.confirm_disable_title))
                .setSubtitle(getString(R.string.confirm_disable_sub))
                .setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG
                                | BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build();
    }

    private void requestStrongAuth(Runnable onSuccess) {
        pendingAuthSuccess = onSuccess;

        biometricPrompt.authenticate(promptInfo);
    }

    private void launchDeviceCredential() {
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        if (km != null && km.isDeviceSecure()) {
            Intent i = km.createConfirmDeviceCredentialIntent(
                    getString(R.string.confirm_disable_title),
                    getString(R.string.confirm_disable_sub));
            if (i != null) {
                startActivityForResult(i, REQ_DEVICE_CRED);
            }
        }
    }

    private boolean isDeviceSecure() {
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        return km != null && km.isDeviceSecure();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_DEVICE_CRED) {
            if (resultCode == RESULT_OK && pendingAuthSuccess != null) {
                pendingAuthSuccess.run();
            }
            pendingAuthSuccess = null;
        }
    }

    private interface ToggleApplier { void apply(boolean enable); }
}
