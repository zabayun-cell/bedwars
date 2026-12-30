package dev.unexpected.client;

import dev.unexpected.ModContent;
import dev.unexpected.entity.Kind;
import dev.unexpected.net.Payloads;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.gui.GuiGraphics;

public final class UnexpectedClient implements ClientModInitializer {
    private int tint;
    private int tintTicks;
    private int scareTicks;

    @Override
    public void onInitializeClient() {
        for (Kind kind : Kind.values()) {
            EntityModelLayerRegistry.registerModelLayer(ApparitionRenderer.layer(kind),
                    () -> ApparitionRenderer.model(kind));
            EntityRendererRegistry.register(ModContent.ENTITIES.get(kind),
                    context -> new ApparitionRenderer(context, kind));
        }
        ClientPlayNetworking.registerGlobalReceiver(Payloads.Screen.TYPE, (payload, context) -> {
            if (payload.type() == Payloads.JUMPSCARE) {
                scareTicks = payload.value();
            } else {
                tint = payload.value();
                tintTicks = payload.ticks();
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (scareTicks > 0) {
                scareTicks--;
            }
            if (tintTicks > 0) {
                tintTicks--;
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            tintTicks = 0;
            scareTicks = 0;
        });
        HudElementRegistry.addLast(ModContent.id("overlay"), (graphics, delta) -> {
            if (tintTicks > 0 && tint != 0) {
                graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), tint);
            }
            if (scareTicks > 0) {
                face(graphics);
            }
        });
    }

    /** Wajah jumpscare digambar dengan persegi, tanpa aset luar. */
    private static void face(GuiGraphics g) {
        int w = g.guiWidth(), h = g.guiHeight(), u = Math.max(1, h / 16);
        int x = w / 2, y = h / 2;
        g.fill(0, 0, w, h, 0xC0000000);
        g.fill(x - 6 * u, y - 7 * u, x + 6 * u, y + 7 * u, 0xFF141218);
        g.fill(x - 4 * u, y - 3 * u, x - u, y - u, 0xFFFFFFFF);
        g.fill(x + u, y - 3 * u, x + 4 * u, y - u, 0xFFFFFFFF);
        g.fill(x - 3 * u, y + u, x + 3 * u, y + 5 * u, 0xFF000000);
    }
}
