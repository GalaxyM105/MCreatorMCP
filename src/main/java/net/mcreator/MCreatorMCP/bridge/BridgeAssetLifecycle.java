package net.mcreator.MCreatorMCP.bridge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.mcreator.element.GeneratableElement;
import net.mcreator.generator.GeneratorTokens;
import net.mcreator.generator.template.TemplateGeneratorException;
import net.mcreator.generator.usercode.UserCodeProcessor;
import net.mcreator.java.CodeCleanup;
import net.mcreator.java.JavaConventions;
import net.mcreator.io.FileIO;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.minecraft.RegistryNameFixer;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.views.editor.image.metadata.MetadataManager;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.elements.SoundElement;
import net.mcreator.workspace.references.ReferencesFinder;
import net.mcreator.workspace.resources.Animation;
import net.mcreator.workspace.resources.Model;
import net.mcreator.workspace.resources.ModelUtils;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Canonical safe lifecycle operations for workspace texture, model, and animation resources.
 */
final class BridgeAssetLifecycle {

    private static final long MAX_SNAPSHOT_FILE_BYTES = 32L * 1024 * 1024;
    private static final long MAX_SNAPSHOT_TOTAL_BYTES = 64L * 1024 * 1024;
    private static final long MAX_TEXT_SCAN_BYTES = 2L * 1024 * 1024;
    private static final int MAX_REFERENCES_IN_OUTPUT = 50;
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Set<String> SCANNED_SOURCE_EXTENSIONS = Set.of(
            "java", "json", "mcmeta", "mcfunction", "xml", "cfg", "txt");

    private BridgeAssetLifecycle() {
    }

    static Map<String, Object> deleteTexture(MCreator mcreator, DeleteTextureTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = requireWorkspace(mcreator);
        TextureType textureType = parseTextureType(input.textureType);
        if (!textureType.isSupported(workspace) || workspace.getFolderManager().getTexturesFolder(textureType) == null)
            throw new IllegalArgumentException("textureType " + textureType.getID()
                    + " is not supported by the active generator");
        String textureName = normalizeTextureName(input.textureName);

        List<File> primaryFiles = new ArrayList<>();
        String armorScope = null;
        File exactFile = workspace.getFolderManager().getTextureFile(textureName, textureType);
        if (textureType == TextureType.ARMOR && !exactFile.isFile()) {
            File[] armorLayers = workspace.getFolderManager().getArmorTextureFilesForName(textureName);
            boolean layerOne = armorLayers[0].isFile();
            boolean layerTwo = armorLayers[1].isFile();
            if (layerOne && layerTwo) {
                primaryFiles.add(armorLayers[0]);
                primaryFiles.add(armorLayers[1]);
                armorScope = "pair";
            } else if (layerOne || layerTwo) {
                throw new IllegalArgumentException("Armor texture " + textureName
                        + " is incomplete; use the exact *_layer_1 or *_layer_2 resource name to delete the remaining layer");
            }
        }
        if (primaryFiles.isEmpty())
            primaryFiles.add(exactFile);

        for (File textureFile : primaryFiles) {
            requireAssetFile(workspace, textureFile, "texture");
            requireInsideDirectory(textureFile, workspace.getFolderManager().getTexturesFolder(textureType), "texture");
        }

        LinkedHashSet<File> filesToDelete = new LinkedHashSet<>(primaryFiles);
        for (File textureFile : primaryFiles) {
            File mcmetaFile = new File(textureFile.getAbsolutePath() + ".mcmeta");
            if (mcmetaFile.exists()) {
                requireAssetFile(workspace, mcmetaFile, "texture animation metadata");
                filesToDelete.add(mcmetaFile);
            }
            File metadataFile = MetadataManager.getMetadataFile(workspace, textureFile);
            if (metadataFile.isFile()) {
                requireWritableRegularFile(metadataFile, "texture editor metadata");
                filesToDelete.add(metadataFile);
            }
        }

        List<FileSnapshot> snapshots = snapshotFiles(filesToDelete);
        ReferenceReport references = scanTextureReferences(mcreator, primaryFiles, textureType, textureName);
        rejectIfReferenced("Texture " + textureName, references, input.force);
        deleteSnapshotsAndVerify(snapshots);

        finishAssetDeletion(mcreator, "texture", textureName);
        Map<String, Object> result = baseResult("texture", textureName, snapshots, references, input.force);
        result.put("textureType", textureType.getID());
        if (armorScope != null)
            result.put("armorLayerScope", armorScope);
        return result;
    }

    static Map<String, Object> deleteModel(MCreator mcreator, DeleteModelTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = requireWorkspace(mcreator);
        Model.Type requestedType = parseModelType(input.modelType);
        Model model = resolveModel(workspace, input.modelName, requestedType);
        File modelsRoot = workspace.getFolderManager().getModelsDir();
        LinkedHashSet<File> filesToDelete = new LinkedHashSet<>();
        for (File file : model.getFiles()) {
            requireAssetFile(workspace, file, "model resource");
            requireInsideDirectory(file, modelsRoot, "model resource");
            filesToDelete.add(file);
        }
        boolean generatedJsonOutputRemoved = addGeneratedModelCopies(mcreator, workspace, model, filesToDelete,
                Boolean.TRUE.equals(input.force));

        List<FileSnapshot> snapshots = snapshotFiles(filesToDelete);
        ReferenceReport references = scanModelReferences(mcreator, model);
        rejectIfReferenced("Model " + model.getReadableName(), references, input.force);
        deleteSnapshotsAndVerify(snapshots);
        for (File file : filesToDelete)
            workspace.getModelManager().invalidateCache(file);

        finishAssetDeletion(mcreator, "model", model.getReadableName());
        Map<String, Object> result = baseResult("model", model.getReadableName(), snapshots, references, input.force);
        result.put("modelType", model.getType().name().toLowerCase(Locale.ROOT));
        result.put("generatedJsonOutputRemoved", generatedJsonOutputRemoved);
        return result;
    }

    private static boolean addGeneratedModelCopies(MCreator mcreator, Workspace workspace, Model model,
            LinkedHashSet<File> filesToDelete, boolean force) throws Exception {
        boolean generatedJsonOutputRemoved = false;
        for (GeneratedModelCopy generatedCopy : generatedModelCopies(mcreator, model)) {
            File copiedModelFile = generatedCopy.file();
            if (!copiedModelFile.exists())
                continue;
            requireWritableRegularFile(copiedModelFile, "generated model output");
            requireInsideDirectory(copiedModelFile, workspace.getWorkspaceFolder(), "generated model output");
            if (model.getType() == Model.Type.JSON) {
                byte[] expectedJson = "JSON".equals(generatedCopy.taskType()) ? Files.readAllBytes(model.getFile().toPath())
                        : ModelUtils.removeInlineTexturesSectionFromJSONModel(FileIO.readFileToString(model.getFile()))
                                .getBytes(StandardCharsets.UTF_8);
                byte[] actualJson = Files.readAllBytes(copiedModelFile.toPath());
                if (!Arrays.equals(actualJson, expectedJson) && !force)
                    throw new IllegalArgumentException("Generated JSON model output " + copiedModelFile.getAbsolutePath()
                            + " differs from the workspace model; inspect or regenerate it, or pass force=true to delete it with the model");
                generatedJsonOutputRemoved = true;
            } else if ((model.getType() == Model.Type.OBJ || model.getType() == Model.Type.JAVA
                    || model.getType() == Model.Type.BEDROCK)
                    && !generatedModelCopyMatches(mcreator, workspace, model, generatedCopy) && !force) {
                throw new IllegalArgumentException("Generated " + model.getType().name().toLowerCase(Locale.ROOT)
                        + " model output " + copiedModelFile.getAbsolutePath()
                        + " differs from the workspace model; inspect or regenerate it, or pass force=true to delete it with the model");
            }
            filesToDelete.add(copiedModelFile);
        }
        return generatedJsonOutputRemoved;
    }

