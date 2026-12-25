package com.cogwork.additions;

import static com.cogwork.additions.AssetsTest.root;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.*;

import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.stream.*;

/** Resolve 1.12 asset dependencies including faces, not just JSON syntax. */
class ResourcesTest {
    static final String prefix = Additions.ID + ":";

    static JsonObject json(Path path) throws IOException {
        try (Reader r = Files.newBufferedReader(path)) {
            return new JsonParser().parse(r).getAsJsonObject();
        }
    }

    static Map<String, String> lang(String locale) throws IOException {
        Map<String, String> entries = new TreeMap<>();
        for (String line : Files.readAllLines(root.resolve("lang/" + locale + ".lang"))) {
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] parts = line.split("=", 2);
            assertEquals(2, parts.length, line);
            assertFalse(parts[1].trim().isEmpty(), line);
            assertFalse(line.contains("\uFFFD") || line.contains("\uFEFF"), line);
            assertNull(entries.put(parts[0], parts[1]), parts[0]);
        }
        return entries;
    }

    static List<String> slots(String text) {
        Matcher m = Pattern.compile("%(?:[0-9]+\\$)?[a-zA-Z%]").matcher(text);
        List<String> out = new ArrayList<>();
        while (m.find()) out.add(m.group());
        return out;
    }

    @Test
    void languagesMatchAndRetainPlaceholders() throws Exception {
        Map<String, String> en = lang("en_us"), zh = lang("zh_cn");
        assertEquals(en.keySet(), zh.keySet());
        assertEquals("Cogwork Bridge Crafts & Additions", en.get("itemGroup." + Additions.ID));
        assertEquals("齿轮桥接器：创想附加", zh.get("itemGroup." + Additions.ID));
        for (String k : en.keySet()) assertEquals(slots(en.get(k)), slots(zh.get(k)), k);
        for (Kind k : Kind.values())
            assertTrue(en.containsKey("tile." + Additions.ID + "." + k.key() + ".name"), k.key());
        for (String f : Arrays.asList("bioethanol", "seed_oil"))
            assertTrue(en.containsKey("fluid." + f));
    }

    @Test
    void soundRegistryAndFilesMatch() throws Exception {
        JsonObject sounds = json(root.resolve("sounds.json"));
        Map<String, String> en = lang("en_us");
        for (Map.Entry<String, JsonElement> sound : sounds.entrySet()) {
            JsonObject entry = sound.getValue().getAsJsonObject();
            if (entry.has("subtitle"))
                assertTrue(en.containsKey(entry.get("subtitle").getAsString()));
            for (JsonElement path : entry.getAsJsonArray("sounds")) {
                String id = path.getAsString();
                assertTrue(id.startsWith(prefix));
                assertTrue(
                        Files.size(root.resolve("sounds/" + id.substring(prefix.length()) + ".ogg"))
                                > 4,
                        id);
            }
        }
    }

    static List<Path> files(String folder) throws IOException {
        try (Stream<Path> files = Files.walk(root.resolve(folder))) {
            return files.filter(p -> p.toString().endsWith(".json")).collect(Collectors.toList());
        }
    }

    @Test
    void variantsReferenceRealModels() throws Exception {
        for (Path path : files("blockstates")) {
            for (Map.Entry<String, JsonElement> v :
                    json(path).getAsJsonObject("variants").entrySet()) {
                String id = v.getValue().getAsJsonObject().get("model").getAsString();
                if (id.equals("forge:fluid")) continue;
                assertTrue(id.startsWith(prefix), id);
                assertTrue(
                        Files.exists(
                                root.resolve(
                                        "models/block/" + id.substring(prefix.length()) + ".json")),
                        id);
            }
        }
    }

    private static final Set<String> CREATE_TEXTURES =
            new HashSet<>(
                    Arrays.asList(
                            "andesite_casing",
                            "axis",
                            "axis_top",
                            "brass_block",
                            "brass_casing",
                            "crate_creative",
                            "creative_fluid_tank",
                            "fan_side"));

    static void validateTexture(String value, Map<String, String> variables, Path model) {
        Set<String> visited = new HashSet<>();
        while (value.startsWith("#")) {
            assertTrue(visited.add(value), model + " recursive variable " + value);
            assertTrue(variables.containsKey(value.substring(1)), model + " undefined " + value);
            value = variables.get(value.substring(1));
        }
        if (value.startsWith("create:block/"))
            assertTrue(CREATE_TEXTURES.contains(value.substring(13)), value);
        else if (value.startsWith("minecraft:"))
            assertEquals("minecraft:blocks/stone_slab_top", value);
        else {
            assertTrue(value.startsWith(prefix), model + " " + value);
            assertTrue(
                    Files.isRegularFile(
                            root.resolve("textures/" + value.substring(prefix.length()) + ".png")),
                    model + " " + value);
        }
    }

    @Test
    void parentsTexturesAndFaceVariablesResolve() throws Exception {
        for (Path model : files("models")) {
            Set<Path> visited = new HashSet<>();
            Map<String, String> textures = new HashMap<>();
            JsonArray elements = null;
            for (Path cursor = model; cursor != null; ) {
                assertTrue(visited.add(cursor), "Parent cycle: " + cursor);
                JsonObject data = json(cursor);
                if (elements == null && data.has("elements"))
                    elements = data.getAsJsonArray("elements");
                if (data.has("textures"))
                    for (Map.Entry<String, JsonElement> e :
                            data.getAsJsonObject("textures").entrySet())
                        textures.putIfAbsent(e.getKey(), e.getValue().getAsString());
                if (!data.has("parent")) break;
                ResourceLocation parent = new ResourceLocation(data.get("parent").getAsString());
                if (parent.getNamespace().equals("minecraft")) {
                    assertTrue(
                            Arrays.asList("block/block", "block/cube_all", "item/generated")
                                    .contains(parent.getPath()),
                            parent.toString());
                    if (parent.getPath().equals("block/cube_all"))
                        assertTrue(textures.containsKey("all"));
                    if (parent.getPath().equals("item/generated"))
                        assertTrue(textures.containsKey("layer0"));
                    break;
                }
                assertEquals(Additions.ID, parent.getNamespace());
                cursor = root.resolve("models/" + parent.getPath() + ".json");
            }
            for (String tex : textures.values()) validateTexture(tex, textures, model);
            if (elements != null)
                for (JsonElement el : elements)
                    for (Map.Entry<String, JsonElement> face :
                            el.getAsJsonObject().getAsJsonObject("faces").entrySet())
                        validateTexture(
                                face.getValue().getAsJsonObject().get("texture").getAsString(),
                                textures,
                                model);
        }
    }
}
