package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AssetLifecycleToolsTest {

    @Test
    void deleteTextureExposesTypedDestructiveMetadata() {
        DeleteTextureTool tool = new DeleteTextureTool(() -> null);

        assertEquals("mcpext_delete_texture", tool.getName());
        assertTrue(tool.getDescription().contains("canonical element usages"));
        assertTrue(tool.getDescription().contains("byte snapshots"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void deleteModelExposesTypedDestructiveMetadata() {
        DeleteModelTool tool = new DeleteModelTool(() -> null);

        assertEquals("mcpext_delete_model", tool.getName());
        assertTrue(tool.getDescription().contains("canonical element usages"));
        assertTrue(tool.getDescription().contains("restored if deletion fails"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void deleteAnimationExposesTypedDestructiveMetadata() {
        DeleteAnimationTool tool = new DeleteAnimationTool(() -> null);

        assertEquals("mcpext_delete_animation", tool.getName());
        assertTrue(tool.getDescription().contains("canonical element usages"));
        assertTrue(tool.getDescription().contains("restored if deletion fails"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void deleteSoundEventExposesTypedDestructiveMetadata() {
        DeleteSoundEventTool tool = new DeleteSoundEventTool(() -> null);

        assertEquals("mcpext_delete_sound_event", tool.getName());
        assertTrue(tool.getDescription().contains("canonical SoundElement removal"));
        assertTrue(tool.getDescription().contains("shared with another sound event are preserved"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void splitNamespaceSoundMatcherDetectsCustomButNotVanillaCollisionReferences() {
        var matcher = BridgeAssetLifecycle.splitNamespaceSoundReferenceMatcher("audioregression", "AudioregressionMod", "net.mcreator.audioregression", "entity.arrow.shoot");

        assertTrue(matcher.test("SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(\"audioregression\", \"entity.arrow.shoot\"));"));
        assertTrue(matcher.test("SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(AudioregressionMod.MODID,\n    \"entity.arrow.shoot\"));"));
        assertTrue(matcher.test("SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(AudioregressionMod\n            .MODID, \"entity.arrow.shoot\"));"));
        assertTrue(matcher.test("SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(AudioregressionMod /* namespace */ . /* constant */ MODID, \"entity.arrow.shoot\"));"));
        assertTrue(matcher.test("SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(MODID, \"entity.arrow.shoot\"));"));
        assertTrue(matcher.test("SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath((MODID), (\"entity.arrow.shoot\")));"));
        assertTrue(matcher.test("SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(net.mcreator.audioregression.AudioregressionMod.MODID, \"entity.arrow.shoot\"));"));
        assertTrue(matcher.test("SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(useCustom ? AudioregressionMod.MODID : \"minecraft\", \"entity.arrow.shoot\"));"));
        assertTrue(matcher.test("SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(useCustom ? MODID : \"minecraft\", \"entity.arrow.shoot\"));"));
        assertTrue(matcher.test("SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(useCustom ? \"audioregression\" : \"minecraft\", \"entity.arrow.shoot\"));"));
        assertTrue(matcher.test("SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(useCustom ? MODID : \"minecraft\", useCustom ? \"entity.arrow.shoot\" : \"other\"));"));
        assertFalse(matcher.test("SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(OtherMod.MODID, \"entity.arrow.shoot\"));"));
        assertFalse(matcher.test("SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(useCustom ? OtherMod.MODID : \"minecraft\", \"entity.arrow.shoot\"));"));
        assertFalse(matcher.test("SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(OtherMod\n            .MODID, \"entity.arrow.shoot\"));"));
        assertFalse(matcher.test("SoundEvent.createVariableRangeEvent(Identifier.parse(\"entity.arrow.shoot\"));"));
        assertFalse(matcher.test("Identifier.fromNamespaceAndPath(AudioregressionMod.MODID, \"other\"); Identifier.parse(\"entity.arrow.shoot\");"));
    }

    @Test
    void soundEventAliasNamesDetectsEventAliasesOnly() {
        var sounds = JsonParser.parseString("""
                {
                  "target": {"sounds": [{"name": "audioregression:target_file", "type": "file"}]},
                  "alias_namespaced": {"sounds": [{"name": "audioregression:entity.arrow.shoot", "type": "event"}]},
                  "alias_plain": {"sounds": [{"name": "entity.arrow.shoot", "type": "event"}]},
                  "file_same_path": {"sounds": [{"name": "audioregression:entity.arrow.shoot", "type": "file"}]},
                  "vanilla_alias": {"sounds": [{"name": "minecraft:entity.arrow.shoot", "type": "event"}]}
                }
                """).getAsJsonObject();

        assertEquals(List.of("alias_namespaced", "alias_plain"),
                BridgeAssetLifecycle.soundEventAliasNames(sounds, "audioregression", "entity.arrow.shoot"));
    }

    @Test
    void partialDeletionFailureRestoresDeletedSnapshots() throws Exception {
        Path directory = Files.createTempDirectory("asset-lifecycle-rollback-test");
        Path first = directory.resolve("first.txt");
        Files.writeString(first, "first-bytes");
        Path missingParent = directory.resolve("missing-parent");
        Path second = missingParent.resolve("second.txt");

        Class<?> snapshotType = Class.forName("net.mcreator.MCreatorMCP.bridge.BridgeAssetLifecycle$FileSnapshot");
        Constructor<?> constructor = snapshotType.getDeclaredConstructor(Path.class, byte[].class);
        constructor.setAccessible(true);
        Object firstSnapshot = constructor.newInstance(first, "first-bytes".getBytes());
        Object secondSnapshot = constructor.newInstance(second, "second-bytes".getBytes());
        List<Object> snapshots = List.of(firstSnapshot, secondSnapshot);

        Method delete = BridgeAssetLifecycle.class.getDeclaredMethod("deleteSnapshotsAndVerify", List.class);
        delete.setAccessible(true);
        InvocationTargetException thrown = assertThrows(InvocationTargetException.class,
                () -> delete.invoke(null, snapshots));

        assertInstanceOf(IllegalStateException.class, thrown.getCause());
        assertTrue(thrown.getCause().getMessage().contains("restored 1 file"));
        assertEquals("first-bytes", Files.readString(first));
        assertFalse(Files.exists(second));
    }
}
