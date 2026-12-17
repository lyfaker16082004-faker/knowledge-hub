# Đọc chữ từ file tài liệu (PDF, DOCX, PPTX, TXT, MD). Giống bước 1 của phần nghiên cứu summarizer-lab.
# PDF trả thêm khối chữ + cỡ chữ (page_blocks) để clean_text.py phân biệt nội dung chính với tiêu đề, hộp thông tin.

import hashlib
import re
import zipfile


TOI_DA_TRANG = 300          # file dài hơn thì chỉ đọc 300 trang đầu


# ------------------------------------------------------------------ đọc từng loại file
def khoi_chu(trang_pdf):
    """Các khối chữ của 1 trang, theo thứ tự đọc (trên xuống, trái sang): chữ, cỡ chữ chính, có đậm không."""
    from collections import Counter
    ket_qua = []
    for khoi in trang_pdf.get_text("dict", sort=True)["blocks"]:
        if khoi.get("type") != 0:          # bỏ ảnh
            continue
        dong, co, dam, tong = [], Counter(), 0, 0
        for d in khoi["lines"]:
            dong.append("".join(s["text"] for s in d["spans"]))
            for s in d["spans"]:
                n = len(s["text"].strip())
                co[round(s["size"], 1)] += n
                tong += n
                dam += n if s["flags"] & 16 else 0
        if tong:
            ket_qua.append({"t": "\n".join(dong), "s": co.most_common(1)[0][0], "b": dam / tong > 0.6})
    return ket_qua


def doc_pdf(duong_dan):
    import pymupdf
    with pymupdf.open(duong_dan) as pdf:
        so_trang = pdf.page_count
        n = min(so_trang, TOI_DA_TRANG)
        trang = [pdf[i].get_text("text") for i in range(n)]
        khoi = [khoi_chu(pdf[i]) for i in range(n)]
    return so_trang, trang, khoi


def doc_docx(duong_dan):
    import docx
    tai_lieu = docx.Document(str(duong_dan))
    doan = [p.text for p in tai_lieu.paragraphs]
    for bang in tai_lieu.tables:
        for hang in bang.rows:
            doan.append(" | ".join(o.text.strip() for o in hang.cells))
    return None, ["\n".join(doan)]          # docx không có khái niệm trang cố định


def doc_pptx(duong_dan):
    """Đọc chữ từng slide thẳng từ XML (không cần cài python-pptx)."""
    with zipfile.ZipFile(duong_dan) as z:
        ten = sorted((n for n in z.namelist() if re.fullmatch(r"ppt/slides/slide\d+\.xml", n)),
                     key=lambda n: int(re.search(r"(\d+)", n.rsplit("/", 1)[1]).group(1)))
        trang = []
        for n in ten:
            xml = z.read(n).decode("utf-8", "replace")
            doan = re.findall(r"<a:p>.*?</a:p>", xml, flags=re.S)
            dong = ["".join(re.findall(r"<a:t>([^<]*)</a:t>", d)) for d in doan]
            trang.append("\n".join(x for x in dong if x.strip()))
    return len(trang), trang


def doc_van_ban(duong_dan):
    return None, [duong_dan.read_bytes().decode("utf-8", "replace")]


DOC_THEO_DUOI = {".pdf": doc_pdf, ".docx": doc_docx, ".pptx": doc_pptx, ".txt": doc_van_ban, ".md": doc_van_ban}


def trich_chu(duong_dan):
    duoi = duong_dan.suffix.lower()
    if duoi not in DOC_THEO_DUOI:
        return {"pages": None, "page_texts": [], "error": f"không hỗ trợ loại file {duoi}"}
    try:
        so_trang, trang, *khoi = DOC_THEO_DUOI[duoi](duong_dan)
        kq = {"pages": so_trang, "page_texts": trang, "error": None}
        if khoi:
            kq["page_blocks"] = khoi[0]
        return kq
    except Exception as loi:  # file hỏng / mã hóa -> ghi lỗi, không dừng cả lượt
        return {"pages": None, "page_texts": [], "error": f"{type(loi).__name__}: {loi}"[:300]}


def sha1(duong_dan):
    h = hashlib.sha1()
    with open(duong_dan, "rb") as f:
        for khoi in iter(lambda: f.read(1 << 20), b""):
            h.update(khoi)
    return h.hexdigest()
