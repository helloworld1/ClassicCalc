# Keep enum classes, constants, names, ordinals, and values() where depended on by:
# - EnumMap<CalculatorMode, VoyagerEngine> and SharedPreferences keys ("CalcSwap_" + mode.name())
# - UI string-array ordinal indexing (ProgramSerializer.Mode)
# - Persisted "VYGR" binary state serialization (AngleMode, Notation, Program15C.Kind, State16C.Base)
-keepclassmembers enum org.liberty.android.classiccalc.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keep enum org.liberty.android.classiccalc.ui.CalculatorMode { *; }
-keep enum org.liberty.android.classiccalc.engine.ProgramSerializer$Mode { *; }
-keep enum org.liberty.android.classiccalc.engine.voyager.VoyagerBcd$AngleMode { *; }
-keep enum org.liberty.android.classiccalc.engine.voyager.VoyagerDisplay$Notation { *; }
-keep enum org.liberty.android.classiccalc.engine.cc15c.Program15C$Kind { *; }
-keep enum org.liberty.android.classiccalc.engine.cc16c.State16C$Base { *; }

# Keep XML-inflated custom View constructor explicitly alongside AAPT2 generated rules.
-keepclassmembers class org.liberty.android.classiccalc.ui.LcdView {
    public <init>(android.content.Context, android.util.AttributeSet);
}

# Keep API 33+ helper class out-of-line so ART verification on API 24-32 stays clean.
-keep class org.liberty.android.classiccalc.ui.SettingsActivity$Api33LauncherIconHelper { *; }
