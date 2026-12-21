package com.example

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertTrue(2 + 2 == 4)
  }

  @Test
  fun allowedDomains_matchesExactAndSubdomainsOnly() {
    assertTrue(AIStudioConfig.isAllowed("aistudio.google.com"))
    assertTrue(AIStudioConfig.isAllowed("alkalimakersuite-pa.clients6.google.com"))
    assertTrue(AIStudioConfig.isAllowed("GOOGLE.COM"))
    assertTrue(AIStudioConfig.isAllowed("fonts.googleapis.com."))
    assertTrue(AIStudioConfig.isAllowed("ai.google.dev"))
    assertTrue(AIStudioConfig.isAllowed("accounts.youtube.com"))

    assertFalse(AIStudioConfig.isAllowed("evilgoogle.com"))
    assertFalse(AIStudioConfig.isAllowed("google.com.evil.com"))
    assertFalse(AIStudioConfig.isAllowed("youtube.com"))
    assertFalse(AIStudioConfig.isAllowed(""))
    assertFalse(AIStudioConfig.isAllowed(null))
  }

  @Test
  fun externalSchemes_detectedAccurately() {
    assertFalse(AIStudioConfig.isExternalScheme("https"))
    assertFalse(AIStudioConfig.isExternalScheme("http"))
    assertFalse(AIStudioConfig.isExternalScheme("blob"))
    assertFalse(AIStudioConfig.isExternalScheme("data"))
    assertFalse(AIStudioConfig.isExternalScheme("about"))
    assertTrue(AIStudioConfig.isExternalScheme("mailto"))
    assertTrue(AIStudioConfig.isExternalScheme("intent"))
  }
}
