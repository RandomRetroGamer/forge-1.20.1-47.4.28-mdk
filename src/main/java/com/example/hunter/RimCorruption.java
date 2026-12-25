package com.example.hunter;

import java.util.Random;

/** Small fragments rooted in a block face, centered at the origin with +Y pointing out. */
final class RimCorruption {
    private static final float PIXEL = 1 / 16F;
    static final int LIFETIME = 36;

    static void crust(Random random, boolean top, CorruptionPattern.Boxes surface) {
        CorruptionPattern.Boxes boxes = random.nextBoolean() ? surface
            : (x, y, z, w, h, d) -> surface.draw(z, y, x, d, h, w);
        // Offset, overlapping plates break up the grid. Keep the deep shaft walls lighter.
        float x = (random.nextInt(7) - 3) * PIXEL;
        float z = (random.nextInt(7) - 3) * PIXEL;
        float h = (1 + random.nextInt(top ? 4 : 2)) * PIXEL;
        boxes.draw(x, h / 2, z, (9 + random.nextInt(6)) * PIXEL, h, (7 + random.nextInt(6)) * PIXEL);
        if (!top && random.nextInt(3) != 0) return;
        boxes.draw(-x, PIXEL, -z, (6 + random.nextInt(7)) * PIXEL, 2 * PIXEL, 5 * PIXEL);

        // Let a few hooks break the silhouette without making a row of matching spikes.
        float sign = random.nextBoolean() ? 1 : -1;
        float tip = h + (2 + random.nextInt(5)) * PIXEL;
        if (random.nextBoolean()) {
            float length = (3 + random.nextInt(6)) * PIXEL;
            float elbow = tip - PIXEL;
            boxes.draw(x, (h + tip) / 2, z, PIXEL, tip - h, PIXEL);
            boxes.draw(x + sign * length / 4, elbow, z, length + PIXEL, PIXEL, PIXEL);
            boxes.draw(x + sign * length / 2, elbow, z, 3 * PIXEL, 2 * PIXEL, 3 * PIXEL);
        }
        boxes.draw(x + sign * 2 * PIXEL, tip + PIXEL, z - 2 * PIXEL, PIXEL, PIXEL, PIXEL);
        if (top) {
            boxes.draw(x - sign * 3 * PIXEL, h + PIXEL, z, 4 * PIXEL, 3 * PIXEL, 3 * PIXEL);
            boxes.draw(x - sign * 5 * PIXEL, tip, z + PIXEL, PIXEL, PIXEL, PIXEL);
        }
    }

    static void sprout(CorruptionPattern.Boxes boxes, float age, float height, float reach) {
        // Ink pushes through the crust, branches, then breaks into loose rising pixels.
        float rise = CorruptionPattern.smooth(age / 12);
        float fork = CorruptionPattern.smooth((age - 6) / 10);
        float release = CorruptionPattern.smooth((age - 19) / 17);
        float width = PIXEL * 0.65F * (1 - release);
        float y = height * rise;
        float end = reach * fork;
        if (width > 0 && y > 0) {
            boxes.draw(0, y / 2, 0, width, y, width);
            float joint = y * 0.78F;
            boxes.draw(end / 3, joint, 0, Math.abs(end) * 1.4F + width, width, width);
            boxes.draw(end, joint, 0, width, width + fork * y * 0.35F, width);
            boxes.draw(end * 0.65F, joint, 0, width * 4, width * 3, width * 3);
            boxes.draw(end * 0.4F, joint + width * 1.5F, width, width * 3, width * 2, width * 2);
            boxes.draw(0, y * 0.65F, -end / 3, width, width, Math.abs(end) * 2 / 3 + width);
        }
        for (int i = 0; i < 5; i++) {
            float t = (age - i * 2) / (LIFETIME - i * 2);
            if (t <= 0 || t >= 1) continue;
            float size = PIXEL * (i % 2 == 0 ? 1 : 0.6F) * (1 - t * t);
            float lift = Math.round(t * (height + 0.375F) * 32) / 32F;
            boxes.draw(end * (i - 1) / 3, lift, (i % 3 - 1) * 2 * PIXEL, size, size, size);
        }
    }
}
