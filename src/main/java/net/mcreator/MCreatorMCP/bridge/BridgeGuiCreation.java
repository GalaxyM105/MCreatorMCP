package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.blockly.data.Dependency;
import net.mcreator.element.GeneratableElement;
import net.mcreator.element.ModElementType;
import net.mcreator.element.parts.ScreenEntry;
import net.mcreator.element.parts.gui.Button;
import net.mcreator.element.parts.gui.Checkbox;
import net.mcreator.element.parts.gui.GUIComponent;
import net.mcreator.element.parts.gui.Image;
import net.mcreator.element.parts.gui.ImageButton;
import net.mcreator.element.parts.gui.InputSlot;
import net.mcreator.element.parts.gui.Label;
import net.mcreator.element.parts.gui.OutputSlot;
import net.mcreator.element.parts.gui.TextField;
import net.mcreator.element.parts.procedure.LogicProcedure;
import net.mcreator.element.parts.procedure.Procedure;
import net.mcreator.element.parts.procedure.StringProcedure;
import net.mcreator.element.types.GUI;
import net.mcreator.element.types.Overlay;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.java.JavaConventions;
import net.mcreator.minecraft.DataListEntry;
import net.mcreator.minecraft.DataListLoader;
import net.mcreator.minecraft.MCItem;
import net.mcreator.element.parts.MItemBlock;
import net.mcreator.ui.MCreator;
import net.mcreator.ui.mcp.tools.utils.ModElementNameValidation;
import net.mcreator.ui.workspace.resources.TextureType;
import net.mcreator.ui.wysiwyg.WYSIWYG;
import net.mcreator.util.FilenameUtilsPatched;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.ModElement;

import javax.annotation.Nullable;
import java.awt.Color;
import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Canonical schema-driven creation helpers for visible overlay and GUI elements.
 */
final class BridgeGuiCreation {

    private static final Set<String> PRIORITIES = Set.of("NORMAL", "HIGH", "HIGHEST", "LOW", "LOWEST");
    private static final String GUI_CONTEXT_DEPENDENCIES = "x:number/y:number/z:number/world:world/entity:entity";
    private static final String SLOT_CONTEXT_DEPENDENCIES = GUI_CONTEXT_DEPENDENCIES + "/slot:number";
    private static final String SLOT_AMOUNT_CONTEXT_DEPENDENCIES = SLOT_CONTEXT_DEPENDENCIES + "/amount:number";
    private static final String SLOT_PLACEMENT_CONTEXT_DEPENDENCIES = "x:number/y:number/z:number/world:world/itemstack:itemstack/slot:number";

    private BridgeGuiCreation() {
    }

    public static class LabelSpec {
        @Nullable public String text;
        @Nullable public Integer x;
        @Nullable public Integer y;
        @Nullable public String anchor;
        @Nullable public String color;
        @Nullable public Boolean shadow;
        @Nullable public Boolean center;
        @Nullable public String name;
        @Nullable public String displayCondition;
    }

    public static class ImageSpec {
        public String texture;
        @Nullable public Integer x;
        @Nullable public Integer y;
        @Nullable public String anchor;
        @Nullable public Boolean use1Xscale;
        @Nullable public Boolean center;
        @Nullable public String displayCondition;
    }

    public static class ButtonSpec {
        @Nullable public String text;
        @Nullable public Integer x;
        @Nullable public Integer y;
        @Nullable public Integer width;
        @Nullable public Integer height;
        @Nullable public Boolean undecorated;
        @Nullable public String name;
        @Nullable public String onClick;
        @Nullable public String displayCondition;
    }

    public static class ImageButtonSpec {
        public String texture;
        @Nullable public String hoveredTexture;
        @Nullable public Integer x;
        @Nullable public Integer y;
        @Nullable public String name;
        @Nullable public String onClick;
        @Nullable public String displayCondition;
    }

    public static class InputSlotSpec {
        @Nullable public Integer id;
        @Nullable public Integer x;
        @Nullable public Integer y;
        @Nullable public String color;
        @Nullable public String disablePickup;
        @Nullable public String disablePlacement;
        @Nullable public Boolean dropItemsWhenNotBound;
        @Nullable public String inputLimit;
        @Nullable public String onSlotChanged;
        @Nullable public String onTakenFromSlot;
        @Nullable public String onStackTransfer;
    }

    public static class OutputSlotSpec {
        @Nullable public Integer id;
        @Nullable public Integer x;
        @Nullable public Integer y;
        @Nullable public String color;
        @Nullable public String disablePickup;
        @Nullable public Boolean dropItemsWhenNotBound;
        @Nullable public String onSlotChanged;
        @Nullable public String onTakenFromSlot;
        @Nullable public String onStackTransfer;
    }

    public static class TextFieldSpec {
        @Nullable public String name;
        @Nullable public Integer x;
        @Nullable public Integer y;
        @Nullable public Integer width;
        @Nullable public Integer height;
        @Nullable public String placeholder;
    }

    public static class CheckboxSpec {
        @Nullable public String text;
        @Nullable public Integer x;
        @Nullable public Integer y;
        @Nullable public String name;
        @Nullable public String isCheckedProcedure;
    }

    static Map<String, Object> createHudOverlay(MCreator mcreator, String elementNameInput, @Nullable String quickText,
            @Nullable Integer quickX, @Nullable Integer quickY, @Nullable String quickAnchor,
            @Nullable String quickColor, @Nullable Boolean quickShadow, @Nullable Boolean quickCenter,
            @Nullable List<LabelSpec> labels, @Nullable List<ImageSpec> images, @Nullable String baseTexture,
            @Nullable String priority, @Nullable String overlayTarget, @Nullable String displayCondition)
            throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        String elementName = prepareNewElement(mcreator, elementNameInput, ModElementType.OVERLAY);
        List<LabelSpec> labelSpecs = labels;
        if ((labelSpecs == null || labelSpecs.isEmpty()) && (quickText != null || images == null || images.isEmpty())) {
            LabelSpec quick = new LabelSpec();
            quick.text = quickText != null ? quickText : elementName;
            quick.x = quickX;
            quick.y = quickY;
            quick.anchor = quickAnchor;
            quick.color = quickColor;
            quick.shadow = quickShadow;
            quick.center = quickCenter == null ? Boolean.TRUE : quickCenter;
            labelSpecs = List.of(quick);
        }

