package net.mcreator.MCreatorMCP;

import net.mcreator.element.parts.Sound;
import net.mcreator.generator.mapping.MappableElement;
import net.mcreator.generator.mapping.NameMapper;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.SoundElement;

/**
 * Validation helpers for mappable element types whose CUSTOM: entries are not mod elements.
 */
public final class MappableReferenceValidator {

    private MappableReferenceValidator() {
    }

    public static boolean isValidReference(MappableElement element) {
        if (element instanceof Sound sound && sound.getUnmappedValue() != null
                && sound.getUnmappedValue().startsWith(NameMapper.MCREATOR_PREFIX)) {
            Workspace workspace = sound.getWorkspace();
            if (workspace == null) {
                return false;
            }
            String soundName = sound.getUnmappedValue().substring(NameMapper.MCREATOR_PREFIX.length());
            for (SoundElement soundElement : workspace.getSoundElements()) {
                if (soundElement.getName().equals(soundName)) {
                    return true;
                }
            }
            return false;
        }
        return element.isValidReference();
    }
}
