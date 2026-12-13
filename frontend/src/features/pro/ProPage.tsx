import { useEffect, useState } from 'react';
import { get, mutate, errorMessage } from '../../shared/api/http-client';
import { useRemote } from '../../shared/hooks/useRemote';
import Icon from '../../shared/components/ui/Icon';
import type { Account } from '../auth/types';
import { dateLabel } from '../auth/types';

/*
 * Trang "Nâng cấp Pro" (#pro):
 * - Bảng giá 2 gói: tháng và năm
 * - Bấm "Thanh toán qua VNPAY" -> backend tạo đơn + link -> chuyển trình duyệt sang VNPAY (sandbox)
 * - Thanh toán xong VNPAY quay về backend, backend chuyển tiếp về #pro?payment=success|failed|invalid
 * - Đang Pro thì có nút Hủy Pro (hỏi lại trước khi hủy)
 * - Lịch sử các lần mua
 */

type Plan = { code: 'MONTHLY' | 'YEARLY'; label: string; months: number; price: number };

type Order = {
  id: number;
  plan: string;
  label: string;
  amount: number;
  status: 'PENDING' | 'PAID' | 'FAILED' | 'CANCELLED' | 'GRANTED';
  paidAt: string | null;
  startsAt: string | null;
  endsAt: string | null;
  createdAt: string;
};

type Props = {
  user: Account | null;
  search: string; // phần sau dấu ? trên URL, VD: "payment=success"
  onRequireLogin: () => void;
  onPaid: () => void; // Tải lại thông tin tài khoản sau khi thanh toán
};

const money = new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' });

const RESULT_TEXT: Record<string, { tone: 'notice' | 'alert'; text: string }> = {
  success: { tone: 'notice', text: 'Thanh toán thành công! Tài khoản của bạn đã lên Pro.' },
  failed: { tone: 'alert', text: 'Thanh toán chưa thành công hoặc đã bị huỷ. Bạn có thể thử lại.' },
  invalid: { tone: 'alert', text: 'Không xác thực được kết quả thanh toán. Vui lòng thử lại.' },
};

const STATUS_NAMES: Record<Order['status'], string> = {
  PENDING: 'Chờ thanh toán',
  PAID: 'Đã thanh toán',
  FAILED: 'Thất bại / huỷ',
  CANCELLED: 'Đã hủy Pro',
  GRANTED: 'Quản trị viên tặng',
};

