# Changelog

All notable changes to this project are written here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/)
and the project follows [Semantic Versioning](https://semver.org/).

## [0.1.0] - 2026-12-12

First release, generated from version 1.0.0 of the Click Ambassador API document.

### Added

- `ClickAmbassador` client for Java 17+ on `java.net.http` and Jackson: token from `CLICKAMBASSADOR_API_KEY`, base URL
  from `CLICKAMBASSADOR_BASE_URL`, timeouts, and retries with backoff and jitter on 429, 5xx and network errors that
  honour `Retry-After`.
- A typed method for each of the 206 operations, grouped by resource, for organization tokens (`ca_org_...`), creator
  tokens (`ca_cre_...`) and the public marketplace reads that need no token. Records for responses, builders for input.
- An `Idempotency-Key` on every mutating call, generated unless given.
- `RequestOptions.dryRun()` for the operations that support a dry run.
- `...All()` methods that iterate every page of a paged list.
- Typed exceptions per error code, with status, code, message, field details and request id.
- `client.request(operationId, params)` to call any operation by id.
- `scripts/generate.py`, which writes the typed surface from `openapi/openapi.json`.
