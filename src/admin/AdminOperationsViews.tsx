import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Store,
  LifeBuoy,
  Scale,
  Sparkles,
  RotateCcw,
  Check,
  X,
  HelpCircle,
  Send,
  Trash2,
  Lock,
  Radio,
  BarChart2,
  Camera,
  Clock,
  Layers,
  MapPin,
  Phone,
  Mail,
  FileCheck,
  ExternalLink
} from 'lucide-react';
import {
  AdminCapabilities,
  AdminExperiencesSnapshot,
  BusinessApplicationItem,
  ModerationAppealItem,
  SupportTicketItem,
  SupportTicketPriority,
  SupportTicketStatus
} from '../types';
import {
  fetchAdminBusinessApplications,
  fetchAdminExperiencesSnapshot,
  fetchAdminModerationAppeals,
  fetchAdminSupportTickets,
  moderateAdminExperience,
  replySupportTicketAdmin,
  reviewBusinessApplicationAdmin,
  reviewModerationAppealAdmin,
  updateSupportTicketAdmin
} from '../services/adminExtendedService';
import { VybeAvatar } from '../components/OptimizedImage';
import {
  VybeButton,
  VybeCard,
  VybeEmptyState,
  VybeModal,
  VybeSelect,
  VybeStatusChip
} from '../components/VybeDesignSystem';
import { AdminConfirmRequest, AdminSectionId, AdminToastState } from './types';

interface AdminOperationsViewsProps {
  section: Extract<AdminSectionId, 'businesses' | 'support' | 'appeals' | 'experiences'>;
  searchQuery: string;
  permissions: AdminCapabilities;
  onShowToast: (msg: string, tone?: AdminToastState['tone']) => void;
  onRecordAudit: (action: string, target: string, details: string) => void;
  requestConfirm: (req: AdminConfirmRequest) => void;
  onQueueCountsChanged?: () => void;
}

