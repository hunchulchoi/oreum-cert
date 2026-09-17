import { expect, test, type Page, type Route } from '@playwright/test'

const OREUM = {
  id: '11111111-1111-1111-1111-111111111111',
  name: '검수오름',
  region: '제주',
  difficulty: '쉬움',
  synthetic: true, altitudeMeters: 123,
  summary: '검수용 오름',
}

const VERIFICATION_ID = '22222222-2222-2222-2222-222222222222'

function album(status: string, reason: string | null = null) {
  return {
    verificationId: VERIFICATION_ID,
    oreumId: OREUM.id,
    status,
    reason,
    updatedAt: '2026-09-14T08:00:00Z',
    location: {
      verdict: 'QUALIFIED',
      reasonCode: 'WITHIN_POLICY',
      distanceBucketMeters: 20,
      accuracyBucketMeters: 10,
      measuredAgeSeconds: 3,
      policyVersion: 1,
    },
    album: {
      photos: [{ photoId: '33333333-3333-3333-3333-333333333333', cover: true, contentType: 'image/jpeg' }],
    },
  }
}

async function stubSignedInMember(page: Page, verifications: unknown[] = []) {
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [OREUM] } }))
  await page.route('**/api/v1/public/integrations', route => route.fulfill({
    json: { kakao: { oauthEnabled: false, maps: { enabled: false, javascriptKey: null } } },
  }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({
    json: { userRef: 'member-1', displayName: '검수회원', hasAvatar: true },
  }))
  await page.route('**/api/v1/me/progress', route => route.fulfill({
    json: { approvedOreums: 2, totalOreums: 100, earnedBadges: [1] },
  }))
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: verifications }))
}

async function stubQualifiedLocation(page: Page) {
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: {
        getCurrentPosition: (success: PositionCallback) => success({
          coords: { latitude: 33.52, longitude: 126.83, accuracy: 10 },
          timestamp: Date.now(),
        } as GeolocationPosition),
      },
    })
  })
  await page.route(`**/api/v1/oreums/${OREUM.id}/location-challenges`, route => route.fulfill({
    json: { id: 'challenge-1', nonce: 'nonce-1' },
  }))
  await page.route('**/api/v1/location-decisions', route => route.fulfill({
    json: { verdict: 'QUALIFIED', distanceBucketMeters: 20 },
  }))
}

async function completeLocation(page: Page) {
  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()
  await expect(page.getByRole('heading', { name: '현장 사진 추가' })).toBeFocused()
}

test('shows receipt id and server review status after photo submission without a review placeholder', async ({ page }) => {
  await stubSignedInMember(page)
  await stubQualifiedLocation(page)

  let creations = 0
  await page.route(`**/api/v1/oreums/${OREUM.id}/verifications`, async (route: Route) => {
    creations += 1
    await route.fulfill({ json: { verificationId: VERIFICATION_ID, status: 'UPLOADED' } })
  })
  await page.route(`**/api/v1/verifications/${VERIFICATION_ID}/photos`, async (route: Route) => {
    await route.fulfill({ status: 201, json: { uploadedCount: 1 } })
  })
  await page.route('**/api/v1/me/verifications', async (route: Route) => {
    if (route.request().method() !== 'GET') return route.continue()
    await route.fulfill({ json: creations > 0 ? [album('REVIEW_PENDING')] : [] })
  })

  await page.goto('/')
  await expect(page.getByText('간단한 한 줄 리뷰')).toHaveCount(0)

  await completeLocation(page)
  await page.locator('#photos').setInputFiles({
    name: 'proof.jpg',
    mimeType: 'image/jpeg',
    buffer: Buffer.from('photo'),
  })
  await page.getByRole('button', { name: '사진 제출' }).click()

  await expect(page.getByTestId('receipt-id')).toHaveText(VERIFICATION_ID)
  await expect(page.getByTestId('review-status')).toHaveText('검토 대기')
  await expect(page.getByRole('list', { name: '인증 진행 상황' })).toHaveCount(0)
  await expect(page.getByText('사진 접수가 완료됐어요')).toBeVisible()
  await expect(page.getByRole('button', { name: '인증 기록 보기' })).toBeVisible()
  await expect(page.locator('#photos')).toBeHidden()
  await expect(page.getByText('간단한 한 줄 리뷰')).toHaveCount(0)
  expect(creations).toBe(1)
})

