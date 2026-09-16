import { expect, test, type Page } from '@playwright/test'

const OREUM = { id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }

async function reachPhotoStep(page: Page, verdict: 'QUALIFIED' | 'REVIEW_REQUIRED' = 'QUALIFIED') {
  await page.addInitScript(() => {
    let nextUrl = 0
    const created: string[] = []
    const revoked: string[] = []
    URL.createObjectURL = () => {
      const url = `blob:oreum-${++nextUrl}`
      created.push(url)
      return url
    }
    URL.revokeObjectURL = url => { revoked.push(url) }
    Object.assign(window, { __photoUrls: { created, revoked } })
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: { getCurrentPosition: (success: PositionCallback) => success({ coords: { latitude: 33.5, longitude: 126.5, accuracy: 10 }, timestamp: Date.now() } as GeolocationPosition) },
    })
  })
  await page.route('**/api/v1/public/integrations', route => route.fulfill({ json: { kakao: { oauthEnabled: false, maps: { enabled: false, javascriptKey: null } } } }))
  await page.route('**/api/v1/me/profile', route => route.fulfill({ json: { userRef: 'member-1', displayName: '검수회원', hasAvatar: true } }))
  await page.route('**/api/v1/me/verifications', route => route.fulfill({ json: [] }))
  await page.route('**/api/v1/oreums?size=1', route => route.fulfill({ json: { items: [OREUM] } }))
  await page.route('**/api/v1/oreums/oreum-1/location-challenges', route => route.fulfill({ json: { id: 'challenge-1', nonce: 'nonce-1' } }))
  await page.route('**/api/v1/location-decisions', route => route.fulfill({ json: { verdict, distanceBucketMeters: 20 } }))

  await page.goto('/')
  await page.getByRole('button', { name: /GPS 위치 확인 시작/ }).click()
  await page.getByRole('button', { name: '위치 권한 요청하기' }).click()
  await expect(page.getByRole('heading', { name: '현장 사진 추가' })).toBeVisible()
}

const file = (name: string, mimeType = 'image/jpeg', size = 5) => ({ name, mimeType, buffer: Buffer.alloc(size, 1) })

for (const verdict of ['QUALIFIED', 'REVIEW_REQUIRED'] as const) {
  test(`offers camera and album entry after a ${verdict} GPS outcome`, async ({ page }) => {
    await reachPhotoStep(page, verdict)
    await expect(page.locator('#camera-photo')).toHaveAttribute('capture', 'environment')
    await expect(page.getByText('카메라로 촬영')).toBeVisible()
    await expect(page.getByText('앨범에서 선택')).toBeVisible()
    await expect(page.getByRole('heading', { name: '현장 사진 추가' })).toBeFocused()
    expect((await page.locator('#camera-photo').boundingBox())?.height).toBeGreaterThanOrEqual(44)
    expect((await page.locator('#photos').boundingBox())?.height).toBeGreaterThanOrEqual(44)
  })
}

test('accepts up to ten photos and rejects the eleventh by name', async ({ page }) => {
  await reachPhotoStep(page)
  const files = Array.from({ length: 11 }, (_, index) => file(`photo-${index + 1}.jpg`))

  await page.locator('#photos').setInputFiles(files)

  await expect(page.locator('.photo-preview')).toHaveCount(10)
  await expect(page.getByText('photo-11.jpg')).toBeVisible()
  await expect(page.getByText('사진은 최대 10장까지 선택할 수 있습니다.')).toBeVisible()
  await expect(page.getByText('10장의 사진을 선택했습니다.')).toBeVisible()
})

