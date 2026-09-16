import { expect, test } from '@playwright/test'

test.use({ viewport: { width: 360, height: 800 } })

const pngBytes = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==',
  'base64',
)

function mockBaseRoutes(page: import('@playwright/test').Page, profile: Record<string, unknown>) {
  return Promise.all([
    page.route('**/api/v1/public/integrations', route => route.fulfill({
      json: { kakao: { oauthEnabled: true, maps: { enabled: false, javascriptKey: null } } },
    })),
    page.route('**/api/v1/oreums?size=1', route => route.fulfill({
      json: { items: [{ id: 'oreum-1', name: '검수오름', region: '제주', difficulty: '쉬움', synthetic: true, altitudeMeters: 123, summary: '검수용 오름' }] },
    })),
    page.route('**/api/v1/oreums/oreum-1', route => route.fulfill({
      json: { mapLocation: { latitude: 33.5, longitude: 126.5, label: '검수 정상', radiusMeters: 100 } },
    })),
    page.route('**/api/v1/me/profile', route => {
      if (route.request().method() === 'PATCH') {
        return route.fulfill({ json: { userRef: 'kakao-1', role: 'MEMBER', displayName: '오름지기', hasAvatar: false } })
      }
      return route.fulfill({ json: profile })
    }),
    page.route('**/api/v1/me/progress', route => route.fulfill({
      json: { approvedOreums: 0, totalOreums: 1, earnedBadges: [] },
    })),
    page.route('**/api/v1/me/verifications', route => route.fulfill({ json: [] })),
  ])
}

test('offers nickname and photo registration right after Kakao login', async ({ page }) => {
  await mockBaseRoutes(page, { userRef: 'kakao-1', role: 'MEMBER', displayName: null, hasAvatar: false })
  let patchedName: string | null = null
  let avatarUploaded = false
  await page.route('**/api/v1/me/profile', route => {
    if (route.request().method() === 'PATCH') {
      patchedName = (route.request().postDataJSON() as { displayName?: string }).displayName ?? null
    }
    return route.fallback()
  })
  await page.route('**/api/v1/me/avatar', route => {
    if (route.request().method() === 'POST') {
      avatarUploaded = true
      return route.fulfill({ json: { userRef: 'kakao-1', role: 'MEMBER', displayName: '오름지기', hasAvatar: true } })
    }
    return route.fallback()
  })
  await page.route('**/api/v1/me/avatar/access-link', route => route.fulfill({
    json: { url: `data:image/png;base64,${pngBytes.toString('base64')}` },
  }))

  await page.goto('/?login=kakao')

  const dialog = page.getByRole('dialog', { name: '프로필 설정' })
  await expect(dialog).toBeVisible()
  await dialog.getByLabel('닉네임').fill('오름지기')
  await dialog.getByLabel('프로필 사진').setInputFiles({
    name: 'me.png', mimeType: 'image/png', buffer: pngBytes,
  })
  await dialog.getByRole('button', { name: '프로필 저장' }).click()

  await expect(dialog).not.toBeVisible()
  expect(patchedName).toBe('오름지기')
  expect(avatarUploaded).toBe(true)
  await expect(page.getByText('오름지기 님')).toBeVisible()
  await expect(page.getByRole('img', { name: '프로필 사진' })).toBeVisible()
})

test('lets members reopen profile settings and skip onboarding', async ({ page }) => {
  await mockBaseRoutes(page, { userRef: 'kakao-1', role: 'MEMBER', displayName: '기존닉', hasAvatar: false })

  await page.goto('/?login=kakao')

  const dialog = page.getByRole('dialog', { name: '프로필 설정' })
  await expect(dialog).toBeVisible()
  await dialog.getByRole('button', { name: '다음에 하기' }).click()
  await expect(dialog).not.toBeVisible()

  await page.getByRole('button', { name: '프로필 설정' }).click()
  await expect(dialog).toBeVisible()
  await expect(dialog.getByLabel('닉네임')).toHaveValue('기존닉')
})

