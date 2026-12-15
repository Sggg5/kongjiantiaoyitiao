package com.example.vrjumpjump.p7a3c9e1b

import com.example.vrjumpjump.p7a3c9e1b.game.JumpGameMath
import com.pico.spatial.core.math.Vector3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class JumpGameMathTest {

    @Test
    fun computeJumpDistance_respectsMinAndMaxClamp() {
        assertEquals(0f, JumpGameMath.computeJumpDistance(0.02f), 0.0001f)
        val mid = JumpGameMath.computeJumpDistance(0.5f)
        assertTrue(mid > 0.3f)
        val max = JumpGameMath.computeJumpDistance(5.0f)
        assertEquals(
            JumpGameMath.MAX_CHARGE_SEC * JumpGameMath.CHARGE_TO_DISTANCE,
            max,
            0.0001f,
        )
    }

    @Test
    fun sampleJumpArc_reachesStartApexAndEnd() {
        val start = Vector3(0f, 0f, 0f)
        val end = Vector3(0.4f, 0f, -0.4f)

        val p0 = JumpGameMath.sampleJumpArc(start, end, 0f)
        val pHalf = JumpGameMath.sampleJumpArc(start, end, 0.5f)
        val p1 = JumpGameMath.sampleJumpArc(start, end, 1f)

        assertEquals(0f, p0.y, 0.0001f)
        assertTrue(pHalf.y > JumpGameMath.BASE_JUMP_APEX)
        assertEquals(end.x, p1.x, 0.0001f)
        assertEquals(end.z, p1.z, 0.0001f)
        assertEquals(0f, p1.y, 0.0001f)
    }

    @Test
    fun evaluateLanding_perfectCenterComboAndBonus() {
        val current = JumpGameMath.PlatformSpec(
            id = 0,
            centerX = 0f,
            centerZ = 0f,
            halfExtent = 0.12f,
            shape = JumpGameMath.PlatformShape.BOX,
            paletteIndex = 0,
            type = JumpGameMath.PlatformType.NORMAL,
        )
        val next = JumpGameMath.PlatformSpec(
            id = 1,
            centerX = 0.3f,
            centerZ = -0.3f,
            halfExtent = 0.12f,
            shape = JumpGameMath.PlatformShape.CYLINDER,
            paletteIndex = 1,
            type = JumpGameMath.PlatformType.BONUS,
        )

        // Perfect center with existing combo = 1 -> newCombo = 2 -> 2*2 + 5 bonus = 9
        val perfect = JumpGameMath.evaluateLanding(0.305f, -0.305f, current, next, currentCombo = 1)
        assertEquals(JumpGameMath.LandingOutcome.PERFECT_CENTER, perfect.outcome)
        assertEquals(2, perfect.newCombo)
        assertEquals(9, perfect.pointsEarned)

        // Normal landing off-center -> resets combo to 0 -> 1 + 5 bonus = 6
        val normal = JumpGameMath.evaluateLanding(0.37f, -0.30f, current, next, currentCombo = 2)
        assertEquals(JumpGameMath.LandingOutcome.LANDED_NEXT, normal.outcome)
        assertEquals(0, normal.newCombo)
        assertEquals(6, normal.pointsEarned)

        // Missed short
        val shortMiss = JumpGameMath.evaluateLanding(0.15f, -0.15f, current, next, currentCombo = 2)
        assertEquals(JumpGameMath.LandingOutcome.MISSED_SHORT, shortMiss.outcome)
        assertEquals(0, shortMiss.newCombo)

        // Missed overshoot
        val overMiss = JumpGameMath.evaluateLanding(0.55f, -0.55f, current, next, currentCombo = 2)
        assertEquals(JumpGameMath.LandingOutcome.MISSED_OVER, overMiss.outcome)
    }

    @Test
    fun generateNextPlatform_doesNotOverlapCurrent() {
        val current = JumpGameMath.PlatformSpec(
            id = 0,
            centerX = 0f,
            centerZ = 0f,
            halfExtent = 0.12f,
            shape = JumpGameMath.PlatformShape.BOX,
            paletteIndex = 0,
            type = JumpGameMath.PlatformType.NORMAL,
        )
        val rng = Random(42)
        repeat(20) { idx ->
            val next = JumpGameMath.generateNextPlatform(current, idx + 1, score = idx * 2, random = rng)
            assertFalse(JumpGameMath.isPointOnPlatform(next.centerX, next.centerZ, current))
        }
    }

    @Test
    fun leaderboardRanker_sortsDescendingAndCapsAtTen() {
        var entries = com.example.vrjumpjump.p7a3c9e1b.game.LeaderboardRanker.defaultBenchmarks()
        for (i in 1..12) {
            entries = com.example.vrjumpjump.p7a3c9e1b.game.LeaderboardRanker.insertAndRank(
                entries,
                com.example.vrjumpjump.p7a3c9e1b.game.LeaderboardEntry(
                    id = 100L + i,
                    playerName = "玩家$i",
                    score = i * 7,
                    maxCombo = i % 4,
                    pawnLabel = "机器人",
                    dateLabel = "12-14",
                ),
            )
        }
        assertEquals(com.example.vrjumpjump.p7a3c9e1b.game.LeaderboardRanker.MAX_ENTRIES, entries.size)
        assertEquals(84, entries.first().score)
        for (idx in 0 until entries.lastIndex) {
            assertTrue(entries[idx].score >= entries[idx + 1].score)
        }
    }

    @Test
    fun evaluateLanding_feverDoublesScoreAndTriggersAtComboThree() {
        val current = JumpGameMath.PlatformSpec(
            id = 0,
            centerX = 0f,
            centerZ = 0f,
            halfExtent = 0.12f,
            shape = JumpGameMath.PlatformShape.BOX,
            paletteIndex = 0,
            type = JumpGameMath.PlatformType.NORMAL,
        )
        val spring = JumpGameMath.PlatformSpec(
            id = 1,
            centerX = 0.3f,
            centerZ = -0.3f,
            halfExtent = 0.12f,
            shape = JumpGameMath.PlatformShape.CYLINDER,
            paletteIndex = 2,
            type = JumpGameMath.PlatformType.SPRING,
        )
        val eval = JumpGameMath.evaluateLanding(0.3f, -0.3f, current, spring, currentCombo = 2)
        assertTrue(eval.triggeredFever)
        assertEquals(3, eval.newCombo)
        assertEquals(18, eval.pointsEarned)
    }

    @Test
    fun movingPlatforms_neverClipAdjacentPlatformsAcrossFullOscillation() {
        val rng = Random(12345)
        var current = JumpGameMath.PlatformSpec(
            id = 0,
            centerX = 0f,
            centerZ = 0f,
            halfExtent = 0.125f,
            shape = JumpGameMath.PlatformShape.BOX,
            paletteIndex = 0,
            type = JumpGameMath.PlatformType.NORMAL,
        )
        for (i in 1..300) {
            val next = JumpGameMath.generateNextPlatform(current, nextId = i, score = i, random = rng)
            // Sample 16 points across full oscillation cycle to guarantee zero overlap/clipping
            val rCur = if (current.shape == JumpGameMath.PlatformShape.BOX) current.halfExtent * 1.4142f else current.halfExtent
            val rNext = if (next.shape == JumpGameMath.PlatformShape.BOX) next.halfExtent * 1.4142f else next.halfExtent
            for (step in 0 until 16) {
                val t = step * 0.4f
                val (cx, cz) = JumpGameMath.computePlatformPosition(current, t)
                val (nx, nz) = JumpGameMath.computePlatformPosition(next, t)
                val dist = kotlin.math.hypot(nx - cx, nz - cz)
                assertTrue(
                    "Platforms ${current.id} (${current.type}) and ${next.id} (${next.type}) clipped: dist=$dist < ${rCur + rNext}",
                    dist > rCur + rNext + 0.02f,
                )
            }
            current = next
        }
    }
}
