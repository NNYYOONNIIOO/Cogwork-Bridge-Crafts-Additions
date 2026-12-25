package com.cogwork.additions;

import static org.junit.jupiter.api.Assertions.*;

import com.cogwork.cogworkbridge.client.model.OcclusionGeometry;
import com.cogwork.cogworkbridge.kinetic.KineticBlock;
import com.cogwork.cogworkbridge.registry.AllBlocks;
import com.cogwork.cogworkbridge.registry.RenderPartBlock;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.*;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;

import org.junit.jupiter.api.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Bake the two actual JSON meshes on the CPU and run Bridge's real housing cutter, without GL. */
class MotorRenderTest {
    @BeforeAll
    static void setup() {
        RegistryTest.register();
    }

    private static Reader asset(String domain, String path) {
        String id = "/assets/" + domain + "/" + path + ".json";
        InputStream stream = MotorRenderTest.class.getResourceAsStream(id);
        assertNotNull(stream, id);
        return new InputStreamReader(stream, StandardCharsets.UTF_8);
    }

    private static IBakedModel bake(String domain, String block, String key) throws IOException {
        Variant variant;
        try (Reader states = asset(domain, "blockstates/" + block)) {
            variant =
                    ModelBlockDefinition.parseFromReader(
                                    states, new ResourceLocation(domain, block))
                            .getVariant(key)
                            .getVariantList()
                            .get(0);
        }
        ResourceLocation location = variant.getModelLocation();
        ModelBlock model;
        try (Reader source = asset(location.getNamespace(), "models/" + location.getPath())) {
            model = ModelBlock.deserialize(source);
        }
        // The texture atlas isn't constructed by a unit test. Use a fully opaque sprite
        // so housing occlusion is active, not skipped because of a missing texture.
        TextureAtlasSprite sprite = new TextureAtlasSprite("test:solid") {};
        sprite.setIconWidth(16);
        sprite.setIconHeight(16);
        int[] pixels = new int[256];
        Arrays.fill(pixels, -1);
        sprite.setFramesTextureData(Collections.singletonList(new int[][] {pixels}));
        sprite.initSprite(16, 16, 0, 0, false);
        SimpleBakedModel.Builder result =
                new SimpleBakedModel.Builder(model, ItemOverrideList.NONE).setTexture(sprite);
        FaceBakery bakery = new FaceBakery();
        for (BlockPart part : model.getElements()) {
            part.mapFaces.forEach(
                    (direction, face) -> {
                        BakedQuad quad =
                                bakery.makeBakedQuad(
                                        part.positionFrom,
                                        part.positionTo,
                                        face,
                                        sprite,
                                        direction,
                                        variant.getRotation(),
                                        part.partRotation,
                                        false,
                                        part.shade);
                        if (face.cullFace == null) result.addGeneralQuad(quad);
                        else
                            result.addFaceQuad(
                                    variant.getRotation().rotateFace(face.cullFace), quad);
                    });
        }
        return result.makeBakedModel();
    }

    @Test
    void allSixOutputStubsMeetTheHousingAndTheBlockBoundary() throws Exception {
        for (EnumFacing face : EnumFacing.VALUES) {
            IBlockState motor =
                    Additions.BLOCKS
                            .get("electric_motor")
                            .getDefaultState()
                            .withProperty(Device.FACE, face);
            IBlockState shaft = Client.Drive.shaftState(Kind.ELECTRIC_MOTOR, face);
            assertSame(AllBlocks.MECHANICAL_BEARING_SHAFT, shaft.getBlock());
            String partKey = "facing=" + shaft.getValue(RenderPartBlock.FACING);
            IBakedModel stub =
                    bake("cogworkbridge", shaft.getBlock().getRegistryName().getPath(), partKey);
            for (boolean powered : new boolean[] {false, true}) {
                IBakedModel body =
                        bake(
                                Additions.ID,
                                "electric_motor",
                                "facing=" + face + ",powered=" + powered);
                IBakedModel clipped =
                        OcclusionGeometry.insideHousing(stub, shaft, body, motor, face.getAxis());
                List<BakedQuad> visible = new ArrayList<>(clipped.getQuads(shaft, null, 0));
                for (EnumFacing side : EnumFacing.VALUES)
                    visible.addAll(clipped.getQuads(shaft, side, 0));
                assertTrue(visible.stream().anyMatch(q -> q.getFace() == face));
                Set<EnumFacing> sides = EnumSet.noneOf(EnumFacing.class);
                for (BakedQuad quad : visible) {
                    if (quad.getFace().getAxis() == face.getAxis()) continue;
                    sides.add(quad.getFace());
                    int component =
                            face.getAxis() == EnumFacing.Axis.X
                                    ? 0
                                    : face.getAxis() == EnumFacing.Axis.Y ? 1 : 2;
                    double min = 1, max = 0;
                    for (int i = 0; i < 4; i++) {
                        float coord =
                                Float.intBitsToFloat(
                                        quad.getVertexData()[
                                                i * quad.getFormat().getIntegerSize() + component]);
                        double pos =
                                face.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE
                                        ? coord
                                        : 1 - coord;
                        min = Math.min(min, pos);
                        max = Math.max(max, pos);
                    }
                    assertEquals(14.0 / 16, min, 1e-5, face + " housing edge");
                    assertEquals(1, max, 1e-5, face + " output edge");
                }
                assertEquals(4, sides.size(), face.toString());
            }
        }
    }

    @Test
    void throughShaftMachinesStillUseTheBridgesFullShaft() {
        for (Kind k : Kind.values())
            if (k.kinetic() && k != Kind.ELECTRIC_MOTOR)
                for (EnumFacing face : EnumFacing.VALUES) {
                    IBlockState shaft = Client.Drive.shaftState(k, face);
                    assertSame(AllBlocks.SHAFT, shaft.getBlock());
                    assertSame(face.getAxis(), shaft.getValue(KineticBlock.AXIS));
                }
    }
}
