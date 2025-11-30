package com.example.assetprotection.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.WorkerThread;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

public class ThreatLogDbHelper extends SQLiteOpenHelper {
    private static final String DB_NAME = "threatlog.db";
    private static final int DB_VER = 1;

    private static final String T_LOGS = "logs";
    private static final String C_ID = "id";
    private static final String C_TS = "ts";
    private static final String C_TYPE = "type";
    private static final String C_MSG = "message";
    private static final String C_ALERT = "alert";

    // Single thread executor for DB work (keeps I/O off the UI thread)
    private final Executor io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    public ThreatLogDbHelper(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VER);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + T_LOGS + " (" +
                C_ID + " INTEGER PRIMARY KEY AUTOINCREMENT," +
                C_TS + " TEXT NOT NULL," +
                C_TYPE + " TEXT NOT NULL," +
                C_MSG + " TEXT NOT NULL," +
                C_ALERT + " INTEGER NOT NULL DEFAULT 0)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {

    }

    // Synchronous API (call from a background thread)

    @WorkerThread
    public void insert(String ts, String type, String message, boolean alert) {
        try (SQLiteDatabase db = getWritableDatabase()) {
            ContentValues cv = new ContentValues();
            cv.put(C_TS, ts);
            cv.put(C_TYPE, type);
            cv.put(C_MSG, message);
            cv.put(C_ALERT, alert ? 1 : 0);
            db.insert(T_LOGS, null, cv);
        }

    }

    @WorkerThread
    public List<String> getAll() {
        List<String> list = new ArrayList<>();
        try (SQLiteDatabase db = getReadableDatabase();
             Cursor c = db.rawQuery(
                     "SELECT " + C_TS + "," + C_TYPE + "," + C_MSG + "," + C_ALERT +
                             " FROM " + T_LOGS +
                             " ORDER BY " + C_ID + " DESC", null)) {
            while (c.moveToNext()) {
                String ts = c.getString(0);
                String type = c.getString(1);
                String msg = c.getString(2);
                boolean alert = c.getInt(3) == 1;
                list.add((alert ? "Warning " : "Success ") + ts + " • " + type + " • " + msg);
            }
        }

        return list;
    }

    // Asynchronous convenience API (safe to call from UI)

    public interface Callback<T> { void onResult(T result); }

    //Reads on the DB executor and returns results on the main thread.
    public void getAllAsync(Callback<List<String>> callback) {
        io.execute(() -> {
            List<String> data = getAll(); // background
            main.post(() -> callback.onResult(data)); // back to UI
        });
    }
}

