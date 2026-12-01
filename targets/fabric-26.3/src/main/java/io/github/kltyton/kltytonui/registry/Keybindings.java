package io.github.kltyton.kltytonui.registry;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.kltyton.kltytonui.KltytonUI;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public final class Keybindings {
    private static final KeyMapping.Category CATEGORY =
            new KeyMapping.Category(Identifier.fromNamespaceAndPath(KltytonUI.MODID, "kltytonui"));

    public static final KeyMapping RELEASE_MOUSE = new KeyMapping("key.kltytonui.release_mouse", InputConstants.Type.KEYBOARD, InputConstants.KEY_LALT, CATEGORY);
    public static final KeyMapping RELOAD = new KeyMapping("key.kltytonui.reload", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), CATEGORY);
    public static final KeyMapping DEV_TOOLS = new KeyMapping("key.kltytonui.dev_tools", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), CATEGORY);
    public static final KeyMapping RESOURCE_MANAGER = new KeyMapping("key.kltytonui.resource_manager", InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), CATEGORY);
    private Keybindings() { }
}
