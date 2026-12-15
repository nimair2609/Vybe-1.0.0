export type MoodType = 'GENERAL' | 'HAPPY' | 'HEARTBREAK' | 'CHILL' | 'HEALING' | 'FUN';

export interface MoodConfig {
  type: MoodType;
  title: string;
  subtitle: string;
  emoji: string;
  accentColor: string;
  gradient: string;
  vibeTagline: string;
  safetyGuideline: string;
}

export const MOOD_DEFINITIONS: Record<MoodType, MoodConfig> = {
  GENERAL: {
    type: 'GENERAL',
    title: 'General',
    subtitle: 'Mixup feed of all community vibes',
    emoji: '🌐',
    accentColor: '#00E5FF',
    gradient: 'from-[#00C6FF] to-[#0072FF]',
    vibeTagline: 'All moods combined. Explore the unfiltered diversity of VYBE.',
    safetyGuideline: 'Open to everyone. Be respectful and mindful of diverse emotions.',
  },
  HAPPY: {
    type: 'HAPPY',
    title: 'Happy',
    subtitle: 'Celebrations, gratitude & wins',
    emoji: '✨',
    accentColor: '#FBBF24',
    gradient: 'from-[#F59E0B] to-[#FBBF24]',
    vibeTagline: 'Share your wins, everyday joys, and wholesome energy.',
    safetyGuideline: 'Celebrate together and keep the vibes uplifting!',
  },
  HEARTBREAK: {
    type: 'HEARTBREAK',
    title: 'Heartbreak',
    subtitle: 'Supportive reflections & solidarity',
    emoji: '💔',
    accentColor: '#818CF8',
    gradient: 'from-[#6366F1] to-[#EC4899]',
    vibeTagline: 'A safe space for honesty, healing tears, and silent company.',
    safetyGuideline: 'Be kind. Hostility or unwanted romantic pressure is prohibited.',
  },
  CHILL: {
    type: 'CHILL',
    title: 'Chill',
    subtitle: 'Lo-fi beats, thoughts & cozy moments',
    emoji: '☕',
    accentColor: '#34D399',
    gradient: 'from-[#10B981] to-[#3B82F6]',
    vibeTagline: 'Low-stimulus zone for slow thoughts, coffee, and calm music.',
    safetyGuideline: 'No loud arguments or controversial debates here.',
  },
  HEALING: {
    type: 'HEALING',
    title: 'Healing & Beginning',
    subtitle: 'Growth, fresh starts & encouragement',
    emoji: '🌱',
    accentColor: '#2DD4BF',
    gradient: 'from-[#14B8A6] to-[#06B6D4]',
    vibeTagline: 'Reset your trajectory. Share milestones and small breakthroughs.',
    safetyGuideline: 'Encouragement only. Vulnerability is respected.',
  },
  FUN: {
    type: 'FUN',
    title: 'Fun',
    subtitle: 'Memes, gaming banter & creative chaos',
    emoji: '🔥',
    accentColor: '#F43F5E',
    gradient: 'from-[#F43F5E] to-[#FB7185]',
    vibeTagline: 'Unfiltered laughter, viral Indian memes, and quick challenges.',
    safetyGuideline: 'Keep it lighthearted; no harassment masked as jokes.',
  },
};

export type OfficialVybeBadge = 'VERIFIED_BLUE' | 'VIP_GOLD' | 'SHOP_GOLD' | 'WORKER_GREEN';

export type LivePulseStatus = 
  | 'Open to chatting'
  | 'Feeling creative'
  | 'Listening to music'
  | 'Looking for gaming partner'
  | 'Taking quiet time'
  | 'None';

export interface User {
  id: string;
  username: string;
  displayName: string;
  publicVybeId: string;
  bio: string;
  avatarUrl: string;
  coverUrl: string;
  isVerified: boolean;
  isVip: boolean;
  isVerifiedBusiness: boolean;
  isWorker: boolean;
  followersCount: number;
  followingCount: number;
  postsCount: number;
  currentMood?: MoodType;
  livePulse: LivePulseStatus;
  isOnline: boolean;
  badges: OfficialVybeBadge[];
  joinedDate: string;
  location?: string;
  website?: string;
  interestTags?: string[];
  pinnedPostIds?: string[];
  profileViewsCount?: number;
  isFollowedByMe?: boolean;
  isFollowRequestedByMe?: boolean;
  followsMe?: boolean;
  isPrivate?: boolean;
  isBlocked?: boolean;
  role?: string;
  firstName?: string;
  lastName?: string;
  messagePrivacy?: 'EVERYONE' | 'FOLLOWERS' | 'NOBODY';
}

