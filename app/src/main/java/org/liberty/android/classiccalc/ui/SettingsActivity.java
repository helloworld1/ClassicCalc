package org.liberty.android.classiccalc.ui;

import android.annotation.TargetApi;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Display;
import android.view.LayoutInflater;
import android.view.Surface;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.Spinner;
import android.widget.SpinnerAdapter;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.liberty.android.classiccalc.R;

public class SettingsActivity extends Activity
        implements AdapterView.OnItemSelectedListener, CompoundButton.OnCheckedChangeListener {

    static final String PREFS_NAME = "CalcSettings";
    static final String PREF_PENDING_RESET = "PendingReset";
    static final String PREF_KEY_TRIGGER = "KeyTrigger";
    static final int KEY_TRIGGER_ON_RELEASE = 0;
    static final int KEY_TRIGGER_ON_PRESS = 1;
    static final int DECIMAL_SEP_DOT = 0;
    static final int DECIMAL_SEP_COMMA = 1;
    static final String PREF_APP_ICON = "AppIcon";
    static final int APP_ICON_AUTO = 0;

    private CalculatorMode currentMode = CalculatorMode.CC_12C;
    private int vibrationLevel = 1;
    private int keyTriggerMode = KEY_TRIGGER_ON_RELEASE;
    private int decimalSeparatorIndex = DECIMAL_SEP_DOT;
    private int appIconMode = APP_ICON_AUTO;
    private Vibrator vibrator;

    private Spinner modeSpinner;
    private Spinner vibrationSpinner;
    private Spinner keyTriggerSpinner;
    private Spinner orientationSpinner;
    private Spinner decimalSeparatorSpinner;
    private Spinner appIconSpinner;
    private Switch alwaysOnSwitch;
    private Switch soundSwitch;

    private AlertDialog resetConfirmDialog;

    static String getDecimalSwapPrefKey(CalculatorMode mode) {
        if (mode == CalculatorMode.CC_12C) {
            return "CalcSwap";
        }
        return "CalcSwap_" + mode.name();
    }

    static String getPendingDecimalSwapPrefKey(CalculatorMode mode) {
        return "PendingDecimalSwap_" + mode.name();
    }

    static String getPendingProgramReloadPrefKey(CalculatorMode mode) {
        return "PendingProgramReload_" + mode.name();
    }

    static int readVibrationLevel(SharedPreferences preferences) {
        if (preferences.contains("VibrationLevel")) {
            return preferences.getInt("VibrationLevel", 1);
        }
        if (preferences.contains("Vibration")) {
            return preferences.getBoolean("Vibration", false) ? 2 : 0;
        }
        return 1;
    }

    static int readKeyTriggerMode(SharedPreferences preferences) {
        int mode = preferences.getInt(PREF_KEY_TRIGGER, KEY_TRIGGER_ON_RELEASE);
        return mode == KEY_TRIGGER_ON_PRESS ? KEY_TRIGGER_ON_PRESS : KEY_TRIGGER_ON_RELEASE;
    }

    static int readDecimalSeparatorIndex(SharedPreferences preferences, CalculatorMode mode) {
        return preferences.getBoolean(getDecimalSwapPrefKey(mode), false)
                ? DECIMAL_SEP_COMMA
                : DECIMAL_SEP_DOT;
    }

    static int readAppIconMode(SharedPreferences preferences) {
        int maxValue = CalculatorMode.values().length;
        int value = preferences.getInt(PREF_APP_ICON, APP_ICON_AUTO);
        if (value < APP_ICON_AUTO || value > maxValue) {
            return APP_ICON_AUTO;
        }
        return value;
    }

    static CalculatorMode resolveAppIconMode(SharedPreferences preferences) {
        int iconSetting = readAppIconMode(preferences);
        if (iconSetting == APP_ICON_AUTO) {
            return CalculatorMode.fromIndex(preferences.getInt("CalcMode", 0));
        }
        return CalculatorMode.fromIndex(iconSetting - 1);
    }

    static int readOrientationMode(SharedPreferences preferences) {
        if (preferences.contains("OrientationMode")) {
            return preferences.getInt("OrientationMode", 2);
        }
        if (preferences.contains("LockView")) {
            int lockView = preferences.getInt("LockView", ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
            if (lockView == ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR) {
                return 2;
            }
            if (lockView != ActivityInfo.SCREEN_ORIENTATION_USER
                    && lockView != ActivityInfo.SCREEN_ORIENTATION_SENSOR) {
                return 1;
            }
            return 0;
        }
        return 2;
    }

    static int readLockViewSetting(SharedPreferences preferences) {
        int lockView = preferences.getInt("LockView", ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
        if (lockView == ActivityInfo.SCREEN_ORIENTATION_SENSOR) {
            return ActivityInfo.SCREEN_ORIENTATION_USER;
        }
        return lockView;
    }

    static int getCurrentScreenOrientationLock(Activity activity) {
        Display defaultDisplay = activity.getWindowManager().getDefaultDisplay();
        int isLandscapeFlag = activity.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE ? 1 : 0;
        int rotation = defaultDisplay.getRotation();
        if (rotation == Surface.ROTATION_0) {
            return 1 ^ isLandscapeFlag;
        }
        if (rotation == Surface.ROTATION_90) {
            return isLandscapeFlag == 0
                    ? ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
                    : ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
        }
        if (rotation == Surface.ROTATION_180) {
            return isLandscapeFlag != 0
                    ? ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
                    : ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT;
        }
        if (rotation == Surface.ROTATION_270) {
            return isLandscapeFlag != 0
                    ? ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
                    : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        }
        return ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
    }

    static void triggerVibrationForLevel(Vibrator deviceVibrator, int level) {
        if (level <= 0 || deviceVibrator == null) {
            return;
        }
        long durationMs;
        int amplitude;
        if (level == 1) {
            durationMs = 15L;
            amplitude = 64;
        } else if (level == 2) {
            durationMs = 30L;
            amplitude = 150;
        } else {
            durationMs = 60L;
            amplitude = 255;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            int effectAmplitude = deviceVibrator.hasAmplitudeControl()
                    ? amplitude
                    : VibrationEffect.DEFAULT_AMPLITUDE;
            deviceVibrator.vibrate(VibrationEffect.createOneShot(durationMs, effectAmplitude));
        } else {
            deviceVibrator.vibrate(durationMs);
        }
    }

    static boolean isLauncherAliasEnabled(
            PackageManager packageManager, ComponentName componentName, CalculatorMode mode) {
        int state = packageManager.getComponentEnabledSetting(componentName);
        if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
            return true;
        }
        if (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT) {
            return mode == CalculatorMode.CC_12C;
        }
        return false;
    }

    static void updateLauncherIcon(Context context, CalculatorMode targetMode) {
        if (context == null || targetMode == null) {
            return;
        }
        PackageManager packageManager = context.getPackageManager();
        String pkgName = context.getPackageName();
        ComponentName targetComponent = new ComponentName(pkgName, targetMode.launcherAliasName);
        boolean isTargetEnabled =
                isLauncherAliasEnabled(packageManager, targetComponent, targetMode);

        List<ComponentName> aliasesToDisable = new ArrayList<>();
        for (CalculatorMode mode : CalculatorMode.values()) {
            if (mode == targetMode) {
                continue;
            }
            ComponentName componentName = new ComponentName(pkgName, mode.launcherAliasName);
            if (isLauncherAliasEnabled(packageManager, componentName, mode)) {
                aliasesToDisable.add(componentName);
            }
        }

        if (isTargetEnabled && aliasesToDisable.isEmpty()) {
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Api33LauncherIconHelper.applyLauncherIconChanges(
                    packageManager, targetComponent, !isTargetEnabled, aliasesToDisable);
        } else {
            if (!isTargetEnabled) {
                packageManager.setComponentEnabledSetting(
                        targetComponent,
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                        PackageManager.DONT_KILL_APP);
            }
            for (ComponentName alias : aliasesToDisable) {
                packageManager.setComponentEnabledSetting(
                        alias,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP);
            }
        }
    }

    @TargetApi(Build.VERSION_CODES.TIRAMISU)
    private static final class Api33LauncherIconHelper {
        static void applyLauncherIconChanges(
                PackageManager packageManager,
                ComponentName targetComponent,
                boolean enableTarget,
                List<ComponentName> aliasesToDisable) {
            List<PackageManager.ComponentEnabledSetting> settings = new ArrayList<>();
            if (enableTarget) {
                settings.add(new PackageManager.ComponentEnabledSetting(
                        targetComponent,
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                        PackageManager.DONT_KILL_APP));
            }
            for (ComponentName alias : aliasesToDisable) {
                settings.add(new PackageManager.ComponentEnabledSetting(
                        alias,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP));
            }
            if (!settings.isEmpty()) {
                packageManager.setComponentEnabledSettings(settings);
            }
        }
    }

    static void applySystemBarAppearance(Activity activity) {
        applySystemBarAppearance(activity, false);
    }

    static void applySystemBarAppearance(Activity activity, boolean forceDarkBackground) {
        if (activity == null) {
            return;
        }
        boolean isNightMode = (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        boolean useDarkBarIcons = !forceDarkBackground && !isNightMode;
        View decorView = activity.getWindow().getDecorView();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = activity.getWindow().getInsetsController();
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(useDarkBarIcons ? mask : 0, mask);
            }
        } else {
            int flags = decorView.getSystemUiVisibility();
            if (useDarkBarIcons) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= 26) {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                }
            } else {
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= 26) {
                    flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                }
            }
            decorView.setSystemUiVisibility(flags);
        }
    }

    static void applySystemBarInsets(View rootView, final boolean includeIme) {
        if (rootView == null) {
            return;
        }
        rootView.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                if (Build.VERSION.SDK_INT >= 30) {
                    int typeMask = WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout();
                    if (includeIme) {
                        typeMask |= WindowInsets.Type.ime();
                    }
                    Insets bars = insets.getInsets(typeMask);
                    v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                } else {
                    v.setPadding(
                            insets.getSystemWindowInsetLeft(),
                            insets.getSystemWindowInsetTop(),
                            insets.getSystemWindowInsetRight(),
                            insets.getSystemWindowInsetBottom());
                }
                return insets;
            }
        });
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.settings_dlg);
        applySystemBarAppearance(this);
        applySystemBarInsets(findViewById(R.id.settingsRootLayout), false);

        this.vibrator = (Vibrator) getSystemService("vibrator");
        SharedPreferences preferences = getSharedPreferences(PREFS_NAME, 0);
        this.currentMode = CalculatorMode.fromIndex(preferences.getInt("CalcMode", 0));
        this.vibrationLevel = readVibrationLevel(preferences);
        this.keyTriggerMode = readKeyTriggerMode(preferences);
        this.decimalSeparatorIndex = readDecimalSeparatorIndex(preferences, this.currentMode);
        this.appIconMode = readAppIconMode(preferences);

        applySavedOrientation(this, preferences);
        applyAlwaysOnSetting(this, preferences.getBoolean("AlwaysOn", false));

        View backButton = findViewById(R.id.settingsBackButton);
        if (backButton != null) {
            backButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });
        }

        this.modeSpinner = (Spinner) findViewById(R.id.modeSpinner);
        this.modeSpinner.setAdapter(createSpinnerAdapter(this.modeSpinner, R.array.mode_array));
        this.modeSpinner.setSelection(this.currentMode.index, false);
        this.modeSpinner.setOnItemSelectedListener(this);

        this.orientationSpinner = (Spinner) findViewById(R.id.myCurrentView);
        this.orientationSpinner.setAdapter(
                createSpinnerAdapter(this.orientationSpinner, R.array.orientation_array));
        this.orientationSpinner.setSelection(readOrientationMode(preferences), false);
        this.orientationSpinner.setOnItemSelectedListener(this);

        this.vibrationSpinner = (Spinner) findViewById(R.id.myVibration);
        this.vibrationSpinner.setAdapter(
                createSpinnerAdapter(this.vibrationSpinner, R.array.vibration_array));
        this.vibrationSpinner.setSelection(this.vibrationLevel, false);
        this.vibrationSpinner.setOnItemSelectedListener(this);

        this.keyTriggerSpinner = (Spinner) findViewById(R.id.keyTriggerSpinner);
        this.keyTriggerSpinner.setAdapter(
                createSpinnerAdapter(this.keyTriggerSpinner, R.array.key_trigger_array));
        this.keyTriggerSpinner.setSelection(this.keyTriggerMode, false);
        this.keyTriggerSpinner.setOnItemSelectedListener(this);

        this.decimalSeparatorSpinner = (Spinner) findViewById(R.id.decimalSeparatorSpinner);
        this.decimalSeparatorSpinner.setAdapter(
                createSpinnerAdapter(
                        this.decimalSeparatorSpinner, R.array.decimal_separator_array));
        this.decimalSeparatorSpinner.setSelection(this.decimalSeparatorIndex, false);
        this.decimalSeparatorSpinner.setOnItemSelectedListener(this);

        this.appIconSpinner = (Spinner) findViewById(R.id.appIconSpinner);
        this.appIconSpinner.setAdapter(
                createSpinnerAdapter(this.appIconSpinner, R.array.app_icon_array));
        this.appIconSpinner.setSelection(this.appIconMode, false);
        this.appIconSpinner.setOnItemSelectedListener(this);

        this.alwaysOnSwitch = (Switch) findViewById(R.id.spinner1);
        this.soundSwitch = (Switch) findViewById(R.id.mySound);

        this.alwaysOnSwitch.setChecked(preferences.getBoolean("AlwaysOn", false));
        this.soundSwitch.setChecked(preferences.getBoolean("Sound", false));

        this.alwaysOnSwitch.setOnCheckedChangeListener(this);
        this.soundSwitch.setOnCheckedChangeListener(this);

        View modeRow = findViewById(R.id.LinearLayoutMode);
        if (modeRow != null) {
            modeRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    SettingsActivity.this.modeSpinner.performClick();
                }
            });
        }

        View quickGuideRow = findViewById(R.id.LinearLayoutQuickGuide);
        if (quickGuideRow != null) {
            quickGuideRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(SettingsActivity.this, QuickGuideActivity.class));
                }
            });
        }

        View alwaysOnRow = findViewById(R.id.LinearLayout066);
        if (alwaysOnRow != null) {
            alwaysOnRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    SettingsActivity.this.alwaysOnSwitch.toggle();
                }
            });
        }

        View soundRow = findViewById(R.id.LinearLayout00);
        if (soundRow != null) {
            soundRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    SettingsActivity.this.soundSwitch.toggle();
                }
            });
        }

        View vibrationRow = findViewById(R.id.LinearLayout033);
        if (vibrationRow != null) {
            vibrationRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    SettingsActivity.this.vibrationSpinner.performClick();
                }
            });
        }

        View keyTriggerRow = findViewById(R.id.LinearLayoutKeyTrigger);
        if (keyTriggerRow != null) {
            keyTriggerRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    SettingsActivity.this.keyTriggerSpinner.performClick();
                }
            });
        }

        View orientationRow = findViewById(R.id.LinearLayout044);
        if (orientationRow != null) {
            orientationRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    SettingsActivity.this.orientationSpinner.performClick();
                }
            });
        }

        View decimalSeparatorRow = findViewById(R.id.LinearLayout055);
        if (decimalSeparatorRow != null) {
            decimalSeparatorRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    SettingsActivity.this.decimalSeparatorSpinner.performClick();
                }
            });
        }

        View appIconRow = findViewById(R.id.LinearLayoutAppIcon);
        if (appIconRow != null) {
            appIconRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    SettingsActivity.this.appIconSpinner.performClick();
                }
            });
        }

        View programEditorRow = findViewById(R.id.LinearLayoutProgramEditor);
        if (programEditorRow != null) {
            programEditorRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(SettingsActivity.this, ProgramEditorActivity.class));
                }
            });
        }

        View resetRow = findViewById(R.id.LinearLayoutReset);
        if (resetRow != null) {
            resetRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showResetConfirmDialog();
                }
            });
        }

        TextView aboutTextView = (TextView) findViewById(R.id.About_TextView);
        if (aboutTextView != null) {
            aboutTextView.setText(getString(R.string.About_App, getString(R.string.app_name)));
        }

        View aboutRow = findViewById(R.id.LinearLayoutAbout);
        if (aboutRow != null) {
            aboutRow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(SettingsActivity.this, AboutActivity.class));
                }
            });
        }
    }

    @Override
    protected void onPause() {
        if (this.resetConfirmDialog != null && this.resetConfirmDialog.isShowing()) {
            this.resetConfirmDialog.dismiss();
        }
        super.onPause();
    }

    @Override
    public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
        SharedPreferences preferences = getSharedPreferences(PREFS_NAME, 0);
        if (parent == this.modeSpinner) {
            CalculatorMode selectedMode = CalculatorMode.fromIndex(position);
            if (selectedMode == this.currentMode) {
                return;
            }
            this.currentMode = selectedMode;
            preferences.edit().putInt("CalcMode", selectedMode.index).apply();
            int modeDecimalSepIndex = readDecimalSeparatorIndex(preferences, selectedMode);
            this.decimalSeparatorIndex = modeDecimalSepIndex;
            if (this.decimalSeparatorSpinner != null) {
                this.decimalSeparatorSpinner.setSelection(modeDecimalSepIndex, false);
            }
            return;
        }
        if (parent == this.orientationSpinner) {
            if (position != readOrientationMode(preferences)) {
                applyOrientationMode(position);
            }
            return;
        }
        if (parent == this.vibrationSpinner) {
            if (position == this.vibrationLevel) {
                return;
            }
            this.vibrationLevel = position;
            preferences.edit().putInt("VibrationLevel", position).apply();
            triggerVibrationForLevel(this.vibrator, position);
            return;
        }
        if (parent == this.keyTriggerSpinner) {
            if (position == this.keyTriggerMode) {
                return;
            }
            this.keyTriggerMode = position;
            preferences.edit().putInt(PREF_KEY_TRIGGER, position).apply();
            return;
        }
        if (parent == this.decimalSeparatorSpinner) {
            if (position == this.decimalSeparatorIndex) {
                return;
            }
            this.decimalSeparatorIndex = position;
            boolean useComma = position == DECIMAL_SEP_COMMA;
            String swapKey = getDecimalSwapPrefKey(this.currentMode);
            String pendingKey = getPendingDecimalSwapPrefKey(this.currentMode);
            boolean wasSwapped = preferences.getBoolean(swapKey, false);
            if (useComma != wasSwapped) {
                boolean wasPending = preferences.getBoolean(pendingKey, false);
                preferences.edit()
                        .putBoolean(swapKey, useComma)
                        .putBoolean(pendingKey, !wasPending)
                        .apply();
            }
            return;
        }
        if (parent == this.appIconSpinner) {
            if (position == this.appIconMode) {
                return;
            }
            this.appIconMode = position;
            preferences.edit().putInt(PREF_APP_ICON, position).apply();
        }
    }

    @Override
    public void onNothingSelected(AdapterView<?> parent) {
    }

    @Override
    public void onCheckedChanged(CompoundButton compoundButton, boolean isChecked) {
        int viewId = compoundButton.getId();
        SharedPreferences preferences = getSharedPreferences(PREFS_NAME, 0);
        if (viewId == R.id.mySound) {
            preferences.edit().putBoolean("Sound", isChecked).apply();
            setVolumeControlStream(AudioManager.STREAM_MUSIC);
            return;
        }
        if (viewId == R.id.spinner1) {
            preferences.edit().putBoolean("AlwaysOn", isChecked).apply();
            applyAlwaysOnSetting(this, isChecked);
        }
    }

    private SpinnerAdapter createSpinnerAdapter(final Spinner spinner, int arrayResId) {
        final CharSequence[] items = getResources().getTextArray(arrayResId);
        final LayoutInflater inflater = LayoutInflater.from(this);
        final int accentColor = getColor(R.color.settings_accent);
        final int primaryTextColor = getColor(R.color.settings_text_primary);
        final int selectedBgColor = getColor(R.color.settings_selected_item_bg);

        return new ArrayAdapter<CharSequence>(this, R.layout.spinner_item, items) {
            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                View row = convertView != null
                        ? convertView
                        : inflater.inflate(R.layout.spinner_dropdown_item, parent, false);
                TextView label = (TextView) row.findViewById(android.R.id.text1);
                View checkMark = row.findViewById(R.id.spinnerDropdownCheck);
                boolean isSelected = position == spinner.getSelectedItemPosition();

                if (label != null) {
                    label.setText(items[position]);
                    label.setTextColor(isSelected ? accentColor : primaryTextColor);
                    label.setTypeface(isSelected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                }
                if (checkMark != null) {
                    checkMark.setVisibility(isSelected ? View.VISIBLE : View.INVISIBLE);
                }
                row.setBackgroundColor(isSelected ? selectedBgColor : Color.TRANSPARENT);
                return row;
            }
        };
    }

    static void applyAlwaysOnSetting(Activity activity, boolean enabled) {
        if (activity == null) {
            return;
        }
        if (enabled) {
            activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    static void applySavedOrientation(Activity activity, SharedPreferences preferences) {
        if (activity == null || preferences == null) {
            return;
        }
        int orientationMode = readOrientationMode(preferences);
        if (orientationMode == 2) {
            activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
        } else if (orientationMode == 1) {
            int lockViewSetting = readLockViewSetting(preferences);
            if (lockViewSetting != ActivityInfo.SCREEN_ORIENTATION_USER
                    && lockViewSetting != ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR) {
                activity.setRequestedOrientation(lockViewSetting);
            } else {
                activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
            }
        } else {
            activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER);
        }
    }

    static void tintDialogButtons(Context context, AlertDialog dialog) {
        if (context == null || dialog == null) {
            return;
        }
        int accentColor = context.getColor(R.color.settings_accent);
        int[] buttonTypes = {
            DialogInterface.BUTTON_POSITIVE,
            DialogInterface.BUTTON_NEGATIVE,
            DialogInterface.BUTTON_NEUTRAL
        };
        for (int buttonType : buttonTypes) {
            Button button = dialog.getButton(buttonType);
            if (button != null) {
                button.setTextColor(accentColor);
            }
        }
    }

    private void applyOrientationMode(int mode) {
        SharedPreferences.Editor editor = getSharedPreferences(PREFS_NAME, 0).edit();
        editor.putInt("OrientationMode", mode);
        if (mode == 0) {
            editor.putInt("LockView", ActivityInfo.SCREEN_ORIENTATION_USER);
            editor.apply();
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER);
        } else if (mode == 1) {
            int lockedOrientation;
            if (getResources().getConfiguration().orientation != Configuration.ORIENTATION_PORTRAIT) {
                lockedOrientation = getCurrentScreenOrientationLock(this);
            } else {
                lockedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE;
            }
            editor.putInt("LockView", lockedOrientation);
            editor.apply();
            setRequestedOrientation(lockedOrientation);
        } else if (mode == 2) {
            editor.putInt("LockView", ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
            editor.apply();
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
        } else {
            editor.apply();
        }
    }

    private void showResetConfirmDialog() {
        this.resetConfirmDialog = new AlertDialog.Builder(this, R.style.SettingsDialogTheme)
                .setIcon((Drawable) null)
                .setTitle(R.string.Reset_Calculator)
                .setMessage(R.string.Reset_Message)
                .setPositiveButton(R.string.Yes, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        performCalculatorReset();
                    }
                })
                .setNegativeButton(R.string.No, (DialogInterface.OnClickListener) null)
                .create();
        this.resetConfirmDialog.show();
        tintDialogButtons(this, this.resetConfirmDialog);
    }

    private void performCalculatorReset() {
        SharedPreferences.Editor editor = getSharedPreferences(PREFS_NAME, 0).edit();
        editor.putBoolean("Sound", false);
        editor.putBoolean("Vibration", false);
        editor.putBoolean("AlwaysOn", false);
        editor.putBoolean(getDecimalSwapPrefKey(this.currentMode), false);
        editor.putBoolean(getPendingDecimalSwapPrefKey(this.currentMode), false);
        editor.putBoolean(getPendingProgramReloadPrefKey(this.currentMode), false);
        editor.putBoolean("CalcLock", false);
        editor.putInt("LockView", ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
        editor.putInt("OrientationMode", 2);
        editor.putInt("VibrationLevel", 1);
        editor.putInt(PREF_KEY_TRIGGER, KEY_TRIGGER_ON_RELEASE);
        editor.putInt(PREF_APP_ICON, APP_ICON_AUTO);
        editor.putInt("Timeout", 0);
        editor.putBoolean(PREF_PENDING_RESET, true);
        editor.apply();
        finish();
    }
}
