package ru.autowarden;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

/** Стейт-машина. Все задержки в тиках (20 тиков = 1 секунда). */
public class Bot {
    enum State { IDLE, TO_STORAGE, TAKE_INVIS, DRINK, DEPOSIT, TO_LOOT, SEARCH, GOTO_CHEST, LOOT, RETREAT, DEAD }

    private final Config config;
    private final BaritoneAdapter baritone;
    private final ChestTimers timers = new ChestTimers();
    private final Set<Item> kit = new HashSet<>();   // что было на старте, это не сдаём

    private State state = State.IDLE;
    private int ticks, step, clicks, looted, pvpTicks, stuckTicks, stucks;
    private BlockPos target;
    private Vec3 lastPos = Vec3.ZERO;
    private ClientLevel levelBefore;
    private Vec3 posBefore;
    private int arrivedAt = -1;
    private Minecraft mc;

    Bot(Config config, BaritoneAdapter baritone) {
        this.config = config;
        this.baritone = baritone;
    }

    boolean running() {
        return state != State.IDLE;
    }

    void start(Minecraft mc) {
        this.mc = mc;
        if (mc.player == null) return;
        if (config.storageAnarchy.isEmpty() || config.lootAnarchy.isEmpty()) {
            say("укажи обе анархии");
            return;
        }
        kit.clear();
        for (int i = 0; i < 36; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (!s.isEmpty()) kit.add(s.getItem());
        }
        timers.clear();
        looted = 0;
        pvpTicks = 0;
        baritone.applySettings();
        say("запущен");
        set(State.TO_STORAGE);
    }

    void stop(String reason) {
        if (!running()) return;
        state = State.IDLE;
        if (mc != null) mc.options.keyUse.setDown(false);
        baritone.stop();
        baritone.restoreSettings();
        say(reason);
    }

    void onChat(String text) {
        if (running() && Pattern.compile(config.combatRegex).matcher(text).find()) pvpTicks = config.pvpSeconds * 20;
    }

    private void set(State next) {
        state = next;
        ticks = 0;
        step = 0;
        clicks = 0;
        stuckTicks = 0;
        stucks = 0;
    }

    private void say(String text) {
        if (mc != null && mc.player != null) mc.player.sendSystemMessage(Component.literal("[AutoWarden] " + text));
    }

    void tick(Minecraft client) {
        mc = client;
        if (!running()) return;
        if (mc.player == null || mc.level == null) return;   // смена сервера
        LocalPlayer player = mc.player;
        ticks++;
        if (pvpTicks > 0) pvpTicks--;
        if (player.hurtTime > 0) pvpTicks = config.pvpSeconds * 20;

        if (player.isDeadOrDying() && state != State.DEAD) {
            baritone.stop();
            mc.options.keyUse.setDown(false);
            set(State.DEAD);
        }

        switch (state) {
            case DEAD -> {
                if (ticks == 20) player.respawn();
                if (ticks > 80 && !player.isDeadOrDying()) {
                    pvpTicks = 0;
                    looted = 0;
                    set(State.TO_STORAGE);       // инвиз лежит на складе
                } else if (ticks > 200) stop("не получилось возродиться");
            }
            case TO_STORAGE -> travel(config.storageAnarchy, config.storageHome, State.TAKE_INVIS);
            case TO_LOOT -> travel(config.lootAnarchy, config.wardenHome, State.SEARCH);
            case TAKE_INVIS -> takeInvis();
            case DRINK -> drink();
            case DEPOSIT -> deposit();
            case SEARCH -> search();
            case GOTO_CHEST -> gotoChest();
            case LOOT -> loot();
            case RETREAT -> retreat();
            default -> { }
        }
    }

    // ---------- переходы между анархиями ----------

    private void travel(String anarchy, String home, State next) {
        switch (step) {
            case 0 -> {
                baritone.stop();
                if (mc.gui.screen() != null) mc.player.closeContainer();
                if (ticks >= 20) command(String.format(config.anarchyCommand, anarchy), 1);
            }
            case 1 -> {          // ждём смену мира; если уже были на этой анархии, выходим по таймауту
                if (arrived() || ticks > 200) { step = 2; ticks = 0; }
            }
            case 2 -> {
                if (ticks < 80) return;          // прогрузка чанков и кулдаун команд
                if (home.isEmpty()) set(next);
                else command(String.format(config.homeCommand, home), 3);
            }
            case 3 -> {          // телепорт /home бывает с задержкой
                if (arrived() && arrivedAt < 0) arrivedAt = ticks;
                if ((arrivedAt >= 0 && ticks - arrivedAt > 60) || ticks > 240) set(next);
            }
        }
    }

    private void command(String cmd, int nextStep) {
        levelBefore = mc.level;
        posBefore = mc.player.position();
        arrivedAt = -1;
        mc.player.connection.sendCommand(cmd);
        step = nextStep;
        ticks = 0;
    }

