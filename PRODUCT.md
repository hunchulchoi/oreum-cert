# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Stack

Java 21, Spring Boot 3.x, PostgreSQL 16, Flyway, Vue 3, TypeScript, Vite, MinIO, and Docker Compose. The public API lives under `/api/v1` and is documented with OpenAPI 3. Traefik publishes the app at `oreum.devfor.link`.

## Users

- Hikers use a mobile web flow to find a synthetic oreum, explicitly check their current location, attach a photo record, and review progress and badges.
- Reviewers use a wider admin surface to compare photo evidence with privacy-preserving GPS decision summaries and approve, reject, or re-review a submission.
- The first build uses two synthetic demo members and one administrator. It must not contain real personal or location history data.

## Product Purpose

Oreum Cert is a proof-oriented MVP for a Jeju oreum climbing record service. Success means demonstrating one real, database-backed path from search through GPS and photo submission to review, progress, badge award, rejection, and badge withdrawal.

## Positioning

The MVP treats server-side distance and GPS-quality evaluation as the primary qualification signal and photography as a private memory and supporting record. Ambiguous evidence becomes reviewable instead of being presented as certain or silently rejected.

## Operating Context

The primary journey is mobile and is demonstrated with synthetic mountains, locations, accounts, and licensed sample media. Browser geolocation is requested only after an explicit action over HTTPS or localhost. Review and configuration work happens on a desktop admin surface.

## Capabilities and Constraints

- Seed 100 clearly labelled synthetic oreums with region, difficulty, theme, course, verification point, 100 m default radius, and versioned policy.
- GPS defaults: accuracy at most 50 m, measurement age at most 60 seconds, and `distance + accuracy <= radius` for automatic qualification.
- Issue a user-and-oreum-bound nonce valid for 120 seconds and one use; idempotent retries return the original result.
- Do not persist raw coordinates in the normal database, request logs, or APM. Retain only the decision, verification-point ID and version, verification time, and distance/accuracy rounded to 10 m.
- Accept 1–10 JPEG, PNG, or WebP images, each at most 10 MB and 20 MP. Require a cover image, remove location EXIF, store privately, and issue owner/admin links for 120 seconds.
- Verification states are `UPLOADED`, `PROCESSING`, `REVIEW_PENDING`, `APPROVED`, and `REJECTED`. Review changes require a reason and an immutable audit entry.
- Progress is initially the count of distinct approved oreums out of 100. Badge thresholds are 1, 10, 30, and 100. Both are policy settings and must be recalculable.
- Demo uploads and linked verification data default to seven-day retention; de-identified audit records default to 30 days.
- Demo location injection and demo login must be visibly labelled and disabled outside demo mode.
- On-site QR, OCR, Cafe24 production deployment, payment/participation codes, ranking, certificates, community features, and real-data migration are later or optional scope. Kakao OAuth and Kakao Maps use replaceable adapters and do not change server-side GPS qualification.

## Brand Commitments

The product name is Oreum Cert. Product language must distinguish measured results, synthetic demo data, manual review, and unverified claims. Never imply that GPS, QR, or a photo completely prevents fraud.

## Evidence on Hand

The Plane project contains the approved internal MVP defaults, execution plan, 18 work items, and six modules. No customer Figma, production OAuth credentials, source mountain/member dataset, real field GPS measurements, or OCR benchmark is available; future work must not fabricate them.

## Product Principles

- Demonstrate the complete mechanism with real server and database behavior.
- Make uncertainty and manual review legible.
- Minimize sensitive location and photo exposure by default.
- Keep policy thresholds and external integrations replaceable.
- Separate synthetic demonstrations from production capability claims.

## Accessibility & Inclusion

The mobile surface must work from 360–430 px, remain keyboard operable, expose clear focus states, and not rely on color alone for status. Location denial, timeout, stale measurement, and low accuracy must each explain the next available action.
