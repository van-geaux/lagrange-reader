# WorkManager resolves these merger classes by name and invokes their public
# no-argument constructors when it combines input for chained work requests.
-keep class androidx.work.OverwritingInputMerger {
    public <init>();
}
-keep class androidx.work.ArrayCreatingInputMerger {
    public <init>();
}
