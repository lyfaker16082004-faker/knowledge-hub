import { useMemo, useState } from "react";
import type { FormEvent } from "react";
import { useRemote } from "../../../shared/hooks/useRemote";
import { mutate, errorMessage } from "../../../shared/api/http-client";
import Icon from "../../../shared/components/ui/Icon";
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
 * Trang quản lý Trường / Ngành (#admin/organizations).
 * - Cột trái: trường / tổ chức (thêm, sửa, xoá).
 * - Cột phải: ngành học dùng chung cho mọi trường (thêm, sửa, xoá).
 */

type School = {
  id: number;
  name: string;
  type: string;
  code: string | null; // Mã trường (VD: BKA)
  shortName: string | null; // Tên viết tắt, cách nhau dấu phẩy
  province: string | null;
};
type Major = {
  id: number;
  code: string | null; // Mã ngành (VD: 7480201); ngành người dùng đề xuất có thể chưa có mã
  name: string;
  field: string | null; // Lĩnh vực
  userCount: number;
  documentCount: number;
};
// Hộp thoại thêm / sửa đang mở. Trường dùng name/type/code/shortName/province, ngành dùng code/name/field.
type Editor = {
  kind: "school" | "major";
  id?: number;
  name: string;
  type?: string;
  code?: string;
  shortName?: string;
  province?: string;
  field?: string;
};
type Deleting = { kind: "school" | "major"; id: number; name: string };

const types: Record<string, string> = {
  UNIVERSITY: "Trường đại học",
  COMPANY: "Công ty / Tổ chức",
  OTHER: "Khác",
};
const shortTypes: Record<string, string> = {
  UNIVERSITY: "Trường",
  COMPANY: "Tổ chức",
  OTHER: "Khác",
};

/** Chữ thường, bỏ dấu tiếng Việt: để lọc "bach khoa" ra "Bách khoa". */
function fold(text: string) {
  return text
    .toLocaleLowerCase("vi")
    .normalize("NFD")
    .replace(/\p{M}/gu, "")
    .replace(/đ/g, "d");
}

/** Số dòng mỗi trang của hai danh sách (phân trang ngay trên trình duyệt). */
const PAGE_SIZE = 10;

/** Cắt danh sách theo trang; trang vượt quá (vd. sau khi lọc / xóa) thì lùi về trang cuối. */
function paginate<T>(list: T[], page: number) {
  const totalPages = Math.max(1, Math.ceil(list.length / PAGE_SIZE));
  const current = Math.min(page, totalPages - 1);
  return { current, totalPages, rows: list.slice(current * PAGE_SIZE, (current + 1) * PAGE_SIZE) };
}

/** Lọc danh sách theo từ khóa (không dấu) trên các trường chữ cho trước. */
function matches(needle: string, values: (string | null)[]) {
  return !needle || fold(values.filter(Boolean).join(" ")).includes(needle);
}

export default function OrganizationsPage() {
  const schools = useRemote<School[]>("/admin/institutions");
  const majors = useRemote<Major[]>("/admin/majors");
  const [editor, setEditor] = useState<Editor | null>(null);
  const [deleting, setDeleting] = useState<Deleting | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [schoolFilter, setSchoolFilter] = useState("");
  const [typeFilter, setTypeFilter] = useState("");
  const [majorFilter, setMajorFilter] = useState("");
  const [schoolPage, setSchoolPage] = useState(0);
  const [majorPage, setMajorPage] = useState(0);
  useAutoClear(notice, () => setNotice(""));

  const visibleSchools = useMemo(() => {
    const needle = fold(schoolFilter.trim());
    return (schools.data || []).filter(
      (s) => (!typeFilter || s.type === typeFilter) && matches(needle, [s.name, s.code, s.shortName, s.province]),
    );
  }, [schools.data, schoolFilter, typeFilter]);

  const visibleMajors = useMemo(() => {
    const needle = fold(majorFilter.trim());
    return (majors.data || []).filter((m) => matches(needle, [m.name, m.code, m.field]));
  }, [majors.data, majorFilter]);

  const schoolRows = paginate(visibleSchools, schoolPage);
  const majorRows = paginate(visibleMajors, majorPage);

  const typeCounts = (schools.data || []).reduce<Record<string, number>>((acc, s) => {
    acc[s.type] = (acc[s.type] || 0) + 1;
    return acc;
  }, {});

  function edit(value: Editor) {
    setError("");
    setEditor(value);
  }
  function remove(value: Deleting) {
    setError("");
    setDeleting(value);
  }
  function close() {
    if (busy) return;
    setEditor(null);
    setDeleting(null);
    setError("");
  }

  /** Lưu trường / ngành (thêm mới hoặc cập nhật). */
  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!editor) return;
    setBusy(true);
    setError("");
    const form = new FormData(event.currentTarget);
    const text = (key: string) => String(form.get(key) || "").trim();
    const isSchool = editor.kind === "school";
    try {
      await mutate(
        `/admin/${isSchool ? "institutions" : "majors"}${editor.id ? "/" + editor.id : ""}`,
        editor.id ? "PUT" : "POST",
        isSchool
          ? {
            name: text("name"),
            type: text("type"),
            code: text("code"),
            shortName: text("shortName"),
            province: text("province"),
          }
          : { code: text("code"), name: text("name"), field: text("field") },
      );
      setEditor(null);
      (isSchool ? schools : majors).refresh();
      setNotice(editor.id ? "Đã lưu thay đổi." : "Đã thêm mới.");
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  /** Xoá trường / ngành sau khi đã xác nhận. */
  async function confirmDelete() {
    if (!deleting) return;
    setBusy(true);
    setError("");
    try {
      await mutate(`/admin/${deleting.kind === "school" ? "institutions" : "majors"}/${deleting.id}`, "DELETE");
      (deleting.kind === "school" ? schools : majors).refresh();
      setDeleting(null);
      setNotice("Đã xóa thành công.");
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  return (
    <section>
      <PageHeader
        kicker="QUẢN LÝ"
        title="Trường và ngành học"
        description="Danh mục dùng trong hồ sơ thành viên, khi đăng tài liệu và ở bộ lọc thư viện."
      />
      {notice && <Notice onClose={() => setNotice("")}>{notice}</Notice>}
      {(schools.error || majors.error) && (
        <Notice tone="error">
          {schools.error || majors.error}{" "}
          <button
            className="text-button"
            onClick={() => {
              schools.refresh();
              majors.refresh();
            }}
          >
            Thử lại
          </button>
        </Notice>
      )}

      <div className="adm-master-detail">
        {/* ===== Trường / Tổ chức ===== */}
        <Card
          title="Trường / Tổ chức"
          count={schools.data?.length ?? "…"}
          className="adm-master"
          actions={
            <button
              className="button secondary compact"
              onClick={() => edit({ kind: "school", name: "", type: "UNIVERSITY" })}
            >
              <Icon name="plus" size={14} />
              Thêm trường
            </button>
          }
        >
          <div className="adm-master-tools">
            <label className="adm-search">
              <Icon name="search" size={16} />
              <input
                value={schoolFilter}
                onChange={(e) => {
                  setSchoolFilter(e.target.value);
                  setSchoolPage(0);
                }}
                placeholder="Lọc theo tên, mã, tên tắt, tỉnh…"
                aria-label="Lọc trường"
              />
            </label>
            <div className="adm-tabs small" role="tablist" aria-label="Loại tổ chức">
              <button
                role="tab"
                aria-selected={!typeFilter}
                onClick={() => {
                  setTypeFilter("");
                  setSchoolPage(0);
                }}
              >
                Tất cả
              </button>
              {Object.entries(shortTypes).map(([key, label]) => (
                <button
                  key={key}
                  role="tab"
                  aria-selected={typeFilter === key}
                  onClick={() => {
                    setTypeFilter(key);
                    setSchoolPage(0);
                  }}
                >
                  {label}
                  <span>{typeCounts[key] || 0}</span>
                </button>
              ))}
            </div>
          </div>
          {schools.loading ? (
            <LoadingRows />
          ) : !visibleSchools.length ? (
            <EmptyState
              icon="institution"
              title={schools.data?.length ? "Không có kết quả" : "Chưa có trường nào"}
              text={schools.data?.length ? "Thử từ khóa hoặc loại khác." : "Thêm trường / tổ chức đầu tiên."}
            />
          ) : (
            <ul className="adm-rows">
              {schoolRows.rows.map((s) => (
                <li key={s.id}>
                  <span className="adm-row-text">
                    <strong>{s.name}</strong>
                    <small className="adm-muted">
                      {[s.code, s.province || types[s.type], s.shortName].filter(Boolean).join(" · ")}
                    </small>
                  </span>
                  <div className="adm-row-actions">
                    <IconAction
                      icon="edit"
                      label={`Sửa ${s.name}`}
                      onClick={() =>
                        edit({
                          kind: "school",
                          id: s.id,
                          name: s.name,
                          type: s.type,
                          code: s.code || "",
                          shortName: s.shortName || "",
                          province: s.province || "",
                        })
                      }
                    />
                    <IconAction
                      icon="trash"
                      label={`Xóa ${s.name}`}
                      tone="danger"
                      onClick={() => remove({ kind: "school", id: s.id, name: s.name })}
                    />
                  </div>
                </li>
              ))}
            </ul>
          )}
          {visibleSchools.length > 0 && (
            <Pager
              page={schoolRows.current}
              totalPages={schoolRows.totalPages}
              total={visibleSchools.length}
              unit="trường / tổ chức"
              onPage={setSchoolPage}
            />
          )}
        </Card>

        {/* ===== Ngành học ===== */}
        <Card
          title="Ngành học"
          count={majors.data?.length ?? "…"}
          className="adm-detail"
          actions={
            <button className="button secondary compact" onClick={() => edit({ kind: "major", name: "" })}>
              <Icon name="plus" size={14} />
              Thêm ngành
            </button>
          }
        >
          <div className="adm-master-tools">
            <label className="adm-search">
              <Icon name="search" size={16} />
              <input
                value={majorFilter}
                onChange={(e) => {
                  setMajorFilter(e.target.value);
                  setMajorPage(0);
                }}
                placeholder="Lọc theo tên ngành, mã ngành, lĩnh vực…"
                aria-label="Lọc ngành"
              />
            </label>
          </div>
          {majors.loading ? (
            <LoadingRows />
          ) : !visibleMajors.length ? (
            <EmptyState
              icon="book"
              title={majors.data?.length ? "Không có kết quả" : "Chưa có ngành nào"}
              text={majors.data?.length ? "Thử từ khóa khác." : "Thêm ngành học đầu tiên."}
            />
          ) : (
            <ul className="adm-rows">
              {majorRows.rows.map((m) => (
                <li key={m.id}>
                  <span className="adm-row-text">
                    <strong>{m.name}</strong>
                    <small className="adm-muted">
                      <b className="adm-mono">{m.code || "Chưa có mã"}</b>
                      {m.field && ` · ${m.field}`}
                      {` · ${m.userCount} thành viên · ${m.documentCount} tài liệu`}
                    </small>
                  </span>
                  <div className="adm-row-actions">
                    <IconAction
                      icon="edit"
                      label={`Sửa ${m.name}`}
                      onClick={() =>
                        edit({ kind: "major", id: m.id, name: m.name, code: m.code || "", field: m.field || "" })
                      }
                    />
                    <IconAction
                      icon="trash"
                      label={`Xóa ${m.name}`}
                      tone="danger"
                      onClick={() => remove({ kind: "major", id: m.id, name: m.name })}
                    />
                  </div>
                </li>
              ))}
            </ul>
          )}
          {visibleMajors.length > 0 && (
            <Pager
              page={majorRows.current}
              totalPages={majorRows.totalPages}
              total={visibleMajors.length}
              unit="ngành"
              onPage={setMajorPage}
            />
          )}
        </Card>
      </div>
      <p className="adm-footnote">
        <Icon name="lock" size={14} />
        Trường / ngành đang được hồ sơ hoặc tài liệu sử dụng sẽ không xóa được, để bảo toàn dữ liệu.
      </p>

      {deleting && (
        <AdminDialog
          title="Xóa danh mục"
          onClose={close}
          busy={busy}
          footer={
            <>
              <button className="button secondary" disabled={busy} onClick={close}>
                Hủy
              </button>
              <button className="button danger" disabled={busy} onClick={confirmDelete}>
                <Icon name="trash" size={15} />
                {busy ? "Đang xóa…" : "Xác nhận xóa"}
              </button>
            </>
          }
        >
          {error && <Notice tone="error">{error}</Notice>}
          <div className="adm-warning">
            <Icon name="trash" size={18} />
            <p>
              Bạn muốn xóa <strong>“{deleting.name}”</strong>? Thao tác này không thể hoàn tác.
            </p>
          </div>
        </AdminDialog>
      )}

      {editor && (
        <AdminDialog
          title={`${editor.id ? "Chỉnh sửa" : "Thêm"} ${editor.kind === "school" ? "trường / tổ chức" : "ngành học"}`}
          onClose={close}
          busy={busy}
          footer={
            <>
              <button className="button secondary" type="button" disabled={busy} onClick={close}>
                Hủy
              </button>
              <button className="button primary" type="submit" form="adm-org-form" disabled={busy}>
                <Icon name="check" size={15} />
                {busy ? "Đang lưu…" : "Lưu"}
              </button>
            </>
          }
        >
          {error && <Notice tone="error">{error}</Notice>}
          <form id="adm-org-form" className="adm-form" onSubmit={save}>
            <fieldset disabled={busy}>
              {editor.kind === "school" ? (
                <>
                  <label className="field">
                    Tên trường / tổ chức
                    <input name="name" required maxLength={255} defaultValue={editor.name} autoFocus />
                  </label>
                  <label className="field">
                    Loại tổ chức
                    <select name="type" defaultValue={editor.type}>
                      {Object.entries(types).map(([key, label]) => (
                        <option key={key} value={key}>
                          {label}
                        </option>
                      ))}
                    </select>
                  </label>
                  <label className="field">
                    Mã trường <small className="adm-muted">(mã tuyển sinh, VD: BKA; có thể để trống)</small>
                    <input
                      name="code"
                      maxLength={10}
                      pattern="[A-Za-z0-9]{2,10}"
                      title="2-10 chữ cái hoặc số"
                      defaultValue={editor.code}
                    />
                  </label>
                  <label className="field">
                    Tên viết tắt / tên gọi khác{" "}
                    <small className="adm-muted">(cách nhau dấu phẩy, dùng khi tìm kiếm)</small>
                    <input
                      name="shortName"
                      maxLength={255}
                      placeholder="VD: HUST, ĐHBK Hà Nội"
                      defaultValue={editor.shortName}
                    />
                  </label>
                  <label className="field">
                    Tỉnh / Thành phố
                    <input name="province" maxLength={100} defaultValue={editor.province} />
                  </label>
                </>
              ) : (
                <>
                  <label className="field">
                    Mã ngành <small className="adm-muted">(theo danh mục của Bộ GD&ĐT, VD: 7480201)</small>
                    <input
                      name="code"
                      required
                      maxLength={20}
                      pattern="[A-Za-z0-9]{2,20}"
                      title="2-20 chữ cái hoặc số"
                      defaultValue={editor.code}
                      autoFocus
                    />
                  </label>
                  <label className="field">
                    Tên ngành
                    <input name="name" required maxLength={255} defaultValue={editor.name} />
                  </label>
                  <label className="field">
                    Lĩnh vực <small className="adm-muted">(có thể để trống)</small>
                    <input
                      name="field"
                      maxLength={150}
                      placeholder="VD: Máy tính và CNTT"
                      defaultValue={editor.field}
                    />
                  </label>
                </>
              )}
            </fieldset>
          </form>
        </AdminDialog>
      )}
    </section>
  );
}
