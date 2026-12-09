export type SystemRole = 'USER' | 'GLOBAL_ADMIN'
export type ProjectRole = 'MANAGER' | 'DEVELOPER' | 'TESTER'
export type ProjectStatus = 'ACTIVE' | 'ARCHIVED'
export type MembershipStatus = 'ACTIVE' | 'INACTIVE'
export type BugStatus = 'OPEN' | 'PLANNED' | 'IN_PROGRESS' | 'ON_VERIFICATION' | 'CLOSED'
export type BugPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL'
export type AssignmentStatus = 'ACTIVE' | 'CANCELLED' | 'COMPLETED'
export type ReleaseStatus = 'PLANNED' | 'IN_DEVELOPMENT' | 'PUBLISHED' | 'CANCELLED'
export type FixReleaseStatus = 'PLANNED' | 'RELEASED' | 'CANCELLED'
export type VerificationResult = 'FIXED' | 'NOT_FIXED'
export type ReferenceType = 'COMMIT' | 'MR'

export interface ProjectData {
  name: string
  description: string
  repositoryUrl: string | null
}
export interface Project extends ProjectData {
  id: string
  status: ProjectStatus
  createdAt: string
  archivedAt: string | null
}
export interface Membership {
  id: string
  userId: string
  userFullName: string
  projectId: string
  role: ProjectRole
  status: MembershipStatus
  joinedAt: string
  leftAt: string | null
}
export interface AdminUser {
  id: string
  fullName: string
  email: string
  role: SystemRole
  active: boolean
  locked: boolean
  createdAt: string
  lastLoginAt: string | null
  accessCreatedAt: string
}
export interface BugData {
  title: string
  description: string
  stepsToReproduce: string | null
  expectedResult: string | null
  actualResult: string | null
  priority: BugPriority
  deadline: string | null
}
export interface Bug extends BugData {
  id: string
  projectId: string
  authorId: string
  authorFullName: string
  status: BugStatus
  createdAt: string
  updatedAt: string
  plannedReleaseId: string | null
}
export interface Assignment {
  id: string
  bugId: string
  executorId: string
  executorFullName: string
  assignedById: string
  assignedByFullName: string
  assignedAt: string
  endedAt: string | null
  status: AssignmentStatus
}
export interface Comment {
  id: string
  bugId: string
  authorId: string
  authorFullName: string
  content: string
  createdAt: string
  updatedAt: string | null
}
export interface Attachment {
  id: string
  bugId: string
  uploadedById: string
  uploadedByFullName: string
  fileName: string
  contentType: string
  fileSize: number
  uploadedAt: string
}
export interface ReferenceData {
  type: ReferenceType
  url: string
  description: string | null
}
export interface Reference extends ReferenceData {
  id: string
  bugId: string
  creatorId: string
  creatorFullName: string
  addedAt: string
}
export interface Verification {
  id: string
  bugId: string
  testerId: string
  testerFullName: string
  result: VerificationResult
  comment: string | null
  verifiedAt: string
}
export interface Change {
  id: string
  fieldName: string
  oldValue: string | null
  newValue: string | null
  changedAt: string
  changedById: string
  changedByFullName: string
}
export interface ReleaseData {
  name: string
  version: string
  description: string
  plannedDate: string | null
}
export interface Release extends ReleaseData {
  id: string
  projectId: string
  status: ReleaseStatus
  releasedAt: string | null
}
export interface ReleaseLink {
  id: string
  bugId: string
  releaseId: string
  status: FixReleaseStatus
  createdAt: string
  releasesNotes: string | null
}
export interface ReleaseDetails {
  release: Release
  links: ReleaseLink[]
}
