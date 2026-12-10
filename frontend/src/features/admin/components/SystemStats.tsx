import { useState } from 'react';
import Icon from '../../../shared/components/ui/Icon';
import { errorMessage, mutate } from '../../../shared/api/http-client';
import { useRemote } from '../../../shared/hooks/useRemote';
import type { TopDownloadItem } from '../types';
import { Card, EmptyState, LoadingRows, shortDate } from './AdminUI';

/*
 * Thống kê hệ thống trên Admin Dashboard (Sprint 5 - US5.3):
 * - Biểu đồ cột theo tháng: người dùng mới, bài đăng mới, lượt tải (3 biểu đồ nhỏ, mỗi cái 1 thang đo)
 * - Top 10 tài liệu được tải nhiều nhất trong tháng
 * - Trạng thái thuật toán gợi ý (US5.1) và nút tính lại
 */

interface MonthPoint {
  month: string; // "2026-12"
  newUsers: number;
  newPosts: number;
  downloads: number;
}

interface Overview {
  totals: { users: number; lockedUsers: number; posts: number; documents: number; downloads: number; pendingReports: number };
  thisMonth: { month: string; newUsers: number; newPosts: number; newDocuments: number; downloads: number };
  series: MonthPoint[];
  topDocuments: TopDownloadItem[];
}

interface EngineStatus {
  rows: number;
  users: number;
  computedAt: string | null;
  downloadLogs: number;
  activeUsers: number;
  running: boolean;
}

const monthLabel = (m: string) => `T${Number(m.slice(5))}`;
const fullMonth = (m: string) => `Tháng ${Number(m.slice(5))}/${m.slice(0, 4)}`;
const num = (n: number) => n.toLocaleString('vi-VN');

type Metric = { key: 'newUsers' | 'newPosts' | 'downloads'; title: string; unit: string; tone: string; total: string };

/** Biểu đồ cột nhỏ cho 1 chỉ số (1 series -> không cần chú thích, tiêu đề đã gọi tên). */
function MonthBars({ series, metric }: { series: MonthPoint[]; metric: Metric }) {
  const [hover, setHover] = useState<number | null>(null);
  const values = series.map((p) => p[metric.key]);
  const max = Math.max(1, ...values);
  const W = 260;
  const H = 120;
  const top = 18;
  const base = H - 20;
  const slot = W / series.length;
  const barW = Math.min(26, slot * 0.55);
  const last = values.length - 1;
  const shown = hover ?? last;

  return (
    <figure className={`adm-mini-chart t-${metric.tone}`}>
      <figcaption>
        <span>{metric.title}</span>
        <strong>{num(values[shown] ?? 0)}</strong>
        <small>{series[shown] ? fullMonth(series[shown].month) : ''}</small>
      </figcaption>
      <svg viewBox={`0 0 ${W} ${H}`} role="img" aria-label={`${metric.title} theo tháng: ${series.map((p, i) => `${fullMonth(p.month)} ${values[i]}`).join(', ')}`}>
        {[0.5, 1].map((f) => (
          <line key={f} className="grid" x1={0} x2={W} y1={base - (base - top) * f} y2={base - (base - top) * f} />
        ))}
        <line className="axis" x1={0} x2={W} y1={base} y2={base} />
        {series.map((p, i) => {
          const v = values[i];
          const h = v ? Math.max(4, ((base - top) * v) / max) : 0;
          const x = slot * i + (slot - barW) / 2;
          const y = base - h;
          const r = Math.min(4, h / 2, barW / 2);
          return (
            <g
              key={p.month}
              className={hover === i ? 'bar is-hover' : 'bar'}
              onMouseEnter={() => setHover(i)}
              onMouseLeave={() => setHover(null)}
              onFocus={() => setHover(i)}
              onBlur={() => setHover(null)}
              tabIndex={0}
            >
              {/* vùng bắt chuột rộng hơn cột */}
              <rect className="hit" x={slot * i} y={top - 10} width={slot} height={base - top + 10} />
              {h > 0 && (
                <path
                  className="mark"
                  d={`M${x},${base} V${y + r} Q${x},${y} ${x + r},${y} H${x + barW - r} Q${x + barW},${y} ${x + barW},${y + r} V${base} Z`}
                />
              )}
              {i === shown && v > 0 && (
                <text className="value" x={x + barW / 2} y={y - 5} textAnchor="middle">
                  {num(v)}
                </text>
              )}
              <text className="tick" x={slot * i + slot / 2} y={H - 5} textAnchor="middle">
                {monthLabel(p.month)}
              </text>
              <title>{`${fullMonth(p.month)}: ${num(v)} ${metric.unit}`}</title>
            </g>
          );
        })}
      </svg>
      <p className="adm-mini-foot">{metric.total}</p>
    </figure>
  );
}

