package com.example.assetprotection.util;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;


import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.example.assetprotection.R;
import com.example.assetprotection.ui.DashboardActivity;
import com.google.android.material.appbar.MaterialToolbar;

import java.util.ArrayList;
import java.util.List;

public abstract class BaseActivity extends AppCompatActivity {

    /* Request code shared by activities that need personal-data permissions */
    protected static final int REQ_PD_PERMS = 501;

    /* Wire the common toolbar. showUp=true shows a back arrow; false on Dashboard. */
    protected void wireCommonToolbar(MaterialToolbar tb, boolean showUp) {
        if (tb == null) return;

        if (showUp) {
            tb.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);

            // Modern back press handling
            tb.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        } else {
            tb.setNavigationIcon(null);
        }

        tb.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_dashboard) {
                startActivity(new Intent(this, DashboardActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                                | Intent.FLAG_ACTIVITY_SINGLE_TOP));
                return true;
            }
            return false;
        });
    }

    /* Ask for Contacts / Photos permissions if missing. Returns true if a request was launched. */
    protected boolean maybeAskPersonalPermissions() {
        List<String> perms = new ArrayList<>();

        // Check contacts permission
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
                != PackageManager.PERMISSION_GRANTED) {
            perms.add(Manifest.permission.READ_CONTACTS);
        }

        // Check photos permission based on Android version
        if (Build.VERSION.SDK_INT >= 33) {
            // Android 13+ uses READ_MEDIA_IMAGES
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES)
                    != PackageManager.PERMISSION_GRANTED) {
                perms.add(Manifest.permission.READ_MEDIA_IMAGES);
            }
        } else {
            // Android 12 and below uses READ_EXTERNAL_STORAGE
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                perms.add(Manifest.permission.READ_EXTERNAL_STORAGE);
            }
        }

        // Request permissions if any are missing
        if (!perms.isEmpty()) {
            ActivityCompat.requestPermissions(this,
                    perms.toArray(new String[0]),
                    REQ_PD_PERMS);
            return true;
        }

        return false;
    }



    /* Handle permission results - override in child activities if needed */
    protected void onPersonalPermissionsResult(boolean ignoredAllGranted) {

    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == REQ_PD_PERMS) {
            boolean allGranted = true;
            for (int result : grantResults) {
                if (result != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false;
                    break;
                }
            }
            onPersonalPermissionsResult(allGranted);
        }
    }

}