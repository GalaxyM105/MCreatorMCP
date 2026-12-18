package @PACKAGE@.customfishing;
// MCreatorMCP managed custom fishing runtime v1

import javax.annotation.Nullable;

public interface CustomFishingHookAccess {
	void mcp$setCustomFishingConfig(CustomFishingConfig config);

	@Nullable CustomFishingConfig mcp$getCustomFishingConfig();
}
