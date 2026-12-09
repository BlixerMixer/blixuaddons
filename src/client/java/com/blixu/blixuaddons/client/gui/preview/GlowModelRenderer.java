package com.blixu.blixuaddons.client.gui.preview;

import com.blixu.blixuaddons.client.feature.GlowStyle;
import com.blixu.blixuaddons.client.render.PostFx;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import com.mojang.blaze3d.resource.ResourceHandle;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

/**
 * Menu preview of a mob or block with the real glow: the model goes into a private colour target, its
 * outline (encoded colour + look, like the world's) into a private outline target, then the world's glow
 * post chain runs on those two and its result is blended over the model, as the game does each frame.
 */
public final class GlowModelRenderer extends PictureInPictureRenderer<GlowModelState> {
	private @Nullable TextureTarget main, mask;
	private final Projection projection = new Projection();
	private final ProjectionMatrixBuffer projectionBuffer = new ProjectionMatrixBuffer("blixuaddons glow preview");
	private final SubmitNodeStorage storage = new SubmitNodeStorage();
	private final CrossFrameResourcePool pool = new CrossFrameResourcePool(3);
	private final ItemStackRenderState item = new ItemStackRenderState();

	@Override
	public Class<GlowModelState> getRenderStateClass() {
		return GlowModelState.class;
	}