export default function SystemStats() {
  const overview = useRemote<Overview>('/admin/stats/overview?months=6');
  const engine = useRemote<EngineStatus>('/admin/recommendations/status');
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<{ tone: 'ok' | 'error'; text: string } | null>(null);
  const o = overview.data;

  async function rebuild() {
    setBusy(true);
    setMessage(null);
    try {
      const result = await mutate<{ output: string; status: EngineStatus }>('/admin/recommendations/rebuild', 'POST');
      const lastLine = result.output.split('\n').filter(Boolean).pop() || 'Đã tính lại gợi ý';
      setMessage({ tone: 'ok', text: lastLine });
      engine.refresh();
    } catch (e) {
      setMessage({ tone: 'error', text: errorMessage(e) });
    } finally {
      setBusy(false);
    }
  }

  const metrics: Metric[] = o
    ? [
        { key: 'newUsers', title: 'Người dùng mới', unit: 'tài khoản', tone: 'violet', total: `Tổng ${num(o.totals.users)} người dùng · ${num(o.totals.lockedUsers)} bị khoá` },
        { key: 'newPosts', title: 'Bài đăng mới', unit: 'bài', tone: 'blue', total: `${num(o.totals.posts)} bài đang hiển thị` },
        { key: 'downloads', title: 'Lượt tải tài liệu', unit: 'lượt', tone: 'green', total: `Tổng ${num(o.totals.downloads)} lượt tải` },
      ]
    : [];
  const topMax = Math.max(1, ...(o?.topDocuments.map((d) => d.downloads) || [1]));
  const e = engine.data;

  return (
    <div className="adm-sys">
      <Card
        title="Thống kê hệ thống"
        count="6 tháng gần đây"
        className="adm-sys-chart"
        actions={
          o && o.totals.pendingReports > 0 ? (
            <a className="button secondary compact" href="#admin/reports">
              <Icon name="flag" size={14} />
              {o.totals.pendingReports} báo cáo chờ xử lý
            </a>
          ) : undefined
        }
      >
        {overview.loading && !o ? (
          <LoadingRows rows={3} />
        ) : overview.error ? (
          <EmptyState icon="refresh" title="Chưa tải được" text={overview.error} />
        ) : o ? (
          <>
            <div className="adm-mini-grid">
              {metrics.map((m) => (
                <MonthBars key={m.key} series={o.series} metric={m} />
              ))}
            </div>
            <details className="adm-sys-table">
              <summary>Xem dạng bảng</summary>
              <table className="adm-table">
                <thead>
                  <tr>
                    <th>Tháng</th>
                    <th>Người dùng mới</th>
                    <th>Bài đăng mới</th>
                    <th>Lượt tải</th>
                  </tr>
                </thead>
                <tbody>
                  {o.series.map((p) => (
                    <tr key={p.month}>
                      <td>{fullMonth(p.month)}</td>
                      <td>{num(p.newUsers)}</td>
                      <td>{num(p.newPosts)}</td>
                      <td>{num(p.downloads)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </details>
          </>
        ) : null}
      </Card>

      <div className="adm-sys-row">
        <Card title="Top 10 tài liệu tải nhiều nhất" count={o ? fullMonth(o.thisMonth.month) : '…'} className="adm-sys-top">
          {overview.loading && !o ? (
            <LoadingRows rows={5} />
          ) : !o?.topDocuments.length ? (
            <EmptyState icon="download" title="Chưa có lượt tải trong tháng" text="Lượt tải mới sẽ được xếp hạng ở đây." />
          ) : (
            <ol className="adm-rank">
              {o.topDocuments.map((d, i) => (
                <li key={d.id} title={`${d.title}: ${d.downloads} lượt tải, ${d.uniqueUsers} người`}>
                  <span className="adm-rank-no">{i + 1}</span>
                  <div className="adm-rank-body">
                    <a href={`#document/${d.id}`} target="_blank" rel="noreferrer">
                      {d.title}
                    </a>
                    <span className="adm-rank-track" aria-hidden="true">
                      <span style={{ width: `${(d.downloads / topMax) * 100}%` }} />
                    </span>
                    <small>
                      {d.category || 'Không rõ chủ đề'} · {d.uniqueUsers} người tải
                    </small>
                  </div>
                  <b>{num(d.downloads)}</b>
                </li>
              ))}
            </ol>
          )}
        </Card>

        <Card title="Gợi ý cá nhân hoá (AI)" className="adm-sys-ai">
          <p className="adm-muted">
            Thuật toán Python <em>Collaborative Filtering</em> phân tích log tải tài liệu, tìm người dùng có hành vi giống
            nhau và gợi ý chéo tài liệu.
          </p>
          <dl className="adm-ai-facts">
            <div>
              <dt>Log tải phân tích</dt>
              <dd>{e ? num(e.downloadLogs) : '—'}</dd>
            </div>
            <div>
              <dt>Người dùng có gợi ý</dt>
              <dd>{e ? `${num(e.users)} / ${num(e.activeUsers)}` : '—'}</dd>
            </div>
            <div>
              <dt>Số gợi ý đã lưu</dt>
              <dd>{e ? num(e.rows) : '—'}</dd>
            </div>
            <div>
              <dt>Lần tính gần nhất</dt>
              <dd>{e?.computedAt ? shortDate(e.computedAt) : 'Chưa chạy'}</dd>
            </div>
          </dl>
          <button type="button" className="button primary full" onClick={rebuild} disabled={busy || e?.running}>
            <Icon name="refresh" size={16} />
            {busy ? 'Đang chạy thuật toán…' : 'Tính lại gợi ý'}
          </button>
          {message && (
            <p className={message.tone === 'ok' ? 'adm-ai-msg' : 'adm-ai-msg is-error'} role="status">
              {message.text}
            </p>
          )}
        </Card>
      </div>
    </div>
  );
}
