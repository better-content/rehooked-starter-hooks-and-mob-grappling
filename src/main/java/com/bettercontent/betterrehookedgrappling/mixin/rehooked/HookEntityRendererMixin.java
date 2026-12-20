package com.bettercontent.betterrehookedgrappling.mixin.rehooked;

import com.bettercontent.betterrehookedgrappling.client.IntroHookModels;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.oe.rehooked.entities.hook.HookEntity;
import com.oe.rehooked.entities.hook.HookEntityRenderer;
import com.oe.rehooked.utils.PositionHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leave ReHooked in charge of visibility, chain eligibility and all non-prototype hooks. */
@Mixin(value = HookEntityRenderer.class, remap = false)
public abstract class HookEntityRendererMixin {
    @Inject(method = "handleHook", at = @At("HEAD"), cancellable = true, require = 1)
    private void betterContent$head(final HookEntity hook, final float yaw, final float partialTick,
            final PoseStack poses, final MultiBufferSource buffers, final int light, final CallbackInfo ci) {
        final BakedModel model = IntroHookModels.lookup(hook.getHookType(), false);
        if (model == null) return;
        final Vec3 back = new Vec3(hook.getShotDirection()).normalize().reverse();
        if (back.lengthSqr() == 0) return;
        final var bounds = hook.getBoundingBox();
        poses.pushPose();
        try {
            // Same one-model-unit to projectile bounding box scale as ReHooked.
            poses.scale((float) bounds.getXsize(), (float) bounds.getYsize(), (float) bounds.getZsize());
            poses.mulPose(betterContent$orient(back));
            poses.translate(-0.5, -0.5, -0.5);
            betterContent$draw(model, poses, buffers.getBuffer(Sheets.cutoutBlockSheet()), light);
        } finally {
            poses.popPose();
        }
        ci.cancel();
    }

    @Inject(method = "handleChain", at = @At("HEAD"), cancellable = true, require = 1)
    private void betterContent$line(final HookEntity hook, final float yaw, final float partialTick,
            final PoseStack poses, final MultiBufferSource buffers, final int light, final CallbackInfo ci) {
        final BakedModel model = IntroHookModels.lookup(hook.getHookType(), true);
        if (model == null) return;
        final var owner = hook.tryGetOwnerFromCachedId();
        if (owner == null) return;
        final var bounds = hook.getBoundingBox();
        // Attach inside the eye at the back of the model, even when the owner walks sideways.
        final Vec3 eye = new Vec3(hook.getShotDirection()).normalize().scale(-0.4)
                .multiply(bounds.getXsize(), bounds.getYsize(), bounds.getZsize());
        final Vec3 start = hook.getPosition(partialTick).add(eye);
        final Vec3 end = PositionHelper.getWaistPosition(owner).add(owner.getPosition(partialTick).subtract(owner.position()));
        final Vec3 span = end.subtract(start);
        final double length = span.length();
        if (!Double.isFinite(length) || length > 32) return;
        ci.cancel();
        if (length < 0.001) return;
        // Distribute the remainder evenly. Only the length changes, never the material thickness.
        final int count = (int) Math.ceil(length);
        final Vec3 step = span.scale(1.0 / count);
        final VertexConsumer vertices = buffers.getBuffer(Sheets.cutoutBlockSheet());
        poses.pushPose();
        try {
            poses.translate(eye.x, eye.y, eye.z);
            poses.mulPose(betterContent$orient(span.normalize()));
            poses.scale(1, (float) (length / count), 1);
            poses.translate(-0.5, 0, -0.5);
            for (int i = 0; i < count; i++) {
                final BlockPos pos = BlockPos.containing(start.add(step.scale(i + 0.5)));
                betterContent$draw(model, poses, vertices, LevelRenderer.getLightColor(hook.level(), pos));
                poses.translate(0, 1, 0);
            }
        } finally {
            poses.popPose();
        }
    }

    @Unique
    private static Quaternionf betterContent$orient(final Vec3 direction) {
        return new Quaternionf().rotationTo(0, 1, 0, (float) direction.x, (float) direction.y, (float) direction.z);
    }

    @Unique
    private static void betterContent$draw(final BakedModel model, final PoseStack poses,
            final VertexConsumer vertices, final int light) {
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(poses.last(), vertices,
                null, model, 1, 1, 1, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
    }
}
