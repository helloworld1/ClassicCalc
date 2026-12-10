package org.liberty.android.classiccalc.ui;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.ViewSwitcher;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import org.liberty.android.classiccalc.R;
import org.liberty.android.classiccalc.engine.VoyagerEngine;
import org.liberty.android.classiccalc.engine.cc12c.Engine12C;
import org.liberty.android.classiccalc.engine.cc12cp.Engine12CP;
import org.liberty.android.classiccalc.engine.cc15c.Engine15C;
import org.liberty.android.classiccalc.engine.cc16c.Engine16C;

public class Calculator extends Activity {
    KeypadInput keypadInput;
    LcdView lcdView;
    CalculationThread calculationThread;
    private ViewSwitcher viewSwitcher;
    private int calculatorWidth;
    private int calculatorHeight;
    private boolean isRunningProgram;
    private boolean isEngineReady = false;
    private int resumeGeneration = 0;

    private CalculatorMode calculatorMode = CalculatorMode.CC_12C;
    private final EnumMap<CalculatorMode, VoyagerEngine> voyagerEngines =
            new EnumMap<>(CalculatorMode.class);

    volatile boolean isCalculationThreadRunning = false;
    boolean isFullScreen = false;
    DisplayMetrics displayMetrics = new DisplayMetrics();
    boolean isSoundEnabled = false;
    int vibrationLevel = 1;
    int keyTriggerMode = SettingsActivity.KEY_TRIGGER_ON_RELEASE;

    private final Handler lcdUpdateHandler = new LcdUpdateHandler(this);

    private static final class LcdUpdateHandler extends Handler {
        private final WeakReference<Calculator> activityRef;

        LcdUpdateHandler(Calculator activity) {
            super(Looper.getMainLooper());
            this.activityRef = new WeakReference<>(activity);
        }

        @Override
        public void handleMessage(Message message) {
            Calculator activity = this.activityRef.get();
            if (activity != null && message.what == 1 && activity.lcdView != null) {
                activity.lcdView.updateDisplayText((String) message.obj);
            }
            super.handleMessage(message);
        }
    }

    private VoyagerEngine ensureVoyagerLoaded(final CalculatorMode mode) {
        synchronized (this.voyagerEngines) {
            VoyagerEngine engine = this.voyagerEngines.get(mode);
            if (engine == null) {
                String statePath = mode.getStateFilePath(this);
                VoyagerEngine.Callback callback = new VoyagerEngine.Callback() {
                    @Override
                    public int handleKeybuffer(int command) {
                        return Calculator.this.handleKeybuffer(command);
                    }

                    @Override
                    public void updateLcd(String lcdText) {
                        if (mode == Calculator.this.calculatorMode) {
                            Calculator.this.updateLcd(lcdText);
                        }
                    }
                };
                if (mode == CalculatorMode.CC_12C) {
                    engine = new Engine12C(statePath, callback);
                } else if (mode == CalculatorMode.CC_12CP) {
                    engine = new Engine12CP(statePath, callback);
                } else if (mode == CalculatorMode.CC_15C) {
                    engine = new Engine15C(statePath, callback);
                } else {
                    engine = new Engine16C(statePath, callback);
                }
                this.voyagerEngines.put(mode, engine);
            }
            return engine;
        }
    }

    private VoyagerEngine ensureActiveEngine() {
        return ensureVoyagerLoaded(this.calculatorMode);
    }

    public CalculatorMode getCalculatorMode() {
        return this.calculatorMode;
    }

    // Handles key buffer callbacks from the active VoyagerEngine
    private int handleKeybuffer(int command) {
        if (command == 0) {
            CalculationThread thread = this.calculationThread;
            if (thread != null) {
                thread.clearBuffer();
            }
        } else if (command == 1) {
            CalculationThread thread = this.calculationThread;
            if (thread != null) {
                return thread.dequeueKey();
            }
        } else if (command == 2) {
            CalculationThread thread = this.calculationThread;
            if (thread != null) {
                return thread.peekKey();
            }
        } else if (command == 3) {
            CalculationThread thread = this.calculationThread;
            return (thread == null || thread.isBufferEmpty()) ? 1 : 0;
        }
        return -1;
    }

    private void updateLcdMargins(View lcdView) {
        int leftMargin;
        int topMargin;
        if (lcdView.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams marginLayoutParams = (ViewGroup.MarginLayoutParams) lcdView.getLayoutParams();
            boolean is12CP = this.calculatorMode == CalculatorMode.CC_12CP;
            if (isLandscape()) {
                leftMargin = scaleLeftMargin(is12CP ? 85 : 69);
                topMargin = scaleTopMargin(7);
            } else {
                leftMargin = scaleLeftMargin(22);
                topMargin = scaleLeftMargin(is12CP ? 9 : 5);
            }
            marginLayoutParams.setMargins(leftMargin, topMargin, 0, 0);
            lcdView.requestLayout();
        }
    }

