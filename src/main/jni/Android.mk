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

# MojoLauncher's engine. The mojolauncher directory is synced from upstream, see docs/MOJOLAUNCHER.md

# Shares the OpenGL and Vulkan libraries between the parts of the engine
include $(CLEAR_VARS)
LOCAL_LDLIBS := -llog -ldl
LOCAL_MODULE := mojoexec
LOCAL_C_INCLUDES := $(LOCAL_PATH)/mojolauncher/mojoexec
LOCAL_EXPORT_C_INCLUDES := $(LOCAL_PATH)/mojolauncher/mojoexec/include
# MojoLauncher builds with a newer NDK, where bool needs no include
LOCAL_CFLAGS := -std=gnu2x -DUSE_ARM64_LOCATOR
LOCAL_LDFLAGS := -Wl,--version-script=$(LOCAL_PATH)/mojolauncher/mojoexec/version.script
LOCAL_SRC_FILES := \
    mojolauncher/mojoexec/vulkan_loader.c \
    mojolauncher/mojoexec/mojoexec.c \
    mojolauncher/mojoexec/utils.c \
    mojolauncher/mojoexec/affinity.c \
    mojolauncher/mojoexec/driver_helper/nsbypass.c \
    mojolauncher/mojoexec/driver_helper/fake_dlfcn.c \
    mojolauncher/mojoexec/driver_helper/func_locator.c \
    mojolauncher/mojoexec/driver_helper/arm64_func_locator.c
LOCAL_C_INCLUDES += $(LOCAL_PATH)/mojolauncher/mojoexec/include
include $(BUILD_SHARED_LIBRARY)

# GLFW with an Android backend
include $(CLEAR_VARS)
LOCAL_LDLIBS := -llog -landroid -ldl -lm
LOCAL_MODULE := glfw
LOCAL_C_INCLUDES := $(LOCAL_PATH)/mojolauncher/glfw/include $(LOCAL_PATH)/mojolauncher/glfw/src
LOCAL_CFLAGS := -std=gnu99 -fvisibility=hidden -D_GLFW_ANDROID -D_GLFW_BUILD_DLL -Wno-nullability-completeness
LOCAL_SHARED_LIBRARIES := mojoexec
LOCAL_SRC_FILES := $(addprefix mojolauncher/glfw/src/, \
    context.c init.c input.c monitor.c platform.c vulkan.c window.c egl_context.c osmesa_context.c \
    null_init.c null_monitor.c null_window.c null_joystick.c \
    posix_module.c posix_time.c posix_thread.c \
    android_init.c android_joystick.c android_monitor.c android_window.c android_window_hook.c android_input_queue.c)
include $(BUILD_SHARED_LIBRARY)

# Starts the game's JVM
include $(CLEAR_VARS)
LOCAL_LDLIBS := -llog -ldl
LOCAL_MODULE := mojort
LOCAL_CFLAGS := -std=gnu2x
LOCAL_C_INCLUDES := $(LOCAL_PATH)/mojolauncher/mojort
LOCAL_SHARED_LIBRARIES := mojoexec
LOCAL_SRC_FILES := $(addprefix mojolauncher/mojort/, \
    jvm_hooks/emui_iterator_fix_hook.c jvm_hooks/java_exec_hooks.c jvm_hooks/lwjgl_dlopen_hook.c \
    jre_launcher/jre_launcher.c jre_launcher/native_library_hook.c jre_launcher/elf_hinter.c jre_launcher/abort_wait.c \
    utils.c minibridge.c)
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_LDLIBS := -ldl
LOCAL_MODULE := questcraft
LOCAL_SRC_FILES := questcraft/launcher_state.c
include $(BUILD_SHARED_LIBRARY)

# The narrator loads its speech library and the voice under these names
include $(CLEAR_VARS)
LOCAL_MODULE := flite
LOCAL_CFLAGS := -fvisibility=hidden
LOCAL_SRC_FILES := questcraft/flite.c
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_MODULE := flite_cmu_us_kal16
LOCAL_CFLAGS := -fvisibility=hidden
LOCAL_SRC_FILES := questcraft/flite_voice.c
include $(BUILD_SHARED_LIBRARY)

include $(CLEAR_VARS)
LOCAL_LDLIBS := -llog -landroid -lGLESv3 -lvulkan -lEGL
LOCAL_CFLAGS := -DXR_USE_PLATFORM_ANDROID -DXR_USE_GRAPHICS_API_OPENGL_ES
LOCAL_SHARED_LIBRARIES := questcraft openxr_loader
LOCAL_MODULE := vloader
LOCAL_SRC_FILES := questcraft/vloader.cpp
include $(BUILD_SHARED_LIBRARY)

# Vivecraft's newer OpenXR branches load the same functions under this name
include $(CLEAR_VARS)
LOCAL_LDLIBS := -llog -landroid -lGLESv3 -lvulkan -lEGL
LOCAL_CFLAGS := -DXR_USE_PLATFORM_ANDROID -DXR_USE_GRAPHICS_API_OPENGL_ES
LOCAL_SHARED_LIBRARIES := questcraft openxr_loader
LOCAL_MODULE := qcxr
LOCAL_SRC_FILES := questcraft/vloader.cpp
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

