import { useId } from 'react';
import SearchSelect from '../../shared/components/ui/SearchSelect';
import type { SearchOption } from '../../shared/components/ui/SearchSelect';
import { get, mutate } from '../../shared/api/http-client';

/** Một trường đại học / công ty / tổ chức khác. */
export interface Institution {
  id: number;
  name: string;
  type: 'UNIVERSITY' | 'COMPANY' | 'OTHER';
  code?: string | null; // Mã trường (VD: BKA)
  shortName?: string | null; // Tên viết tắt, cách nhau dấu phẩy (VD: "HUST, ĐHBK Hà Nội")
  province?: string | null;
  pending?: boolean; // Người dùng đề xuất, đang chờ admin duyệt
}

/** Một ngành học, dùng chung cho mọi trường (VD: 7480201 - Công nghệ thông tin). */
export interface Major {
  id: number;
  code: string | null; // Ngành do người dùng đề xuất chưa có mã
  name: string;
  field: string | null; // Lĩnh vực
  pending?: boolean; // Đang chờ admin duyệt
}

type Props = {
  institutionId: string; // id trường đang chọn ('' = chưa chọn)
  majorId: string; // id ngành đang chọn ('' = chưa chọn)
  emptyLabel?: string; // Chữ hiện trong ô Trường khi chưa chọn
  majorEmptyLabel?: string; // Chữ hiện trong ô Ngành khi chưa chọn
  allowPropose?: boolean; // Cho đề xuất thêm trường / ngành chưa có (cần đăng nhập)
  onChange: (institution: string, major: string) => void;
};

/** Trường -> lựa chọn của ô tìm kiếm. Dòng phụ: mã · tên viết tắt · tỉnh. */
function schoolOption(s: Institution): SearchOption {
  const alias = s.shortName?.split(',')[0]?.trim();
  const pending = s.pending ? 'Chờ admin duyệt' : '';
  const detail =
    s.type === 'OTHER' ? 'Người đi làm / tự do' : [pending, s.code, alias, s.province].filter(Boolean).join(' · ');
  return { id: s.id, label: s.name, detail };
}

/** Ngành -> lựa chọn của ô tìm kiếm. Dòng phụ: mã ngành · lĩnh vực. */
function majorOption(m: Major): SearchOption {
  const pending = m.pending ? 'Chờ admin duyệt' : '';
  return { id: m.id, label: m.name, detail: [pending, m.code, m.field].filter(Boolean).join(' · ') };
}

const query = (q: string) => new URLSearchParams({ q, limit: '20' });

/**
 * Hai ô tìm kiếm liền nhau: Trường / Tổ chức và Ngành học.
 * - Trường: gõ tên, tên viết tắt (HUST, NEU...), mã trường (BKA) hoặc tỉnh.
 * - Ngành: dùng chung cho mọi trường, gõ tên ngành hoặc mã ngành (VD 7480201).
 * Hai ô độc lập: có thể chỉ chọn trường, chỉ chọn ngành, hoặc cả hai.
 */
export default function InstitutionPicker({
  institutionId,
  majorId,
  onChange,
  emptyLabel = 'Chưa chọn — xem toàn bộ thư viện',
  majorEmptyLabel = 'Chưa chọn ngành',
  allowPropose = false,
}: Props) {
  const id = useId();

  return (
    <div className="organization-picker">
      <div className="field">
        <label htmlFor={`${id}-institution`}>Trường / Tổ chức</label>
        <SearchSelect
          inputId={`${id}-institution`}
          name="institutionId"
          value={institutionId}
          placeholder={emptyLabel}
          search={(q, signal) =>
            get<Institution[]>(`/institutions?${query(q)}`, signal).then((list) => list.map(schoolOption))
          }
          load={(value, signal) => get<Institution>(`/institutions/${value}`, signal).then(schoolOption)}
          onChange={(option) => onChange(option ? String(option.id) : '', majorId)}
          hint="Gõ tên, tên viết tắt (HUST, NEU, UIT) hoặc mã trường, không cần gõ dấu."
          notFound="Không tìm thấy trường. Thử tên viết tắt hoặc mã trường, hoặc chọn “Khác”."
          propose={
            allowPropose
              ? (name) =>
                  mutate<Institution>('/proposals/institutions', 'POST', { name }).then(schoolOption)
              : undefined
          }
        />
      </div>

      <div className="field">
        <label htmlFor={`${id}-major`}>Ngành học</label>
        <SearchSelect
          inputId={`${id}-major`}
          name="majorId"
          value={majorId}
          placeholder={majorEmptyLabel}
          search={(q, signal) => get<Major[]>(`/majors?${query(q)}`, signal).then((list) => list.map(majorOption))}
          load={(value, signal) => get<Major>(`/majors/${value}`, signal).then(majorOption)}
          onChange={(option) => onChange(institutionId, option ? String(option.id) : '')}
          hint="Gõ tên ngành hoặc mã ngành (VD: 7480201), không cần gõ dấu."
          notFound="Không tìm thấy ngành học."
          propose={
            allowPropose ? (name) => mutate<Major>('/proposals/majors', 'POST', { name }).then(majorOption) : undefined
          }
        />
      </div>
    </div>
  );
}
