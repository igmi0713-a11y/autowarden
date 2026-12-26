package ru.autowarden;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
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

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.regex.Pattern;

/** Стейт-машина. 20 тиков = 1 секунда. */
public class Bot {
    enum State { IDLE, TO_STORAGE, TAKE_INVIS, DEPOSIT, TO_LOOT, DRINK, HOME, SEARCH, GOTO_CHEST, LOOT, RETREAT, DEAD }

    private final Config config;
    private final Navigator nav = new Navigator();
    private final Set<Item> kit = new HashSet<>();
    private final Map<BlockPos, Long> opensAt = new HashMap<>();
    private final Map<BlockPos, Long> skipUntil = new HashMap<>();

    private State state = State.IDLE;
    private int ticks, step, clicks, looted, pvpTicks, tries, arrivedAt;
    private boolean firstTravel;
    private BlockPos target;
    private ClientLevel levelBefore;
    private Vec3 posBefore;
    private Minecraft mc;

    Bot(Config config) {
        this.config = config;
    }

    boolean running() {
        return state != State.IDLE;
    }

    void start(Minecraft client) {
        mc = client;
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
        opensAt.clear();
        skipUntil.clear();
        looted = 0;
        pvpTicks = 0;
        firstTravel = true;
        say("запущен");
        set(State.TO_STORAGE);
    }

    void stop(String reason) {
        if (!running()) return;
        state = State.IDLE;
        releaseAll();
        say(reason);
    }

    private void releaseAll() {
        nav.stop();
        Navigator.hold(mc.options.keyUse, false);
    }

    void onChat(String text) {
        if (running() && Pattern.compile(config.combatRegex).matcher(text).find()) pvpTicks = config.pvpSeconds * 20;
    }

    private void set(State next) {
        nav.stop();
        state = next;
        ticks = 0;
        step = 0;
        clicks = 0;
        tries = 0;
        target = next == State.RETREAT || next == State.LOOT || next == State.GOTO_CHEST ? target : null;
    }

    private void say(String text) {
        if (mc != null && mc.player != null) mc.player.sendSystemMessage(Component.literal("[AutoWarden] " + text));
    }

    void tick(Minecraft client) {
        mc = client;
        if (!running() || mc.player == null || mc.level == null) return;
        if (mc.gui.screen() instanceof ConfigScreen) { releaseAll(); return; }   // меню = пауза
        LocalPlayer player = mc.player;
        ticks++;
        if (pvpTicks > 0) pvpTicks--;
        if (player.hurtTime > 0) pvpTicks = config.pvpSeconds * 20;

        if (player.isDeadOrDying() && state != State.DEAD) {
            releaseAll();
            set(State.DEAD);
        }

        switch (state) {
            case DEAD -> {
                if (ticks == 20 || (ticks > 20 && ticks % 60 == 0 && player.isDeadOrDying())) player.respawn();
                if (ticks > 80 && !player.isDeadOrDying()) {
                    pvpTicks = 0;
                    set(State.TO_LOOT);          // нет зелья: DRINK отправит на склад
                } else if (ticks > 400) stop("не получилось возродиться");
            }
            case TO_STORAGE -> anarchy(config.storageAnarchy,
                    config.storageHome.isEmpty() ? State.TAKE_INVIS : null);
            case TO_LOOT -> anarchy(config.lootAnarchy, State.DRINK);
            case TAKE_INVIS -> takeInvis();
            case DEPOSIT -> deposit();
            case DRINK -> drink();
            case HOME -> home(config.wardenHome, State.SEARCH);
            case SEARCH -> search();
            case GOTO_CHEST -> gotoChest();
            case LOOT -> loot();
            case RETREAT -> retreat();
            default -> { }
        }
    }

    // ---------- команды сервера ----------

    private void command(String cmd) {
        levelBefore = mc.level;
        posBefore = mc.player.position();
        arrivedAt = -1;
        ticks = 0;
        mc.player.connection.sendCommand(cmd);
    }

    private boolean arrived() {
        return mc.level != levelBefore || mc.player.position().distanceToSqr(posBefore) > 100;
    }

