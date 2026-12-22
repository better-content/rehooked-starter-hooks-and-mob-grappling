package com.bettercontent.betterrehookedgrappling.gametest;

import com.bettercontent.betterrehookedgrappling.ModMain;
import com.bettercontent.betterrehookedgrappling.compat.rehooked.IntroHookContent;
import com.bettercontent.betterrehookedgrappling.compat.rehooked.RehookedMobGrappling;
import com.bettercontent.betterrehookedgrappling.compat.rehooked.RehookedMobTarget;
import com.oe.rehooked.entities.ReHookedEntities;
import com.oe.rehooked.entities.hook.HookEntity;
import com.oe.rehooked.handlers.hook.def.IServerPlayerHookHandler;
import com.oe.rehooked.item.ReHookedItems;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.registries.ForgeRegistries;
import top.theillusivec4.curios.api.CuriosApi;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@PrefixGameTestTemplate(false)
public final class RehookedMobGrapplingGameTests {
    private RehookedMobGrapplingGameTests() {
    }

    @GameTest(templateNamespace = ModMain.MOD_ID, template = "empty", timeoutTicks = 100)
    public static void mobHitBeforeBlockCreatesAttachmentWithoutDamage(final GameTestHelper helper) {
        final TestShot shot = createShot(helper, 4.5D, 7, false);
        final float healthBefore = shot.mob().getHealth();

        shot.hook().tick();

        final RehookedMobTarget target = (RehookedMobTarget) shot.hook();
        if (target.betterContent$getMobTargetId() != shot.mob().getId()) {
            helper.fail("Expected the nearer mob to become the synchronized grapple target");
            return;
        }
        if (shot.hook().getState() != HookEntity.State.PULLING) {
            helper.fail("Expected a mob hit to enter ReHooked's pulling state");
            return;
        }
        if (shot.mob().getHealth() != healthBefore) {
            helper.fail("Mob grappling must not deal impact damage");
            return;
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = ModMain.MOD_ID, template = "empty", timeoutTicks = 100)
    public static void entityTypeConstructorDefinesMobTargetData(final GameTestHelper helper) {
        final HookEntity hook = new HookEntity(ReHookedEntities.HOOK_PROJECTILE.get(), helper.getLevel());
        final RehookedMobTarget target = (RehookedMobTarget) hook;
        if (target.betterContent$getMobTargetId() != -1) {
            helper.fail("A newly constructed hook must start without a mob grapple target");
            return;
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = ModMain.MOD_ID, template = "empty", timeoutTicks = 100)
    public static void freshReceivingHookTracksMobAttachmentAndRelease(final GameTestHelper helper) {
        final TestShot shot = createShot(helper, 4.5D, 7, false);
        final HookEntity receiver = new HookEntity(ReHookedEntities.HOOK_PROJECTILE.get(), helper.getLevel());
        final RehookedMobTarget target = (RehookedMobTarget) receiver;
        // Never call the receiver's target setter: lazy server-side registration can hide a missing slot.
        shot.hook().tick();
        final var attached = shot.hook().getEntityData().packDirty();
        if (attached == null) {
            helper.fail("Mob impact produced no synchronized data");
            return;
        }
        receiver.getEntityData().assignValues(attached);
        if (receiver.getState() != HookEntity.State.PULLING
                || target.betterContent$getMobTarget().orElse(null) != shot.mob()) {
            helper.fail("Fresh receiving hook did not resolve the synchronized mob");
            return;
        }
        shot.mob().discard();
        shot.hook().tick();
        final var released = shot.hook().getEntityData().packDirty();
        if (released == null) {
            helper.fail("Target removal produced no synchronized data");
            return;
        }
        receiver.getEntityData().assignValues(released);
        if (receiver.getState() != HookEntity.State.RETRACTING || target.betterContent$getMobTargetId() != -1) {
            helper.fail("Receiving hook retained stale attachment after target removal");
            return;
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = ModMain.MOD_ID, template = "empty", timeoutTicks = 100)
    public static void projectilePassableDynamicLeavesAreFirstBlockHit(final GameTestHelper helper) {
        final TestShot shot = createShot(helper, 9.0D, 0, false);
        final Block leaf = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("dynamictrees", "oak_leaves"));
        if (leaf == null || leaf == Blocks.AIR) {
            helper.fail("Pinned Dynamic Trees oak leaves must be loaded in the native fixture");
            return;
        }
        final BlockPos leafPos = new BlockPos(4, 3, 1);
        helper.setBlock(leafPos, leaf.defaultBlockState());
        helper.setBlock(new BlockPos(6, 3, 1), Blocks.STONE);
        final BlockPos absoluteLeafPos = helper.absolutePos(leafPos);
        final var state = helper.getLevel().getBlockState(absoluteLeafPos);
        if (!state.is(BlockTags.LEAVES)
                || !state.getCollisionShape(helper.getLevel(), absoluteLeafPos, CollisionContext.of(shot.hook())).isEmpty()
                || state.getShape(helper.getLevel(), absoluteLeafPos, CollisionContext.empty()).isEmpty()) {
            helper.fail("Precondition failed: Dynamic Trees leaf must be visible but passable to the hook projectile");
            return;
        }
        shot.hook().tick();
        if (shot.hook().getState() != HookEntity.State.PULLING
                || !shot.hook().getHitPos().filter(absoluteLeafPos::equals).isPresent()) {
            helper.fail("Expected the leaf block itself to be the first grapple hit, not the stone behind it");
            return;
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = ModMain.MOD_ID, template = "empty", timeoutTicks = 100)
    public static void blockHitBeforeMobPreservesNativeBlockGrapple(final GameTestHelper helper) {
        final TestShot shot = createShot(helper, 6.5D, 4, true);

        shot.hook().tick();

        final RehookedMobTarget target = (RehookedMobTarget) shot.hook();
        if (target.betterContent$getMobTargetId() >= 0) {
            helper.fail("A mob behind the first block collision must not replace the block grapple");
            return;
        }
        if (shot.hook().getState() != HookEntity.State.PULLING) {
            helper.fail("Expected the nearer block to retain native ReHooked pulling behavior");
            return;
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = ModMain.MOD_ID, template = "empty", timeoutTicks = 100)
    public static void removedTargetRetractsAndBossesRemainEligible(final GameTestHelper helper) {
        final TestShot shot = createShot(helper, 4.5D, 7, false);
        final WitherBoss boss = EntityType.WITHER.create(helper.getLevel());
        if (boss == null || !RehookedMobGrappling.isEligibleTarget(boss)) {
            helper.fail("Boss Mob subclasses must remain valid grapple targets");
            return;
        }

        shot.hook().tick();
        if (((RehookedMobTarget) shot.hook()).betterContent$getMobTargetId() != shot.mob().getId()
                || shot.hook().getState() != HookEntity.State.PULLING) {
            helper.fail("Precondition failed: hook did not attach to the target mob");
            return;
        }
        shot.mob().discard();
        shot.hook().tick();

        if (shot.hook().getState() != HookEntity.State.RETRACTING) {
            helper.fail("A removed grapple target must retract; state=" + shot.hook().getState()
                    + ", target=" + ((RehookedMobTarget) shot.hook()).betterContent$getMobTargetId()
                    + ", owner=" + shot.hook().getOwner());
            return;
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = ModMain.MOD_ID, template = "empty", timeoutTicks = 100)
    public static void attachedHookMovesMonsterTowardPlayer(final GameTestHelper helper) {
        final TestShot shot = createShot(helper, 4.5D, 7, false);
        final ServerPlayer owner = (ServerPlayer) shot.hook().getOwner();
        // Remove walking, gravity and collisions with the owner as alternative causes of motion.
        shot.mob().removeAllGoals(goal -> true);
        shot.mob().targetSelector.removeAllGoals(goal -> true);
        shot.mob().setNoGravity(true);
        owner.setNoGravity(true);
        shot.mob().setDeltaMovement(Vec3.ZERO);
        for (int x = 0; x <= 7; x++) {
            for (int z = 0; z <= 5; z++) {
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        final Zombie control = EntityType.ZOMBIE.create(helper.getLevel());
        if (control == null) throw new IllegalStateException("Unable to create unhooked control");
        control.removeAllGoals(goal -> true);
        control.targetSelector.removeAllGoals(goal -> true);
        control.setNoGravity(true);
        control.setPos(shot.mob().getX(), shot.mob().getY(), shot.mob().getZ() + 3.0D);
        helper.getLevel().addFreshEntity(control);
        final Vec3 start = shot.mob().position();
        final Vec3 controlStart = control.position();
        final Vec3 towardOwner = owner.position().subtract(start).multiply(1.0D, 0.0D, 1.0D).normalize();
        final double startDistance = owner.position().subtract(start).horizontalDistance();

        // Equip the actual item: do not stub HookData or call the custom pull helper directly.
        CuriosApi.getCuriosInventory(owner).resolve().orElseThrow()
                .getStacksHandler("hook").orElseThrow().getStacks()
                .setStackInSlot(0, ReHookedItems.WOOD_HOOK.get().getDefaultInstance());
        final IServerPlayerHookHandler handler = IServerPlayerHookHandler.FromPlayer(owner)
                .resolve().orElseThrow();
        handler.setOwner(owner);
        if (handler.getHookData().isEmpty()) {
            helper.fail("Equipped wooden hook must resolve native HookData");
            return;
        }
        shot.hook().tick();
        if (((RehookedMobTarget) shot.hook()).betterContent$getMobTargetId() != shot.mob().getId()) {
            helper.fail("Precondition failed: hook did not attach to the monster");
            return;
        }
        if (!handler.getHooks().contains(shot.hook())) handler.addHook(shot.hook());

        // This fixture's ServerPlayer is not a connected PlayerList member. Drive the same
        // native handler update used by ReHooked's server event; let world ticks move the mob.
        helper.onEachTick(handler::update);
        helper.runAfterDelay(12, () -> {
            final double displacement = shot.mob().position().subtract(start).dot(towardOwner);
            final double distance = owner.position().subtract(shot.mob().position()).horizontalDistance();
            if (shot.hook().getState() != HookEntity.State.PULLING
                    || ((RehookedMobTarget) shot.hook()).betterContent$getMobTargetId() != shot.mob().getId()) {
                helper.fail("Hook must stay attached while the monster moves");
            } else if (displacement < 0.25D || distance > startDistance - 0.25D) {
                helper.fail("Hook must physically move the monster toward the player by >= 0.25 blocks; "
                        + "displacement=" + displacement + ", distance=" + distance + ", initial=" + startDistance);
            } else if (control.position().subtract(controlStart).horizontalDistance() > 0.01D) {
                helper.fail("Unhooked goal-free control moved; fixture cannot attribute motion to grappling");
            } else {
                helper.succeed();
            }
        });
    }

    @GameTest(templateNamespace = ModMain.MOD_ID, template = "empty", timeoutTicks = 100)
    public static void firedBlockAndTacklePullsBothEnds(final GameTestHelper helper) {
        checkStarterPull(helper, "block_and_tackle");
    }

    @GameTest(templateNamespace = ModMain.MOD_ID, template = "empty", timeoutTicks = 100)
    public static void firedClimbingVinePullsBothEnds(final GameTestHelper helper) {
        checkStarterPull(helper, "climbing_vine");
    }

    @GameTest(templateNamespace = ModMain.MOD_ID, template = "empty", timeoutTicks = 100)
    public static void firedRatchetReelPullsBothEnds(final GameTestHelper helper) {
        checkStarterPull(helper, "ratchet_reel");
    }

    @GameTest(templateNamespace = ModMain.MOD_ID, template = "empty", timeoutTicks = 100)
    public static void firedSoapPullsBothEnds(final GameTestHelper helper) {
        checkStarterPull(helper, "soap_on_a_rope");
    }

    @GameTest(templateNamespace = ModMain.MOD_ID, template = "empty", timeoutTicks = 100)
    public static void firedGrapnelBundlePullsBothEnds(final GameTestHelper helper) {
        checkStarterPull(helper, "grapnel_bundle");
    }

    @GameTest(templateNamespace = ModMain.MOD_ID, template = "empty", timeoutTicks = 100)
    public static void firedAnglersGaffPullsBothEnds(final GameTestHelper helper) {
        checkStarterPull(helper, "anglers_gaff");
    }

    @GameTest(templateNamespace = ModMain.MOD_ID, template = "empty", timeoutTicks = 100)
    public static void tacklePullsTowardWallWithOneThenTwoAnchors(final GameTestHelper helper) {
        final ServerPlayer owner = createOwner(helper);
        owner.setNoGravity(true);
        CuriosApi.getCuriosInventory(owner).resolve().orElseThrow()
                .getStacksHandler("hook").orElseThrow().getStacks()
                .setStackInSlot(0, IntroHookContent.item("block_and_tackle").get().getDefaultInstance());
        final IServerPlayerHookHandler handler = IServerPlayerHookHandler.FromPlayer(owner).resolve().orElseThrow();
        handler.setOwner(owner);
        helper.setBlock(new BlockPos(6, 3, 1), Blocks.STONE);
        helper.setBlock(new BlockPos(6, 4, 1), Blocks.STONE);
        handler.shootFromRotation(0.0F, -90.0F);
        helper.runAtTickTime(20, () -> {
            checkWallPull(helper, owner, handler, 1);
            handler.shootFromRotation(0.0F, -90.0F);
        });
        helper.runAtTickTime(40, () -> {
            checkWallPull(helper, owner, handler, 2);
            helper.succeed();
        });
    }

    private static void checkWallPull(final GameTestHelper helper, final ServerPlayer owner,
                                      final IServerPlayerHookHandler handler, final int anchors) {
        handler.update();
        if (handler.countPulling() != anchors || !handler.shouldMoveThisTick()) {
            helper.fail("Expected " + anchors + " pulling wall anchors, got " + handler.countPulling());
            return;
        }
        final double before = owner.getX();
        owner.move(MoverType.SELF, handler.getDeltaVThisTick());
        if (owner.getX() - before < 0.19D) {
            helper.fail("No forward wall pull with " + anchors + " anchors: " + handler.getDeltaVThisTick());
        }
    }

    private static void checkStarterPull(final GameTestHelper helper, final String itemId) {
        final ServerPlayer owner = createOwner(helper);
        owner.setNoGravity(true);
        final Zombie mob = EntityType.ZOMBIE.create(helper.getLevel());
        if (mob == null) throw new IllegalStateException("Unable to create target");
        mob.removeAllGoals(goal -> true);
        mob.targetSelector.removeAllGoals(goal -> true);
        mob.setNoGravity(true);
        mob.setPos(owner.position().add(4.0D, 0.0D, 0.0D));
        helper.getLevel().addFreshEntity(mob);
        final double startX = mob.getX();
        final double ownerStartX = owner.getX();
        CuriosApi.getCuriosInventory(owner).resolve().orElseThrow()
                .getStacksHandler("hook").orElseThrow().getStacks()
                .setStackInSlot(0, IntroHookContent.item(itemId).get().getDefaultInstance());
        final IServerPlayerHookHandler handler = IServerPlayerHookHandler.FromPlayer(owner).resolve().orElseThrow();
        handler.setOwner(owner);
        handler.shootFromRotation(0.0F, -90.0F);
        final HookEntity hook = handler.getHooks().iterator().next();
        if (!itemId.equals(hook.getHookType())) {
            helper.fail("Requested " + itemId + " but fired " + hook.getHookType());
            return;
        }
        final double maxSpeed = handler.getHookData().orElseThrow().pullSpeed() / 20.0D;
        // No connected client: consume only the native handler's motion through vanilla collision
        // movement. World ticks alone advance the projectile and zombie. This is not client proof.
        helper.onEachTick(() -> {
            handler.update();
            if (handler.shouldMoveThisTick()) {
                final Vec3 motion = handler.getDeltaVThisTick();
                if (motion.length() > maxSpeed + 1.0E-6D || motion.x < 0.0D) {
                    helper.fail(itemId + " invalid pull: " + motion);
                    return;
                }
                owner.setDeltaMovement(motion);
                owner.move(MoverType.SELF, motion);
            }
            handler.storeLastPlayerPosition();
        });
        helper.runAfterDelay(20, () -> {
            final Vec3 pull = handler.getDeltaVThisTick();
            if (hook.getState() != HookEntity.State.PULLING
                    || ((RehookedMobTarget) hook).betterContent$getMobTargetId() != mob.getId()) {
                helper.fail(itemId + " did not attach to the zombie: " + hook.getState());
            } else if (startX - mob.getX() < 0.25D || mob.getDeltaMovement().x >= 0.0D
                    || owner.getX() - ownerStartX < 0.25D || !handler.shouldMoveThisTick() || pull == null
                    || (!"ratchet_reel".equals(itemId) && pull.x <= 0.01D) || pull.length() > maxSpeed) {
                helper.fail(itemId + " expected opposing pulls; player=" + pull
                        + ", player displacement=" + (owner.getX() - ownerStartX) + ", zombie=" + mob.getDeltaMovement()
                        + ", zombie displacement=" + (startX - mob.getX()));
            } else {
                helper.succeed();
            }
        });
    }

    private static ServerPlayer createOwner(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        final ServerPlayer owner = new ServerPlayer(level.getServer(), level,
                new GameProfile(UUID.randomUUID(), "test-hook-owner"));
        final Connection network = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(network);
        owner.connection = new ServerGamePacketListenerImpl(level.getServer(), network, owner);
        final Vec3 ownerPosition = Vec3.atCenterOf(helper.absolutePos(new BlockPos(1, 2, 1)));
        owner.setPos(ownerPosition.x, ownerPosition.y, ownerPosition.z);
        level.addFreshEntity(owner);
        return owner;
    }

    private static TestShot createShot(
            final GameTestHelper helper,
            final double mobRelativeX,
            final int wallRelativeX,
            final boolean solidWall
    ) {
        final ServerLevel level = helper.getLevel();
        final ServerPlayer owner = createOwner(helper);
        final Zombie mob = EntityType.ZOMBIE.create(level);
        if (mob == null) {
            throw new IllegalStateException("Unable to create zombie grapple target");
        }
        final BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        mob.setPos(origin.getX() + mobRelativeX, origin.getY() + 2.0D, origin.getZ() + 1.5D);
        level.addFreshEntity(mob);

        if (solidWall || wallRelativeX > 0) {
            helper.setBlock(new BlockPos(wallRelativeX, 3, 1), Blocks.STONE);
        }

        final HookEntity hook = new HookEntity(owner);
        hook.setHookType("wood");
        hook.setPos(origin.getX() + 2.5D, origin.getY() + 3.0D, origin.getZ() + 1.5D);
        hook.setDeltaMovement(6.0D, 0.0D, 0.0D);
        level.addFreshEntity(hook);
        return new TestShot(hook, mob);
    }

    private record TestShot(HookEntity hook, Zombie mob) {
    }
}
