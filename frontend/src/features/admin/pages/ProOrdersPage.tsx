import { useEffect, useState } from 'react';
import { get, errorMessage } from '../../../shared/api/http-client';
import type { PageData } from '../../documents/types';
import Icon from '../../../shared/components/ui/Icon';
import { useRemote } from '../../../shared/hooks/useRemote';
import type { AdminProOrder, ProOrderStatus, ProStats } from '../types';
import { money, orderStatusInfo } from '../types';
import { Card, EmptyState, LoadingRows, PageHeader, Pager, shortDate } from '../components/AdminUI';

/*
 * Trang "Đơn Pro" (#admin/pro): số liệu doanh thu và toàn bộ đơn mua Pro.
 * Lọc theo trạng thái, tìm theo người mua / mã đơn / mã giao dịch VNPAY.
 */

const TABS: { key: '' | ProOrderStatus; label: string; count?: keyof ProStats }[] = [
  { key: '', label: 'Tất cả' },
  { key: 'PAID', label: 'Đã thanh toán', count: 'paid' },
  { key: 'PENDING', label: 'Chờ thanh toán', count: 'pending' },
  { key: 'FAILED', label: 'Thất bại', count: 'failed' },
  { key: 'CANCELLED', label: 'Đã hủy Pro', count: 'cancelled' },
  { key: 'GRANTED', label: 'Admin cấp', count: 'granted' },
];

