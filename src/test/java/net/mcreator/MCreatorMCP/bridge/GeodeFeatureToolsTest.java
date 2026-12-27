package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.io.mcp.protocol.SchemaDescription;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class GeodeFeatureToolsTest {

    @Test void toolExposesCanonicalNameAndSchema() throws Exception {
        CreateGeodeFeatureTool tool = new CreateGeodeFeatureTool(() -> null);
        assertEquals("mcpext_create_geode_feature", tool.getName());
        Set<String> fields = Set.of(CreateGeodeFeatureTool.Args.class.getDeclaredFields()).stream()
                .map(Field::getName).collect(Collectors.toSet());
        assertTrue(fields.containsAll(Set.of("elementName", "fillingBlock", "innerLayerBlock",
                "alternateInnerLayerBlock", "middleLayerBlock", "outerLayerBlock", "crystalBlocks", "size",
                "invalidBlocksThreshold", "rarity", "minY", "maxY", "generationStep", "restrictionBiomes")));
        for (String fieldName : fields)
            assertNotNull(CreateGeodeFeatureTool.Args.class.getDeclaredField(fieldName)
                    .getAnnotation(SchemaDescription.class), fieldName + " lacks schema documentation");
    }
}
