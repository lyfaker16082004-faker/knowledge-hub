/* Điểm bắt đầu của ứng dụng React: gắn <App /> vào thẻ #root trong index.html. */
import React from 'react';
import ReactDOM from 'react-dom/client';
import App from './app/App';
// Toàn bộ CSS được nạp từ một chỗ duy nhất (xem styles/index.css)
import './styles/index.css';
import { applyTheme, currentTheme } from './shared/components/ui/ThemeToggle';

// Đặt chế độ sáng / tối trước khi vẽ giao diện để không bị nháy màu
applyTheme(currentTheme());

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>,
);
