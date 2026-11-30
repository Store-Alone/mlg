package com.example.automlg;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.lwjgl.glfw.GLFW;

public class AutoMlg implements ClientModInitializer {
    private static final float MIN_FALL = 3.0f;

    private boolean enabled = true;
    private boolean placed = false;
    private int ticksSincePlace;
    private int oldSlot;
    private float oldPitch;
    private float oldYaw;
    private BlockPos waterPos;

    @Override
    public void onInitializeClient() {
        KeyBinding toggle = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.automlg.toggle", GLFW.GLFW_KEY_J, "category.automlg"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ClientPlayerEntity player = client.player;
            if (player == null || client.world == null || client.interactionManager == null) {
                placed = false;
                return;
            }
            while (toggle.wasPressed()) {
                enabled = !enabled;
                player.sendMessage(Text.literal("Auto MLG: " + (enabled ? "ON" : "OFF")), true);
            }
            if (placed) {
                pickUp(client, player);
            } else if (enabled) {
                tryPlace(client, player);
            }
        });
    }

    private void tryPlace(MinecraftClient client, ClientPlayerEntity player) {
        if (player.isCreative() || player.isSpectator() || player.getAbilities().flying
                || player.isOnGround() || player.isTouchingWater()
                || player.hasVehicle() || client.currentScreen != null
                || client.world.getDimension().ultrawarm()
                || player.getVelocity().y >= 0) {
            return;
        }
        // fallDistance di-reset saat meluncur, jadi elytra dicek dari kecepatan turun
        boolean gliding = player.isFallFlying();
        if (gliding ? player.getVelocity().y > -0.6 : player.fallDistance <= MIN_FALL) return;

        int slot = findInHotbar(player, Items.WATER_BUCKET);
        if (slot < 0) return;

        Vec3d eye = player.getEyePos();
        Vec3d dir = gliding ? player.getVelocity().normalize() : new Vec3d(0, -1, 0);
        Vec3d end = eye.add(dir.multiply(player.getBlockInteractionRange()));
        BlockHitResult hit = client.world.raycast(new RaycastContext(
                eye, end, RaycastContext.ShapeType.OUTLINE, RaycastContext.FluidHandling.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK || hit.getSide() != Direction.UP) return;

        oldSlot = player.getInventory().selectedSlot;
        oldPitch = player.getPitch();
        oldYaw = player.getYaw();
        waterPos = hit.getBlockPos().up();
        player.getInventory().selectedSlot = slot;
        lookAt(player, hit.getPos());
        client.interactionManager.interactItem(player, Hand.MAIN_HAND);
        placed = true;
        ticksSincePlace = 0;
    }

    private void pickUp(MinecraftClient client, ClientPlayerEntity player) {
        ticksSincePlace++;
        boolean landed = player.isTouchingWater() || player.isOnGround();
        if (landed && ticksSincePlace >= 4 && player.getMainHandStack().isOf(Items.BUCKET)) {
            // bidik air yang tadi ditaro, karena bisa udah kegeser jauh
            lookAt(player, Vec3d.ofCenter(waterPos));
            client.interactionManager.interactItem(player, Hand.MAIN_HAND);
            finish(player);
        } else if (ticksSincePlace > 40) {
            finish(player);
        }
    }

    private void finish(ClientPlayerEntity player) {
        player.getInventory().selectedSlot = oldSlot;
        player.setPitch(oldPitch);
        player.setYaw(oldYaw);
        placed = false;
    }

    private void lookAt(ClientPlayerEntity player, Vec3d target) {
        Vec3d d = target.subtract(player.getEyePos()).normalize();
        player.setPitch((float) Math.toDegrees(Math.asin(-d.y)));
        player.setYaw((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
    }

    private int findInHotbar(ClientPlayerEntity player, Item item) {
        for (int i = 0; i < 9; i++) {
            if (player.getInventory().getStack(i).isOf(item)) return i;
        }
        return -1;
    }
}
