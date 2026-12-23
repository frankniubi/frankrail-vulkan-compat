package ai.frankrail.vulkancompat.mixin.mtr;

import ai.frankrail.vulkancompat.mtr.MtrVulkanBackend;
import org.mtr.mapping.render.tool.GlStateTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces GL33 queries in MTR {@link GlStateTracker} with VulkanMod {@code VRenderSystem} state tracking.
 * Preserves public {@code capture()}/{@code restore()}/{@code assertProtected()} signatures for JCM compatibility.
 */
@Mixin(value = GlStateTracker.class, remap = false)
public abstract class GlStateTrackerMixin {

	@Shadow
	private static boolean supportVertexAttributeDivisor;

	@Shadow
	private static boolean isGl4ES;

	@Shadow
	private static boolean isStateProtected;

	@Inject(method = "capture", at = @At("HEAD"), cancellable = true)
	private static void frankrail$vkCapture(CallbackInfo ci) {
		supportVertexAttributeDivisor = false;
		isGl4ES = false;
		if (!isStateProtected) {
			MtrVulkanBackend.captureState();
			isStateProtected = true;
		}
		ci.cancel();
	}

	@Inject(method = "restore", at = @At("HEAD"), cancellable = true)
	private static void frankrail$vkRestore(CallbackInfo ci) {
		if (isStateProtected) {
			MtrVulkanBackend.restoreState();
			isStateProtected = false;
		}
		ci.cancel();
	}
}
