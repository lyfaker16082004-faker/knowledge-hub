import { useState } from 'react';
import type { Account } from '../auth/types';
import Icon from '../../shared/components/ui/Icon';
import { errorMessage, mutate } from '../../shared/api/http-client';
import { AdminDialog } from '../admin/components/AdminUI';

/*
 * Nút "Báo cáo" (Sprint 5 - US5.2): người dùng cắm cờ câu hỏi spam, bình luận
 * hoặc tài liệu sai sự thật để gửi lên Ban quản trị.
 */

export type ReportTargetType = 'POST' | 'COMMENT' | 'DOCUMENT';

export const reportReasons: { value: string; label: string; hint: string }[] = [
  { value: 'SPAM', label: 'Spam / quảng cáo', hint: 'Nội dung lặp lại, rác hoặc quảng cáo' },
  { value: 'FALSE_INFO', label: 'Thông tin sai sự thật', hint: 'Kiến thức sai, gây hiểu nhầm' },
  { value: 'INAPPROPRIATE', label: 'Nội dung không phù hợp', hint: 'Xúc phạm, phản cảm, vi phạm quy định' },
  { value: 'COPYRIGHT', label: 'Vi phạm bản quyền', hint: 'Đăng lại tài liệu không được phép' },
  { value: 'OTHER', label: 'Lý do khác', hint: 'Mô tả cụ thể ở ô bên dưới' },
];

const targetNames: Record<ReportTargetType, string> = {
  POST: 'bài viết',
  COMMENT: 'bình luận',
  DOCUMENT: 'tài liệu',
};

type Props = {
  targetType: ReportTargetType;
  targetId: number;
  user: Account | null;
  authorId?: number | null; // Ẩn nút với nội dung của chính mình
  className?: string;
  label?: string;
};

export default function ReportButton({ targetType, targetId, user, authorId, className, label = 'Báo cáo' }: Props) {
  const [open, setOpen] = useState(false);
  const [done, setDone] = useState(false);

  if (user && authorId != null && user.id === authorId) {
    return null;
  }

  return (
    <>
      <button
        type="button"
        className={className}
        disabled={done}
        title={done ? 'Bạn đã báo cáo nội dung này' : `Báo cáo ${targetNames[targetType]} vi phạm`}
        onClick={() => {
          if (!user) {
            location.hash = 'login';
            return;
          }
          setOpen(true);
        }}
      >
        <Icon name="flag" size={16} />
        {done ? 'Đã báo cáo' : label}
      </button>
      {open && (
        <ReportDialog
          targetType={targetType}
          targetId={targetId}
          onClose={() => setOpen(false)}
          onSent={() => {
            setOpen(false);
            setDone(true);
          }}
        />
      )}
    </>
  );
}

function ReportDialog({
  targetType,
  targetId,
  onClose,
  onSent,
}: {
  targetType: ReportTargetType;
  targetId: number;
  onClose: () => void;
  onSent: () => void;
}) {
  const [reason, setReason] = useState('SPAM');
  const [detail, setDetail] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const needDetail = reason === 'OTHER' && !detail.trim();

  async function submit() {
    setBusy(true);
    setError('');
    try {
      await mutate('/reports', 'POST', { targetType, targetId, reason, detail: detail.trim() || null });
      onSent();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <AdminDialog
      title={`Báo cáo ${targetNames[targetType]}`}
      subtitle="Báo cáo được gửi ẩn danh tới Ban quản trị. Người đăng không biết ai đã báo cáo."
      onClose={onClose}
      busy={busy}
      footer={
        <>
          <button type="button" className="button secondary" onClick={onClose} disabled={busy}>
            Huỷ
          </button>
          <button type="button" className="button primary" onClick={submit} disabled={busy || needDetail}>
            <Icon name="flag" size={16} />
            {busy ? 'Đang gửi…' : 'Gửi báo cáo'}
          </button>
        </>
      }
    >
      <fieldset className="report-reasons">
        <legend>Nội dung này có vấn đề gì?</legend>
        {reportReasons.map((r) => (
          <label key={r.value} className={reason === r.value ? 'is-on' : ''}>
            <input
              type="radio"
              name="report-reason"
              value={r.value}
              checked={reason === r.value}
              onChange={() => setReason(r.value)}
            />
            <span>
              <strong>{r.label}</strong>
              <small>{r.hint}</small>
            </span>
          </label>
        ))}
      </fieldset>
      <label className="report-detail">
        <span>Mô tả thêm {reason === 'OTHER' ? '(bắt buộc)' : '(không bắt buộc)'}</span>
        <textarea
          rows={3}
          maxLength={500}
          value={detail}
          onChange={(e) => setDetail(e.target.value)}
          placeholder="VD: Câu trả lời sai công thức ở đoạn 2…"
        />
        <small>{detail.length}/500</small>
      </label>
      {error && (
        <p className="report-error" role="alert">
          {error}
        </p>
      )}
    </AdminDialog>
  );
}
