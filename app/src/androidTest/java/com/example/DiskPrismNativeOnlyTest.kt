package com.example

import android.os.Build
import android.system.Os
import android.system.OsConstants
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.core.engine.Blake3Hasher
import com.example.core.engine.NativeRustBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Native-only verification test for the Rust JNI BLAKE3 backend (`libdiskprism_core.so`).
 *
 * Per QA contract: this test FAILS explicitly if Kotlin fallback is running.
 * Execute on a verified 16 KB page-size emulator or device AFTER building
 * `libdiskprism_core.so` via `cargo-ndk` for arm64-v8a and x86_64.
 */
@RunWith(AndroidJUnit4::class)
class DiskPrismNativeOnlyTest {

  @Test
  fun native_rust_library_is_loaded_and_matches_kotlin_blake3_vectors() {
    val info = NativeRustBridge.backendInfo()
    val pageSize = Os.sysconf(OsConstants._SC_PAGESIZE)
    val abis = Build.SUPPORTED_ABIS.joinToString(",")

    assertTrue(
      "FAIL (expected native Rust): fallback active (${info.activeEngine}). ABIs=$abis pageSize=$pageSize. Note: ${info.rustBridgeNote}",
      info.rustJniLoaded
    )

    val emptyHex = Blake3Hasher().digestHex()
    assertEquals(
      "af1349b9f5f9a1a6a0404dea36dcc9499bcb25c9adc112b7cc9a93cae41f3262",
      emptyHex
    )

    val abc = Blake3Hasher().apply { update("abc".encodeToByteArray()) }.digestHex()
    assertEquals(
      "6437b3ac38465133ffb63b75273a8db548c558465d79db03fd359c6cd5bd9d85",
      abc
    )
  }
}
