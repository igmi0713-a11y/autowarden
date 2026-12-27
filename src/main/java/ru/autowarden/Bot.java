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
    enum State { IDLE, TO_STORAGE, TAKE_INVIS, DEPOSIT, TO_LOOT, DRINK, HOME, CLEANUP, SEARCH, GOTO_CHEST, LOOT, RETREAT, DEAD }

    private final Config config;
    private final Navigator nav = new Navigator();
    private final Set<Item> kit = new HashSet<>();
    private final Map<BlockPos, Long> opensAt = new HashMap<>();
    private final Map<BlockPos, Long> skipUntil = new HashMap<>();

    private final Routes routes = new Routes(net.fabricmc.loader.api.FabricLoader.getInstance()
            .getConfigDir().resolve("autowarden-routes.txt"));
    private boolean learning;
    private final Explorer explorer = new Explorer();
    private BlockPos danger;                     // где видели вардена
    private State state = State.IDLE;
    private int ticks, step, clicks, looted, pvpTicks, tries, arrivedAt;
    private boolean firstTravel;
    private BlockPos target, anchor, base, saved;   // saved: один сундук с таймером
    private String lastCommand;
    private int lastUse;
    private ClientLevel levelBefore;
    private Vec3 posBefore;
    private Minecraft mc;

    Bot(Config config) {
        this.config = config;
        nav.routes = routes;
    }

    Camera camera() {
        return nav.camera;
    }

    boolean learning() {
        return learning;
    }

    void toggleLearning(Minecraft client) {
        mc = client;
        if (!learning) stop("остановлен");
        learning = !learning;
        if (!learning) routes.save();
        say(learning ? "обучение включено, бегай" : "обучение выключено, запомнено клеток: " + routes.size());
    }

    void forgetRoutes() {
        routes.clear();
        say("маршруты забыты");
    }

    private void record() {
        LocalPlayer p = mc.player;
        BlockPos at = BlockPos.containing(p.getX(), p.getY() + 0.05, p.getZ());
        Astar.Pos cell = new Astar.Pos(at.getX(), at.getY(), at.getZ());
        if (!Double.isNaN(nav.stand(cell)) && (p.onGround() || nav.climbable(cell))) routes.add(cell);
    }

    boolean running() {
        return state != State.IDLE;
    }

    void start(Minecraft client) {
        mc = client;
        if (mc.player == null) return;
        if (learning) toggleLearning(mc);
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
        base = null;
        saved = null;
        danger = null;
        explorer.reset();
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
        lastUse = -100;
        target = next == State.RETREAT || next == State.LOOT || next == State.GOTO_CHEST ? target : null;
    }

    private void say(String text) {
        if (mc != null && mc.player != null) mc.player.sendSystemMessage(Component.literal("[Killua] " + text));
    }

    void tick(Minecraft client) {
        mc = client;
        if (learning && mc.player != null && mc.level != null) record();
        if (!running() || mc.player == null || mc.level == null) return;
        if (mc.gui.screen() instanceof ConfigScreen) { releaseAll(); return; }   // меню = пауза
        LocalPlayer player = mc.player;
        ticks++;
        nav.camera.tick();
        if (pvpTicks > 0) pvpTicks--;
        if (player.hurtTime > 0) pvpTicks = config.pvpSeconds * 20;

        if (player.isDeadOrDying() && state != State.DEAD) {
            releaseAll();
            set(State.DEAD);
        }

        if (state == State.SEARCH) explorer.mark(player.getBlockX(), player.getBlockZ());
        boolean arena = state == State.SEARCH || state == State.GOTO_CHEST || state == State.LOOT || state == State.RETREAT;
        nav.zone(arena ? base : null, config.maxClimb, config.zoneRadius);
        if (avoidWarden()) return;

        if ((state == State.SEARCH || (state == State.GOTO_CHEST && !target.equals(saved))) && savedReady()) {
            say("таймер подходит, бегу к запомненному");
            target = saved;
            set(State.GOTO_CHEST);
        }

        switch (state) {
            case DEAD -> {
                if (ticks == 20 || (ticks > 20 && ticks % 60 == 0 && player.isDeadOrDying())) player.respawn();
                if (ticks > 80 && !player.isDeadOrDying()) {
                    pvpTicks = 0;
                    firstTravel = true;          // если уже на складе, смены мира не будет
                    danger = null;
                    base = null;
                    set(State.TO_STORAGE);
                } else if (ticks > 400) stop("не получилось возродиться");
            }
            case TO_STORAGE -> anarchy(config.storageAnarchy,
                    config.storageHome.isEmpty() ? State.TAKE_INVIS : null);
            case TO_LOOT -> anarchy(config.lootAnarchy, State.DRINK);
            case TAKE_INVIS -> takeInvis();
            case DEPOSIT -> deposit();
            case DRINK -> drink();
            case HOME -> home(config.wardenHome, State.CLEANUP);
            case CLEANUP -> cleanup();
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
        lastCommand = cmd;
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
            if (ticks >= 5) { command(cmd); step = 1; }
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
            if (ticks < 40) return;               // прогрузка и кулдаун команд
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
        if (arrivedAt < 0 && ticks == 120) mc.player.connection.sendCommand(lastCommand);
        if ((arrivedAt >= 0 && ticks - arrivedAt > 20) || ticks > 240) {
            if (next == State.CLEANUP) base = null;       // новая точка обхода после /home
            set(next);
        }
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
        if (status == Navigator.Status.ARRIVED) {
            Vec3 d = Vec3.atCenterOf(pos).subtract(player.getEyePosition(1f));
            nav.camera.look((float) Math.toDegrees(Math.atan2(-d.x, d.z)),
                    (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
            if (nav.camera.error() > 10) return false;          // сначала повернуться к сундуку
            if (ticks - lastUse < 6) return false;
            lastUse = ticks;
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

    private int countPotions() {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (isInvis(s)) n += s.getCount();
        }
        return n;
    }

    private void takeInvis() {
        boolean isOpen = mc.player.containerMenu != mc.player.inventoryMenu;
        if (!isOpen && countPotions() == 1) { set(State.DEPOSIT); return; }
        if (target == null) { target = labelled(config.invisSign); return; }
        if (ticks > 900 || tries > 2) { stop("не смог взять инвиз"); return; }
        if (!openAt(target) || ticks % 3 != 0) return;       // ждём подтверждения прошлого клика
        AbstractContainerMenu menu = mc.player.containerMenu;
        int chest = menu.slots.size() - 36;
        int[] view = new int[menu.slots.size()];
        boolean chestHasItems = false;
        for (int i = 0; i < view.length; i++) {
            ItemStack s = menu.slots.get(i).getItem();
            view[i] = s.isEmpty() ? 0 : isInvis(s) ? s.getCount() : -1;
            if (i < chest && !s.isEmpty()) chestHasItems = true;
        }
        if (!chestHasItems && countPotions() == 0 && menu.getCarried().isEmpty() && ++step < 5) return;  // ещё грузится
        ItemStack carried = menu.getCarried();
        Splitter.Click c = Splitter.next(view, chest, isInvis(carried) ? carried.getCount() : 0);
        if (c.kind() == Splitter.Kind.DONE) {
            mc.player.closeContainer();
            set(State.DEPOSIT);
            return;
        }
        if (c.kind() == Splitter.Kind.STUCK || ++clicks > 40) {
            stop("не получилось оставить 1 зелье (пустой сундук, нет места или сервер не даёт делить)");
            return;
        }
        switch (c.kind()) {
            case LEFT -> click(menu, c.slot(), 0, ContainerInput.PICKUP);
            case RIGHT -> click(menu, c.slot(), 1, ContainerInput.PICKUP);
            default -> click(menu, c.slot(), 0, ContainerInput.QUICK_MOVE);
        }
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
        return !s.isEmpty() && !isInvis(s) && (isHead(s) || !kit.contains(s.getItem()));
    }

    /** Головы мобов и игроков всегда уносим на склад, даже если были при старте. */
    private static boolean isHead(ItemStack s) {
        String id = s.getItem().getDescriptionId();
        return id.endsWith("_head") || id.endsWith("_skull");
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
        if (!openAt(target) || ticks % 2 != 0) return;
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
        if (ticks < 3) return;
        if (player.containerMenu != player.inventoryMenu) { player.closeContainer(); return; }
        int slot = findPotion();
        if (slot < 0) {
            Navigator.hold(mc.options.keyUse, false);
            say("зелья нет, иду на склад");
            set(State.TO_STORAGE);
            return;
        }
        if (slot != 8) {                              // зелье всегда пьём из 9-го слота
            if (ticks % 10 == 3) click(player.inventoryMenu, menuSlot(slot), 8, ContainerInput.SWAP);
            return;
        }
        if (mc.gui.screen() != null) return;          // при открытом экране не пьётся
        player.getInventory().setSelectedSlot(slot);
        Navigator.hold(mc.options.keyUse, true);
        if (!player.isUsingItem() && ticks % 10 == 0) mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
        if (ticks > 200) stop("не получилось выпить зелье");
    }

    /** Номер слота инвентаря -> номер слота в меню инвентаря. */
    private static int menuSlot(int slot) {
        return slot < 9 ? 36 + slot : slot;
    }

    /** После телепорта: выбросить пустую бутылочку и взять 1-й слот. */
    private void cleanup() {
        LocalPlayer player = mc.player;
        if (player.containerMenu != player.inventoryMenu) { player.closeContainer(); return; }
        if (step == 0) {
            for (int i = 8; i >= 0; i--) {
                if (player.getInventory().getItem(i).is(Items.GLASS_BOTTLE)) {
                    click(player.inventoryMenu, menuSlot(i), 0, ContainerInput.THROW);
                    break;
                }
            }
            step = 1;
            ticks = 0;
            return;
        }
        if (ticks < 3) return;
        player.getInventory().setSelectedSlot(0);
        set(State.SEARCH);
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
        if (p.equals(saved)) saved = null;
        skipUntil.put(p.immutable(), System.currentTimeMillis() + seconds * 1000L);
        opensAt.remove(p);
    }

    /** Варден ближе 20 блоков: бросаем всё и отходим на 32. */
    private boolean avoidWarden() {
        if (!config.fleeWarden || state != State.SEARCH && state != State.GOTO_CHEST && state != State.LOOT
                && state != State.RETREAT) {
            danger = null;
            return false;
        }
        BlockPos warden = null;
        double nearest = Double.MAX_VALUE;
        for (var e : mc.level.entitiesForRendering()) {
            if (!e.getType().getDescriptionId().equals("entity.minecraft.warden")) continue;
            double d = Math.sqrt(e.blockPosition().distSqr(mc.player.blockPosition()));
            if (d < nearest) { nearest = d; warden = e.blockPosition(); }
        }
        if (warden == null || nearest >= (danger == null ? 20 : 32)) {
            danger = null;
            return false;
        }
        if (danger == null) {
            say("рядом варден, ухожу");
            if (mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
            explorer.giveUp();
            if (state == State.GOTO_CHEST || state == State.LOOT) {
                skip(target, 45);
                set(State.SEARCH);
            }
            danger = warden;
        }
        if (Math.sqrt(warden.distSqr(danger)) > 6) danger = warden;   // варден сместился
        if (nav.flee(danger, 32) == Navigator.Status.FAILED) danger = danger.offset(5, 0, 5);
        return true;
    }

    private boolean savedReady() {
        if (saved == null) return false;
        if (nav.loaded(saved) && !isLootChest(saved)) { saved = null; return false; }
        int left = secondsLeft(saved);
        // 12 секунд; если бежать далеко, выходим чуть раньше
        return left <= Math.max(12, (int) (Math.sqrt(saved.distSqr(mc.player.blockPosition())) / 4));
    }

    private void remember(BlockPos p, int left) {
        if (saved != null) return;
        saved = p.immutable();
        say("запомнил сундук " + saved.toShortString() + ", осталось " + left + "с, ищу дальше");
    }

    private void search() {
        if (mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
        if (looted >= config.chestLimit) {
            target = mc.player.blockPosition();
            set(State.RETREAT);
            return;
        }
        MobEffectInstance invis = mc.player.getEffect(MobEffects.INVISIBILITY);
        if (invis == null && findPotion() >= 0) { set(State.DRINK); return; }
        if (base == null) base = mc.player.blockPosition();

        int radius = Math.max(config.scanChunks, 12);
        Set<BlockPos> candidates = new HashSet<>();
        if (saved != null) candidates.add(saved);
        for (BlockEntity be : World.blockEntities(mc, radius)) candidates.add(be.getBlockPos());

        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        int total = 0, marked = 0, late = 0, done = 0;
        for (BlockPos p : candidates) {
            if (!nav.inZone(p.below(3))) continue;
            boolean loaded = nav.loaded(p);
            if (loaded && !mc.level.getBlockState(p).is(Blocks.CHEST)) continue;
            total++;
            if (skipUntil.getOrDefault(p, 0L) > System.currentTimeMillis()) { done++; continue; }
            if (loaded && !isLootChest(p)) { marked++; continue; }
            int left = secondsLeft(p);
            if (left > 60) { opensAt.remove(p); late++; continue; }
            if (p.equals(saved)) {
                if (!savedReady()) continue;       // не стоим у него, ищем другие
            } else if (left > 12) {
                remember(p, left);
                continue;
            }
            double score = Math.sqrt(p.distSqr(mc.player.blockPosition())) + left * 4;
            if (score < bestScore) { bestScore = score; best = p; }
        }
        if (best != null) {
            target = best.immutable();
            say("бегу к сундуку " + target.toShortString());
            set(State.GOTO_CHEST);
            gotoChest();                          // в тот же тик, без паузы
            return;
        }
        if (ticks % 100 == 1) {
            say("сундуков " + total + ": метка " + marked + ", таймер>60с " + late + ", пропущены " + done);
        }
        if (looted > 0 && saved == null && ticks > 600) { looted = config.chestLimit; return; }

        // целей нет: идём туда, где давно не были
        Astar.Pos w = explorer.goal(base.getX(), base.getZ(), mc.player.getBlockX(), mc.player.getBlockY(),
                mc.player.getBlockZ(), routes.waypoints(base.getX(), base.getZ(), 112));
        if (w == null) return;
        if (nav.toward(new BlockPos(w.x(), w.y(), w.z())) == Navigator.Status.FAILED) explorer.giveUp();
    }

    private void gotoChest() {
        boolean loaded = nav.loaded(target);
        if (ticks > 1200 || (loaded && !isLootChest(target))) { skip(target, 120); set(State.SEARCH); return; }
        int left = secondsLeft(target);
        if (left > 60) { skip(target, Math.min(left - 60, 600)); set(State.SEARCH); return; }
        if (left > 12 && !target.equals(saved)) {   // к запомненному уже вышли, не разворачиваемся
            remember(target, left);
            if (!target.equals(saved)) skip(target, left - 12);   // память занята другим
            set(State.SEARCH);
            return;
        }
        Navigator.Status status = nav.toBlock(target);
        if (status == Navigator.Status.FAILED) {
            say("не дошёл до сундука " + target.toShortString() + ": " + nav.reason);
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
            if (ticks > 120 || tries > 0) { say("сундук НЕ открылся: " + target.toShortString()); skip(target, 60); set(State.SEARCH); return; }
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
        if (ticks % 2 != 0) return;
        AbstractContainerMenu menu = player.containerMenu;
        for (int i = 0; i < menu.slots.size() - 36; i++) {
            if (!menu.slots.get(i).getItem().isEmpty() && clicks < 80 && player.getInventory().getFreeSlot() >= 0) {
                clicks++;
                tries = 0;
                click(menu, i, 0, ContainerInput.QUICK_MOVE);
                return;
            }
        }
        if (clicks > 0 ? ++tries >= 2 : ticks >= 10) done();
    }

    private void done() {
        if (mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
        skip(target, 300);
        for (BlockPos side : new BlockPos[]{target.north(), target.south(), target.east(), target.west()}) {
            if (mc.level.getBlockState(side).is(Blocks.CHEST)) skip(side, 300);
        }
        looted++;
        say("открыл сундук " + looted + "/" + config.chestLimit + ", забрал стаков: " + clicks);
        if (mc.player.getInventory().getFreeSlot() < 0) looted = config.chestLimit;
        set(State.SEARCH);
        search();
    }

    private void retreat() {
        if (step == 0) {
            pvpTicks = Math.max(pvpTicks, config.pvpSeconds * 20);
            anchor = target;
            step = 1;
        }
        if (pvpTicks == 0) { set(State.TO_STORAGE); return; }
        Navigator.Status status = nav.flee(anchor, 20);
        if (status == Navigator.Status.ARRIVED) anchor = mc.player.blockPosition();
        else if (status == Navigator.Status.FAILED) anchor = anchor.offset(7, 0, 7);
    }
}
