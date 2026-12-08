package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExportPackagingToolsTest {

    @Test
    void exportResourcePackExposesTypedMutationMetadata() {
        ExportResourcePackTool tool = new ExportResourcePackTool(() -> null);

        assertEquals("mcpext_export_resource_pack", tool.getName());
        assertTrue(tool.getDescription().contains("resource-pack"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void exportBehaviorPackExposesTypedMutationMetadata() {
        ExportBehaviorPackTool tool = new ExportBehaviorPackTool(() -> null);

        assertEquals("mcpext_export_behavior_pack", tool.getName());
        assertTrue(tool.getDescription().contains("behavior/data"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void exportModrinthExposesTypedMutationMetadata() {
        ExportModrinthTool tool = new ExportModrinthTool(() -> null);

        assertEquals("mcpext_export_modrinth", tool.getName());
        assertTrue(tool.getDescription().contains("Modrinth-compatible"));
        assertEquals(Boolean.FALSE, tool.getAnnotations().readOnlyHint());
        assertEquals(Boolean.TRUE, tool.getAnnotations().destructiveHint());
    }

    @Test
    void loaderDependencyVersionExtractionSupportsFabricGeneratorBuildScripts() {
        String buildScript = "dependencies {\n"
                + "    implementation \"net.fabricmc:fabric-loader:0.19.5\"\n"
                + "    implementation \"net.fabricmc.fabric-api:fabric-api:0.162.0+26.3\"\n"
                + "}\n";

        assertEquals("0.19.5", BridgeExportPackaging.extractLoaderDependencyVersion(buildScript,
                "net.fabricmc:fabric-loader"));
        assertNull(BridgeExportPackaging.extractLoaderDependencyVersion(buildScript,
                "org.quiltmc:quilt-loader"));
        assertNull(BridgeExportPackaging.extractLoaderDependencyVersion(
                "// implementation \"net.fabricmc:fabric-loader:0.18.0\"", "net.fabricmc:fabric-loader"));
        assertEquals("0.19.5", BridgeExportPackaging.extractLoaderDependencyVersion(
                "/* old dependency:\nimplementation \"net.fabricmc:fabric-loader:0.18.0\"\n*/\n"
                        + buildScript, "net.fabricmc:fabric-loader"));
        assertEquals("0.19.5", BridgeExportPackaging.extractLoaderDependencyVersion(
                buildScript + "def glob = \"${project.ext[\"com.example/*\"]}\"\n",
                "net.fabricmc:fabric-loader"));
    }

    @Test
    void versionCatalogExtractionSupportsQuiltLoaderVersions() {
        String catalog = "[versions]\nquilt_loader = \"0.26.3\"\n"
                + "[libraries]\nquilt_loader = { module = \"org.quiltmc:quilt-loader\" }\n";

        assertEquals("0.26.3", BridgeExportPackaging.extractVersionCatalogVersion(catalog,
                "quilt_loader", "quilt-loader", "quilt.loader", "loader"));
        assertNull(BridgeExportPackaging.extractVersionCatalogVersion(catalog,
                "fabric_loader", "fabric-loader", "fabric.loader", "loader"));
        assertEquals("0.26.3", BridgeExportPackaging.extractVersionCatalogVersion(
                "[versions]\nloader = \"9.9.9\"\nquilt_loader = \"0.26.3\"\n",
                "quilt_loader", "quilt-loader", "quilt.loader", "loader"));
    }

    @Test
    void resourcePackGeneratorVersionCompatibilityHandlesWildcardFamilies() {
        assertTrue(BridgeExportPackaging.compatibleMinecraftVersion("26.3.x", "26.3"));
        assertTrue(BridgeExportPackaging.compatibleMinecraftVersion("1.21.x", "1.21.1"));
        assertTrue(BridgeExportPackaging.compatibleMinecraftVersion("26.3", "26.3"));
        assertFalse(BridgeExportPackaging.compatibleMinecraftVersion("26.3.x", "1.21.1"));
        assertFalse(BridgeExportPackaging.compatibleMinecraftVersion("26.3.x", "26.30"));
        assertFalse(BridgeExportPackaging.compatibleMinecraftVersion("", "26.3"));
    }

    @Test
    void packFormatRangeExtractionSupportsLegacyAndRangedMetadata() {
        assertArrayEquals(new double[] { 48.0, 48.0 }, BridgeExportPackaging.extractPackFormatRange(
                "{\"pack\":{\"pack_format\":48}}"));
        assertArrayEquals(new double[] { 121.0, 121.0 }, BridgeExportPackaging.extractPackFormatRange(
                "{\"pack\":{\"min_format\":121.0,\"max_format\":121.0}}"));
        assertNull(BridgeExportPackaging.extractPackFormatRange("{\"pack\":{\"pack_format\":\"${dynamic}\"}}"));
        assertTrue(BridgeExportPackaging.packFormatRangesOverlap(new double[] { 121.0, 121.0 },
                new double[] { 120.0, 122.0 }));
        assertFalse(BridgeExportPackaging.packFormatRangesOverlap(new double[] { 48.0, 48.0 },
                new double[] { 57.0, 57.0 }));
    }

}
