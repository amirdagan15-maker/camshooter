package com.slimeshot;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.block.ShapeContext;
import net.minecraft.entity.decoration.painting.PaintingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

/**
 * Pump the item (right-click) a few times in a row and one straight line of slime shoots out.
 * Normally it takes PUMPS_NORMAL pumps; while you are looking at the Blaster Painting it only takes PUMPS_AT_PAINTING.
 */
public class SlimeBlasterItem extends Item {
    // change these numbers to change how many pumps it takes
    private static final int PUMPS_NORMAL = 5;
    private static final int PUMPS_AT_PAINTING = 2;

    private static final double PAINTING_RANGE = 24.0; // how far away you can look at the painting
    private static final Identifier PAINTING_ID = Identifier.of(SlimeShot.MOD_ID, "blaster_painting");
    private static final int PUMP_TIMEOUT_TICKS = 30;

    private static final Map<UUID, PumpState> STATES = new HashMap<>();

    private static class PumpState {
        int count;
        long lastTick;
    }

    public SlimeBlasterItem(Settings settings) {
        super(settings);
    }

    public static void forget(UUID id) {
        STATES.remove(id);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity player, Hand hand) {
        ItemStack stack = player.getStackInHand(hand);

        if (!world.isClient && player instanceof ServerPlayerEntity sp) {
            long now = world.getTime();
            PumpState state = STATES.computeIfAbsent(player.getUuid(), k -> new PumpState());
            if (now - state.lastTick > PUMP_TIMEOUT_TICKS) {
                state.count = 0;
            }
            state.count++;
            state.lastTick = now;

            int needed = isLookingAtBlasterPainting(sp) ? PUMPS_AT_PAINTING : PUMPS_NORMAL;
            if (state.count >= needed) {
                state.count = 0;
                SlimeStream.start(sp);
                player.getItemCooldownManager().set(this, 40);
            } else {
                player.getItemCooldownManager().set(this, 5);
                world.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.BLOCK_SLIME_BLOCK_PLACE, SoundCategory.PLAYERS,
                        0.7f, 0.7f + state.count * 0.12f);
            }
        }
        return TypedActionResult.success(stack, world.isClient());
    }

    /** True if the crosshair is on a Blaster Painting (nothing solid in the way). */
    private static boolean isLookingAtBlasterPainting(ServerPlayerEntity p) {
        ServerWorld w = (ServerWorld) p.getWorld();
        Vec3d eye = p.getEyePos();
        Vec3d far = eye.add(p.getRotationVec(1.0f).multiply(PAINTING_RANGE));
        BlockHitResult bh = w.raycast(new RaycastContext(eye, far,
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, ShapeContext.absent()));
        Vec3d end = bh.getType() == HitResult.Type.MISS ? far : bh.getPos();
        EntityHitResult eh = ProjectileUtil.raycast(p, eye, end, new Box(eye, end).expand(1.0),
                e -> e instanceof PaintingEntity pe && pe.getVariant().matchesId(PAINTING_ID),
                end.squaredDistanceTo(eye));
        return eh != null;
    }
}
