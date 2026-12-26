package com.qcxr.session.mixin;

import net.minecraft.client.Minecraft;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.lwjgl.PointerBuffer;
import org.lwjgl.openxr.*;
import org.lwjgl.system.MemoryStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.vivecraft.client_vr.ClientDataHolderVR;
import org.vivecraft.client_vr.VRState;
import org.vivecraft.client_vr.provider.openxr.MCOpenXR;
import org.vivecraft.client_vr.settings.VRSettings;

/**
 * Two changes that Vivecraft for 26.x has in its source:
 * <p>
 * The runtime stops the session whenever the headset is taken off or the app is paused, and Vivecraft closes the game
 * or goes on without VR then. That isn't the end, so this waits for the session to get ready again, and only closes the
 * game when the session is exiting or lost.
 * <p>
 * Vivecraft puts the menu room at the stage's origin, the center of the boundary. With a stationary boundary the Quest
 * reports a point that can be meters away and turned around, so this moves the room to the player.
 */
@Mixin(value = MCOpenXR.class, remap = false)
public abstract class MCOpenXRMixin {
    @Shadow
    public XrSession session;

    @Shadow
    public XrSpace xrAppSpace;

    @Shadow
    public XrSpace xrViewSpace;

    @Shadow
    public long time;

    @Shadow
    @Final
    public XrEventDataBuffer eventDataBuffer;

    @Shadow
    private boolean isActive;

    // between xrEndSession and the next xrBeginSession, no frames are allowed then
    @Unique
    private boolean vivecraftSession$suspended;

    @Unique
    private XrSpace vivecraftSession$stageSpace;

    // if the app space has to be moved to the player in the menu room
    @Unique
    private boolean vivecraftSession$recenter = true;

    // the runtime changes its own spaces at this time, in nanoseconds
    @Unique
    private long vivecraftSession$recenterTime;

    @Unique
    private boolean vivecraftSession$recentered;

    @Shadow
    private void pollVREvents() {}

    @Shadow
    protected abstract void logError(int xrResult, String caller, String... args);

    @Inject(method = "sessionChanged", at = @At("HEAD"), cancellable = true)
    private void vivecraftSession$stop(XrEventDataSessionStateChanged event, CallbackInfo ci) {
        switch (event.state()) {
            case XR10.XR_SESSION_STATE_READY -> this.vivecraftSession$suspended = false;
            case XR10.XR_SESSION_STATE_STOPPING -> {
                this.isActive = false;
                this.vivecraftSession$suspended = true;
                logError(XR10.xrEndSession(this.session), "xrEndSession", "XR_SESSION_STATE_STOPPING");
                ci.cancel();
            }
            case XR10.XR_SESSION_STATE_EXITING, XR10.XR_SESSION_STATE_LOSS_PENDING -> {
                this.isActive = false;
                this.vivecraftSession$suspended = false;
                vivecraftSession$end();
                ci.cancel();
            }
            default -> {}
        }
    }