    // Posts LCD updates from the active VoyagerEngine to the UI thread
    private void updateLcd(String lcdText) {
        Handler handler = this.lcdUpdateHandler;
        handler.sendMessage(Message.obtain(handler, 1, lcdText));
    }

    String executeCalcCycle() {
        return ensureActiveEngine().executeCalc();
    }

    void keyPressed(int keyCode, boolean isKeyUp) {
        ensureActiveEngine().keyPressed(keyCode, isKeyUp);
    }

    String getActiveStatusIndicators() {
        return ensureActiveEngine().getStatusIndicators();
    }

    boolean isActiveDisplayBlinking() {
        return ensureActiveEngine().isDisplayBlinking();
    }

    boolean isEngineReady() {
        return this.isEngineReady;
    }

    void startCalculationThread() {
        Log.d("ClassicCalc.Calculator", "Starting Clac Thread");
        if (this.calculationThread == null) {
            this.calculationThread = new CalculationThread(this);
        }
        CalculationThread thread = this.calculationThread;
        if (thread == null || thread.isAlive()) {
            return;
        }
        this.isCalculationThreadRunning = true;
        this.calculationThread.start();
    }

    void openSettingsScreen() {
        startActivity(new Intent(this, SettingsActivity.class));
    }

    int scaleLeftMargin(int baseMargin) {
        float densityDpi = this.displayMetrics.densityDpi;
        float scaledMargin = baseMargin * this.displayMetrics.density;
        float widthInInches = this.calculatorWidth / densityDpi;
        float orientationDivisor = isLandscape() ? 3.0f : 2.0f;
        int leftMargin = (int) ((widthInInches / orientationDivisor) * scaledMargin);
        Log.d("ClassicCalc.Calculator", "leftMargin:" + leftMargin);
        return leftMargin;
    }

    int getCalculatorHeight() {
        return this.calculatorHeight;
    }

    int getCalculatorWidth() {
        return this.calculatorWidth;
    }

    boolean isRunningProgram() {
        return this.isRunningProgram;
    }

    CalculationThread getCalculationThread() {
        if (this.calculationThread == null) {
            startCalculationThread();
        }
        return this.calculationThread;
    }

    int scaleTopMargin(int baseMargin) {
        double orientationDivisor;
        float densityDpi = this.displayMetrics.densityDpi;
        if (isLandscape()) {
            orientationDivisor = this.isFullScreen ? 2.0d : 295.0d / 160.0d;
        } else {
            orientationDivisor = this.isFullScreen ? 3.0d : 455.0d / 160.0d;
        }
        double scaledMargin = baseMargin * this.displayMetrics.density;
        double heightInInches = this.calculatorHeight / densityDpi;
        int topMargin = (int) ((heightInInches / orientationDivisor) * scaledMargin);
        Log.d("ClassicCalc.Calculator", "topMargin:" + topMargin);
        return topMargin;
    }

    boolean isAlwaysOnEnabled() {
        return getSharedPreferences(SettingsActivity.PREFS_NAME, 0).getBoolean("AlwaysOn", false);
    }

    boolean isTriggerOnPress() {
        return this.keyTriggerMode == SettingsActivity.KEY_TRIGGER_ON_PRESS;
    }

    boolean isLandscape() {
        getWindowManager().getDefaultDisplay().getMetrics(this.displayMetrics);
        return this.displayMetrics.widthPixels >= this.displayMetrics.heightPixels;
    }

