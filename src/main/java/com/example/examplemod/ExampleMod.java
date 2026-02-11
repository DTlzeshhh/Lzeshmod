package com.example.examplemod;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.LinkedList;
import java.util.Queue;
import java.util.Set;

@Mod(ExampleMod.MODID)
public class ExampleMod {

    public static final String MODID = "examplemod";

    private static KeyMapping ULTIMINE_KEY;

    private static long keyPressStartTime = 0;
    private static boolean ultimineActive = false;

    private static float durabilityBuffer = 0f;
    private static float hungerBuffer = 0f;

    public enum MiningMode {
        SHAPELESS,
        MINING
    }

    private static final MiningMode currentMode = MiningMode.SHAPELESS;

    public ExampleMod() {
        MinecraftForge.EVENT_BUS.register(this);
    }

    // ================= UI RENDER (Forge Bus) =================
    @SubscribeEvent
    public void onRenderOverlay(RenderGuiOverlayEvent.Post event) {

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        GuiGraphics guiGraphics = event.getGuiGraphics();

        String status = ultimineActive ? "§aULTIMINE ON" : "§cULTIMINE OFF";
        String mode = "Mode: " + currentMode;

        guiGraphics.drawString(mc.font, status, 10, 10, 0xFFFFFF);
        guiGraphics.drawString(mc.font, mode, 10, 22, 0xFFFFFF);
    }

    // ================= CLIENT MOD BUS (Key Register Only) =================
    @Mod.EventBusSubscriber(
            modid = ExampleMod.MODID,
            value = Dist.CLIENT,
            bus = Mod.EventBusSubscriber.Bus.MOD
    )
    public static class ClientModEvents {

        @SubscribeEvent
        public static void registerKeys(RegisterKeyMappingsEvent event) {
            ULTIMINE_KEY = new KeyMapping(
                    "key.lzeshmod.ultimine",
                    GLFW.GLFW_KEY_V,
                    "key.categories.lzeshmod"
            );
            event.register(ULTIMINE_KEY);
        }
    }

    // ================= CLIENT TICK (Forge Bus) =================
    @Mod.EventBusSubscriber(
            modid = ExampleMod.MODID,
            value = Dist.CLIENT,
            bus = Mod.EventBusSubscriber.Bus.FORGE
    )
    public static class ClientForgeEvents {

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {

            if (event.phase != TickEvent.Phase.END) return;
            if (ULTIMINE_KEY == null) return;

            if (ULTIMINE_KEY.isDown()) {

                if (keyPressStartTime == 0) {
                    keyPressStartTime = System.currentTimeMillis();
                }

                long heldTime = System.currentTimeMillis() - keyPressStartTime;

                if (heldTime > 600) { // กดค้าง 0.6 วิ
                    ultimineActive = true;
                }

            } else {
                keyPressStartTime = 0;
                ultimineActive = false;
            }
        }
    }

    // ================= BLOCK BREAK =================
    @SubscribeEvent
    public void onBlockBreak(BlockEvent.BreakEvent event) {

        if (event.getPlayer() == null) return;
        if (event.getPlayer().level().isClientSide()) return;
        if (!ultimineActive) return;

        breakConnectedBlocks(event);
    }

    private void breakConnectedBlocks(BlockEvent.BreakEvent event) {

        var level = event.getLevel();
        var player = event.getPlayer();
        var startPos = event.getPos();
        var targetBlock = event.getState().getBlock();

        int maxBlocks = 64;

        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new LinkedList<>();

        queue.add(startPos);
        visited.add(startPos);

        int brokenCount = 0;

        while (!queue.isEmpty() && visited.size() <= maxBlocks) {

            var currentPos = queue.poll();

            if (level.destroyBlock(currentPos, true)) {
                brokenCount++;
            }

            for (Direction direction : Direction.values()) {

                var nextPos = currentPos.relative(direction);

                if (!visited.contains(nextPos)
                        && level.getBlockState(nextPos).is(targetBlock)) {

                    visited.add(nextPos);
                    queue.add(nextPos);
                }
            }
        }

        // ===== 0.1 durability + hunger ต่อบล็อก =====
        durabilityBuffer += brokenCount * 0.1f;
        hungerBuffer += brokenCount * 0.1f;

        int durabilityLoss = (int) durabilityBuffer;
        int hungerLoss = (int) hungerBuffer;

        durabilityBuffer -= durabilityLoss;
        hungerBuffer -= hungerLoss;

        var heldItem = player.getMainHandItem();

        if (!heldItem.isEmpty() && heldItem.isDamageableItem()) {
            heldItem.hurtAndBreak(durabilityLoss, player,
                    p -> p.broadcastBreakEvent(player.getUsedItemHand()));
        }

        player.getFoodData().eat(-hungerLoss, 0.0F);
    }
}
