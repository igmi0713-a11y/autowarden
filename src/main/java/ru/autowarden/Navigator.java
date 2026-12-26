package ru.autowarden;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/** Строит путь и ведёт игрока обычными клавишами. tick() вызывается каждый клиентский тик. */
final class Navigator implements Astar.Terrain {
    enum Status { MOVING, ARRIVED, FAILED }

    private final Minecraft mc = Minecraft.getInstance();
    private List<Astar.Pos> path;
    private boolean complete;
    private Astar.Goal goal;
    private Object goalKey;
    private int index, ticks, fails, jumpTicks;
    final Camera camera = new Camera();
    private Vec3 checkpoint;

    // ---------- что видит пафайндер ----------

    private static BlockPos bp(Astar.Pos p) { return new BlockPos(p.x(), p.y(), p.z()); }

    private double height(BlockPos p) {
        VoxelShape shape = mc.level.getBlockState(p).getCollisionShape(mc.level, p);
        return shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
    }

    private boolean danger(BlockPos p) {
        BlockState s = mc.level.getBlockState(p);
        return s.getFluidState().is(FluidTags.LAVA) || s.is(Blocks.FIRE) || s.is(Blocks.SOUL_FIRE)
                || s.is(Blocks.COBWEB) || s.is(Blocks.CACTUS) || s.is(Blocks.MAGMA_BLOCK)
                || s.is(Blocks.CAMPFIRE) || s.is(Blocks.SOUL_CAMPFIRE) || s.is(Blocks.SWEET_BERRY_BUSH)
                || s.is(Blocks.POWDER_SNOW);
    }

    @Override
    public boolean clear(Astar.Pos a) {
        BlockPos p = bp(a);
        if (!mc.level.hasChunkAt(p) || danger(p)) return false;
        return climbable(a) || height(p) <= 0.2;      // лоза, ковры, тонкий снег
    }

    @Override
    public boolean climbable(Astar.Pos a) {
        return mc.level.getBlockState(bp(a)).is(BlockTags.CLIMBABLE);
    }

    @Override
    public double stand(Astar.Pos a) {
        BlockPos p = bp(a);
        if (!mc.level.hasChunkAt(p) || danger(p) || !clear(a.add(0, 1, 0))) return Double.NaN;
        if (climbable(a)) return a.y();
        if (mc.level.getBlockState(p).getBlock() instanceof ChestBlock) return Double.NaN;
        double own = height(p);
        if (own > 0) {                                 // плита, тропинка и т.п. в клетке ног
            if (own > 0.95 || !clear(a.add(0, 2, 0))) return Double.NaN;
            return a.y() + own;
        }
        BlockPos below = p.below();
        if (danger(below)) return Double.NaN;
        if (mc.level.getBlockState(p).getFluidState().is(FluidTags.WATER)) return a.y();
        double floor = height(below);                  // заборы и стены (1.5) не подходят
        return floor > 0.95 && floor <= 1.0 ? a.y() : Double.NaN;
    }

    // ---------- цели ----------

