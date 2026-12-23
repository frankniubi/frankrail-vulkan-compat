package ai.frankrail.vulkancompat.mixin.mtr;

import ai.frankrail.vulkancompat.mtr.VulkanMeshHolder;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import net.vulkanmod.vulkan.memory.IndexBuffer;
import net.vulkanmod.vulkan.memory.MemoryTypes;
import org.mtr.mapping.render.object.VertexBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import javax.annotation.Nullable;
import java.nio.ByteBuffer;

/**
 * Replaces GL33 VBO/EBO handles in MTR {@link VertexBuffer} (and subclass {@code IndexBuffer})
 * with VulkanMod device-local VRAM {@code MemoryTypes.GPU_MEM} buffers.
 */
@Mixin(value = VertexBuffer.class, remap = false)
public abstract class VertexBufferMixin implements VulkanMeshHolder {

	@Unique
	@Nullable
	private net.vulkanmod.vulkan.memory.VertexBuffer frankrail$vkVbo;

	@Unique
	@Nullable
	private IndexBuffer frankrail$vkIbo;

	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL33;glGenBuffers()I"))
	private int frankrail$skipGenBuffers(Operation<Integer> original) {
		return 0;
	}

	@Inject(method = "bind", at = @At("HEAD"), cancellable = true)
	private void frankrail$skipBind(int target, CallbackInfo ci) {
		ci.cancel();
	}

	@Inject(method = "upload(Ljava/nio/ByteBuffer;I)V", at = @At("HEAD"), cancellable = true)
	private void frankrail$vkUploadFallback(ByteBuffer buffer, int usage, CallbackInfo ci) {
		if (buffer != null && buffer.capacity() > 0) {
			buffer.clear();
			if ((Object) this instanceof org.mtr.mapping.render.object.IndexBuffer) {
				frankrail$uploadVkIndexBuffer(buffer, false);
			} else {
				frankrail$uploadVkVertexBuffer(1, buffer.remaining(), buffer);
			}
		}
		ci.cancel();
	}

	@Inject(method = "upload(Ljava/nio/ByteBuffer;II)V", at = @At("HEAD"), cancellable = true)
	private void frankrail$vkUploadSizedFallback(ByteBuffer buffer, int size, int usage, CallbackInfo ci) {
		if (buffer != null && size > 0) {
			final ByteBuffer slice = buffer.duplicate();
			slice.position(0);
			slice.limit(Math.min(size, buffer.capacity()));
			if ((Object) this instanceof org.mtr.mapping.render.object.IndexBuffer) {
				frankrail$uploadVkIndexBuffer(slice, false);
			} else {
				frankrail$uploadVkVertexBuffer(1, size, slice);
			}
		}
		ci.cancel();
	}

	@Inject(method = "close", at = @At("HEAD"), cancellable = true)
	private void frankrail$vkClose(CallbackInfo ci) {
		if (RenderSystem.isOnRenderThread()) {
			frankrail$closeVkBuffers();
		} else {
			RenderSystem.recordRenderCall(this::frankrail$closeVkBuffers);
		}
		ci.cancel();
	}

	@Override
	@Nullable
	public net.vulkanmod.vulkan.memory.VertexBuffer frankrail$getVkVertexBuffer() {
		return frankrail$vkVbo;
	}

	@Override
	@Nullable
	public IndexBuffer frankrail$getVkIndexBuffer() {
		return frankrail$vkIbo;
	}

	@Override
	public void frankrail$uploadVkVertexBuffer(int stride, int vertexCount, ByteBuffer data) {
		final int byteSize = stride * vertexCount;
		if (byteSize <= 0 || data == null) {
			return;
		}
		if (frankrail$vkVbo != null) {
			frankrail$vkVbo.scheduleFree();
			frankrail$vkVbo = null;
		}
		frankrail$vkVbo = new net.vulkanmod.vulkan.memory.VertexBuffer(byteSize, MemoryTypes.GPU_MEM);
		frankrail$vkVbo.copyToVertexBuffer(stride, vertexCount, data);
	}

	@Override
	public void frankrail$uploadVkIndexBuffer(ByteBuffer data, boolean useShortIndices) {
		if (data == null || data.remaining() <= 0) {
			return;
		}
		if (frankrail$vkIbo != null) {
			frankrail$vkIbo.scheduleFree();
			frankrail$vkIbo = null;
		}
		final IndexBuffer.IndexType type = useShortIndices ? IndexBuffer.IndexType.SHORT : IndexBuffer.IndexType.INT;
		frankrail$vkIbo = new IndexBuffer(data.remaining(), MemoryTypes.GPU_MEM, type);
		frankrail$vkIbo.copyBuffer(data);
	}

	@Override
	public void frankrail$closeVkBuffers() {
		if (frankrail$vkVbo != null) {
			frankrail$vkVbo.scheduleFree();
			frankrail$vkVbo = null;
		}
		if (frankrail$vkIbo != null) {
			frankrail$vkIbo.scheduleFree();
			frankrail$vkIbo = null;
		}
	}
}
