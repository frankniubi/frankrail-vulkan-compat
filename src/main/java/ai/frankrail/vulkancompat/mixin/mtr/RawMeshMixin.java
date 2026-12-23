package ai.frankrail.vulkancompat.mixin.mtr;

import ai.frankrail.vulkancompat.mtr.MtrVulkanBackend;
import ai.frankrail.vulkancompat.mtr.VulkanMeshHolder;
import net.minecraft.client.render.OverlayTexture;
import org.mtr.mapping.holder.Vector3f;
import org.mtr.mapping.render.model.Face;
import org.mtr.mapping.render.model.Mesh;
import org.mtr.mapping.render.model.RawMesh;
import org.mtr.mapping.render.tool.OffHeapAllocator;
import org.mtr.mapping.render.vertex.Vertex;
import org.mtr.mapping.render.vertex.VertexAttributeMapping;
import org.mtr.mapping.render.vertex.VertexAttributeSource;
import org.mtr.mapping.render.vertex.VertexAttributeType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;
import java.util.List;

/**
 * Packs MTR {@link RawMesh} vertices into Minecraft's canonical 36-byte
 * {@code POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL} vertex layout and uploads directly
 * into VulkanMod GPU-resident {@code VertexBuffer} + {@code IndexBuffer}.
 * <p>
 * Preserves per-vertex lightmaps for {@code DefaultRailMeshCache} ({@code RAIL_MAPPING})
 * and per-vertex colors if supplied, while defaulting global attributes to white/DEFAULT_UV.
 */
@Mixin(value = RawMesh.class, remap = false)
public abstract class RawMeshMixin {

	@Shadow
	@Final
	public List<Vertex> vertices;

	@Shadow
	@Final
	public List<Face> faces;

	@Shadow
	public abstract void distinct();

	@Inject(
			method = "upload(Lorg/mtr/mapping/render/model/Mesh;Lorg/mtr/mapping/render/vertex/VertexAttributeMapping;)V",
			at = @At("HEAD"),
			cancellable = true
	)
	private void frankrail$vkUpload(Mesh mesh, VertexAttributeMapping mapping, CallbackInfo ci) {
		ci.cancel();

		if (vertices.isEmpty() || faces.isEmpty()) {
			mesh.indexBuffer.setFaceCount(0);
			return;
		}

		final int vertexCount = vertices.size();
		final int faceCount = faces.size();
		final boolean hasVertexColor = mapping.sources.get(VertexAttributeType.COLOR) == VertexAttributeSource.VERTEX_BUFFER;
		final boolean hasVertexLight = mapping.sources.get(VertexAttributeType.UV_LIGHTMAP) == VertexAttributeSource.VERTEX_BUFFER;
		final boolean hasVertexNormal = mapping.sources.get(VertexAttributeType.NORMAL) == VertexAttributeSource.VERTEX_BUFFER;

		final short defaultOverlayU = (short) (OverlayTexture.DEFAULT_UV & 0xFFFF);
		final short defaultOverlayV = (short) ((OverlayTexture.DEFAULT_UV >>> 16) & 0xFFFF);

		final int vertexBytes = vertexCount * MtrVulkanBackend.CANONICAL_VERTEX_STRIDE;
		final ByteBuffer vb = OffHeapAllocator.allocate(vertexBytes);
		try {
			for (int i = 0; i < vertexCount; i++) {
				final Vertex v = vertices.get(i);

				// 0..11: Position (3 x float)
				if (v.position != null) {
					vb.putFloat(v.position.getX());
					vb.putFloat(v.position.getY());
					vb.putFloat(v.position.getZ());
				} else {
					vb.putFloat(0f).putFloat(0f).putFloat(0f);
				}

				// 12..15: Color (4 x ubyte)
				if (hasVertexColor) {
					vb.putInt(v.color);
				} else {
					vb.putInt(0xFFFFFFFF);
				}

				// 16..23: UV0 (2 x float)
				vb.putFloat(v.u);
				vb.putFloat(v.v);

				// 24..27: UV1 overlay (2 x short)
				vb.putShort(defaultOverlayU);
				vb.putShort(defaultOverlayV);

				// 28..31: UV2 lightmap (2 x short, low16=block*16, high16=sky*16)
				if (hasVertexLight) {
					vb.putInt(v.light);
				} else {
					vb.putShort((short) 240);
					vb.putShort((short) 240);
				}

				// 32..35: Normal (3 x signed byte + 1 pad byte)
				if (hasVertexNormal && v.normal != null) {
					final Vector3f n = v.normal;
					final float nx = n.getX();
					final float ny = n.getY();
					final float nz = n.getZ();
					final float lenSq = nx * nx + ny * ny + nz * nz;
					if (lenSq > 1e-12f) {
						final float inv = (float) (127.0 / Math.sqrt(lenSq));
						vb.put((byte) Math.round(nx * inv));
						vb.put((byte) Math.round(ny * inv));
						vb.put((byte) Math.round(nz * inv));
					} else {
						vb.put((byte) 0).put((byte) 127).put((byte) 0);
					}
				} else {
					vb.put((byte) 0).put((byte) 127).put((byte) 0);
				}
				vb.put((byte) 0);
			}
			vb.flip();
			((VulkanMeshHolder) (Object) mesh.vertexBuffer).frankrail$uploadVkVertexBuffer(
					MtrVulkanBackend.CANONICAL_VERTEX_STRIDE, vertexCount, vb);
		} finally {
			OffHeapAllocator.free(vb);
		}

		// Pack triangle indices (use 16-bit SHORT when vertexCount <= 65535 for half index VRAM/bandwidth)
		final boolean useShort = vertexCount <= 65535;
		int triCount = 0;
		for (int i = 0; i < faceCount; i++) {
			final int[] fVerts = faces.get(i).vertices;
			if (fVerts.length >= 3) {
				triCount += (fVerts.length - 2);
			}
		}
		if (triCount <= 0) {
			mesh.indexBuffer.setFaceCount(0);
			return;
		}

		final int indexBytes = triCount * 3 * (useShort ? 2 : 4);
		final ByteBuffer ib = OffHeapAllocator.allocate(indexBytes);
		try {
			for (int i = 0; i < faceCount; i++) {
				final int[] fVerts = faces.get(i).vertices;
				if (fVerts.length == 3) {
					if (useShort) {
						ib.putShort((short) fVerts[0]).putShort((short) fVerts[1]).putShort((short) fVerts[2]);
					} else {
						ib.putInt(fVerts[0]).putInt(fVerts[1]).putInt(fVerts[2]);
					}
				} else if (fVerts.length > 3) {
					// Fan-triangulate any untriangulated polygon face safely
					for (int k = 1; k < fVerts.length - 1; k++) {
						if (useShort) {
							ib.putShort((short) fVerts[0]).putShort((short) fVerts[k]).putShort((short) fVerts[k + 1]);
						} else {
							ib.putInt(fVerts[0]).putInt(fVerts[k]).putInt(fVerts[k + 1]);
						}
					}
				}
			}
			ib.flip();
			((VulkanMeshHolder) (Object) mesh.indexBuffer).frankrail$uploadVkIndexBuffer(ib, useShort);
			mesh.indexBuffer.setFaceCount(triCount);
			MtrVulkanBackend.recordMeshUploaded();
		} finally {
			OffHeapAllocator.free(ib);
		}
	}
}
