# frankrail-vulkan-compat (Minecraft 1.20.1 + VulkanMod 0.5.2)

Native Vulkan compatibility layer allowing the FrankRail Minecraft 1.20.1 modpack (24/25 features; all compatible mods excluding OpenGL-only renderers `Sodium`/`Indium`/`ImmediatelyFast` which VulkanMod replaces, and closed-source `Axiom` ImGui GL3) to run natively on **VulkanMod 0.5.2** with zero crashes, zero OpenGL context calls, and 100% visual fidelity.

When `vulkanmod` is NOT installed (e.g., OpenGL/Sodium profiles), `FrankRailVulkanMixinPlugin` disables every mixin for 100% zero-touch behavior.

## Architecture

1. **Native Vulkan `OptimizedRenderer` Backend for MTR 4.0.5/4.0.6 (`org.mtr.mapping.render.*`):**
   - `GlStateTrackerMixin`: replaces GL33 state queries with `VRenderSystem` / `VTextureSelector` save & restore while preserving public `capture()`/`restore()`/`assertProtected()` signatures for JCM.
   - `VertexBufferMixin` & `VertexArrayMixin`: backs MTR VBO/EBO handles with VulkanMod device-local VRAM (`MemoryTypes.GPU_MEM`) `VertexBuffer` + `IndexBuffer` (`SHORT` for `<= 65535` verts, `INT` above), deferred cleanup via `scheduleFree()`, and safe clone ownership tracking (preserving `OptimizedModel.uploadedParts` for JCM).
   - `RawMeshMixin`: packs MTR vertices into Minecraft's canonical 36-byte `POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL` layout, preserving per-vertex lightmaps (`UV2`) for `DefaultRailMeshCache` (`RAIL_MAPPING`) and defaults for `DEFAULT_MAPPING` (OBJ/BBModel vehicles & JCM EyeCandy).
   - `ShaderManagerMixin` & `MtrVulkanBackend`: compiles 4 native VulkanMod GLSL 450 SPIR-V `GraphicsPipeline`s (`mtr_vk_entity_cutout`, `mtr_vk_entity_translucent`, `mtr_vk_beacon_cutout`, `mtr_vk_beacon_translucent`) supporting both per-draw lightmap/overlay UBO (`MtrLightParams`) and per-vertex rail lightmaps.
   - `BatchManagerMixin`, `RenderCallMixin`, `VertexAttributeStateMixin`: binds material composite state via `VRenderSystem`/`VTextureSelector`, deduplicates consecutive `vkCmdBindVertexBuffers` / `vkCmdBindIndexBuffer` calls, and dispatches native `VK10.vkCmdDrawIndexed` (~`0.27 ms/frame` average across `144` MTR draws/frame).
2. **Companion Mod Shims:**
   - **JCM 2.2.3 (`JcmGraphicsTextureMixin`):** removes `GL33.glGetInteger`/`glTexParameteriv(GL_TEXTURE_SWIZZLE_RGBA)` and performs CPU R↔B channel swap in `copyBuffer()`.
   - **Slideshow Pro 1.1.0 (`AnimatedTextureProviderMixin`, `StaticTextureProviderMixin`):** guards `GL.getCapabilities()` and redirects `GL11C`/`GL12C`/`GL30C` image allocation/upload/mipmap calls to VulkanMod `GlTexture`.
   - **VoxelMap 1.12.13 (`VoxelMapOpenGLMixin`, `GlStateManagerBlitMixin`, `GlFramebufferAccessor`):** shims `glPushAttrib`/`glPopAttrib`/`glGetFloatv`, returns real VulkanMod FBO binding IDs, fixes VoxelMap's `glBindRenderbuffer(GL_DRAW_FRAMEBUFFER, id)` bug, and routes `GlStateManager._glBlitFrameBuffer` safely to `GlFramebuffer.glBlitFramebuffer`.
3. **RTX 50-Series Vulkan 1.4 Driver Stack Fix:**
   - `FrankRailVulkanMixinPlugin.onLoad()` automatically sets `org.lwjgl.system.stackSize=1024` if unset so LWJGL 3.3.1's `MemoryStack` does not overflow when enumerating 250+ device extensions on RTX 50-series drivers.

