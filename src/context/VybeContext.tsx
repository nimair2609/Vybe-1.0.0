import React, { createContext, useContext, useState, useEffect, useRef } from 'react';
import { vybeCache } from '../utils/indexedDbCache';
import {
  User,
  Post,
  Story,
  CrossedPathEncounter,
  TimeCapsule,
  UnloadRoom,
  VybeShop,
  Community,
  SpiritualReflection,
  SpiritualIntention,
  Conversation,
  DirectMessage,
  NotificationItem,
  AuthSessionUser,
  MoodType,
  VybeReaction,
  GitHubReleaseInfo,
  LivePulseStatus,
  AudioTrack,
  PlatformConfigState,
  DEFAULT_PLATFORM_CONFIG,
  ReportCategory,
  ReportTargetType,
  DoubleTakePrompt,
  UndoBannerState,
  WebCallState
} from '../types';
import {
  DEFAULT_GITHUB_REPO,
  fetchGitHubUpdates,
  cleanRepoSlug
} from '../services/githubUpdater';
import {
  getStoredWebSession,
  getValidWebAccessToken,
  clearWebSessionStorage,
  signInWithIdentifier,
  signUpWithEmail,
  sendPasswordResetEmail,
  signOutWebSession,
  fetchMyAuthenticatedProfile,
  fetchLiveProfiles,
  fetchProfileByUsernameOrId,
  fetchPostsByAuthor,
  fetchSinglePostById,
  fetchLivePosts,
  fetchLiveStories,
  createLivePost,
  createLiveStory,
  submitLiveComment,
  fetchCommentsForPost,
  togglePostReactionInSupabase,
  toggleSavePostInSupabase,
  toggleFollowInSupabase,
  toggleBlockUserInSupabase,
  submitModerationReportInSupabase,
  searchProfilesInSupabase,
  searchPostsInSupabase,
  updateProfileInSupabase,
  recordProfileViewRpc,
  fetchUserSocialGraph,
  resolveOrCreateWebDirectConversation,
  fetchConversationsForUser,
  fetchMessagesForConversation,
  markConversationReadInSupabase,
  sendLiveDirectMessage,
  uploadMediaBlobToStorage,
  signChatMediaUrlIfNeeded,
  fetchLiveNotifications,
  markNotificationReadInSupabase,
  markAllNotificationsReadInSupabase,
  fetchLiveCommunities,
  toggleJoinCommunityInSupabase,
  fetchLiveUnloadRooms,
  createUnloadRoomInSupabase,
  fetchRoomMessagesInSupabase,
  sendRoomMessageInSupabase,
  fetchLiveCrossedPaths,
  createCrossedPathInSupabase,
  sendCrossedPathRequestInSupabase,
  fetchLiveDoubleTakes,
  createDoubleTakeInSupabase,
  submitDoubleTakeAnswerInSupabase,
  fetchLiveTimeCapsules,
  createTimeCapsuleInSupabase,
  fetchLiveShops,
  fetchLiveSpiritualIntentions,
  addSpiritualIntentionInSupabase,
  toggleSpiritualIntentionInSupabase,
  fetchPlatformConfigPublic,
  fetchUserPrivacyAndSafetyContext,
  hidePostInSupabase,
  unhidePostInSupabase,
  muteUserInSupabase,
  unmuteUserInSupabase,
  toggleRestrictUserInSupabase,
  removeFollowerInSupabase,
  deletePostInSupabase,
  deleteStoryInSupabase,
  toggleStoryReactionInSupabase,
  deleteConversationInSupabase,
  toggleMuteConversationInSupabase,
  checkCalleeBusyRpc,
  createCallSessionInSupabase,
  updateCallSessionStatusInSupabase,
  formatChatClock,
  formatRelativeTime
} from '../services/supabaseService';
import {
  fetchAudioTracksCatalog,
  joinOrRequestCircleRpc,
  createCircleInSupabase,
  openCircleChatRpc,
  recordStoryViewRpc
} from '../services/storiesCirclesService';
import {
  StoryAuthorGroup,
  canViewerSeeStory,
  groupStoriesByAuthor
} from '../utils/storyPrivacyGrouping';
import { validateProfileEditInput } from '../utils/profileValidation';
import { vybeRealtime, RealtimePushPayload, RealtimeDbChangePayload } from '../services/realtimeService';

export type MainTab = 'FEED' | 'REELS' | 'MOOD_ZONES' | 'EXPLORE' | 'INBOX' | 'CROSSED_PATHS' | 'COMMUNITY' | 'PROFILE';
export type VybeAppMode = 'SOCIAL' | 'GROW';
export type GrowTab = 'HOME' | 'CIRCLE' | 'PROJECTS' | 'OPPORTUNITIES' | 'PROFILE';

export type ModalScreen =
  | 'CREATE_POST'
  | 'CREATE_STORY'
  | 'CREATE_CAPSULE'
  | 'CREATE_CROSSED_PATH'
  | 'SETTINGS'
  | 'ADMIN_CONSOLE'
  | 'SHOP_DETAIL'
  | 'STORY_VIEWER'
  | 'CALL_SCREEN'
  | 'NOTIFICATIONS'
  | 'VERIFICATION_CENTER'
  | 'QR_CODE'
  | 'GITHUB_UPDATES'
  | 'MUSIC_TRACK_DETAIL'
  | 'SPIRITUAL_MODE'
  | 'UNLOAD_ROOM';

const SPIRITUAL_REFLECTIONS_CATALOG: SpiritualReflection[] = [
  {
    id: 'sp_01',
    quote:
      'You have a right to perform your prescribed duty, but you are not entitled to the fruits of action. Never consider yourself the cause of results, nor be attached to inaction.',
    traditionOrAuthor: 'Bhagavad Gita 2.47',
    theme: 'Equanimity & Purpose',
    audioCue: 'Serene Temple Bells'
  },
  {
    id: 'sp_02',
    quote:
      'Silence is not the absence of sound, but the presence of an awakening stillness inside your own chest.',
    traditionOrAuthor: 'Rumi',
    theme: 'Inner Peace',
    audioCue: 'Gentle Himalayan Flute'
  },
  {
    id: 'sp_03',
    quote: 'Peace comes from within. Do not seek it without.',
    traditionOrAuthor: 'Gautama Buddha',
    theme: 'Mindfulness',
    audioCue: 'Singing Bowls'
  }
];

interface CallState extends WebCallState {
  isSpeakerOn: boolean;
}

export interface ProfileRouteTarget {
  username?: string;
  userId?: string;
}

export type LookupState = 'IDLE' | 'LOADING' | 'FOUND' | 'NOT_FOUND' | 'PRIVATE' | 'ERROR';

interface VybeContextType {
  // Authentication & Current User
  authUser: AuthSessionUser | null;
  isAuthChecking: boolean;
  currentUser: User | null;
  showAuthModal: boolean;
  authModalPrompt: string | null;
  authModalInitialMode: 'LOGIN' | 'SIGNUP' | 'RESET';
  openAuthModal: (prompt?: string, mode?: 'LOGIN' | 'SIGNUP' | 'RESET') => void;
  closeAuthModal: () => void;
  requireAuth: (prompt?: string) => boolean;
  signIn: (identifier: string, password: string) => Promise<{ ok: boolean; error?: string }>;
  signUp: (params: {
    email: string;
    password: string;
    username: string;
    displayName: string;
  }) => Promise<{ ok: boolean; needsEmailConfirmation?: boolean; error?: string }>;
  requestPasswordReset: (email: string) => Promise<{ ok: boolean; error?: string }>;
  signOut: () => Promise<void>;
  updateMyProfile: (patch: {
    display_name?: string;
    bio?: string;
    is_private_account?: boolean;
    location?: string;
    website?: string;
    interest_tags?: string[];
    avatar_url?: string;
    cover_url?: string;
    pinned_post_ids?: string[];
  }) => Promise<{ ok: boolean; error?: string }>;
  togglePinPost: (postId: string) => Promise<{ ok: boolean; error?: string }>;

  // Users & Public Profile Routing
  allUsers: User[];
  viewedProfileUser: User | null;
  viewedProfilePosts: Post[];
  profileRouteTarget: ProfileRouteTarget | null;
  profileLookupState: LookupState;
  profileLookupError: string | null;
  openUserProfile: (user: User) => void;
  navigateToPublicProfile: (target: ProfileRouteTarget) => void;
  closeUserProfile: () => void;
  setCurrentUserMood: (mood: MoodType) => void;
  setCurrentUserPulse: (pulse: LivePulseStatus) => void;

  // Download route
  isDownloadPage: boolean;
  closeDownloadPage: () => void;

  // Navigation & Experience Mode
  appMode: VybeAppMode;
  setAppMode: (mode: VybeAppMode) => void;
  growTab: GrowTab;
  setGrowTab: (tab: GrowTab) => void;
  selectedTab: MainTab;
  setSelectedTab: (tab: MainTab) => void;
  activeReelPostId: string | null;
  openReels: (startPostId?: string) => void;
  clapOverlayEvent: { id: number; postId?: string } | null;
  triggerClapEffect: (postId?: string) => void;
  dismissClapEffect: () => void;
  activeModal: ModalScreen | null;
  openModal: (modal: ModalScreen, data?: any) => void;
  closeModal: () => void;
  selectedMoodFilter: MoodType | 'ALL';
  setSelectedMoodFilter: (mood: MoodType | 'ALL') => void;

  // Social Discovery, Explore Search & Moderation
  followingIds: string[];
  requestedFollowIds: string[];
  blockedIds: string[];
  hiddenPostIds: string[];
  mutedUserIds: string[];
  restrictedUserIds: string[];
  vybeMatchIds: string[];
  dismissedSuggestionIds: string[];
  toggleFollowUser: (targetUserId: string) => void;
  toggleBlockUser: (targetUserId: string) => Promise<{ ok: boolean; error?: string }>;
  hidePost: (postId: string) => Promise<void>;
  unhidePost: (postId: string) => Promise<void>;
  muteCreator: (user: User) => Promise<void>;
  unmuteCreator: (userId: string) => Promise<void>;
  toggleRestrictUser: (targetUserId: string) => Promise<{ ok: boolean; error?: string }>;
  removeFollower: (followerUserId: string) => Promise<{ ok: boolean; error?: string }>;
  deletePost: (postId: string) => Promise<{ ok: boolean; error?: string }>;
  deleteStory: (storyId: string) => Promise<{ ok: boolean; error?: string }>;
  undoBanner: UndoBannerState | null;
  dismissUndoBanner: () => void;
  reportModalTarget: { targetType: ReportTargetType; targetId: string; targetLabel?: string } | null;
  openReportModal: (targetType: ReportTargetType, targetId: string, targetLabel?: string) => void;
  closeReportModal: () => void;
  reportContentOrUser: (
    targetType: ReportTargetType,
    targetId: string,
    reason: string,
    category?: ReportCategory,
    details?: string
  ) => Promise<{ ok: boolean; error?: string; duplicate?: boolean }>;
  dismissSuggestedUser: (targetUserId: string) => void;
  restoreDismissedSuggestions: () => void;
  searchHistory: string[];
  addSearchQueryToHistory: (query: string) => void;
  removeSearchQueryFromHistory: (query: string) => void;
  clearSearchHistory: () => void;
  searchExploreRemote: (query: string) => Promise<{ ok: boolean; users: User[]; posts: Post[]; error?: string }>;

  // Posts & Shared Post Deep Links
  posts: Post[];
  allPosts: Post[];
  toggleLikePost: (postId: string) => void;
  ensurePostLoved: (postId: string) => void;
  reactToPost: (postId: string, reaction: VybeReaction) => void;
  toggleCommentLike: (postId: string, commentId: string) => void;
  reactToComment: (postId: string, commentId: string, reaction: VybeReaction) => void;
  toggleSavePost: (postId: string) => void;
  addCommentToPost: (postId: string, text: string) => void;
  loadCommentsForPost: (postId: string) => Promise<void>;
  createPost: (postData: Partial<Post>) => Promise<boolean>;
  sharePostToConversation: (post: Post, convId: string, note?: string) => void;
  incrementPostShareCount: (postId: string) => void;
  sharedPostModalId: string | null;
  resolvedSharedPost: Post | null;
  sharedPostState: LookupState;
  sharedPostError: string | null;
  openSharedPostModal: (postId: string) => void;
  closeSharedPostModal: () => void;
  hasMorePosts: boolean;
  loadMorePosts: () => Promise<void>;
  isLoadingMorePosts: boolean;

  // Theme
  themeMode: 'dark' | 'light';
  setThemeMode: (mode: 'dark' | 'light') => void;
  toggleThemeMode: () => void;

  // Platform Config & Live Audio Catalog
  platformConfig: PlatformConfigState;
  audioTracks: AudioTrack[];

  // Stories
  stories: Story[];
  storyAuthorGroups: StoryAuthorGroup[];
  activeAuthorGroup: StoryAuthorGroup | null;
  activeStoryAuthorId: string | null;
  activeStoryIndex: number;
  openStoryViewer: (authorId: string, index?: number) => void;
  closeStoryViewer: () => void;
  nextStory: () => void;
  prevStory: () => void;
  toggleStoryLike: (storyId: string) => void;
  reactToStory: (storyId: string, reaction: VybeReaction) => void;
  createStory: (storyData: Partial<Story>) => Promise<boolean>;
  patchStoryCounts: (storyId: string, patch: { viewsCount?: number; commentsCount?: number }) => void;

  // Crossed Paths & Double Take
  crossedPaths: CrossedPathEncounter[];
  sendConnectionRequest: (id: string) => Promise<void>;
  createCrossedPath: (encounter: Partial<CrossedPathEncounter>) => Promise<void>;
  doubleTakes: DoubleTakePrompt[];
  createDoubleTakePrompt: (promptText: string, category?: string) => Promise<{ ok: boolean; error?: string }>;
  submitDoubleTakeAnswer: (promptId: string, answerText: string) => Promise<{ ok: boolean; error?: string }>;

  // Time Capsules
  timeCapsules: TimeCapsule[];
  createTimeCapsule: (capsule: Partial<TimeCapsule>) => Promise<void>;

  // Unload Rooms
  unloadRooms: UnloadRoom[];
  selectedUnloadRoom: UnloadRoom | null;
  joinUnloadRoom: (room: UnloadRoom) => void;
  createUnloadRoom: (params: {
    title: string;
    description: string;
    topicTag: string;
    mode: 'VOICE_AND_TEXT' | 'VOICE_ONLY' | 'TEXT_ONLY';
  }) => Promise<{ ok: boolean; error?: string }>;
  sendUnloadMessage: (roomId: string, text: string, isAnonymous: boolean) => void;

  // Spiritual Mode
  intentions: SpiritualIntention[];
  addIntention: (text: string) => void;
  toggleIntention: (id: string) => void;
  reflections: SpiritualReflection[];

  // Communities / Growth Circles 2.0
  communities: Community[];
  selectedCircle: Community | null;
  openCircleWorkspace: (comm: Community | null) => void;
  refreshCommunities: () => Promise<void>;
  createCircle: (params: {
    name: string;
    description: string;
    category: string;
    joinMode: 'PUBLIC' | 'PRIVATE' | 'APPROVAL';
    rules: string[];
    tags: string[];
  }) => Promise<{ ok: boolean; error?: string }>;
  toggleJoinCommunity: (commId: string) => Promise<void>;
  openCircleGroupChat: (commId: string) => Promise<{ ok: boolean; error?: string }>;

  // Shops
  shops: VybeShop[];
  selectedShop: VybeShop | null;
  openShopDetail: (shop: VybeShop) => void;

  // Conversations & Messaging & Realtime
  conversations: Conversation[];
  isLoadingConversations: boolean;
  dmError: string | null;
  dismissDmError: () => void;
  isRealtimeConnected: boolean;
  selectedConversation: Conversation | null;
  selectConversation: (conv: Conversation | null) => void;
  startConversationWithUser: (peerUser: User) => Promise<{ ok: boolean; conversation?: Conversation; error?: string }>;
  sendMessage: (convId: string, text: string, attachmentFile?: Blob) => Promise<void>;
  retryMessage: (convId: string, messageId: string) => Promise<void>;
  deleteConversation: (conversationId: string) => Promise<{ ok: boolean; error?: string }>;
  toggleMuteConversation: (conversationId: string) => Promise<void>;
  refreshConversations: () => Promise<void>;

  // Notifications
  notifications: NotificationItem[];
  markNotificationRead: (id: string) => void;
  markAllNotificationsRead: () => void;

  // Calls
  callState: CallState;
  startCall: (peerUser: User, isVideo: boolean) => Promise<void>;
  acceptCall: () => Promise<void>;
  declineCall: () => Promise<void>;
  endCall: () => Promise<void>;
  toggleCallMute: () => void;
  toggleCallCamera: () => void;

  // Music Player
  currentAudioTrack: string | null;
  isPlayingAudio: boolean;
  togglePlayAudio: (trackTitle: string, previewUrl?: string) => void;