test('restores the same verification receipt after reload from /me/verifications', async ({ page }) => {
  await stubSignedInMember(page, [album('REVIEW_PENDING')])
  await page.goto('/')

  await expect(page.getByTestId('receipt-id')).toHaveText(VERIFICATION_ID)
  await expect(page.getByTestId('review-status')).toHaveText('검토 대기')
  await expect(page.getByRole('button', { name: '인증 기록 보기' })).toBeVisible()
  await expect(page.locator('#photos')).toBeHidden()
})

test('labels every server verification status', async ({ page }) => {
  for (const [status, label] of [
    ['UPLOADED', '접수됨'],
    ['PROCESSING', '처리 중'],
    ['APPROVED', '승인됨'],
    ['REJECTED', '반려됨'],
    ['REVIEW_PENDING', '검토 대기'],
  ] as const) {
    await stubSignedInMember(page, [album(status, status === 'REJECTED' ? '현장 불일치' : null)])
    await page.goto('/')
    await expect(page.getByTestId('review-status')).toHaveText(label)
    if (status === 'REJECTED') {
      await expect(page.getByTestId('review-reason')).toHaveText('현장 불일치')
    }
  }
})

test('record view shows the restored verification details', async ({ page }) => {
  await stubSignedInMember(page, [album('APPROVED', '현장 확인 완료')])
  await page.goto('/')

  await page.getByRole('button', { name: '인증 기록 보기' }).click()
  const record = page.getByRole('dialog', { name: '내 인증 기록' })
  await expect(record).toBeVisible()
  await record.locator('summary', { hasText: '상세 정보' }).click()
  await expect(record.getByText(VERIFICATION_ID)).toBeVisible()
  await expect(record.getByText('승인됨')).toBeVisible()
  await expect(record.getByText('현장 확인 완료')).toBeVisible()
  await expect(record.getByText('1장')).toBeVisible()
  await expect(record.getByRole('heading', { name: '인증 앨범' })).toBeVisible()
  await expect(record.getByText('대표 사진')).toBeVisible()
  await expect(record.getByRole('heading', { name: '오름 배지' })).toBeVisible()
  await expect(record.getByText('2 / 100개 승인')).toBeVisible()
  await expect(record.getByText('1개')).toHaveClass(/earned/)
  await expect(record.getByTestId('record-updated-at')).not.toHaveText('2026-09-14T08:00:00Z')
  await expect(record.getByTestId('record-location')).toHaveText('위치 확인 완료')
})

test('reuses the created verification id when photo upload is retried after failure', async ({ page }) => {
  await stubSignedInMember(page)
  await stubQualifiedLocation(page)

  let creations = 0
  let uploads = 0
  await page.route(`**/api/v1/oreums/${OREUM.id}/verifications`, async (route: Route) => {
    creations += 1
    await route.fulfill({ json: { verificationId: VERIFICATION_ID, status: 'UPLOADED' } })
  })
  await page.route(`**/api/v1/verifications/${VERIFICATION_ID}/photos`, async (route: Route) => {
    uploads += 1
    if (uploads === 1) {
      await route.fulfill({ status: 500, json: { code: 'UPLOAD_FAILED' } })
      return
    }
    await route.fulfill({ status: 201, json: { uploadedCount: 1 } })
  })
  await page.route('**/api/v1/me/verifications', async (route: Route) => {
    await route.fulfill({ json: uploads > 1 ? [album('REVIEW_PENDING')] : [] })
  })

  await page.goto('/')
  await completeLocation(page)
  await page.locator('#photos').setInputFiles({
    name: 'proof.jpg',
    mimeType: 'image/jpeg',
    buffer: Buffer.from('photo'),
  })
  await page.getByRole('button', { name: '사진 제출' }).click()
  await expect(page.getByText('사진을 제출하지 못했습니다. 같은 사진으로 다시 시도해 주세요.')).toBeVisible()

  await page.getByRole('button', { name: '사진 제출' }).click()
  await expect(page.getByTestId('receipt-id')).toHaveText(VERIFICATION_ID)
  expect(creations).toBe(1)
  expect(uploads).toBe(2)
})

