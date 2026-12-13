import { useEffect, useId, useRef, useState } from 'react';
import type { KeyboardEvent } from 'react';
import Icon from './Icon';
import { errorMessage } from '../../api/http-client';

/** Một lựa chọn trong ô tìm kiếm. data: dữ liệu gốc (VD: cả object Trường) nếu cần dùng thêm. */
export interface SearchOption<T = unknown> {
  id: number;
  label: string; // Dòng chính
  detail?: string; // Dòng phụ nhỏ bên dưới
  data?: T;
}

type Props<T> = {
  inputId?: string; // id của ô nhập (để <label htmlFor> trỏ tới)
  name?: string; // Tên field cho form (giá trị là id đang chọn)
  value: string; // id đang chọn ('' = chưa chọn)
  placeholder: string; // Chữ hiện khi chưa chọn
  search: (query: string, signal: AbortSignal) => Promise<SearchOption<T>[]>; // Tìm theo từ khóa
  load: (id: string, signal: AbortSignal) => Promise<SearchOption<T>>; // Lấy tên của id đang chọn
  onChange: (option: SearchOption<T> | null) => void; // null = bỏ chọn
  hint?: string; // Gợi ý hiện khi chưa gõ gì
  notFound?: string; // Thông báo khi không có kết quả
  // Có hàm này thì hiện nút "+ Đề xuất thêm" khi không thấy đúng tên đang gõ (tạo mục mới chờ admin duyệt)
  propose?: (text: string) => Promise<SearchOption<T>>;
};

const SEARCH_DELAY = 250; // ms chờ người dùng gõ xong mới tìm

/**
 * Ô chọn có tìm kiếm (thay cho <select> khi danh sách dài: trường, môn học...).
 * - Bấm vào ô: hiện danh sách gợi ý. Gõ chữ: tìm lại (chờ 250ms sau lần gõ cuối).
 * - Bàn phím: mũi tên lên/xuống để di chuyển, Enter để chọn, Esc để đóng.
 * - Nút × để bỏ chọn.
 * - Có propose: tìm không thấy đúng tên thì hiện nút "+ Đề xuất thêm …", bấm vào thì tạo mới và chọn luôn.
 */
