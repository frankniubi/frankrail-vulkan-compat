package ai.frankrail.vulkancompat.mixin.voxelmap;

import ai.frankrail.vulkancompat.mixin.vulkanmod.GlFramebufferAccessor;
import com.mamiyaotaru.voxelmap.util.OpenGL;
import net.vulkanmod.gl.GlFramebuffer;
import net.vulkanmod.vulkan.VRenderSystem;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.FloatBuffer;

/**
 * Shims VoxelMap's unshimmed legacy GL11 calls ({@code glPushAttrib}, {@code glPopAttrib}, {@code glGetFloatv}),
 * returns the actual VulkanMod bound framebuffer ID for {@code glGetInteger(GL_FRAMEBUFFER_BINDING)},
 * and fixes VoxelMap's upstream {@code glBindRenderbuffer(GL_DRAW_FRAMEBUFFER, previousFboId)} bug.
 */
@Mixin(value = OpenGL.class, remap = false)
public abstract class VoxelMapOpenGLMixin {

	@Inject(method = "glPushAttrib", at = @At("HEAD"), cancellable = true)
	private static void frankrail$skipPushAttrib(int mask, CallbackInfo ci) {
		ci.cancel();
	}

	@Inject(method = "glPopAttrib", at = @At("HEAD"), cancellable = true)
	private static void frankrail$skipPopAttrib(CallbackInfo ci) {
		ci.cancel();
	}

	@Inject(method = "glGetFloatv", at = @At("HEAD"), cancellable = true)
	private static void frankrail$vkGetFloatv(int pname, FloatBuffer params, CallbackInfo ci) {
		if (params != null && params.remaining() >= 4) {
			final int pos = params.position();
			if (pname == GL11.GL_COLOR_CLEAR_VALUE && VRenderSystem.clearColor != null) {
				params.put(pos, VRenderSystem.clearColor.get(0));
				params.put(pos + 1, VRenderSystem.clearColor.get(1));
				params.put(pos + 2, VRenderSystem.clearColor.get(2));
				params.put(pos + 3, VRenderSystem.clearColor.get(3));
			} else {
				params.put(pos, 0.0f);
				params.put(pos + 1, 0.0f);
				params.put(pos + 2, 0.0f);
				params.put(pos + 3, 1.0f);
			}
		}
		ci.cancel();
	}

	@Inject(method = "glGetInteger", at = @At("HEAD"), cancellable = true)
	private static void frankrail$vkGetInteger(int pname, CallbackInfoReturnable<Integer> cir) {
		if (pname == GL30.GL_FRAMEBUFFER_BINDING || pname == GL30.GL_READ_FRAMEBUFFER_BINDING) {
			final GlFramebuffer bound = GlFramebuffer.getBoundFramebuffer();
			cir.setReturnValue(bound != null ? ((GlFramebufferAccessor) (Object) bound).frankrail$getId() : 0);
		}
	}

	@Inject(method = "glBindRenderbuffer", at = @At("HEAD"), cancellable = true)
	private static void frankrail$fixBindRenderbufferTypo(int target, int id, CallbackInfo ci) {
		if (target == GL30.GL_DRAW_FRAMEBUFFER || target == GL30.GL_FRAMEBUFFER || target == GL30.GL_READ_FRAMEBUFFER) {
			OpenGL.glBindFramebuffer(GL30.GL_FRAMEBUFFER, id);
			ci.cancel();
		}
	}
}
