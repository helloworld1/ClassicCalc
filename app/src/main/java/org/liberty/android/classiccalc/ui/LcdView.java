package org.liberty.android.classiccalc.ui;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Point;
import android.os.Build;
import android.util.AttributeSet;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.View;

public class LcdView extends View {
    private static String digitsText = "";
    private static String indicatorFlags = "";

    private Calculator calculatorActivity;
    private String lastRawLcdData;
    int digitSpacingWidth;
    int decimalPointOffsetX;
    int decimalPointOffsetY;
    int commaOffsetX;
    int commaOffsetY;
    private final Point digitOrigin = new Point();
    private Point[] indicatorPoints;
    int calculatorWidth;
    int calculatorHeight;
    int statusBarHeightDp;
    int portraitVerticalOffset;
    Paint digitPaint;
    Paint indicatorPaint;
    Paint prgmBarPaint;
    String[] indicatorLabels;
    DisplayMetrics displayMetrics;
    private static final long OVERFLOW_BLINK_INTERVAL_MS = 250L;
    private static final long RUNNING_BLINK_INTERVAL_MS = 500L;

    private final LcdSegmentRenderer segmentRenderer = new LcdSegmentRenderer();
    private boolean blinkHidden = false;
    private boolean blinkScheduled = false;
    private final Runnable blinkRunnable = new Runnable() {
        @Override
        public void run() {
            LcdView.this.blinkScheduled = false;
            if (shouldBlinkDisplay()) {
                LcdView.this.blinkHidden = !LcdView.this.blinkHidden;
                invalidate();
                LcdView.this.blinkScheduled = true;
                postDelayed(this, OVERFLOW_BLINK_INTERVAL_MS);
            } else if (LcdView.this.blinkHidden) {
                LcdView.this.blinkHidden = false;
                invalidate();
            }
        }
    };
    private boolean runningBlankPhase = false;
    private boolean runningBlinkScheduled = false;
    private final Runnable runningBlinkRunnable = new Runnable() {
        @Override
        public void run() {
            LcdView.this.runningBlinkScheduled = false;
            if (isRunningProgram()) {
                LcdView.this.runningBlankPhase = !LcdView.this.runningBlankPhase;
                invalidate();
                LcdView.this.runningBlinkScheduled = true;
                postDelayed(this, RUNNING_BLINK_INTERVAL_MS);
            } else if (LcdView.this.runningBlankPhase) {
                LcdView.this.runningBlankPhase = false;
                invalidate();
            }
        }
    };

    public LcdView(Context context, AttributeSet attributeSet) {
        super(context, attributeSet);
        this.calculatorActivity = null;
        this.lastRawLcdData = "";
        this.indicatorPoints = new Point[11];
        this.calculatorWidth = 0;
        this.calculatorHeight = 0;
        this.statusBarHeightDp = 25;
        this.portraitVerticalOffset = 12;
        this.digitPaint = new Paint();
        this.indicatorPaint = new Paint();
        this.prgmBarPaint = new Paint();
        this.indicatorLabels = new String[11];
        this.displayMetrics = new DisplayMetrics();
    }

    private void drawDigits(Canvas canvas, String text) {
        if (text == null) {
            return;
        }
        int charIndex = 0;
        int digitSlot = 0;
        while (charIndex < text.length() && digitSlot != 10) {
            char currentChar = text.charAt(charIndex);
            if (currentChar == '.') {
                this.segmentRenderer.drawDecimalPoint(
                        canvas,
                        (this.digitSpacingWidth * digitSlot) + this.decimalPointOffsetX,
                        this.decimalPointOffsetY,
                        this.digitPaint);
                digitSlot++;
                charIndex++;
            } else if (currentChar == ';') {
                this.segmentRenderer.drawComma(
                        canvas,
                        (this.digitSpacingWidth * digitSlot) + this.commaOffsetX,
                        this.commaOffsetY,
                        this.digitPaint);
                digitSlot++;
                charIndex++;
            } else {
                this.segmentRenderer.drawChar(
                        canvas,
                        currentChar,
                        (this.digitSpacingWidth * digitSlot) + this.digitOrigin.x,
                        this.digitOrigin.y,
                        this.digitPaint);
                charIndex++;
                if (charIndex < text.length()) {
                    char nextChar = text.charAt(charIndex);
                    if (nextChar == '.') {
                        this.segmentRenderer.drawDecimalPoint(
                                canvas,
                                (this.digitSpacingWidth * digitSlot) + this.decimalPointOffsetX,
                                this.decimalPointOffsetY,
                                this.digitPaint);
                        digitSlot++;
                        charIndex++;
                    } else if (nextChar == ';') {
                        this.segmentRenderer.drawComma(
                                canvas,
                                (this.digitSpacingWidth * digitSlot) + this.commaOffsetX,
                                this.commaOffsetY,
                                this.digitPaint);
                        digitSlot++;
                        charIndex++;
                    } else {
                        digitSlot++;
                    }
                }
            }
        }
    }