test('reports every invalid file and keeps valid files from the same selection', async ({ page }) => {
  await reachPhotoStep(page)

  await page.locator('#photos').setInputFiles([
    file('valid.png', 'image/png'),
    file('too-large.jpg', 'image/jpeg', 10 * 1024 * 1024 + 1),
    file('unsupported.gif', 'image/gif'),
    file('empty.webp', 'image/webp', 0),
  ])

  await expect(page.getByRole('img', { name: 'valid.png 미리보기' })).toBeVisible()
  await expect(page.getByText('too-large.jpg')).toBeVisible()
  await expect(page.getByText('파일당 10MB 이하만 선택할 수 있습니다.')).toBeVisible()
  await expect(page.getByText('unsupported.gif')).toBeVisible()
  await expect(page.getByText('JPEG, PNG, WebP 형식만 선택할 수 있습니다.')).toBeVisible()
  await expect(page.getByText('empty.webp')).toBeVisible()
  await expect(page.getByText('빈 파일은 선택할 수 없습니다.')).toBeVisible()
  await expect(page.locator('.photo-errors')).toHaveAttribute('role', 'alert')
  await expect(page.locator('.photo-errors')).toHaveAttribute('aria-live', 'assertive')
  await expect(page.locator('.photo-preview')).toHaveCount(1)
})

test('accepts exactly 10 MiB and rejects one byte more', async ({ page }) => {
  await reachPhotoStep(page)

  await page.locator('#photos').setInputFiles([
    file('exact-limit.jpg', 'image/jpeg', 10 * 1024 * 1024),
    file('over-limit.jpg', 'image/jpeg', 10 * 1024 * 1024 + 1),
  ])

  await expect(page.getByRole('img', { name: 'exact-limit.jpg 미리보기' })).toBeVisible()
  await expect(page.getByText('over-limit.jpg')).toBeVisible()
  await expect(page.locator('.photo-preview')).toHaveCount(1)
})

test('keeps the current batch and cover when a reselection has no valid files', async ({ page }) => {
  await reachPhotoStep(page)
  await page.locator('#photos').setInputFiles([file('first.jpg'), file('cover.jpg')])
  await page.getByRole('radio', { name: 'cover.jpg 대표 사진' }).check()

  await page.locator('#photos').setInputFiles(file('bad.gif', 'image/gif'))

  await expect(page.locator('.photo-preview')).toHaveCount(2)
  await expect(page.getByRole('radio', { name: 'cover.jpg 대표 사진' })).toBeChecked()
  expect(await page.evaluate(() => (window as any).__photoUrls.revoked)).toEqual([])
  expect(await page.locator('#photos').evaluate((input: HTMLInputElement) => input.files?.length ?? -1)).toBe(0)
})

test('album reselection replaces previews and revokes their object URLs', async ({ page }) => {
  await reachPhotoStep(page)
  await page.locator('#photos').setInputFiles([file('first.jpg'), file('second.jpg')])
  await page.locator('#photos').setInputFiles(file('replacement.png', 'image/png'))

  await expect(page.getByRole('img', { name: 'replacement.png 미리보기' })).toBeVisible()
  await expect(page.getByText('first.jpg')).toHaveCount(0)
  expect(await page.evaluate(() => (window as any).__photoUrls)).toEqual({
    created: ['blob:oreum-1', 'blob:oreum-2', 'blob:oreum-3'],
    revoked: ['blob:oreum-1', 'blob:oreum-2'],
  })
})

test('camera selections append, allow cover choice and revoke a removed preview', async ({ page }) => {
  await reachPhotoStep(page)
  await page.locator('#camera-photo').setInputFiles(file('first.jpg'))
  await page.locator('#camera-photo').setInputFiles(file('second.jpg'))

  await page.getByRole('radio', { name: 'second.jpg 대표 사진' }).check()
  await expect(page.getByRole('radio', { name: 'second.jpg 대표 사진' })).toBeChecked()
  await page.getByRole('button', { name: 'first.jpg 삭제' }).click()

  await expect(page.locator('.photo-preview')).toHaveCount(1)
  expect(await page.evaluate(() => (window as any).__photoUrls.revoked)).toEqual(['blob:oreum-1'])
})

test('keeps photo controls and previews usable in a 360px viewport', async ({ page }) => {
  await page.setViewportSize({ width: 360, height: 740 })
  await reachPhotoStep(page)
  await page.locator('#photos').setInputFiles([file('first.jpg'), file('second.jpg')])

  await expect(page.getByRole('heading', { name: '현장 사진 추가' })).toBeInViewport()
  await expect(page.locator('.photo-preview')).toHaveCount(2)
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= document.documentElement.clientWidth)).toBe(true)
})

