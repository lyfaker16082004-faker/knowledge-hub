/* Kiểu dữ liệu cho các trang quản trị mới: đơn Pro, danh mục, thống kê lượt tải. */

export type ProOrderStatus = 'PENDING' | 'PAID' | 'FAILED' | 'CANCELLED' | 'GRANTED';

/** Một đơn Pro (GET /admin/pro/orders). */
export interface AdminProOrder {
  id: number;
  userId: number;
  username: string;
  displayName: string | null;
  plan: 'MONTHLY' | 'YEARLY';
  label: string;
  amount: number;
  status: ProOrderStatus;
  txnRef: string;
  vnpTransactionNo: string | null;
  bankCode: string | null;
  paidAt: string | null;
  startsAt: string | null;
  endsAt: string | null;
  createdAt: string;
}

/** Số liệu Pro và doanh thu (GET /admin/pro/stats). */
export interface ProStats {
  proUsers: number;
  revenueTotal: number;
  revenueThisMonth: number;
  succeeded: number; // đơn VNPAY thành công (không tính đơn admin cấp)
  paid: number;
  failed: number;
  pending: number;
  cancelled: number;
  granted: number;
}

/** Tên và màu của từng trạng thái đơn. */
export const orderStatusInfo: Record<ProOrderStatus, { label: string; tone: string }> = {
  PAID: { label: 'Đã thanh toán', tone: 's-published' },
  PENDING: { label: 'Chờ thanh toán', tone: 's-pending' },
  FAILED: { label: 'Thất bại', tone: 's-rejected' },
  CANCELLED: { label: 'Đã hủy Pro', tone: 's-archived' },
  GRANTED: { label: 'Admin cấp', tone: 's-granted' },
};

/** 29000 -> "29.000đ" */
export function money(value: number | null | undefined) {
  return value === null || value === undefined ? '—' : `${Number(value).toLocaleString('vi-VN')}đ`;
}

export interface AdminCategory {
  id: number;
  name: string;
  slug: string;
  description: string | null;
  sortOrder: number;
  active: boolean;
  subjects: number; // Số môn học thuộc chủ đề
  documents: number;
  posts: number;
}

export interface AdminSubject {
  id: number;
  name: string;
  slug: string;
  categoryId: number | null; // Chủ đề chứa môn
  categoryName: string | null;
  documents: number;
}

export interface AdminTag {
  id: number;
  name: string;
  slug: string;
  posts: number;
  documents: number;
  total: number;
}

/** Tài liệu xem nhiều nhất (GET /admin/documents/top-views). */
export interface TopViews {
  days: number;
  total: number;
  items: {
    id: number;
    title: string;
    category: string | null;
    accessType: 'FREE' | 'PRO';
    views: number;
    uniqueViewers: number;
  }[];
}

/** Tài liệu tải nhiều nhất (GET /admin/documents/top-downloads). */
export interface TopDownloads {
  days: number;
  total: number;
  items: {
    id: number;
    title: string;
    category: string | null;
    accessType: 'FREE' | 'PRO';
    downloads: number;
    uniqueUsers: number;
  }[];
}
