
package com.example.lakbay;

import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.database.ContentObserver;
import android.graphics.Color;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayDeque;

public class BatteryModeActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "lakbay_battery_mode";
    private static final String KEY_ENABLED = "brightness_enabled";
    private static final String KEY_ORIGINAL_SAVED = "brightness_original_saved";
    private static final String KEY_ORIGINAL_BRIGHTNESS = "brightness_original_value";
    private static final String KEY_ORIGINAL_MODE = "brightness_original_mode";

    private static final int TARGET_BRIGHTNESS = 45;

    private static final int ACTION_NONE = 0;
    private static final int ACTION_ENABLE = 1;
    private static final int ACTION_DISABLE = 2;

    private static final long BATTERY_REFRESH_INTERVAL = 60000L;

    private static final int BATTERY_RED = Color.rgb(217, 66, 66);
    private static final int BATTERY_ORANGE = Color.rgb(232, 165, 46);
    private static final int BATTERY_GREEN = Color.rgb(39, 150, 92);

    private TextView txtBatteryPercentage;
    private TextView txtBatteryEstimate;
    private TextView txtBatteryEstimateLabel;
    private TextView txtBatteryStatusTitle;
    private TextView txtBatteryStatusMessage;
    private TextView txtBrightnessStatus;

    private ProgressBar progressBatteryLevel;

    private MaterialCardView cardBatteryWarning;

    private SwitchCompat switchBatteryBrightness;

    private MaterialButton btnBatteryBack;

    private BatteryManager batteryManager;

    private SharedPreferences preferences;

    private int currentBatteryLevel = -1;
    private int currentBatteryStatus = BatteryManager.BATTERY_STATUS_UNKNOWN;
    private int currentBatteryHealth = BatteryManager.BATTERY_HEALTH_UNKNOWN;

    private boolean batteryReceiverRegistered = false;
    private boolean switchChangeSuppressed = false;
    private boolean brightnessObserverRegistered = false;

    private boolean pendingBrightnessPermission = false;

    private int pendingBrightnessAction = ACTION_NONE;

    private final android.os.Handler mainHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());

    private final ArrayDeque<BatterySample> batterySamples =
            new ArrayDeque<>();

    private final BroadcastReceiver batteryReceiver =
            new BroadcastReceiver() {

                @Override
                public void onReceive(
                        Context context,
                        Intent intent
                ) {

                    if (intent != null) {
                        updateBatteryInformation(intent);
                    }
                }
            };

    private final Runnable batteryRefreshRunnable =
            new Runnable() {

                @Override
                public void run() {

                    if (isFinishing() || isDestroyed()) {
                        return;
                    }

                    Intent batteryIntent = registerReceiver(
                            null,
                            new IntentFilter(Intent.ACTION_BATTERY_CHANGED)
                    );

                    if (batteryIntent != null) {
                        updateBatteryInformation(batteryIntent);
                    }

                    mainHandler.postDelayed(
                            this,
                            BATTERY_REFRESH_INTERVAL
                    );
                }
            };

    private final Runnable enforceBrightnessRunnable =
            this::enforceBatteryBrightness;

    private final ContentObserver brightnessObserver =
            new ContentObserver(mainHandler) {

                @Override
                public void onChange(
                        boolean selfChange,
                        @Nullable Uri uri
                ) {

                    super.onChange(selfChange, uri);

                    if (!preferences.getBoolean(KEY_ENABLED, false)) {
                        return;
                    }

                    mainHandler.removeCallbacks(
                            enforceBrightnessRunnable
                    );

                    mainHandler.postDelayed(
                            enforceBrightnessRunnable,
                            250L
                    );
                }
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (!AccountSessionManager.enforceAccess(this)) {
            return;
        }

        setContentView(R.layout.activity_battery_mode);

        batteryManager = (BatteryManager) getSystemService(
                BATTERY_SERVICE
        );

        preferences = getSharedPreferences(
                PREFS_NAME,
                MODE_PRIVATE
        );

        initializeViews();
        setupListeners();
        restoreBrightnessModeState();
    }

    private void initializeViews() {

        txtBatteryPercentage =
                findViewById(R.id.txtBatteryPercentage);

        txtBatteryEstimate =
                findViewById(R.id.txtBatteryEstimate);

        txtBatteryEstimateLabel =
                findViewById(R.id.txtBatteryEstimateLabel);

        txtBatteryStatusTitle =
                findViewById(R.id.txtBatteryStatusTitle);

        txtBatteryStatusMessage =
                findViewById(R.id.txtBatteryStatusMessage);

        txtBrightnessStatus =
                findViewById(R.id.txtBrightnessStatus);

        progressBatteryLevel =
                findViewById(R.id.progressBatteryLevel);

        cardBatteryWarning =
                findViewById(R.id.cardBatteryWarning);

        switchBatteryBrightness =
                findViewById(R.id.switchBatteryBrightness);

        btnBatteryBack =
                findViewById(R.id.btnBatteryBack);

        btnBatteryBack.setOnClickListener(
                view -> finish()
        );
    }

    private void setupListeners() {

        switchBatteryBrightness.setOnCheckedChangeListener(
                (buttonView, isChecked) -> {

                    if (switchChangeSuppressed) {
                        return;
                    }

                    if (isChecked) {

                        if (Settings.System.canWrite(this)) {

                            enableBatteryBrightnessMode();

                        } else {

                            setSwitchChecked(false);

                            requestBrightnessPermission(
                                    ACTION_ENABLE
                            );
                        }

                    } else {

                        if (preferences.getBoolean(KEY_ENABLED, false)
                                && !Settings.System.canWrite(this)) {

                            setSwitchChecked(true);

                            requestBrightnessPermission(
                                    ACTION_DISABLE
                            );

                        } else {

                            disableBatteryBrightnessMode();
                        }
                    }
                }
        );
    }

    private void restoreBrightnessModeState() {

        boolean enabled =
                preferences.getBoolean(KEY_ENABLED, false);

        setSwitchChecked(enabled);

        if (!enabled) {

            txtBrightnessStatus.setText(
                    R.string.battery_mode_brightness_status_off
            );

            return;
        }

        if (!Settings.System.canWrite(this)) {

            txtBrightnessStatus.setText(
                    R.string.battery_mode_brightness_permission_missing
            );

            return;
        }

        enableBrightnessObserver();

        enforceBatteryBrightness();

        txtBrightnessStatus.setText(
                R.string.battery_mode_brightness_status_on
        );
    }

    private void requestBrightnessPermission(int requestedAction) {

        pendingBrightnessAction = requestedAction;
        pendingBrightnessPermission = true;

        new AlertDialog.Builder(this)
                .setTitle(R.string.battery_mode_permission_title)
                .setMessage(R.string.battery_mode_permission_message)
                .setNegativeButton(
                        R.string.battery_mode_permission_cancel,
                        (dialog, which) -> {

                            pendingBrightnessAction = ACTION_NONE;
                            pendingBrightnessPermission = false;

                            setSwitchChecked(
                                    preferences.getBoolean(
                                            KEY_ENABLED,
                                            false
                                    )
                            );
                        }
                )
                .setPositiveButton(
                        R.string.battery_mode_permission_allow,
                        (dialog, which) -> openBrightnessPermissionSettings()
                )
                .show();
    }

    private void openBrightnessPermissionSettings() {

        try {

            Intent intent = new Intent(
                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:" + getPackageName())
            );

            startActivity(intent);

        } catch (Exception exception) {

            pendingBrightnessAction = ACTION_NONE;
            pendingBrightnessPermission = false;

            setSwitchChecked(
                    preferences.getBoolean(KEY_ENABLED, false)
            );

            Toast.makeText(
                    this,
                    R.string.battery_mode_permission_failed,
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    private void handleBrightnessPermissionReturn() {

        if (!pendingBrightnessPermission) {
            return;
        }

        if (!Settings.System.canWrite(this)) {

            pendingBrightnessAction = ACTION_NONE;
            pendingBrightnessPermission = false;

            setSwitchChecked(
                    preferences.getBoolean(KEY_ENABLED, false)
            );

            txtBrightnessStatus.setText(
                    R.string.battery_mode_brightness_permission_missing
            );

            return;
        }

        int action = pendingBrightnessAction;

        pendingBrightnessAction = ACTION_NONE;
        pendingBrightnessPermission = false;

        if (action == ACTION_ENABLE) {

            enableBatteryBrightnessMode();

        } else if (action == ACTION_DISABLE) {

            disableBatteryBrightnessMode();
        }
    }

    private void enableBatteryBrightnessMode() {

        if (!Settings.System.canWrite(this)) {

            setSwitchChecked(false);

            requestBrightnessPermission(ACTION_ENABLE);

            return;
        }

        boolean originalSaved =
                preferences.getBoolean(
                        KEY_ORIGINAL_SAVED,
                        false
                );

        if (!originalSaved) {

            int originalBrightness = getSystemBrightness();

            int originalMode = getSystemBrightnessMode();

            preferences.edit()
                    .putInt(
                            KEY_ORIGINAL_BRIGHTNESS,
                            originalBrightness
                    )
                    .putInt(
                            KEY_ORIGINAL_MODE,
                            originalMode
                    )
                    .putBoolean(
                            KEY_ORIGINAL_SAVED,
                            true
                    )
                    .apply();
        }

        preferences.edit()
                .putBoolean(KEY_ENABLED, true)
                .apply();

        if (!applyTargetBrightness()) {

            preferences.edit()
                    .putBoolean(KEY_ENABLED, false)
                    .apply();

            setSwitchChecked(false);

            txtBrightnessStatus.setText(
                    R.string.battery_mode_brightness_status_failed
            );

            return;
        }

        setSwitchChecked(true);

        enableBrightnessObserver();

        txtBrightnessStatus.setText(
                R.string.battery_mode_brightness_status_on
        );
    }

    private boolean applyTargetBrightness() {

        if (!Settings.System.canWrite(this)) {
            return false;
        }

        try {

            boolean manualModeApplied =
                    Settings.System.putInt(
                            getContentResolver(),
                            Settings.System.SCREEN_BRIGHTNESS_MODE,
                            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                    );

            boolean brightnessApplied =
                    Settings.System.putInt(
                            getContentResolver(),
                            Settings.System.SCREEN_BRIGHTNESS,
                            TARGET_BRIGHTNESS
                    );

            return manualModeApplied && brightnessApplied;

        } catch (SecurityException exception) {

            return false;
        }
    }

    private void enforceBatteryBrightness() {

        if (!preferences.getBoolean(KEY_ENABLED, false)) {
            return;
        }

        if (!Settings.System.canWrite(this)) {

            txtBrightnessStatus.setText(
                    R.string.battery_mode_brightness_permission_missing
            );

            return;
        }

        int currentBrightness = getSystemBrightness();
        int currentMode = getSystemBrightnessMode();

        if (currentBrightness != TARGET_BRIGHTNESS
                || currentMode
                != Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL) {

            if (applyTargetBrightness()) {

                txtBrightnessStatus.setText(
                        R.string.battery_mode_brightness_status_on
                );

            } else {

                txtBrightnessStatus.setText(
                        R.string.battery_mode_brightness_status_failed
                );
            }
        }
    }

    private void disableBatteryBrightnessMode() {

        if (!Settings.System.canWrite(this)) {

            setSwitchChecked(true);

            requestBrightnessPermission(ACTION_DISABLE);

            return;
        }

        boolean originalSaved =
                preferences.getBoolean(
                        KEY_ORIGINAL_SAVED,
                        false
                );

        if (!originalSaved) {

            preferences.edit()
                    .putBoolean(KEY_ENABLED, false)
                    .apply();

            setSwitchChecked(false);

            txtBrightnessStatus.setText(
                    R.string.battery_mode_brightness_status_off
            );

            return;
        }

        int originalBrightness =
                preferences.getInt(
                        KEY_ORIGINAL_BRIGHTNESS,
                        128
                );

        int originalMode =
                preferences.getInt(
                        KEY_ORIGINAL_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                );

        try {

            boolean brightnessRestored =
                    Settings.System.putInt(
                            getContentResolver(),
                            Settings.System.SCREEN_BRIGHTNESS,
                            originalBrightness
                    );

            boolean modeRestored =
                    Settings.System.putInt(
                            getContentResolver(),
                            Settings.System.SCREEN_BRIGHTNESS_MODE,
                            originalMode
                    );

            if (!brightnessRestored || !modeRestored) {

                txtBrightnessStatus.setText(
                        R.string.battery_mode_brightness_restore_failed
                );

                setSwitchChecked(true);

                return;
            }

            preferences.edit()
                    .putBoolean(KEY_ENABLED, false)
                    .putBoolean(KEY_ORIGINAL_SAVED, false)
                    .remove(KEY_ORIGINAL_BRIGHTNESS)
                    .remove(KEY_ORIGINAL_MODE)
                    .apply();

            disableBrightnessObserver();

            setSwitchChecked(false);

            txtBrightnessStatus.setText(
                    R.string.battery_mode_brightness_status_off
            );

            Toast.makeText(
                    this,
                    R.string.battery_mode_brightness_disabled,
                    Toast.LENGTH_SHORT
            ).show();

        } catch (SecurityException exception) {

            txtBrightnessStatus.setText(
                    R.string.battery_mode_brightness_restore_failed
            );

            setSwitchChecked(true);
        }
    }

    private int getSystemBrightness() {

        try {

            return Settings.System.getInt(
                    getContentResolver(),
                    Settings.System.SCREEN_BRIGHTNESS
            );

        } catch (Settings.SettingNotFoundException exception) {

            return 128;
        }
    }

    private int getSystemBrightnessMode() {

        try {

            return Settings.System.getInt(
                    getContentResolver(),
                    Settings.System.SCREEN_BRIGHTNESS_MODE
            );

        } catch (Settings.SettingNotFoundException exception) {

            return Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL;
        }
    }

    private void enableBrightnessObserver() {

        if (brightnessObserverRegistered) {
            return;
        }

        ContentResolver resolver = getContentResolver();

        resolver.registerContentObserver(
                Settings.System.getUriFor(
                        Settings.System.SCREEN_BRIGHTNESS
                ),
                false,
                brightnessObserver
        );

        resolver.registerContentObserver(
                Settings.System.getUriFor(
                        Settings.System.SCREEN_BRIGHTNESS_MODE
                ),
                false,
                brightnessObserver
        );

        brightnessObserverRegistered = true;
    }

    private void disableBrightnessObserver() {

        if (!brightnessObserverRegistered) {
            return;
        }

        getContentResolver().unregisterContentObserver(
                brightnessObserver
        );

        brightnessObserverRegistered = false;

        mainHandler.removeCallbacks(
                enforceBrightnessRunnable
        );
    }

    private void setSwitchChecked(boolean checked) {

        switchChangeSuppressed = true;

        switchBatteryBrightness.setChecked(checked);

        switchChangeSuppressed = false;
    }

    private void updateBatteryInformation(Intent intent) {

        int level = intent.getIntExtra(
                BatteryManager.EXTRA_LEVEL,
                -1
        );

        int scale = intent.getIntExtra(
                BatteryManager.EXTRA_SCALE,
                100
        );

        if (level < 0 || scale <= 0) {
            return;
        }

        currentBatteryLevel = Math.round(
                level * 100f / scale
        );

        currentBatteryStatus = intent.getIntExtra(
                BatteryManager.EXTRA_STATUS,
                BatteryManager.BATTERY_STATUS_UNKNOWN
        );

        currentBatteryHealth = intent.getIntExtra(
                BatteryManager.EXTRA_HEALTH,
                BatteryManager.BATTERY_HEALTH_UNKNOWN
        );

        int plugged = intent.getIntExtra(
                BatteryManager.EXTRA_PLUGGED,
                0
        );

        boolean charging =
                currentBatteryStatus == BatteryManager.BATTERY_STATUS_CHARGING
                        || currentBatteryStatus == BatteryManager.BATTERY_STATUS_FULL
                        || plugged != 0;

        recordBatterySample(
                currentBatteryLevel,
                charging
        );

        txtBatteryPercentage.setText(
                getString(
                        R.string.battery_mode_percentage,
                        currentBatteryLevel
                )
        );

        progressBatteryLevel.setProgress(
                currentBatteryLevel
        );

        updateBatteryProgressColor();

        updateBatteryEstimate(charging);
        updateBatteryWarning(charging);
    }

    private void updateBatteryProgressColor() {

        if (currentBatteryLevel < 0) {
            return;
        }

        int color = getBatteryProgressColor(
                currentBatteryLevel
        );

        progressBatteryLevel.setProgressTintList(
                ColorStateList.valueOf(color)
        );
    }

    private int getBatteryProgressColor(int batteryLevel) {

        int level = Math.max(
                0,
                Math.min(100, batteryLevel)
        );

        if (level <= 50) {

            float fraction = level / 50f;

            return blendColors(
                    BATTERY_RED,
                    BATTERY_ORANGE,
                    fraction
            );
        }

        float fraction = (level - 50) / 50f;

        return blendColors(
                BATTERY_ORANGE,
                BATTERY_GREEN,
                fraction
        );
    }

    private int blendColors(
            int startColor,
            int endColor,
            float fraction
    ) {

        float ratio = Math.max(
                0f,
                Math.min(1f, fraction)
        );

        int red = Math.round(
                Color.red(startColor)
                        + (Color.red(endColor)
                        - Color.red(startColor)) * ratio
        );

        int green = Math.round(
                Color.green(startColor)
                        + (Color.green(endColor)
                        - Color.green(startColor)) * ratio
        );

        int blue = Math.round(
                Color.blue(startColor)
                        + (Color.blue(endColor)
                        - Color.blue(startColor)) * ratio
        );

        return Color.rgb(
                red,
                green,
                blue
        );
    }

    private void recordBatterySample(
            int level,
            boolean charging
    ) {

        long now = SystemClock.elapsedRealtime();

        if (charging) {

            batterySamples.clear();

            return;
        }

        if (!batterySamples.isEmpty()) {

            BatterySample previous =
                    batterySamples.peekLast();

            if (previous != null && level > previous.level) {
                batterySamples.clear();
            }

            previous = batterySamples.peekLast();

            if (previous != null
                    && level == previous.level
                    && now - previous.time < 120000L) {

                return;
            }
        }

        batterySamples.addLast(
                new BatterySample(level, now)
        );

        while (!batterySamples.isEmpty()) {

            BatterySample oldest =
                    batterySamples.peekFirst();

            if (oldest == null
                    || now - oldest.time <= 21600000L) {
                break;
            }

            batterySamples.removeFirst();
        }

        while (batterySamples.size() > 40) {
            batterySamples.removeFirst();
        }
    }

    private void updateBatteryEstimate(boolean charging) {

        if (charging) {

            txtBatteryEstimateLabel.setText(
                    R.string.battery_mode_until_full_label
            );

            long chargeTime = -1L;

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                    && batteryManager != null) {

                chargeTime =
                        batteryManager.computeChargeTimeRemaining();
            }

            if (chargeTime > 0L) {

                txtBatteryEstimate.setText(
                        getString(
                                R.string.battery_mode_estimate_until_full,
                                formatDuration(
                                        chargeTime / 60000L
                                )
                        )
                );

            } else {

                txtBatteryEstimate.setText(
                        R.string.battery_mode_estimate_charging
                );
            }

            return;
        }

        txtBatteryEstimateLabel.setText(
                R.string.battery_mode_estimated_time_label
        );

        long remainingMinutes =
                estimateRemainingBatteryMinutes();

        if (remainingMinutes > 0L) {

            txtBatteryEstimate.setText(
                    getString(
                            R.string.battery_mode_estimate_remaining,
                            formatDuration(remainingMinutes)
                    )
            );

        } else {

            txtBatteryEstimate.setText(
                    R.string.battery_mode_estimate_calculating
            );
        }
    }

    private long estimateRemainingBatteryMinutes() {

        if (batteryManager != null
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {

            long chargeCounter =
                    batteryManager.getLongProperty(
                            BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER
                    );

            int averageCurrent =
                    batteryManager.getIntProperty(
                            BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE
                    );

            if (chargeCounter > 0L
                    && averageCurrent != Integer.MIN_VALUE
                    && averageCurrent < -50) {

                long dischargeCurrent =
                        Math.abs((long) averageCurrent);

                double estimatedMinutes =
                        ((double) chargeCounter
                                / dischargeCurrent) * 60.0;

                if (estimatedMinutes >= 1.0
                        && estimatedMinutes <= 10080.0) {

                    return Math.round(estimatedMinutes);
                }
            }
        }

        return estimateFromObservedBatteryUse();
    }

    private long estimateFromObservedBatteryUse() {

        if (batterySamples.size() < 2) {
            return -1L;
        }

        BatterySample first =
                batterySamples.peekFirst();

        BatterySample last =
                batterySamples.peekLast();

        if (first == null || last == null) {
            return -1L;
        }

        int percentageUsed =
                first.level - last.level;

        long elapsed =
                last.time - first.time;

        if (percentageUsed <= 0 || elapsed < 60000L) {
            return -1L;
        }

        double estimatedMinutes =
                ((double) currentBatteryLevel * elapsed)
                        / percentageUsed / 60000.0;

        if (estimatedMinutes < 1.0
                || estimatedMinutes > 10080.0) {
            return -1L;
        }

        return Math.round(estimatedMinutes);
    }

    private String formatDuration(long totalMinutes) {

        long hours = totalMinutes / 60L;
        long minutes = totalMinutes % 60L;

        if (hours > 0L) {

            return getString(
                    R.string.battery_mode_duration_hours_minutes,
                    hours,
                    minutes
            );
        }

        return getString(
                R.string.battery_mode_duration_minutes,
                Math.max(1L, minutes)
        );
    }

    private void updateBatteryWarning(boolean charging) {

        int backgroundColor;
        int strokeColor;

        if (currentBatteryHealth
                == BatteryManager.BATTERY_HEALTH_OVERHEAT) {

            txtBatteryStatusTitle.setText(
                    R.string.battery_mode_status_overheating_title
            );

            txtBatteryStatusMessage.setText(
                    R.string.battery_mode_status_overheating_message
            );

            backgroundColor = 0xFFFFEFED;
            strokeColor = 0xFFE8B7B0;

        } else if (currentBatteryStatus
                == BatteryManager.BATTERY_STATUS_FULL
                || currentBatteryLevel >= 100) {

            txtBatteryStatusTitle.setText(
                    R.string.battery_mode_status_full_title
            );

            txtBatteryStatusMessage.setText(
                    R.string.battery_mode_status_full_message
            );

            backgroundColor = 0xFFEAF6ED;
            strokeColor = 0xFFBBD9C3;

        } else if (currentBatteryLevel <= 10) {

            txtBatteryStatusTitle.setText(
                    R.string.battery_mode_status_critical_title
            );

            txtBatteryStatusMessage.setText(
                    R.string.battery_mode_status_critical_message
            );

            backgroundColor = 0xFFFFEFED;
            strokeColor = 0xFFE8B7B0;

        } else if (currentBatteryLevel <= 20) {

            txtBatteryStatusTitle.setText(
                    R.string.battery_mode_status_low_title
            );

            txtBatteryStatusMessage.setText(
                    charging
                            ? R.string.battery_mode_status_low_charging_message
                            : R.string.battery_mode_status_low_message
            );

            backgroundColor = 0xFFFFF5E5;
            strokeColor = 0xFFE9D1A7;

        } else if (charging) {

            txtBatteryStatusTitle.setText(
                    R.string.battery_mode_status_charging_title
            );

            txtBatteryStatusMessage.setText(
                    R.string.battery_mode_status_charging_message
            );

            backgroundColor = 0xFFEAF6ED;
            strokeColor = 0xFFBBD9C3;

        } else if (currentBatteryLevel <= 50) {

            txtBatteryStatusTitle.setText(
                    R.string.battery_mode_status_moderate_title
            );

            txtBatteryStatusMessage.setText(
                    R.string.battery_mode_status_moderate_message
            );

            backgroundColor = 0xFFFFF9EC;
            strokeColor = 0xFFE9DAB7;

        } else {

            txtBatteryStatusTitle.setText(
                    R.string.battery_mode_status_good_title
            );

            txtBatteryStatusMessage.setText(
                    R.string.battery_mode_status_good_message
            );

            backgroundColor = 0xFFEAF6ED;
            strokeColor = 0xFFBBD9C3;
        }

        cardBatteryWarning.setCardBackgroundColor(
                backgroundColor
        );

        cardBatteryWarning.setStrokeColor(
                strokeColor
        );

        updateBatteryProgressColor();
    }

    @Override
    protected void onStart() {
        super.onStart();

        if (!batteryReceiverRegistered) {

            Intent stickyIntent = ContextCompat.registerReceiver(
                    this,
                    batteryReceiver,
                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                    ContextCompat.RECEIVER_NOT_EXPORTED
            );

            batteryReceiverRegistered = true;

            if (stickyIntent != null) {
                updateBatteryInformation(stickyIntent);
            }
        }

        mainHandler.removeCallbacks(
                batteryRefreshRunnable
        );

        mainHandler.postDelayed(
                batteryRefreshRunnable,
                BATTERY_REFRESH_INTERVAL
        );
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (!AccountSessionManager.enforceAccess(this)) {
            finish();
            return;
        }

        if (pendingBrightnessPermission) {

            handleBrightnessPermissionReturn();

        } else if (preferences.getBoolean(KEY_ENABLED, false)) {

            setSwitchChecked(true);

            if (Settings.System.canWrite(this)) {

                enableBrightnessObserver();

                enforceBatteryBrightness();

            } else {

                txtBrightnessStatus.setText(
                        R.string.battery_mode_brightness_permission_missing
                );
            }
        }
    }

    @Override
    protected void onStop() {
        super.onStop();

        if (batteryReceiverRegistered) {

            unregisterReceiver(batteryReceiver);

            batteryReceiverRegistered = false;
        }

        mainHandler.removeCallbacks(
                batteryRefreshRunnable
        );
    }

    @Override
    protected void onDestroy() {

        mainHandler.removeCallbacksAndMessages(null);

        disableBrightnessObserver();

        super.onDestroy();
    }

    private static class BatterySample {

        final int level;
        final long time;

        BatterySample(int level, long time) {

            this.level = level;
            this.time = time;
        }
    }
}