test('uses unique preview identities for same-name files and promotes the first remainder when cover is removed', async ({ page }) => {
  await reachPhotoStep(page)
  await page.locator('#photos').setInputFiles([file('same.jpg'), file('same.jpg'), file('last.jpg')])
  await page.getByRole('radio', { name: 'same.jpg 대표 사진' }).nth(1).check()

  await page.getByRole('button', { name: 'same.jpg 삭제' }).nth(1).click()

  await expect(page.locator('.photo-preview')).toHaveCount(2)
  await expect(page.getByRole('radio', { name: 'same.jpg 대표 사진' })).toBeChecked()
})

test('submits the selected cover first while preserving the one-based cover contract', async ({ page }) => {
  await reachPhotoStep(page)
  await page.locator('#photos').setInputFiles([file('first.jpg'), file('cover.png', 'image/png')])
  await page.getByRole('radio', { name: 'cover.png 대표 사진' }).check()
  await page.route('**/api/v1/oreums/oreum-1/verifications', route => route.fulfill({ json: { verificationId: 'verification-1' } }))
  let multipart = ''
  await page.route('**/api/v1/verifications/verification-1/photos', route => {
    multipart = route.request().postDataBuffer()?.toString('latin1') ?? ''
    return route.fulfill({ json: { uploaded: 2 } })
  })

  await page.getByRole('button', { name: '사진 제출' }).click()
  await expect(page.getByTestId('receipt-id')).toHaveText('verification-1')

  expect(multipart.indexOf('filename="cover.png"')).toBeLessThan(multipart.indexOf('filename="first.jpg"'))
  expect(multipart).toContain('name="coverIndex"\r\n\r\n1')
})

test('locks editing after an uncertain upload and retries the same ordered batch and verification', async ({ page }) => {
  await reachPhotoStep(page)
  await page.locator('#photos').setInputFiles([file('first.jpg'), file('cover.jpg')])
  await page.getByRole('radio', { name: 'cover.jpg 대표 사진' }).check()
  let creations = 0
  let uploads = 0
  const payloads: string[] = []
  await page.route('**/api/v1/oreums/oreum-1/verifications', route => {
    creations += 1
    return route.fulfill({ json: { verificationId: 'verification-1' } })
  })
  await page.route('**/api/v1/verifications/verification-1/photos', async route => {
    uploads += 1
    payloads.push(route.request().postDataBuffer()?.toString('latin1') ?? '')
    if (uploads === 1) {
      await new Promise(resolve => setTimeout(resolve, 250))
      return route.fulfill({ status: 500 })
    }
    return route.fulfill({ json: { uploaded: 2 } })
  })

  await page.getByRole('button', { name: '사진 제출' }).click()
  await expect(page.locator('#photos')).toBeDisabled()
  await expect(page.getByRole('button', { name: 'first.jpg 삭제' })).toBeDisabled()
  await expect(page.getByText('전송 결과가 확실하지 않아 사진 편집을 잠갔습니다. 같은 사진으로 다시 제출해 주세요.')).toBeVisible()
  await expect(page.locator('#photos')).toBeDisabled()
  await expect(page.getByRole('radio', { name: 'cover.jpg 대표 사진' })).toBeDisabled()
  await expect(page.getByRole('button', { name: 'first.jpg 삭제' })).toBeDisabled()
  expect(await page.evaluate(() => (window as any).__photoUrls.revoked)).toEqual([])

  await page.getByRole('button', { name: '사진 제출' }).click()
  await expect(page.getByTestId('receipt-id')).toHaveText('verification-1')
  expect(creations).toBe(1)
  expect(uploads).toBe(2)
  for (const payload of payloads) {
    expect(payload.indexOf('filename="cover.jpg"')).toBeLessThan(payload.indexOf('filename="first.jpg"'))
    expect(payload).toContain('name="coverIndex"\r\n\r\n1')
  }
  expect(await page.evaluate(() => (window as any).__photoUrls.revoked)).toEqual(['blob:oreum-1', 'blob:oreum-2'])
})

