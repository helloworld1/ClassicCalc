package org.liberty.android.classiccalc.ui;

import android.app.Activity;
import android.app.Application;
import android.content.SharedPreferences;
import android.os.Bundle;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

public class Application_12c extends Application {

    private static final ExecutorService STATE_IO_EXECUTOR =
            Executors.newSingleThreadExecutor(new ThreadFactory() {
                @Override
                public Thread newThread(Runnable runnable) {
                    return new Thread(runnable, "ClassicCalc-StateIO");
                }
            });

    static ExecutorService getStateIoExecutor() {
        return STATE_IO_EXECUTOR;
    }

    private int startedActivityCount = 0;

    @Override
    public void onCreate() {
        super.onCreate();
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
            }

            @Override
            public void onActivityStarted(Activity activity) {
                Application_12c.this.startedActivityCount++;
            }

            @Override
            public void onActivityResumed(Activity activity) {
            }

            @Override
            public void onActivityPaused(Activity activity) {
            }

            @Override
            public void onActivityStopped(Activity activity) {
                Application_12c.this.startedActivityCount =
                        Math.max(0, Application_12c.this.startedActivityCount - 1);
                if (Application_12c.this.startedActivityCount == 0
                        && !activity.isChangingConfigurations()) {
                    SharedPreferences preferences =
                            getSharedPreferences(SettingsActivity.PREFS_NAME, 0);
                    CalculatorMode savedMode =
                            CalculatorMode.fromIndex(preferences.getInt("CalcMode", 0));
                    SettingsActivity.updateLauncherIcon(Application_12c.this, savedMode);
                }
            }

            @Override
            public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
            }

            @Override
            public void onActivityDestroyed(Activity activity) {
            }
        });
    }
}
