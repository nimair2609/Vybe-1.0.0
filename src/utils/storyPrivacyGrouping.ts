import { Story, User } from '../types';

export interface StoryAuthorGroup {
  authorId: string;
  author: User;
  stories: Story[];
  hasUnviewed: boolean;
  latestCreatedAtMs: number;
}

export interface StoryPrivacyFilterContext {
  viewerId?: string | null;
  followingIds: string[];
  blockedIds: string[];
  restrictedUserIds: string[];
  mutedUserIds: string[];
  vybeMatchIds: string[];
  nowMs?: number;
}

export function isStoryExpired(story: Story, nowMs: number = Date.now()): boolean {
  if (story.expiresAtIso) {
    const exp = Date.parse(story.expiresAtIso);
    if (!Number.isNaN(exp)) return exp <= nowMs;
  }
  return story.expiresHoursRemaining <= 0;
}

export function canViewerSeeStory(story: Story, ctx: StoryPrivacyFilterContext): boolean {
  const nowMs = ctx.nowMs ?? Date.now();
  if (isStoryExpired(story, nowMs)) return false;

  const authorId = story.author?.id;
  if (!authorId) return false;

  if (ctx.viewerId && authorId === ctx.viewerId) {
    return true;
  }

  if (ctx.blockedIds.includes(authorId)) return false;
  if (ctx.restrictedUserIds.includes(authorId)) return false;
  if (ctx.mutedUserIds.includes(authorId)) return false;

  const audience = story.audience;
  if (audience === 'Only Me') {
    return false;
  }
  if (audience === 'VYBE Matches') {
    return Boolean(ctx.viewerId && ctx.vybeMatchIds.includes(authorId));
  }
  if (audience === 'Followers' || audience === 'LINKUPS') {
    return Boolean(ctx.viewerId && ctx.followingIds.includes(authorId));
  }

  // Public stories still respect private account locks
  if (story.author.isPrivate) {
    return Boolean(ctx.viewerId && ctx.followingIds.includes(authorId));
  }

  return true;
}

export function groupStoriesByAuthor(
  stories: Story[],
  ctx: StoryPrivacyFilterContext
): StoryAuthorGroup[] {
  const visible = stories.filter(s => canViewerSeeStory(s, ctx));
  const byAuthor = new Map<string, Story[]>();

  for (const story of visible) {
    const authorId = story.author.id;
    const list = byAuthor.get(authorId) || [];
    list.push(story);
    byAuthor.set(authorId, list);
  }

  const groups: StoryAuthorGroup[] = [];
  for (const [authorId, authorStories] of byAuthor.entries()) {
    const sortedChronological = [...authorStories].sort((a, b) => {
      const ta = a.createdAtIso ? Date.parse(a.createdAtIso) : 0;
      const tb = b.createdAtIso ? Date.parse(b.createdAtIso) : 0;
      return ta - tb;
    });
    const hasUnviewed = sortedChronological.some(s => !s.isViewed);
    const latestMs = sortedChronological.reduce((max, s) => {
      const ms = s.createdAtIso ? Date.parse(s.createdAtIso) : 0;
      return ms > max ? ms : max;
    }, 0);
    groups.push({
      authorId,
      author: sortedChronological[sortedChronological.length - 1].author,
      stories: sortedChronological,
      hasUnviewed,
      latestCreatedAtMs: latestMs
    });
  }

  groups.sort((a, b) => {
    const aIsSelf = Boolean(ctx.viewerId && a.authorId === ctx.viewerId);
    const bIsSelf = Boolean(ctx.viewerId && b.authorId === ctx.viewerId);
    if (aIsSelf !== bIsSelf) return aIsSelf ? -1 : 1;
    if (a.hasUnviewed !== b.hasUnviewed) return a.hasUnviewed ? -1 : 1;
    return b.latestCreatedAtMs - a.latestCreatedAtMs;
  });

  return groups;
}
