package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.blockly.data.Dependency;
import net.mcreator.element.BaseType;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.element.parts.Sound;
import net.mcreator.element.parts.procedure.Procedure;
import net.mcreator.element.types.LivingEntity;
import net.mcreator.element.types.Projectile;
import net.mcreator.element.types.interfaces.Numeric;
import net.mcreator.element.util.AnnotationUtils;
import net.mcreator.generator.GeneratorFile;
import net.mcreator.generator.GeneratorFlavor;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.minecraft.ElementUtil;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;
import net.mcreator.workspace.resources.Model;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Canonical high-level projectile creation helper.
 */
final class BridgeProjectile {

    private static final String HITS_BLOCK_DEPENDENCIES = "x:number/y:number/z:number/world:world/entity:entity/immediatesourceentity:entity";
    private static final String HITS_PLAYER_DEPENDENCIES = "x:number/y:number/z:number/world:world/entity:entity/sourceentity:entity/immediatesourceentity:entity";
    private static final String HITS_ENTITY_DEPENDENCIES = HITS_PLAYER_DEPENDENCIES;
    private static final String FLYING_TICK_DEPENDENCIES = HITS_BLOCK_DEPENDENCIES;
    private static final Pattern MODERN_ENTITY_MODEL = Pattern.compile(
            "extends\\s+(?:net\\.minecraft\\.client\\.model\\.)?EntityModel\\s*<\\s*(?:net\\.minecraft\\.client\\.renderer\\.entity\\.state\\.)?(?:LivingEntityRenderState|EntityRenderState)\\s*>");
    private static final Pattern LEGACY_SETUP_ANIM = Pattern.compile(
            "(?:public|protected)\\s+void\\s+setupAnim\\s*\\(\\s*([A-Za-z0-9_.$]+)\\s+[A-Za-z0-9_$]+\\s*,");
    private static final Pattern TYPE_PARAMETER_BOUND = Pattern.compile(
            "class\\s+[A-Za-z0-9_$]+\\s*<\\s*([A-Za-z0-9_$]+)\\s+extends\\s+([^>]+?)\\s*>\\s*extends\\s+(?:net\\.minecraft\\.client\\.model\\.)?EntityModel\\s*<\\s*\\1\\s*>");

    private BridgeProjectile() {
    }

    static Map<String, Object> createProjectile(MCreator mcreator, CreateProjectileTool.Args input) throws Exception {
        return createProjectile(mcreator, input, null);
    }

