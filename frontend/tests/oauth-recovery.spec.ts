import { expect, test } from '@playwright/test'

const OREUM = { id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }
const AUTHENTICATED_SESSION_MARKER = 'oreum.authenticated-session'

async function stubBase(page: import('@playwright/test').Page, profileStatus = 401) {
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [OREUM] } }))
  await page.route('**/api/v1/public/integrations', route => route.fulfill({ json: { kakao: { oauthEnabled: true, maps: { enabled: false, javascriptKey: null } } } }))
  await page.route('**/api/v1/me/profile', route => profileStatus === 200
    ? route.fulfill({ json: { userRef: 'member-1', displayName: '검수회원', hasAvatar: true } })
    : route.fulfill({ status: profileStatus }))
  if (profileStatus === 200) await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: [] }))
}

async function stubQualifiedLocation(page: import('@playwright/test').Page) {
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'permissions', { configurable: true, value: { query: async () => ({ state: 'granted' }) } })
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: { getCurrentPosition: (success: PositionCallback) => success({ coords: { latitude: 33.52, longitude: 126.83, accuracy: 10 }, timestamp: Date.now() } as GeolocationPosition) },
    })
  })
  await page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({
    json: { oreum: OREUM, mapLocation: { latitude: 33.52, longitude: 126.83, label: '정상', radiusMeters: 100 } },
  }))
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({ json: { id: 'challenge-1', nonce: 'nonce-1' } }))
  await page.route('**/api/v1/location-decisions', route => route.fulfill({ json: { verdict: 'QUALIFIED', distanceBucketMeters: 20 } }))
}

test('anonymous members see login as the certification action', async ({ page }) => {
  await stubBase(page)
  await page.goto('/')
  const login = page.getByRole('link', { name: '카카오 로그인하고 인증 시작' })
  await expect(login).toBeVisible()
  await expect(login).toHaveAttribute('href', '/api/v1/auth/kakao')
  await expect(page.getByRole('button', { name: /GPS 위치 확인 시작/ })).toHaveCount(0)
})

for (const [result, message] of [
  ['cancelled', '카카오 로그인이 취소되었습니다. 인증하려면 다시 시작해 주세요.'],
  ['failed', '카카오 로그인을 완료하지 못했습니다. 잠시 후 다시 시도해 주세요.'],
] as const) {
  test(`shows a restart path after OAuth ${result}`, async ({ page }) => {
    await stubBase(page)
    await page.goto(`/?login=${result}`)
    await expect(page.getByText(message)).toBeVisible()
    await expect(page.getByRole('link', { name: '카카오 로그인 다시 시작' })).toHaveAttribute('href', '/api/v1/auth/kakao')
    await expect.poll(() => page.evaluate(() => window.location.search)).toBe('')
  })
}

test('turns an expired location session into a login recovery action', async ({ page }) => {
  await stubBase(page, 200)
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'permissions', { configurable: true, value: { query: async () => ({ state: 'granted' }) } })
  })
  let challenges = 0
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => {
    challenges += 1
    return route.fulfill({ status: 401 })
  })
  await page.goto('/')

  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()

  await expect(page.getByText('로그인 세션이 만료되었습니다. 선택한 오름에서 다시 로그인해 주세요.')).toBeVisible()
  await expect(page.getByRole('link', { name: '카카오 로그인하고 인증 시작' })).toBeVisible()
  await expect(page.getByRole('dialog')).toHaveCount(0)
  expect(challenges).toBe(1)
})

test('shows OAuth success only when the callback session has a profile', async ({ page }) => {
  await stubBase(page, 200)
  await page.goto('/?login=kakao')
  await expect(page.getByText('카카오 로그인이 완료되었습니다.')).toBeVisible()
  await expect(page.getByText('검수회원 님')).toBeVisible()
})

test('does not claim OAuth success when callback session creation failed', async ({ page }) => {
  await stubBase(page)
  await page.goto('/?login=kakao')
  await expect(page.getByText('카카오 로그인 후 세션을 확인하지 못했습니다. 다시 로그인해 주세요.')).toBeVisible()
  await expect(page.getByText('카카오 로그인이 완료되었습니다.')).toHaveCount(0)
  await expect(page.getByRole('link', { name: '카카오 로그인 다시 시작' })).toBeVisible()
})