    int scaleHorizontal(int value) {
        DisplayMetrics metrics = this.displayMetrics;
        if (metrics.densityDpi == 0) {
            return 0;
        }
        float orientationDivisor = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE ? 3.0f : 2.0f;
        return (int) (((((float) this.calculatorWidth) / ((float) metrics.densityDpi)) / orientationDivisor) * ((float) value) * metrics.density);
    }

    public int scaleVertical(int value) {
        DisplayMetrics metrics = this.displayMetrics;
        if (metrics.densityDpi == 0) {
            return 0;
        }
        if (this.calculatorActivity != null && !this.calculatorActivity.isLandscape()) {
            return scaleHorizontal(value);
        }
        float density = metrics.density;
        float densityDpi = metrics.densityDpi;
        double baseHeightDp = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE ? 320 - this.statusBarHeightDp : 480 - this.statusBarHeightDp;
        double scaledValue = value * density;
        double heightInInches = this.calculatorHeight / densityDpi;
        return (int) ((heightInInches / (baseHeightDp / 160.0d)) * scaledValue);
    }

    public void initializeLayout(Calculator activity) {
        this.calculatorActivity = activity;
        this.lastRawLcdData = "";
        activity.getWindowManager().getDefaultDisplay().getMetrics(this.displayMetrics);
        this.calculatorHeight = this.calculatorActivity.getCalculatorHeight();
        this.calculatorWidth = this.calculatorActivity.getCalculatorWidth();
        boolean is12CP = this.calculatorActivity.getCalculatorMode() == CalculatorMode.CC_12CP;
        this.portraitVerticalOffset = is12CP ? 5 : 12;

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }
        int digitSizePx = scaleHorizontal(29);
        int undoSizePx = scaleHorizontal(40);
        this.segmentRenderer.configure(digitSizePx, undoSizePx);

        this.digitPaint.setStyle(Paint.Style.FILL);
        this.digitPaint.setAntiAlias(true);
        this.digitPaint.setColor(Color.rgb(40, 40, 40));
        this.digitPaint.setShadowLayer(2.0f, 1.0f, 1.0f, Color.rgb(100, 100, 100));

        this.prgmBarPaint.setStyle(Paint.Style.FILL);
        this.prgmBarPaint.setAntiAlias(true);
        this.prgmBarPaint.setColor(Color.rgb(40, 40, 40));

        this.indicatorPaint.setTextSize(scaleHorizontal(7));
        this.indicatorPaint.setAntiAlias(true);
        this.indicatorPaint.setShadowLayer(1.0f, 1.0f, 1.0f, Color.rgb(100, 100, 100));

        for (int index = 0; index < 11; index++) {
            this.indicatorPoints[index] = new Point();
        }