    /** next == null: после перехода на склад нужен ещё /home склада. */
    private void anarchy(String name, State next) {
        String cmd = String.format(config.anarchyCommand, name);
        if (step == 0) {
            if (mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
            if (ticks >= 20) { command(cmd); step = 1; }
            return;
        }
        if (step == 1) {
            if (arrived()) { step = 2; ticks = 0; }
            else if (ticks > 300) {
                // на старте ты мог уже быть на этой анархии, тогда смены мира не будет
                if (firstTravel || config.storageAnarchy.equals(config.lootAnarchy)) { step = 2; ticks = 0; }
                else if (++tries < 3) command(cmd);
                else stop("не смог перейти на анархию " + name);
            }
            return;
        }
        if (step == 2) {
            if (ticks < 80) return;               // прогрузка и кулдаун команд
            firstTravel = false;
            if (next != null) { set(next); return; }
            command(String.format(config.homeCommand, config.storageHome));
            step = 3;
            return;
        }
        waitTeleport(State.TAKE_INVIS);
    }

    private void home(String name, State next) {
        if (step == 0) {
            if (!name.isEmpty()) command(String.format(config.homeCommand, name));
            else { set(next); return; }
            step = 3;
            return;
        }
        waitTeleport(next);
    }

    private void waitTeleport(State next) {
        if (arrivedAt < 0 && arrived()) arrivedAt = ticks;
        if ((arrivedAt >= 0 && ticks - arrivedAt > 60) || ticks > 240) set(next);
    }

    // ---------- контейнеры ----------

    private boolean isStorage(BlockPos p) {
        return mc.level.getBlockEntity(p) instanceof RandomizableContainerBlockEntity;
    }

    /** Дойти и открыть. true, когда меню открыто. Неудача навигации увеличивает tries. */
    private boolean openAt(BlockPos pos) {
        LocalPlayer player = mc.player;
        if (player.containerMenu != player.inventoryMenu) { nav.stop(); return true; }
        Navigator.Status status = nav.toBlock(pos);
        if (status == Navigator.Status.FAILED) tries++;
        if (status == Navigator.Status.ARRIVED && ticks % 20 == 0) {
            Vec3 d = Vec3.atCenterOf(pos).subtract(player.getEyePosition(1f));
            player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
            player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
            var hit = nav.sight(player.getEyePosition(1f), pos);
            if (hit != null) {
                mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit);
                player.swing(InteractionHand.MAIN_HAND);
            }
        }
        return false;
    }

    private BlockPos labelled(String label) {
        BlockPos p = World.findLabelled(mc, label, config.scanChunks, this::isStorage);
        if (p == null && ticks > 300) stop("не найден сундук с табличкой «" + label + "»");
        return p;
    }

    // ---------- склад ----------

