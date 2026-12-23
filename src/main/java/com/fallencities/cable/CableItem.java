package com.fallencities.cable;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Clic en un conector y luego en otro: tiende un cable. Agachado, olvida el primero. */
public class CableItem extends Item {
    public CableItem(Properties p) { super(p); }

    @Override public InteractionResult useOn(UseOnContext c) {
        Level l = c.getLevel();
        Player p = c.getPlayer();
        if (p == null) return InteractionResult.PASS;
        ItemStack i = c.getItemInHand();
        if (p.isSecondaryUseActive()) return forget(l, p, i) ? InteractionResult.sidedSuccess(l.isClientSide) : InteractionResult.PASS;
        BlockPos at = c.getClickedPos();
        if (!(l.getBlockEntity(at) instanceof ConnectorEntity b)) return InteractionResult.PASS;
        if (!(l instanceof ServerLevel s)) return InteractionResult.SUCCESS;
        GlobalPos from = i.get(Cables.FROM.get());
        if (from == null || from.dimension() != l.dimension() || !l.isLoaded(from.pos()) || !(l.getBlockEntity(from.pos()) instanceof ConnectorEntity a)) {
            i.set(Cables.FROM.get(), GlobalPos.of(l.dimension(), at));
            say(p, "first");
            l.playSound(null, at, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, .6f, 1.4f);
            return InteractionResult.CONSUME;
        }
        if (a == b) { forget(l, p, i); return InteractionResult.CONSUME; }
        String no = Cables.tie(s, a, b);
        if (no != null) { p.displayClientMessage(Component.translatable("fallencities.cable." + no, com.fallencities.FCConfig.CABLE_MAX.get()).withStyle(ChatFormatting.RED), true); return InteractionResult.CONSUME; }
        i.remove(Cables.FROM.get());
        i.consume(1, p);
        say(p, "tied");
        return InteractionResult.CONSUME;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand h) {
        ItemStack i = p.getItemInHand(h);
        return p.isSecondaryUseActive() && forget(l, p, i) ? InteractionResultHolder.sidedSuccess(i, l.isClientSide) : InteractionResultHolder.pass(i);
    }

    private static boolean forget(Level l, Player p, ItemStack i) {
        if (!i.has(Cables.FROM.get())) return false;
        if (!l.isClientSide) { i.remove(Cables.FROM.get()); say(p, "cancel"); }
        return true;
    }

    private static void say(Player p, String k) { p.displayClientMessage(Component.translatable("fallencities.cable." + k), true); }

    @Override public void appendHoverText(ItemStack i, TooltipContext c, java.util.List<Component> t, TooltipFlag f) { t.add(Component.translatable("fallencities.cable.tip").withStyle(ChatFormatting.GRAY)); }
}