export type VybeReaction = 'VYBE' | 'LOVE' | 'FIRE' | 'HAHA' | 'WOW' | 'HUNDRED';

export function normalizeVybeReaction(raw?: string | null): VybeReaction {
  switch (String(raw || '').trim().toUpperCase()) {
    case 'LOVE':
    case 'HEART':
    case 'FINGER_HEART':
    case 'LIKE':
      return 'LOVE';
    case 'FIRE':
    case 'FLAME':
    case 'HEAT':
      return 'FIRE';
    case 'HAHA':
    case 'LAUGH':
    case 'CLAP':
    case 'VYBE_CLAP':
    case 'JOY':
    case 'LOL':
      return 'HAHA';
    case 'WOW':
    case 'SURPRISE':
    case 'AMAZED':
      return 'WOW';
    case 'HUNDRED':
    case '100':
    case 'RESPECT':
    case 'SPARK':
    case 'SAD':
    case 'WAVE':
      return 'HUNDRED';
    case 'VYBE':
    case 'VYBE_PULSE':
    case 'PULSE':
    default:
      return 'VYBE';
  }
}

export function vybeReactionToWire(reaction: VybeReaction): string {
  switch (reaction) {
    case 'LOVE':
      return 'LOVE';
    case 'FIRE':
      return 'FLAME';
    case 'HAHA':
      return 'LAUGH';
    case 'WOW':
      return 'WOW';
    case 'HUNDRED':
      return 'SPARK';
    case 'VYBE':
    default:
      return 'PULSE';
  }
}

export interface ReactionDetail {
  id: VybeReaction;
  label: string;
  emoji: string;
  color: string;
}

export const VYBE_REACTIONS: ReactionDetail[] = [
  { id: 'VYBE', label: 'VYBE', emoji: 'V', color: '#5B4BFF' },
  { id: 'LOVE', label: 'Love', emoji: '♥', color: '#111827' },
  { id: 'FIRE', label: 'Fire', emoji: '🔥', color: '#111827' },
  { id: 'HAHA', label: 'Haha', emoji: '😄', color: '#111827' },
  { id: 'WOW', label: 'Wow', emoji: '😮', color: '#111827' },
  { id: 'HUNDRED', label: '100', emoji: '100', color: '#111827' },
];

export interface PostComment {
  id: string;
  postId: string;
  author: User;
  content: string;
  timestamp: string;
  createdAtIso?: string;
  likesCount: number;
  isLiked?: boolean;
  userReaction?: VybeReaction;
}

export interface MusicAttachment {
  trackId: string;
  title: string;
  artist: string;
  previewUrl?: string;
  coverUrl?: string;
}

export interface Post {
  id: string;
  author: User;
  caption: string;
  mediaUrls: string[];
  mediaType: 'TEXT' | 'IMAGE' | 'VIDEO' | 'REEL';
  timestamp: string;
  createdAtIso?: string;
  likesCount: number;
  commentsCount: number;
  savesCount: number;
  sharesCount: number;
  viewsCount: number;
  isLiked: boolean;
  isSaved: boolean;
  isPinned?: boolean;
  isUnfiltered?: boolean;
  isVybesReel?: boolean;
  tags: string[];
  moodZone?: MoodType;
  comments: PostComment[];
  locationName?: string;
  audioTrackTitle?: string;
  musicAttachment?: MusicAttachment;
  userReaction?: VybeReaction;
  reactionsCount: Record<VybeReaction, number>;
}

export interface StoryCropRect {
  x: number;
  y: number;
  width: number;
  height: number;
  aspect?: string;
}

export interface StoryTransform {
  scale: number;
  rotation?: number;
  rotationDeg?: number;
  offsetX?: number;
  offsetY?: number;
}

export interface StoryOverlay {
  id: string;
  type: 'TEXT' | 'STICKER';
  content?: string;
  text?: string;
  x: number; // 0..100 percent or 0..1 ratio
  y: number; // 0..100 percent or 0..1 ratio
  color?: string;
  bgColor?: string;
  scale?: number;
  rotation?: number;
}

export interface AudioTrack {
  id: string;
  title: string;
  artist: string;
  album?: string;
  genre?: string;
  durationSec: number;
  audioUrl: string;
  streamUrl?: string;
  coverUrl?: string;
  usageCount?: number;
  isActive?: boolean;
}

export interface StoryViewerItem {
  viewerId: string;
  username: string;
  displayName: string;
  avatarUrl: string;
  isVerified: boolean;
  viewedAt: string;
  timestamp?: string;
}

export type StoryViewerInfo = StoryViewerItem;

