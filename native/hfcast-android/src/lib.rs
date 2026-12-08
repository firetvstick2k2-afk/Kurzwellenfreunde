use jni::objects::{JObject, JString};
use jni::sys::jstring;
use jni::JNIEnv;

/// Returns the engine version after the native library has loaded.
#[no_mangle]
pub extern "system" fn Java_de_kurzwellenfreunde_app_NativePropagationEngine_nativeEngineVersion(
    env: JNIEnv,
    _this: JObject,
) -> jstring {
    let version = format!("HFcast {}", env!("CARGO_PKG_VERSION"));
    env.new_string(version)
        .map(|value| value.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

/// Runs a real HFcast prediction from a JSON request.
///
/// The request uses HFcast's documented service schema and must include
/// "itshfbc":"<embedded>" so the compiled-in coefficient set is selected.
/// Errors are returned as a JSON object; no synthetic reception values are
/// generated when the engine rejects an input.
#[no_mangle]
pub extern "system" fn Java_de_kurzwellenfreunde_app_NativePropagationEngine_nativePredict(
    mut env: JNIEnv,
    _this: JObject,
    request: JString,
) -> jstring {
    let input: String = match env.get_string(&request) {
        Ok(value) => value.into(),
        Err(error) => {
            let message = json_error(&format!("JNI request conversion failed: {error}"));
            return env.new_string(message)
                .map(|value| value.into_raw())
                .unwrap_or(std::ptr::null_mut());
        }
    };

    let output = hfcast::service::run(&input)
        .unwrap_or_else(|error| json_error(&error));

    env.new_string(output)
        .map(|value| value.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

fn json_error(message: &str) -> String {
    let escaped = message.chars().flat_map(|character| match character {
        '"' => "\\\"".chars().collect::<Vec<_>>(),
        '\\' => "\\\\".chars().collect(),
        '\n' => "\\n".chars().collect(),
        '\r' => "\\r".chars().collect(),
        '\t' => "\\t".chars().collect(),
        other if other.is_control() => format!("\\u{:04x}", other as u32).chars().collect(),
        other => vec![other],
    }).collect::<String>();
    format!("{{\"error\":\"{escaped}\"}}")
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

    #[test]
    fn malformed_prediction_request_returns_a_json_error() {
        let result = hfcast::service::run("{}").expect_err("missing fields must be rejected");
        // HFcast owns the validation wording; only require a useful error,
        // rather than coupling this bridge test to a specific field name.
        assert!(!result.trim().is_empty());
    }
}
