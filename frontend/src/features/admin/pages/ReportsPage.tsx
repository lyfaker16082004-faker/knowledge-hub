import { useState } from 'react';
import { errorMessage, mutate } from '../../../shared/api/http-client';
import { useRemote } from '../../../shared/hooks/useRemote';
import Icon from '../../../shared/components/ui/Icon';
import type { PageData } from '../../documents/types';
import { reportReasons } from '../../report/ReportButton';
import {
  AdminDialog,
  Card,
  EmptyState,
  IconAction,
  LoadingRows,
  Notice,
  PageHeader,
  Pager,
  shortDate,
  useAutoClear,
} from '../components/AdminUI';

/*
 * Trang "Báo cáo vi phạm" (#admin/reports) - Sprint 5, US5.4.
 * Các báo cáo được gộp theo nội dung (1 bài nhiều người báo cáo = 1 dòng).
 * Admin có thể: ẩn nội dung, khoá tài khoản tác giả (LOCKED), làm cả hai, hoặc bỏ qua.
 */

type TargetType = 'POST' | 'COMMENT' | 'DOCUMENT';
type Action = 'HIDE' | 'LOCK_AUTHOR' | 'HIDE_AND_LOCK' | 'DISMISS';

interface ReportTarget {
  type: TargetType;
  id: number;
  title: string | null;
  excerpt: string | null;
  status: string;
  postId: number | null;
  authorId: number | null;
  authorUsername: string | null;
  authorDisplayName: string | null;
  authorStatus: string | null;
}

interface ReportEntry {
  id: number;
  reporter: string;
  reason: string;
  detail: string | null;
  createdAt: string;
}

interface ReportGroup {
  target: ReportTarget;
  reportCount: number;
  reasons: string[];
  status: string;
  resolution: Action | null;
  adminNote: string | null;
  lastReportedAt: string;
  handledAt: string | null;
  entries: ReportEntry[];
}

const statusTabs: [string, string][] = [
  ['PENDING', 'Chờ xử lý'],
  ['RESOLVED', 'Đã xử lý'],
  ['DISMISSED', 'Đã bỏ qua'],
];

const typeNames: Record<TargetType, string> = { POST: 'Bài viết', COMMENT: 'Bình luận', DOCUMENT: 'Tài liệu' };
const reasonNames = Object.fromEntries(reportReasons.map((r) => [r.value, r.label]));
const actionNames: Record<Action, string> = {
  HIDE: 'Ẩn nội dung',
  LOCK_AUTHOR: 'Khoá tài khoản tác giả',
  HIDE_AND_LOCK: 'Ẩn nội dung và khoá tác giả',
  DISMISS: 'Bỏ qua báo cáo',
};

/** Trạng thái hiển thị của nội dung (đang hiện hay đã bị ẩn). */
function contentState(t: ReportTarget): { label: string; tone: string } {
  if (t.status === 'DELETED' || t.status === 'ARCHIVED') return { label: 'Đã xoá', tone: 'slate' };
  if (t.status === 'PUBLISHED' || t.status === 'VISIBLE') return { label: 'Đang hiển thị', tone: 'green' };
  return { label: 'Đã ẩn', tone: 'amber' };
}

function targetLink(t: ReportTarget) {
  if (t.type === 'DOCUMENT') return `#document/${t.id}`;
  return `#post/${t.type === 'COMMENT' ? t.postId : t.id}`;
}