  // GitHub Auto Updater
  githubRepo: string;
  setGithubRepo: (repo: string) => void;
  updateInfo: GitHubReleaseInfo | null;
  isCheckingUpdates: boolean;
  updateError: string | null;
  hasAvailableUpdate: boolean;
  checkForUpdates: (repoToTest?: string, silent?: boolean) => Promise<void>;
  resetGithubRepo: () => void;
  inAppNotificationBanner: string | null;
  setInAppNotificationBanner: (msg: string | null) => void;
  dismissBanner: () => void;

  // Real Database Status & Live Sync
  isInitialLoading: boolean;
  isSyncing: boolean;
  isDbConnected: boolean;
  isOffline: boolean;
  dbError: string | null;
  refreshFromDatabase: (forceRefresh?: boolean) => Promise<void>;
}

const VybeContext = createContext<VybeContextType | undefined>(undefined);

function parseInitialPath(): {
  profileTarget: ProfileRouteTarget | null;
  postId: string | null;
  isDownload: boolean;
} {
  if (typeof window === 'undefined') {
    return { profileTarget: null, postId: null, isDownload: false };
  }
  const path = window.location.pathname || '/';
  const hash = window.location.hash || '';

  if (/^\/download\/?$/i.test(path)) {
    return { profileTarget: null, postId: null, isDownload: true };
  }

  const postMatch = path.match(/^\/(?:post|p)\/([^/?#]+)/i);
  if (postMatch?.[1]) {
    return { profileTarget: null, postId: decodeURIComponent(postMatch[1]), isDownload: false };
  }

  const hashPost = hash.match(/^#post_(.+)$/i);
  if (hashPost?.[1]) {
    return { profileTarget: null, postId: decodeURIComponent(hashPost[1]), isDownload: false };
  }

  const userRoute = path.match(/^\/u\/([^/?#]+)/i);
  if (userRoute?.[1]) {
    return {
      profileTarget: { username: decodeURIComponent(userRoute[1]).replace(/^@/, '') },
      postId: null,
      isDownload: false
    };
  }

  const profileRoute = path.match(/^\/profile\/([^/?#]+)/i);
  if (profileRoute?.[1]) {
    const seg = decodeURIComponent(profileRoute[1]).trim();
    const searchU = new URLSearchParams(window.location.search).get('u') || undefined;
    const isUuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(seg);
    return {
      profileTarget: isUuid ? { userId: seg, username: searchU } : { username: seg.replace(/^@/, '') },
      postId: null,
      isDownload: false
    };
  }

  const hashProfile = hash.match(/^#vybe_(.+)$/i);
  if (hashProfile?.[1]) {
    return {
      profileTarget: { username: decodeURIComponent(hashProfile[1]).replace(/^@/, '') },
      postId: null,
      isDownload: false
    };
  }

  return { profileTarget: null, postId: null, isDownload: false };
}

export const VybeProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const initialRoute = React.useMemo(() => parseInitialPath(), []);

  // Auth State
  const [authUser, setAuthUser] = useState<AuthSessionUser | null>(() => getStoredWebSession());
  const [isAuthChecking, setIsAuthChecking] = useState<boolean>(true);
  const [currentUser, setCurrentUser] = useState<User | null>(null);
  const [showAuthModal, setShowAuthModal] = useState<boolean>(false);
  const [authModalPrompt, setAuthModalPrompt] = useState<string | null>(null);
  const [authModalInitialMode, setAuthModalInitialMode] = useState<'LOGIN' | 'SIGNUP' | 'RESET'>('LOGIN');

  // Users & Public Profiles
  const [allUsers, setAllUsers] = useState<User[]>([]);
  const [viewedProfileUser, setViewedProfileUser] = useState<User | null>(null);
  const [viewedProfilePosts, setViewedProfilePosts] = useState<Post[]>([]);
  const [profileRouteTarget, setProfileRouteTarget] = useState<ProfileRouteTarget | null>(initialRoute.profileTarget);
  const [profileLookupState, setProfileLookupState] = useState<LookupState>(
    initialRoute.profileTarget ? 'LOADING' : 'IDLE'
  );
  const [profileLookupError, setProfileLookupError] = useState<string | null>(null);
  const [previousTabBeforeProfile, setPreviousTabBeforeProfile] = useState<MainTab>('FEED');

  // Download route
  const [isDownloadPage, setIsDownloadPage] = useState<boolean>(initialRoute.isDownload);

  // Database / Network status
  const [isInitialLoading, setIsInitialLoading] = useState<boolean>(true);
  const [isSyncing, setIsSyncing] = useState<boolean>(false);
  const [isDbConnected, setIsDbConnected] = useState<boolean>(false);
  const [isOffline, setIsOffline] = useState<boolean>(
    typeof navigator !== 'undefined' ? !navigator.onLine : false
  );
  const [dbError, setDbError] = useState<string | null>(null);

  // Navigation
  const [appMode, setAppModeState] = useState<VybeAppMode>('SOCIAL');
  const [growTab, setGrowTabState] = useState<GrowTab>('HOME');
  const [selectedTab, setSelectedTabState] = useState<MainTab>(
    initialRoute.profileTarget ? 'PROFILE' : 'FEED'
  );
  const [activeReelPostId, setActiveReelPostId] = useState<string | null>(null);
  const [clapOverlayEvent, setClapOverlayEvent] = useState<{ id: number; postId?: string } | null>(null);
  const lastClapTriggerMsRef = useRef<number>(0);
  const [activeModal, setActiveModal] = useState<ModalScreen | null>(null);
  const [selectedMoodFilter, setSelectedMoodFilter] = useState<MoodType | 'ALL'>('ALL');

  // Social Graph (populated from Supabase for authenticated user)
  const [followingIds, setFollowingIds] = useState<string[]>([]);
  const [requestedFollowIds, setRequestedFollowIds] = useState<string[]>([]);
  const [blockedIds, setBlockedIds] = useState<string[]>([]);
  const [hiddenPostIds, setHiddenPostIds] = useState<string[]>([]);
  const [mutedUserIds, setMutedUserIds] = useState<string[]>([]);
  const [restrictedUserIds, setRestrictedUserIds] = useState<string[]>([]);
  const [vybeMatchIds, setVybeMatchIds] = useState<string[]>([]);
  const [undoBanner, setUndoBanner] = useState<UndoBannerState | null>(null);
  const undoTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const [reportModalTarget, setReportModalTarget] = useState<{
    targetType: ReportTargetType;
    targetId: string;
    targetLabel?: string;
  } | null>(null);

  const dismissedStorageKey = authUser?.id ? `vybe_dismissed_suggestions_v1_${authUser.id}` : null;
  const [dismissedSuggestionIds, setDismissedSuggestionIds] = useState<string[]>([]);

  useEffect(() => {
    if (!dismissedStorageKey) {
      setDismissedSuggestionIds([]);
      return;
    }
    try {
      const saved = localStorage.getItem(dismissedStorageKey);
      const parsed = saved ? JSON.parse(saved) : [];
      setDismissedSuggestionIds(Array.isArray(parsed) ? parsed : []);
    } catch {
      setDismissedSuggestionIds([]);
    }
  }, [dismissedStorageKey]);

  const searchHistoryStorageKey = `vybe_search_history_v1_${authUser?.id || 'guest'}`;
  const [searchHistory, setSearchHistory] = useState<string[]>([]);

  useEffect(() => {
    try {
      const saved = localStorage.getItem(searchHistoryStorageKey);
      const parsed = saved ? JSON.parse(saved) : [];
      setSearchHistory(Array.isArray(parsed) ? parsed.slice(0, 10) : []);
    } catch {
      setSearchHistory([]);
    }
  }, [searchHistoryStorageKey]);

  // Posts & Shared Post Modal
  const [posts, setPosts] = useState<Post[]>([]);
  const [hasMorePosts, setHasMorePosts] = useState<boolean>(true);
  const [isLoadingMorePosts, setIsLoadingMorePosts] = useState<boolean>(false);
  const lastSyncTimeRef = useRef<number>(Date.now());

  const [sharedPostModalId, setSharedPostModalId] = useState<string | null>(initialRoute.postId);
  const [resolvedSharedPost, setResolvedSharedPost] = useState<Post | null>(null);
  const [sharedPostState, setSharedPostState] = useState<LookupState>(
    initialRoute.postId ? 'LOADING' : 'IDLE'
  );
  const [sharedPostError, setSharedPostError] = useState<string | null>(null);

  // Stories & Platform Config & Live Audio Catalog
  const [platformConfig, setPlatformConfig] = useState<PlatformConfigState>(DEFAULT_PLATFORM_CONFIG);
  const [audioTracks, setAudioTracks] = useState<AudioTrack[]>([]);
  const [stories, setStories] = useState<Story[]>([]);
  const [activeStoryAuthorId, setActiveStoryAuthorId] = useState<string | null>(null);
  const [activeStoryIndex, setActiveStoryIndex] = useState<number>(0);

  // Live Domain Features (zero mock arrays)
  const [crossedPaths, setCrossedPaths] = useState<CrossedPathEncounter[]>([]);
  const [doubleTakes, setDoubleTakes] = useState<DoubleTakePrompt[]>([]);
  const [timeCapsules, setTimeCapsules] = useState<TimeCapsule[]>([]);
  const [unloadRooms, setUnloadRooms] = useState<UnloadRoom[]>([]);
  const [selectedUnloadRoom, setSelectedUnloadRoom] = useState<UnloadRoom | null>(null);
  const [intentions, setIntentions] = useState<SpiritualIntention[]>([]);
  const reflections = SPIRITUAL_REFLECTIONS_CATALOG;
  const [communities, setCommunities] = useState<Community[]>([]);
  const [selectedCircle, setSelectedCircle] = useState<Community | null>(null);
  const [shops, setShops] = useState<VybeShop[]>([]);
  const [selectedShop, setSelectedShop] = useState<VybeShop | null>(null);

  // Messaging & Notifications & Realtime
  const [conversations, setConversations] = useState<Conversation[]>([]);
  const [isLoadingConversations, setIsLoadingConversations] = useState<boolean>(false);
  const [dmError, setDmError] = useState<string | null>(null);
  const [isRealtimeConnected, setIsRealtimeConnected] = useState<boolean>(false);
  const [selectedConversationId, setSelectedConversationId] = useState<string | null>(null);
  const [selectedConversationPeerId, setSelectedConversationPeerId] = useState<string | null>(null);
  const [notifications, setNotifications] = useState<NotificationItem[]>([]);

  // Mutable refs for real-time callbacks and failed DM attachment retries
  const conversationsRef = useRef<Conversation[]>(conversations);
  const selectedTabRef = useRef<MainTab>(selectedTab);
  const selectedConversationIdRef = useRef<string | null>(selectedConversationId);
  const pendingAttachmentsRef = useRef<Map<string, Blob>>(new Map());

  useEffect(() => {
    conversationsRef.current = conversations;
  }, [conversations]);

  useEffect(() => {
    selectedTabRef.current = selectedTab;
  }, [selectedTab]);

  useEffect(() => {
    selectedConversationIdRef.current = selectedConversationId;
  }, [selectedConversationId]);

  // Theme Mode
  const [themeMode, setThemeModeState] = useState<'dark' | 'light'>(() => {
    const saved = localStorage.getItem('vybe_theme_mode');
    return saved === 'light' ? 'light' : 'dark';
  });

  const effectiveThemeMode: 'dark' | 'light' =
    appMode === 'GROW'
      ? localStorage.getItem('vybe_grow_theme_override') === 'dark'
        ? 'dark'
        : 'light'
      : themeMode;

  useEffect(() => {
    document.documentElement.dataset.mode = appMode === 'GROW' ? 'grow' : 'social';
    document.documentElement.dataset.theme = effectiveThemeMode;
    document.documentElement.classList.toggle('dark', effectiveThemeMode === 'dark');
  }, [appMode, effectiveThemeMode]);

  useEffect(() => {
    localStorage.setItem('vybe_theme_mode', themeMode);
  }, [themeMode]);

  const setAppMode = (mode: VybeAppMode) => setAppModeState(mode);
  const setGrowTab = (tab: GrowTab) => {
    setAppModeState('GROW');
    if (tab === 'PROFILE') {
      setViewedProfileUser(null);
      setProfileRouteTarget(null);
    }
    setGrowTabState(tab);
  };
  const setThemeMode = (mode: 'dark' | 'light') => {
    if (appMode === 'GROW') localStorage.setItem('vybe_grow_theme_override', mode);
    setThemeModeState(mode);
  };
  const toggleThemeMode = () => setThemeMode(effectiveThemeMode === 'dark' ? 'light' : 'dark');

  // Calls & Audio
  const [callState, setCallState] = useState<CallState>({
    isActive: false,
    isIncoming: false,
    peerUser: null,
    isVideo: false,
    isMuted: false,
    isSpeakerOn: true,
    isCameraOff: false,
    durationSeconds: 0,
    status: 'ENDED'
  });
  const callStateRef = useRef<CallState>(callState);
  useEffect(() => {
    callStateRef.current = callState;
  }, [callState]);
  const callRingTimeoutRef = useRef<ReturnType<typeof setTimeout> | null>(null);
  const [currentAudioTrack, setCurrentAudioTrack] = useState<string | null>(null);
  const [isPlayingAudio, setIsPlayingAudio] = useState(false);
  const [audioElement, setAudioElement] = useState<HTMLAudioElement | null>(null);

  // GitHub Updater
  const [githubRepo, setGithubRepoState] = useState<string>(() => localStorage.getItem('vybe_github_repo') || DEFAULT_GITHUB_REPO);
  const [updateInfo, setUpdateInfo] = useState<GitHubReleaseInfo | null>(null);
  const [isCheckingUpdates, setIsCheckingUpdates] = useState<boolean>(false);
  const [updateError, setUpdateError] = useState<string | null>(null);
  const [hasAvailableUpdate, setHasAvailableUpdate] = useState<boolean>(false);
  const [inAppNotificationBanner, setInAppNotificationBanner] = useState<string | null>(null);

  const dismissBanner = () => setInAppNotificationBanner(null);
  const dismissDmError = () => setDmError(null);
  const dismissUndoBanner = () => {
    if (undoTimerRef.current) {
      clearTimeout(undoTimerRef.current);
      undoTimerRef.current = null;
    }
    setUndoBanner(null);
  };
  const showUndoToast = (banner: Omit<UndoBannerState, 'id'>) => {
    if (undoTimerRef.current) clearTimeout(undoTimerRef.current);
    setUndoBanner({ id: `undo_${Date.now()}`, ...banner });
    undoTimerRef.current = setTimeout(() => {
      setUndoBanner(null);
      undoTimerRef.current = null;
    }, 6000);
  };

  const openReportModal = (targetType: ReportTargetType, targetId: string, targetLabel?: string) => {
    if (!requireAuth('Sign in to submit moderation reports.')) return;
    setReportModalTarget({ targetType, targetId, targetLabel });
  };
  const closeReportModal = () => setReportModalTarget(null);

  // Auth helpers
  const openAuthModal = (prompt?: string, mode: 'LOGIN' | 'SIGNUP' | 'RESET' = 'LOGIN') => {
    setAuthModalPrompt(prompt || null);
    setAuthModalInitialMode(mode);
    setShowAuthModal(true);
  };

  const closeAuthModal = () => {
    setShowAuthModal(false);
    setAuthModalPrompt(null);
  };

  const requireAuth = (prompt?: string): boolean => {
    if (currentUser && authUser) return true;
    openAuthModal(prompt || 'Sign in with your VYBE account to continue.', 'LOGIN');
    return false;
  };

  // Hydration helper for authenticated user
  const hydrateAuthenticatedUserData = async (session: AuthSessionUser) => {
    vybeCache.setUserId(session.id);

    const [ownProfile, graph, safetyCtx, convRes, notifs, capsules, userIntentions, livePaths, liveTakes] = await Promise.all([
      fetchMyAuthenticatedProfile(session.id, session.accessToken),
      fetchUserSocialGraph(session.id),
      fetchUserPrivacyAndSafetyContext(session.id),
      fetchConversationsForUser(session.id),
      fetchLiveNotifications(session.id),
      fetchLiveTimeCapsules(session.id),
      fetchLiveSpiritualIntentions(session.id),
      fetchLiveCrossedPaths(session.id),
      fetchLiveDoubleTakes(session.id)
    ]);

    if (ownProfile) {
      setCurrentUser(ownProfile);
      setAllUsers(prev => {
        const exists = prev.some(u => u.id === ownProfile.id);
        return exists ? prev.map(u => (u.id === ownProfile.id ? ownProfile : u)) : [ownProfile, ...prev];
      });
    }

    setFollowingIds(graph.followingIds);
    setRequestedFollowIds(graph.requestedFollowIds);
    setBlockedIds(graph.blockedIds || []);
    setHiddenPostIds(safetyCtx.hiddenPostIds);
    setMutedUserIds(safetyCtx.mutedUserIds);
    setRestrictedUserIds(safetyCtx.restrictedUserIds);
    setVybeMatchIds(safetyCtx.vybeMatchIds);
    setConversations(convRes.conversations);
    if (convRes.error) setDmError(convRes.error);
    setNotifications(notifs);
    setTimeCapsules(capsules);
    setIntentions(userIntentions);
    setCrossedPaths(livePaths);
    setDoubleTakes(liveTakes);

    setPosts(prev =>
      prev.map(p => ({
        ...p,
        isLiked: Boolean(graph.reactionsByPostId[p.id]),
        userReaction: graph.reactionsByPostId[p.id],
        isSaved: graph.savedPostIds.includes(p.id)
      }))
    );

    const viewedSet = new Set(safetyCtx.viewedStoryIds);
    setStories(prev =>
      prev.map(s => {
        const myRx = safetyCtx.storyReactionsByStoryId[s.id];
        return {
          ...s,
          isViewed: s.isViewed || viewedSet.has(s.id),
          myReaction: myRx || s.myReaction,
          isLikedByMe: Boolean(myRx || s.isLikedByMe)
        };
      })
    );
  };

  const signIn = async (identifier: string, password: string): Promise<{ ok: boolean; error?: string }> => {
    const res = await signInWithIdentifier(identifier, password);
    if (!res.success || !res.session) {
      return { ok: false, error: res.error || 'Sign in failed.' };
    }
    setAuthUser(res.session);
    if (res.profile) {
      setCurrentUser(res.profile);
    }
    closeAuthModal();
    await hydrateAuthenticatedUserData(res.session);
    setInAppNotificationBanner(`Signed in as @${res.profile?.username || res.session.email}`);
    return { ok: true };
  };

  const signUp = async (params: {
    email: string;
    password: string;
    username: string;
    displayName: string;
  }): Promise<{ ok: boolean; needsEmailConfirmation?: boolean; error?: string }> => {
    const res = await signUpWithEmail(params);
    if (!res.success) {
      return { ok: false, error: res.error };
    }
    if (res.needsEmailConfirmation) {
      return { ok: true, needsEmailConfirmation: true };
    }
    if (res.session) {
      setAuthUser(res.session);
      if (res.profile) setCurrentUser(res.profile);
      closeAuthModal();
      await hydrateAuthenticatedUserData(res.session);
      setInAppNotificationBanner('Welcome to VYBE! Your account is ready.');
    }
    return { ok: true };
  };

  const requestPasswordReset = async (email: string) => {
    const res = await sendPasswordResetEmail(email);
    return { ok: res.success, error: res.error };
  };

  const signOut = async () => {
    vybeRealtime.disconnect(true);
    await signOutWebSession();
    setAuthUser(null);
    setCurrentUser(null);
    setFollowingIds([]);
    setRequestedFollowIds([]);
    setBlockedIds([]);
    setHiddenPostIds([]);
    setMutedUserIds([]);
    setRestrictedUserIds([]);
    setVybeMatchIds([]);
    setDismissedSuggestionIds([]);
    setSearchHistory([]);
    setConversations([]);
    setSelectedConversationId(null);
    setSelectedConversationPeerId(null);
    setNotifications([]);
    setTimeCapsules([]);
    setIntentions([]);
    setDmError(null);
    setActiveModal(null);
    setIsRealtimeConnected(false);
    setPosts(prev => prev.map(p => ({ ...p, isLiked: false, isSaved: false, userReaction: undefined, viewsCount: 0 })));
    setInAppNotificationBanner('Signed out cleanly.');
  };

  const updateMyProfile = async (patch: {
    display_name?: string;
    bio?: string;
    location?: string;
    website?: string;
    interest_tags?: string[];
    is_private_account?: boolean;
    avatar_url?: string;
    cover_url?: string;
    pinned_post_ids?: string[];
  }): Promise<{ ok: boolean; error?: string }> => {
    if (!currentUser) return { ok: false, error: 'Sign in required.' };

    const normalizedPatch: Record<string, any> = { ...patch };
    const touchesTextFields =
      'display_name' in patch ||
      'bio' in patch ||
      'location' in patch ||
      'website' in patch ||
      'interest_tags' in patch;

    if (touchesTextFields) {
      const check = validateProfileEditInput({
        displayName: patch.display_name ?? currentUser.displayName,
        bio: patch.bio ?? currentUser.bio,
        location: patch.location ?? currentUser.location ?? '',
        website: patch.website ?? currentUser.website ?? '',
        interests: patch.interest_tags ?? currentUser.interestTags ?? []
      });
      if (!check.valid) {
        return { ok: false, error: check.error || 'Invalid profile fields.' };
      }
      if ('display_name' in patch) normalizedPatch.display_name = check.displayName;
      if ('bio' in patch) normalizedPatch.bio = check.bio;
      if ('location' in patch) normalizedPatch.location = check.location;
      if ('website' in patch) normalizedPatch.website = check.website;
      if ('interest_tags' in patch) normalizedPatch.interest_tags = check.interests;
    }

    const res = await updateProfileInSupabase(currentUser.id, normalizedPatch);
    if (res.ok && res.user) {
      setCurrentUser(res.user);
      setAllUsers(prev => prev.map(u => (u.id === res.user!.id ? res.user! : u)));
      setViewedProfileUser(prev => (prev && prev.id === res.user!.id ? res.user! : prev));
      setInAppNotificationBanner('Profile updated.');
    }
    return { ok: res.ok, error: res.error };
  };

  const togglePinPost = async (postId: string): Promise<{ ok: boolean; error?: string }> => {
    if (!requireAuth('Sign in to pin highlights on your profile.')) {
      return { ok: false, error: 'Sign in required.' };
    }
    if (!currentUser) return { ok: false, error: 'Sign in required.' };

    const currentPins = currentUser.pinnedPostIds || [];
    const alreadyPinned = currentPins.includes(postId);
    if (!alreadyPinned && currentPins.length >= 3) {
      const msg = 'You can pin up to 3 highlight posts on your profile.';
      setInAppNotificationBanner(msg);
      return { ok: false, error: msg };
    }
    const nextPinned = alreadyPinned
      ? currentPins.filter(id => id !== postId)
      : [...currentPins, postId];

    const res = await updateProfileInSupabase(currentUser.id, { pinned_post_ids: nextPinned });
    if (!res.ok) {
      setInAppNotificationBanner(res.error || 'Could not update pinned highlights.');
      return { ok: false, error: res.error };
    }
    const nextUser = res.user ? { ...res.user, pinnedPostIds: nextPinned } : { ...currentUser, pinnedPostIds: nextPinned };
    setCurrentUser(nextUser);
    setAllUsers(prev => prev.map(u => (u.id === nextUser.id ? nextUser : u)));
    setViewedProfileUser(prev => (prev && prev.id === nextUser.id ? nextUser : prev));
    setInAppNotificationBanner(alreadyPinned ? 'Removed from Highlights.' : 'Pinned to Profile Highlights.');
    return { ok: true };
  };

  // Initial Auth Session Restore + Database Sync
  const syncDatabase = async (forceRefresh: boolean = false) => {
    lastSyncTimeRef.current = Date.now();
    if (forceRefresh) setIsSyncing(true);
    setDbError(null);

    try {
      let activeSession = getStoredWebSession();
      if (activeSession) {
        const validToken = await getValidWebAccessToken();
        if (validToken) {
          activeSession = getStoredWebSession();
        } else {
          clearWebSessionStorage();
          activeSession = null;
        }
      }
      setAuthUser(activeSession);
      setIsAuthChecking(false);

      const [liveProfiles, livePosts, liveStories, liveComms, liveRooms, livePaths, liveTakes, liveShops, liveTracks, liveCfg] = await Promise.all([
        fetchLiveProfiles({ forceRefresh, throwOnError: true }),
        fetchLivePosts(undefined, { limit: 20, forceRefresh, throwOnError: true }),
        fetchLiveStories(undefined, { forceRefresh, throwOnError: true }),
        fetchLiveCommunities(activeSession?.id),
        fetchLiveUnloadRooms(),
        fetchLiveCrossedPaths(activeSession?.id),
        fetchLiveDoubleTakes(activeSession?.id),
        fetchLiveShops(),
        fetchAudioTracksCatalog(),
        fetchPlatformConfigPublic()
      ]);

      setAllUsers(liveProfiles);
      setPosts(
        livePosts.map(p => ({
          ...p,
          viewsCount:
            activeSession?.id && p.author.id.toLowerCase() === activeSession.id.toLowerCase()
              ? p.viewsCount
              : 0
        }))
      );
      setHasMorePosts(livePosts.length >= 20);
      setStories(liveStories);
      setCommunities(liveComms);
      setUnloadRooms(liveRooms);
      setCrossedPaths(livePaths);
      setDoubleTakes(liveTakes);
      setShops(liveShops);
      setAudioTracks(liveTracks);
      setPlatformConfig(liveCfg);
      setIsDbConnected(true);

      if (activeSession) {
        await hydrateAuthenticatedUserData(activeSession);
      } else {
        setCurrentUser(null);
      }
    } catch (err: any) {
      setIsDbConnected(false);
      setDbError(err?.message || 'Unable to sync with VYBE backend right now.');
    } finally {
      setIsAuthChecking(false);
      setIsInitialLoading(false);
      setIsSyncing(false);
    }
  };

  useEffect(() => {
    syncDatabase(false);

    const handleVisibilityChange = () => {
      if (document.visibilityState === 'visible') {
        if (Date.now() - lastSyncTimeRef.current > 90_000) {
          syncDatabase(true);
        }
      }
    };
    const handleOnline = () => {
      setIsOffline(false);
      syncDatabase(true);
    };
    const handleOffline = () => setIsOffline(true);

    document.addEventListener('visibilitychange', handleVisibilityChange);
    window.addEventListener('online', handleOnline);
    window.addEventListener('offline', handleOffline);

    return () => {
      document.removeEventListener('visibilitychange', handleVisibilityChange);
      window.removeEventListener('online', handleOnline);
      window.removeEventListener('offline', handleOffline);
    };
  }, []);

  // Browser URL / History Sync for /u/{username}, /profile/{id}, /post/{id}, /download
  useEffect(() => {
    const handlePopOrHash = () => {
      const parsed = parseInitialPath();
      setIsDownloadPage(parsed.isDownload);
      if (parsed.postId) {
        setSharedPostModalId(parsed.postId);
      } else {
        setSharedPostModalId(null);
      }
      if (parsed.profileTarget) {
        setProfileRouteTarget(parsed.profileTarget);
        setSelectedTabState('PROFILE');
      } else {
        setProfileRouteTarget(null);
      }
    };
    window.addEventListener('popstate', handlePopOrHash);
    window.addEventListener('hashchange', handlePopOrHash);
    return () => {
      window.removeEventListener('popstate', handlePopOrHash);
      window.removeEventListener('hashchange', handlePopOrHash);
    };
  }, []);

  // Resolve Direct Public Profile Route (/u/{username} or /profile/{id}) from Supabase
  useEffect(() => {
    if (!profileRouteTarget) {
      setProfileLookupState('IDLE');
      setProfileLookupError(null);
      return;
    }

    let cancelled = false;
    setProfileLookupState('LOADING');
    setProfileLookupError(null);
    setViewedProfileUser(null);
    setViewedProfilePosts([]);

    fetchProfileByUsernameOrId({
      username: profileRouteTarget.username,
      userId: profileRouteTarget.userId
    }).then(async (res) => {
      if (cancelled) return;
      if (res.status === 'FOUND' && res.user) {
        setViewedProfileUser(res.user);
        setAllUsers(prev => (prev.some(u => u.id === res.user!.id) ? prev : [res.user!, ...prev]));
        const canViewPosts =
          !res.user.isPrivate ||
          (currentUser && res.user.id.toLowerCase() === currentUser.id.toLowerCase()) ||
          followingIds.includes(res.user.id);

        if (canViewPosts) {
          const userPosts = await fetchPostsByAuthor(res.user.id, 30);
          if (!cancelled) setViewedProfilePosts(userPosts);
          setProfileLookupState('FOUND');
        } else {
          setViewedProfilePosts([]);
          setProfileLookupState('FOUND');
        }
        if (currentUser && res.user.id.toLowerCase() !== currentUser.id.toLowerCase()) {
          const ledgerKey = `vybe_profile_view_ledger_v1_${currentUser.id}`;
          let ledger: Record<string, number> = {};
          try {
            const raw = localStorage.getItem(ledgerKey);
            if (raw) ledger = JSON.parse(raw) || {};
          } catch {}
          const lastRecordedMs = Number(ledger[res.user.id] || 0);
          const nowMs = Date.now();
          if (nowMs - lastRecordedMs >= 24 * 60 * 60 * 1000) {
            recordProfileViewRpc(res.user.id).then((viewRes) => {
              if (viewRes.recorded || viewRes.reason === 'deduped_24h') {
                try {
                  ledger[res.user!.id] = Date.now();
                  localStorage.setItem(ledgerKey, JSON.stringify(ledger));
                } catch {}
              }
              if (!cancelled && typeof viewRes.profileViewsCount === 'number') {
                const updatedCount = viewRes.profileViewsCount;
                setViewedProfileUser(prev => (prev && prev.id === res.user!.id ? { ...prev, profileViewsCount: updatedCount } : prev));
                setAllUsers(prev => prev.map(u => (u.id === res.user!.id ? { ...u, profileViewsCount: updatedCount } : u)));
              }
            });
          }
        }
      } else if (res.status === 'NOT_FOUND') {
        setProfileLookupState('NOT_FOUND');
        setProfileLookupError('This VYBE profile is unavailable or no longer exists.');
      } else {
        setProfileLookupState('ERROR');
        setProfileLookupError(res.error || 'Could not load profile.');
      }
    });

    return () => {
      cancelled = true;
    };
  }, [profileRouteTarget, currentUser?.id, followingIds.length]);

  // Resolve Shared Post Modal directly from Supabase (/post/{id} or /p/{id})
  useEffect(() => {
    if (!sharedPostModalId) {
      setResolvedSharedPost(null);
      setSharedPostState('IDLE');
      setSharedPostError(null);
      return;
    }

    let cancelled = false;
    const cachedInState = posts.find(p => p.id === sharedPostModalId) || null;
    if (cachedInState) {
      const blockedByPrivacy = Boolean(
        cachedInState.author.isPrivate &&
          cachedInState.author.id !== currentUser?.id &&
          !followingIds.includes(cachedInState.author.id)
      );
      setResolvedSharedPost(cachedInState);
      setSharedPostState(blockedByPrivacy ? 'PRIVATE' : 'FOUND');
      setSharedPostError(blockedByPrivacy ? 'This post belongs to a private account.' : null);
      return;
    }

    setSharedPostState('LOADING');
    setSharedPostError(null);
    setResolvedSharedPost(null);

    fetchSinglePostById(sharedPostModalId).then(res => {
      if (cancelled) return;
      if (res.status === 'FOUND' && res.post) {
        const blockedByPrivacy = Boolean(
          res.post.author.isPrivate &&
            res.post.author.id !== currentUser?.id &&
            !followingIds.includes(res.post.author.id)
        );
        setResolvedSharedPost(res.post);
        setSharedPostState(blockedByPrivacy ? 'PRIVATE' : 'FOUND');
        setSharedPostError(blockedByPrivacy ? 'This post belongs to a private account.' : null);
      } else if (res.status === 'NOT_FOUND') {
        setSharedPostState('NOT_FOUND');
        setSharedPostError('This post may have been deleted or the link is invalid.');
      } else {
        setSharedPostState('ERROR');
        setSharedPostError(res.error || 'Could not load shared post.');
      }
    });

    return () => {
      cancelled = true;
    };
  }, [sharedPostModalId, currentUser?.id, followingIds.length]);

  // Supabase Realtime Connection (Web <-> Android Instant DMs & Notifications)
  useEffect(() => {
    if (!authUser?.id || !authUser?.accessToken) {
      vybeRealtime.disconnect(true);
      setIsRealtimeConnected(false);
      return;
    }

    const handleRealtimePush = async (payload: RealtimePushPayload) => {
      const pushType = String(payload.type || '').toUpperCase();
      if (pushType === 'TYPING') return;

      if (payload.conversation_id) {
        const convMsgs = await fetchMessagesForConversation(payload.conversation_id, authUser.id);
        const existingExists = conversationsRef.current.some(c => c.id === payload.conversation_id);
        if (!existingExists) {
          const fresh = await fetchConversationsForUser(authUser.id);
          setConversations(fresh.conversations);
        } else if (convMsgs.length > 0) {
          setConversations(prev =>
            prev.map(c => {
              if (c.id !== payload.conversation_id) return c;
              const isCurrentlyViewing =
                selectedTabRef.current === 'INBOX' && selectedConversationIdRef.current === c.id;
              const latest = convMsgs[convMsgs.length - 1];
              return {
                ...c,
                messages: convMsgs,
                lastMessage: latest?.text || c.lastMessage,
                lastMessageTimestamp: latest?.createdAtIso
                  ? formatRelativeTime(latest.createdAtIso)
                  : c.lastMessageTimestamp,
                unreadCount: isCurrentlyViewing ? 0 : c.unreadCount + 1
              };
            })
          );
        }
      }

      if (payload.body) {
        const isViewingSameThread =
          selectedTabRef.current === 'INBOX' &&
          payload.conversation_id &&
          selectedConversationIdRef.current === payload.conversation_id;
        if (!isViewingSameThread) {
          setInAppNotificationBanner(
            `${payload.actor_display_name || payload.title || 'New activity'}: ${payload.body}`
          );
        }
      }
    };

    const handleDbMessage = async (change: RealtimeDbChangePayload) => {
      const rec = change.record;
      if (!rec?.id || !rec?.conversation_id) return;
      const cid = String(rec.conversation_id);
      const isMe = String(rec.sender_id || '').toLowerCase() === authUser.id.toLowerCase();
      const signedMediaUrl = rec.media_url ? await signChatMediaUrlIfNeeded(rec.media_url) : undefined;

      const incomingMsg: DirectMessage = {
        id: rec.id,
        senderId: rec.sender_id,
        text: rec.content || '',
        timestamp: formatChatClock(rec.created_at),
        createdAtIso: rec.created_at,
        isMe,
        mediaUrl: signedMediaUrl || undefined,
        mediaType: (String(rec.media_type || 'TEXT').toUpperCase() as any),
        status: 'SENT'
      };

      const knownConv = conversationsRef.current.some(c => c.id === cid);
      const activeConvView =
        selectedTabRef.current === 'INBOX' && selectedConversationIdRef.current === cid;

      setConversations(prev => {
        const idx = prev.findIndex(c => c.id === cid);
        if (idx === -1) return prev;
        const target = prev[idx];
        if (target.messages.some(m => m.id === incomingMsg.id)) {
          return prev;
        }
        const updated: Conversation = {
          ...target,
          lastMessage: incomingMsg.text || (incomingMsg.mediaUrl ? 'Sent an attachment' : target.lastMessage),
          lastMessageTimestamp: 'Just now',
          lastMessageCreatedAtIso: incomingMsg.createdAtIso || new Date().toISOString(),
          unreadCount: isMe || activeConvView ? 0 : target.unreadCount + 1,
          messages: [...target.messages, incomingMsg]
        };
        if (!isMe && activeConvView) {
          markConversationReadInSupabase(authUser.id, [incomingMsg.id]);
        }
        return [updated, ...prev.filter((_, i) => i !== idx)];
      });

      if (!knownConv) {
        const fresh = await fetchConversationsForUser(authUser.id);
        if (fresh.conversations.some(c => c.id === cid)) {
          setConversations(fresh.conversations);
        }
      }
    };

    const handleDbNotification = async (change: RealtimeDbChangePayload) => {
      const rec = change.record;
      if (!rec?.id) return;
      const freshNotifs = await fetchLiveNotifications(authUser.id);
      if (freshNotifs.length > 0) setNotifications(freshNotifs);
    };

    const handleDbCallSession = async (change: RealtimeDbChangePayload) => {
      const rec = change.record;
      if (!rec?.id) return;
      const callerId = String(rec.caller_id || '');
      const calleeId = String(rec.callee_id || '');
      const status = String(rec.status || '').toUpperCase();
      const myId = authUser.id;
      if (callerId !== myId && calleeId !== myId) return;

      const currentCall = callStateRef.current;

      // Incoming RINGING call for me
      if (calleeId === myId && status === 'RINGING') {
        if (currentCall.isActive && currentCall.sessionId && currentCall.sessionId !== rec.id) {
          // Already busy in another call
          updateCallSessionStatusInSupabase({ sessionId: rec.id, status: 'BUSY', endReason: 'Callee busy' });
          return;
        }
        let peer = allUsers.find(u => u.id === callerId) || null;
        if (!peer) {
          const prof = await fetchProfileByUsernameOrId({ userId: callerId });
          if (prof.status === 'FOUND' && prof.user) peer = prof.user;
        }
        if (peer) {
          setCallState({
            isActive: true,
            sessionId: rec.id,
            isIncoming: true,
            peerUser: peer,
            isVideo: String(rec.call_type || '').toUpperCase() === 'VIDEO',
            isMuted: false,
            isSpeakerOn: true,
            isCameraOff: false,
            durationSeconds: 0,
            status: 'RINGING'
          });
        }
        return;
      }

      // Updates to my active call session
      if (currentCall.sessionId === rec.id) {
        if (status === 'ACCEPTED') {
          if (callRingTimeoutRef.current) {
            clearTimeout(callRingTimeoutRef.current);
            callRingTimeoutRef.current = null;
          }
          setCallState(prev => ({ ...prev, isIncoming: false, status: 'CONNECTED' }));
        } else if (status === 'REJECTED' || status === 'DECLINED') {
          if (callRingTimeoutRef.current) {
            clearTimeout(callRingTimeoutRef.current);
            callRingTimeoutRef.current = null;
          }
          setInAppNotificationBanner('Call declined.');
          setCallState(prev => ({
            ...prev,
            isActive: false,
            isIncoming: false,
            status: 'DECLINED',
            sessionId: undefined,
            peerUser: null
          }));
          setActiveModal(prev => (prev === 'CALL_SCREEN' ? null : prev));
        } else if (status === 'BUSY') {
          if (callRingTimeoutRef.current) {
            clearTimeout(callRingTimeoutRef.current);
            callRingTimeoutRef.current = null;
          }
          setInAppNotificationBanner('User is currently on another call.');
          setCallState(prev => ({
            ...prev,
            isActive: false,
            isIncoming: false,
            status: 'BUSY',
            sessionId: undefined,
            peerUser: null
          }));
          setActiveModal(prev => (prev === 'CALL_SCREEN' ? null : prev));
        } else if (status === 'MISSED' || status === 'ENDED') {
          if (callRingTimeoutRef.current) {
            clearTimeout(callRingTimeoutRef.current);
            callRingTimeoutRef.current = null;
          }
          if (status === 'MISSED') {
            setInAppNotificationBanner('No answer.');
          }
          setCallState(prev => ({
            ...prev,
            isActive: false,
            isIncoming: false,
            status: status === 'MISSED' ? 'MISSED' : 'ENDED',
            sessionId: undefined,
            peerUser: null
          }));
          setActiveModal(prev => (prev === 'CALL_SCREEN' ? null : prev));
        }
      }
    };

    const handleDbStoryChange = async () => {
      const freshStories = await fetchLiveStories(undefined, { forceRefresh: true });
      const safetyCtx = await fetchUserPrivacyAndSafetyContext(authUser.id);
      const viewedSet = new Set(safetyCtx.viewedStoryIds);
      setStories(
        freshStories.map(s => ({
          ...s,
          isViewed: s.isViewed || viewedSet.has(s.id),
          myReaction: safetyCtx.storyReactionsByStoryId[s.id] || s.myReaction,
          isLikedByMe: Boolean(safetyCtx.storyReactionsByStoryId[s.id] || s.isLikedByMe)
        }))
      );
    };

    const handleDbRoomChange = async (change: RealtimeDbChangePayload) => {
      if (change.table === 'rooms') {
        const freshRooms = await fetchLiveUnloadRooms();
        setUnloadRooms(freshRooms);
      } else if (change.table === 'room_messages' && change.record?.room_id) {
        const rid = String(change.record.room_id);
        const msgs = await fetchRoomMessagesInSupabase(rid, authUser.id);
        setUnloadRooms(prev => prev.map(r => (r.id === rid ? { ...r, recentMessages: msgs } : r)));
        setSelectedUnloadRoom(prev => (prev && prev.id === rid ? { ...prev, recentMessages: msgs } : prev));
      }
    };

    const handleDbCrossedPathChange = async () => {
      const freshPaths = await fetchLiveCrossedPaths(authUser.id);
      setCrossedPaths(freshPaths);
    };

    const handleDbDoubleTakeChange = async () => {
      const freshTakes = await fetchLiveDoubleTakes(authUser.id);
      setDoubleTakes(freshTakes);
    };

    vybeRealtime.connect(authUser.id, authUser.accessToken, {
      onPushEvent: handleRealtimePush,
      onDbMessage: handleDbMessage,
      onDbNotification: handleDbNotification,
      onDbCallSession: handleDbCallSession,
      onDbStoryChange: handleDbStoryChange,
      onDbRoomChange: handleDbRoomChange,
      onDbCrossedPathChange: handleDbCrossedPathChange,
      onDbDoubleTakeChange: handleDbDoubleTakeChange,
      onConnectionChange: setIsRealtimeConnected
    });

    return () => {
      vybeRealtime.disconnect(false);
    };
  }, [authUser?.id, authUser?.accessToken]);

  // GitHub release check
  const setGithubRepo = (newRepo: string) => {
    const cleaned = cleanRepoSlug(newRepo);
    setGithubRepoState(cleaned);
    localStorage.setItem('vybe_github_repo', cleaned);
  };

  const resetGithubRepo = () => {
    setGithubRepo(DEFAULT_GITHUB_REPO);
    setUpdateError(null);
    setUpdateInfo(null);
  };

  const checkForUpdates = async (repoToTest?: string, silent: boolean = false) => {
    const repo = repoToTest ? cleanRepoSlug(repoToTest) : githubRepo;
    setIsCheckingUpdates(true);
    setUpdateError(null);
    try {
      const info = await fetchGitHubUpdates(repo);
      setUpdateInfo(info);
      setHasAvailableUpdate(Boolean(info.isNewerThanInstalled));
      if (info.isNewerThanInstalled && !silent) {
        setInAppNotificationBanner(`VYBE ${info.tagName} release is available.`);
      }
    } catch (err: any) {
      if (!silent) setUpdateError(err.message || 'Failed to check GitHub releases.');
    } finally {
      setIsCheckingUpdates(false);
    }
  };

  useEffect(() => {
    checkForUpdates(undefined, true);
  }, []);

  // Call timer (only counts once call is connected)
  useEffect(() => {
    let timer: any;
    if (callState.isActive && !callState.isIncoming && callState.status === 'CONNECTED') {
      timer = setInterval(() => {
        setCallState(prev => ({ ...prev, durationSeconds: prev.durationSeconds + 1 }));
      }, 1000);
    }
    return () => clearInterval(timer);
  }, [callState.isActive, callState.isIncoming, callState.status]);

  // Navigation & Profile Actions
  const closeDownloadPage = () => {
    setIsDownloadPage(false);
    if (/^\/download/i.test(window.location.pathname)) {
      window.history.pushState(null, '', '/');
    }
  };

  const setSelectedTab = (tab: MainTab) => {
    if (isDownloadPage) closeDownloadPage();
    if (tab === 'PROFILE') {
      if (!profileRouteTarget) {
        if (!currentUser) {
          openAuthModal('Sign in to view your profile, or open a shared /u/username link.');
          return;
        }
        setViewedProfileUser(null);
        setViewedProfilePosts([]);
      }
    } else {
      setProfileRouteTarget(null);
      setViewedProfileUser(null);
      if (/^\/(?:u|profile)\//i.test(window.location.pathname)) {
        window.history.pushState(null, '', '/');
      }
    }
    setSelectedTabState(tab);
  };

  const openReels = (startPostId?: string) => {
    setAppModeState('SOCIAL');
    setActiveReelPostId(startPostId || null);
    setSelectedTabState('REELS');
  };

  const triggerClapEffect = (postId?: string) => {
    const now = Date.now();
    if (now - lastClapTriggerMsRef.current < 900) return;
    lastClapTriggerMsRef.current = now;
    if (typeof navigator !== 'undefined' && 'vibrate' in navigator) {
      try { navigator.vibrate([14, 22, 18]); } catch {}
    }
    setClapOverlayEvent({ id: now, postId });
  };

  const dismissClapEffect = () => setClapOverlayEvent(null);

  const openUserProfile = (user: User) => {
    if (!user) return;
    if (currentUser && user.id.toLowerCase() === currentUser.id.toLowerCase()) {
      setProfileRouteTarget(null);
      setViewedProfileUser(null);
      setSelectedTabState('PROFILE');
      if (user.username) {
        window.history.pushState(null, '', `/u/${encodeURIComponent(user.username)}`);
      }
      return;
    }
    if (selectedTab !== 'PROFILE') {
      setPreviousTabBeforeProfile(selectedTab);
    }
    setViewedProfileUser(user);
    setProfileRouteTarget(user.username ? { username: user.username, userId: user.id } : { userId: user.id });
    setSelectedTabState('PROFILE');
    if (user.username) {
      window.history.pushState(null, '', `/u/${encodeURIComponent(user.username)}`);
    } else {
      window.history.pushState(null, '', `/profile/${encodeURIComponent(user.id)}`);
    }
  };

  const navigateToPublicProfile = (target: ProfileRouteTarget) => {
    if (selectedTab !== 'PROFILE') {
      setPreviousTabBeforeProfile(selectedTab);
    }
    setProfileRouteTarget(target);
    setSelectedTabState('PROFILE');
    if (target.username) {
      window.history.pushState(null, '', `/u/${encodeURIComponent(target.username)}`);
    } else if (target.userId) {
      window.history.pushState(null, '', `/profile/${encodeURIComponent(target.userId)}`);
    }
  };

  const closeUserProfile = () => {
    setProfileRouteTarget(null);
    setViewedProfileUser(null);
    setViewedProfilePosts([]);
    setProfileLookupState('IDLE');
    setProfileLookupError(null);
    setSelectedTabState(previousTabBeforeProfile || 'FEED');
    if (/^\/(?:u|profile)\//i.test(window.location.pathname)) {
      window.history.pushState(null, '', '/');
    }
  };

  const openModal = (modal: ModalScreen, data?: any) => {
    const authProtected: ModalScreen[] = [
      'CREATE_POST',
      'CREATE_STORY',
      'CREATE_CAPSULE',
      'CREATE_CROSSED_PATH',
      'VERIFICATION_CENTER',
      'QR_CODE'
    ];
    if (authProtected.includes(modal) && !requireAuth('Sign in to your VYBE account to use this feature.')) {
      return;
    }
    if (modal === 'SHOP_DETAIL' && data) setSelectedShop(data);
    if (modal === 'UNLOAD_ROOM' && data) setSelectedUnloadRoom(data);
    setActiveModal(modal);
  };

  const closeModal = () => setActiveModal(null);

  const openSharedPostModal = (postId: string) => {
    setSharedPostModalId(postId);
    window.history.pushState(null, '', `/post/${encodeURIComponent(postId)}`);
  };

  const closeSharedPostModal = () => {
    setSharedPostModalId(null);
    setResolvedSharedPost(null);
    setSharedPostState('IDLE');
    if (/^\/(?:post|p)\//i.test(window.location.pathname)) {
      window.history.replaceState(null, '', '/');
    } else if (window.location.hash.startsWith('#post_')) {
      window.history.replaceState(null, '', window.location.pathname + window.location.search);
    }
  };

  // Social LINKUP / Follow & Dismiss
  const toggleFollowUser = (targetUserId: string) => {
    if (!requireAuth('Sign in to LINK UP with creators and friends on VYBE.')) return;
    if (!currentUser || !targetUserId || targetUserId === currentUser.id) return;

    const targetUser = allUsers.find(u => u.id === targetUserId) || viewedProfileUser;
    const isFollowing = followingIds.includes(targetUserId);
    const isRequested = requestedFollowIds.includes(targetUserId);

    const prevFollowingIds = followingIds;
    const prevRequestedIds = requestedFollowIds;
    const prevFollowersCount = targetUser?.followersCount ?? 0;
    const prevMyFollowingCount = currentUser.followingCount ?? 0;

    const patchTargetUser = (patch: Partial<User>) => {
      setAllUsers(prev => prev.map(u => (u.id === targetUserId ? { ...u, ...patch } : u)));
      setViewedProfileUser(prev => (prev && prev.id === targetUserId ? { ...prev, ...patch } : prev));
    };

    const revertFollow = () => {
      setFollowingIds(prevFollowingIds);
      setRequestedFollowIds(prevRequestedIds);
      patchTargetUser({
        isFollowedByMe: isFollowing,
        isFollowRequestedByMe: isRequested,
        followersCount: prevFollowersCount
      });
      setCurrentUser(prev => (prev ? { ...prev, followingCount: prevMyFollowingCount } : prev));
      setInAppNotificationBanner('Could not update LINKUP status. Check your connection.');
    };

    if (isFollowing || isRequested) {
      const nextFollowersCount = isFollowing ? Math.max(0, prevFollowersCount - 1) : prevFollowersCount;
      setFollowingIds(prev => prev.filter(id => id !== targetUserId));
      setRequestedFollowIds(prev => prev.filter(id => id !== targetUserId));
      patchTargetUser({
        isFollowedByMe: false,
        isFollowRequestedByMe: false,
        followersCount: nextFollowersCount
      });
      if (isFollowing) {
        setCurrentUser(prev => (prev ? { ...prev, followingCount: Math.max(0, prev.followingCount - 1) } : prev));
      }
      toggleFollowInSupabase({ followerId: currentUser.id, followedId: targetUserId, action: 'UNFOLLOW' }).then(ok => {
        if (!ok) revertFollow();
      });
    } else if (targetUser?.isPrivate) {
      setRequestedFollowIds(prev => [...prev, targetUserId]);
      patchTargetUser({ isFollowRequestedByMe: true });
      toggleFollowInSupabase({ followerId: currentUser.id, followedId: targetUserId, action: 'REQUEST' }).then(ok => {
        if (!ok) revertFollow();
      });
    } else {
      setFollowingIds(prev => [...prev, targetUserId]);
      patchTargetUser({ isFollowedByMe: true, followersCount: prevFollowersCount + 1 });
      setCurrentUser(prev => (prev ? { ...prev, followingCount: prev.followingCount + 1 } : prev));
      toggleFollowInSupabase({ followerId: currentUser.id, followedId: targetUserId, action: 'FOLLOW' }).then(ok => {
        if (!ok) revertFollow();
      });
    }
  };

  const dismissSuggestedUser = (targetUserId: string) => {
    if (!targetUserId) return;
    setDismissedSuggestionIds(prev => {
      const next = prev.includes(targetUserId) ? prev : [...prev, targetUserId];
      if (dismissedStorageKey) {
        try {
          localStorage.setItem(dismissedStorageKey, JSON.stringify(next));
        } catch {}
      }
      return next;
    });
  };

  const restoreDismissedSuggestions = () => {
    setDismissedSuggestionIds([]);
    if (dismissedStorageKey) {
      try {
        localStorage.removeItem(dismissedStorageKey);
      } catch {}
    }
  };

  const addSearchQueryToHistory = (query: string) => {
    const clean = query.trim();
    if (clean.length < 2) return;
    setSearchHistory(prev => {
      const next = [clean, ...prev.filter(item => item.toLowerCase() !== clean.toLowerCase())].slice(0, 10);
      try {
        localStorage.setItem(searchHistoryStorageKey, JSON.stringify(next));
      } catch {}
      return next;
    });
  };

  const removeSearchQueryFromHistory = (query: string) => {
    setSearchHistory(prev => {
      const next = prev.filter(item => item !== query);
      try {
        localStorage.setItem(searchHistoryStorageKey, JSON.stringify(next));
      } catch {}
      return next;
    });
  };

  const clearSearchHistory = () => {
    setSearchHistory([]);
    try {
      localStorage.removeItem(searchHistoryStorageKey);
    } catch {}
  };

  const toggleBlockUser = async (targetUserId: string): Promise<{ ok: boolean; error?: string }> => {
    if (!requireAuth('Sign in to manage blocked users.')) {
      return { ok: false, error: 'Sign in required.' };
    }
    if (!currentUser || !targetUserId || targetUserId === currentUser.id) {
      return { ok: false, error: 'Invalid target user.' };
    }
    const alreadyBlocked = blockedIds.includes(targetUserId);
    const shouldBlock = !alreadyBlocked;
    const res = await toggleBlockUserInSupabase({
      blockerId: currentUser.id,
      blockedId: targetUserId,
      shouldBlock
    });
    if (!res.ok) {
      setInAppNotificationBanner(res.error || 'Could not update block status.');
      return res;
    }
    if (shouldBlock) {
      setBlockedIds(prev => (prev.includes(targetUserId) ? prev : [...prev, targetUserId]));
      setFollowingIds(prev => prev.filter(id => id !== targetUserId));
      setRequestedFollowIds(prev => prev.filter(id => id !== targetUserId));
      setInAppNotificationBanner('User blocked. Their content is now hidden.');
    } else {
      setBlockedIds(prev => prev.filter(id => id !== targetUserId));
      setInAppNotificationBanner('User unblocked.');
    }
    return { ok: true };
  };

  const hidePost = async (postId: string): Promise<void> => {
    if (!requireAuth('Sign in to hide posts from your feed.')) return;
    if (!currentUser || !postId) return;
    setHiddenPostIds(prev => (prev.includes(postId) ? prev : [...prev, postId]));
    const ok = await hidePostInSupabase(currentUser.id, postId);
    if (!ok) {
      setHiddenPostIds(prev => prev.filter(id => id !== postId));
      setInAppNotificationBanner('Could not hide post. Please try again.');
      return;
    }
    showUndoToast({
      message: 'Post hidden from your feeds',
      actionLabel: 'Undo',
      onUndo: () => unhidePost(postId)
    });
  };

  const unhidePost = async (postId: string): Promise<void> => {
    if (!currentUser || !postId) return;
    setHiddenPostIds(prev => prev.filter(id => id !== postId));
    dismissUndoBanner();
    const ok = await unhidePostInSupabase(currentUser.id, postId);
    if (!ok) {
      setHiddenPostIds(prev => (prev.includes(postId) ? prev : [...prev, postId]));
      setInAppNotificationBanner('Could not restore post.');
    } else {
      setInAppNotificationBanner('Post restored to your feeds.');
    }
  };

  const muteCreator = async (user: User): Promise<void> => {
    if (!requireAuth('Sign in to mute accounts.')) return;
    if (!currentUser || !user?.id || user.id === currentUser.id) return;
    setMutedUserIds(prev => (prev.includes(user.id) ? prev : [...prev, user.id]));
    const ok = await muteUserInSupabase(currentUser.id, user.id);
    if (!ok) {
      setMutedUserIds(prev => prev.filter(id => id !== user.id));
      setInAppNotificationBanner('Could not mute creator.');
      return;
    }
    showUndoToast({
      message: `Muted @${user.username}`,
      actionLabel: 'Undo',
      onUndo: () => unmuteCreator(user.id)
    });
  };

  const unmuteCreator = async (userId: string): Promise<void> => {
    if (!currentUser || !userId) return;
    setMutedUserIds(prev => prev.filter(id => id !== userId));
    dismissUndoBanner();
    const ok = await unmuteUserInSupabase(currentUser.id, userId);
    if (!ok) {
      setMutedUserIds(prev => (prev.includes(userId) ? prev : [...prev, userId]));
      setInAppNotificationBanner('Could not unmute creator.');
    } else {
      setInAppNotificationBanner('Creator unmuted.');
    }
  };

  const toggleRestrictUser = async (targetUserId: string): Promise<{ ok: boolean; error?: string }> => {
    if (!requireAuth('Sign in to restrict accounts.')) {
      return { ok: false, error: 'Sign in required.' };
    }
    if (!currentUser || !targetUserId || targetUserId === currentUser.id) {
      return { ok: false, error: 'Invalid target user.' };
    }
    const alreadyRestricted = restrictedUserIds.includes(targetUserId);
    const shouldRestrict = !alreadyRestricted;
    const ok = await toggleRestrictUserInSupabase({
      restrictorId: currentUser.id,
      restrictedId: targetUserId,
      shouldRestrict
    });
    if (!ok) {
      setInAppNotificationBanner('Could not update restriction setting.');
      return { ok: false, error: 'Could not update restriction.' };
    }
    if (shouldRestrict) {
      setRestrictedUserIds(prev => (prev.includes(targetUserId) ? prev : [...prev, targetUserId]));
      setInAppNotificationBanner('Account restricted.');
    } else {
      setRestrictedUserIds(prev => prev.filter(id => id !== targetUserId));
      setInAppNotificationBanner('Account unrestricted.');
    }
    return { ok: true };
  };

  const removeFollower = async (followerUserId: string): Promise<{ ok: boolean; error?: string }> => {
    if (!requireAuth('Sign in to manage your followers.')) {
      return { ok: false, error: 'Sign in required.' };
    }
    if (!currentUser || !followerUserId) return { ok: false, error: 'Invalid follower.' };
    const ok = await removeFollowerInSupabase(currentUser.id, followerUserId);
    if (!ok) {
      setInAppNotificationBanner('Could not remove follower.');
      return { ok: false, error: 'Could not remove follower.' };
    }
    setCurrentUser(prev =>
      prev ? { ...prev, followersCount: Math.max(0, prev.followersCount - 1) } : prev
    );
    setAllUsers(prev =>
      prev.map(u => (u.id === followerUserId ? { ...u, followsMe: false } : u))
    );
    setViewedProfileUser(prev =>
      prev && prev.id === followerUserId ? { ...prev, followsMe: false } : prev
    );
    setInAppNotificationBanner('Follower removed.');
    return { ok: true };
  };

  const deletePost = async (postId: string): Promise<{ ok: boolean; error?: string }> => {
    if (!requireAuth('Sign in to delete posts.')) {
      return { ok: false, error: 'Sign in required.' };
    }
    if (!currentUser) return { ok: false, error: 'Sign in required.' };
    const ok = await deletePostInSupabase(postId, currentUser.id);
    if (!ok) {
      setInAppNotificationBanner('Could not delete post.');
      return { ok: false, error: 'Could not delete post.' };
    }
    setPosts(prev => prev.filter(p => p.id !== postId));
    setViewedProfilePosts(prev => prev.filter(p => p.id !== postId));
    if (resolvedSharedPost?.id === postId) {
      closeSharedPostModal();
    }
    setInAppNotificationBanner('Post deleted.');
    return { ok: true };
  };

  const deleteStory = async (storyId: string): Promise<{ ok: boolean; error?: string }> => {
    if (!requireAuth('Sign in to delete your story.')) {
      return { ok: false, error: 'Sign in required.' };
    }
    if (!currentUser) return { ok: false, error: 'Sign in required.' };
    const ok = await deleteStoryInSupabase(storyId, currentUser.id);
    if (!ok) {
      setInAppNotificationBanner('Could not delete story.');
      return { ok: false, error: 'Could not delete story.' };
    }
    setStories(prev => prev.filter(s => s.id !== storyId));
    setInAppNotificationBanner('Story deleted.');
    return { ok: true };
  };

  const reportContentOrUser = async (
    targetType: ReportTargetType,
    targetId: string,
    reason: string,
    category: ReportCategory = 'OTHER',
    details?: string
  ): Promise<{ ok: boolean; error?: string; duplicate?: boolean }> => {
    if (!requireAuth('Sign in to submit moderation reports.')) {
      return { ok: false, error: 'Sign in required.' };
    }
    if (!currentUser) return { ok: false, error: 'Sign in required.' };
    const res = await submitModerationReportInSupabase({
      reporterId: currentUser.id,
      targetType,
      targetId,
      category,
      reason,
      details
    });
    if (res.ok) {
      setInAppNotificationBanner('Report submitted for moderation review.');
    } else if (res.error) {
      setInAppNotificationBanner(res.error);
    }
    return res;
  };

  const searchExploreRemote = async (
    query: string
  ): Promise<{ ok: boolean; users: User[]; posts: Post[]; error?: string }> => {
    const clean = query.trim();
    if (clean.length < 2) {
      return { ok: true, users: [], posts: [] };
    }
    const [pRes, postsRes] = await Promise.all([
      searchProfilesInSupabase(clean, 25),
      searchPostsInSupabase(clean, 30)
    ]);

    const visibleUsers = pRes.users.filter(u => !blockedIds.includes(u.id));
    const visiblePosts = postsRes.posts.filter(p => !blockedIds.includes(p.author.id));

    if (visibleUsers.length > 0) {
      setAllUsers(prev => {
        const byId = new Map(prev.map(u => [u.id, u]));
        for (const u of visibleUsers) {
          byId.set(u.id, u);
        }
        return Array.from(byId.values());
      });
    }
    if (visiblePosts.length > 0) {
      setPosts(prev => {
        const byId = new Map(prev.map(p => [p.id, p]));
        for (const p of visiblePosts) {
          if (!byId.has(p.id)) byId.set(p.id, p);
        }
        return Array.from(byId.values());
      });
    }

    const ok = pRes.ok || postsRes.ok;
    const error = !ok ? (pRes.error || postsRes.error || 'Unable to search VYBE right now.') : undefined;
    return { ok, users: visibleUsers, posts: visiblePosts, error };
  };

  const setCurrentUserMood = (mood: MoodType) => {
    if (!requireAuth('Sign in to update your live mood.')) return;
    setCurrentUser(prev => (prev ? { ...prev, currentMood: mood } : prev));
    if (currentUser) {
      updateProfileInSupabase(currentUser.id, { current_mood: mood });
    }
  };

  const setCurrentUserPulse = (pulse: LivePulseStatus) => {
    if (!requireAuth('Sign in to update your live pulse status.')) return;
    setCurrentUser(prev => (prev ? { ...prev, livePulse: pulse } : prev));
    if (currentUser) {
      updateProfileInSupabase(currentUser.id, { live_pulse: pulse });
    }
  };

  // Posts & Pagination & Reactions
  const loadMorePosts = async () => {
    if (isLoadingMorePosts || !hasMorePosts) return;
    setIsLoadingMorePosts(true);
    try {
      const oldestPost = posts[posts.length - 1];
      const cursorCreatedAt = oldestPost?.createdAtIso;
      const morePosts = await fetchLivePosts(undefined, { limit: 20, cursorCreatedAt });
      if (!morePosts || morePosts.length === 0) {
        setHasMorePosts(false);
      } else {
        if (morePosts.length < 20) setHasMorePosts(false);
        setPosts(prev => {
          const existingIds = new Set(prev.map(p => p.id));
          return [...prev, ...morePosts.filter(p => !existingIds.has(p.id))];
        });
      }
    } finally {
      setIsLoadingMorePosts(false);
    }
  };

  const applyPostTransform = (postId: string, updater: (p: Post) => Post, nextReaction?: VybeReaction | null) => {
    const prevSnapshot =
      posts.find(p => p.id === postId) ||
      viewedProfilePosts.find(p => p.id === postId) ||
      (resolvedSharedPost?.id === postId ? resolvedSharedPost : undefined);

    setPosts(prev =>
      prev.map(p => {
        if (p.id !== postId) return p;
        return updater(p);
      })
    );
    setViewedProfilePosts(prev =>
      prev.map(p => (p.id === postId ? updater(p) : p))
    );
    if (resolvedSharedPost?.id === postId) {
      setResolvedSharedPost(prev => (prev ? updater(prev) : prev));
    }
    if (currentUser && nextReaction !== undefined) {
      togglePostReactionInSupabase({ postId, userId: currentUser.id, reactionType: nextReaction }).then(ok => {
        if (!ok && prevSnapshot) {
          setPosts(prev => prev.map(p => (p.id === postId ? prevSnapshot : p)));
          setViewedProfilePosts(prev => prev.map(p => (p.id === postId ? prevSnapshot : p)));
          if (resolvedSharedPost?.id === postId) {
            setResolvedSharedPost(prevSnapshot);
          }
          setInAppNotificationBanner('Could not save reaction. Please try again.');
        }
      });
    }
  };

  const toggleLikePost = (postId: string) => {
    if (!requireAuth('Sign in to react to posts on VYBE.')) return;
    const target = posts.find(p => p.id === postId);
    const willLike = !target?.isLiked;
    applyPostTransform(
      postId,
      p => {
        const isLiked = !p.isLiked;
        const nextLikes = isLiked ? p.likesCount + 1 : Math.max(0, p.likesCount - 1);
        const nextReactions = { ...p.reactionsCount };
        if (isLiked) {
          nextReactions.VYBE = (nextReactions.VYBE || 0) + 1;
        } else if (p.userReaction) {
          nextReactions[p.userReaction] = Math.max(0, (nextReactions[p.userReaction] || 1) - 1);
        } else {
          nextReactions.VYBE = Math.max(0, (nextReactions.VYBE || 1) - 1);
        }
        return {
          ...p,
          isLiked,
          likesCount: nextLikes,
          reactionsCount: nextReactions,
          userReaction: isLiked ? p.userReaction || 'VYBE' : undefined
        };
      },
      willLike ? target?.userReaction || 'VYBE' : null
    );
  };

  const ensurePostLoved = (postId: string) => {
    if (!requireAuth('Sign in to react to posts on VYBE.')) return;
    applyPostTransform(
      postId,
      p => {
        if (p.isLiked) return p;
        return {
          ...p,
          isLiked: true,
          likesCount: p.likesCount + 1,
          reactionsCount: { ...p.reactionsCount, VYBE: (p.reactionsCount?.VYBE || 0) + 1 },
          userReaction: 'VYBE'
        };
      },
      'VYBE'
    );
  };

  const reactToPost = (postId: string, reaction: VybeReaction) => {
    if (!requireAuth('Sign in to react to posts on VYBE.')) return;
    const target = posts.find(p => p.id === postId) || viewedProfilePosts.find(p => p.id === postId);
    const nextReaction = target?.userReaction === reaction ? null : reaction;
    applyPostTransform(
      postId,
      p => {
        const currentRx = p.userReaction;
        const resolved = currentRx === reaction ? undefined : reaction;
        const newReactionsCount = { ...p.reactionsCount };
        if (currentRx) newReactionsCount[currentRx] = Math.max(0, (newReactionsCount[currentRx] || 1) - 1);
        if (resolved) newReactionsCount[resolved] = (newReactionsCount[resolved] || 0) + 1;
        return {
          ...p,
          userReaction: resolved,
          isLiked: !!resolved,
          reactionsCount: newReactionsCount,
          likesCount: Object.values(newReactionsCount).reduce((a, b) => a + b, 0)
        };
      },
      nextReaction
    );
  };

  const reactToComment = (postId: string, commentId: string, reaction: VybeReaction) => {
    if (!requireAuth('Sign in to react to comments.')) return;
    const mapComments = (p: Post): Post => {
      if (p.id !== postId) return p;
      return {
        ...p,
        comments: (p.comments || []).map(c => {
          if (c.id !== commentId) return c;
          const prevRx = c.userReaction || (c.isLiked ? 'VYBE' : undefined);
          const nextRx = prevRx === reaction ? undefined : reaction;
          const nextCount =
            nextRx && !prevRx
              ? (c.likesCount || 0) + 1
              : !nextRx && prevRx
                ? Math.max(0, (c.likesCount || 0) - 1)
                : c.likesCount || 0;
          return { ...c, isLiked: Boolean(nextRx), userReaction: nextRx, likesCount: nextCount };
        })
      };
    };
    setPosts(prev => prev.map(mapComments));
  };

  const toggleCommentLike = (postId: string, commentId: string) => {
    const targetPost = posts.find(p => p.id === postId);
    const targetComment = targetPost?.comments?.find(c => c.id === commentId);
    const existing = targetComment?.userReaction || (targetComment?.isLiked ? 'VYBE' : undefined);
    reactToComment(postId, commentId, existing || 'VYBE');
  };

  const toggleSavePost = (postId: string) => {
    if (!requireAuth('Sign in to save posts to your collection.')) return;
    if (!currentUser) return;
    const target = posts.find(p => p.id === postId);
    const shouldSave = !target?.isSaved;
    const mapSave = (p: Post): Post => {
      if (p.id !== postId) return p;
      const isSaved = !p.isSaved;
      return {
        ...p,
        isSaved,
        savesCount: isSaved ? p.savesCount + 1 : Math.max(0, p.savesCount - 1)
      };
    };
    setPosts(prev => prev.map(mapSave));
    toggleSavePostInSupabase({ postId, userId: currentUser.id, shouldSave }).then(ok => {
      if (!ok) {
        setPosts(prev => prev.map(mapSave));
        setInAppNotificationBanner('Could not update saved state. Please try again.');
      }
    });
  };

  const loadCommentsForPost = async (postId: string) => {
    const fetched = await fetchCommentsForPost(postId);
    if (!fetched) return;
    const attach = (p: Post): Post => (p.id === postId ? { ...p, comments: fetched } : p);
    setPosts(prev => prev.map(attach));
    if (resolvedSharedPost?.id === postId) {
      setResolvedSharedPost(prev => (prev ? { ...prev, comments: fetched } : prev));
    }
  };

  const addCommentToPost = (postId: string, text: string) => {
    if (!requireAuth('Sign in to comment on posts.')) return;
    if (!currentUser || !text.trim()) return;
    const nowIso = new Date().toISOString();
    const tempId = `c_${Date.now()}`;
    const newComment = {
      id: tempId,
      postId,
      author: currentUser,
      content: text.trim(),
      timestamp: 'Just now',
      createdAtIso: nowIso,
      likesCount: 0,
      isLiked: false
    };
    const appendComment = (p: Post): Post => {
      if (p.id !== postId) return p;
      return {
        ...p,
        commentsCount: p.commentsCount + 1,
        comments: [newComment, ...(p.comments || [])]
      };
    };
    setPosts(prev => prev.map(appendComment));
    submitLiveComment(postId, currentUser.id, text.trim()).then(created => {
      if (created?.id) {
        const swapId = (p: Post): Post =>
          p.id !== postId
            ? p
            : { ...p, comments: p.comments.map(c => (c.id === tempId ? { ...c, id: created.id } : c)) };
        setPosts(prev => prev.map(swapId));
      } else {
        const revertComment = (p: Post): Post =>
          p.id !== postId
            ? p
            : {
                ...p,
                commentsCount: Math.max(0, p.commentsCount - 1),
                comments: (p.comments || []).filter(c => c.id !== tempId)
              };
        setPosts(prev => prev.map(revertComment));
        setInAppNotificationBanner('Comment failed to save. Please try again.');
      }
    });
  };

  const incrementPostShareCount = (postId: string) => {
    setPosts(prev => prev.map(p => (p.id === postId ? { ...p, sharesCount: (p.sharesCount || 0) + 1 } : p)));
  };

  const createPost = async (postData: Partial<Post>): Promise<boolean> => {
    if (!requireAuth('Sign in to publish posts on VYBE.')) return false;
    if (!currentUser) return false;
    const nowIso = new Date().toISOString();
    const tempId = `temp_post_${Date.now()}`;
    const newPost: Post = {
      id: tempId,
      author: currentUser,
      caption: postData.caption || '',
      mediaUrls: postData.mediaUrls || [],
      mediaType: postData.mediaType === 'REEL' ? 'VIDEO' : postData.mediaType || 'TEXT',
      timestamp: 'Just now',
      createdAtIso: nowIso,
      likesCount: 0,
      commentsCount: 0,
      savesCount: 0,
      sharesCount: 0,
      viewsCount: 0,
      isLiked: false,
      isSaved: false,
      isVybesReel: false,
      tags: postData.tags || [],
      moodZone: postData.moodZone || currentUser.currentMood || 'GENERAL',
      comments: [],
      locationName: postData.locationName,
      audioTrackTitle: postData.audioTrackTitle,
      musicAttachment: postData.musicAttachment,
      reactionsCount: { VYBE: 0, LOVE: 0, FIRE: 0, HAHA: 0, WOW: 0, HUNDRED: 0 }
    };
    setPosts(prev => [newPost, ...prev]);

    const created = await createLivePost({
      authorId: currentUser.id,
      caption: newPost.caption,
      mediaUrls: newPost.mediaUrls,
      mediaType: newPost.mediaType,
      isVybesReel: postData.mediaType === 'REEL' || Boolean(postData.isVybesReel),
      moodZone: newPost.moodZone,
      locationName: newPost.locationName,
      audioTrackTitle: newPost.audioTrackTitle
    });

    if (created?.id) {
      setPosts(prev => prev.map(p => (p.id === tempId ? { ...p, id: created.id } : p)));
      closeModal();
      return true;
    }

    setPosts(prev => prev.filter(p => p.id !== tempId));
    setInAppNotificationBanner('Post failed to save to Supabase. Please check your connection and try again.');
    return false;
  };

  // Filtered Posts & Grouped Stories (respects blocks, hides, mutes, restrictions, privacy & expiry)
  const visiblePosts = React.useMemo(
    () =>
      posts.filter(
        p =>
          !hiddenPostIds.includes(p.id) &&
          !mutedUserIds.includes(p.author.id) &&
          !blockedIds.includes(p.author.id) &&
          !restrictedUserIds.includes(p.author.id)
      ),
    [posts, hiddenPostIds, mutedUserIds, blockedIds, restrictedUserIds]
  );

  const visibleViewedProfilePosts = React.useMemo(
    () =>
      viewedProfilePosts.filter(
        p =>
          !hiddenPostIds.includes(p.id) &&
          !mutedUserIds.includes(p.author.id) &&
          !blockedIds.includes(p.author.id) &&
          !restrictedUserIds.includes(p.author.id)
      ),
    [viewedProfilePosts, hiddenPostIds, mutedUserIds, blockedIds, restrictedUserIds]
  );

  const storyPrivacyCtx = React.useMemo(
    () => ({
      viewerId: currentUser?.id,
      followingIds,
      blockedIds,
      restrictedUserIds,
      mutedUserIds,
      vybeMatchIds
    }),
    [currentUser?.id, followingIds, blockedIds, restrictedUserIds, mutedUserIds, vybeMatchIds]
  );

  const visibleStories = React.useMemo(
    () => stories.filter(s => canViewerSeeStory(s, storyPrivacyCtx)),
    [stories, storyPrivacyCtx]
  );

  const storyAuthorGroups = React.useMemo(
    () => groupStoriesByAuthor(stories, storyPrivacyCtx),
    [stories, storyPrivacyCtx]
  );

  const activeAuthorGroup = React.useMemo(() => {
    if (!activeStoryAuthorId) return null;
    const norm = activeStoryAuthorId.toLowerCase();
    return storyAuthorGroups.find(g => g.authorId.toLowerCase() === norm) || null;
  }, [storyAuthorGroups, activeStoryAuthorId]);

  const markStoryViewedAndPersist = (storyId?: string) => {
    if (!storyId) return;
    setStories(prev => prev.map(s => (s.id === storyId ? { ...s, isViewed: true } : s)));
    if (currentUser) {
      recordStoryViewRpc(storyId).then(res => {
        if (typeof res.viewsCount === 'number') {
          setStories(prev => prev.map(s => (s.id === storyId ? { ...s, viewsCount: res.viewsCount } : s)));
        }
      });
    }
  };

  // Stories (author-grouped, chronological segment advancement)
  const openStoryViewer = (authorId: string, index: number = 0) => {
    const norm = (authorId || '').toLowerCase();
    const group = storyAuthorGroups.find(g => g.authorId.toLowerCase() === norm);
    if (!group || group.stories.length === 0) return;
    const firstUnviewed = group.stories.findIndex(s => !s.isViewed);
    const safeIdx =
      index > 0 && index < group.stories.length
        ? index
        : firstUnviewed >= 0
          ? firstUnviewed
          : 0;
    const targetStory = group.stories[safeIdx];
    markStoryViewedAndPersist(targetStory?.id);
    setActiveStoryAuthorId(group.authorId);
    setActiveStoryIndex(safeIdx);
    openModal('STORY_VIEWER');
  };

  const closeStoryViewer = () => {
    setActiveStoryAuthorId(null);
    setActiveStoryIndex(0);
    closeModal();
  };

  const nextStory = () => {
    if (!activeAuthorGroup) {
      closeStoryViewer();
      return;
    }
    if (activeStoryIndex < activeAuthorGroup.stories.length - 1) {
      const nextIdx = activeStoryIndex + 1;
      markStoryViewedAndPersist(activeAuthorGroup.stories[nextIdx]?.id);
      setActiveStoryIndex(nextIdx);
      return;
    }
    const groupIdx = storyAuthorGroups.findIndex(
      g => g.authorId.toLowerCase() === activeAuthorGroup.authorId.toLowerCase()
    );
    if (groupIdx >= 0 && groupIdx < storyAuthorGroups.length - 1) {
      const nextGroup = storyAuthorGroups[groupIdx + 1];
      markStoryViewedAndPersist(nextGroup.stories[0]?.id);
      setActiveStoryAuthorId(nextGroup.authorId);
      setActiveStoryIndex(0);
    } else {
      closeStoryViewer();
    }
  };

  const prevStory = () => {
    if (!activeAuthorGroup) return;
    if (activeStoryIndex > 0) {
      const prevIdx = activeStoryIndex - 1;
      markStoryViewedAndPersist(activeAuthorGroup.stories[prevIdx]?.id);
      setActiveStoryIndex(prevIdx);
      return;
    }
    const groupIdx = storyAuthorGroups.findIndex(
      g => g.authorId.toLowerCase() === activeAuthorGroup.authorId.toLowerCase()
    );
    if (groupIdx > 0) {
      const prevGroup = storyAuthorGroups[groupIdx - 1];
      const lastIdx = Math.max(0, prevGroup.stories.length - 1);
      markStoryViewedAndPersist(prevGroup.stories[lastIdx]?.id);
      setActiveStoryAuthorId(prevGroup.authorId);
      setActiveStoryIndex(lastIdx);
    }
  };

  const reactToStory = (storyId: string, reaction: VybeReaction) => {
    if (!requireAuth('Sign in to react to stories.')) return;
    if (!currentUser) return;
    const target = stories.find(s => s.id === storyId);
    const prevRx = target?.myReaction || (target?.isLikedByMe ? 'VYBE' : undefined);
    const nextRx = prevRx === reaction ? undefined : reaction;

    setStories(prev =>
      prev.map(s => {
        if (s.id !== storyId) return s;
        const pRx = s.myReaction || (s.isLikedByMe ? 'VYBE' : undefined);
        const nRx = pRx === reaction ? undefined : reaction;
        const nextCount =
          nRx && !pRx
            ? (s.reactionsCount || 0) + 1
            : !nRx && pRx
              ? Math.max(0, (s.reactionsCount || 0) - 1)
              : s.reactionsCount || 0;
        return { ...s, isLikedByMe: Boolean(nRx), myReaction: nRx, reactionsCount: nextCount };
      })
    );

    toggleStoryReactionInSupabase({
      storyId,
      userId: currentUser.id,
      reactionType: nextRx || null
    });
  };
  const toggleStoryLike = (storyId: string) => {
    const target = stories.find(s => s.id === storyId);
    const existing = target?.myReaction || (target?.isLikedByMe ? 'VYBE' : undefined);
    reactToStory(storyId, existing || 'VYBE');
  };

  const createStory = async (storyData: Partial<Story>): Promise<boolean> => {
    if (!requireAuth('Sign in to publish stories.')) return false;
    if (!currentUser) return false;
    const nowMs = Date.now();
    const nowIso = new Date(nowMs).toISOString();
    const expIso = new Date(nowMs + 24 * 60 * 60 * 1000).toISOString();
    const resolvedType = storyData.mediaType || (storyData.mediaUrl ? 'PHOTO' : 'TEXT');
    const tempId = `st_${nowMs}`;
    const newStory: Story = {
      id: tempId,
      author: currentUser,
      mediaUrl: storyData.mediaUrl || '',
      caption: storyData.caption || '',
      mediaType: resolvedType,
      audience: storyData.audience || 'Public',
      timestamp: 'Just now',
      createdAtIso: nowIso,
      expiresAtIso: expIso,
      expiresHoursRemaining: 24,
      isViewed: false,
      reactionsCount: 0,
      isLikedByMe: false,
      viewsCount: 0,
      commentsCount: 0,
      textBackgroundColor:
        storyData.textBackgroundColor || (resolvedType === 'TEXT' ? 'from-[#6366F1] to-[#EC4899]' : undefined),
      backgroundGradient: storyData.backgroundGradient || storyData.textBackgroundColor,
      musicTrackTitle: storyData.musicTrackTitle,
      cropRect: storyData.cropRect,
      transform: storyData.transform,
      overlays: storyData.overlays,
      trimStartMs: storyData.trimStartMs,
      trimEndMs: storyData.trimEndMs,
      audioTrackId: storyData.audioTrackId,
      audioTrackUrl: storyData.audioTrackUrl,
      audioVolume: storyData.audioVolume,
      storyVolume: storyData.storyVolume
    };
    setStories(prev => [...prev, newStory]);

    const created = await createLiveStory({
      authorId: currentUser.id,
      mediaUrl: newStory.mediaUrl,
      caption: newStory.caption,
      mediaType: newStory.mediaType,
      audience: newStory.audience,
      textBackgroundColor: newStory.textBackgroundColor,
      backgroundGradient: newStory.backgroundGradient,
      musicTrackTitle: newStory.musicTrackTitle,
      cropRect: newStory.cropRect,
      transform: newStory.transform,
      overlays: newStory.overlays,
      trimStartMs: newStory.trimStartMs,
      trimEndMs: newStory.trimEndMs,
      audioTrackId: newStory.audioTrackId,
      audioTrackUrl: newStory.audioTrackUrl,
      audioVolume: newStory.audioVolume,
      storyVolume: newStory.storyVolume
    });

    if (created?.id) {
      setStories(prev => prev.map(s => (s.id === tempId ? { ...s, id: created.id } : s)));
      closeModal();
      setInAppNotificationBanner('Story published! Visible for 24 hours.');
      return true;
    }

    setStories(prev => prev.filter(s => s.id !== tempId));
    setInAppNotificationBanner('Story upload could not be confirmed by server.');
    return false;
  };

  const patchStoryCounts = (storyId: string, patch: { viewsCount?: number; commentsCount?: number }) => {
    setStories(prev =>
      prev.map(s =>
        s.id === storyId
          ? {
              ...s,
              ...(typeof patch.viewsCount === 'number' ? { viewsCount: patch.viewsCount } : {}),
              ...(typeof patch.commentsCount === 'number' ? { commentsCount: patch.commentsCount } : {})
            }
          : s
      )
    );
  };

  // Crossed Paths, Double Take, Capsules, Unload Rooms, Intentions, Communities (Supabase-backed)
  const sendConnectionRequest = async (id: string) => {
    if (!requireAuth('Sign in to send a connection request.')) return;
    if (!currentUser) return;
    setCrossedPaths(prev =>
      prev.map(cp => (cp.id === id ? { ...cp, hasSentRequest: true, requestStatus: 'PENDING' } : cp))
    );
    const ok = await sendCrossedPathRequestInSupabase({ crossedPathId: id, senderId: currentUser.id });
    if (ok) {
      setInAppNotificationBanner('Connection request sent!');
    } else {
      setCrossedPaths(prev =>
        prev.map(cp => (cp.id === id ? { ...cp, hasSentRequest: false } : cp))
      );
      setInAppNotificationBanner('Could not send request. Please try again.');
    }
  };

  const createCrossedPath = async (encounter: Partial<CrossedPathEncounter>) => {
    if (!requireAuth('Sign in to post a Crossed Path.')) return;
    if (!currentUser) return;
    const created = await createCrossedPathInSupabase({
      creatorId: currentUser.id,
      title: encounter.title || 'Untitled Encounter',
      description: encounter.description || '',
      broadLocation: encounter.broadLocation || 'Nearby',
      venueOrEventName: encounter.venueOrEventName,
      type: encounter.type || 'MISSED_CONNECTION',
      isAnonymous: encounter.isAnonymous ?? true
    });
    if (created) {
      setCrossedPaths(prev => [created, ...prev]);
      closeModal();
      setInAppNotificationBanner('Crossed Path shared!');
    } else {
      setInAppNotificationBanner('Could not publish Crossed Path.');
    }
  };

  const createDoubleTakePrompt = async (
    promptText: string,
    category: string = 'Reflection'
  ): Promise<{ ok: boolean; error?: string }> => {
    if (!requireAuth('Sign in to post a Double Take prompt.')) return { ok: false, error: 'Sign in required.' };
    if (!currentUser || !promptText.trim()) return { ok: false, error: 'Prompt text is required.' };
    const created = await createDoubleTakeInSupabase({
      creatorId: currentUser.id,
      promptText,
      category
    });
    if (!created) return { ok: false, error: 'Could not publish Double Take prompt.' };
    const hydrated = { ...created, creator: currentUser };
    setDoubleTakes(prev => [hydrated, ...prev]);
    setInAppNotificationBanner('Double Take prompt posted!');
    return { ok: true };
  };

  const submitDoubleTakeAnswer = async (
    promptId: string,
    answerText: string
  ): Promise<{ ok: boolean; error?: string }> => {
    if (!requireAuth('Sign in to answer Double Take prompts.')) return { ok: false, error: 'Sign in required.' };
    if (!currentUser || !answerText.trim()) return { ok: false, error: 'Answer text required.' };
    const ok = await submitDoubleTakeAnswerInSupabase({
      promptId,
      userId: currentUser.id,
      answerText
    });
    if (!ok) return { ok: false, error: 'Could not submit answer.' };
    const fresh = await fetchLiveDoubleTakes(currentUser.id);
    if (fresh.length > 0) setDoubleTakes(fresh);
    setInAppNotificationBanner('Double Take answer shared!');
    return { ok: true };
  };

  const createTimeCapsule = async (capsule: Partial<TimeCapsule>) => {
    if (!requireAuth('Sign in to seal a Time Capsule.')) return;
    if (!currentUser) return;
    const unlockIso = capsule.unlockTimestampMs
      ? new Date(capsule.unlockTimestampMs).toISOString()
      : new Date(Date.now() + 365 * 24 * 3600 * 1000).toISOString();
    const created = await createTimeCapsuleInSupabase({
      creatorId: currentUser.id,
      title: capsule.title || 'My Future Capsule',
      recipientSummary: capsule.recipientSummary || 'To Myself',
      sealedMessage: capsule.sealedMessage || '',
      unlockDateIso: unlockIso
    });
    if (created) {
      setTimeCapsules(prev => [created, ...prev]);
      closeModal();
      setInAppNotificationBanner('Time Capsule sealed!');
    } else {
      setInAppNotificationBanner('Could not seal Time Capsule.');
    }
  };

  const joinUnloadRoom = (room: UnloadRoom) => {
    setSelectedUnloadRoom(room);
    openModal('UNLOAD_ROOM', room);
    fetchRoomMessagesInSupabase(room.id, currentUser?.id).then(msgs => {
      setUnloadRooms(prev => prev.map(r => (r.id === room.id ? { ...r, recentMessages: msgs } : r)));
      setSelectedUnloadRoom(prev => (prev && prev.id === room.id ? { ...prev, recentMessages: msgs } : prev));
    });
  };

  const createUnloadRoom = async (params: {
    title: string;
    description: string;
    topicTag: string;
    mode: 'VOICE_AND_TEXT' | 'VOICE_ONLY' | 'TEXT_ONLY';
  }): Promise<{ ok: boolean; error?: string }> => {
    if (!requireAuth('Sign in to create an Unload Room.')) return { ok: false, error: 'Sign in required.' };
    if (!currentUser) return { ok: false, error: 'Sign in required.' };
    const created = await createUnloadRoomInSupabase({ hostId: currentUser.id, ...params });
    if (!created) return { ok: false, error: 'Could not create Unload Room.' };
    setUnloadRooms(prev => [created, ...prev]);
    setSelectedUnloadRoom(created);
    setInAppNotificationBanner(`Room "${created.title}" is now live!`);
    return { ok: true };
  };

  const sendUnloadMessage = (roomId: string, text: string, isAnonymous: boolean) => {
    if (!requireAuth('Sign in to participate in Unload Rooms.')) return;
    if (!currentUser || !text.trim()) return;
    const tempId = `um_${Date.now()}`;
    const newMsg = {
      id: tempId,
      senderName: isAnonymous ? 'Anonymous Listener' : currentUser.displayName,
      isAnonymous,
      text: text.trim(),
      timestamp: 'Just now',
      isMe: true
    };
    setUnloadRooms(prev =>
      prev.map(r => (r.id === roomId ? { ...r, recentMessages: [...r.recentMessages, newMsg] } : r))
    );
    if (selectedUnloadRoom?.id === roomId) {
      setSelectedUnloadRoom(prev => (prev ? { ...prev, recentMessages: [...prev.recentMessages, newMsg] } : null));
    }
    sendRoomMessageInSupabase({
      roomId,
      senderId: currentUser.id,
      content: text.trim(),
      isAnonymous
    }).then(ok => {
      if (!ok) {
        setInAppNotificationBanner('Room message could not be delivered.');
      }
    });
  };

  const addIntention = async (text: string) => {
    if (!requireAuth('Sign in to save personal intentions.')) return;
    if (!currentUser || !text.trim()) return;
    const saved = await addSpiritualIntentionInSupabase(currentUser.id, text);
    if (saved) {
      setIntentions(prev => [saved, ...prev]);
    }
  };

  const toggleIntention = (id: string) => {
    if (!requireAuth('Sign in to update intentions.')) return;
    const target = intentions.find(i => i.id === id);
    const nextFulfilled = !target?.isFulfilled;
    setIntentions(prev => prev.map(i => (i.id === id ? { ...i, isFulfilled: nextFulfilled } : i)));
    toggleSpiritualIntentionInSupabase(id, nextFulfilled);
  };

  const openCircleWorkspace = (comm: Community | null) => {
    setSelectedCircle(comm);
  };

  const refreshCommunities = async () => {
    const fresh = await fetchLiveCommunities(currentUser?.id);
    if (Array.isArray(fresh)) {
      setCommunities(fresh);
    }
  };

  const createCircle = async (params: {
    name: string;
    description: string;
    category: string;
    joinMode: 'PUBLIC' | 'PRIVATE' | 'APPROVAL';
    rules: string[];
    tags: string[];
  }): Promise<{ ok: boolean; error?: string }> => {
    if (!requireAuth('Sign in to create a Growth Circle.')) return { ok: false, error: 'Sign in required.' };
    if (!currentUser) return { ok: false, error: 'Sign in required.' };
    const res = await createCircleInSupabase({ creatorId: currentUser.id, ...params });
    if (res.ok && res.community) {
      setCommunities(prev => [res.community!, ...prev]);
      setInAppNotificationBanner(`Created Circle "${res.community.name}".`);
    }
    return { ok: res.ok, error: res.error };
  };

  const toggleJoinCommunity = async (commId: string) => {
    if (!requireAuth('Sign in to join Growth Circles.')) return;
    if (!currentUser) return;
    const target = communities.find(c => c.id === commId);
    if (!target) return;
    const isCurrentlyMemberOrPending = Boolean(target.isJoined || target.isPending);
    if (isCurrentlyMemberOrPending) {
      const ok = await toggleJoinCommunityInSupabase({
        communityId: commId,
        userId: currentUser.id,
        shouldJoin: false
      });
      if (ok) {
        setCommunities(prev =>
          prev.map(c =>
            c.id === commId
              ? {
                  ...c,
                  isJoined: false,
                  isPending: false,
                  membersCount: target.isJoined ? Math.max(0, c.membersCount - 1) : c.membersCount
                }
              : c
          )
        );
        setSelectedCircle(prev =>
          prev && prev.id === commId
            ? {
                ...prev,
                isJoined: false,
                isPending: false,
                membersCount: target.isJoined ? Math.max(0, prev.membersCount - 1) : prev.membersCount
              }
            : prev
        );
      }
      return;
    }

    const res = await joinOrRequestCircleRpc(commId);
    if (res.ok) {
      const accepted = res.status !== 'PENDING';
      setCommunities(prev =>
        prev.map(c =>
          c.id === commId
            ? {
                ...c,
                isJoined: accepted,
                isPending: !accepted,
                membersCount: accepted ? c.membersCount + 1 : c.membersCount
              }
            : c
        )
      );
      setSelectedCircle(prev =>
        prev && prev.id === commId
          ? {
              ...prev,
              isJoined: accepted,
              isPending: !accepted,
              membersCount: accepted ? prev.membersCount + 1 : prev.membersCount
            }
          : prev
      );
      setInAppNotificationBanner(accepted ? `Joined ${target.name}!` : `Join request sent to ${target.name}.`);
    } else if (res.error) {
      setInAppNotificationBanner(res.error);
    }
  };

  const openCircleGroupChat = async (commId: string): Promise<{ ok: boolean; error?: string }> => {
    if (!requireAuth('Sign in to open Circle Group Chat.')) return { ok: false, error: 'Sign in required.' };
    if (!currentUser) return { ok: false, error: 'Sign in required.' };
    const rpc = await openCircleChatRpc(commId);
    if (!rpc.conversationId) {
      return { ok: false, error: rpc.error || 'Could not open Circle chat.' };
    }
    const fresh = await fetchConversationsForUser(currentUser.id);
    setConversations(fresh.conversations);
    setSelectedConversationId(rpc.conversationId);
    setSelectedConversationPeerId(null);
    setSelectedCircle(null);
    setAppModeState('SOCIAL');
    setSelectedTabState('INBOX');
    return { ok: true };
  };

  const openShopDetail = (shop: VybeShop) => {
    setSelectedShop(shop);
    openModal('SHOP_DETAIL', shop);
  };

  // Direct Messaging (100% Supabase-backed, Real Statuses & Retry & Read Receipts)
  const selectedConversation = React.useMemo(() => {
    if (!selectedConversationId && !selectedConversationPeerId) return null;
    return (
      conversations.find(
        c =>
          (selectedConversationId && c.id === selectedConversationId) ||
          (selectedConversationPeerId && c.peerUser.id === selectedConversationPeerId)
      ) || null
    );
  }, [conversations, selectedConversationId, selectedConversationPeerId]);

  const refreshConversations = async () => {
    if (!currentUser) return;
    setIsLoadingConversations(true);
    setDmError(null);
    const res = await fetchConversationsForUser(currentUser.id);
    setConversations(res.conversations);
    if (res.error) setDmError(res.error);
    setIsLoadingConversations(false);
  };

  const selectConversation = (conv: Conversation | null) => {
    if (!conv) {
      setSelectedConversationId(null);
      setSelectedConversationPeerId(null);
      return;
    }
    setSelectedConversationId(conv.id);
    setSelectedConversationPeerId(conv.peerUser.id);
    setDmError(null);

    const incomingIds = conv.messages.filter(m => !m.isMe).map(m => m.id);
    if (currentUser && incomingIds.length > 0) {
      markConversationReadInSupabase(currentUser.id, incomingIds);
    }

    setConversations(prev =>
      prev.map(c =>
        c.id === conv.id || c.peerUser.id === conv.peerUser.id ? { ...c, unreadCount: 0 } : c
      )
    );

    if (currentUser && /^[0-9a-f-]{36}$/i.test(conv.id)) {
      fetchMessagesForConversation(conv.id, currentUser.id).then(freshMsgs => {
        if (freshMsgs.length > 0) {
          setConversations(prev =>
            prev.map(c => {
              if (c.id !== conv.id) return c;
              const failedOrPending = c.messages.filter(m => m.status === 'SENDING' || m.status === 'FAILED');
              const existingIds = new Set(freshMsgs.map(m => m.id));
              return {
                ...c,
                unreadCount: 0,
                messages: [...freshMsgs, ...failedOrPending.filter(m => !existingIds.has(m.id))]
              };
            })
          );
          const unreadServerIds = freshMsgs.filter(m => !m.isMe).map(m => m.id);
          if (unreadServerIds.length > 0) {
            markConversationReadInSupabase(currentUser.id, unreadServerIds);
          }
        }
      });
    }
  };

  const startConversationWithUser = async (
    peerUser: User
  ): Promise<{ ok: boolean; conversation?: Conversation; error?: string }> => {
    if (!requireAuth('Sign in to send direct messages on VYBE.')) {
      return { ok: false, error: 'Sign in required.' };
    }
    if (!currentUser) return { ok: false, error: 'Sign in required.' };
    if (peerUser.id === currentUser.id) return { ok: false, error: 'You cannot message yourself.' };

    setDmError(null);
    const existing = conversations.find(c => c.peerUser.id === peerUser.id);
    if (existing) {
      selectConversation(existing);
      return { ok: true, conversation: existing };
    }

    const rpc = await resolveOrCreateWebDirectConversation(currentUser.id, peerUser.id);
    if (!rpc.conversationId) {
      const msg = rpc.error || 'Cannot open conversation due to recipient privacy settings.';
      setDmError(msg);
      return { ok: false, error: msg };
    }

    const freshMsgs = await fetchMessagesForConversation(rpc.conversationId, currentUser.id);
    const latest = freshMsgs[freshMsgs.length - 1];
    const created: Conversation = {
      id: rpc.conversationId,
      peerUser,
      lastMessage: latest?.text || '',
      lastMessageTimestamp: latest?.createdAtIso ? formatRelativeTime(latest.createdAtIso) : 'Just now',
      lastMessageCreatedAtIso: latest?.createdAtIso || new Date().toISOString(),
      unreadCount: 0,
      messages: freshMsgs
    };

    setConversations(prev => {
      const filtered = prev.filter(c => c.id !== created.id && c.peerUser.id !== peerUser.id);
      return [created, ...filtered];
    });
    setSelectedConversationId(created.id);
    setSelectedConversationPeerId(peerUser.id);
    return { ok: true, conversation: created };
  };

  const sendMessage = async (convId: string, text: string, attachmentFile?: Blob) => {
    if (!requireAuth('Sign in to send messages.')) return;
    if (!currentUser) return;

    const cleanText = text.trim();
    if (!cleanText && !attachmentFile) return;

    const existingConv = conversations.find(
      c => c.id === convId || (selectedConversationPeerId && c.peerUser.id === selectedConversationPeerId)
    );
    const targetPeerId = existingConv?.peerUser.id || selectedConversationPeerId || '';
    if (!targetPeerId) {
      setDmError('Recipient could not be resolved for this conversation.');
      return;
    }

    setDmError(null);
    const clientMsgId = `dm_${Date.now()}_${Math.floor(Math.random() * 1000)}`;
    if (attachmentFile) {
      pendingAttachmentsRef.current.set(clientMsgId, attachmentFile);
    }
    const nowTime = formatChatClock(new Date().toISOString());

    const optimisticMsg: DirectMessage = {
      id: clientMsgId,
      clientId: clientMsgId,
      senderId: currentUser.id,
      text: cleanText || (attachmentFile ? 'Photo' : ''),
      timestamp: nowTime,
      createdAtIso: new Date().toISOString(),
      isMe: true,
      mediaType: attachmentFile ? 'IMAGE' : 'TEXT',
      status: 'SENDING'
    };

    setConversations(prev => {
      const idx = prev.findIndex(c => c.id === convId || c.peerUser.id === targetPeerId);
      if (idx === -1) return prev;
      const target = prev[idx];
      const updatedConv: Conversation = {
        ...target,
        lastMessage: optimisticMsg.text,
        lastMessageTimestamp: 'Sending...',
        unreadCount: 0,
        messages: [...target.messages, optimisticMsg]
      };
      return [updatedConv, ...prev.filter((_, i) => i !== idx)];
    });

    let uploadedMediaUrl: string | undefined;
    if (attachmentFile) {
      const uploaded = await uploadMediaBlobToStorage(
        attachmentFile,
        'chat-media',
        'dm_attachment.webp',
        attachmentFile.size,
        { isPrivate: true }
      );
      if (!uploaded) {
        const errText = 'Photo upload failed. Retry sending attachment.';
        setDmError(errText);
        setConversations(prev =>
          prev.map(c =>
            c.id === convId || c.peerUser.id === targetPeerId
              ? {
                  ...c,
                  messages: c.messages.map(m =>
                    m.id === clientMsgId ? { ...m, status: 'FAILED', errorMessage: errText } : m
                  )
                }
              : c
          )
        );
        return;
      }
      uploadedMediaUrl = uploaded.publicUrl;
    }

    const serverRes = await sendLiveDirectMessage({
      conversationId: existingConv?.id || convId,
      senderId: currentUser.id,
      peerUserId: targetPeerId,
      content: cleanText || (uploadedMediaUrl ? '📷 Photo' : ''),
      mediaUrl: uploadedMediaUrl,
      mediaType: uploadedMediaUrl ? 'IMAGE' : 'TEXT',
      actorUsername: currentUser.username,
      actorDisplayName: currentUser.displayName,
      actorAvatarUrl: currentUser.avatarUrl
    });

    if (!serverRes.ok || !serverRes.messageId) {
      const errMsg = serverRes.error || 'Message failed to deliver.';
      setDmError(errMsg);
      setConversations(prev =>
        prev.map(c =>
          c.id === convId || c.peerUser.id === targetPeerId
            ? {
                ...c,
                lastMessageTimestamp: 'Failed',
                messages: c.messages.map(m =>
                  m.id === clientMsgId ? { ...m, status: 'FAILED', errorMessage: errMsg } : m
                )
              }
            : c
        )
      );
      return;
    }

    pendingAttachmentsRef.current.delete(clientMsgId);

    setConversations(prev =>
      prev.map(c => {
        if (c.id !== convId && c.peerUser.id !== targetPeerId) return c;
        const serverId = serverRes.messageId!;
        const filteredDup = c.messages.filter(m => m.id !== serverId || m.id === clientMsgId);
        return {
          ...c,
          id: serverRes.conversationId || c.id,
          lastMessage: optimisticMsg.text,
          lastMessageTimestamp: 'Just now',
          lastMessageCreatedAtIso: serverRes.createdAt || new Date().toISOString(),
          messages: filteredDup.map(m =>
            m.id === clientMsgId
              ? {
                  ...m,
                  id: serverId,
                  mediaUrl: uploadedMediaUrl || m.mediaUrl,
                  timestamp: formatChatClock(serverRes.createdAt),
                  createdAtIso: serverRes.createdAt || m.createdAtIso,
                  status: 'SENT',
                  errorMessage: undefined
                }
              : m
          )
        };
      })
    );

    if (serverRes.conversationId && selectedConversationId === convId) {
      setSelectedConversationId(serverRes.conversationId);
    }
  };

  const retryMessage = async (convId: string, messageId: string) => {
    const conv = conversations.find(c => c.id === convId);
    const failedMsg = conv?.messages.find(m => m.id === messageId && m.status === 'FAILED');
    if (!conv || !failedMsg) return;

    const blobKey = failedMsg.clientId || failedMsg.id;
    const savedBlob = pendingAttachmentsRef.current.get(blobKey);
    pendingAttachmentsRef.current.delete(blobKey);

    setConversations(prev =>
      prev.map(c =>
        c.id === convId
          ? { ...c, messages: c.messages.filter(m => m.id !== messageId) }
          : c
      )
    );
    const retryText =
      savedBlob && failedMsg.text === 'Photo' && failedMsg.mediaType === 'IMAGE'
        ? ''
        : failedMsg.text;
    await sendMessage(convId, retryText, savedBlob);
  };

  const deleteConversation = async (conversationId: string): Promise<{ ok: boolean; error?: string }> => {
    if (!currentUser) return { ok: false, error: 'Sign in required.' };
    const ok = await deleteConversationInSupabase(conversationId, currentUser.id);
    if (!ok) {
      setDmError('Could not delete conversation. Please try again.');
      return { ok: false, error: 'Could not delete conversation.' };
    }
    setConversations(prev => prev.filter(c => c.id !== conversationId));
    if (selectedConversationId === conversationId) {
      setSelectedConversationId(null);
      setSelectedConversationPeerId(null);
    }
    setInAppNotificationBanner('Conversation deleted.');
    return { ok: true };
  };

  const toggleMuteConversation = async (conversationId: string): Promise<void> => {
    if (!currentUser) return;
    const target = conversations.find(c => c.id === conversationId);
    if (!target) return;
    const nextMuted = !target.isMuted;
    setConversations(prev => prev.map(c => (c.id === conversationId ? { ...c, isMuted: nextMuted } : c)));
    const ok = await toggleMuteConversationInSupabase(conversationId, currentUser.id, nextMuted);
    if (!ok) {
      setConversations(prev => prev.map(c => (c.id === conversationId ? { ...c, isMuted: !nextMuted } : c)));
      setInAppNotificationBanner('Could not update mute setting.');
    } else {
      setInAppNotificationBanner(nextMuted ? 'Chat notifications muted.' : 'Chat notifications unmuted.');
    }
  };

  const sharePostToConversation = async (post: Post, convId: string, note?: string) => {
    const shareUrl = `https://vybeonline.netlify.app/post/${encodeURIComponent(post.id)}`;
    const bodyLines = [
      ...(note?.trim() ? [note.trim()] : []),
      `Shared post from @${post.author.username}${post.caption ? `: ${post.caption.slice(0, 140)}` : ''}`,
      shareUrl
    ];
    await sendMessage(convId, bodyLines.join('\n'));
    incrementPostShareCount(post.id);
    setInAppNotificationBanner('Post shared cleanly via Direct Message.');
  };

  const markNotificationRead = (id: string) => {
    setNotifications(prev => prev.map(n => (n.id === id ? { ...n, isRead: true } : n)));
    markNotificationReadInSupabase(id);
  };

  const markAllNotificationsRead = () => {
    setNotifications(prev => prev.map(n => ({ ...n, isRead: true })));
    if (currentUser?.id) {
      markAllNotificationsReadInSupabase(currentUser.id);
    }
  };

  // Calls & Audio (Real Supabase signaling + 45s ring timeout + Busy check)
  const startCall = async (peerUser: User, isVideo: boolean) => {
    if (!requireAuth('Sign in to start a call.')) return;
    if (!currentUser || !peerUser?.id || peerUser.id === currentUser.id) return;

    const isBusy = await checkCalleeBusyRpc(peerUser.id);
    if (isBusy) {
      setInAppNotificationBanner(`${peerUser.displayName} is currently on another call.`);
      setCallState({
        isActive: false,
        isIncoming: false,
        peerUser,
        isVideo,
        isMuted: false,
        isSpeakerOn: true,
        isCameraOff: false,
        durationSeconds: 0,
        status: 'BUSY'
      });
      return;
    }

    const activeConv = conversations.find(c => c.peerUser.id === peerUser.id);
    const created = await createCallSessionInSupabase({
      callerId: currentUser.id,
      calleeId: peerUser.id,
      callType: isVideo ? 'VIDEO' : 'AUDIO',
      conversationId: activeConv?.id
    });

    if (!created?.id) {
      setInAppNotificationBanner('Could not initiate call session. Check your connection.');
      return;
    }

    const sessionId = created.id;
    setCallState({
      isActive: true,
      sessionId,
      isIncoming: false,
      peerUser,
      isVideo,
      isMuted: false,
      isSpeakerOn: true,
      isCameraOff: !isVideo,
      durationSeconds: 0,
      status: 'RINGING'
    });
    openModal('CALL_SCREEN');

    if (callRingTimeoutRef.current) clearTimeout(callRingTimeoutRef.current);
    callRingTimeoutRef.current = setTimeout(() => {
      const latest = callStateRef.current;
      if (latest.isActive && latest.sessionId === sessionId && latest.status === 'RINGING') {
        updateCallSessionStatusInSupabase({ sessionId, status: 'MISSED', endReason: 'No answer (timeout)' });
        setCallState(prev => ({
          ...prev,
          isActive: false,
          isIncoming: false,
          status: 'MISSED',
          sessionId: undefined,
          peerUser: null
        }));
        setActiveModal(prev => (prev === 'CALL_SCREEN' ? null : prev));
        setInAppNotificationBanner(`Missed call with ${peerUser.displayName}.`);
      }
    }, 45_000);
  };

  const acceptCall = async () => {
    const sid = callStateRef.current.sessionId;
    if (callRingTimeoutRef.current) {
      clearTimeout(callRingTimeoutRef.current);
      callRingTimeoutRef.current = null;
    }
    setCallState(prev => ({ ...prev, isIncoming: false, status: 'CONNECTING' }));
    openModal('CALL_SCREEN');
    if (sid) {
      await updateCallSessionStatusInSupabase({ sessionId: sid, status: 'ACCEPTED' });
      setCallState(prev => ({ ...prev, status: 'CONNECTED' }));
    }
  };

  const declineCall = async () => {
    const sid = callStateRef.current.sessionId;
    const wasIncoming = callStateRef.current.isIncoming;
    if (callRingTimeoutRef.current) {
      clearTimeout(callRingTimeoutRef.current);
      callRingTimeoutRef.current = null;
    }
    setCallState({
      isActive: false,
      isIncoming: false,
      peerUser: null,
      isVideo: false,
      isMuted: false,
      isSpeakerOn: true,
      isCameraOff: false,
      durationSeconds: 0,
      status: wasIncoming ? 'DECLINED' : 'ENDED'
    });
    closeModal();
    if (sid) {
      await updateCallSessionStatusInSupabase({
        sessionId: sid,
        status: wasIncoming ? 'REJECTED' : 'ENDED'
      });
    }
  };

  const endCall = async () => {
    const sid = callStateRef.current.sessionId;
    const wasRingingOutgoing = !callStateRef.current.isIncoming && callStateRef.current.status === 'RINGING';
    if (callRingTimeoutRef.current) {
      clearTimeout(callRingTimeoutRef.current);
      callRingTimeoutRef.current = null;
    }
    setCallState({
      isActive: false,
      isIncoming: false,
      peerUser: null,
      isVideo: false,
      isMuted: false,
      isSpeakerOn: true,
      isCameraOff: false,
      durationSeconds: 0,
      status: 'ENDED'
    });
    closeModal();
    if (sid) {
      await updateCallSessionStatusInSupabase({
        sessionId: sid,
        status: wasRingingOutgoing ? 'MISSED' : 'ENDED'
      });
    }
  };

  const toggleCallMute = () => setCallState(prev => ({ ...prev, isMuted: !prev.isMuted }));
  const toggleCallCamera = () => setCallState(prev => ({ ...prev, isCameraOff: !prev.isCameraOff }));

  const togglePlayAudio = (trackTitle: string, previewUrl?: string) => {
    if (isPlayingAudio && currentAudioTrack === trackTitle) {
      audioElement?.pause();
      setIsPlayingAudio(false);
      setCurrentAudioTrack(null);
      return;
    }
    if (audioElement) audioElement.pause();
    if (!previewUrl) {
      setIsPlayingAudio(false);
      setCurrentAudioTrack(null);
      setInAppNotificationBanner('Audio preview is unavailable for this track.');
      return;
    }
    const newAudio = new Audio(previewUrl);
    newAudio
      .play()
      .then(() => {
        setIsPlayingAudio(true);
        setCurrentAudioTrack(trackTitle);
        setAudioElement(newAudio);
      })
      .catch(() => {
        setIsPlayingAudio(false);
        setCurrentAudioTrack(null);
      });
    newAudio.onended = () => {
      setIsPlayingAudio(false);
      setCurrentAudioTrack(null);
    };
  };

  return (
    <VybeContext.Provider
      value={{
        authUser,
        isAuthChecking,
        currentUser,
        showAuthModal,
        authModalPrompt,
        authModalInitialMode,
        openAuthModal,
        closeAuthModal,
        requireAuth,
        signIn,
        signUp,
        requestPasswordReset,
        signOut,
        updateMyProfile,
        togglePinPost,
        allUsers,
        viewedProfileUser,
        viewedProfilePosts: visibleViewedProfilePosts,
        profileRouteTarget,
        profileLookupState,
        profileLookupError,
        openUserProfile,
        navigateToPublicProfile,
        closeUserProfile,
        setCurrentUserMood,
        setCurrentUserPulse,
        isDownloadPage,
        closeDownloadPage,
        appMode,
        setAppMode,
        growTab,
        setGrowTab,
        selectedTab,
        setSelectedTab,
        activeReelPostId,
        openReels,
        clapOverlayEvent,
        triggerClapEffect,
        dismissClapEffect,
        activeModal,
        openModal,
        closeModal,
        selectedMoodFilter,
        setSelectedMoodFilter,
        followingIds,
        requestedFollowIds,
        blockedIds,
        hiddenPostIds,
        mutedUserIds,
        restrictedUserIds,
        vybeMatchIds,
        dismissedSuggestionIds,
        toggleFollowUser,
        toggleBlockUser,
        hidePost,
        unhidePost,
        muteCreator,
        unmuteCreator,
        toggleRestrictUser,
        removeFollower,
        deletePost,
        deleteStory,
        undoBanner,
        dismissUndoBanner,
        reportModalTarget,
        openReportModal,
        closeReportModal,
        reportContentOrUser,
        dismissSuggestedUser,
        restoreDismissedSuggestions,
        searchHistory,
        addSearchQueryToHistory,
        removeSearchQueryFromHistory,
        clearSearchHistory,
        searchExploreRemote,
        posts: visiblePosts,
        allPosts: posts,
        toggleLikePost,
        ensurePostLoved,
        reactToPost,
        toggleCommentLike,
        reactToComment,
        toggleSavePost,
        addCommentToPost,
        loadCommentsForPost,
        createPost,
        sharePostToConversation,
        incrementPostShareCount,
        sharedPostModalId,
        resolvedSharedPost,
        sharedPostState,
        sharedPostError,
        openSharedPostModal,
        closeSharedPostModal,
        hasMorePosts,
        loadMorePosts,
        isLoadingMorePosts,
        themeMode: effectiveThemeMode,
        setThemeMode,
        toggleThemeMode,
        platformConfig,
        audioTracks,
        stories: visibleStories,
        storyAuthorGroups,
        activeAuthorGroup,
        activeStoryAuthorId,
        activeStoryIndex,
        openStoryViewer,
        closeStoryViewer,
        nextStory,
        prevStory,
        toggleStoryLike,
        reactToStory,
        createStory,
        patchStoryCounts,
        crossedPaths,
        sendConnectionRequest,
        createCrossedPath,
        doubleTakes,
        createDoubleTakePrompt,
        submitDoubleTakeAnswer,
        timeCapsules,
        createTimeCapsule,
        unloadRooms,
        selectedUnloadRoom,
        joinUnloadRoom,
        createUnloadRoom,
        sendUnloadMessage,
        intentions,
        addIntention,
        toggleIntention,
        reflections,
        communities,
        selectedCircle,
        openCircleWorkspace,
        refreshCommunities,
        createCircle,
        toggleJoinCommunity,
        openCircleGroupChat,
        shops,
        selectedShop,
        openShopDetail,
        conversations,
        isLoadingConversations,
        dmError,
        dismissDmError,
        isRealtimeConnected,
        selectedConversation,
        selectConversation,
        startConversationWithUser,
        sendMessage,
        retryMessage,
        deleteConversation,
        toggleMuteConversation,
        refreshConversations,
        notifications,
        markNotificationRead,
        markAllNotificationsRead,
        callState,
        startCall,
        acceptCall,
        declineCall,
        endCall,
        toggleCallMute,
        toggleCallCamera,
        currentAudioTrack,
        isPlayingAudio,
        togglePlayAudio,
        githubRepo,
        setGithubRepo,
        updateInfo,
        isCheckingUpdates,
        updateError,
        hasAvailableUpdate,
        checkForUpdates,
        resetGithubRepo,
        inAppNotificationBanner,
        setInAppNotificationBanner,
        dismissBanner,
        isInitialLoading,
        isSyncing,
        isDbConnected,
        isOffline,
        dbError,
        refreshFromDatabase: syncDatabase
      }}
    >
      {children}
    </VybeContext.Provider>
  );
};

export const useVybe = () => {
  const context = useContext(VybeContext);
  if (!context) {
    throw new Error('useVybe must be used within a VybeProvider');
  }
  return context;
};