    static Map<String, Object> deleteAnimation(MCreator mcreator, DeleteAnimationTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = requireWorkspace(mcreator);
        Animation animation = resolveAnimation(workspace, input.animationName);
        File animationFile = animation.getFile();
        requireAssetFile(workspace, animationFile, "animation");
        requireInsideDirectory(animationFile, workspace.getFolderManager().getModelAnimationsDir(), "animation");

        List<FileSnapshot> snapshots = snapshotFiles(new LinkedHashSet<>(List.of(animationFile)));
        ReferenceReport references = scanAnimationReferences(mcreator, animation);
        rejectIfReferenced("Animation " + animation.getName(), references, input.force);
        deleteSnapshotsAndVerify(snapshots);

        finishAssetDeletion(mcreator, "animation", animation.getName());
        return baseResult("animation", animation.getName(), snapshots, references, input.force);
    }

    static Map<String, Object> deleteSoundEvent(MCreator mcreator, DeleteSoundEventTool.Args input) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = requireWorkspace(mcreator);
        File soundsDir = workspace.getFolderManager().getSoundsDir();
        if (!mcreator.getGeneratorStats().hasBaseCoverage("sounds") || soundsDir == null)
            throw new IllegalArgumentException("The active generator does not support custom sounds");
        SoundElement sound = resolveSoundElement(workspace, input.soundName);

        LinkedHashSet<String> soundFiles = new LinkedHashSet<>();
        for (String file : sound.getFiles()) {
            if (file == null || file.isBlank())
                throw new IllegalArgumentException("Sound event " + sound.getName() + " contains an empty sound file entry");
            soundFiles.add(file);
        }

        Set<String> sharedFiles = new HashSet<>();
        Map<String, List<String>> sharedFileUsers = new LinkedHashMap<>();
        for (SoundElement other : workspace.getSoundElements()) {
            if (other.getName().equals(sound.getName()))
                continue;
            for (String file : soundFiles) {
                if (other.getFiles().contains(file)) {
                    sharedFiles.add(file);
                    sharedFileUsers.computeIfAbsent(file + ".ogg", key -> new ArrayList<>()).add(other.getName());
                }
            }
        }

        LinkedHashSet<File> filesToDelete = new LinkedHashSet<>();
        List<String> missingFiles = new ArrayList<>();
        List<String> preservedSharedFiles = new ArrayList<>();
        List<String> exclusiveFileNames = new ArrayList<>();
        for (String fileName : soundFiles) {
            File soundFile = new File(soundsDir, fileName + ".ogg");
            requireInsideDirectory(soundFile, soundsDir, "sound file");
            if (sharedFiles.contains(fileName)) {
                if (!soundFile.exists())
                    missingFiles.add(fileName + ".ogg");
                else
                    preservedSharedFiles.add(fileName + ".ogg");
                continue;
            }
            exclusiveFileNames.add(fileName);
            if (!soundFile.exists()) {
                missingFiles.add(fileName + ".ogg");
                continue;
            }
            requireAssetFile(workspace, soundFile, "sound file");
            filesToDelete.add(soundFile);
        }

        List<FileSnapshot> snapshots = snapshotFiles(filesToDelete);
        ReferenceReport references = scanSoundReferences(mcreator, sound);
        rejectIfReferenced("Sound event " + sound.getName(), references, input.force);
        SoundManifestUpdate manifestUpdate = removeCanonicalSoundManifestEntry(workspace, sound);
        try {
            deleteSnapshotsAndVerify(snapshots);
        } catch (RuntimeException e) {
            restoreSoundManifestEntry(manifestUpdate, e);
            throw e;
        }

        try {
            // Workspace removal is keyed by sound name, so passing only exclusive files prevents
            // canonical removal from deleting bytes still used by another sound event.
            workspace.removeSoundElement(new SoundElement(sound.getName(), exclusiveFileNames,
                    sound.getCategory(), sound.getSubtitle()));
        } catch (RuntimeException e) {
            int restored = restoreSnapshots(snapshots, e);
            restoreSoundManifestEntry(manifestUpdate, e);
            throw new IllegalStateException("Failed to remove sound metadata after deleting sound files; restored "
                    + restored + " file(s): " + e.getMessage(), e);
        }

