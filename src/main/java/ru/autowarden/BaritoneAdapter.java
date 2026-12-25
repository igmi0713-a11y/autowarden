package ru.autowarden;

import baritone.api.BaritoneAPI;
import baritone.api.IBaritone;
import baritone.api.Settings;
import baritone.api.pathing.goals.Goal;
import baritone.api.pathing.goals.GoalNear;
import baritone.api.pathing.goals.GoalRunAway;
import net.minecraft.core.BlockPos;

/** Единственный класс, который знает про Baritone. Свой форк подключается здесь. */
public class BaritoneAdapter {
    private boolean saved, oldBreak, oldPlace, oldParkour, oldVines, oldSprint;

    private IBaritone baritone() {
        return BaritoneAPI.getProvider().getPrimaryBaritone();
    }

    public void applySettings() {
        Settings s = BaritoneAPI.getSettings();
        if (!saved) {
            oldBreak = s.allowBreak.value;
            oldPlace = s.allowPlace.value;
            oldParkour = s.allowParkour.value;
            oldVines = s.allowVines.value;
            oldSprint = s.allowSprint.value;
            saved = true;
        }
        s.allowBreak.value = false;
        s.allowPlace.value = false;
        s.allowParkour.value = true;
        s.allowVines.value = true;
        s.allowSprint.value = true;
    }

    public void restoreSettings() {
        if (!saved) return;
        Settings s = BaritoneAPI.getSettings();
        s.allowBreak.value = oldBreak;
        s.allowPlace.value = oldPlace;
        s.allowParkour.value = oldParkour;
        s.allowVines.value = oldVines;
        s.allowSprint.value = oldSprint;
        saved = false;
    }

    public void near(BlockPos pos, int range) {
        go(new GoalNear(pos, range));
    }

    public void runAway(BlockPos from, int distance) {
        go(new GoalRunAway(distance, from));
    }

    private void go(Goal goal) {
        baritone().getCustomGoalProcess().setGoalAndPath(goal);
    }

    public boolean busy() {
        return baritone().getPathingBehavior().isPathing() || baritone().getCustomGoalProcess().isActive();
    }

    public void stop() {
        baritone().getPathingBehavior().cancelEverything();
    }
}
