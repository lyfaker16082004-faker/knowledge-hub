import { useEffect, useRef, useState } from "react";

/*
 * Biểu đồ nhỏ cho trang Tổng quan, vẽ bằng SVG thuần (không dùng thư viện):
 * - TrendChart: đường theo ngày, nhiều chuỗi chung một trục, rê chuột xem số liệu từng ngày.
 * - ColumnChart: cột theo tháng (một chuỗi).
 * - BarList: thanh ngang xếp hạng (chủ đề, trường...).
 * Màu lấy từ biến CSS --chart-1..4 (admin-extra.css), có bản cho giao diện tối.
 */

export type Series = { key: string; label: string; color: string; values: number[] };

/** Theo dõi bề rộng thật của khung để SVG vẽ đúng tỉ lệ (chữ không bị kéo giãn). */
function useWidth() {
  const ref = useRef<HTMLDivElement>(null);
  const [width, setWidth] = useState(0);
  useEffect(() => {
    const el = ref.current;
    if (!el) return;
    const observer = new ResizeObserver(([entry]) => setWidth(Math.floor(entry.contentRect.width)));
    observer.observe(el);
    return () => observer.disconnect();
  }, []);
  return { ref, width };
}

/** Làm tròn giá trị lớn nhất lên số "đẹp" để chia trục (1, 2, 5 x 10^n). */
function niceMax(value: number) {
  if (value <= 4) return 4;
  const step = 10 ** Math.floor(Math.log10(value / 4));
  for (const m of [1, 2, 2.5, 5, 10]) {
    if (m * step * 4 >= value) return m * step * 4;
  }
  return value;
}

const shortDay = (iso: string) => `${iso.slice(8, 10)}/${iso.slice(5, 7)}`;
const number = (n: number) => n.toLocaleString("vi-VN");

