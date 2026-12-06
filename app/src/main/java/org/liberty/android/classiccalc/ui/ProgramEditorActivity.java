package org.liberty.android.classiccalc.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Insets;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.Html;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.liberty.android.classiccalc.R;
import org.liberty.android.classiccalc.engine.ProgramSerializer;

/**
 * In-app editor for viewing and editing the active calculator's in-memory keystroke program,
 * with menu actions to load from or save to {@code .txt} files and clear program memory.
 */
public class ProgramEditorActivity extends Activity {

    private static final int REQUEST_SAVE_PROGRAM = 2001;
    private static final int REQUEST_LOAD_PROGRAM = 2002;
    private static final int MAX_PROGRAM_FILE_BYTES = 262144;

    private static final String STATE_LAST_APPLIED_TEXT = "lastAppliedText";
    private static final String STATE_CURRENT_STEP_COUNT = "currentStepCount";
    private static final String STATE_PENDING_SAVE_CONTENT = "pendingSaveContent";
    private static final String STATE_PENDING_SAVE_STEP_COUNT = "pendingSaveStepCount";

    private CalculatorMode currentMode = CalculatorMode.CC_12C;
    private EditText programEditText;
    private TextView subtitleText;
    private TextView applyButton;

    private String lastAppliedText = "";
    private int currentStepCount = 0;

    private String pendingSaveContent;
    private int pendingSaveStepCount;

