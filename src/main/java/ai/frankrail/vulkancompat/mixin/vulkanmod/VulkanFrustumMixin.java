package ai.frankrail.vulkancompat.mixin.vulkanmod;

import net.minecraft.client.render.Frustum;
import net.vulkanmod.interfaces.FrustumMixed;
import net.vulkanmod.render.chunk.frustum.VFrustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Bridges vanilla {@link Frustum#isVisible(double, double, double, double, double, double)} to
 * VulkanMod's populated {@link VFrustum}.
 * <p>
 * VulkanMod 0.5.2's {@code FrustumMixin} cancels vanilla {@code Frustum.init(Matrix4f, Matrix4f)}
 * and populates {@code VFrustum} instead, leaving vanilla's {@code FrustumIntersection} all-zeros
 * (which always returned {@code true}). Routing {@code isVisible(DDDDDD)} to {@code VFrustum.cubeInFrustum}
 * restores exact double-precision frustum culling for {@code frankrail-rust-bridge}
 * ({@code ClientRenderFrustum} -> particles, lifts, block entities) and all other mods calling {@link Frustum}.
 */
@Mixin(Frustum.class)
public abstract class VulkanFrustumMixin {

	@Inject(method = "isVisible(DDDDDD)Z", at = @At("HEAD"), cancellable = true)
	private void frankrail$useVulkanFrustum(
			double minX, double minY, double minZ,
			double maxX, double maxY, double maxZ,
			CallbackInfoReturnable<Boolean> cir
	) {
		if ((Object) this instanceof FrustumMixed mixed) {
			final VFrustum vf = mixed.customFrustum();
			if (vf != null) {
				cir.setReturnValue(((VFrustumInvoker) (Object) vf).frankrail$cubeInFrustum(
						minX, minY, minZ, maxX, maxY, maxZ));
			}
		}
	}
}
