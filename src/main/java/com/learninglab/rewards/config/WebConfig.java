package com.learninglab.rewards.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * ═══════════════════════════════════════════════════════════════════════
 * 📖 BEGINNER'S MAP — CORS (why a browser frontend can't call your API
 *                          until the BACKEND says it may)
 *
 * WHAT CORS IS
 * A BROWSER security rule (Cross-Origin Resource Sharing). JavaScript
 * served from one "origin" (scheme+host+port, e.g. http://localhost:5173)
 * is blocked from reading responses from a different origin (e.g. this
 * API on http://localhost:8888) — unless the RESPONSE carries an
 * Access-Control-Allow-Origin header saying "that origin is welcome".
 * Three things people get wrong (all interview bait):
 *   • It's enforced by the BROWSER, not the server. curl, Postman, and
 *     server-to-server calls ignore CORS entirely.
 *   • The BACKEND fixes it (by sending the header) — frontend code cannot.
 *   • A different PORT is already a different origin. localhost:5173 →
 *     localhost:8888 is cross-origin. That's why this class exists.
 *
 * PREFLIGHT: for non-simple requests (e.g. POST with a JSON Content-Type)
 * the browser first sends an OPTIONS request asking "may I?". Spring
 * answers it automatically based on the rules below — you'll never write
 * an OPTIONS handler.
 *
 * WHY THESE ORIGINS: 5173 is Vite's dev port (the React lab!), 3000 is
 * create-react-app/Next.js. This is what lets the sibling React app call
 * THIS service as its real API — a planned exercise. Production apps list
 * their real domains here (never "*" together with credentials).
 *
 * ALSO NOTE THE PATTERN: implementing WebMvcConfigurer is how you
 * customize Spring MVC (CORS, interceptors, converters…) without
 * replacing its auto-configuration.
 *
 * Try it yourself: in any browser tab on some OTHER site, open DevTools
 * console and run
 *   fetch('http://localhost:8888/api/members').then(r => r.json()).then(console.log)
 * → blocked with a CORS error. From an allowed origin (the React lab dev
 * server), the same call succeeds. Then look at the response headers in
 * the Network tab: Access-Control-Allow-Origin is the whole mechanism.
 * ═══════════════════════════════════════════════════════════════════════
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins("http://localhost:5173", "http://localhost:3000")
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE");
    }
}
