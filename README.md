# Oreum Cert

오름 검색 → GPS 품질·거리 판정 → 사진 기록 → 관리자 검토 → 배지/진행률 회수까지 연결하는 검증용 MVP입니다. 현재 첫 개발 단위는 OREUM-2/3의 API·DB·실행환경과 OREUM-9의 위치 판정 기반입니다.

## 현재 구현

- Java 21 / Spring Boot 3.5 / PostgreSQL 16 / Flyway
- 합성 오름 100개와 버전이 있는 인증지점 seed
- 검색·필터·상세 API
- 120초·1회용 위치 nonce와 멱등 재전송
- Haversine 거리, 정확도, 측정 신선도 판정
- 원본 좌표 비저장, 거리·정확도 10m 단위 요약 저장
- MinIO 비공개 버킷 초기화
- `oreum.devfor.link` Traefik HTTPS 라우터

사진 업로드, 로그인, 인증 상태, 배지, 관리자 및 Vue 화면은 다음 개발 단위입니다.

## 실행

`.env.example`을 참고하되 저장소의 `.env` 비밀값은 커밋하지 않습니다. 기존 `.env`가 준비되어 있으면:

```bash
docker compose up --build
```

- API 문서: `https://oreum.devfor.link/docs`
- 상태 확인: `https://oreum.devfor.link/actuator/health`
- 정적 계약: [`docs/openapi.yaml`](docs/openapi.yaml)
- ERD: [`docs/erd.md`](docs/erd.md)

Compose는 이 호스트의 외부 Docker 네트워크 `traefik_default`를 사용합니다. 다른 환경에서는 `TRAEFIK_NETWORK`로 지정합니다.

## 로컬 테스트

```bash
cd backend
./gradlew test
```

모의 위치와 `X-Demo-User`는 개발 편의를 위한 임시 계약입니다. 운영 인증이나 실제 현장 방문 증명으로 취급하지 않습니다.
