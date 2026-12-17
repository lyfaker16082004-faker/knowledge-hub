import { useEffect, useState } from 'react';
import { get, mutate, errorMessage } from '../../../shared/api/http-client';
import SearchSelect from '../../../shared/components/ui/SearchSelect';
import type { SearchOption } from '../../../shared/components/ui/SearchSelect';
import { AdminDialog, Card, EmptyState, IconAction, LoadingRows, Notice, PageHeader, shortDate, useAutoClear } from '../components/AdminUI';

/*
 * Trang "Đề xuất" (#admin/proposals): trường / ngành / môn học do người dùng đề xuất, chờ duyệt.
 * - Duyệt: có thể sửa lại tên cho chuẩn trước khi duyệt.
 * - Gộp: đề xuất trùng với mục đã có (gọi tên khác) -> ai đang chọn đề xuất chuyển sang mục đó.
 * - Từ chối: xóa đề xuất, ai đang chọn thì bỏ chọn.
 */

type Kind = 'INSTITUTION' | 'MAJOR' | 'SUBJECT';

type Proposal = {
  type: Kind;
  id: number;
  name: string;
  detail: string | null; // Tỉnh (trường) hoặc chủ đề (môn học)
  proposer: string | null;
  createdAt: string;
  users: number;
  documents: number;
};

// Hộp thoại đang mở
type Action = { kind: 'approve' | 'merge' | 'reject'; item: Proposal };

const KIND_LABEL: Record<Kind, string> = { INSTITUTION: 'Trường', MAJOR: 'Ngành', SUBJECT: 'Môn học' };
// Đường dẫn API tìm mục đã có (để chọn mục gộp vào)
const SEARCH_PATH: Record<Kind, string> = { INSTITUTION: '/institutions', MAJOR: '/majors', SUBJECT: '/subjects' };

type Existing = { id: number; name: string; pending?: boolean };

