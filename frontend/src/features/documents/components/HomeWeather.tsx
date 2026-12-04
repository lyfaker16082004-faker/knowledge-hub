import { useEffect, useState } from 'react';

/*
 * Lời chào theo giờ + thời tiết hiện tại ở đầu trang chủ (chỉ để trang trí).
 * - Thời tiết lấy từ Open-Meteo: miễn phí, không cần API key nên không lộ gì trên repo.
 * - Dùng toạ độ cố định của một thành phố (không xin quyền vị trí của người dùng).
 * - Lưu kết quả 30 phút trong localStorage để không gọi API mỗi lần vào trang chủ.
 * - Nếu mất mạng / API lỗi thì chỉ ẩn ô thời tiết, lời chào vẫn hiện bình thường.
 */

// Muốn đổi thành phố thì sửa ở đây (tra toạ độ trên Google Maps)
const CITY = { name: 'TP.HCM', latitude: 10.82, longitude: 106.63 };
const CACHE_KEY = 'home-weather';
const CACHE_MINUTES = 30;

export type DayPart = 'morning' | 'noon' | 'afternoon' | 'evening' | 'night';

export interface Weather {
  temperature: number;
  code: number;
}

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

/** Đổi mã thời tiết của Open-Meteo (chuẩn WMO) thành biểu tượng + chữ tiếng Việt. */
export function describeWeather(code: number, part: DayPart): { icon: string; label: string; rainy: boolean } {
  const dark = part === 'night';
  if (code === 0) return { icon: dark ? '🌙' : '☀️', label: dark ? 'Trời quang' : 'Trời nắng', rainy: false };
  if (code <= 2) return { icon: dark ? '🌙' : '🌤️', label: 'Ít mây', rainy: false };
  if (code === 3) return { icon: '☁️', label: 'Nhiều mây', rainy: false };
  if (code === 45 || code === 48) return { icon: '🌫️', label: 'Có sương mù', rainy: false };
  if (code >= 51 && code <= 57) return { icon: '🌦️', label: 'Mưa phùn', rainy: true };
  if ((code >= 61 && code <= 67) || (code >= 80 && code <= 82)) return { icon: '🌧️', label: 'Có mưa', rainy: true };
  if (code >= 95) return { icon: '⛈️', label: 'Có dông', rainy: true };
  return { icon: '🌤️', label: 'Thời tiết ổn định', rainy: false };
}

/** Đọc bản lưu tạm nếu còn hạn. */
function readCache(): Weather | null {
  try {
    const saved = JSON.parse(localStorage.getItem(CACHE_KEY) || 'null');
    if (saved && Date.now() - saved.time < CACHE_MINUTES * 60_000) return saved.weather;
  } catch {
    // localStorage bị chặn hoặc dữ liệu hỏng -> coi như chưa có
  }
  return null;
}

/** Hook lấy thời tiết hiện tại. Trả về null khi đang tải hoặc bị lỗi. */
export function useWeather(): Weather | null {
  const [weather, setWeather] = useState<Weather | null>(readCache);

  useEffect(() => {
    if (weather) return;
    const controller = new AbortController();
    const url =
      `https://api.open-meteo.com/v1/forecast?latitude=${CITY.latitude}&longitude=${CITY.longitude}` +
      '&current=temperature_2m,weather_code&timezone=Asia%2FHo_Chi_Minh';
    fetch(url, { signal: controller.signal })
      .then((res) => (res.ok ? res.json() : Promise.reject(res.status)))
      .then((data) => {
        const result: Weather = {
          temperature: Math.round(data.current.temperature_2m),
          code: data.current.weather_code,
        };
        setWeather(result);
        try {
          localStorage.setItem(CACHE_KEY, JSON.stringify({ time: Date.now(), weather: result }));
        } catch {
          // không lưu được cũng không sao
        }
      })
      .catch(() => undefined); // lỗi thì thôi, không hiện ô thời tiết
    return () => controller.abort();
  }, [weather]);

  return weather;
}

/** Ô nhỏ "☀️ 31°C · TP.HCM · Trời nắng" hiện trên lời chào. */
export function WeatherChip({ weather, part }: { weather: Weather | null; part: DayPart }) {
  if (!weather) return null;
  const info = describeWeather(weather.code, part);
  return (
    <p className="home-weather" aria-label={`Thời tiết ${CITY.name}: ${weather.temperature} độ C, ${info.label}`}>
      <span aria-hidden="true">{info.icon}</span>
      <strong>{weather.temperature}°C</strong>
      <span className="home-weather-dot" aria-hidden="true">·</span>
      {CITY.name}
      <span className="home-weather-dot" aria-hidden="true">·</span>
      {info.label}
    </p>
  );
}
