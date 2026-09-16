# 운영·백업·복구 런북

이 문서는 합성 데이터 MVP의 로컬 Compose 환경용입니다. 실제 고객 데이터, 실사용자 사진, 외부 OAuth 자격 증명은 이 절차의 대상이 아닙니다.

## 기동과 상태 확인

`.env`는 저장소 밖에서 관리하고 커밋하지 않습니다. Compose가 사용하는 외부 Traefik 네트워크도 먼저 존재해야 합니다.

```bash
docker compose up -d --build
curl --fail --show-error https://oreum.devfor.link/actuator/health/readiness
```

이 호스트에서는 Sablier가 유휴 그룹을 중지할 수 있습니다. 이 경우 `docker compose ps`의 stopped 상태만으로 장애로 판단하지 말고, 공개 HTTPS 요청으로 자동 기동을 기다린 후 health를 재확인합니다.

```bash
curl --fail --show-error https://oreum.devfor.link/
docker inspect --format '{{.State.Status}} {{if .State.Health}}{{.State.Health.Status}}{{end}}' oreum-cert-app-1
```

`running healthy`가 아니면 app의 최근 로그와 공통 PostgreSQL 연결 상태를 확인합니다. 앱은 외부 `postgres_default`, `minio_default` Docker 네트워크에 직접 연결됩니다. `DB_HOST=postgres`와 `S3_ENDPOINT=http://minio:9000`은 각 공통 컨테이너의 네트워크 별칭이고, `S3_PUBLIC_URL`은 사용자가 접근하는 HTTPS 주소입니다. 원본 좌표·데모 사진·환경변수 값은 로그나 장애 보고서에 복사하지 않습니다.

## 백업

이 서비스의 백업 대상은 `.env`가 가리키는 공통 PostgreSQL의 논리 덤프입니다. 사진은 `.env`의 `S3_ENDPOINT`가 가리키는 공통 MinIO에 보관되며, 버킷·객체 백업은 공통 MinIO 운영 절차에서 수행합니다. 백업 결과물에는 `.env`나 MinIO 자격 증명을 포함하지 않습니다.

```bash
mkdir -p backups
pg_dump -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -Fc "$DB_NAME" > backups/oreum-postgres-YYYYMMDD.dump
```

백업 후에는 별도 환경에서만 PostgreSQL 복구를 검증합니다. 공통 MinIO의 운영 버킷이나 객체를 서비스 Compose에서 덮어쓰지 않습니다.

## 격리된 복구 검증

1. 원본 Compose를 중지하거나, 다른 Docker Compose 프로젝트와 격리된 PostgreSQL 인스턴스를 사용합니다.
2. 격리된 빈 데이터베이스로 덤프를 복원합니다.
3. Compose를 기동하고 Flyway 버전, 앱 readiness, 공통 MinIO health를 확인합니다.
4. 합성 계정으로 오름 조회와 관리자 검토 API를 읽기 전용으로 확인합니다.

예시 복구 명령은 **격리된 빈 볼륨에만** 사용합니다.

```bash
pg_restore -h "$RESTORE_DB_HOST" -p "$RESTORE_DB_PORT" -U "$RESTORE_DB_USER" -d "$RESTORE_DB_NAME" --clean --if-exists < backups/oreum-postgres-YYYYMMDD.dump
```

## 보존 정책

- 비공개 데모 사진과 연결된 사진 메타데이터: 7일 뒤 정리
- 프로필 사진(`private/avatars/`): 만료 없음. 교체·삭제·회원 탈퇴 트랜잭션 커밋 후 이전 객체를 정리(실패 시 경고 로그, 미참조 객체 잔류 가능). 롤백되면 새 객체만 정리하고 회원 키는 기존 객체를 계속 가리킴 — 키가 삭제된 객체를 가리키는 불일치 없음
- 비식별 인증 감사 이력: 30일 뒤 정리
- 원본 GPS 위도·경도: 일반 데이터베이스에 저장하지 않음

보존 정리 실패는 다음 스케줄에 재시도하며, 저장소 삭제에 실패한 사진 메타데이터를 먼저 삭제하지 않습니다.
