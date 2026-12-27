package dev.xbowcart;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/** Press the key while looking at the top of a block: rail, TNT cart, fire, shoot. All in one tick. */
public class XbowCart implements ClientModInitializer {
    private KeyMapping key;

    @Override
    public void onInitializeClient() {
        key = KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.xbowcart.fire", InputConstants.KEY_V, KeyMapping.Category.MISC));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.consumeClick()) {
                run(client);
            }
        });
    }

    private void run(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null || client.level == null || client.gameMode == null) return;

        if (!(client.hitResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK
                || hit.getDirection() != Direction.UP) {
            tell(player, "Look at the top of a block");
            return;
        }

        int rail = find(player, s -> s.is(ItemTags.RAILS));
        int cart = find(player, s -> s.is(Items.TNT_MINECART));
        int flint = find(player, s -> s.is(Items.FLINT_AND_STEEL));
        int bow = find(player, s -> s.is(Items.CROSSBOW) && CrossbowItem.isCharged(s));
        if (rail < 0 || cart < 0 || flint < 0 || bow < 0) {
            tell(player, "Hotbar needs: rail, TNT cart, flint and steel, LOADED crossbow");
            return;
        }

        BlockPos ground = hit.getBlockPos();
        BlockPos railPos = ground.above();

        // Walk back along the aim line to find the block the arrow crosses just before the cart.
        Vec3 aim = hit.getLocation();
        Vec3 back = player.getEyePosition().subtract(aim).normalize();
        BlockPos firePos = railPos;
        for (double t = 0.05; t < 6 && firePos.equals(railPos); t += 0.05) {
            firePos = BlockPos.containing(aim.add(back.scale(t)));
        }

        if (firePos.equals(railPos) || firePos.getY() != railPos.getY()
                || firePos.equals(player.blockPosition())) {
            tell(player, "Aim a bit farther away");
            return;
        }
        if (!client.level.getBlockState(railPos).canBeReplaced()
                || !client.level.getBlockState(firePos).isAir()) {
            tell(player, "Not enough room");
            return;
        }

        int previous = player.getInventory().getSelectedSlot();
        if (useOn(client, rail, ground)) {
            if (useOn(client, cart, railPos) && useOn(client, flint, firePos.below())) {
                player.getInventory().setSelectedSlot(bow);
                client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
            }
        }
        player.getInventory().setSelectedSlot(previous);
    }

    /** Right-clicks the top face of a block with the item in the given hotbar slot. */
    private boolean useOn(Minecraft client, int slot, BlockPos pos) {
        client.player.getInventory().setSelectedSlot(slot);
        Vec3 top = Vec3.atCenterOf(pos).add(0, 0.5, 0);
        BlockHitResult hit = new BlockHitResult(top, Direction.UP, pos, false);
        return client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND, hit).consumesAction();
    }

    private static int find(LocalPlayer player, Predicate<ItemStack> match) {
        for (int i = 0; i < 9; i++) {
            if (match.test(player.getInventory().getItem(i))) return i;
        }
        return -1;
    }

    private static void tell(LocalPlayer player, String message) {
        player.displayClientMessage(Component.literal(message), true);
    }
}
