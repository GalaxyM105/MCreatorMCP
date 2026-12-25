package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class BannerPatternToolsTest {

    @Test public void createBannerPatternToolSchemaAndMetadata() throws Exception {
        Method getName = CreateBannerPatternTool.class.getDeclaredMethod("getName");
        Method getDescription = CreateBannerPatternTool.class.getDeclaredMethod("getDescription");
        Method readOnly = CreateBannerPatternTool.class.getDeclaredMethod("getReadOnlyHint");
        Method destructive = CreateBannerPatternTool.class.getDeclaredMethod("getDestructiveHint");
        assertNotNull(getName);
        assertNotNull(getDescription);
        assertNotNull(readOnly);
        assertNotNull(destructive);
        for (String field : List.of("elementName", "name", "texture", "shieldTexture", "requireItem")) {
            assertNotNull(CreateBannerPatternTool.Args.class.getField(field), field);
        }
    }
}
