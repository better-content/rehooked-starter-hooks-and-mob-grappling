package com.bettercontent.betterrehookedgrappling.compat.rehooked;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class IntroHookVisualResourceTest {
    @Test
    void eachPrototypeHasItsOwnHeadAndContinuousLineSeparateFromTheItemIcon() throws Exception {
        final Path assets = Path.of("src/main/resources/assets/better_rehooked_grappling");
        final var geometry = new HashSet<String>();
        for (final var profile : IntroHookProfile.ALL) {
            final String base = "item/grapple/" + profile.itemId();
            final var atlas = ImageIO.read(assets.resolve("textures/" + base + ".png").toFile());
            assertEquals(64, atlas.getWidth());
            assertEquals(64, atlas.getHeight());
            for (final String suffix : List.of("", "_line")) {
                final String id = base + suffix;
                final var model = JsonParser.parseString(Files.readString(assets.resolve("models/" + id + ".json")))
                        .getAsJsonObject();
                assertEquals("better_rehooked_grappling:" + base,
                        model.getAsJsonObject("textures").get("surface").getAsString());
                final var parts = model.getAsJsonArray("elements");
                assertTrue(geometry.add(parts.toString()), "duplicate model: " + id);
                boolean continuous = false;
                for (final var part : parts) {
                    final var box = part.getAsJsonObject();
                    final var from = box.getAsJsonArray("from");
                    final var to = box.getAsJsonArray("to");
                    for (int axis = 0; axis < 3; axis++) {
                        final double min = from.get(axis).getAsDouble();
                        final double max = to.get(axis).getAsDouble();
                        assertTrue(0 <= min && min < max && max <= 16, id);
                    }
                    continuous |= from.get(1).getAsDouble() == 0 && to.get(1).getAsDouble() == 16;
                    final var faces = box.getAsJsonObject("faces");
                    assertEquals(6, faces.size());
                    faces.entrySet().forEach(face -> assertEquals("#surface",
                            face.getValue().getAsJsonObject().get("texture").getAsString()));
                }
                assertFalse(parts.isEmpty(), id);
                if (suffix.equals("_line")) assertTrue(continuous, "gap between repeated segments: " + id);
            }
        }
    }
}
