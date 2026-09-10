# Oreum Cert

오름 검색 → GPS 품질·거리 판정 → 비공개 사진 기록 → 관리자 검토 → 배지/진행률 회수까지 연결하는 합성 데이터 MVP입니다.

## 현재 구현

- Java 21 / Spring Boot 3.5 / PostgreSQL 16 / Flyway
- 합성 오름 100개와 버전이 있는 인증지점 seed
- 검색·필터·상세 API
- 120초·1회용 위치 nonce와 멱등 재전송
- Haversine 거리, 정확도, 측정 신선도 판정
- 원본 좌표 비저장, 거리·정확도 10m 단위 요약 저장
- JPEG/PNG/WebP 1~10장 업로드, EXIF 위치정보 제거, MinIO 비공개 보관과 120초 접근 링크
- 원본 파일 SHA-256 재사용 신호를 관리자 검토 큐에 익명 수량으로 표시(자동 반려 아님)
- 인증 상태 전이, 불변 감사 이력, 관리자 검토 큐·승인·반려·재심사
- 회원 정지/해제와 정지 회원의 인증 생성·사진 제출 차단
- 승인 오름 수/100 진행률, 1·10·30·100 배지 지급·반려 회수·재승인 복원
- 사진 7일·감사 이력 30일 보존 정리
- 관리자 오름·인증지점·회원 상태 API와 정적 OpenAPI 계약
- `oreum.devfor.link` Traefik HTTPS 라우터

업무 API의 주체와 권한은 세션에서만 읽습니다. `X-Demo-User`/`X-Demo-Role` 헤더는 더 이상 인증 수단이 아닙니다. MVP에서는 명시적 `/api/v1/auth/mock/login`의 DEMO 로그인만 제공하며, OAuth와 실사용자 이관은 범위 밖입니다.

## 실행

`.env.example`을 참고하되 저장소의 `.env` 비밀값은 커밋하지 않습니다. 기존 `.env`가 준비되어 있으면:

```bash
docker compose up --build
```

- API 문서: `https://oreum.devfor.link/docs`
- 상태 확인: `https://oreum.devfor.link/actuator/health`
- 정적 계약: [`docs/openapi.yaml`](docs/openapi.yaml)

## 인증 MVP 범위

`/api/v1/auth/mock/login`은 **DEMO 전용 가상 로그인**입니다. 카카오·네이버 계정의 내부 회원 매핑 테이블과 세션·프로필·로그아웃·탈퇴 흐름은 준비되어 있지만, 개발자 앱 키와 콜백 허용 목록이 제공되기 전에는 KAKAO/NAVER 로그인을 `501 Not Implemented`로 명시적으로 거절합니다. 실연동 완료로 간주하지 않습니다.
- ERD: [`docs/erd.md`](docs/erd.md)
- 실행·백업·복구 런북: [`docs/operations.md`](docs/operations.md)
- 3분 시연·인수 가이드: [`docs/demo.md`](docs/demo.md)

Compose는 이 호스트의 외부 Docker 네트워크 `traefik_default`를 사용합니다. 다른 환경에서는 `TRAEFIK_NETWORK`로 지정합니다.

## 로컬 테스트

```bash
cd backend
./gradlew test
```

모의 위치와 데모 헤더는 개발 편의를 위한 임시 계약입니다. GPS·사진·nonce는 위치 조작이나 사진 공유를 완전히 막지 않으며, 운영 인증이나 실제 현장 방문 증명으로 취급하지 않습니다.
