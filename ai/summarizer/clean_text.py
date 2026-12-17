# Làm sạch chữ trích từ file, tách câu, chia đoạn. Quy tắc chọn ở bước 3 của phần nghiên cứu summarizer-lab.
# Chỉ phụ thuộc thư viện chuẩn + underthesea.
#
# Không tách từ, không chuyển chữ thường, không bỏ từ dừng: giữ văn bản tự nhiên vì bản tóm tắt lấy nguyên câu.
# Mỗi câu kèm số mục (tiêu đề mục trong PDF, slide trong PPTX) để tóm tắt theo từng phần.

import re
import unicodedata
from collections import Counter

TU_TOI_THIEU = 200          # file ít hơn: không tóm tắt (đọc thẳng)
TOKEN_MOI_DOAN = 900        # chia đoạn (dùng ở phần nghiên cứu; ViT5 đã bỏ)
TOKEN_MOI_AM_TIET = 1.2     # ước lượng; bước 4 đo lại bằng tokenizer thật
CAU_TOI_THIEU = 6           # câu ít hơn 6 âm tiết (thường là tiêu đề sót) thì bỏ

VN = set("ăâđêôơưàáảãạằắẳẵặầấẩẫậèéẻẽẹềếểễệìíỉĩịòóỏõọồốổỗộờớởỡợùúủũụừứửữựỳýỷỹỵ")
MUC_CUOI = re.compile(r"^(Tham khảo|Tài liệu tham khảo|Sách tham khảo|Nguồn tham khảo|Chú thích|Ghi chú|"
                      r"Liên kết ngoài|Liên kết|Đọc thêm|Xem thêm|Nghiên cứu thêm|Các bài liên hệ|Nguồn|Thư mục|"
                      r"References|External links|See also|Further reading|Notes)\s*$", re.I)
KET_CAU = re.compile(r"[.!?…:;]['\"”’)\]]*$")      # dòng kết thúc câu / ý


# ------------------------------------------------------------------ 3.1 phân loại
def ngon_ngu(van_ban):
    tu = re.findall(r"[^\W\d_]+", van_ban.lower())
    if not tu:
        return "none"
    return "vi" if sum(1 for w in tu if set(w) & VN) / len(tu) >= 0.1 else "en"


def phan_loai(van_ban):
    """Trả về (ngôn ngữ, có tóm tắt không, lý do)."""
    so_tu = len(van_ban.split())
    lang = ngon_ngu(van_ban)
    if so_tu == 0:
        return lang, False, "không có chữ"
    if so_tu < TU_TOI_THIEU:
        return lang, False, f"dưới {TU_TOI_THIEU} từ"
    return lang, True, ""


# ------------------------------------------------------------------ 3.2 làm sạch
def chuan_hoa_ky_tu(s):
    s = unicodedata.normalize("NFKC", s)          # dấu tiếng Việt dựng sẵn, 𝑂 -> O, nbsp -> khoảng trắng
    s = s.replace("­", "").replace("﻿", "")
    s = "".join(c for c in s if c in "\n\t" or unicodedata.category(c)[0] != "C")
    return s


def bo_rac_trong_dong(s):
    s = re.sub(r"\[(\d+|[a-zA-Z]|cần dẫn nguồn|cần chú thích|chú thích cần thiết|ghi chú \d+|note \d+)\]", "", s)
    s = re.sub(r"\(\s*htt\s?ps?\s?:[^()]*\)", "", s)               # (https://...), kể cả link bị ngắt dòng
    s = re.sub(r"https?://\S+", "", s)
    s = re.sub(r"\(\s*/[^()]*?/\s*\)", "", s)                     # phiên âm (/ˈpaɪθɑːn/)
    s = re.sub(r"\(\s*[,;]?\s*\)", "", s)                        # ngoặc rỗng còn lại
    s = re.sub(r"[ \t]+", " ", s)
    s = re.sub(r"\s+([,.;:!?])", r"\1", s)
    return s.strip()


def ket_thuc_cau(s):
    return bool(KET_CAU.search(s.rstrip()))


