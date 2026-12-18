package io.github.sparkleeop.grabgui;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.sparkleeop.grabgui.client.GrabGuiController;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.Identifier;

/**
 * Client entrypoint for GrabGUI. Registers settings, key mappings and the tick handler that
 * services key presses. GrabGUI never needs a server-side counterpart.
 */
public final class GrabGuiClient implements ClientModInitializer {
    public static final String MOD_ID = "grabgui";

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));

        FabricLoader loader = FabricLoader.getInstance();
        String version = loader.getModContainer(MOD_ID)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("dev");

        GrabGuiController controller = new GrabGuiController(
                loader.getConfigDir().resolve("grabgui.json"),
                loader.getConfigDir().resolve("grabgui-catalogue.json"),
                loader.getGameDir(),
                version
        );
        controller.load();

        final KeyMapping grabMenuKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.grabgui.grab_menu", InputConstants.KEY_F6, category),
                KeyMappingContext.forScreen((Class) AbstractContainerScreen.class)
        );
        final KeyMapping grabItemKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.grabgui.grab_item", InputConstants.KEY_F7, category),
                KeyMappingContext.ALL
        );
        final KeyMapping openConfigKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.grabgui.open_config", InputConstants.KEY_F8, category),
                KeyMappingContext.IN_GAME
        );

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (grabMenuKey.consumeClick()) {
                controller.grabActiveMenu(client);
            }
            while (grabItemKey.consumeClick()) {
                controller.grabHeldItem(client);
            }
            while (openConfigKey.consumeClick()) {
                controller.openConfigScreen(client);
            }
        });
    }
}