export default function ProOrdersPage() {
  const stats = useRemote<ProStats>('/admin/pro/stats');
  const [status, setStatus] = useState<'' | ProOrderStatus>('');
  const [draft, setDraft] = useState('');
  const [query, setQuery] = useState('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PageData<AdminProOrder> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reload, setReload] = useState(0);

  // Tìm khi đang gõ (chờ 350ms)
  useEffect(() => {
    const timer = setTimeout(() => {
      if (draft.trim() !== query) {
        setQuery(draft.trim());
        setPage(0);
      }
    }, 350);
    return () => clearTimeout(timer);
  }, [draft, query]);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError('');
    get<PageData<AdminProOrder>>(
      `/admin/pro/orders?status=${status}&q=${encodeURIComponent(query)}&page=${page}&size=10`,
      controller.signal,
    )
      .then(setData)
      .catch((e) => {
        if (!controller.signal.aborted) setError(errorMessage(e));
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [status, query, page, reload]);

  const s = stats.data;
  const kpis = [
    { label: 'Tài khoản Pro', value: s ? s.proUsers.toLocaleString('vi-VN') : '—', icon: 'spark', tone: 'violet', hint: 'Đang còn hạn' },
    { label: 'Doanh thu tháng này', value: s ? money(s.revenueThisMonth) : '—', icon: 'chart', tone: 'green', hint: 'Đơn thanh toán trong tháng' },
    { label: 'Tổng doanh thu', value: s ? money(s.revenueTotal) : '—', icon: 'download', tone: 'blue', hint: 'Từ trước tới nay' },
    {
      label: 'Đơn thành công / thất bại',
      value: s ? `${s.succeeded} / ${s.failed}` : '—',
      icon: 'check',
      tone: 'amber',
      hint: s ? `${s.pending} đơn đang chờ` : '',
    },
  ];

  return (
    <>
      <PageHeader
        kicker="PRO & THANH TOÁN"
        title="Đơn Pro"
        description="Mọi đơn mua Pro qua VNPAY và các lần admin cấp Pro. Doanh thu tính trên đơn đã thanh toán (kể cả đơn đã hủy Pro sau đó)."
        actions={
          <a className="button secondary" href="#admin/users">
            <Icon name="users" size={16} />
            Cấp Pro cho người dùng
          </a>
        }
      />

      <div className="adm-kpis compact" aria-label="Số liệu Pro">
        {kpis.map((k) => (
          <div className={`adm-kpi k-${k.tone}`} key={k.label}>
            <span className="adm-kpi-icon">
              <Icon name={k.icon} size={20} />
            </span>
            <span className="adm-kpi-body">
              <small>{k.label}</small>
              <strong>{k.value}</strong>
              <em>{k.hint}</em>
            </span>
          </div>
        ))}
      </div>

      <Card
        title="Danh sách đơn"
        count={data?.totalElements ?? '…'}
        actions={
          <>
            <div className="adm-tabs small" role="tablist" aria-label="Lọc theo trạng thái">
              {TABS.map((tab) => (
                <button
                  key={tab.key || 'all'}
                  role="tab"
                  aria-selected={status === tab.key}
                  onClick={() => {
                    setStatus(tab.key);
                    setPage(0);
                  }}
                >
                  {tab.label}
                  {tab.count && <span>{s ? s[tab.count] : '…'}</span>}
                </button>
              ))}
            </div>
            <label className="adm-search">
              <Icon name="search" size={16} />
              <input
                value={draft}
                onChange={(e) => setDraft(e.target.value)}
                maxLength={100}
                placeholder="Người mua, mã đơn, mã GD VNPAY…"
                aria-label="Tìm đơn"
              />
              {draft && (
                <button type="button" aria-label="Xóa tìm kiếm" onClick={() => setDraft('')}>
                  <Icon name="close" size={14} />
                </button>
              )}
            </label>
          </>
        }
      >
        {error ? (
          <EmptyState
            icon="refresh"
            title="Chưa tải được danh sách đơn"
            text={error}
            action={
              <button className="button secondary compact" onClick={() => setReload((n) => n + 1)}>
                Thử lại
              </button>
            }
          />
        ) : loading && !data ? (
          <LoadingRows />
        ) : !data?.content.length ? (
          <EmptyState
            icon={query ? 'search' : 'spark'}
            title={query ? 'Không tìm thấy đơn' : 'Chưa có đơn nào'}
            text={query ? `Không có đơn khớp “${query}”.` : 'Khi thành viên mua Pro qua VNPAY, đơn sẽ hiện ở đây.'}
          />
        ) : (
          <div className={`adm-table-wrap${loading ? ' is-loading' : ''}`}>
            <table className="adm-table">
              <caption className="sr-only">Danh sách đơn Pro</caption>
              <thead>
                <tr>
                  <th>Đơn</th>
                  <th>Người mua</th>
                  <th>Gói</th>
                  <th>Số tiền</th>
                  <th>Trạng thái</th>
                  <th>Mã GD VNPAY</th>
                  <th>Ngân hàng</th>
                  <th>Hạn Pro</th>
                </tr>
              </thead>
              <tbody>
                {data.content.map((order) => {
                  const info = orderStatusInfo[order.status];
                  return (
                    <tr key={order.id}>
                      <td data-label="Đơn">
                        <span className="adm-cell-stack">
                          <span className="adm-mono">#{order.id}</span>
                          <small title={order.txnRef}>{shortDate(order.createdAt)}</small>
                        </span>
                      </td>
                      <td data-label="Người mua">
                        <span className="adm-cell-stack">
                          <strong>{order.displayName || order.username}</strong>
                          <small>@{order.username}</small>
                        </span>
                      </td>
                      <td data-label="Gói">{order.label}</td>
                      <td data-label="Số tiền">{money(order.amount)}</td>
                      <td data-label="Trạng thái">
                        <span className={`adm-doc-status ${info.tone}`}>{info.label}</span>
                      </td>
                      <td data-label="Mã GD VNPAY" className="adm-mono">
                        {order.vnpTransactionNo || <span className="adm-muted">—</span>}
                      </td>
                      <td data-label="Ngân hàng">{order.bankCode || <span className="adm-muted">—</span>}</td>
                      <td data-label="Hạn Pro" className="adm-muted">
                        {order.endsAt ? `${shortDate(order.startsAt)} → ${shortDate(order.endsAt)}` : '—'}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
        {data && data.totalElements > 0 && (
          <Pager page={page} totalPages={data.totalPages} total={data.totalElements} unit="đơn" disabled={loading} onPage={setPage} />
        )}
      </Card>
    </>
  );
}
