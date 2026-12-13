import { useState } from 'react';
import Icon from './Icon';

/*
 * Chế độ sáng / tối dùng chung cho cả trang người dùng và trang admin.
 * - Lựa chọn được lưu trong localStorage ("theme").
 * - Lần đầu vào web thì theo cài đặt sáng/tối của máy.
 * - CSS của chế độ tối nằm ở styles/theme/dark.css (áp dụng khi <html data-theme="dark">).
 */

export type Theme = 'light' | 'dark';
const KEY = 'theme';

/** Chế độ đang dùng: đã lưu thì lấy, chưa thì theo máy. */
export function currentTheme(): Theme {
  try {
    const saved = localStorage.getItem(KEY);
    if (saved === 'light' || saved === 'dark') return saved;
  } catch {
    // localStorage bị chặn -> theo máy
  }
  return window.matchMedia?.('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
}

/** Gắn chế độ lên thẻ <html> (gọi trong main.tsx trước khi vẽ để không bị nháy màu). */
export function applyTheme(theme: Theme) {
  document.documentElement.dataset.theme = theme;
}

/** Nút chuyển sáng / tối. className để mỗi bố cục tự chỉnh kiểu nút. */
export default function ThemeToggle({ className = '', size = 19 }: { className?: string; size?: number }) {
  const [theme, setTheme] = useState<Theme>(currentTheme);
  const next: Theme = theme === 'dark' ? 'light' : 'dark';
  const label = next === 'dark' ? 'Bật chế độ tối' : 'Bật chế độ sáng';

  function toggle() {
    applyTheme(next);
    setTheme(next);
    try {
      localStorage.setItem(KEY, next);
    } catch {
      // không lưu được thì lần sau theo máy
    }
  }

  return (
    <button
      type="button"
      className={`theme-toggle ${className}`}
      onClick={toggle}
      aria-label={label}
      // Khu admin tự vẽ tooltip từ data-tip; trang người dùng dùng title của trình duyệt (tránh hiện 2 tooltip)
      {...(className.includes('adm-icon-action') ? { 'data-tip': label } : { title: label })}
    >
      <Icon name={theme === 'dark' ? 'sun' : 'moon'} size={size} />
    </button>
  );
}
