# 검색 성능 스모크

이 문서는 **합성 오름 100개** 환경에서 검색 API의 초기 응답 지연을 재현하는 방법이다. 실제 사용자 트래픽, 인터넷 구간, 캐시가 섞인 운영 성능을 증명하거나 보장하지 않는다.

## 측정 대상과 판정

- 요청: `GET /api/v1/oreums?query=오름&size=20`
- 사전 조건: 응답이 합성 오름 100개임을 확인
- 기본 부하: 요청 10개, 동시성 10개
- 판정: 요청별 `curl` 전체 응답 시간의 nearest-rank p95가 500ms 이하

Compose가 healthy인 이 호스트에서 실행한다. app 포트는 호스트에 공개하지 않으므로 Traefik 주소를 사용한다.

```bash
bash tests/search-performance-smoke.sh https://oreum.devfor.link
```

`p95`는 10개 요청에서 최댓값이다. 필요하면 인자를 늘려 더 세밀한 표본으로 실행할 수 있다.

```bash
bash tests/search-performance-smoke.sh https://oreum.devfor.link 100 10 500
```

## 초기 측정 기록

2026-09-11에 Sablier 기동이 끝난 `https://oreum.devfor.link`에서 기본 명령을 실행했다.

```
search_requests=10 concurrency=10 p95_ms=491 target_ms=500 status=PASS
```

이 결과는 단일 10요청 표본이고 네트워크·공유 호스트 상태의 영향을 받는다. 운영 SLA나 지속 성능을 주장하는 근거로 사용하지 않는다.

## 병목 확인 순서

1. 실패 시 Sablier 기동 지연을 제외하기 위해 한 번 요청해 앱을 깨운 뒤 다시 실행한다.
2. DB 쿼리 지연은 PostgreSQL의 활성 쿼리·인덱스와 app 로그에서 확인한다. 원본 GPS·세션·사진 정보는 기록하지 않는다.
3. CPU·메모리 포화 여부와 Traefik 대기 시간을 분리해 확인한다.
4. 측정값에는 실행 시각, 명령, 요청 수·동시성, p95만 기록하며 이를 운영 SLA로 해석하지 않는다.
