package org.liberty.android.classiccalc.ui;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Vibrator;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowMetrics;
import android.widget.FrameLayout;
import java.util.Arrays;
import org.liberty.android.classiccalc.R;

public class KeypadInput {
    private static AudioManager audioManager;

    float touchX;
    float touchY;
    private View highlightOverlayView;
    Calculator calculatorActivity;
    FrameLayout mainLayout;
    private Vibrator vibrator;

    private static final int SHIFT_NONE = 0;
    private static final int SHIFT_F = 1;
    private static final int SHIFT_G = 2;

    boolean isHardwareKeyPressed = false;
    boolean isLogoPressed = false;
    boolean isActiveKeyTriggered = false;
    int activeKeyIndex = -1;
    private int activePointerId = MotionEvent.INVALID_POINTER_ID;
    private int pendingShift = SHIFT_NONE;
    KeyState keyState = KeyState.IDLE;
    Rect landscapeLogoRect = new Rect();
    Rect portraitLogoRect = new Rect();
    Rect[] portraitKeyRects = new Rect[40];
    Rect[] landscapeKeyRects = new Rect[40];
    RectF highlightedKeyBounds = new RectF(0.0f, 0.0f, 0.0f, 0.0f);
    int scaledLayoutWidth = 0;
    int horizontalMargin = 0;
    int scaledLayoutHeight = 0;
    int verticalMargin = 0;
    private int statusBarHeightDp = 25;
    DisplayMetrics displayMetrics = new DisplayMetrics();
    View.OnKeyListener hardwareKeyListener = new HardwareKeyListener();
    View.OnTouchListener keypadTouchListener = new KeypadTouchListener();
    private View.OnClickListener emptyClickListener = new NoOpClickListener(this);

    class HardwareKeyListener implements View.OnKeyListener {
        HardwareKeyListener() {
        }

        private int mapHardwareKey12CP(int keyCode) {
            int mappedKeyIndex = 30;
            if (keyCode == 29) {
                mappedKeyIndex = 1;
            } else if (keyCode == 30) {
                mappedKeyIndex = 2;
            } else if (keyCode == 51) {
                mappedKeyIndex = 4;
            } else if (keyCode == 53) {
                mappedKeyIndex = 35;
            } else if (keyCode == 59) {
                mappedKeyIndex = 7;
            } else if (keyCode == 66) {
                mappedKeyIndex = 22;
            } else if (keyCode != 67) {
                switch (keyCode) {
                    case 7:
                        mappedKeyIndex = 26;
                        break;
                    case 8:
                        mappedKeyIndex = 25;
                        break;
                    case 9:
                        mappedKeyIndex = 29;
                        break;
                    case 10:
                        mappedKeyIndex = 33;
                        break;
                    case 11:
                        mappedKeyIndex = 24;
                        break;
                    case 12:
                        mappedKeyIndex = 28;
                        break;
                    case 13:
                        mappedKeyIndex = 32;
                        break;
                    case 14:
                        mappedKeyIndex = 23;
                        break;
                    case 15:
                        mappedKeyIndex = 27;
                        break;
                    case 16:
                        mappedKeyIndex = 31;
                        break;
                    default:
                        switch (keyCode) {
                            case 32:
                                mappedKeyIndex = 9;
                                break;
                            case 33:
                                mappedKeyIndex = 8;
                                break;
                            case 34:
                                mappedKeyIndex = 13;
                                break;
                            case 35:
                                mappedKeyIndex = 17;
                                break;
                            case 36:
                                mappedKeyIndex = 20;
                                break;
                            case 37:
                                break;
                            case 38:
                                mappedKeyIndex = 21;
                                break;
                            case 39:
                                mappedKeyIndex = 15;
                                break;
                            case 40:
                                mappedKeyIndex = 19;
                                break;
                            case 41:
                                mappedKeyIndex = 10;
                                break;
                            case 42:
                                mappedKeyIndex = 6;
                                break;
                            case 43:
                                mappedKeyIndex = 38;
                                break;
                            case 44:
                                mappedKeyIndex = 34;
                                break;
                            case 45:
                                mappedKeyIndex = 0;
                                break;
                            case 46:
                                mappedKeyIndex = 12;
                                break;
                            case 47:
                                mappedKeyIndex = 5;
                                break;
                            case 48:
                                mappedKeyIndex = 16;
                                break;
                            case 49:
                                mappedKeyIndex = 36;
                                break;
                            default:
                                switch (keyCode) {
                                    case 55:
                                        mappedKeyIndex = 14;
                                        break;
                                    case 56:
                                        mappedKeyIndex = 30;
                                        break;
                                    case 57:
                                        mappedKeyIndex = 11;
                                        break;
                                    default:
                                        mappedKeyIndex = -1;
                                        break;
                                }
                                break;
                        }
                        break;
                }
            } else {
                mappedKeyIndex = 18;
            }
            return mappedKeyIndex;
        }

        private int mapHardwareKey12C15C(int keyCode) {
            int mappedKeyIndex = 29;
            if (keyCode == 29) {
                mappedKeyIndex = 10;
            } else if (keyCode == 30) {
                mappedKeyIndex = 20;
            } else if (keyCode == 51) {
                mappedKeyIndex = 1;
            } else if (keyCode == 53) {
                mappedKeyIndex = 9;
            } else if (keyCode == 59) {
                mappedKeyIndex = 31;
            } else if (keyCode == 66) {
                mappedKeyIndex = 25;
            } else if (keyCode != 67) {
                switch (keyCode) {
                    case 7:
                        mappedKeyIndex = 36;
                        break;
                    case 8:
                        mappedKeyIndex = 26;
                        break;
                    case 9:
                        mappedKeyIndex = 27;
                        break;
                    case 10:
                        mappedKeyIndex = 28;
                        break;
                    case 11:
                        mappedKeyIndex = 16;
                        break;
                    case 12:
                        mappedKeyIndex = 17;
                        break;
                    case 13:
                        mappedKeyIndex = 18;
                        break;
                    case 14:
                        mappedKeyIndex = 6;
                        break;
                    case 15:
                        mappedKeyIndex = 7;
                        break;
                    case 16:
                        mappedKeyIndex = 8;
                        break;
                    default:
                        switch (keyCode) {
                            case 32:
                                mappedKeyIndex = 12;
                                break;
                            case 33:
                                mappedKeyIndex = 2;
                                break;
                            case 34:
                                mappedKeyIndex = 13;
                                break;
                            case 35:
                                mappedKeyIndex = 14;
                                break;
                            case 36:
                                mappedKeyIndex = 5;
                                break;
                            case 37:
                                break;
                            case 38:
                                mappedKeyIndex = 15;
                                break;
                            case 39:
                                mappedKeyIndex = 33;
                                break;
                            case 40:
                                mappedKeyIndex = 34;
                                break;
                            case 41:
                                mappedKeyIndex = 22;
                                break;
                            case 42:
                                mappedKeyIndex = 21;
                                break;
                            case 43:
                                mappedKeyIndex = 39;
                                break;
                            case 44:
                                mappedKeyIndex = 38;
                                break;
                            case 45:
                                mappedKeyIndex = 0;
                                break;
                            case 46:
                                mappedKeyIndex = 3;
                                break;
                            case 47:
                                mappedKeyIndex = 11;
                                break;
                            case 48:
                                mappedKeyIndex = 4;
                                break;
                            case 49:
                                mappedKeyIndex = 19;
                                break;
                            default:
                                switch (keyCode) {
                                    case 55:
                                        mappedKeyIndex = 23;
                                        break;
                                    case 56:
                                        mappedKeyIndex = 37;
                                        break;
                                    case 57:
                                        mappedKeyIndex = 32;
                                        break;
                                    default:
                                        mappedKeyIndex = -1;
                                        break;
                                }
                                break;
                        }
                        break;
                }
            } else {
                mappedKeyIndex = 24;
            }
            return mappedKeyIndex;
        }

