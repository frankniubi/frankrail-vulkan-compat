package ai.frankrail.vulkancompat.mixin.slideshow;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.vulkanmod.gl.GlTexture;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.teacon.slides.texture.StaticTextureProvider;

import javax.annotation.Nullable;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/**
 * Redirects Slideshow Pro's {@code GL12C}/{@code GL30C} static image texture upload & mipmap calls
 * to VulkanMod's {@link GlTexture}.
 */
@Mixin(value = StaticTextureProvider.class, remap = false)
public abstract class StaticTextureProviderMixin {

	@WrapOperation(method = "<init>([BZ)V", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL12C;glGenTextures()I"))
	private int frankrail$genTextures(Operation<Integer> original) {
		return GlTexture.genTextureId();
	}

	@WrapOperation(method = "<init>([BZ)V", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL12C;glTexParameteri(III)V"))
	private void frankrail$texParamI(int target, int pname, int param, Operation<Void> original) {
		GlTexture.texParameteri(target, pname, param);
	}

	@WrapOperation(method = "<init>([BZ)V", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL12C;glTexParameterf(IIF)V"))
	private void frankrail$texParamF(int target, int pname, float param, Operation<Void> original) {
	}

	@WrapOperation(method = "<init>([BZ)V", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL12C;glPixelStorei(II)V"))
	private void frankrail$pixelStore(int pname, int param, Operation<Void> original) {
	}

	@WrapOperation(method = "<init>([BZ)V", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL12C;glTexImage2D(IIIIIIIILjava/nio/IntBuffer;)V"))
	private void frankrail$texImage2D(int target, int level, int internalformat, int width, int height, int border, int format, int type, @Nullable IntBuffer pixels, Operation<Void> original) {
		final ByteBuffer bb = pixels != null ? MemoryUtil.memByteBuffer(pixels) : null;
		GlTexture.texImage2D(target, level, internalformat, width, height, border, format, type, bb);
	}

	@WrapOperation(method = "<init>([BZ)V", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL12C;glTexSubImage2D(IIIIIIIIJ)V"))
	private void frankrail$texSubImage2D(int target, int level, int xoffset, int yoffset, int width, int height, int format, int type, long pixels, Operation<Void> original) {
		GlTexture.texSubImage2D(target, level, xoffset, yoffset, width, height, format, type, pixels);
	}

	@WrapOperation(method = "<init>([BZ)V", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL30C;glGenerateMipmap(I)V"))
	private void frankrail$generateMipmap(int target, Operation<Void> original) {
		GlTexture.generateMipmap(target);
	}
}
