"""
Bước 1 của pipeline: lấy văn bản từ file tài liệu.

Hỗ trợ đủ 8 loại file Knowledge Hub nhận: PDF, DOCX, PPTX, PPT, MD, TXT, ZIP, RAR.
Chỉ đọc file, không chạy bất kỳ thứ gì nằm trong file.
"""
import re
import shutil
import struct
import subprocess
import zipfile
from dataclasses import dataclass
from pathlib import Path
from xml.etree import ElementTree

# Giới hạn văn bản gửi cho model (~100.000 token). Vượt quá thì cắt và GHI RÕ là đã cắt.
MAX_CHARS = 400_000

# Đuôi file coi là văn bản khi đọc bên trong ZIP / RAR
TEXT_MEMBER_EXT = {'.md', '.txt', '.rst', '.py', '.java', '.js', '.ts', '.html', '.css', '.sql',
                   '.json', '.xml', '.yml', '.yaml', '.c', '.cpp', '.h', '.csv'}

RAR_TOOLS = [r'C:\Program Files\WinRAR\UnRAR.exe', r'C:\Program Files\WinRAR\Rar.exe', 'unrar']


@dataclass
class Extracted:
    text: str          # văn bản đã lấy (có thể đã cắt)
    kind: str          # loại file: PDF, DOCX, ...
    pages: int | None  # số trang / slide nếu biết
    truncated: bool    # True nếu đã cắt bớt do quá dài
    note: str = ''     # ghi chú thêm (VD: file ZIP chỉ đọc được danh sách)


def extract(path: Path) -> Extracted:
    ext = path.suffix.lower()
    handlers = {
        '.pdf': _pdf, '.docx': _docx, '.pptx': _pptx, '.ppt': _ppt,
        '.md': _plain, '.txt': _plain, '.zip': _zip, '.rar': _rar,
    }
    if ext not in handlers:
        raise ValueError(f'Không hỗ trợ loại file {ext}')
    text, pages, note = handlers[ext](path)
    text = _clean(text)
    truncated = len(text) > MAX_CHARS
    if truncated:
        text = text[:MAX_CHARS]
    return Extracted(text=text, kind=ext[1:].upper(), pages=pages, truncated=truncated, note=note)


# ---------- Từng loại file ----------

def _pdf(path):
    from pypdf import PdfReader
    reader = PdfReader(str(path))
    parts = []
    for number, page in enumerate(reader.pages, start=1):
        parts.append(f'\n[Trang {number}]\n{page.extract_text() or ""}')
    return ''.join(parts), len(reader.pages), ''


def _docx(path):
    with zipfile.ZipFile(path) as z:
        xml = z.read('word/document.xml')
    root = ElementTree.fromstring(xml)
    w = '{http://schemas.openxmlformats.org/wordprocessingml/2006/main}'
    paragraphs = [''.join(t.text or '' for t in p.iter(f'{w}t')) for p in root.iter(f'{w}p')]
    return '\n'.join(p for p in paragraphs if p.strip()), None, ''


def _pptx(path):
    a = '{http://schemas.openxmlformats.org/drawingml/2006/main}'
    with zipfile.ZipFile(path) as z:
        slides = sorted((n for n in z.namelist() if re.fullmatch(r'ppt/slides/slide\d+\.xml', n)),
                        key=lambda n: int(re.search(r'\d+', n.rsplit('/', 1)[1]).group()))
        parts = []
        for number, name in enumerate(slides, start=1):
            root = ElementTree.fromstring(z.read(name))
            lines = [''.join(t.text or '' for t in p.iter(f'{a}t')) for p in root.iter(f'{a}p')]
            parts.append(f'\n[Slide {number}]\n' + '\n'.join(l for l in lines if l.strip()))
    return ''.join(parts), len(slides), ''


def _ppt(path):
    """PowerPoint 97-2003: quét các bản ghi chữ (TextCharsAtom 0x0FA0, TextBytesAtom 0x0FA8)."""
    data = path.read_bytes()
    texts, i = [], 0
    while i + 8 <= len(data):
        ver_inst, rec_type, rec_len = struct.unpack_from('<HHI', data, i)
        if (ver_inst & 0x000F) == 0 and rec_type in (0x0FA0, 0x0FA8) and 0 < rec_len < 100_000 \
                and i + 8 + rec_len <= len(data):
            raw = data[i + 8:i + 8 + rec_len]
            text = raw.decode('utf-16-le', 'ignore') if rec_type == 0x0FA0 else raw.decode('cp1252', 'ignore')
            if sum(ch.isprintable() or ch in '\r\n\t' for ch in text) >= 0.9 * len(text):
                texts.append(text.replace('\r', '\n'))
                i += 8 + rec_len
                continue
        i += 1
    return '\n'.join(texts), None, 'PPT cũ: chỉ lấy được phần chữ, không có thứ tự slide chắc chắn'


def _plain(path):
    raw = path.read_bytes()
    for encoding in ('utf-8-sig', 'cp1258', 'latin-1'):
        try:
            return raw.decode(encoding), None, ''
        except UnicodeDecodeError:
            continue
    return raw.decode('utf-8', 'ignore'), None, ''


def _zip(path):
    parts, names = [], []
    with zipfile.ZipFile(path) as z:
        for info in z.infolist():
            if info.is_dir():
                continue
            names.append(info.filename)
            if Path(info.filename).suffix.lower() in TEXT_MEMBER_EXT and info.file_size < 2_000_000:
                parts.append(f'\n[File {info.filename}]\n' + z.read(info).decode('utf-8', 'ignore'))
            if sum(len(p) for p in parts) > MAX_CHARS:
                break
    listing = 'Danh sách file trong gói:\n' + '\n'.join(names[:500])
    return listing + '\n' + ''.join(parts), None, f'{len(names)} file trong gói ZIP'


def _rar(path):
    tool = next((t for t in RAR_TOOLS if Path(t).exists() or shutil.which(t)), None)
    if not tool:
        return '', None, 'Không có WinRAR/UnRAR để đọc file RAR'
    listing = subprocess.run([tool, 'lb', str(path)], capture_output=True, text=True, check=True).stdout
    names = [n for n in listing.splitlines() if n.strip()]
    parts = []
    for name in names:
        if Path(name).suffix.lower() in TEXT_MEMBER_EXT:
            # "p -inul": in nội dung file ra stdout (chỉ đọc, không giải nén ra đĩa)
            content = subprocess.run([tool, 'p', '-inul', str(path), name], capture_output=True).stdout
            parts.append(f'\n[File {name}]\n' + content.decode('utf-8', 'ignore'))
        if sum(len(p) for p in parts) > MAX_CHARS:
            break
    return 'Danh sách file trong gói:\n' + '\n'.join(names) + '\n' + ''.join(parts), None, \
        f'{len(names)} file trong gói RAR'


def _clean(text: str) -> str:
    text = text.replace('\x00', '')
    text = re.sub(r'[ \t]+\n', '\n', text)
    text = re.sub(r'\n{3,}', '\n\n', text)
    return text.strip()