        private int mapHardwareKey16C(int keyCode) {
            switch (keyCode) {
                // Hex digits A..F -> Row 1 Cols 1..6 (indices 0..5)
                case KeyEvent.KEYCODE_A:
                    return 0;
                case KeyEvent.KEYCODE_B:
                    return 1;
                case KeyEvent.KEYCODE_C:
                    return 2;
                case KeyEvent.KEYCODE_D:
                    return 3;
                case KeyEvent.KEYCODE_E:
                    return 4;
                case KeyEvent.KEYCODE_F:
                    return 5;
                // Decimal digits 0..9 (top row & numpad)
                case KeyEvent.KEYCODE_0:
                case KeyEvent.KEYCODE_NUMPAD_0:
                    return 36;
                case KeyEvent.KEYCODE_1:
                case KeyEvent.KEYCODE_NUMPAD_1:
                    return 26;
                case KeyEvent.KEYCODE_2:
                case KeyEvent.KEYCODE_NUMPAD_2:
                    return 27;
                case KeyEvent.KEYCODE_3:
                case KeyEvent.KEYCODE_NUMPAD_3:
                    return 28;
                case KeyEvent.KEYCODE_4:
                case KeyEvent.KEYCODE_NUMPAD_4:
                    return 16;
                case KeyEvent.KEYCODE_5:
                case KeyEvent.KEYCODE_NUMPAD_5:
                    return 17;
                case KeyEvent.KEYCODE_6:
                case KeyEvent.KEYCODE_NUMPAD_6:
                    return 18;
                case KeyEvent.KEYCODE_7:
                case KeyEvent.KEYCODE_NUMPAD_7:
                    return 6;
                case KeyEvent.KEYCODE_8:
                case KeyEvent.KEYCODE_NUMPAD_8:
                    return 7;
                case KeyEvent.KEYCODE_9:
                case KeyEvent.KEYCODE_NUMPAD_9:
                    return 8;
                // Arithmetic, stack, base & control keys
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    return 25;
                case KeyEvent.KEYCODE_DEL:
                    return 24; // BSP
                case KeyEvent.KEYCODE_PERIOD:
                case KeyEvent.KEYCODE_NUMPAD_DOT:
                    return 37;
                case KeyEvent.KEYCODE_COMMA:
                    return 23; // x<>y
                case KeyEvent.KEYCODE_PLUS:
                case KeyEvent.KEYCODE_EQUALS:
                case KeyEvent.KEYCODE_NUMPAD_ADD:
                    return 39;
                case KeyEvent.KEYCODE_MINUS:
                case KeyEvent.KEYCODE_NUMPAD_SUBTRACT:
                    return 29;
                case KeyEvent.KEYCODE_STAR:
                case KeyEvent.KEYCODE_X:
                case KeyEvent.KEYCODE_NUMPAD_MULTIPLY:
                    return 19;
                case KeyEvent.KEYCODE_SLASH:
                case KeyEvent.KEYCODE_Y:
                case KeyEvent.KEYCODE_NUMPAD_DIVIDE:
                    return 9;
                case KeyEvent.KEYCODE_H:
                    return 12; // HEX
                case KeyEvent.KEYCODE_O:
                    return 14; // OCT
                case KeyEvent.KEYCODE_G:
                case KeyEvent.KEYCODE_ALT_LEFT:
                    return 32; // g
                case KeyEvent.KEYCODE_SHIFT_LEFT:
                    return 31; // f
                case KeyEvent.KEYCODE_S:
                    return 33; // STO
                case KeyEvent.KEYCODE_R:
                    return 34; // RCL
                case KeyEvent.KEYCODE_P:
                    return 20; // R/S
                case KeyEvent.KEYCODE_T:
                    return 21; // SST
                case KeyEvent.KEYCODE_W:
                    return 38; // CHS
                default:
                    return -1;
            }
        }

        @Override
        public boolean onKey(View view, int keyCode, KeyEvent keyEvent) {
            KeypadInput keypadInput = KeypadInput.this;
            CalculatorMode mode = keypadInput.calculatorActivity.getCalculatorMode();
            int mappedKeyIndex;
            if (mode == CalculatorMode.CC_12CP) {
                mappedKeyIndex = mapHardwareKey12CP(keyCode);
            } else if (mode == CalculatorMode.CC_16C) {
                mappedKeyIndex = mapHardwareKey16C(keyCode);
            } else {
                mappedKeyIndex = mapHardwareKey12C15C(keyCode);
            }
            Rect keyRect = keypadInput.getActiveKeyRect(mappedKeyIndex);
            if (mappedKeyIndex != -1 && keyRect != null) {
                if (keyEvent.getAction() == KeyEvent.ACTION_DOWN) {
                    if (keypadInput.isHardwareKeyPressed && keypadInput.activeKeyIndex == mappedKeyIndex) {
                        return false;
                    }
                    if (keypadInput.isHardwareKeyPressed && keypadInput.activeKeyIndex != -1) {
                        keypadInput.commitOrReleaseActiveKey();
                    }
                    keypadInput.showKeyPressedFeedback(keyRect, mappedKeyIndex);
                    keypadInput.isHardwareKeyPressed = true;
                    keypadInput.isActiveKeyTriggered = false;
                    if (keypadInput.shouldPressDownImmediately(mode, mappedKeyIndex)) {
                        keypadInput.pressActiveKeyDown(mode);
                    }
                } else if (keyEvent.getAction() == KeyEvent.ACTION_UP) {
                    if (keypadInput.activeKeyIndex == mappedKeyIndex) {
                        keypadInput.clearKeyHighlight();
                        keypadInput.isHardwareKeyPressed = false;
                        if (keypadInput.isActiveKeyTriggered) {
                            keypadInput.handleKeyUp();
                            keypadInput.activeKeyIndex = -1;
                            keypadInput.isActiveKeyTriggered = false;
                        } else {
                            keypadInput.registerActiveKey();
                        }
                    }
                }
            }
            return false;
        }
    }

