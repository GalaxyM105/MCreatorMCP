package net.mcreator.MCreatorMCP.bridge;

import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.TagElement;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Targeted workspace tag metadata snapshot that preserves unrelated concurrent edits.
 */
final class BridgeTagSnapshot {

    private final Map<TagElement, List<TagElement.Entry>> tagElements;

    private BridgeTagSnapshot(Map<TagElement, List<TagElement.Entry>> tagElements) {
        this.tagElements = tagElements;
    }

    static BridgeTagSnapshot captureForVillagerProfession(Workspace workspace, String professionRegistryName) {
        List<TagElement> managedTags = new ArrayList<>();
        managedTags.add(TagElement.fromString("POINTS_OF_INTEREST:minecraft:acquirable_job_site"));
        for (int level = 1; level <= 5; level++)
            managedTags.add(TagElement.fromString("VILLAGER_TRADES:" + workspace.getWorkspaceSettings().getModID()
                    + ":" + professionRegistryName + "/level_" + level));
        String modid = workspace.getWorkspaceSettings().getModID();
        for (Map.Entry<TagElement, ArrayList<TagElement.Entry>> tag : workspace.getTagElements().entrySet()) {
            if (tag.getValue().isEmpty() && !tag.getKey().getMinecraftNamespace(workspace).equals(modid)
                    && !managedTags.contains(tag.getKey()))
                managedTags.add(tag.getKey());
        }
        return capture(workspace, managedTags);
    }

    static BridgeTagSnapshot capture(Workspace workspace, List<TagElement> tags) {
        Map<TagElement, List<TagElement.Entry>> snapshot = new LinkedHashMap<>();
        for (TagElement tag : tags) {
            List<TagElement.Entry> entries = workspace.getTagElements().get(tag);
            snapshot.put(tag, entries == null ? null : new ArrayList<>(entries));
        }
        return new BridgeTagSnapshot(snapshot);
    }

    void restore(Workspace workspace, Set<String> rollbackOwners) {
        for (Map.Entry<TagElement, List<TagElement.Entry>> snapshotEntry : tagElements.entrySet()) {
            TagElement tag = snapshotEntry.getKey();
            List<TagElement.Entry> before = snapshotEntry.getValue();
            List<TagElement.Entry> current = workspace.getTagElements().get(tag);
            if (current != null)
                current.removeIf(entry -> rollbackOwners.contains(entry.owner()));

            if (before == null) {
                if (current != null && current.isEmpty())
                    workspace.removeTagElement(tag);
                continue;
            }

            List<TagElement.Entry> merged = new ArrayList<>(before);
            if (current != null) {
                for (TagElement.Entry entry : current) {
                    if (!merged.contains(entry))
                        merged.add(entry);
                }
            }
            workspace.getTagElements().put(tag, new ArrayList<>(merged));
        }
        workspace.markDirty();
    }
}
