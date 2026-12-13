import { useEffect, useState } from "react";
import { get, mutate, errorMessage } from "../../../shared/api/http-client";
import type { PageData } from "../../documents/types";
import Icon from "../../../shared/components/ui/Icon";
import type { AdminCategory, AdminSubject, AdminTag } from "../types";
import {
  AdminDialog,
  Card,
  EmptyState,
  IconAction,
  LoadingRows,
  Notice,
  PageHeader,
  Pager,
  useAutoClear,
} from "../components/AdminUI";

/*
 * Trang "Danh mục" (#admin/catalog), 3 tab:
 * - Chủ đề: dùng chung cho tài liệu và bài viết. Thêm, sửa tên, ẩn/hiện, sắp xếp lên/xuống.
 * - Môn học: mỗi môn thuộc một chủ đề. Thêm, đổi tên, đổi chủ đề, lọc theo chủ đề, xóa (khi chưa tài liệu nào dùng).
 * - Thẻ: thêm thẻ, thẻ dùng nhiều nhất trước, gộp thẻ trùng, xóa thẻ rác.
 */

type Tab = "categories" | "subjects" | "tags";

export default function CatalogPage({
  initialTab = "categories",
}: {
  initialTab?: string;
}) {
  const [tab, setTab] = useState<Tab>(
    initialTab === "subjects" || initialTab === "tags"
      ? initialTab
      : "categories",
  );
  const [notice, setNotice] = useState("");
  useAutoClear(notice, () => setNotice(""));

  return (
    <>
      <PageHeader
        kicker="DANH MỤC"
        title="Chủ đề, môn học và thẻ"
        description="Danh mục dùng chung cho kho tài liệu và Bảng tin cộng đồng. Chủ đề bị ẩn không hiện khi đăng bài/tài liệu mới, nội dung cũ vẫn giữ nguyên."
      />
      {notice && <Notice onClose={() => setNotice("")}>{notice}</Notice>}
      <div
        className="adm-tabs"
        role="tablist"
        aria-label="Loại danh mục"
        style={{ marginBottom: 14, width: "fit-content" }}
      >
        {(
          [
            ["categories", "Chủ đề"],
            ["subjects", "Môn học"],
            ["tags", "Thẻ"],
          ] as [Tab, string][]
        ).map(([key, label]) => (
          <button
            key={key}
            role="tab"
            aria-selected={tab === key}
            onClick={() => {
              setTab(key);
              window.history.replaceState(
                null,
                "",
                `#admin/catalog?tab=${key}`,
              );
            }}
          >
            {label}
          </button>
        ))}
      </div>
      {tab === "categories" && <CategoriesTab onNotice={setNotice} />}
      {tab === "subjects" && <SubjectsTab onNotice={setNotice} />}
      {tab === "tags" && <TagsTab onNotice={setNotice} />}
    </>
  );
}

/**
 * Hộp thoại "Thêm ..." dùng chung cho 3 tab: các ô nhập nằm trong form,
 * nút Lưu ở chân hộp thoại gửi form qua thuộc tính form="catalog-create".
 */
function CreateDialog({
  title,
  submitLabel,
  busy,
  error,
  onClose,
  onSubmit,
  children,
}: {
  title: string;
  submitLabel: string;
  busy: boolean;
  error: string;
  onClose: () => void;
  onSubmit: () => void;
  children: React.ReactNode;
}) {
  return (
    <AdminDialog
      title={title}
      onClose={onClose}
      busy={busy}
      footer={
        <>
          <button type="button" className="button secondary" disabled={busy} onClick={onClose}>
            Hủy
          </button>
          <button type="submit" form="catalog-create" className="button primary" disabled={busy}>
            {busy ? "Đang lưu…" : submitLabel}
          </button>
        </>
      }
    >
      <form
        id="catalog-create"
        className="adm-form"
        onSubmit={(e) => {
          e.preventDefault();
          onSubmit();
        }}
      >
        {error && <Notice tone="error">{error}</Notice>}
        {children}
      </form>
    </AdminDialog>
  );
}

