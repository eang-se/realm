package org.eang.realm.data.legal

import org.junit.Assert.assertTrue
import org.junit.Test

class LegalRepositoryTest {
    @Test fun incompleteRevisionCannotReplaceLocalTerms() {
        for (fields in listOf("", ""","sections":[]""", ""","sections":[{"title":"A","body":"B"},{"title":"C","body":null}]""")) {
            val json = """{"version":209912311$fields}"""
            assertTrue(runCatching { LegalRepository.parseJson(json, true) }.isFailure)
        }
    }
}