def noi_dong(dong):
    """Nối các dòng của 1 khối thành 1 đoạn: 'object-' + 'oriented' -> 'object-oriented'."""
    ket_qua = ""
    for d in (x.strip() for x in dong):
        if not d:
            continue
        if ket_qua.endswith("-") and d[:1].islower():
            ket_qua += d
        else:
            ket_qua = f"{ket_qua} {d}" if ket_qua else d
    return ket_qua


def la_danh_sach(khoi):
    """Khối >= 2 dòng, trung bình <= 4 từ / dòng, không kết thúc câu: danh sách tên (ngôn ngữ, hệ điều hành...)."""
    dong = [x for x in khoi.splitlines() if x.strip()]
    return (len(dong) >= 2 and sum(len(x.split()) for x in dong) / len(dong) <= 4
            and not ket_thuc_cau(dong[-1]))


def co_chu_chinh(khoi_trang):
    """Cỡ chữ của nội dung chính = cỡ chiếm nhiều ký tự nhất trong cả file."""
    dem = Counter()
    for trang in khoi_trang:
        for k in trang:
            dem[k["s"]] += len(k["t"])
    return dem.most_common(1)[0][0] if dem else None


def lam_sach_pdf(khoi_trang, tieu_de=None):
    """PDF: dựa vào cỡ chữ từng khối chữ.
    - nhỏ hơn chữ chính  -> bỏ (hộp thông tin, chú thích ảnh, chân trang, 'Lấy từ ...')
    - lớn hơn chữ chính, hoặc đậm và ngắn -> tiêu đề mục: không đưa vào nội dung, làm ranh giới mục;
      gặp mục Tham khảo / Liên kết ngoài... (ở nửa sau file) thì dừng
    - bằng chữ chính -> nội dung; khối bị ngắt giữa câu (qua cột / qua trang) được nối với khối trước
    Trả về list (số thứ tự mục, đoạn văn); tieu_de (dict) nhận {số mục: tên mục}."""
    co = co_chu_chinh(khoi_trang)
    if co is None:
        return []
    tong_trang = len(khoi_trang)
    doan, muc = [], 0
    for so_trang, trang in enumerate(khoi_trang):
        for k in trang:
            chu = noi_dong(chuan_hoa_ky_tu(k["t"]).splitlines())
            if not chu:
                continue
            if k["s"] < co - 0.5:
                continue
            if la_danh_sach(k["t"]) or "ISBN" in chu:      # danh sách tên, mục sách tham khảo
                continue
            if k["s"] > co + 0.5 or (k["b"] and len(chu.split()) <= 10 and not ket_thuc_cau(chu)):
                if MUC_CUOI.match(chu.rstrip(".")) and so_trang >= tong_trang // 2:
                    return doan
                muc += 1
                if tieu_de is not None:
                    tieu_de[muc] = chu[:120]
                continue
            if doan and doan[-1][0] == muc and not ket_thuc_cau(doan[-1][1]) and chu[:1].islower():
                doan[-1] = (muc, doan[-1][1] + " " + chu)
            else:
                doan.append((muc, chu))
    return doan


def la_ten_muc(d):
    """Dòng đầu slide dùng được làm tên mục: ngắn, không kết thúc câu, không phải dòng code."""
    return (len(d.split()) <= 12 and not ket_thuc_cau(d) and not re.search(r"[{}();=<>*/\\]|^__|^#", d)
            and bool(re.search(r"[^\W\d_]{3,}", d)))


def lam_sach_dong(trang, tieu_de=None):
    """DOCX / PPTX / TXT / MD: mỗi dòng (đoạn Word, dòng slide) là một đoạn; bỏ dòng lặp mọi trang.
    Mỗi trang / slide là một mục; dòng đầu ngắn của slide được lấy làm tên mục."""
    trang = bo_dong_lap_moi_trang([chuan_hoa_ky_tu(t) for t in trang])
    doan = []
    for so, t in enumerate(trang):
        for d in t.splitlines():
            d = d.strip()
            if d and MUC_CUOI.match(d) and so >= len(trang) // 2 and len(trang) > 1:
                return doan
            if d:
                if tieu_de is not None and so not in tieu_de and len(trang) > 1:
                    tieu_de[so] = d[:120] if la_ten_muc(d) else None
                doan.append((so, d))
    return doan


