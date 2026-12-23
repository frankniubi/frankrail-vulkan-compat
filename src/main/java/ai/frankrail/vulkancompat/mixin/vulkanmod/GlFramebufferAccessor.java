package ai.frankrail.vulkancompat.mixin.vulkanmod;

import net.vulkanmod.gl.GlFramebuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = GlFramebuffer.class, remap = false)
public interface GlFramebufferAccessor {

	@Accessor("id")
	int frankrail$getId();
}
