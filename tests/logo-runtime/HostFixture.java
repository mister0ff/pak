package org.levimc.launcher.core.mods.inbuilt.overlay;

import android.content.Context;

/** Stand-in for the game window. Theme, toggle, preferences and geometry come from the tagged launcher. */
public final class HostFixture {
    private final ModMenuPreferences preferences;
    public int rebuilds;

    public HostFixture(Context context) { preferences = new ModMenuPreferences(context); }
    private void rebuildAppearance() { rebuilds++; }
    public int[] colors(int index, boolean dark) { return ModMenuTheme.colors(index, dark).clone(); }
}
