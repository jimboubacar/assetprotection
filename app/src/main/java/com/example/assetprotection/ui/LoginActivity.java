// LoginActivity.java
package com.example.assetprotection.ui;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.ViewCompat;

import com.example.assetprotection.R;
import com.example.assetprotection.util.Prefs;

import java.util.concurrent.Executor;

public class LoginActivity extends AppCompatActivity {

    private static final int REQ_DEVICE_CREDENTIAL = 42;

    private BiometricPrompt biometricPrompt;
    private BiometricPrompt.PromptInfo promptInfo;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // ADD EDGE-TO-EDGE SETUP HERE - BEFORE setContentView()
        enableEdgeToEdge();

        setContentView(R.layout.activity_login);

        setupBiometric();

        Button btn = findViewById(R.id.btnAuth);
        btn.setOnClickListener(v -> {
            Toast.makeText(this, R.string.authenticate_to_continue, Toast.LENGTH_SHORT).show();
            startAuth();
        });
    }


    private void enableEdgeToEdge() {
        // Enable edge-to-edge (complements your transparent status/navigation bars)
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);


        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content), (view, windowInsets) -> {
            windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());

            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void setupBiometric() {
        Executor executor = ContextCompat.getMainExecutor(this);
        biometricPrompt = new BiometricPrompt(this, executor, new BiometricPrompt.AuthenticationCallback() {
            @Override public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) { goNext(); }
            @Override public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                Toast.makeText(LoginActivity.this, getString(R.string.auth_error, errString), Toast.LENGTH_SHORT).show();
            }
            @Override public void onAuthenticationFailed() {
                Toast.makeText(LoginActivity.this, R.string.auth_not_recognised, Toast.LENGTH_SHORT).show();
            }
        });

        promptInfo = new BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.login_title))
                .setSubtitle(getString(R.string.authenticate_to_continue))
                .setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG
                                | BiometricManager.Authenticators.DEVICE_CREDENTIAL
                ).build();
    }

    private void startAuth() {
        BiometricManager bm = BiometricManager.from(this);
        int can = bm.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_STRONG
                        | BiometricManager.Authenticators.DEVICE_CREDENTIAL);

        switch (can) {
            case BiometricManager.BIOMETRIC_SUCCESS:
                biometricPrompt.authenticate(promptInfo);
                break;
            case BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED:
                if (launchDeviceCredential()) {
                    Toast.makeText(this, R.string.auth_not_recognised, Toast.LENGTH_SHORT).show();
                    goNext();
                }
                break;
            case BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE:
            case BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE:
            default:
                if (launchDeviceCredential()) {
                    Toast.makeText(this, getString(R.string.auth_error, "Biometrics unavailable"), Toast.LENGTH_SHORT).show();
                    goNext();
                }
                break;
        }
    }

    private boolean launchDeviceCredential() {
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        if (km != null && km.isDeviceSecure()) {
            Intent i = km.createConfirmDeviceCredentialIntent(
                    getString(R.string.login_title),
                    getString(R.string.authenticate_to_continue));
            if (i != null) {
                startActivityForResult(i, REQ_DEVICE_CREDENTIAL);
                return false;
            }
        }
        return true;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_DEVICE_CREDENTIAL) {
            if (resultCode == RESULT_OK) goNext();
            else Toast.makeText(this, R.string.cancel, Toast.LENGTH_SHORT).show();
        }
    }

    private void goNext() {
        if (Prefs.isFirstRun(this)) {
            startActivity(new Intent(this, SetupActivity.class));
        } else {
            startActivity(new Intent(this, DashboardActivity.class));
        }
        finish();
    }
}