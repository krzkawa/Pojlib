LOCAL_PATH := $(call my-dir)
HERE_PATH := $(LOCAL_PATH)

# include $(HERE_PATH)/crash_dump/libbase/Android.mk
# include $(HERE_PATH)/crash_dump/libbacktrace/Android.mk
# include $(HERE_PATH)/crash_dump/debuggerd/Android.mk

LOCAL_PATH := $(HERE_PATH)

include $(CLEAR_VARS)
LOCAL_MODULE := openxr_loader
LOCAL_SRC_FILES := libopenxr_loader.so
include $(PREBUILT_SHARED_LIBRARY)

# Linker namespace helpers that Amethyst's engine depends on
include $(CLEAR_VARS)
LOCAL_LDLIBS := -llog
LOCAL_MODULE := androidnsbypass
LOCAL_C_INCLUDES := $(LOCAL_PATH)/androidnsbypass/include
LOCAL_EXPORT_C_INCLUDES := $(LOCAL_PATH)/androidnsbypass/include
LOCAL_CPPFLAGS := -std=c++17
LOCAL_SRC_FILES := \
    androidnsbypass/jni.c \
    androidnsbypass/elf_soname_patcher.c \
    androidnsbypass/nsbypass.c \
    androidnsbypass/nsbypass_dlfcn.c \
    androidnsbypass/utils.c \
    androidnsbypass/android_linker_ns.cpp
include $(BUILD_SHARED_LIBRARY)

# Amethyst's engine. The amethyst directory is synced from upstream, see docs/AMETHYST.md
include $(CLEAR_VARS)
LOCAL_LDLIBS := -ldl -llog -landroid
LOCAL_MODULE := pojavexec
LOCAL_C_INCLUDES := $(LOCAL_PATH)/amethyst
LOCAL_EXPORT_C_INCLUDES := $(LOCAL_PATH)/amethyst
LOCAL_SHARED_LIBRARIES := androidnsbypass
LOCAL_SRC_FILES := \
    amethyst/bigcoreaffinity.c \
    amethyst/egl_bridge.c \
    amethyst/ctxbridges/loader_dlopen.c \
    amethyst/ctxbridges/gl_bridge.c \
    amethyst/ctxbridges/osm_bridge.c \
    amethyst/ctxbridges/egl_loader.c \
    amethyst/ctxbridges/osmesa_loader.c \
    amethyst/ctxbridges/swap_interval_no_egl.c \
    amethyst/environ/environ.c \
    amethyst/jvm_hooks/emui_iterator_fix_hook.c \
    amethyst/jvm_hooks/java_exec_hooks.c \
    amethyst/jvm_hooks/lwjgl_dlopen_hook.c \
    amethyst/input_bridge_v3.c \
    amethyst/jre_launcher.c \
    amethyst/utils.c \
    questcraft/xr_bridge.c \
    questcraft/launcher_bridge.c
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_LDLIBS := -llog -landroid -lGLESv3 -lvulkan -lEGL
LOCAL_CFLAGS := -DXR_USE_PLATFORM_ANDROID -DXR_USE_GRAPHICS_API_OPENGL_ES
LOCAL_SHARED_LIBRARIES := pojavexec openxr_loader
LOCAL_MODULE := vloader
LOCAL_SRC_FILES := questcraft/vloader.cpp
include $(BUILD_SHARED_LIBRARY)

# Vivecraft's newer OpenXR branches load the same functions under this name
include $(CLEAR_VARS)
LOCAL_LDLIBS := -llog -landroid -lGLESv3 -lvulkan -lEGL
LOCAL_CFLAGS := -DXR_USE_PLATFORM_ANDROID -DXR_USE_GRAPHICS_API_OPENGL_ES
LOCAL_SHARED_LIBRARIES := pojavexec openxr_loader
LOCAL_MODULE := qcxr
LOCAL_SRC_FILES := questcraft/vloader.cpp
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_SHARED_LIBRARIES := pojavexec
LOCAL_MODULE := questcraft_bridge
LOCAL_SRC_FILES := questcraft/jvm_bridge.c
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := istdio
LOCAL_SRC_FILES := \
    stdio_is.c
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := pojavexec_awt
LOCAL_SRC_FILES := \
    awt_bridge.c
include $(BUILD_SHARED_LIBRARY)

# Helper to get current thread
# include $(CLEAR_VARS)
# LOCAL_MODULE := thread64helper
# LOCAL_SRC_FILES := thread_helper.cpp
# include $(BUILD_SHARED_LIBRARY)

# fake lib for linker
include $(CLEAR_VARS)
LOCAL_MODULE := awt_headless
include $(BUILD_SHARED_LIBRARY)

# libawt_xawt without X11, used to get Caciocavallo working
LOCAL_PATH := $(HERE_PATH)/awt_xawt
include $(CLEAR_VARS)
LOCAL_MODULE := awt_xawt
# LOCAL_CFLAGS += -DHEADLESS
LOCAL_EXPORT_C_INCLUDES := $(LOCAL_PATH)
LOCAL_SHARED_LIBRARIES := awt_headless
LOCAL_SRC_FILES := xawt_fake.c
include $(BUILD_SHARED_LIBRARY)

# delete fake libs after linked
$(info $(shell (rm $(HERE_PATH)/../jniLibs/*/libawt_headless.so)))

