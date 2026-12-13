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

/** Số liệu hoạt động từ GET /api/admin/users/{id}/activity. */
type UserActivity = {
  documents: number;
  publishedDocuments: number;
  pendingDocuments: number;
  downloadsReceived: number;
  downloadsMade: number;
  posts: number;
  comments: number;
  likesReceived: number;
  followers: number;
  following: number;
  savedDocuments: number;
  savedPosts: number;
  amountPaid: number;
};

/** Số ngày Pro còn lại (làm tròn lên, tối thiểu 0). */
function daysLeft(until: string | null | undefined) {
  if (!until) return 0;
  return Math.max(0, Math.ceil((new Date(until).getTime() - Date.now()) / 86_400_000));
}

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
  const [activity, setActivity] = useState<UserActivity | null>(null);
  const [activityFailed, setActivityFailed] = useState(false); // Không tải được số liệu (vd. backend cũ chưa có API)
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
      get<UserActivity>(`/admin/users/${id}/activity`, controller.signal)
        .then((data) => {
          setActivity(data);
          setActivityFailed(false);
        })
        .catch(() => {
          if (controller.signal.aborted) return;
          setActivity(null);
          setActivityFailed(true);
        });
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
      wide={mode === "detail"}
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
                @{user.username} · ID #{user.id} · {user.email}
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
                {user.pro && <span className="adm-role pro">Pro</span>}
              </div>
            </div>
          </div>
          {mode === "detail" ? (
            <>
              {/* Số liệu hoạt động */}
              <div className="adm-user-stats" aria-label="Hoạt động">
                {[
                  {
                    label: "Tài liệu đã đăng",
                    value: activity?.documents,
                    hint: activity ? `${activity.publishedDocuments} đã công bố · ${activity.pendingDocuments} chờ duyệt` : "",
                    icon: "book",
                  },
                  {
                    label: "Lượt được tải",
                    value: activity?.downloadsReceived,
                    hint: activity ? `Tự tải ${activity.downloadsMade} lượt` : "",
                    icon: "download",
                  },
                  {
                    label: "Bài viết",
                    value: activity?.posts,
                    hint: activity ? `${activity.comments} bình luận · ${activity.likesReceived} lượt thích` : "",
                    icon: "message",
                  },
                  {
                    label: "Người theo dõi",
                    value: activity?.followers,
                    hint: activity ? `Đang theo dõi ${activity.following}` : "",
                    icon: "users",
                  },
                  {
                    label: "Đã lưu",
                    value: activity ? activity.savedDocuments + activity.savedPosts : undefined,
                    hint: activity ? `${activity.savedDocuments} tài liệu · ${activity.savedPosts} bài viết` : "",
                    icon: "bookmark",
                  },
                  {
                    label: "Đã trả cho Pro",
                    value: activity ? money(activity.amountPaid) : undefined,
                    hint: orders ? `${orders.totalElements} đơn Pro` : "",
                    icon: "spark",
                  },
                ].map((s) => (
                  <div key={s.label}>
                    <span className="adm-user-stat-icon">
                      <Icon name={s.icon} size={15} />
                    </span>
                    <small>{s.label}</small>
                    <strong>
                      {s.value === undefined
                        ? activityFailed
                          ? "—"
                          : "…"
                        : typeof s.value === "number"
                          ? s.value.toLocaleString("vi-VN")
                          : s.value}
                    </strong>
                    <em>{s.hint}</em>
                  </div>
                ))}
              </div>
              {activityFailed && (
                <p className="adm-muted adm-user-stats-note">
                  Chưa tải được số liệu hoạt động. Nếu vừa cập nhật code, hãy khởi động lại backend.
                </p>
              )}

              <div className="adm-user-grid">
                {/* Thông tin hồ sơ */}
                <dl className="adm-dl adm-dl-list">
                  <div>
                    <dt>Trường / Tổ chức</dt>
                    <dd>{user.organization?.institutionName || "Chưa chọn"}</dd>
                  </div>
                  <div>
                    <dt>Ngành học</dt>
                    <dd>{user.organization?.majorName || "Chưa chọn"}</dd>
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

                {/* Gói tài khoản + cấp / gia hạn Pro */}
                <section className={`adm-plan${user.pro ? " is-pro" : ""}`} aria-label="Gói tài khoản">
                  <div className="adm-plan-head">
                    <span className="adm-plan-icon">
                      <Icon name="spark" size={18} />
                    </span>
                    <div>
                      <small>Gói tài khoản</small>
                      <strong>{user.pro ? "Pro" : "Thường"}</strong>
                    </div>
                  </div>
                  <p className="adm-plan-text">
                    {user.pro
                      ? `Hạn đến ${dateLabel(user.proUntil)} · còn ${daysLeft(user.proUntil)} ngày`
                      : "Chưa có Pro. Admin có thể cấp miễn phí."}
                  </p>
                  {grantPlan ? (
                    <div className="adm-plan-confirm">
                      <p>
                        {user.pro ? "Gia hạn thêm" : "Cấp"} <strong>{grantPlan === "YEARLY" ? "1 năm" : "1 tháng"}</strong>{" "}
                        {user.pro ? `nối tiếp sau ${dateLabel(user.proUntil)}` : "tính từ hôm nay"}, không thu tiền?
                      </p>
                      <div>
                        <button className="button secondary compact" disabled={busy} onClick={() => setGrantPlan(null)}>
                          Thôi
                        </button>
                        <button className="button primary compact" disabled={busy} onClick={() => grant(grantPlan)}>
                          {busy ? "Đang cấp…" : "Xác nhận"}
                        </button>
                      </div>
                    </div>
                  ) : (
                    <div className="adm-plan-actions">
                      <button
                        className="button secondary compact"
                        disabled={busy || user.status === "DELETED"}
                        onClick={() => setGrantPlan("MONTHLY")}
                      >
                        <Icon name="plus" size={14} />
                        {user.pro ? "Gia hạn 1 tháng" : "Cấp 1 tháng"}
                      </button>
                      <button
                        className="button primary compact"
                        disabled={busy || user.status === "DELETED"}
                        onClick={() => setGrantPlan("YEARLY")}
                      >
                        <Icon name="plus" size={14} />
                        {user.pro ? "Gia hạn 1 năm" : "Cấp 1 năm"}
                      </button>
                    </div>
                  )}
                </section>
              </div>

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