/** Biểu đồ đường theo ngày. Bấm chú thích để ẩn/hiện từng chuỗi. */
export function TrendChart({ days, series, height = 240 }: { days: string[]; series: Series[]; height?: number }) {
  const { ref, width } = useWidth();
  const [hidden, setHidden] = useState<string[]>([]);
  const [hover, setHover] = useState<number | null>(null);
  const shown = series.filter((s) => !hidden.includes(s.key));
  const max = niceMax(Math.max(0, ...shown.flatMap((s) => s.values)));
  const pad = { left: 34, right: 12, top: 12, bottom: 26 };
  const plotW = Math.max(0, width - pad.left - pad.right);
  const plotH = height - pad.top - pad.bottom;
  const n = days.length;
  const x = (i: number) => pad.left + (n > 1 ? (i * plotW) / (n - 1) : plotW / 2);
  const y = (v: number) => pad.top + plotH - (v / max) * plotH;
  const ticks = [0, 1, 2, 3, 4].map((t) => (max / 4) * t);
  const labelEvery = Math.max(1, Math.ceil(n / Math.max(2, Math.floor(plotW / 64))));

  function move(e: React.MouseEvent<SVGRectElement>) {
    const box = e.currentTarget.getBoundingClientRect();
    const i = Math.round(((e.clientX - box.left) / box.width) * (n - 1));
    setHover(Math.min(n - 1, Math.max(0, i)));
  }

  return (
    <div className="adm-chart">
      <div className="adm-chart-legend" role="group" aria-label="Chọn chuỗi số liệu">
        {series.map((s) => {
          const on = !hidden.includes(s.key);
          return (
            <button
              type="button"
              key={s.key}
              aria-pressed={on}
              className={on ? "" : "is-off"}
              onClick={() => setHidden((h) => (on ? [...h, s.key] : h.filter((k) => k !== s.key)))}
            >
              <i style={{ background: s.color }} />
              {s.label}
              <b>{number(s.values.reduce((a, b) => a + b, 0))}</b>
            </button>
          );
        })}
      </div>
      <div className="adm-chart-plot" ref={ref} style={{ height }}>
        {width > 0 && (
          <svg width={width} height={height} role="img" aria-label="Biểu đồ hoạt động theo ngày">
            {ticks.map((t) => (
              <g key={t}>
                <line className="adm-chart-grid" x1={pad.left} x2={width - pad.right} y1={y(t)} y2={y(t)} />
                <text className="adm-chart-axis" x={pad.left - 8} y={y(t)} dy="0.32em" textAnchor="end">
                  {number(t)}
                </text>
              </g>
            ))}
            {days.map((d, i) =>
              i % labelEvery === 0 || i === n - 1 ? (
                (i === n - 1 || n - 1 - i >= labelEvery * 0.75) && (
                  <text key={d} className="adm-chart-axis" x={x(i)} y={height - 6} textAnchor="middle">
                    {shortDay(d)}
                  </text>
                )
              ) : null,
            )}
            {hover !== null && (
              <line className="adm-chart-cross" x1={x(hover)} x2={x(hover)} y1={pad.top} y2={pad.top + plotH} />
            )}
            {shown.map((s) => (
              <polyline
                key={s.key}
                className="adm-chart-line"
                style={{ stroke: s.color }}
                points={s.values.map((v, i) => `${x(i)},${y(v)}`).join(" ")}
              />
            ))}
            {hover !== null &&
              shown.map((s) => (
                <circle key={s.key} className="adm-chart-dot" cx={x(hover)} cy={y(s.values[hover])} r={4} style={{ fill: s.color }} />
              ))}
            <rect
              x={pad.left}
              y={pad.top}
              width={plotW}
              height={plotH}
              fill="transparent"
              onMouseMove={move}
              onMouseLeave={() => setHover(null)}
            />
          </svg>
        )}
        {hover !== null && shown.length > 0 && (
          <div
            className="adm-chart-tip"
            style={{
              left: Math.min(Math.max(x(hover), 80), width - 80),
              top: pad.top,
            }}
          >
            <strong>{new Date(days[hover]).toLocaleDateString("vi-VN", { weekday: "short", day: "numeric", month: "numeric" })}</strong>
            {shown.map((s) => (
              <span key={s.key}>
                <i style={{ background: s.color }} />
                {s.label}
                <b>{number(s.values[hover])}</b>
              </span>
            ))}
          </div>
        )}
      </div>
      <table className="sr-only">
        <caption>Số liệu theo ngày</caption>
        <thead>
          <tr>
            <th>Ngày</th>
            {series.map((s) => (
              <th key={s.key}>{s.label}</th>
            ))}
          </tr>
        </thead>
        <tbody>
          {days.map((d, i) => (
            <tr key={d}>
              <td>{d}</td>
              {series.map((s) => (
                <td key={s.key}>{s.values[i]}</td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

/** Biểu đồ cột (một chuỗi), rê chuột vào cột để xem giá trị. */
export function ColumnChart({
  points,
  format = number,
  height = 200,
  label,
}: {
  points: { label: string; value: number }[];
  format?: (n: number) => string;
  height?: number;
  label: string;
}) {
  const { ref, width } = useWidth();
  const [hover, setHover] = useState<number | null>(null);
  const max = niceMax(Math.max(0, ...points.map((p) => p.value)));
  const pad = { left: 8, right: 8, top: 26, bottom: 24 };
  const plotW = Math.max(0, width - pad.left - pad.right);
  const plotH = height - pad.top - pad.bottom;
  const slot = points.length ? plotW / points.length : 0;
  const barW = Math.min(44, slot * 0.6);
  const base = pad.top + plotH;

  return (
    <div className="adm-chart-plot" ref={ref} style={{ height }}>
      {width > 0 && (
        <svg width={width} height={height} role="img" aria-label={label}>
          <line className="adm-chart-base" x1={pad.left} x2={width - pad.right} y1={base} y2={base} />
          {points.map((p, i) => {
            const h = p.value > 0 ? Math.max(4, (p.value / max) * plotH) : 0;
            const cx = pad.left + slot * i + slot / 2;
            const r = Math.min(4, h / 2);
            return (
              <g key={p.label} onMouseEnter={() => setHover(i)} onMouseLeave={() => setHover(null)}>
                <rect x={cx - slot / 2} y={pad.top} width={slot} height={plotH + pad.bottom} fill="transparent" />
                {h > 0 && (
                  <path
                    className={`adm-chart-col${hover === i ? " is-hover" : ""}`}
                    d={`M${cx - barW / 2},${base} V${base - h + r} Q${cx - barW / 2},${base - h} ${cx - barW / 2 + r},${base - h} H${cx + barW / 2 - r} Q${cx + barW / 2},${base - h} ${cx + barW / 2},${base - h + r} V${base} Z`}
                  />
                )}
                {hover === i && (
                  <text className="adm-chart-value" x={cx} y={base - h - 8} textAnchor="middle">
                    {format(p.value)}
                  </text>
                )}
                <text className="adm-chart-axis" x={cx} y={height - 6} textAnchor="middle">
                  {`Th ${Number(p.label.slice(5, 7))}`}
                </text>
              </g>
            );
          })}
        </svg>
      )}
      <table className="sr-only">
        <caption>{label}</caption>
        <tbody>
          {points.map((p) => (
            <tr key={p.label}>
              <td>{p.label}</td>
              <td>{format(p.value)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

/** Danh sách thanh ngang xếp hạng (HTML), số liệu ghi ở cuối mỗi dòng. */
export function BarList({ items, unit }: { items: { label: string; value: number }[]; unit: string }) {
  const max = Math.max(1, ...items.map((i) => i.value));
  return (
    <ul className="adm-barlist">
      {items.map((item) => (
        <li key={item.label} title={`${item.label}: ${number(item.value)} ${unit}`}>
          <span className="adm-barlist-label">{item.label}</span>
          <span className="adm-barlist-track">
            <span style={{ width: `${(item.value / max) * 100}%` }} />
          </span>
          <b>{number(item.value)}</b>
        </li>
      ))}
    </ul>
  );
}