test('does not announce OAuth success while profile validation is pending', async ({ page }) => {
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [OREUM] } }))
  await page.route('**/api/v1/public/integrations', route => route.fulfill({ json: { kakao: { oauthEnabled: true, maps: { enabled: false, javascriptKey: null } } } }))
  let finishProfile!: () => void
  await page.route('**/api/v1/me/profile', route => new Promise<void>(resolve => {
    finishProfile = () => { void route.fulfill({ status: 401 }).then(() => resolve()) }
  }))

  await page.goto('/?login=kakao')
  await expect(page.getByText('카카오 로그인이 완료되었습니다.')).toHaveCount(0)
  finishProfile()
  await expect(page.getByText('카카오 로그인 후 세션을 확인하지 못했습니다. 다시 로그인해 주세요.')).toBeVisible()
})

test('keeps an explicit cancellation result when an old session marker exists', async ({ page }) => {
  await page.addInitScript(key => sessionStorage.setItem(key, 'true'), AUTHENTICATED_SESSION_MARKER)
  await stubBase(page)
  await page.goto('/?login=cancelled')

  await expect(page.getByText('카카오 로그인이 취소되었습니다. 인증하려면 다시 시작해 주세요.')).toBeVisible()
  await expect(page.getByText('로그인 세션이 만료되었습니다. 선택한 오름에서 다시 로그인해 주세요.')).toHaveCount(0)
  expect(await page.evaluate(key => sessionStorage.getItem(key), AUTHENTICATED_SESSION_MARKER)).toBeNull()
})

test('preserves the selected oreum and unrelated query context after callback cleanup', async ({ page }) => {
  const selected = { ...OREUM, id: 'oreum-2', name: '선택오름' }
  await stubBase(page)
  await page.route('**/api/v1/oreums/oreum-2', route => route.fulfill({
    json: { oreum: selected, mapLocation: { latitude: 33.4, longitude: 126.5, label: '정상', radiusMeters: 100 } },
  }))

  await page.goto('/?oreum=oreum-2&from=list&login=cancelled')

  await expect(page.getByRole('heading', { name: '선택오름' })).toBeVisible()
  await expect.poll(() => page.evaluate(() => window.location.search)).toBe('?oreum=oreum-2&from=list')
  expect(await page.evaluate(key => sessionStorage.getItem(key), 'oreum.selected-id')).toBe('oreum-2')
})

test('turns a verification-history 401 into session recovery', async ({ page }) => {
  await stubBase(page, 200)
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ status: 401 }))
  await page.goto('/')
  await expect(page.getByText('로그인 세션이 만료되었습니다. 선택한 오름에서 다시 로그인해 주세요.')).toBeVisible()
  await expect(page.getByRole('link', { name: '카카오 로그인하고 인증 시작' })).toBeVisible()
})

test('keeps login as the only action when post-upload history refresh returns 401', async ({ page }) => {
  await stubBase(page, 200)
  await stubQualifiedLocation(page)
  let created = false
  await page.unroute('**/api/v1/me/verifications')
  await page.route('**/api/v1/me/verifications', route => created ? route.fulfill({ status: 401 }) : route.fulfill({ json: [] }))
  await page.route('**/api/v1/oreums/oreum-1/verifications', route => {
    created = true
    return route.fulfill({ json: { verificationId: 'verification-1', status: 'UPLOADED' } })
  })
  await page.route('**/api/v1/verifications/verification-1/photos', route => route.fulfill({ status: 201, json: { uploadedCount: 1 } }))
  await page.goto('/')
  await page.getByRole('button', { name: 'GPS 위치 확인 시작' }).click()
  await expect(page.getByRole('heading', { name: '현장 사진 추가' })).toBeFocused()
  await page.locator('#photos').setInputFiles({ name: 'proof.jpg', mimeType: 'image/jpeg', buffer: Buffer.from('photo') })
  await page.getByRole('button', { name: '사진 제출' }).click()

  await expect(page.getByRole('link', { name: '카카오 로그인하고 인증 시작' })).toBeVisible()
  await expect(page.getByRole('button', { name: /인증 기록 보기|검토 상태 다시 불러오기/ })).toHaveCount(0)
  expect(await page.evaluate(() => JSON.parse(sessionStorage.getItem('oreum.auth-resume') ?? '{}'))).toEqual({ step: 'PHOTO', verificationId: 'verification-1' })
})

