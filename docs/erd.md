# Oreum Cert ERD

현재 Flyway 구현 범위는 `oreums`, `verification_points`, `location_challenges`입니다. 나머지는 OREUM-4/6/10/11/12에서 확장할 계약이며, 원본 GPS 좌표는 어떤 영속 엔티티에도 두지 않습니다.

```mermaid
erDiagram
    MEMBERS ||--o{ SOCIAL_ACCOUNTS : maps
    MEMBERS ||--o{ VERIFICATIONS : submits
    OREUMS ||--o{ COURSES : offers
    OREUMS ||--o{ VERIFICATION_POINTS : configures
    MEMBERS ||--o{ LOCATION_CHALLENGES : requests
    OREUMS ||--o{ LOCATION_CHALLENGES : targets
    VERIFICATION_POINTS ||--o{ LOCATION_CHALLENGES : evaluates_against
    VERIFICATIONS ||--|{ PHOTOS : contains
    VERIFICATIONS ||--o{ PROCESSING_JOBS : processes
    VERIFICATIONS ||--o{ DECISION_HISTORY : audits
    MEMBERS ||--o{ MEMBER_BADGES : earns
    BADGE_POLICIES ||--o{ MEMBER_BADGES : grants

    OREUMS {
      uuid id PK
      string slug UK
      string name
      string region
      string difficulty
      string theme
      int altitude_meters
      int featured_rank
      boolean synthetic
    }
    VERIFICATION_POINTS {
      uuid id PK
      uuid oreum_id FK
      decimal latitude "server-only"
      decimal longitude "server-only"
      int radius_meters
      int policy_version
      boolean active
    }
    LOCATION_CHALLENGES {
      uuid id PK
      string user_ref
      uuid oreum_id FK
      uuid verification_point_id FK
      string nonce_hash UK
      timestamp expires_at
      timestamp consumed_at
      string idempotency_key
      string verdict
      int distance_bucket_meters
      int accuracy_bucket_meters
      int policy_version
    }
```

위치 판정의 입력 좌표·측정 시각·원본 정확도는 계산 중 메모리에만 존재합니다. DB에는 10m 단위로 반올림한 거리·정확도 요약과 판정 사유만 저장합니다.

`members.avatar_object_key`/`avatar_content_type`은 회원이 등록한 프로필 사진의 비공개 저장소 위치만 가리킵니다. 이미지 바이트는 DB가 아니라 MinIO의 `private/avatars/` 객체에 있으며, 교체·삭제·탈퇴 커밋 이후 이전 객체를 정리합니다. `members.version`은 낙관적 잠금 컬럼으로 동시 갱신 시 나중 커밋을 거부해 아바타 키의 lost update를 막습니다.

`photo_records.content_hash`는 새 업로드 원본 바이트의 SHA-256만 저장합니다. 다른 인증에서 같은 해시가 발견되면 관리자 큐에는 익명 수량 신호만 표시하며, 방문 진위 판정이나 자동 반려에는 사용하지 않습니다. 기존 보존 사진에는 이 값이 비어 있을 수 있습니다.
