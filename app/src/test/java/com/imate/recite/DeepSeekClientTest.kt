package com.imate.recite

import com.imate.recite.core.data.remote.*
import com.imate.recite.core.data.secrets.SecretStore
import com.imate.recite.core.domain.Preferences
import com.imate.recite.feature.importer.SourceLine
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.Assert.*
import org.junit.Test

class DeepSeekClientTest {
    private fun envelope(content: String, finish: String = "stop") = buildJsonObject {
        putJsonArray("choices") { add(buildJsonObject { put("finish_reason", finish); putJsonObject("message") { put("content", content) } }) }
        putJsonObject("usage") { put("prompt_tokens", 15); put("completion_tokens", 10) }
    }.toString()
    @Test fun validResponseAndNullAnswer() {
        val inner = """{"items":[{"category":"Java","title":"什么是 JVM？","answer":null,"confidence":0.5,"warnings":[],"source":[],"leftOpen":false,"rightOpen":false}],"warnings":[]}"""
        val result = DeepSeekClient.decodeResponse(envelope(inner))
        assertNull(result.result.items.single().answer); assertEquals(15L, result.usage!!.prompt_tokens)
    }
    @Test fun rejectsTruncationBlankAndWrongSchema() {
        listOf(envelope(" "), envelope("{}"), envelope("{\"items\":[],\"warnings\":[]}", "length"), "{}").forEach { body ->
            assertThrows(ApiException::class.java) { DeepSeekClient.decodeResponse(body) }
        }
    }
    @Test fun authenticatesAndHandlesHttpErrors() = runBlocking {
        val secret = object : SecretStore {
            override fun save(key: String) = Unit
            override fun get() = "mock-key"
            override fun clear() = Unit
            override fun configured() = true
        }
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(200).setBody(envelope("{\"items\":[],\"warnings\":[]}")))
            server.enqueue(MockResponse().setResponseCode(401))
            val client = DeepSeekClient(secret, endpoint = server.url("/chat/completions").toString())
            val lines = listOf(SourceLine("D1", "段 1", "虚构测试资料"))
            assertTrue(client.parse(lines, listOf("其他"), Preferences()).result.items.isEmpty())
            val request = server.takeRequest()
            assertEquals("Bearer mock-key", request.getHeader("Authorization"))
            assertTrue(request.body.readUtf8().contains("D1"))
            try { client.parse(lines, emptyList(), Preferences()); fail("Expected HTTP error") } catch (e: ApiException) { assertEquals(401, e.code) }
        }
    }
}
