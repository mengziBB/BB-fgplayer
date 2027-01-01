//! bbfg_core: first batch of pure-logic modules exposed to Kotlin via JNI.
//! Every entry point catches Rust panics and returns a safe fallback value
//! so an error can never unwind across the JNI boundary.

mod format_sort;
mod mpv_cmd;
mod webdav_xml;

use jni::objects::{JClass, JObject, JString};
use jni::sys::{jdouble, jint, jobjectArray, jstring};
use jni::JNIEnv;
use std::panic::{catch_unwind, AssertUnwindSafe};

/// Sentinel returned by natural compare when the Kotlin side should use its
/// locale-aware Collator fallback (non-ASCII names such as Chinese).
pub const NATURAL_COMPARE_FALLBACK: i32 = i32::MIN;

fn guard<T>(default: T, f: impl FnOnce() -> T) -> T {
    catch_unwind(AssertUnwindSafe(f)).unwrap_or(default)
}

#[no_mangle]
pub extern "system" fn Java_com_bbfg_player_nativecore_RustCoreBridge_nativeParseMpvCommand<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    line: JString<'local>,
) -> jobjectArray {
    guard(std::ptr::null_mut(), || {
        let result = (|| -> Result<jobjectArray, jni::errors::Error> {
            let input: String = env.get_string(&line)?.into();
            let parts = mpv_cmd::parse(&input);
            let arr = env.new_object_array(
                parts.len() as jint,
                "java/lang/String",
                JObject::null(),
            )?;
            for (i, part) in parts.iter().enumerate() {
                let js = env.new_string(part)?;
                env.set_object_array_element(&arr, i as jint, js)?;
            }
            Ok(arr.into_raw())
        })();
        result.unwrap_or(std::ptr::null_mut())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_bbfg_player_nativecore_RustCoreBridge_nativeFormatTime<'local>(
    env: JNIEnv<'local>,
    _class: JClass<'local>,
    seconds: jdouble,
) -> jstring {
    guard(std::ptr::null_mut(), || {
        let value = format_sort::format_time(seconds);
        env.new_string(value)
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_bbfg_player_nativecore_RustCoreBridge_nativeNaturalCompare<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    a: JString<'local>,
    b: JString<'local>,
) -> jint {
    guard(NATURAL_COMPARE_FALLBACK, || {
        let sa: String = match env.get_string(&a) {
            Ok(s) => s.into(),
            Err(_) => return NATURAL_COMPARE_FALLBACK,
        };
        let sb: String = match env.get_string(&b) {
            Ok(s) => s.into(),
            Err(_) => return NATURAL_COMPARE_FALLBACK,
        };
        // Preserve Kotlin's locale-aware Collator (pinyin) ordering for non-ASCII names.
        if !sa.is_ascii() || !sb.is_ascii() {
            return NATURAL_COMPARE_FALLBACK;
        }
        format_sort::natural_compare(&sa, &sb)
    })
}

#[no_mangle]
pub extern "system" fn Java_com_bbfg_player_nativecore_RustCoreBridge_nativeNormalizePath<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    path: JString<'local>,
) -> jstring {
    guard(std::ptr::null_mut(), || {
        let input: String = match env.get_string(&path) {
            Ok(s) => s.into(),
            Err(_) => return std::ptr::null_mut(),
        };
        let value = format_sort::normalize_path(&input);
        env.new_string(value)
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_bbfg_player_nativecore_RustCoreBridge_nativeParentPath<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    path: JString<'local>,
) -> jstring {
    guard(std::ptr::null_mut(), || {
        let input: String = match env.get_string(&path) {
            Ok(s) => s.into(),
            Err(_) => return std::ptr::null_mut(),
        };
        let value = format_sort::parent_path(&input);
        env.new_string(value)
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_bbfg_player_nativecore_RustCoreBridge_nativeParseWebDavXml<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    xml: JString<'local>,
) -> jstring {
    guard(std::ptr::null_mut(), || {
        let input: String = match env.get_string(&xml) {
            Ok(s) => s.into(),
            Err(_) => return std::ptr::null_mut(),
        };
        let entries = match webdav_xml::parse_multistatus(&input) {
            Ok(v) => v,
            Err(_) => return std::ptr::null_mut(),
        };
        let json = match serde_json::to_string(&entries) {
            Ok(v) => v,
            Err(_) => return std::ptr::null_mut(),
        };
        env.new_string(json)
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut())
    })
}
