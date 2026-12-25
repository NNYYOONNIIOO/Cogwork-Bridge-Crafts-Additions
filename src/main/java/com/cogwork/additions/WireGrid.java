package com.cogwork.additions;

import java.util.*;

/** Directed search: relay input and output are different buses. Walk each at most once. */
final class WireGrid {
    private static final class Path {
        final GridTile tile;
        final int port;
        final Path prev;
        final GridTile.Link forward, back;

        Path(GridTile t, int port, Path prev, GridTile.Link out, GridTile.Link back) {
            tile = t;
            this.port = port;
            this.prev = prev;
            forward = out;
            this.back = back;
        }

        int capacity(long now, int limit) {
            for (Path p = this; p.prev != null; p = p.prev)
                if (p.forward != null)
                    limit =
                            Math.min(
                                    limit,
                                    Math.min(p.forward.remaining(now), p.back.remaining(now)));
            return limit;
        }

        void debit(long now, int amount) {
            for (Path p = this; p.prev != null; p = p.prev)
                if (p.forward != null) {
                    p.forward.spend(now, amount);
                    p.back.spend(now, amount);
                }
        }
    }

    static void distribute(GridTile source, long now) {
        distribute(
                source,
                now,
                p -> GridTile.node(source.getWorld(), p),
                r -> r.getWorld().isBlockPowered(r.getPos()));
    }

    static void distribute(
            GridTile source,
            long now,
            java.util.function.Function<net.minecraft.util.math.BlockPos, GridTile> lookup,
            java.util.function.Predicate<GridTile> powered) {
        ArrayDeque<Path> q = new ArrayDeque<>();
        Map<GridTile, Integer> seen = new IdentityHashMap<>();
        q.add(new Path(source, 0, null, null, null));
        while (!q.isEmpty() && source.power.extractEnergy(1, true) > 0) {
            Path path = q.removeFirst();
            GridTile node = path.tile;
            int mask = 1 << path.port, prior = seen.getOrDefault(node, 0);
            if ((prior & mask) != 0) continue;
            seen.put(node, prior | mask);
            if (node.kind == Kind.REDSTONE_RELAY && path.port == 0 && powered.test(node))
                q.addLast(new Path(node, 1, path, null, null));
            if (node != source && node.kind.connector()) {
                int demand = node.mode == 2 ? node.kind.rate() : 0;
                if (node.kind == Kind.SMALL_LIGHT_CONNECTOR)
                    demand =
                            Math.max(
                                    demand,
                                    Math.max(
                                            0,
                                            2 * Settings.lightCost - node.power.getEnergyStored()));
                if (demand > 0) {
                    int sent = Power.send(source.power, node.power, path.capacity(now, demand));
                    if (sent > 0) path.debit(now, sent);
                }
            }
            for (GridTile.Link link : node.links.values()) {
                if (link.local != path.port || link.remaining(now) <= 0) continue;
                GridTile other = lookup.apply(link.to);
                if (other == null || (seen.getOrDefault(other, 0) & (1 << link.remote)) != 0)
                    continue;
                GridTile.Link back = other.links.get(node.getPos());
                if (back != null
                        && back.id.equals(link.id)
                        && back.wire == link.wire
                        && back.remote == link.local
                        && back.local == link.remote
                        && back.remaining(now) > 0)
                    q.addLast(new Path(other, link.remote, path, link, back));
            }
        }
    }
}