    static Map<String, Object> createProjectile(MCreator mcreator, CreateProjectileTool.Args input,
            @Nullable List<BridgeElementCreation.CreatedElement> createdElements) throws Exception {
        if (input == null)
            throw new IllegalArgumentException("Input must not be null");
        Workspace workspace = mcreator.getWorkspace();
        if (!mcreator.getGeneratorStats().isModElementTypeCovered(ModElementType.PROJECTILE))
            throw new IllegalArgumentException("The active generator does not support projectile elements");

        String elementName = BridgeElementCreation.prepareNewElement(mcreator, input.elementName, ModElementType.PROJECTILE);
        ModElement modElement = new ModElement(workspace, elementName, ModElementType.PROJECTILE);
        Projectile projectile = new Projectile(modElement);

        projectile.projectileItem = requiredProjectileItem(workspace, input.projectileItem);
        projectile.showParticles = input.showParticles != null && input.showParticles;
        projectile.actionSound = actionSound(workspace, input.actionSound);
        projectile.igniteFire = input.igniteFire != null && input.igniteFire;
        projectile.disableGravity = input.disableGravity != null && input.disableGravity;
        projectile.disableDiscarding = input.disableDiscarding != null && input.disableDiscarding;
        projectile.power = validateDouble("power", input.power, 1);
        projectile.damage = validateDouble("damage", input.damage, 5);
        projectile.knockback = validateInteger("knockback", input.knockback, 5);
        projectile.entityModel = normalizeEntityModel(mcreator, input.entityModel);
        projectile.customModelTexture = validateModelTexture(workspace, input.customModelTexture,
                !"Default".equals(projectile.entityModel));
        projectile.modelWidth = validateDouble("modelWidth", input.modelWidth, 0.5);
        projectile.modelHeight = validateDouble("modelHeight", input.modelHeight, 0.5);

        Map<String, List<String>> procedureWarnings = new LinkedHashMap<>();
        projectile.onHitsBlock = procedureReference(workspace, input.onHitsBlock, "onHitsBlock",
                HITS_BLOCK_DEPENDENCIES, procedureWarnings);
        projectile.onHitsPlayer = procedureReference(workspace, input.onHitsPlayer, "onHitsPlayer",
                HITS_PLAYER_DEPENDENCIES, procedureWarnings);
        projectile.onHitsEntity = procedureReference(workspace, input.onHitsEntity, "onHitsEntity",
                HITS_ENTITY_DEPENDENCIES, procedureWarnings);
        projectile.onFlyingTick = procedureReference(workspace, input.onFlyingTick, "onFlyingTick",
                FLYING_TICK_DEPENDENCIES, procedureWarnings);

        validateEntityRegistrationCollisions(workspace, modElement);
        List<GeneratorFile> previewFiles = dryRunProjectileGeneration(mcreator, projectile);
        validateGeneratedProjectileOutputs(workspace, modElement, projectile, previewFiles);
        validateProjectileModelRendererCompatibility(mcreator, modElement, projectile, previewFiles);

        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("projectileItem", projectile.projectileItem.getUnmappedValue());
        extra.put("showParticles", projectile.showParticles);
        extra.put("actionSound", projectile.actionSound.getUnmappedValue());
        extra.put("igniteFire", projectile.igniteFire);
        extra.put("disableGravity", projectile.disableGravity);
        extra.put("disableDiscarding", projectile.disableDiscarding);
        extra.put("power", projectile.power);
        extra.put("damage", projectile.damage);
        extra.put("knockback", projectile.knockback);
        extra.put("entityModel", projectile.entityModel);
        extra.put("customModel", projectile.isCustomModel());
        extra.put("customModelTexture", projectile.customModelTexture);
        extra.put("modelWidth", projectile.modelWidth);
        extra.put("modelHeight", projectile.modelHeight);
        extra.put("onHitsBlock", procedureName(projectile.onHitsBlock));
        extra.put("onHitsPlayer", procedureName(projectile.onHitsPlayer));
        extra.put("onHitsEntity", procedureName(projectile.onHitsEntity));
        extra.put("onFlyingTick", procedureName(projectile.onFlyingTick));
        if (!procedureWarnings.isEmpty())
            extra.put("procedureWarnings", procedureWarnings);
        extra.put("generatedOutputs", workspaceRelativePaths(workspace, previewFiles));
        List<BridgeElementCreation.CreatedElement> standaloneCreation = new ArrayList<>();
        List<BridgeElementCreation.CreatedElement> creationTracking = createdElements != null ? createdElements : standaloneCreation;
        Map<String, Object> result = BridgeElementCreation.storeNewElement(mcreator, modElement, projectile, extra, creationTracking);
        BridgeElementCreation.CreatedElement createdElement = BridgeElementCreation.findCreatedElement(creationTracking, modElement);
        try {
            verifyGeneratedOutputs(previewFiles);
        } catch (Exception e) {
            BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, modElement, e,
                    () -> BridgeElementCreation.restoreCreatedElementLocalizations(workspace,
                            createdElement == null ? List.of() : List.of(createdElement)));
            throw e;
        }
        return result;
    }

    private static List<GeneratorFile> dryRunProjectileGeneration(MCreator mcreator, Projectile projectile) {
        try {
            List<GeneratorFile> files = mcreator.getGenerator().generateElement(projectile, true, false);
            if (files.isEmpty())
                throw new IllegalArgumentException("The active generator emits no output for projectile elements");
            return files;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Projectile failed canonical generation preflight: " + e.getMessage(), e);
        }
    }

    private static void validateGeneratedProjectileOutputs(Workspace workspace, ModElement modElement,
            Projectile projectile, List<GeneratorFile> previewFiles) {
        boolean entityOutput = false;
        boolean customRendererOutput = false;
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (target.exists())
                throw new IllegalArgumentException("Generated projectile output already exists and would be overwritten: "
                        + displayWorkspacePath(workspace, target));
            if ((modElement.getName() + "Entity.java").equals(target.getName()))
                entityOutput = true;
            if ((modElement.getName() + "Renderer.java").equals(target.getName()))
                customRendererOutput = true;
        }
        if (!entityOutput)
            throw new IllegalArgumentException("The active generator does not emit the expected projectile entity output");
        if (projectile.isCustomModel() && !customRendererOutput)
            throw new IllegalArgumentException("The active generator does not emit the expected custom projectile renderer output");
    }

    private static void validateProjectileModelRendererCompatibility(MCreator mcreator, ModElement modElement,
            Projectile projectile, List<GeneratorFile> previewFiles) throws IOException {
        if (!projectile.isCustomModel())
            return;
        String rendererName = modElement.getName() + "Renderer.java";
        String renderer = null;
        for (GeneratorFile file : previewFiles) {
            if (rendererName.equals(file.getFile().getName())) {
                renderer = file.contents();
                break;
            }
        }
        if (renderer == null)
            return;

        Model model = Model.getModelByParams(mcreator.getWorkspace(), projectile.entityModel, Model.Type.JAVA);
        if (model == null)
            throw new IllegalArgumentException("JAVA model not found in a generator-compatible models folder: "
                    + projectile.entityModel);
        String modelCode = Files.readString(model.getFile().toPath());
        if (renderer.contains("model.setupAnim(state)")) {
            if (!MODERN_ENTITY_MODEL.matcher(modelCode).find() && !hasModernCompatibleModelBound(modelCode))
                throw new IllegalArgumentException("entityModel " + projectile.entityModel
                        + " is incompatible with this generator's projectile renderer; use a JAVA model extending EntityModel<LivingEntityRenderState>");
        } else if (renderer.contains("model.setupAnim(entityIn,")) {
            validateLegacyProjectileModel(projectile.entityModel, modelCode);
        } else {
            throw new IllegalArgumentException("The active generator emits an unrecognized custom projectile renderer animation contract");
        }
    }

    private static boolean hasModernCompatibleModelBound(String modelCode) {
        Matcher typeParameter = TYPE_PARAMETER_BOUND.matcher(modelCode);
        if (!typeParameter.find())
            return false;
        String bound = typeParameter.group(2).replaceAll("\\s+", "");
        if ("net.minecraft.client.renderer.entity.state.LivingEntityRenderState".equals(bound)
                || "LivingEntityRenderState".equals(bound)
                || "net.minecraft.client.renderer.entity.state.EntityRenderState".equals(bound)
                || "EntityRenderState".equals(bound))
            return true;
        return "T".equals(typeParameter.group(1))
                && ("net.minecraft.world.entity.Entity".equals(bound) || "Entity".equals(bound));
    }

    private static boolean isProjectileAssignableEntityType(String type) {
        return "net.minecraft.world.entity.Entity".equals(type) || "Entity".equals(type)
                || "net.minecraft.world.entity.projectile.Projectile".equals(type) || "Projectile".equals(type)
                || "net.minecraft.world.entity.projectile.AbstractArrow".equals(type) || "AbstractArrow".equals(type);
    }

    private static void validateLegacyProjectileModel(String modelName, String modelCode) {
        Matcher setupAnim = LEGACY_SETUP_ANIM.matcher(modelCode);
        if (!setupAnim.find())
            throw new IllegalArgumentException("entityModel " + modelName
                    + " is incompatible with this generator's projectile renderer; use a setupAnim variant accepting Entity, Projectile, or AbstractArrow");
        String firstType = setupAnim.group(1);
        if (isProjectileAssignableEntityType(firstType))
            return;

        Matcher typeParameter = TYPE_PARAMETER_BOUND.matcher(modelCode);
        if (typeParameter.find() && typeParameter.group(1).equals(firstType)
                && isProjectileAssignableEntityType(typeParameter.group(2).replaceAll("\\s+", "")))
            return;
        throw new IllegalArgumentException("entityModel " + modelName
                + " is incompatible with this generator's projectile renderer; setupAnim accepts " + firstType
                + ", which is not compatible with AbstractArrow projectile entities");
    }

    private static void verifyGeneratedOutputs(List<GeneratorFile> previewFiles) throws IOException {
        for (GeneratorFile file : previewFiles) {
            File target = file.getFile();
            if (!target.isFile())
                throw new IllegalStateException("Projectile generated-output verification failed; missing: "
                        + target.getAbsolutePath());
            String actual = Files.readString(target.toPath());
            if (!generatedContentsEqual(file, actual))
                throw new IllegalStateException("Projectile generated-output verification failed; generated content differs from canonical generation preview: "
                        + target.getAbsolutePath());
        }
    }

    private static boolean generatedContentsEqual(GeneratorFile file, String actual) {
        String expected = file.contents();
        if (expected.equals(actual))
            return true;
        if (file.writer() == GeneratorFile.Writer.JAVA)
            return javaTokenStream(expected).equals(javaTokenStream(actual));
        return false;
    }

    private static String javaTokenStream(String source) {
        String withoutImports = source.replaceAll("(?m)^\\s*import\\s+[^;]+;\\s*$", "");
        return withoutImports.replaceAll("\\s+", "");
    }

    private static List<String> workspaceRelativePaths(Workspace workspace, List<GeneratorFile> files) {
        List<String> result = new ArrayList<>();
        for (GeneratorFile file : files)
            result.add(displayWorkspacePath(workspace, file.getFile()));
        return result;
    }

    private static String displayWorkspacePath(Workspace workspace, File file) {
        String workspaceRoot = workspace.getWorkspaceFolder().toPath().toAbsolutePath().normalize().toString();
        String path = file.toPath().toAbsolutePath().normalize().toString();
        if (path.startsWith(workspaceRoot + File.separator))
            return path.substring(workspaceRoot.length() + 1).replace(File.separatorChar, '/');
        return path.replace(File.separatorChar, '/');
    }

    static MItemBlock requiredProjectileItem(Workspace workspace, @Nullable String input) {
        if (input == null || input.isBlank())
            throw new IllegalArgumentException("projectileItem must reference a concrete item or item-form block");
        String normalized = BridgeGuiCreation.normalizeItemBlockReference(workspace, input, "projectileItem");
        if (normalized.isBlank() || "Blocks.AIR".equalsIgnoreCase(normalized))
            throw new IllegalArgumentException("projectileItem must not reference air");
        if (normalized.startsWith("TAG:"))
            throw new IllegalArgumentException("projectileItem must reference a concrete item, not a tag");
        if (!normalized.startsWith("CUSTOM:")) {
            Map<String, DataListEntry> blocksitems = DataListLoader.loadDataMap("blocksitems");
            DataListEntry entry = blocksitems == null ? null : blocksitems.get(normalized);
            if (entry != null && !entry.isSupportedInWorkspace(workspace))
                throw new IllegalArgumentException("projectileItem references an item/block unavailable in the active generator: "
                        + input + " (" + normalized + "); choose an item mapped by this generator");
        }
        return new MItemBlock(workspace, normalized);
    }

    private static Sound actionSound(Workspace workspace, @Nullable String input) {
        if (input != null && input.isEmpty())
            return new Sound(workspace, "");
        if (input != null && input.isBlank())
            throw new IllegalArgumentException("actionSound must be a sound reference or an explicit empty string for no sound");
        String normalized = normalizeSoundReference(workspace,
                input == null ? "entity.arrow.shoot" : input, "actionSound");
        return new Sound(workspace, normalized);
    }

    private static String normalizeSoundReference(Workspace workspace, String rawInput, String field) {
        String raw = rawInput.trim();
        List<DataListEntry> entries = ElementUtil.loadAllSounds(workspace);
        if (raw.startsWith("CUSTOM:")) {
            String custom = raw.substring("CUSTOM:".length());
            for (DataListEntry entry : entries) {
                if (entry.getName().equalsIgnoreCase("CUSTOM:" + custom))
                    return entry.getName();
            }
            throw new IllegalArgumentException(field + " references missing custom sound: " + rawInput);
        }

        String candidate = raw;
        int separator = candidate.indexOf(':');
        if (separator >= 0) {
            String namespace = candidate.substring(0, separator);
            String path = candidate.substring(separator + 1);
            if ("custom".equalsIgnoreCase(namespace) || namespace.equalsIgnoreCase(workspace.getWorkspaceSettings().getModID())) {
                for (DataListEntry entry : entries) {
                    if (entry.getName().equalsIgnoreCase("CUSTOM:" + path))
                        return entry.getName();
                }
                throw new IllegalArgumentException(field + " references missing custom sound: " + rawInput);
            }
            if (!"minecraft".equalsIgnoreCase(namespace))
                throw new IllegalArgumentException(field + " does not support external sound references: " + rawInput);
            candidate = path;
        }
        for (DataListEntry entry : entries) {
            if (!entry.getName().startsWith("CUSTOM:") && entry.getName().equalsIgnoreCase(candidate))
                return entry.getName();
        }
        throw new IllegalArgumentException(field + " sound reference not found or unsupported in the active generator: "
                + rawInput);
    }

    private static String normalizeEntityModel(MCreator mcreator, @Nullable String input) throws Exception {
        if (input == null || input.isBlank() || "default".equalsIgnoreCase(input.trim()))
            return "Default";
        String modelName = BridgeCustomModelBinding.normalizeJavaModelName(input);
        try {
            BridgeCustomModelBinding.validateJavaModel(mcreator, modelName);
            return modelName;
        } catch (IllegalArgumentException javaFailure) {
            if (Model.getModelByParams(mcreator.getWorkspace(), modelName, Model.Type.MCREATOR) != null)
                throw new IllegalArgumentException("entityModel must be an imported JAVA model for projectiles; "
                        + "MCreator .mcm editor models do not provide the generated renderer Java class required by this generator",
                        javaFailure);
            throw javaFailure;
        }
    }

    private static String validateModelTexture(Workspace workspace, @Nullable String input, boolean customModel) {
        if (!customModel) {
            if (input != null && !input.isBlank())
                throw new IllegalArgumentException("customModelTexture requires a custom JAVA entityModel; it is ignored by the Default thrown-item renderer");
            return "";
        }
        if (input == null || input.isBlank())
            throw new IllegalArgumentException("customModelTexture is required when entityModel is a custom JAVA model");
        String texture = input.trim();
        if (texture.contains(":") || texture.contains("/") || texture.contains("\\"))
            throw new IllegalArgumentException("customModelTexture must be an entity texture name, not a path or external reference: " + input);
        if (workspace.getFolderManager().getTextureFile(texture, TextureType.ENTITY).isFile())
            return texture + ".png";
        if (texture.toLowerCase(Locale.ROOT).endsWith(".png")) {
            String withoutExtension = texture.substring(0, texture.length() - 4);
            if (workspace.getFolderManager().getTextureFile(withoutExtension, TextureType.ENTITY).isFile())
                return withoutExtension + ".png";
        }
        File textureFile = workspace.getFolderManager().getTextureFile(texture, TextureType.ENTITY);
        throw new IllegalArgumentException("customModelTexture entity texture not found: " + input + " ("
                + textureFile.getAbsolutePath() + ")");
    }

    private static @Nullable Procedure procedureReference(Workspace workspace, @Nullable String raw, String field,
            String providedDependencies, Map<String, List<String>> procedureWarnings) {
        if (raw == null || raw.isBlank())
            return null;
        String name = raw.trim();
        ModElement procedureElement = workspace.getModElementByName(name);
        if (procedureElement == null)
            throw new IllegalArgumentException(field + " references missing procedure element: " + raw);
        if (procedureElement.getType() != ModElementType.PROCEDURE)
            throw new IllegalArgumentException(field + " does not reference a procedure element: " + raw);

        BridgeProcedureAutomation.ProcedureAnalysis analysis = BridgeProcedureAutomation.analyzeExistingProcedure(
                workspace, procedureElement);
        if (!(procedureElement.getMetadata("dependencies") instanceof List))
            throw new IllegalArgumentException(field + " procedure " + procedureElement.getName()
                    + " has no generated dependency metadata; create or regenerate it through the canonical procedure pipeline before attaching it");
        if (!"none".equals(analysis.returnType()))
            throw new IllegalArgumentException(field + " must reference a non-returning procedure element, but "
                    + procedureElement.getName() + " returns " + analysis.returnType());

        Set<Dependency> provided = new HashSet<>(Arrays.asList(Dependency.fromString(providedDependencies)));
        List<String> missing = new ArrayList<>();
        for (String dependencyDescription : analysis.dependencies()) {
            int separator = dependencyDescription.indexOf(':');
            Dependency dependency = separator >= 0
                    ? new Dependency(dependencyDescription.substring(0, separator), dependencyDescription.substring(separator + 1))
                    : new Dependency(dependencyDescription, "");
            if (!provided.contains(dependency))
                missing.add(dependency.name());
        }
        if (!missing.isEmpty())
            throw new IllegalArgumentException(field + " procedure " + procedureElement.getName()
                    + " requires unavailable dependencies: " + String.join(", ", missing));
        if (!analysis.warnings().isEmpty())
            procedureWarnings.put(field, analysis.warnings());
        return new Procedure(procedureElement.getName());
    }

    private static void validateEntityRegistrationCollisions(Workspace workspace, ModElement projectileElement) {
        if (workspace.getGenerator().getGeneratorConfiguration().getGeneratorFlavor().getBaseLanguage()
                != GeneratorFlavor.BaseLanguage.JAVA)
            return;
        String ownRegistryName = projectileElement.getRegistryName();
        for (ModElement existing : workspace.getModElements()) {
            if (!isEntityRegisteringElement(existing))
                continue;
            String existingRegistryName = existing.getRegistryName();
            if (ownRegistryName.equalsIgnoreCase(existingRegistryName))
                throw new IllegalArgumentException("Projectile registry id '" + ownRegistryName
                        + "' collides with existing entity element " + existing.getName());
            if (existing.getType() == ModElementType.LIVINGENTITY
                    && existing.getGeneratableElement() instanceof LivingEntity livingEntity
                    && generatesDefaultProjectile(livingEntity)) {
                if (ownRegistryName.equalsIgnoreCase("projectile_" + existingRegistryName))
                    throw new IllegalArgumentException("Projectile registry id '" + ownRegistryName
                            + "' collides with the default projectile entity generated by " + existing.getName());
                if (ownRegistryName.equalsIgnoreCase(existingRegistryName + "_projectile"))
                    throw new IllegalArgumentException("Projectile registry id '" + ownRegistryName
                            + "' collides with the generated projectile registration field of " + existing.getName());
            }
        }
    }

    private static boolean isEntityRegisteringElement(ModElement element) {
        try {
            return element.getBaseTypesProvided().contains(BaseType.ENTITY);
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean generatesDefaultProjectile(LivingEntity entity) {
        return entity.ranged && "Default item".equals(entity.rangedItemType) && entity.rangedAttackItem != null
                && !entity.rangedAttackItem.isEmpty();
    }

    static double validateDouble(String field, @Nullable Double value, double defaultValue) {
        Numeric numeric = AnnotationUtils.getAnnotation(Projectile.class, field, Numeric.class);
        double result = value == null ? defaultValue : value;
        if (!Double.isFinite(result) || result < numeric.min() || result > numeric.max())
            throw new IllegalArgumentException(field + " must be a finite number between " + numeric.min() + " and "
                    + numeric.max());
        return result;
    }

    static int validateInteger(String field, @Nullable Integer value, int defaultValue) {
        Numeric numeric = AnnotationUtils.getAnnotation(Projectile.class, field, Numeric.class);
        int result = value == null ? defaultValue : value;
        if (result < numeric.min() || result > numeric.max())
            throw new IllegalArgumentException(field + " must be between " + (int) numeric.min() + " and "
                    + (int) numeric.max());
        return result;
    }

    private static @Nullable String procedureName(@Nullable Procedure procedure) {
        return procedure == null ? null : procedure.getName();
    }
}
