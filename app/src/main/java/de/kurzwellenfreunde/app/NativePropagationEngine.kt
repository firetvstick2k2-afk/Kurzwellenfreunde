package de.kurzwellenfreunde.app

/**
 * JNI loading point for the native HFcast engine.
 *
 * The current native build is an integration smoke test only. Do not use it
 * to display reception bars until coefficient data and prediction inputs
 * have passed dedicated validation tests.
 */
internal object NativePropagationEngine {
    val isAvailable: Boolean by lazy {
        runCatching { System.loadLibrary("hfcast_android") }.isSuccess
    }

    fun engineVersion(): String? {
        if (!isAvailable) return null
        return runCatching { nativeEngineVersion() }.getOrNull()
    }

    private external fun nativeEngineVersion(): String
}