export interface StoryComment {
  id: string;
  storyId: string;
  author: User;
  content: string;
  createdAtIso: string;
  timestamp: string;
}

export interface Story {
  id: string;
  author: User;
  mediaUrl: string;
  caption: string;
  mediaType: 'PHOTO' | 'VIDEO' | 'TEXT' | 'MUSIC';
  audience: 'Public' | 'Followers' | 'LINKUPS' | 'VYBE Matches' | 'Only Me';
  musicTrackTitle?: string;
  timestamp: string;
  createdAtIso?: string;
  expiresAtIso?: string;
  expiresHoursRemaining: number;
  isViewed: boolean;
  reactionsCount: number;
  isLikedByMe: boolean;
  myReaction?: VybeReaction;
  textBackgroundColor?: string;
  viewsCount?: number;
  commentsCount?: number;
  cropRect?: StoryCropRect;
  transform?: StoryTransform;
  overlays?: StoryOverlay[];
  trimStartMs?: number;
  trimEndMs?: number;
  audioTrackId?: string;
  audioTrackUrl?: string;
  audioVolume?: number;
  storyVolume?: number;
  backgroundGradient?: string;
}

export interface CrossedPathEncounter {
  id: string;
  type: 'MISSED_CONNECTION' | 'VENUE_EVENT' | 'BROAD_NEARBY';
  title: string;
  description: string;
  broadLocation: string;
  venueOrEventName?: string;
  encounterDate: string;
  poster: User;
  isAnonymous: boolean;
  expiresHoursRemaining: number;
  potentialMatchesCount: number;
  hasSentRequest: boolean;
  requestStatus: 'PENDING' | 'ACCEPTED' | 'DECLINED';
  tags: string[];
  photoUrl?: string;
}

export interface TimeCapsule {
  id: string;
  title: string;
  sender: User;
  recipientSummary: string;
  sealedMessage: string;
  mediaAttachmentUrl?: string;
  unlockDateFormatted: string;
  unlockTimestampMs: number;
  isUnlocked: boolean;
  createdAtFormatted: string;
  categoryTheme: string;
}

export interface UnloadMessage {
  id: string;
  senderName: string;
  isAnonymous: boolean;
  text: string;
  timestamp: string;
  isMe: boolean;
}

export interface UnloadRoom {
  id: string;
  roomCode: string;
  title: string;
  description: string;
  topicTag: string;
  mode: 'Voice & Text' | 'Voice Only' | 'Text Only';
  activeListenersCount: number;
  isHostOnline: boolean;
  recentMessages: UnloadMessage[];
  hostName: string;
  safetyNotice: string;
}

export interface DirectMessage {
  id: string;
  clientId?: string;
  senderId: string;
  text: string;
  timestamp: string;
  createdAtIso?: string;
  isMe: boolean;
  mediaUrl?: string;
  mediaType?: 'TEXT' | 'IMAGE' | 'AUDIO' | 'LOCATION';
  reactions?: string[];
  replyToText?: string;
  replyToId?: string;
  status?: 'SENDING' | 'SENT' | 'FAILED';
  errorMessage?: string;
}

export interface Conversation {
  id: string;
  peerUser: User;
  lastMessage: string;
  lastMessageTimestamp: string;
  lastMessageCreatedAtIso?: string;
  unreadCount: number;
  messages: DirectMessage[];
  chatTheme?: 'CYBER_LUXE' | 'SUNSET' | 'NEON_VIOLET' | 'EMERALD';
  isMuted?: boolean;
  isGroup?: boolean;
  groupName?: string;
  peerBlocked?: boolean;
}

export interface NotificationItem {
  id: string;
  recipientId: string;
  actorId?: string;
  actorUsername?: string;
  actorDisplayName?: string;
  actorAvatarUrl?: string;
  type: string;
  title: string;
  body: string;
  targetId?: string;
  conversationId?: string;
  isRead: boolean;
  createdAtIso: string;
  timestamp: string;
}

export interface AuthSessionUser {
  id: string;
  email: string;
  accessToken: string;
  refreshToken?: string;
  expiresAt?: number;
}

export interface CatalogItem {
  id: string;
  name: string;
  priceFormatted: string;
  description: string;
  imageUrl: string;
  inStock: boolean;
}

export interface ShopReview {
  id: string;
  author: User;
  ratingStars: number;
  reviewText: string;
  timestamp: string;
  ownerReply?: string;
}

export interface VybeShop {
  id: string;
  businessName: string;
  category: string;
  description: string;
  logoUrl: string;
  coverUrl: string;
  rating: number;
  reviewsCount: number;
  isVerifiedBusiness: boolean;
  openingHours: string;
  locationAddress: string;
  contactPhone: string;
  contactEmail: string;
  catalog: CatalogItem[];
  reviews: ShopReview[];
  followersCount: number;
}

