package com.example.dramaassist.payment

import com.example.dramaassist.payment.config.AppConfig
import com.example.dramaassist.payment.database.DatabaseModule
import com.example.dramaassist.payment.route.RouteModule
import com.example.dramaassist.payment.service.LicenseService
import com.example.dramaassist.payment.service.OrderService
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.contentnegotiation.*
import io.ktor.server.cors.*
import io.ktor.server.logging.*
import io.ktor.server.netty.*
import io.ktor.server.serialization.*
import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.plugins.calllogging.*
import io.ktor.server.plugins.callid.*
import io.ktor.server.plugins.conditionalheaders.*
import io.ktor.server.plugins.defaultheaders.*
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

fun Application.module() {
    val config = AppConfig.load(this)
    val log = LoggerFactory.getLogger("PaymentBackend")
    
    // Global error handling
    install(StatusPages) {
        exception<Throwable> { cause ->
            log.error("Unhandled exception: ", cause)
            call.respondText("Internal Server Error", status = io.ktor.http.HttpStatusCode.InternalServerError)
        }
    }
    
    // Request ID & Logging
    install(CallId)
    install(CallLogging) {
        level = io.ktor.server.plugins.calllogging.Level.INFO
        filter { call -> !call.request.path().startsWith("/health") }
    }
    
    // Default headers & compression
    install(DefaultHeaders)
    install(ConditionalHeaders)
    
    // CORS for frontend integration
    install(CORS) {
        anyHost()
        allowMethods = setOf("GET", "POST", "PUT", "DELETE", "OPTIONS")
        allowHeaders = setOf("Content-Type", "Authorization", "X-Request-ID")
        exposeHeaders = setOf("X-Request-ID")
        maxAgeInSeconds = 3600
    }
    
    // JSON serialization
    install(ContentNegotiation) {
        json(Json {
            ignoreUnknownKeys = true
            isLenient = true
            prettyPrint = true
            encodeDefaults = false
        })
    }
    
    // JWT Authentication (for internal APIs)
    install(Authentication) {
        jwt("internal-api") {
            verifier(config.jwt.verifier())
            validate { credential ->
                JWTPrincipal(credential.payload.subject ?: "unknown")
            }
        }
    }
    
    // Database & Services
    val database = DatabaseModule.create(config.database)
    val licenseService = LicenseService(config.license)
    val orderService = OrderService(database, licenseService, config)
    
    // Routes
    routing {
        RouteModule.register(
            orderService = orderService,
            licenseService = licenseService,
            config = config
        )
        
        // Health check
        get("/health") {
            call.respond(mapOf(
                "status" to "ok",
                "environment" to config.environment,
                "timestamp" to java.time.Instant.now().toString()
            ))
        }
        
        // Version info
        get("/version") {
            call.respond(mapOf(
                "version" to "1.0.0-SNAPSHOT",
                "buildTime" to java.time.Instant.now().toString()
            ))
        }
    }
    
    log.info("Payment Backend started in ${config.environment} mode on port ${config.ktor.deployment.port}")
}

fun main(args: Array<String>): Unit = io.ktor.server.netty.EngineMain.main(args)