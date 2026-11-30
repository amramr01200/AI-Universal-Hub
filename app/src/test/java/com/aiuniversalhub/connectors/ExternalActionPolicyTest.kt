package com.aiuniversalhub.connectors

import org.junit.Assert.*
import org.junit.Test

class ExternalActionPolicyTest {
    @Test fun sensitiveActionsRequireConfirmation() {
        listOf("publish", "delete", "payment", "send_email", "execute_shell", "overwrite").forEach {
            assertTrue("$it must require confirmation", ExternalActionPolicy.requiresConfirmation(it))
        }
    }
    @Test fun readOnlyActionDoesNotRequireConfirmation() {
        assertFalse(ExternalActionPolicy.requiresConfirmation("inspect_repository"))
    }
    @Test fun httpsIsAccepted() { ExternalActionPolicy.validateHttps("https://example.com/api") }
    @Test fun localhostHttpIsAcceptedForLocalBridges() {
        ExternalActionPolicy.validateHttps("http://127.0.0.1:8080")
        ExternalActionPolicy.validateHttps("http://localhost:8080")
    }
    @Test(expected = IllegalArgumentException::class)
    fun publicHttpIsRejected() { ExternalActionPolicy.validateHttps("http://example.com") }
}