export type CircleJoinMode = 'PUBLIC' | 'PRIVATE' | 'APPROVAL';
export type CircleMemberRole = 'OWNER' | 'MODERATOR' | 'MEMBER';
export type CircleMemberStatus = 'ACCEPTED' | 'PENDING' | 'REJECTED';

export interface Community {
  id: string;
  creatorId?: string;
  name: string;
  description: string;
  category: string;
  avatarUrl: string;
  bannerUrl: string;
  membersCount: number;
  isJoined: boolean;
  isPending?: boolean;
  joinMode?: CircleJoinMode;
  myRole?: CircleMemberRole;
  rules?: string[];
  tags: string[];
  isVerified?: boolean;
  conversationId?: string;
  isArchived?: boolean;
}

export interface CircleMember {
  communityId: string;
  userId: string;
  role: CircleMemberRole;
  status: CircleMemberStatus;
  joinedAt?: string;
  user: User;
}

export interface CirclePost {
  id: string;
  communityId: string;
  author: User;
  title?: string;
  content: string;
  mediaUrl?: string;
  postKind: 'POST' | 'ANNOUNCEMENT' | 'QUESTION' | 'WIN' | 'DISCUSSION' | 'RESOURCE';
  postType?: string;
  isPinned: boolean;
  likesCount: number;
  commentsCount: number;
  createdAtIso: string;
  timestamp: string;
}

export interface CirclePollOption {
  id: string;
  label: string;
  votesCount: number;
}

export interface CirclePoll {
  id: string;
  communityId: string;
  creator: User;
  question: string;
  options: CirclePollOption[];
  allowMultiple: boolean;
  endsAtIso?: string;
  myVoteOptionIds: string[];
  mySelectedOptionIds?: string[];
  createdAtIso: string;
}

export interface CircleEvent {
  id: string;
  communityId: string;
  creator: User;
  title: string;
  description: string;
  eventType: 'ONLINE' | 'IN_PERSON';
  eventMode?: 'ONLINE' | 'IN_PERSON';
  locationOrLink: string;
  startsAtIso: string;
  goingCount: number;
  interestedCount: number;
  myRsvp?: 'GOING' | 'INTERESTED' | 'NOT_GOING';
}

export interface CircleResource {
  id: string;
  communityId: string;
  uploader: User;
  authorName?: string;
  title: string;
  description: string;
  resourceType: 'LINK' | 'FILE' | 'GUIDE' | 'TEMPLATE' | 'TOOL';
  resourceUrl: string;
  createdAtIso: string;
}

export interface SpiritualReflection {
  id: string;
  quote: string;
  traditionOrAuthor: string;
  theme: string;
  audioCue: string;
}

export interface SpiritualIntention {
  id: string;
  text: string;
  timestamp: string;
  isFulfilled: boolean;
}

export interface GitHubReleaseInfo {
  tagName: string;
  name: string;
  body: string;
  htmlUrl: string;
  downloadUrl?: string;
  apkFileName?: string;
  apkFileSize: number;
  isNewerThanInstalled: boolean;
  isOlderThanInstalled: boolean;
  publishedAt?: string;
  latestCommitShortSha?: string;
  latestActionRunNumber?: number;
}

// -------------------------------------------------------------
// VYBE GROW 2.0 Types (100% Supabase-Backed)
// -------------------------------------------------------------
export type FieldVisibility = 'PUBLIC' | 'CONNECTIONS' | 'PRIVATE';

export interface GrowProfile {
  userId: string;
  headline: string;
  currentRole: string;
  companyOrSchool: string;
  location: string;
  skills: string[];
  interests: string[];
  educationJson: Array<{ school: string; degree: string; field: string; period: string }>;
  experienceJson: Array<{ role: string; company: string; period: string; summary: string }>;
  achievements: string[];
  portfolioLinks: Array<{ label: string; url: string }>;
  openToCollaborate: boolean;
  openToMentor: boolean;
  openToHire: boolean;
  isPublicDiscoverable: boolean;
  headlineVisibility: FieldVisibility;
  skillsVisibility: FieldVisibility;
  educationVisibility: FieldVisibility;
  experienceVisibility: FieldVisibility;
  linksVisibility: FieldVisibility;
  user?: User;
  canViewFull?: boolean;
  isConnected?: boolean;
}

