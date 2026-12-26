# Royal Launcher — Mobile & GitHub Actions Native Build Guide

পিসি বা Android Studio ছাড়াই শুধু মোবাইল ব্রাউজার ও **GitHub Actions** ব্যবহার করে **Royal Launcher** APK বিল্ড ও অটো-আপডেট করার সম্পূর্ণ ধাপ।

---

## ১. এখন Royal Launcher-এর ভেতরে কী কী সম্পূর্ণ রেডি আছে?
- **সম্পূর্ণ Mojang ডাউনলোডার:** অফিসিয়াল `version_manifest_v2.json`, `client.jar` (SHA-1 যাচাইসহ), **Asset Index** ও সাউন্ড/টেক্সচার/ল্যাঙ্গুয়েজ অবজেক্ট (`resources.download.minecraft.net`, ৬-ওয়ে প্যারালাল ডাউনলোড + স্পিড + ক্যান্সেল বাটন)।
- **মড লোডার সাপোর্ট:** `Vanilla`, `Fabric`, `Quilt`, `Forge` ও `NeoForge` প্রোফাইল ও লাইব্রেরি অন-ডিমান্ড ডাউনলোড (অপ্রয়োজনীয় Windows/macOS/Linux ফাইল বাদ দিয়ে স্টোরেজ হালকা রাখে)।
- **নেটিভ ব্রিজ কনট্রাক্ট:** অ্যাপের ভেতরে `NativeRuntimeBridge` প্রস্তুত আছে, যা `libjvm.so`, `libpojavexec.so`, `libglfw.so`, `libgl4es_114.so` ও `libopenal.so` চেক করে।
- **অটো-আপডেট সংযোগ:** `rafi3434290/Royal-Launcher-Updates` রেপোতে নতুন রিলিজ এলে ইন-অ্যাপ আপডেট চেকার সরাসরি শনাক্ত করে।

---

## ২. মোবাইল থেকে GitHub Actions দিয়ে APK বিল্ড করার নিয়ম (পিসি ছাড়াই)
1. AI Studio থেকে প্রজেক্টটি **GitHub**-এ পুশ করুন (অথবা ZIP এক্সপোর্ট করে GitHub রেপোতে আপলোড করুন)।
2. মোবাইল ব্রাউজারে আপনার GitHub রেপো খুলে **Actions** ট্যাবে যান।
3. বাম/উপরের তালিকা থেকে **`Build Royal Launcher APK (Native Ready)`** সিলেক্ট করুন।
4. **Run workflow** বাটনে চাপ দিন:
   - নতুন রিলিজ তৈরি করতে চাইলে **`create_release = true`** দিন।
   - বিল্ড শেষ হলে **Artifacts** থেকে সরাসরি `RoyalLauncher-arm64-debug.apk` ডাউনলোড করে ফোনে ইনস্টল করুন।

---

## ৩. আসল Minecraft Java গেম চালাতে নেটিভ ইঞ্জিন যুক্ত করা (`arm64-v8a`)
APK সাইজ ছোট রাখতে শুধু **`arm64-v8a`** (আধুনিক সব Android ফোন) ব্যবহার করুন। আসল গেম চালু করার জন্য নিচের ৩টি ওপেন-সোর্স কম্পোনেন্ট যুক্ত করতে হয়:
1. **Mobile OpenJDK (`jre8`, `jre17`, `jre21` — arm64):**
   - সোর্স: `https://github.com/PojavLauncherTeam/android-openjdk-build-multiarch/releases`
   - শুধু `arm64`/`aarch64` টারবল ব্যবহার করুন।
2. **Android JNI / Surface ও LWJGL3 ব্রিজ:**
   - `libpojavexec.so`, `libglfw.so` এবং `libopenal.so` ফাইলগুলো `app/src/main/jniLibs/arm64-v8a/` ফোল্ডারে রাখুন (অথবা GitHub Actions-এ NDK CMake সাবমডিউল হিসেবে কম্পাইল করুন)।
3. **OpenGL-to-GLES/Vulkan রেন্ডারার:**
   - `libgl4es_114.so` (কম র‍্যাম ও স্থিতিশীলতার জন্য) অথবা `libGLESv2_angle.so` / `MobileGlues` যুক্ত করুন।
4. **ব্রিজ কানেকশন:**
   - `NativeRuntimeBridge.kt`-এর `DefaultNativeRuntimeBridge`-এর জায়গায় JNI-বাউন্ড ব্রিজ যুক্ত করুন যাতে `launch(spec)` সরাসরি `JNI_CreateJavaVM` ও Android `Surface` চালু করে।

---

## ৪. APK সাইজ নিয়ন্ত্রণের টিপস
- শুধুমাত্র **`arm64-v8a`** টার্গেট করলে APK সাইজ প্রায় ৬০% ছোট থাকে।
- গেম অ্যাসেট, সাউন্ড, টেক্সচার ও Java লাইব্রেরি **APK-র ভেতর কখনোই ঢোকাবেন না**—Royal Launcher-এর নিজস্ব **Install Package** বাটন দিয়ে প্রথমবার অন-ডিমান্ড ডাউনলোড করুন।
- দরকার শেষ হলে **Clean** বাটন চাপলে পুরোনো ক্যাশ ও অ্যাসেট মুছে ফোনের জায়গা খালি হয়ে যাবে।
