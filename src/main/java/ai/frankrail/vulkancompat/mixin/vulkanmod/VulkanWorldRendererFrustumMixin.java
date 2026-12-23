package ai.frankrail.vulkancompat.mixin.vulkanmod;

import ai.frankrail.vulkancompat.RustBridgeFrustumSync;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Frustum;
import net.vulkanmod.render.chunk.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ensures {@code ai.frankrail.rustbridge.ClientRenderFrustum} always receives VulkanMod's live
 * per-frame {@link Frustum} and camera coordinates during {@link WorldRenderer#setupRenderer}.
 */
@Mixin(value = WorldRenderer.class, remap = false)
public abstract class VulkanWorldRendererFrustumMixin {

	@Inject(method = "setupRenderer", at = @At("TAIL"))
	private void frankrail$syncRustBridgeFrustum(
			Camera camera, Frustum frustum, boolean capturedFrustum, boolean spectator, CallbackInfo ci
	) {
		RustBridgeFrustumSync.sync(frustum, camera != null ? camera.getPos() : null);
	}
}
