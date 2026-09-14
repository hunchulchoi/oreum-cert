import { computed, createApp, nextTick, onMounted, ref, watch } from 'vue'
import './style.css'
import './hero-adjust.css'

type Oreum = { id: string; name: string; region: string; difficulty: string; altitudeMeters: number; summary: string }
type MapLocation = { latitude: number; longitude: number; label: string; radiusMeters: number }
type IntegrationSettings = { kakao: { oauthEnabled: boolean; maps: { enabled: boolean; javascriptKey: string | null } } }
type Profile = { userRef: string; displayName: string | null }

type KakaoMaps = {
  load(callback: () => void): void
  LatLng: new (latitude: number, longitude: number) => unknown
  Map: new (element: HTMLElement, options: { center: unknown; level: number }) => unknown
  Marker: new (options: { position: unknown; map: unknown; title: string }) => { setMap(map: unknown): void }
  Circle: new (options: { center: unknown; radius: number; strokeWeight: number; strokeColor: string; strokeOpacity: number; fillColor: string; fillOpacity: number }) => { setMap(map: unknown): void }
}

declare global {
  interface Window { kakao?: { maps: KakaoMaps } }
}

let kakaoScript: Promise<KakaoMaps> | null = null

const KAKAO_LOAD_TIMEOUT_MS = 8000

function loadKakaoMaps(javascriptKey: string) {
  if (window.kakao?.maps) return Promise.resolve(window.kakao.maps)
  if (kakaoScript) return kakaoScript
  kakaoScript = new Promise((resolve, reject) => {
    const script = document.createElement('script')
    let timer: ReturnType<typeof setTimeout>
    const fail = () => { clearTimeout(timer); script.remove(); reject(new Error('Kakao Maps unavailable')) }
    timer = setTimeout(fail, KAKAO_LOAD_TIMEOUT_MS)
    script.src = `https://dapi.kakao.com/v2/maps/sdk.js?appkey=${encodeURIComponent(javascriptKey)}&autoload=false`
    script.async = true
    script.onload = () => {
      if (!window.kakao?.maps) return fail()
      try {
        window.kakao.maps.load(() => { clearTimeout(timer); resolve(window.kakao!.maps) })
      } catch {
        fail()
      }
    }
    script.onerror = fail
    document.head.append(script)
  })
  kakaoScript.catch(() => { kakaoScript = null })
  return kakaoScript
}

