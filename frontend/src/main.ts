import { computed, createApp, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import './style.css'
import './hero-adjust.css'
import './logo.css'
import './basalt-trail.css'
import './flow-stage.css'

type Oreum = { id: string; name: string; region: string; difficulty: string; altitudeMeters: number; summary: string; synthetic: boolean }
type DiscoveryItem = Oreum & {
  pointLabel: string | null
  pointRadiusMeters: number | null
  pointLoadFailed: boolean
}
type MapLocation = { latitude: number; longitude: number; label: string; radiusMeters: number }
type IntegrationSettings = { kakao: { oauthEnabled: boolean; maps: { enabled: boolean; javascriptKey: string | null } } }
type Profile = { userRef: string; displayName: string | null; hasAvatar: boolean }
type ProgressSnapshot = { approvedOreums: number; totalOreums: number; earnedBadges: number[] }
type VerificationStatus = 'UPLOADED' | 'PROCESSING' | 'REVIEW_PENDING' | 'APPROVED' | 'REJECTED'
type LocationVerdict = 'QUALIFIED' | 'OUT_OF_RANGE' | 'REVIEW_REQUIRED'
type MyVerification = {
  verificationId: string
  oreumId: string
  status: VerificationStatus
  reason: string | null
  updatedAt: string
  location: {
    verdict: LocationVerdict
    reasonCode: string | null
    distanceBucketMeters: number | null
    accuracyBucketMeters: number | null
    measuredAgeSeconds: number | null
    policyVersion: number | null
  } | null
  album: { photos: { photoId: string; cover: boolean; contentType: string }[] }
}

const AUTHENTICATED_SESSION_MARKER = 'oreum.authenticated-session'
const SELECTED_OREUM_MARKER = 'oreum.selected-id'
const AUTH_RESUME_MARKER = 'oreum.auth-resume'
const CERTIFICATION_DOCUMENT_TITLE = '오름 인증 | OREUM CERT'
const RECORD_DOCUMENT_TITLE = '인증 기록 | OREUM CERT'
type AuthResume = { step: 'LOCATION' | 'PHOTO'; verificationId?: string }
type OreumLoadState = 'loading' | 'empty' | 'error' | 'ready'
type OreumLoadErrorKind = 'server' | 'network' | 'invalid'
type DiscoveryState = 'idle' | 'loading' | 'empty' | 'error' | 'results'
type SelectedPhoto = { id: string; file: File; previewUrl: string }
type PhotoRejection = { id: string; name: string; reason: string }

class OreumLoadError extends Error {
  constructor(readonly kind: OreumLoadErrorKind) {
    super(kind)
  }
}

function isOreum(value: unknown): value is Oreum {
  if (typeof value !== 'object' || value === null) return false
  const candidate = value as Record<string, unknown>
  return typeof candidate.id === 'string'
    && typeof candidate.name === 'string'
    && typeof candidate.region === 'string'
    && typeof candidate.difficulty === 'string'
    && typeof candidate.summary === 'string'
    && typeof candidate.synthetic === 'boolean'
    && typeof candidate.altitudeMeters === 'number'
    && Number.isFinite(candidate.altitudeMeters)
}

type KakaoOverlay = { setMap(map: unknown): void }
type KakaoMapInstance = { setBounds(bounds: unknown): void; setCenter(center: unknown): void }
type KakaoMaps = {
  load(callback: () => void): void
  LatLng: new (latitude: number, longitude: number) => unknown
  LatLngBounds: new () => { extend(point: unknown): void }
  Map: new (element: HTMLElement, options: { center: unknown; level: number }) => KakaoMapInstance
  Marker: new (options: { position: unknown; map: unknown; title: string }) => KakaoOverlay
  Circle: new (options: { center: unknown; radius: number; strokeWeight: number; strokeColor: string; strokeOpacity: number; fillColor: string; fillOpacity: number }) => KakaoOverlay
  CustomOverlay: new (options: { position: unknown; content: string; xAnchor?: number; yAnchor?: number }) => KakaoOverlay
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

function verificationStatusLabel(status: VerificationStatus) {
  switch (status) {
    case 'UPLOADED': return '접수됨'
    case 'PROCESSING': return '처리 중'
    case 'REVIEW_PENDING': return '검토 대기'
    case 'APPROVED': return '승인됨'
    case 'REJECTED': return '반려됨'
  }
}

function locationVerdictLabel(verdict: LocationVerdict) {
  switch (verdict) {
    case 'QUALIFIED': return '위치 확인 완료'
    case 'REVIEW_REQUIRED': return '위치 수동 검토 필요'
    case 'OUT_OF_RANGE': return '인증 범위 밖'
  }
}

function formatKoreanDateTime(value: string) {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '확인할 수 없음'
  return new Intl.DateTimeFormat('ko-KR', {
    year: 'numeric', month: 'long', day: 'numeric', hour: '2-digit', minute: '2-digit',
  }).format(date)
}

function hasSubmittedEvidence(record: MyVerification) {
  return record.album.photos.length > 0
    || record.status === 'PROCESSING'
    || record.status === 'REVIEW_PENDING'
    || record.status === 'APPROVED'
    || record.status === 'REJECTED'
}

const App = {
  setup() {
    const oreum = ref<Oreum | null>(null)
    const oreumLoadState = ref<OreumLoadState>('loading')
    const oreumLoadMessage = ref('')
    const oreumRetryBusy = ref(false)
    const oreumRetryButton = ref<HTMLButtonElement | null>(null)
    const discoveryQuery = ref('')
    const discoveryItems = ref<DiscoveryItem[]>([])
    const discoveryState = ref<DiscoveryState>('idle')
    const discoveryMessage = ref('')
    const discoveryBusy = ref(false)
    const discoveryRetryButton = ref<HTMLButtonElement | null>(null)
    const oreumSwitchOpen = ref(false)
    const pendingOreum = ref<Oreum | null>(null)
    const oreumSwitchCancelButton = ref<HTMLButtonElement | null>(null)
    const oreumSwitchTrigger = ref<HTMLElement | null>(null)
    const status = ref('GPS 버튼을 누르면 합성 데이터 기준의 데모 위치 판정을 시작합니다.')
    const busy = ref(false)
    const measured = ref(false)
    const challengeId = ref<string | null>(null)
    const photos = ref<SelectedPhoto[]>([])
    const photoRejections = ref<PhotoRejection[]>([])
    const coverPhotoId = ref<string | null>(null)
    const uploadRetryLocked = ref(false)
    const uploadBusy = ref(false)
    const uploadStatus = ref('')
    const verificationId = ref<string | null>(null)
    const submitted = ref(false)
    const activeVerification = ref<MyVerification | null>(null)
    const receiptStatusUnavailable = ref(false)
    const receiptRefreshBusy = ref(false)
    const recordOpen = ref(false)
    const navigationSection = ref<'certification' | 'record'>(window.location.hash === '#record' ? 'record' : 'certification')
    document.title = navigationSection.value === 'record' ? RECORD_DOCUMENT_TITLE : CERTIFICATION_DOCUMENT_TITLE
    const navigationStatus = ref('')
    const certificationNavigationButton = ref<HTMLButtonElement | null>(null)
    const recordCloseButton = ref<HTMLButtonElement | null>(null)
    const recordAction = ref<HTMLButtonElement | null>(null)
    const recordTrigger = ref<HTMLElement | null>(null)
    const locationPermissionPreflight = ref(false)
    const locationPermissionDenied = ref(false)
    const permissionCheckBusy = ref(false)
    const permissionCloseButton = ref<HTMLButtonElement | null>(null)
    const permissionRequestButton = ref<HTMLButtonElement | null>(null)
    const locationTrigger = ref<HTMLElement | null>(null)
    const integrations = ref<IntegrationSettings | null>(null)
    const profile = ref<Profile | null>(null)
    const progress = ref<ProgressSnapshot | null>(null)
    const integrationsResolved = ref(false)
    const profileResolved = ref(false)
    const initialUrl = new URL(window.location.href)
    const loginResult = initialUrl.searchParams.get('login')
    const authNotice = ref(loginResult === 'cancelled'
      ? '카카오 로그인이 취소되었습니다. 인증하려면 다시 시작해 주세요.'
      : loginResult === 'failed'
        ? '카카오 로그인을 완료하지 못했습니다. 잠시 후 다시 시도해 주세요.'
        : '')
    const logoutBusy = ref(false)
    const logoutStatus = ref('')
    const profileSetupOpen = ref(false)
    const profileName = ref('')
    const profilePhoto = ref<File | null>(null)
    const profilePhotoPreview = ref('')
    const profileBusy = ref(false)
    const profileStatus = ref('')
    const avatarUrl = ref<string | null>(null)
    const avatarFailedUrl = ref<string | null>(null)
    const profileNameInput = ref<HTMLInputElement | null>(null)
    const profilePhotoInput = ref<HTMLInputElement | null>(null)
    const profileSetupCloseButton = ref<HTMLButtonElement | null>(null)
    const profileSetupTrigger = ref<HTMLElement | null>(null)
    const mapElement = ref<HTMLElement | null>(null)
    const mapLocation = ref<MapLocation | null>(null)
    const measuredPosition = ref<{ latitude: number; longitude: number; accuracyMeters: number } | null>(null)
    const kakaoMaps = ref<KakaoMaps | null>(null)
    const kakaoMap = ref<KakaoMapInstance | null>(null)
    const mapStatus = ref('')
    const mapReady = ref(false)
    const mapLoading = ref(false)
    const verdict = ref<'QUALIFIED' | 'REVIEW_REQUIRED' | null>(null)
    const outOfRange = ref(false)
    const distanceBucket = ref<number | null>(null)
    const photoInput = ref<HTMLInputElement | null>(null)
    const cameraInput = ref<HTMLInputElement | null>(null)
    const photoSection = ref<HTMLElement | null>(null)
    const photoHeading = ref<HTMLElement | null>(null)
    const primaryActionButton = ref<HTMLButtonElement | null>(null)
    const receiptHeading = ref<HTMLElement | null>(null)
    const photoEditingLocked = computed(() => uploadBusy.value || uploadRetryLocked.value)
    const resultBadge = computed(() => outOfRange.value ? '범위 밖' : !measured.value ? '—' : verdict.value === 'QUALIFIED' ? '완료' : '검토 필요')
    const locationStageTitle = computed(() => outOfRange.value
      ? '인증 범위 밖입니다.'
      : measured.value
        ? '데모 위치 판정 결과'
        : oreum.value?.synthetic
          ? '데모 위치 판정을 시작해 주세요.'
          : '인증 지점에서 위치를 확인해 주세요.')
    const resultAnnouncement = computed(() => {
      const distance = distanceBucket.value === null ? '' : ` 거리 약 ${distanceBucket.value}미터.`
      if (outOfRange.value) return `인증 범위 밖입니다.${distance} ${status.value}`
      if (!measured.value) return `데모 위치 판정 측정 전. ${status.value}`
      return verdict.value === 'QUALIFIED'
        ? `데모 위치 판정 적합.${distance}`
        : `데모 위치 판정 검토 필요.${distance} 현장 사진을 첨부해 주세요.`
    })
    const stepOneState = computed(() => outOfRange.value ? '범위 밖' : !measured.value ? '진행 전' : verdict.value === 'QUALIFIED' ? '확인 완료' : '검토 필요')
    const stepTwoState = computed(() => submitted.value ? '접수 완료' : measured.value ? '사진을 첨부해요' : '곧 진행돼요')
    const ctaLabel = computed(() => busy.value ? 'GPS 위치 측정 중…' : permissionCheckBusy.value ? '위치 권한 확인 중…' : measured.value ? '현장 사진 선택하기' : outOfRange.value ? '인증 지점 다시 확인' : 'GPS 위치 확인 시작')
    const canStartCertification = computed(() => Boolean(profile.value)
      || (profileResolved.value && integrationsResolved.value && integrations.value?.kakao.oauthEnabled === false))
    const receiptVisible = computed(() => submitted.value && verificationId.value !== null)
    const reviewStatusLabel = computed(() => receiptStatusUnavailable.value
      ? '상태를 불러오지 못함'
      : activeVerification.value ? verificationStatusLabel(activeVerification.value.status) : '상태 확인 중')
    const receiptHeadline = computed(() => {
      if (receiptStatusUnavailable.value) return '사진 제출이 완료됐어요'
      switch (activeVerification.value?.status) {
        case 'APPROVED': return '인증이 완료됐어요'
        case 'REJECTED': return '인증이 반려됐어요'
        case 'REVIEW_PENDING':
        case 'PROCESSING': return '사진 접수가 완료됐어요'
        default: return '사진 제출이 완료됐어요'
      }
    })
    const formattedUpdatedAt = computed(() => activeVerification.value ? formatKoreanDateTime(activeVerification.value.updatedAt) : '')
    const formattedLocationVerdict = computed(() => activeVerification.value?.location ? locationVerdictLabel(activeVerification.value.location.verdict) : '위치 기록 없음')
    const photoCountLabel = computed(() => `${activeVerification.value?.album.photos.length ?? 0}장`)
    let sessionGeneration = 0
    let mapRequestToken = 0
    let discoveryRequestToken = 0

    watch([locationPermissionDenied, locationPermissionPreflight], async ([denied, preflight]) => {
      if (!denied && !preflight) return
      await nextTick()
      if (denied) permissionCloseButton.value?.focus()
      else permissionRequestButton.value?.focus()
    })

    onMounted(async () => {
      window.addEventListener('popstate', syncNavigationFromUrl)
      if (loginResult) {
        initialUrl.searchParams.delete('login')
        history.replaceState({}, '', `${initialUrl.pathname}${initialUrl.search}${initialUrl.hash}`)
      }
      await syncNavigationFromUrl()
      const oreumRequest = refreshInitialOreum(false)
      const integrationRequest = fetch('/api/v1/public/integrations')
        .then(async response => { if (response.ok) integrations.value = await response.json() })
        .catch(() => undefined)
        .finally(() => { integrationsResolved.value = true })
      const profileRequest = fetch('/api/v1/me/profile')
        .then(async response => response.ok ? await response.json() as Profile : null)
        .catch(() => null)
        .finally(() => { profileResolved.value = true })

      const loadedProfile = await profileRequest
      try {
        if (loadedProfile) {
          profile.value = loadedProfile
          void loadProgress()
          void loadAvatarUrl()
          try { sessionStorage.setItem(AUTHENTICATED_SESSION_MARKER, 'true') } catch { /* Storage can be unavailable in private contexts. */ }
          if (loginResult === 'kakao') {
            authNotice.value = '카카오 로그인이 완료되었습니다.'
            if (!loadedProfile.displayName || !loadedProfile.hasAvatar) openProfileSetup()
          }
        } else if (loginResult === 'kakao') {
          clearAuthenticatedSessionMarker()
          authNotice.value = '카카오 로그인 후 세션을 확인하지 못했습니다. 다시 로그인해 주세요.'
        } else if (loginResult === 'cancelled' || loginResult === 'failed') {
          clearAuthenticatedSessionMarker()
        } else {
          try {
            if (sessionStorage.getItem(AUTHENTICATED_SESSION_MARKER) === 'true') showSessionExpired()
          } catch { /* Anonymous fallback remains available without storage. */ }
        }
        await oreumRequest
        if (profile.value && oreumLoadState.value === 'ready') {
          const historyLoaded = await restoreMemberVerifications()
          if (historyLoaded) resumeAfterAuthentication()
          else if (profile.value && readAuthResume()) status.value = '이전 인증 진행 상태를 확인하지 못했습니다. 잠시 후 새로고침해 주세요.'
        }
        await integrationRequest
        if (oreumLoadState.value === 'ready') await loadSelectedOreumMap()
      } catch {
        status.value = '사용자 정보를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.'
      } finally {
        await syncNavigationFromUrl()
      }
    })

    onBeforeUnmount(() => {
      window.removeEventListener('popstate', syncNavigationFromUrl)
      clearPhotos()
      clearProfilePhoto()
    })

    async function loadInitialOreum() {
      let selectedId = initialUrl.searchParams.get('oreum')
      if (!selectedId) {
        try { selectedId = sessionStorage.getItem(SELECTED_OREUM_MARKER) } catch { /* Use the featured oreum when storage is unavailable. */ }
      }
      if (selectedId) {
        try {
          const selectedResponse = await fetch(`/api/v1/oreums/${encodeURIComponent(selectedId)}`)
          if (selectedResponse.status === 404 || selectedResponse.status === 410) {
            try { sessionStorage.removeItem(SELECTED_OREUM_MARKER) } catch { /* Stale storage cleanup is best effort. */ }
          } else if (!selectedResponse.ok) {
            throw new OreumLoadError('server')
          } else {
            let detail: unknown
            try { detail = await selectedResponse.json() } catch { throw new OreumLoadError('invalid') }
            if (typeof detail !== 'object' || detail === null || !isOreum((detail as { oreum?: unknown }).oreum)) {
              throw new OreumLoadError('invalid')
            }
            return (detail as { oreum: Oreum }).oreum
          }
        } catch (error) {
          if (error instanceof OreumLoadError) throw error
          throw new OreumLoadError('network')
        }
      }
      let response: Response
      try { response = await fetch('/api/v1/oreums?size=1') } catch { throw new OreumLoadError('network') }
      if (!response.ok) throw new OreumLoadError('server')
      let data: unknown
      try { data = await response.json() } catch { throw new OreumLoadError('invalid') }
      if (typeof data !== 'object' || data === null || !Array.isArray((data as { items?: unknown }).items)) {
        throw new OreumLoadError('invalid')
      }
      const items = (data as { items: unknown[] }).items
      if (!items.every(isOreum)) throw new OreumLoadError('invalid')
      return items[0] ?? null
    }

    async function refreshInitialOreum(loadRelatedData = true) {
      if (oreumRetryBusy.value) return
      oreumRetryBusy.value = true
      oreumLoadState.value = 'loading'
      oreumLoadMessage.value = ''
      oreum.value = null
      mapLocation.value = null
      mapReady.value = false
      mapStatus.value = ''
      if (navigationSection.value === 'record') await syncNavigationFromUrl()
      try {
        const loadedOreum = await loadInitialOreum()
        if (!loadedOreum) {
          oreumLoadState.value = 'empty'
          return
        }
        oreum.value = loadedOreum
        oreumLoadState.value = 'ready'
        try { sessionStorage.setItem(SELECTED_OREUM_MARKER, loadedOreum.id) } catch { /* Storage can be unavailable in private contexts. */ }
        if (loadRelatedData) {
          if (profile.value) {
            const historyLoaded = await restoreMemberVerifications()
            if (historyLoaded) resumeAfterAuthentication()
            else if (profile.value && readAuthResume()) status.value = '이전 인증 진행 상태를 확인하지 못했습니다. 잠시 후 새로고침해 주세요.'
          }
          await loadSelectedOreumMap()
        }
      } catch (error) {
        oreumLoadState.value = 'error'
        oreumLoadMessage.value = error instanceof OreumLoadError && error.kind === 'server'
          ? '서버가 오름 정보를 응답하지 못했습니다.'
          : error instanceof OreumLoadError && error.kind === 'invalid'
            ? '받은 오름 정보를 확인할 수 없습니다.'
            : '네트워크 연결을 확인한 뒤 다시 시도해 주세요.'
      } finally {
        oreumRetryBusy.value = false
        if (navigationSection.value === 'record') await syncNavigationFromUrl()
        if (loadRelatedData && oreumLoadState.value !== 'ready') {
          await nextTick()
          oreumRetryButton.value?.focus()
        }
      }
    }

    function clearAuthenticatedSessionMarker() {
      try { sessionStorage.removeItem(AUTHENTICATED_SESSION_MARKER) } catch { /* Local cleanup is best effort. */ }
    }

    function readAuthResume() {
      try {
        const raw = sessionStorage.getItem(AUTH_RESUME_MARKER)
        if (!raw) return null
        const saved = JSON.parse(raw) as Partial<AuthResume>
        if (saved.step !== 'LOCATION' && saved.step !== 'PHOTO') return null
        return { step: saved.step, verificationId: typeof saved.verificationId === 'string' ? saved.verificationId : undefined } satisfies AuthResume
      } catch {
        return null
      }
    }

    function clearAuthResume() {
      try { sessionStorage.removeItem(AUTH_RESUME_MARKER) } catch { /* Local cleanup is best effort. */ }
    }

    async function focusSection(section: () => HTMLElement | null, heading: () => HTMLElement | null) {
      await nextTick()
      section()?.scrollIntoView({ behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth', block: 'start' })
      heading()?.focus({ preventScroll: true })
    }

    async function resumeAfterAuthentication() {
      const resume = readAuthResume()
      if (!resume) return
      clearAuthResume()
      clearPhotos()
      if (resume.step === 'PHOTO' && activeVerification.value?.location && measured.value) {
        status.value = '로그인이 복구되었습니다. 현장 사진을 다시 선택해 제출해 주세요.'
        uploadStatus.value = '보안을 위해 이전에 선택한 사진은 보관하지 않았습니다. 사진을 다시 선택해 주세요.'
        await focusSection(() => photoSection.value, () => photoHeading.value)
        return
      }
      challengeId.value = null
      measured.value = false
      verdict.value = null
      outOfRange.value = false
      distanceBucket.value = null
      clearMeasuredPosition()
      status.value = '로그인이 복구되었습니다. 위치를 다시 확인해 주세요.'
      await nextTick()
      primaryActionButton.value?.focus()
    }

    function showSessionExpired() {
      try {
        const hasCurrentProgress = measured.value || photos.value.length > 0 || verificationId.value !== null
        if (!readAuthResume() || hasCurrentProgress) {
          const resume: AuthResume = {
            step: hasCurrentProgress ? 'PHOTO' : 'LOCATION',
            ...(verificationId.value ? { verificationId: verificationId.value } : {}),
          }
          sessionStorage.setItem(AUTH_RESUME_MARKER, JSON.stringify(resume))
        }
      } catch { /* Resume guidance is best effort when storage is unavailable. */ }
      sessionGeneration += 1
      resetCertificationProgress()
      clearAuthenticatedSessionMarker()
      profile.value = null
      authNotice.value = '로그인 세션이 만료되었습니다. 선택한 오름에서 다시 로그인해 주세요.'
      status.value = '로그인이 필요합니다. 카카오 로그인 후 위치 인증을 다시 진행해 주세요.'
    }

    function hasInProgressCertification() {
      return measured.value
        || photos.value.length > 0
        || verificationId.value !== null
        || submitted.value
        || busy.value
        || permissionCheckBusy.value
        || challengeId.value !== null
        || locationPermissionPreflight.value
        || locationPermissionDenied.value
    }

    function resetCertificationProgress() {
      challengeId.value = null
      measured.value = false
      verdict.value = null
      outOfRange.value = false
      distanceBucket.value = null
      clearMeasuredPosition()
      clearPhotos()
      uploadStatus.value = ''
      uploadBusy.value = false
      uploadRetryLocked.value = false
      verificationId.value = null
      submitted.value = false
      activeVerification.value = null
      receiptStatusUnavailable.value = false
      recordOpen.value = false
      busy.value = false
      locationPermissionPreflight.value = false
      locationPermissionDenied.value = false
      permissionCheckBusy.value = false
      status.value = 'GPS 버튼을 누르면 합성 데이터 기준의 데모 위치 판정을 시작합니다.'
    }

    async function restartCertification() {
      resetCertificationProgress()
      await nextTick()
      primaryActionButton.value?.focus()
    }

    function invalidateInFlightCertification() {
      challengeId.value = null
      busy.value = false
      permissionCheckBusy.value = false
      locationPermissionPreflight.value = false
      locationPermissionDenied.value = false
    }

    async function enrichDiscoveryItems(items: Oreum[]): Promise<DiscoveryItem[]> {
      return Promise.all(items.map(async item => {
        try {
          const response = await fetch(`/api/v1/oreums/${encodeURIComponent(item.id)}`)
          if (!response.ok) {
            return { ...item, pointLabel: null, pointRadiusMeters: null, pointLoadFailed: true }
          }
          const detail = await response.json() as { mapLocation?: Partial<MapLocation> | null }
          const location = detail.mapLocation
          if (!location
            || typeof location.label !== 'string'
            || typeof location.radiusMeters !== 'number'
            || !Number.isFinite(location.radiusMeters)) {
            return { ...item, pointLabel: null, pointRadiusMeters: null, pointLoadFailed: true }
          }
          return {
            ...item,
            pointLabel: location.label,
            pointRadiusMeters: location.radiusMeters,
            pointLoadFailed: false,
          }
        } catch {
          return { ...item, pointLabel: null, pointRadiusMeters: null, pointLoadFailed: true }
        }
      }))
    }

    async function applySelectedOreum(next: Oreum, { resetProgress }: { resetProgress: boolean }) {
      sessionGeneration += 1
      if (resetProgress) resetCertificationProgress()
      else invalidateInFlightCertification()
      oreum.value = next
      oreumLoadState.value = 'ready'
      mapLocation.value = null
      mapReady.value = false
      mapStatus.value = ''
      try { sessionStorage.setItem(SELECTED_OREUM_MARKER, next.id) } catch { /* Storage can be unavailable in private contexts. */ }
      const url = new URL(window.location.href)
      url.searchParams.set('oreum', next.id)
      history.replaceState({ ...(history.state ?? {}) }, '', `${url.pathname}${url.search}${url.hash}`)
      if (profile.value) await restoreMemberVerifications()
      await loadSelectedOreumMap()
    }

    async function searchOreums() {
      if (discoveryBusy.value) return
      const requestToken = ++discoveryRequestToken
      discoveryBusy.value = true
      discoveryState.value = 'loading'
      discoveryMessage.value = ''
      discoveryItems.value = []
      try {
        const params = new URLSearchParams({ size: '20' })
        const query = discoveryQuery.value.trim()
        if (query) params.set('query', query)
        let response: Response
        try { response = await fetch(`/api/v1/oreums?${params}`) } catch { throw new OreumLoadError('network') }
        if (!response.ok) throw new OreumLoadError('server')
        let data: unknown
        try { data = await response.json() } catch { throw new OreumLoadError('invalid') }
        if (typeof data !== 'object' || data === null || !Array.isArray((data as { items?: unknown }).items)) {
          throw new OreumLoadError('invalid')
        }
        const items = (data as { items: unknown[] }).items
        if (!items.every(isOreum)) throw new OreumLoadError('invalid')
        if (requestToken !== discoveryRequestToken) return
        if (!items.length) {
          discoveryItems.value = []
          discoveryState.value = 'empty'
          return
        }
        const enriched = await enrichDiscoveryItems(items)
        if (requestToken !== discoveryRequestToken) return
        discoveryItems.value = enriched
        discoveryState.value = 'results'
      } catch (error) {
        if (requestToken !== discoveryRequestToken) return
        discoveryState.value = 'error'
        discoveryMessage.value = error instanceof OreumLoadError && error.kind === 'server'
          ? '서버가 오름 검색 결과를 응답하지 못했습니다.'
          : error instanceof OreumLoadError && error.kind === 'invalid'
            ? '받은 오름 검색 결과를 확인할 수 없습니다.'
            : '네트워크 연결을 확인한 뒤 다시 시도해 주세요.'
      } finally {
        if (requestToken === discoveryRequestToken) discoveryBusy.value = false
        if (requestToken === discoveryRequestToken && (discoveryState.value === 'error' || discoveryState.value === 'empty')) {
          await nextTick()
          discoveryRetryButton.value?.focus()
        }
      }
    }

    async function requestOreumSelection(next: Oreum) {
      if (oreum.value?.id === next.id) return
      if (hasInProgressCertification()) {
        pendingOreum.value = next
        oreumSwitchTrigger.value = document.activeElement instanceof HTMLElement ? document.activeElement : null
        oreumSwitchOpen.value = true
        await nextTick()
        oreumSwitchCancelButton.value?.focus()
        return
      }
      await applySelectedOreum(next, { resetProgress: false })
    }

    async function cancelOreumSwitch() {
      oreumSwitchOpen.value = false
      pendingOreum.value = null
      await nextTick()
      oreumSwitchTrigger.value?.focus()
    }

    async function confirmOreumSwitch() {
      const next = pendingOreum.value
      const opener = oreumSwitchTrigger.value
      oreumSwitchOpen.value = false
      pendingOreum.value = null
      if (!next) {
        await nextTick()
        opener?.focus()
        return
      }
      await applySelectedOreum(next, { resetProgress: true })
      await nextTick()
      opener?.focus()
    }

    async function loadSelectedOreumMap() {
      if (!oreum.value) return
      const oreumId = oreum.value.id
      const generation = sessionGeneration
      const requestToken = ++mapRequestToken
      measuredOverlays.forEach(overlay => overlay.setMap(null))
      measuredOverlays = []
      kakaoMap.value = null
      kakaoMaps.value = null
      mapLoading.value = true
      try {
        const detailResponse = await fetch(`/api/v1/oreums/${oreumId}`)
        if (requestToken !== mapRequestToken || generation !== sessionGeneration || oreum.value?.id !== oreumId) return
        if (!detailResponse.ok) throw new Error('map location unavailable')
        const detail = await detailResponse.json() as { mapLocation?: MapLocation }
        if (requestToken !== mapRequestToken || generation !== sessionGeneration || oreum.value?.id !== oreumId) return
        if (!detail.mapLocation) throw new Error('map location unavailable')
        mapLocation.value = detail.mapLocation
      } catch {
        if (requestToken !== mapRequestToken || generation !== sessionGeneration || oreum.value?.id !== oreumId) return
        mapLocation.value = null
        mapStatus.value = oreum.value.synthetic
          ? '가상 인증 지점 정보를 불러오지 못했습니다. 데모 판정은 GPS로 계속 진행할 수 있어요.'
          : '인증 지점 정보를 불러오지 못했습니다. 데모 판정은 GPS로 계속 진행할 수 있어요.'
        if (requestToken === mapRequestToken) mapLoading.value = false
        return
      }
      if (requestToken !== mapRequestToken || generation !== sessionGeneration || oreum.value?.id !== oreumId) return
      if (!integrations.value?.kakao.maps.enabled || !integrations.value.kakao.maps.javascriptKey) {
        if (requestToken === mapRequestToken) mapLoading.value = false
        return
      }
      try {
        await nextTick()
        if (requestToken !== mapRequestToken || generation !== sessionGeneration || oreum.value?.id !== oreumId || !mapLocation.value) return
        const maps = await loadKakaoMaps(integrations.value.kakao.maps.javascriptKey)
        if (requestToken !== mapRequestToken || generation !== sessionGeneration || oreum.value?.id !== oreumId || !mapElement.value || !mapLocation.value) return
        mapElement.value.replaceChildren()
        const center = new maps.LatLng(mapLocation.value.latitude, mapLocation.value.longitude)
        const map = new maps.Map(mapElement.value, { center, level: 4 })
        new maps.Marker({ position: center, map, title: `${oreum.value.name} 인증 지점` }).setMap(map)
        new maps.Circle({ center, radius: mapLocation.value.radiusMeters, strokeWeight: 2, strokeColor: '#f87828', strokeOpacity: .85, fillColor: '#f87828', fillOpacity: .16 }).setMap(map)
        kakaoMaps.value = maps
        kakaoMap.value = map
        renderMeasuredPosition()
        mapReady.value = true
      } catch {
        if (requestToken !== mapRequestToken || generation !== sessionGeneration || oreum.value?.id !== oreumId) return
        mapStatus.value = '지도를 불러오지 못했습니다. 데모 판정은 GPS로 계속 진행할 수 있어요.'
      } finally {
        if (requestToken === mapRequestToken) mapLoading.value = false
      }
    }

    let measuredOverlays: KakaoOverlay[] = []

    function renderMeasuredPosition() {
      const maps = kakaoMaps.value
      const map = kakaoMap.value
      const position = measuredPosition.value
      if (!maps || !map || !position || !mapLocation.value) return
      measuredOverlays.forEach(overlay => overlay.setMap(null))
      const point = new maps.LatLng(position.latitude, position.longitude)
      measuredOverlays = [
        new maps.CustomOverlay({ position: point, content: '<span class="map-user-dot" title="내 측정 위치"></span>', xAnchor: 0.5, yAnchor: 0.5 }),
        new maps.Circle({ center: point, radius: Math.max(position.accuracyMeters, 15), strokeWeight: 1, strokeColor: '#2f6fdd', strokeOpacity: .8, fillColor: '#2f6fdd', fillOpacity: .12 }),
      ]
      measuredOverlays.forEach(overlay => overlay.setMap(map))
      const bounds = new maps.LatLngBounds()
      bounds.extend(point)
      bounds.extend(new maps.LatLng(mapLocation.value.latitude, mapLocation.value.longitude))
      map.setBounds(bounds)
    }

    function clearMeasuredPosition() {
      measuredPosition.value = null
      measuredOverlays.forEach(overlay => overlay.setMap(null))
      measuredOverlays = []
      if (kakaoMaps.value && kakaoMap.value && mapLocation.value) {
        kakaoMap.value.setCenter(new kakaoMaps.value.LatLng(mapLocation.value.latitude, mapLocation.value.longitude))
      }
    }

    function applyVerification(record: MyVerification) {
      activeVerification.value = record
      verificationId.value = record.verificationId
      receiptStatusUnavailable.value = false
      if (record.location) {
        measured.value = record.location.verdict !== 'OUT_OF_RANGE'
        outOfRange.value = record.location.verdict === 'OUT_OF_RANGE'
        verdict.value = record.location.verdict === 'QUALIFIED' ? 'QUALIFIED' : record.location.verdict === 'REVIEW_REQUIRED' ? 'REVIEW_REQUIRED' : null
        distanceBucket.value = record.location.distanceBucketMeters
      }
      submitted.value = hasSubmittedEvidence(record)
      if (submitted.value) {
        clearPhotos()
        uploadStatus.value = `접수 번호 ${record.verificationId} · ${verificationStatusLabel(record.status)}`
        status.value = record.status === 'APPROVED'
          ? '이 오름 인증이 승인되었습니다.'
          : record.status === 'REJECTED'
            ? '이 오름 인증이 반려되었습니다. 사유를 확인해 주세요.'
            : '사진 제출이 접수되었습니다. 서버 검토 상태를 확인하세요.'
      }
    }

    async function restoreMemberVerifications() {
      if (!oreum.value) return false
      const generation = sessionGeneration
      try {
        const response = await fetch('/api/v1/me/verifications')
        if (response.status === 401 && generation === sessionGeneration) {
          showSessionExpired()
          return false
        }
        if (!response.ok || generation !== sessionGeneration) return false
        const items = await response.json() as MyVerification[]
        if (!Array.isArray(items) || generation !== sessionGeneration) return false
        const resume = readAuthResume()
        const latest = resume
          ? resume.verificationId
            ? items.find(item => item.verificationId === resume.verificationId && item.oreumId === oreum.value?.id)
            : undefined
          : items.filter(item => item.oreumId === oreum.value?.id)
            .sort((left, right) => Date.parse(right.updatedAt) - Date.parse(left.updatedAt))[0]
        if (latest) applyVerification(latest)
        return true
      } catch {
        // The empty state remains truthful when the member history cannot be loaded.
        return false
      }
    }

    async function refreshActiveVerification(preferredId: string, generation: number) {
      try {
        const response = await fetch('/api/v1/me/verifications')
        if (response.status === 401 && generation === sessionGeneration) throw new Error('session expired')
        if (!response.ok || generation !== sessionGeneration) return null
        const items = await response.json() as MyVerification[]
        if (!Array.isArray(items) || generation !== sessionGeneration) return null
        const exact = items.find(item => item.verificationId === preferredId)
        if (exact) applyVerification(exact)
        return exact ?? null
      } catch (error) {
        if (error instanceof Error && error.message === 'session expired') throw error
        return null
      }
    }

    async function retryReceiptStatus() {
      if (!verificationId.value || receiptRefreshBusy.value) return
      receiptRefreshBusy.value = true
      const generation = sessionGeneration
      try {
        const refreshed = await refreshActiveVerification(verificationId.value, generation)
        if (generation !== sessionGeneration) return
        receiptStatusUnavailable.value = refreshed === null
        if (!refreshed) status.value = '검토 상태를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.'
        else {
          await nextTick()
          recordAction.value?.focus()
        }
      } catch (error) {
        if (generation !== sessionGeneration) return
        if (error instanceof Error && error.message === 'session expired') showSessionExpired()
      } finally {
        if (generation === sessionGeneration) receiptRefreshBusy.value = false
      }
    }

    async function loadProgress() {
      try {
        const response = await fetch('/api/v1/me/progress')
        if (!response.ok) return
        const snapshot = await response.json() as ProgressSnapshot
        if (typeof snapshot.approvedOreums === 'number'
          && typeof snapshot.totalOreums === 'number'
          && Array.isArray(snapshot.earnedBadges)) progress.value = snapshot
      } catch {
        // Progress is an optional enhancement to the record view.
      }
    }

    async function retryMap() {
      if (!oreum.value || mapLoading.value) return
      mapStatus.value = ''
      mapReady.value = false
      await loadSelectedOreumMap()
    }

    async function logout() {
      if (logoutBusy.value) return
      logoutBusy.value = true
      logoutStatus.value = ''
      try {
        const response = await fetch('/api/v1/auth/logout', { method: 'POST' })
        if (!response.ok) throw new Error('logout failed')
        sessionGeneration += 1
        profile.value = null
        progress.value = null
        avatarUrl.value = null
        avatarFailedUrl.value = null
        profileSetupOpen.value = false
        profileBusy.value = false
        clearProfilePhoto()
        clearAuthenticatedSessionMarker()
        clearAuthResume()
        activeVerification.value = null
        verificationId.value = null
        submitted.value = false
        receiptStatusUnavailable.value = false
        recordOpen.value = false
        measured.value = false
        verdict.value = null
        outOfRange.value = false
        distanceBucket.value = null
        challengeId.value = null
        clearMeasuredPosition()
        clearPhotos()
        uploadStatus.value = ''
        busy.value = false
        uploadBusy.value = false
        locationPermissionPreflight.value = false
        locationPermissionDenied.value = false
        permissionCheckBusy.value = false
        status.value = 'GPS 버튼을 누르면 합성 데이터 기준의 데모 위치 판정을 시작합니다.'
        await syncNavigationFromUrl()
      } catch {
        logoutStatus.value = '로그아웃하지 못했습니다. 잠시 후 다시 시도해 주세요.'
      } finally {
        logoutBusy.value = false
      }
    }

    async function loadAvatarUrl() {
      if (!profile.value?.hasAvatar) {
        avatarUrl.value = null
        return
      }
      const generation = sessionGeneration
      try {
        const response = await fetch('/api/v1/me/avatar/access-link')
        if (generation !== sessionGeneration || !profile.value?.hasAvatar) return
        if (!response.ok) {
          avatarUrl.value = null
          return
        }
        const data = await response.json() as { url?: string }
        avatarUrl.value = typeof data.url === 'string' ? data.url : null
      } catch {
        if (generation === sessionGeneration) avatarUrl.value = null
      }
    }

    function refreshAvatarLink() {
      const failed = avatarUrl.value
      if (!failed || failed === avatarFailedUrl.value) {
        avatarUrl.value = null
        return
      }
      avatarFailedUrl.value = failed
      void loadAvatarUrl()
    }

    async function openProfileSetup() {
      if (profileBusy.value) return
      profileSetupTrigger.value = document.activeElement instanceof HTMLElement ? document.activeElement : null
      profileName.value = profile.value?.displayName ?? ''
      profileStatus.value = ''
      profileSetupOpen.value = true
      await nextTick()
      profileNameInput.value?.focus()
    }

    async function closeProfileSetup() {
      if (profileBusy.value) return
      profileSetupOpen.value = false
      clearProfilePhoto()
      await nextTick()
      profileSetupTrigger.value?.focus()
    }

    function clearProfilePhoto() {
      if (profilePhotoPreview.value) URL.revokeObjectURL(profilePhotoPreview.value)
      profilePhoto.value = null
      profilePhotoPreview.value = ''
      if (profilePhotoInput.value) profilePhotoInput.value.value = ''
    }

    function selectProfilePhoto(event: Event) {
      const input = event.target as HTMLInputElement
      const file = input.files?.[0]
      if (!file) return
      const reason = photoRejection(file)
      if (reason) {
        profileStatus.value = reason
        input.value = ''
        return
      }
      if (profilePhotoPreview.value) URL.revokeObjectURL(profilePhotoPreview.value)
      profilePhoto.value = file
      profilePhotoPreview.value = URL.createObjectURL(file)
      profileStatus.value = '사진을 선택했습니다. 저장하면 프로필에 등록됩니다.'
      input.value = ''
    }

    async function saveProfile() {
      if (profileBusy.value || !profile.value) return
      const name = profileName.value.trim()
      if (!name) {
        profileStatus.value = '닉네임을 입력해 주세요.'
        return
      }
      profileBusy.value = true
      profileStatus.value = ''
      const generation = sessionGeneration
      const photoFile = profilePhoto.value
      try {
        const profileResponse = await fetch('/api/v1/me/profile', {
          method: 'PATCH',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ displayName: name })
        })
        if (profileResponse.status === 401) {
          profileSetupOpen.value = false
          showSessionExpired()
          return
        }
        if (!profileResponse.ok) {
          profileStatus.value = '닉네임을 저장하지 못했습니다. 잠시 후 다시 시도해 주세요.'
          return
        }
        let latest = await profileResponse.json() as Profile
        if (photoFile) {
          const form = new FormData()
          form.append('file', photoFile)
          const avatarResponse = await fetch('/api/v1/me/avatar', { method: 'POST', body: form })
          if (avatarResponse.status === 401) {
            profileSetupOpen.value = false
            showSessionExpired()
            return
          }
          if (!avatarResponse.ok) {
            profile.value = latest
            profileStatus.value = '프로필 사진을 저장하지 못했습니다. JPEG, PNG, WebP 형식인지 확인해 주세요.'
            return
          }
          latest = await avatarResponse.json() as Profile
        }
        if (generation !== sessionGeneration) return
        profile.value = latest
        if (latest.hasAvatar) {
          avatarFailedUrl.value = null
          await loadAvatarUrl()
        }
        profileSetupOpen.value = false
        clearProfilePhoto()
        await nextTick()
        profileSetupTrigger.value?.focus()
      } catch {
        profileStatus.value = '프로필을 저장하지 못했습니다. 잠시 후 다시 시도해 주세요.'
      } finally {
        if (generation === sessionGeneration) profileBusy.value = false
      }
    }

    async function removeAvatar() {
      if (profileBusy.value || !profile.value?.hasAvatar) return
      profileBusy.value = true
      profileStatus.value = ''
      const generation = sessionGeneration
      try {
        const response = await fetch('/api/v1/me/avatar', { method: 'DELETE' })
        if (response.status === 401) {
          profileSetupOpen.value = false
          showSessionExpired()
          return
        }
        if (!response.ok) {
          profileStatus.value = '프로필 사진을 삭제하지 못했습니다. 잠시 후 다시 시도해 주세요.'
          return
        }
        if (generation !== sessionGeneration) return
        profile.value = { ...profile.value, hasAvatar: false }
        avatarUrl.value = null
        avatarFailedUrl.value = null
        profileStatus.value = '프로필 사진을 삭제했습니다.'
      } catch {
        if (generation === sessionGeneration) profileStatus.value = '프로필 사진을 삭제하지 못했습니다. 잠시 후 다시 시도해 주세요.'
      } finally {
        if (generation === sessionGeneration) profileBusy.value = false
      }
    }

    async function measure() {
      if (!oreum.value || busy.value || measured.value || submitted.value) return
      const generation = sessionGeneration
      let shouldFocusPhotos = false
      if (!locationTrigger.value) locationTrigger.value = document.activeElement instanceof HTMLElement ? document.activeElement : null
      busy.value = true
      outOfRange.value = false
      locationPermissionDenied.value = false
      distanceBucket.value = null
      clearMeasuredPosition()
      status.value = '위치 권한을 확인하는 중입니다.'
      try {
        const challengeResponse = await fetch(`/api/v1/oreums/${oreum.value.id}/location-challenges`, { method: 'POST' })
        if (generation !== sessionGeneration) return
        if (challengeResponse.status === 401) {
          showSessionExpired()
          return
        }
        if (!challengeResponse.ok) {
          status.value = '데모 위치 판정을 시작하지 못했습니다. 잠시 후 다시 시도해 주세요.'
          return
        }
        const challenge = await challengeResponse.json()
        if (generation !== sessionGeneration) return
        challengeId.value = challenge.id
        const position = await new Promise<GeolocationPosition>((resolve, reject) =>
          navigator.geolocation
            ? navigator.geolocation.getCurrentPosition(resolve, reject, { enableHighAccuracy: true, timeout: 10000, maximumAge: 0 })
            : reject(new Error('geolocation unavailable'))
        )
        if (generation !== sessionGeneration) return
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
        if (generation !== sessionGeneration) return
        if (response.status === 401) {
          showSessionExpired()
          return
        }
        if (!response.ok) {
          status.value = '데모 위치 판정을 완료하지 못했습니다. 잠시 후 다시 시도해 주세요.'
          return
        }
        const decision = await response.json()
        if (generation !== sessionGeneration) return
        measuredPosition.value = {
          latitude: position.coords.latitude,
          longitude: position.coords.longitude,
          accuracyMeters: position.coords.accuracy,
        }
        renderMeasuredPosition()
        if (decision.verdict === 'OUT_OF_RANGE') {
          outOfRange.value = true
          distanceBucket.value = decision.distanceBucketMeters ?? null
          status.value = oreum.value.synthetic
            ? '데모 판정 범위를 벗어났습니다. 가상 인증 지점에 가까워진 뒤 다시 시도해 주세요.'
            : '데모 판정 범위를 벗어났습니다. 인증 지점에 가까워진 뒤 다시 시도해 주세요.'
          return
        }
        measured.value = true
        verdict.value = decision.verdict === 'QUALIFIED' ? 'QUALIFIED' : 'REVIEW_REQUIRED'
        distanceBucket.value = decision.distanceBucketMeters ?? null
        status.value = decision.verdict === 'QUALIFIED'
          ? `데모 판정 기준을 충족했습니다 · 거리 약 ${decision.distanceBucketMeters}m`
          : '데모 자동 판정 대신 검토가 필요합니다. 현장 사진을 첨부해 주세요.'
        shouldFocusPhotos = true
      } catch (error) {
        if (generation !== sessionGeneration) return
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
        if (generation === sessionGeneration) busy.value = false
        if (shouldFocusPhotos && generation === sessionGeneration) await focusSection(() => photoSection.value, () => photoHeading.value)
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

    async function openLocationPermissionPreflight() {
      if (!oreum.value || busy.value || permissionCheckBusy.value || measured.value || submitted.value) return
      const generation = sessionGeneration
      locationTrigger.value = document.activeElement instanceof HTMLElement ? document.activeElement : null
      permissionCheckBusy.value = true
      try {
        const permission = await navigator.permissions?.query({ name: 'geolocation' })
        if (generation !== sessionGeneration || !oreum.value || measured.value || submitted.value) return
        if (permission?.state === 'granted') {
          await measure()
          return
        }
        if (permission?.state === 'denied') {
          locationPermissionDenied.value = true
          return
        }
      } catch {
        if (generation !== sessionGeneration || !oreum.value || measured.value || submitted.value) return
        // Browsers without a usable Permissions API still use the explanatory preflight.
      } finally {
        if (generation === sessionGeneration) permissionCheckBusy.value = false
      }
      if (generation !== sessionGeneration || measured.value || submitted.value) return
      locationPermissionPreflight.value = true
    }

    async function primaryAction() {
      if (measured.value) {
        await focusSection(() => photoSection.value, () => photoHeading.value)
        return
      }
      await openLocationPermissionPreflight()
    }

    function requestLocationPermission() {
      locationPermissionPreflight.value = false
      measure()
    }

    function revokePhoto(photo: SelectedPhoto) {
      URL.revokeObjectURL(photo.previewUrl)
    }

    function clearPhotos() {
      photos.value.forEach(revokePhoto)
      photos.value = []
      photoRejections.value = []
      coverPhotoId.value = null
      uploadRetryLocked.value = false
      if (photoInput.value) photoInput.value.value = ''
      if (cameraInput.value) cameraInput.value.value = ''
    }

    function photoRejection(file: File) {
      if (file.size === 0) return '빈 파일은 선택할 수 없습니다.'
      if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) return 'JPEG, PNG, WebP 형식만 선택할 수 있습니다.'
      if (file.size > 10 * 1024 * 1024) return '파일당 10MB 이하만 선택할 수 있습니다.'
      return null
    }

    function selectPhotos(event: Event, mode: 'replace' | 'append') {
      const input = event.target as HTMLInputElement
      if (submitted.value || photoEditingLocked.value) {
        input.value = ''
        return
      }
      const candidates = Array.from(input.files ?? [])
      const availableSlots = mode === 'append' ? Math.max(0, 10 - photos.value.length) : 10
      const accepted: File[] = []
      const rejected: PhotoRejection[] = []
      candidates.forEach(file => {
        const reason = photoRejection(file)
        if (reason) rejected.push({ id: crypto.randomUUID(), name: file.name, reason })
        else if (accepted.length >= availableSlots) rejected.push({ id: crypto.randomUUID(), name: file.name, reason: '사진은 최대 10장까지 선택할 수 있습니다.' })
        else accepted.push(file)
      })
      photoRejections.value = rejected
      if (accepted.length) {
        const selected = accepted.map(file => ({ id: crypto.randomUUID(), file, previewUrl: URL.createObjectURL(file) }))
        if (mode === 'replace') {
          photos.value.forEach(revokePhoto)
          photos.value = selected
          coverPhotoId.value = selected[0].id
        } else {
          photos.value.push(...selected)
          coverPhotoId.value ??= selected[0].id
        }
      }
      input.value = ''
      uploadStatus.value = photos.value.length
        ? `${photos.value.length}장의 사진을 선택했습니다.`
        : rejected.length ? '선택할 수 있는 사진이 없습니다.' : ''
    }

    function removePhoto(id: string) {
      if (photoEditingLocked.value) return
      const index = photos.value.findIndex(photo => photo.id === id)
      if (index < 0) return
      const [removed] = photos.value.splice(index, 1)
      revokePhoto(removed)
      if (coverPhotoId.value === id) coverPhotoId.value = photos.value[0]?.id ?? null
      uploadStatus.value = photos.value.length ? `${photos.value.length}장의 사진을 선택했습니다.` : '사진을 다시 선택해 주세요.'
    }

    function selectCover(id: string) {
      if (!photoEditingLocked.value && photos.value.some(photo => photo.id === id)) coverPhotoId.value = id
    }

    async function submitPhotos() {
      if (uploadBusy.value || submitted.value) return
      if (!oreum.value || !photos.value.length) {
        uploadStatus.value = '대표 사진을 포함해 1~10장을 선택해 주세요.'
        return
      }
      uploadBusy.value = true
      const generation = sessionGeneration
      let lockBatchOnFailure = false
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
            if (created.status === 401) throw new Error('session expired')
            if (created.status === 403 && problem?.code === 'MEMBER_SUSPENDED') throw new Error('member suspended')
            throw new Error('verification creation failed')
          }
          const verification = await created.json()
          if (generation !== sessionGeneration) return
          verificationId.value = verification.verificationId
        }
        const orderedPhotos = [
          ...photos.value.filter(photo => photo.id === coverPhotoId.value),
          ...photos.value.filter(photo => photo.id !== coverPhotoId.value),
        ]
        const form = new FormData()
        orderedPhotos.forEach(photo => form.append('files', photo.file))
        form.append('coverIndex', '1')
        lockBatchOnFailure = true
        const uploaded = await fetch(`/api/v1/verifications/${verificationId.value}/photos`, { method: 'POST', body: form })
        lockBatchOnFailure = uploaded.status >= 500
        if (!uploaded.ok) {
          const problem = await uploaded.json().catch(() => null) as { code?: string } | null
          if (uploaded.status === 401) throw new Error('session expired')
          if (uploaded.status === 403 && problem?.code === 'MEMBER_SUSPENDED') throw new Error('member suspended')
          if (uploaded.status === 404) {
            verificationId.value = null
            throw new Error('verification missing')
          }
          if (uploaded.status === 409) throw new Error('photo batch conflict')
          if (uploaded.status >= 400 && uploaded.status < 500) throw new Error('photo validation failed')
          throw new Error('photo upload failed')
        }
        if (generation !== sessionGeneration || !verificationId.value) return
        submitted.value = true
        clearPhotos()
        const submittedVerificationId = verificationId.value
        const refreshed = await refreshActiveVerification(submittedVerificationId, generation)
        if (generation !== sessionGeneration) return
        receiptStatusUnavailable.value = refreshed === null
        if (!refreshed) activeVerification.value = null
        void loadProgress()
        uploadStatus.value = refreshed
          ? `접수 번호 ${submittedVerificationId} · ${verificationStatusLabel(refreshed.status)}`
          : `접수 번호 ${submittedVerificationId} · 상태를 불러오지 못했습니다.`
        if (!refreshed) status.value = '사진 제출이 접수되었습니다. 검토 상태는 잠시 후 다시 확인해 주세요.'
        await focusSection(() => receiptHeading.value?.closest<HTMLElement>('.receipt') ?? null, () => receiptHeading.value)
      } catch (error) {
        if (generation !== sessionGeneration) return
        const message = error instanceof Error ? error.message : ''
        if (message === 'session expired') {
          showSessionExpired()
          uploadStatus.value = '로그인 세션이 만료되었습니다. 다시 로그인한 뒤 제출해 주세요.'
          return
        }
        uploadRetryLocked.value = verificationId.value !== null && lockBatchOnFailure
        uploadStatus.value = message === 'member suspended'
          ? '현재 계정은 인증과 사진 제출을 할 수 없습니다. 계정 상태를 확인해 주세요.'
          : message === 'verification missing'
            ? '인증 기록을 찾을 수 없습니다. 다시 제출해 주세요.'
            : message === 'photo batch conflict'
              ? '이미 다른 사진이 등록된 인증이 있습니다. 검토가 끝난 뒤 다시 시도해 주세요.'
              : message === 'photo validation failed'
                ? '서버가 사진 형식 또는 내용을 확인하지 못했습니다. 거절된 사진을 교체한 뒤 다시 제출해 주세요.'
              : message === 'verification creation failed'
                ? '인증 접수를 만들지 못했습니다. 잠시 후 다시 시도해 주세요.'
                : '사진을 제출하지 못했습니다. 같은 사진으로 다시 시도해 주세요.'
      } finally {
        uploadBusy.value = false
      }
    }

    async function syncNavigationFromUrl() {
      navigationSection.value = window.location.hash === '#record' ? 'record' : 'certification'
      document.title = navigationSection.value === 'record' ? RECORD_DOCUMENT_TITLE : CERTIFICATION_DOCUMENT_TITLE
      if (navigationSection.value !== 'record') {
        const wasOpen = recordOpen.value
        recordOpen.value = false
        navigationStatus.value = ''
        if (wasOpen) {
          await nextTick()
          const focusTarget = recordTrigger.value ?? certificationNavigationButton.value
          focusTarget?.focus()
        }
        return
      }
      if (oreumLoadState.value !== 'ready') {
        recordOpen.value = false
        navigationStatus.value = oreumLoadState.value === 'loading'
          ? '오름 정보를 불러온 뒤 인증 기록을 확인할 수 있어요.'
          : oreumLoadState.value === 'error'
            ? '오름 정보를 불러오지 못해 인증 기록을 확인할 수 없어요.'
            : '등록된 오름이 없어 확인할 인증 기록을 선택할 수 없어요.'
        return
      }
      if (!activeVerification.value) {
        recordOpen.value = false
        navigationStatus.value = '아직 확인할 인증 기록이 없습니다. 오름 인증을 완료하면 이곳에서 확인할 수 있어요.'
        return
      }
      navigationStatus.value = ''
      if (recordOpen.value) return
      recordOpen.value = true
      await nextTick()
      recordCloseButton.value?.focus()
    }

    async function openRecordView() {
      recordTrigger.value = document.activeElement instanceof HTMLElement ? document.activeElement : null
      if (navigationSection.value === 'record') {
        await syncNavigationFromUrl()
        return
      }
      const url = new URL(window.location.href)
      url.hash = 'record'
      history.pushState({ ...(history.state ?? {}), oreumRecordRoute: true }, '', `${url.pathname}${url.search}${url.hash}`)
      await syncNavigationFromUrl()
    }

    async function openCertificationView() {
      if (navigationSection.value === 'certification') return
      const url = new URL(window.location.href)
      url.hash = 'certification'
      history.pushState({ ...(history.state ?? {}), oreumRecordRoute: false }, '', `${url.pathname}${url.search}${url.hash}`)
      await syncNavigationFromUrl()
    }

    async function closeRecordView() {
      if (history.state?.oreumRecordRoute) {
        history.back()
        return
      }
      const url = new URL(window.location.href)
      url.hash = 'certification'
      history.replaceState({ ...(history.state ?? {}), oreumRecordRoute: false }, '', `${url.pathname}${url.search}${url.hash}`)
      await syncNavigationFromUrl()
    }

    return { oreum, oreumLoadState, oreumLoadMessage, oreumRetryBusy, oreumRetryButton, refreshInitialOreum, discoveryQuery, discoveryItems, discoveryState, discoveryMessage, discoveryBusy, discoveryRetryButton, searchOreums, requestOreumSelection, oreumSwitchOpen, oreumSwitchCancelButton, cancelOreumSwitch, confirmOreumSwitch, status, busy, measured, verdict, outOfRange, distanceBucket, photoInput, cameraInput, photoSection, photoHeading, primaryActionButton, receiptHeading, photoEditingLocked, photoRejections, coverPhotoId, primaryAction, resultBadge, locationStageTitle, resultAnnouncement, stepOneState, stepTwoState, ctaLabel, canStartCertification, locationPermissionPreflight, locationPermissionDenied, permissionCheckBusy, permissionCloseButton, permissionRequestButton, trapPermissionModalFocus, closePermissionModal, openLocationPermissionPreflight, requestLocationPermission, photos, uploadBusy, uploadRetryLocked, uploadStatus, verificationId, submitted, selectPhotos, removePhoto, selectCover, submitPhotos, integrations, integrationsResolved, profile, profileResolved, authNotice, logoutBusy, logoutStatus, mapElement, mapLocation, mapStatus, mapReady, mapLoading, retryMap, logout, activeVerification, receiptVisible, receiptRefreshBusy, retryReceiptStatus, reviewStatusLabel, receiptHeadline, formattedUpdatedAt, formattedLocationVerdict, photoCountLabel, progress, recordOpen, recordCloseButton, recordAction, openRecordView, closeRecordView, openCertificationView, navigationSection, navigationStatus, certificationNavigationButton, restartCertification, profileSetupOpen, profileName, profilePhoto, profilePhotoPreview, profileBusy, profileStatus, avatarUrl, profileNameInput, profilePhotoInput, profileSetupCloseButton, openProfileSetup, closeProfileSetup, selectProfilePhoto, saveProfile, removeAvatar, refreshAvatarLink }
  },
  template: `
    <main class="app">
      <div v-if="locationPermissionPreflight || locationPermissionDenied" class="permission-modal" role="dialog" aria-modal="true" aria-labelledby="permission-title">
        <div class="permission-modal__backdrop" @click="closePermissionModal"></div>
        <section class="permission-modal__panel" @keydown.esc="closePermissionModal" @keydown.tab="trapPermissionModalFocus">
          <button ref="permissionCloseButton" class="permission-modal__close" type="button" aria-label="안내 닫기" @click="closePermissionModal">×</button>
          <template v-if="locationPermissionPreflight">
            <p class="permission-modal__icon" aria-hidden="true">⌾</p><h2 id="permission-title">데모 위치 판정 전에 확인해 주세요</h2>
            <p class="permission-modal__summary">{{ oreum?.synthetic ? '현재 위치를 가상 인증 지점과 비교해 데모 판정을 시작합니다.' : '현재 위치를 인증 지점과 비교해 데모 판정을 시작합니다.' }}</p>
            <p class="permission-modal__hint">허용하면 이 화면에서 바로 GPS 판정을 진행할 수 있어요.</p>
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
      <div v-if="oreumSwitchOpen" class="permission-modal" role="dialog" aria-modal="true" aria-labelledby="oreum-switch-title">
        <div class="permission-modal__backdrop" @click="cancelOreumSwitch"></div>
        <section class="permission-modal__panel" @keydown.esc="cancelOreumSwitch" @keydown.tab="trapPermissionModalFocus">
          <h2 id="oreum-switch-title">오름 변경 확인</h2>
          <p class="permission-modal__summary">다른 오름을 선택하면 현재 위치·사진 진행 상태가 초기화됩니다.</p>
          <div class="oreum-switch-actions">
            <button ref="oreumSwitchCancelButton" type="button" @click="cancelOreumSwitch">변경 취소</button>
            <button type="button" class="oreum-switch-actions__confirm" @click="confirmOreumSwitch">오름 변경하고 초기화</button>
          </div>
        </section>
      </div>
      <div v-if="profileSetupOpen" class="permission-modal" role="dialog" aria-modal="true" aria-labelledby="profile-setup-title">
        <div class="permission-modal__backdrop" @click="closeProfileSetup"></div>
        <section class="permission-modal__panel" @keydown.esc="closeProfileSetup" @keydown.tab="trapPermissionModalFocus">
          <button ref="profileSetupCloseButton" class="permission-modal__close" type="button" aria-label="프로필 설정 닫기" :disabled="profileBusy" @click="closeProfileSetup">×</button>
          <h2 id="profile-setup-title">프로필 설정</h2>
          <p class="permission-modal__summary">오름 인증에 사용할 닉네임과 사진을 등록해 주세요.</p>
          <div class="profile-setup">
            <label class="profile-setup__label" for="profile-name">닉네임</label>
            <input id="profile-name" ref="profileNameInput" v-model="profileName" type="text" maxlength="100" autocomplete="nickname" placeholder="예: 오름지기" :disabled="profileBusy">
            <label class="profile-setup__label" for="profile-photo">프로필 사진</label>
            <div class="profile-setup__photo">
              <img v-if="profilePhotoPreview" :src="profilePhotoPreview" alt="선택한 프로필 사진 미리보기">
              <img v-else-if="avatarUrl" :src="avatarUrl" alt="현재 프로필 사진" @error="refreshAvatarLink">
              <span v-else class="profile-setup__placeholder" aria-hidden="true">▣</span>
              <input id="profile-photo" ref="profilePhotoInput" type="file" accept="image/jpeg,image/png,image/webp" :disabled="profileBusy" @change="selectProfilePhoto">
              <button v-if="profile?.hasAvatar && !profilePhoto" type="button" class="profile-setup__remove" :disabled="profileBusy" @click="removeAvatar">사진 삭제</button>
            </div>
            <p class="profile-setup__hint">JPEG · PNG · WebP / 10MB 이하. 위치 정보(EXIF)는 저장 전 제거됩니다.</p>
            <p v-if="profileStatus" class="profile-setup__status" role="status">{{ profileStatus }}</p>
            <div class="oreum-switch-actions">
              <button type="button" :disabled="profileBusy" @click="closeProfileSetup">다음에 하기</button>
              <button type="button" class="oreum-switch-actions__confirm" :disabled="profileBusy" :aria-busy="profileBusy" @click="saveProfile">{{ profileBusy ? '저장 중…' : '프로필 저장' }}</button>
            </div>
          </div>
        </section>
      </div>
      <section class="hero-frame">
        <header class="header">
          <div class="header-brand"><img src="/assets/oreum-cert-logo.svg" width="336" height="72" alt="OREUM CERT"><p>오름 인증 흐름을 체험하는 데모</p></div>
          <aside class="demo-disclosure" role="note" aria-label="데모 안내"><b>합성 데이터 데모</b><span>실제 탐방·안전 안내가 아닙니다.</span></aside>
          <div class="demo">
            <template v-if="profile"><img v-if="avatarUrl" class="member-avatar" :src="avatarUrl" alt="프로필 사진" @error="refreshAvatarLink"><span class="member-name">{{ profile.displayName || profile.userRef }} 님</span><button class="profile-edit" type="button" @click="openProfileSetup">프로필 설정</button><button class="logout" type="button" :disabled="logoutBusy" @click="logout">{{ logoutBusy ? '로그아웃 중…' : '로그아웃' }}</button><span v-if="logoutStatus" class="logout-status" role="status">{{ logoutStatus }}</span></template>
            <a v-else-if="profileResolved && integrations?.kakao.oauthEnabled" class="kakao-login" href="/api/v1/auth/kakao">카카오로 시작하기</a>
          </div>
        </header>
        <section v-if="authNotice" class="auth-notice" role="status"><p>{{ authNotice }}</p><a v-if="profileResolved && !profile && integrations?.kakao.oauthEnabled" href="/api/v1/auth/kakao">카카오 로그인 다시 시작</a></section>
        <section v-if="oreumLoadState === 'loading'" class="oreum-state" role="status" aria-live="polite" aria-busy="true" aria-label="오름 정보를 불러오는 중">
          <div class="oreum-state__skeleton" aria-hidden="true"><i></i><i></i><i></i><i></i></div>
          <p>오름 정보를 불러오는 중…</p>
        </section>
        <section v-else-if="oreumLoadState === 'empty'" class="oreum-state oreum-state--message" role="status">
          <span aria-hidden="true">△</span><h1>둘러볼 오름이 아직 없어요</h1><p>등록된 오름이 있는지 다시 찾아보세요.</p>
          <button ref="oreumRetryButton" type="button" :disabled="oreumRetryBusy" @click="refreshInitialOreum">{{ oreumRetryBusy ? '찾는 중…' : '오름 다시 찾기' }}</button>
        </section>
        <section v-else-if="oreumLoadState === 'error'" class="oreum-state oreum-state--message" role="alert">
          <span aria-hidden="true">!</span><h1>오름 정보를 불러오지 못했어요</h1><p>{{ oreumLoadMessage }}</p>
          <button ref="oreumRetryButton" type="button" :disabled="oreumRetryBusy" @click="refreshInitialOreum">{{ oreumRetryBusy ? '불러오는 중…' : '오름 다시 불러오기' }}</button>
        </section>
        <template v-else-if="oreumLoadState === 'ready'">
        <template v-if="!submitted">
        <section class="verification-flow" aria-label="오름 인증">
          <aside class="oreum-record">
            <small>선택한 오름</small><span v-if="oreum?.synthetic" class="synthetic-chip">가상 오름</span><h1>{{ oreum?.name }}</h1><b>{{ oreum?.synthetic ? '가상 설정 고도 ' : '해발 ' }}{{ oreum?.altitudeMeters }}m</b>
            <em>{{ oreum?.difficulty }}</em><p>{{ oreum?.summary }}</p>
            <hr><dl><div><dt>▲</dt><dd>{{ oreum?.synthetic ? '가상 설정 지역 · ' : '' }}{{ oreum?.region }}</dd></div><div><dt>●</dt><dd>{{ mapLocation ? (mapLocation.label + ' · 인증 반경 ' + mapLocation.radiusMeters + 'm') : '실제 인증 지점 정보 미제공' }}</dd></div><div><dt>▤</dt><dd>실제 소요 시간 정보 미제공</dd></div></dl>
          </aside>
          <section class="result" :class="{ 'result--out-of-range': outOfRange }"><span class="info" aria-hidden="true">i</span><div class="result-visual" aria-hidden="true"><b>{{ locationStageTitle }}</b><p>{{ status }}</p><span v-if="distanceBucket !== null" class="result-distance">인증 지점과 약 {{ distanceBucket }}m</span></div><strong class="result-visual" aria-hidden="true">{{ resultBadge }}<small v-if="!measured && !outOfRange">아직 측정 전</small></strong><p class="sr-only" role="status" aria-live="polite" aria-atomic="true">{{ resultAnnouncement }}</p></section>
          <a v-if="profileResolved && !profile && integrations?.kakao.oauthEnabled" class="primary-action primary-action--link" href="/api/v1/auth/kakao">카카오 로그인하고 인증 시작</a>
          <button v-else-if="canStartCertification && !submitted && (!measured || photos.length === 0)" ref="primaryActionButton" class="primary-action" @click="primaryAction" :disabled="busy || permissionCheckBusy || !oreum" :aria-busy="busy || permissionCheckBusy">{{ ctaLabel }}</button>
        </section>
        <section v-if="integrations?.kakao.maps.enabled" class="map-section" aria-labelledby="map-title">
          <div class="map-heading"><div><h2 id="map-title">{{ oreum?.synthetic ? '가상 인증 지점' : '오름 인증 지점' }}</h2><p>{{ mapLocation ? (oreum?.synthetic ? '데모 설정 · ' : '') + mapLocation.label + ' · 인증 반경 ' + mapLocation.radiusMeters + 'm' : '판정 지점 정보를 불러오는 중입니다.' }}</p></div><span>{{ oreum?.synthetic ? '실제 방문 경로와 안전 정보로 사용하지 마세요' : '지도가 열리지 않아도 위치 인증은 계속할 수 있어요' }}</span></div>
          <div ref="mapElement" class="kakao-map" :data-map-ready="mapReady || undefined" :role="mapReady ? 'img' : undefined" :aria-label="mapReady ? (oreum?.name || '오름') + (oreum?.synthetic ? ' 가상 인증 지점 지도' : ' 인증 지점 지도') : undefined" :aria-hidden="mapReady ? undefined : 'true'"></div>
          <p class="map-status" role="status">{{ mapStatus || (mapLoading ? '지도를 불러오는 중…' : '') }}</p>
          <button v-if="mapStatus || mapLoading" type="button" class="map-retry" @click="retryMap">{{ mapLoading ? '지도 불러오는 중…' : '지도 다시 불러오기' }}</button>
        </section>
        <section class="steps steps--two" aria-labelledby="progress-title"><div class="steps-heading"><h2 id="progress-title">인증 진행 상황</h2><p>데모 GPS 판정 후 사진을 제출하면 합성 데이터 기록이 생성돼요.</p></div><div class="step-line" aria-hidden="true"><i></i></div><ol class="step-items" aria-labelledby="progress-title"><li :aria-current="!measured ? 'step' : undefined"><article :class="{ active: measured }"><b class="step-number" aria-hidden="true">1</b><span class="step-icon" aria-hidden="true">⌾</span><strong>GPS 위치 확인</strong><em>{{ stepOneState }}</em></article></li><li :aria-current="measured && !submitted ? 'step' : undefined"><article :class="{ active: measured }"><b class="step-number" aria-hidden="true">2</b><span class="step-icon" aria-hidden="true">▣</span><strong>현장 사진 제출</strong><em>{{ stepTwoState }}</em></article></li></ol></section>
        <section class="oreum-discovery" aria-labelledby="oreum-search-heading">
          <form class="oreum-discovery__form" @submit.prevent="searchOreums">
            <h2 id="oreum-search-heading" class="oreum-discovery__label">오름 찾기</h2>
            <label class="sr-only" for="oreum-search">오름 검색</label>
            <div class="oreum-discovery__controls">
              <input id="oreum-search" v-model="discoveryQuery" type="search" name="oreum-search" autocomplete="off" placeholder="이름 또는 요약으로 검색" :disabled="discoveryBusy">
              <button type="submit" :disabled="discoveryBusy" :aria-busy="discoveryBusy">{{ discoveryBusy ? '검색 중…' : '오름 검색' }}</button>
            </div>
          </form>
          <p v-if="discoveryState === 'loading'" class="oreum-discovery__status" role="status" aria-live="polite" aria-busy="true">오름 검색 중…</p>
          <div v-else-if="discoveryState === 'error'" class="oreum-discovery__status oreum-discovery__status--error" role="alert">
            <p><strong>오름 검색에 실패했어요</strong></p>
            <p>{{ discoveryMessage }}</p>
            <button ref="discoveryRetryButton" type="button" :disabled="discoveryBusy" @click="searchOreums">검색 다시 시도</button>
          </div>
          <div v-else-if="discoveryState === 'empty'" class="oreum-discovery__status" role="status">
            <p>검색 결과가 없어요</p>
            <button ref="discoveryRetryButton" type="button" :disabled="discoveryBusy" @click="searchOreums">검색 다시 시도</button>
          </div>
          <ul v-else-if="discoveryState === 'results'" class="oreum-discovery__results" role="list" aria-label="오름 검색 결과">
            <li v-for="item in discoveryItems" :key="item.id">
              <button type="button" class="oreum-discovery__item" :aria-current="oreum?.id === item.id ? 'true' : undefined" @click="requestOreumSelection(item)">
                <strong>{{ item.name }}</strong>
                <span v-if="item.synthetic" class="synthetic-chip">가상 오름</span>
                <em>{{ item.region }} · {{ item.difficulty }}</em>
                <small>{{ item.summary }}</small>
                <span class="oreum-discovery__point">{{ item.pointLoadFailed ? '인증지점 정보를 불러오지 못함' : (item.pointLabel + ' · 인증 반경 ' + item.pointRadiusMeters + 'm') }}</span>
              </button>
            </li>
          </ul>
        </section>
        </template>
        <section v-if="receiptVisible" class="receipt" aria-labelledby="receipt-title">
          <div class="receipt-heading"><span class="receipt-heading__eyebrow">사진 제출 완료</span><h2 id="receipt-title" ref="receiptHeading" tabindex="-1">인증 접수</h2><strong class="receipt-heading__status">{{ receiptHeadline }}</strong><p>접수 상태를 기록에서 확인할 수 있어요. 합성 데이터 데모이며 실제 방문 증명이 아닙니다.</p></div>
          <dl>
            <div><dt>접수 번호</dt><dd data-testid="receipt-id">{{ verificationId }}</dd></div>
            <div><dt>검토 상태</dt><dd data-testid="review-status">{{ reviewStatusLabel }}</dd></div>
            <div v-if="activeVerification?.reason"><dt>사유</dt><dd data-testid="review-reason">{{ activeVerification.reason }}</dd></div>
          </dl>
          <button v-if="profile && activeVerification?.status === 'REJECTED'" type="button" class="record-action" @click="restartCertification">다시 인증하기</button>
          <button v-else-if="profile && activeVerification" ref="recordAction" type="button" class="record-action" @click="openRecordView">인증 기록 보기</button>
          <button v-else-if="profile" type="button" class="record-action" :disabled="receiptRefreshBusy" :aria-busy="receiptRefreshBusy" @click="retryReceiptStatus">{{ receiptRefreshBusy ? '검토 상태 불러오는 중…' : '검토 상태 다시 불러오기' }}</button>
        </section>
        <p class="privacy">▣ 위치와 사진은 데모 판정·기록에만 사용되며, 실제 탐방이나 안전 판단을 증명하지 않습니다.</p>
        </template>
        <p v-if="navigationStatus" class="navigation-status" role="status">{{ navigationStatus }}</p>
        <nav aria-label="주요 메뉴"><button ref="certificationNavigationButton" type="button" class="nav-item" :class="{ active: navigationSection === 'certification' }" :aria-current="navigationSection === 'certification' ? 'page' : undefined" @click="openCertificationView"><span class="nav-icon" aria-hidden="true">⌂</span><span>오름 인증</span></button><button type="button" class="nav-item" :class="{ active: navigationSection === 'record' }" :aria-current="navigationSection === 'record' ? 'page' : undefined" @click="openRecordView"><span class="nav-icon" aria-hidden="true">⌑</span><span>인증 기록</span></button></nav>
      <section v-if="canStartCertification && measured && !submitted" ref="photoSection" class="photo-submit" aria-labelledby="photo-title">
        <div class="photo-submit__heading"><h2 id="photo-title" ref="photoHeading" tabindex="-1">현장 사진 추가</h2><small>JPEG · PNG · WebP / 장당 10MB · 최대 10장</small></div>
        <div class="photo-pickers">
          <div class="photo-picker"><label for="camera-photo"><strong>카메라로 촬영</strong><small>한 장씩 기존 선택에 추가합니다.</small></label><input id="camera-photo" ref="cameraInput" type="file" accept="image/jpeg,image/png,image/webp" capture="environment" :disabled="photoEditingLocked" @change="selectPhotos($event, 'append')"></div>
          <div class="photo-picker"><label for="photos"><strong>앨범에서 선택</strong><small>유효한 새 선택으로 현재 목록을 교체합니다.</small></label><input id="photos" ref="photoInput" type="file" accept="image/jpeg,image/png,image/webp" multiple :disabled="photoEditingLocked" @change="selectPhotos($event, 'replace')"></div>
        </div>
        <p class="photo-submit__status" aria-live="polite">{{ uploadStatus || '사진을 확인한 뒤 대표 사진을 선택해 주세요. EXIF 위치 정보는 제거해 비공개 보관합니다.' }}</p>
        <section v-if="photoRejections.length" class="photo-errors" role="alert" aria-live="assertive" aria-labelledby="photo-errors-title"><h3 id="photo-errors-title">선택하지 못한 파일</h3><ul><li v-for="rejection in photoRejections" :key="rejection.id"><strong>{{ rejection.name }}</strong><span>{{ rejection.reason }}</span></li></ul></section>
        <div v-if="photos.length" class="photo-previews" aria-label="선택한 사진">
          <article v-for="photo in photos" :key="photo.id" class="photo-preview" :class="{ 'photo-preview--cover': coverPhotoId === photo.id }">
            <img :src="photo.previewUrl" :alt="photo.file.name + ' 미리보기'">
            <div><strong :title="photo.file.name">{{ photo.file.name }}</strong><label><input type="radio" name="cover-photo" :checked="coverPhotoId === photo.id" :disabled="photoEditingLocked" :aria-label="photo.file.name + ' 대표 사진'" @change="selectCover(photo.id)">대표 사진</label></div>
            <button type="button" :disabled="photoEditingLocked" :aria-label="photo.file.name + ' 삭제'" @click="removePhoto(photo.id)">삭제</button>
          </article>
        </div>
        <p v-if="uploadRetryLocked" class="photo-submit__lock" role="status">전송 결과가 확실하지 않아 사진 편집을 잠갔습니다. 같은 사진으로 다시 제출해 주세요.</p>
        <aside class="photo-retention" data-testid="photo-retention-notice" aria-label="사진 보관·삭제 안내">
          <p class="photo-retention__status">비공개 · EXIF 제거 · 사진 7일 · 감사 30일. 인증 검토·기록용.</p>
          <details class="photo-retention__details">
            <summary>사진 보관·삭제 안내 자세히</summary>
            <ul>
              <li>용도: 데모 위치 판정 후 인증 검토·기록 확인에만 사용합니다.</li>
              <li>공개 범위: 업로드 사진은 비공개 저장소에만 보관됩니다.</li>
              <li>EXIF: 업로드 시 위치 메타데이터를 제거합니다.</li>
              <li>사진·파일: 업로드 후 7일 뒤 만료되며, 예약된 정리 작업이 기록과 파일을 삭제합니다.</li>
              <li>감사 이력: 인증 처리 감사 이력은 30일 뒤 정리됩니다.</li>
              <li>삭제/문의: 개별 사진을 직접 삭제하거나 문의를 접수하는 화면은 현재 제공하지 않습니다. 사진은 업로드 7일 후 만료되고 정기 정리에서 삭제됩니다.</li>
            </ul>
          </details>
        </aside>
        <button class="photo-submit__action" @click="submitPhotos" :disabled="uploadBusy || !photos.length" :aria-busy="uploadBusy">{{ uploadBusy ? '사진 제출 중…' : '사진 제출' }}</button>
      </section>
      </section>
      <section v-if="recordOpen && activeVerification" class="record-view" role="dialog" aria-modal="true" aria-labelledby="record-title" @keydown.esc="closeRecordView" @keydown.tab="trapPermissionModalFocus">
        <div class="record-view__panel">
          <button ref="recordCloseButton" type="button" class="record-view__close" aria-label="기록 닫기" @click="closeRecordView">×</button>
          <h2 id="record-title">내 인증 기록</h2>
          <dl>
            <div><dt>접수 번호</dt><dd>{{ activeVerification.verificationId }}</dd></div>
            <div><dt>검토 상태</dt><dd>{{ reviewStatusLabel }}</dd></div>
            <div><dt>최근 갱신</dt><dd data-testid="record-updated-at">{{ formattedUpdatedAt }}</dd></div>
            <div><dt>위치 판정</dt><dd data-testid="record-location">{{ formattedLocationVerdict }}</dd></div>
            <div><dt>사진</dt><dd>{{ photoCountLabel }}</dd></div>
            <div v-if="activeVerification.reason"><dt>사유</dt><dd>{{ activeVerification.reason }}</dd></div>
          </dl>
          <section class="record-collection" aria-labelledby="album-title"><h3 id="album-title">인증 앨범</h3><p v-if="!activeVerification.album.photos.length">등록된 현장 사진이 없어요.</p><ul v-else><li v-for="photo in activeVerification.album.photos" :key="photo.photoId"><span aria-hidden="true">▧</span><b>{{ photo.cover ? '대표 사진' : '현장 사진' }}</b><small>{{ photo.contentType }}</small></li></ul></section>
          <section class="record-progress" aria-labelledby="badge-title"><h3 id="badge-title">오름 배지</h3><template v-if="progress"><p>{{ progress.approvedOreums }} / {{ progress.totalOreums }}개 승인</p><progress :value="progress.approvedOreums" :max="progress.totalOreums">{{ progress.approvedOreums }} / {{ progress.totalOreums }}</progress><ul><li v-for="threshold in [1, 10, 30, 100]" :key="threshold" :class="{ earned: progress.earnedBadges.includes(threshold) }">{{ threshold }}개</li></ul></template><p v-else>승인 기록을 불러오는 중이에요.</p></section>
        </div>
      </section>
    </main>`
}

createApp(App).mount('#app')
