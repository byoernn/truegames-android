package io.github.byoernn.truegames.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ParentalPolicyTest {
    private fun active(max: Int, allowed: Set<String> = emptySet(), blocked: Set<String> = emptySet()) =
        ParentalState.Active(ParentalSettings(max, allowed, blocked))

    @Test fun offAllowsEverything() {
        assertThat(ParentalPolicy.allows(ParentalState.Off, "cat-x", 16)).isTrue()
        assertThat(ParentalPolicy.allows(ParentalState.Off, "url-1", null)).isTrue()
    }

    @Test fun everyLevelIsAnUpperLimit() {
        for (max in ParentalPolicy.LEVELS) for (usk in listOf(0, 6, 12, 16, 18))
            assertThat(ParentalPolicy.allows(active(max), "cat-x", usk)).isEqualTo(usk <= max)
    }

    @Test fun unknownAgeIsBlocked() {
        assertThat(ParentalPolicy.allows(active(16), "cat-x", null)).isFalse()
        assertThat(ParentalPolicy.allows(active(16), "cat-x", -1)).isFalse()
    }

    @Test fun ownLinksAndAppsOnlyOneByOne() {
        assertThat(ParentalPolicy.allows(active(16), "url-1", null)).isFalse()
        assertThat(ParentalPolicy.allows(active(16), "app-1", null)).isFalse()
        assertThat(ParentalPolicy.allows(active(0, allowed = setOf("url-1")), "url-1", null)).isTrue()
    }

    @Test fun singleChoicesOverrideTheLevelAndBlockWins() {
        assertThat(ParentalPolicy.allows(active(6, allowed = setOf("cat-x")), "cat-x", 12)).isTrue()
        assertThat(ParentalPolicy.allows(active(12, blocked = setOf("cat-x")), "cat-x", 0)).isFalse()
        assertThat(ParentalPolicy.allows(active(12, setOf("cat-x"), setOf("cat-x")), "cat-x", 0)).isFalse()
    }

    @Test fun choiceIsStoredOnlyWhenItDiffersFromTheLevel() {
        val s = ParentalSettings(6)
        assertThat(s.withChoice("cat-x", 0, allow = true)).isEqualTo(s)
        assertThat(s.withChoice("cat-x", 12, allow = true).allowedIds).containsExactly("cat-x")
        assertThat(s.withChoice("cat-x", 0, allow = false).blockedIds).containsExactly("cat-x")
        assertThat(s.withChoice("cat-x", 0, allow = false).withChoice("cat-x", 0, allow = true)).isEqualTo(s)
        assertThat(s.withChoice("url-1", null, allow = true).withChoice("url-1", null, allow = false)).isEqualTo(s)
    }

    @Test fun damagedDataBlocksEverything() =
        assertThat(ParentalPolicy.allows(ParentalState.Damaged, "cat-x", 0)).isFalse()
}