/**
 * Ô tìm kiếm có nút "Tìm": gõ từ khóa rồi bấm Tìm hoặc Enter mới lọc.
 * Nút X xóa từ khóa và hiện lại toàn bộ danh sách.
 */
function SearchBox({ onSearch, placeholder }: { onSearch: (keyword: string) => void; placeholder: string }) {
  const [text, setText] = useState("");
  return (
    <form
      className="adm-search-form"
      role="search"
      onSubmit={(e) => {
        e.preventDefault();
        onSearch(text.trim());
      }}
    >
      <label className="adm-search">
        <Icon name="search" size={16} />
        <input
          value={text}
          onChange={(e) => setText(e.target.value)}
          maxLength={100}
          placeholder={placeholder}
          aria-label={placeholder}
        />
        {text && (
          <button
            type="button"
            aria-label="Xóa tìm kiếm"
            onClick={() => {
              setText("");
              onSearch("");
            }}
          >
            <Icon name="close" size={14} />
          </button>
        )}
      </label>
      <button type="submit" className="button secondary">
        Tìm
      </button>
    </form>
  );
}

/** Số dòng mỗi trang của bảng Chủ đề và Môn học (phân trang ngay trên trình duyệt). */
const PAGE_SIZE = 10;

/** Cắt danh sách theo trang; trang vượt quá (vd. sau khi xóa) thì lùi về trang cuối. */
function paginate<T>(list: T[], page: number) {
  const totalPages = Math.max(1, Math.ceil(list.length / PAGE_SIZE));
  const current = Math.min(page, totalPages - 1);
  return {
    current,
    totalPages,
    rows: list.slice(current * PAGE_SIZE, (current + 1) * PAGE_SIZE),
  };
}

// =========================================================
// CHỦ ĐỀ
// =========================================================

