/*
 * Lời chào theo buổi trong ngày ở đầu trang chủ và trang tổng quan admin.
 * Màu nền khu vực chào đổi theo buổi (class mood-morning, mood-night...).
 */

export type DayPart = 'morning' | 'noon' | 'afternoon' | 'evening' | 'night';

/** Buổi trong ngày theo giờ máy người dùng. */
export function dayPart(hour = new Date().getHours()): DayPart {
  if (hour >= 5 && hour < 11) return 'morning';
  if (hour >= 11 && hour < 13) return 'noon';
  if (hour >= 13 && hour < 17) return 'afternoon';
  if (hour >= 17 && hour < 19) return 'evening';
  return 'night';
}

const GREETING: Record<DayPart, string> = {
  morning: 'Chào buổi sáng',
  noon: 'Chào buổi trưa',
  afternoon: 'Chào buổi chiều',
  evening: 'Chào buổi tối',
  night: 'Chào buổi tối',
};

/** Lời chào theo buổi, ví dụ "Chào buổi chiều". */
export function greeting(part: DayPart): string {
  return GREETING[part];
}

/** Hình trang trí lớn ở góc khu vực chào, theo buổi. */
export function dayArt(part: DayPart): string {
  if (part === 'night') return '🌙';
  if (part === 'evening') return '🌇';
  return '☀️';
}
