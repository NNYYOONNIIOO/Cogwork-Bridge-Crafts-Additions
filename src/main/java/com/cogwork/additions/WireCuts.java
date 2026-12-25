package com.cogwork.additions;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** A disconnected, unloaded far end must not drop the same wire a second time. */
public final class WireCuts extends WorldSavedData {
    private static final String NAME = Additions.ID + "_wire_cuts";
    private final Set<UUID> pending = new HashSet<>();

    public WireCuts(String name) {
        super(name);
    }

    static WireCuts get(World world) {
        MapStorage storage = world.getPerWorldStorage();
        if (storage == null) return null;
        WireCuts data = (WireCuts) storage.getOrLoadData(WireCuts.class, NAME);
        if (data == null) {
            data = new WireCuts(NAME);
            storage.setData(NAME, data);
        }
        return data;
    }

    void defer(UUID id) {
        if (pending.add(id)) markDirty();
    }

    boolean consume(UUID id) {
        if (!pending.remove(id)) return false;
        markDirty();
        return true;
    }

    @Override
    public void readFromNBT(NBTTagCompound n) {
        pending.clear();
        NBTTagList list = n.getTagList("Pending", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            if (entry.hasUniqueId("Link")) pending.add(entry.getUniqueId("Link"));
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound n) {
        NBTTagList list = new NBTTagList();
        for (UUID id : pending) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setUniqueId("Link", id);
            list.appendTag(entry);
        }
        n.setTag("Pending", list);
        return n;
    }
}
