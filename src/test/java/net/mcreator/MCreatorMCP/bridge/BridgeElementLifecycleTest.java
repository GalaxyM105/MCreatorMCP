package net.mcreator.MCreatorMCP.bridge;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BridgeElementLifecycleTest {

    @Test
    void localizationTokenReplacementUsesLastRegistryOccurrence() {
        assertEquals("item.minecraft.splash_potion.effect.potion",
                BridgeElementLifecycle.replaceLastOccurrence(
                        "item.minecraft.splash_potion.effect.splash_potion", "splash_potion", "potion"));
        assertEquals("item.testmod.renamed_stone.description_0",
                BridgeElementLifecycle.replaceLastOccurrence(
                        "item.testmod.splash_stone.description_0", "splash_stone", "renamed_stone"));
    }


    @Test
    void resourceLocationMappingsComeFromTargetGeneratedOutput() {
        String duplicateGenerated = "name=compat20263:dirt sequence=compat20263:blocks/dirt "
                + "model=compat20263:item/dirt portal=compat20263:dirt_portal texture=compat20263:block/stone";
        var replacements = BridgeElementLifecycle.inferResourceLocationReplacements(
                duplicateGenerated, "compat20263", "stone", "dirt");

        String input = "name=compat20263:stone sequence=compat20263:blocks/stone model=compat20263:item/stone "
                + "portal=compat20263:stone_portal texture=compat20263:block/stone longer=compat20263:stone_bricks";
        String expected = "name=compat20263:dirt sequence=compat20263:blocks/dirt model=compat20263:item/dirt "
                + "portal=compat20263:dirt_portal texture=compat20263:block/stone longer=compat20263:stone_bricks";
        assertEquals(expected, BridgeElementLifecycle.replaceResourceLocationLiterals(input, replacements));
    }


    @Test
    void qualifiedRegistryConstantsRetargetWithoutTouchingVanillaConstants() {
        String input = "event.registerItem(extension, Compat20263ModItems.STONE.get()); "
                + "boolean vanilla = state.is(Blocks.STONE); "
                + "sound(Compat20263ModSounds.STONE);";
        assertEquals("event.registerItem(extension, Compat20263ModItems.DIRT.get()); "
                        + "boolean vanilla = state.is(Blocks.STONE); "
                        + "sound(Compat20263ModSounds.STONE);",
                BridgeElementLifecycle.replaceQualifiedRegistryConstants(input, "Compat20263Mod", java.util.List.of("Blocks", "Items"), "STONE", "DIRT"));
    }


    @Test
    void quotedIdentifierMappingsComeFromTargetGeneratedOutput() {
        String duplicateGenerated = "ResourceLocation.fromNamespaceAndPath(Compat20263Mod.MODID, \"dirt\") "
                + "Type<DirtSlotMessage> type = new Type<>(id, \"dirt_slots\"); "
                + "String inheritedTexture = \"stone\";";
        var replacements = BridgeElementLifecycle.inferQuotedIdentifierReplacements(
                duplicateGenerated, "stone", "dirt");

        String input = "ResourceLocation.fromNamespaceAndPath(modid, \"stone\") type(ResourceLocation.parse(\"stone_slots\"));\n message(\"stone\") word stone";
        assertEquals("ResourceLocation.fromNamespaceAndPath(modid, \"dirt\") type(ResourceLocation.parse(\"stone_slots\"));\n message(\"stone\") word stone",
                BridgeElementLifecycle.replaceQuotedIdentifierLiterals(input, replacements));
    }


    @Test
    void javaResourceLocationsRetargetManualSelfReferencesWithoutTexturePaths() {
        String input = "loot=\"compat20263:blocks/stone\" texture=\"compat20263:textures/block/stone\" "
                + "other=\"compat20263:blocks/stone_brick\" vanilla=\"minecraft:blocks/stone\"";
        assertEquals("loot=\"compat20263:blocks/dirt\" texture=\"compat20263:textures/block/stone\" "
                        + "other=\"compat20263:blocks/stone_brick\" vanilla=\"minecraft:blocks/stone\"",
                BridgeElementLifecycle.replaceJavaResourceLocations(input, "compat20263", "stone", "dirt", true));
    }

    @Test
    void nestedGeneratedSuffixesDoNotCollapseIntoStraightModel() {
        String duplicateGenerated = "straight=compat20263:block/marble inner=compat20263:block/marble_inner";
        var replacements = BridgeElementLifecycle.inferResourceLocationReplacements(
                duplicateGenerated, "compat20263", "marble_inner", "marble");
        String input = "straight=compat20263:block/marble_inner inner=compat20263:block/marble_inner_inner";
        assertEquals("straight=compat20263:block/marble inner=compat20263:block/marble_inner",
                BridgeElementLifecycle.replaceResourceLocationLiterals(input, replacements));
    }


    @Test
    void blockQualifiedConstantsIncludeBlockEntitiesButNotSounds() {
        String input = "item=Compat20263ModItems.STONE blockEntity=Compat20263ModBlockEntities.STONE "
                + "sound=Compat20263ModSounds.STONE";
        assertEquals("item=Compat20263ModItems.DIRT blockEntity=Compat20263ModBlockEntities.DIRT "
                        + "sound=Compat20263ModSounds.STONE",
                BridgeElementLifecycle.replaceQualifiedRegistryConstants(input, "Compat20263Mod",
                        java.util.List.of("Blocks", "Items", "BlockEntities"), "STONE", "DIRT"));
    }



    @Test
    void javaResourceLocationsPreserveUnassociatedLootPaths() {
        String input = "bare=\"compat20263:stone\" loot=\"compat20263:blocks/stone\" "
                + "custom=\"compat20263:gameplay/stone\"";
        assertEquals("bare=\"compat20263:dirt\" loot=\"compat20263:blocks/stone\" "
                        + "custom=\"compat20263:gameplay/stone\"",
                BridgeElementLifecycle.replaceJavaResourceLocations(input, "compat20263", "stone", "dirt", false));
    }


    @Test
    void quotedIdentifierMappingsPreserveVanillaNamespaces() {
        var replacements = java.util.Map.of("\"stone\"", "\"dirt\"");
        String input = "mod(Identifier.fromNamespaceAndPath(Compat20263Mod.MODID, \"stone\"));\n"
                + "vanilla(Identifier.fromNamespaceAndPath(Identifier.DEFAULT_NAMESPACE, \"stone\"));\n"
                + "vanillaString(Identifier.fromNamespaceAndPath(\"minecraft\", \"stone\"));";
        String replaced = BridgeElementLifecycle.replaceQuotedIdentifierLiterals(input, replacements);
        org.junit.jupiter.api.Assertions.assertTrue(replaced.contains("Compat20263Mod.MODID, \"dirt\""));
        org.junit.jupiter.api.Assertions.assertTrue(replaced.contains("Identifier.DEFAULT_NAMESPACE, \"stone\""));
        org.junit.jupiter.api.Assertions.assertTrue(replaced.contains("\"minecraft\", \"stone\""));
    }


    @Test
    void generatedVanillaTagIdentifiersAreRetargeted() {
        String generated = "return TagKey.create(Registries.GAME_EVENT, Identifier.withDefaultNamespace(\"dirt_can_listen\"));";
        var replacements = BridgeElementLifecycle.inferQuotedIdentifierReplacements(generated, "stone", "dirt");
        var vanillaKeys = BridgeElementLifecycle.inferVanillaQuotedIdentifierKeys(generated, "stone", "dirt");
        String input = "return TagKey.create(Registries.GAME_EVENT, Identifier.withDefaultNamespace(\"stone_can_listen\"));";
        org.junit.jupiter.api.Assertions.assertTrue(
                BridgeElementLifecycle.replaceQuotedIdentifierLiterals(input, replacements, vanillaKeys)
                        .contains("\"dirt_can_listen\""));
    }



    @Test
    void typeAwareSuffixedConstantsIncludeSpawnEggs() {
        String input = "egg=Compat20263ModItems.STONE_SPAWN_EGG projectile=Compat20263ModEntities.STONE_PROJECTILE "
                + "sound=Compat20263ModSounds.STONE_SPAWN_EGG";
        assertEquals("egg=Compat20263ModItems.DIRT_SPAWN_EGG projectile=Compat20263ModEntities.DIRT_PROJECTILE "
                        + "sound=Compat20263ModSounds.STONE_SPAWN_EGG",
                BridgeElementLifecycle.replaceSuffixedQualifiedRegistryConstants(input, "Compat20263Mod",
                        java.util.Map.of("Entities", java.util.List.of("_PROJECTILE"), "Items",
                                java.util.List.of("_SPAWN_EGG")), "STONE", "DIRT"));
    }


    @Test
    void flowingFluidConstantsAreRetargeted() {
        assertEquals("still=Compat20263ModFluids.DIRT flowing=Compat20263ModFluids.FLOWING_DIRT",
                BridgeElementLifecycle.replacePrefixedQualifiedRegistryConstant(
                        "still=Compat20263ModFluids.DIRT flowing=Compat20263ModFluids.FLOWING_STONE",
                        "Compat20263Mod", "Fluids", "FLOWING_", "STONE", "DIRT"));
    }


    @Test
    void signWallAndStandingConstantsAreRetargetedAtomically() {
        String content = "standing=Compat20263ModBlocks.STONE_SIGN wall=Compat20263ModBlocks.STONE_WALL_SIGN";
        assertEquals("standing=Compat20263ModBlocks.STONE_WALL_SIGN wall=Compat20263ModBlocks.STONE_WALL_WALL_SIGN",
                BridgeElementLifecycle.replaceQualifiedRegistryConstantMap(content, java.util.Map.of(
                        "Compat20263ModBlocks.STONE_SIGN", "Compat20263ModBlocks.STONE_WALL_SIGN",
                        "Compat20263ModBlocks.STONE_WALL_SIGN", "Compat20263ModBlocks.STONE_WALL_WALL_SIGN")));
    }

    @Test
    void inverseSignWallConstantOverlapIsRetargetedAtomically() {
        String content = "standing=Compat20263ModBlocks.STONE_WALL_SIGN wall=Compat20263ModBlocks.STONE_WALL_WALL_SIGN";
        assertEquals("standing=Compat20263ModBlocks.STONE_SIGN wall=Compat20263ModBlocks.STONE_WALL_SIGN",
                BridgeElementLifecycle.replaceQualifiedRegistryConstantMap(content, java.util.Map.of(
                        "Compat20263ModBlocks.STONE_WALL_SIGN", "Compat20263ModBlocks.STONE_SIGN",
                        "Compat20263ModBlocks.STONE_WALL_WALL_SIGN", "Compat20263ModBlocks.STONE_WALL_SIGN")));
    }


    @Test
    void overlappingStillAndFlowingFluidConstantsAreRetargetedAtomically() {
        String content = "still=Compat20263ModFluids.STONE flowing=Compat20263ModFluids.FLOWING_STONE";
        assertEquals("still=Compat20263ModFluids.FLOWING_STONE flowing=Compat20263ModFluids.FLOWING_FLOWING_STONE",
                BridgeElementLifecycle.replaceQualifiedRegistryConstantMap(content, java.util.Map.of(
                        "Compat20263ModFluids.STONE", "Compat20263ModFluids.FLOWING_STONE",
                        "Compat20263ModFluids.FLOWING_STONE", "Compat20263ModFluids.FLOWING_FLOWING_STONE")));
    }


    @Test
    void overlappingGeneratedClassNamesAreRetargetedAtomically() {
        assertEquals("new StoneWallSignBlock(new StoneWallSignWallSignBlock());",
                BridgeElementLifecycle.replaceJavaIdentifierMap("new StoneBlock(new StoneWallSignBlock());", java.util.Map.of(
                        "StoneBlock", "StoneWallSignBlock",
                        "StoneWallSignBlock", "StoneWallSignWallSignBlock")));
    }


    @Test
    void multilineIdentifierCallsAreRecognizedAsResourceContexts() {
        String content = "var id = Identifier.fromNamespaceAndPath(\n"
                + "        Compat20263Mod.MODID, \"stone\");";
        assertEquals("var id = Identifier.fromNamespaceAndPath(\n"
                        + "        Compat20263Mod.MODID, \"dirt\");",
                BridgeElementLifecycle.replaceQuotedIdentifierLiterals(content,
                        java.util.Map.of("\"stone\"", "\"dirt\"")));
    }


    @Test
    void singleArgumentParseIdentifiersRemainVanillaReferences() {
        String content = "var id = Identifier.parse(\"stone\");";
        assertEquals(content, BridgeElementLifecycle.replaceQuotedIdentifierLiterals(content,
                java.util.Map.of("\"stone\"", "\"dirt\"")));
    }


    @Test
    void earlierParseCallsDoNotMarkLaterModIdentifiersVanilla() {
        String content = "both(Identifier.parse(\"minecraft:example\"), "
                + "Identifier.fromNamespaceAndPath(modid, \"stone\"));";
        assertEquals("both(Identifier.parse(\"minecraft:example\"), "
                        + "Identifier.fromNamespaceAndPath(modid, \"dirt\"));",
                BridgeElementLifecycle.replaceQuotedIdentifierLiterals(content,
                        java.util.Map.of("\"stone\"", "\"dirt\"")));
    }


    @Test
    void parenthesesInsideEarlierStringsDoNotHideIdentifierContexts() {
        String content = "both(\"(\", Identifier.fromNamespaceAndPath(modid, \"stone\"));";
        assertEquals("both(\"(\", Identifier.fromNamespaceAndPath(modid, \"dirt\"));",
                BridgeElementLifecycle.replaceQuotedIdentifierLiterals(content,
                        java.util.Map.of("\"stone\"", "\"dirt\"")));
    }


    @Test
    void parenthesizedRegistryPathsStillUseOuterIdentifierContexts() {
        String content = "var id = Identifier.fromNamespaceAndPath(modid, (\"stone\"));";
        assertEquals("var id = Identifier.fromNamespaceAndPath(modid, (\"dirt\"));",
                BridgeElementLifecycle.replaceQuotedIdentifierLiterals(content,
                        java.util.Map.of("\"stone\"", "\"dirt\"")));
    }

    @Test
    void quotesInsideTextBlocksDoNotHideLaterIdentifierContexts() {
        String content = "String text = \"\"\"\nvalue \" nested\n\"\"\";\n"
                + "var id = Identifier.fromNamespaceAndPath(modid, \"stone\");";
        assertEquals("String text = \"\"\"\nvalue \" nested\n\"\"\";\n"
                        + "var id = Identifier.fromNamespaceAndPath(modid, \"dirt\");",
                BridgeElementLifecycle.replaceQuotedIdentifierLiterals(content,
                        java.util.Map.of("\"stone\"", "\"dirt\"")));
    }


    @Test
    void escapedTripleQuotesDoNotCloseTextBlocks() {
        String content = "String text = \"\"\"\nvalue \\" + "\"\"\"" + " nested\n\"\"\";\n"
                + "var id = Identifier.fromNamespaceAndPath(modid, \"stone\");";
        String expected = "String text = \"\"\"\nvalue \\" + "\"\"\"" + " nested\n\"\"\";\n"
                + "var id = Identifier.fromNamespaceAndPath(modid, \"dirt\");";
        assertEquals(expected, BridgeElementLifecycle.replaceQuotedIdentifierLiterals(content,
                java.util.Map.of("\"stone\"", "\"dirt\"")));
    }

    @Test
    void javaCommentsAreBlankedWithoutTouchingStringContents() {
        String input = "String url = \"https://example.test/a*b\"; // Blocks.STONE\n"
                + "/*\nimport net.minecraft.world.level.block.Blocks;\n*/\n"
                + "String template = \"\"\"\n// not a comment\n\"\"\";\n";
        String stripped = BridgeElementLifecycle.stripJavaComments(input);

        assertEquals(input.length(), stripped.length());
        assertTrue(stripped.contains("https://example.test/a*b"));
        assertTrue(stripped.contains("// not a comment"));
        assertFalse(stripped.contains("import net.minecraft.world.level.block.Blocks"));
        assertFalse(stripped.contains("// Blocks.STONE"));
    }

    @Test
    void vanillaHolderQualifiersRequireVanillaImportsAndNoCustomHolder(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tempDir)
            throws Exception {
        java.nio.file.Path source = tempDir.resolve("Use.java");
        Files.writeString(source, "");

        assertFalse(BridgeElementLifecycle.isExternalConstantHolderQualifier(
                "Blocks", "import com.example.Blocks;", source.toFile()));
        assertFalse(BridgeElementLifecycle.isExternalConstantHolderQualifier("Blocks", "", source.toFile()));
        assertTrue(BridgeElementLifecycle.isExternalConstantHolderQualifier(
                "Blocks", "import net.minecraft.world.level.block.Blocks;", source.toFile()));
        assertTrue(BridgeElementLifecycle.isExternalConstantHolderQualifier(
                "Blocks", "import net.minecraft.world.level.block.*;", source.toFile()));
        assertTrue(BridgeElementLifecycle.isExternalConstantHolderQualifier(
                "net.minecraft.world.level.block.Blocks", "", source.toFile()));
        assertFalse(BridgeElementLifecycle.isExternalConstantHolderQualifier(
                "com.example.Blocks", "", source.toFile()));

        Files.writeString(tempDir.resolve("Blocks.java"), "class Blocks {}");
        assertTrue(BridgeElementLifecycle.isExternalConstantHolderQualifier(
                "Blocks", "import net.minecraft.world.level.block.Blocks;", source.toFile()));
        assertFalse(BridgeElementLifecycle.isExternalConstantHolderQualifier(
                "Blocks", "import net.minecraft.world.level.block.*;", source.toFile()));
    }


    @Test
    void vanillaStaticImportsIncludeUnambiguousWildcards() {
        assertTrue(BridgeElementLifecycle.hasExternalConstantStaticImport(
                "import static net.minecraft.world.item.Items.PIG_SPAWN_EGG;", "PIG_SPAWN_EGG"));
        assertTrue(BridgeElementLifecycle.hasExternalConstantStaticImport(
                "import static net.minecraft.world.item.Items.*;", "PIG_SPAWN_EGG"));
        assertFalse(BridgeElementLifecycle.hasExternalConstantStaticImport(
                "import static net.minecraft.world.item.Items.*;\nimport static net.mcreator.compat20263.init.Compat20263ModItems.*;",
                "PIG_SPAWN_EGG"));
        assertFalse(BridgeElementLifecycle.hasExternalConstantStaticImport(
                "import static net.mcreator.compat20263.init.Compat20263ModItems.*;", "PIG_SPAWN_EGG"));
    }


    @Test
    void whitespaceAroundQualifierDotDoesNotHideTheQualifier() throws Exception {
        java.lang.reflect.Method method = BridgeElementLifecycle.class.getDeclaredMethod(
                "javaQualifierBefore", String.class, int.class);
        method.setAccessible(true);
        String content = "return Blocks\n    .\tSTONE;";
        int constantStart = content.indexOf("STONE");
        assertEquals("Blocks", method.invoke(null, content, constantStart));
        String spacedPackage = "return net.minecraft.world.level.block\n    .\tBlocks\n    .\tSTONE;";
        assertEquals("net.minecraft.world.level.block.Blocks",
                method.invoke(null, spacedPackage, spacedPackage.indexOf("STONE")));
    }


    @Test
    void escapedTripleQuoteDoesNotEndTextBlock() {
        String input = "String template = \"\"\"\nescaped \\\"\\\"\\\" still text\n\"\"\";\n// hidden comment\nvar id = Compat20263ModBlocks.STONE;\n";
        String stripped = BridgeElementLifecycle.stripJavaComments(input);

        assertTrue(stripped.contains("escaped"));
        assertTrue(stripped.contains("still text"));
        assertTrue(stripped.contains("Compat20263ModBlocks.STONE"));
        assertFalse(stripped.contains("// hidden comment"));
    }


    @Test
    void carriageReturnEndsLineComments() {
        String input = "// comment\rvar id = Compat20263ModBlocks.STONE;\r// next\r\nvar other = 1;";
        String stripped = BridgeElementLifecycle.stripJavaComments(input);

        assertEquals(input.length(), stripped.length());
        assertTrue(stripped.contains("Compat20263ModBlocks.STONE"));
        assertTrue(stripped.contains("var other"));
        assertFalse(stripped.contains("// comment"));
    }


    @Test
    void customWildcardHolderOverridesVanillaWildcardHolder(@org.junit.jupiter.api.io.TempDir java.nio.file.Path tempDir)
            throws Exception {
        java.nio.file.Path sourceRoot = tempDir.resolve("src/main/java");
        java.nio.file.Path customPackage = sourceRoot.resolve("com/example");
        Files.createDirectories(customPackage);
        java.nio.file.Path source = customPackage.resolve("Use.java");
        Files.writeString(source, "");
        String imports = "import net.minecraft.world.level.block.*;\nimport com.example.*;";

        assertTrue(BridgeElementLifecycle.isExternalConstantHolderQualifier("Blocks", imports, source.toFile()));
        Files.writeString(customPackage.resolve("Blocks.java"), "package com.example; class Blocks {}");
        assertFalse(BridgeElementLifecycle.isExternalConstantHolderQualifier("Blocks", imports, source.toFile()));
    }

}