export default function ProPage({ user, search, onRequireLogin, onPaid }: Props) {
  const plans = useRemote<Plan[]>('/pro/plans');
  const [orders, setOrders] = useState<Order[]>([]);
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');
  const [confirmCancel, setConfirmCancel] = useState(false);
  const [cancelled, setCancelled] = useState(false);
  const [ordersTick, setOrdersTick] = useState(0);

  const result = RESULT_TEXT[new URLSearchParams(search).get('payment') || ''];

  // Tải lịch sử mua (và thông tin tài khoản nếu vừa thanh toán xong)
  useEffect(() => {
    if (!user) return;
    get<Order[]>('/users/me/pro/orders')
      .then(setOrders)
      .catch(() => setOrders([]));
  }, [user?.id, ordersTick]);

  useEffect(() => {
    if (result) onPaid();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [search]);

  /** Tạo đơn rồi chuyển sang trang thanh toán VNPAY. */
  async function buy(plan: Plan) {
    if (!user) {
      onRequireLogin();
      return;
    }
    setBusy(plan.code);
    setError('');
    try {
      const link = await mutate<{ orderId: number; paymentUrl: string }>('/users/me/pro', 'POST', { plan: plan.code });
      window.location.href = link.paymentUrl;
    } catch (e) {
      setError(errorMessage(e));
      setBusy('');
    }
  }

  /** Tự hủy Pro: mất quyền tải tài liệu Pro ngay, không hoàn tiền. */
  async function cancelPro() {
    setBusy('CANCEL');
    setError('');
    try {
      await mutate('/users/me/pro', 'DELETE');
      setConfirmCancel(false);
      setCancelled(true);
      setOrdersTick((n) => n + 1);
      onPaid(); // tải lại thông tin tài khoản
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy('');
    }
  }

  const monthly = plans.data?.find((p) => p.code === 'MONTHLY');

  return (
    <>
      <div className="page-heading">
        <div>
          <span className="section-kicker">TÀI KHOẢN PRO</span>
          <h1>Nâng cấp Pro</h1>
          <p className="muted">Tài khoản thường tải tài liệu miễn phí. Tài khoản Pro tải được tất cả tài liệu Pro.</p>
        </div>
      </div>

      {result && (
        <div className={result.tone} role={result.tone === 'alert' ? 'alert' : 'status'}>
          {result.text}
        </div>
      )}
      {error && (
        <div className="alert" role="alert">
          {error}
        </div>
      )}

      {cancelled && !user?.pro && (
        <div className="notice" role="status">
          Đã hủy Pro. Tài khoản của bạn trở về gói Thường.
        </div>
      )}

      {user?.pro && (
        <div className="pro-current">
          <Icon name="spark" size={18} />
          <span>
            Bạn đang là <b>Pro</b> đến hết <b>{dateLabel(user.proUntil)}</b>. Mua thêm sẽ cộng tiếp vào hạn hiện tại.
          </span>
          {!confirmCancel ? (
            <button className="button secondary compact pro-cancel" onClick={() => setConfirmCancel(true)}>
              Hủy Pro
            </button>
          ) : (
            <span className="pro-cancel-confirm">
              <span>Hủy ngay, không hoàn tiền?</span>
              <button className="button danger compact" disabled={busy === 'CANCEL'} onClick={cancelPro}>
                {busy === 'CANCEL' ? 'Đang hủy…' : 'Xác nhận hủy'}
              </button>
              <button className="button secondary compact" disabled={busy === 'CANCEL'} onClick={() => setConfirmCancel(false)}>
                Không
              </button>
            </span>
          )}
        </div>
      )}

      <div className="pro-plans">
        {plans.loading && <span className="spinner" />}
        {plans.error && <div className="alert">{plans.error}</div>}
        {plans.data?.map((plan) => {
          const yearly = plan.code === 'YEARLY';
          // Gói năm tiết kiệm bao nhiêu so với trả 12 tháng
          const saving = yearly && monthly ? monthly.price * plan.months - plan.price : 0;
          return (
            <section key={plan.code} className={`panel pro-plan${yearly ? ' is-best' : ''}`}>
              {yearly && <span className="pro-plan-tag">Tiết kiệm {money.format(saving)}</span>}
              <h2>{plan.label}</h2>
              <p className="pro-plan-price">
                {money.format(plan.price)}
                <span>/{yearly ? 'năm' : 'tháng'}</span>
              </p>
              <ul className="pro-plan-features">
                <li><Icon name="check" size={16} />Tải tất cả tài liệu Pro</li>
                <li><Icon name="check" size={16} />Vẫn tải tài liệu miễn phí như thường</li>
                <li><Icon name="check" size={16} />Dùng {plan.months} tháng, không tự gia hạn</li>
              </ul>
              <button className="button primary full" disabled={!!busy} onClick={() => buy(plan)}>
                <Icon name="cart" size={18} />
                {busy === plan.code ? 'Đang chuyển sang VNPAY…' : 'Thanh toán qua VNPAY'}
              </button>
            </section>
          );
        })}
      </div>

      <p className="muted small pro-sandbox-note">
        Đang dùng môi trường thử nghiệm (sandbox) của VNPAY: không trừ tiền thật. Trên trang VNPAY chọn ngân hàng NCB và
        dùng thẻ test VNPAY cung cấp.
      </p>

      {user && orders.length > 0 && (
        <section className="panel">
          <div className="panel-title">
            <Icon name="clock" />
            <h2>Lịch sử mua Pro</h2>
          </div>
          <div className="pro-orders">
            {orders.map((order) => (
              <div key={order.id} className="pro-order">
                <div>
                  <b>{order.label}</b>
                  <span className="muted small">{dateLabel(order.createdAt)}</span>
                </div>
                <span>{money.format(order.amount)}</span>
                <span className={`pro-status is-${order.status.toLowerCase()}`}>{STATUS_NAMES[order.status]}</span>
                <span className="muted small">
                  {order.endsAt ? `Hạn: ${dateLabel(order.startsAt)} → ${dateLabel(order.endsAt)}` : ''}
                </span>
              </div>
            ))}
          </div>
        </section>
      )}
    </>
  );
}