test('keeps only the receipt id when server status refresh fails', async ({ page }) => {
  await stubSignedInMember(page)
  await stubQualifiedLocation(page)
  let created = false
  await page.route(`**/api/v1/oreums/${OREUM.id}/verifications`, route => {
    created = true
    return route.fulfill({ json: { verificationId: VERIFICATION_ID, status: 'UPLOADED' } })
  })
  await page.route(`**/api/v1/verifications/${VERIFICATION_ID}/photos`, route => route.fulfill({ status: 201, json: { uploadedCount: 1 } }))
  let failedRefreshes = 0
  await page.route('**/api/v1/me/verifications', route => {
    if (!created) return route.fulfill({ json: [] })
    failedRefreshes += 1
    return failedRefreshes === 1 ? route.fulfill({ status: 503 }) : route.fulfill({ json: [album('REVIEW_PENDING')] })
  })

  await page.goto('/')
  await completeLocation(page)
  await page.locator('#photos').setInputFiles({ name: 'proof.jpg', mimeType: 'image/jpeg', buffer: Buffer.from('photo') })
  await page.getByRole('button', { name: '사진 제출' }).click()

  await expect(page.getByTestId('receipt-id')).toHaveText(VERIFICATION_ID)
  await expect(page.getByTestId('review-status')).toHaveText('상태를 불러오지 못함')
  await expect(page.getByText('검토 대기', { exact: true })).toHaveCount(0)
  await expect(page.getByRole('button', { name: '인증 기록 보기' })).toHaveCount(0)
  await page.getByRole('button', { name: '검토 상태 다시 불러오기' }).click()
  await expect(page.getByTestId('review-status')).toHaveText('검토 대기')
  await expect(page.getByRole('button', { name: '인증 기록 보기' })).toBeFocused()
})

test('does not replace a new receipt with an older record for the same oreum', async ({ page }) => {
  await stubSignedInMember(page)
  await stubQualifiedLocation(page)
  const oldRecord = { ...album('APPROVED'), verificationId: 'old-verification-id', updatedAt: '2026-09-01T08:00:00Z' }
  let created = false
  await page.route(`**/api/v1/oreums/${OREUM.id}/verifications`, route => {
    created = true
    return route.fulfill({ json: { verificationId: VERIFICATION_ID, status: 'UPLOADED' } })
  })
  await page.route(`**/api/v1/verifications/${VERIFICATION_ID}/photos`, route => route.fulfill({ status: 201, json: { uploadedCount: 1 } }))
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: created ? [oldRecord] : [] }))

  await page.goto('/')
  await completeLocation(page)
  await page.locator('#photos').setInputFiles({ name: 'proof.jpg', mimeType: 'image/jpeg', buffer: Buffer.from('photo') })
  await page.getByRole('button', { name: '사진 제출' }).click()

  await expect(page.getByTestId('receipt-id')).toHaveText(VERIFICATION_ID)
  await expect(page.getByTestId('review-status')).toHaveText('상태를 불러오지 못함')
  await expect(page.getByText('old-verification-id')).toHaveCount(0)
})

test('restores the latest matching oreum record', async ({ page }) => {
  const older = { ...album('REJECTED'), verificationId: 'older-id', updatedAt: '2026-09-01T08:00:00Z' }
  const newer = { ...album('APPROVED'), verificationId: 'newer-id', updatedAt: '2026-09-14T08:00:00Z' }
  await stubSignedInMember(page, [older, newer])
  await page.goto('/')
  await expect(page.getByTestId('receipt-id')).toHaveText('newer-id')
  await expect(page.getByTestId('review-status')).toHaveText('승인됨')
})