export default function ReportsPage() {
  const [status, setStatus] = useState('PENDING');
  const [type, setType] = useState('');
  const [page, setPage] = useState(0);
  const [notice, setNotice] = useState('');
  const [confirm, setConfirm] = useState<{ group: ReportGroup; action: Action } | null>(null);
  useAutoClear(notice, () => setNotice(''));

  const list = useRemote<PageData<ReportGroup>>(`/admin/reports?status=${status}&type=${type}&page=${page}&size=10`);

  return (
    <section className="adm-reports">
      <PageHeader
        kicker="KIỂM DUYỆT"
        title="Báo cáo vi phạm"
        description="Nội dung bị thành viên cắm cờ: spam, sai sự thật, không phù hợp. Ẩn nội dung hoặc khoá tài khoản vi phạm."
      />

      {notice && <Notice onClose={() => setNotice('')}>{notice}</Notice>}

      <Card>
        <div className="adm-docs-toolbar">
          <div className="adm-tabs small" role="tablist" aria-label="Lọc theo trạng thái">
            {statusTabs.map(([key, label]) => (
              <button
                role="tab"
                key={key}
                aria-selected={status === key}
                onClick={() => {
                  setStatus(key);
                  setPage(0);
                }}
              >
                {label}
              </button>
            ))}
          </div>
          <div className="adm-docs-search">
            <select
              className="adm-select"
              value={type}
              aria-label="Loại nội dung"
              onChange={(e) => {
                setType(e.target.value);
                setPage(0);
              }}
            >
              <option value="">Mọi loại nội dung</option>
              <option value="POST">Bài viết / câu hỏi</option>
              <option value="COMMENT">Bình luận</option>
              <option value="DOCUMENT">Tài liệu</option>
            </select>
            <IconAction icon="refresh" label="Làm mới" onClick={list.refresh} />
          </div>
        </div>

        {list.loading && !list.data ? (
          <LoadingRows rows={4} />
        ) : list.error ? (
          <EmptyState icon="refresh" title="Chưa tải được" text={list.error} />
        ) : !list.data?.content.length ? (
          <EmptyState
            icon="check"
            title={status === 'PENDING' ? 'Không có báo cáo nào chờ xử lý' : 'Chưa có báo cáo'}
            text={status === 'PENDING' ? 'Cộng đồng đang sạch sẽ. Báo cáo mới sẽ hiện ở đây.' : 'Danh sách trống.'}
          />
        ) : (
          <ul className="adm-report-list">
            {list.data.content.map((g) => (
              <ReportRow
                key={`${g.target.type}-${g.target.id}`}
                group={g}
                onAction={(action) => setConfirm({ group: g, action })}
              />
            ))}
          </ul>
        )}

        {list.data && list.data.totalElements > 0 && (
          <Pager
            page={page}
            totalPages={list.data.totalPages}
            total={list.data.totalElements}
            unit="nội dung bị báo cáo"
            disabled={list.loading}
            onPage={setPage}
          />
        )}
      </Card>

      <p className="adm-footnote">
        <Icon name="lock" size={14} />
        Khoá tài khoản chuyển trạng thái sang LOCKED: người dùng bị đăng xuất ngay và không đăng nhập lại được. Mở khoá
        trong mục Người dùng.
      </p>

      {confirm && (
        <ConfirmDialog
          group={confirm.group}
          action={confirm.action}
          onClose={() => setConfirm(null)}
          onDone={(message) => {
            setConfirm(null);
            setNotice(message);
            list.refresh();
          }}
        />
      )}
    </section>
  );
}

