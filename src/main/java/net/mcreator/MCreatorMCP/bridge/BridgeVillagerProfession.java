package net.mcreator.MCreatorMCP.bridge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.mcreator.element.GeneratableElement;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.parts.Sound;
import net.mcreator.element.types.VillagerProfession;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.TagsUtils;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.minecraft.MCItem;
import net.mcreator.minecraft.resourcepack.ResourcePackInfo;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.elements.TagElement;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.module.ModuleDescriptor;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class BridgeVillagerProfession {

    private static final String DEFAULT_POI = "minecraft:crafting_table";
    private static final String DEFAULT_SOUND = "entity.villager.work_librarian";
    private static final String DEFAULT_COLOR = "#8A5A2B";
    private static final Set<String> HATS = Set.of("NONE", "PARTIAL", "FULL");
    private static final Pattern HEX_COLOR = Pattern.compile("#?[0-9a-fA-F]{6}");
    private static final Pattern TEXTURE_NAME = Pattern.compile("[a-z0-9_.-]+(?:\\.png)?");
    private static final Set<String> VANILLA_POI_BLOCKS = vanillaPoiBlocks();


    private static Set<String> vanillaPoiBlocks() {
        Set<String> result = new java.util.HashSet<>(Set.of(
                "Blocks.BLAST_FURNACE", "Blocks.SMOKER", "Blocks.CARTOGRAPHY_TABLE", "Blocks.BREWING_STAND",
                "Blocks.COMPOSTER", "Blocks.BARREL", "Blocks.FLETCHING_TABLE", "Blocks.CAULDRON",
                "Blocks.WATER_CAULDRON", "Blocks.LAVA_CAULDRON", "Blocks.POWDER_SNOW_CAULDRON",
                "Blocks.LECTERN", "Blocks.STONECUTTER", "Blocks.LOOM", "Blocks.SMITHING_TABLE", "Blocks.GRINDSTONE",
                "Blocks.BELL", "Blocks.BEEHIVE", "Blocks.BEE_NEST", "Blocks.NETHER_PORTAL", "Blocks.LODESTONE",
                "Blocks.TEST_INSTANCE_BLOCK"));
        for (String color : List.of("WHITE", "ORANGE", "MAGENTA", "LIGHT_BLUE", "YELLOW", "LIME", "PINK", "GRAY",
                "LIGHT_GRAY", "CYAN", "PURPLE", "BLUE", "BROWN", "GREEN", "RED", "BLACK"))
            result.add("Blocks." + color + "_BED");
        for (String prefix : List.of("", "EXPOSED_", "WEATHERED_", "OXIDIZED_", "WAXED_", "WAXED_EXPOSED_",
                "WAXED_WEATHERED_", "WAXED_OXIDIZED_"))
            result.add("Blocks." + prefix + "LIGHTNING_ROD");
        return Set.copyOf(result);
    }

    private BridgeVillagerProfession() {
    }

    static Map<String, Object> createVillagerProfession(MCreator mcreator, CreateVillagerProfessionTool.Args input)
            throws Exception {
        return createVillagerProfession(mcreator, input, new ArrayList<>());
    }

    static Map<String, Object> createVillagerProfession(MCreator mcreator, CreateVillagerProfessionTool.Args input,
            List<BridgeElementCreation.CreatedElement> createdElements) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.VILLAGERPROFESSION))
            throw new IllegalArgumentException("The active generator does not support villager-profession elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName,
                ModElementType.VILLAGERPROFESSION);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.VILLAGERPROFESSION);
        Preflight preflight = preflight(workspace, input, modElement);
        validatePointOfInterestAvailable(workspace, preflight.pointOfInterest());

        VillagerProfession profession = buildProfession(workspace, modElement, preflight);
        WorkspaceMutationSnapshot mutationSnapshot = WorkspaceMutationSnapshot.capture(mcreator, modElement, profession);
        List<File> generatedSourceTextures = preflight.generatedTextureFiles(workspace);
        List<File> finalizedTextureCopies = finalizedTextureCopies(workspace, modElement);
        List<File> preexistingGeneratedSourceTextures = existingFiles(generatedSourceTextures);
        List<File> preexistingFinalizedTextureCopies = existingFiles(finalizedTextureCopies);
        List<ManagedFile> preexistingFinalizedTextureSnapshot = snapshotExistingFiles(preexistingFinalizedTextureCopies);
        boolean legacyFormat = isLegacyProfessionFormat(workspace);
        ManagedTagFileSnapshot managedTagBefore = ManagedTagFileSnapshot.capture(workspace, modElement);
        Map<String, Object> creationResult = null;
        List<GeneratorFile> preview = List.of();
        String textureTemplateSource = null;
        try {
            textureTemplateSource = writeGeneratedTextures(workspace, preflight);
            preview = previewGeneratedOutputs(mcreator, profession, legacyFormat);
            validateExpectedOutputs(modElement, profession, preview, legacyFormat);
            validateManagedTagFiles(workspace, modElement, legacyFormat);

            Map<String, Object> extra = new LinkedHashMap<>();
            extra.put("displayName", preflight.displayName());
            extra.put("pointOfInterest", preflight.pointOfInterest());
            extra.put("actionSound", preflight.actionSound());
            extra.put("hat", preflight.hat());
            extra.put("color", preflight.colorHex());
            extra.put("professionTexture", preflight.professionTexture());
            extra.put("zombifiedProfessionTexture", preflight.zombifiedProfessionTexture());
            extra.put("generatedProfessionTexture", preflight.generateProfessionTexture());
            extra.put("generatedZombifiedProfessionTexture", preflight.generateZombifiedProfessionTexture());
            extra.put("textureTemplateSource", textureTemplateSource);
            extra.put("textureFiles", workspaceRelativeFilePaths(workspace, preflight.textureFiles(workspace)));
            extra.put("finalizedTextureCopies", workspaceRelativeFilePaths(workspace, finalizedTextureCopies));
            extra.put("generatedOutputs", workspaceRelativePaths(workspace, preview));
            creationResult = BridgeElementCreation.storeNewElement(mcreator, modElement, profession, extra,
                    createdElements);
            verifyGeneratedOutputs(preview);
            verifyProfessionRegistration(workspace, modElement, profession, legacyFormat);
            verifyProfessionTextures(workspace, preflight, modElement);
            verifyProfessionLocalization(workspace, modElement, preflight.displayName(), legacyFormat);
            verifyPointOfInterestTag(workspace, modElement);
            if (!legacyFormat)
                verifyTradeSetTags(workspace, modElement);
        } catch (Exception e) {
            int rolledBack = BridgeBossEncounter.rollbackCreatedElements(mcreator, createdElements, e);
            try {
                mutationSnapshot.restore(workspace, modElement, createdElements);
                managedTagBefore.restore();
                for (ManagedFile textureCopy : preexistingFinalizedTextureSnapshot)
                    textureCopy.restore();
            } catch (Exception rollbackFailure) {
                e.addSuppressed(rollbackFailure);
            }
            deleteRollbackArtifacts(newFiles(finalizedTextureCopies, preexistingFinalizedTextureCopies), e);
            deleteRollbackArtifacts(newFiles(generatedSourceTextures, preexistingGeneratedSourceTextures), e);
            throw new IllegalStateException("Basic villager-profession creation failed; rolled back " + rolledBack
                    + " created element(s): " + e.getMessage(), e);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.putAll(creationResult);
        result.put("atomicRollback", true);
        result.put("profession", workspace.getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName());
        return result;
    }

    private record GeneratedTexturePlan(String textureName, byte[] pngBytes, boolean vanillaTemplate) {
    }

    private record Preflight(String displayName, String pointOfInterest, String actionSound, String hat,
            String colorHex, Color color, String professionTexture, String zombifiedProfessionTexture,
            boolean generateProfessionTexture, boolean generateZombifiedProfessionTexture,
            @Nullable GeneratedTexturePlan professionTexturePlan,
            @Nullable GeneratedTexturePlan zombifiedProfessionTexturePlan) {
        List<File> textureFiles(Workspace workspace) {
            List<File> result = new ArrayList<>();
            result.add(textureFile(workspace, professionTexture));
            result.add(textureFile(workspace, zombifiedProfessionTexture));
            return result;
        }

        List<File> generatedTextureFiles(Workspace workspace) {
            List<File> result = new ArrayList<>();
            if (generateProfessionTexture)
                result.add(textureFile(workspace, professionTexture));
            if (generateZombifiedProfessionTexture)
                result.add(textureFile(workspace, zombifiedProfessionTexture));
            return result;
        }
    }

    static void validateInput(Workspace workspace, CreateVillagerProfessionTool.Args input, String elementName)
            throws IOException {
        ModElement probeElement = new ModElement(workspace, elementName, ModElementType.VILLAGERPROFESSION);
        Preflight preflight = preflight(workspace, input, probeElement);
        validatePointOfInterestAvailable(workspace, preflight.pointOfInterest());
        validateManagedTagFiles(workspace, probeElement, isLegacyProfessionFormat(workspace));
    }

    private static Preflight preflight(Workspace workspace, CreateVillagerProfessionTool.Args input,
            ModElement modElement) throws IOException {
        String displayName = input.displayName == null || input.displayName.isBlank()
                ? spacedName(modElement.getName()) : input.displayName.trim();
        if (displayName.isEmpty())
            throw new IllegalArgumentException("displayName must not be empty");
        String pointOfInterest = requiredBlockReference(workspace,
                input.pointOfInterest == null || input.pointOfInterest.isBlank() ? DEFAULT_POI : input.pointOfInterest,
                "pointOfInterest");
        String actionSound = BridgeBiome.normalizeMappableReference(workspace,
                input.actionSound == null || input.actionSound.isBlank() ? DEFAULT_SOUND : input.actionSound,
                "actionSound", ElementUtil.loadAllSounds(workspace), "sounds", 0, "sound");
        String hat = validateHat(input.hat);
        String colorHex = normalizeHexColor(input.color == null || input.color.isBlank() ? DEFAULT_COLOR : input.color);
        Color color = Color.decode(colorHex);

        String registryBase = modElement.getRegistryName();
        boolean generateProfession = input.professionTexture == null || input.professionTexture.isBlank();
        boolean generateZombified = input.zombifiedProfessionTexture == null || input.zombifiedProfessionTexture.isBlank();
        if (!generateProfession && !generateZombified && input.color != null && !input.color.isBlank())
            throw new IllegalArgumentException("color is ineffective when both professionTexture and zombifiedProfessionTexture are supplied");
        String professionTexture = generateProfession ? registryBase + "_profession.png"
                : normalizeTextureReference(workspace, input.professionTexture, "professionTexture");
        String zombifiedTexture = generateZombified ? registryBase + "_zombified_profession.png"
                : normalizeTextureReference(workspace, input.zombifiedProfessionTexture, "zombifiedProfessionTexture");

        GeneratedTexturePlan professionPlan = generateProfession
                ? createGeneratedTexturePlan(workspace, professionTexture,
                        "assets/minecraft/textures/entity/villager/profession/farmer.png", color, false)
                : null;
        GeneratedTexturePlan zombifiedPlan = generateZombified
                ? createGeneratedTexturePlan(workspace, zombifiedTexture,
                        "assets/minecraft/textures/entity/zombie_villager/profession/farmer.png", color, true)
                : null;
        if (professionPlan != null)
            validateGeneratedTextureTarget(workspace, professionPlan, "Generated villager-profession");
        if (zombifiedPlan != null)
            validateGeneratedTextureTarget(workspace, zombifiedPlan, "Generated zombified villager-profession");
        if (!generateProfession)
            validateTextureFile(workspace, professionTexture, "professionTexture");
        if (!generateZombified)
            validateTextureFile(workspace, zombifiedTexture, "zombifiedProfessionTexture");

        byte[] professionBytes = professionPlan != null ? professionPlan.pngBytes()
                : Files.readAllBytes(textureFile(workspace, professionTexture).toPath());
        byte[] zombifiedBytes = zombifiedPlan != null ? zombifiedPlan.pngBytes()
                : Files.readAllBytes(textureFile(workspace, zombifiedTexture).toPath());
        List<File> copies = finalizedTextureCopies(workspace, modElement);
        for (int i = 0; i < copies.size(); i++) {
            File copy = copies.get(i);
            byte[] expected = i == 0 ? professionBytes : zombifiedBytes;
            if (copy.exists() && !Arrays.equals(Files.readAllBytes(copy.toPath()), expected))
                throw new IllegalArgumentException("Villager-profession finalized texture output already exists and would be overwritten: "
                        + displayWorkspacePath(workspace, copy));
        }
        return new Preflight(displayName, pointOfInterest, actionSound, hat, colorHex, color,
                professionTexture, zombifiedTexture, generateProfession, generateZombified, professionPlan, zombifiedPlan);
    }

    private static VillagerProfession buildProfession(Workspace workspace, ModElement modElement, Preflight preflight) {
        VillagerProfession profession = new VillagerProfession(modElement);
        profession.displayName = preflight.displayName();
        profession.pointOfInterest = new MItemBlock(workspace, preflight.pointOfInterest());
        profession.actionSound = new Sound(workspace, preflight.actionSound());
        profession.hat = preflight.hat();
        profession.professionTextureFile = preflight.professionTexture();
        profession.zombifiedProfessionTextureFile = preflight.zombifiedProfessionTexture();
        return profession;
    }

    private static String requiredBlockReference(Workspace workspace, String input, String field) {
        String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, input, field, true);
        if (normalized.isEmpty())
            throw new IllegalArgumentException(field + " must reference a concrete block, not air");
        if (normalized.startsWith("TAG:") || normalized.startsWith("#"))
            throw new IllegalArgumentException(field + " must reference a concrete block, not a tag");
        for (MCItem block : ElementUtil.loadBlocks(workspace)) {
            if (block.getName().equals(normalized))
                return normalized;
        }
        throw new IllegalArgumentException(field + " must reference a block available in the active generator, not an item, tag, external object, or missing element: "
                + input + " (" + normalized + ")");
    }

    private static void validatePointOfInterestAvailable(Workspace workspace, String normalized) {
        if (VANILLA_POI_BLOCKS.contains(normalized))
            throw new IllegalArgumentException("pointOfInterest already has a vanilla point-of-interest type: " + normalized
                    + "; choose a workstation block that is not already a point of interest");
        MItemBlock candidate = new MItemBlock(workspace, normalized);
        String candidate0 = candidate.getMappedValue(0);
        String candidate1 = candidate.getMappedValue(1);
        for (ModElement element : workspace.getModElementsByType(ModElementType.VILLAGERPROFESSION)) {
            GeneratableElement generatable = element.getGeneratableElement();
            if (!(generatable instanceof VillagerProfession other) || other.pointOfInterest == null)
                continue;
            String otherRaw = other.pointOfInterest.getUnmappedValue();
            String other0 = other.pointOfInterest.getMappedValue(0);
            String other1 = other.pointOfInterest.getMappedValue(1);
            if (normalized.equals(otherRaw) || (!candidate0.isEmpty() && candidate0.equals(other0))
                    || (!candidate1.isEmpty() && candidate1.equals(other1)))
                throw new IllegalArgumentException("pointOfInterest is already used by custom villager profession "
                        + element.getName() + ": " + normalized);
        }
    }

    private static String validateHat(@Nullable String input) {
        String value = input == null || input.isBlank() ? "PARTIAL" : input.trim().toUpperCase(Locale.ROOT);
        if (!HATS.contains(value))
            throw new IllegalArgumentException("hat must be one of None, Partial, or Full; got: " + input);
        return value.charAt(0) + value.substring(1).toLowerCase(Locale.ROOT);
    }

    private static String normalizeHexColor(String input) {
        if (!HEX_COLOR.matcher(input).matches())
            throw new IllegalArgumentException("color must be a hex RGB color in #RRGGBB form: " + input);
        return (input.startsWith("#") ? input : "#" + input).toUpperCase(Locale.ROOT);
    }

    private static String normalizeTextureReference(Workspace workspace, @Nullable String input, String field) {
        if (input == null || input.isBlank())
            throw new IllegalArgumentException(field + " must not be empty");
        String value = input.trim();
        if (!TEXTURE_NAME.matcher(value).matches() || value.contains(".."))
            throw new IllegalArgumentException(field + " must be a flat lowercase .png texture name in the workspace entity-texture folder: "
                    + input);
        if (!value.endsWith(".png"))
            value += ".png";
        if (!textureFile(workspace, value).isFile())
            throw new IllegalArgumentException(field + " references a missing workspace entity texture: " + input);
        return value;
    }

    private static void validateTextureFile(Workspace workspace, String texture, String field) {
        try {
            BufferedImage image = ImageIO.read(textureFile(workspace, texture));
            if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0)
                throw new IllegalArgumentException(field + " is not a readable PNG image: " + texture);
            if (image.getWidth() != 64 || image.getHeight() != 64)
                throw new IllegalArgumentException(field + " must use the 64x64 villager texture format: " + texture);
        } catch (IOException e) {
            throw new IllegalArgumentException(field + " is not a readable PNG image: " + texture, e);
        }
    }

    private static File textureFile(Workspace workspace, String texture) {
        String base = texture.endsWith(".png") ? texture.substring(0, texture.length() - 4) : texture;
        return workspace.getFolderManager().getTextureFile(base, TextureType.ENTITY);
    }

    private static List<File> finalizedTextureCopies(Workspace workspace, ModElement modElement) {
        File other = workspace.getFolderManager().getTexturesFolder(TextureType.OTHER);
        String registryName = modElement.getRegistryName();
        return List.of(
                new File(other, "entity/villager/profession/" + registryName + ".png"),
                new File(other, "entity/zombie_villager/profession/" + registryName + ".png"));
    }

    private static GeneratedTexturePlan createGeneratedTexturePlan(Workspace workspace, String textureName,
            String vanillaEntry, Color color, boolean zombified) throws IOException {
        BufferedImage template = readVanillaTexture(workspace, vanillaEntry);
        boolean vanillaTemplate = template != null;
        BufferedImage output = template == null ? proceduralTemplate(zombified, color) : recolor(template, color);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        if (!ImageIO.write(output, "png", png))
            throw new IOException("No PNG writer available for generated villager-profession texture");
        return new GeneratedTexturePlan(textureName, png.toByteArray(), vanillaTemplate);
    }

    private static void validateGeneratedTextureTarget(Workspace workspace, GeneratedTexturePlan plan, String label)
            throws IOException {
        File target = textureFile(workspace, plan.textureName());
        if (target.exists() && !Arrays.equals(Files.readAllBytes(target.toPath()), plan.pngBytes()))
            throw new IllegalArgumentException(label + " texture already exists and would be overwritten: "
                    + displayWorkspacePath(workspace, target));
    }

    private static String writeGeneratedTextures(Workspace workspace, Preflight preflight) throws IOException {
        if (!preflight.generateProfessionTexture() && !preflight.generateZombifiedProfessionTexture())
            return "user-supplied";
        boolean usedVanillaTemplate = false;
        if (preflight.generateProfessionTexture())
            usedVanillaTemplate = writeGeneratedTexture(workspace, preflight.professionTexturePlan());
        boolean usedVanillaZombifiedTemplate = false;
        if (preflight.generateZombifiedProfessionTexture())
            usedVanillaZombifiedTemplate = writeGeneratedTexture(workspace, preflight.zombifiedProfessionTexturePlan());
        return (preflight.generateProfessionTexture() ? usedVanillaTemplate : true)
                && (preflight.generateZombifiedProfessionTexture() ? usedVanillaZombifiedTemplate : true)
                ? "recolored-vanilla-profession-overlays" : "procedural-fallback-profession-overlays";
    }

    private static boolean writeGeneratedTexture(Workspace workspace, GeneratedTexturePlan plan) throws IOException {
        File target = textureFile(workspace, plan.textureName());
        if (target.exists()) {
            if (!Arrays.equals(Files.readAllBytes(target.toPath()), plan.pngBytes()))
                throw new IllegalArgumentException("Generated villager-profession texture changed before generation and would be overwritten: "
                        + displayWorkspacePath(workspace, target));
        } else {
            target.getParentFile().mkdirs();
            Files.write(target.toPath(), plan.pngBytes());
        }
        return plan.vanillaTemplate();
    }

    private static @Nullable BufferedImage readVanillaTexture(Workspace workspace, String entryName) {
        try {
            File pack = new ResourcePackInfo.Vanilla(workspace).packFile();
            if (pack == null || !pack.isFile())
                return null;
            try (ZipFile zip = new ZipFile(pack)) {
                ZipEntry entry = zip.getEntry(entryName);
                if (entry == null)
                    return null;
                try (InputStream input = zip.getInputStream(entry)) {
                    return ImageIO.read(input);
                }
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static BufferedImage recolor(BufferedImage template, Color color) {
        BufferedImage result = new BufferedImage(template.getWidth(), template.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < template.getHeight(); y++) {
            for (int x = 0; x < template.getWidth(); x++) {
                int argb = template.getRGB(x, y);
                int alpha = argb >>> 24;
                if (alpha == 0) {
                    result.setRGB(x, y, 0);
                    continue;
                }
                int red = (argb >>> 16) & 0xff;
                int green = (argb >>> 8) & 0xff;
                int blue = argb & 0xff;
                double luminance = (0.299 * red + 0.587 * green + 0.114 * blue) / 255.0;
                double scale = 0.55 + 0.45 * luminance;
                int newRed = Math.min(255, (int) Math.round(color.getRed() * scale));
                int newGreen = Math.min(255, (int) Math.round(color.getGreen() * scale));
                int newBlue = Math.min(255, (int) Math.round(color.getBlue() * scale));
                result.setRGB(x, y, (alpha << 24) | (newRed << 16) | (newGreen << 8) | newBlue);
            }
        }
        return result;
    }

    private static BufferedImage proceduralTemplate(boolean zombified, Color color) {
        BufferedImage result = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D graphics = result.createGraphics();
        Color robe = scaleColor(color, zombified ? 0.58 : 0.72);
        Color trim = scaleColor(zombified ? new Color(67, 102, 62) : color, zombified ? 1.0 : 1.35);
        graphics.setColor(robe);
        graphics.fillRect(16, 16, 32, 16);
        graphics.fillRect(16, 32, 32, 16);
        graphics.setColor(trim);
        graphics.fillRect(16, 24, 32, 3);
        graphics.fillRect(28, 16, 8, 32);
        graphics.fillRect(0, 0, 32, 8);
        graphics.dispose();
        return result;
    }


    private static Color scaleColor(Color color, double scale) {
        return new Color(Math.min(255, (int) Math.round(color.getRed() * scale)),
                Math.min(255, (int) Math.round(color.getGreen() * scale)),
                Math.min(255, (int) Math.round(color.getBlue() * scale)));
    }

    private static boolean isLegacyProfessionFormat(Workspace workspace) {
        return ModuleDescriptor.Version.parse(workspace.getGeneratorConfiguration().getGeneratorMinecraftVersion())
                .compareTo(ModuleDescriptor.Version.parse("26.3")) < 0;
    }

    private static List<GeneratorFile> previewGeneratedOutputs(MCreator mcreator, VillagerProfession profession,
            boolean legacyFormat) {
        List<GeneratorFile> files = BridgeElementCreation.dryRunGeneratedOutputs(mcreator, profession,
                "basic villager profession");
        int minimum = profession.isHatEnabled() ? 1 : 0;
        int expected = legacyFormat ? minimum : 5 + minimum;
        if (files.size() != expected)
            throw new IllegalArgumentException("The active generator emits " + files.size()
                    + " villager-profession outputs but " + expected + " were expected");
        BridgeElementCreation.rejectExistingGeneratedOutputs(mcreator.getWorkspace(), files, "basic villager profession");
        return files;
    }

    private static void validateExpectedOutputs(ModElement modElement, VillagerProfession profession,
            List<GeneratorFile> files, boolean legacyFormat) {
        int tradeSets = 0;
        int hatMetadata = 0;
        for (GeneratorFile file : files) {
            if (file.writer() != GeneratorFile.Writer.JSON)
                throw new IllegalArgumentException("The active generator emits non-JSON villager-profession output");
            String path = file.getFile().getPath().replace(File.separatorChar, '/');
            if (path.contains("/trade_set/" + modElement.getRegistryName() + "/level_")
                    && file.getFile().getName().matches("level_[1-5]\\.json")) {
                tradeSets++;
            } else if (path.endsWith("/textures/entity/villager/profession/" + modElement.getRegistryName() + ".png.mcmeta")) {
                hatMetadata++;
            } else {
                throw new IllegalArgumentException("The active generator emits an unexpected basic villager-profession output: " + path);
            }
        }
        int expectedTradeSets = legacyFormat ? 0 : 5;
        if (tradeSets != expectedTradeSets)
            throw new IllegalArgumentException("The active generator does not emit the expected villager-profession trade-set outputs");
        int expectedHat = profession.isHatEnabled() ? 1 : 0;
        if (hatMetadata != expectedHat)
            throw new IllegalArgumentException("The active generator does not emit the expected villager-profession hat metadata output");
    }


    private static void validateManagedTagFiles(Workspace workspace, ModElement modElement, boolean legacyFormat)
            throws IOException {
        List<TagElement> tags = new ArrayList<>();
        tags.add(TagElement.fromString("POINTS_OF_INTEREST:minecraft:acquirable_job_site"));
        if (!legacyFormat) {
            for (int level = 1; level <= 5; level++)
                tags.add(TagElement.fromString("VILLAGER_TRADES:" + workspace.getWorkspaceSettings().getModID() + ":"
                        + modElement.getRegistryName() + "/level_" + level));
        }
        for (TagElement tagElement : tags) {
            File tagFile = TagsUtils.getTagFileFor(workspace, tagElement);
            if (tagFile == null || !tagFile.isFile())
                continue;
            JsonObject tag;
            try {
                tag = JsonParser.parseString(Files.readString(tagFile.toPath())).getAsJsonObject();
            } catch (Exception e) {
                throw new IllegalArgumentException("basic villager-profession generated-output collision: existing managed tag is not valid JSON: "
                        + tagFile.getAbsolutePath());
            }
            boolean canonicalShape = tag.has("replace") && tag.get("replace").isJsonPrimitive()
                    && tag.get("replace").getAsJsonPrimitive().isBoolean() && !tag.get("replace").getAsBoolean()
                    && tag.has("values") && tag.get("values").isJsonArray() && tag.size() == 2;
            if (!canonicalShape)
                throw new IllegalArgumentException("basic villager-profession generated-output collision: existing managed tag has external content or replace semantics that canonical regeneration would overwrite: "
                        + tagFile.getAbsolutePath());
            List<TagElement.Entry> workspaceEntries = workspace.getTagElements().get(tagElement);
            List<String> representableValues = new ArrayList<>();
            if (workspaceEntries != null) {
                for (TagElement.Entry entry : workspaceEntries)
                    representableValues.add(generatedValueForTagEntry(workspace, tagElement, entry));
            }
            boolean professionTradeTag = tagElement.type() == net.mcreator.minecraft.TagType.VILLAGER_TRADES;
            for (JsonElement value : tag.getAsJsonArray("values")) {
                if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
                    throw new IllegalArgumentException("basic villager-profession generated-output collision: existing managed tag contains non-string external content that canonical regeneration would overwrite: "
                            + tagFile.getAbsolutePath());
                String existingValue = value.getAsString();
                if (professionTradeTag)
                    throw new IllegalArgumentException("basic villager-profession generated-output collision: existing profession trade-set tag already contains trades that a newly created profession must not inherit: "
                            + existingValue + " in " + tagFile.getAbsolutePath());
                if (!representableValues.contains(existingValue))
                    throw new IllegalArgumentException("basic villager-profession generated-output collision: existing managed tag entry is not represented in workspace tag metadata and canonical regeneration would overwrite it: "
                            + existingValue + " in " + tagFile.getAbsolutePath());
            }
        }
    }

    private static String generatedValueForTagEntry(Workspace workspace, TagElement tagElement, TagElement.Entry entry) {
        if (tagElement.type() == net.mcreator.minecraft.TagType.POINTS_OF_INTEREST) {
            String reference = entry.name().startsWith("CUSTOM:") ? entry.name().substring("CUSTOM:".length()) : entry.name();
            ModElement element = workspace.getModElementByName(reference);
            if (element == null && entry.owner() != null && !entry.owner().isBlank())
                element = workspace.getModElementByName(entry.owner());
            if (element != null)
                return workspace.getWorkspaceSettings().getModID() + ":" + element.getRegistryName();
            return workspace.getWorkspaceSettings().getModID() + ":" + reference.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
        }
        String tagName = tagElement.getName();
        int separator = tagName.indexOf('/');
        String professionFolder = separator >= 0 ? tagName.substring(0, separator) : tagName;
        String suffix = separator >= 0 ? tagName.substring(separator + 1) : tagName;
        String tradeFolder = switch (suffix) {
        case "common" -> "1";
        case "uncommon" -> "2";
        case "buying" -> "3";
        default -> suffix.isEmpty() ? suffix : suffix.substring(suffix.length() - 1);
        };
        return workspace.getWorkspaceSettings().getModID() + ":" + professionFolder + "/" + tradeFolder + "/" + entry.name();
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> files) throws IOException {
        for (GeneratorFile file : files) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Basic villager-profession generated-output verification failed; missing output: "
                        + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException("Basic villager-profession generated-output verification failed; content mismatch: "
                        + target.getAbsolutePath());
        }
    }

    private static void verifyProfessionRegistration(Workspace workspace, ModElement modElement,
            VillagerProfession profession, boolean legacyFormat) throws IOException {
        File file = findProfessionInitFile(workspace);
        if (file == null || !file.isFile())
            throw new IllegalStateException("Basic villager-profession generated-output verification failed; missing profession registration Java output");
        String content = Files.readString(file.toPath());
        Pattern registrationPattern = Pattern.compile("registerProfession\\s*\\(\\s*\""
                + Pattern.quote(modElement.getRegistryName()) + "\"");
        java.util.regex.Matcher registrationMatcher = registrationPattern.matcher(content);
        int registrations = 0;
        while (registrationMatcher.find())
            registrations++;
        if (registrations != 1)
            throw new IllegalStateException("Basic villager-profession generated-output verification failed; expected one profession registration but found "
                    + registrations);
        if (!content.contains("PROFESSIONS.register") || !content.contains("POINT_OF_INTEREST_TYPE"))
            throw new IllegalStateException("Basic villager-profession generated-output verification failed; missing profession/POI registration logic");
        String actionSoundToken = "\"" + profession.actionSound.getMappedValue() + "\"";
        if (!content.contains(actionSoundToken))
            throw new IllegalStateException("Basic villager-profession generated-output verification failed; missing profession action sound "
                    + profession.actionSound.getMappedValue());
        if (!legacyFormat && !content.contains("tradeSetResourceKey"))
            throw new IllegalStateException("Basic villager-profession generated-output verification failed; missing data-driven trade-set references");
        if (!profession.isHatEnabled()) {
            File hat = new File(workspace.getFolderManager().getTexturesFolder(TextureType.OTHER),
                    "entity/villager/profession/" + modElement.getRegistryName() + ".png.mcmeta");
            if (hat.exists())
                throw new IllegalStateException("Basic villager-profession generated-output verification failed; unexpected hat metadata for hat=None");
        }
    }

    private static void verifyProfessionTextures(Workspace workspace, Preflight preflight, ModElement modElement)
            throws IOException {
        List<File> sources = preflight.textureFiles(workspace);
        List<File> copies = finalizedTextureCopies(workspace, modElement);
        for (int i = 0; i < copies.size(); i++) {
            if (!copies.get(i).isFile())
                throw new IllegalStateException("Basic villager-profession generated-output verification failed; missing finalized texture copy: "
                        + copies.get(i).getAbsolutePath());
            if (Files.mismatch(sources.get(i).toPath(), copies.get(i).toPath()) != -1L)
                throw new IllegalStateException("Basic villager-profession generated-output verification failed; finalized texture copy differs from source: "
                        + copies.get(i).getAbsolutePath());
        }
    }

    private static void verifyProfessionLocalization(Workspace workspace, ModElement modElement, String displayName,
            boolean legacyFormat) throws IOException {
        String key = legacyFormat
                ? "entity.minecraft.villager." + workspace.getWorkspaceSettings().getModID() + "." + modElement.getRegistryName()
                : "entity.villager." + workspace.getWorkspaceSettings().getModID() + "." + modElement.getRegistryName();
        File lang = new File(workspace.getFolderManager().getWorkspaceFolder(),
                "src/main/resources/assets/" + workspace.getWorkspaceSettings().getModID() + "/lang/en_us.json");
        if (!lang.isFile())
            throw new IllegalStateException("Basic villager-profession generated-output verification failed; missing language file");
        JsonObject json = JsonParser.parseString(Files.readString(lang.toPath())).getAsJsonObject();
        if (!json.has(key) || !displayName.equals(json.get(key).getAsString()))
            throw new IllegalStateException("Basic villager-profession generated-output verification failed; missing display-name localization "
                    + key);
    }

    private static void verifyPointOfInterestTag(Workspace workspace, ModElement modElement) throws IOException {
        TagElement tagElement = TagElement.fromString("POINTS_OF_INTEREST:minecraft:acquirable_job_site");
        File tagFile = TagsUtils.getTagFileFor(workspace, tagElement);
        if (tagFile == null || !tagFile.isFile())
            throw new IllegalStateException("Basic villager-profession generated-output verification failed; missing acquirable job-site tag");
        JsonObject json = JsonParser.parseString(Files.readString(tagFile.toPath())).getAsJsonObject();
        String expected = workspace.getWorkspaceSettings().getModID() + ":" + modElement.getRegistryName();
        for (JsonElement value : json.getAsJsonArray("values")) {
            if (value.isJsonPrimitive() && expected.equals(value.getAsString()))
                return;
            if (value.isJsonObject() && value.getAsJsonObject().has("id")
                    && expected.equals(value.getAsJsonObject().get("id").getAsString()))
                return;
        }
        throw new IllegalStateException("Basic villager-profession generated-output verification failed; acquirable job-site tag does not reference "
                + expected);
    }

    private static void verifyTradeSetTags(Workspace workspace, ModElement modElement) throws IOException {
        for (int level = 1; level <= 5; level++) {
            TagElement tagElement = TagElement.fromString("VILLAGER_TRADES:" + workspace.getWorkspaceSettings().getModID()
                    + ":" + modElement.getRegistryName() + "/level_" + level);
            File tagFile = TagsUtils.getTagFileFor(workspace, tagElement);
            if (tagFile == null || !tagFile.isFile())
                throw new IllegalStateException("Basic villager-profession generated-output verification failed; missing empty trade-set tag for level "
                        + level);
            JsonObject json = JsonParser.parseString(Files.readString(tagFile.toPath())).getAsJsonObject();
            if (!json.has("replace") || json.get("replace").getAsBoolean() || !json.has("values")
                    || !json.get("values").isJsonArray())
                throw new IllegalStateException("Basic villager-profession generated-output verification failed; malformed trade-set tag for level "
                        + level);
            if (!json.getAsJsonArray("values").isEmpty())
                throw new IllegalStateException("Basic villager-profession generated-output verification failed; newly created profession unexpectedly inherited trade-set entries for level "
                        + level);
        }
    }

    private static @Nullable File findProfessionInitFile(Workspace workspace) throws IOException {
        File sourceRoot = new File(workspace.getFolderManager().getWorkspaceFolder(), "src/main/java");
        if (!sourceRoot.isDirectory())
            return null;
        String expectedName = workspace.getWorkspaceSettings().getJavaModName() + "VillagerProfessions.java";
        try (var stream = Files.walk(sourceRoot.toPath())) {
            return stream.filter(path -> path.getFileName() != null && expectedName.equals(path.getFileName().toString()))
                    .findFirst().map(java.nio.file.Path::toFile).orElse(null);
        }
    }


    private record ManagedTagFileSnapshot(List<ManagedFile> files) {
        static ManagedTagFileSnapshot capture(Workspace workspace, ModElement modElement) throws IOException {
            List<TagElement> tags = new ArrayList<>();
            tags.add(TagElement.fromString("POINTS_OF_INTEREST:minecraft:acquirable_job_site"));
            for (int level = 1; level <= 5; level++)
                tags.add(TagElement.fromString("VILLAGER_TRADES:" + workspace.getWorkspaceSettings().getModID() + ":"
                        + modElement.getRegistryName() + "/level_" + level));
            List<ManagedFile> files = new ArrayList<>();
            for (TagElement tag : tags) {
                File file = TagsUtils.getTagFileFor(workspace, tag);
                if (file != null)
                    files.add(ManagedFile.capture(file));
            }
            return new ManagedTagFileSnapshot(files);
        }

        void restore() throws IOException {
            for (ManagedFile file : files)
                file.restore();
        }
    }

    private record ManagedFile(File file, boolean existed, byte[] contents) {
        static ManagedFile capture(File file) throws IOException {
            return new ManagedFile(file, file.isFile(), file.isFile() ? Files.readAllBytes(file.toPath()) : new byte[0]);
        }

        void restore() throws IOException {
            if (!existed) {
                Files.deleteIfExists(file.toPath());
                return;
            }
            if (file.getParentFile() != null)
                file.getParentFile().mkdirs();
            Files.write(file.toPath(), contents);
        }
    }

    private record WorkspaceMutationSnapshot(BridgeTagSnapshot tagSnapshot,
            List<String> localizationKeys, Map<String, Map<String, String>> localizationValuesByLanguage) {
        static WorkspaceMutationSnapshot capture(MCreator mcreator, ModElement modElement, VillagerProfession profession) {
            Workspace workspace = mcreator.getWorkspace();
            BridgeTagSnapshot tagSnapshot = BridgeTagSnapshot.captureForVillagerProfession(workspace,
                    modElement.getRegistryName());
            List<String> localizationKeys = List.copyOf(mcreator.getGenerator().getElementLocalizationKeys(profession));
            Map<String, Map<String, String>> localizations = new LinkedHashMap<>();
            for (Map.Entry<String, LinkedHashMap<String, String>> language : workspace.getLanguageMap().entrySet()) {
                Map<String, String> values = new HashMap<>();
                for (String key : localizationKeys) {
                    if (language.getValue().containsKey(key))
                        values.put(key, language.getValue().get(key));
                }
                localizations.put(language.getKey(), values);
            }
            return new WorkspaceMutationSnapshot(tagSnapshot, localizationKeys, localizations);
        }

        void restore(Workspace workspace, ModElement modElement, List<BridgeElementCreation.CreatedElement> createdElements) {
            Set<String> rollbackOwners = new java.util.HashSet<>();
            rollbackOwners.add(modElement.getName());
            for (BridgeElementCreation.CreatedElement createdElement : createdElements)
                rollbackOwners.add(createdElement.modElement().getName());
            tagSnapshot.restore(workspace, rollbackOwners);
            for (Map.Entry<String, LinkedHashMap<String, String>> language : workspace.getLanguageMap().entrySet()) {
                Map<String, String> values = localizationValuesByLanguage.getOrDefault(language.getKey(), Map.of());
                for (String key : localizationKeys) {
                    if (values.containsKey(key))
                        language.getValue().put(key, values.get(key));
                    else
                        language.getValue().remove(key);
                }
            }
            workspace.markDirty();
        }
    }

    private static List<File> existingFiles(List<File> files) {
        List<File> result = new ArrayList<>();
        for (File file : files) {
            if (file.exists())
                result.add(file);
        }
        return result;
    }

    private static List<ManagedFile> snapshotExistingFiles(List<File> files) throws IOException {
        List<ManagedFile> result = new ArrayList<>();
        for (File file : files)
            result.add(ManagedFile.capture(file));
        return result;
    }

    private static List<File> newFiles(List<File> files, List<File> preexistingFiles) {
        List<File> result = new ArrayList<>();
        for (File file : files) {
            if (!preexistingFiles.contains(file))
                result.add(file);
        }
        return result;
    }

    private static void deleteRollbackArtifacts(List<File> files, Exception cause) {
        for (File file : files) {
            try {
                if (file.exists())
                    Files.delete(file.toPath());
            } catch (Exception rollbackFailure) {
                cause.addSuppressed(rollbackFailure);
            }
        }
    }

    private static int countOccurrences(String content, String token) {
        int count = 0;
        int index = 0;
        while ((index = content.indexOf(token, index)) >= 0) {
            count++;
            index += token.length();
        }
        return count;
    }

    private static String spacedName(String elementName) {
        return elementName.replaceAll("([a-z0-9])([A-Z])", "$1 $2").replace('_', ' ').trim();
    }

    private static List<String> workspaceRelativePaths(Workspace workspace, List<GeneratorFile> files) {
        List<String> result = new ArrayList<>();
        for (GeneratorFile file : files)
            result.add(displayWorkspacePath(workspace, file.getFile()));
        return result;
    }

    private static List<String> workspaceRelativeFilePaths(Workspace workspace, List<File> files) {
        List<String> result = new ArrayList<>();
        for (File file : files)
            result.add(displayWorkspacePath(workspace, file));
        return result;
    }

    private static String displayWorkspacePath(Workspace workspace, File file) {
        try {
            return workspace.getFolderManager().getWorkspaceFolder().toPath().relativize(file.toPath()).toString();
        } catch (Exception e) {
            return file.getAbsolutePath();
        }
    }

    private static boolean generatedContentsEqual(GeneratorFile file, String actual) {
        String expected = file.contents();
        if (expected.equals(actual))
            return true;
        if (file.writer() != GeneratorFile.Writer.JSON)
            return false;
        try {
            return normalizedJson(JsonParser.parseString(expected)).equals(normalizedJson(JsonParser.parseString(actual)));
        } catch (Exception e) {
            return false;
        }
    }

    private static JsonElement normalizedJson(JsonElement element) {
        if (element == null || element.isJsonNull())
            return element;
        if (element.isJsonObject()) {
            JsonObject result = new JsonObject();
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet())
                result.add(entry.getKey(), normalizedJson(entry.getValue()));
            return result;
        }
        if (element.isJsonArray()) {
            JsonArray result = new JsonArray();
            for (JsonElement child : element.getAsJsonArray())
                result.add(normalizedJson(child));
            return result;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber())
            return new JsonPrimitive(element.getAsBigDecimal().stripTrailingZeros());
        return element;
    }
}