test('logout clears all restored member verification state', async ({ page }) => {
  await stubSignedInMember(page, [album('APPROVED')])
  await page.route('**/api/v1/auth/logout', route => route.fulfill({ status: 204 }))
  await page.goto('/')
  await expect(page.getByTestId('receipt-id')).toHaveText(VERIFICATION_ID)

  await page.getByRole('button', { name: '로그아웃' }).click()

  await expect(page.getByTestId('receipt-id')).toHaveCount(0)
  const recordNavigation = page.getByRole('navigation', { name: '주요 메뉴' }).getByRole('button', { name: '내 기록', exact: true })
  await expect(recordNavigation).toBeEnabled()
  await recordNavigation.click()
  await expect(page.getByText('내 기록 확인하기')).toBeVisible()
  await page.getByRole('navigation', { name: '주요 메뉴' }).getByRole('button', { name: '인증', exact: true }).click()
  await expect(page.getByText('‘GPS 위치 확인 시작’을 누르면 데모 위치 판정을 진행합니다.', { exact: true })).toBeVisible()
  await expect(page.locator('#photos')).toHaveCount(0)
})

test('an in-flight upload cannot restore member state after logout', async ({ page }) => {
  await stubSignedInMember(page)
  await stubQualifiedLocation(page)
  await page.route(`**/api/v1/oreums/${OREUM.id}/verifications`, route => route.fulfill({ json: { verificationId: VERIFICATION_ID, status: 'UPLOADED' } }))
  let resolveUploadStarted!: () => void
  let releaseUpload!: () => void
  const uploadStarted = new Promise<void>(resolve => { resolveUploadStarted = resolve })
  await page.route(`**/api/v1/verifications/${VERIFICATION_ID}/photos`, async route => {
    resolveUploadStarted()
    await new Promise<void>(resolve => { releaseUpload = resolve })
    await route.fulfill({ status: 201, json: { uploadedCount: 1 } })
  })
  await page.route('**/api/v1/auth/logout', route => route.fulfill({ status: 204 }))

  await page.goto('/')
  await completeLocation(page)
  await page.locator('#photos').setInputFiles({ name: 'proof.jpg', mimeType: 'image/jpeg', buffer: Buffer.from('photo') })
  await page.getByRole('button', { name: '사진 제출' }).click()
  await uploadStarted
  await page.getByRole('button', { name: '로그아웃' }).click()
  releaseUpload()

  await expect(page.getByTestId('receipt-id')).toHaveCount(0)
  await expect(page.locator('#photos')).toHaveCount(0)
  await expect(page.getByText('‘GPS 위치 확인 시작’을 누르면 데모 위치 판정을 진행합니다.', { exact: true })).toBeVisible()
})

test('a restored draft does not leak stale details when post-upload refresh fails', async ({ page }) => {
  const draft = { ...album('UPLOADED'), album: { photos: [] } }
  await stubSignedInMember(page, [draft])
  let uploaded = false
  await page.route(`**/api/v1/verifications/${VERIFICATION_ID}/photos`, route => {
    uploaded = true
    return route.fulfill({ status: 201, json: { uploadedCount: 1 } })
  })
  await page.route('**/api/v1/me/verifications', route => uploaded ? route.fulfill({ status: 503 }) : route.fulfill({ json: [draft] }))

  await page.goto('/')
  await page.locator('#photos').setInputFiles({ name: 'proof.jpg', mimeType: 'image/jpeg', buffer: Buffer.from('photo') })
  await page.getByRole('button', { name: '사진 제출' }).click()

  await expect(page.getByTestId('receipt-id')).toHaveText(VERIFICATION_ID)
  await expect(page.getByTestId('review-status')).toHaveText('상태를 불러오지 못함')
  await expect(page.getByRole('button', { name: '인증 기록 보기' })).toHaveCount(0)
})

test('a failed logout keeps the signed-in state visible and offers retry feedback', async ({ page }) => {
  await stubSignedInMember(page, [album('APPROVED')])
  await page.route('**/api/v1/auth/logout', route => route.fulfill({ status: 503 }))
  await page.goto('/')

  await page.getByRole('button', { name: '로그아웃' }).click()

  await expect(page.getByText('검수회원 님')).toBeVisible()
  await expect(page.getByTestId('receipt-id')).toHaveText(VERIFICATION_ID)
  await expect(page.getByText('로그아웃하지 못했습니다. 잠시 후 다시 시도해 주세요.')).toBeVisible()
  await expect(page.getByRole('button', { name: '로그아웃' })).toBeEnabled()
})