        finishAssetDeletion(mcreator, "sound", sound.getName());
        Map<String, Object> result = baseResult("sound", sound.getName(), snapshots, references, input.force);
        result.put("soundName", sound.getName());
        result.put("category", sound.getCategory());
        result.put("missingFiles", missingFiles);
        result.put("preservedSharedFiles", preservedSharedFiles);
        result.put("sharedFileUsers", sharedFileUsers);
        result.put("generatedSoundsJsonEntryRemoved", manifestUpdate.removed());
        result.put("localizationPreserved", true);
        return result;
    }

    private static Workspace requireWorkspace(MCreator mcreator) {
        Workspace workspace = mcreator.getWorkspace();
        if (workspace == null)
            throw new IllegalStateException("No workspace is currently open");
        return workspace;
    }

    static TextureType parseTextureType(@Nullable String rawType) {
        if (rawType == null || rawType.isBlank())
            throw new IllegalArgumentException("textureType must not be empty");
        String normalized = rawType.trim();
        for (TextureType type : TextureType.values()) {
            if (type.name().equalsIgnoreCase(normalized) || type.getID().equalsIgnoreCase(normalized))
                return type;
        }
        throw new IllegalArgumentException("textureType must be block, item, entity, effect, particle, screen, armor, or other");
    }

    static String normalizeTextureName(@Nullable String rawName) {
        if (rawName == null || rawName.isBlank())
            throw new IllegalArgumentException("textureName must not be empty");
        String name = rawName.trim();
        if (name.endsWith(".png"))
            name = name.substring(0, name.length() - 4);
        if (name.isEmpty() || name.length() > 128 || !name.matches("[a-z0-9][a-z0-9_.-]*"))
            throw new IllegalArgumentException("textureName must be a lowercase flat texture resource name without '/'");
        return name;
    }

    static Model.Type parseModelType(@Nullable String rawType) {
        if (rawType == null || rawType.isBlank())
            return null;
        return switch (rawType.trim().toLowerCase(Locale.ROOT)) {
            case "json" -> Model.Type.JSON;
            case "obj" -> Model.Type.OBJ;
            case "java" -> Model.Type.JAVA;
            case "bedrock" -> Model.Type.BEDROCK;
            case "mcreator" -> Model.Type.MCREATOR;
            default -> throw new IllegalArgumentException("modelType must be json, obj, java, bedrock, or mcreator");
        };
    }

    static Model resolveModel(Workspace workspace, @Nullable String rawName, @Nullable Model.Type requestedType) {
        if (rawName == null || rawName.isBlank())
            throw new IllegalArgumentException("modelName must not be empty");
        String fileName = rawName.trim();
        if (fileName.contains("/") || fileName.contains("\\"))
            throw new IllegalArgumentException("modelName must be a flat model resource name without path separators");
        String lookup = stripModelExtension(fileName);
        boolean exactFileName = !lookup.equals(fileName);
        List<Model> matches = new ArrayList<>();
        for (Model model : Model.getModels(workspace)) {
            if (requestedType != null && model.getType() != requestedType)
                continue;
            if ((exactFileName && model.getFile().getName().equals(fileName))
                    || (!exactFileName && model.getReadableName().equals(lookup)))
                matches.add(model);
        }
        if (matches.isEmpty()) {
            throw new IllegalArgumentException("Model not found" + (requestedType == null ? "" : " for type "
                    + requestedType.name().toLowerCase(Locale.ROOT)) + ": " + fileName);
        }
        if (matches.size() > 1) {
            List<String> types = matches.stream().map(model -> model.getType().name().toLowerCase(Locale.ROOT)).distinct().sorted().toList();
            throw new IllegalArgumentException("Model name is ambiguous across types " + types + "; pass modelType explicitly");
        }
        return matches.get(0);
    }

    private static String stripModelExtension(String fileName) {
        for (String suffix : List.of(".geo.json", ".json", ".obj", ".java", ".mcm")) {
            if (fileName.endsWith(suffix))
                return fileName.substring(0, fileName.length() - suffix.length());
        }
        return fileName;
    }

    private static Animation resolveAnimation(Workspace workspace, @Nullable String rawName) {
        if (rawName == null || rawName.isBlank())
            throw new IllegalArgumentException("animationName must not be empty");
        String name = rawName.trim();
        if (name.endsWith(".java"))
            name = name.substring(0, name.length() - 5);
        if (!JavaConventions.isValidJavaIdentifier(name))
            throw new IllegalArgumentException("animationName must be a valid Java animation class name without path separators");
        for (Animation animation : Animation.getAnimations(workspace)) {
            if (animation.getName().equals(name))
                return animation;
        }
        throw new IllegalArgumentException("Animation not found: " + name);
    }

    private static SoundElement resolveSoundElement(Workspace workspace, @Nullable String rawName) {
        if (rawName == null || rawName.isBlank())
            throw new IllegalArgumentException("soundName must not be empty");
        String name = rawName.trim();
        BridgeAssetCreation.validateSoundResourceName(name);
        for (SoundElement sound : workspace.getSoundElements()) {
            if (sound.getName().equals(name))
                return sound;
        }
        throw new IllegalArgumentException("Sound event not found: " + name);
    }

    private static ReferenceReport scanTextureReferences(MCreator mcreator, List<File> files, TextureType type,
            String textureName) throws IOException {
        Workspace workspace = mcreator.getWorkspace();
        Set<ModElement> canonical = ReferencesFinder.searchTextureUsages(workspace, files, type);
        List<Reference> canonicalReferences = canonicalElementReferences(canonical);
        List<Reference> conservative = new ArrayList<>();
        String modid = workspace.getWorkspaceSettings().getModID();
        Set<String> values = new LinkedHashSet<>();
        values.add(textureName);
        values.add(textureName + ".png");
        values.add(modid + ":" + textureName);
        values.add(modid + ":" + textureName + ".png");
        if (type == TextureType.ARMOR) {
            String armorBase = armorBaseName(textureName);
            if (!armorBase.equals(textureName)) {
                values.add(armorBase);
                values.add(modid + ":" + armorBase);
            }
            for (String layerName : List.of(armorBase + "_layer_1", armorBase + "_layer_2")) {
                values.add(layerName);
                values.add(layerName + ".png");
                values.add(modid + ":" + layerName);
                values.add(modid + ":" + layerName + ".png");
            }
        }
        Predicate<String> matcher = values::contains;
        conservative.addAll(scanSerializedDefinitions(mcreator, matcher));
        conservative.addAll(scanTextureMappingFiles(workspace, matcher));
        if (type == TextureType.OTHER)
            scanWorkspaceSettingsTextureReferences(workspace, values, conservative);
        conservative.addAll(scanGeneratedSources(workspace, List.copyOf(values), "texture name in generated or locked source", List.of()));
        return new ReferenceReport(canonicalReferences, conservative);
    }

    private static void scanWorkspaceSettingsTextureReferences(Workspace workspace, Set<String> values,
            List<Reference> conservative) {
        String modPicture = workspace.getWorkspaceSettings().getModPicture();
        if (textureSettingMatches(modPicture, values)) {
            conservative.add(new Reference("workspaceSettings", "workspace settings", "modPicture=" + modPicture));
        }
        String modIcon = workspace.getWorkspaceSettings().getModIcon();
        if (textureSettingMatches(modIcon, values)) {
            conservative.add(new Reference("workspaceSettings", "workspace settings", "modIcon=" + modIcon));
        }
    }

    private static boolean textureSettingMatches(@Nullable String setting, Set<String> values) {
        if (setting == null || setting.isBlank())
            return false;
        String normalized = setting.trim();
        if (values.contains(normalized))
            return true;
        if (normalized.endsWith(".png"))
            normalized = normalized.substring(0, normalized.length() - 4);
        return values.contains(normalized) || values.contains(normalized + ".png");
    }

    private static ReferenceReport scanModelReferences(MCreator mcreator, Model model) throws IOException {
        Workspace workspace = mcreator.getWorkspace();
        Set<ModElement> canonical = ReferencesFinder.searchModelUsages(workspace, model);
        List<Reference> canonicalReferences = canonicalElementReferences(canonical);
        String modelName = model.getReadableName();
        String modid = workspace.getWorkspaceSettings().getModID();
        Predicate<String> matcher = value -> value.equals(modelName)
                || value.startsWith(modelName + ":")
                || value.equals(modid + ":" + modelName)
                || value.startsWith(modid + ":" + modelName + ":")
                || value.equals(modelName + ".json") || value.equals(modelName + ".obj")
                || value.equals(modelName + ".java") || value.equals(modelName + ".geo.json")
                || value.equals(modelName + ".mcm");
        List<Reference> conservative = new ArrayList<>(scanSerializedDefinitions(mcreator, matcher));
        conservative.addAll(scanModelParentFiles(workspace, model));
        conservative.addAll(scanGeneratedSources(workspace, List.of(modelName), "model name in generated or locked source",
                    generatedModelCopyPaths(mcreator, workspace, model)));
        return new ReferenceReport(canonicalReferences, conservative);
    }

    private static List<String> generatedModelCopyPaths(MCreator mcreator, Workspace workspace, Model model) {
        return generatedModelCopyFiles(mcreator, model).stream()
                .map(file -> workspaceRelative(workspace, file).replace('\\', '/')).toList();
    }

    private static List<File> generatedModelCopyFiles(MCreator mcreator, Model model) {
        return generatedModelCopies(mcreator, model).stream().map(GeneratedModelCopy::file).toList();
    }

    private static List<GeneratedModelCopy> generatedModelCopies(MCreator mcreator, Model model) {
        List<GeneratedModelCopy> copies = new ArrayList<>();
        collectGeneratedModelCopyFiles(mcreator, model, mcreator.getGeneratorConfiguration().getResourceSetupTasks(), copies);
        collectGeneratedModelCopyFiles(mcreator, model, mcreator.getGeneratorConfiguration().getSourceSetupTasks(), copies);
        return copies;
    }

    private static void collectGeneratedModelCopyFiles(MCreator mcreator, Model model, @Nullable List<?> tasks,
            List<GeneratedModelCopy> copies) {
        if (tasks == null)
            return;
        for (Object taskObject : tasks) {
            if (!(taskObject instanceof Map<?, ?> task) || !"copy_models".equals(task.get("task"))
                    || !copyModelTaskApplies(String.valueOf(task.get("type")), model.getType()))
                continue;
            Object target = task.get("to");
            if (target == null)
                continue;
            String taskType = String.valueOf(task.get("type"));
            String targetPath = GeneratorTokens.replaceTokens(mcreator.getWorkspace(), mcreator.getGeneratorConfiguration(),
                    mcreator.getWorkspaceSettings(), target.toString());
            File targetFolder = new File(targetPath);
            if (model.getType() == Model.Type.OBJ) {
                File[] modelFiles = model.getFiles();
                for (int i = 0; i < Math.min(2, modelFiles.length); i++) {
                    addNormalizedCopy(copies, new GeneratedModelCopy(new File(targetFolder, modelFiles[i].getName()),
                            taskType, modelFiles[i], nullableString(task.get("prefix")), null));
                }
            } else if (model.getType() == Model.Type.JAVA) {
                addNormalizedCopy(copies, new GeneratedModelCopy(new File(targetFolder, model.getReadableName() + ".java"),
                        taskType, model.getFile(), null, nullableString(task.get("template"))));
            } else {
                addNormalizedCopy(copies, new GeneratedModelCopy(new File(targetFolder, model.getFile().getName()),
                        taskType, model.getFile(), null, null));
            }
        }
    }

    private static @Nullable String nullableString(@Nullable Object value) {
        return value == null ? null : value.toString();
    }

    private static boolean copyModelTaskApplies(String taskType, Model.Type modelType) {
        return switch (modelType) {
            case JSON -> taskType.equals("JSON") || taskType.equals("JSON_noinlinetextures");
            case OBJ -> taskType.equals("OBJ") || taskType.equals("OBJ_inlinetextures")
                    || taskType.equals("OBJ_referencetextures");
            case JAVA -> taskType.equals("JAVA_viatemplate");
            case BEDROCK -> taskType.equals("BEDROCK");
            default -> false;
        };
    }

    private static void addNormalizedCopy(List<GeneratedModelCopy> copies, GeneratedModelCopy copy) {
        File normalized = copy.file().toPath().toAbsolutePath().normalize().toFile();
        GeneratedModelCopy normalizedCopy = new GeneratedModelCopy(normalized, copy.taskType(), copy.sourceFile(),
                copy.prefix(), copy.template());
        if (copies.stream().noneMatch(existing -> existing.file().equals(normalized)))
            copies.add(normalizedCopy);
    }

    private record GeneratedModelCopy(File file, String taskType, File sourceFile, @Nullable String prefix,
            @Nullable String template) {
    }

    private static boolean generatedModelCopyMatches(MCreator mcreator, Workspace workspace, Model model,
            GeneratedModelCopy generatedCopy) throws IOException {
        return switch (model.getType()) {
            case OBJ -> generatedObjCopyMatches(workspace, model, generatedCopy);
            case JAVA -> generatedJavaCopyMatches(mcreator, workspace, model, generatedCopy);
            case BEDROCK -> Files.mismatch(generatedCopy.sourceFile().toPath(), generatedCopy.file().toPath()) == -1;
            default -> false;
        };
    }

    private static boolean generatedObjCopyMatches(Workspace workspace, Model model, GeneratedModelCopy generatedCopy) {
        try {
            if ("OBJ".equals(generatedCopy.taskType()))
                return Files.mismatch(generatedCopy.sourceFile().toPath(), generatedCopy.file().toPath()) == -1;
            Path expectedCopy = Files.createTempFile("mcpext-obj-copy-", "-" + generatedCopy.file().getName());
            try {
                if ("OBJ_inlinetextures".equals(generatedCopy.taskType())) {
                    if (generatedCopy.prefix() == null)
                        return false;
                    String prefix = GeneratorTokens.replaceTokens(workspace, generatedCopy.prefix());
                    ModelUtils.copyOBJorMTLApplyTextureMapping(workspace, generatedCopy.sourceFile(),
                            expectedCopy.toFile(), model, prefix);
                } else if ("OBJ_referencetextures".equals(generatedCopy.taskType())) {
                    ModelUtils.copyOBJorMTLApplyTextureReferences(generatedCopy.sourceFile(), expectedCopy.toFile());
                } else {
                    return false;
                }
                return Files.mismatch(expectedCopy, generatedCopy.file().toPath()) == -1;
            } finally {
                Files.deleteIfExists(expectedCopy);
            }
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean generatedJavaCopyMatches(MCreator mcreator, Workspace workspace, Model model,
            GeneratedModelCopy generatedCopy) {
        if (!"JAVA_viatemplate".equals(generatedCopy.taskType()) || generatedCopy.template() == null)
            return false;
        try {
            String modelText = FileIO.readFileToString(generatedCopy.sourceFile());
            String generatedText = modelText;
            String template = GeneratorTokens.replaceTokens(workspace, generatedCopy.template());
            try {
                generatedText = mcreator.getGenerator().getTemplateGeneratorFromName("templates").generateFromTemplate(
                        template, new HashMap<>(Map.of(
                                "modelname", model.getReadableName(),
                                "model", modelText,
                                "modelregistryname", RegistryNameFixer.fromCamelCase(model.getReadableName()))));
            } catch (TemplateGeneratorException ignored) {
                // GeneratorFileTasks falls back to the raw model source when template generation fails.
            }
            Path expectedCopy = Files.createTempFile("mcpext-java-model-", ".java");
            try {
                CodeCleanup codeCleanup = new CodeCleanup();
                codeCleanup.reformatTheCodeAndOrganiseImports(workspace, generatedText, false);
                String formattedText = codeCleanup.reformatTheCodeAndOrganiseImports(workspace, generatedText, true);
                Files.writeString(expectedCopy, formattedText, StandardCharsets.UTF_8);
                return Files.mismatch(expectedCopy, generatedCopy.file().toPath()) == -1;
            } finally {
                Files.deleteIfExists(expectedCopy);
            }
        } catch (Exception e) {
            return false;
        }
    }

    private static List<Reference> scanModelParentFiles(Workspace workspace, Model model) throws IOException {
        List<Reference> references = new ArrayList<>();
        if (model.getType() != Model.Type.JSON)
            return references;
        File modelsDir = workspace.getFolderManager().getModelsDir();
        if (!modelsDir.isDirectory())
            return references;
        File[] modelFiles = modelsDir.listFiles(file -> file.isFile() && file.getName().endsWith(".json"));
        if (modelFiles == null)
            return references;
        String modelName = model.getReadableName();
        String modid = workspace.getWorkspaceSettings().getModID();
        File ownFile = model.getFile().getCanonicalFile();
        for (File modelFile : modelFiles) {
            if (modelFile.getCanonicalFile().equals(ownFile) || modelFile.length() > MAX_TEXT_SCAN_BYTES)
                continue;
            try {
                JsonNode parent = MAPPER.readTree(modelFile).get("parent");
                if (parent != null && parent.isTextual() && modelParentMatches(parent.asText(), modelName, modid)) {
                    references.add(new Reference("workspaceFile", workspaceRelative(workspace, modelFile),
                            "model parent value parent=" + parent.asText()));
                }
            } catch (Exception ignored) {
                // Malformed model files are workspace validation issues, not deletion blockers by themselves.
            }
        }
        return references;
    }

    private static boolean modelParentMatches(String parent, String modelName, String modid) {
        return parent.equals(modelName)
                || parent.equals(modid + ":" + modelName)
                || parent.equals("custom/" + modelName)
                || parent.equals(modid + ":custom/" + modelName);
    }

    private static ReferenceReport scanAnimationReferences(MCreator mcreator, Animation animation) throws IOException {
        Workspace workspace = mcreator.getWorkspace();
        Set<ModElement> canonical = ReferencesFinder.searchAnimationUsages(workspace, List.of(animation));
        List<Reference> canonicalReferences = canonicalElementReferences(canonical);
        String animationName = animation.getName();
        Predicate<String> matcher = value -> value.equals(animationName) || value.startsWith(animationName + ".");
        List<Reference> conservative = new ArrayList<>(scanSerializedDefinitions(mcreator, matcher));
        conservative.addAll(scanGeneratedSources(workspace, List.of(animationName), "animation class in generated or locked source",
                    generatedAnimationCopyPaths(mcreator, workspace, animation)));
        return new ReferenceReport(canonicalReferences, conservative);
    }

    private static ReferenceReport scanSoundReferences(MCreator mcreator, SoundElement sound) throws IOException {
        Workspace workspace = mcreator.getWorkspace();
        String soundName = sound.getName();
        String javaName = sound.getJavaName();
        String customName = "CUSTOM:" + soundName;
        String namespacedName = workspace.getWorkspaceSettings().getModID() + ":" + soundName;

        // ReferencesFinder intentionally performs broad legacy matching by stripping CUSTOM:.
        // That is ambiguous when a custom sound uses the same resource path as a vanilla sound
        // (for example entity.arrow.shoot), so retain only candidates with an exact custom or
        // mod-namespaced serialized reference.
        Set<String> exactCustomElements = exactCustomSoundElementNames(mcreator, sound, customName, namespacedName);
        Set<ModElement> canonical = ReferencesFinder.searchSoundUsages(workspace, List.of(sound)).stream()
                .filter(element -> exactCustomElements.contains(element.getName()))
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        List<Reference> canonicalReferences = canonicalElementReferences(canonical);

        Predicate<String> matcher = value -> value.equals(customName) || value.equals(namespacedName) || value.equals(javaName);
        List<Reference> conservative = new ArrayList<>(scanSerializedDefinitions(mcreator, matcher));
        List<String> generatedNeedles = new ArrayList<>(List.of(javaName, customName, namespacedName));
        if (!isVanillaSoundName(soundName))
            generatedNeedles.add(soundName);
        conservative.addAll(scanGeneratedSources(workspace, generatedNeedles,
                "sound event in generated or locked source", generatedSoundOutputPaths(workspace),
                splitNamespaceSoundReferenceMatcher(workspace.getWorkspaceSettings().getModID(), workspace.getWorkspaceSettings().getJavaModName(), workspace.getWorkspaceSettings().getModElementsPackage(), soundName)));
        conservative.addAll(scanSoundEventAliases(workspace, sound));
        return new ReferenceReport(canonicalReferences, conservative);
    }

    static Predicate<String> splitNamespaceSoundReferenceMatcher(String modid, String javaModName, String modElementsPackage, String soundName) {
        // Vanilla-collision resource paths cannot be scanned as bare strings without
        // false-positive vanilla references. Detect the distinct custom form where the
        // mod namespace and path are separate arguments in one resource-location call.
        String quotedNamespace = "\"" + modid + "\"";
        String quotedSoundName = "\"" + soundName + "\"";
        Set<String> qualifiedModids = Set.of(javaModName + ".MODID", modElementsPackage + "." + javaModName + ".MODID");
        Pattern callPattern = Pattern.compile("\\bfromNamespaceAndPath\\s*\\(");
        return content -> {
            Matcher matcher = callPattern.matcher(content);
            while (matcher.find()) {
                List<String> arguments = readJavaArguments(content, matcher.end());
                if (arguments.size() < 2)
                    continue;
                String namespace = stripOuterParentheses(normalizeJavaExpression(arguments.get(0)));
                String path = stripOuterParentheses(normalizeJavaExpression(arguments.get(1)));
                if (referencesWorkspaceModNamespace(namespace, quotedNamespace, qualifiedModids) && path.contains(quotedSoundName))
                    return true;
            }
            return false;
        };
    }

    private static boolean referencesWorkspaceModNamespace(String expression, String quotedNamespace, Set<String> qualifiedModids) {
        if (expression.contains(quotedNamespace) || containsJavaTokenSequence(expression, "MODID"))
            return true;
        for (String qualifiedModid : qualifiedModids) {
            if (containsJavaTokenSequence(expression, qualifiedModid))
                return true;
        }
        return false;
    }

    private static boolean containsJavaTokenSequence(String expression, String token) {
        int index = expression.indexOf(token);
        while (index >= 0) {
            int before = index - 1;
            int after = index + token.length();
            boolean startBoundary = before < 0 || (expression.charAt(before) != '.'
                    && !Character.isJavaIdentifierPart(expression.charAt(before)));
            boolean endBoundary = after >= expression.length() || (expression.charAt(after) != '.'
                    && !Character.isJavaIdentifierPart(expression.charAt(after)));
            if (startBoundary && endBoundary)
                return true;
            index = expression.indexOf(token, index + 1);
        }
        return false;
    }

    private static List<String> readJavaArguments(String content, int start) {
        List<String> arguments = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int depth = 0;
        boolean inString = false;
        boolean inChar = false;
        boolean escaped = false;
        boolean inLineComment = false;
        boolean inBlockComment = false;
        for (int index = start; index < content.length(); index++) {
            char currentChar = content.charAt(index);
            char nextChar = index + 1 < content.length() ? content.charAt(index + 1) : '\0';
            if (inLineComment) {
                current.append(currentChar);
                if (currentChar == '\n' || currentChar == '\r')
                    inLineComment = false;
                continue;
            }
            if (inBlockComment) {
                current.append(currentChar);
                if (currentChar == '*' && nextChar == '/') {
                    current.append(nextChar);
                    index++;
                    inBlockComment = false;
                }
                continue;
            }
            if (inString || inChar) {
                current.append(currentChar);
                if (escaped) {
                    escaped = false;
                } else if (currentChar == '\\') {
                    escaped = true;
                } else if ((inString && currentChar == '"') || (inChar && currentChar == '\'')) {
                    inString = false;
                    inChar = false;
                }
                continue;
            }
            if (currentChar == '/' && nextChar == '/') {
                current.append(currentChar).append(nextChar);
                index++;
                inLineComment = true;
                continue;
            }
            if (currentChar == '/' && nextChar == '*') {
                current.append(currentChar).append(nextChar);
                index++;
                inBlockComment = true;
                continue;
            }
            if (currentChar == '"') {
                inString = true;
                current.append(currentChar);
                continue;
            }
            if (currentChar == '\'') {
                inChar = true;
                current.append(currentChar);
                continue;
            }
            if (currentChar == ',' && depth == 0) {
                arguments.add(current.toString());
                current.setLength(0);
                continue;
            }
            if (currentChar == '(' || currentChar == '[' || currentChar == '{') {
                depth++;
                current.append(currentChar);
                continue;
            }
            if (currentChar == ')' || currentChar == ']' || currentChar == '}') {
                if (depth == 0 && currentChar == ')') {
                    arguments.add(current.toString());
                    return arguments;
                }
                depth = Math.max(0, depth - 1);
                current.append(currentChar);
                continue;
            }
            current.append(currentChar);
        }
        return arguments;
    }

    private static String stripOuterParentheses(String value) {
        while (value.length() > 1 && value.charAt(0) == '(' && value.charAt(value.length() - 1) == ')') {
            int depth = 0;
            boolean wrapsWholeExpression = true;
            for (int index = 0; index < value.length(); index++) {
                char currentChar = value.charAt(index);
                if (currentChar == '(')
                    depth++;
                else if (currentChar == ')')
                    depth--;
                if (depth == 0 && index < value.length() - 1) {
                    wrapsWholeExpression = false;
                    break;
                }
                if (depth < 0) {
                    wrapsWholeExpression = false;
                    break;
                }
            }
            if (!wrapsWholeExpression || depth != 0)
                break;
            value = value.substring(1, value.length() - 1);
        }
        return value;
    }

    private static String normalizeJavaExpression(String expression) {
        StringBuilder normalized = new StringBuilder();
        boolean inString = false;
        boolean inChar = false;
        boolean escaped = false;
        boolean inLineComment = false;
        boolean inBlockComment = false;
        for (int index = 0; index < expression.length(); index++) {
            char currentChar = expression.charAt(index);
            char nextChar = index + 1 < expression.length() ? expression.charAt(index + 1) : '\0';
            if (inLineComment) {
                if (currentChar == '\n' || currentChar == '\r')
                    inLineComment = false;
                continue;
            }
            if (inBlockComment) {
                if (currentChar == '*' && nextChar == '/') {
                    index++;
                    inBlockComment = false;
                }
                continue;
            }
            if (inString || inChar) {
                normalized.append(currentChar);
                if (escaped) {
                    escaped = false;
                } else if (currentChar == '\\') {
                    escaped = true;
                } else if ((inString && currentChar == '"') || (inChar && currentChar == '\'')) {
                    inString = false;
                    inChar = false;
                }
                continue;
            }
            if (currentChar == '/' && nextChar == '/') {
                index++;
                inLineComment = true;
                continue;
            }
            if (currentChar == '/' && nextChar == '*') {
                index++;
                inBlockComment = true;
                continue;
            }
            if (currentChar == '"') {
                inString = true;
                normalized.append(currentChar);
                continue;
            }
            if (currentChar == '\'') {
                inChar = true;
                normalized.append(currentChar);
                continue;
            }
            if (!Character.isWhitespace(currentChar))
                normalized.append(currentChar);
        }
        return normalized.toString();
    }

    private static Set<String> exactCustomSoundElementNames(MCreator mcreator, SoundElement sound, String customName,
            String namespacedName) {
        Set<String> elementNames = new LinkedHashSet<>();
        Predicate<String> exactMatcher = value -> value.equals(customName) || value.equals(namespacedName);
        for (Reference reference : scanSerializedDefinitions(mcreator, exactMatcher)) {
            if ("elementDefinition".equals(reference.kind()))
                elementNames.add(reference.location());
        }

        String blocklyNeedle = ">CUSTOM:" + sound.getName() + "</field>";
        for (ModElement element : mcreator.getWorkspace().getModElements()) {
            GeneratableElement generatableElement = element.getGeneratableElement();
            if (generatableElement == null)
                continue;
            try {
                if (mcreator.getModElementManager().generatableElementToJSON(generatableElement).contains(blocklyNeedle))
                    elementNames.add(element.getName());
            } catch (Exception ignored) {
                // Stale/unparseable elements are covered by workspace validation and must not block deletion here.
            }
        }
        return elementNames;
    }

    private static boolean isVanillaSoundName(String soundName) {
        Map<String, DataListEntry> sounds = DataListLoader.loadDataMap("sounds");
        return sounds != null && sounds.containsKey(soundName);
    }

    private static List<Reference> scanSoundEventAliases(Workspace workspace, SoundElement sound) throws IOException {
        File soundsDir = workspace.getFolderManager().getSoundsDir();
        if (soundsDir == null || soundsDir.getParentFile() == null)
            return List.of();
        File soundsFile = new File(soundsDir.getParentFile(), "sounds.json");
        if (!soundsFile.isFile() || soundsFile.length() > MAX_TEXT_SCAN_BYTES)
            return List.of();

        JsonObject sounds;
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(soundsFile.toPath(), StandardCharsets.UTF_8));
            if (!parsed.isJsonObject())
                return List.of();
            sounds = parsed.getAsJsonObject();
        } catch (Exception e) {
            return List.of();
        }

        List<String> aliases = soundEventAliasNames(sounds, workspace.getWorkspaceSettings().getModID(), sound.getName());
        if (aliases.isEmpty())
            return List.of();
        return List.of(new Reference("workspaceFile", workspaceRelative(workspace, soundsFile),
                "sound-event alias entries reference deleted event: " + String.join(", ", aliases)));
    }

    static List<String> soundEventAliasNames(JsonObject sounds, String modid, String soundName) {
        Set<String> targetNames = Set.of(soundName, modid + ":" + soundName);
        List<String> aliases = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : sounds.entrySet()) {
            if (entry.getKey().equals(soundName) || !entry.getValue().isJsonObject())
                continue;
            JsonElement soundList = entry.getValue().getAsJsonObject().get("sounds");
            if (soundList == null || !soundList.isJsonArray())
                continue;
            for (JsonElement soundReference : soundList.getAsJsonArray()) {
                if (!soundReference.isJsonObject())
                    continue;
                JsonObject referenceObject = soundReference.getAsJsonObject();
                JsonElement type = referenceObject.get("type");
                JsonElement name = referenceObject.get("name");
                if (type != null && type.isJsonPrimitive() && "event".equals(type.getAsString())
                        && name != null && name.isJsonPrimitive() && targetNames.contains(name.getAsString())
                        && !aliases.contains(entry.getKey()))
                    aliases.add(entry.getKey());
            }
        }
        return aliases;
    }

    private static SoundManifestUpdate removeCanonicalSoundManifestEntry(Workspace workspace, SoundElement sound)
            throws IOException {
        File soundsDir = workspace.getFolderManager().getSoundsDir();
        if (soundsDir == null || soundsDir.getParentFile() == null)
            return SoundManifestUpdate.none();
        File soundsFile = new File(soundsDir.getParentFile(), "sounds.json");
        if (!soundsFile.isFile() || soundsFile.length() > MAX_TEXT_SCAN_BYTES)
            return SoundManifestUpdate.none();

        JsonObject sounds;
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(soundsFile.toPath(), StandardCharsets.UTF_8));
            if (!parsed.isJsonObject())
                return SoundManifestUpdate.none();
            sounds = parsed.getAsJsonObject();
        } catch (Exception e) {
            return SoundManifestUpdate.none();
        }

        JsonElement existing = sounds.get(sound.getName());
        if (existing == null || !BridgeSoundFileGuard.expectedSoundDefinition(workspace, sound).equals(existing))
            return SoundManifestUpdate.none();

        Path path = soundsFile.toPath().toAbsolutePath().normalize();
        byte[] before = Files.readAllBytes(path);
        sounds.remove(sound.getName());
        String json = new GsonBuilder().setPrettyPrinting().create().toJson(sounds) + "\n";
        Path parent = path.getParent();
        Path temp = Files.createTempFile(parent, ".sounds", ".json.tmp");
        try {
            Files.writeString(temp, json, StandardCharsets.UTF_8);
            try {
                Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(temp);
            } catch (IOException cleanupFailure) {
                e.addSuppressed(cleanupFailure);
            }
            throw e;
        }
        return new SoundManifestUpdate(path, before, true);
    }

    private static void restoreSoundManifestEntry(SoundManifestUpdate update, Exception cause) {
        if (!update.removed())
            return;
        try {
            Files.write(update.path(), update.bytes());
        } catch (Exception restoreFailure) {
            cause.addSuppressed(restoreFailure);
        }
    }

    private static List<String> generatedSoundOutputPaths(Workspace workspace) throws IOException {
        File soundsDir = workspace.getFolderManager().getSoundsDir();
        if (soundsDir == null || soundsDir.getParentFile() == null)
            return List.of();
        List<String> paths = new ArrayList<>();
        paths.add(workspaceRelative(workspace, new File(soundsDir.getParentFile(), "sounds.json")).replace('\\', '/'));

        // Sound subtitles are localization values, not executable sound references. Canonical
        // removal intentionally preserves them, so generated lang output must not block deletion.
        Path langDir = workspace.getWorkspaceFolder().toPath()
                .resolve("src/main/resources/assets/" + workspace.getWorkspaceSettings().getModID() + "/lang");
        if (Files.isDirectory(langDir)) {
            try (Stream<Path> langFiles = Files.list(langDir)) {
                for (Path langFile : langFiles.filter(path -> path.getFileName().toString().endsWith(".json")).sorted().toList())
                    paths.add(workspaceRelative(workspace, langFile.toFile()).replace('\\', '/'));
            }
        }

        return paths;
    }

    private static List<String> generatedAnimationCopyPaths(MCreator mcreator, Workspace workspace, Animation animation) {
        List<?> tasks = mcreator.getGeneratorConfiguration().getSourceSetupTasks();
        if (tasks == null)
            return List.of();
        List<String> paths = new ArrayList<>();
        for (Object taskObject : tasks) {
            if (!(taskObject instanceof Map<?, ?> task) || !"copy_model_animations".equals(task.get("task")))
                continue;
            Object target = task.get("to");
            if (target == null)
                continue;
            String targetPath = GeneratorTokens.replaceTokens(workspace, mcreator.getGeneratorConfiguration(),
                    mcreator.getWorkspaceSettings(), target.toString());
            String relative = workspaceRelative(workspace,
                    new File(new File(targetPath), animation.getName() + ".java")).replace('\\', '/');
            if (!paths.contains(relative))
                paths.add(relative);
        }
        return paths;
    }

    private static String armorBaseName(String textureName) {
        if (textureName.endsWith("_layer_1") || textureName.endsWith("_layer_2"))
            return textureName.substring(0, textureName.length() - "_layer_1".length());
        return textureName;
    }

    private static List<Reference> canonicalElementReferences(Set<ModElement> elements) {
        return elements.stream().sorted(Comparator.comparing(ModElement::getName)).map(element -> new Reference(
                "canonicalElement", element.getName(), element.getType().getRegistryName())).toList();
    }

    private static List<Reference> scanSerializedDefinitions(MCreator mcreator, Predicate<String> matcher) {
        List<Reference> references = new ArrayList<>();
        Set<String> elementsMatched = new HashSet<>();
        for (ModElement element : mcreator.getWorkspace().getModElements()) {
            GeneratableElement generatableElement = element.getGeneratableElement();
            if (generatableElement == null)
                continue;
            try {
                String json = mcreator.getModElementManager().generatableElementToJSON(generatableElement);
                List<String> matches = new ArrayList<>();
                collectJsonMatches(MAPPER.readTree(json), "definition", matcher, matches);
                if (!matches.isEmpty() && elementsMatched.add(element.getName())) {
                    references.add(new Reference("elementDefinition", element.getName(),
                            element.getType().getRegistryName() + " string value " + matches.get(0)));
                }
            } catch (Exception ignored) {
                // Unparseable or stale element definitions are covered by workspace validation; do not make deletion fail here.
            }
        }
        return references;
    }

    private static void collectJsonMatches(JsonNode node, String path, Predicate<String> matcher, List<String> matches) {
        if (node == null)
            return;
        if (node.isTextual() && matcher.test(node.asText())) {
            matches.add(path + "=" + node.asText());
            return;
        }
        if (node.isObject()) {
            node.fields().forEachRemaining(entry -> collectJsonMatches(entry.getValue(),
                    path + "." + entry.getKey(), matcher, matches));
        } else if (node.isArray()) {
            for (int i = 0; i < node.size(); i++)
                collectJsonMatches(node.get(i), path + "[" + i + "]", matcher, matches);
        }
    }

    private static List<Reference> scanTextureMappingFiles(Workspace workspace, Predicate<String> matcher) throws IOException {
        List<Reference> references = new ArrayList<>();
        File modelsDir = workspace.getFolderManager().getModelsDir();
        if (!modelsDir.isDirectory())
            return references;
        File[] mappingFiles = modelsDir.listFiles(file -> file.isFile() && file.getName().endsWith(".textures"));
        if (mappingFiles == null)
            return references;
        for (File mappingFile : mappingFiles) {
            if (mappingFile.length() > MAX_TEXT_SCAN_BYTES)
                continue;
            try {
                List<String> matches = new ArrayList<>();
                collectJsonMatches(MAPPER.readTree(mappingFile), "mappings", matcher, matches);
                if (!matches.isEmpty()) {
                    references.add(new Reference("workspaceFile", workspaceRelative(workspace, mappingFile),
                            "model texture mapping value " + matches.get(0)));
                }
            } catch (Exception ignored) {
                // Malformed mapping files are workspace validation issues, not deletion blockers by themselves.
            }
        }
        return references;
    }

    private static List<Reference> scanGeneratedSources(Workspace workspace, List<String> needles, String detail,
            List<String> generatedCopyPaths) throws IOException {
        return scanGeneratedSources(workspace, needles, detail, generatedCopyPaths, null);
    }

    private static List<Reference> scanGeneratedSources(Workspace workspace, List<String> needles, String detail,
            List<String> generatedCopyPaths, @Nullable Predicate<String> additionalContentMatcher) throws IOException {
        List<Reference> references = new ArrayList<>();
        String alternation = needles.stream().filter(needle -> needle.length() >= 2).distinct()
                .sorted(Comparator.comparingInt(String::length).reversed())
                .map(Pattern::quote).collect(java.util.stream.Collectors.joining("|"));
        if (alternation.isEmpty())
            return references;
        Path sourceRoot = workspace.getWorkspaceFolder().toPath().resolve("src/main");
        if (!Files.isDirectory(sourceRoot))
            return references;
        Pattern pattern = Pattern.compile("(?<![A-Za-z0-9_$-])(?:" + alternation + ")(?![A-Za-z0-9_$-])");
        try (Stream<Path> paths = Files.walk(sourceRoot)) {
            for (Path path : paths.filter(Files::isRegularFile).sorted().toList()) {
                if (Files.size(path) > MAX_TEXT_SCAN_BYTES || !scannedSourceFile(path) || isGeneratedAssetCopy(workspace, path, generatedCopyPaths))
                    continue;
                String content;
                try {
                    content = Files.readString(path, StandardCharsets.UTF_8);
                } catch (Exception ignored) {
                    continue;
                }
                if (content.contains("MCreator note: This file will be REGENERATED on each build.")
                        && isGeneratorTrackedFile(workspace, path)) {
                    content = String.join("\n", UserCodeProcessor.getUserCodeBlocks(content, "//").values());
                    if (content.isBlank())
                        continue;
                }
                boolean needleMatched = needles.stream().anyMatch(content::contains) && pattern.matcher(content).find();
                boolean additionalMatched = additionalContentMatcher != null && additionalContentMatcher.test(content);
                if (needleMatched || additionalMatched) {
                    references.add(new Reference("workspaceFile", workspaceRelative(workspace, path.toFile()), detail));
                }
            }
        }
        return references;
    }

    private static boolean isGeneratedAssetCopy(Workspace workspace, Path path, List<String> generatedCopyPaths) {
        if (generatedCopyPaths.isEmpty())
            return false;
        String relative = workspaceRelative(workspace, path.toFile()).replace('\\', '/');
        return generatedCopyPaths.contains(relative);
    }

    private static boolean isGeneratorTrackedFile(Workspace workspace, Path path) {
        if (!(workspace.getMetadata("files") instanceof List<?> trackedFiles))
            return false;
        String relative = workspaceRelative(workspace, path.toFile()).replace('\\', '/');
        return trackedFiles.stream().map(Object::toString).anyMatch(relative::equals);
    }

    private static boolean scannedSourceFile(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        return dot >= 0 && SCANNED_SOURCE_EXTENSIONS.contains(name.substring(dot + 1));
    }

    static String workspaceRelative(Workspace workspace, File file) {
        Path root = workspace.getWorkspaceFolder().toPath().toAbsolutePath().normalize();
        Path path = file.toPath().toAbsolutePath().normalize();
        if (path.startsWith(root))
            return root.relativize(path).toString().replace(File.separatorChar, '/');
        return path.toString();
    }

    private static void rejectIfReferenced(String assetDescription, ReferenceReport references, @Nullable Boolean force) {
        if (references.totalCount() == 0 || Boolean.TRUE.equals(force))
            return;
        List<String> examples = references.examples(8);
        throw new IllegalArgumentException(assetDescription + " is still referenced by " + references.totalCount()
                + " canonical or conservative reference(s): " + String.join("; ", examples)
                + "; pass force=true only if the remaining references are intentional");
    }

    private static void requireAssetFile(Workspace workspace, File file, String description) {
        requireWritableRegularFile(file, description);
        if (!workspace.getFolderManager().isFileInWorkspace(file))
            throw new IllegalArgumentException(description + " is outside the workspace: " + file.getAbsolutePath());
    }

    private static void requireWritableRegularFile(File file, String description) {
        if (!file.isFile())
            throw new IllegalArgumentException(description + " not found or not a regular file: " + file.getAbsolutePath());
        if (Files.isSymbolicLink(file.toPath()))
            throw new IllegalArgumentException(description + " must not be a symbolic link: " + file.getAbsolutePath());
        if (!file.canRead() || !Files.isWritable(file.toPath()))
            throw new IllegalArgumentException(description + " is not readable and writable: " + file.getAbsolutePath());
        File parent = file.getParentFile();
        if (parent == null || !Files.isWritable(parent.toPath()))
            throw new IllegalArgumentException(description + " parent folder is not writable: " + file.getAbsolutePath());
    }

    private static void requireInsideDirectory(File file, File root, String description) {
        try {
            Path rootPath = root.toPath().toAbsolutePath().normalize();
            Path filePath = file.toPath().toAbsolutePath().normalize();
            if (!filePath.startsWith(rootPath + File.separator))
                throw new IllegalArgumentException(description + " is outside its canonical workspace folder: "
                        + file.getAbsolutePath());
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Could not validate canonical location for " + description + ": "
                    + file.getAbsolutePath());
        }
    }

    private static List<FileSnapshot> snapshotFiles(Set<File> files) throws IOException {
        List<FileSnapshot> snapshots = new ArrayList<>();
        long total = 0;
        for (File file : files) {
            long size = Files.size(file.toPath());
            if (size > MAX_SNAPSHOT_FILE_BYTES)
                throw new IllegalArgumentException("Asset file exceeds the 32 MiB safe-deletion snapshot limit: "
                        + file.getAbsolutePath());
            total += size;
            if (total > MAX_SNAPSHOT_TOTAL_BYTES)
                throw new IllegalArgumentException("Asset deletion exceeds the 64 MiB total snapshot limit");
            snapshots.add(new FileSnapshot(file.toPath().toAbsolutePath().normalize(), Files.readAllBytes(file.toPath())));
        }
        return snapshots;
    }

    private static void deleteSnapshotsAndVerify(List<FileSnapshot> snapshots) {
        List<FileSnapshot> deleted = new ArrayList<>();
        try {
            for (FileSnapshot snapshot : snapshots) {
                Files.delete(snapshot.path());
                deleted.add(snapshot);
            }
            for (FileSnapshot snapshot : snapshots) {
                if (Files.exists(snapshot.path()))
                    throw new IllegalStateException("Deleted asset file still exists: " + snapshot.path());
            }
        } catch (Exception e) {
            int restored = restoreSnapshots(deleted, e);
            throw new IllegalStateException("Failed to delete asset atomically after deleting " + deleted.size() + " of "
                    + snapshots.size() + " file(s); restored " + restored + " file(s): " + e.getMessage(), e);
        }
    }

    private static int restoreSnapshots(List<FileSnapshot> snapshots, Exception cause) {
        int restored = 0;
        for (int i = snapshots.size() - 1; i >= 0; i--) {
            FileSnapshot snapshot = snapshots.get(i);
            try {
                if (snapshot.path().getParent() != null)
                    Files.createDirectories(snapshot.path().getParent());
                Files.write(snapshot.path(), snapshot.bytes());
                restored++;
            } catch (Exception restoreFailure) {
                cause.addSuppressed(restoreFailure);
            }
        }
        return restored;
    }

    private static void finishAssetDeletion(MCreator mcreator, String assetKind, String assetName) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        workspace.markDirty();
        BridgeWorkspaceMaintenance.runOnEdt(mcreator::reloadWorkspaceTabContents);
        if (workspace.getHistoryManager().isAvailable())
            workspace.getHistoryManager().importantCheckpoint("mcpext_asset_deleted", assetKind, assetName);
    }

    private static Map<String, Object> baseResult(String assetKind, String assetName, List<FileSnapshot> snapshots,
            ReferenceReport references, @Nullable Boolean force) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("deleted", true);
        result.put("assetKind", assetKind);
        result.put("assetName", assetName);
        result.put("forced", Boolean.TRUE.equals(force));
        result.put("atomicRollback", true);
        result.put("referencesChecked", true);
        result.put("canonicalReferenceCount", references.canonical().size());
        result.put("conservativeReferenceCount", references.conservative().size());
        if (references.totalCount() > 0) {
            result.put("references", references.outputReferences());
        }
        result.put("deletedFiles", snapshots.stream().map(snapshot -> snapshot.path().toString()).toList());
        result.put("deletedFileCount", snapshots.size());
        return result;
    }

    private record SoundManifestUpdate(Path path, byte[] bytes, boolean removed) {
        static SoundManifestUpdate none() {
            return new SoundManifestUpdate(null, null, false);
        }
    }

    private record FileSnapshot(Path path, byte[] bytes) {
    }

    private record Reference(String kind, String location, String detail) {
        Map<String, Object> asMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("kind", kind);
            map.put("location", location);
            map.put("detail", detail);
            return map;
        }

        String describe() {
            return kind + " " + location + " (" + detail + ")";
        }
    }

    private record ReferenceReport(List<Reference> canonical, List<Reference> conservative) {
        int totalCount() {
            return canonical.size() + conservative.size();
        }

        List<String> examples(int limit) {
            List<String> examples = new ArrayList<>();
            for (Reference reference : canonical) {
                if (examples.size() >= limit)
                    break;
                examples.add(reference.describe());
            }
            for (Reference reference : conservative) {
                if (examples.size() >= limit)
                    break;
                examples.add(reference.describe());
            }
            return examples;
        }

        List<Map<String, Object>> outputReferences() {
            List<Map<String, Object>> output = new ArrayList<>();
            for (Reference reference : canonical) {
                if (output.size() >= MAX_REFERENCES_IN_OUTPUT)
                    break;
                output.add(reference.asMap());
            }
            for (Reference reference : conservative) {
                if (output.size() >= MAX_REFERENCES_IN_OUTPUT)
                    break;
                output.add(reference.asMap());
            }
            return output;
        }
    }
}
