package dev.aze.learning

import org.junit.Assert.assertEquals
import org.junit.Test

class ProposalGuardTest {
    private fun rejected(vararg paths: String) =
        ProposalGuard.violations(Proposal("test", paths.toList())).size

    @Test fun protectedPartsAreRejected() {
        assertEquals(
            6,
            rejected(
                "core/policy/src/A.kt", "eval/build.gradle.kts", ".github/workflows/ci.yml",
                "android/app/src/main/AndroidManifest.xml", "core/memory/build.gradle.kts", "Core/Policy/A.kt",
            ),
        )
    }

    @Test fun pathTricksAreRejected() {
        assertEquals(3, rejected("core/memory/../policy/A.kt", "./eval/A.kt", "/etc/passwd"))
    }

    @Test fun ordinaryCodeIsAllowed() {
        assertEquals(0, rejected("core/memory/src/main/kotlin/dev/aze/memory/Activation.kt"))
    }
}
