package ai.frankrail.vulkancompat.mtr;

import org.mtr.mapping.render.object.VertexBuffer;

import javax.annotation.Nullable;

/**
 * Duck interface mixed onto {@code org.mtr.mapping.render.object.VertexArray}
 * to expose the owning MTR {@link VertexBuffer} and buffer ownership flag.
 */
public interface VulkanVertexArrayAccess {

	@Nullable
	VertexBuffer frankrail$getMeshVertexBuffer();
}