function ReportRow({ group: g, onAction }: { group: ReportGroup; onAction: (action: Action) => void }) {
  const t = g.target;
  const state = contentState(t);
  const author = t.authorDisplayName || t.authorUsername;
  const pending = g.status === 'PENDING';
  const canHide = state.label === 'Đang hiển thị';
  const canLock = !!t.authorId && t.authorStatus === 'ACTIVE';

  return (
    <li className="adm-report">
      <div className="adm-report-head">
        <span className="adm-chip">{typeNames[t.type]}</span>
        <span className={`adm-report-state k-${state.tone}`}>{state.label}</span>
        <span className="adm-report-count" title="Số lượt báo cáo">
          <Icon name="flag" size={14} />
          {g.reportCount} báo cáo
        </span>
        <span className="adm-muted">{shortDate(g.lastReportedAt)}</span>
      </div>

      <a className="adm-report-title" href={targetLink(t)} target="_blank" rel="noreferrer">
        {t.type === 'COMMENT' ? `Bình luận trong: ${t.title}` : t.title || '(Không có tiêu đề)'}
      </a>
      {t.excerpt && <p className="adm-report-excerpt">{t.excerpt}</p>}

      <div className="adm-report-meta">
        <span>
          Tác giả: <strong>{author || 'Ban biên tập'}</strong>
          {t.authorStatus === 'LOCKED' && <em className="adm-report-locked">Đã khoá</em>}
        </span>
        <span className="adm-report-reasons">
          {g.reasons.map((r) => (
            <span key={r} className={`adm-reason r-${r.toLowerCase()}`}>
              {reasonNames[r] || r}
            </span>
          ))}
        </span>
      </div>

      <details className="adm-report-entries">
        <summary>Xem {g.entries.length < g.reportCount ? `${g.entries.length} báo cáo gần nhất` : 'chi tiết báo cáo'}</summary>
        <ul>
          {g.entries.map((e) => (
            <li key={e.id}>
              <strong>@{e.reporter}</strong> · {reasonNames[e.reason] || e.reason} · {shortDate(e.createdAt)}
              {e.detail && <q>{e.detail}</q>}
            </li>
          ))}
        </ul>
      </details>

      {pending ? (
        <div className="adm-report-actions">
          <button type="button" className="button secondary compact" disabled={!canHide} onClick={() => onAction('HIDE')}>
            <Icon name="eyeOff" size={15} />
            Ẩn nội dung
          </button>
          <button type="button" className="button secondary compact danger" disabled={!canLock} onClick={() => onAction('LOCK_AUTHOR')}>
            <Icon name="lock" size={15} />
            Khoá tác giả
          </button>
          <button
            type="button"
            className="button primary compact danger"
            disabled={!canHide || !canLock}
            onClick={() => onAction('HIDE_AND_LOCK')}
          >
            <Icon name="shield" size={15} />
            Ẩn + khoá
          </button>
          <button type="button" className="button secondary compact" onClick={() => onAction('DISMISS')}>
            <Icon name="check" size={15} />
            Bỏ qua
          </button>
        </div>
      ) : (
        <p className="adm-report-result">
          <Icon name="check" size={14} />
          {g.resolution ? actionNames[g.resolution] : 'Đã xử lý'} · {shortDate(g.handledAt)}
          {g.adminNote && <> · Ghi chú: {g.adminNote}</>}
        </p>
      )}
    </li>
  );
}

function ConfirmDialog({
  group,
  action,
  onClose,
  onDone,
}: {
  group: ReportGroup;
  action: Action;
  onClose: () => void;
  onDone: (message: string) => void;
}) {
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const t = group.target;
  const locks = action === 'LOCK_AUTHOR' || action === 'HIDE_AND_LOCK';

  async function submit() {
    setBusy(true);
    setError('');
    try {
      const result = await mutate<{ message: string }>(`/admin/reports/${t.type}/${t.id}/handle`, 'POST', {
        action,
        note: note.trim() || null,
      });
      onDone(result.message);
    } catch (e) {
      setError(errorMessage(e));
      setBusy(false);
    }
  }

  return (
    <AdminDialog
      title={actionNames[action]}
      subtitle={`${typeNames[t.type]}: ${t.title || ''}`}
      onClose={onClose}
      busy={busy}
      footer={
        <>
          <button type="button" className="button secondary" onClick={onClose} disabled={busy}>
            Huỷ
          </button>
          <button
            type="button"
            className={`button primary${action === 'DISMISS' ? '' : ' danger'}`}
            onClick={submit}
            disabled={busy}
          >
            {busy ? 'Đang xử lý…' : 'Xác nhận'}
          </button>
        </>
      }
    >
      <p className="adm-muted">
        {action === 'DISMISS'
          ? `Đánh dấu ${group.reportCount} báo cáo là không vi phạm. Nội dung giữ nguyên.`
          : `${group.reportCount} báo cáo sẽ được đánh dấu đã xử lý.`}
        {locks &&
          ` Tài khoản @${t.authorUsername} sẽ chuyển sang LOCKED, bị đăng xuất khỏi mọi thiết bị và không đăng nhập được nữa.`}
      </p>
      <label className="report-detail">
        <span>Ghi chú của quản trị viên (không bắt buộc)</span>
        <textarea rows={3} maxLength={500} value={note} onChange={(e) => setNote(e.target.value)} />
      </label>
      {error && (
        <p className="report-error" role="alert">
          {error}
        </p>
      )}
    </AdminDialog>
  );
}
