package de.kurzwellenfreunde.app

import org.json.JSONObject

/**
 * JNI bridge to the native HFcast propagation engine.
 *
 * Prediction requests are passed through to HFcast's own JSON service API.
 * The caller must provide real transmitter/receiver coordinates, UTC date,
 * solar input and frequencies. Engine errors remain explicit JSON errors.
 */
internal object NativePropagationEngine {
    val isAvailable: Boolean by lazy {
        runCatching { System.loadLibrary("hfcast_android") }.isSuccess
    }

    fun engineVersion(): String? {
        if (!isAvailable) return null
        return runCatching { nativeEngineVersion() }.getOrNull()
    }

    /**
     * Executes one HFcast prediction. Returns null only when the native
     * library is unavailable or JNI itself fails; model/input errors are
     * returned as {"error":"..."}.
     */
    fun predict(request: JSONObject): JSONObject? {
        if (!isAvailable) return null
        return runCatching {
            JSONObject(nativePredict(request.toString()))
        }.getOrNull()
    }

    private external fun nativeEngineVersion(): String
    private external fun nativePredict(requestJson: String): String
}
