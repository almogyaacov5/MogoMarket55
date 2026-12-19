# MogoMarket - project specific ProGuard / R8 rules

# Keep useful stack trace info for Play Console crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep annotations/signatures used by reflection libraries
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes InnerClasses
-keepattributes EnclosingMethod

# Firebase ClassMapper constructs models and accesses their public fields by name.
-keepclassmembers class com.mogomarket.app.StockData {
    public <init>();
    public <fields>;
}
-keepclassmembers class com.mogomarket.app.StockWatchData {
    public <init>();
    public <fields>;
}
-keepclassmembers class com.mogomarket.app.AnalysisData {
    public <init>();
    public <fields>;
}
-keepclassmembers class com.mogomarket.app.DailyTradeEvent {
    public <init>();
    public <fields>;
}

# Navigation XML resolves fragment classes by name and instantiates them reflectively.
# Only our own fragments: a rule for every Fragment kept unused library dialogs (such as the
# Material date picker, which calls deprecated bar color APIs) and hurt R8 optimization.
-keep,allowoptimization class com.mogomarket.app.** extends androidx.fragment.app.Fragment {
    public <init>();
}
-keep,allowoptimization class androidx.navigation.fragment.NavHostFragment {
    public <init>();
}

# Simulator (paper trading) Firebase models - read/written via getValue/setValue reflection
-keepclassmembers class com.mogomarket.app.PaperPosition {
    public <init>();
    public <fields>;
}
-keepclassmembers class com.mogomarket.app.PaperTradeRecord {
    public <init>();
    public <fields>;
}

# MPAndroidChart animates the chart with ObjectAnimator.ofFloat(animator, "phaseX" / "phaseY"),
# which finds setPhaseX/setPhaseY by NAME at run time. Nothing in the code calls them directly, so
# without this rule the release build removes them and the chart animation silently never runs
# (it works in a debug build, which is not shrunk).
-keepclassmembers class com.github.mikephil.charting.animation.ChartAnimator {
    public float getPhaseX();
    public void setPhaseX(float);
    public float getPhaseY();
    public void setPhaseY(float);
}
