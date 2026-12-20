package com.bettercontent.betterrehookedgrappling.mixin.rehooked;

import com.oe.rehooked.entities.hook.HookEntity;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A sparse flight accent, independent of ReHooked's mutually exclusive chain/particle links. */
@Mixin(value = HookEntity.class, remap = false)
public abstract class HookTrailMixin {
    @Inject(method = "tickShot", at = @At("HEAD"), require = 1)
    private void betterContent$flightAccent(final CallbackInfo ci) {
        final HookEntity hook = (HookEntity) (Object) this;
        if (!hook.level().isClientSide() || hook.tickCount % 5 != 0) return;
        final ParticleOptions particle = switch (hook.getHookType()) {
            case "soap_on_a_rope" -> ParticleTypes.BUBBLE_POP;
            case "block_and_tackle" -> ParticleTypes.ASH;
            case "grapnel_bundle" -> ParticleTypes.CRIT;
            case "climbing_vine" -> ParticleTypes.HAPPY_VILLAGER;
            case "ratchet_reel" -> ParticleTypes.ELECTRIC_SPARK;
            case "anglers_gaff" -> ParticleTypes.SPLASH;
            default -> null;
        };
        if (particle != null) {
            hook.level().addParticle(particle, hook.getX(), hook.getY(), hook.getZ(), 0, 0, 0);
        }
    }
}
