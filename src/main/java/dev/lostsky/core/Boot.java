package dev.lostsky.core;

import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

// runs before any client initializer, so Mod Menu's config is already updated when it loads
public class Boot implements PreLaunchEntrypoint {
    @Override
    public void onPreLaunch() {
        Core.hideFromModMenu();
    }
}
