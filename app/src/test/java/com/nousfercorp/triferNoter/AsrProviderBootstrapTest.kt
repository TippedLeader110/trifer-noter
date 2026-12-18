package com.nousfercorp.triferNoter

import com.nousfercorp.triferNoter.asr.createAsrSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AsrProviderBootstrapTest {
    @Test fun cpuRequestNeverAttemptsNnapi() {
        val requested = mutableListOf<String>()
        val session = createAsrSession("cpu") { provider -> requested += provider; "session-$provider" }

        assertEquals(listOf("cpu"), requested)
        assertEquals("session-cpu", session.value)
        assertEquals("cpu", session.provider)
        assertFalse(session.fellBackFromNnapi)
    }

    @Test fun nnapiRequestReportsSuccessfulSessionWithoutClaimingHardware() {
        val session = createAsrSession("nnapi") { "session-$it" }

        assertEquals("session-nnapi", session.value)
        assertEquals("nnapi", session.provider)
        assertFalse(session.fellBackFromNnapi)
    }

    @Test fun nnapiFailureCreatesCpuFallbackAndReportsIt() {
        val requested = mutableListOf<String>()
        val session = createAsrSession("nnapi") { provider ->
            requested += provider
            if (provider == "nnapi") error("NNAPI unavailable")
            "session-$provider"
        }

        assertEquals(listOf("nnapi", "cpu"), requested)
        assertEquals("session-cpu", session.value)
        assertEquals("cpu", session.provider)
        assertTrue(session.fellBackFromNnapi)
    }

    @Test fun nnapiLinkageFailureAlsoFallsBackToCpu() {
        val session = createAsrSession("nnapi") { provider ->
            if (provider == "nnapi") throw UnsatisfiedLinkError("NNAPI provider unavailable")
            "session-$provider"
        }

        assertEquals("session-cpu", session.value)
        assertTrue(session.fellBackFromNnapi)
    }

    @Test(expected = IllegalStateException::class)
    fun cpuFailureIsNotHiddenByFallback() {
        createAsrSession("nnapi") { provider ->
            if (provider == "nnapi") error("NNAPI unavailable")
            error("CPU unavailable")
        }
    }
}
