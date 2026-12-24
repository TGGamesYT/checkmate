package dev.tggamesyt.checkmate.client.render.boss;

import dev.tggamesyt.checkmate.Checkmate;
import dev.tggamesyt.checkmate.boss.TheGrandmaster;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

public class GrandmasterRenderer extends MobRenderer<TheGrandmaster, GrandmasterRenderState, GrandmasterModel> {
	private static final Identifier TEXTURE = Checkmate.id("textures/entity/grandmaster/the_grandmaster.png");

	public GrandmasterRenderer(EntityRendererProvider.Context context) {
		super(context, new GrandmasterModel(context.bakeLayer(GrandmasterModel.LAYER_LOCATION)), 1.5F);
	}

	@Override
	public Identifier getTextureLocation(GrandmasterRenderState state) {
		return TEXTURE;
	}

	@Override
	public GrandmasterRenderState createRenderState() {
		return new GrandmasterRenderState();
	}

	@Override
	public void extractRenderState(TheGrandmaster entity, GrandmasterRenderState state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		state.idle.copyFrom(entity.idle);
	}
}