test('keeps login as the only action when receipt retry returns 401', async ({ page }) => {
  await stubBase(page, 200)
  await stubQualifiedLocation(page)
  let created = false
  let refreshes = 0
  await page.unroute('**/api/v1/me/verifications')
  await page.route('**/api/v1/me/verifications', route => {
    if (!created) return route.fulfill({ json: [] })
    refreshes += 1
    return refreshes === 1 ? route.fulfill({ status: 503 }) : route.fulfill({ status: 401 })
  })
  await page.route('**/api/v1/oreums/oreum-1/verifications', route => {
    created = true
    return route.fulfill({ json: { verificationId: 'verification-1', status: 'UPLOADED' } })
  })
  await page.route('**/api/v1/verifications/verification-1/photos', route => route.fulfill({ status: 201, json: { uploadedCount: 1 } }))
  await page.goto('/')
  await page.getByRole('button', { name: 'GPS 위치 확인 시작' }).click()
  await expect(page.getByRole('heading', { name: '현장 사진 추가' })).toBeFocused()
  await page.locator('#photos').setInputFiles({ name: 'proof.jpg', mimeType: 'image/jpeg', buffer: Buffer.from('photo') })
  await page.getByRole('button', { name: '사진 제출' }).click()
  await page.getByRole('button', { name: '검토 상태 다시 불러오기' }).click()

  await expect(page.getByRole('link', { name: '카카오 로그인하고 인증 시작' })).toBeVisible()
  await expect(page.getByRole('button', { name: /인증 기록 보기|검토 상태 다시 불러오기/ })).toHaveCount(0)
  expect(await page.evaluate(() => JSON.parse(sessionStorage.getItem('oreum.auth-resume') ?? '{}'))).toEqual({ step: 'PHOTO', verificationId: 'verification-1' })
})

test('preserves an existing photo resume id when callback history validation returns 401', async ({ page }) => {
  await page.addInitScript(() => {
    sessionStorage.setItem('oreum.auth-resume', JSON.stringify({ step: 'PHOTO', verificationId: 'verification-1' }))
  })
  await stubBase(page, 200)
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ status: 401 }))

  await page.goto('/?login=kakao')

  await expect(page.getByText('로그인 세션이 만료되었습니다. 선택한 오름에서 다시 로그인해 주세요.')).toBeVisible()
  expect(await page.evaluate(() => JSON.parse(sessionStorage.getItem('oreum.auth-resume') ?? '{}'))).toEqual({ step: 'PHOTO', verificationId: 'verification-1' })
})

test('turns a location-decision 401 into session recovery without retrying', async ({ page }) => {
  await stubBase(page, 200)
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'permissions', { configurable: true, value: { query: async () => ({ state: 'granted' }) } })
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: { getCurrentPosition: (success: PositionCallback) => success({ coords: { latitude: 33.52, longitude: 126.83, accuracy: 10 }, timestamp: Date.now() } as GeolocationPosition) },
    })
  })
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({ json: { id: 'challenge-1', nonce: 'nonce-1' } }))
  let decisions = 0
  await page.route('**/api/v1/location-decisions', route => {
    decisions += 1
    return route.fulfill({ status: 401 })
  })
  await page.goto('/')

  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()

  await expect(page.getByText('로그인 세션이 만료되었습니다. 선택한 오름에서 다시 로그인해 주세요.')).toBeVisible()
  expect(decisions).toBe(1)
})