4. **VulkanMod `VFrustum` & `frankrail-rust-bridge` `ClientRenderFrustum` Sync (`0.1.1`):**
   - `VulkanFrustumMixin` + `VFrustumInvoker`: bridges vanilla `Frustum.isVisible(DDDDDD)` to VulkanMod's populated double-precision `VFrustum.cubeInFrustum(DDDDDD)` (fixing upstream VulkanMod 0.5.2 where `FrustumMixin` cancelled `Frustum.init` and left vanilla's `FrustumIntersection` all-zeros).
   - `VulkanWorldRendererFrustumMixin` + `RustBridgeFrustumSync`: zero-hard-dependency `MethodHandle` sync from `net.vulkanmod.render.chunk.WorldRenderer.setupRenderer` into `ai.frankrail.rustbridge.ClientRenderFrustum` (silently no-op when `frankrail-rust-bridge` is absent).

## Build & Isolated Test Bench

```powershell
# Build JAR (output: build/libs/frankrail-vulkan-compat-0.1.1.jar)
.\gradlew.bat clean build --no-daemon

# Setup isolated bench-vk (reads newmc read-only, writes only inside bench-vk/)
python bench-vk\setup_bench_vk.py

# Run visual verification tour
python bench-vk\launch_vk.py bench-vk vk-visual "-Dfrankrail.vk.screenshots=<dir>" "-Dfrankrail.vk.screenshots.stop=true"

# Run Track B jcmbench FPS benchmark
python bench-vk\launch_vk.py bench-vk vk-bench "-Dfrankrail.bench=vk-bench" "-Dfrankrail.rust=true" "-Dfrankrail.bench.warmup=20.0" "-Dfrankrail.bench.scale=0.75" "-Dfrankrail.bench.passes=2" "-Dfrankrail.vk.profile=true"
```

## Live Verification Summary (RTX 5060 Laptop GPU, Vulkan 1.4.321, Driver 596.49.0.0)

- **Verified 21-JAR Modpack (`jcmbench`, 1600×900, RD 12, SimD 8):** `VulkanMod 0.5.2`, `frankrail-vulkan-compat 0.1.1`, `MTR 4.0.5-frankrail-20261211`, `JCM 2.2.3`, `London Underground 2.2.4`, `Russian Metro 2.0.0`, `mtrsignage 0.1.3`, `frankrail-rust-bridge 0.3.0`, `Slideshow Pro 1.1.0`, `VoxelMap 1.12.13`, `Automobility`, `Immersive Aircraft`, `ClickSigns`, `Edifice`, `KitClaim`, `C2ME`, `EntityCulling`, `ModernFix`, `MemoryLeakFix`, `ModMenu`, `Fabric API 0.92.9`.
- **Stability:** `0` crashes, `0` OpenGL context errors, `0` Mixin errors, `0` JNI errors, `0` dead classes.
- **Stacked `0.1.1 + 0.3.0` Performance (`vk030-011-check`, `MemoryTypes.GPU_MEM`, identical params to OpenGL+Sodium `cert030`):**
  - **2-Pass Overall:** **`155.18 FPS`** (`6.44 ms/frame`, `9,045` frames; `+30.4%` vs `0.1.0` `119.04 FPS`, **`+16.7%` faster than OpenGL+Sodium `0.3.0` `133.01 FPS`**).
  - **Pass-1 Steady-State:** **`237.91 FPS`** (`4.20 ms`, `6,904` frames; **`+36.7%` vs OpenGL+Sodium `174.05 FPS`**): `duhui_hold` **`376.85 FPS`** (`p50=2.37 ms`), `duhui_fly` **`323.05 FPS`** (`p50=2.72 ms`), `shuyuan_hold` **`181.83 FPS`** (`p50=4.90 ms`), `shuyuan_fly` **`155.80 FPS`** (`p50=5.77 ms`).
  - **Frustum Culling Unlocked:** `particle_culled` `0 → 25,200,533`, `lift_frustum_culled` `0 → 78,678`, `be_frustum_culled` `10.1–11.5M → 22,368,299`. Server MSPT `3.046 ms` (`p50=1.600 ms`).