    class KeypadTouchListener implements View.OnTouchListener {
        KeypadTouchListener() {
        }

        private void handlePointerTouchDown(
                KeypadInput keypadInput, float x, float y, int pointerId) {
            keypadInput.touchX = x;
            keypadInput.touchY = y;
            keypadInput.activeKeyIndex = -1;
            keypadInput.isActiveKeyTriggered = false;
            keypadInput.isLogoPressed = false;
            keypadInput.activePointerId = pointerId;
            CalculatorMode mode = keypadInput.calculatorActivity.getCalculatorMode();
            boolean triggerOnPress = keypadInput.calculatorActivity.isTriggerOnPress();
            boolean landscape = keypadInput.calculatorActivity.isLandscape();
            Rect logoRect = landscape ? keypadInput.landscapeLogoRect : keypadInput.portraitLogoRect;
            Rect[] keyRects = landscape ? keypadInput.landscapeKeyRects : keypadInput.portraitKeyRects;

            if (keypadInput.isTouchInside(logoRect)) {
                keypadInput.playClickSound();
                keypadInput.triggerVibration();
                if (triggerOnPress) {
                    keypadInput.calculatorActivity.openSettingsScreen();
                } else {
                    keypadInput.isLogoPressed = true;
                }
                return;
            }

            for (int keyIndex = 0; keyIndex < keyRects.length; keyIndex++) {
                if (keypadInput.isTouchInside(keyRects[keyIndex])) {
                    keypadInput.showKeyPressedFeedback(keyRects[keyIndex], keyIndex);
                    if (keypadInput.shouldPressDownImmediately(mode, keyIndex)) {
                        keypadInput.pressActiveKeyDown(mode);
                    }
                    break;
                }
            }
        }