test('asks for a fresh location check after OAuth when verification creation expired', async ({ page }) => {
  await stubBase(page, 200)
  await stubQualifiedLocation(page)
  await page.route('**/api/v1/oreums/oreum-1/verifications', route => route.fulfill({ status: 401 }))
  await page.goto('/')
  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()
  await page.locator('#photos').setInputFiles({ name: 'proof.jpg', mimeType: 'image/jpeg', buffer: Buffer.from('photo') })
  await page.getByRole('button', { name: '사진 제출' }).click()

  await expect(page.getByText('로그인 세션이 만료되었습니다. 선택한 오름에서 다시 로그인해 주세요.')).toBeVisible()
  await expect(page.getByRole('link', { name: '카카오 로그인하고 인증 시작' })).toBeVisible()
  await expect(page.locator('#camera-photo')).toHaveCount(0)
  await expect(page.locator('#photos')).toHaveCount(0)
  await expect(page.getByRole('button', { name: '사진 제출' })).toHaveCount(0)
  expect(await page.evaluate(() => JSON.parse(sessionStorage.getItem('oreum.auth-resume') ?? '{}'))).toEqual({ step: 'PHOTO' })

  await page.goto('/?login=kakao')
  await expect(page.getByText('로그인이 복구되었습니다. 위치를 다시 확인해 주세요.', { exact: true })).toBeVisible()
  await expect(page.locator('#photos')).toBeHidden()
  await expect(page.getByRole('button', { name: 'GPS 위치 확인 시작' })).toBeFocused()
  expect(await page.evaluate(() => sessionStorage.getItem('oreum.auth-resume'))).toBeNull()
})

test('restores a created verification after OAuth and asks the member to reselect photos', async ({ page }) => {
  await stubBase(page, 200)
  await stubQualifiedLocation(page)
  let restoreCreatedVerification = false
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: restoreCreatedVerification ? [{
    verificationId: 'verification-1', oreumId: 'oreum-1', status: 'UPLOADED', reason: null,
    updatedAt: '2026-09-14T10:00:00Z',
    location: { verdict: 'QUALIFIED', reasonCode: null, distanceBucketMeters: 20, accuracyBucketMeters: 10, measuredAgeSeconds: 1, policyVersion: 1 },
    album: { photos: [] },
  }] : [] }))
  await page.route('**/api/v1/oreums/oreum-1/verifications', route => route.fulfill({ json: { verificationId: 'verification-1' } }))
  await page.route('**/api/v1/verifications/verification-1/photos', route => route.fulfill({ status: 401 }))
  await page.goto('/')
  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()
  await page.locator('#photos').setInputFiles({ name: 'proof.jpg', mimeType: 'image/jpeg', buffer: Buffer.from('photo') })
  await page.getByRole('button', { name: '사진 제출' }).click()

  await expect(page.getByText('로그인 세션이 만료되었습니다. 선택한 오름에서 다시 로그인해 주세요.')).toBeVisible()
  await expect(page.getByRole('link', { name: '카카오 로그인하고 인증 시작' })).toBeVisible()
  await expect(page.locator('#camera-photo')).toHaveCount(0)
  await expect(page.locator('#photos')).toHaveCount(0)
  await expect(page.getByRole('button', { name: '사진 제출' })).toHaveCount(0)
  expect(await page.evaluate(() => JSON.parse(sessionStorage.getItem('oreum.auth-resume') ?? '{}'))).toEqual({ step: 'PHOTO', verificationId: 'verification-1' })

  restoreCreatedVerification = true
  await page.goto('/?login=kakao')
  await expect(page.getByText('로그인이 복구되었습니다. 현장 사진을 다시 선택해 제출해 주세요.')).toBeVisible()
  await expect(page.getByText('보안을 위해 이전에 선택한 사진은 보관하지 않았습니다. 사진을 다시 선택해 주세요.')).toBeVisible()
  await expect(page.locator('#photos')).toBeVisible()
  await expect(page.getByRole('heading', { name: '현장 사진 추가' })).toBeFocused()
  expect(await page.locator('#photos').evaluate((input: HTMLInputElement) => input.files?.length ?? 0)).toBe(0)
  expect(await page.evaluate(() => sessionStorage.getItem('oreum.auth-resume'))).toBeNull()
})

