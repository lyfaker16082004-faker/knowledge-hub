# Cách tóm tắt dùng trên web: TextRank ưu tiên đầu bài (tom_tat_trich), chọn 3 câu có sẵn trong bài nên không bịa.
# Chọn ở bước 4 của phần nghiên cứu summarizer-lab (so với 3 câu đầu, TextRank thuần, ViT5 - ViT5 bị loại vì bịa).

import math
import re
from collections import Counter

import numpy as np


# ------------------------------------------------------------------ 3 câu đầu
def lead(cau, k=3):
    return cau[:k]


# ------------------------------------------------------------------ TextRank
def _tu(c):
    am = re.findall(r"[^\W_]+", c.lower())
    return am + [f"{a}_{b}" for a, b in zip(am, am[1:])]      # âm tiết + cặp âm tiết (từ ghép tiếng Việt)


def textrank(cau, k=3, d=0.85, trung_lap=0.5, vi_tri=0.15):
    """Chọn k câu, trả về theo thứ tự trong bài.
    - Độ giống giữa 2 câu: cosine TF-IDF (âm tiết + cặp âm tiết).
    - PageRank trên đồ thị câu; cộng nhẹ ưu tiên câu đầu bài (vi_tri) vì đoạn mở đầu thường nêu ý chính.
    - Bỏ câu quá giống câu đã chọn (cosine > trung_lap) để không lặp ý."""
    n = len(cau)
    if n <= k:
        return list(cau)
    tu = [_tu(c) for c in cau]
    df = Counter(w for t in tu for w in set(t))
    idf = {w: math.log(n / df[w]) + 1 for w in df}
    vocab = {w: i for i, w in enumerate(df)}
    m = np.zeros((n, len(vocab)))
    for i, t in enumerate(tu):
        for w, c in Counter(t).items():
            m[i, vocab[w]] = c * idf[w]
    m /= np.linalg.norm(m, axis=1, keepdims=True) + 1e-9
    sim = m @ m.T
    np.fill_diagonal(sim, 0)
    tong = sim.sum(axis=1, keepdims=True)
    p = np.divide(sim, tong, out=np.full_like(sim, 1 / n), where=tong > 0)
    r = np.full(n, 1 / n)
    for _ in range(100):
        moi = (1 - d) / n + d * p.T @ r
        if np.abs(moi - r).sum() < 1e-8:
            break
        r = moi
    diem = r / r.max() + vi_tri * np.exp(-np.arange(n) / max(n * 0.1, 1))
    chon = []
    for i in np.argsort(-diem):
        if all(sim[i, j] <= trung_lap for j in chon):
            chon.append(int(i))
        if len(chon) == k:
            break
    return [cau[i] for i in sorted(chon)]


# ------------------------------------------------------------------ cách được chọn ở bước 4
DINH_NGHIA = re.compile(r"\s(là|is|are|refers to)\s")
CAU_DAI_NHAT = 60          # câu dài hơn (thường là liệt kê dài) không đưa vào bản tóm tắt


def tom_tat_trich(cau, k=3):
    """TextRank có ưu tiên đầu bài:
    - bỏ câu kết thúc bằng ':' (câu dẫn vào danh sách) và câu > 60 âm tiết;
    - câu đầu là câu định nghĩa ('X là ...') thì luôn giữ, TextRank chọn thêm k-1 câu;
    - ưu tiên vị trí mạnh (vi_tri=1.0): phần mở đầu thường nêu ý chính, nhưng vẫn bỏ qua được
      phần mở đầu không có nội dung (tên tác giả, mục lục...)."""
    loc = [c for c in cau if not c.rstrip().endswith(":") and len(c.split()) <= CAU_DAI_NHAT] or list(cau)
    if len(loc) <= k:
        return loc
    if DINH_NGHIA.search(loc[0]):
        return [loc[0]] + textrank(loc[1:], k=k - 1, vi_tri=1.0)
    return textrank(loc, k=k, vi_tri=1.0)


# ------------------------------------------------------------------ bản chia phần (textrank-sections-v2)
# 3 câu không đủ cho tài liệu dài -> Tổng quan (3 câu) + mỗi phần lớn 1-2 câu tiêu biểu.
CAU_RAC = re.compile(
    r"licen[cs]e|copyright|©|creative commons|all rights reserved|bản quyền|giấy phép|"
    r"property of (their|its) (respective )?owners|trademark|thương hiệu của", re.I)
CAU_LENH = re.compile(           # câu hướng dẫn làm bài / thao tác / câu hỏi thiếu dấu "?" (phiếu bài tập, slide)
    r"^(now\s+|then\s+|next,?\s+|first,?\s+|please\s+)?"
    r"(type|write|rewrite|click|run|open|answer|discuss|complete|fill|enter|press|save|select|draw|describe|explain|"
    r"identify|use|edit|modify|look|copy|define|consider|try|compare|predict|list|show|find|create|add|remove|"
    r"change|check|test|record|read|review|examine|repeat|let['’]s|what|which|why|"
    r"hãy|em hãy|bấm|nhấn|gõ|nhập|trả lời|thảo luận|điền|chọn|giải thích|mô tả|viết|tính|cho biết|xác định|"
    r"tìm|so sánh|vẽ|liệt kê)\b", re.I)
CHU_VIET = set("ăâđêôơưàáảãạằắẳẵặầấẩẫậèéẻẽẹềếểễệìíỉĩịòóỏõọồốổỗộờớởỡợùúủũụừứửữựỳýỷỹỵ")
CAU_TOI_THIEU_TOM_TAT = 8        # câu tóm tắt phải >= 8 âm tiết
TOI_DA_CAU_TEXTRANK = 1500       # tài liệu rất dài: lấy mẫu để TextRank không chậm


