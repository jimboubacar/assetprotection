package com.example.assetprotection.core;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import androidx.core.app.NotificationCompat;

import com.example.assetprotection.R;
import com.example.assetprotection.util.Prefs;

public class QuickSettingsTileService extends TileService {

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTile();
    }

    private void updateTile() {
        Tile tile = getQsTile();
        if (tile == null) return;

        boolean isActive = Prefs.isEnabled(this);
        tile.setState(isActive ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setLabel(isActive ? "Protection ON" : "Protection OFF");
        tile.updateTile();
    }

    @Override
    public void onClick() {
        boolean isActive = Prefs.isEnabled(this);
        if (isActive) {
            // Stop protection
            Prefs.emergencyDisable(this);
            showEmergencyStopNotification();
        } else {
            // Start protection
            Prefs.setEnabled(this, true);
            ProtectionService.start(this);
        }
        updateTile();
    }

    private void showEmergencyStopNotification() {
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, "alerts")
                .setSmallIcon(R.drawable.ic_shield)
                .setContentTitle("Protection Stopped")
                .setContentText("All monitoring and enforcement has been disabled")
                .setPriority(NotificationCompat.PRIORITY_HIGH);

        android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.notify(999, builder.build());
    }
}