def bo_dong_lap_moi_trang(trang):
    """Đầu / chân trang: dòng xuất hiện ở >= 50% số trang (chỉ khi có từ 4 trang)."""
    if len(trang) < 4:
        return trang
    dem = Counter(d for t in trang for d in {x.strip() for x in t.splitlines() if x.strip()})
    lap = {d for d, n in dem.items() if n >= 0.5 * len(trang)}
    return ["\n".join(x for x in t.splitlines() if x.strip() not in lap) for t in trang]


def lam_sach(tep, tieu_de=None):
    """tep: 1 dòng của texts.jsonl (có page_texts, PDF có thêm page_blocks).
    Trả về list (mục, đoạn văn) đã sạch rác."""
    if tep.get("page_blocks"):
        doan = lam_sach_pdf(tep["page_blocks"], tieu_de)
    else:
        doan = lam_sach_dong(tep["page_texts"], tieu_de)
    ket_qua = []
    for muc, d in doan:
        d = bo_rac_trong_dong(d)
        if len(d.split()) < 3 or not re.search(r"[^\W\d_]{2,}", d):
            continue
        if len(d.split()) < 12 and not ket_thuc_cau(d):     # mục danh sách / tiêu đề lẻ còn sót
            continue
        ket_qua.append((muc, d))
    return ket_qua


# ------------------------------------------------------------------ 3.3 tách câu
def tach_cau(doan, lang="vi"):
    """doan: list (mục, đoạn). Trả về list (mục, câu); bỏ câu quá ngắn."""
    if lang == "vi":
        from underthesea import sent_tokenize
    cau = []
    for muc, d in doan:
        ds = sent_tokenize(d) if lang == "vi" else re.split(r"(?<=[.!?])\s+(?=[A-Z0-9])", d)
        for c in ds:
            c = c.strip()
            if len(c.split()) >= CAU_TOI_THIEU:
                cau.append((muc, c))
    return cau


# ------------------------------------------------------------------ 3.4 chia đoạn
def uoc_luong_token(s):
    return int(round(len(s.split()) * TOKEN_MOI_AM_TIET))


def chia_doan(cau, toi_da=TOKEN_MOI_DOAN):
    """Gom câu liên tiếp thành đoạn <= toi_da token, không cắt giữa câu.
    Sang mục mới mà đoạn đang gom đã quá nửa thì ngắt luôn (ưu tiên ngắt ở ranh giới mục).
    Câu dài hơn toi_da (hiếm) thì cắt theo từ."""
    ket_qua, hien_tai, dem, muc_truoc = [], [], 0, None

    def dong_doan():
        nonlocal hien_tai, dem
        if hien_tai:
            ket_qua.append(" ".join(hien_tai))
        hien_tai, dem = [], 0

    for muc, c in cau:
        t = uoc_luong_token(c)
        if t > toi_da:
            dong_doan()
            tu, buoc = c.split(), int(toi_da / TOKEN_MOI_AM_TIET)
            ket_qua += [" ".join(tu[k:k + buoc]) for k in range(0, len(tu), buoc)]
            continue
        if dem + t > toi_da or (muc != muc_truoc and dem > toi_da / 2):
            dong_doan()
        hien_tai.append(c)
        dem += t
        muc_truoc = muc
    dong_doan()
    return ket_qua


# ------------------------------------------------------------------ cả bước
def xu_ly(tep):
    """tep: 1 dòng của texts.jsonl -> dict kết quả cho 1 nội dung file."""
    tho = "\n".join(tep.get("page_texts") or [])
    lang, tom_tat, ly_do = phan_loai(tho)
    kq = {"lang": lang, "summarize": tom_tat, "reason": ly_do, "words_raw": len(tho.split())}
    if not tom_tat:
        return {**kq, "words_clean": None, "paragraphs": [], "sentences": [], "sentence_section": [],
                "section_titles": {}, "chunks": []}
    tieu_de = {}
    doan = lam_sach(tep, tieu_de)
    cau = tach_cau(doan, lang)
    return {**kq, "words_clean": sum(len(c.split()) for _, c in cau), "paragraphs": [d for _, d in doan],
            "sentences": [c for _, c in cau], "sentence_section": [m for m, _ in cau],
            "section_titles": {m: t for m, t in tieu_de.items() if t}, "chunks": chia_doan(cau)}
