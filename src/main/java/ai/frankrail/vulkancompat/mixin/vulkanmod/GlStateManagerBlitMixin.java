package ai.frankrail.vulkancompat.mixin.vulkanmod;

import com.mojang.blaze3d.platform.GlStateManager;
import net.vulkanmod.gl.GlFramebuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Shims {@link GlStateManager#_glBlitFrameBuffer} (omitted in VulkanMod 0.5.2's {@code GlStateManagerM})
 * so VoxelMap's Fabulous-graphics WorldRenderer hook and other FBO blitters never hit raw GL30 without a context.
 */
@Mixin(value = GlStateManager.class, remap = false)
public abstract class GlStateManagerBlitMixin {

	@Inject(method = "_glBlitFrameBuffer", at = @At("HEAD"), cancellable = true)
	private static void frankrail$vkBlitFramebuffer(
			int srcX0, int srcY0, int srcX1, int srcY1,
			int dstX0, int dstY0, int dstX1, int dstY1,
			int mask, int filter, CallbackInfo ci
	) {
		if (GlFramebuffer.getBoundFramebuffer() != null) {
			GlFramebuffer.glBlitFramebuffer(srcX0, srcY0, srcX1, srcY1, dstX0, dstY0, dstX1, dstY1, mask, filter);
		}
		ci.cancel();
	}
}