        ModElement modElement = new ModElement(workspace, elementName, ModElementType.OVERLAY);
        Overlay overlay = new Overlay(modElement);
        overlay.priority = validatePriority(priority);
        overlay.overlayTarget = new ScreenEntry(workspace, validateOverlayTarget(overlayTarget));
        overlay.baseTexture = normalizeOptionalScreenTexture(workspace, baseTexture, "baseTexture");
        overlay.displayCondition = logicReference(workspace, displayCondition, "displayCondition", GUI_CONTEXT_DEPENDENCIES);
        overlay.components = new ArrayList<>();
        ComponentNameAllocator overlayNames = new ComponentNameAllocator();
        overlay.components.addAll(parseLabels(workspace, labelSpecs, true, overlayNames, 0, 0));
        overlay.components.addAll(parseImages(workspace, images, true, 0, 0));

        return storeNewElement(mcreator, modElement, overlay, Map.of(
                "overlayTarget", overlay.overlayTarget.getUnmappedValue(),
                "priority", overlay.priority,
                "componentCount", overlay.components.size()));
    }

    static Map<String, Object> createInteractiveGui(MCreator mcreator, String elementNameInput, @Nullable String quickText,
            @Nullable Integer quickX, @Nullable Integer quickY, @Nullable String quickAnchor, @Nullable String quickColor,
            @Nullable Boolean quickShadow, @Nullable Boolean quickCenter, @Nullable List<LabelSpec> labels,
            @Nullable List<ImageSpec> images, @Nullable List<ButtonSpec> buttons,
            @Nullable List<ImageButtonSpec> imageButtons, @Nullable List<InputSlotSpec> inputSlots,
            @Nullable List<OutputSlotSpec> outputSlots, @Nullable List<TextFieldSpec> textFields,
            @Nullable List<CheckboxSpec> checkboxes, @Nullable Integer width, @Nullable Integer height,
            @Nullable Integer type, @Nullable Boolean renderBgLayer, @Nullable Boolean doesPauseGame,
            @Nullable Integer inventoryOffsetX, @Nullable Integer inventoryOffsetY, @Nullable String onOpen,
            @Nullable String onTick, @Nullable String onClosed) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        String elementName = prepareNewElement(mcreator, elementNameInput, ModElementType.GUI);
        boolean hasInteractiveParts = hasEntries(images) || hasEntries(buttons) || hasEntries(imageButtons)
                || hasEntries(inputSlots) || hasEntries(outputSlots) || hasEntries(textFields) || hasEntries(checkboxes);
        List<LabelSpec> labelSpecs = labels;
        if ((labelSpecs == null || labelSpecs.isEmpty()) && (quickText != null || !hasInteractiveParts)) {
            LabelSpec quick = new LabelSpec();
            quick.text = quickText != null ? quickText : elementName;
            quick.x = quickX;
            quick.y = quickY;
            quick.anchor = quickAnchor;
            quick.color = quickColor;
            quick.shadow = quickShadow;
            quick.center = quickCenter == null ? Boolean.TRUE : quickCenter;
            labelSpecs = List.of(quick);
        }

        ModElement modElement = new ModElement(workspace, elementName, ModElementType.GUI);
        GUI gui = new GUI(modElement);
        gui.width = validateDimension("width", width, 176);
        gui.height = validateDimension("height", height, 166);
        gui.type = type != null ? validateGuiType(type) : ((hasEntries(inputSlots) || hasEntries(outputSlots)) ? 1 : 0);
        if (gui.type == 0 && (hasEntries(inputSlots) || hasEntries(outputSlots)))
            throw new IllegalArgumentException("type 0 cannot include inputSlots or outputSlots; omit type or use type 1");
        gui.renderBgLayer = renderBgLayer == null || renderBgLayer;
        if (gui.renderBgLayer && workspace.getFolderManager()
                .getTextureFile(modElement.getRegistryName(), TextureType.SCREEN).isFile())
            throw new IllegalArgumentException("renderBgLayer would overwrite existing screen texture: "
                    + modElement.getRegistryName() + ".png; remove/rename it or set renderBgLayer false");
        gui.doesPauseGame = doesPauseGame != null && doesPauseGame;
        gui.inventoryOffsetX = inventoryOffsetX == null ? 0 : inventoryOffsetX;
        gui.inventoryOffsetY = inventoryOffsetY == null ? 0 : inventoryOffsetY;
        gui.onOpen = procedure(workspace, onOpen, "onOpen", GUI_CONTEXT_DEPENDENCIES);
        gui.onTick = procedure(workspace, onTick, "onTick", GUI_CONTEXT_DEPENDENCIES);
        gui.onClosed = procedure(workspace, onClosed, "onClosed", GUI_CONTEXT_DEPENDENCIES);
        gui.components = new ArrayList<>();
        ComponentNameAllocator guiNames = new ComponentNameAllocator();
        SlotAllocation slots = new SlotAllocation(inputSlots, outputSlots);
        slots.reserveNames(guiNames);
        gui.components.addAll(parseLabels(workspace, labelSpecs, false, guiNames, gui.width, gui.height));
        gui.components.addAll(parseImages(workspace, images, false, gui.width, gui.height));
        gui.components.addAll(parseButtons(workspace, buttons, guiNames));
        gui.components.addAll(parseImageButtons(workspace, imageButtons, guiNames));
        gui.components.addAll(parseInputSlots(workspace, inputSlots, slots));
        gui.components.addAll(parseOutputSlots(workspace, outputSlots, slots));
        gui.components.addAll(parseTextFields(textFields, guiNames));
        gui.components.addAll(parseCheckboxes(workspace, checkboxes, guiNames));

        return storeNewElement(mcreator, modElement, gui, Map.of(
                "width", gui.width,
                "height", gui.height,
                "guiType", gui.type,
                "componentCount", gui.components.size()));
    }

    private static String prepareNewElement(MCreator mcreator, String elementNameInput, ModElementType<?> type) {
        if (elementNameInput == null || elementNameInput.isBlank())
            throw new IllegalArgumentException("elementName must not be empty");
        String elementName = ModElementNameValidation.normalizeAndValidateName(mcreator.getWorkspace(), elementNameInput);
        BridgeElementLifecycle.validateRegistryNameAvailable(mcreator.getWorkspace(), type, elementName);
        return elementName;
    }

    private static Map<String, Object> storeNewElement(MCreator mcreator, ModElement modElement,
            GeneratableElement element, Map<String, Object> extraResult) throws Exception {
        Workspace workspace = mcreator.getWorkspace();
        workspace.addModElement(modElement);
        try {
            String json = mcreator.getModElementManager().generatableElementToJSON(element);
            List<String> jsonValidationNotes = new ArrayList<>();
            BridgeElementLifecycle.GEResult result = BridgeElementLifecycle.deserializeValidateAndStore(
                    mcreator, modElement, json, jsonValidationNotes::add);
            workspace.getHistoryManager().checkpoint("mod_element_added", modElement.getType().getReadableName(),
                    modElement.getName());

            Map<String, Object> response = new LinkedHashMap<>();
            response.put("created", true);
            response.put("elementName", modElement.getName());
            response.put("elementType", modElement.getType().getRegistryName());
            response.putAll(extraResult);
            response.put("validationResults", BridgeElementLifecycle.validationSummary(result.validationResults()));
            if (!jsonValidationNotes.isEmpty())
                response.put("jsonValidationNotes", jsonValidationNotes);
            return response;
        } catch (Exception e) {
            BridgeElementLifecycle.removeNewElementAndRestoreBase(mcreator, modElement, e);
            throw e;
        }
    }

    private static List<GUIComponent> parseLabels(Workspace workspace, @Nullable List<LabelSpec> specs, boolean overlay, ComponentNameAllocator names,
            int guiWidth, int guiHeight) {
        List<GUIComponent> result = new ArrayList<>();
        if (specs == null)
            return result;
        for (int i = 0; i < specs.size(); i++) {
            LabelSpec spec = specs.get(i);
            if (spec == null)
                throw new IllegalArgumentException("labels entries must not be null");
            String text = spec.text == null || spec.text.isBlank() ? (overlay ? "HUD" : "GUI") : spec.text;
            String name = names.unique(spec.name, "label", i);
            boolean xOmitted = spec.x == null;
            boolean yOmitted = spec.y == null;
            int x = xOmitted ? (overlay ? 213 : 140) : spec.x;
            int y = yOmitted ? (overlay ? 10 + i * 10 : 48 + i * 10) : spec.y;
            Color color = parseColor(spec.color, Color.WHITE, "labels[" + i + "].color");
            boolean shadow = spec.shadow == null || spec.shadow;
            Procedure condition = logicReference(workspace, spec.displayCondition, "labels[" + i + "].displayCondition", GUI_CONTEXT_DEPENDENCIES);
            Label label = new Label(name, x, y, new StringProcedure(null, text), color, shadow, condition);
            label.anchorPoint = parseAnchor(spec.anchor, overlay ? GUIComponent.AnchorPoint.TOP_CENTER : null,
                    "labels[" + i + "].anchor");
            int measuredWidth = measureLabelWidth(label, text, workspace);
            if (!overlay && label.anchorPoint != null) {
                applyGuiAnchor(label, workspace, guiWidth, guiHeight, measuredWidth, measureHeight(label, workspace),
                        xOmitted, yOmitted);
            } else if (spec.center != null && spec.center) {
                if (!overlay && xOmitted)
                    label.x = WYSIWYG.W / 2 - measuredWidth / 2;
                else
                    label.x -= measuredWidth / 2;
            }
            result.add(label);
        }
        return result;
    }

    private static List<GUIComponent> parseImages(Workspace workspace, @Nullable List<ImageSpec> specs, boolean overlay,
            int guiWidth, int guiHeight) {
        List<GUIComponent> result = new ArrayList<>();
        if (specs == null)
            return result;
        for (int i = 0; i < specs.size(); i++) {
            ImageSpec spec = specs.get(i);
            if (spec == null)
                throw new IllegalArgumentException("images entries must not be null");
            String texture = requireScreenTexture(workspace, spec.texture, "images[" + i + "].texture");
            boolean xOmitted = spec.x == null;
            boolean yOmitted = spec.y == null;
            int x = xOmitted ? (overlay ? 10 + i * 20 : 140 + i * 20) : spec.x;
            int y = yOmitted ? (overlay ? 10 : 58) : spec.y;
            boolean use1Xscale = spec.use1Xscale == null || spec.use1Xscale;
            Image image = new Image(x, y, texture, use1Xscale,
                    logicReference(workspace, spec.displayCondition, "images[" + i + "].displayCondition", GUI_CONTEXT_DEPENDENCIES));
            image.anchorPoint = parseAnchor(spec.anchor, overlay ? GUIComponent.AnchorPoint.TOP_LEFT : null,
                    "images[" + i + "].anchor");
            int measuredWidth = measureImageWidth(image, workspace);
            if (!overlay && image.anchorPoint != null) {
                applyGuiAnchor(image, workspace, guiWidth, guiHeight, measuredWidth, measureImageHeight(image, workspace),
                        xOmitted, yOmitted);
            } else if (spec.center != null && spec.center && measuredWidth > 0) {
                image.x -= measuredWidth / 2;
            }
            result.add(image);
        }
        return result;
    }

    private static List<GUIComponent> parseButtons(Workspace workspace, @Nullable List<ButtonSpec> specs, ComponentNameAllocator names) {
        List<GUIComponent> result = new ArrayList<>();
        if (specs == null)
            return result;
        for (int i = 0; i < specs.size(); i++) {
            ButtonSpec spec = specs.get(i);
            if (spec == null)
                throw new IllegalArgumentException("buttons entries must not be null");
            String text = spec.text == null || spec.text.isBlank() ? "Button" : spec.text;
            String name = names.unique(spec.name, "button", i);
            Button button = new Button(name, spec.x == null ? 140 : spec.x, spec.y == null ? 76 + i * 24 : spec.y,
                    text, positiveDimension("buttons[" + i + "].width", spec.width, 90),
                    positiveDimension("buttons[" + i + "].height", spec.height, 20),
                    spec.undecorated != null && spec.undecorated,
                    procedure(workspace, spec.onClick, "buttons[" + i + "].onClick", GUI_CONTEXT_DEPENDENCIES),
                    logicReference(workspace, spec.displayCondition, "buttons[" + i + "].displayCondition", GUI_CONTEXT_DEPENDENCIES));
            result.add(button);
        }
        return result;
    }

    private static List<GUIComponent> parseImageButtons(Workspace workspace, @Nullable List<ImageButtonSpec> specs, ComponentNameAllocator names) {
        List<GUIComponent> result = new ArrayList<>();
        if (specs == null)
            return result;
        for (int i = 0; i < specs.size(); i++) {
            ImageButtonSpec spec = specs.get(i);
            if (spec == null)
                throw new IllegalArgumentException("imageButtons entries must not be null");
            String texture = requireScreenTexture(workspace, spec.texture, "imageButtons[" + i + "].texture");
            String hovered = spec.hoveredTexture == null || spec.hoveredTexture.isBlank() ? texture
                    : requireScreenTexture(workspace, spec.hoveredTexture, "imageButtons[" + i + "].hoveredTexture");
            String name = names.unique(spec.name, "imagebutton", i);
            result.add(new ImageButton(name, spec.x == null ? 140 + i * 22 : spec.x,
                    spec.y == null ? 104 : spec.y, texture, hovered,
                    procedure(workspace, spec.onClick, "imageButtons[" + i + "].onClick", GUI_CONTEXT_DEPENDENCIES),
                    logicReference(workspace, spec.displayCondition, "imageButtons[" + i + "].displayCondition", GUI_CONTEXT_DEPENDENCIES)));
        }
        return result;
    }

    private static List<GUIComponent> parseInputSlots(Workspace workspace, @Nullable List<InputSlotSpec> specs,
            SlotAllocation allocation) {
        List<GUIComponent> result = new ArrayList<>();
        if (specs == null)
            return result;
        for (int i = 0; i < specs.size(); i++) {
            InputSlotSpec spec = specs.get(i);
            if (spec == null)
                throw new IllegalArgumentException("inputSlots entries must not be null");
            int id = allocation.inputId(i);
            String normalizedInputLimit = normalizeItemBlockReference(workspace, spec.inputLimit,
                    "inputSlots[" + i + "].inputLimit");
            if (!normalizedInputLimit.isEmpty() && spec.disablePlacement != null && !spec.disablePlacement.isBlank()
                    && !"false".equalsIgnoreCase(spec.disablePlacement.trim()))
                throw new IllegalArgumentException("inputSlots[" + i + "] cannot combine inputLimit with disablePlacement; "
                        + "MCreator's generator lets the placement procedure replace the item filter. "
                        + "Use a placement procedure that performs the item check itself, or omit one of the two settings");
            MItemBlock inputLimit = new MItemBlock(workspace, normalizedInputLimit);
            result.add(new InputSlot(id, spec.x == null ? 150 + i * 20 : spec.x,
                    spec.y == null ? 104 : spec.y,
                    parseColorOrNull(spec.color, "inputSlots[" + i + "].color"),
                    logicProcedure(workspace, spec.disablePickup, "inputSlots[" + i + "].disablePickup", SLOT_CONTEXT_DEPENDENCIES),
                    logicProcedure(workspace, spec.disablePlacement, "inputSlots[" + i + "].disablePlacement", SLOT_PLACEMENT_CONTEXT_DEPENDENCIES),
                    spec.dropItemsWhenNotBound == null || spec.dropItemsWhenNotBound,
                    procedure(workspace, spec.onSlotChanged, "inputSlots[" + i + "].onSlotChanged", SLOT_CONTEXT_DEPENDENCIES),
                    procedure(workspace, spec.onTakenFromSlot, "inputSlots[" + i + "].onTakenFromSlot", SLOT_CONTEXT_DEPENDENCIES),
                    procedure(workspace, spec.onStackTransfer, "inputSlots[" + i + "].onStackTransfer", SLOT_AMOUNT_CONTEXT_DEPENDENCIES), inputLimit));
        }
        return result;
    }

    private static List<GUIComponent> parseOutputSlots(Workspace workspace, @Nullable List<OutputSlotSpec> specs,
            SlotAllocation allocation) {
        List<GUIComponent> result = new ArrayList<>();
        if (specs == null)
            return result;
        for (int i = 0; i < specs.size(); i++) {
            OutputSlotSpec spec = specs.get(i);
            if (spec == null)
                throw new IllegalArgumentException("outputSlots entries must not be null");
            int id = allocation.outputId(i);
            result.add(new OutputSlot(id, spec.x == null ? 250 + i * 20 : spec.x,
                    spec.y == null ? 104 : spec.y,
                    parseColorOrNull(spec.color, "outputSlots[" + i + "].color"),
                    logicProcedure(workspace, spec.disablePickup, "outputSlots[" + i + "].disablePickup", SLOT_CONTEXT_DEPENDENCIES),
                    spec.dropItemsWhenNotBound == null || spec.dropItemsWhenNotBound,
                    procedure(workspace, spec.onSlotChanged, "outputSlots[" + i + "].onSlotChanged", SLOT_CONTEXT_DEPENDENCIES),
                    procedure(workspace, spec.onTakenFromSlot, "outputSlots[" + i + "].onTakenFromSlot", SLOT_AMOUNT_CONTEXT_DEPENDENCIES),
                    procedure(workspace, spec.onStackTransfer, "outputSlots[" + i + "].onStackTransfer", SLOT_AMOUNT_CONTEXT_DEPENDENCIES)));
        }
        return result;
    }

    private static List<GUIComponent> parseTextFields(@Nullable List<TextFieldSpec> specs, ComponentNameAllocator names) {
        List<GUIComponent> result = new ArrayList<>();
        if (specs == null)
            return result;
        for (int i = 0; i < specs.size(); i++) {
            TextFieldSpec spec = specs.get(i);
            if (spec == null)
                throw new IllegalArgumentException("textFields entries must not be null");
            String name = names.unique(spec.name, "textfield", i);
            result.add(new TextField(name, spec.x == null ? 140 : spec.x, spec.y == null ? 132 + i * 22 : spec.y,
                    positiveDimension("textFields[" + i + "].width", spec.width, 100),
                    positiveDimension("textFields[" + i + "].height", spec.height, 18),
                    spec.placeholder == null ? "" : spec.placeholder));
        }
        return result;
    }

    private static List<GUIComponent> parseCheckboxes(Workspace workspace, @Nullable List<CheckboxSpec> specs, ComponentNameAllocator names) {
        List<GUIComponent> result = new ArrayList<>();
        if (specs == null)
            return result;
        for (int i = 0; i < specs.size(); i++) {
            CheckboxSpec spec = specs.get(i);
            if (spec == null)
                throw new IllegalArgumentException("checkboxes entries must not be null");
            String text = spec.text == null || spec.text.isBlank() ? "Enabled" : spec.text;
            String name = names.unique(spec.name, "checkbox", i);
            result.add(new Checkbox(name, spec.x == null ? 140 : spec.x, spec.y == null ? 158 + i * 20 : spec.y,
                    text, logicReference(workspace, spec.isCheckedProcedure, "checkboxes[" + i + "].isCheckedProcedure", GUI_CONTEXT_DEPENDENCIES)));
        }
        return result;
    }

    private static String validatePriority(@Nullable String priority) {
        String value = priority == null || priority.isBlank() ? "NORMAL" : priority.trim().toUpperCase(Locale.ROOT);
        if (!PRIORITIES.contains(value))
            throw new IllegalArgumentException("Invalid priority: " + priority + "; expected one of " + PRIORITIES);
        return value;
    }

    private static String validateOverlayTarget(@Nullable String overlayTarget) {
        String value = overlayTarget == null || overlayTarget.isBlank() ? "Ingame" : overlayTarget.trim();
        Map<String, DataListEntry> screens = DataListLoader.loadDataMap("screens");
        if (screens != null && !screens.isEmpty() && !screens.containsKey(value))
            throw new IllegalArgumentException("Invalid overlayTarget: " + overlayTarget);
        return value;
    }

    private static int validateGuiType(int type) {
        if (type != 0 && type != 1)
            throw new IllegalArgumentException("type must be 0 (without slots) or 1 (with slots)");
        return type;
    }

    private static int validateDimension(String field, @Nullable Integer value, int defaultValue) {
        int result = value == null ? defaultValue : value;
        if (result < 0 || result > 512)
            throw new IllegalArgumentException(field + " must be between 0 and 512");
        return result;
    }

    private static int positiveDimension(String field, @Nullable Integer value, int defaultValue) {
        int result = value == null ? defaultValue : value;
        if (result <= 0)
            throw new IllegalArgumentException(field + " must be positive");
        return result;
    }

    @Nullable private static GUIComponent.AnchorPoint parseAnchor(@Nullable String raw,
            @Nullable GUIComponent.AnchorPoint fallback, String field) {
        if (raw == null || raw.isBlank())
            return fallback;
        try {
            return GUIComponent.AnchorPoint.valueOf(raw.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_"));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid " + field + ": " + raw);
        }
    }

    private static Color parseColor(@Nullable String raw, Color fallback, String field) {
        if (raw == null || raw.isBlank())
            return fallback;
        String value = raw.trim();
        try {
            if (value.startsWith("#")) {
                if (value.length() == 7)
                    return new Color(Integer.parseInt(value.substring(1), 16));
                if (value.length() == 9)
                    return new Color((int) Long.parseLong(value.substring(1), 16), true);
            } else if (value.startsWith("0x")) {
                String hex = value.substring(2);
                return hex.length() <= 6 ? new Color(Integer.parseInt(hex, 16))
                        : new Color((int) Long.parseLong(hex, 16), true);
            } else {
                return new Color(Integer.parseInt(value), false);
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid " + field + ": " + raw);
        }
        throw new IllegalArgumentException("Invalid " + field + ": " + raw);
    }

    @Nullable private static Color parseColorOrNull(@Nullable String raw, String field) {
        return raw == null || raw.isBlank() ? null : parseColor(raw, Color.WHITE, field);
    }

    private static Procedure procedure(Workspace workspace, @Nullable String raw, String field, String providedDependencies) {
        if (raw == null || raw.isBlank())
            return new Procedure(null);
        String name = stripCustomPrefix(raw.trim());
        validateProcedureExists(workspace, name, field);
        validateProcedureDependencies(workspace, name, field, providedDependencies);
        return new Procedure(name);
    }

    private static LogicProcedure logicProcedure(Workspace workspace, @Nullable String raw, String field,
            String providedDependencies) {
        if (raw == null || raw.isBlank())
            return new LogicProcedure(null, false);
        String value = raw.trim();
        if ("true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value))
            return new LogicProcedure(null, Boolean.parseBoolean(value));
        String name = stripCustomPrefix(value);
        validateLogicProcedure(workspace, name, field, providedDependencies);
        return new LogicProcedure(name, false);
    }

    private static Procedure logicReference(Workspace workspace, @Nullable String raw, String field,
            String providedDependencies) {
        if (raw == null || raw.isBlank())
            return new Procedure(null);
        String name = stripCustomPrefix(raw.trim());
        validateLogicProcedure(workspace, name, field, providedDependencies);
        return new Procedure(name);
    }

    private static void validateLogicProcedure(Workspace workspace, String name, String field, String providedDependencies) {
        validateProcedureExists(workspace, name, field);
        String returnType = new Procedure(name).getReturnValueType(workspace);
        if (!"logic".equals(returnType))
            throw new IllegalArgumentException(field + " must reference a logic-returning procedure element: " + name);
        validateProcedureDependencies(workspace, name, field, providedDependencies);
    }

    private static void validateProcedureExists(Workspace workspace, String name, String field) {
        ModElement procedureElement = workspace.getModElementByName(name);
        if (procedureElement == null)
            throw new IllegalArgumentException(field + " references missing procedure element: " + name);
        if (procedureElement.getType() != ModElementType.PROCEDURE)
            throw new IllegalArgumentException(field + " does not reference a procedure element: " + name);
    }

    private static void validateProcedureDependencies(Workspace workspace, String name, String field,
            String providedDependencies) {
        Set<Dependency> provided = new HashSet<>(List.of(Dependency.fromString(providedDependencies)));
        List<String> missing = new ArrayList<>();
        for (Dependency dependency : new Procedure(name).getDependencies(workspace)) {
            if (!provided.contains(dependency))
                missing.add(dependency.name());
        }
        if (!missing.isEmpty())
            throw new IllegalArgumentException(field + " procedure " + name + " requires unavailable dependencies: "
                    + String.join(", ", missing));
    }

    private static String stripCustomPrefix(String value) {
        return value.startsWith(NameMapper.MCREATOR_PREFIX) ? value.substring(NameMapper.MCREATOR_PREFIX.length()) : value;
    }

    private static String normalizeOptionalScreenTexture(Workspace workspace, @Nullable String raw, String field) {
        if (raw == null || raw.isBlank())
            return "";
        return requireScreenTexture(workspace, raw, field);
    }

    private static String requireScreenTexture(Workspace workspace, @Nullable String raw, String field) {
        if (raw == null || raw.isBlank())
            throw new IllegalArgumentException(field + " must not be empty");
        String texture = raw.trim();
        int slash = Math.max(texture.lastIndexOf('/'), texture.lastIndexOf('\\'));
        if (slash >= 0)
            texture = texture.substring(slash + 1);
        if (!texture.toLowerCase(Locale.ROOT).endsWith(".png"))
            texture += ".png";
        File textureFile = workspace.getFolderManager()
                .getTextureFile(FilenameUtilsPatched.removeExtension(texture), TextureType.SCREEN);
        if (!textureFile.isFile())
            throw new IllegalArgumentException(field + " screen texture not found: " + texture);
        return texture;
    }

    private static String normalizeItemBlockReference(Workspace workspace, @Nullable String value, String field) {
        if (value == null || value.isBlank())
            return "";
        String raw = value.trim();
        if (raw.startsWith("TAG:")) {
            String tag = raw.substring(4);
            if (!tag.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
                throw new IllegalArgumentException(field + " invalid tag reference: " + raw);
            return raw;
        }
        if (raw.startsWith("EXTERNAL:"))
            throw new IllegalArgumentException(field + " does not support external item references in GUI input slots: " + raw);
        if (raw.startsWith("CUSTOM:"))
            return canonicalCustomReference(workspace, raw.substring("CUSTOM:".length()), field, raw);
        Map<String, DataListEntry> blocksitems = DataListLoader.loadDataMap("blocksitems");
        if (blocksitems != null && blocksitems.containsKey(raw))
            return validatedInputLimitKey(blocksitems, raw, field, raw);

        int namespaceSeparator = raw.indexOf(':');
        String namespace = namespaceSeparator >= 0 ? raw.substring(0, namespaceSeparator) : null;
        String nameOnly = namespaceSeparator >= 0 ? raw.substring(namespaceSeparator + 1) : raw;
        if ("custom".equalsIgnoreCase(namespace))
            return canonicalCustomReference(workspace, nameOnly, field, raw);
        if (nameOnly.equalsIgnoreCase("air"))
            return "";

        boolean workspaceReferenceAllowed = namespace == null
                || namespace.equalsIgnoreCase(workspace.getWorkspaceSettings().getModID());
        if (workspaceReferenceAllowed) {
            ModElement modElement = findModElementAlias(workspace, nameOnly);
            if (modElement != null) {
                if (isItemOrBlockElement(modElement))
                    return "CUSTOM:" + modElement.getName();
                throw new IllegalArgumentException(field + " custom reference is not an item or block element: " + raw
                        + "; multi-item custom elements require an exact item suffix");
            } else if (namespace != null) {
                throw new IllegalArgumentException(field + " references missing custom element: " + raw);
            }
        }
        if (namespace != null && !"minecraft".equalsIgnoreCase(namespace))
            throw new IllegalArgumentException(field + " does not support external item references in GUI input slots: " + raw);

        String path = nameOnly;
        String upper = path.toUpperCase(Locale.ROOT).replace('.', '_');
        if (blocksitems != null) {
            NameMapper mapper = new NameMapper(workspace, "blocksitems");
            for (String prefix : List.of("Items.", "Blocks.")) {
                for (String key : blocksitems.keySet()) {
                    if (!key.startsWith(prefix))
                        continue;
                    String mappedId = mapper.getMapping(key, 1);
                    if (mappedId != null && !mappedId.startsWith("#") && (path.equalsIgnoreCase(mappedId)
                            || ("minecraft:" + path).equalsIgnoreCase(mappedId)))
                        return validatedInputLimitKey(blocksitems, key, field, raw);
                }
            }
            if (blocksitems.containsKey("Items." + upper))
                return validatedInputLimitKey(blocksitems, "Items." + upper, field, raw);
            if (blocksitems.containsKey("Blocks." + upper))
                return validatedInputLimitKey(blocksitems, "Blocks." + upper, field, raw);
            for (String prefix : List.of("Items.", "Blocks.")) {
                for (Map.Entry<String, DataListEntry> entry : blocksitems.entrySet()) {
                    String key = entry.getKey();
                    if (!key.startsWith(prefix))
                        continue;
                    DataListEntry dataListEntry = entry.getValue();
                    String readable = dataListEntry.getReadableName() == null ? ""
                            : dataListEntry.getReadableName().toLowerCase(Locale.ROOT).replace(' ', '_');
                    if (path.equalsIgnoreCase(dataListEntry.getName()) || path.equalsIgnoreCase(readable)
                            || path.equalsIgnoreCase(key.substring(prefix.length())))
                        return validatedInputLimitKey(blocksitems, key, field, raw);
                }
            }
        }
        throw new IllegalArgumentException(field + " item/block reference not found: " + raw
                + "; use a datalist key, workspace element name, vanilla minecraft: ID, or TAG: reference");
    }

    private static String validatedInputLimitKey(Map<String, DataListEntry> blocksitems, String key, String field,
            String raw) {
        DataListEntry entry = blocksitems.get(key);
        String type = entry == null ? null : entry.getType();
        if (type == null) {
            int subtypeSeparator = key.indexOf('#');
            if (subtypeSeparator >= 0) {
                DataListEntry parent = blocksitems.get(key.substring(0, subtypeSeparator));
                type = parent == null ? null : parent.getType();
            }
        }
        if ("block_without_item".equals(type))
            throw new IllegalArgumentException(field + " references a block without an item form: " + raw + " (" + key
                    + "); choose an item, an item-form block, or a TAG reference");
        return key;
    }

    private static boolean isItemOrBlockElement(ModElement modElement) {
        String bareReference = "CUSTOM:" + modElement.getName();
        return modElement.getMCItems().stream().anyMatch(mcItem -> bareReference.equalsIgnoreCase(mcItem.getName())
                && ("item".equals(mcItem.getType()) || "block".equals(mcItem.getType())));
    }

    private static String canonicalCustomReference(Workspace workspace, String elementName, String field, String raw) {
        String elementPart = elementName;
        String suffix = null;
        int suffixSeparator = elementName.indexOf('.');
        if (suffixSeparator >= 0) {
            elementPart = elementName.substring(0, suffixSeparator);
            suffix = elementName.substring(suffixSeparator + 1);
            if (suffix.isEmpty())
                throw new IllegalArgumentException(field + " has an empty custom item suffix: " + raw);
        }
        ModElement modElement = findModElementAlias(workspace, elementPart);
        if (modElement == null)
            throw new IllegalArgumentException(field + " references missing custom element: " + raw);
        String wanted = "CUSTOM:" + modElement.getName() + (suffix == null ? "" : "." + suffix);
        boolean matchedWrongType = false;
        for (MCItem mcItem : modElement.getMCItems()) {
            if (!wanted.equalsIgnoreCase(mcItem.getName()))
                continue;
            if ("item".equals(mcItem.getType()) || "block".equals(mcItem.getType()))
                return mcItem.getName();
            matchedWrongType = true;
        }
        if (matchedWrongType)
            throw new IllegalArgumentException(field + " custom reference has no item form: " + raw
                    + "; choose an item, an item-form block, or a TAG reference");
        if (suffix != null)
            throw new IllegalArgumentException(field + " references missing custom item suffix: " + raw);
        throw new IllegalArgumentException(field + " custom reference is not an item or block element: " + raw);
    }

    @Nullable private static ModElement findModElementAlias(Workspace workspace, String name) {
        ModElement modElement = workspace.getModElementByName(name);
        if (modElement == null)
            modElement = workspace.getModElementByName(toCamelCase(name));
        return modElement;
    }

    private static String toCamelCase(String value) {
        if (value == null || value.isEmpty())
            return value;
        StringBuilder result = new StringBuilder();
        boolean capitalize = true;
        for (char c : value.toCharArray()) {
            if (c == '_' || c == ' ' || c == '-') {
                capitalize = true;
            } else {
                result.append(capitalize ? Character.toUpperCase(c) : c);
                capitalize = false;
            }
        }
        return result.toString();
    }

    private static final class ComponentNameAllocator {
        private final Set<String> usedNames = new HashSet<>();

        void reserve(String name) {
            usedNames.add(name);
        }

        String unique(@Nullable String requested, String prefix, int index) {
            String base = requested == null || requested.isBlank() ? prefix + index : requested.trim();
            if (!JavaConventions.isValidJavaIdentifier(base) || JavaConventions.isStringReservedJavaWord(base))
                throw new IllegalArgumentException("Invalid GUI component name: " + base);
            String name = base;
            int suffix = 2;
            while (!usedNames.add(name))
                name = base + "_" + suffix++;
            return name;
        }
    }

    private static void applyGuiAnchor(GUIComponent component, Workspace workspace, int guiWidth, int guiHeight,
            int componentWidth, int componentHeight, boolean xOmitted, boolean yOmitted) {
        GUIComponent.AnchorPoint anchor = component.getAnchorPoint();
        if (anchor == null)
            return;
        String anchorName = anchor.name();
        if (xOmitted) {
            int margin = 8;
            int guiX;
            if (anchorName.contains("LEFT")) {
                guiX = margin;
            } else if (anchorName.contains("RIGHT")) {
                guiX = guiWidth - componentWidth - margin;
            } else {
                guiX = (guiWidth - componentWidth) / 2;
            }
            component.x = guiEditorCoordinate(guiX, guiWidth, true);
        }
        if (yOmitted) {
            int margin = 8;
            int guiY;
            if (anchorName.startsWith("BOTTOM")) {
                guiY = guiHeight - componentHeight - margin;
            } else if (anchorName.startsWith("CENTER")) {
                guiY = (guiHeight - componentHeight) / 2;
            } else {
                guiY = margin;
            }
            component.y = guiEditorCoordinate(guiY, guiHeight, false);
        }
    }

    private static int guiEditorCoordinate(int componentCoordinate, int guiSize, boolean horizontal) {
        int editorSize = horizontal ? WYSIWYG.W : WYSIWYG.H;
        return componentCoordinate + (int) Math.ceil((editorSize - guiSize) / 2.0);
    }

    private static int measureImageWidth(Image image, Workspace workspace) {
        return measureImageDimension(image, workspace, true);
    }

    private static int measureImageHeight(Image image, Workspace workspace) {
        return measureImageDimension(image, workspace, false);
    }

    private static int measureImageDimension(Image image, Workspace workspace, boolean width) {
        try {
            File textureFile = workspace.getFolderManager().getTextureFile(
                    FilenameUtilsPatched.removeExtension(image.image), TextureType.SCREEN);
            java.awt.image.BufferedImage buffered = javax.imageio.ImageIO.read(textureFile);
            if (buffered != null) {
                int dimension = width ? buffered.getWidth() : buffered.getHeight();
                return image.use1Xscale ? dimension / 2 : dimension;
            }
        } catch (Exception ignored) {
        }
        try {
            return width ? image.getWidth(workspace) : image.getHeight(workspace);
        } catch (Exception ignored) {
            return -1;
        }
    }

    private static int measureHeight(Label label, Workspace workspace) {
        try {
            int measured = label.getHeight(workspace);
            if (measured > 0)
                return measured;
        } catch (Exception ignored) {
        }
        return 9;
    }

    private static int measureLabelWidth(Label label, String text, Workspace workspace) {
        try {
            int measured = label.getWidth(workspace);
            if (measured > 0)
                return measured;
        } catch (Exception ignored) {
        }
        int width = 0;
        for (char c : text.toCharArray()) {
            if (c == ' ')
                width += 4;
            else if ("iIljft.,:;!'".indexOf(c) >= 0)
                width += 3;
            else
                width += 6;
        }
        return width;
    }

    private static boolean hasEntries(@Nullable List<?> value) {
        return value != null && !value.isEmpty();
    }

    private static final class SlotAllocation {
        private final List<Integer> inputIds = new ArrayList<>();
        private final List<Integer> outputIds = new ArrayList<>();

        SlotAllocation(@Nullable List<InputSlotSpec> inputSlots, @Nullable List<OutputSlotSpec> outputSlots) {
            Set<Integer> reserved = new HashSet<>();
            if (inputSlots != null)
                inputSlots.stream().filter(spec -> spec != null && spec.id != null).forEach(spec -> reserved.add(spec.id));
            if (outputSlots != null)
                outputSlots.stream().filter(spec -> spec != null && spec.id != null).forEach(spec -> reserved.add(spec.id));

            Allocator allocator = new Allocator(reserved);
            if (inputSlots != null) {
                for (int i = 0; i < inputSlots.size(); i++) {
                    InputSlotSpec spec = inputSlots.get(i);
                    inputIds.add(allocator.allocate(spec == null ? null : spec.id, "inputSlots[" + i + "].id"));
                }
            }
            if (outputSlots != null) {
                for (int i = 0; i < outputSlots.size(); i++) {
                    OutputSlotSpec spec = outputSlots.get(i);
                    outputIds.add(allocator.allocate(spec == null ? null : spec.id, "outputSlots[" + i + "].id"));
                }
            }
        }

        int inputId(int index) {
            return inputIds.get(index);
        }

        int outputId(int index) {
            return outputIds.get(index);
        }

        void reserveNames(ComponentNameAllocator names) {
            inputIds.stream().map(id -> "input_slot_" + id).forEach(names::reserve);
            outputIds.stream().map(id -> "output_slot_" + id).forEach(names::reserve);
        }

        private static final class Allocator {
            private final Set<Integer> reserved;
            private final Set<Integer> used = new HashSet<>();
            private int next;

            private Allocator(Set<Integer> reserved) {
                this.reserved = reserved;
            }

            int allocate(@Nullable Integer requested, String field) {
                if (requested != null) {
                    if (requested < 0)
                        throw new IllegalArgumentException(field + " must be nonnegative");
                    if (!used.add(requested))
                        throw new IllegalArgumentException("Duplicate slot id: " + requested);
                    return requested;
                }
                while (reserved.contains(next) || used.contains(next))
                    next++;
                used.add(next);
                return next++;
            }
        }
    }
}
