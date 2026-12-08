use jni::objects::JObject;
use jni::sys::jstring;
use jni::JNIEnv;

/// JNI smoke-test entry point. Prediction stays disabled until coefficient
/// data distribution has been reviewed and tested on a real Android device.
#[no_mangle]
pub extern "system" fn Java_de_kurzwellenfreunde_app_NativePropagationEngine_nativeEngineVersion(
    mut env: JNIEnv,
    _this: JObject,
) -> jstring {
    let version = format!("HFcast {}", env!("CARGO_PKG_VERSION"));
    env.new_string(version)
        .map(|value| value.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

/// Compile-time reference to the HFcast systems-prediction task.
#[no_mangle]
pub extern "C" fn kurzwellenfreunde_hfcast_systems_task() -> u32 {
    hfcast::api::Task::Systems.method()
}

#[cfg(test)]
mod tests {
    #[test]
    fn systems_prediction_is_voacap_method_30() {
        assert_eq!(super::kurzwellenfreunde_hfcast_systems_task(), 30);
    }
}
