package ru.autowarden.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.autowarden.Esp;

@Mixin(Entity.class)
public class EntityMixin {
    @Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true, require = 0)
    private void killua$color(CallbackInfoReturnable<Integer> cir) {
        if (Esp.config != null && Esp.config.outlineEsp && (Object) this instanceof Player) {
            cir.setReturnValue(Esp.config.outlineColor);
        }
    }
}
