package ai.frankrail.vulkancompat.mixin.mtr;

import ai.frankrail.vulkancompat.mtr.MtrVulkanBackend;
import org.mtr.mapping.render.batch.BatchManager;
import org.mtr.mapping.render.batch.MaterialProperties;
import org.mtr.mapping.render.shader.ShaderManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Map;

/**
 * Intercepts {@link BatchManager#drawAll(ShaderManager, boolean)} to dispatch all queued MTR
 * optimized draw calls natively via VulkanMod's {@code Renderer} and {@code Drawer}.
 */
@Mixin(value = BatchManager.class, remap = false)
public abstract class BatchManagerMixin {

	@Shadow
	@Final
	private Map<MaterialProperties, List<?>> opaqueBatches;

	@Shadow
	@Final
	private Map<MaterialProperties, List<?>> cutoutBatches;

	@Shadow
	@Final
	private Map<MaterialProperties, List<?>> translucentBatches;

	@Inject(method = "drawAll", at = @At("HEAD"), cancellable = true)
	private void frankrail$vkDrawAll(ShaderManager shaderManager, boolean renderTranslucent, CallbackInfo ci) {
		MtrVulkanBackend.drawAll(opaqueBatches, cutoutBatches, translucentBatches, renderTranslucent);
		ci.cancel();
	}
}
