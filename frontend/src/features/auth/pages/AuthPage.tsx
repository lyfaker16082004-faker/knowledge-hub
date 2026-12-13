import { useState } from "react";
import InstitutionPicker from "../../organizations/InstitutionPicker";
import type { FormEvent } from "react";
import { login, register } from "../api";
import type { Account } from "../types";
import { errorMessage } from "../../../shared/api/http-client";
import PasswordInput from "../../../shared/components/ui/PasswordInput";
import Icon from "../../../shared/components/ui/Icon";
import { dayPart, greeting } from "../../documents/components/greeting";

/*
 * Trang Đăng nhập / Đăng ký (#login, #register).
 * Hai chế độ dùng chung một form, chuyển qua lại bằng tab.
 */

export default function AuthPage({
  onLogin,
  notice,
  initialMode = "login",
}: {
  onLogin: (user: Account) => void;
  notice: string;
  initialMode?: "login" | "register";
}) {
  const [institution, setInstitution] = useState("");
  const [major, setMajor] = useState("");
  const [mode, setMode] = useState<"login" | "register">(initialMode);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  /** Gửi form đăng nhập hoặc đăng ký. */
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    const username = String(data.get("username")).trim();
    const password = String(data.get("password"));
    if (mode === "register" && password !== data.get("confirm")) {
      setError("Mật khẩu xác nhận chưa khớp.");
      return;
    }
    if (mode === "register" && new TextEncoder().encode(password).length > 72) {
      setError("Mật khẩu tối đa 72 byte UTF-8. Hãy dùng mật khẩu ngắn hơn.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      // Đăng nhập chỉ bằng email: đăng ký xong thì đăng nhập bằng email vừa nhập
      let email = username;
      if (mode === "register") {
        email = String(data.get("email")).trim();
        await register(
          username,
          email,
          password,
          institution ? Number(institution) : null,
          major ? Number(major) : null,
        );
      }
      onLogin(await login(email, password));
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <div className="auth-shell">
      <aside className="auth-story">
        <a className="brand" href="#">
          <span className="brand-symbol">
            <Icon name="book" size={24} />
          </span>
          knowledge<span className="brand-light">hub</span>
          <span className="brand-dot">.</span>
        </a>
        <div className="story-content">
          <span className="story-kicker">KHÔNG GIAN CỦA TRI THỨC</span>
          <h1>
            Mỗi kết nối.
            <br />
            Một khởi đầu <em>mới.</em>
          </h1>
          <p>
            Một tài khoản để kết nối, chia sẻ kiến thức và quản lý không gian
            của bạn.
          </p>
          <div className="story-illustration" aria-hidden="true">
            <div className="orbit orbit-one" />
            <div className="orbit orbit-two" />
            <div className="illustration-center">
              <Icon name="book" size={58} />
            </div>
            <div className="float-card float-a">
              <span className="mini-icon">
                <Icon name="users" />
              </span>
              <div>
                Kết nối cộng đồng<small>Cùng nhau phát triển</small>
              </div>
            </div>
            <div className="float-card float-b">
              <span className="mini-icon green">
                <Icon name="shield" />
              </span>
              <div>
                Tài khoản của bạn<small>Được bảo vệ mỗi ngày</small>
              </div>
            </div>
            <span className="decor-dot dot-a" />
            <span className="decor-dot dot-b" />
          </div>
        </div>
        <div className="story-footer">
          <span className="live-dot" /> Knowledge Hub · Học hỏi. Chia sẻ. Kết
          nối.
        </div>
      </aside>
      <main className="auth-main">
        <span className="top-note">Chào mừng bạn đến với Knowledge Hub</span>
        <div className="auth-panel">
          <div className="auth-tabs" aria-label="Chọn hình thức truy cập">
            <button
              className={mode === "login" ? "active" : ""}
              onClick={() => {
                setMode("login");
                setError("");
              }}
            >
              Đăng nhập
            </button>
            <button
              className={mode === "register" ? "active" : ""}
              onClick={() => {
                setMode("register");
                setError("");
              }}
            >
              Tạo tài khoản
            </button>
          </div>
          <span className="section-kicker">
            {mode === "login"
              ? "RẤT VUI ĐƯỢC GẶP LẠI BẠN"
              : "BẮT ĐẦU HÀNH TRÌNH"}
          </span>
          <h2>
            {mode === "login" ? `${greeting(dayPart())}, mừng bạn trở lại 👋` : "Tạo tài khoản mới"}
          </h2>
          <p className="muted">
            {mode === "login"
              ? "Đăng nhập để tiếp tục với không gian của bạn."
              : "Chỉ vài thông tin để trở thành một phần của cộng đồng."}
          </p>
          {notice && (
            <div className="notice" role="status">
              {notice}
            </div>
          )}
          {error && (
            <div className="alert" role="alert">
              {error}
            </div>
          )}
          <form onSubmit={submit} key={mode}>
            <fieldset disabled={busy}>
              <div className="field">
                {/* Đăng nhập chỉ bằng email; tên đăng nhập chỉ nhập (tùy chọn) khi tạo tài khoản */}
                <label htmlFor="auth-username">
                  {mode === "login" ? "Địa chỉ email" : "Tên đăng nhập"}
                </label>
                <input
                  id="auth-username"
                  aria-describedby={
                    mode === "register" ? "username-hint" : undefined
                  }
                  name="username"
                  type={mode === "login" ? "email" : "text"}
                  required={mode === "login"}
                  minLength={mode === "register" ? 3 : undefined}
                  maxLength={mode === "login" ? 254 : 50}
                  pattern={
                    mode === "register" ? "[a-zA-Z0-9_.-]{3,50}" : undefined
                  }
                  autoComplete={mode === "login" ? "email" : "username"}
                  placeholder={mode === "login" ? "ban@example.com" : "vd: nguyenvan.a"}
                />
                {mode === "register" && (
                  <small id="username-hint">
                    Tùy chọn. Bỏ trống để hệ thống tạo tên; bạn có thể đăng nhập
                    bằng email. Nếu nhập: 3–50 chữ/số hoặc _ . -.
                  </small>
                )}
              </div>
              {mode === "register" && (
                <label className="field">
                  Địa chỉ email
                  <input
                    name="email"
                    type="email"
                    maxLength={254}
                    required
                    autoComplete="email"
                    placeholder="ban@example.com"
                  />
                </label>
              )}
              <PasswordInput
                label="Mật khẩu"
                name="password"
                required
                minLength={mode === "register" ? 8 : undefined}
                maxLength={72}
                autoComplete={
                  mode === "login" ? "current-password" : "new-password"
                }
                placeholder={
                  mode === "login"
                    ? "Nhập mật khẩu của bạn"
                    : "Tạo mật khẩu tối thiểu 8 ký tự"
                }
                hint={
                  mode === "register"
                    ? "Tối thiểu 8 ký tự, tối đa 72 byte UTF-8."
                    : undefined
                }
              />
              {mode === "register" && (
                <PasswordInput
                  label="Xác nhận mật khẩu"
                  name="confirm"
                  required
                  minLength={8}
                  maxLength={72}
                  autoComplete="new-password"
                  placeholder="Nhập lại mật khẩu"
                />
              )}
              {mode === "register" && (
                <InstitutionPicker
                  institutionId={institution}
                  majorId={major}
                  onChange={(i, f) => {
                    setInstitution(i);
                    setMajor(f);
                  }}
                />
              )}
              {mode === "register" && (
                <p className="form-hint">
                  Không thấy trường hoặc ngành của bạn? Cứ đăng ký trước, sau đó vào Cài đặt để đề xuất thêm.
                </p>
              )}
              <button className="button primary full" type="submit">
                {busy
                  ? "Đang xử lý…"
                  : mode === "login"
                    ? "Đăng nhập"
                    : "Tạo tài khoản"}
                {!busy && <Icon name="arrow" size={18} />}
              </button>
            </fieldset>
          </form>
          <div className="safe-note">
            <Icon name="lock" size={15} />
            <span>Mật khẩu của bạn được bảo vệ.</span>
          </div>
        </div>
        <footer className="auth-footer">
          © {new Date().getFullYear()} Knowledge Hub
        </footer>
      </main>
    </div>
  );
}
