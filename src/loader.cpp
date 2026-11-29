#include <jni.h>
#include <android/log.h>
#include <cstdint>

// The lifecycle ABI is verified against both bundled preloaders:
// LeviLauncher 1.7.0, 1.6.1 and Pocket Cosmos 1.6.1-1.1.2.1: cc08b40a31471d3e2dedb267f5f17b28da2b0604
// Pocket Cosmos 1.6.0-1.1.2.1: 5d108da350ce3e7f13f51415f81e65344ecd5d14
// See src/pl/internal/NativeModLifecycle.cpp in each preloader source.
extern const unsigned char monet_dex[];
extern const unsigned int monet_dex_size;
static JavaVM* vm = nullptr;
static jclass ui = nullptr;
static jmethodID start_method = nullptr;
static jmethodID stop_method = nullptr;

struct EnvScope {
    JNIEnv* env = nullptr;
    bool attached = false;
    explicit EnvScope(JavaVM* jvm) {
        if (!jvm) return;
        jint status = jvm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6);
        if (status == JNI_EDETACHED) {
            if (jvm->AttachCurrentThread(&env, nullptr) == JNI_OK) attached = true;
            else env = nullptr;
        } else if (status != JNI_OK) env = nullptr;
    }
    ~EnvScope() { if (attached && vm) vm->DetachCurrentThread(); }
};
static bool failed(JNIEnv* env, const char* step) {
    if (!env->ExceptionCheck()) return false;
    __android_log_print(ANDROID_LOG_ERROR, "MonetMenu", "Java failure: %s", step);
    env->ExceptionDescribe();
    env->ExceptionClear();
    return true;
}
static bool load_ui(JNIEnv* e) {
    jclass manager = e->FindClass("org/levimc/launcher/core/mods/inbuilt/overlay/InbuiltOverlayManager");
    if (failed(e,"manager") || !manager) return false;
    jclass class_type = e->FindClass("java/lang/Class");
    if (failed(e,"Class") || !class_type) return false;
    jmethodID get_loader = e->GetMethodID(class_type,"getClassLoader","()Ljava/lang/ClassLoader;");
    if (failed(e,"getClassLoader") || !get_loader) return false;
    jobject parent = e->CallObjectMethod(manager,get_loader);
    if (failed(e,"parent loader") || !parent) return false;
    jclass loader_type = e->FindClass("dalvik/system/InMemoryDexClassLoader");
    if (failed(e,"DEX loader") || !loader_type) return false;
    jmethodID ctor = e->GetMethodID(loader_type,"<init>","(Ljava/nio/ByteBuffer;Ljava/lang/ClassLoader;)V");
    if (failed(e,"DEX constructor") || !ctor) return false;
    jobject buffer = e->NewDirectByteBuffer(const_cast<unsigned char*>(monet_dex),monet_dex_size);
    if (failed(e,"DEX buffer") || !buffer) return false;
    jobject loader = e->NewObject(loader_type,ctor,buffer,parent);
    if (failed(e,"DEX instance") || !loader) return false;
    jmethodID load_class = e->GetMethodID(loader_type,"loadClass","(Ljava/lang/String;)Ljava/lang/Class;");
    if (failed(e,"loadClass") || !load_class) return false;
    jstring name = e->NewStringUTF("alastor.monet.MonetMenu");
    if (failed(e,"class name") || !name) return false;
    jclass local_ui = static_cast<jclass>(e->CallObjectMethod(loader,load_class,name));
    if (failed(e,"UI class") || !local_ui) return false;
    jmethodID initialize = e->GetStaticMethodID(local_ui,"initialize","()Z");
    if (failed(e,"initialize method") || !initialize) return false;
    jboolean supported = e->CallStaticBooleanMethod(local_ui,initialize);
    if (failed(e,"menu compatibility") || !supported) return false;
    start_method = e->GetStaticMethodID(local_ui,"start","()V");
    if (failed(e,"start method") || !start_method) return false;
    stop_method = e->GetStaticMethodID(local_ui,"stop","()V");
    if (failed(e,"stop method") || !stop_method) return false;
    ui = static_cast<jclass>(e->NewGlobalRef(local_ui));
    return !failed(e,"UI global reference") && ui;
}
extern "C" __attribute__((visibility("default"))) bool PLMod_Load(JavaVM* jvm, const void*) {
    vm=jvm;
    EnvScope scope(vm);
    if(!scope.env)return false;
    if(ui)return true;
    if(scope.env->PushLocalFrame(32)!=JNI_OK){failed(scope.env,"local frame");return false;}
    bool ok=load_ui(scope.env);
    scope.env->PopLocalFrame(nullptr);
    __android_log_print(ok?ANDROID_LOG_INFO:ANDROID_LOG_ERROR,"MonetMenu",ok?"Monet Menu bridge loaded; launcher version checked on enable":"Skin not loaded; original UI untouched");
    return ok;
}
static bool call(jmethodID method) {
    EnvScope scope(vm);if(!scope.env||!ui||!method)return false;
    scope.env->CallStaticVoidMethod(ui,method);
    return !failed(scope.env,"lifecycle");
}
extern "C" __attribute__((visibility("default"))) bool PLMod_Enable(){return call(start_method);}
extern "C" __attribute__((visibility("default"))) bool PLMod_Disable(){return call(stop_method);}
extern "C" __attribute__((visibility("default"))) bool PLMod_Unload(){
    if(!ui)return true;
    bool ok=call(stop_method);
    EnvScope scope(vm);
    if(scope.env){scope.env->DeleteGlobalRef(ui);ui=nullptr;start_method=nullptr;stop_method=nullptr;}
    return ok;
}
