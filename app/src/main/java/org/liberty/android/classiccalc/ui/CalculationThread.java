package org.liberty.android.classiccalc.ui;

import android.util.Log;

class CalculationThread extends Thread {

    public volatile boolean isExecuting;
    protected Calculator calculatorActivity;
    private final int[] keyBuffer = new int[16];
    private int writeIndex = 0;
    private int readIndex = 0;

    CalculationThread(Calculator calculatorActivity) {
        this.calculatorActivity = calculatorActivity;
        Log.d("ClassicCalc.CalculationThread", "Initializing Calculation Thread.");
    }

    synchronized void enqueueKey(int keyCode) {
        Log.d("ClassicCalc.CalculationThread", "Adding KeyCode To Buffer:" + keyCode);
        int nextWriteIndex = (this.writeIndex + 1) & 15;
        if (nextWriteIndex == this.readIndex) {
            return;
        }
        this.keyBuffer[this.writeIndex] = keyCode;
        this.writeIndex = nextWriteIndex;
        notify();
    }

    synchronized boolean isBufferEmpty() {
        return this.readIndex == this.writeIndex;
    }

    synchronized int dequeueKey() {
        if (this.readIndex == this.writeIndex) {
            return -1;
        }
        int keyCode = this.keyBuffer[this.readIndex];
        this.readIndex = (this.readIndex + 1) & 15;
        return keyCode;
    }

    synchronized int peekKey() {
        if (isBufferEmpty()) {
            return -1;
        }
        return this.keyBuffer[this.readIndex];
    }

    synchronized void clearBuffer() {
        this.writeIndex = 0;
        this.readIndex = 0;
    }

    synchronized void requestStop() {
        clearBuffer();
        notify();
    }

    @Override
    public void run() {
        while (this.calculatorActivity.isCalculationThreadRunning) {
            synchronized (this) {
                while (this.calculatorActivity.isCalculationThreadRunning && isBufferEmpty()) {
                    try {
                        wait();
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
                if (!this.calculatorActivity.isCalculationThreadRunning) {
                    break;
                }
            }
            while (this.calculatorActivity.isCalculationThreadRunning && !isBufferEmpty()) {
                if (peekKey() != -1) {
                    this.isExecuting = true;
                    this.calculatorActivity.executeCalcCycle();
                    this.isExecuting = false;
                } else {
                    dequeueKey();
                }
            }
        }
        super.run();
    }
}