    private void takeInvis() {
        if (findPotion() >= 0) {
            if (mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
            set(State.DEPOSIT);
            return;
        }
        if (target == null) { target = labelled(config.invisSign); return; }
        if (ticks > 900 || tries > 2) { stop("не смог взять инвиз"); return; }
        if (!openAt(target) || ticks % 20 != 0) return;
        AbstractContainerMenu menu = mc.player.containerMenu;
        for (int i = 0; i < menu.slots.size() - 36; i++) {
            if (isInvis(menu.slots.get(i).getItem())) {
                if (++clicks > 3) stop("зелье не переносится, инвентарь полон?");
                else click(menu, i, 0, ContainerInput.QUICK_MOVE);
                return;                           // проверим на следующем заходе
            }
        }
        stop("в сундуке нет зелья невидимости");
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

    private boolean isLoot(ItemStack s) {
        return !s.isEmpty() && !isInvis(s) && !kit.contains(s.getItem());
    }

    private void deposit() {
        LocalPlayer player = mc.player;
        boolean hasLoot = false;
        for (int i = 0; i < 36; i++) hasLoot |= isLoot(player.getInventory().getItem(i));
        if (!hasLoot) {
            if (player.containerMenu != player.inventoryMenu) player.closeContainer();
            looted = 0;
            set(State.TO_LOOT);
            return;
        }
        if (target == null) { target = labelled(config.lootSign); return; }
        if (ticks > 1200 || tries > 2) { stop("не смог сложить лут"); return; }
        if (!openAt(target) || ticks % 4 != 0) return;
        AbstractContainerMenu menu = player.containerMenu;
        for (int i = menu.slots.size() - 36; i < menu.slots.size(); i++) {
            if (isLoot(menu.slots.get(i).getItem())) {
                if (++clicks > 80) stop("сундук для лута полон");
                else click(menu, i, 0, ContainerInput.QUICK_MOVE);
                return;
            }
        }
    }

    private void click(AbstractContainerMenu menu, int slot, int button, ContainerInput input) {
        mc.gameMode.handleContainerInput(menu.containerId, slot, button, input, mc.player);
    }

    // ---------- инвиз (только на анархии лутания) ----------

    private void drink() {
        LocalPlayer player = mc.player;
        MobEffectInstance active = player.getEffect(MobEffects.INVISIBILITY);
        if (active != null && (active.isInfiniteDuration() || active.getDuration() > 1200)) {
            Navigator.hold(mc.options.keyUse, false);
            set(State.HOME);
            return;
        }
        if (ticks < 10) return;
        if (player.containerMenu != player.inventoryMenu) { player.closeContainer(); return; }
        int slot = findPotion();
        if (slot < 0) {
            Navigator.hold(mc.options.keyUse, false);
            say("зелья нет, иду на склад");
            set(State.TO_STORAGE);
            return;
        }
        if (slot > 8) {
            if (ticks % 20 == 0) click(player.inventoryMenu, slot, 8, ContainerInput.SWAP);
            return;
        }
        if (mc.gui.screen() != null) return;          // при открытом экране не пьётся
        player.getInventory().setSelectedSlot(slot);
        Navigator.hold(mc.options.keyUse, true);
        if (!player.isUsingItem() && ticks % 10 == 0) mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
        if (ticks > 200) stop("не получилось выпить зелье");
    }

    // ---------- лутание ----------

    private boolean isLootChest(BlockPos p) {
        if (!mc.level.getBlockState(p).is(Blocks.CHEST)) return false;
        String marks = World.signsAround(mc, p) + " " + World.hologram(mc, p);
        return !Pattern.compile(config.ignoreRegex).matcher(marks).find();
    }

    /** Секунды до открытия: по голограмме, иначе по памяти, иначе 0. */
    private int secondsLeft(BlockPos p) {
        long now = System.currentTimeMillis();
        OptionalInt seen = TimerText.parse(World.hologram(mc, p));
        if (seen.isPresent()) {
            opensAt.put(p.immutable(), now + seen.getAsInt() * 1000L);
            return seen.getAsInt();
        }
        Long at = opensAt.get(p);
        return at == null ? 0 : (int) Math.max(0, (at - now + 999) / 1000);
    }

    private void skip(BlockPos p, int seconds) {
        skipUntil.put(p.immutable(), System.currentTimeMillis() + seconds * 1000L);
        opensAt.remove(p);
    }

    private void search() {
        if (mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
        if (looted >= config.chestLimit) { target = mc.player.blockPosition(); set(State.RETREAT); return; }
        MobEffectInstance invis = mc.player.getEffect(MobEffects.INVISIBILITY);
        if (invis == null && findPotion() >= 0) { set(State.DRINK); return; }   // эффект кончился
        if (ticks % 10 != 0) return;

        Set<BlockPos> candidates = new HashSet<>(opensAt.keySet());   // помним и дальние
        for (BlockEntity be : World.blockEntities(mc, config.scanChunks)) candidates.add(be.getBlockPos());

        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        for (BlockPos p : candidates) {
            if (skipUntil.getOrDefault(p, 0L) > System.currentTimeMillis()) continue;
            boolean loaded = mc.level.hasChunkAt(p);
            if (loaded && !isLootChest(p)) continue;
            int left = secondsLeft(p);
            if (left > 60) { opensAt.remove(p); continue; }   // игнор
            if (left > 10) continue;                          // запомнили, вернёмся
            double score = Math.sqrt(p.distSqr(mc.player.blockPosition())) + left * 4;
            if (score < bestScore) { bestScore = score; best = p; }
        }
        if (best != null) {
            target = best.immutable();
            set(State.GOTO_CHEST);
        } else if (looted > 0 && ticks > 1200) {
            looted = config.chestLimit;
        } else if (ticks > 2400) {
            say("сундуков не видно, повторяю /home");
            set(State.HOME);
        }
    }

    private void gotoChest() {
        boolean loaded = mc.level.hasChunkAt(target);
        if (ticks > 1200 || (loaded && !isLootChest(target))) { skip(target, 120); set(State.SEARCH); return; }
        int left = secondsLeft(target);
        if (left > 10) { set(State.SEARCH); return; }
        Navigator.Status status = nav.toBlock(target);
        if (status == Navigator.Status.FAILED) {
            say("не могу дойти до сундука, пропускаю");
            skip(target, 120);
            set(State.SEARCH);
        } else if (status == Navigator.Status.ARRIVED && left == 0) {
            set(State.LOOT);                                  // иначе стоим и ждём
        }
    }

    private void loot() {
        LocalPlayer player = mc.player;
        if (player.containerMenu == player.inventoryMenu) {
            if (step == 1) { done(); return; }
            if (ticks > 120 || tries > 0) { skip(target, 60); set(State.SEARCH); return; }
            openAt(target);
            return;
        }
        if (step == 0) {
            if (mc.gui.screen() != null
                    && Pattern.compile(config.ignoreRegex).matcher(mc.gui.screen().getTitle().getString()).find()) {
                player.closeContainer();
                skip(target, 3600);
                set(State.SEARCH);
                return;
            }
            step = 1;
            ticks = 0;
        }
        if (ticks < 10 || ticks % 3 != 0) return;             // ждём содержимое от сервера
        AbstractContainerMenu menu = player.containerMenu;
        for (int i = 0; i < menu.slots.size() - 36; i++) {
            if (!menu.slots.get(i).getItem().isEmpty() && clicks < 80) {
                clicks++;
                click(menu, i, 0, ContainerInput.QUICK_MOVE);
                return;
            }
        }
        if (ticks >= 30) done();
    }

    private void done() {
        if (mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
        skip(target, 300);
        looted++;
        say("сундук " + looted + "/" + config.chestLimit);
        if (mc.player.getInventory().getFreeSlot() < 0) looted = config.chestLimit;
        set(State.SEARCH);
    }

    private void retreat() {
        if (ticks == 1) pvpTicks = Math.max(pvpTicks, config.pvpSeconds * 20);
        if (pvpTicks == 0) { set(State.TO_STORAGE); return; }
        if (step == 0 && nav.flee(target) != Navigator.Status.MOVING) step = 1;   // дошли, ждём
    }
}