def la_cau_rac(c):
    """Câu không nên đưa vào tóm tắt: bản quyền / giấy phép, câu hỏi, câu hướng dẫn, mảnh slide, nhiều ký hiệu."""
    s = c.strip()
    if len(s.split()) < CAU_TOI_THIEU_TOM_TAT or len(s.split()) > CAU_DAI_NHAT:
        return True
    if s.endswith("?") or s.endswith(":") or CAU_RAC.search(s) or CAU_LENH.match(s):
        return True
    if set(s.lower()) & CHU_VIET and not re.search(r"[.!…;]['\"”’)\]]*$", s):
        return True                                   # câu tiếng Việt không có dấu kết câu: thường là danh sách dính liền
    chu = sum(ch.isalpha() for ch in s)
    if chu < 0.6 * len(s.replace(" ", "")):          # dòng code / công thức
        return True
    tu = [w for w in s.split() if w[:1].isalpha()]
    return len(tu) >= 6 and sum(w[0].isupper() for w in tu) >= 0.6 * len(tu)   # dòng mục lục / tiêu đề ghép


def _lay_mau(cau, toi_da=TOI_DA_CAU_TEXTRANK):
    """Giữ phần đầu + lấy đều phần còn lại, vẫn theo thứ tự trong bài."""
    if len(cau) <= toi_da:
        return cau
    dau = toi_da // 5
    buoc = (len(cau) - dau) / (toi_da - dau)
    return cau[:dau] + [cau[dau + int(i * buoc)] for i in range(toi_da - dau)]


def so_phan_hien(so_tu):
    if so_tu < 1000:
        return 0
    return 4 if so_tu < 5000 else 8


def chia_phan(cau, muc, ten_muc, so_phan):
    """Gom câu thành các phần theo mục của tài liệu; mục quá nhỏ nhập vào mục trước.
    Tài liệu không có mục (Word, TXT) thì chia đều theo số câu. Trả về list (tên, [câu])."""
    nhom = []                                     # [(tên, [câu])]
    for c, m in zip(cau, muc):
        if nhom and nhom[-1][0] == m:
            nhom[-1][2].append(c)
        else:
            nhom.append((m, ten_muc.get(m), [c]))
    nho_nhat = max(4, len(cau) // 25)
    gop = []
    for m, ten, ds in nhom:                      # mục trước còn nhỏ (hoặc cùng tên) thì gộp tiếp, đủ lớn thì mở phần mới
        if gop and (len(gop[-1][1]) < nho_nhat or (ten and ten == gop[-1][0])):
            gop[-1] = (gop[-1][0] or ten, gop[-1][1] + ds)
        else:
            gop.append((ten, list(ds)))
    if len(gop) >= 2 and len(gop[-1][1]) < nho_nhat:   # phần cuối quá nhỏ: nhập vào phần trước
        ten, ds = gop.pop()
        gop[-1] = (gop[-1][0] or ten, gop[-1][1] + ds)
    gon = []                                     # các phần liền nhau cùng tên (vd nhiều slide cùng tiêu đề) -> một phần
    for ten, ds in gop:
        if gon and ten and ten == gon[-1][0]:
            gon[-1] = (ten, gon[-1][1] + ds)
        else:
            gon.append((ten, ds))
    gop = gon
    if len(gop) < 2 and so_phan:                  # không có mục: chia đều
        k = min(so_phan, max(2, len(cau) // 15))
        buoc = math.ceil(len(cau) / k)
        gop = [(None, cau[i:i + buoc]) for i in range(0, len(cau), buoc)]
    return gop


def tom_tat_theo_phan(cau, muc=None, ten_muc=None, so_tu=None):
    """Trả về {"overview": [3 câu], "sections": [{"title", "sentences"}]}. Mọi câu lấy nguyên văn trong bài."""
    muc = muc if muc is not None else [0] * len(cau)
    ten_muc = ten_muc or {}
    so_tu = so_tu if so_tu is not None else sum(len(c.split()) for c in cau)
    giu = [i for i, c in enumerate(cau) if not la_cau_rac(c)] or list(range(len(cau)))
    cau_loc, muc_loc = [cau[i] for i in giu], [muc[i] for i in giu]

    tong_quan = tom_tat_trich(_lay_mau(cau_loc), k=3)
    so_phan = so_phan_hien(so_tu)
    if not so_phan:
        return {"overview": tong_quan, "sections": []}

    da_chon = set(tong_quan)
    phan = chia_phan(cau_loc, muc_loc, ten_muc, so_phan)
    lon_nhat = sorted(range(len(phan)), key=lambda i: -len(phan[i][1]))[:so_phan]
    ket_qua = []
    for i in sorted(lon_nhat):                    # giữ thứ tự trong bài
        ten, ds = phan[i]
        ung_vien = [c for c in ds if c not in da_chon]
        if len(ung_vien) < 2:
            continue
        k = 2 if so_tu >= 5000 and len(ung_vien) >= 30 else 1
        chon = textrank(_lay_mau(ung_vien), k=k, vi_tri=0.3)
        da_chon.update(chon)
        if ten and ket_qua and ket_qua[-1]["title"] in (ten, f"{ten} (tiếp)"):
            ten = f"{ten} (tiếp)"
        ket_qua.append({"title": ten, "sentences": chon})
    return {"overview": tong_quan, "sections": ket_qua}
