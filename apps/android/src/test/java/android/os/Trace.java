package android.os;

/**
 * JVM-only bridge for Compose runtime tests. Android tracing has no JVM backend;
 * composition, snapshots, frame clocks, coroutine dispatch and chart data remain real.
 * This class is never packaged in the application or instrumentation APK.
 */
public final class Trace {
    private Trace() {}

    public static void beginSection(String sectionName) {}

    public static void endSection() {}
}
