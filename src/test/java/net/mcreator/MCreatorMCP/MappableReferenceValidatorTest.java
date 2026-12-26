package net.mcreator.MCreatorMCP;

import net.mcreator.element.parts.Sound;
import net.mcreator.workspace.Workspace;
import net.mcreator.workspace.elements.SoundElement;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MappableReferenceValidatorTest {

    @Test
    void customSoundReferencesValidateAgainstWorkspaceSoundElements() throws Exception {
        Workspace workspace = newWorkspace();
        workspace.addSoundElement(new SoundElement("ar_direct_00003", List.of("ar_direct_00003"), "master", null));

        assertTrue(MappableReferenceValidator.isValidReference(new Sound(workspace, "CUSTOM:ar_direct_00003")));
        assertFalse(MappableReferenceValidator.isValidReference(new Sound(workspace, "CUSTOM:missing_sound")));
    }

    @Test
    void dottedCustomSoundNamesAreNotTruncatedAsModElementSuffixes() throws Exception {
        Workspace workspace = newWorkspace();
        workspace.addSoundElement(new SoundElement("ambient/bridge-tone.v2", List.of("ambient/bridge-tone.v2"), "master", null));

        assertTrue(MappableReferenceValidator.isValidReference(new Sound(workspace, "CUSTOM:ambient/bridge-tone.v2")));
    }

    @Test
    void customSoundValidationFailsClosedWithoutWorkspace() {
        Sound sound = new Sound(newWorkspaceUnchecked(), "CUSTOM:ar_direct_00003");
        sound.setWorkspace(null);

        assertFalse(MappableReferenceValidator.isValidReference(sound));
    }

    private static Workspace newWorkspace() throws Exception {
        Constructor<Workspace> constructor = Workspace.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        return constructor.newInstance();
    }

    private static Workspace newWorkspaceUnchecked() {
        try {
            return newWorkspace();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