        if (is12CP) {
            this.indicatorLabels[0] = "-";
            this.indicatorLabels[1] = "|";
            this.indicatorLabels[2] = "RPN";
            this.indicatorLabels[3] = "ALG";
            this.indicatorLabels[4] = "( )";
            this.indicatorLabels[5] = "f";
            this.indicatorLabels[6] = "g";
            this.indicatorLabels[7] = "BEGIN";
            this.indicatorLabels[8] = "D.MY";
            this.indicatorLabels[9] = "C";
            this.indicatorLabels[10] = "PRGM";

            if (this.calculatorActivity.isLandscape()) {
                this.digitSpacingWidth = scaleHorizontal(21);
                this.decimalPointOffsetX = scaleHorizontal(31);
                this.decimalPointOffsetY = scaleVertical(35);
                this.commaOffsetX = scaleHorizontal(31);
                this.commaOffsetY = scaleVertical(35);
                this.digitOrigin.set(scaleHorizontal(17), scaleVertical(35));

                this.indicatorPoints[0].set(scaleHorizontal(1), scaleVertical(35));
                this.indicatorPoints[1].set(scaleHorizontal(1), scaleVertical(45));
                this.indicatorPoints[2].set(scaleHorizontal(13), scaleVertical(47));
                this.indicatorPoints[3].set(scaleHorizontal(36), scaleVertical(47));
                this.indicatorPoints[4].set(scaleHorizontal(59), scaleVertical(47));
                this.indicatorPoints[5].set(scaleHorizontal(82), scaleVertical(47));
                this.indicatorPoints[6].set(scaleHorizontal(105), scaleVertical(46));
                this.indicatorPoints[7].set(scaleHorizontal(128), scaleVertical(47));
                this.indicatorPoints[8].set(scaleHorizontal(162), scaleVertical(47));
                this.indicatorPoints[9].set(scaleHorizontal(186), scaleVertical(47));
                this.indicatorPoints[10].set(scaleHorizontal(197), scaleVertical(47));
            } else {
                int verticalOffset = this.portraitVerticalOffset;
                int digitBaseYOffset = verticalOffset - 1;
                int indicatorBaseYOffset = verticalOffset + 6;
                this.digitSpacingWidth = scaleHorizontal(22);
                this.decimalPointOffsetX = scaleHorizontal(31);
                this.decimalPointOffsetY = scaleVertical(verticalOffset + 33);
                this.commaOffsetX = scaleHorizontal(31);
                this.commaOffsetY = scaleVertical(verticalOffset + 33);
                this.digitOrigin.set(scaleHorizontal(17), scaleVertical(digitBaseYOffset + 34));

                int adjustedIndicatorBaseY = indicatorBaseYOffset - 2;
                this.indicatorPoints[0].set(scaleHorizontal(1), scaleVertical(verticalOffset + 33));
                this.indicatorPoints[1].set(scaleHorizontal(1), scaleVertical(verticalOffset + 43));
                int portraitIndicatorRowY = adjustedIndicatorBaseY + 42;
                this.indicatorPoints[2].set(scaleHorizontal(23), scaleVertical(portraitIndicatorRowY));
                this.indicatorPoints[3].set(scaleHorizontal(46), scaleVertical(portraitIndicatorRowY));
                this.indicatorPoints[4].set(scaleHorizontal(69), scaleVertical(portraitIndicatorRowY));
                this.indicatorPoints[5].set(scaleHorizontal(92), scaleVertical(portraitIndicatorRowY));
                this.indicatorPoints[6].set(scaleHorizontal(115), scaleVertical(adjustedIndicatorBaseY + 41));
                this.indicatorPoints[7].set(scaleHorizontal(138), scaleVertical(portraitIndicatorRowY));
                this.indicatorPoints[8].set(scaleHorizontal(172), scaleVertical(portraitIndicatorRowY));
                this.indicatorPoints[9].set(scaleHorizontal(196), scaleVertical(portraitIndicatorRowY));
                this.indicatorPoints[10].set(scaleHorizontal(207), scaleVertical(portraitIndicatorRowY));
            }
            return;
        }

