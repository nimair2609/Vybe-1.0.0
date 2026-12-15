import React, { useState, useEffect } from 'react';
import { Flag, X, ShieldCheck, AlertCircle, CheckCircle2, Loader2 } from 'lucide-react';
import {
  REPORT_CATEGORY_OPTIONS,
  ReportCategory,
  ReportTargetType
} from '../types';
import { VybeButton } from './VybeDesignSystem';

export interface ReportModalProps {
  open: boolean;
  targetType: ReportTargetType;
  targetId: string;
  targetLabel?: string;
  onClose: () => void;
  onSubmit: (params: {
    targetType: ReportTargetType;
    targetId: string;
    category: ReportCategory;
    reason: string;
    details: string;
  }) => Promise<{ ok: boolean; error?: string }>;
}

export const ReportModal: React.FC<ReportModalProps> = ({
  open,
  targetType,
  targetId,
  targetLabel,
  onClose,
  onSubmit
}) => {
  const [selectedCategory, setSelectedCategory] = useState<ReportCategory>('SPAM');
  const [details, setDetails] = useState('');
  const [isConfirmStep, setIsConfirmStep] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [submitted, setSubmitted] = useState(false);

  useEffect(() => {
    if (open) {
      setSelectedCategory('SPAM');
      setDetails('');
      setIsConfirmStep(false);
      setSubmitting(false);
      setError(null);
      setSubmitted(false);
    }
  }, [open, targetType, targetId]);

  if (!open) return null;

  const chosenOption =
    REPORT_CATEGORY_OPTIONS.find(c => c.id === selectedCategory) || REPORT_CATEGORY_OPTIONS[0];

  const handleConfirmSubmit = async () => {
    if (submitting) return;
    setSubmitting(true);
    setError(null);
    try {
      const res = await onSubmit({
        targetType,
        targetId,
        category: selectedCategory,
        reason: chosenOption.label,
        details: details.trim()
      });
      if (!res.ok) {
        setError(res.error || 'Unable to submit report right now.');
        setIsConfirmStep(false);
      } else {
        setSubmitted(true);
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div
      className="fixed inset-0 z-[90] flex items-center justify-center p-4 bg-black/80 backdrop-blur-md animate-fade-in"
      onClick={() => !submitting && onClose()}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="vybe-report-modal-title"
        onClick={e => e.stopPropagation()}
        className="w-full max-w-md max-h-[90vh] overflow-y-auto no-scrollbar rounded-3xl bg-[var(--vybe-surface)] border border-[var(--vybe-border)] shadow-2xl p-5 space-y-4 text-[var(--vybe-text)]"
      >
        <div className="flex items-start justify-between gap-3 pb-3 border-b border-[var(--vybe-border)]">
          <div className="flex items-center gap-2.5">
            <div className="w-10 h-10 rounded-2xl bg-red-500/12 border border-red-500/25 text-red-500 flex items-center justify-center shrink-0">
              <Flag className="w-5 h-5" />
            </div>
            <div>
              <h2 id="vybe-report-modal-title" className="text-sm font-extrabold">
                Report {targetType.charAt(0) + targetType.slice(1).toLowerCase()}
              </h2>
              <p className="text-[11px] text-[var(--vybe-text-secondary)] truncate max-w-[260px]">
                {targetLabel ? `Target: ${targetLabel}` : 'Confidential safety review'}
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => !submitting && onClose()}
            aria-label="Close report dialog"
            className="min-w-[40px] min-h-[40px] rounded-full flex items-center justify-center text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)] hover:bg-[var(--vybe-elevated)]"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {submitted ? (
          <div className="py-6 text-center space-y-3">
            <CheckCircle2 className="w-10 h-10 text-emerald-500 mx-auto" />
            <h3 className="text-sm font-bold">Report Submitted</h3>
            <p className="text-xs text-[var(--vybe-text-secondary)] leading-relaxed">
              Thank you for helping keep VYBE safe. Your report is confidential and queued for human moderation review.
            </p>
            <VybeButton variant="primary" className="w-full" onClick={onClose}>
              Done
            </VybeButton>
          </div>
        ) : (
          <>
            {error && (
              <div className="p-3 rounded-xl bg-red-500/10 border border-red-500/30 text-red-400 text-xs flex items-start gap-2">
                <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
                <span>{error}</span>
              </div>
            )}

            {isConfirmStep ? (
              <div className="space-y-4">
                <div className="p-3.5 rounded-2xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] space-y-1.5">
                  <p className="text-xs font-bold text-[var(--vybe-text)]">Confirm Report Submission</p>
                  <p className="text-xs text-[var(--vybe-text-secondary)]">
                    Category: <strong className="text-[var(--vybe-text)]">{chosenOption.label}</strong>
                  </p>
                  {details.trim() && (
                    <p className="text-[11px] text-[var(--vybe-text-secondary)] italic">
                      "{details.trim()}"
                    </p>
                  )}
                </div>

                <div className="p-3 rounded-xl bg-[var(--vybe-accent-soft)] border border-[var(--vybe-accent)]/25 text-[11px] text-[var(--vybe-text-secondary)] flex items-start gap-2">
                  <ShieldCheck className="w-4 h-4 text-[var(--vybe-accent)] shrink-0 mt-0.5" />
                  <span>
                    Reports remain strictly confidential. Submissions are reviewed before any enforcement action is taken.
                  </span>
                </div>

                <div className="flex items-center justify-end gap-2 pt-1">
                  <VybeButton
                    variant="secondary"
                    size="md"
                    disabled={submitting}
                    onClick={() => setIsConfirmStep(false)}
                  >
                    Back
                  </VybeButton>
                  <VybeButton
                    variant="danger"
                    size="md"
                    disabled={submitting}
                    onClick={handleConfirmSubmit}
                  >
                    {submitting ? (
                      <>
                        <Loader2 className="w-4 h-4 animate-spin" />
                        <span>Submitting...</span>
                      </>
                    ) : (
                      <span>Submit Report</span>
                    )}
                  </VybeButton>
                </div>
              </div>
            ) : (
              <div className="space-y-3">
                <p className="text-xs font-semibold text-[var(--vybe-text-secondary)]">
                  Select a reason for reporting:
                </p>
                <div className="space-y-1.5 max-h-[42vh] overflow-y-auto pr-1">
                  {REPORT_CATEGORY_OPTIONS.map(opt => {
                    const active = selectedCategory === opt.id;
                    return (
                      <button
                        key={opt.id}
                        type="button"
                        onClick={() => setSelectedCategory(opt.id)}
                        data-testid={`report_category_${opt.id.toLowerCase()}`}
                        className={`w-full text-left px-3.5 py-2.5 rounded-xl border transition-colors min-h-[48px] ${
                          active
                            ? 'bg-[var(--vybe-accent-soft)] border-[var(--vybe-accent)] text-[var(--vybe-text)]'
                            : 'bg-[var(--vybe-elevated)] border-[var(--vybe-border)] text-[var(--vybe-text-secondary)] hover:text-[var(--vybe-text)]'
                        }`}
                      >
                        <div className="text-xs font-bold text-[var(--vybe-text)]">{opt.label}</div>
                        <div className="text-[11px] text-[var(--vybe-text-secondary)]">{opt.description}</div>
                      </button>
                    );
                  })}
                </div>

                <div>
                  <label className="text-xs font-semibold text-[var(--vybe-text-secondary)] block mb-1">
                    Additional context (optional)
                  </label>
                  <textarea
                    rows={3}
                    maxLength={1000}
                    value={details}
                    onChange={e => setDetails(e.target.value)}
                    placeholder="Share any helpful context for moderators..."
                    className="w-full p-3 rounded-xl bg-[var(--vybe-elevated)] border border-[var(--vybe-border)] text-xs text-[var(--vybe-text)] placeholder-[var(--vybe-text-muted)] focus:outline-none focus:border-[var(--vybe-accent)] resize-none"
                  />
                </div>

                <div className="flex items-center justify-end gap-2 pt-1">
                  <VybeButton variant="secondary" size="md" onClick={onClose}>
                    Cancel
                  </VybeButton>
                  <VybeButton
                    variant="danger"
                    size="md"
                    data-testid="report_continue_button"
                    onClick={() => setIsConfirmStep(true)}
                  >
                    Continue
                  </VybeButton>
                </div>
              </div>
            )}
          </>
        )}
      </div>
    </div>
  );
};