test('never falls back to an older verification when the resumed id is missing', async ({ page }) => {
  await page.addInitScript(() => {
    sessionStorage.setItem('oreum.selected-id', 'oreum-1')
    sessionStorage.setItem('oreum.auth-resume', JSON.stringify({ step: 'PHOTO', verificationId: 'verification-new' }))
  })
  await stubBase(page, 200)
  await stubQualifiedLocation(page)
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: [{
    verificationId: 'verification-old', oreumId: 'oreum-1', status: 'UPLOADED', reason: null,
    updatedAt: '2026-09-13T10:00:00Z',
    location: { verdict: 'QUALIFIED', reasonCode: null, distanceBucketMeters: 20, accuracyBucketMeters: 10, measuredAgeSeconds: 1, policyVersion: 1 },
    album: { photos: [] },
  }] }))

  await page.goto('/?login=kakao')

  await expect(page.getByText('로그인이 복구되었습니다. 위치를 다시 확인해 주세요.', { exact: true })).toBeVisible()
  await expect(page.locator('#photos')).toBeHidden()
  await expect(page.getByTestId('receipt-id')).toHaveCount(0)
})

test('retains the resume marker when verification history is temporarily unavailable', async ({ page }) => {
  await page.addInitScript(() => {
    sessionStorage.setItem('oreum.auth-resume', JSON.stringify({ step: 'PHOTO', verificationId: 'verification-1' }))
  })
  await stubBase(page, 200)
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ status: 503 }))

  await page.goto('/?login=kakao')

  await expect(page.getByText('이전 인증 진행 상태를 확인하지 못했습니다. 잠시 후 새로고침해 주세요.', { exact: true })).toBeVisible()
  expect(await page.evaluate(() => JSON.parse(sessionStorage.getItem('oreum.auth-resume') ?? '{}'))).toEqual({ step: 'PHOTO', verificationId: 'verification-1' })
})

test('ignores verification history that resolves after session expiry', async ({ page }) => {
  await stubBase(page, 200)
  let release!: () => void
  await page.route('**/api/v1/me/verifications', route => new Promise<void>(resolve => {
    release = () => {
      route.fulfill({ json: [{
        verificationId: 'verification-1', oreumId: 'oreum-1', status: 'REVIEW_PENDING', reason: null,
        updatedAt: '2026-09-14T08:00:00Z',
        location: { verdict: 'QUALIFIED', distanceBucketMeters: 20 },
        album: { photos: [{ photoId: 'photo-1', cover: true, contentType: 'image/jpeg' }] },
      }] })
      resolve()
    }
  }))
  await page.addInitScript(() => {
    Object.defineProperty(navigator, 'permissions', { configurable: true, value: { query: async () => ({ state: 'granted' }) } })
  })
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({ status: 401 }))
  await page.goto('/')

  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()
  await expect(page.getByText('로그인 세션이 만료되었습니다. 선택한 오름에서 다시 로그인해 주세요.')).toBeVisible()

  release()
  await expect.poll(() => page.evaluate(() => document.querySelector('.receipt') !== null), { timeout: 1000 }).toBe(false)
  await expect(page.getByRole('link', { name: '카카오 로그인하고 인증 시작' })).toBeVisible()
})

test('recognizes an expired previously authenticated session on reload', async ({ page }) => {
  await page.addInitScript(key => sessionStorage.setItem(key, 'true'), AUTHENTICATED_SESSION_MARKER)
  await stubBase(page)
  await page.goto('/')
  await expect(page.getByText('로그인 세션이 만료되었습니다. 선택한 오름에서 다시 로그인해 주세요.')).toBeVisible()
  await expect(page.getByRole('link', { name: '카카오 로그인하고 인증 시작' })).toBeVisible()
  expect(await page.evaluate(key => sessionStorage.getItem(key), AUTHENTICATED_SESSION_MARKER)).toBeNull()
})
