package ai.frankrail.vulkancompat.mixin.vulkanmod;

import net.vulkanmod.render.chunk.frustum.VFrustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Exposes {@link VFrustum}'s double-precision camera-relative {@code cubeInFrustum} check.
 */
@Mixin(value = VFrustum.class, remap = false)
public interface VFrustumInvoker {

	@Invoker("cubeInFrustum")
	boolean frankrail$cubeInFrustum(double minX, double minY, double minZ, double maxX, double maxY, double maxZ);
}
