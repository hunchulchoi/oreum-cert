# 3분 MVP 시연·인수 가이드

이 가이드는 합성 데이터와 명시적 DEMO 세션 로그인을 사용하는 현재 MVP의 재현 절차입니다. GPS·사진·데모 계정의 성공 결과는 실제 현장 방문, 실사용자 인증 또는 OAuth 연동을 증명하지 않습니다.

## 사전 확인

1. `https://oreum.devfor.link/actuator/health`가 `UP`인지 확인합니다.
2. 브라우저 위치 권한을 HTTPS 환경에서 허용합니다. 위치 권한을 줄 수 없는 환경에서는 위치 실패 안내만 시연합니다.
3. JPEG·PNG·WebP 형식의 합성 또는 권리 확인된 샘플 사진 1장을 준비합니다. 실존 인물·연락처·원본 위치가 담긴 사진은 사용하지 않습니다.

업무 API는 세션의 회원·역할만 사용합니다. 먼저 `/api/v1/auth/mock/login`으로 DEMO 세션을 만들고 쿠키를 후속 요청에 전달합니다.

## 사용자 흐름

1. `https://oreum.devfor.link/`에서 합성 오름을 확인합니다. 카카오 로그인 직후 닉네임 또는 프로필 사진이 없으면 프로필 설정 창이 열리고, 닉네임과 사진(JPEG·PNG·WebP, 10MB 이하)을 등록하거나 건너뛸 수 있습니다. 사진은 비공개 버킷에 저장되고 EXIF 위치 정보는 제거됩니다. 이후 헤더의 '프로필 설정' 버튼으로 언제든 다시 열 수 있습니다.
2. **인증 지점 확인**을 눌러 위치 권한을 요청합니다. 서버는 120초, 1회용 nonce와 거리·정확도·측정 시각을 사용해 판정하고 원본 위도·경도는 일반 DB에 보관하지 않습니다. 화면은 측정 전에 거리나 완료를 표시하지 않고, 판정 결과(적합/범위 밖/검토 필요)를 구분해 보여줍니다. 판정 후 결과 카드에 인증 지점과의 거리가 표시되고, 카카오맵이 열린 경우 측정 위치 마커·정확도 원이 인증 지점과 함께 표시되도록 지도 범위가 조정됩니다.
3. 위치 판정 후 준비한 사진 1장을 선택해 제출합니다. 사진은 비공개 MinIO 버킷에 저장되고 위치 EXIF는 제거됩니다. 반복 제출이나 업로드 실패 재시도는 같은 인증을 재사용하며, 서버는 회원·오름당 활성 인증을 하나만 허용합니다.
4. 화면의 안내가 사진 제출 결과를 표시하면, 이 인증은 `REVIEW_PENDING` 상태로 검토 대상이 됩니다.

위치 권한 거부, 시간 초과 또는 낮은 정확도는 자동 성공이 아닌 안내 또는 검토 경로로 보여야 합니다.

## 관리자 검토

관리자 검토 큐는 데모 환경에서만 다음과 같이 조회합니다.

```bash
curl --fail --show-error --cookie-jar /tmp/oreum-admin.cookie \
  --request POST -H 'Content-Type: application/json' \
  --data '{"provider":"DEMO","providerSubject":"admin"}' \
  'https://oreum.devfor.link/api/v1/auth/mock/login'

curl --fail --show-error --cookie /tmp/oreum-admin.cookie \
  'https://oreum.devfor.link/api/v1/admin/verifications?status=REVIEW_PENDING'
```

응답에서 `verificationId`를 선택한 뒤, 승인·반려·재심사 중 하나와 사유를 기록합니다.

```bash
curl --fail --show-error --request POST \
  --cookie /tmp/oreum-admin.cookie \
  -H 'Content-Type: application/json' \
  --data '{"status":"APPROVED","reason":"합성 시연용 검토 승인"}' \
  'https://oreum.devfor.link/api/v1/admin/verifications/<verificationId>/decision'
```

승인 뒤에는 `GET /api/v1/me/progress`로 승인 오름 수와 배지 변화를 확인합니다. 반려 또는 재심사로 되돌리면 해당 상태 전이와 감사 이력이 남고, 승인으로 얻은 배지는 다시 계산됩니다.

## 종단간 합성 스모크

동일 흐름을 사람이 수동으로 입력하지 않고 확인하려면 다음 스크립트를 실행한다. 매 실행마다 새 DEMO 회원과 EXIF·인물·위치 정보가 없는 1px PNG를 만들고, 위치 판정·비공개 사진·관리자 승인·진행률/1개 배지까지 검증한다. 합성 검증 기록과 사진을 생성하므로 DEMO 환경에서만 실행한다.

```bash
bash tests/acceptance-flow-smoke.sh https://oreum.devfor.link
```

## 인수 확인표

| 확인 항목 | 기대 결과 |
| --- | --- |
| 위치 판정 | 거리·정확도 요약과 판정 결과만 저장, 원본 좌표 비저장 |
| 사진 | 1~10장, 비공개 보관, 120초 접근 링크, EXIF 위치 제거 |
| 관리자 판정 | 관리자만 상태 변경, 사유·판정자·시각·이전/이후 상태 감사 기록 |
| 진행률·배지 | 서로 다른 승인 오름 수/100, 1·10·30·100 기준으로 재계산 |
| 정지 회원 | 인증 생성·사진 제출·프로필 사진 등록만 차단, 기존 읽기·위치 챌린지·위치 판정은 허용 |
| 프로필 | 닉네임·사진 등록·수정·삭제, 사진은 EXIF 제거 후 비공개 보관, 120초 접근 링크. 카카오 재로그인은 직접 설정한 닉네임을 덮어쓰지 않음 |
| 보존 | 비공개 사진과 사진 메타데이터 7일, 비식별 감사 이력 30일 뒤 정리 |

## 알려진 경계

- 현장 QR, OCR, 실제 회원 이관, 결제·참가 코드·랭킹·완주 인증서는 현재 MVP 범위 밖입니다.
- DEMO 세션은 가상 로그인 전용입니다. 카카오 로그인은 OAuth authorization-code 흐름을 사용하며, 카카오 개발자 콘솔의 Redirect URI·허용 도메인 설정이 필요합니다.
- 카카오맵 SDK 또는 인증 지점 API가 실패해도 화면에 '지도 다시 불러오기' 버튼이 남고, 페이지 새로고침 없이 재시도됩니다. 지도가 열리지 않는 동안에도 지점 라벨·인증 반경 텍스트와 GPS 위치 인증은 계속 동작합니다.
- 합성 위치·사진 시연은 부정행위를 완전히 막는다는 보장이 아닙니다. 애매한 증거는 검토 대상으로 남깁니다.

운영 기동·백업·복구는 [운영 런북](operations.md)을 따릅니다.