test('a delayed GPS response cannot restore verification state after logout', async ({ page }) => {
  await stubSignedInMember(page)
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: { getCurrentPosition: (success: PositionCallback) => success({ coords: { latitude: 33.52, longitude: 126.83, accuracy: 10 }, timestamp: Date.now() } as GeolocationPosition) },
    })
  })
  let resolveChallengeStarted!: () => void
  let releaseChallenge!: () => void
  const challengeStarted = new Promise<void>(resolve => { resolveChallengeStarted = resolve })
  await page.route(`**/api/v1/oreums/${OREUM.id}/location-challenges`, async route => {
    resolveChallengeStarted()
    await new Promise<void>(resolve => { releaseChallenge = resolve })
    await route.fulfill({ json: { id: 'challenge-1', nonce: 'nonce-1' } })
  })
  await page.route('**/api/v1/auth/logout', route => route.fulfill({ status: 204 }))
  await page.goto('/')

  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()
  await challengeStarted
  await page.getByRole('button', { name: '로그아웃' }).click()
  releaseChallenge()

  await expect(page.getByText('‘GPS 위치 확인 시작’을 누르면 데모 위치 판정을 진행합니다.', { exact: true })).toBeVisible()
  await expect(page.locator('#photos')).toHaveCount(0)
  await expect(page.getByTestId('receipt-id')).toHaveCount(0)
})

test('record details behave as a keyboard modal and restore trigger focus', async ({ page }) => {
  await stubSignedInMember(page, [album('APPROVED')])
  await page.goto('/')
  const trigger = page.getByRole('button', { name: '인증 기록 보기' })
  await trigger.click()

  const dialog = page.getByRole('dialog', { name: '내 인증 기록' })
  await expect(dialog).toBeVisible()
  await expect(page.getByRole('button', { name: '기록 닫기' })).toBeFocused()
  await page.keyboard.press('Tab')
  await expect(page.getByRole('button', { name: '기록 닫기' })).toBeFocused()
  await page.keyboard.press('Escape')
  await expect(dialog).toHaveCount(0)
  await expect(page.getByRole('navigation', { name: '주요 메뉴' }).getByRole('button', { name: '인증', exact: true })).toBeFocused()
})

test('a successful upload is retained when a concurrent logout fails', async ({ page }) => {
  await stubSignedInMember(page)
  await stubQualifiedLocation(page)
  await page.route(`**/api/v1/oreums/${OREUM.id}/verifications`, route => route.fulfill({ json: { verificationId: VERIFICATION_ID, status: 'UPLOADED' } }))
  let releaseUpload!: () => void
  let resolveUploadStarted!: () => void
  let uploadedToServer = false
  const uploadStarted = new Promise<void>(resolve => { resolveUploadStarted = resolve })
  await page.route(`**/api/v1/verifications/${VERIFICATION_ID}/photos`, async route => {
    resolveUploadStarted()
    await new Promise<void>(resolve => { releaseUpload = resolve })
    uploadedToServer = true
    await route.fulfill({ status: 201, json: { uploadedCount: 1 } })
  })
  let releaseLogout!: () => void
  let resolveLogoutStarted!: () => void
  const logoutStarted = new Promise<void>(resolve => { resolveLogoutStarted = resolve })
  await page.route('**/api/v1/auth/logout', async route => {
    resolveLogoutStarted()
    await new Promise<void>(resolve => { releaseLogout = resolve })
    await route.fulfill({ status: 503 })
  })
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: uploadedToServer ? [album('REVIEW_PENDING')] : [] }))

  await page.goto('/')
  await completeLocation(page)
  await page.locator('#photos').setInputFiles({ name: 'proof.jpg', mimeType: 'image/jpeg', buffer: Buffer.from('photo') })
  await page.getByRole('button', { name: '사진 제출' }).click()
  await uploadStarted
  await page.getByRole('button', { name: '로그아웃' }).click()
  await logoutStarted
  releaseUpload()
  releaseLogout()

  await expect(page.getByTestId('receipt-id')).toHaveText(VERIFICATION_ID)
  await expect(page.getByTestId('review-status')).toHaveText('검토 대기')
  await expect(page.getByText('로그아웃하지 못했습니다. 잠시 후 다시 시도해 주세요.')).toBeVisible()
})