test('allows replacing a server-rejected photo and reuses its verification id', async ({ page }) => {
  await reachPhotoStep(page)
  await page.locator('#photos').setInputFiles(file('spoofed.jpg'))
  let creations = 0
  let uploads = 0
  const payloads: string[] = []
  await page.route('**/api/v1/oreums/oreum-1/verifications', route => {
    creations += 1
    return route.fulfill({ json: { verificationId: 'verification-1' } })
  })
  await page.route('**/api/v1/verifications/verification-1/photos', route => {
    uploads += 1
    payloads.push(route.request().postDataBuffer()?.toString('latin1') ?? '')
    return uploads === 1 ? route.fulfill({ status: 400 }) : route.fulfill({ json: { uploaded: 1 } })
  })

  await page.getByRole('button', { name: '사진 제출' }).click()

  await expect(page.getByText('서버가 사진 형식 또는 내용을 확인하지 못했습니다. 거절된 사진을 교체한 뒤 다시 제출해 주세요.')).toBeVisible()
  await expect(page.locator('#photos')).toBeEnabled()
  await expect(page.getByRole('radio', { name: 'spoofed.jpg 대표 사진' })).toBeEnabled()
  await expect(page.getByRole('button', { name: 'spoofed.jpg 삭제' })).toBeEnabled()
  await page.locator('#photos').setInputFiles(file('valid.png', 'image/png'))
  await page.getByRole('button', { name: '사진 제출' }).click()

  await expect(page.getByTestId('receipt-id')).toHaveText('verification-1')
  expect(creations).toBe(1)
  expect(uploads).toBe(2)
  expect(payloads[0]).toContain('filename="spoofed.jpg"')
  expect(payloads[1]).toContain('filename="valid.png"')
})

test('locks the batch when the upload network result is unknown', async ({ page }) => {
  await reachPhotoStep(page)
  await page.locator('#photos').setInputFiles(file('proof.jpg'))
  await page.route('**/api/v1/oreums/oreum-1/verifications', route => route.fulfill({ json: { verificationId: 'verification-1' } }))
  await page.route('**/api/v1/verifications/verification-1/photos', route => route.abort('failed'))

  await page.getByRole('button', { name: '사진 제출' }).click()

  await expect(page.getByText('전송 결과가 확실하지 않아 사진 편집을 잠갔습니다. 같은 사진으로 다시 제출해 주세요.')).toBeVisible()
  await expect(page.locator('#photos')).toBeDisabled()
  await expect(page.getByRole('button', { name: 'proof.jpg 삭제' })).toBeDisabled()
})

test('revokes previews when photo submission expires the session', async ({ page }) => {
  await reachPhotoStep(page)
  await page.locator('#photos').setInputFiles([file('first.jpg'), file('second.jpg')])
  await page.route('**/api/v1/oreums/oreum-1/verifications', route => route.fulfill({ status: 401 }))

  await page.getByRole('button', { name: '사진 제출' }).click()

  await expect(page.getByText('로그인 세션이 만료되었습니다. 선택한 오름에서 다시 로그인해 주세요.')).toBeVisible()
  expect(await page.evaluate(() => (window as any).__photoUrls.revoked)).toEqual(['blob:oreum-1', 'blob:oreum-2'])
})

test('revokes all previews after successful logout', async ({ page }) => {
  await reachPhotoStep(page)
  await page.locator('#photos').setInputFiles([file('first.jpg'), file('second.jpg')])
  await page.route('**/api/v1/auth/logout', route => route.fulfill({ status: 204 }))

  await page.getByRole('button', { name: '로그아웃' }).click()

  await expect(page.getByRole('heading', { name: '현장 사진 추가' })).toBeHidden()
  expect(await page.evaluate(() => (window as any).__photoUrls.revoked)).toEqual(['blob:oreum-1', 'blob:oreum-2'])
})
