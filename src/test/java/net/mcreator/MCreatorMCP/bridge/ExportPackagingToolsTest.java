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
    void exportBedrockAddonExposesTypedMutationMetadata() {
        ExportBedrockAddonTool tool = new ExportBedrockAddonTool(() -> null);

        assertEquals("mcpext_export_bedrock_addon", tool.getName());
        assertTrue(tool.getDescription().contains(".mcaddon"));
        assertTrue(tool.getDescription().contains("manifest"));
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
        assertEquals("0.19.5", BridgeExportPackaging.extractLoaderDependencyVersion(
                buildScript + "def braceMatched = \"${('}' ==~ /}/)}\"\n",
                "net.fabricmc:fabric-loader"));
        assertEquals("0.19.5", BridgeExportPackaging.extractLoaderDependencyVersion(
                buildScript + "def divided = \"${(i++ / 2)}\"\n",
                "net.fabricmc:fabric-loader"));
        assertEquals("0.19.5", BridgeExportPackaging.extractLoaderDependencyVersion(
                buildScript + "def dollarBraceMatched = \"${('}' ==~ $/}/$)}\"\n",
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
        assertArrayEquals(new double[] { packVersion(48, 0), packVersion(48, 0) },
                BridgeExportPackaging.extractPackFormatRange("{\"pack\":{\"pack_format\":48}}"));
        assertArrayEquals(new double[] { packVersion(121, 0), packVersion(121, Integer.MAX_VALUE) },
                BridgeExportPackaging.extractPackFormatRange("{\"pack\":{\"min_format\":121.0,\"max_format\":121.0}}"));
        assertArrayEquals(new double[] { packVersion(97, 0), packVersion(97, 1) },
                BridgeExportPackaging.extractPackFormatRange("{\"pack\":{\"min_format\":[97,0],\"max_format\":[97,1]}}"));
        assertArrayEquals(new double[] { packVersion(97, 0), packVersion(97, 1) },
                BridgeExportPackaging.extractPackFormatRange("{\"pack\":{\"min_format\":[97,0],\"max_format\":[97,1]},"
                        + "\"overlays\":{\"entries\":[{\"min_format\":48,\"max_format\":57}]}}"));
        assertArrayEquals(new double[] { packVersion(121, 0), packVersion(121, Integer.MAX_VALUE) },
                BridgeExportPackaging.extractPackFormatRange("{\"outer\":{\"pack\":{\"description\":\"nested\"}},"
                        + "\"pack\":{\"min_format\":121.0,\"max_format\":121.0}}"));
        assertArrayEquals(new double[] { packVersion(97, 0), packVersion(97, 1) },
                BridgeExportPackaging.extractPackFormatRange("{\"pack\":{\"overlays\":{\"entries\":[{\"min_format\":48,"
                        + "\"max_format\":57}]},\"min_format\":[97,0],\"max_format\":[97,1]}}"));
        assertNull(BridgeExportPackaging.extractPackFormatRange("{\"pack\":{\"overlays\":{\"entries\":[{\"min_format\":48,"
                + "\"max_format\":57}]}}}"));
        assertNull(BridgeExportPackaging.extractPackFormatRange("{\"pack\":{\"pack_format\":\"${dynamic}\"}}"));
        assertTrue(BridgeExportPackaging.packFormatRangesOverlap(
                new double[] { packVersion(121, 0), packVersion(121, 0) },
                new double[] { packVersion(120, 0), packVersion(122, 0) }));
        assertFalse(BridgeExportPackaging.packFormatRangesOverlap(
                new double[] { packVersion(48, 0), packVersion(48, 0) },
                new double[] { packVersion(57, 0), packVersion(57, 0) }));
        double[] integerMajor97Range = BridgeExportPackaging.extractPackFormatRange(
                "{\"pack\":{\"min_format\":97,\"max_format\":97}}");
        assertTrue(BridgeExportPackaging.packFormatRangesOverlap(integerMajor97Range,
                BridgeExportPackaging.extractPackFormatRange("{\"pack\":{\"min_format\":[97,1],\"max_format\":[97,1]}}")));
        assertFalse(BridgeExportPackaging.packFormatRangesOverlap(integerMajor97Range,
                BridgeExportPackaging.extractPackFormatRange("{\"pack\":{\"min_format\":[98,0],\"max_format\":[98,0]}}")));
    }

    private static double packVersion(int major, int minor) {
        return major * 4_000_000_000.0 + minor;
    }

}
