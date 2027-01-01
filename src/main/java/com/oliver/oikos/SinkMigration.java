package com.oliver.oikos;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import java.util.Map;

/** Collapse the two legacy basin halves to a single owner at the same world-space centre. */
public final class SinkMigration {
    private static final Map<String, String> SINKS = Map.of(
            "oikos:modern_large_sink", "oikos:modern_sink",
            "oikos:georgian_large_sink", "oikos:georgian_sink",
            "oikos:gothic_large_sink", "oikos:gothic_sink");

    private SinkMigration() {}

    static void register() {
        SINKS.forEach((oldName, newName) -> {
            var from = Identifier.parse(oldName);
            var to = Identifier.parse(newName);
            ((net.fabricmc.fabric.api.event.registry.FabricRegistry) BuiltInRegistries.BLOCK).addAlias(from, to);
            ((net.fabricmc.fabric.api.event.registry.FabricRegistry) BuiltInRegistries.ITEM).addAlias(from, to);
        });
    }

    public static CompoundTag upgrade(CompoundTag original) {
        String id = original.getStringOr("Name", "");
        if (!id.startsWith("oikos:")) return original;
        String replacement = SINKS.get(id);
        if (replacement == null && !SINKS.containsValue(id)) return original;
        var prior = original.getCompoundOrEmpty("Properties");
        if (replacement == null && !prior.contains("secondary")) return original;
        if ("true".equals(prior.getStringOr("secondary", ""))) {
            var empty = new CompoundTag();
            empty.putString("Name", "minecraft:air");
            return empty;
        }
        var result = original.copy();
        var properties = result.getCompoundOrEmpty("Properties");
        properties.remove("secondary");
        if (replacement != null) {
            result.putString("Name", replacement);
            properties.putString("large", "true");
        }
        if ("true".equals(properties.getStringOr("large", ""))) properties.putString("offset", "right");
        result.put("Properties", properties);
        return result;
    }

    public static Codec<BlockState> wrap(Codec<BlockState> source) {
        return new Codec<>() {
            @Override
            public <T> DataResult<T> encode(BlockState state, DynamicOps<T> ops, T prefix) {
                return source.encode(state, ops, prefix);
            }

            @Override
            @SuppressWarnings("unchecked")
            public <T> DataResult<Pair<BlockState, T>> decode(DynamicOps<T> ops, T input) {
                // NBT in, NBT out. Leave JSON, compressed and packet formats alone.
                return source.decode(ops, input instanceof CompoundTag tag ? (T) upgrade(tag) : input);
            }
        };
    }
}
