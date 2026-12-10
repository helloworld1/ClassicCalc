package org.liberty.android.classiccalc.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.Html;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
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
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean isIoInProgress = false;
    private boolean isInitialLoading = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.program_editor_layout);
        SettingsActivity.applySystemBarAppearance(this);
        SettingsActivity.applySystemBarInsets(findViewById(R.id.programEditorRootLayout), true);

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
        if (!this.isInitialLoading) {
            outState.putString(STATE_LAST_APPLIED_TEXT, this.lastAppliedText);
            outState.putInt(STATE_CURRENT_STEP_COUNT, this.currentStepCount);
        }
        if (this.pendingSaveContent != null) {
            outState.putString(STATE_PENDING_SAVE_CONTENT, this.pendingSaveContent);
            outState.putInt(STATE_PENDING_SAVE_STEP_COUNT, this.pendingSaveStepCount);
        }
    }

    @Override
    protected void onDestroy() {
        this.mainHandler.removeCallbacksAndMessages(null);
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
        if (this.programEditText == null || this.isInitialLoading) {
            return false;
        }
        return !this.programEditText.getText().toString().equals(this.lastAppliedText);
    }

    private void setIoInProgress(boolean inProgress) {
        this.isIoInProgress = inProgress;
        if (this.programEditText != null) {
            this.programEditText.setEnabled(!this.isInitialLoading);
        }
        updateModifiedUiState();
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
        boolean modified = !this.isIoInProgress && hasUnsavedChanges();
        if (this.applyButton != null) {
            this.applyButton.setEnabled(!this.isIoInProgress);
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
        final ProgramSerializer.Mode serializerMode = this.currentMode.serializerMode;
        final String statePath = this.currentMode.getStateFilePath(this);
        this.isInitialLoading = true;
        setIoInProgress(true);
        Application_12c.getStateIoExecutor().execute(new Runnable() {
            @Override
            public void run() {
                int stepCount = 0;
                String content;
                try {
                    ProgramSerializer.SaveResult result =
                            ProgramSerializer.exportFromStateFile(serializerMode, statePath);
                    stepCount = result.stepCount;
                    content = result.content;
                } catch (Exception unused) {
                    content = "; Mode: " + serializerMode.headerLabel + "\n";
                }
                final int finalStepCount = stepCount;
                final String finalContent = content;
                ProgramEditorActivity.this.mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        ProgramEditorActivity.this.isInitialLoading = false;
                        ProgramEditorActivity.this.currentStepCount = finalStepCount;
                        ProgramEditorActivity.this.lastAppliedText = finalContent;
                        if (ProgramEditorActivity.this.programEditText != null) {
                            ProgramEditorActivity.this.programEditText.setText(finalContent);
                            ProgramEditorActivity.this.programEditText.setSelection(
                                    ProgramEditorActivity.this.programEditText.getText().length());
                        }
                        setIoInProgress(false);
                        updateSubtitleAndModifiedState();
                    }
                });
            }
        });
    }

    private void showOverflowMenu(View anchor) {
        if (this.isIoInProgress) {
            return;
        }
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
        if (this.isIoInProgress || this.programEditText == null) {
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

    private void commitProgramToCalculator(
            final String text,
            final boolean allowEmpty,
            final boolean replaceEditorWithNormalized,
            final boolean closeAfterSuccess,
            final boolean isFromFileLoad) {
        if (this.isIoInProgress) {
            return;
        }
        final ProgramSerializer.Mode serializerMode = this.currentMode.serializerMode;
        final String statePath = this.currentMode.getStateFilePath(this);
        final CalculatorMode targetMode = this.currentMode;
        setIoInProgress(true);
        Application_12c.getStateIoExecutor().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final ProgramSerializer.SaveResult normalized =
                            ProgramSerializer.saveToStateFile(
                                    serializerMode, statePath, text, allowEmpty);
                    final int stepCount = normalized.stepCount;
                    getApplicationContext()
                            .getSharedPreferences(SettingsActivity.PREFS_NAME, 0)
                            .edit()
                            .putBoolean(
                                    SettingsActivity.getPendingProgramReloadPrefKey(targetMode),
                                    true)
                            .apply();
                    ProgramEditorActivity.this.mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            ProgramEditorActivity.this.currentStepCount = stepCount;
                            String newEditorText =
                                    replaceEditorWithNormalized ? normalized.content : text;
                            ProgramEditorActivity.this.lastAppliedText = newEditorText;
                            if (ProgramEditorActivity.this.programEditText != null
                                    && !ProgramEditorActivity.this.programEditText
                                            .getText()
                                            .toString()
                                            .equals(newEditorText)) {
                                ProgramEditorActivity.this.programEditText.setText(newEditorText);
                                ProgramEditorActivity.this.programEditText.setSelection(
                                        ProgramEditorActivity.this.programEditText
                                                .getText()
                                                .length());
                            }
                            setIoInProgress(false);
                            updateSubtitleAndModifiedState();

                            if (isFromFileLoad) {
                                Toast.makeText(
                                                ProgramEditorActivity.this,
                                                getString(R.string.Program_Loaded, stepCount),
                                                Toast.LENGTH_SHORT)
                                        .show();
                            } else if (stepCount == 0) {
                                Toast.makeText(
                                                ProgramEditorActivity.this,
                                                R.string.Program_Cleared,
                                                Toast.LENGTH_SHORT)
                                        .show();
                            } else {
                                Toast.makeText(
                                                ProgramEditorActivity.this,
                                                getString(R.string.Program_Applied, stepCount),
                                                Toast.LENGTH_SHORT)
                                        .show();
                            }

                            if (closeAfterSuccess) {
                                finish();
                            }
                        }
                    });
                } catch (final ProgramSerializer.ProgramLoadException e) {
                    ProgramEditorActivity.this.mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            if (isFromFileLoad
                                    && ProgramEditorActivity.this.programEditText != null) {
                                // Place loaded text into editor so the user can inspect and fix the line error.
                                ProgramEditorActivity.this.programEditText.setText(text);
                                ProgramEditorActivity.this.programEditText.setSelection(0);
                            }
                            setIoInProgress(false);
                            showProgramErrorDialog(
                                    getString(R.string.Program_Load_Failed), e.getMessage());
                        }
                    });
                } catch (final Exception e) {
                    ProgramEditorActivity.this.mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            setIoInProgress(false);
                            showProgramErrorDialog(
                                    getString(R.string.Program_Load_Failed), e.getMessage());
                        }
                    });
                }
            }
        });
    }

    private void startSaveProgramFlow() {
        if (this.isIoInProgress || this.programEditText == null) {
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
        if (this.isIoInProgress) {
            return;
        }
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
        final Uri uri = data.getData();
        if (requestCode == REQUEST_SAVE_PROGRAM) {
            if (this.pendingSaveContent == null || this.isIoInProgress) {
                return;
            }
            final String contentToSave = this.pendingSaveContent;
            final int stepCountToSave = this.pendingSaveStepCount;
            this.pendingSaveContent = null;
            this.pendingSaveStepCount = 0;
            final ContentResolver resolver = getApplicationContext().getContentResolver();
            setIoInProgress(true);
            Application_12c.getStateIoExecutor().execute(new Runnable() {
                @Override
                public void run() {
                    boolean savedOk = false;
                    try (OutputStream os = resolver.openOutputStream(uri)) {
                        if (os == null) {
                            throw new IOException("Unable to open output stream");
                        }
                        os.write(contentToSave.getBytes(StandardCharsets.UTF_8));
                        os.flush();
                        savedOk = true;
                    } catch (Exception unused) {
                    }
                    final boolean finalSavedOk = savedOk;
                    ProgramEditorActivity.this.mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            setIoInProgress(false);
                            if (finalSavedOk) {
                                Toast.makeText(
                                                ProgramEditorActivity.this,
                                                getString(R.string.Program_Saved, stepCountToSave),
                                                Toast.LENGTH_SHORT)
                                        .show();
                            } else {
                                Toast.makeText(
                                                ProgramEditorActivity.this,
                                                R.string.Program_Save_Failed,
                                                Toast.LENGTH_SHORT)
                                        .show();
                            }
                        }
                    });
                }
            });
        } else if (requestCode == REQUEST_LOAD_PROGRAM) {
            if (this.isIoInProgress) {
                return;
            }
            final ContentResolver resolver = getApplicationContext().getContentResolver();
            setIoInProgress(true);
            Application_12c.getStateIoExecutor().execute(new Runnable() {
                @Override
                public void run() {
                    String loadedContent = null;
                    String errorMsg = null;
                    try {
                        loadedContent = readTextFromUri(resolver, uri);
                    } catch (Exception e) {
                        errorMsg = e.getMessage();
                    }
                    final String finalContent = loadedContent;
                    final String finalErrorMsg = errorMsg;
                    ProgramEditorActivity.this.mainHandler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            setIoInProgress(false);
                            if (finalErrorMsg != null || finalContent == null) {
                                showProgramErrorDialog(
                                        getString(R.string.Program_Load_Failed), finalErrorMsg);
                                return;
                            }
                            ProgramSerializer.Mode fileMode =
                                    ProgramSerializer.parseHeaderMode(finalContent);
                            ProgramSerializer.Mode targetMode =
                                    ProgramEditorActivity.this.currentMode.serializerMode;
                            if (fileMode != null && fileMode != targetMode) {
                                showModeMismatchConfirmDialog(
                                        fileMode,
                                        targetMode,
                                        new Runnable() {
                                            @Override
                                            public void run() {
                                                commitProgramToCalculator(
                                                        finalContent, false, false, false, true);
                                            }
                                        });
                            } else {
                                commitProgramToCalculator(
                                        finalContent, false, false, false, true);
                            }
                        }
                    });
                }
            });
        }
    }

    private String readTextFromUri(ContentResolver resolver, Uri uri) throws IOException {
        try (InputStream is = resolver.openInputStream(uri)) {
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
        if (this.isIoInProgress) {
            return;
        }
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
        int idx = mode.ordinal();
        if (idx >= 0 && idx < names.length) {
            return names[idx].toString();
        }
        return mode.headerLabel;
    }
}
