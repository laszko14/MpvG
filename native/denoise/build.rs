fn main() {
    // The FFmpeg filter closes the library with every filter it frees. The loaded models must outlive that.
    println!("cargo:rustc-cdylib-link-arg=-Wl,-z,nodelete");
    println!("cargo:rustc-cdylib-link-arg=-Wl,-z,max-page-size=16384");
}