export interface GrowRequest {
  id: string;
  senderId: string;
  recipientId: string;
  requestType: 'CONNECT' | 'MENTORSHIP' | 'COLLABORATION';
  note: string;
  status: 'PENDING' | 'ACCEPTED' | 'DECLINED';
  createdAtIso: string;
  sender?: User;
  recipient?: User;
}

export interface GrowthProgramTask {
  id: string;
  programId: string;
  title: string;
  description: string;
  sortOrder: number;
  points: number;
  isCompletedByMe?: boolean;
}

export interface GrowthProgram {
  id: string;
  creatorId: string;
  creator?: User;
  title: string;
  description: string;
  category: string;
  difficulty: 'BEGINNER' | 'INTERMEDIATE' | 'ADVANCED';
  durationDays: number;
  coverUrl?: string;
  participantsCount: number;
  isFeatured: boolean;
  isArchived?: boolean;
  isEnrolled?: boolean;
  progressPercent?: number;
  tasks: GrowthProgramTask[];
}

export interface PersonalHabit {
  id: string;
  userId: string;
  title: string;
  category: string;
  cadence: 'DAILY' | 'WEEKLY';
  targetPerWeek: number;
  currentStreak: number;
  bestStreak: number;
  isArchived: boolean;
  completedToday: boolean;
}

export interface PersonalGoal {
  id: string;
  userId: string;
  title: string;
  description: string;
  category: string;
  targetDate?: string;
  progressPercent: number;
  status: 'ACTIVE' | 'COMPLETED' | 'PAUSED';
  milestones: Array<{ id: string; title: string; done: boolean }>;
}

export interface GrowProject {
  id: string;
  authorId: string;
  author: User;
  title: string;
  summary: string;
  category: string;
  tags: string[];
  mediaUrls: string[];
  demoUrl?: string;
  repoUrl?: string;
  seekingRoles: string[];
  likesCount: number;
  bookmarksCount: number;
  isLikedByMe: boolean;
  isBookmarkedByMe: boolean;
  isArchived?: boolean;
  createdAtIso: string;
}

export type OpportunityCategory =
  | 'INTERNSHIPS'
  | 'FULL_TIME_JOBS'
  | 'PART_TIME_JOBS'
  | 'FREELANCE_GIGS'
  | 'PROJECTS'
  | 'COLLABORATIONS'
  | 'HACKATHONS'
  | 'GRANTS_FELLOWSHIPS'
  | 'RESEARCH'
  | 'MENTORSHIP';

export const OPPORTUNITY_CATEGORIES: Array<{ id: OpportunityCategory; label: string }> = [
  { id: 'INTERNSHIPS', label: 'Internships' },
  { id: 'FULL_TIME_JOBS', label: 'Full-Time Jobs' },
  { id: 'PART_TIME_JOBS', label: 'Part-Time Jobs' },
  { id: 'FREELANCE_GIGS', label: 'Freelance Gigs' },
  { id: 'PROJECTS', label: 'Projects' },
  { id: 'COLLABORATIONS', label: 'Collaborations' },
  { id: 'HACKATHONS', label: 'Hackathons' },
  { id: 'GRANTS_FELLOWSHIPS', label: 'Grants & Fellowships' },
  { id: 'RESEARCH', label: 'Research' },
  { id: 'MENTORSHIP', label: 'Mentorship' }
];

export interface Opportunity {
  id: string;
  posterId: string;
  poster: User;
  title: string;
  organization: string;
  description: string;
  category: OpportunityCategory;
  workMode: 'REMOTE' | 'HYBRID' | 'ON_SITE';
  location?: string;
  compensation?: string;
  deadline?: string;
  applyUrl?: string;
  skillsRequired: string[];
  applicantsCount: number;
  hasApplied?: boolean;
  isBookmarked?: boolean;
  isClosed?: boolean;
  createdAtIso: string;
}

export interface OpportunityApplication {
  id: string;
  opportunityId: string;
  applicantId: string;
  applicant?: User;
  coverNote: string;
  resumeUrl?: string;
  resumeFileName?: string;
  portfolioUrl?: string;
  status: 'SUBMITTED' | 'REVIEWING' | 'SHORTLISTED' | 'ACCEPTED' | 'REJECTED';
  createdAtIso: string;
}

// -------------------------------------------------------------
// Platform Config & VYBE Command Center Types
// -------------------------------------------------------------
export interface PlatformSafetyLimits {
  maxPostLength: number;
  maxMediaPerPost: number;
  maxReportsBeforeAutoHide: number;
  newAccountCooldownMinutes: number;
}

export type RegistrationMode = 'OPEN' | 'INVITE_ONLY' | 'CLOSED';

