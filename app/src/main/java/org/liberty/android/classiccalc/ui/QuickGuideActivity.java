package org.liberty.android.classiccalc.ui;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import org.liberty.android.classiccalc.R;

public class QuickGuideActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.back_layout);
        SettingsActivity.applySystemBarAppearance(this);
        SettingsActivity.applySystemBarInsets(findViewById(R.id.quickGuideRootLayout), false);

        SharedPreferences preferences = getSharedPreferences(SettingsActivity.PREFS_NAME, 0);
        CalculatorMode mode = CalculatorMode.fromIndex(preferences.getInt("CalcMode", 0));

        SettingsActivity.applySavedOrientation(this, preferences);
        SettingsActivity.applyAlwaysOnSetting(this, preferences.getBoolean("AlwaysOn", false));

        View.OnClickListener closeClickListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        };

        View backButton = findViewById(R.id.quickGuideBackButton);
        if (backButton != null) {
            backButton.setOnClickListener(closeClickListener);
        }

        ImageView backCoverImage = (ImageView) findViewById(R.id.backCoverImage);
        if (backCoverImage != null) {
            backCoverImage.setImageResource(mode.backCoverDrawableId);
            backCoverImage.setOnClickListener(closeClickListener);
        }
    }
}
