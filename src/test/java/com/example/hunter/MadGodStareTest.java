package com.example.hunter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MadGodStareTest {
    @Test
    void ordinaryMouseMovementCannotShakeOffTheCurse() {
        for (int direction : new int[] {-1, 1}) {
            float yaw = 0;
            double effort = 0;
            for (int tick = 0; tick < 20; tick++) {
                effort = effort * 0.86 + direction * 5;
                yaw += direction * 5.0F * (float) MadGodStare.mouseScale(1, Math.abs(effort));
                yaw = MadGodStare.pullRotation(yaw, 0, 1);
            }
            assertTrue(Math.abs(yaw) < 1, "Ordinary turning should be dragged back to the mask");
        }
    }

    @Test
    void pullIsBoundedAndDoesNotSnapOrOvershoot() {
        assertEquals(12.0F, MadGodStare.pullRotation(0, 90, 1), 0.0001F);
        assertEquals(8.0F, MadGodStare.pullRotation(0, 90, 0), 0.0001F);
        float nearTarget = MadGodStare.pullRotation(0, 0.5F, 1);
        assertTrue(nearTarget > 0 && nearTarget < 0.5F);
        assertEquals(30, MadGodStare.pullRotation(30, 30, 1));
    }

    @Test
    void yawPullUsesShortestPathAcrossAngleBoundary() {
        assertTrue(MadGodStare.pullRotation(179, -179, 1) > 179);
        assertTrue(MadGodStare.pullRotation(-179, 179, 1) < -179);
    }

    @Test
    void forcefulTurningCanStillEscapeInEitherDirection() {
        for (int direction : new int[] {-1, 1}) {
            float yaw = 0;
            double effort = 0;
            for (int tick = 0; tick < 20; tick++) {
                effort = effort * 0.86 + direction * 25;
                yaw += direction * 25.0F * (float) MadGodStare.mouseScale(1, Math.abs(effort));
                if (Math.abs(yaw) > MadGodStare.HOLD_ANGLE) break;
                yaw = MadGodStare.pullRotation(yaw, 0, 1);
            }
            assertTrue(direction * yaw > MadGodStare.HOLD_ANGLE, "A forceful turn must still overcome the hold");
        }
    }
}
