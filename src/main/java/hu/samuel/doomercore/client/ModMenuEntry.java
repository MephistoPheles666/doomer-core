package hu.samuel.doomercore.client;

import com.terraformersmc.modmenu.api.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;

public final class ModMenuEntry implements ModMenuApi {
    @Override public ConfigScreenFactory<Screen> getModConfigScreenFactory() {
        return parent -> new KeyBindsScreen(parent, Minecraft.getInstance().options);
    }
}
