import { useEffect, useState } from 'react';
import { mutate, errorMessage } from '../../../shared/api/http-client';
import { useRemote } from '../../../shared/hooks/useRemote';
import Icon from '../../../shared/components/ui/Icon';
import type { CategoryInfo, Interests } from '../types';

/*
 * Chọn chủ đề quan tâm (không bắt buộc). Dùng ở 2 nơi:
 * - variant="prompt": hộp mời chọn trên trang chủ cho người chưa có lịch sử, có nút "Bỏ qua".
 * - variant="settings": mục trong trang Cài đặt để đổi lựa chọn bất cứ lúc nào.
 * Chủ đề đã chọn được dùng làm hồ sơ ban đầu cho mục "Gợi ý cho bạn".
 */

type Props = {
  variant: 'prompt' | 'settings';
  onSaved?: () => void;
  onSkip?: () => void;
};

export default function InterestPicker({ variant, onSaved, onSkip }: Props) {
  const categories = useRemote<CategoryInfo[]>('/documents/categories');
  const current = useRemote<Interests>('/users/me/interests');
  const [selected, setSelected] = useState<number[]>([]);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');

  // Khi tải xong lựa chọn cũ thì đánh dấu sẵn
  useEffect(() => {
    if (current.data) {
      setSelected(current.data.categoryIds);
    }
  }, [current.data]);

  function toggle(id: number) {
    setMessage('');
    setSelected((list) => (list.includes(id) ? list.filter((x) => x !== id) : [...list, id]));
  }

  async function save() {
    setBusy(true);
    setError('');
    setMessage('');
    try {
      await mutate<Interests>('/users/me/interests', 'PUT', { categoryIds: selected });
      setMessage(selected.length ? 'Đã lưu chủ đề quan tâm.' : 'Đã bỏ chọn tất cả chủ đề.');
      onSaved?.();
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  }

  // Bỏ chủ đề không có tài liệu nào (VD "Khác" chỉ 1 tài liệu vẫn giữ, chỉ ẩn chủ đề trống)
  const options = (categories.data || []).filter((item) => item.count > 0);
  const prompt = variant === 'prompt';

  return (
    <div className={prompt ? 'interest-picker interest-prompt' : 'interest-picker'}>
      {prompt && (
        <div className="interest-head">
          <span className="home-step-icon" aria-hidden="true">
            <Icon name="star" size={20} />
          </span>
          <div>
            <h3>Bạn quan tâm chủ đề nào?</h3>
            <p>Chọn vài chủ đề để nhận gợi ý phù hợp ngay. Không bắt buộc – bạn có thể đổi trong Cài đặt.</p>
          </div>
        </div>
      )}

      {categories.loading || current.loading ? (
        <p className="muted small">Đang tải chủ đề…</p>
      ) : (
        <div className="interest-chips" role="group" aria-label="Chủ đề quan tâm">
          {options.map((item) => {
            const on = selected.includes(item.id);
            return (
              <button
                key={item.id}
                type="button"
                className={on ? 'interest-chip selected' : 'interest-chip'}
                aria-pressed={on}
                onClick={() => toggle(item.id)}
                disabled={busy}
              >
                {on && <Icon name="check" size={14} />}
                {item.name}
              </button>
            );
          })}
        </div>
      )}

      {error && (
        <div className="alert" role="alert">
          {error}
        </div>
      )}
      {message && (
        <p className="interest-saved" role="status">
          {message}
        </p>
      )}

      <div className="interest-actions">
        <button className="button primary" type="button" onClick={save} disabled={busy || (prompt && !selected.length)}>
          {busy ? 'Đang lưu…' : prompt ? 'Lưu và xem gợi ý' : 'Lưu chủ đề'}
        </button>
        {prompt && (
          <button className="button secondary" type="button" onClick={onSkip} disabled={busy}>
            Bỏ qua
          </button>
        )}
      </div>
    </div>
  );
}
