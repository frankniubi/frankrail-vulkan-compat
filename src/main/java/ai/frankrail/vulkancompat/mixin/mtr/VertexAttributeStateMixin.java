package ai.frankrail.vulkancompat.mixin.mtr;

import org.mtr.mapping.render.vertex.VertexAttributeState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Safety guard preventing stray direct {@code GL33.glVertexAttrib*} calls if any addon invokes
 * {@link VertexAttributeState#apply()} directly under VulkanMod.
 */
@Mixin(value = VertexAttributeState.class, remap = false)
public abstract class VertexAttributeStateMixin {

	@Inject(method = "apply", at = @At("HEAD"), cancellable = true)
	private void frankrail$skipGlVertexAttrib(CallbackInfo ci) {
		ci.cancel();
	}
}