    private boolean arrived() {
        return mc.level != levelBefore || mc.player.position().distanceToSqr(posBefore) > 100;
    }

    // ---------- склад ----------

    private boolean isStorage(BlockPos p) {
        return mc.level.getBlockEntity(p) instanceof RandomizableContainerBlockEntity;
    }

    /** Дойти и открыть. true, когда меню контейнера открыто. */
    private boolean openAt(BlockPos pos) {
        LocalPlayer player = mc.player;
        if (player.containerMenu != player.inventoryMenu) return true;
        if (player.getEyePosition(1f).distanceTo(Vec3.atCenterOf(pos)) > 4.0) {
            if (!baritone.busy()) baritone.near(pos, 2);
            antiStuck(pos);
        } else {
            baritone.stop();
            if (ticks % 20 == 0) {
                Vec3 d = Vec3.atCenterOf(pos).subtract(player.getEyePosition(1f));
                player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
                player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
                Direction face = Direction.getApproximateNearest(-d.x, -d.y, -d.z);
                mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false));
            }
        }
        return false;
    }

    private void takeInvis() {
        if (mc.player.hasEffect(MobEffects.INVISIBILITY)) { set(State.DEPOSIT); return; }
        if (findPotion() >= 0) { set(State.DRINK); return; }
        if (target == null || step == 0) {
            target = World.findLabelled(mc, config.invisSign, config.scanChunks, this::isStorage);
            if (target == null) {
                if (ticks > 200) stop("не найден сундук с табличкой «" + config.invisSign + "»");
                return;
            }
            step = 1;
        }
        if (ticks > 600) { stop("не смог взять инвиз"); return; }
        if (!openAt(target)) return;
        AbstractContainerMenu menu = mc.player.containerMenu;
        if (ticks % 10 != 0) return;
        for (int i = 0; i < menu.slots.size() - 36; i++) {
            if (isInvis(menu.slots.get(i).getItem())) {
                click(menu, i, 0, ContainerInput.QUICK_MOVE);
                mc.player.closeContainer();
                return;
            }
        }
        if (++clicks > 3) stop("в сундуке нет зелья невидимости");
    }

    private static boolean isInvis(ItemStack stack) {
        if (!stack.is(Items.POTION)) return false;          // только пьющееся
        PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null) return false;
        for (MobEffectInstance e : contents.getAllEffects()) {
            if (e.getEffect().equals(MobEffects.INVISIBILITY)) return true;
        }
        return false;
    }

    private int findPotion() {
        for (int i = 0; i < 36; i++) {
            if (isInvis(mc.player.getInventory().getItem(i))) return i;
        }
        return -1;
    }

    private void drink() {
        LocalPlayer player = mc.player;
        if (player.hasEffect(MobEffects.INVISIBILITY)) {
            mc.options.keyUse.setDown(false);
            set(State.DEPOSIT);
            return;
        }
        if (ticks < 10) return;
        if (player.containerMenu != player.inventoryMenu) { player.closeContainer(); return; }
        int slot = findPotion();
        if (slot < 0) { mc.options.keyUse.setDown(false); set(State.TAKE_INVIS); return; }
        if (slot > 8) {
            if (ticks % 10 == 0) click(player.inventoryMenu, slot, 8, ContainerInput.SWAP);   // слоты 9..35 совпадают
            return;
        }
        player.getInventory().setSelectedSlot(slot);
        mc.options.keyUse.setDown(true);
        if (ticks > 200) stop("не получилось выпить зелье");
    }

    private void deposit() {
        LocalPlayer player = mc.player;
        boolean hasLoot = false;
        for (int i = 0; i < 36; i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (!s.isEmpty() && !kit.contains(s.getItem())) hasLoot = true;
        }
        if (!hasLoot) {
            if (player.containerMenu != player.inventoryMenu) player.closeContainer();
            looted = 0;
            set(State.TO_LOOT);
            return;
        }
        if (step == 0) {
            target = World.findLabelled(mc, config.lootSign, config.scanChunks, this::isStorage);
            if (target == null) {
                if (ticks > 200) stop("не найден сундук с табличкой «" + config.lootSign + "»");
                return;
            }
            step = 1;
        }
        if (ticks > 1200) { stop("не смог сложить лут (сундук полон?)"); return; }
        if (!openAt(target) || ticks % 4 != 0) return;
        AbstractContainerMenu menu = player.containerMenu;
        for (int i = menu.slots.size() - 36; i < menu.slots.size(); i++) {
            ItemStack s = menu.slots.get(i).getItem();
            if (!s.isEmpty() && !kit.contains(s.getItem())) {
                if (++clicks > 80) stop("сундук для лута полон");
                else click(menu, i, 0, ContainerInput.QUICK_MOVE);
                return;
            }
        }
    }

    private void click(AbstractContainerMenu menu, int slot, int button, ContainerInput input) {
        mc.gameMode.handleContainerInput(menu.containerId, slot, button, input, mc.player);
    }

    // ---------- лутание ----------

    private boolean isLootChest(BlockPos p) {
        if (!mc.level.getBlockState(p).is(Blocks.CHEST)) return false;   // без эндер/ловушек/медных
        String marks = World.signsAround(mc, p) + " " + World.hologram(mc, p);
        return !Pattern.compile(config.ignoreRegex).matcher(marks).find();
    }

    private void search() {
        if (mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
        if (looted >= config.chestLimit) { target = mc.player.blockPosition(); set(State.RETREAT); return; }
        if (ticks % 10 != 0) return;

        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        for (BlockEntity be : World.blockEntities(mc, config.scanChunks)) {
            BlockPos p = be.getBlockPos();
            if (timers.skipped(p) || !isLootChest(p)) continue;
            int left = timers.secondsLeft(p, World.hologram(mc, p));
            if (left > 10) continue;     // 10..60: запомнили и вернёмся; >60: игнор
            double score = Math.sqrt(p.distSqr(mc.player.blockPosition())) + left * 4;
            if (score < bestScore) { bestScore = score; best = p; }
        }
        if (best != null) {
            target = best;
            set(State.GOTO_CHEST);
        } else if (looted > 0 && ticks > 1200) {
            looted = config.chestLimit;          // минуту пусто: идём сдавать то, что есть
        }
    }

    private void gotoChest() {
        if (!isLootChest(target) || ticks > 900) { timers.skip(target, 120); set(State.SEARCH); return; }
        int left = timers.secondsLeft(target, World.hologram(mc, target));
        if (left > 10) { set(State.SEARCH); return; }
        if (mc.player.getEyePosition(1f).distanceTo(Vec3.atCenterOf(target)) > 3.5) {
            if (!baritone.busy()) baritone.near(target, 2);
            antiStuck(target);
        } else {
            baritone.stop();
            if (left == 0) set(State.LOOT);     // иначе стоим рядом и ждём
        }
    }

    private void loot() {
        LocalPlayer player = mc.player;
        if (player.containerMenu == player.inventoryMenu) {
            if (step == 1) { done(); return; }      // сервер сам закрыл
            if (ticks > 100) { timers.skip(target, 120); set(State.SEARCH); return; }
            openAt(target);
            return;
        }
        if (step == 0) {
            if (mc.gui.screen() != null
                    && Pattern.compile(config.ignoreRegex).matcher(mc.gui.screen().getTitle().getString()).find()) {
                player.closeContainer();
                timers.skip(target, 3600);
                set(State.SEARCH);
                return;
            }
            step = 1;
            ticks = 0;
        }
        if (ticks < 6 || ticks % 3 != 0) return;     // ждём пакет с содержимым
        AbstractContainerMenu menu = player.containerMenu;
        for (int i = 0; i < menu.slots.size() - 36; i++) {
            if (!menu.slots.get(i).getItem().isEmpty() && clicks < 80) {
                clicks++;
                click(menu, i, 0, ContainerInput.QUICK_MOVE);
                return;
            }
        }
        if (ticks >= 20) done();
    }

    private void done() {
        if (mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
        timers.skip(target, 300);
        looted++;
        say("сундук " + looted + "/" + config.chestLimit);
        if (mc.player.getInventory().getFreeSlot() < 0) looted = config.chestLimit;
        set(State.SEARCH);
    }

    private void retreat() {
        if (step == 0) {
            pvpTicks = Math.max(pvpTicks, config.pvpSeconds * 20);
            baritone.runAway(target, 40);
            step = 1;
        }
        if (pvpTicks == 0) { baritone.stop(); set(State.TO_STORAGE); }
    }

    // ---------- анти-застревание ----------

    private void antiStuck(BlockPos goal) {
        LocalPlayer player = mc.player;
        if (++stuckTicks < 60) return;
        stuckTicks = 0;
        if (player.position().distanceToSqr(lastPos) < 1.0) {
            stucks++;
            if (player.onGround()) player.jumpFromGround();
            baritone.stop();
            BlockPos vine = goal.getY() < player.getBlockY() - 2 ? findVine() : null;
            baritone.near(vine != null ? vine : goal, vine != null ? 0 : 2);
            if (stucks >= 4) {
                timers.skip(goal, 120);
                if (state == State.GOTO_CHEST) set(State.SEARCH);
                else stop("застрял по пути к сундуку склада");
            }
        }
        lastPos = player.position();
    }

    /** Голубая (вьющаяся) лоза или плакучая лоза рядом. */
    private BlockPos findVine() {
        BlockPos at = mc.player.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-5, -3, -5), at.offset(5, 0, 5))) {
            var s = mc.level.getBlockState(p);
            if (s.is(Blocks.TWISTING_VINES) || s.is(Blocks.TWISTING_VINES_PLANT)
                    || s.is(Blocks.WEEPING_VINES) || s.is(Blocks.WEEPING_VINES_PLANT)) return p.immutable();
        }
        return null;
    }
}
