package net.mcreator.MCreatorMCP;

import net.mcreator.element.parts.Sound;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.SoundElement;
import net.mcreator.workspace.settings.WorkspaceSettings;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MappableReferenceValidatorTest {

    @Test
    void customSoundReferencesValidateAgainstWorkspaceSoundElements() {
        Workspace workspace = newWorkspace();
        workspace.addSoundElement(new SoundElement("ar_direct_00003", List.of("ar_direct_00003"), "master", null));

        assertTrue(MappableReferenceValidator.isValidReference(new Sound(workspace, "CUSTOM:ar_direct_00003")));
        assertFalse(MappableReferenceValidator.isValidReference(new Sound(workspace, "CUSTOM:missing_sound")));
    }

    @Test
    void dottedCustomSoundNamesAreNotTruncatedAsModElementSuffixes() {
        Workspace workspace = newWorkspace();
        workspace.addSoundElement(new SoundElement("ambient/bridge-tone.v2", List.of("ambient/bridge-tone.v2"), "master", null));

        assertTrue(MappableReferenceValidator.isValidReference(new Sound(workspace, "CUSTOM:ambient/bridge-tone.v2")));
    }

    @Test
    void customSoundValidationFailsClosedWithoutWorkspace() {
        Sound sound = new Sound(newWorkspace(), "CUSTOM:ar_direct_00003");
        sound.setWorkspace(null);

        assertFalse(MappableReferenceValidator.isValidReference(sound));
    }

    private static Workspace newWorkspace() {
        return new TestWorkspace();
    }

    private static class TestWorkspace extends Workspace {
        TestWorkspace() {
            super(new WorkspaceSettings("test"));
        }
    }
}
