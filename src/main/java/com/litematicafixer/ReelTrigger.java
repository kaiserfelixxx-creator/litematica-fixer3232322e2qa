package com.litematicafixer;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.network.chat.Component;

public final class LitematicaFixer implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> AutoFisher.INSTANCE.tick());

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommandManager.literal("lfix")
                    .executes(ctx -> {
                        AutoFisher.INSTANCE.toggle();
                        return 1;
                    })
                    .then(ClientCommandManager.literal("lead")
                            .then(ClientCommandManager.argument("ms", IntegerArgumentType.integer(0, 500))
                                    .executes(ctx -> {
                                        int ms = IntegerArgumentType.getInteger(ctx, "ms");
                                        AutoFisher.INSTANCE.setLeadMs(ms);
                                        ctx.getSource().sendFeedback(Component.literal("Litematica fixer: lead = " + ms + " ms"));
                                        return 1;
                                    })))
                    .then(ClientCommandManager.literal("status")
                            .executes(ctx -> {
                                ctx.getSource().sendFeedback(Component.literal("Litematica fixer: "
                                        + (AutoFisher.INSTANCE.isEnabled() ? "ON" : "OFF")
                                        + ", lead " + AutoFisher.INSTANCE.getLeadMs() + " ms"));
                                return 1;
                            })));
        });
    }
}