test('lets members delete their profile photo', async ({ page }) => {
  await mockBaseRoutes(page, { userRef: 'kakao-1', role: 'MEMBER', displayName: '기존닉', hasAvatar: true })
  await page.route('**/api/v1/me/avatar/access-link', route => route.fulfill({
    json: { url: `data:image/png;base64,${pngBytes.toString('base64')}` },
  }))
  let deleted = false
  await page.route('**/api/v1/me/avatar', route => {
    if (route.request().method() === 'DELETE') {
      deleted = true
      return route.fulfill({ status: 204 })
    }
    return route.fallback()
  })

  await page.goto('/?login=kakao')
  await page.getByRole('button', { name: '프로필 설정' }).click()

  const dialog = page.getByRole('dialog', { name: '프로필 설정' })
  await dialog.getByRole('button', { name: '사진 삭제' }).click()

  await expect.poll(() => deleted).toBe(true)
  await expect(dialog.getByRole('img', { name: '현재 프로필 사진' })).not.toBeVisible()
  await expect(page.getByRole('img', { name: '프로필 사진' })).not.toBeVisible()
})

test('keeps saving the selected photo when the dialog is closed while saving', async ({ page }) => {
  await mockBaseRoutes(page, { userRef: 'kakao-1', role: 'MEMBER', displayName: null, hasAvatar: false })
  let avatarUploaded = false
  let releasePatch: () => void = () => {}
  const patchGate = new Promise<void>(resolve => { releasePatch = resolve })
  await page.route('**/api/v1/me/profile', route => {
    if (route.request().method() === 'PATCH') {
      return patchGate.then(() => route.fulfill({
        json: { userRef: 'kakao-1', role: 'MEMBER', displayName: '오름지기', hasAvatar: false },
      }))
    }
    return route.fallback()
  })
  await page.route('**/api/v1/me/avatar', route => {
    if (route.request().method() === 'POST') {
      avatarUploaded = true
      return route.fulfill({ json: { userRef: 'kakao-1', role: 'MEMBER', displayName: '오름지기', hasAvatar: true } })
    }
    return route.fallback()
  })
  await page.route('**/api/v1/me/avatar/access-link', route => route.fulfill({
    json: { url: `data:image/png;base64,${pngBytes.toString('base64')}` },
  }))

  await page.goto('/?login=kakao')

  const dialog = page.getByRole('dialog', { name: '프로필 설정' })
  await dialog.getByLabel('닉네임').fill('오름지기')
  await dialog.getByLabel('프로필 사진').setInputFiles({
    name: 'me.png', mimeType: 'image/png', buffer: pngBytes,
  })
  await dialog.getByRole('button', { name: '프로필 저장' }).click()

  await dialog.getByRole('button', { name: '다음에 하기' }).click({ force: true })
  await page.keyboard.press('Escape')
  await expect(dialog).toBeVisible()

  releasePatch()
  await expect.poll(() => avatarUploaded).toBe(true)
  await expect(dialog).not.toBeVisible()
})

test('refreshes the avatar link when the signed URL expires', async ({ page }) => {
  await mockBaseRoutes(page, { userRef: 'kakao-1', role: 'MEMBER', displayName: '기존닉', hasAvatar: true })
  let linkCalls = 0
  await page.route('**/api/v1/me/avatar/access-link', route => {
    linkCalls++
    const url = linkCalls === 1
      ? '/expired-avatar.png'
      : `data:image/png;base64,${pngBytes.toString('base64')}`
    return route.fulfill({ json: { url } })
  })
  await page.route('**/expired-avatar.png', route => route.fulfill({ status: 403 }))

  await page.goto('/?login=kakao')

  const avatar = page.getByRole('img', { name: '프로필 사진' })
  await expect(avatar).toBeVisible()
  await expect.poll(() => linkCalls).toBe(2)
})
