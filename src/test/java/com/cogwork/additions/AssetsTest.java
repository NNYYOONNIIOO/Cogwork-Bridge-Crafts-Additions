package com.cogwork.additions;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.client.renderer.block.model.ModelBlock;
import net.minecraft.client.renderer.block.model.ModelBlockDefinition;
import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;

class AssetsTest {
    static final Path root = Paths.get("src/main/resources/assets/" + Additions.ID);

    @Test
    void legacyModelParser() throws Exception {
        List<String> failures = new ArrayList<>();
        try (java.util.stream.Stream<Path> paths = Files.walk(root.resolve("models"))) {
            paths.filter(p -> p.toString().endsWith(".json"))
                    .forEach(
                            p -> {
                                try (Reader in = Files.newBufferedReader(p)) {
                                    ModelBlock.deserialize(in);
                                } catch (Exception exc) {
                                    failures.add(p + " " + exc);
                                }
                            });
        }
        assertTrue(failures.isEmpty(), failures.toString());
    }

    @Test
    void legacyBlockstates() throws Exception {
        for (Kind k : Kind.values()) {
            Path path = root.resolve("blockstates/" + k.key() + ".json");
            try (Reader in = Files.newBufferedReader(path)) {
                ModelBlockDefinition.parseFromReader(
                        in, new ResourceLocation(Additions.ID, k.key()));
            }
        }
    }
}
