# WorkManager resolves these merger classes by name and invokes their public
# no-argument constructors when it combines input for chained work requests.
-keep class androidx.work.OverwritingInputMerger {
    public <init>();
}
-keep class androidx.work.ArrayCreatingInputMerger {
    public <init>();
}

# Commons Compress includes an optional Zstandard codec that is not shipped by this app.
-dontwarn com.github.luben.zstd.ZstdInputStream

# These PDFium-backed viewer members are accessed by name for link hit-testing, and to stop a
# running snap before an instant page turn.
-keepclassmembers class com.github.barteksc.pdfviewer.PDFView {
    private com.shockwave.pdfium.PdfiumCore pdfiumCore;
    boolean swipeVertical;
    com.github.barteksc.pdfviewer.PdfFile pdfFile;
    private com.github.barteksc.pdfviewer.AnimationManager animationManager;
}
-keepclassmembers class com.github.barteksc.pdfviewer.AnimationManager {
    public void stopAll();
}
-keepclassmembers class com.github.barteksc.pdfviewer.PdfFile {
    private com.shockwave.pdfium.PdfDocument pdfDocument;
    public float getPageOffset(int, float);
}

# Read aloud takes this lock by name around its own PDFium text calls: PDFium is not thread-safe
# and this is the lock the wrapper serialises every other call on.
-keepclassmembers class com.shockwave.pdfium.PdfiumCore {
    private static final java.lang.Object lock;
}

# AndroidX FragmentManager restores this Readium fragment by its fully qualified
# class name. Preserve it and its constructor for PDF reader recreation.
-keep class org.readium.r2.navigator.pdf.PdfNavigatorFragment { *; }
