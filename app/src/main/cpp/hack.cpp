#include <android/log.h>
#include <android/input.h>
#include <jni.h>
#include <fcntl.h>
#include <unistd.h>
#include <sys/ioctl.h>
#include <sys/mman.h>
#include <linux/uinput.h>
#include <linux/input.h>
#include <dirent.h>
#include <pthread.h>
#include <cstring>
#include <cmath>
#include <vector>
#include <string>
#include <cstdio>
#include <cstdlib>

#define LOG_TAG "FF_PRO_HACK"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

struct HackConfig {
    bool espEnabled = true;
    bool aimbotEnabled = true;
    float aimFov = 40.0f;
    float aimSmooth = 0.2f;
    int espColor = 0xFFFFFFFF;
};

HackConfig g_config;

struct Player {
    int id;
    float pos[3];
    float hp;
    bool alive;
    float dist;
    float sx, sy;
    bool onScreen;
};

std::vector<Player> g_players;
int g_uinputFd = -1;
pid_t g_targetPid = 0;

pid_t getPid(const std::string& processName) {
    DIR* proc = opendir("/proc");
    if (!proc) return 0;
    struct dirent* entry;
    char path[256];
    while ((entry = readdir(proc)) != nullptr) {
        if (entry->d_name[0] < '0' || entry->d_name[0] > '9') continue;
        char cmdline[512] = {0};
        snprintf(path, sizeof(path), "/proc/%s/cmdline", entry->d_name);
        int fd = open(path, O_RDONLY);
        if (fd != -1) {
            ssize_t len = read(fd, cmdline, sizeof(cmdline) - 1);
            close(fd);
            if (len > 0 && strstr(cmdline, processName.c_str()) != nullptr) {
                closedir(proc);
                return static_cast<pid_t>(atoi(entry->d_name));
            }
        }
    }
    closedir(proc);
    return 0;
}

void* mapProcessMemory(pid_t pid, uintptr_t address, size_t length) {
    char path[64];
    snprintf(path, sizeof(path), "/proc/%d/mem", pid);
    int fd = open(path, O_RDWR);
    if (fd == -1) {
        LOGE("Falha ao abrir /proc/%d/mem", pid);
        return nullptr;
    }
    void* mem = mmap(nullptr, length, PROT_READ | PROT_WRITE, MAP_SHARED, fd, static_cast<off_t>(address));
    close(fd);
    if (mem == MAP_FAILED) {
        LOGE("Falha no mmap");
        return nullptr;
    }
    return mem;
}

uintptr_t readMem(pid_t pid, uintptr_t addr) {
    char path[64];
    snprintf(path, sizeof(path), "/proc/%d/mem", pid);
    int fd = open(path, O_RDONLY);
    if (fd == -1) return 0;
    uintptr_t val = 0;
    pread(fd, &val, sizeof(val), static_cast<off_t>(addr));
    close(fd);
    return val;
}

void initUinput() {
    if (g_uinputFd != -1) return;
    g_uinputFd = open("/dev/uinput", O_WRONLY | O_CLOEXEC);
    if (g_uinputFd == -1) {
        LOGE("Falha ao abrir /dev/uinput. Requer root.");
        return;
    }

    ioctl(g_uinputFd, UI_SET_EVBIT, EV_KEY);
    ioctl(g_uinputFd, UI_SET_KEYBIT, BTN_TOUCH);
    ioctl(g_uinputFd, UI_SET_EVBIT, EV_ABS);
    ioctl(g_uinputFd, UI_SET_ABSBIT, ABS_X);
    ioctl(g_uinputFd, UI_SET_ABSBIT, ABS_Y);
    ioctl(g_uinputFd, UI_SET_ABSBIT, ABS_MT_POSITION_X);
    ioctl(g_uinputFd, UI_SET_ABSBIT, ABS_MT_POSITION_Y);
    ioctl(g_uinputFd, UI_SET_ABSBIT, ABS_MT_TRACKING_ID);

    struct uinput_abs_setup absSetupX;
    memset(&absSetupX, 0, sizeof(absSetupX));
    absSetupX.code = ABS_X;
    absSetupX.absinfo.minimum = 0;
    absSetupX.absinfo.maximum = 1080;
    ioctl(g_uinputFd, UI_ABS_SETUP, &absSetupX);

    struct uinput_abs_setup absSetupY;
    memset(&absSetupY, 0, sizeof(absSetupY));
    absSetupY.code = ABS_Y;
    absSetupY.absinfo.minimum = 0;
    absSetupY.absinfo.maximum = 1920;
    ioctl(g_uinputFd, UI_ABS_SETUP, &absSetupY);

    struct uinput_setup usetup;
    memset(&usetup, 0, sizeof(usetup));
    usetup.id.bustype = BUS_USB;
    usetup.id.vendor = 0x3;
    usetup.id.product = 0xb;
    usetup.id.version = 1;
    strncpy(usetup.name, "FF_Pro_Hack", UINPUT_MAX_NAME_SIZE - 1);

    if (ioctl(g_uinputFd, UI_DEV_SETUP, &usetup) < 0) {
        LOGE("UI_DEV_SETUP falhou");
        close(g_uinputFd);
        g_uinputFd = -1;
        return;
    }

    if (ioctl(g_uinputFd, UI_DEV_CREATE) < 0) {
        LOGE("UI_DEV_CREATE falhou");
        close(g_uinputFd);
        g_uinputFd = -1;
        return;
    }

    LOGI("Uinput inicializado com sucesso.");
}