        int digitBaseYOffset;
        int indicatorBaseYOffset;
        int digitBaseXOffset;
        int originX;
        Point prgmIndicatorPoint;
        int prgmIndicatorX;
        int indicatorRowY;
        if (this.calculatorActivity.isLandscape()) {
            this.digitSpacingWidth = scaleHorizontal(21);
            this.decimalPointOffsetX = scaleHorizontal(45);
            this.decimalPointOffsetY = scaleVertical(36);
            this.commaOffsetX = scaleHorizontal(45);
            this.commaOffsetY = scaleVertical(36);
            digitBaseXOffset = 11;
            indicatorBaseYOffset = 10;
            digitBaseYOffset = 5;
        } else {
            int verticalOffset = this.portraitVerticalOffset;
            digitBaseYOffset = verticalOffset - 1;
            indicatorBaseYOffset = verticalOffset + 6;
            this.digitSpacingWidth = scaleHorizontal(22);
            this.decimalPointOffsetX = scaleHorizontal(31);
            this.decimalPointOffsetY = scaleVertical(this.portraitVerticalOffset + 30);
            this.commaOffsetX = scaleHorizontal(31);
            this.commaOffsetY = scaleVertical(this.portraitVerticalOffset + 30);
            digitBaseXOffset = -5;
        }
        this.indicatorLabels[0] = "-";
        this.indicatorLabels[1] = "*";
        this.indicatorLabels[2] = "USER";
        this.indicatorLabels[3] = "f";
        this.indicatorLabels[4] = "g";
        this.indicatorLabels[5] = "BEGIN";
        this.indicatorLabels[6] = "G";
        this.indicatorLabels[7] = "RAD";
        this.indicatorLabels[8] = "D.MY";
        this.indicatorLabels[9] = "C";
        this.indicatorLabels[10] = "PRGM";
        if (this.calculatorActivity.isLandscape()) {
            originX = scaleHorizontal(digitBaseXOffset + 20);
        } else {
            originX = scaleHorizontal(digitBaseXOffset + 22);
        }
        this.digitOrigin.set(originX, scaleVertical(digitBaseYOffset + 31));
        if (this.calculatorActivity.isLandscape()) {
            this.indicatorPoints[0].set(scaleHorizontal(17), scaleVertical(36));
            this.indicatorPoints[1].set(scaleHorizontal(16), scaleVertical(30));
            indicatorRowY = indicatorBaseYOffset + 39;
            this.indicatorPoints[2].set(scaleHorizontal(23), scaleVertical(indicatorRowY));
            this.indicatorPoints[3].set(scaleHorizontal(65), scaleVertical(indicatorBaseYOffset + 40));
            this.indicatorPoints[4].set(scaleHorizontal(72), scaleVertical(indicatorRowY));
            this.indicatorPoints[5].set(scaleHorizontal(94), scaleVertical(indicatorRowY));
            this.indicatorPoints[6].set(scaleHorizontal(128), scaleVertical(indicatorRowY));
            this.indicatorPoints[7].set(scaleHorizontal(138), scaleVertical(indicatorRowY));
            this.indicatorPoints[8].set(scaleHorizontal(166), scaleVertical(indicatorRowY));
            this.indicatorPoints[9].set(scaleHorizontal(194), scaleVertical(indicatorRowY));
            prgmIndicatorPoint = this.indicatorPoints[10];
            prgmIndicatorX = 212;
        } else {
            int adjustedIndicatorBaseY = indicatorBaseYOffset - 2;
            this.indicatorPoints[0].set(scaleHorizontal(4), scaleVertical(this.portraitVerticalOffset + 30));
            this.indicatorPoints[1].set(scaleHorizontal(4), scaleVertical(this.portraitVerticalOffset + 20));
            int portraitIndicatorRowY = adjustedIndicatorBaseY + 39;
            this.indicatorPoints[2].set(scaleHorizontal(23), scaleVertical(portraitIndicatorRowY));
            this.indicatorPoints[3].set(scaleHorizontal(46), scaleVertical(portraitIndicatorRowY));
            int shiftIndicatorRowY = adjustedIndicatorBaseY + 40;
            this.indicatorPoints[4].set(scaleHorizontal(72), scaleVertical(shiftIndicatorRowY));
            this.indicatorPoints[5].set(scaleHorizontal(94), scaleVertical(shiftIndicatorRowY));
            this.indicatorPoints[6].set(scaleHorizontal(128), scaleVertical(portraitIndicatorRowY));
            this.indicatorPoints[7].set(scaleHorizontal(138), scaleVertical(portraitIndicatorRowY));
            this.indicatorPoints[8].set(scaleHorizontal(165), scaleVertical(portraitIndicatorRowY));
            this.indicatorPoints[9].set(scaleHorizontal(195), scaleVertical(portraitIndicatorRowY));
            prgmIndicatorPoint = this.indicatorPoints[10];
            prgmIndicatorX = 206;
            indicatorRowY = portraitIndicatorRowY;
        }
        prgmIndicatorPoint.set(scaleHorizontal(prgmIndicatorX), scaleVertical(indicatorRowY));
    }

    private boolean isRunningProgram() {
        return this.calculatorActivity != null && this.calculatorActivity.isRunningProgram();
    }

    private boolean shouldBlinkDisplay() {
        return this.calculatorActivity != null
                && !this.calculatorActivity.isRunningProgram()
                && this.calculatorActivity.isActiveDisplayBlinking();
    }

    private void scheduleBlinkIfNeeded() {
        if (shouldBlinkDisplay()) {
            if (!this.blinkScheduled) {
                this.blinkScheduled = true;
                postDelayed(this.blinkRunnable, OVERFLOW_BLINK_INTERVAL_MS);
            }
        } else {
            if (this.blinkScheduled) {
                removeCallbacks(this.blinkRunnable);
                this.blinkScheduled = false;
            }
            this.blinkHidden = false;
        }
    }

    private void scheduleRunningBlinkIfNeeded() {
        if (isRunningProgram()) {
            if (!this.runningBlinkScheduled) {
                this.runningBlinkScheduled = true;
                postDelayed(this.runningBlinkRunnable, RUNNING_BLINK_INTERVAL_MS);
            }
        } else {
            if (this.runningBlinkScheduled) {
                removeCallbacks(this.runningBlinkRunnable);
                this.runningBlinkScheduled = false;
            }
            this.runningBlankPhase = false;
        }
    }

    public void stopAnimations() {
        removeCallbacks(this.blinkRunnable);
        this.blinkScheduled = false;
        this.blinkHidden = false;
        removeCallbacks(this.runningBlinkRunnable);
        this.runningBlinkScheduled = false;
        this.runningBlankPhase = false;
    }

    public void clearDisplay() {
        this.lastRawLcdData = "";
        digitsText = "";
        indicatorFlags = "";
        stopAnimations();
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimations();
        super.onDetachedFromWindow();
    }

    public void updateDisplayText(String rawLcdText) {
        if (rawLcdText == null || rawLcdText.length() < 11 || this.calculatorActivity == null) {
            return;
        }
        boolean textChanged = !this.lastRawLcdData.equals(rawLcdText);
        if (!textChanged
                && !this.blinkScheduled
                && !this.blinkHidden
                && !this.runningBlinkScheduled
                && !this.runningBlankPhase) {
            scheduleBlinkIfNeeded();
            scheduleRunningBlinkIfNeeded();
            return;
        }
        this.lastRawLcdData = rawLcdText;
        int digitsEndIndex = rawLcdText.length() - 11;
        indicatorFlags = this.lastRawLcdData.substring(digitsEndIndex);
        String digitsPortion = this.lastRawLcdData.substring(0, digitsEndIndex);
        digitsText = digitsPortion;
        String trimmedDigits = digitsPortion.trim();
        boolean nowRunning =
                trimmedDigits.equalsIgnoreCase("runnin9") || trimmedDigits.equalsIgnoreCase("running");
        boolean wasRunning = this.calculatorActivity.isRunningProgram();
        this.calculatorActivity.setRunningProgram(nowRunning);
        if (!nowRunning || !wasRunning) {
            this.runningBlankPhase = false;
            removeCallbacks(this.runningBlinkRunnable);
            this.runningBlinkScheduled = false;
        }
        this.blinkHidden = false;
        removeCallbacks(this.blinkRunnable);
        this.blinkScheduled = false;
        scheduleBlinkIfNeeded();
        scheduleRunningBlinkIfNeeded();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (this.calculatorActivity != null) {
            scheduleBlinkIfNeeded();
            scheduleRunningBlinkIfNeeded();
            if (this.blinkHidden && shouldBlinkDisplay()) {
                return;
            }
            boolean isRunning = isRunningProgram();
            if (!(isRunning && this.runningBlankPhase)) {
                String displayDigits =
                        LcdSegmentRenderer.normalizeDigitsText(digitsText, isRunning);
                Log.d("ClassicCalc.LcdView", "Display on LCD: " + displayDigits);
                drawDigits(canvas, displayDigits);
            }
            if (indicatorFlags.length() == 11) {
                boolean is12CP = this.calculatorActivity.getCalculatorMode() == CalculatorMode.CC_12CP;
                for (int index = 0; index < 11; index++) {
                    if (indicatorFlags.charAt(index) == '1') {
                        Point position = this.indicatorPoints[index];
                        if (index == 0) {
                            this.segmentRenderer.drawChar(canvas, '-', position.x, position.y, this.digitPaint);
                        } else if (index == 1 && is12CP) {
                            this.segmentRenderer.drawUndoIndicator(canvas, position.x, position.y, this.prgmBarPaint);
                        } else {
                            canvas.drawText(this.indicatorLabels[index], position.x, position.y, this.indicatorPaint);
                        }
                    }
                }
            }
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(scaleHorizontal(270), scaleVertical(60));
    }
}
