package com.example.assetprotection.ui;

import android.app.KeyguardManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.ViewCompat;

import com.example.assetprotection.R;
import com.example.assetprotection.core.ProtectionService;
import com.example.assetprotection.util.AccessibilityUtil;
import com.example.assetprotection.util.BaseActivity;
import com.example.assetprotection.util.Prefs;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

public class DashboardActivity extends BaseActivity {

    private TextView tvStatus, tvProtected;
    private android.app.AlertDialog batteryDialog;
    private android.app.AlertDialog accessibilityDialog;
    private android.app.AlertDialog disableDialog;

    private BiometricPrompt biometricPrompt;
    private BiometricPrompt.PromptInfo disablePromptInfo;

    // Guards against duplicate launches
    private boolean isAuthInProgress = false;
    private boolean showingAccDialog = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);


        enableEdgeToEdge();

        setContentView(R.layout.activity_dashboard);

        MaterialToolbar tb = findViewById(R.id.topAppBar);
        if (tb != null) tb.setTitle(getString(R.string.dashboard_title));

        wireCommonToolbar(tb, /*showUp=*/false); //show up is set to false

        setupDisableAuthPrompt();

        tvStatus    = findViewById(R.id.tvStatus);
        tvProtected = findViewById(R.id.tvProtected);
        MaterialButton btnToggle = findViewById(R.id.btnToggle);
        MaterialButton btnChange = findViewById(R.id.btnChange);
        MaterialButton btnLog    = findViewById(R.id.btnLog);
        MaterialButton btnMode   = findViewById(R.id.btnMode);

        btnToggle.setOnClickListener(v -> {
            boolean enabled = Prefs.isEnabled(this);
            if (enabled) {
                // turning OFF: must authenticate
                confirmDisableProtection();
            } else {
                // turning ON
                Prefs.setEnabled(this, true);

                // if personal is enabled, ask runtime perms now
                if (Prefs.protectPersonal(this)) {
                    maybeAskPersonalPermissions();
                }

                ProtectionService.start(this);
                refresh();
            }
        });

        btnChange.setOnClickListener(v -> startActivity(new Intent(this, SetupActivity.class)));
        btnLog.setOnClickListener(v -> startActivity(new Intent(this, ThreatLogActivity.class)));
        btnMode.setOnClickListener(v -> startActivity(new Intent(this, SecurityModeActivity.class)));

        // Setup emergency stop functionality
        setupEmergencyStop();

        maybeAskNotificationPermission();
    }


    private void enableEdgeToEdge() {
        // Enable edge-to-edge (complements your transparent status/navigation bars)
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);


        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content), (view, windowInsets) -> {
            var insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());

            MaterialToolbar toolbar = findViewById(R.id.topAppBar);
            if (toolbar != null) {
                toolbar.setPadding(insets.left, insets.top, insets.right, toolbar.getPaddingBottom());
            }
            return WindowInsetsCompat.CONSUMED;
        });
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        android.util.Log.d("DashboardActivity", " onNewIntent called - singleTop instance");

        setIntent(intent);

        if (Prefs.isEnabled(this)) {
            ProtectionService.start(this);
        }
        maybeAskIgnoreBatteryOptimisations();
        refresh();
    }

    private void setupEmergencyStop() {
        MaterialButton emergencyStopBtn = findViewById(R.id.btnEmergencyStop);

        if (emergencyStopBtn != null) {
            emergencyStopBtn.setOnClickListener(v -> showEmergencyStopDialog());
        }
    }

    // Show emergency stop - REQUIRES BIOMETRIC AUTHENTICATION FIRST
    private void showEmergencyStopDialog() {
        if (disableDialog != null && disableDialog.isShowing()) {
            return;
        }

        // Create a separate BiometricPrompt specifically for emergency stop
        BiometricPrompt emergencyBiometricPrompt = new BiometricPrompt(
                this,
                ContextCompat.getMainExecutor(this),
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                        // Only after successful authentication, show the confirmation dialog
                        showEmergencyStopConfirmation();
                    }

                    @Override
                    public void onAuthenticationFailed() {
                        android.widget.Toast.makeText(
                                DashboardActivity.this,
                                "Authentication failed. Try again.",
                                android.widget.Toast.LENGTH_SHORT
                        ).show();
                    }

                    @Override
                    public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                        if (errorCode != BiometricPrompt.ERROR_USER_CANCELED) {
                            android.widget.Toast.makeText(
                                    DashboardActivity.this,
                                    "Authentication error: " + errString,
                                    android.widget.Toast.LENGTH_SHORT
                            ).show();
                        }
                    }
                });

        // Create the prompt info for emergency stop
        BiometricPrompt.PromptInfo emergencyPromptInfo = new BiometricPrompt.PromptInfo.Builder()
                .setTitle("Emergency Stop - Authentication Required")
                .setSubtitle("Verify your identity to stop all protection")
                .setDescription("Biometric or device credential required for emergency stop")
                .setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG
                                | BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .setConfirmationRequired(true)
                .build();

        // Show the biometric authentication prompt
        emergencyBiometricPrompt.authenticate(emergencyPromptInfo);
    }

    // Show emergency stop confirmation dialog AFTER authentication
    private void showEmergencyStopConfirmation() {
        if (disableDialog != null && disableDialog.isShowing()) {
            return;
        }

        disableDialog = new android.app.AlertDialog.Builder(this)
                .setTitle("EMERGENCY STOP - FINAL CONFIRMATION")
                .setMessage(" CRITICAL SECURITY ACTION \n\nThis will immediately disable ALL protection monitoring.\n\nAre you absolutely sure?")
                .setPositiveButton("CONFIRM STOP PROTECTION", (dialog, which) -> emergencyStopProtection())
                .setNegativeButton("CANCEL", (dialog, which) -> android.widget.Toast.makeText(this,
                        "Emergency stop cancelled", android.widget.Toast.LENGTH_SHORT).show())
                .setCancelable(false)
                .setIcon(android.R.drawable.ic_dialog_alert)
                .create();

        disableDialog.setOnDismissListener(d -> disableDialog = null);
        disableDialog.show();
    }

    // Immediately stop all protection without authentication
    private void emergencyStopProtection() {

        Prefs.emergencyDisable(this);

        // Update UI immediately
        refresh();

        // Show confirmation
        android.widget.Toast.makeText(this, "All protection stopped", android.widget.Toast.LENGTH_LONG).show();
    }

    //Build biometric/device credential prompt used to turn protection OFF.
    private void setupDisableAuthPrompt() {
        biometricPrompt = new BiometricPrompt(
                this,
                ContextCompat.getMainExecutor(this),
                new BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                        isAuthInProgress = false; // clear guard
                        actuallyDisableProtection();
                    }

                    @Override
                    public void onAuthenticationFailed() {

                        android.widget.Toast.makeText(
                                DashboardActivity.this,
                                R.string.auth_not_recognised,
                                android.widget.Toast.LENGTH_SHORT
                        ).show();
                    }

                    @Override
                    public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                        isAuthInProgress = false; // user cancelled or system error
                        android.widget.Toast.makeText(
                                DashboardActivity.this,
                                getString(R.string.auth_error, errString),
                                android.widget.Toast.LENGTH_SHORT
                        ).show();
                    }
                });

        disablePromptInfo = new BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.confirm_disable_title))
                .setSubtitle(getString(R.string.confirm_disable_sub))
                .setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG
                                | BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build();
    }

    //Ask for device credential/biometric before disabling.
    private void confirmDisableProtection() {
        if (isAuthInProgress) return; // prevent duplicate prompts

        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        boolean secure = km != null && km.isDeviceSecure();
        if (!secure) {
            if (disableDialog != null && disableDialog.isShowing()) {
                return;
            }

            disableDialog = new android.app.AlertDialog.Builder(this)
                    .setTitle(R.string.confirm_disable_title)
                    .setMessage(R.string.confirm_disable_fallback)
                    .setPositiveButton(R.string.open_settings, (d, w) ->
                            startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS)))
                    .setNegativeButton(android.R.string.cancel, null)
                    .create();

            disableDialog.setOnDismissListener(d -> disableDialog = null);
            disableDialog.show();
            return;
        }

        isAuthInProgress = true;
        biometricPrompt.authenticate(disablePromptInfo);
    }

    // Only called after successful auth.
    private void actuallyDisableProtection() {
        Prefs.setEnabled(this, false);
        ProtectionService.stop(this);
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Prefs.isEnabled(this)) {
            // keep agent in sync if user changed settings elsewhere
            ProtectionService.start(this);
        }
        maybeAskIgnoreBatteryOptimisations();
        refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        // Dismiss dialogs to prevent window leaks
        dismissAllDialogs();
    }

    @Override
    protected void onStop() {
        super.onStop();
        // Safety net: if we leave the screen, don't allow a stale "in-progress" state
        isAuthInProgress = false;
        dismissAllDialogs();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        dismissAllDialogs();
    }

    private void dismissAllDialogs() {
        if (batteryDialog != null && batteryDialog.isShowing()) {
            batteryDialog.dismiss();
            batteryDialog = null;
        }
        if (accessibilityDialog != null && accessibilityDialog.isShowing()) {
            accessibilityDialog.dismiss();
            accessibilityDialog = null;
        }
        if (disableDialog != null && disableDialog.isShowing()) {
            disableDialog.dismiss();
            disableDialog = null;
        }
    }

    private void refresh() {
        boolean enabled = Prefs.isEnabled(this);
        boolean accOn   = AccessibilityUtil.isGuardEnabled(this);

        tvStatus.setText(enabled
                ? getString(R.string.status_protecting)
                : getString(R.string.status_paused));

        String prot = "Personal: " + (Prefs.protectPersonal(this) ? "✓" : "✗")
                + "  Apps: " + ((Prefs.protectApps(this) || Prefs.protectAll(this)) ? "✓" : "✗")
                + "  System: " + (Prefs.protectSystem(this) ? "✓" : "✗")
                + "  Mode: " + Prefs.getMode(this)
                + (enabled && !accOn ? " · Enforcement OFF" : "");
        tvProtected.setText(prot);

        // Update toggle button text
        MaterialButton btnToggle = findViewById(R.id.btnToggle);
        if (btnToggle != null) {
            btnToggle.setText(enabled ? "Disable Protection" : "Enable Protection");
        }

        // Show/hide emergency stop card
        MaterialCardView emergencyCard = findViewById(R.id.cardEmergencyStop);
        if (emergencyCard != null) {
            emergencyCard.setVisibility(enabled ? MaterialCardView.VISIBLE : MaterialCardView.GONE);
        }

        // One-time accessibility hint (with local control to avoid duplicate dialogs per resume)
        if (enabled && !accOn && !Prefs.wasAccessibilityHintShown(this) && !showingAccDialog) {
            showingAccDialog = true;
            Prefs.setAccessibilityHintShown(this, true);   // mark BEFORE showing

            if (accessibilityDialog != null && accessibilityDialog.isShowing()) {
                return;
            }

            accessibilityDialog = new android.app.AlertDialog.Builder(this)
                    .setTitle(R.string.enable_enforcement_title)
                    .setMessage(R.string.enable_enforcement_body)
                    .setOnDismissListener(d -> {
                        showingAccDialog = false;
                        accessibilityDialog = null;
                    })
                    .setPositiveButton(R.string.open_settings, (d, w) ->
                            startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                    .setNegativeButton(android.R.string.cancel, null)
                    .create();
            accessibilityDialog.show();
        } else if (accOn) {
            // If user enabled accessibility, reset the local guard
            showingAccDialog = false;
        }
    }

    private void maybeAskNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && !nm.areNotificationsEnabled()) {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1001);
            }
        }
    }

    private void maybeAskIgnoreBatteryOptimisations() {
        android.os.PowerManager pm =
                (android.os.PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
            // Prevent duplicate dialogs
            if (batteryDialog != null && batteryDialog.isShowing()) {
                return;
            }

            batteryDialog = new android.app.AlertDialog.Builder(this)
                    .setTitle(R.string.battery_title)
                    .setMessage(R.string.battery_body)
                    .setPositiveButton(R.string.open_settings, (d, w) -> {
                        Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                        i.setData(Uri.parse("package:" + getPackageName()));
                        startActivity(i);
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .setOnDismissListener(d -> batteryDialog = null)
                    .create();
            batteryDialog.show();
        }
    }
}