    /** Точка, откуда реально можно открыть блок: в радиусе 4 и без стены между. */
    BlockHitResult sight(Vec3 eye, BlockPos target) {
        Vec3 center = Vec3.atCenterOf(target);
        if (eye.distanceTo(center) > 4.0) return null;
        BlockHitResult hit = mc.level.clip(new ClipContext(eye, center,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(target) ? hit : null;
    }

    Status toBlock(BlockPos target) {
        if (mc.player.onGround() && sight(mc.player.getEyePosition(1f), target) != null) {
            stop();
            return Status.ARRIVED;
        }
        return follow(target, new Astar.Goal() {
            public boolean reached(Astar.Pos p) {
                double s = stand(p);
                return !Double.isNaN(s) && sight(new Vec3(p.x() + 0.5, s + 1.62, p.z() + 0.5), target) != null;
            }
            public double estimate(Astar.Pos p) {
                return Math.sqrt(bp(p).distSqr(target));
            }
        });
    }

    /** Отбежать на 20 блоков от точки. */
    Status flee(BlockPos from) {
        return follow("flee" + from.asLong(), new Astar.Goal() {
            public boolean reached(Astar.Pos p) {
                return Math.sqrt(bp(p).distSqr(from)) >= 20;
            }
            public double estimate(Astar.Pos p) {
                return Math.max(0, 20 - Math.sqrt(bp(p).distSqr(from)));
            }
        });
    }

    // ---------- движение ----------

    private Astar.Pos here() {
        LocalPlayer pl = mc.player;
        BlockPos p = BlockPos.containing(pl.getX(), pl.getY() + 0.05, pl.getZ());
        return new Astar.Pos(p.getX(), p.getY(), p.getZ());
    }

    private void repath() {
        Astar.Result r = Astar.find(this, here(), goal, 8000);
        path = r.path();
        complete = r.complete();
        index = path.size() > 1 ? 1 : 0;
    }

    private Status follow(Object key, Astar.Goal newGoal) {
        LocalPlayer pl = mc.player;
        if (!key.equals(goalKey)) {
            goalKey = key;                 // клавиши не отпускаем: бежим без паузы
            goal = newGoal;
            fails = 0;
            jumpTicks = 0;
            ticks = 0;
            checkpoint = pl.position();
            repath();
        } else if (path == null) {
            repath();
        }

        // подходим к концу неполного пути: строим продолжение заранее
        if (!complete && path.size() > 4 && index >= path.size() - 2) repath();
        Astar.Pos node = path.get(index);
        double dx = node.x() + 0.5 - pl.getX(), dz = node.z() + 0.5 - pl.getZ();
        double flat = Math.hypot(dx, dz);
        double surface = stand(node);
        double dy = (Double.isNaN(surface) ? node.y() : surface) - pl.getY();

        if (flat < 0.4 && Math.abs(dy) < 0.6) {
            if (index < path.size() - 1) {
                index++;
                return Status.MOVING;                 // клавиши остаются зажатыми
            }
            if (complete) { release(); return Status.ARRIVED; }
            if (path.size() < 2) return fail();
            path = null;
            return Status.MOVING;
        }
        if (flat > 3 || dy > 2) { path = null; return Status.MOVING; }

        if (flat > 0.15) camera.look((float) Math.toDegrees(Math.atan2(-dx, dz)), 10);
        float error = camera.error();
        boolean climbing = climbable(here());
        hold(mc.options.keyUp, flat > 0.2 && error < 50);   // сначала довернуть, потом идти
        hold(mc.options.keyJump, jumpTicks > 0
                || (dy > 0.6 && error < 30 && (pl.onGround() || climbing))
                || (pl.isInWater() && dy > -0.5));
        if (jumpTicks > 0) jumpTicks--;
        boolean level = index + 1 >= path.size() || path.get(index + 1).y() == node.y();
        pl.setSprinting(level && Math.abs(dy) < 0.2 && error < (pl.isSprinting() ? 40 : 15));

        if (++ticks >= 30) {
            if (pl.position().distanceToSqr(checkpoint) < 0.6) {
                if (++fails > 3) return fail();
                jumpTicks = 6;
                repath();
            } else {
                fails = 0;
            }
            ticks = 0;
            checkpoint = pl.position();
        }
        return Status.MOVING;
    }

    private Status fail() {
        stop();
        return Status.FAILED;
    }

    static void hold(KeyMapping key, boolean down) {
        if (key.isDown() != down) key.setDown(down);
    }

    private void release() {
        hold(mc.options.keyUp, false);
        hold(mc.options.keyJump, false);
    }

    void stop() {
        release();
        camera.release();
        path = null;
        goalKey = null;
        fails = 0;
        jumpTicks = 0;
    }
}
