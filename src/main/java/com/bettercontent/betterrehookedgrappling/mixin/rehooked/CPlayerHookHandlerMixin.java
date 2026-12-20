package com.bettercontent.betterrehookedgrappling.mixin.rehooked;

import com.bettercontent.betterrehookedgrappling.compat.rehooked.RehookedIntroHookBehaviors;
import com.bettercontent.betterrehookedgrappling.compat.rehooked.RehookedMobGrappling;
import com.bettercontent.betterrehookedgrappling.compat.rehooked.RehookedMobTarget;
import com.oe.rehooked.entities.hook.HookEntity;
import com.oe.rehooked.handlers.hook.client.CPlayerHookHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CPlayerHookHandler.class, remap = false)
public abstract class CPlayerHookHandlerMixin {
    @Unique
    private long betterContent$ratchetPullTicks;

    // ReHooked computes local movement independently of the server's move vector.
    @Inject(method = "update", at = @At("RETURN"), require = 1)
    private void betterContent$predictMobPull(final CallbackInfo ci) {
        final CPlayerHookHandler handler = (CPlayerHookHandler) (Object) this;
        if (handler.getHooks().stream().noneMatch(hook -> hook.getState() == HookEntity.State.PULLING
                && ((RehookedMobTarget) hook).betterContent$getMobTargetId() >= 0)) {
            betterContent$ratchetPullTicks = 0L;
            return;
        }
        RehookedMobGrappling.updateMobPull(handler);
        RehookedIntroHookBehaviors.applyClimbingVineLoss(handler);
        RehookedIntroHookBehaviors.applySoapGuidance(handler);
        RehookedIntroHookBehaviors.applyRatchetCadence(handler, betterContent$ratchetPullTicks++);
    }
}
