use std::panic::{catch_unwind, AssertUnwindSafe};

use jni::objects::{JByteArray, JClass, JString};
use jni::sys::jstring;
use jni::JNIEnv;

/// Computes a BLAKE3 hex digest for a byte slice (panic-contained pure Rust core).
pub fn blake3_hex(input: &[u8]) -> String {
    blake3::hash(input).to_hex().to_string()
}

/// Fixture JNI proof function for `com.example.core.engine.NativeRustBridge`.
/// Build with cargo-ndk and 16 KB page alignment:
/// `RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384" cargo ndk -t arm64-v8a -t x86_64 -o app/src/main/jniLibs build --release`
#[no_mangle]
pub extern "system" fn Java_com_example_core_engine_NativeRustBridge_nativeBlake3Hex(
    mut env: JNIEnv,
    _class: JClass,
    data: JByteArray,
) -> jstring {
    let result = catch_unwind(AssertUnwindSafe(|| -> Result<String, jni::errors::Error> {
        let bytes = env.convert_byte_array(&data)?;
        Ok(blake3_hex(&bytes))
    }));

    let hex = match result {
        Ok(Ok(s)) => s,
        _ => String::new(),
    };
    env.new_string(hex)
        .map(JString::into_raw)
        .unwrap_or(std::ptr::null_mut())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn blake3_empty_and_abc_vectors() {
        assert_eq!(
            blake3_hex(b""),
            "af1349b9f5f9a1a6a0404dea36dcc9499bcb25c9adc112b7cc9a93cae41f3262"
        );
        assert_eq!(
            blake3_hex(b"abc"),
            "6437b3ac38465133ffb63b75273a8db548c558465d79db03fd359c6cd5bd9d85"
        );
    }
}
