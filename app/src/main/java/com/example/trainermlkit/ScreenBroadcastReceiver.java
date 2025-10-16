package com.example.trainermlkit;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

public class ScreenBroadcastReceiver extends BroadcastReceiver {
    private static final String TAG = "ScreenBR";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        Log.i(TAG, "Received: " + action);
        // Podrías enviar un broadcast local o usar un callback para pausar la detección.
        // Ejemplo: si pantalla OFF -> pausar análisis, si ON -> reanudar.
    }
}
