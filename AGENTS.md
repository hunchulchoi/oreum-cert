# Project Rules

## 개발 워크플로우

1. **TDD 준수** — 모든 기능/버그픽스는 실패하는 테스트 먼저 작성 후 구현. 테스트 없는 코드 변경 금지.
   - backend: `cd backend && ./gradlew test` (JUnit5 + H2)
   - frontend: `cd frontend && npm run test:ui` (Playwright)

2. **체크포인트마다 커밋** — 테스트 통과하는 논리적 단위마다 커밋. 작업 끝에 몰아서 커밋 금지.
   - Conventional Commits 형식 (`feat:`, `fix:`, `docs:`, `refactor:` 등)

3. **문서 업데이트** — 작업 완료 시마다:
   - `docs/` 내 관련 문서 갱신 (`erd.md`, `operations.md`, `demo.md`, `openapi.yaml`, `performance.md`)
   - Plane 문서 + 작업 내용(work item) 업데이트 — `plane` CLI 사용, 프로젝트 ID는 `.env`의 `PLANE_PROJECT`

4. **개발 후 검수** — 구현 완료 후 반드시 아래 도구로 리뷰 받을 것:
   - `codex` (OpenAI Codex CLI)
   - `agy` (Antigravity)
   - `cursor` (Cursor CLI)
   - 검수 피드백 반영 후에만 작업 완료로 간주

5. **서브에이전트 개발** — 필요하면 `codex`를 서브에이전트로 개발 작업에 활용할 것. 독립적인 태스크(리서치, 격리 가능한 구현, 테스트 작성 등)는 codex에 위임해도 됨. 단 위임 작업도 위 TDD·커밋·문서화 규칙 동일 적용.

## 환경

- 로컬 개발: backend/frontend 로컬 실행, postgres+minio는 `dev.devfor.link` 사용
  - `set -a && . .env.local && set +a && cd backend && ./gradlew bootRun`
  - `cd frontend && npm run dev` (`/api` → :8080 프록시)
- 배포/전체 스택: `docker compose up --build` (`.env` 참고, traefik 네트워크 필요)