export const AdminOperationsViews: React.FC<AdminOperationsViewsProps> = ({
  section,
  searchQuery,
  permissions,
  onShowToast,
  onRecordAudit,
  requestConfirm,
  onQueueCountsChanged,
}) => {
  const [loading, setLoading] = useState(false);

  // Business Applications
  const [businesses, setBusinesses] = useState<BusinessApplicationItem[]>([]);
  const [bizFilter, setBizFilter] = useState<string>('PENDING');
  const [bizNotes, setBizNotes] = useState<Record<string, string>>({});

  // Support Desk
  const [tickets, setTickets] = useState<SupportTicketItem[]>([]);
  const [ticketStatusFilter, setTicketStatusFilter] = useState<string>('ACTIVE');
  const [ticketPriorityFilter, setTicketPriorityFilter] = useState<string>('ALL');
  const [activeTicketId, setActiveTicketId] = useState<string | null>(null);
  const [replyText, setReplyText] = useState('');
  const [nextReplyStatus, setNextReplyStatus] = useState<SupportTicketStatus>('WAITING_USER');
  const [replySending, setReplySending] = useState(false);

  // Moderation Appeals
  const [appeals, setAppeals] = useState<ModerationAppealItem[]>([]);
  const [appealFilter, setAppealFilter] = useState<string>('PENDING');
  const [appealNotes, setAppealNotes] = useState<Record<string, string>>({});

  // Experiences Moderation
  const [experiences, setExperiences] = useState<AdminExperiencesSnapshot | null>(null);
  const [expTab, setExpTab] = useState<'ROOMS' | 'POLLS' | 'DOUBLE_TAKE' | 'STORIES' | 'CAPSULES'>('ROOMS');

  const loadData = useCallback(async () => {
    setLoading(true);
    try {
      if (section === 'businesses') {
        setBusinesses(await fetchAdminBusinessApplications());
      } else if (section === 'support') {
        setTickets(await fetchAdminSupportTickets());
      } else if (section === 'appeals') {
        setAppeals(await fetchAdminModerationAppeals());
      } else if (section === 'experiences') {
        setExperiences(await fetchAdminExperiencesSnapshot());
      }
    } finally {
      setLoading(false);
    }
  }, [section]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const q = searchQuery.trim().toLowerCase();

  // Filtered Businesses
  const filteredBusinesses = useMemo(() => {
    return businesses.filter(b => {
      if (bizFilter !== 'ALL' && b.verificationStatus !== bizFilter) return false;
      if (!q) return true;
      return (
        b.businessName.toLowerCase().includes(q) ||
        b.category.toLowerCase().includes(q) ||
        (b.ownerUsername || '').toLowerCase().includes(q) ||
        (b.gstinOrRegNumber || '').toLowerCase().includes(q) ||
        (b.city || '').toLowerCase().includes(q)
      );
    });
  }, [businesses, bizFilter, q]);

  // Filtered Tickets
  const filteredTickets = useMemo(() => {
    return tickets.filter(t => {
      if (ticketStatusFilter === 'ACTIVE') {
        if (t.status === 'RESOLVED' || t.status === 'CLOSED') return false;
      } else if (ticketStatusFilter !== 'ALL' && t.status !== ticketStatusFilter) {
        return false;
      }
      if (ticketPriorityFilter !== 'ALL' && t.priority !== ticketPriorityFilter) return false;
      if (!q) return true;
      return (
        t.subject.toLowerCase().includes(q) ||
        t.description.toLowerCase().includes(q) ||
        t.category.toLowerCase().includes(q) ||
        (t.username || '').toLowerCase().includes(q) ||
        (t.displayName || '').toLowerCase().includes(q)
      );
    });
  }, [tickets, ticketStatusFilter, ticketPriorityFilter, q]);

  const activeTicket = useMemo(
    () => tickets.find(t => t.id === activeTicketId) || null,
    [tickets, activeTicketId]
  );

  // Filtered Appeals
  const filteredAppeals = useMemo(() => {
    return appeals.filter(a => {
      if (appealFilter === 'PENDING') {
        if (a.status !== 'PENDING' && a.status !== 'UNDER_REVIEW') return false;
      } else if (appealFilter !== 'ALL' && a.status !== appealFilter) {
        return false;
      }
      if (!q) return true;
      return (
        a.reason.toLowerCase().includes(q) ||
        a.targetType.toLowerCase().includes(q) ||
        a.targetId.toLowerCase().includes(q) ||
        (a.username || '').toLowerCase().includes(q)
      );
    });
  }, [appeals, appealFilter, q]);

  // ------------------------------------------------------------------
  // 1. BUSINESS APPLICATIONS QUEUE
  // ------------------------------------------------------------------
  if (section === 'businesses') {
    if (!permissions.manageBusinesses) {
      return (
        <VybeEmptyState
          icon={Lock}
          title="Business Verification Restricted"
          subtitle="Your administrator role does not include business application review permissions."
        />
      );
    }

    const handleReviewBiz = async (
      biz: BusinessApplicationItem,
      status: 'APPROVED' | 'REJECTED' | 'MORE_INFO_REQUIRED'
    ) => {
      const notes = bizNotes[biz.id]?.trim();
      const res = await reviewBusinessApplicationAdmin({
        businessId: biz.id,
        status,
        notes: notes || undefined,
      });
      if (!res.ok) {
        onShowToast(res.error || 'Business review failed.', 'error');
        return;
      }
      onRecordAudit('BUSINESS_REVIEW', biz.id, `${status} business "${biz.businessName}"`);
      onShowToast(`Marked "${biz.businessName}" as ${status}.`, 'success');
      await loadData();
      onQueueCountsChanged?.();
    };

    return (
      <div className="space-y-4 animate-fade-in">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex flex-wrap gap-1.5">
            {(['PENDING', 'UNDER_REVIEW', 'MORE_INFO_REQUIRED', 'APPROVED', 'REJECTED', 'ALL'] as const).map(st => (
              <button
                key={st}
                type="button"
                onClick={() => setBizFilter(st)}
                className={`px-3 py-1.5 rounded-xl text-xs font-semibold border transition-colors ${
                  bizFilter === st
                    ? 'bg-[var(--vybe-accent)] text-white keep-white border-transparent'
                    : 'bg-[var(--vybe-surface)] border-[var(--vybe-border)] text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)]'
                }`}
              >
                {st.replace(/_/g, ' ')}
              </button>
            ))}
          </div>
          <VybeButton variant="ghost" size="sm" icon={RotateCcw} onClick={loadData} loading={loading}>
            Refresh
          </VybeButton>
        </div>

        {filteredBusinesses.length === 0 ? (
          <VybeEmptyState
            icon={Store}
            title="No Matching Business Applications"
            subtitle="Business storefront applications matching this status will appear here."
          />
        ) : (
          <div className="space-y-3">
            {filteredBusinesses.map(biz => (
              <VybeCard key={biz.id} padding="md" className="space-y-3">
                <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                  <div className="flex items-center gap-3 min-w-0">
                    <VybeAvatar
                      src={biz.ownerAvatarUrl}
                      name={biz.ownerDisplayName || biz.businessName}
                      username={biz.ownerUsername}
                      size={42}
                      className="w-10 h-10 border border-[var(--vybe-border)] shrink-0"
                    />
                    <div className="min-w-0">
                      <div className="flex items-center gap-2 flex-wrap">
                        <h3 className="text-sm font-bold text-[var(--vybe-text)] truncate">{biz.businessName}</h3>
                        <VybeStatusChip
                          tone={
                            biz.verificationStatus === 'APPROVED'
                              ? 'success'
                              : biz.verificationStatus === 'REJECTED'
                                ? 'danger'
                                : 'warning'
                          }
                        >
                          {biz.verificationStatus.replace(/_/g, ' ')}
                        </VybeStatusChip>
                      </div>
                      <p className="text-xs text-[var(--vybe-text-secondary)] truncate">
                        {biz.category} · Owner @{biz.ownerUsername || biz.ownerId.slice(0, 8)}
                      </p>
                    </div>
                  </div>
                  <span className="text-[11px] font-mono text-[var(--vybe-text-muted)] shrink-0">
                    Submitted {new Date(biz.createdAt).toLocaleDateString()}
                  </span>
                </div>

                <div className="grid grid-cols-1 md:grid-cols-2 gap-2.5 p-3 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs">
                  <div className="space-y-1">
                    <div className="flex items-center gap-1.5 text-[var(--vybe-text-secondary)]">
                      <FileCheck className="w-3.5 h-3.5 text-[var(--vybe-accent)] shrink-0" />
                      <span>GSTIN / Reg: <strong className="text-[var(--vybe-text)] font-mono">{biz.gstinOrRegNumber || 'Not provided'}</strong></span>
                    </div>
                    <div className="flex items-center gap-1.5 text-[var(--vybe-text-secondary)]">
                      <MapPin className="w-3.5 h-3.5 text-[var(--vybe-accent)] shrink-0" />
                      <span className="truncate">{[biz.city, biz.fullAddress].filter(Boolean).join(' — ') || 'No address listed'}</span>
                    </div>
                  </div>
                  <div className="space-y-1">
                    <div className="flex items-center gap-1.5 text-[var(--vybe-text-secondary)]">
                      <Phone className="w-3.5 h-3.5 text-[var(--vybe-accent)] shrink-0" />
                      <span>{biz.contactPhone || 'No phone'}</span>
                    </div>
                    <div className="flex items-center gap-1.5 text-[var(--vybe-text-secondary)]">
                      <Mail className="w-3.5 h-3.5 text-[var(--vybe-accent)] shrink-0" />
                      <span className="truncate">{biz.contactEmail || 'No contact email'}</span>
                    </div>
                  </div>
                </div>

                {biz.description && (
                  <p className="text-xs text-[var(--vybe-text-secondary)]">{biz.description}</p>
                )}

                <div className="flex flex-col sm:flex-row sm:items-center gap-2 pt-2 border-t border-[var(--vybe-border)]">
                  <input
                    type="text"
                    value={bizNotes[biz.id] ?? biz.verificationNotes ?? ''}
                    onChange={e => setBizNotes(prev => ({ ...prev, [biz.id]: e.target.value }))}
                    placeholder="Reviewer notes or info request..."
                    className="flex-1 px-3 py-1.5 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)] focus:outline-none focus:border-[var(--vybe-accent)]"
                  />
                  <div className="flex items-center gap-2 shrink-0 flex-wrap">
                    <VybeButton
                      variant="success"
                      size="sm"
                      icon={Check}
                      onClick={() =>
                        requestConfirm({
                          title: `Approve "${biz.businessName}"`,
                          description: `Approve business verification and grant SHOP_GOLD badge to @${biz.ownerUsername || biz.ownerId}?`,
                          confirmLabel: 'Approve Shop',
                          tone: 'primary',
                          onConfirm: () => handleReviewBiz(biz, 'APPROVED'),
                        })
                      }
                    >
                      Approve
                    </VybeButton>
                    <VybeButton
                      variant="secondary"
                      size="sm"
                      icon={HelpCircle}
                      onClick={() => handleReviewBiz(biz, 'MORE_INFO_REQUIRED')}
                    >
                      Request Info
                    </VybeButton>
                    <VybeButton
                      variant="danger"
                      size="sm"
                      icon={X}
                      onClick={() =>
                        requestConfirm({
                          title: `Reject "${biz.businessName}"`,
                          description: `Reject business storefront application for "${biz.businessName}"?`,
                          confirmLabel: 'Reject Application',
                          tone: 'danger',
                          onConfirm: () => handleReviewBiz(biz, 'REJECTED'),
                        })
                      }
                    >
                      Reject
                    </VybeButton>
                  </div>
                </div>
              </VybeCard>
            ))}
          </div>
        )}
      </div>
    );
  }

  // ------------------------------------------------------------------
  // 2. SUPPORT & GRIEVANCE DESK
  // ------------------------------------------------------------------
  if (section === 'support') {
    if (!permissions.manageSupportTickets) {
      return (
        <VybeEmptyState
          icon={Lock}
          title="Support Desk Restricted"
          subtitle="Your administrator role does not include support ticket management permissions."
        />
      );
    }

    const handleTicketUpdate = async (
      ticketId: string,
      patch: { status?: SupportTicketStatus; priority?: SupportTicketPriority }
    ) => {
      const res = await updateSupportTicketAdmin({ ticketId, ...patch });
      if (!res.ok) {
        onShowToast(res.error || 'Could not update ticket.', 'error');
        return;
      }
      onRecordAudit('TICKET_UPDATE', ticketId, JSON.stringify(patch));
      onShowToast('Ticket updated.', 'success');
      await loadData();
      onQueueCountsChanged?.();
    };

    const handleSendReply = async (e: React.FormEvent) => {
      e.preventDefault();
      if (!activeTicket || !replyText.trim()) return;
      setReplySending(true);
      try {
        const res = await replySupportTicketAdmin({
          ticketId: activeTicket.id,
          message: replyText.trim(),
          nextStatus: nextReplyStatus,
        });
        if (!res.ok) {
          onShowToast(res.error || 'Reply failed.', 'error');
          return;
        }
        onRecordAudit('TICKET_REPLY', activeTicket.id, `Replied and set status ${nextReplyStatus}`);
        onShowToast('Staff reply sent to user thread.', 'success');
        setReplyText('');
        await loadData();
        onQueueCountsChanged?.();
      } finally {
        setReplySending(false);
      }
    };

    return (
      <div className="space-y-4 animate-fade-in">
        <VybeCard padding="sm" className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex flex-wrap gap-1.5">
            {(['ACTIVE', 'OPEN', 'IN_PROGRESS', 'WAITING_USER', 'RESOLVED', 'CLOSED', 'ALL'] as const).map(st => (
              <button
                key={st}
                type="button"
                onClick={() => setTicketStatusFilter(st)}
                className={`px-3 py-1.5 rounded-xl text-xs font-semibold border transition-colors ${
                  ticketStatusFilter === st
                    ? 'bg-[var(--vybe-accent)] text-white keep-white border-transparent'
                    : 'bg-[var(--vybe-elevated)] border-[var(--vybe-border)] text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)]'
                }`}
              >
                {st === 'ACTIVE' ? 'Open Queue' : st.replace(/_/g, ' ')}
              </button>
            ))}
          </div>

          <div className="flex items-center gap-2">
            <VybeSelect
              aria-label="Filter ticket priority"
              value={ticketPriorityFilter}
              onChange={e => setTicketPriorityFilter(e.target.value)}
            >
              <option value="ALL">All Priorities</option>
              <option value="URGENT">URGENT</option>
              <option value="HIGH">HIGH</option>
              <option value="NORMAL">NORMAL</option>
              <option value="LOW">LOW</option>
            </VybeSelect>
            <VybeButton variant="ghost" size="sm" icon={RotateCcw} onClick={loadData} loading={loading}>
              Refresh
            </VybeButton>
          </div>
        </VybeCard>

        {filteredTickets.length === 0 ? (
          <VybeEmptyState
            icon={LifeBuoy}
            title="Support Queue Clear"
            subtitle="No support tickets match the selected status and priority filters."
          />
        ) : (
          <div className="space-y-3">
            {filteredTickets.map(ticket => (
              <VybeCard key={ticket.id} padding="md" className="space-y-3">
                <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                  <div className="flex items-center gap-2.5 min-w-0">
                    <VybeAvatar
                      src={ticket.avatarUrl}
                      name={ticket.displayName || ticket.username || 'User'}
                      username={ticket.username}
                      size={36}
                      className="w-9 h-9 border border-[var(--vybe-border)] shrink-0"
                    />
                    <div className="min-w-0">
                      <div className="flex items-center gap-2 flex-wrap">
                        <h3 className="text-sm font-bold text-[var(--vybe-text)] truncate">{ticket.subject}</h3>
                        <VybeStatusChip
                          tone={
                            ticket.priority === 'URGENT' || ticket.priority === 'HIGH'
                              ? 'danger'
                              : ticket.priority === 'NORMAL'
                                ? 'info'
                                : 'neutral'
                          }
                        >
                          {ticket.priority}
                        </VybeStatusChip>
                        <VybeStatusChip
                          tone={
                            ticket.status === 'RESOLVED' || ticket.status === 'CLOSED'
                              ? 'success'
                              : ticket.status === 'WAITING_USER'
                                ? 'info'
                                : 'warning'
                          }
                        >
                          {ticket.status.replace(/_/g, ' ')}
                        </VybeStatusChip>
                      </div>
                      <p className="text-[11px] text-[var(--vybe-text-secondary)]">
                        @{ticket.username || ticket.userId.slice(0, 8)} · {ticket.category} ·{' '}
                        {ticket.messages.length} repl{ticket.messages.length === 1 ? 'y' : 'ies'}
                      </p>
                    </div>
                  </div>

                  <div className="flex items-center gap-2 shrink-0">
                    <VybeSelect
                      aria-label={`Priority for ${ticket.subject}`}
                      value={ticket.priority}
                      onChange={e =>
                        handleTicketUpdate(ticket.id, { priority: e.target.value as SupportTicketPriority })
                      }
                    >
                      <option value="LOW">LOW</option>
                      <option value="NORMAL">NORMAL</option>
                      <option value="HIGH">HIGH</option>
                      <option value="URGENT">URGENT</option>
                    </VybeSelect>
                    <VybeSelect
                      aria-label={`Status for ${ticket.subject}`}
                      value={ticket.status}
                      onChange={e =>
                        handleTicketUpdate(ticket.id, { status: e.target.value as SupportTicketStatus })
                      }
                    >
                      <option value="OPEN">OPEN</option>
                      <option value="IN_PROGRESS">IN PROGRESS</option>
                      <option value="WAITING_USER">WAITING USER</option>
                      <option value="RESOLVED">RESOLVED</option>
                      <option value="CLOSED">CLOSED</option>
                    </VybeSelect>
                    <VybeButton
                      variant="primary"
                      size="sm"
                      onClick={() => {
                        setActiveTicketId(ticket.id);
                        setNextReplyStatus(ticket.status === 'OPEN' ? 'WAITING_USER' : ticket.status);
                      }}
                    >
                      Open Thread
                    </VybeButton>
                  </div>
                </div>

                <p className="text-xs text-[var(--vybe-text-secondary)] line-clamp-2">{ticket.description}</p>
              </VybeCard>
            ))}
          </div>
        )}

        {/* Ticket Thread Modal */}
        <VybeModal
          open={Boolean(activeTicket)}
          onClose={() => {
            setActiveTicketId(null);
            setReplyText('');
          }}
          title={activeTicket?.subject || 'Ticket Thread'}
          subtitle={
            activeTicket
              ? `@${activeTicket.username || activeTicket.userId.slice(0, 8)} · ${activeTicket.category} · ${activeTicket.priority}`
              : ''
          }
          maxWidthClass="max-w-2xl"
        >
          {activeTicket && (
            <div className="space-y-4 text-xs">
              <div className="p-3 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] space-y-1">
                <span className="text-[10px] font-bold uppercase tracking-wider text-[var(--vybe-text-muted)] block">
                  Initial User Request · {new Date(activeTicket.createdAt).toLocaleString()}
                </span>
                <p className="text-[var(--vybe-text)] whitespace-pre-wrap">{activeTicket.description}</p>
              </div>

              <div className="space-y-2 max-h-64 overflow-y-auto no-scrollbar">
                {activeTicket.messages.length === 0 ? (
                  <p className="text-center text-[var(--vybe-text-muted)] py-3">No replies yet.</p>
                ) : (
                  activeTicket.messages.map(m => (
                    <div
                      key={m.id}
                      className={`p-3 rounded-xl border ${
                        m.isStaffReply
                          ? 'bg-[var(--vybe-accent-soft)] border-[var(--vybe-accent)]/30 ml-6'
                          : 'bg-[var(--vybe-elevated)] border-[var(--vybe-border)] mr-6'
                      }`}
                    >
                      <div className="flex items-center justify-between text-[10px] font-bold mb-1">
                        <span className={m.isStaffReply ? 'text-[var(--vybe-accent)]' : 'text-[var(--vybe-text-secondary)]'}>
                          {m.isStaffReply ? 'VYBE Support Staff' : `@${activeTicket.username || 'User'}`}
                        </span>
                        <span className="text-[var(--vybe-text-muted)] font-mono">
                          {new Date(m.createdAt).toLocaleString()}
                        </span>
                      </div>
                      <p className="text-[var(--vybe-text)] whitespace-pre-wrap">{m.message}</p>
                    </div>
                  ))
                )}
              </div>

              <form onSubmit={handleSendReply} className="space-y-3 pt-3 border-t border-[var(--vybe-border)]">
                <textarea
                  rows={3}
                  value={replyText}
                  onChange={e => setReplyText(e.target.value)}
                  placeholder="Write an official staff response..."
                  required
                  className="w-full p-3 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)] placeholder-[var(--vybe-text-muted)] focus:outline-none focus:border-[var(--vybe-accent)] resize-none"
                />
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <span className="text-[11px] text-[var(--vybe-text-secondary)]">Set status after reply:</span>
                    <VybeSelect
                      aria-label="Status after staff reply"
                      value={nextReplyStatus}
                      onChange={e => setNextReplyStatus(e.target.value as SupportTicketStatus)}
                    >
                      <option value="IN_PROGRESS">IN PROGRESS</option>
                      <option value="WAITING_USER">WAITING USER</option>
                      <option value="RESOLVED">RESOLVED</option>
                      <option value="CLOSED">CLOSED</option>
                    </VybeSelect>
                  </div>
                  <VybeButton
                    type="submit"
                    variant="primary"
                    size="sm"
                    icon={Send}
                    loading={replySending}
                    disabled={!replyText.trim()}
                  >
                    Send Staff Reply
                  </VybeButton>
                </div>
              </form>
            </div>
          )}
        </VybeModal>
      </div>
    );
  }

  // ------------------------------------------------------------------
  // 3. MODERATION APPEALS QUEUE
  // ------------------------------------------------------------------
  if (section === 'appeals') {
    if (!permissions.reviewAppeals) {
      return (
        <VybeEmptyState
          icon={Lock}
          title="Moderation Appeals Restricted"
          subtitle="Your administrator role does not include moderation appeal review permissions."
        />
      );
    }

    const handleReviewAppeal = async (
      appeal: ModerationAppealItem,
      decision: 'UNDER_REVIEW' | 'APPROVED' | 'REJECTED'
    ) => {
      const notes = appealNotes[appeal.id]?.trim();
      const res = await reviewModerationAppealAdmin({
        appealId: appeal.id,
        decision,
        notes: notes || undefined,
      });
      if (!res.ok) {
        onShowToast(res.error || 'Appeal decision failed.', 'error');
        return;
      }
      onRecordAudit('APPEAL_REVIEW', appeal.id, `${decision} ${appeal.targetType} appeal`);
      onShowToast(
        decision === 'APPROVED'
          ? 'Appeal approved and target automatically restored.'
          : `Appeal marked ${decision}.`,
        'success'
      );
      await loadData();
      onQueueCountsChanged?.();
    };

    return (
      <div className="space-y-4 animate-fade-in">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex flex-wrap gap-1.5">
            {(['PENDING', 'APPROVED', 'REJECTED', 'ALL'] as const).map(st => (
              <button
                key={st}
                type="button"
                onClick={() => setAppealFilter(st)}
                className={`px-3 py-1.5 rounded-xl text-xs font-semibold border transition-colors ${
                  appealFilter === st
                    ? 'bg-[var(--vybe-accent)] text-white keep-white border-transparent'
                    : 'bg-[var(--vybe-surface)] border-[var(--vybe-border)] text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)]'
                }`}
              >
                {st === 'PENDING' ? 'Pending Review' : st}
              </button>
            ))}
          </div>
          <VybeButton variant="ghost" size="sm" icon={RotateCcw} onClick={loadData} loading={loading}>
            Refresh
          </VybeButton>
        </div>

        {filteredAppeals.length === 0 ? (
          <VybeEmptyState
            icon={Scale}
            title="No Pending Appeals"
            subtitle="Account and content appeals submitted by users appear here."
          />
        ) : (
          <div className="space-y-3">
            {filteredAppeals.map(appeal => (
              <VybeCard key={appeal.id} padding="md" className="space-y-3">
                <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                  <div className="flex items-center gap-2.5 min-w-0">
                    <VybeAvatar
                      src={appeal.avatarUrl}
                      name={appeal.displayName || appeal.username || 'User'}
                      username={appeal.username}
                      size={36}
                      className="w-9 h-9 border border-[var(--vybe-border)] shrink-0"
                    />
                    <div className="min-w-0">
                      <div className="flex items-center gap-2 flex-wrap">
                        <span className="font-bold text-sm text-[var(--vybe-text)]">
                          @{appeal.username || appeal.userId.slice(0, 8)}
                        </span>
                        <VybeStatusChip tone="info">{appeal.targetType} APPEAL</VybeStatusChip>
                        <VybeStatusChip
                          tone={
                            appeal.status === 'APPROVED'
                              ? 'success'
                              : appeal.status === 'REJECTED'
                                ? 'danger'
                                : 'warning'
                          }
                        >
                          {appeal.status.replace(/_/g, ' ')}
                        </VybeStatusChip>
                        {appeal.isBanned && <VybeStatusChip tone="danger">Currently Banned</VybeStatusChip>}
                        {appeal.isSuspended && <VybeStatusChip tone="warning">Currently Suspended</VybeStatusChip>}
                      </div>
                      <p className="text-[11px] font-mono text-[var(--vybe-text-muted)] truncate">
                        Target ID: {appeal.targetId}
                      </p>
                    </div>
                  </div>
                  <span className="text-[11px] font-mono text-[var(--vybe-text-muted)] shrink-0">
                    {new Date(appeal.createdAt).toLocaleString()}
                  </span>
                </div>

                <div className="p-3 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs space-y-1">
                  <p className="text-[var(--vybe-text)] whitespace-pre-wrap">{appeal.reason}</p>
                  {appeal.evidenceUrl && (
                    <a
                      href={appeal.evidenceUrl}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="inline-flex items-center gap-1 text-[11px] font-semibold text-[var(--vybe-accent)] hover:underline pt-1"
                    >
                      <span>View Supporting Evidence</span>
                      <ExternalLink className="w-3 h-3" />
                    </a>
                  )}
                </div>

                <div className="flex flex-col sm:flex-row sm:items-center gap-2 pt-2 border-t border-[var(--vybe-border)]">
                  <input
                    type="text"
                    value={appealNotes[appeal.id] ?? appeal.decisionNotes ?? ''}
                    onChange={e => setAppealNotes(prev => ({ ...prev, [appeal.id]: e.target.value }))}
                    placeholder="Decision rationale for user & audit log..."
                    className="flex-1 px-3 py-1.5 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)] focus:outline-none focus:border-[var(--vybe-accent)]"
                  />
                  <div className="flex items-center gap-2 shrink-0 flex-wrap">
                    <VybeButton
                      variant="secondary"
                      size="sm"
                      onClick={() => handleReviewAppeal(appeal, 'UNDER_REVIEW')}
                    >
                      Mark Under Review
                    </VybeButton>
                    <VybeButton
                      variant="success"
                      size="sm"
                      icon={Check}
                      onClick={() =>
                        requestConfirm({
                          title: `Approve Appeal & Auto-Restore`,
                          description: `Approving this appeal will automatically restore the ${appeal.targetType.toLowerCase()} record in Supabase.`,
                          confirmLabel: 'Approve & Restore',
                          tone: 'primary',
                          onConfirm: () => handleReviewAppeal(appeal, 'APPROVED'),
                        })
                      }
                    >
                      Approve & Restore
                    </VybeButton>
                    <VybeButton
                      variant="danger"
                      size="sm"
                      icon={X}
                      onClick={() =>
                        requestConfirm({
                          title: 'Reject Appeal',
                          description: 'Keep the current moderation action enforced and notify the user?',
                          confirmLabel: 'Reject Appeal',
                          tone: 'danger',
                          onConfirm: () => handleReviewAppeal(appeal, 'REJECTED'),
                        })
                      }
                    >
                      Reject
                    </VybeButton>
                  </div>
                </div>
              </VybeCard>
            ))}
          </div>
        )}
      </div>
    );
  }

  // ------------------------------------------------------------------
  // 4. EXPERIENCES MODERATION (UNLOAD ROOMS, POLLS, DOUBLE TAKE, STORIES, CAPSULES)
  // ------------------------------------------------------------------
  if (!permissions.moderateExperiences) {
    return (
      <VybeEmptyState
        icon={Lock}
        title="Experiences Moderation Restricted"
        subtitle="Your administrator role does not include live experiences moderation permissions."
      />
    );
  }

  const handleModerateExp = async (
    entityType: 'ROOM' | 'POLL' | 'STORY' | 'DOUBLE_TAKE',
    entityId: string,
    action: 'CLOSE' | 'DELETE',
    label: string
  ) => {
    const res = await moderateAdminExperience({ entityType, entityId, action });
    if (!res.ok) {
      onShowToast(res.error || 'Experience action failed.', 'error');
      return;
    }
    onRecordAudit('EXPERIENCE_MOD', `${entityType}:${entityId}`, `${action} ${label}`);
    onShowToast(`${action} executed on ${label}.`, 'success');
    await loadData();
  };

  const rooms = experiences?.unload?.activeRooms || [];
  const polls = experiences?.whatNext?.polls || [];
  const doubleTakes = experiences?.doubleTake?.prompts || [];
  const stories = experiences?.stories?.recentStories || [];
  const capsules = experiences?.timeCapsule?.capsules || [];

  return (
    <div className="space-y-4 animate-fade-in">
      <div className="grid grid-cols-2 sm:grid-cols-5 gap-3 text-xs">
        <VybeCard padding="sm">
          <span className="text-[10px] uppercase tracking-wider text-[var(--vybe-text-muted)] block">Unload Rooms</span>
          <span className="text-lg font-extrabold text-[var(--vybe-text)]">{experiences?.unload?.totalActiveRooms ?? 0}</span>
        </VybeCard>
        <VybeCard padding="sm">
          <span className="text-[10px] uppercase tracking-wider text-[var(--vybe-text-muted)] block">What Next Polls</span>
          <span className="text-lg font-extrabold text-[var(--vybe-text)]">{experiences?.whatNext?.totalActivePolls ?? 0}</span>
        </VybeCard>
        <VybeCard padding="sm">
          <span className="text-[10px] uppercase tracking-wider text-[var(--vybe-text-muted)] block">Double Takes</span>
          <span className="text-lg font-extrabold text-[var(--vybe-text)]">{experiences?.doubleTake?.activePromptsCount ?? 0}</span>
        </VybeCard>
        <VybeCard padding="sm">
          <span className="text-[10px] uppercase tracking-wider text-[var(--vybe-text-muted)] block">Active Stories</span>
          <span className="text-lg font-extrabold text-[var(--vybe-text)]">{experiences?.stories?.totalActiveStories ?? 0}</span>
        </VybeCard>
        <VybeCard padding="sm">
          <span className="text-[10px] uppercase tracking-wider text-[var(--vybe-text-muted)] block">Time Capsules</span>
          <span className="text-lg font-extrabold text-[var(--vybe-text)]">{experiences?.timeCapsule?.sealedCount ?? 0}</span>
        </VybeCard>
      </div>

      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap gap-1.5">
          {(
            [
              { id: 'ROOMS', label: `Unload Rooms (${rooms.length})` },
              { id: 'POLLS', label: `What Next Polls (${polls.length})` },
              { id: 'DOUBLE_TAKE', label: `Double Take (${doubleTakes.length})` },
              { id: 'STORIES', label: `Stories (${stories.length})` },
              { id: 'CAPSULES', label: `Time Capsules (${capsules.length})` },
            ] as const
          ).map(t => (
            <button
              key={t.id}
              type="button"
              onClick={() => setExpTab(t.id)}
              className={`px-3 py-1.5 rounded-xl text-xs font-semibold border transition-colors ${
                expTab === t.id
                  ? 'bg-[var(--vybe-accent)] text-white keep-white border-transparent'
                  : 'bg-[var(--vybe-surface)] border-[var(--vybe-border)] text-[var(--vybe-text-secondary)]'
              }`}
            >
              {t.label}
            </button>
          ))}
        </div>
        <VybeButton variant="ghost" size="sm" icon={RotateCcw} onClick={loadData} loading={loading}>
          Refresh
        </VybeButton>
      </div>

      {expTab === 'ROOMS' && (
        rooms.length === 0 ? (
          <VybeEmptyState icon={Radio} title="No Active Unload Rooms" subtitle="Live audio/text rooms appear here." />
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
            {rooms.map((r: any) => (
              <VybeCard key={r.id} padding="md" className="space-y-2 text-xs">
                <div className="flex items-center justify-between gap-2">
                  <span className="font-bold text-sm text-[var(--vybe-text)] truncate">{r.title || 'Unload Room'}</span>
                  <VybeStatusChip tone={r.is_active ? 'success' : 'neutral'}>
                    {r.is_active ? 'LIVE' : 'CLOSED'}
                  </VybeStatusChip>
                </div>
                <p className="text-[var(--vybe-text-secondary)]">
                  Topic: {r.topic_tag || 'General'} · Code: <code className="font-mono">{r.room_code || '—'}</code>
                </p>
                <div className="flex gap-2 pt-2 border-t border-[var(--vybe-border)]">
                  <VybeButton
                    variant="secondary"
                    size="sm"
                    onClick={() => handleModerateExp('ROOM', r.id, 'CLOSE', r.title || 'Unload Room')}
                  >
                    Close Room
                  </VybeButton>
                  <VybeButton
                    variant="danger"
                    size="sm"
                    icon={Trash2}
                    onClick={() =>
                      requestConfirm({
                        title: 'Delete Unload Room',
                        description: `Permanently delete room "${r.title || r.id}"?`,
                        confirmLabel: 'Delete Room',
                        tone: 'danger',
                        onConfirm: () => handleModerateExp('ROOM', r.id, 'DELETE', r.title || 'Unload Room'),
                      })
                    }
                  >
                    Delete
                  </VybeButton>
                </div>
              </VybeCard>
            ))}
          </div>
        )
      )}

      {expTab === 'POLLS' && (
        polls.length === 0 ? (
          <VybeEmptyState icon={BarChart2} title="No What Next Polls" subtitle="Audience polls from What Next appear here." />
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
            {polls.map((p: any) => (
              <VybeCard key={p.id} padding="md" className="space-y-2 text-xs">
                <div className="flex items-center justify-between gap-2">
                  <span className="font-bold text-sm text-[var(--vybe-text)] truncate">{p.question || p.title || 'Poll'}</span>
                  <VybeStatusChip tone={String(p.status || 'ACTIVE').toUpperCase() === 'ACTIVE' ? 'success' : 'neutral'}>
                    {p.status || 'ACTIVE'}
                  </VybeStatusChip>
                </div>
                <div className="flex gap-2 pt-2 border-t border-[var(--vybe-border)]">
                  <VybeButton
                    variant="secondary"
                    size="sm"
                    onClick={() => handleModerateExp('POLL', p.id, 'CLOSE', p.question || 'Poll')}
                  >
                    Close Poll
                  </VybeButton>
                  <VybeButton
                    variant="danger"
                    size="sm"
                    icon={Trash2}
                    onClick={() =>
                      requestConfirm({
                        title: 'Delete Poll',
                        description: 'Permanently delete this What Next audience poll?',
                        confirmLabel: 'Delete Poll',
                        tone: 'danger',
                        onConfirm: () => handleModerateExp('POLL', p.id, 'DELETE', p.question || 'Poll'),
                      })
                    }
                  >
                    Delete
                  </VybeButton>
                </div>
              </VybeCard>
            ))}
          </div>
        )
      )}

      {expTab === 'DOUBLE_TAKE' && (
        doubleTakes.length === 0 ? (
          <VybeEmptyState icon={Camera} title="No Double Take Prompts" subtitle="Active Double Take prompts appear here." />
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
            {doubleTakes.map((dt: any) => (
              <VybeCard key={dt.id} padding="md" className="space-y-2 text-xs">
                <div className="flex items-center justify-between gap-2">
                  <span className="font-bold text-[var(--vybe-text)] truncate">
                    {dt.prompt_question || 'Double Take Prompt'}
                  </span>
                  <VybeButton
                    variant="danger"
                    size="sm"
                    icon={Trash2}
                    onClick={() =>
                      requestConfirm({
                        title: 'Delete Double Take',
                        description: 'Remove this Double Take entry permanently?',
                        confirmLabel: 'Delete',
                        tone: 'danger',
                        onConfirm: () => handleModerateExp('DOUBLE_TAKE', dt.id, 'DELETE', 'Double Take'),
                      })
                    }
                  >
                    Delete
                  </VybeButton>
                </div>
              </VybeCard>
            ))}
          </div>
        )
      )}

      {expTab === 'STORIES' && (
        stories.length === 0 ? (
          <VybeEmptyState icon={Layers} title="No Active Stories" subtitle="Published Stories 2.0 items appear here." />
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
            {stories.map((st: any) => (
              <VybeCard key={st.id} padding="md" className="space-y-2 text-xs">
                <div className="flex items-center justify-between gap-2">
                  <div className="min-w-0">
                    <span className="font-bold text-[var(--vybe-text)] block truncate">
                      {st.caption || `Story (${st.media_type || 'PHOTO'})`}
                    </span>
                    <span className="text-[11px] font-mono text-[var(--vybe-text-muted)]">
                      {st.audience || 'Public'} · {st.created_at ? new Date(st.created_at).toLocaleString() : ''}
                    </span>
                  </div>
                  <VybeButton
                    variant="danger"
                    size="sm"
                    icon={Trash2}
                    onClick={() =>
                      requestConfirm({
                        title: 'Delete Story',
                        description: 'Remove this story immediately from all active feeds?',
                        confirmLabel: 'Delete Story',
                        tone: 'danger',
                        onConfirm: () => handleModerateExp('STORY', st.id, 'DELETE', 'Story'),
                      })
                    }
                  >
                    Remove
                  </VybeButton>
                </div>
              </VybeCard>
            ))}
          </div>
        )
      )}

      {expTab === 'CAPSULES' && (
        capsules.length === 0 ? (
          <VybeEmptyState icon={Clock} title="No Time Capsules" subtitle="Sealed future capsules are counted and summarized here." />
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
            {capsules.map((cap: any) => (
              <VybeCard key={cap.id} padding="md" className="space-y-1 text-xs">
                <div className="flex items-center justify-between gap-2">
                  <span className="font-bold text-[var(--vybe-text)] truncate">{cap.title || 'Time Capsule'}</span>
                  <VybeStatusChip tone={cap.is_unlocked ? 'success' : 'info'}>
                    {cap.is_unlocked ? 'Unlocked' : 'Sealed'}
                  </VybeStatusChip>
                </div>
                <p className="text-[11px] text-[var(--vybe-text-secondary)]">
                  Theme: {cap.category_theme || 'Memory'} · Unlocks {cap.unlock_at ? new Date(cap.unlock_at).toLocaleDateString() : 'scheduled'}
                </p>
              </VybeCard>
            ))}
          </div>
        )
      )}
    </div>
  );
};
