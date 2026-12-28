package com.fallencities;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

/**
 * Dentro de las backrooms no suena nada que no haga quien está allí: ni música, ni ambiente, ni cuevas, ni lo que
 * venga de fuera. Solo se carga en el cliente.
 */
@EventBusSubscriber(modid = FallenCities.ID, value = Dist.CLIENT)
final class BackroomsSilence {
    private static boolean inside;

    /** ¿Está esa posición entre la moqueta y el techo de unas backrooms? Mira también al lado, por si alguien abre un hueco. */
    private static boolean within(ClientLevel l, double x, double y, double z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int k = 0; k < 5; k++) {
            double px = x + (k == 1 ? 2 : k == 2 ? -2 : 0), pz = z + (k == 3 ? 2 : k == 4 ? -2 : 0);
            boolean below = false, above = false;
            for (int dy = -5; dy <= 5; dy++) if (BackroomsBlocks.marks(l.getBlockState(p.set(px, y + dy, pz)))) { if (dy <= 0) below = true; if (dy >= 0) above = true; }
            if (below && above) return true;
        }
        return false;
    }

    private static boolean always(SoundSource s) { return s == SoundSource.MUSIC || s == SoundSource.AMBIENT || s == SoundSource.WEATHER; }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        boolean now = mc.level != null && mc.player != null && within(mc.level, mc.player.getX(), mc.player.getEyeY(), mc.player.getZ());
        if (now && !inside) { // corta lo que ya sonaba al entrar
            mc.getMusicManager().stopPlaying();
            mc.getSoundManager().stop(null, SoundSource.MUSIC);
            mc.getSoundManager().stop(null, SoundSource.AMBIENT);
            mc.getSoundManager().stop(null, SoundSource.WEATHER);
        }
        inside = now;
    }

    @SubscribeEvent
    static void play(PlaySoundEvent e) {
        SoundInstance s = e.getSound();
        ClientLevel l = Minecraft.getInstance().level;
        if (!inside || s == null || l == null) return;
        // la interfaz va pegada al oyente y se deja; del resto del mundo, solo lo que suena aquí dentro
        if (always(s.getSource()) || !s.isRelative() && s.getSource() != SoundSource.PLAYERS && s.getSource() != SoundSource.VOICE && !within(l, s.getX(), s.getY(), s.getZ()))
            e.setSound(null);
    }

    private BackroomsSilence() {}
}