export default function SearchSelect<T>({
  inputId,
  name,
  value,
  placeholder,
  search,
  load,
  onChange,
  hint = 'Gõ để tìm, không cần gõ dấu.',
  notFound = 'Không tìm thấy kết quả phù hợp.',
  propose,
}: Props<T>) {
  const autoId = useId();
  const id = inputId || autoId;
  const listId = `${id}-list`;
  const boxRef = useRef<HTMLDivElement>(null);

  const [selected, setSelected] = useState<SearchOption<T> | null>(null);
  const [query, setQuery] = useState('');
  const [open, setOpen] = useState(false);
  const [results, setResults] = useState<SearchOption<T>[]>([]);
  const [active, setActive] = useState(-1); // Dòng đang tô sáng
  const [searching, setSearching] = useState(false);
  const [error, setError] = useState('');
  const [proposing, setProposing] = useState(false); // Đang gửi đề xuất

  // 1. Lấy tên của lựa chọn hiện tại khi value đổi từ bên ngoài (VD: mở trang đã có sẵn giá trị)
  useEffect(() => {
    if (!value) {
      setSelected(null);
      return;
    }
    if (selected && String(selected.id) === value) return;
    const controller = new AbortController();
    load(value, controller.signal)
      .then(setSelected)
      .catch(() => {
        if (!controller.signal.aborted) setSelected(null);
      });
    return () => controller.abort();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [value]);

  // 2. Tìm khi đang mở và từ khóa thay đổi
  useEffect(() => {
    if (!open) return;
    const controller = new AbortController();
    setSearching(true);
    setError('');
    const timer = window.setTimeout(() => {
      search(query.trim(), controller.signal)
        .then((list) => {
          setResults(list);
          setActive(list.length ? 0 : -1);
        })
        .catch((e) => {
          if (!controller.signal.aborted) setError(errorMessage(e));
        })
        .finally(() => {
          if (!controller.signal.aborted) setSearching(false);
        });
    }, SEARCH_DELAY);
    return () => {
      window.clearTimeout(timer);
      controller.abort();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [query, open]);

  // 3. Bấm ra ngoài thì đóng
  useEffect(() => {
    if (!open) return;
    function onPointerDown(event: PointerEvent) {
      if (boxRef.current && !boxRef.current.contains(event.target as Node)) close();
    }
    document.addEventListener('pointerdown', onPointerDown);
    return () => document.removeEventListener('pointerdown', onPointerDown);
  }, [open]);

  function close() {
    setOpen(false);
    setQuery('');
  }

  function choose(option: SearchOption<T>) {
    setSelected(option);
    close();
    onChange(option);
  }

  /** Đề xuất thêm mục mới với tên đang gõ, thành công thì chọn luôn. */
  async function sendProposal() {
    if (!propose) return;
    setProposing(true);
    setError('');
    try {
      choose(await propose(query.trim()));
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setProposing(false);
    }
  }

  function clear() {
    setSelected(null);
    setQuery('');
    onChange(null);
  }

  function onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      event.preventDefault();
      if (!open) return setOpen(true);
      if (!results.length) return;
      const step = event.key === 'ArrowDown' ? 1 : -1;
      setActive((i) => (i + step + results.length) % results.length);
    } else if (event.key === 'Enter' && open && results[active]) {
      event.preventDefault(); // không gửi form
      choose(results[active]);
    } else if (event.key === 'Escape' && open) {
      event.preventDefault();
      close();
    }
  }

  // Hiện nút đề xuất khi: có hàm propose, đã gõ từ 3 ký tự, tìm xong và không có kết quả trùng đúng tên
  const typed = query.trim();
  const canPropose =
    !!propose &&
    typed.length >= 3 &&
    !searching &&
    !results.some((option) => option.label.toLowerCase() === typed.toLowerCase());

  return (
    <div className="search-select" ref={boxRef}>
      <span className="search-select-icon" aria-hidden="true">
        <Icon name="search" size={16} />
      </span>
      <input
        id={id}
        type="text"
        className="search-select-input"
        role="combobox"
        autoComplete="off"
        aria-autocomplete="list"
        aria-expanded={open}
        aria-controls={listId}
        aria-activedescendant={open && active >= 0 ? `${id}-opt-${active}` : undefined}
        placeholder={selected ? selected.label : placeholder}
        value={open ? query : (selected?.label ?? '')}
        title={selected?.label}
        onFocus={() => setOpen(true)}
        onClick={() => setOpen(true)}
        onChange={(event) => {
          setQuery(event.target.value);
          setOpen(true);
        }}
        onKeyDown={onKeyDown}
      />
      {selected && !open && (
        <button type="button" className="search-select-clear" aria-label="Bỏ chọn" onClick={clear}>
          <Icon name="close" size={14} />
        </button>
      )}
      {name && <input type="hidden" name={name} value={value} />}

      {open && (
        <div className="search-select-panel">
          <ul id={listId} role="listbox">
            {results.map((option, index) => (
              <li
                key={option.id}
                id={`${id}-opt-${index}`}
                role="option"
                aria-selected={index === active}
                className={index === active ? 'is-active' : undefined}
                onPointerDown={(event) => event.preventDefault()} // giữ focus ở ô nhập
                onClick={() => choose(option)}
                onMouseEnter={() => setActive(index)}
              >
                <strong>{option.label}</strong>
                {option.detail && <small>{option.detail}</small>}
              </li>
            ))}
          </ul>
          {searching && !results.length && <p className="search-select-note">Đang tìm…</p>}
          {error && <p className="search-select-note inline-error">{error}</p>}
          {!searching && !error && !results.length && <p className="search-select-note">{notFound}</p>}
          {!query.trim() && results.length > 0 && <p className="search-select-note">{hint}</p>}
          {canPropose && (
            <button
              type="button"
              className="search-select-propose"
              disabled={proposing}
              onPointerDown={(event) => event.preventDefault()}
              onClick={sendProposal}
            >
              <Icon name="plus" size={14} />
              {proposing ? 'Đang gửi đề xuất…' : `Đề xuất thêm “${query.trim()}”`}
              <small>Admin sẽ duyệt; bạn dùng được ngay.</small>
            </button>
          )}
        </div>
      )}
    </div>
  );
}
