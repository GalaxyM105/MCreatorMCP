package net.mcreator.MCreatorMCP.bridge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class JsonModelToolsTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void createJsonModelExposesTypedNonDestructiveMetadata() {
        CreateJsonModelTool tool = new CreateJsonModelTool(() -> null);

        assertEquals("mcpext_create_json_model", tool.getName());
        assertTrue(tool.getDescription().contains("canonical model storage"));
        assertTrue(tool.getDescription().contains("rolls back created model files"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.FALSE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void modelAndTextureNamesAreFlatCanonicalNames() {
        assertEquals("shrine_core", BridgeJsonModel.normalizeModelName("shrine_core"));
        assertEquals("shrine_core", BridgeJsonModel.normalizeModelName("shrine_core.json"));
        assertEquals("gem", BridgeJsonModel.normalizeTextureName("gem.png"));

        assertThrows(IllegalArgumentException.class, () -> BridgeJsonModel.normalizeModelName("nested/model"));
        assertThrows(IllegalArgumentException.class, () -> BridgeJsonModel.normalizeModelName("UpperCase"));
        assertThrows(IllegalArgumentException.class, () -> BridgeJsonModel.normalizeModelName("shrine.geo"));
        assertThrows(IllegalArgumentException.class, () -> BridgeJsonModel.normalizeModelName("shrine.geo.json"));
        assertThrows(IllegalArgumentException.class, () -> BridgeJsonModel.normalizeTextureName("block/gem"));
    }

    @Test
    void generatedModelUsesCanonicalShapeAndTextureVariables() throws Exception {
        CreateJsonModelTool.CuboidDefinition cuboid = new CreateJsonModelTool.CuboidDefinition();
        cuboid.from = List.of(1.0, 0.0, 1.0);
        cuboid.to = List.of(15.0, 12.0, 15.0);
        cuboid.rotation = new CreateJsonModelTool.RotationDefinition();
        cuboid.rotation.origin = List.of(8.0, 8.0, 8.0);
        cuboid.rotation.axis = "y";
        cuboid.rotation.angle = 22.5;
        cuboid.rotation.rescale = true;
        CreateJsonModelTool.FaceDefinition face = new CreateJsonModelTool.FaceDefinition();
        face.direction = "north";
        face.texture = "panel";
        face.uv = List.of(0.0, 0.0, 16.0, 16.0);
        face.rotation = 0;
        face.cullface = "north";
        face.tintindex = 0;
        cuboid.faces = List.of(face);

        String json = BridgeJsonModel.generateModelJson("block/cube_all", Set.of("panel"), List.of(cuboid));
        JsonNode root = MAPPER.readTree(json);

        assertEquals("block/cube_all", root.get("parent").asText());
        assertEquals("#panel", root.get("textures").get("panel").asText());
        JsonNode element = root.get("elements").get(0);
        assertEquals(1.0, element.get("from").get(0).asDouble());
        assertEquals(22.5, element.get("rotation").get("angle").asDouble());
        JsonNode north = element.get("faces").get("north");
        assertEquals("#panel", north.get("texture").asText());
        assertEquals("north", north.get("cullface").asText());
        assertEquals(0, north.get("tintindex").asInt());
    }
}
