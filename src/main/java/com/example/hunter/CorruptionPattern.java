package com.example.hunter;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** All coordinates are in blocks relative to the center of the original rim. */
final class CorruptionPattern {
    interface Boxes {
        void draw(float x, float y, float z, float width, float height, float depth);
    }

    private final List<Spire> spires = new ArrayList<>();
    private final List<Stroke> strokes = new ArrayList<>();
    private final List<Shard> shards = new ArrayList<>();

    CorruptionPattern(long seed) {
        Random random = new Random(seed);
        for (int side = 0; side < 4; side++) {
            boolean alongX = side < 2;
            int sign = side % 2 == 0 ? 1 : -1;
            for (int i = 0; i < 6; i++) {
                float offset = (i - 2.5F) * 2.5F + jitter(random, 0.8F);
                float rim = sign * (7.5F + jitter(random, 0.36F));
                float x = alongX ? rim : offset;
                float z = alongX ? offset : rim;
                float delay = i == 2 ? 0 : random.nextFloat() * 0.36F;
                float width = (1 + random.nextInt(3)) / 16F;
                // Two of the rising lines on each face become anchors for the final branches.
                boolean anchor = i == 2 || i == 3;
                float joint = anchor ? (i == 2 ? 2 : 6) + jitter(random, 1.25F) : 0;
                spires.add(new Spire(x, z, width, 12 + jitter(random, 4), delay,
                    joint, 14 + jitter(random, 9), random.nextFloat()));
                if (anchor) branch(random, alongX, rim, offset, joint);
            }
        }

        // Overlapping, uneven slices form a torn silhouette rather than a solid floating cube.
        for (int i = 0; i < 12; i++) {
            float y = 3.125F + i * 0.25F;
            float span = 5.25F - Math.abs(i - 5.5F) * 0.24F;
            shards.add(new Shard(jitter(random, 0.375F), y, jitter(random, 0.375F),
                span + jitter(random, 0.5F), 0.375F, span + jitter(random, 0.5F), 15 + random.nextInt(6)));
        }
        for (int i = 0; i < 32; i++) {
            float size = 0.25F + random.nextFloat() * 0.875F;
            shards.add(new Shard(jitter(random, 2.6F), 4.5F + jitter(random, 1.8F), jitter(random, 2.6F),
                size, size, size, 18 + random.nextInt(9)));
        }
        scatter(random, 0, 4.5F, 0, 3.75F, 155, 21);
    }

    private void branch(Random random, boolean alongX, float rim, float offset, float joint) {
        float bend = rim * (0.64F + jitter(random, 0.15F));
        float y = 4.5F + jitter(random, 1);
        float start = random.nextInt(5);
        float width = (1 + random.nextInt(3)) / 16F;
        // Trace from the retracting spire to the elbow, turn vertically, then pierce the core.
        horizontal(alongX, rim, bend, joint, offset, width, start, 7);
        float x = alongX ? bend : offset;
        float z = alongX ? offset : bend;
        strokes.add(new Stroke(x, joint, z, 0, y - joint, 0, width, start + 7, 4));
        horizontal(alongX, bend, 0, y, offset, width, start + 11, 8);
        horizontal(!alongX, offset, offset + jitter(random, 3), joint, bend, 0.0625F, start + 8, 5);
        strokes.add(new Stroke(x, y, z, 0, jitter(random, 2.5F), 0, 0.0625F, start + 11, 5));
        for (int i = 0; i < 4; i++) {
            float size = 0.25F + random.nextFloat() * 0.5F;
            shards.add(new Shard(x + jitter(random, 0.375F), y + jitter(random, 0.5F),
                z + jitter(random, 0.375F), size, size, size, start + 11 + i));
        }
        scatter(random, x, y, z, 1.25F, 14, start + 12);
        // Leave torn strips where the horizontal stroke peels off the rising line.
        for (int i = 0; i < 3; i++) {
            float r = rim * (0.78F + jitter(random, 0.16F));
            horizontal(alongX, r, r + jitter(random, 1.8F), joint + jitter(random, 0.45F),
                offset + jitter(random, 0.25F), (1 + random.nextInt(4)) / 16F, start + i + 2, 5);
        }
        scatter(random, alongX ? rim : offset, joint, alongX ? offset : rim, 1, 9, start + 5);
    }

    private void horizontal(boolean alongX, float from, float to, float y, float offset,
            float width, float start, float duration) {
        strokes.add(alongX ? new Stroke(from, y, offset, to - from, 0, 0, width, start, duration)
            : new Stroke(offset, y, from, 0, 0, to - from, width, start, duration));
    }

    private void scatter(Random random, float x, float y, float z, float spread, int count, float start) {
        for (int i = 0; i < count; i++) {
            float size = (1 + random.nextInt(3)) / 16F;
            shards.add(new Shard(x + jitter(random, spread), y + jitter(random, spread * 0.8F),
                z + jitter(random, spread), size, size, size, start + random.nextInt(9)));
        }
    }

    private static float jitter(Random random, float radius) {
        return (2 * random.nextFloat() - 1) * radius;
    }