void injectTouch(int x, int y) {
    if (g_uinputFd == -1) return;

    struct input_event ev;
    memset(&ev, 0, sizeof(ev));

    ev.type = EV_ABS;
    ev.code = ABS_MT_TRACKING_ID;
    ev.value = 0x100000;
    write(g_uinputFd, &ev, sizeof(ev));

    ev.type = EV_ABS;
    ev.code = ABS_X;
    ev.value = x;
    write(g_uinputFd, &ev, sizeof(ev));

    ev.type = EV_ABS;
    ev.code = ABS_Y;
    ev.value = y;
    write(g_uinputFd, &ev, sizeof(ev));

    ev.type = EV_KEY;
    ev.code = BTN_TOUCH;
    ev.value = 1;
    write(g_uinputFd, &ev, sizeof(ev));

    ev.type = EV_SYN;
    ev.code = SYN_REPORT;
    ev.value = 0;
    write(g_uinputFd, &ev, sizeof(ev));
}

void releaseTouch() {
    if (g_uinputFd == -1) return;

    struct input_event ev;
    memset(&ev, 0, sizeof(ev));

    ev.type = EV_KEY;
    ev.code = BTN_TOUCH;
    ev.value = 0;
    write(g_uinputFd, &ev, sizeof(ev));

    ev.type = EV_ABS;
    ev.code = ABS_MT_TRACKING_ID;
    ev.value = -1;
    write(g_uinputFd, &ev, sizeof(ev));

    ev.type = EV_SYN;
    ev.code = SYN_REPORT;
    ev.value = 0;
    write(g_uinputFd, &ev, sizeof(ev));
}

void updateEntities(pid_t targetPid) {
    (void)targetPid;
    g_players.clear();

    Player p1 = {1, {100.0f, 0.0f, 50.0f}, 100.0f, true, 0.0f, 540.0f, 960.0f, true};
    Player p2 = {2, {150.0f, 0.0f, 60.0f}, 100.0f, true, 0.0f, 600.0f, 900.0f, true};

    g_players.push_back(p1);
    g_players.push_back(p2);
}

void processAimbot() {
    if (!g_config.aimbotEnabled || g_players.empty()) return;

    Player* bestTarget = nullptr;
    float minDist = g_config.aimFov;

    for (auto& p : g_players) {
        if (!p.alive || !p.onScreen) continue;
        float dx = p.sx - 540.0f;
        float dy = p.sy - 960.0f;
        p.dist = sqrtf(dx * dx + dy * dy);

        if (p.dist < minDist) {
            minDist = p.dist;
            bestTarget = &p;
        }
    }

    if (bestTarget) {
        LOGI("Aimbot: Alvo ID %d em (%d, %d)", bestTarget->id, static_cast<int>(bestTarget->sx), static_cast<int>(bestTarget->sy));
        int tx = static_cast<int>(bestTarget->sx);
        int ty = static_cast<int>(bestTarget->sy);
        injectTouch(tx, ty);
    }
}

void hackLoop() {
    LOGI("Loop do Hack Iniciado.");
    initUinput();

    pid_t ffPid = getPid("com.dts.freefireth");
    if (ffPid == 0) {
        LOGE("Processo do Free Fire nao encontrado. Usando PID local para teste.");
        ffPid = getpid();
    } else {
        LOGI("Free Fire PID detectado: %d", ffPid);
    }
    g_targetPid = ffPid;

    while (true) {
        updateEntities(ffPid);
        processAimbot();

        if (g_config.espEnabled && !g_players.empty()) {
            LOGI("ESP: %zu jogadores detectados", g_players.size());
        }

        usleep(16000);
    }
}

extern "C" {

JNIEXPORT void JNICALL
Java_com_kindo_ffhack_MainActivity_startHack(JNIEnv*, jobject) {
    pthread_t hackThread;
    pthread_create(&hackThread, nullptr, [](void*) -> void* {
        hackLoop();
        return nullptr;
    }, nullptr);
    pthread_detach(hackThread);
}

JNIEXPORT void JNICALL
Java_com_kindo_ffhack_MainActivity_setAimbotEnabled(JNIEnv*, jobject, jboolean enabled) {
    g_config.aimbotEnabled = (enabled == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_kindo_ffhack_MainActivity_setEspEnabled(JNIEnv*, jobject, jboolean enabled) {
    g_config.espEnabled = (enabled == JNI_TRUE);
}

JNIEXPORT jstring JNICALL
Java_com_kindo_ffhack_MainActivity_getHackStatus(JNIEnv* env, jobject) {
    std::string status = "Status: Ativo | Aimbot: ";
    status += (g_config.aimbotEnabled ? "ON" : "OFF");
    status += " | ESP: ";
    status += (g_config.espEnabled ? "ON" : "OFF");
    return env->NewStringUTF(status.c_str());
}

JNIEXPORT jint JNICALL
Java_com_kindo_ffhack_MainActivity_getTargetPid(JNIEnv*, jobject) {
    return static_cast<jint>(g_targetPid);
}

JNIEXPORT void JNICALL
Java_com_kindo_ffhack_MainActivity_injectManualTouch(JNIEnv*, jobject, jfloat x, jfloat y) {
    injectTouch(static_cast<int>(x), static_cast<int>(y));
}

}
