package com.fallencities.cable;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Guarda los cables que salen de un conector. No tiene tick: solo se envía al cargarse el chunk y cuando cambia. */
public class ConnectorEntity extends BlockEntity {
    public final List<Link> links = new ArrayList<>(3);
    /** Lo que el cliente dibuja para este conector. */
    public Object client;

    public ConnectorEntity(BlockPos p, BlockState s) { super(Cables.CONNECTOR_BE.get(), p, s); }

    public Link find(Link k) { for (Link o : links) if (o.same(k)) return o; return null; }

    void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        Link.load(t, links);
        if (level != null && level.isClientSide) com.fallencities.cable.client.CableClient.changed(this);
    }

    @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t, r);
        if (!links.isEmpty()) t.put("Links", Link.save(links));
    }

    /** Siempre lleva la lista, aunque esté vacía: el cliente descarta los avisos sin datos y seguiría viendo el cable cortado. */
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider r) { CompoundTag t = saveCustomOnly(r); t.put("Links", Link.save(links)); return t; }

    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override public void onLoad() {
        super.onLoad();
        if (level.isClientSide) com.fallencities.cable.client.CableClient.changed(this);
        else if (level instanceof ServerLevel s) Cables.loaded(s, this);
    }

    @Override public void setRemoved() {
        super.setRemoved();
        if (level == null) return;
        if (level.isClientSide) com.fallencities.cable.client.CableClient.removed(this);
        else Cables.unloaded(level, this);
    }
}
