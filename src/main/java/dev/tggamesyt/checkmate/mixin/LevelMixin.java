package dev.tggamesyt.checkmate.mixin;

import com.google.common.collect.ImmutableList;
import dev.tggamesyt.checkmate.board.PieceShapes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Chess pieces are rendered, not blocks, so they join movement collision the way entities do: everything that moves
 * (players, mobs, items) bumps into them and can stand on them, on server and client alike.
 */
@Mixin(Level.class)
public abstract class LevelMixin implements LevelAccessor {
	@Override
	public List<VoxelShape> getEntityCollisions(final @Nullable Entity source, final AABB testArea) {
		if (testArea.getSize() < 1.0E-7) return List.of();
		// vanilla (EntityGetter's default): boxes of entities that can be collided with
		Predicate<Entity> canCollide = source == null ? EntitySelector.CAN_BE_COLLIDED_WITH : EntitySelector.NO_SPECTATORS.and(source::canCollideWith);
		List<Entity> colliding = this.getEntities(source, testArea.inflate(1.0E-7), canCollide);
		List<VoxelShape> pieces = new ArrayList<>();
		PieceShapes.collisions((Level) (Object) this, source, testArea, pieces);
		if (colliding.isEmpty() && pieces.isEmpty()) return List.of();
		ImmutableList.Builder<VoxelShape> shapes = ImmutableList.builderWithExpectedSize(colliding.size() + pieces.size());
		for (Entity entity : colliding) shapes.add(Shapes.create(entity.getBoundingBox()));
		shapes.addAll(pieces);
		return shapes.build();
	}
}