    static float smooth(float t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    void draw(Boxes boxes, float charge, float revealTicks, float time, boolean detail) {
        for (Spire spire : spires) spire.draw(boxes, charge, revealTicks, time, detail);
        if (revealTicks <= 0) return;
        for (Stroke stroke : strokes) stroke.draw(boxes, revealTicks);
        for (Shard shard : shards) shard.draw(boxes, revealTicks, time, detail);
    }

    // A stepped, opening eye at the build limit. Pure geometry: the pit still drops into the void.
    static void drawEye(Boxes shadow, Boxes blood, Boxes ember, Boxes glint, float age, float time) {
        shadow.draw(0, 0.125F, 0, 16, 0.25F, 16);
        float open = smooth(age / 28);
        if (open == 0) return;
        float pulse = (float) Math.sin(time * Math.PI / 64);
        for (int side = -1; side <= 1; side += 2) {
            for (int step = 0; step < 5; step++) {
                // Twin lids meet at the corners, with barbs rising toward the walls.
                float x = side * (step + 1.5F);
                float z = (3.75F - step * 0.75F) * open;
                for (int lid = -1; lid <= 1; lid += 2) {
                    blood.draw(x, 0.32F, lid * z, 1.5F, 0.125F, 0.55F);
                    blood.draw(x + side * 0.5F, 0.32F, lid * (z - 0.375F * open), 0.5F, 0.125F, 0.8F * open);
                    if (step % 2 == 0) {
                        blood.draw(x, 0.32F, lid * (z + open), 0.32F, 0.125F, 2 * open);
                    }
                }
                ember.draw(x, 0.43F, 0, 1, 0.0625F, (7F - step * 1.5F) * open);
            }
            blood.draw(side * 7, 0.32F, 0, 2, 0.125F, 0.5F);
            blood.draw(0, 0.32F, side * 6, 0.5F, 0.125F, 4 * open);
            blood.draw(0, 0.32F, side * 4, 2.5F, 0.125F, 0.5F);
            glint.draw(side * 1.5F, 0.52F, 0, 0.5F, 0.0625F, 3.5F * open);
        }
        ember.draw(0, 0.43F, 0, 2, 0.0625F, 7 * open);
        shadow.draw(0, 0.61F, 0, 1.35F + 0.35F * pulse, 0.125F, 6 * open);
        glint.draw(-0.4F, 0.75F, -1.4F * open, 0.5F, 0.125F, 0.5F * open);
    }

    private record Spire(float x, float z, float width, float height, float delay,
                         float joint, float depth, float phase) {
        void draw(Boxes boxes, float charge, float reveal, float time, boolean detail) {
            if (charge < delay) return;
            float rise = smooth((charge - delay) / (0.95F - delay));
            float retract = smooth((reveal - delay * 20) / 18);
            boolean anchor = joint > 0;
            if (!anchor && retract >= 1) return;
            float top = (0.25F + height * rise) * (1 - retract) + (joint + phase * 1.5F) * retract;
            float bottom = -1 - depth * smooth((charge - 0.8F) / 0.2F);
            // Some roots stay in the pit; others tear free and hang from the high arms.
            if (joint > 4) bottom += (joint - 0.5F - phase * 3 - bottom) * retract;
            float weight = anchor ? width : width * (1 - retract);
            boxes.draw(x, (bottom + top) / 2, z, weight, top - bottom, weight);

            // Split the rising tip into a stepped barb and a trailing, offset sliver.
            if (retract >= 1) return;
            float cap = weight * 2;
            float tail = (0.2F + phase * 2.5F) * rise * (1 - retract);
            float reach = (phase - 0.5F) * 1.6F * (1 - retract);
            float dx = height > 12 ? reach : 0;
            float dz = height > 12 ? 0 : reach;
            boxes.draw(x + dx / 2, top - tail, z + dz / 2,
                Math.abs(dx) + cap, cap, Math.abs(dz) + cap);
            boxes.draw(x + dx, top - tail * 1.25F, z + dz, cap, tail + cap, cap);
            if (!detail) return;
            for (int i = 0; i < 6; i++) {
                float t = (time / 32 + phase + i / 6F) % 1;
                float size = cap * (0.25F + t * (1 - t));
                boxes.draw(x + (i % 3 - 1) * 0.375F, top * t, z + (i % 2 - 0.5F) * 0.5F,
                    size, size * 2, size);
            }
        }
    }

    private record Stroke(float x, float y, float z, float dx, float dy, float dz,
                          float width, float start, float duration) {
        void draw(Boxes boxes, float age) {
            if (age <= start) return;
            float t = smooth((age - start) / duration);
            boxes.draw(x + dx * t / 2, y + dy * t / 2, z + dz * t / 2,
                Math.abs(dx) * t + width, Math.abs(dy) * t + width, Math.abs(dz) * t + width);
        }
    }

    private record Shard(float x, float y, float z, float w, float h, float d, float start) {
        void draw(Boxes boxes, float age, float time, boolean detail) {
            if (age <= start) return;
            float scale = smooth((age - start) / 7);
            float drift = 0;
            if (w < 0.25F) {
                if (!detail) return;
                // Only loose pixels move; never regenerate or blink out the connected lines.
                drift = Math.round(3 * Math.sin(time * Math.PI / 32 + x * 5 + z * 3)) / 16F;
            }
            boxes.draw(x, y + drift, z, w * scale, h * scale, d * scale);
        }
    }
}
