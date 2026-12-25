package ru.autowarden;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/** Поиск блок-сущностей, табличек и голограмм в загруженных чанках. */
final class World {
    static List<BlockEntity> blockEntities(Minecraft mc, int radius) {
        List<BlockEntity> out = new ArrayList<>();
        int cx = SectionPos.blockToSectionCoord(mc.player.getBlockX());
        int cz = SectionPos.blockToSectionCoord(mc.player.getBlockZ());
        for (int x = cx - radius; x <= cx + radius; x++) {
            for (int z = cz - radius; z <= cz + radius; z++) {
                LevelChunk chunk = mc.level.getChunkSource().getChunkNow(x, z);
                if (chunk != null) out.addAll(chunk.getBlockEntities().values());
            }
        }
        return out;
    }

    private static String signText(SignBlockEntity sign) {
        StringBuilder sb = new StringBuilder();
        for (SignText side : new SignText[]{sign.getFrontText(), sign.getBackText()}) {
            for (Component line : side.getMessages(false)) sb.append(line.getString()).append(' ');
        }
        return sb.toString().trim();
    }

    /** Текст табличек вплотную к блоку (по бокам и сверху). */
    static String signsAround(Minecraft mc, BlockPos pos) {
        StringBuilder sb = new StringBuilder();
        for (BlockPos p : new BlockPos[]{pos.north(), pos.south(), pos.east(), pos.west(), pos.above()}) {
            if (mc.level.getBlockEntity(p) instanceof SignBlockEntity s) sb.append(signText(s)).append(' ');
        }
        return sb.toString();
    }

    /** Голограммы прямо над сундуком: стойки для брони с именем или text display. */
    static String hologram(Minecraft mc, BlockPos pos) {
        StringBuilder sb = new StringBuilder();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (Math.abs(e.getX() - (pos.getX() + 0.5)) > 0.8 || Math.abs(e.getZ() - (pos.getZ() + 0.5)) > 0.8
                    || e.getY() < pos.getY() - 1.5 || e.getY() > pos.getY() + 3) continue;
            if (e instanceof Display.TextDisplay display && display.textRenderState() != null) {
                sb.append(display.textRenderState().text().getString()).append(' ');
            } else if (e.getCustomName() != null) {
                sb.append(e.getCustomName().getString()).append(' ');
            }
        }
        return sb.toString();
    }

    /** Ближайший контейнер, рядом с которым есть табличка с нужным текстом. */
    static BlockPos findLabelled(Minecraft mc, String label, int radius, Predicate<BlockPos> isContainer) {
        String needle = label.toLowerCase(Locale.ROOT);
        BlockPos best = null;
        for (BlockEntity be : blockEntities(mc, radius)) {
            BlockPos p = be.getBlockPos();
            if (!isContainer.test(p)) continue;
            if (!signsAround(mc, p).toLowerCase(Locale.ROOT).contains(needle)) continue;
            if (best == null || p.distSqr(mc.player.blockPosition()) < best.distSqr(mc.player.blockPosition())) best = p;
        }
        return best;
    }
}
