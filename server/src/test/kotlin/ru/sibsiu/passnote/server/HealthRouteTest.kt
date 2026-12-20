package ru.sibsiu.passnote.server

import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.testApplication
import ru.sibsiu.passnote.server.routes.HealthResponse
import kotlin.test.Test
import kotlin.test.assertEquals

class HealthRouteTest {
    @Test
    fun `health returns ok`() =
        testApplication {
            application { module() }
            val client = createClient { install(ContentNegotiation) { json() } }

            val response = client.get("/health")

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals(HealthResponse(status = "ok"), response.body<HealthResponse>())
        }

    @Test
    fun `unknown path returns 404`() =
        testApplication {
            application { module() }

            val response = client.get("/nope")

            assertEquals(HttpStatusCode.NotFound, response.status)
        }
}
