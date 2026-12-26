package com.example.hunter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MadGodStareTest {
    @Test
    void sustainedMouseMovementOvercomesMaximumCursePullInEitherDirection() {
        for (int direction : new int[] {-1, 1}) {
            float yaw = 0;
            for (int tick = 0; tick < 20; tick++) {
                // Five degrees of normal mouse movement, reduced to 40%.
                yaw += direction * 5.0F * 0.4F;
                yaw = MadGodStare.pullRotation(yaw, 0, 1);
            }
            // Exceeds the distant-hunter acquisition cone (~10 degrees).
            assertTrue(direction * yaw > 10, "Mouse movement must overcome the pull");
        }
    }

    @Test
    void pullIsBoundedAndDoesNotSnapOrOvershoot() {
        assertEquals(1.2F, MadGodStare.pullRotation(0, 90, 1), 0.0001F);
        float nearTarget = MadGodStare.pullRotation(0, 0.5F, 1);
        assertTrue(nearTarget > 0 && nearTarget < 0.5F);
        assertEquals(30, MadGodStare.pullRotation(30, 30, 1));
    }

    @Test
    void yawPullUsesShortestPathAcrossAngleBoundary() {
        assertTrue(MadGodStare.pullRotation(179, -179, 1) > 179);
        assertTrue(MadGodStare.pullRotation(-179, 179, 1) < -179);
    }
}
