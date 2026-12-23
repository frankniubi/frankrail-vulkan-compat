package ai.frankrail.vulkancompat.mtr;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexFormats;
import net.vulkanmod.vulkan.Renderer;
import net.vulkanmod.vulkan.VRenderSystem;
import net.vulkanmod.vulkan.device.Device;
import net.vulkanmod.vulkan.device.DeviceManager;
import net.vulkanmod.vulkan.memory.IndexBuffer;
import net.vulkanmod.vulkan.memory.VertexBuffer;
import net.vulkanmod.vulkan.shader.GraphicsPipeline;
import net.vulkanmod.vulkan.shader.Pipeline;
import net.vulkanmod.vulkan.shader.SPIRVUtils;
import net.vulkanmod.vulkan.texture.VTextureSelector;
import net.vulkanmod.vulkan.texture.VulkanImage;
import net.vulkanmod.vulkan.util.MappedBuffer;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.mapper.OptimizedModel;
import org.mtr.mapping.render.batch.MaterialProperties;
import org.mtr.mapping.render.object.VertexArray;
import org.mtr.mapping.render.vertex.VertexAttributeSource;
import org.mtr.mapping.render.vertex.VertexAttributeState;
import org.mtr.mapping.render.vertex.VertexAttributeType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Native VulkanMod 0.5.2 rendering backend for MTR's {@code OptimizedRenderer}
 * ({@code DefaultRailMeshCache} + 3D {@code OptimizedModel} vehicles/OBJ/JCM EyeCandy).
 */
public final class MtrVulkanBackend {

	private static final Logger LOGGER = LoggerFactory.getLogger("frankrail-vulkan-compat");

	public static final int CANONICAL_VERTEX_STRIDE = 36; // VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL

	private static final MappedBuffer LIGHT_PARAMS_BUF = new MappedBuffer(16); // vec4 MtrLightParams
	private static final Matrix4f SCRATCH_MV = new Matrix4f();
	private static final Matrix4f BASE_MV = new Matrix4f();
	private static final Matrix4f BASE_PROJ = new Matrix4f();
	private static final float[] BASE_COLOR = new float[4];
	private static final long P_VB_BUFFERS = MemoryUtil.memAddress(MemoryUtil.memAllocLong(1));
	private static final long P_VB_OFFSETS = MemoryUtil.memAddress(MemoryUtil.memAllocLong(1));

	private static final AtomicLong UPLOADED_MESH_COUNT = new AtomicLong();
	private static final AtomicLong DRAW_CALL_COUNT = new AtomicLong();
	private static final AtomicLong DRAW_ALL_NANOS = new AtomicLong();
	private static final AtomicLong DRAW_ALL_FRAMES = new AtomicLong();
	private static final boolean PROFILE_ENABLED = Boolean.getBoolean("frankrail.vk.profile");
	private static long lastProfileLogNanos = 0L;

	private static GraphicsPipeline entityCutoutPipeline;
	private static GraphicsPipeline entityTranslucentPipeline;
	private static GraphicsPipeline beaconCutoutPipeline;
	private static GraphicsPipeline beaconTranslucentPipeline;
	private static boolean initialized;

	// Saved VRenderSystem / RenderSystem state for GlStateTracker
	private static boolean savedDepthTest;
	private static boolean savedDepthMask;
	private static int savedDepthFunc;
	private static boolean savedCull;
	private static boolean savedBlend;
	private static final VulkanImage[] savedTextures = new VulkanImage[8];

	private MtrVulkanBackend() {
	}

	public static void recordMeshUploaded() {
		UPLOADED_MESH_COUNT.incrementAndGet();
	}

	public static long getUploadedMeshCount() {
		return UPLOADED_MESH_COUNT.get();
	}

	public static long getDrawCallCount() {
		return DRAW_CALL_COUNT.get();
	}

	public static boolean isReady() {
		if (!initialized) {
			reloadPipelines();
		}
		return initialized && entityCutoutPipeline != null;
	}