export interface PlatformConfigState {
  storiesEnabled: boolean;
  circlesEnabled: boolean;
  growEnabled: boolean;
  opportunitiesEnabled: boolean;
  directMessagesEnabled: boolean;
  voiceRoomsEnabled: boolean;
  crossedPathsEnabled: boolean;
  timeCapsulesEnabled: boolean;
  unfilteredEnabled: boolean;
  whatNextEnabled: boolean;
  doubleTakeEnabled: boolean;
  liveStreamEnabled: boolean;
  voiceCallsEnabled: boolean;
  spiritualModeEnabled: boolean;
  maintenanceMode: boolean;
  maintenanceBanner: string;
  maintenanceMessage: string;
  announcementBanner: string;
  announcementActive: boolean;
  announcementLink: string;
  communityGuidelinesUrl: string;
  minAndroidVersionCode: number;
  latestAndroidVersionCode: number;
  forceUpdateUrl: string;
  registrationMode: RegistrationMode;
  safetyLimits: PlatformSafetyLimits;
}

export const DEFAULT_PLATFORM_SAFETY_LIMITS: PlatformSafetyLimits = {
  maxPostLength: 2000,
  maxMediaPerPost: 10,
  maxReportsBeforeAutoHide: 5,
  newAccountCooldownMinutes: 0
};

export const DEFAULT_PLATFORM_CONFIG: PlatformConfigState = {
  storiesEnabled: true,
  circlesEnabled: true,
  growEnabled: true,
  opportunitiesEnabled: true,
  directMessagesEnabled: true,
  voiceRoomsEnabled: true,
  crossedPathsEnabled: true,
  timeCapsulesEnabled: true,
  unfilteredEnabled: true,
  whatNextEnabled: true,
  doubleTakeEnabled: true,
  liveStreamEnabled: true,
  voiceCallsEnabled: true,
  spiritualModeEnabled: true,
  maintenanceMode: false,
  maintenanceBanner: '',
  maintenanceMessage: "VYBE is undergoing scheduled performance upgrades. We'll be back shortly!",
  announcementBanner: 'Welcome to VYBE 2.0 — Meaningful connections, Circles & GROW.',
  announcementActive: false,
  announcementLink: '',
  communityGuidelinesUrl: 'https://vybeonline.netlify.app/community-guidelines',
  minAndroidVersionCode: 1,
  latestAndroidVersionCode: 1,
  forceUpdateUrl: '',
  registrationMode: 'OPEN',
  safetyLimits: { ...DEFAULT_PLATFORM_SAFETY_LIMITS }
};

export interface AdminCapabilities {
  viewDashboard: boolean;
  viewAnalytics: boolean;
  viewAuditLogs: boolean;
  exportData: boolean;
  moderateContent: boolean;
  resolveReports: boolean;
  moderateCircles: boolean;
  moderateGrow: boolean;
  moderateExperiences: boolean;
  manageAudio: boolean;
  suspendUsers: boolean;
  banUsers: boolean;
  grantBadges: boolean;
  grantWorkerBadge: boolean;
  manageVerifications: boolean;
  manageBusinesses: boolean;
  manageSupportTickets: boolean;
  reviewAppeals: boolean;
  manageStaff: boolean;
  managePlatformConfig: boolean;
  sendBroadcastPush: boolean;
  publishGrowPrograms: boolean;
}

export const DEFAULT_ADMIN_CAPABILITIES: AdminCapabilities = {
  viewDashboard: false,
  viewAnalytics: false,
  viewAuditLogs: false,
  exportData: false,
  moderateContent: false,
  resolveReports: false,
  moderateCircles: false,
  moderateGrow: false,
  moderateExperiences: false,
  manageAudio: false,
  suspendUsers: false,
  banUsers: false,
  grantBadges: false,
  grantWorkerBadge: false,
  manageVerifications: false,
  manageBusinesses: false,
  manageSupportTickets: false,
  reviewAppeals: false,
  manageStaff: false,
  managePlatformConfig: false,
  sendBroadcastPush: false,
  publishGrowPrograms: false
};

