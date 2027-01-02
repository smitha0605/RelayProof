export type Role = 'ADMIN' | 'ENGINEER'

export interface AuthUser {
  id: string
  teamId: string
  fullName: string
  email: string
  role: Role
  mustChangePassword: boolean
}

export interface Page<T> {
  content: T[]
  totalElements: number
  totalPages: number
  number: number
  size: number
}

// Mirrors IncidentStatus.canMoveTo on the server, which is what enforces the rule.
export const nextStatuses = {
  OPEN: ['INVESTIGATING'],
  INVESTIGATING: ['RESOLVED'],
  RESOLVED: ['CLOSED', 'INVESTIGATING'],
  CLOSED: ['INVESTIGATING'],
} as const

export interface Incident {
  id: string
  title: string
  description: string
  severity: 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL'
  status: 'OPEN' | 'INVESTIGATING' | 'RESOLVED' | 'CLOSED'
  createdBy: string
  createdAt: string
  updatedAt: string
  ownerId?: string
  ownerName?: string
}

export interface InvestigationEntry {
  id: string
  incidentId: string
  authorId: string
  authorName: string
  type: 'FINDING' | 'HYPOTHESIS' | 'ATTEMPT' | 'NEXT_STEP'
  content: string
  outcome: string | null
  createdAt: string
}

export interface Evidence {
  id: string
  incidentId: string
  originalFilename: string
  detectedContentType: string
  sizeBytes: number
  uploadedBy: string
  createdAt: string
  sha256?: string | null
}

export interface CompletenessCriterion {
  key: string
  label: string
  achievedPoints: number
  maximumPoints: number
  missingInformation: string | null
}

export interface Completeness {
  score: number
  warning: boolean
  criteria: CompletenessCriterion[]
}

export interface HandoffEvent {
  id: string
  actorId: string
  actorName: string
  eventType: 'SUBMITTED' | 'RETURNED' | 'ACCEPTED'
  reason: string | null
  snapshot: Record<string, unknown> | null
  createdAt: string
}

export interface Handoff {
  id: string
  incidentId: string
  submittedBy: string
  submitterName: string
  receiverId: string
  receiverName: string
  status: 'DRAFT' | 'SUBMITTED' | 'RETURNED' | 'ACCEPTED'
  completenessScore: number | null
  submissionSnapshot: Record<string, unknown> | null
  createdAt: string
  submittedAt: string | null
  decidedAt: string | null
  events: HandoffEvent[]
}

export interface TeamMember {
  id: string
  fullName: string
  email: string
  role: Role
}

export interface ManagedUser extends Omit<AuthUser, 'teamId' | 'mustChangePassword'> {
  active: boolean
  mustChangePassword: boolean
  createdAt: string
}

export interface ActivityEvent {
  id: string
  incidentId: string
  actorId: string | null
  eventType: string
  safeMetadata: Record<string, unknown> | null
  createdAt: string
}

export interface AuditEvent {
  id: string
  actorId: string | null
  action: string
  entityType: string
  entityId: string | null
  safeMetadata: Record<string, unknown> | null
  createdAt: string
}

export interface Dashboard {
  openIncidents: number
  investigatingIncidents: number
  recentlyUpdatedIncidents: Incident[]
  pendingHandoffs: Handoff[]
}

interface CsrfToken {
  headerName: string
  token: string
}

interface UnauthorizedHandlerRegistration {
  active: boolean
  getAuthVersion: () => number
  onUnauthorized: (requestVersion: number) => void
}

export class ApiError extends Error {
  readonly status: number
  readonly fields: Record<string, string>

  constructor(message: string, status: number, fields: Record<string, string> = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.fields = fields
  }
}

const apiBase = import.meta.env.VITE_API_BASE_URL ?? ''
let csrfToken: CsrfToken | null = null
let unauthorizedHandler: UnauthorizedHandlerRegistration | null = null

export function registerUnauthorizedHandler(
  getAuthVersion: () => number,
  onUnauthorized: (requestVersion: number) => void,
): () => void {
  const registration: UnauthorizedHandlerRegistration = {
    active: true,
    getAuthVersion,
    onUnauthorized,
  }
  unauthorizedHandler = registration

  return () => {
    registration.active = false
    if (unauthorizedHandler === registration) unauthorizedHandler = null
  }
}