    private AlertDialog activeDialog;
    private Object backInvokedCallback;
    private boolean backCallbackRegistered = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.program_editor_layout);
        SettingsActivity.applySystemBarAppearance(this);

        View rootView = findViewById(R.id.programEditorRootLayout);
        if (rootView != null) {
            rootView.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    if (Build.VERSION.SDK_INT >= 30) {
                        Insets bars = insets.getInsets(
                                WindowInsets.Type.systemBars()
                                        | WindowInsets.Type.displayCutout()
                                        | WindowInsets.Type.ime());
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

        SharedPreferences preferences = getSharedPreferences(SettingsActivity.PREFS_NAME, 0);
        this.currentMode = CalculatorMode.fromIndex(preferences.getInt("CalcMode", 0));
        SettingsActivity.applySavedOrientation(this, preferences);
        SettingsActivity.applyAlwaysOnSetting(this, preferences.getBoolean("AlwaysOn", false));

        this.programEditText = (EditText) findViewById(R.id.programEditorEditText);
        this.subtitleText = (TextView) findViewById(R.id.programEditorSubtitleText);
        this.applyButton = (TextView) findViewById(R.id.programEditorApplyButton);

        View backButton = findViewById(R.id.programEditorBackButton);
        if (backButton != null) {
            backButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    handleNavigateBack();
                }
            });
        }

        if (this.applyButton != null) {
            this.applyButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    requestApplyEditorChanges(false);
                }
            });
        }

        View menuButton = findViewById(R.id.programEditorMenuButton);
        if (menuButton != null) {
            menuButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showOverflowMenu(v);
                }
            });
        }

        if (savedInstanceState != null && savedInstanceState.containsKey(STATE_LAST_APPLIED_TEXT)) {
            this.lastAppliedText = savedInstanceState.getString(STATE_LAST_APPLIED_TEXT, "");
            this.currentStepCount = savedInstanceState.getInt(STATE_CURRENT_STEP_COUNT, 0);
            this.pendingSaveContent = savedInstanceState.getString(STATE_PENDING_SAVE_CONTENT);
            this.pendingSaveStepCount = savedInstanceState.getInt(STATE_PENDING_SAVE_STEP_COUNT, 0);
        } else {
            loadInMemoryProgramIntoEditor();
        }

        updateSubtitleAndModifiedState();

        if (this.programEditText != null) {
            this.programEditText.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {}

                @Override
                public void afterTextChanged(Editable s) {
                    updateModifiedUiState();
                }
            });
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_LAST_APPLIED_TEXT, this.lastAppliedText);
        outState.putInt(STATE_CURRENT_STEP_COUNT, this.currentStepCount);
        if (this.pendingSaveContent != null) {
            outState.putString(STATE_PENDING_SAVE_CONTENT, this.pendingSaveContent);
            outState.putInt(STATE_PENDING_SAVE_STEP_COUNT, this.pendingSaveStepCount);
        }
    }

    @Override
    protected void onDestroy() {
        dismissActiveDialog();
        unregisterPredictiveBackCallback();
        super.onDestroy();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        handleNavigateBack();
    }

    private void handleNavigateBack() {
        if (hasUnsavedChanges()) {
            showUnsavedChangesDialog();
        } else {
            finish();
        }
    }

    private boolean hasUnsavedChanges() {
        if (this.programEditText == null) {
            return false;
        }
        return !this.programEditText.getText().toString().equals(this.lastAppliedText);
    }

    private void updateSubtitleAndModifiedState() {
        if (this.subtitleText != null) {
            String modeLabel = formatModeDisplayName(this.currentMode.serializerMode);
            this.subtitleText.setText(
                    getString(R.string.Program_Steps_Subtitle, modeLabel, this.currentStepCount));
        }
        updateModifiedUiState();
    }

    private void updateModifiedUiState() {
        boolean modified = hasUnsavedChanges();
        if (this.applyButton != null) {
            this.applyButton.setAlpha(modified ? 1.0f : 0.5f);
        }
        if (modified) {
            registerPredictiveBackCallback();
        } else {
            unregisterPredictiveBackCallback();
        }
    }

    private void registerPredictiveBackCallback() {
        if (Build.VERSION.SDK_INT >= 33 && !this.backCallbackRegistered) {
            OnBackInvokedCallback callback = new OnBackInvokedCallback() {
                @Override
                public void onBackInvoked() {
                    handleNavigateBack();
                }
            };
            getOnBackInvokedDispatcher()
                    .registerOnBackInvokedCallback(
                            OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
            this.backInvokedCallback = callback;
            this.backCallbackRegistered = true;
        }
    }

    private void unregisterPredictiveBackCallback() {
        if (Build.VERSION.SDK_INT >= 33
                && this.backCallbackRegistered
                && this.backInvokedCallback instanceof OnBackInvokedCallback) {
            getOnBackInvokedDispatcher()
                    .unregisterOnBackInvokedCallback(
                            (OnBackInvokedCallback) this.backInvokedCallback);
            this.backInvokedCallback = null;
            this.backCallbackRegistered = false;
        }
    }

    private void loadInMemoryProgramIntoEditor() {
        try {
            ProgramSerializer.SaveResult result = ProgramSerializer.exportFromStateFile(
                    this.currentMode.serializerMode, this.currentMode.getStateFilePath(this));
            this.currentStepCount = result.stepCount;
            this.lastAppliedText = result.content;
            if (this.programEditText != null) {
                this.programEditText.setText(result.content);
                this.programEditText.setSelection(this.programEditText.getText().length());
            }
        } catch (Exception unused) {
            String fallback = "; Mode: " + this.currentMode.serializerMode.headerLabel + "\n";
            this.currentStepCount = 0;
            this.lastAppliedText = fallback;
            if (this.programEditText != null) {
                this.programEditText.setText(fallback);
            }
        }
    }

    private void showOverflowMenu(View anchor) {
        PopupMenu popup = new PopupMenu(this, anchor);
        popup.getMenuInflater().inflate(R.menu.program_editor_menu, popup.getMenu());
        popup.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                int id = item.getItemId();
                if (id == R.id.menu_load_program) {
                    startLoadProgramFlow();
                    return true;
                }
                if (id == R.id.menu_save_program) {
                    startSaveProgramFlow();
                    return true;
                }
                if (id == R.id.menu_clear_program) {
                    showClearProgramConfirmDialog();
                    return true;
                }
                if (id == R.id.menu_help) {
                    showHelpDialog();
                    return true;
                }
                return false;
            }
        });
        popup.show();
    }

    private void requestApplyEditorChanges(final boolean closeAfterSuccess) {
        if (this.programEditText == null) {
            return;
        }
        final String text = this.programEditText.getText().toString();
        ProgramSerializer.Mode fileMode = ProgramSerializer.parseHeaderMode(text);
        ProgramSerializer.Mode targetMode = this.currentMode.serializerMode;
        if (fileMode != null && fileMode != targetMode) {
            showModeMismatchConfirmDialog(
                    fileMode,
                    targetMode,
                    new Runnable() {
                        @Override
                        public void run() {
                            commitProgramToCalculator(text, true, true, closeAfterSuccess, false);
                        }
                    });
        } else {
            commitProgramToCalculator(text, true, true, closeAfterSuccess, false);
        }
    }

    private boolean commitProgramToCalculator(
            String text,
            boolean allowEmpty,
            boolean replaceEditorWithNormalized,
            boolean closeAfterSuccess,
            boolean isFromFileLoad) {
        String statePath = this.currentMode.getStateFilePath(this);
        try {
            ProgramSerializer.SaveResult normalized = ProgramSerializer.saveToStateFile(
                    this.currentMode.serializerMode, statePath, text, allowEmpty);
            int stepCount = normalized.stepCount;

            getSharedPreferences(SettingsActivity.PREFS_NAME, 0)
                    .edit()
                    .putBoolean(
                            SettingsActivity.getPendingProgramReloadPrefKey(this.currentMode),
                            true)
                    .commit();

            this.currentStepCount = stepCount;
            String newEditorText = replaceEditorWithNormalized ? normalized.content : text;
            this.lastAppliedText = newEditorText;
            if (this.programEditText != null
                    && !this.programEditText.getText().toString().equals(newEditorText)) {
                this.programEditText.setText(newEditorText);
                this.programEditText.setSelection(this.programEditText.getText().length());
            }
            updateSubtitleAndModifiedState();

            if (isFromFileLoad) {
                Toast.makeText(
                                this,
                                getString(R.string.Program_Loaded, stepCount),
                                Toast.LENGTH_SHORT)
                        .show();
            } else if (stepCount == 0) {
                Toast.makeText(this, R.string.Program_Cleared, Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(
                                this,
                                getString(R.string.Program_Applied, stepCount),
                                Toast.LENGTH_SHORT)
                        .show();
            }

            if (closeAfterSuccess) {
                finish();
            }
            return true;
        } catch (ProgramSerializer.ProgramLoadException e) {
            if (isFromFileLoad && this.programEditText != null) {
                // Place loaded text into editor so the user can inspect and fix the line error.
                this.programEditText.setText(text);
                this.programEditText.setSelection(0);
                updateModifiedUiState();
            }
            showProgramErrorDialog(getString(R.string.Program_Load_Failed), e.getMessage());
            return false;
        } catch (Exception e) {
            showProgramErrorDialog(getString(R.string.Program_Load_Failed), e.getMessage());
            return false;
        }
    }

    private void startSaveProgramFlow() {
        if (this.programEditText == null) {
            return;
        }
        String editorText = this.programEditText.getText().toString();
        int stepCount = ProgramSerializer.countInstructionLines(editorText);
        if (stepCount <= 0) {
            Toast.makeText(this, R.string.Program_Empty, Toast.LENGTH_SHORT).show();
            return;
        }

        this.pendingSaveContent =
                editorText.endsWith("\n") ? editorText : (editorText + "\n");
        this.pendingSaveStepCount = stepCount;

        try {
            String defaultFileName = "program_"
                    + this.currentMode.serializerMode.headerLabel.toLowerCase(Locale.US)
                    + ".txt";
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_TITLE, defaultFileName);
            startActivityForResult(intent, REQUEST_SAVE_PROGRAM);
        } catch (Exception unused) {
            this.pendingSaveContent = null;
            this.pendingSaveStepCount = 0;
            Toast.makeText(this, R.string.Program_Save_Failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void startLoadProgramFlow() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("text/*");
            intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/plain", "text/*"});
            startActivityForResult(intent, REQUEST_LOAD_PROGRAM);
        } catch (Exception unused) {
            Toast.makeText(this, R.string.Program_Load_Failed, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        if (requestCode == REQUEST_SAVE_PROGRAM) {
            if (this.pendingSaveContent == null) {
                return;
            }
            try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                if (os == null) {
                    throw new IOException("Unable to open output stream");
                }
                os.write(this.pendingSaveContent.getBytes(StandardCharsets.UTF_8));
                os.flush();
                Toast.makeText(
                                this,
                                getString(R.string.Program_Saved, this.pendingSaveStepCount),
                                Toast.LENGTH_SHORT)
                        .show();
            } catch (Exception unused) {
                Toast.makeText(this, R.string.Program_Save_Failed, Toast.LENGTH_SHORT).show();
            } finally {
                this.pendingSaveContent = null;
                this.pendingSaveStepCount = 0;
            }
        } else if (requestCode == REQUEST_LOAD_PROGRAM) {
            final String content;
            try {
                content = readTextFromUri(uri);
            } catch (Exception e) {
                showProgramErrorDialog(getString(R.string.Program_Load_Failed), e.getMessage());
                return;
            }
            ProgramSerializer.Mode fileMode = ProgramSerializer.parseHeaderMode(content);
            ProgramSerializer.Mode targetMode = this.currentMode.serializerMode;
            if (fileMode != null && fileMode != targetMode) {
                showModeMismatchConfirmDialog(
                        fileMode,
                        targetMode,
                        new Runnable() {
                            @Override
                            public void run() {
                                commitProgramToCalculator(content, false, false, false, true);
                            }
                        });
            } else {
                commitProgramToCalculator(content, false, false, false, true);
            }
        }
    }

    private String readTextFromUri(Uri uri) throws IOException {
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            if (is == null) {
                throw new IOException("Unable to open selected file.");
            }
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int total = 0;
            int read;
            while ((read = is.read(chunk)) != -1) {
                total += read;
                if (total > MAX_PROGRAM_FILE_BYTES) {
                    throw new IOException("Selected file is too large (max 256 KB).");
                }
                buffer.write(chunk, 0, read);
            }
            return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private void showClearProgramConfirmDialog() {
        dismissActiveDialog();
        this.activeDialog = new AlertDialog.Builder(this, R.style.SettingsDialogTheme)
                .setIcon((Drawable) null)
                .setTitle(R.string.Clear_Program)
                .setMessage(R.string.Clear_Program_Confirm)
                .setPositiveButton(R.string.Yes, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String emptyHeader =
                                "; Mode: " + currentMode.serializerMode.headerLabel + "\n";
                        commitProgramToCalculator(emptyHeader, true, true, false, false);
                    }
                })
                .setNegativeButton(R.string.No, (DialogInterface.OnClickListener) null)
                .create();
        this.activeDialog.show();
        SettingsActivity.tintDialogButtons(this, this.activeDialog);
    }

    private void showUnsavedChangesDialog() {
        dismissActiveDialog();
        this.activeDialog = new AlertDialog.Builder(this, R.style.SettingsDialogTheme)
                .setIcon((Drawable) null)
                .setTitle(R.string.Unsaved_Changes_Title)
                .setMessage(R.string.Unsaved_Changes_Message)
                .setPositiveButton(R.string.Apply, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        requestApplyEditorChanges(true);
                    }
                })
                .setNegativeButton(R.string.Discard, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        finish();
                    }
                })
                .setNeutralButton(R.string.Cancel, (DialogInterface.OnClickListener) null)
                .create();
        this.activeDialog.show();
        SettingsActivity.tintDialogButtons(this, this.activeDialog);
    }

    private void showModeMismatchConfirmDialog(
            ProgramSerializer.Mode fileMode,
            ProgramSerializer.Mode targetMode,
            final Runnable onConfirm) {
        dismissActiveDialog();
        String message = getString(
                R.string.Program_Mode_Mismatch_Message,
                formatModeDisplayName(fileMode),
                formatModeDisplayName(targetMode));
        this.activeDialog = new AlertDialog.Builder(this, R.style.SettingsDialogTheme)
                .setIcon((Drawable) null)
                .setTitle(R.string.Load_Program)
                .setMessage(message)
                .setPositiveButton(R.string.Yes, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        onConfirm.run();
                    }
                })
                .setNegativeButton(R.string.No, (DialogInterface.OnClickListener) null)
                .create();
        this.activeDialog.show();
        SettingsActivity.tintDialogButtons(this, this.activeDialog);
    }

    private void showProgramErrorDialog(String title, String detail) {
        dismissActiveDialog();
        String message = (detail == null || detail.trim().isEmpty()) ? title : detail;
        this.activeDialog = new AlertDialog.Builder(this, R.style.SettingsDialogTheme)
                .setIcon((Drawable) null)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(R.string.Close, (DialogInterface.OnClickListener) null)
                .create();
        this.activeDialog.show();
        SettingsActivity.tintDialogButtons(this, this.activeDialog);
    }

    private void showHelpDialog() {
        dismissActiveDialog();
        View helpView =
                LayoutInflater.from(this).inflate(R.layout.program_editor_help_dialog, null);
        bindHtmlText(helpView, R.id.helpFeaturesBody, R.string.Help_Body_Features);
        bindHtmlText(helpView, R.id.helpFormatBody, R.string.Help_Body_Format);
        bindHtmlText(helpView, R.id.helpKeycodesBody, R.string.Help_Body_Keycodes);
        bindHtmlText(helpView, R.id.helpStepLimitsText, R.string.Help_Step_Limits);

        this.activeDialog = new AlertDialog.Builder(this, R.style.SettingsDialogTheme)
                .setIcon((Drawable) null)
                .setTitle(R.string.Program_Editor_Help_Title)
                .setView(helpView)
                .setPositiveButton(R.string.Close, (DialogInterface.OnClickListener) null)
                .create();
        this.activeDialog.show();
        SettingsActivity.tintDialogButtons(this, this.activeDialog);
    }

    private void bindHtmlText(View root, int viewId, int stringResId) {
        TextView textView = (TextView) root.findViewById(viewId);
        if (textView != null) {
            String html = getString(stringResId).replace("\n", "<br/>");
            textView.setText(Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY));
        }
    }

    private void dismissActiveDialog() {
        if (this.activeDialog != null && this.activeDialog.isShowing()) {
            this.activeDialog.dismiss();
        }
        this.activeDialog = null;
    }

    private String formatModeDisplayName(ProgramSerializer.Mode mode) {
        CharSequence[] names = getResources().getTextArray(R.array.mode_array);
        if (mode == ProgramSerializer.Mode.CC_12CP && names.length > 1) {
            return names[1].toString();
        }
        if (mode == ProgramSerializer.Mode.CC_15C && names.length > 2) {
            return names[2].toString();
        }
        return names.length > 0 ? names[0].toString() : mode.headerLabel;
    }
}
