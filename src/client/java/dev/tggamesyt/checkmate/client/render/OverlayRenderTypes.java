package dev.tggamesyt.checkmate.client.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.tggamesyt.checkmate.Checkmate;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;

/** Flat translucent coloured triangles: board highlights and move hints. */
public final class OverlayRenderTypes {
	private OverlayRenderTypes() {}

	private static RenderPipeline pipeline(String name, CompareOp depthTest) {
		return RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
				.withBindGroupLayout(BindGroupLayouts.PROJECTION)
				.withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
				.withVertexShader("core/position_color")
				.withFragmentShader("core/position_color")
				.withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
				.withCull(false)
				.withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
				.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
				.withDepthStencilState(new DepthStencilState(depthTest, false))
				.withLocation(Checkmate.id("pipeline/" + name))
				.build();
	}

	/** Lies on the board, hidden behind anything in front of it. */
	public static final RenderType ON_BOARD = RenderType.create("checkmate_on_board",
			RenderSetup.nonOitBuilder(pipeline("on_board", CompareOp.GREATER_THAN_OR_EQUAL)).createRenderSetup());
}
