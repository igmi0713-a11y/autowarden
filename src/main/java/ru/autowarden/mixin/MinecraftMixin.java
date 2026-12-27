package ru.autowarden.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.autowarden.Esp;

@Mixin(Minecraft.class)
public class MinecraftMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true, require = 0)
    private void killua$glow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (Esp.config != null && Esp.config.outlineEsp && entity instanceof Player
                && entity != ((Minecraft) (Object) this).player) cir.setReturnValue(true);
    }
}
