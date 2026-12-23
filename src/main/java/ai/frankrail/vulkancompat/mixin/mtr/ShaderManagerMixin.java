package ai.frankrail.vulkancompat.mixin.mtr;

import ai.frankrail.vulkancompat.mtr.MtrVulkanBackend;
import org.mtr.mapping.render.batch.MaterialProperties;
import org.mtr.mapping.render.shader.ShaderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Routes MTR {@link ShaderManager} lifecycle to {@link MtrVulkanBackend}'s native VulkanMod pipelines.
 */
@Mixin(value = ShaderManager.class, remap = false)
public abstract class ShaderManagerMixin {

	@Inject(method = "isReady", at = @At("HEAD"), cancellable = true)
	private void frankrail$vkIsReady(CallbackInfoReturnable<Boolean> cir) {
		cir.setReturnValue(MtrVulkanBackend.isReady());
	}

	@Inject(method = "reloadShaders", at = @At("HEAD"), cancellable = true)
	private void frankrail$vkReloadShaders(CallbackInfo ci) {
		MtrVulkanBackend.reloadPipelines();
		ci.cancel();
	}

	@Inject(method = "setupShaderBatchState", at = @At("HEAD"), cancellable = true)
	private void frankrail$vkSkipSetup(MaterialProperties materialProperties, CallbackInfo ci) {
		ci.cancel();
	}

	@Inject(method = "cleanupShaderBatchState", at = @At("HEAD"), cancellable = true)
	private void frankrail$vkSkipCleanup(CallbackInfo ci) {
		ci.cancel();
	}
}