function notifyUnauthorized(
  path: string,
  registration: UnauthorizedHandlerRegistration | null,
  requestVersion: number | undefined,
): void {
  if (path === '/auth/login' || requestVersion === undefined || !registration?.active) return
  registration.onUnauthorized(requestVersion)
}

export async function refreshCsrfToken(): Promise<void> {
  const response = await fetch(`${apiBase}/api/v1/auth/csrf`, {
    credentials: 'include',
    headers: { Accept: 'application/json' },
  })
  if (!response.ok) {
    throw new ApiError('Could not establish a secure session token.', response.status)
  }
  csrfToken = (await response.json()) as CsrfToken
}

export async function apiRequest<T>(
  path: string,
  init: RequestInit = {},
): Promise<T> {
  const requestHandler = unauthorizedHandler
  const requestAuthVersion = requestHandler?.getAuthVersion()
  const method = (init.method ?? 'GET').toUpperCase()
  const headers = new Headers(init.headers)
  headers.set('Accept', 'application/json')
  const hasBody = init.body !== undefined && init.body !== null
  if (hasBody && !(init.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json')
  }

  if (!['GET', 'HEAD', 'OPTIONS'].includes(method)) {
    if (!csrfToken) await refreshCsrfToken()
    headers.set(csrfToken!.headerName, csrfToken!.token)
  }

  let response: Response
  try {
    response = await fetch(`${apiBase}/api/v1${path}`, {
      ...init,
      method,
      headers,
      credentials: 'include',
    })
  } catch {
    throw new ApiError('Unable to reach RelayProof. Check your connection and try again.', 0)
  }

  if (response.status === 401) {
    notifyUnauthorized(path, requestHandler, requestAuthVersion)
  }

  if (!response.ok) {
const body = await response.json().catch(() => ({})) as {
  detail?: string
  title?: string
  fieldErrors?: Record<string, string>
  errors?: { field?: string; message?: string }[]
}

const legacyFields = Object.fromEntries(
  (body.errors ?? [])
    .filter((entry) => entry.field && entry.message)
    .map((entry) => [entry.field!, entry.message!]),
)

const fields = {
  ...legacyFields,
  ...(body.fieldErrors ?? {}),
}
    throw new ApiError(
      body.detail ?? body.title ?? `Request failed (${response.status}).`,
      response.status,
      fields,
    )
  }

  if (response.status === 204) return undefined as T
  return (await response.json()) as T
}

// For UTF-8 names the server sends a fallback in filename and the real name in
// filename*, so filename* has to be read first.
function attachmentFilename(contentDisposition: string): string | null {
  const encoded = /filename\*=UTF-8''([^;]+)/i.exec(contentDisposition)
  if (encoded) return decodeURIComponent(encoded[1].trim())
  const plain = /filename="((?:\\.|[^"\\])*)"/i.exec(contentDisposition)
  return plain ? plain[1].replace(/\\(.)/g, '$1') : null
}

export async function downloadEvidence(evidenceId: string): Promise<void> {
  const requestHandler = unauthorizedHandler
  const requestAuthVersion = requestHandler?.getAuthVersion()
  const response = await fetch(`${apiBase}/api/v1/evidence/${evidenceId}/download`, {
    credentials: 'include',
  })
  if (response.status === 401) {
    notifyUnauthorized(`/evidence/${evidenceId}/download`, requestHandler, requestAuthVersion)
  }
  if (!response.ok) {
    throw new ApiError('Evidence could not be downloaded.', response.status)
  }
  const contentDisposition = response.headers.get('Content-Disposition') ?? ''
  const filename = attachmentFilename(contentDisposition) ?? 'evidence'
  const url = URL.createObjectURL(await response.blob())
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.click()
  URL.revokeObjectURL(url)
}

export function resetApiStateForTests(): void {
  csrfToken = null
  if (unauthorizedHandler) unauthorizedHandler.active = false
  unauthorizedHandler = null
}
