package com.bettercontent.betterrehookedgrappling.client;

import com.bettercontent.betterrehookedgrappling.ModMain;
import com.bettercontent.betterrehookedgrappling.compat.rehooked.IntroHookProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.stream.Collectors;

/** Only cache IDs: resource reload replaces the baked models. */
@Mod.EventBusSubscriber(modid = ModMain.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class IntroHookModels {
    private record Pair(ResourceLocation head, ResourceLocation line) {
        static Pair forProfile(final IntroHookProfile profile) {
            final String path = "item/grapple/" + profile.itemId();
            return new Pair(ResourceLocation.fromNamespaceAndPath(ModMain.MOD_ID, path),
                    ResourceLocation.fromNamespaceAndPath(ModMain.MOD_ID, path + "_line"));
        }
    }

    private static final Map<String, Pair> MODELS = IntroHookProfile.ALL.stream()
            .collect(Collectors.toUnmodifiableMap(IntroHookProfile::hookType, Pair::forProfile));

    private IntroHookModels() { }

    @SubscribeEvent
    public static void register(final ModelEvent.RegisterAdditional event) {
        if (!ModList.get().isLoaded("rehooked")) return;
        for (final Pair pair : MODELS.values()) {
            event.register(pair.head());
            event.register(pair.line());
        }
    }

    public static BakedModel lookup(final String type, final boolean line) {
        final Pair pair = MODELS.get(type);
        if (pair == null) return null;
        final var manager = Minecraft.getInstance().getModelManager();
        final BakedModel model = manager.getModel(line ? pair.line() : pair.head());
        return model == manager.getMissingModel() ? null : model;
    }
}