function CategoriesTab({ onNotice }: { onNotice: (message: string) => void }) {
  const [items, setItems] = useState<AdminCategory[] | null>(null);
  const [page, setPage] = useState(0);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [search, setSearch] = useState(""); // Ô tìm theo tên
  const [form, setForm] = useState<{ name: string; description: string } | null>(null); // Hộp thoại thêm
  const [formError, setFormError] = useState("");
  const [editing, setEditing] = useState<{ id: number; name: string } | null>(
    null,
  );

  useEffect(() => {
    get<AdminCategory[]>("/admin/catalog/categories")
      .then(setItems)
      .catch((e) => setError(errorMessage(e)));
  }, []);

  /** Gọi API rồi thay danh sách bằng danh sách mới server trả về. */
  async function run(
    path: string,
    method: "POST" | "PUT",
    body: unknown,
    message: string,
  ) {
    setBusy(true);
    setError("");
    try {
      setItems(await mutate<AdminCategory[]>(path, method, body));
      onNotice(message);
      return true;
    } catch (e) {
      setError(errorMessage(e));
      return false;
    } finally {
      setBusy(false);
    }
  }

  async function create() {
    if (!form) return;
    const body = { name: form.name.trim(), description: form.description.trim() || null };
    setBusy(true);
    setFormError("");
    try {
      setItems(await mutate<AdminCategory[]>("/admin/catalog/categories", "POST", body));
      onNotice(`Đã thêm chủ đề “${body.name}”`);
      setForm(null);
    } catch (e) {
      setFormError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  const keyword = search.trim().toLowerCase();
  const shown = (items ?? []).filter(
    (c) => !keyword || c.name.toLowerCase().includes(keyword) || c.slug.includes(keyword),
  );
  const paged = paginate(shown, page);

  async function saveName(category: AdminCategory) {
    if (
      !editing ||
      !editing.name.trim() ||
      editing.name.trim() === category.name
    ) {
      setEditing(null);
      return;
    }
    if (
      await run(
        `/admin/catalog/categories/${category.id}`,
        "PUT",
        { name: editing.name.trim(), description: category.description },
        "Đã đổi tên chủ đề",
      )
    ) {
      setEditing(null);
    }
  }

  function toggle(category: AdminCategory) {
    run(
      `/admin/catalog/categories/${category.id}`,
      "PUT",
      {
        name: category.name,
        description: category.description,
        active: !category.active,
      },
      category.active
        ? `Đã ẩn chủ đề “${category.name}”`
        : `Đã hiện lại chủ đề “${category.name}”`,
    );
  }

  /** Đổi chỗ với chủ đề bên trên (-1) hoặc bên dưới (+1). */
  function move(index: number, step: -1 | 1) {
    if (!items) return;
    const ids = items.map((c) => c.id);
    [ids[index], ids[index + step]] = [ids[index + step], ids[index]];
    run(
      "/admin/catalog/categories/order",
      "PUT",
      { ids },
      "Đã lưu thứ tự chủ đề",
    );
  }

  return (
    <Card
      title="Chủ đề"
      count={items?.length ?? "…"}
      actions={
        <button
          type="button"
          className="button primary"
          onClick={() => {
            setFormError("");
            setForm({ name: "", description: "" });
          }}
        >
          <Icon name="plus" size={15} />
          Thêm chủ đề
        </button>
      }
    >
      <div className="adm-toolbar">
        <SearchBox
          onSearch={(v) => {
            setSearch(v);
            setPage(0);
          }}
          placeholder="Tìm chủ đề theo tên…"
        />
      </div>
      {error && <Notice tone="error">{error}</Notice>}
      {!items ? (
        !error && <LoadingRows />
      ) : !shown.length ? (
        <EmptyState icon="search" title="Không tìm thấy chủ đề" text={`Không có chủ đề khớp “${search.trim()}”.`} />
      ) : (
        <div className={`adm-table-wrap${busy ? " is-loading" : ""}`}>
          <table className="adm-table">
            <caption className="sr-only">Danh sách chủ đề</caption>
            <thead>
              <tr>
                <th>Thứ tự</th>
                <th>Tên chủ đề</th>
                <th>Môn học</th>
                <th>Tài liệu</th>
                <th>Bài viết</th>
                <th>Trạng thái</th>
                <th className="end">Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {paged.rows.map((category) => {
                const index = items.indexOf(category); // Vị trí trong cả danh sách (để sắp xếp)
                return (
                  <tr
                    key={category.id}
                    className={category.active ? "" : "is-hidden"}
                  >
                    <td data-label="Thứ tự">
                      <span className="adm-order-cell">
                        {index + 1}
                        <IconAction
                          icon="up"
                          label="Lên trên"
                          disabled={busy || !!keyword || index === 0}
                          onClick={() => move(index, -1)}
                        />
                        <IconAction
                          icon="down"
                          label="Xuống dưới"
                          disabled={busy || !!keyword || index === items.length - 1}
                          onClick={() => move(index, 1)}
                        />
                      </span>
                    </td>
                    <td data-label="Tên chủ đề">
                      {editing?.id === category.id ? (
                        <input
                          className="adm-cell-input"
                          autoFocus
                          value={editing.name}
                          maxLength={100}
                          aria-label="Tên chủ đề"
                          onChange={(e) =>
                            setEditing({
                              id: category.id,
                              name: e.target.value,
                            })
                          }
                          onKeyDown={(e) => {
                            if (e.key === "Enter") saveName(category);
                            if (e.key === "Escape") setEditing(null);
                          }}
                          onBlur={() => saveName(category)}
                        />
                      ) : (
                        <span className="adm-cell-stack">
                          <strong>{category.name}</strong>
                          <small>{category.slug}</small>
                        </span>
                      )}
                    </td>
                    <td data-label="Môn học">{category.subjects}</td>
                    <td data-label="Tài liệu">{category.documents}</td>
                    <td data-label="Bài viết">{category.posts}</td>
                    <td data-label="Trạng thái">
                      <span
                        className={`adm-doc-status ${category.active ? "s-published" : "s-archived"}`}
                      >
                        {category.active ? "Đang hiện" : "Đã ẩn"}
                      </span>
                    </td>
                    <td className="end">
                      <div className="adm-row-actions">
                        <IconAction
                          icon="edit"
                          label="Đổi tên"
                          disabled={busy}
                          onClick={() =>
                            setEditing({ id: category.id, name: category.name })
                          }
                        />
                        <IconAction
                          icon={category.active ? "eyeOff" : "eye"}
                          label={category.active ? "Ẩn chủ đề" : "Hiện lại"}
                          tone={category.active ? "danger" : "success"}
                          disabled={busy}
                          onClick={() => toggle(category)}
                        />
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
      {items && shown.length > 0 && (
        <Pager
          page={paged.current}
          totalPages={paged.totalPages}
          total={shown.length}
          unit="chủ đề"
          disabled={busy}
          onPage={setPage}
        />
      )}
      {form && (
        <CreateDialog
          title="Thêm chủ đề"
          submitLabel="Thêm chủ đề"
          busy={busy}
          error={formError}
          onClose={() => setForm(null)}
          onSubmit={create}
        >
          <label className="field">
            Tên chủ đề
            <input
              value={form.name}
              onChange={(e) => setForm({ ...form, name: e.target.value })}
              maxLength={100}
              placeholder="Ví dụ: Lập trình di động"
              required
              pattern=".*\S.*"
              title="Nhập tên chủ đề"
              autoFocus
            />
          </label>
          <label className="field">
            Mô tả (không bắt buộc)
            <textarea
              value={form.description}
              onChange={(e) => setForm({ ...form, description: e.target.value })}
              maxLength={500}
              rows={3}
              placeholder="Chủ đề này gồm những môn / nội dung gì"
            />
            <small>Chủ đề mới hiện ngay khi đăng tài liệu và bài viết. Có thể ẩn, đổi tên hoặc sắp xếp sau.</small>
          </label>
        </CreateDialog>
      )}
    </Card>
  );
}

// =========================================================
// MÔN HỌC
// =========================================================

function SubjectsTab({ onNotice }: { onNotice: (message: string) => void }) {
  const [items, setItems] = useState<AdminSubject[] | null>(null);
  const [categories, setCategories] = useState<AdminCategory[]>([]);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [form, setForm] = useState<{ name: string; categoryId: string } | null>(null); // Hộp thoại thêm môn
  const [formError, setFormError] = useState("");
  const [filterCategory, setFilterCategory] = useState(""); // Lọc danh sách theo chủ đề
  const [filterText, setFilterText] = useState(""); // Lọc danh sách theo tên
  const [page, setPage] = useState(0);
  const [editing, setEditing] = useState<{ id: number; name: string } | null>(
    null,
  );
  const [removing, setRemoving] = useState<AdminSubject | null>(null);

  useEffect(() => {
    Promise.all([
      get<AdminSubject[]>("/admin/catalog/subjects"),
      get<AdminCategory[]>("/admin/catalog/categories"),
    ])
      .then(([subjects, categoryList]) => {
        setItems(subjects);
        setCategories(categoryList);
      })
      .catch((e) => setError(errorMessage(e)));
  }, []);

  async function run(
    path: string,
    method: "POST" | "PUT" | "DELETE",
    body: unknown,
    message: string,
  ) {
    setBusy(true);
    setError("");
    try {
      setItems(await mutate<AdminSubject[]>(path, method, body));
      onNotice(message);
      return true;
    } catch (e) {
      setError(errorMessage(e));
      return false;
    } finally {
      setBusy(false);
    }
  }

  async function create() {
    if (!form) return;
    const body = { name: form.name.trim(), categoryId: Number(form.categoryId) };
    setBusy(true);
    setFormError("");
    try {
      setItems(await mutate<AdminSubject[]>("/admin/catalog/subjects", "POST", body));
      onNotice(`Đã thêm môn “${body.name}”`);
      setForm(null);
    } catch (e) {
      setFormError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  /** Lưu môn: đổi tên hoặc đổi chủ đề (backend cần cả hai). */
  function save(
    subject: AdminSubject,
    newName: string,
    categoryId: number | null,
    message: string,
  ) {
    if (!categoryId) {
      setError("Hãy chọn chủ đề cho môn học trước.");
      return Promise.resolve(false);
    }
    return run(
      `/admin/catalog/subjects/${subject.id}`,
      "PUT",
      { name: newName, categoryId },
      message,
    );
  }

  async function saveName(subject: AdminSubject) {
    if (
      !editing ||
      !editing.name.trim() ||
      editing.name.trim() === subject.name
    ) {
      setEditing(null);
      return;
    }
    if (
      await save(
        subject,
        editing.name.trim(),
        subject.categoryId,
        "Đã đổi tên môn học",
      )
    ) {
      setEditing(null);
    }
  }

  async function remove() {
    if (!removing) return;
    if (
      await run(
        `/admin/catalog/subjects/${removing.id}`,
        "DELETE",
        undefined,
        `Đã xóa môn “${removing.name}”`,
      )
    ) {
      setRemoving(null);
    }
  }

  // Lọc danh sách theo chủ đề và tên (không phân biệt hoa thường)
  const keyword = filterText.trim().toLowerCase();
  const shown = (items ?? []).filter(
    (subject) =>
      (!filterCategory ||
        String(subject.categoryId ?? "") === filterCategory) &&
      (!keyword ||
        subject.name.toLowerCase().includes(keyword) ||
        subject.slug.includes(keyword)),
  );
  const paged = paginate(shown, page);

  /** Ô chọn chủ đề (dùng cho form thêm, bộ lọc và từng dòng). */
  function categoryOptions() {
    return categories.map((c) => (
      <option key={c.id} value={c.id}>
        {c.name}
        {c.active ? "" : " (đang ẩn)"}
      </option>
    ));
  }

  return (
    <Card
      title="Môn học"
      count={items?.length ?? "…"}
      actions={
        <button
          type="button"
          className="button primary"
          onClick={() => {
            setFormError("");
            // Đang lọc theo chủ đề nào thì chọn sẵn chủ đề đó
            setForm({ name: "", categoryId: filterCategory });
          }}
        >
          <Icon name="plus" size={15} />
          Thêm môn học
        </button>
      }
    >
      <p className="adm-card-note">
        Mỗi môn học thuộc một chủ đề. Khi đăng tài liệu, người dùng chọn môn thì
        chủ đề tự điền theo môn.
      </p>
      <div className="adm-inline-form">
        <select
          className="adm-inline-select"
          value={filterCategory}
          onChange={(e) => {
            setFilterCategory(e.target.value);
            setPage(0);
          }}
          aria-label="Lọc theo chủ đề"
        >
          <option value="">Tất cả chủ đề</option>
          {categoryOptions()}
        </select>
        <SearchBox
          onSearch={(v) => {
            setFilterText(v);
            setPage(0);
          }}
          placeholder="Tìm môn học theo tên…"
        />
      </div>
      {error && <Notice tone="error">{error}</Notice>}
      {!items ? (
        !error && <LoadingRows />
      ) : !shown.length ? (
        <EmptyState
          icon="book"
          title={items.length ? "Không có môn phù hợp" : "Chưa có môn học"}
          text={
            items.length
              ? "Thử đổi chủ đề hoặc từ khóa lọc."
              : "Bấm “Thêm môn học” để tạo môn đầu tiên."
          }
        />
      ) : (
        <div className={`adm-table-wrap${busy ? " is-loading" : ""}`}>
          <table className="adm-table">
            <caption className="sr-only">Danh sách môn học</caption>
            <thead>
              <tr>
                <th>Tên môn học</th>
                <th>Chủ đề</th>
                <th>Tài liệu</th>
                <th className="end">Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {paged.rows.map((subject) => (
                <tr key={subject.id}>
                  <td data-label="Tên môn học">
                    {editing?.id === subject.id ? (
                      <input
                        className="adm-cell-input"
                        autoFocus
                        value={editing.name}
                        maxLength={150}
                        aria-label="Tên môn học"
                        onChange={(e) =>
                          setEditing({ id: subject.id, name: e.target.value })
                        }
                        onKeyDown={(e) => {
                          if (e.key === "Enter") saveName(subject);
                          if (e.key === "Escape") setEditing(null);
                        }}
                        onBlur={() => saveName(subject)}
                      />
                    ) : (
                      <span className="adm-cell-stack">
                        <strong>{subject.name}</strong>
                        <small>{subject.slug}</small>
                      </span>
                    )}
                  </td>
                  <td data-label="Chủ đề">
                    <select
                      className="adm-inline-select"
                      value={subject.categoryId ?? ""}
                      disabled={busy}
                      aria-label={`Chủ đề của môn ${subject.name}`}
                      onChange={(e) =>
                        save(
                          subject,
                          subject.name,
                          Number(e.target.value),
                          `Đã chuyển “${subject.name}” sang chủ đề mới`,
                        )
                      }
                    >
                      {!subject.categoryId && (
                        <option value="">Chưa có chủ đề</option>
                      )}
                      {categoryOptions()}
                    </select>
                  </td>
                  <td data-label="Tài liệu">{subject.documents}</td>
                  <td className="end">
                    <div className="adm-row-actions">
                      <IconAction
                        icon="edit"
                        label="Đổi tên"
                        disabled={busy}
                        onClick={() =>
                          setEditing({ id: subject.id, name: subject.name })
                        }
                      />
                      <IconAction
                        icon="trash"
                        label={
                          subject.documents
                            ? "Còn tài liệu dùng môn này"
                            : "Xóa môn học"
                        }
                        tone="danger"
                        disabled={busy || subject.documents > 0}
                        onClick={() => setRemoving(subject)}
                      />
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {items && shown.length > 0 && (
        <Pager
          page={paged.current}
          totalPages={paged.totalPages}
          total={shown.length}
          unit="môn học"
          disabled={busy}
          onPage={setPage}
        />
      )}
      {form && (
        <CreateDialog
          title="Thêm môn học"
          submitLabel="Thêm môn học"
          busy={busy}
          error={formError}
          onClose={() => setForm(null)}
          onSubmit={create}
        >
          <label className="field">
            Tên môn học
            <input
              value={form.name}
              onChange={(e) => setForm({ ...form, name: e.target.value })}
              maxLength={150}
              placeholder="Ví dụ: Lập trình web"
              required
              pattern=".*\S.*"
              title="Nhập tên môn học"
              autoFocus
            />
          </label>
          <label className="field">
            Thuộc chủ đề
            <select
              value={form.categoryId}
              onChange={(e) => setForm({ ...form, categoryId: e.target.value })}
              required
              title="Chọn chủ đề cho môn học"
            >
              <option value="">Chọn chủ đề…</option>
              {categoryOptions()}
            </select>
            <small>Người dùng chọn môn này khi đăng tài liệu thì chủ đề sẽ tự điền theo.</small>
          </label>
        </CreateDialog>
      )}
      {removing && (
        <AdminDialog
          title="Xóa môn học"
          onClose={() => setRemoving(null)}
          busy={busy}
          footer={
            <>
              <button
                className="button secondary"
                disabled={busy}
                onClick={() => setRemoving(null)}
              >
                Không
              </button>
              <button
                className="button danger"
                disabled={busy}
                onClick={remove}
              >
                <Icon name="trash" size={15} />
                {busy ? "Đang xóa…" : "Xóa môn học"}
              </button>
            </>
          }
        >
          <p>
            Xóa môn <strong>{removing.name}</strong>? Môn này chưa có tài liệu
            nào nên xóa không ảnh hưởng dữ liệu khác.
          </p>
        </AdminDialog>
      )}
    </Card>
  );
}

// =========================================================
// THẺ
// =========================================================

function TagsTab({ onNotice }: { onNotice: (message: string) => void }) {
  const [query, setQuery] = useState("");
  const [unused, setUnused] = useState(false);
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PageData<AdminTag> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [reload, setReload] = useState(0);
  const [action, setAction] = useState<{
    mode: "merge" | "delete";
    tag: AdminTag;
  } | null>(null);
  const [newTag, setNewTag] = useState<string | null>(null); // Hộp thoại thêm thẻ (null = đóng)
  const [adding, setAdding] = useState(false);
  const [addError, setAddError] = useState("");


  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError("");
    get<PageData<AdminTag>>(
      `/admin/catalog/tags?q=${encodeURIComponent(query)}&unused=${unused}&page=${page}&size=15`,
      controller.signal,
    )
      .then(setData)
      .catch((e) => {
        if (!controller.signal.aborted) setError(errorMessage(e));
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [query, unused, page, reload]);

  function done(message: string) {
    setAction(null);
    onNotice(message);
    setReload((n) => n + 1);
  }

  /** Thêm thẻ mới rồi tải lại danh sách. */
  async function addTag() {
    const name = (newTag ?? "").trim().replace(/^#+/, "").trim();
    if (!name) return;
    setAdding(true);
    setAddError("");
    try {
      await mutate("/admin/catalog/tags", "POST", { name });
      setNewTag(null);
      done(`Đã thêm thẻ #${name}`);
    } catch (err) {
      setAddError(errorMessage(err));
    } finally {
      setAdding(false);
    }
  }

  return (
    <Card
      title="Thẻ"
      count={data?.totalElements ?? "…"}
      actions={
        <button
          type="button"
          className="button primary"
          onClick={() => {
            setAddError("");
            setNewTag("");
          }}
        >
          <Icon name="plus" size={15} />
          Thêm thẻ
        </button>
      }
    >
      <div className="adm-toolbar">
        <div className="adm-tabs small" role="tablist" aria-label="Lọc thẻ">
          <button
            role="tab"
            aria-selected={!unused}
            onClick={() => {
              setUnused(false);
              setPage(0);
            }}
          >
            Dùng nhiều nhất
          </button>
          <button
            role="tab"
            aria-selected={unused}
            onClick={() => {
              setUnused(true);
              setPage(0);
            }}
          >
            Không ai dùng
          </button>
        </div>
        <SearchBox
          onSearch={(v) => {
            setQuery(v);
            setPage(0);
          }}
          placeholder="Tìm thẻ theo tên…"
        />
      </div>
      {error ? (
        <EmptyState icon="refresh" title="Chưa tải được thẻ" text={error} />
      ) : loading && !data ? (
        <LoadingRows />
      ) : !data?.content.length ? (
        <EmptyState
          icon="tag"
          title={unused ? "Không có thẻ rác" : "Không tìm thấy thẻ"}
          text={
            unused
              ? "Mọi thẻ đều đang được bài viết hoặc tài liệu sử dụng."
              : `Không có thẻ khớp “${query}”.`
          }
        />
      ) : (
        <div className={`adm-table-wrap${loading ? " is-loading" : ""}`}>
          <table className="adm-table">
            <caption className="sr-only">Danh sách thẻ</caption>
            <thead>
              <tr>
                <th>Thẻ</th>
                <th>Bài viết</th>
                <th>Tài liệu</th>
                <th>Tổng</th>
                <th className="end">Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {data.content.map((tag) => (
                <tr key={tag.id}>
                  <td data-label="Thẻ">
                    <span className="adm-chip">#{tag.name}</span>
                  </td>
                  <td data-label="Bài viết">{tag.posts}</td>
                  <td data-label="Tài liệu">{tag.documents}</td>
                  <td data-label="Tổng">
                    <strong>{tag.total}</strong>
                  </td>
                  <td className="end">
                    <div className="adm-row-actions">
                      <IconAction
                        icon="merge"
                        label="Gộp vào thẻ khác"
                        onClick={() => setAction({ mode: "merge", tag })}
                      />
                      <IconAction
                        icon="trash"
                        label="Xóa thẻ"
                        tone="danger"
                        onClick={() => setAction({ mode: "delete", tag })}
                      />
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {data && data.totalElements > 0 && (
        <Pager
          page={page}
          totalPages={data.totalPages}
          total={data.totalElements}
          unit="thẻ"
          disabled={loading}
          onPage={setPage}
        />
      )}
      {newTag !== null && (
        <CreateDialog
          title="Thêm thẻ"
          submitLabel="Thêm thẻ"
          busy={adding}
          error={addError}
          onClose={() => setNewTag(null)}
          onSubmit={addTag}
        >
          <label className="field">
            Tên thẻ
            <input
              value={newTag}
              onChange={(e) => setNewTag(e.target.value)}
              maxLength={81}
              placeholder="Ví dụ: Ôn thi cuối kỳ"
              required
              pattern="\s*#*\s*\S.*"
              title="Nhập tên thẻ"
              autoFocus
            />
            <small>Không cần gõ dấu #. Trùng tên thẻ đã có (không phân biệt hoa thường) sẽ báo lỗi.</small>
          </label>
        </CreateDialog>
      )}
      {action && (
        <TagDialog
          mode={action.mode}
          tag={action.tag}
          onClose={() => setAction(null)}
          onDone={done}
        />
      )}
    </Card>
  );
}

/** Hộp thoại gộp thẻ (chọn thẻ đích) hoặc xác nhận xóa thẻ. */
function TagDialog({
  mode,
  tag,
  onClose,
  onDone,
}: {
  mode: "merge" | "delete";
  tag: AdminTag;
  onClose: () => void;
  onDone: (message: string) => void;
}) {
  const [search, setSearch] = useState("");
  const [options, setOptions] = useState<AdminTag[]>([]);
  const [target, setTarget] = useState<AdminTag | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  // Tìm thẻ đích khi gõ
  useEffect(() => {
    if (mode !== "merge") return;
    const controller = new AbortController();
    const timer = setTimeout(() => {
      get<PageData<AdminTag>>(
        `/admin/catalog/tags?q=${encodeURIComponent(search.trim())}&size=8`,
        controller.signal,
      )
        .then((page) => setOptions(page.content.filter((t) => t.id !== tag.id)))
        .catch(() => undefined);
    }, 250);
    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [mode, search, tag.id]);

  async function confirm() {
    setBusy(true);
    setError("");
    try {
      if (mode === "merge" && target) {
        await mutate(`/admin/catalog/tags/${tag.id}/merge`, "POST", {
          targetId: target.id,
        });
        onDone(`Đã gộp #${tag.name} vào #${target.name}`);
      } else {
        await mutate(`/admin/catalog/tags/${tag.id}`, "DELETE");
        onDone(`Đã xóa thẻ #${tag.name}`);
      }
    } catch (e) {
      setError(errorMessage(e));
      setBusy(false);
    }
  }

  return (
    <AdminDialog
      title={mode === "merge" ? `Gộp thẻ #${tag.name}` : `Xóa thẻ #${tag.name}`}
      onClose={onClose}
      busy={busy}
      footer={
        <>
          <button
            className="button secondary"
            disabled={busy}
            onClick={onClose}
          >
            Hủy
          </button>
          <button
            className={mode === "merge" ? "button primary" : "button danger"}
            disabled={busy || (mode === "merge" && !target)}
            onClick={confirm}
          >
            <Icon name={mode === "merge" ? "merge" : "trash"} size={15} />
            {busy ? "Đang xử lý…" : mode === "merge" ? "Gộp thẻ" : "Xóa thẻ"}
          </button>
        </>
      }
    >
      {error && <Notice tone="error">{error}</Notice>}
      {mode === "merge" ? (
        <>
          <p>
            {tag.total} bài viết/tài liệu đang gắn <strong>#{tag.name}</strong>{" "}
            sẽ chuyển sang thẻ đích, sau đó thẻ <strong>#{tag.name}</strong> bị
            xóa.
          </p>
          <label
            className="adm-search"
            style={{ width: "100%", margin: "10px 0" }}
          >
            <Icon name="search" size={16} />
            <input
              autoFocus
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Tìm thẻ đích…"
              aria-label="Tìm thẻ đích"
            />
          </label>
          <div className="adm-badges" role="listbox" aria-label="Chọn thẻ đích">
            {options.map((option) => (
              <button
                key={option.id}
                type="button"
                role="option"
                aria-selected={target?.id === option.id}
                className={`adm-chip adm-flag${target?.id === option.id ? " adm-status active" : ""}`}
                onClick={() => setTarget(option)}
              >
                #{option.name} · {option.total}
              </button>
            ))}
            {!options.length && (
              <span className="adm-muted">Không có thẻ phù hợp.</span>
            )}
          </div>
        </>
      ) : (
        <p>
          Gỡ <strong>#{tag.name}</strong> khỏi {tag.posts} bài viết và{" "}
          {tag.documents} tài liệu rồi xóa thẻ. Nội dung bài viết, tài liệu vẫn
          giữ nguyên. Không hoàn tác được.
        </p>
      )}
    </AdminDialog>
  );
}