        @Override
        public boolean onTouch(View view, MotionEvent motionEvent) {
            KeypadInput keypadInput = KeypadInput.this;
            int action = motionEvent.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                int pointerId = motionEvent.getPointerId(0);
                handlePointerTouchDown(keypadInput, motionEvent.getX(0), motionEvent.getY(0), pointerId);
            } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
                int actionIndex = motionEvent.getActionIndex();
                int pointerId = motionEvent.getPointerId(actionIndex);
                if (keypadInput.activeKeyIndex != -1) {
                    keypadInput.commitOrReleaseActiveKey();
                } else if (keypadInput.isLogoPressed) {
                    keypadInput.isLogoPressed = false;
                }
                handlePointerTouchDown(
                        keypadInput,
                        motionEvent.getX(actionIndex),
                        motionEvent.getY(actionIndex),
                        pointerId);
            } else if (action == MotionEvent.ACTION_MOVE) {
                int pointerIndex = motionEvent.findPointerIndex(keypadInput.activePointerId);
                if (pointerIndex < 0) {
                    return false;
                }
                keypadInput.touchX = motionEvent.getX(pointerIndex);
                keypadInput.touchY = motionEvent.getY(pointerIndex);
                if (keypadInput.isLogoPressed) {
                    Rect logoRect = keypadInput.calculatorActivity.isLandscape()
                            ? keypadInput.landscapeLogoRect
                            : keypadInput.portraitLogoRect;
                    if (!keypadInput.isTouchInside(logoRect)) {
                        keypadInput.isLogoPressed = false;
                    }
                }
                if (keypadInput.activeKeyIndex != -1) {
                    Rect activeRect = keypadInput.getActiveKeyRect(keypadInput.activeKeyIndex);
                    if (!keypadInput.isTouchInside(activeRect)) {
                        keypadInput.clearKeyHighlight();
                        if (keypadInput.isActiveKeyTriggered) {
                            keypadInput.handleKeyUp();
                        }
                        keypadInput.activeKeyIndex = -1;
                        keypadInput.isActiveKeyTriggered = false;
                        keypadInput.activePointerId = MotionEvent.INVALID_POINTER_ID;
                    }
                }
            } else if (action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_UP) {
                int actionIndex = motionEvent.getActionIndex();
                int pointerId = motionEvent.getPointerId(actionIndex);
                if (action == MotionEvent.ACTION_POINTER_UP
                        && pointerId != keypadInput.activePointerId) {
                    return false;
                }
                keypadInput.touchX = motionEvent.getX(actionIndex);
                keypadInput.touchY = motionEvent.getY(actionIndex);
                if (keypadInput.isLogoPressed) {
                    keypadInput.isLogoPressed = false;
                    Rect logoRect = keypadInput.calculatorActivity.isLandscape()
                            ? keypadInput.landscapeLogoRect
                            : keypadInput.portraitLogoRect;
                    if (keypadInput.isTouchInside(logoRect)) {
                        keypadInput.calculatorActivity.openSettingsScreen();
                    }
                }
                keypadInput.clearKeyHighlight();
                if (keypadInput.activeKeyIndex != -1) {
                    if (keypadInput.isActiveKeyTriggered) {
                        keypadInput.handleKeyUp();
                        keypadInput.activeKeyIndex = -1;
                        keypadInput.isActiveKeyTriggered = false;
                    } else {
                        Rect activeRect = keypadInput.getActiveKeyRect(keypadInput.activeKeyIndex);
                        if (keypadInput.isTouchInside(activeRect)) {
                            keypadInput.registerActiveKey();
                        } else {
                            keypadInput.activeKeyIndex = -1;
                        }
                    }
                }
                keypadInput.activePointerId = MotionEvent.INVALID_POINTER_ID;
            } else if (action == MotionEvent.ACTION_CANCEL) {
                keypadInput.releaseActiveKey();
            }
            return false;
        }
    }

    class NoOpClickListener implements View.OnClickListener {
        NoOpClickListener(KeypadInput keypadInput) {
        }

        @Override
        public void onClick(View view) {
        }
    }

    public class KeyHighlightOverlayView extends View {
        public KeyHighlightOverlayView(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            KeyState currentKeyState = KeypadInput.this.keyState;
            if (currentKeyState == KeyState.PRESSED || currentKeyState == KeyState.RELEASED) {
                Paint paint = new Paint();
                RectF highlightRect = new RectF(KeypadInput.this.highlightedKeyBounds);
                if (currentKeyState == KeyState.PRESSED) {
                    paint.setColor(Color.argb(180, 38, 38, 38));
                } else {
                    paint.setColor(Color.argb(0, 0, 0, 255));
                    KeypadInput.this.keyState = KeyState.IDLE;
                }
                canvas.drawRoundRect(highlightRect, 5.0f, 5.0f, paint);
            }
        }
    }

    KeypadInput(Calculator calculatorActivity) {
        this.calculatorActivity = calculatorActivity;
        calculatorActivity.getWindowManager().getDefaultDisplay().getMetrics(this.displayMetrics);
        this.vibrator = (Vibrator) this.calculatorActivity.getSystemService("vibrator");
        int layoutId = this.calculatorActivity.isLandscape() ? R.id.mainLayoutLandscape : R.id.mainLayoutPortrait;
        this.mainLayout = (FrameLayout) this.calculatorActivity.findViewById(layoutId);
        this.mainLayout.setFocusable(true);
        this.mainLayout.setFocusableInTouchMode(true);
        this.mainLayout.requestFocus();
        this.mainLayout.setOnKeyListener(this.hardwareKeyListener);
        updateLayoutDimensions();
        initializeKeyBounds();
        KeyHighlightOverlayView overlayView = new KeyHighlightOverlayView(this.calculatorActivity);
        this.highlightOverlayView = overlayView;
        this.mainLayout.addView(overlayView);
        this.mainLayout.setOnTouchListener(this.keypadTouchListener);
        this.mainLayout.setOnClickListener(this.emptyClickListener);
        audioManager = (AudioManager) calculatorActivity.context.getSystemService("audio");
    }

    void initializeKeyBounds() {
        Arrays.fill(this.portraitKeyRects, null);
        Arrays.fill(this.landscapeKeyRects, null);
        CalculatorMode mode = this.calculatorActivity.getCalculatorMode();
        if (mode == CalculatorMode.CC_12CP) {
            initializeKeyBounds12CP();
        } else if (mode == CalculatorMode.CC_15C || mode == CalculatorMode.CC_16C) {
            initializeKeyBounds15C();
        } else {
            initializeKeyBounds12C();
        }
    }

    private void initializeKeyBounds12CP() {
        if (!this.calculatorActivity.isLandscape()) {
            final int refW = 960;
            final int refH = 1800;
            this.portraitLogoRect = scaleProportionalRect(805, 28, 923, 185, refW, refH);

            int[][] topCols = {
                    {70, 215}, {238, 382}, {405, 550}, {573, 718}, {741, 886}
            };
            int[][] topRows = {
                    {305, 433},
                    {498, 626},
                    {690, 818},
                    {853, 981}
            };
            for (int col = 0; col < topCols.length; col++) {
                for (int row = 0; row < topRows.length; row++) {
                    this.portraitKeyRects[col * 4 + row] = scaleProportionalRect(
                            topCols[col][0], topRows[row][0], topCols[col][1], topRows[row][1], refW, refH);
                }
            }

            int[][] bottomCols = {
                    {69, 214}, {237, 382}, {405, 550}, {577, 721}, {740, 885}
            };
            int[][] bottomRows = {
                    {1043, 1171},
                    {1213, 1341},
                    {1389, 1517},
                    {1581, 1709}
            };
            this.portraitKeyRects[20] = scaleProportionalRect(
                    bottomCols[0][0], bottomRows[0][0], bottomCols[0][1], bottomRows[0][1], refW, refH);
            this.portraitKeyRects[21] = scaleProportionalRect(
                    bottomCols[0][0], bottomRows[1][0], bottomCols[0][1], bottomRows[1][1], refW, refH);
            this.portraitKeyRects[22] = scaleProportionalRect(
                    bottomCols[0][0], bottomRows[2][0], bottomCols[0][1], bottomRows[3][1], refW, refH);
            for (int col = 1; col < bottomCols.length; col++) {
                for (int row = 0; row < bottomRows.length; row++) {
                    int keyIndex = 23 + (col - 1) * 4 + row;
                    this.portraitKeyRects[keyIndex] = scaleProportionalRect(
                            bottomCols[col][0], bottomRows[row][0], bottomCols[col][1], bottomRows[row][1], refW, refH);
                }
            }
        } else {
            this.landscapeLogoRect = scaleRect(410, 0, 470, 50);
            this.landscapeKeyRects[0] = scaleRect(22, 86, 59, 121);
            this.landscapeKeyRects[1] = scaleRect(22, 138, 59, 173);
            this.landscapeKeyRects[2] = scaleRect(22, 191, 59, 226);
            this.landscapeKeyRects[3] = scaleRect(22, 243, 59, 278);
            this.landscapeKeyRects[4] = scaleRect(66, 86, 103, 121);
            this.landscapeKeyRects[5] = scaleRect(66, 138, 103, 173);
            this.landscapeKeyRects[6] = scaleRect(66, 191, 103, 226);
            this.landscapeKeyRects[7] = scaleRect(66, 243, 103, 278);
            this.landscapeKeyRects[8] = scaleRect(110, 86, 148, 121);
            this.landscapeKeyRects[9] = scaleRect(110, 138, 148, 173);
            this.landscapeKeyRects[10] = scaleRect(110, 191, 148, 226);
            this.landscapeKeyRects[11] = scaleRect(110, 243, 148, 278);
            this.landscapeKeyRects[12] = scaleRect(155, 86, 192, 121);
            this.landscapeKeyRects[13] = scaleRect(155, 138, 192, 173);
            this.landscapeKeyRects[14] = scaleRect(155, 191, 192, 226);
            this.landscapeKeyRects[15] = scaleRect(155, 243, 192, 278);
            this.landscapeKeyRects[16] = scaleRect(199, 86, 236, 121);
            this.landscapeKeyRects[17] = scaleRect(199, 138, 236, 173);
            this.landscapeKeyRects[18] = scaleRect(199, 191, 236, 226);
            this.landscapeKeyRects[19] = scaleRect(199, 243, 236, 278);
            this.landscapeKeyRects[20] = scaleRect(243, 86, 280, 121);
            this.landscapeKeyRects[21] = scaleRect(243, 138, 280, 173);
            this.landscapeKeyRects[22] = scaleRect(243, 191, 280, 278);
            this.landscapeKeyRects[23] = scaleRect(287, 86, 324, 121);
            this.landscapeKeyRects[24] = scaleRect(287, 138, 324, 173);
            this.landscapeKeyRects[25] = scaleRect(287, 191, 324, 226);
            this.landscapeKeyRects[26] = scaleRect(287, 243, 324, 278);
            this.landscapeKeyRects[27] = scaleRect(331, 86, 368, 121);
            this.landscapeKeyRects[28] = scaleRect(331, 138, 368, 173);
            this.landscapeKeyRects[29] = scaleRect(331, 191, 368, 226);
            this.landscapeKeyRects[30] = scaleRect(331, 243, 368, 278);
            this.landscapeKeyRects[31] = scaleRect(376, 86, 413, 121);
            this.landscapeKeyRects[32] = scaleRect(376, 138, 413, 173);
            this.landscapeKeyRects[33] = scaleRect(376, 191, 413, 226);
            this.landscapeKeyRects[34] = scaleRect(376, 243, 413, 278);
            this.landscapeKeyRects[35] = scaleRect(419, 86, 456, 121);
            this.landscapeKeyRects[36] = scaleRect(419, 138, 456, 173);
            this.landscapeKeyRects[37] = scaleRect(419, 191, 456, 226);
            this.landscapeKeyRects[38] = scaleRect(419, 243, 456, 278);
        }
    }

    private void initializeKeyBounds15C() {
        if (!this.calculatorActivity.isLandscape()) {
            final int refW = 960;
            final int refH = 1800;
            this.portraitLogoRect = scaleProportionalRect(805, 35, 923, 185, refW, refH);

            int[][] topCols = {
                    {70, 215}, {238, 382}, {405, 550}, {573, 718}, {741, 886}
            };
            int[][] topRows = {
                    {300, 428},
                    {476, 604},
                    {672, 800},
                    {842, 970}
            };
            int[] topRowBaseKeys = {0, 10, 20, 30};
            for (int row = 0; row < topRows.length; row++) {
                int yTop = topRows[row][0];
                int yBot = topRows[row][1];
                int baseKey = topRowBaseKeys[row];
                for (int col = 0; col < topCols.length; col++) {
                    this.portraitKeyRects[baseKey + col] = scaleProportionalRect(
                            topCols[col][0], yTop, topCols[col][1], yBot, refW, refH);
                }
            }

            int[][] bottomCols = {
                    {69, 214}, {237, 382}, {405, 550}, {577, 721}, {740, 885}
            };
            int[][] bottomRows = {
                    {1024, 1152},
                    {1210, 1338},
                    {1388, 1516},
                    {1580, 1708}
            };
            int[] bottomRowBaseKeys = {5, 15, 25, 35};
            for (int row = 0; row < bottomRows.length; row++) {
                int yTop = bottomRows[row][0];
                int yBot = bottomRows[row][1];
                int baseKey = bottomRowBaseKeys[row];
                for (int col = 0; col < bottomCols.length; col++) {
                    int keyIndex = baseKey + col;
                    if (keyIndex == 25) {
                        this.portraitKeyRects[25] = scaleProportionalRect(
                                bottomCols[0][0], bottomRows[2][0], bottomCols[0][1], bottomRows[3][1], refW, refH);
                    } else if (keyIndex != 35) {
                        this.portraitKeyRects[keyIndex] = scaleProportionalRect(
                                bottomCols[col][0], yTop, bottomCols[col][1], yBot, refW, refH);
                    }
                }
            }
        } else {
            initializeStandard40KeyLandscapeBounds();
        }
    }

    private Rect scaleProportionalRect(
            int left, int top, int right, int bottom, int refWidth, int refHeight) {
        return new Rect(
                Math.round((this.scaledLayoutWidth * left) / (float) refWidth),
                Math.round((this.scaledLayoutHeight * top) / (float) refHeight),
                Math.round((this.scaledLayoutWidth * right) / (float) refWidth),
                Math.round((this.scaledLayoutHeight * bottom) / (float) refHeight));
    }

    private void initializeKeyBounds12C() {
        if (!this.calculatorActivity.isLandscape()) {
            final int refW = 960;
            final int refH = 1800;
            this.portraitLogoRect = scaleProportionalRect(805, 45, 923, 180, refW, refH);

            int[][] topCols = {
                    {70, 215}, {238, 382}, {405, 550}, {573, 718}, {741, 886}
            };
            int[][] topRows = {
                    {305, 433},
                    {498, 626},
                    {690, 818},
                    {857, 985}
            };
            int[] topRowBaseKeys = {0, 10, 20, 30};
            for (int row = 0; row < topRows.length; row++) {
                int yTop = topRows[row][0];
                int yBot = topRows[row][1];
                int baseKey = topRowBaseKeys[row];
                for (int col = 0; col < topCols.length; col++) {
                    this.portraitKeyRects[baseKey + col] = scaleProportionalRect(
                            topCols[col][0], yTop, topCols[col][1], yBot, refW, refH);
                }
            }

            int[][] bottomCols = {
                    {69, 214}, {237, 382}, {405, 550}, {577, 721}, {740, 885}
            };
            int[][] bottomRows = {
                    {1039, 1167},
                    {1207, 1335},
                    {1387, 1515},
                    {1579, 1707}
            };
            int[] bottomRowBaseKeys = {5, 15, 25, 35};
            for (int row = 0; row < bottomRows.length; row++) {
                int yTop = bottomRows[row][0];
                int yBot = bottomRows[row][1];
                int baseKey = bottomRowBaseKeys[row];
                for (int col = 0; col < bottomCols.length; col++) {
                    int keyIndex = baseKey + col;
                    if (keyIndex == 25) {
                        this.portraitKeyRects[25] = scaleProportionalRect(
                                bottomCols[0][0], bottomRows[2][0], bottomCols[0][1], bottomRows[3][1], refW, refH);
                    } else if (keyIndex != 35) {
                        this.portraitKeyRects[keyIndex] = scaleProportionalRect(
                                bottomCols[col][0], yTop, bottomCols[col][1], yBot, refW, refH);
                    }
                }
            }
        } else {
            initializeStandard40KeyLandscapeBounds();
        }
    }

    private void initializeStandard40KeyLandscapeBounds() {
        this.landscapeLogoRect = scaleRect(410, 0, 470, 50);
        this.landscapeKeyRects[0] = scaleRect(22, 86, 60, 121);
        this.landscapeKeyRects[1] = scaleRect(66, 86, 104, 121);
        this.landscapeKeyRects[2] = scaleRect(110, 86, 148, 121);
        this.landscapeKeyRects[3] = scaleRect(154, 86, 192, 121);
        this.landscapeKeyRects[4] = scaleRect(198, 86, 236, 121);
        this.landscapeKeyRects[5] = scaleRect(243, 86, 281, 121);
        this.landscapeKeyRects[6] = scaleRect(287, 86, 325, 121);
        this.landscapeKeyRects[7] = scaleRect(331, 86, 369, 121);
        this.landscapeKeyRects[8] = scaleRect(376, 86, 414, 121);
        this.landscapeKeyRects[9] = scaleRect(419, 86, 457, 121);
        this.landscapeKeyRects[10] = scaleRect(22, 139, 60, 174);
        this.landscapeKeyRects[11] = scaleRect(66, 139, 104, 174);
        this.landscapeKeyRects[12] = scaleRect(110, 139, 148, 174);
        this.landscapeKeyRects[13] = scaleRect(154, 139, 192, 174);
        this.landscapeKeyRects[14] = scaleRect(198, 139, 236, 174);
        this.landscapeKeyRects[15] = scaleRect(243, 139, 281, 174);
        this.landscapeKeyRects[16] = scaleRect(287, 139, 325, 174);
        this.landscapeKeyRects[17] = scaleRect(331, 139, 369, 174);
        this.landscapeKeyRects[18] = scaleRect(376, 139, 414, 174);
        this.landscapeKeyRects[19] = scaleRect(419, 139, 457, 174);
        this.landscapeKeyRects[20] = scaleRect(22, 191, 60, 226);
        this.landscapeKeyRects[21] = scaleRect(66, 191, 104, 226);
        this.landscapeKeyRects[22] = scaleRect(110, 191, 148, 226);
        this.landscapeKeyRects[23] = scaleRect(154, 191, 192, 226);
        this.landscapeKeyRects[24] = scaleRect(198, 191, 236, 226);
        this.landscapeKeyRects[25] = scaleRect(243, 191, 281, 278);
        this.landscapeKeyRects[26] = scaleRect(287, 191, 325, 226);
        this.landscapeKeyRects[27] = scaleRect(331, 191, 369, 226);
        this.landscapeKeyRects[28] = scaleRect(376, 191, 414, 226);
        this.landscapeKeyRects[29] = scaleRect(419, 191, 457, 226);
        this.landscapeKeyRects[30] = scaleRect(22, 243, 60, 278);
        this.landscapeKeyRects[31] = scaleRect(66, 243, 104, 278);
        this.landscapeKeyRects[32] = scaleRect(110, 243, 148, 278);
        this.landscapeKeyRects[33] = scaleRect(154, 243, 192, 278);
        this.landscapeKeyRects[34] = scaleRect(198, 243, 236, 278);
        this.landscapeKeyRects[36] = scaleRect(287, 243, 325, 278);
        this.landscapeKeyRects[37] = scaleRect(331, 243, 369, 278);
        this.landscapeKeyRects[38] = scaleRect(376, 243, 414, 278);
        this.landscapeKeyRects[39] = scaleRect(419, 243, 457, 278);
    }

    boolean isTouchInside(Rect rect) {
        if (rect == null) {
            return false;
        }
        if (this.touchX <= rect.left || this.touchX >= rect.right) {
            return false;
        }
        return this.touchY > ((float) rect.top) && this.touchY < ((float) rect.bottom);
    }

    public void detachOverlayView() {
        releaseActiveKey();
        this.mainLayout.removeView(this.highlightOverlayView);
        this.mainLayout = null;
    }

    private Rect getActiveKeyRect(int keyIndex) {
        if (keyIndex < 0) {
            return null;
        }
        Rect[] rects = this.calculatorActivity.isLandscape() ? this.landscapeKeyRects : this.portraitKeyRects;
        return keyIndex < rects.length ? rects[keyIndex] : null;
    }

    private void invalidateHighlightBounds() {
        if (this.highlightOverlayView == null) {
            return;
        }
        Rect dirtyRect = new Rect(
                (int) Math.floor(this.highlightedKeyBounds.left),
                (int) Math.floor(this.highlightedKeyBounds.top),
                (int) Math.ceil(this.highlightedKeyBounds.right),
                (int) Math.ceil(this.highlightedKeyBounds.bottom));
        this.highlightOverlayView.invalidate(dirtyRect);
    }

    private void showKeyPressedFeedback(Rect keyRect, int keyIndex) {
        this.highlightedKeyBounds.set(keyRect);
        this.activeKeyIndex = keyIndex;
        this.keyState = KeyState.PRESSED;
        invalidateHighlightBounds();
        playClickSound();
        triggerVibration();
    }

    private void clearKeyHighlight() {
        this.keyState = KeyState.RELEASED;
        invalidateHighlightBounds();
    }

    private static boolean isOnKey(CalculatorMode mode, int keyIndex) {
        return mode == CalculatorMode.CC_12CP ? (keyIndex == 3) : (keyIndex == 30);
    }

    private static int getShiftKind(CalculatorMode mode, int keyIndex) {
        if (mode == CalculatorMode.CC_12CP) {
            if (keyIndex == 7) {
                return SHIFT_F;
            }
            if (keyIndex == 11) {
                return SHIFT_G;
            }
            return SHIFT_NONE;
        }
        if (keyIndex == 31) {
            return SHIFT_F;
        }
        if (keyIndex == 32) {
            return SHIFT_G;
        }
        return SHIFT_NONE;
    }

    private void recordShiftForKeyDown(CalculatorMode mode, int keyIndex) {
        this.pendingShift = getShiftKind(mode, keyIndex);
    }

    private boolean isHoldPreviewKey(CalculatorMode mode, int keyIndex) {
        String indicators = this.calculatorActivity.getActiveStatusIndicators();
        CalculationThread thread = this.calculatorActivity.calculationThread;
        if (thread == null || (!thread.isExecuting && thread.isBufferEmpty())) {
            this.pendingShift = SHIFT_NONE;
        }
        boolean hasIndicators = indicators != null && indicators.length() >= 11;
        boolean prgmActive = hasIndicators && indicators.charAt(10) == '1';
        boolean fActive;
        boolean gActive;
        if (this.pendingShift != SHIFT_NONE) {
            fActive = (this.pendingShift == SHIFT_F);
            gActive = (this.pendingShift == SHIFT_G);
        } else if (mode == CalculatorMode.CC_12CP) {
            fActive = hasIndicators && indicators.charAt(5) == '1';
            gActive = hasIndicators && indicators.charAt(6) == '1';
        } else {
            fActive = hasIndicators && indicators.charAt(3) == '1';
            gActive = hasIndicators && indicators.charAt(4) == '1';
        }

        if (mode == CalculatorMode.CC_12CP) {
            if (prgmActive) {
                return false;
            }
            if (fActive) {
                return keyIndex == 22; // f PREFIX
            }
            if (gActive) {
                return keyIndex == 31 || keyIndex == 6; // g MEM, g BST
            }
            return keyIndex == 6 || keyIndex == 2; // SST, R/S
        }
        if (mode == CalculatorMode.CC_12C) {
            if (prgmActive) {
                return false;
            }
            if (fActive) {
                return keyIndex == 25; // f PREFIX
            }
            if (gActive) {
                return keyIndex == 8 || keyIndex == 21; // g MEM, g BST
            }
            return keyIndex == 21; // SST
        }
        if (mode == CalculatorMode.CC_15C) {
            if (prgmActive) {
                return !fActive && keyIndex == 10; // SST / g BST auto-repeat
            }
            if (fActive) {
                return keyIndex == 24 || keyIndex == 13; // f CLEAR PREFIX, f (i)
            }
            if (gActive) {
                return keyIndex == 34 || keyIndex == 10; // g MEM, g BST
            }
            return keyIndex == 10; // SST
        }
        if (mode == CalculatorMode.CC_16C) {
            if (prgmActive) {
                return !fActive && keyIndex == 21; // SST / g BST auto-repeat
            }
            if (fActive) {
                return keyIndex == 24
                        || keyIndex == 36
                        || keyIndex == 37
                        || (keyIndex >= 12 && keyIndex <= 15);
            }
            if (gActive) {
                return keyIndex == 21; // g BST
            }
            return keyIndex == 21; // SST
        }
        return false;
    }

    private boolean shouldPressDownImmediately(CalculatorMode mode, int keyIndex) {
        if (this.calculatorActivity.isTriggerOnPress()) {
            return true;
        }
        return isHoldPreviewKey(mode, keyIndex);
    }

    private void pressActiveKeyDown(CalculatorMode mode) {
        if (this.activeKeyIndex == -1) {
            return;
        }
        if (isOnKey(mode, this.activeKeyIndex)) {
            this.calculatorActivity.finish();
            return;
        }
        recordShiftForKeyDown(mode, this.activeKeyIndex);
        this.isActiveKeyTriggered = true;
        handleKeyDown();
    }

    private void commitOrReleaseActiveKey() {
        clearKeyHighlight();
        CalculatorMode mode = this.calculatorActivity.getCalculatorMode();
        if (this.activeKeyIndex != -1) {
            if (this.isActiveKeyTriggered) {
                handleKeyUp();
            } else if (!isOnKey(mode, this.activeKeyIndex)) {
                recordShiftForKeyDown(mode, this.activeKeyIndex);
                handleKeyDown();
                handleKeyUp();
            }
        }
        this.activeKeyIndex = -1;
        this.isActiveKeyTriggered = false;
        this.isHardwareKeyPressed = false;
    }

    private void triggerActiveKey() {
        if (this.activeKeyIndex != -1) {
            CalculatorMode mode = this.calculatorActivity.getCalculatorMode();
            recordShiftForKeyDown(mode, this.activeKeyIndex);
            handleKeyDown();
            handleKeyUp();
        }
    }

    private void registerActiveKey() {
        if (this.activeKeyIndex != -1) {
            triggerActiveKey();
            this.activeKeyIndex = -1;
            this.isActiveKeyTriggered = false;
        }
    }

    public void releaseActiveKey() {
        this.isLogoPressed = false;
        this.isHardwareKeyPressed = false;
        this.activePointerId = MotionEvent.INVALID_POINTER_ID;
        if (this.activeKeyIndex != -1) {
            if (this.isActiveKeyTriggered) {
                handleKeyUp();
            }
            this.activeKeyIndex = -1;
            this.isActiveKeyTriggered = false;
            clearKeyHighlight();
        } else {
            this.isActiveKeyTriggered = false;
        }
    }

    void triggerVibration() {
        SettingsActivity.triggerVibrationForLevel(this.vibrator, this.calculatorActivity.vibrationLevel);
    }

    Rect scaleRect(int left, int top, int right, int bottom) {
        int scaledLeft;
        int scaledTop;
        int scaledRight;
        int scaledBottom;
        float density = this.displayMetrics.density;
        float densityDpi = this.displayMetrics.densityDpi;
        if (this.calculatorActivity.isLandscape()) {
            int layoutWidth = this.scaledLayoutWidth;
            int layoutHeight = this.scaledLayoutHeight;
            scaledLeft = (int) (((layoutWidth / densityDpi) / 3.0f) * left * density);
            double verticalScaleBase = (320 - this.statusBarHeightDp) / 160.0d;
            scaledTop = (int) (((layoutHeight / densityDpi) / verticalScaleBase) * (top * density));
            scaledRight = (int) (((layoutWidth / densityDpi) / 3.0f) * right * density);
            scaledBottom = (int) (((layoutHeight / densityDpi) / verticalScaleBase) * (bottom * density));
        } else {
            int layoutWidth = this.scaledLayoutWidth;
            int layoutHeight = this.scaledLayoutHeight;
            double verticalScaleBase = (480 - this.statusBarHeightDp) / 160.0d;
            scaledLeft = (int) (((layoutWidth / densityDpi) / 2.0f) * left * density);
            scaledTop = (int) (((layoutHeight / densityDpi) / verticalScaleBase) * (top * density));
            scaledRight = (int) (((layoutWidth / densityDpi) / 2.0f) * right * density);
            scaledBottom = (int) (((layoutHeight / densityDpi) / verticalScaleBase) * (bottom * density));
        }
        return new Rect(scaledLeft, scaledTop, scaledRight, scaledBottom);
    }

    private int map12CPKeyIndexToNativeCode(int keyIndex) {
        if (keyIndex == 3 || keyIndex < 0 || keyIndex > 38) {
            return -1;
        }
        return keyIndex < 23 ? (keyIndex + 10) : (keyIndex + 11);
    }

    public void handleKeyDown() {
        CalculatorMode mode = this.calculatorActivity.getCalculatorMode();
        if (mode == CalculatorMode.CC_12CP) {
            int nativeCode = map12CPKeyIndexToNativeCode(this.activeKeyIndex);
            if (nativeCode != -1) {
                this.calculatorActivity.getCalculationThread().enqueueKey(nativeCode);
                synchronized (this.calculatorActivity.getCalculationThread()) {
                    this.calculatorActivity.getCalculationThread().notify();
                }
            }
            return;
        }

        int keyIndex = this.activeKeyIndex;
        if (keyIndex != 30) {
            this.calculatorActivity.keyPressed(keyIndex, false);
        }
        switch (keyIndex) {
            case 9:
                this.calculatorActivity.getCalculationThread().enqueueKey(9);
                updateLayoutDimensions();
                break;
            case 30:
            case 35:
                break;
            default:
                if (keyIndex >= 0 && keyIndex <= 39) {
                    this.calculatorActivity.getCalculationThread().enqueueKey(keyIndex);
                }
                break;
        }
        synchronized (this.calculatorActivity.getCalculationThread()) {
            if (keyIndex != 30) {
                this.calculatorActivity.getCalculationThread().notify();
            }
        }
    }

    public void handleKeyUp() {
        CalculatorMode mode = this.calculatorActivity.getCalculatorMode();
        if (mode == CalculatorMode.CC_12CP) {
            if (this.activeKeyIndex == 3) {
                if (isTouchInside(getActiveKeyRect(3))) {
                    this.calculatorActivity.finish();
                }
                return;
            }
            int nativeCode = map12CPKeyIndexToNativeCode(this.activeKeyIndex);
            if (nativeCode != -1) {
                this.calculatorActivity.getCalculationThread().enqueueKey(nativeCode + 128);
                synchronized (this.calculatorActivity.getCalculationThread()) {
                    this.calculatorActivity.getCalculationThread().notify();
                }
            }
            return;
        }

        int keyIndex = this.activeKeyIndex;
        if (keyIndex != 30) {
            this.calculatorActivity.keyPressed(keyIndex, true);
            return;
        }
        if (isTouchInside(getActiveKeyRect(30))) {
            this.calculatorActivity.finish();
        }
    }

    void playClickSound() {
        if (this.calculatorActivity.isSoundEnabled) {
            audioManager.playSoundEffect(0, -1.0f);
        }
    }

    public void updateLayoutDimensions() {
        DisplayMetrics metrics = this.calculatorActivity.displayMetrics;
        int screenWidth;
        int screenHeight;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowMetrics windowMetrics =
                    this.calculatorActivity.getWindowManager().getCurrentWindowMetrics();
            Rect windowBounds = windowMetrics.getBounds();
            screenWidth = windowBounds.width();
            screenHeight = windowBounds.height();
            if (!this.calculatorActivity.isFullScreen) {
                Insets insets = windowMetrics.getWindowInsets().getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                screenWidth -= (insets.left + insets.right);
                screenHeight -= (insets.top + insets.bottom);
            }
        } else {
            screenHeight = metrics.heightPixels;
            screenWidth = metrics.widthPixels;
            int statusBarHeightPx = (int) (metrics.density * 25.0f);
            if (!this.calculatorActivity.isFullScreen) {
                screenHeight -= statusBarHeightPx;
            }
        }
        screenWidth = Math.max(1, screenWidth);
        screenHeight = Math.max(1, screenHeight);
        CalculatorMode mode = this.calculatorActivity.getCalculatorMode();
        View landscapeLayout = this.calculatorActivity.findViewById(R.id.mainLayoutLandscape);
        View portraitLayout = this.calculatorActivity.findViewById(R.id.mainLayoutPortrait);
        if (landscapeLayout != null) {
            landscapeLayout.setBackgroundResource(mode.landscapeDrawableId);
        }
        if (portraitLayout != null) {
            portraitLayout.setBackgroundResource(mode.portraitDrawableId);
        }
        boolean isLandscape = this.calculatorActivity.isLandscape();
        View layoutView = isLandscape ? landscapeLayout : portraitLayout;
        Resources resources = this.calculatorActivity.getResources();
        int drawableId = isLandscape ? mode.landscapeDrawableId : mode.portraitDrawableId;
        BitmapDrawable backgroundDrawable = (BitmapDrawable) resources.getDrawable(drawableId);
        float bitmapWidth = backgroundDrawable.getBitmap().getWidth();
        float bitmapHeight = backgroundDrawable.getBitmap().getHeight();
        Log.d("ClassicCalc.Input", "bmapWidth:" + bitmapWidth);
        Log.d("ClassicCalc.Input", "bmapHeight:" + bitmapHeight);
        float widthScale = ((float) screenWidth) / bitmapWidth;
        float heightScale = ((float) screenHeight) / bitmapHeight;
        float scaleFactor = heightScale < widthScale ? heightScale : widthScale;
        int targetWidth = (int) (bitmapWidth * scaleFactor);
        int targetHeight = (int) (bitmapHeight * scaleFactor);
        FrameLayout.LayoutParams layoutParams =
                new FrameLayout.LayoutParams(targetWidth, targetHeight, Gravity.CENTER);
        layoutView.setLayoutParams(layoutParams);
        this.scaledLayoutWidth = targetWidth;
        this.horizontalMargin = Math.max(0, (screenWidth - targetWidth) / 2);
        this.scaledLayoutHeight = targetHeight;
        this.verticalMargin = Math.max(0, (screenHeight - targetHeight) / 2);
        Log.d("ClassicCalc.Input", "mApplicationInstance.fullScreen:" + this.calculatorActivity.isFullScreen);
        Log.d("ClassicCalc.Input", "marginWidth:marginHeight" + this.horizontalMargin + ":" + this.verticalMargin);
        this.calculatorActivity.setCalculatorDimensions(this.scaledLayoutWidth, this.scaledLayoutHeight);
        layoutView.requestLayout();
    }
}