export interface AdminDashboardMetrics {
  totalUsers: number;
  dauUsers: number;
  wauUsers: number;
  mauUsers: number;
  activeDailyUsers: number;
  activeWeeklyUsers: number;
  activeMonthlyUsers: number;
  newUsers24h: number;
  newUsers7d: number;
  suspendedUsers: number;
  bannedUsers: number;
  verifiedUsers?: number;
  vipUsers?: number;
  officialUsers?: number;
  totalPosts: number;
  unfilteredPosts?: number;
  totalStories: number;
  totalComments: number;
  totalLikes: number;
  totalSaves?: number;
  totalMessages: number;
  totalCircles: number;
  circlePosts?: number;
  totalPrograms: number;
  totalProjects: number;
  totalOpportunities: number;
  totalApplications?: number;
  audioTracksCount?: number;
  activeDevices: number;
  totalReports?: number;
  pendingReports: number;
  openReports: number;
  pendingVerifications: number;
  circleReportsOpen?: number;
  opportunityReportsOpen?: number;
  openTickets?: number;
  pendingAppeals?: number;
  businessPending?: number;
  liveRoomsCount?: number;
  pollsCount?: number;
  capsulesCount?: number;
  doubleTakesCount?: number;
  crossedPathsCount?: number;
}

export interface AdminAnalyticsPoint {
  date: string;
  signups: number;
  activeUsers: number;
  posts: number;
  reports: number;
  tickets: number;
  applications: number;
}

export interface AdminUserHistory {
  userId: string;
  moderationActions: Array<{
    id: string;
    action_type: string;
    reason?: string;
    duration_hours?: number | null;
    expires_at?: string | null;
    is_active?: boolean;
    created_at: string;
  }>;
  appeals: ModerationAppealItem[];
  tickets: SupportTicketItem[];
  reportsAgainst: Array<{
    id: string;
    target_type: string;
    reason: string;
    status: string;
    admin_notes?: string;
    created_at: string;
  }>;
}

export interface BusinessApplicationItem {
  id: string;
  ownerId: string;
  businessName: string;
  category: string;
  gstinOrRegNumber?: string;
  description?: string;
  city?: string;
  fullAddress?: string;
  contactPhone?: string;
  contactEmail?: string;
  verificationStatus: 'PENDING' | 'UNDER_REVIEW' | 'APPROVED' | 'REJECTED' | 'MORE_INFO_REQUIRED';
  verificationNotes?: string;
  approvedAt?: string;
  createdAt: string;
  ownerUsername?: string;
  ownerDisplayName?: string;
  ownerAvatarUrl?: string;
}

export type SupportTicketCategory =
  | 'GENERAL'
  | 'ACCOUNT'
  | 'BUG'
  | 'SAFETY'
  | 'APPEAL'
  | 'BILLING'
  | 'CREATOR'
  | 'BUSINESS';

export type SupportTicketPriority = 'LOW' | 'NORMAL' | 'HIGH' | 'URGENT';

export type SupportTicketStatus = 'OPEN' | 'IN_PROGRESS' | 'WAITING_USER' | 'RESOLVED' | 'CLOSED';

export interface SupportTicketMessageItem {
  id: string;
  ticketId: string;
  senderId: string;
  isStaffReply: boolean;
  message: string;
  createdAt: string;
}

export interface SupportTicketItem {
  id: string;
  userId: string;
  category: SupportTicketCategory;
  priority: SupportTicketPriority;
  subject: string;
  description: string;
  status: SupportTicketStatus;
  assignedTo?: string | null;
  resolutionNotes?: string | null;
  createdAt: string;
  updatedAt: string;
  resolvedAt?: string | null;
  username?: string;
  displayName?: string;
  avatarUrl?: string;
  messages: SupportTicketMessageItem[];
}

export type ModerationAppealTargetType = 'ACCOUNT' | 'POST' | 'CIRCLE' | 'COMMENT';
export type ModerationAppealStatus = 'PENDING' | 'UNDER_REVIEW' | 'APPROVED' | 'REJECTED';

export interface ModerationAppealItem {
  id: string;
  userId: string;
  targetType: ModerationAppealTargetType;
  targetId: string;
  reason: string;
  evidenceUrl?: string | null;
  status: ModerationAppealStatus;
  decisionNotes?: string | null;
  reviewedBy?: string | null;
  reviewedAt?: string | null;
  createdAt: string;
  updatedAt: string;
  username?: string;
  displayName?: string;
  avatarUrl?: string;
  isBanned?: boolean;
  isSuspended?: boolean;
}

export type CampaignAudienceType =
  | 'ALL_USERS'
  | 'TARGET_USER'
  | 'ROLE_SEGMENT'
  | 'VERIFIED_CREATORS'
  | 'VIP_MEMBERS'
  | 'BUSINESS_SHOPS';

export interface NotificationCampaignItem {
  id: string;
  createdBy?: string | null;
  creatorEmail?: string;
  title: string;
  message: string;
  audienceType: CampaignAudienceType;
  audienceFilter?: Record<string, any>;
  destination: string;
  targetId?: string | null;
  channel: string;
  targetedCount: number;
  deliveredCount: number;
  failedCount: number;
  status: string;
  createdAt: string;
}

