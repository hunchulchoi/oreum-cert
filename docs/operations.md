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

`running healthy`가 아니면 app, postgres, minio의 최근 로그를 확인합니다. 원본 좌표·데모 사진·환경변수 값은 로그나 장애 보고서에 복사하지 않습니다.

## 백업

백업 대상은 PostgreSQL 논리 덤프와 MinIO 볼륨입니다. 백업 결과물은 접근 제한된 저장소에 보관하고, `.env`나 MinIO 자격 증명은 포함하지 않습니다.

```bash
mkdir -p backups
docker compose exec -T postgres sh -ec 'pg_dump -U "$POSTGRES_USER" -Fc "$POSTGRES_DB"' > backups/oreum-postgres-YYYYMMDD.dump
docker run --rm \
  -v oreum-cert_minio-data:/data:ro \
  -v "$PWD/backups":/backup \
  alpine tar -C /data -czf /backup/oreum-minio-YYYYMMDD.tgz .
```

`oreum-cert_minio-data`는 Compose 프로젝트 이름이 `oreum-cert`인 경우의 Docker volume 이름입니다. 다른 프로젝트 이름에서는 `docker volume ls`로 실제 이름을 먼저 확인합니다.

백업 후에는 별도 환경에서만 복구 검증을 합니다. 운영 볼륨에 덮어쓰는 복구는 데이터 손실을 유발할 수 있습니다.

## 격리된 복구 검증

1. 원본 Compose를 중지하거나, 다른 Docker Compose 프로젝트와 빈 볼륨을 사용합니다.
2. PostgreSQL 컨테이너가 healthy가 된 뒤 빈 데이터베이스로 덤프를 복원합니다.
3. MinIO가 중지된 상태에서 빈 MinIO 볼륨에 아카이브를 복원합니다.
4. Compose를 기동하고 Flyway 버전, 앱 readiness, 비공개 버킷 존재를 확인합니다.
5. 합성 계정으로 오름 조회와 관리자 검토 API를 읽기 전용으로 확인합니다.

예시 복구 명령은 **격리된 빈 볼륨에만** 사용합니다.

```bash
docker compose exec -T postgres sh -ec 'pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --clean --if-exists' < backups/oreum-postgres-YYYYMMDD.dump
docker run --rm \
  -v oreum-cert_minio-data:/data \
  -v "$PWD/backups":/backup:ro \
  alpine sh -ec 'rm -rf /data/* && tar -C /data -xzf /backup/oreum-minio-YYYYMMDD.tgz'
```

`rm -rf /data/*`는 격리된 빈 복구 볼륨을 대상으로 하는 예시입니다. 운영 볼륨이나 대상이 확실하지 않은 볼륨에서 실행하지 않습니다.

## 보존 정책

- 비공개 데모 사진과 연결된 사진 메타데이터: 7일 뒤 정리
- 비식별 인증 감사 이력: 30일 뒤 정리
- 원본 GPS 위도·경도: 일반 데이터베이스에 저장하지 않음

보존 정리 실패는 다음 스케줄에 재시도하며, 저장소 삭제에 실패한 사진 메타데이터를 먼저 삭제하지 않습니다.