	public static void reloadPipelines() {
		if (!RenderSystem.isOnRenderThread()) {
			return;
		}
		cleanupPipelines();
		try {
			final String entityVsh = loadResource("/assets/frankrail-vulkan-compat/shaders/mtr_entity.vsh");
			final String entityFsh = loadResource("/assets/frankrail-vulkan-compat/shaders/mtr_entity.fsh");
			final String beaconVsh = loadResource("/assets/frankrail-vulkan-compat/shaders/mtr_beacon.vsh");
			final String beaconFsh = loadResource("/assets/frankrail-vulkan-compat/shaders/mtr_beacon.fsh");
			final String beaconCutoutFsh = beaconFsh.replace("#version 450", "#version 450\n#define CUTOUT_DISCARD 1");

			entityCutoutPipeline = buildEntityPipeline("mtr_vk_entity_cutout", entityVsh, entityFsh);
			entityTranslucentPipeline = buildEntityPipeline("mtr_vk_entity_translucent", entityVsh, entityFsh);
			beaconCutoutPipeline = buildBeaconPipeline("mtr_vk_beacon_cutout", beaconVsh, beaconCutoutFsh);
			beaconTranslucentPipeline = buildBeaconPipeline("mtr_vk_beacon_translucent", beaconVsh, beaconFsh);

			initialized = true;
			final Device dev = DeviceManager.device;
			if (dev != null) {
				LOGGER.info("[frankrail-vulkan-compat] Compiled 4 native VulkanMod MTR OptimizedRenderer pipelines on GPU='{}' (Vulkan {}, driver {}).",
						dev.deviceName, dev.vkVersion, dev.driverVersion);
			} else {
				LOGGER.info("[frankrail-vulkan-compat] Compiled 4 native VulkanMod MTR OptimizedRenderer pipelines.");
			}
		} catch (Throwable t) {
			initialized = false;
			LOGGER.error("[frankrail-vulkan-compat] Failed to build MTR Vulkan pipelines", t);
		}
	}

	private static void cleanupPipelines() {
		if (entityCutoutPipeline != null) {
			entityCutoutPipeline.scheduleCleanUp();
			entityCutoutPipeline = null;
		}
		if (entityTranslucentPipeline != null) {
			entityTranslucentPipeline.scheduleCleanUp();
			entityTranslucentPipeline = null;
		}
		if (beaconCutoutPipeline != null) {
			beaconCutoutPipeline.scheduleCleanUp();
			beaconCutoutPipeline = null;
		}
		if (beaconTranslucentPipeline != null) {
			beaconTranslucentPipeline.scheduleCleanUp();
			beaconTranslucentPipeline = null;
		}
		initialized = false;
	}

	private static GraphicsPipeline buildEntityPipeline(String name, String vshSrc, String fshSrc) {
		final Pipeline.Builder builder = new Pipeline.Builder(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, name);
		builder.setUniformSupplierGetter(info -> {
			if ("MtrLightParams".equals(info.name)) {
				return () -> LIGHT_PARAMS_BUF;
			}
			if ("ModelViewMat".equals(info.name)) {
				return VRenderSystem::getModelViewMatrix;
			}
			return null;
		});

		final JsonObject config = new JsonObject();
		final JsonArray ubos = new JsonArray();

		final JsonObject ubo0 = new JsonObject();
		ubo0.addProperty("type", "vertex");
		ubo0.addProperty("binding", 0);
		final JsonArray fields0 = new JsonArray();
		fields0.add(field("MVP", "matrix4x4", 16));
		fields0.add(field("ModelViewMat", "matrix4x4", 16));
		fields0.add(field("Light0_Direction", "float", 3));
		fields0.add(field("Light1_Direction", "float", 3));
		fields0.add(field("MtrLightParams", "float", 4));
		ubo0.add("fields", fields0);
		ubos.add(ubo0);

		final JsonObject ubo1 = new JsonObject();
		ubo1.addProperty("type", "fragment");
		ubo1.addProperty("binding", 1);
		final JsonArray fields1 = new JsonArray();
		fields1.add(field("ColorModulator", "float", 4));
		fields1.add(field("FogColor", "float", 4));
		fields1.add(field("FogStart", "float", 1));
		fields1.add(field("FogEnd", "float", 1));
		ubo1.add("fields", fields1);
		ubos.add(ubo1);

		config.add("UBOs", ubos);

		final JsonArray samplers = new JsonArray();
		samplers.add(sampler("Sampler0"));
		samplers.add(sampler("Sampler1"));
		samplers.add(sampler("Sampler2"));
		config.add("samplers", samplers);

		builder.parseBindings(config);
		final SPIRVUtils.SPIRV vertSpirv = SPIRVUtils.compileShader(name + ".vsh", vshSrc, SPIRVUtils.ShaderKind.VERTEX_SHADER);
		final SPIRVUtils.SPIRV fragSpirv = SPIRVUtils.compileShader(name + ".fsh", fshSrc, SPIRVUtils.ShaderKind.FRAGMENT_SHADER);
		builder.setSPIRVs(vertSpirv, fragSpirv);
		return builder.createGraphicsPipeline();
	}

