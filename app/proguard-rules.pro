# WorkManager resolves these merger classes by name and invokes their public
# no-argument constructors when it combines input for chained work requests.
-keep class androidx.work.OverwritingInputMerger {
    public <init>();
}
-keep class androidx.work.ArrayCreatingInputMerger {
    public <init>();
}

# These PDFium-backed viewer members are accessed by name for link hit-testing.
-keepclassmembers class com.github.barteksc.pdfviewer.PDFView {
    private com.shockwave.pdfium.PdfiumCore pdfiumCore;
    boolean swipeVertical;
    com.github.barteksc.pdfviewer.PdfFile pdfFile;
}
-keepclassmembers class com.github.barteksc.pdfviewer.PdfFile {
    private com.shockwave.pdfium.PdfDocument pdfDocument;
    public float getPageOffset(int, float);
}

# AndroidX FragmentManager restores this Readium fragment by its fully qualified
# class name. Preserve it and its constructor for PDF reader recreation.
-keep class org.readium.r2.navigator.pdf.PdfNavigatorFragment { *; }
