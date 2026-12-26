package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;

public class MusicDiscToolsTest {

    @Test public void createMusicDiscToolSchemaAndMetadata() throws Exception {
        Method getName = CreateMusicDiscTool.class.getDeclaredMethod("getName");
        Method getDescription = CreateMusicDiscTool.class.getDeclaredMethod("getDescription");
        Method readOnly = CreateMusicDiscTool.class.getDeclaredMethod("getReadOnlyHint");
        Method destructive = CreateMusicDiscTool.class.getDeclaredMethod("getDestructiveHint");
        assertNotNull(getName);
        assertNotNull(getDescription);
        assertNotNull(readOnly);
        assertNotNull(destructive);
        for (String field : List.of("elementName", "texture", "displayName", "soundEvent", "soundName", "audioFiles",
                "category", "subtitle", "musicDiscDescription", "lengthInTicks", "comparatorOutput", "creativeTab",
                "rarity")) {
            assertNotNull(CreateMusicDiscTool.Args.class.getField(field), field);
        }
    }
}