	@Override
	public void prepare(GlowModelState s, GuiRenderState gui, FeatureRenderDispatcher features, int guiScale) {
		int w = (s.x1() - s.x0()) * guiScale, h = (s.y1() - s.y0()) * guiScale;
		if (w <= 0 || h <= 0) return;
		if (main == null || main.width != w || main.height != h) {
			if (main != null) main.destroyBuffers();
			if (mask != null) mask.destroyBuffers();
			main = new TextureTarget("blixuaddons glow preview", w, h, true, GpuFormat.RGBA8_UNORM);
			mask = new TextureTarget("blixuaddons glow preview outline", w, h, true, GpuFormat.RGBA8_UNORM);
		}
		var enc = RenderSystem.getDevice().createCommandEncoder();
		enc.clearColorAndDepthTextures(main.getColorTexture(), GuiRenderer.CLEAR_COLOR, main.getDepthTexture(), 0.0);
		enc.clearColorAndDepthTextures(mask.getColorTexture(), GuiRenderer.CLEAR_COLOR, mask.getDepthTexture(), 0.0);
		projection.setupOrtho(-1000f, 1000f, w, h, true);
		RenderSystem.setProjectionMatrix(projectionBuffer.getBuffer(projection), ProjectionType.ORTHOGRAPHIC);

		Matrix4fStack modelView = RenderSystem.getModelViewStack();
		modelView.pushMatrix();
		RenderSystem.outputColorTextureOverride = main.getColorTextureView();
		RenderSystem.outputDepthTextureOverride = main.getDepthTextureView();
		try {
			PoseStack pose = new PoseStack();
			pose.translate(w / 2f, h / 2f, 0f);
			float k = guiScale * s.unit();
			pose.scale(k, k, -k);
			submit(s, pose, storage);
			try (FeatureRenderDispatcher.PreparedFrame frame = features.prepareFrame(storage)) {
				frame.executeSolid();
				frame.executeTranslucent();
				frame.executeTranslucentAfterTerrain();
				frame.executeAlwaysOnTop();
				RenderSystem.outputColorTextureOverride = mask.getColorTextureView();
				RenderSystem.outputDepthTextureOverride = mask.getDepthTextureView();
				frame.executeOutline();
			}
		} finally {
			modelView.popMatrix();
			RenderSystem.outputColorTextureOverride = null;
			RenderSystem.outputDepthTextureOverride = null;
		}
		glow(s, w, h, guiScale);

		gui.addBlitToCurrentLayer(new BlitRenderState(
			RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA,
			TextureSetup.singleTexture(main.getColorTextureView(), RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST)),
			s.pose(), s.x0(), s.y0(), s.x1(), s.y1(), 0f, 1f, 1f, 0f, -1, s.scissorArea(), null));
	}

	private void submit(GlowModelState s, PoseStack pose, SubmitNodeCollector out) {
		Minecraft mc = Minecraft.getInstance();
		if (s.entity() != null) {
			mc.gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
			s.entity().outlineColor = s.outline();
			pose.translate(0f, s.entity().boundingBoxHeight / 2f, 0f);
			pose.mulPose(new Quaternionf().rotateZ((float) Math.PI));
			mc.getEntityRenderDispatcher().submit(s.entity(), new CameraRenderState(), 0.0, 0.0, 0.0, pose, out);
		} else if (s.block() != null) {
			mc.getItemModelResolver().updateForTopItem(item, s.block(), ItemDisplayContext.FIXED, mc.level, null, 0);
			mc.gameRenderer.lighting().setupFor(item.usesBlockLight() ? Lighting.Entry.ITEMS_3D : Lighting.Entry.ITEMS_FLAT);
			pose.scale(1f, -1f, -1f);
			pose.mulPose(new Quaternionf().rotateX(s.tilt()).rotateY(s.yaw()));
			item.submit(pose, out, 0xF000F0, OverlayTexture.NO_OVERLAY, s.outline());
		}
	}

	/** The world's glow chain on our two targets; its result ends up in the outline target. */
	private void glow(GlowModelState s, int w, int h, int guiScale) {
		PostChain chain = nextChain(GlowStyle.current().postChain);
		if (chain == null || main == null || mask == null) return;
		PostFx.writeUniforms(chain, "GlowConfig", GlowStyle.uniforms());
		// fixed aura radius in pixels (PxPerBlock 0): an orthographic preview has no distance to scale it by
		PostFx.writeUniforms(chain, "DistConfig", new float[] {Math.min(64f, s.auraPx() * guiScale), 0f, 0.05f, 100f});
		FrameGraphBuilder graph = new FrameGraphBuilder();
		ResourceHandle<RenderTarget>[] handles = new ResourceHandle[] {graph.importExternal("main", main), graph.importExternal("entity_outline", mask)};
		chain.addToFrame(graph, w, h, new PostChain.TargetBundle() {
			@Override
			public void replace(Identifier id, ResourceHandle<RenderTarget> handle) {
				int i = index(id);
				if (i >= 0) handles[i] = handle;
			}

			@Override
			public @Nullable ResourceHandle<RenderTarget> get(Identifier id) {
				int i = index(id);
				return i >= 0 ? handles[i] : null;
			}

			private int index(Identifier id) {
				return id.equals(LevelTargetBundle.MAIN_TARGET_ID) ? 0 : id.equals(LevelTargetBundle.ENTITY_OUTLINE_TARGET_ID) ? 1 : -1;
			}
		});
		graph.execute(pool);
		pool.endFrame();
		// over the model like the game, but also adding to alpha: the aura sits on transparent pixels here
		// (the world has none), and the GUI blit drops pixels with alpha 0. The result stays premultiplied.
		try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "blixuaddons glow preview composite",
			main.getColorTextureView(), java.util.Optional.empty())) { // no depth: the aura lies outside the model
			pass.setPipeline(COMPOSITE);
			RenderSystem.bindDefaultUniforms(pass);
			pass.bindTexture("InSampler", mask.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
			pass.draw(3, 1, 0, 0);
		}
	}

	/**
	 * Our own copies of the glow chain, used in turn. Every run of a post pass rotates its 3-slot uniform
	 * ring buffer; a 4th run of one chain in a frame waits on a fence of the frame still being recorded,
	 * which Vulkan refuses (crash). Sharing the world's chain with several previews hit exactly that.
	 */
	private static final int CHAINS = 4;
	private final PostChain[] chains = new PostChain[CHAINS];
	private @Nullable Identifier chainId;
	private int nextChain;
	private final Projection chainProjection = new Projection();
	private final ProjectionMatrixBuffer chainProjectionBuffer = new ProjectionMatrixBuffer("blixuaddons glow preview chain");

	// shortcut: chains are rebuilt only when the glow style changes, not on F3+T; reopen the style to refresh shader edits
	private @Nullable PostChain nextChain(Identifier id) {
		if (!id.equals(chainId)) {
			closeChains();
			chainId = id;
			try {
				Minecraft mc = Minecraft.getInstance();
				var file = net.minecraft.resources.FileToIdConverter.json("post_effect").idToFile(id);
				try (var reader = mc.getResourceManager().getResourceOrThrow(file).openAsReader()) {
					var config = net.minecraft.client.renderer.PostChainConfig.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
						com.google.gson.JsonParser.parseReader(reader)).getOrThrow();
					for (int i = 0; i < CHAINS; i++)
						chains[i] = PostChain.load(config, mc.getTextureManager(), LevelTargetBundle.OUTLINE_TARGETS, id, chainProjection, chainProjectionBuffer);
				}
			} catch (Exception e) {
				com.blixu.blixuaddons.BlixuAddons.LOGGER.warn("Glow preview: couldn't load post chain {}", id, e);
				closeChains();
			}
		}
		PostChain chain = chains[nextChain];
		nextChain = (nextChain + 1) % CHAINS;
		return chain;
	}

	private void closeChains() {
		for (int i = 0; i < CHAINS; i++) {
			if (chains[i] != null) chains[i].close();
			chains[i] = null;
		}
	}

	/** Vanilla's outline blit (screenquad + blit_screen) with a blend that also accumulates alpha. */
	private static final com.mojang.blaze3d.pipeline.RenderPipeline COMPOSITE = com.mojang.blaze3d.pipeline.RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
		.withLocation(com.blixu.blixuaddons.BlixuAddons.id("pipeline/glow_preview_composite"))
		.withVertexShader("core/screenquad")
		.withFragmentShader("core/blit_screen")
		.withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.IN_SAMPLER)
		.withColorTargetState(new com.mojang.blaze3d.pipeline.ColorTargetState(java.util.Optional.of(com.mojang.blaze3d.pipeline.BlendFunction.TRANSLUCENT), GpuFormat.RGBA8_UNORM, 15)) // 15 = write alpha too (vanilla's outline blit uses 7, RGB only)
		.withPrimitiveTopology(com.mojang.blaze3d.PrimitiveTopology.TRIANGLES)
		.build();

	@Override
	protected void renderToTexture(GlowModelState state, PoseStack poseStack, SubmitNodeCollector out) {
		// unused: prepare() does its own passes
	}

	@Override
	protected String getTextureLabel() {
		return "blixuaddons glow preview";
	}

	@Override
	public void close() {
		super.close();
		if (main != null) main.destroyBuffers();
		if (mask != null) mask.destroyBuffers();
		pool.close();
		projectionBuffer.close();
		closeChains();
		chainProjectionBuffer.close();
	}
}