    private void updateStatusBarForOrientation() {
        this.isFullScreen = isLandscape();
        if (this.isFullScreen) {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN);
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_FORCE_NOT_FULLSCREEN);
        }
        SettingsActivity.applySystemBarAppearance(this, true);
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
        int displayedChildIndex;
        super.onConfigurationChanged(configuration);
        if (this.keypadInput != null) {
            this.keypadInput.detachOverlayView();
            this.keypadInput = null;
        }
        if (this.lcdView != null) {
            this.lcdView.stopAnimations();
        }
        this.lcdView = null;
        updateStatusBarForOrientation();
        if (this.isFullScreen) {
            this.viewSwitcher.setPadding(0, 0, 0, 0);
        }
        this.viewSwitcher.requestApplyInsets();
        if (isLandscape()) {
            Log.d("ClassicCalc.Calculator", "onConfigurationChanged:Landscape " + this.displayMetrics.widthPixels + ":" + this.displayMetrics.heightPixels);
            this.lcdView = (LcdView) findViewById(R.id.LcdView);
            displayedChildIndex = 0;
        } else {
            Log.d("ClassicCalc.Calculator", "onConfigurationChanged:Portrait " + this.displayMetrics.widthPixels + ":" + this.displayMetrics.heightPixels);
            this.lcdView = (LcdView) findViewById(R.id.LcdView2);
            displayedChildIndex = 1;
        }
        this.viewSwitcher.setDisplayedChild(displayedChildIndex);
        this.keypadInput = new KeypadInput(this);
        this.lcdView.initializeLayout(this);
        updateLcdMargins(this.lcdView);
        this.lcdView.invalidate();
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SharedPreferences preferences = getSharedPreferences(SettingsActivity.PREFS_NAME, 0);
        this.calculatorMode = CalculatorMode.fromIndex(preferences.getInt("CalcMode", 0));
        ensureActiveEngine();
        this.isSoundEnabled = preferences.getBoolean("Sound", false);
        this.vibrationLevel = SettingsActivity.readVibrationLevel(preferences);
        this.keyTriggerMode = SettingsActivity.readKeyTriggerMode(preferences);
        getWindowManager().getDefaultDisplay().getMetrics(this.displayMetrics);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        updateStatusBarForOrientation();
        setContentView(R.layout.main);
        this.viewSwitcher = (ViewSwitcher) findViewById(R.id.ViewSwitcher);
        this.viewSwitcher.setBackgroundColor(getColor(R.color.calculator_window_bg));
        this.viewSwitcher.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int padLeft = 0;
                int padTop = 0;
                int padRight = 0;
                int padBottom = 0;
                if (!Calculator.this.isFullScreen) {
                    if (Build.VERSION.SDK_INT >= 30) {
                        Insets bars = insets.getInsets(
                                WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                        padLeft = bars.left;
                        padTop = bars.top;
                        padRight = bars.right;
                        padBottom = bars.bottom;
                    } else {
                        padLeft = insets.getSystemWindowInsetLeft();
                        padTop = insets.getSystemWindowInsetTop();
                        padRight = insets.getSystemWindowInsetRight();
                        padBottom = insets.getSystemWindowInsetBottom();
                    }
                }
                if (v.getPaddingLeft() != padLeft
                        || v.getPaddingTop() != padTop
                        || v.getPaddingRight() != padRight
                        || v.getPaddingBottom() != padBottom) {
                    v.setPadding(padLeft, padTop, padRight, padBottom);
                    if (Calculator.this.keypadInput != null) {
                        Calculator.this.keypadInput.updateLayoutDimensions();
                        Calculator.this.keypadInput.initializeKeyBounds();
                    }
                    if (Calculator.this.lcdView != null) {
                        Calculator.this.lcdView.initializeLayout(Calculator.this);
                        Calculator.this.updateLcdMargins(Calculator.this.lcdView);
                        Calculator.this.lcdView.invalidate();
                    }
                }
                return insets;
            }
        });
        if (isLandscape()) {
            this.lcdView = (LcdView) findViewById(R.id.LcdView);
            this.viewSwitcher.setDisplayedChild(0);
        } else {
            this.lcdView = (LcdView) findViewById(R.id.LcdView2);
            this.viewSwitcher.setDisplayedChild(1);
        }
        this.keypadInput = new KeypadInput(this);
        this.lcdView.initializeLayout(this);
        updateLcdMargins(this.lcdView);
        this.viewSwitcher.requestLayout();
    }

    @Override
    protected void onDestroy() {
        Log.d("ClassicCalc.Calculator", "App closing...");
        this.lcdUpdateHandler.removeCallbacksAndMessages(null);
        if (this.lcdView != null) {
            this.lcdView.stopAnimations();
        }
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        Log.d("ClassicCalc.Calculator", "Pausing app...");
        Log.d("ClassicCalc.Calculator", "Stopping Clac Thread");
        this.resumeGeneration++;
        final boolean shouldSave = this.isEngineReady;
        this.isEngineReady = false;
        if (this.lcdView != null) {
            this.lcdView.stopAnimations();
        }
        this.isCalculationThreadRunning = false;
        if (this.keypadInput != null) {
            this.keypadInput.releaseActiveKey();
        }
        final CalculationThread oldThread = this.calculationThread;
        this.calculationThread = null;
        final VoyagerEngine engineToSave = ensureActiveEngine();
        if (oldThread != null) {
            if (oldThread.isExecuting) {
                Log.d("ClassicCalc.Calculator", "Sending 'Enter' Key to abort calculation");
                engineToSave.keyPressed(25, false);
                engineToSave.keyPressed(25, true);
            }
            oldThread.requestStop();
        }
        if (oldThread != null || shouldSave) {
            Application_12c.getStateIoExecutor().execute(new Runnable() {
                @Override
                public void run() {
                    if (oldThread != null) {
                        try {
                            oldThread.join(1000L);
                        } catch (InterruptedException unused) {
                            Thread.currentThread().interrupt();
                        }
                    }
                    if (shouldSave) {
                        engineToSave.saveCalcData();
                    }
                }
            });
        }
        super.onPause();
    }

    @Override
    protected void onResume() {
        Log.d("ClassicCalc.Calculator", "Resuming app...");
        super.onResume();
        SharedPreferences preferences = getSharedPreferences(SettingsActivity.PREFS_NAME, 0);
        this.isSoundEnabled = preferences.getBoolean("Sound", false);
        if (this.isSoundEnabled) {
            setVolumeControlStream(AudioManager.STREAM_MUSIC);
        }
        this.vibrationLevel = SettingsActivity.readVibrationLevel(preferences);
        this.keyTriggerMode = SettingsActivity.readKeyTriggerMode(preferences);

        CalculatorMode savedMode = CalculatorMode.fromIndex(preferences.getInt("CalcMode", 0));
        if (savedMode != this.calculatorMode) {
            this.calculatorMode = savedMode;
            ensureActiveEngine();
            if (this.keypadInput != null) {
                this.keypadInput.updateLayoutDimensions();
                this.keypadInput.initializeKeyBounds();
            }
            if (this.lcdView != null) {
                this.lcdView.initializeLayout(this);
                updateLcdMargins(this.lcdView);
                this.lcdView.clearDisplay();
            }
            if (this.viewSwitcher != null) {
                this.viewSwitcher.requestLayout();
            }
        }

        SharedPreferences.Editor editor = null;
        for (CalculatorMode mode : CalculatorMode.values()) {
            String pendingReloadKey = SettingsActivity.getPendingProgramReloadPrefKey(mode);
            if (preferences.getBoolean(pendingReloadKey, false)) {
                if (editor == null) {
                    editor = preferences.edit();
                }
                editor.putBoolean(pendingReloadKey, false);
                if (mode != this.calculatorMode) {
                    synchronized (this.voyagerEngines) {
                        this.voyagerEngines.remove(mode);
                    }
                }
            }
        }

        final boolean pendingReset =
                preferences.getBoolean(SettingsActivity.PREF_PENDING_RESET, false);
        if (pendingReset) {
            if (editor == null) {
                editor = preferences.edit();
            }
            editor.putBoolean(SettingsActivity.PREF_PENDING_RESET, false);
        }

        final List<CalculatorMode> pendingSwapModes = new ArrayList<>();
        for (CalculatorMode mode : CalculatorMode.values()) {
            String pendingSwapKey = SettingsActivity.getPendingDecimalSwapPrefKey(mode);
            if (preferences.getBoolean(pendingSwapKey, false)) {
                if (editor == null) {
                    editor = preferences.edit();
                }
                editor.putBoolean(pendingSwapKey, false);
                pendingSwapModes.add(mode);
            }
        }
        if (editor != null) {
            editor.apply();
        }

        SettingsActivity.applySavedOrientation(this, preferences);
        SettingsActivity.applyAlwaysOnSetting(this, isAlwaysOnEnabled());

        this.isEngineReady = false;
        final int generation = ++this.resumeGeneration;
        final CalculatorMode targetMode = this.calculatorMode;
        final VoyagerEngine activeEngine = ensureVoyagerLoaded(targetMode);

        Application_12c.getStateIoExecutor().execute(new Runnable() {
            @Override
            public void run() {
                String lcdText = activeEngine.restoreCalcData();
                if (pendingReset) {
                    lcdText = activeEngine.resetCalc();
                    activeEngine.saveCalcData();
                }
                for (CalculatorMode mode : pendingSwapModes) {
                    if (mode == targetMode) {
                        lcdText = activeEngine.swapDecimalSep();
                        activeEngine.saveCalcData();
                    } else {
                        VoyagerEngine otherEngine = ensureVoyagerLoaded(mode);
                        otherEngine.restoreCalcData();
                        otherEngine.swapDecimalSep();
                        otherEngine.saveCalcData();
                    }
                }
                final String finalLcdText = lcdText;
                Calculator.this.lcdUpdateHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (generation != Calculator.this.resumeGeneration
                                || isFinishing()
                                || isDestroyed()) {
                            return;
                        }
                        Calculator.this.isEngineReady = true;
                        startCalculationThread();
                        if (Calculator.this.lcdView != null) {
                            Calculator.this.lcdView.updateDisplayText(finalLcdText);
                            Calculator.this.lcdView.invalidate();
                        }
                    }
                });
            }
        });
    }

    void setCalculatorDimensions(int width, int height) {
        this.calculatorWidth = width;
        this.calculatorHeight = height;
    }

    void setRunningProgram(boolean running) {
        this.isRunningProgram = running;
    }
}
