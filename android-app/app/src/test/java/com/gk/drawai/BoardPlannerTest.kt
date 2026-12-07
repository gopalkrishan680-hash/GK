package com.gk.drawai

import com.gk.drawai.board.BoardPlanner
import com.gk.drawai.model.BoardMode
import com.gk.drawai.model.Project
import com.gk.drawai.model.Scene
import com.gk.drawai.model.VisualAnim
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardPlannerTest {
    private fun project(n: Int, seed: Long, script: String = "") = Project(
        script = script, layoutSeed = seed, boardMode = BoardMode.FREE,
        scenes = (0 until n).map { Scene(text = "Line ${it + 1}.", startMs = it * 4000L, endMs = (it + 1) * 4000L) },
    )

    @Test
    fun boardsAreValidAndVaried() {
        val counts = HashSet<Int>()
        val layouts = HashSet<String>()
        for (seed in 1L..300L) {
            val p = project(30, seed)
            val boards = BoardPlanner.plan(p, 16f / 9f)
            // every scene exactly once, in order
            assertEquals((0 until 30).toList(), boards.flatMap { b -> b.items.map { it.scene } })
            for (b in boards) {
                counts.add(b.items.size)
                assertTrue(b.items.size in 1..p.maxPerBoard)
                for (it in b.items) {
                    val r = it.rect
                    assertTrue("inside board $r", r.x >= 0f && r.y >= 0f && r.right <= 1.0001f && r.bottom <= 1.0001f)
                    assertTrue("not tiny $r", r.h > 0.12f)
                    assertFalse(it.anim == VisualAnim.AUTO)
                }
                for (i in b.items.indices) for (j in i + 1 until b.items.size)
                    assertFalse("overlap", b.items[i].rect.overlaps(b.items[j].rect, 0f))
                if (b.items.size >= 2) layouts.add(b.items.joinToString { "%.2f,%.2f".format(it.rect.x, it.rect.y) })
            }
        }
        println("visual counts per board: $counts, distinct layouts: ${layouts.size}")
        assertTrue(counts.size >= 4)
        assertTrue(layouts.size > 2000)
    }

    @Test
    fun deterministicAndShuffles() {
        val a = BoardPlanner.plan(project(12, 7), 16f / 9f)
        val b = BoardPlanner.plan(project(12, 7), 16f / 9f)
        val c = BoardPlanner.plan(project(12, 8), 16f / 9f)
        assertEquals(a, b)
        assertNotEquals(a.map { it.items.map { i -> i.rect } }, c.map { it.items.map { i -> i.rect } })
    }

    @Test
    fun paragraphsAndBreaks() {
        val script = "One. Two.\n\nThree. Four. Five.\n\nSix."
        val p = project(6, 3, script).let { p ->
            p.copy(scenes = listOf("One.", "Two.", "Three.", "Four.", "Five.", "Six.").mapIndexed { i, t -> p.scenes[i].copy(text = t) })
        }
        val boards = BoardPlanner.plan(p, 16f / 9f)
        val starts = boards.map { it.first }
        assertTrue("paragraph 2 starts a board: $starts", 2 in starts)
        assertTrue("paragraph 3 starts a board: $starts", 5 in starts)
        // a manual break
        val q = p.copy(scenes = p.scenes.mapIndexed { i, s -> if (i == 3) s.copy(boardBreak = 1) else s })
        assertTrue(3 in BoardPlanner.plan(q, 16f / 9f).map { it.first })
        // single mode
        val single = BoardPlanner.plan(p.copy(boardMode = BoardMode.SINGLE), 16f / 9f)
        assertEquals(6, single.size)
    }

    @Test
    fun morphPointsBack() {
        val p = project(10, 5).let { p -> p.copy(scenes = p.scenes.map { it.copy(anim = VisualAnim.MORPH) }) }
        val boards = BoardPlanner.plan(p, 16f / 9f)
        boards.forEachIndexed { bi, b ->
            b.items.forEachIndexed { k, it ->
                if (bi == 0 && k == 0) assertEquals(VisualAnim.DRAW, it.anim)
                else { assertEquals(VisualAnim.MORPH, it.anim); assertEquals(if (k == 0) -1 else k - 1, it.morphFrom) }
            }
        }
    }
}
