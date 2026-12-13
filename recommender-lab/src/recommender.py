"""Bộ gợi ý "Gợi ý cho bạn" dùng TF-IDF (bản script của notebook 13).

Mục "Tài liệu liên quan" ở trang chi tiết vẫn dùng câu SQL của web, không nằm ở đây.

Cách dùng (chạy trong thư mục recommender-lab):
    python src/recommender.py --user 129          # gợi ý cho người dùng 129
    python src/recommender.py --user 0            # người dùng không có lịch sử -> khởi động lạnh
    python src/recommender.py --guest             # khách chưa đăng nhập
    python src/recommender.py --user 129 --k 5    # lấy 5 gợi ý

Cần chạy trước notebook 08 (recommender_dataset.csv), 09–10 (vector TF-IDF) và 13 (cấu hình).
"""
import argparse
import json
import sys
from pathlib import Path

import numpy as np
import pandas as pd
from scipy import sparse
from sklearn.metrics.pairwise import cosine_similarity

DATA = Path(__file__).resolve().parent.parent / "dataset"


class Recommender:
    def __init__(self, data_dir=DATA):
        cfg_path = data_dir / "results" / "recommender_config.json"
        self.cfg = json.loads(cfg_path.read_text(encoding="utf-8")) if cfg_path.exists() else {
            "nua_doi": 30, "a_pho_bien": 0.1, "toi_da_cung_mon": 10,
            "event_weight": {"view": 1.0, "download": 3.0, "bookmark": 3.0}}

        self.docs = pd.read_csv(data_dir / "features" / "documents_model_input.csv")
        self.X = sparse.load_npz(data_dir / "features" / "tfidf_vectors.npz")
        self.vi_tri = {d: i for i, d in enumerate(self.docs["document_id"])}
        self.ma = self.docs["document_id"].to_numpy()
        self.mon = self.docs["subject_id"].to_numpy()
        self.nganh = self.docs["major_id"].to_numpy()

        tt = pd.read_csv(data_dir / "processed" / "recommender_dataset.csv",
                         usecols=["user_id", "document_id", "event", "created_at"])
        tt = tt.dropna(subset=["user_id"])
        tt["user_id"] = tt["user_id"].astype(int)
        tt["created_at"] = pd.to_datetime(tt["created_at"], format="mixed")
        self.tt = tt[tt["document_id"].isin(self.vi_tri)]
        self.users = pd.read_csv(data_dir / "raw" / "users.csv").set_index("id")

        self.sim = cosine_similarity(self.X)
        np.fill_diagonal(self.sim, 0)
        luot = self.tt.groupby("document_id").size()
        pb = np.log1p(self.docs["document_id"].map(luot).fillna(0).to_numpy(dtype=float))
        self.pho_bien = pb / pb.max()

    # ------------------------------------------------------------------ tiện ích
    def _da_dang(self, ung_vien, toi_da_cung_mon, k):
        chon, dem = [], {}
        for j in ung_vien:
            m = self.mon[j] if not pd.isna(self.mon[j]) else ("_", j)
            if dem.get(m, 0) >= toi_da_cung_mon:
                continue
            chon.append(j)
            dem[m] = dem.get(m, 0) + 1
            if len(chon) == k:
                break
        return chon

    def tieu_de(self, document_id):
        return self.docs.loc[self.vi_tri[document_id], "title"] if document_id in self.vi_tri else None

    def lich_su(self, user_id):
        g = self.tt[self.tt["user_id"] == user_id].sort_values("created_at")
        return g.assign(title=g["document_id"].map(self.tieu_de))

    # ------------------------------------------------------------------ gợi ý cho bạn
    def goi_y_cho_ban(self, user_id, k=10):
        ls = self.tt[self.tt["user_id"] == user_id]
        if ls.empty:
            return self.khoi_dong_lanh(user_id, k)
        w = ls["event"].map(self.cfg["event_weight"]).to_numpy(dtype=float)
        if self.cfg.get("nua_doi"):
            ngay = (ls["created_at"].max() - ls["created_at"]).dt.total_seconds().to_numpy() / 86400
            w = w * 0.5 ** (ngay / self.cfg["nua_doi"])
        idx = ls["document_id"].map(self.vi_tri).to_numpy()
        tong = sparse.csr_matrix((w, (np.zeros(len(idx), dtype=int), idx)), shape=(1, len(self.docs)))
        diem = cosine_similarity((tong @ self.X) / w.sum(), self.X).ravel()
        a = self.cfg["a_pho_bien"]
        diem = (1 - a) * diem + a * self.pho_bien
        da_xem = np.unique(idx)
        diem[da_xem] = -np.inf
        chon = self._da_dang(np.argsort(-diem)[: k * 5], self.cfg["toi_da_cung_mon"], k)
        vi_sao = ["Vì bạn đã xem: " + self.docs.loc[da_xem[np.argmax(self.sim[j, da_xem])], "title"] for j in chon]
        return pd.DataFrame({"document_id": self.ma[chon], "title": self.docs.loc[chon, "title"].values,
                             "diem": diem[chon].round(3), "ly_do": vi_sao})

    def khoi_dong_lanh(self, user_id=None, k=10):
        nganh = self.users["major_id"].get(user_id) if user_id in self.users.index else None
        diem, ly_do = self.pho_bien.copy(), "Phổ biến trên Knowledge Hub"
        if nganh is not None and not pd.isna(nganh) and (self.nganh == nganh).sum() >= k:
            diem = np.where(self.nganh == nganh, diem + 1, diem)
            ly_do = "Phổ biến trong ngành của bạn"
        chon = self._da_dang(np.argsort(-diem)[: k * 5], 2, k)
        return pd.DataFrame({"document_id": self.ma[chon], "title": self.docs.loc[chon, "title"].values,
                             "diem": self.pho_bien[chon].round(3), "ly_do": ly_do})


def main():
    ap = argparse.ArgumentParser(description="Thử gợi ý cho bạn (TF-IDF): nhập mã người dùng")
    g = ap.add_mutually_exclusive_group(required=True)
    g.add_argument("--user", type=int, help="mã người dùng")
    g.add_argument("--guest", action="store_true", help="khách chưa đăng nhập")
    ap.add_argument("--k", type=int, default=10, help="số gợi ý (mặc định 10)")
    args = ap.parse_args()

    sys.stdout.reconfigure(encoding="utf-8")
    pd.set_option("display.max_colwidth", 70)
    pd.set_option("display.width", 200)
    r = Recommender()

    if args.guest:
        print("Khách chưa đăng nhập\n")
        print(r.khoi_dong_lanh(None, k=args.k).to_string(index=False))
    else:
        ls = r.lich_su(args.user)
        print(f"Người dùng {args.user} – {ls['document_id'].nunique()} tài liệu đã tương tác")
        if len(ls):
            print(ls.drop_duplicates("document_id").tail(5)[["event", "title"]].to_string(index=False))
        print("\nGợi ý cho bạn:")
        print(r.goi_y_cho_ban(args.user, k=args.k).to_string(index=False))


if __name__ == "__main__":
    main()