	private static GraphicsPipeline buildBeaconPipeline(String name, String vshSrc, String fshSrc) {
		final Pipeline.Builder builder = new Pipeline.Builder(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, name);
		builder.setUniformSupplierGetter(info -> "ModelViewMat".equals(info.name) ? VRenderSystem::getModelViewMatrix : null);

		final JsonObject config = new JsonObject();
		final JsonArray ubos = new JsonArray();

		final JsonObject ubo0 = new JsonObject();
		ubo0.addProperty("type", "vertex");
		ubo0.addProperty("binding", 0);
		final JsonArray fields0 = new JsonArray();
		fields0.add(field("MVP", "matrix4x4", 16));
		fields0.add(field("ModelViewMat", "matrix4x4", 16));
		ubo0.add("fields", fields0);
		ubos.add(ubo0);

		final JsonObject ubo1 = new JsonObject();
		ubo1.addProperty("type", "fragment");
		ubo1.addProperty("binding", 1);
		final JsonArray fields1 = new JsonArray();
		fields1.add(field("ColorModulator", "float", 4));
		fields1.add(field("FogColor", "float", 4));
		fields1.add(field("FogStart", "float", 1));
		fields1.add(field("FogEnd", "float", 1));
		ubo1.add("fields", fields1);
		ubos.add(ubo1);

		config.add("UBOs", ubos);

		final JsonArray samplers = new JsonArray();
		samplers.add(sampler("Sampler0"));
		config.add("samplers", samplers);

		builder.parseBindings(config);
		final SPIRVUtils.SPIRV vertSpirv = SPIRVUtils.compileShader(name + ".vsh", vshSrc, SPIRVUtils.ShaderKind.VERTEX_SHADER);
		final SPIRVUtils.SPIRV fragSpirv = SPIRVUtils.compileShader(name + ".fsh", fshSrc, SPIRVUtils.ShaderKind.FRAGMENT_SHADER);
		builder.setSPIRVs(vertSpirv, fragSpirv);
		return builder.createGraphicsPipeline();
	}

	private static JsonObject field(String name, String type, int count) {
		final JsonObject obj = new JsonObject();
		obj.addProperty("name", name);
		obj.addProperty("type", type);
		obj.addProperty("count", count);
		return obj;
	}

	private static JsonObject sampler(String name) {
		final JsonObject obj = new JsonObject();
		obj.addProperty("name", name);
		return obj;
	}