    /**
     * pauses the game until the runtime accepts frames again
     */
    @Inject(method = "handleEvents", at = @At("RETURN"))
    private void vivecraftSession$wait(CallbackInfo ci) {
        if (!this.vivecraftSession$suspended) return;

        VRSettings.LOGGER.info("Vivecraft: VR session suspended, waiting for it");
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            mc.pauseGame(false);
            // usually set at the end of a frame, the integrated server stops ticking with it
            ((MinecraftAccessor) mc).vivecraftSession$setPause(
                mc.getSingleplayerServer() != null && !mc.getSingleplayerServer().isPublished());
        }
        while (mc.isRunning() && this.vivecraftSession$suspended) {
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
            pollVREvents();
        }
        VRSettings.LOGGER.info("Vivecraft: VR session continues");
    }

    /**
     * the player recentered the view with the runtime
     */
    @Inject(method = "pollVREvents", at = @At(value = "INVOKE", target = "Lorg/lwjgl/openxr/XR10;xrPollEvent(Lorg/lwjgl/openxr/XrInstance;Lorg/lwjgl/openxr/XrEventDataBuffer;)I", shift = At.Shift.AFTER))
    private void vivecraftSession$onEvent(CallbackInfo ci) {
        if (this.eventDataBuffer.type() == XR10.XR_TYPE_EVENT_DATA_REFERENCE_SPACE_CHANGE_PENDING) {
            this.vivecraftSession$recenter = true;
            this.vivecraftSession$recenterTime =
                XrEventDataReferenceSpaceChangePending.create(this.eventDataBuffer.address()).changeTime();
        }
    }

    /**
     * moves the app space, so that the menu room is around the player. That's done when the menu room is entered, and
     * when the player recenters the view with the runtime.
     */
    @Inject(method = "updatePose", at = @At(value = "INVOKE", target = "Lorg/lwjgl/openxr/XrViewState;calloc(Lorg/lwjgl/system/MemoryStack;)Lorg/lwjgl/openxr/XrViewState;"))
    private void vivecraftSession$recenterMenuRoom(CallbackInfo ci) {
        if (Minecraft.getInstance().level != null) {
            // the room follows the player in a world
            this.vivecraftSession$recenter = true;
            this.vivecraftSession$recenterTime = 0;
            return;
        }
        if (!this.vivecraftSession$recenter || this.time < this.vivecraftSession$recenterTime) return;
        // seated mode has its own offset
        if (ClientDataHolderVR.getInstance().vrSettings.seated) return;

        try (MemoryStack stack = MemoryStack.stackPush()) {
            if (this.vivecraftSession$stageSpace == null) {
                XrPosef identity = XrPosef.calloc(stack);
                identity.orientation().w(1);
                this.vivecraftSession$stageSpace = vivecraftSession$createStageSpace(stack, identity);
                if (this.vivecraftSession$stageSpace == null) return;
            }

            XrSpaceLocation location = XrSpaceLocation.calloc(stack).type$Default();
            int error = XR10.xrLocateSpace(this.xrViewSpace, this.vivecraftSession$stageSpace, this.time, location);
            logError(error, "xrLocateSpace", "stage space");
            long tracked = XR10.XR_SPACE_LOCATION_POSITION_VALID_BIT | XR10.XR_SPACE_LOCATION_ORIENTATION_TRACKED_BIT;
            if (error < 0 || (location.locationFlags() & tracked) != tracked) return;

            XrVector3f position = location.pose().position$();
            XrQuaternionf orientation = location.pose().orientation();
            Vector3f forward = new Quaternionf(orientation.x(), orientation.y(), orientation.z(), orientation.w())
                .transform(new Vector3f(0, 0, -1));
            float yaw = (float) Math.atan2(-forward.x, -forward.z);

            XrPosef pose = XrPosef.calloc(stack);
            pose.orientation().set(0, (float) Math.sin(yaw * 0.5F), 0, (float) Math.cos(yaw * 0.5F));
            pose.position$().set(position.x(), 0, position.z());

            XrSpace space = vivecraftSession$createStageSpace(stack, pose);
            if (space == null) return;
            logError(XR10.xrDestroySpace(this.xrAppSpace), "xrDestroySpace", "xrAppSpace");
            this.xrAppSpace = space;
            this.vivecraftSession$recenter = false;
            this.vivecraftSession$recentered = true;
            VRSettings.LOGGER.info("Vivecraft: moved the menu room to the player");
        }
    }

    @Unique
    private XrSpace vivecraftSession$createStageSpace(MemoryStack stack, XrPosef pose) {
        XrReferenceSpaceCreateInfo createInfo = XrReferenceSpaceCreateInfo.calloc(stack).type$Default();
        createInfo.referenceSpaceType(XR10.XR_REFERENCE_SPACE_TYPE_STAGE);
        createInfo.poseInReferenceSpace(pose);

        PointerBuffer pointer = stack.callocPointer(1);
        int error = XR10.xrCreateReferenceSpace(this.session, createInfo, pointer);
        logError(error, "xrCreateReferenceSpace", "XR_REFERENCE_SPACE_TYPE_STAGE");
        return error < 0 ? null : new XrSpace(pointer.get(0), this.session);
    }

    /**
     * the boundary isn't around the origin anymore
     */
    @Inject(method = "getPlayAreaSize()Lorg/joml/Vector2f;", at = @At("HEAD"), cancellable = true)
    private void vivecraftSession$noPlayArea(CallbackInfoReturnable<Vector2f> cir) {
        if (this.vivecraftSession$recentered) cir.setReturnValue(null);
    }

    @Unique
    private void vivecraftSession$end() {
        VRSettings settings = ClientDataHolderVR.getInstance().vrSettings;
        if (settings.closeWithRuntime) {
            VRSettings.LOGGER.info("Vivecraft: OpenXR stopped, closing the game with it");
            Minecraft.getInstance().stop();
        } else {
            VRSettings.LOGGER.info("Vivecraft: OpenXR stopped, disabling VR");
            VRState.VR_ENABLED = false;
            settings.vrEnabled = false;
            settings.saveOptions();
        }
    }
}