const App = {
  setup() {
    const oreum = ref<Oreum | null>(null)
    const status = ref('중앙의 목표 지점으로 이동하면 인증할 수 있어요.')
    const busy = ref(false)
    const measured = ref(false)
    const challengeId = ref<string | null>(null)
    const photos = ref<File[]>([])
    const uploadBusy = ref(false)
    const uploadStatus = ref('')
    const verificationId = ref<string | null>(null)
    const submitted = ref(false)
    const locationPermissionPreflight = ref(false)
    const locationPermissionDenied = ref(false)
    const permissionCloseButton = ref<HTMLButtonElement | null>(null)
    const permissionRequestButton = ref<HTMLButtonElement | null>(null)
    const locationTrigger = ref<HTMLElement | null>(null)
    const integrations = ref<IntegrationSettings | null>(null)
    const profile = ref<Profile | null>(null)
    const mapElement = ref<HTMLElement | null>(null)
    const mapLocation = ref<MapLocation | null>(null)
    const mapStatus = ref('')
    const mapReady = ref(false)
    const mapLoading = ref(false)
    const verdict = ref<'QUALIFIED' | 'REVIEW_REQUIRED' | null>(null)
    const distanceBucket = ref<number | null>(null)
    const radiusMeters = computed(() => mapLocation.value?.radiusMeters ?? null)
    const photoInput = ref<HTMLInputElement | null>(null)
    const dialDistance = computed(() => distanceBucket.value === null ? '—' : distanceBucket.value + 'm')
    const dialRadius = computed(() => radiusMeters.value === null ? '—' : radiusMeters.value + 'm')
    const dialLabel = computed(() => radiusMeters.value === null ? 'GPS 인증 반경 확인 중' : `GPS 인증 반경 ${radiusMeters.value}m`)
    const resultBadge = computed(() => !measured.value ? '—' : verdict.value === 'QUALIFIED' ? '완료' : '검토 필요')
    const stepOneState = computed(() => !measured.value ? '진행 전' : verdict.value === 'QUALIFIED' ? '확인 완료' : '검토 필요')
    const ctaLabel = computed(() => busy.value ? '위치 측정 중…' : verdict.value === 'QUALIFIED' ? '위치 인증 완료' : verdict.value === 'REVIEW_REQUIRED' ? '검토 필요 · 사진 첨부하기' : '⌾ 인증 지점 확인  →')

    watch([locationPermissionDenied, locationPermissionPreflight], async ([denied, preflight]) => {
      if (!denied && !preflight) return
      await nextTick()
      if (denied) permissionCloseButton.value?.focus()
      else permissionRequestButton.value?.focus()
    })

    onMounted(async () => {
      try {
        const [response, integrationResponse, profileResponse] = await Promise.all([
          fetch('/api/v1/oreums?size=1'),
          fetch('/api/v1/public/integrations'),
          fetch('/api/v1/me/profile'),
        ])
        const data = await response.json()
        oreum.value = data.items[0]
        if (integrationResponse.ok) integrations.value = await integrationResponse.json()
        if (profileResponse.ok) profile.value = await profileResponse.json()
        await loadSelectedOreumMap()
      } catch {
        status.value = '오름 정보를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.'
      }
    })

    async function loadSelectedOreumMap() {
      if (!oreum.value || mapLoading.value) return
      mapLoading.value = true
      try {
        const detailResponse = await fetch(`/api/v1/oreums/${oreum.value.id}`)
        if (!detailResponse.ok) throw new Error('map location unavailable')
        const detail = await detailResponse.json() as { mapLocation?: MapLocation }
        if (!detail.mapLocation) throw new Error('map location unavailable')
        mapLocation.value = detail.mapLocation
      } catch {
        mapLocation.value = null
        mapStatus.value = '인증 지점 정보를 불러오지 못했습니다. 인증은 GPS로 계속 진행할 수 있어요.'
        mapLoading.value = false
        return
      }
      if (!integrations.value?.kakao.maps.enabled || !integrations.value.kakao.maps.javascriptKey) {
        mapLoading.value = false
        return
      }
      try {
        await nextTick()
        const maps = await loadKakaoMaps(integrations.value.kakao.maps.javascriptKey)
        if (!mapElement.value) return
        mapElement.value.replaceChildren()
        const center = new maps.LatLng(mapLocation.value.latitude, mapLocation.value.longitude)
        const map = new maps.Map(mapElement.value, { center, level: 4 })
        new maps.Marker({ position: center, map, title: `${oreum.value.name} 인증 지점` }).setMap(map)
        new maps.Circle({ center, radius: mapLocation.value.radiusMeters, strokeWeight: 2, strokeColor: '#f87828', strokeOpacity: .85, fillColor: '#f87828', fillOpacity: .16 }).setMap(map)
        mapReady.value = true
      } catch {
        mapStatus.value = '지도를 불러오지 못했습니다. 인증은 GPS로 계속 진행할 수 있어요.'
      } finally {
        mapLoading.value = false
      }
    }

    async function retryMap() {
      if (mapLoading.value) return
      mapStatus.value = ''
      mapReady.value = false
      await loadSelectedOreumMap()
    }

    async function logout() {
      await fetch('/api/v1/auth/logout', { method: 'POST' })
      profile.value = null
      verificationId.value = null
      submitted.value = false
      measured.value = false
      verdict.value = null
      distanceBucket.value = null
      challengeId.value = null
      photos.value = []
      uploadStatus.value = ''
    }

    async function measure() {
      if (!oreum.value || busy.value || measured.value) return
      if (!locationTrigger.value) locationTrigger.value = document.activeElement instanceof HTMLElement ? document.activeElement : null
      busy.value = true
      locationPermissionDenied.value = false
      status.value = '위치 권한을 확인하는 중입니다.'
      try {
        const challengeResponse = await fetch(`/api/v1/oreums/${oreum.value.id}/location-challenges`, { method: 'POST' })
        if (!challengeResponse.ok) {
          status.value = '위치 인증을 시작하지 못했습니다. 잠시 후 다시 시도해 주세요.'
          return
        }
        const challenge = await challengeResponse.json()
        challengeId.value = challenge.id
        const position = await new Promise<GeolocationPosition>((resolve, reject) =>
          navigator.geolocation
            ? navigator.geolocation.getCurrentPosition(resolve, reject, { enableHighAccuracy: true, timeout: 10000, maximumAge: 0 })
            : reject(new Error('geolocation unavailable'))
        )
        const response = await fetch('/api/v1/location-decisions', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', 'Idempotency-Key': crypto.randomUUID() },
          body: JSON.stringify({
            nonce: challenge.nonce,
            latitude: position.coords.latitude,
            longitude: position.coords.longitude,
            accuracyMeters: position.coords.accuracy,
            measuredAt: new Date(position.timestamp).toISOString()
          })
        })
        if (!response.ok) {
          status.value = '위치 인증 판정을 완료하지 못했습니다. 잠시 후 다시 시도해 주세요.'
          return
        }
        const decision = await response.json()
        if (decision.verdict === 'OUT_OF_RANGE') {
          status.value = '인증 범위를 벗어났습니다. 인증 지점에 가까워진 뒤 다시 시도해 주세요.'
          return
        }
        measured.value = true
        verdict.value = decision.verdict === 'QUALIFIED' ? 'QUALIFIED' : 'REVIEW_REQUIRED'
        distanceBucket.value = decision.distanceBucketMeters ?? null
        status.value = decision.verdict === 'QUALIFIED'
          ? `인증 기준을 충족했습니다 · 거리 약 ${decision.distanceBucketMeters}m`
          : '자동 인증 대신 검토가 필요합니다. 현장 사진을 첨부해 주세요.'
      } catch (error) {
        const code = typeof error === 'object' && error !== null && 'code' in error
          ? (error as { code?: unknown }).code
          : undefined
        locationPermissionDenied.value = code === 1
        status.value = code === 1
          ? '위치를 가져오지 못했습니다. 브라우저 위치 권한을 허용한 뒤 다시 시도해 주세요.'
          : code === 3
            ? '위치 측정 시간이 초과되었습니다. 신호가 좋은 곳에서 다시 시도해 주세요.'
            : '위치를 가져오지 못했습니다. 잠시 후 다시 시도해 주세요.'
      } finally {
        busy.value = false
      }
    }

    function trapPermissionModalFocus(event: KeyboardEvent) {
      const controls = Array.from((event.currentTarget as HTMLElement).querySelectorAll<HTMLButtonElement>('button:not(:disabled)'))
      const first = controls[0]
      const last = controls[controls.length - 1]
      if (!first || !last) return
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault()
        last.focus()
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault()
        first.focus()
      }
    }

    async function closePermissionModal() {
      locationPermissionDenied.value = false
      locationPermissionPreflight.value = false
      await nextTick()
      locationTrigger.value?.focus()
    }

    function openLocationPermissionPreflight() {
      if (!oreum.value || busy.value || measured.value) return
      locationTrigger.value = document.activeElement instanceof HTMLElement ? document.activeElement : null
      locationPermissionPreflight.value = true
    }

    function primaryAction() {
      if (verdict.value === 'REVIEW_REQUIRED') {
        photoInput.value?.focus()
        return
      }
      openLocationPermissionPreflight()
    }

    function requestLocationPermission() {
      locationPermissionPreflight.value = false
      measure()
    }

    function selectPhotos(event: Event) {
      if (submitted.value || uploadBusy.value) return
      photos.value = Array.from((event.target as HTMLInputElement).files ?? [])
      uploadStatus.value = photos.value.length ? `${photos.value.length}장을 선택했습니다. 첫 번째 사진이 대표 사진입니다.` : ''
    }

    async function submitPhotos() {
      if (uploadBusy.value || submitted.value) return
      if (!oreum.value || !photos.value.length) {
        uploadStatus.value = '대표 사진을 포함해 1~10장을 선택해 주세요.'
        return
      }
      if (photos.value.length > 10) {
        uploadStatus.value = '사진은 최대 10장까지 제출할 수 있습니다.'
        return
      }
      uploadBusy.value = true
      uploadStatus.value = '비공개 보관용 사진을 준비하는 중입니다.'
      try {
        if (!verificationId.value) {
          const created = await fetch(`/api/v1/oreums/${oreum.value.id}/verifications`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(challengeId.value ? { locationChallengeId: challengeId.value } : {})
          })
          if (!created.ok) {
            const problem = await created.json().catch(() => null) as { code?: string } | null
            if (created.status === 403 && problem?.code === 'MEMBER_SUSPENDED') throw new Error('member suspended')
            throw new Error('verification creation failed')
          }
          const verification = await created.json()
          verificationId.value = verification.verificationId
        }
        const form = new FormData()
        photos.value.forEach(photo => form.append('files', photo))
        form.append('coverIndex', '1')
        const uploaded = await fetch(`/api/v1/verifications/${verificationId.value}/photos`, { method: 'POST', body: form })
        if (!uploaded.ok) {
          const problem = await uploaded.json().catch(() => null) as { code?: string } | null
          if (uploaded.status === 403 && problem?.code === 'MEMBER_SUSPENDED') throw new Error('member suspended')
          if (uploaded.status === 404) {
            verificationId.value = null
            throw new Error('verification missing')
          }
          if (uploaded.status === 409) throw new Error('photo batch conflict')
          throw new Error('photo upload failed')
        }
        submitted.value = true
        uploadStatus.value = '사진을 비공개로 저장했습니다. 검토 대기 상태로 처리됩니다.'
      } catch (error) {
        const message = error instanceof Error ? error.message : ''
        uploadStatus.value = message === 'member suspended'
          ? '현재 계정은 인증과 사진 제출을 할 수 없습니다. 계정 상태를 확인해 주세요.'
          : message === 'verification missing'
            ? '인증 기록을 찾을 수 없습니다. 다시 제출해 주세요.'
            : message === 'photo batch conflict'
              ? '이미 다른 사진이 등록된 인증이 있습니다. 검토가 끝난 뒤 다시 시도해 주세요.'
              : '사진을 제출하지 못했습니다. 형식·용량을 확인한 뒤 다시 시도해 주세요.'
      } finally {
        uploadBusy.value = false
      }
    }

    return { oreum, status, busy, measured, verdict, distanceBucket, radiusMeters, photoInput, primaryAction, dialDistance, dialRadius, dialLabel, resultBadge, stepOneState, ctaLabel, locationPermissionPreflight, locationPermissionDenied, permissionCloseButton, permissionRequestButton, trapPermissionModalFocus, closePermissionModal, openLocationPermissionPreflight, requestLocationPermission, photos, uploadBusy, uploadStatus, submitted, selectPhotos, submitPhotos, integrations, profile, mapElement, mapLocation, mapStatus, mapReady, mapLoading, retryMap, logout }
  },
  template: `
    <main class="app">
      <div v-if="locationPermissionPreflight || locationPermissionDenied" class="permission-modal" role="dialog" aria-modal="true" aria-labelledby="permission-title">
        <div class="permission-modal__backdrop" @click="closePermissionModal"></div>
        <section class="permission-modal__panel" @keydown.esc="closePermissionModal" @keydown.tab="trapPermissionModalFocus">
          <button ref="permissionCloseButton" class="permission-modal__close" type="button" aria-label="안내 닫기" @click="closePermissionModal">×</button>
          <template v-if="locationPermissionPreflight">
            <p class="permission-modal__icon" aria-hidden="true">⌾</p><h2 id="permission-title">위치 인증 전에 확인해 주세요</h2>
            <p class="permission-modal__summary">위치 권한을 차단하면 이 기기에서는 인증을 진행할 수 없어요.</p>
            <p class="permission-modal__hint">차단한 뒤에도 브라우저 설정에서 위치를 다시 허용하면 인증할 수 있어요.</p>
            <p class="permission-modal__note">위치는 인증 판정에만 사용되고, 원본 좌표는 저장하지 않습니다.</p>
            <button ref="permissionRequestButton" type="button" @click="requestLocationPermission">위치 권한 요청하기</button>
          </template>
          <template v-else>
            <p class="permission-modal__icon" aria-hidden="true">⌾</p><h2 id="permission-title">위치 권한이 필요해요</h2>
            <p class="permission-modal__summary">휴대폰 브라우저에서 위치 권한을 허용해 주세요.</p>
            <p class="permission-modal__hint">한 번 차단한 권한은 이 화면에서 바로 다시 물어볼 수 없어요.</p>
            <ol class="permission-modal__steps" aria-label="모바일 위치 권한 허용 방법">
              <li>브라우저의 <strong>사이트 정보 또는 설정</strong>을 엽니다.</li>
              <li><strong>oreum.devfor.link</strong>의 위치를 <strong>허용</strong>으로 바꿉니다.</li>
              <li>이 화면으로 돌아와 다시 시도합니다.</li>
            </ol>
            <p class="permission-modal__note">기기마다 메뉴 이름은 조금 다를 수 있어요. 위치는 인증 판정에만 사용됩니다.</p>
            <button type="button" @click="locationPermissionDenied = false; measure()">설정 후 다시 시도하기</button>
          </template>
        </section>
      </div>
      <section class="hero-frame">
        <header class="header">
          <div><strong>OREUM CERT</strong><p>오름을 걷는, 또 하나의 기록</p></div>
          <div class="demo">
            <template v-if="profile"><span class="member-name">{{ profile.displayName || profile.userRef }} 님</span><button class="logout" type="button" @click="logout">로그아웃</button></template>
            <a v-else-if="integrations?.kakao.oauthEnabled" class="kakao-login" href="/api/v1/auth/kakao">카카오로 시작하기</a>
            <template v-else><b>MVP DEMO</b><span>지금은, 가볍게 경험해보세요.</span></template>
          </div>
        </header>
        <section class="terrain">
          <aside class="oreum-record">
            <small>선택한 오름</small><h1>{{ oreum?.name || '새별오름' }}</h1><b>해발 {{ oreum?.altitudeMeters || 519 }}m</b>
            <em>{{ oreum?.difficulty || '쉬움' }}</em><p>{{ oreum?.summary || '넓은 능선과 탁 트인 조망이 매력적인 오름' }}</p>
            <hr><dl><div><dt>▲</dt><dd>{{ oreum?.region || '제주특별자치도 애월읍' }}</dd></div><div><dt>●</dt><dd>인증 지점<br>정상 부근</dd></div><div><dt>▤</dt><dd>권장 소요 시간<br>약 1~2시간</dd></div></dl>
          </aside>
          <div class="dial" :class="{ done: verdict === 'QUALIFIED', review: verdict === 'REVIEW_REQUIRED' }" :aria-label="dialLabel">
            <span class="compass north">N</span><span class="compass west">W</span><span class="compass east">E</span><span class="compass south">S</span>
            <div class="outer-ring"></div><div class="inner-ring"></div><div class="mountain">▲<small>{{ oreum?.name || '새별오름' }}<br>{{ oreum?.altitudeMeters || 519 }}m</small></div><div class="target"><i></i><b>{{ dialDistance }}</b></div><strong class="radius">{{ dialRadius }}<small>인증 기준</small></strong>
          </div>
          <button class="position-chip" @click="openLocationPermissionPreflight" :disabled="busy || measured || !oreum">⌾ 내 위치</button>
        </section>
        <section v-if="integrations?.kakao.maps.enabled" class="map-section" aria-labelledby="map-title">
          <div class="map-heading"><div><h2 id="map-title">오름 인증 지점</h2><p>{{ mapLocation ? mapLocation.label + ' · 인증 반경 ' + mapLocation.radiusMeters + 'm' : '카카오맵에서 인증 지점을 확인하세요.' }}</p></div><span>지도가 열리지 않아도 위치 인증은 계속할 수 있어요</span></div>
          <div ref="mapElement" class="kakao-map" :data-map-ready="mapReady || undefined" :role="mapReady ? 'img' : undefined" :aria-label="mapReady ? (oreum?.name || '오름') + ' 인증 지점 지도' : undefined" :aria-hidden="mapReady ? undefined : 'true'"></div>
          <p class="map-status" role="status">{{ mapStatus || (mapLoading ? '지도를 불러오는 중…' : '') }}</p>
          <button v-if="mapStatus || mapLoading" type="button" class="map-retry" @click="retryMap">{{ mapLoading ? '지도 불러오는 중…' : '지도 다시 불러오기' }}</button>
        </section>
        <section class="result" aria-live="polite"><span class="info">i</span><div><b>{{ measured ? '위치 판정 결과' : '위치 인증을 시작해 주세요.' }}</b><p>{{ status }}</p></div><strong>{{ resultBadge }}<small v-if="!measured">아직 측정 전</small></strong></section>
        <section class="steps"><div class="steps-heading"><h2>인증 진행 상황</h2><p>오름 인증은 이렇게 진행돼요.</p></div><div class="step-line"><i></i><i></i></div><article :class="{ active: measured }" :aria-current="measured ? undefined : 'step'"><b>1</b><span class="step-icon">⌾</span><strong>GPS 위치 확인</strong><em>{{ stepOneState }}</em></article><article :class="{ active: measured }" :aria-current="measured ? 'step' : undefined"><b>2</b><span class="step-icon">▣</span><strong>현장 사진 촬영</strong><em>{{ measured ? '사진을 첨부해요' : '곧 진행돼요' }}</em></article><article><b>3</b><span class="step-icon">▤</span><strong>간단한 한 줄 리뷰</strong><em>곧 진행돼요</em></article></section>
        <button class="primary-action" @click="primaryAction" :disabled="busy || verdict === 'QUALIFIED' || !oreum">{{ ctaLabel }}</button>
        <p class="privacy">▣ 이용자의 위치와 촬영한 사진은 오름 인증 목적으로만 사용되며, 안전하게 보호됩니다.</p>
        <nav><b>⌂<span>오름하기</span></b><b>⌑<span>기록하기</span></b><b>△<span>나의 오름</span></b><b>☰<span>더보기</span></b></nav>
      </section>
      <section v-if="measured" class="photo-submit"><label for="photos">현장 사진 <small>JPEG · PNG · WebP / 장당 10MB · 최대 10장</small></label><input id="photos" ref="photoInput" type="file" accept="image/jpeg,image/png,image/webp" multiple :disabled="submitted || uploadBusy" @change="selectPhotos"><p aria-live="polite">{{ uploadStatus || '대표 사진은 첫 번째로 선택한 사진입니다. EXIF 위치 정보는 제거해 비공개 보관합니다.' }}</p><button @click="submitPhotos" :disabled="uploadBusy || !photos.length || submitted">{{ submitted ? '사진 제출 완료' : uploadBusy ? '사진 제출 중…' : '사진 제출하기' }}</button></section>
    </main>`
}

createApp(App).mount('#app')
