# ADR-0006: CSRF protection with Spring Security SPA mode

Date: 2026-12-05 · Status: accepted

The IAP session is a cookie, so the browser attaches credentials automatically and POST requests are CSRF-prone. We use Spring Security `csrf(c -> c.spa())`, a ready-made component: a cookie-based token repository (`XSRF-TOKEN`, readable by JS) with the BREACH-safe handler. The SPA echoes the token in the `X-XSRF-TOKEN` header on POST. CORS is not enabled (same origin through the nginx proxy). Sessions are stateless: the token lives in the cookie only.