	private static String loadResource(String path) throws Exception {
		try (InputStream in = MtrVulkanBackend.class.getResourceAsStream(path)) {
			if (in == null) {
				throw new IllegalStateException("Missing Vulkan shader resource: " + path);
			}
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	public static void captureState() {
		savedDepthTest = VRenderSystem.depthTest;
		savedDepthMask = VRenderSystem.depthMask;
		savedDepthFunc = VRenderSystem.depthFun;
		savedCull = VRenderSystem.cull;
		savedBlend = net.vulkanmod.vulkan.shader.PipelineState.blendInfo.enabled;
		for (int i = 0; i < savedTextures.length; i++) {
			savedTextures[i] = VTextureSelector.getBoundTexture(i);
		}
	}

	public static void restoreState() {
		if (savedDepthTest) {
			VRenderSystem.enableDepthTest();
		} else {
			VRenderSystem.disableDepthTest();
		}
		VRenderSystem.depthMask(savedDepthMask);
		VRenderSystem.depthFunc(savedDepthFunc);
		if (savedCull) {
			VRenderSystem.enableCull();
		} else {
			VRenderSystem.disableCull();
		}
		if (savedBlend) {
			VRenderSystem.enableBlend();
		} else {
			VRenderSystem.disableBlend();
		}
		for (int i = 0; i < savedTextures.length; i++) {
			if (savedTextures[i] != null) {
				VTextureSelector.bindTexture(i, savedTextures[i]);
			}
		}
	}

	public static GraphicsPipeline getPipelineFor(OptimizedModel.ShaderType shaderType) {
		switch (shaderType) {
			case TRANSLUCENT:
			case TRANSLUCENT_BRIGHT:
				return entityTranslucentPipeline;
			case CUTOUT_GLOWING:
				return beaconCutoutPipeline;
			case TRANSLUCENT_GLOWING:
				return beaconTranslucentPipeline;
			default:
				return entityCutoutPipeline;
		}
	}

	@SuppressWarnings("unchecked")
	public static void drawAll(
			Map<MaterialProperties, ? extends List<?>> opaqueBatches,
			Map<MaterialProperties, ? extends List<?>> cutoutBatches,
			Map<MaterialProperties, ? extends List<?>> translucentBatches,
			boolean renderTranslucent
	) {
		if (!isReady() || !Renderer.isRecording()) {
			opaqueBatches.clear();
			cutoutBatches.clear();
			if (renderTranslucent) {
				translucentBatches.clear();
			}
			return;
		}

		final long t0 = PROFILE_ENABLED ? System.nanoTime() : 0L;
		BASE_MV.set(RenderSystem.getModelViewMatrix());
		BASE_PROJ.set(RenderSystem.getProjectionMatrix());
		final float[] shaderColor = RenderSystem.getShaderColor();
		BASE_COLOR[0] = shaderColor[0];
		BASE_COLOR[1] = shaderColor[1];
		BASE_COLOR[2] = shaderColor[2];
		BASE_COLOR[3] = shaderColor[3];
		final int prevTopology = VRenderSystem.topology;

		try {
			VRenderSystem.setPrimitiveTopologyGL(GL11.GL_TRIANGLES);
			VRenderSystem.setPolygonModeGL(GL11.GL_FILL);

			drawBatchMap(opaqueBatches, BASE_MV, BASE_PROJ, BASE_COLOR);
			drawBatchMap(cutoutBatches, BASE_MV, BASE_PROJ, BASE_COLOR);
			if (renderTranslucent) {
				drawBatchMap(translucentBatches, BASE_MV, BASE_PROJ, BASE_COLOR);
			}
		} finally {
			VRenderSystem.applyMVP(BASE_MV, BASE_PROJ);
			VRenderSystem.setShaderColor(BASE_COLOR[0], BASE_COLOR[1], BASE_COLOR[2], BASE_COLOR[3]);
			VRenderSystem.topology = prevTopology;
		}
		if (PROFILE_ENABLED) {
			final long now = System.nanoTime();
			DRAW_ALL_NANOS.addAndGet(now - t0);
			final long f = DRAW_ALL_FRAMES.incrementAndGet();
			if (now - lastProfileLogNanos > 5_000_000_000L) {
				lastProfileLogNanos = now;
				final double avgMs = DRAW_ALL_NANOS.get() / (double) Math.max(1L, f) / 1e6;
				final double avgDraws = DRAW_CALL_COUNT.get() / (double) Math.max(1L, f);
				LOGGER.info("[frankrail-vulkan-compat] [profile] frames={} totalDraws={} avgDraws/frame={} avgDrawAllMs={} meshes={}",
						f, DRAW_CALL_COUNT.get(), String.format(java.util.Locale.ROOT, "%.1f", avgDraws),
						String.format(java.util.Locale.ROOT, "%.3f", avgMs), UPLOADED_MESH_COUNT.get());
			}
		}
	}

	private static void drawBatchMap(
			Map<MaterialProperties, ? extends List<?>> batches,
			Matrix4f baseMV,
			Matrix4f baseProj,
			float[] baseColor
	) {
		if (batches.isEmpty()) {
			return;
		}
		final Renderer renderer = Renderer.getInstance();
		final MinecraftClient mc = MinecraftClient.getInstance();

		for (final Map.Entry<MaterialProperties, ? extends List<?>> entry : batches.entrySet()) {
			final MaterialProperties material = entry.getKey();
			final List<?> calls = entry.getValue();
			if (calls == null || calls.isEmpty()) {
				continue;
			}

			final GraphicsPipeline pipeline = getPipelineFor(material.shaderType);
			if (pipeline == null) {
				continue;
			}

			// Setup material composite state (texture, blend, depth, cull, lightmap, overlay)
			final Identifier tex = material.getTexture();
			if (tex != null && tex.data != null) {
				RenderSystem.setShaderTexture(0, tex.data);
			} else {
				VTextureSelector.bindTexture(0, VTextureSelector.getWhiteTexture());
			}
			if (material.translucent || material.cutoutHack) {
				VRenderSystem.enableBlend();
				VRenderSystem.blendFuncSeparate(
						GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
						GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA
				);
			} else {
				VRenderSystem.disableBlend();
			}
			VRenderSystem.enableDepthTest();
			VRenderSystem.depthFunc(GL11.GL_LEQUAL);
			VRenderSystem.enableCull();
			VRenderSystem.depthMask(material.writeDepthBuf);

			mc.gameRenderer.getLightmapTextureManager().enable();
			mc.gameRenderer.getOverlayTexture().setupOverlayColor();

			renderer.bindGraphicsPipeline(pipeline);
			VTextureSelector.bindShaderTextures(pipeline);

			final VertexAttributeState matAttr = material.vertexAttributeState;
			final VkCommandBuffer cmdBuf = Renderer.getCommandBuffer();
			long lastVbId = 0L;
			long lastVbOff = -1L;
			long lastIbId = 0L;
			long lastIbOff = -1L;
			int lastIbType = -1;

			for (int i = 0, n = calls.size(); i < n; i++) {
				final RenderCallAccess call = (RenderCallAccess) calls.get(i);
				final VertexArray vao = call.frankrail$getVertexArray();
				final VertexAttributeState instAttr = call.frankrail$getVertexAttributeState();
				if (vao == null || vao.indexBuffer == null) {
					continue;
				}
				final int indexCount = vao.indexBuffer.getVertexCount();
				if (indexCount <= 0) {
					continue;
				}
				final org.mtr.mapping.render.object.VertexBuffer mtrVb = ((VulkanVertexArrayAccess) (Object) vao).frankrail$getMeshVertexBuffer();
				if (mtrVb == null) {
					continue;
				}
				final VertexBuffer vkVbo = ((VulkanMeshHolder) (Object) mtrVb).frankrail$getVkVertexBuffer();
				final IndexBuffer vkIbo = ((VulkanMeshHolder) (Object) vao.indexBuffer).frankrail$getVkIndexBuffer();
				if (vkVbo == null || vkIbo == null) {
					continue;
				}

				// 1. ModelView & MVP matrix
				if (instAttr != null && instAttr.matrix4f != null && instAttr.matrix4f.data != null) {
					baseMV.mul(instAttr.matrix4f.data, SCRATCH_MV);
					VRenderSystem.applyMVP(SCRATCH_MV, baseProj);
				} else {
					VRenderSystem.applyMVP(baseMV, baseProj);
				}

				// 2. Color (instance color overridden by material color if present, multiplied by RenderSystem shaderColor)
				Integer effectiveColor = instAttr != null ? instAttr.color : null;
				if (matAttr != null && matAttr.color != null) {
					effectiveColor = matAttr.color;
				}
				if (effectiveColor != null) {
					final int c = effectiveColor;
					final float r = ((c >>> 24) & 0xFF) / 255.0f;
					final float g = ((c >>> 16) & 0xFF) / 255.0f;
					final float b = ((c >>> 8) & 0xFF) / 255.0f;
					final float a = (c & 0xFF) / 255.0f;
					VRenderSystem.setShaderColor(r * baseColor[0], g * baseColor[1], b * baseColor[2], a * baseColor[3]);
				} else {
					VRenderSystem.setShaderColor(baseColor[0], baseColor[1], baseColor[2], baseColor[3]);
				}

				// 3. Lightmap & Overlay params
				final boolean perVertexLight = vao.mapping != null
						&& vao.mapping.sources.get(VertexAttributeType.UV_LIGHTMAP) == VertexAttributeSource.VERTEX_BUFFER;
				Integer effectiveLight = instAttr != null ? instAttr.lightmapUV : null;
				if (matAttr != null && matAttr.lightmapUV != null) {
					effectiveLight = matAttr.lightmapUV;
				}
				if (perVertexLight && (matAttr == null || matAttr.lightmapUV == null)) {
					LIGHT_PARAMS_BUF.putFloat(0, -1.0f);
					LIGHT_PARAMS_BUF.putFloat(4, -1.0f);
				} else if (effectiveLight != null) {
					final int lm = effectiveLight;
					LIGHT_PARAMS_BUF.putFloat(0, (float) (short) (lm >>> 16));
					LIGHT_PARAMS_BUF.putFloat(4, (float) (short) lm);
				} else {
					LIGHT_PARAMS_BUF.putFloat(0, 240.0f);
					LIGHT_PARAMS_BUF.putFloat(4, 240.0f);
				}

				Integer effectiveOverlay = instAttr != null ? instAttr.overlayUV : null;
				if (matAttr != null && matAttr.overlayUV != null) {
					effectiveOverlay = matAttr.overlayUV;
				}
				if (effectiveOverlay != null) {
					final int ov = effectiveOverlay;
					LIGHT_PARAMS_BUF.putFloat(8, (float) (short) (ov >>> 16));
					LIGHT_PARAMS_BUF.putFloat(12, (float) (short) ov);
				} else {
					LIGHT_PARAMS_BUF.putFloat(8, (float) (OverlayTexture.DEFAULT_UV & 0xFFFF));
					LIGHT_PARAMS_BUF.putFloat(12, (float) ((OverlayTexture.DEFAULT_UV >>> 16) & 0xFFFF));
				}

				// 4. Upload UBOs & issue native Vulkan indexed draw (skip redundant VBO/IBO rebinds)
				renderer.uploadAndBindUBOs(pipeline);
				final long vbId = vkVbo.getId();
				final long vbOff = vkVbo.getOffset();
				if (vbId != lastVbId || vbOff != lastVbOff) {
					MemoryUtil.memPutLong(P_VB_BUFFERS, vbId);
					MemoryUtil.memPutLong(P_VB_OFFSETS, vbOff);
					VK10.nvkCmdBindVertexBuffers(cmdBuf, 0, 1, P_VB_BUFFERS, P_VB_OFFSETS);
					lastVbId = vbId;
					lastVbOff = vbOff;
				}
				final long ibId = vkIbo.getId();
				final long ibOff = vkIbo.getOffset();
				final int ibType = vkIbo.indexType == IndexBuffer.IndexType.INT
						? VK10.VK_INDEX_TYPE_UINT32 : VK10.VK_INDEX_TYPE_UINT16;
				if (ibId != lastIbId || ibOff != lastIbOff || ibType != lastIbType) {
					VK10.vkCmdBindIndexBuffer(cmdBuf, ibId, ibOff, ibType);
					lastIbId = ibId;
					lastIbOff = ibOff;
					lastIbType = ibType;
				}
				VK10.vkCmdDrawIndexed(cmdBuf, indexCount, 1, 0, 0, 0);
				DRAW_CALL_COUNT.incrementAndGet();
			}
		}

		batches.clear();
	}
}
