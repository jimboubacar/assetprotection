package com.example.assetprotection.core;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.telephony.SmsMessage;
import android.util.Log;
import android.widget.Toast;

import com.example.assetprotection.R;
import com.example.assetprotection.util.NotificationHelper;
import com.example.assetprotection.util.Prefs;

public class SmsStopReceiver extends BroadcastReceiver {
    private static final String TAG = "SmsStopReceiver";
    private static final String STOP_CODE = "STOP123";

    @Override
    public void onReceive(Context context, Intent intent) {
        Log.d(TAG, "SMS received, checking for stop command");

        if (!"android.provider.Telephony.SMS_RECEIVED".equals(intent.getAction())) {
            return;
        }

        Bundle bundle = intent.getExtras();
        if (bundle == null) {
            return;
        }

        Object[] protocolDataUnits = (Object[]) bundle.get("Protocol Data Units");
        if (protocolDataUnits == null) {
            return;
        }

        for (Object pdu : protocolDataUnits) {
            SmsMessage message = SmsMessage.createFromPdu((byte[]) pdu, bundle.getString("format"));
            String body = message.getMessageBody();
            String sender = message.getOriginatingAddress();

            Log.d(TAG, "SMS from: " + sender + " - Body: " + body);

            if (STOP_CODE.equals(body.trim())) {
                Log.w(TAG, "Stop command received via SMS from: " + sender);

                // Stop protection
                Prefs.emergencyDisable(context);

                // Send confirmation SMS
                sendConfirmationSms(context, sender);

                // Show local notification
                showStopConfirmation(context);

                // Abort the broadcast so other apps don't see the SMS
                abortBroadcast();

                break; // Stop processing after finding the stop command
            }
        }
    }

    private void sendConfirmationSms(Context context, String phoneNumber) {
        try {
            android.telephony.SmsManager smsManager = android.telephony.SmsManager.getDefault();
            String confirmationMessage = context.getString(R.string.sms_stop_confirmation);
            smsManager.sendTextMessage(phoneNumber, null, confirmationMessage, null, null);
            Log.i(TAG, "Confirmation SMS sent to: " + phoneNumber);
        } catch (Exception e) {
            Log.e(TAG, "Failed to send confirmation SMS", e);
        }
    }

    private void showStopConfirmation(Context context) {
        Toast.makeText(context,
                "Protection stopped via SMS command",
                Toast.LENGTH_LONG).show();


        NotificationHelper.showAlert(context,
                "Protection Stopped",
                "Stopped remotely via SMS command");
    }
}
