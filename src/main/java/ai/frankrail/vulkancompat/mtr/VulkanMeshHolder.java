package ai.frankrail.vulkancompat.mtr;

import net.vulkanmod.vulkan.memory.IndexBuffer;
import net.vulkanmod.vulkan.memory.VertexBuffer;

import javax.annotation.Nullable;
import java.nio.ByteBuffer;

/**
 * Duck interface mixed onto {@code org.mtr.mapping.render.object.VertexBuffer}
 * to hold VulkanMod GPU-resident vertex or index buffers.
 */
public interface VulkanMeshHolder {

	@Nullable
	VertexBuffer frankrail$getVkVertexBuffer();

	@Nullable
	IndexBuffer frankrail$getVkIndexBuffer();

	void frankrail$uploadVkVertexBuffer(int stride, int vertexCount, ByteBuffer data);

	void frankrail$uploadVkIndexBuffer(ByteBuffer data, boolean useShortIndices);

	void frankrail$closeVkBuffers();
}