export interface AdminExperiencesSnapshot {
  featureFlags: Record<string, boolean>;
  unload: { activeRooms: any[]; totalActiveRooms: number };
  unfiltered: { snapshotsCount: number };
  whatNext: { polls: any[]; totalActivePolls: number };
  timeCapsule: { capsules: any[]; sealedCount: number };
  doubleTake: { prompts: any[]; activePromptsCount: number; dailyPrompt?: string | null };
  crossedPaths: { signalsCount: number };
  stories: { recentStories: any[]; totalActiveStories: number };
}

export type AdminStaffRole = 'OWNER_ADMIN' | 'SUPER_ADMIN' | 'ADMIN' | 'MODERATOR' | 'SUPPORT_ADMIN' | 'ANALYST';

export interface AdminStaffMember {
  userId: string;
  role: AdminStaffRole;
  isActive: boolean;
  email?: string;
  username?: string;
  displayName?: string;
  avatarUrl?: string;
  createdAtIso?: string;
}

// -------------------------------------------------------------
// VYBE 2.0 Stabilization: Reporting, Double Take, Calls & Undo
// -------------------------------------------------------------
export type ReportCategory =
  | 'SPAM'
  | 'HARASSMENT'
  | 'HATE_SPEECH'
  | 'NUDITY'
  | 'VIOLENCE'
  | 'SCAM_IMPERSONATION'
  | 'SELF_HARM'
  | 'FALSE_INFORMATION'
  | 'INTELLECTUAL_PROPERTY'
  | 'MINOR_SAFETY'
  | 'OTHER';

export const REPORT_CATEGORY_OPTIONS: Array<{
  id: ReportCategory;
  label: string;
  description: string;
}> = [
  { id: 'SPAM', label: 'Spam or misleading', description: 'Unsolicited promotions, bots, or repetitive links' },
  { id: 'HARASSMENT', label: 'Harassment or bullying', description: 'Targeted abuse, intimidation, or threats' },
  { id: 'HATE_SPEECH', label: 'Hate speech or discrimination', description: 'Attacks based on protected characteristics' },
  { id: 'NUDITY', label: 'Nudity or sexual content', description: 'Explicit imagery or non-consensual sexual content' },
  { id: 'VIOLENCE', label: 'Violence or dangerous acts', description: 'Graphic violence, threats, or dangerous stunts' },
  { id: 'SCAM_IMPERSONATION', label: 'Scam, fraud, or impersonation', description: 'Financial scams or pretending to be someone else' },
  { id: 'SELF_HARM', label: 'Self-harm or suicide concern', description: 'Encouragement or depiction of self-injury' },
  { id: 'FALSE_INFORMATION', label: 'False information', description: 'Deceptive claims or manipulated media' },
  { id: 'INTELLECTUAL_PROPERTY', label: 'Intellectual property violation', description: 'Copyright or trademark infringement' },
  { id: 'MINOR_SAFETY', label: 'Minor safety concern', description: 'Exploitation or endangerment of minors' },
  { id: 'OTHER', label: 'Other', description: 'Another safety or Community Guidelines concern' }
];

export type ReportTargetType = 'USER' | 'POST' | 'STORY' | 'REEL' | 'COMMENT' | 'MESSAGE';

export type ReportStatus =
  | 'SUBMITTED'
  | 'UNDER_REVIEW'
  | 'ACTION_TAKEN'
  | 'REJECTED'
  | 'RESOLVED'
  | 'OPEN'
  | 'INVESTIGATING'
  | 'PENDING'
  | 'DISMISSED';

export interface DoubleTakeAnswer {
  id: string;
  promptId: string;
  author: User;
  answerText: string;
  createdAtIso: string;
  timestamp: string;
}

export interface DoubleTakePrompt {
  id: string;
  creatorId: string;
  creator?: User;
  promptText: string;
  category: string;
  expiresAtIso?: string;
  createdAtIso: string;
  answersCount: number;
  answers: DoubleTakeAnswer[];
  myAnswerText?: string;
}

export interface UndoBannerState {
  id: string;
  message: string;
  actionLabel: string;
  undoLabel?: string;
  onUndo: () => Promise<void> | void;
}

export interface WebCallState {
  isActive: boolean;
  sessionId?: string;
  peerUser: User | null;
  isVideo: boolean;
  isIncoming: boolean;
  isMuted: boolean;
  isCameraOff: boolean;
  durationSeconds: number;
  status: 'RINGING' | 'CONNECTING' | 'CONNECTED' | 'BUSY' | 'MISSED' | 'ENDED' | 'DECLINED';
  error?: string;
}