export default function ProposalsPage() {
  const [items, setItems] = useState<Proposal[] | null>(null);
  const [filter, setFilter] = useState<'' | Kind>('');
  const [action, setAction] = useState<Action | null>(null);
  const [newName, setNewName] = useState(''); // Tên khi duyệt
  const [target, setTarget] = useState(''); // id mục gộp vào
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  useAutoClear(notice, () => setNotice(''));

  useEffect(() => {
    get<Proposal[]>('/admin/proposals')
      .then(setItems)
      .catch((e) => setError(errorMessage(e)));
  }, []);

  function open(kind: Action['kind'], item: Proposal) {
    setAction({ kind, item });
    setNewName(item.name);
    setTarget('');
    setError('');
  }

  /** Gửi quyết định của admin, nhận lại danh sách đề xuất còn lại. */
  async function decide() {
    if (!action) return;
    const { kind, item } = action;
    const base = `/admin/proposals/${item.type.toLowerCase()}/${item.id}`;
    setBusy(true);
    setError('');
    try {
      if (kind === 'approve') {
        setItems(await mutate<Proposal[]>(`${base}/approve`, 'POST', { name: newName.trim() }));
        setNotice(`Đã duyệt “${newName.trim() || item.name}”`);
      } else if (kind === 'merge') {
        setItems(await mutate<Proposal[]>(`${base}/merge`, 'POST', { targetId: Number(target) }));
        setNotice(`Đã gộp “${item.name}” vào mục đã có`);
      } else {
        setItems(await mutate<Proposal[]>(base, 'DELETE'));
        setNotice(`Đã từ chối “${item.name}”`);
      }
      setAction(null);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  /** Tìm mục đã duyệt cùng loại để gộp vào (bỏ các mục còn chờ duyệt). */
  function searchExisting(kind: Kind) {
    return (q: string, signal: AbortSignal) =>
      get<Existing[]>(`${SEARCH_PATH[kind]}?${new URLSearchParams({ q, limit: '20' })}`, signal).then((list) =>
        list.filter((x) => !x.pending).map((x): SearchOption => ({ id: x.id, label: x.name })),
      );
  }

  const shown = (items ?? []).filter((item) => !filter || item.type === filter);
  const count = (kind: Kind) => (items ?? []).filter((item) => item.type === kind).length;

  return (
    <>
      <PageHeader
        kicker="QUẢN LÝ"
        title="Đề xuất chờ duyệt"
        description="Trường, ngành và môn học người dùng đề xuất khi tìm không thấy. Người đề xuất dùng được ngay; người khác chỉ thấy sau khi bạn duyệt."
      />
      {notice && <Notice onClose={() => setNotice('')}>{notice}</Notice>}
      {error && !action && <Notice tone="error">{error}</Notice>}

      <div className="adm-tabs" role="tablist" aria-label="Loại đề xuất" style={{ marginBottom: 14, width: 'fit-content' }}>
        {(['', 'INSTITUTION', 'MAJOR', 'SUBJECT'] as const).map((kind) => (
          <button key={kind || 'all'} role="tab" aria-selected={filter === kind} onClick={() => setFilter(kind)}>
            {kind ? `${KIND_LABEL[kind]} (${count(kind)})` : `Tất cả (${items?.length ?? 0})`}
          </button>
        ))}
      </div>

      <Card title="Đề xuất" count={shown.length}>
        {!items ? (
          !error && <LoadingRows />
        ) : !shown.length ? (
          <EmptyState icon="check" title="Không có đề xuất nào" text="Khi người dùng đề xuất thêm, mục đó sẽ hiện ở đây." />
        ) : (
          <ul className="adm-rows">
            {shown.map((item) => (
              <li key={`${item.type}-${item.id}`}>
                <span className="adm-row-text">
                  <strong>
                    <span className="adm-chip">{KIND_LABEL[item.type]}</span> {item.name}
                  </strong>
                  <small className="adm-muted">
                    {[
                      item.detail,
                      `Đề xuất bởi ${item.proposer || 'người dùng đã xóa'}`,
                      shortDate(item.createdAt),
                      item.type !== 'SUBJECT' ? `${item.users} thành viên` : '',
                      `${item.documents} tài liệu`,
                    ]
                      .filter(Boolean)
                      .join(' · ')}
                  </small>
                </span>
                <div className="adm-row-actions">
                  <IconAction icon="check" label={`Duyệt ${item.name}`} tone="success" onClick={() => open('approve', item)} />
                  <IconAction icon="merge" label={`Gộp ${item.name} vào mục đã có`} onClick={() => open('merge', item)} />
                  <IconAction icon="trash" label={`Từ chối ${item.name}`} tone="danger" onClick={() => open('reject', item)} />
                </div>
              </li>
            ))}
          </ul>
        )}
      </Card>

      {action && (
        <AdminDialog
          title={
            action.kind === 'approve'
              ? `Duyệt ${KIND_LABEL[action.item.type].toLowerCase()}`
              : action.kind === 'merge'
                ? 'Gộp vào mục đã có'
                : 'Từ chối đề xuất'
          }
          subtitle={action.item.name}
          onClose={() => setAction(null)}
          busy={busy}
          footer={
            <>
              <button className="button secondary" disabled={busy} onClick={() => setAction(null)}>
                Hủy
              </button>
              <button
                className={action.kind === 'reject' ? 'button danger' : 'button primary'}
                disabled={busy || (action.kind === 'merge' && !target) || (action.kind === 'approve' && newName.trim().length < 3)}
                onClick={decide}
              >
                {busy ? 'Đang xử lý…' : action.kind === 'approve' ? 'Duyệt' : action.kind === 'merge' ? 'Gộp' : 'Từ chối'}
              </button>
            </>
          }
        >
          {error && <Notice tone="error">{error}</Notice>}
          {action.kind === 'approve' && (
            <label className="field">
              Tên chính thức (sửa lại nếu viết sai)
              <input value={newName} maxLength={150} onChange={(e) => setNewName(e.target.value)} autoFocus />
              {action.item.type === 'MAJOR' && <small>Sau khi duyệt, nhớ bổ sung mã ngành ở trang Trường / Ngành.</small>}
            </label>
          )}
          {action.kind === 'merge' && (
            <div className="field">
              <label htmlFor="merge-target">Chọn {KIND_LABEL[action.item.type].toLowerCase()} đã có</label>
              <SearchSelect
                inputId="merge-target"
                value={target}
                placeholder="Gõ để tìm…"
                search={searchExisting(action.item.type)}
                load={(id, signal) =>
                  get<Existing>(`${SEARCH_PATH[action.item.type]}/${id}`, signal).then((x) => ({ id: x.id, label: x.name }))
                }
                onChange={(option) => setTarget(option ? String(option.id) : '')}
              />
              <small>
                {action.item.users} thành viên và {action.item.documents} tài liệu đang dùng đề xuất này sẽ chuyển sang mục
                bạn chọn.
              </small>
            </div>
          )}
          {action.kind === 'reject' && (
            <p>
              Xóa đề xuất này. {action.item.users + action.item.documents > 0
                ? `${action.item.users} thành viên và ${action.item.documents} tài liệu đang dùng sẽ bị bỏ chọn mục này.`
                : 'Chưa ai dùng đề xuất này.'}
            </p>
          )}
        </AdminDialog>
      )}
    </>
  );
}
