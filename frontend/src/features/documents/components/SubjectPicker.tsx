import SearchSelect from '../../../shared/components/ui/SearchSelect';
import type { SearchOption } from '../../../shared/components/ui/SearchSelect';
import { get, mutate } from '../../../shared/api/http-client';

/** Môn học kèm chủ đề chứa nó. */
export type Subject = {
  id: number;
  name: string;
  categoryId: number | null;
  categoryName: string | null;
  pending?: boolean; // Người dùng đề xuất, đang chờ admin duyệt
};

const toOption = (s: Subject): SearchOption<Subject> => ({
  id: s.id,
  label: s.name,
  detail: [s.pending ? 'Chờ admin duyệt' : '', s.categoryName].filter(Boolean).join(' · ') || undefined,
  data: s,
});

type Props = {
  inputId?: string;
  name?: string; // Tên field khi dùng trong form
  value: string; // id môn đang chọn ('' = chưa chọn)
  placeholder: string;
  categoryId?: string; // Chỉ tìm môn trong chủ đề này ('' = mọi chủ đề)
  allowPropose?: boolean; // Cho đề xuất môn mới (cần đăng nhập)
  proposeCategoryId?: string; // Chủ đề gắn cho môn đề xuất ('' = chưa chọn -> báo cần chọn chủ đề)
  onChange: (subjectId: string, subjectName: string, categoryId: string) => void;
};

/**
 * Ô tìm môn học (thay cho <select> vì danh sách môn có thể rất dài).
 * Gọi /subjects?q=...&limit=20, không cần gõ dấu. Mỗi môn hiện kèm chủ đề của nó.
 */
export default function SubjectPicker({
  inputId,
  name,
  value,
  placeholder,
  categoryId,
  allowPropose = false,
  proposeCategoryId = '',
  onChange,
}: Props) {
  function search(q: string, signal: AbortSignal) {
    const params = new URLSearchParams({ q, limit: '20' });
    if (categoryId) {
      params.set('categoryId', categoryId);
    }
    return get<Subject[]>(`/subjects?${params}`, signal).then((list) => list.map(toOption));
  }

  /** Đề xuất môn mới thuộc chủ đề đang chọn. */
  function propose(subjectName: string) {
    if (!proposeCategoryId) {
      return Promise.reject(new Error('Hãy chọn chủ đề bên dưới trước, rồi đề xuất môn mới.'));
    }
    return mutate<Subject>('/proposals/subjects', 'POST', {
      name: subjectName,
      categoryId: Number(proposeCategoryId),
    }).then(toOption);
  }

  return (
    <SearchSelect<Subject>
      inputId={inputId}
      name={name}
      value={value}
      placeholder={placeholder}
      search={search}
      load={(id, signal) => get<Subject>(`/subjects/${id}`, signal).then(toOption)}
      onChange={(option) =>
        onChange(
          option ? String(option.id) : '',
          option?.label ?? '',
          option?.data?.categoryId ? String(option.data.categoryId) : '',
        )
      }
      hint="Gõ tên môn học để tìm, không cần gõ dấu."
      notFound="Không tìm thấy môn học."
      propose={allowPropose ? propose : undefined}
    />
  );
}
