import { useEffect, useState } from "react";
import { get, mutate, errorMessage } from "../../../shared/api/http-client";
import type { Account } from "../../auth/types";
import { dateLabel, roleNames, statusNames } from "../../auth/types";
import Icon from "../../../shared/components/ui/Icon";
import { AdminDialog, Avatar, LoadingRows, Notice, shortDate } from "./AdminUI";
import type { PageData } from "../../documents/types";
import type { AdminProOrder } from "../types";
import { money, orderStatusInfo } from "../types";

/* Hộp thoại xem chi tiết tài khoản, cũng dùng để xác nhận xoá mềm và hủy Pro. */

export default function UserDetails({
  id,
  mode,
  onClose,
  onSaved,
}: {
  id: number;
  mode: "detail" | "delete" | "cancelPro";
  onClose: () => void;
  onSaved: (message: string) => Promise<void>;
}) {
  const [user, setUser] = useState<Account | null>(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [orders, setOrders] = useState<PageData<AdminProOrder> | null>(null);
  const [grantPlan, setGrantPlan] = useState<"MONTHLY" | "YEARLY" | null>(null);
  const [reload, setReload] = useState(0);
  useEffect(() => {
    const controller = new AbortController();
    get<Account>(`/admin/users/${id}`, controller.signal)
      .then(setUser)
      .catch((e) => {
        if (!controller.signal.aborted) setError(errorMessage(e));
      });
    if (mode === "detail") {
      get<PageData<AdminProOrder>>(`/admin/pro/orders?userId=${id}&size=20`, controller.signal)
        .then(setOrders)
        .catch(() => setOrders(null));
    }
    return () => controller.abort();
  }, [id, mode, reload]);

  /** Admin cấp / gia hạn Pro thủ công. Đang Pro thì cộng nối tiếp vào hạn cũ. */
  async function grant(plan: "MONTHLY" | "YEARLY") {
    setBusy(true);
    setError("");
    try {
      await mutate(`/admin/users/${id}/pro`, "POST", { plan });
      setGrantPlan(null);
      setReload((n) => n + 1);
      await onSaved(plan === "YEARLY" ? "Đã cấp Pro 1 năm." : "Đã cấp Pro 1 tháng.");
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  /** Xoá mềm tài khoản (giữ dữ liệu, chỉ đổi trạng thái thành DELETED). */
  async function remove() {
    setBusy(true);
    setError("");
    try {
      await mutate(`/admin/users/${id}`, "DELETE");
      await onSaved(
        "Đã xóa mềm tài khoản. Người dùng không thể đăng nhập; dữ liệu được giữ lại.",
      );
      onClose();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  /** Hủy Pro: tài khoản mất quyền tải tài liệu Pro ngay. */
  async function cancelPro() {
    setBusy(true);
    setError("");
    try {
      await mutate(`/admin/users/${id}/pro`, "DELETE");
      await onSaved("Đã hủy Pro. Tài khoản trở về gói Thường.");
      onClose();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  const footer = (
    <>
      <button className="button secondary" disabled={busy} onClick={onClose}>
        {mode === "detail" ? "Đóng" : "Không"}
      </button>
      {mode === "delete" && (
        <button
          className="button danger"
          disabled={busy || !user || user.status === "DELETED"}
          onClick={remove}
        >
          <Icon name="trash" size={15} />
          {busy ? "Đang xử lý…" : "Xác nhận xóa mềm"}
        </button>
      )}
      {mode === "cancelPro" && (
        <button className="button danger" disabled={busy || !user || !user.pro} onClick={cancelPro}>
          <Icon name="close" size={15} />
          {busy ? "Đang xử lý…" : "Xác nhận hủy Pro"}
        </button>
      )}
    </>
  );
  return (
    <AdminDialog
      title={mode === "delete" ? "Xóa mềm tài khoản" : mode === "cancelPro" ? "Hủy Pro" : "Chi tiết người dùng"}
      onClose={onClose}
      busy={busy}
      footer={footer}
    >
      {error && <Notice tone="error">{error}</Notice>}
      {!user ? (
        !error && <LoadingRows rows={4} />
      ) : (
        <>
          <div className="adm-identity">
            <Avatar name={user.username} url={user.avatarUrl} size="lg" />
            <div>
              <h3>{user.displayName || user.username}</h3>
              <p>
                @{user.username} · ID #{user.id}
              </p>
              <div className="adm-badges">
                <span className={`adm-status ${user.status.toLowerCase()}`}>
                  {statusNames[user.status]}
                </span>
                {user.roles.map((r) => (
                  <span key={r} className={`adm-role ${r.toLowerCase()}`}>
                    {roleNames[r] || r}
                  </span>
                ))}
              </div>
            </div>
          </div>
          {mode === "detail" ? (
            <>
              <dl className="adm-dl">
                <div>
                  <dt>Email</dt>
                  <dd>{user.email}</dd>
                </div>
                <div>
                  <dt>Trường / Tổ chức</dt>
                  <dd>{user.organization?.institutionName || "Chưa chọn"}</dd>
                </div>
                <div>
                  <dt>Khoa / Chuyên ngành</dt>
                  <dd>{user.organization?.facultyName || "Chưa chọn"}</dd>
                </div>
                <div>
                  <dt>Gói tài khoản</dt>
                  <dd>{user.pro ? `Pro đến ${dateLabel(user.proUntil)}` : 'Thường'}</dd>
                </div>
                <div>
                  <dt>Ngày tham gia</dt>
                  <dd>{dateLabel(user.createdAt)}</dd>
                </div>
                <div>
                  <dt>Đăng nhập gần nhất</dt>
                  <dd>{dateLabel(user.lastLoginAt)}</dd>
                </div>
              </dl>
              <h4 className="adm-subtitle">Cấp / gia hạn Pro</h4>
              {grantPlan ? (
                <div className="adm-grant">
                  <span>
                    {user.pro ? "Gia hạn thêm" : "Cấp"} <strong>{grantPlan === "YEARLY" ? "1 năm" : "1 tháng"}</strong>{" "}
                    {user.pro ? `(nối tiếp sau ${dateLabel(user.proUntil)})` : "tính từ hôm nay"}, không thu tiền?
                  </span>
                  <button className="button primary compact" disabled={busy} onClick={() => grant(grantPlan)}>
                    {busy ? "Đang cấp…" : "Xác nhận"}
                  </button>
                  <button className="button secondary compact" disabled={busy} onClick={() => setGrantPlan(null)}>
                    Thôi
                  </button>
                </div>
              ) : (
                <div className="adm-grant">
                  <button
                    className="button secondary compact"
                    disabled={busy || user.status === "DELETED"}
                    onClick={() => setGrantPlan("MONTHLY")}
                  >
                    <Icon name="spark" size={14} />
                    {user.pro ? "Gia hạn 1 tháng" : "Cấp 1 tháng"}
                  </button>
                  <button
                    className="button secondary compact"
                    disabled={busy || user.status === "DELETED"}
                    onClick={() => setGrantPlan("YEARLY")}
                  >
                    <Icon name="spark" size={14} />
                    {user.pro ? "Gia hạn 1 năm" : "Cấp 1 năm"}
                  </button>
                </div>
              )}
              <h4 className="adm-subtitle">Lịch sử đơn Pro</h4>
              {!orders ? (
                <LoadingRows rows={2} />
              ) : !orders.content.length ? (
                <p className="adm-muted">Chưa có đơn Pro nào.</p>
              ) : (
                <ul className="adm-orders-mini">
                  {orders.content.map((order) => (
                    <li key={order.id}>
                      <div>
                        <strong>{order.label}</strong> · {money(order.amount)}
                        <small>
                          #{order.id} · {shortDate(order.createdAt)}
                          {order.bankCode ? ` · ${order.bankCode}` : ""}
                          {order.vnpTransactionNo ? ` · GD ${order.vnpTransactionNo}` : ""}
                          {order.endsAt ? ` · hạn đến ${shortDate(order.endsAt)}` : ""}
                        </small>
                      </div>
                      <span className={`adm-doc-status ${orderStatusInfo[order.status].tone}`}>
                        {orderStatusInfo[order.status].label}
                      </span>
                    </li>
                  ))}
                </ul>
              )}
              <h4 className="adm-subtitle">Giới thiệu</h4>
              <p className="adm-bio preserve-lines">
                {user.bio || "Chưa có giới thiệu."}
              </p>
            </>
          ) : mode === "cancelPro" ? (
            <div className="adm-warning">
              <Icon name="shield" size={18} />
              <p>
                Tài khoản <strong>{user.username}</strong> đang là Pro đến{" "}
                <strong>{dateLabel(user.proUntil)}</strong>. Hủy Pro thì tài khoản trở về gói Thường ngay, không tải
                được tài liệu Pro nữa. Đơn đã thanh toán còn hạn sẽ ghi là "Đã hủy" (môi trường thử nghiệm, không hoàn
                tiền).
              </p>
            </div>
          ) : (
            <div className="adm-warning">
              <Icon name="shield" size={18} />
              <p>
                Tài khoản <strong>{user.username}</strong> sẽ chuyển sang{" "}
                <strong>Đã xóa mềm</strong> và bị thu hồi đăng nhập. Hồ sơ, tài
                liệu và lịch sử được giữ lại — có thể khôi phục bằng cách sửa
                trạng thái thành Hoạt động.
              </p>
            </div>
          )}
        </>
      )}
    </AdminDialog>
  );
}
