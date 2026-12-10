"""
Pipeline tóm tắt tài liệu bằng Claude (chạy độc lập, chưa nối vào Knowledge Hub).

    Thư mục tài liệu ──► extract (lấy văn bản) ──► summarize (Claude) ──► output/

Kết quả:
    output/text/<file>.txt        văn bản đã trích (để kiểm tra bước 1)
    output/summaries/<file>.json  tóm tắt từng tài liệu
    output/summaries.jsonl        gộp tất cả, mỗi dòng một tài liệu
    output/report.md              bảng tổng hợp dễ đọc

Chạy lại không tốn thêm tiền: tài liệu đã có file JSON thì bỏ qua (dùng --force để làm lại).

Ví dụ:
    python pipeline.py ../web-docs --dry-run        # chỉ trích văn bản + ước lượng chi phí, KHÔNG gọi API
    python pipeline.py ../web-docs --limit 2        # tóm tắt thử 2 tài liệu
    python pipeline.py ../web-docs                  # tóm tắt tất cả
"""
import argparse
import json
import sys
import time
from pathlib import Path

from extract import extract

SUPPORTED = {'.pdf', '.docx', '.pptx', '.ppt', '.md', '.txt', '.zip', '.rar'}

# Giá mỗi 1 triệu token (USD) để ước lượng chi phí
PRICES = {
    'claude-opus-5-5': (4.00, 20.00),
    'claude-sonnet-5-5': (2.00, 10.00),
    'claude-haiku-5-5': (0.10, 0.50),
}


def main():
    parser = argparse.ArgumentParser(description='Tóm tắt tài liệu bằng Claude')
    parser.add_argument('folder', type=Path, help='Thư mục chứa tài liệu')
    parser.add_argument('--out', type=Path, default=Path('output'), help='Thư mục kết quả (mặc định: output)')
    parser.add_argument('--model', default='claude-opus-5-5', help='Model Claude (mặc định: claude-opus-5-5)')
    parser.add_argument('--dry-run', action='store_true', help='Chỉ trích văn bản, không gọi API')
    parser.add_argument('--limit', type=int, help='Chỉ xử lý N tài liệu đầu')
    parser.add_argument('--force', action='store_true', help='Tóm tắt lại cả tài liệu đã có kết quả')
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding='utf-8')

    files = sorted(p for p in args.folder.iterdir() if p.is_file() and p.suffix.lower() in SUPPORTED)
    if args.limit:
        files = files[:args.limit]
    if not files:
        sys.exit(f'Không có tài liệu nào trong {args.folder}')

    text_dir = args.out / 'text'
    summary_dir = args.out / 'summaries'
    text_dir.mkdir(parents=True, exist_ok=True)
    summary_dir.mkdir(parents=True, exist_ok=True)

    client = None
    if not args.dry_run:
        from summarize import SummaryError, make_client, summarize
        client = make_client()

    price_in, price_out = PRICES.get(args.model, (0, 0))
    total_in = total_out = 0
    estimated_tokens = 0
    print(f'{len(files)} tài liệu, model: {args.model}{" (dry-run)" if args.dry_run else ""}\n')

    for path in files:
        result_path = summary_dir / f'{path.name}.json'
        if result_path.exists() and not args.force and not args.dry_run:
            print(f'  (đã có) {path.name}')
            continue

        # ---- Bước 1: trích văn bản ----
        try:
            extracted = extract(path)
        except Exception as error:  # file hỏng / không đọc được
            print(f'  LỖI đọc {path.name}: {error}')
            continue
        (text_dir / f'{path.name}.txt').write_text(extracted.text, encoding='utf-8')
        tokens = len(extracted.text) // 4  # ước lượng thô: ~4 ký tự / token
        estimated_tokens += tokens
        flag = ' [đã cắt]' if extracted.truncated else ''
        info = f'{extracted.kind:5} {len(extracted.text):>8,} ký tự (~{tokens:,} token){flag}'

        if args.dry_run:
            print(f'  {path.name:42} {info}')
            continue
        if not extracted.text.strip():
            print(f'  BỎ QUA {path.name}: không lấy được chữ nào ({extracted.note})')
            continue

        # ---- Bước 2: gọi Claude ----
        started = time.time()
        try:
            summary, usage = summarize(client, path.name, extracted, args.model)
        except SummaryError as error:
            print(f'  LỖI tóm tắt {path.name}: {error}')
            continue
        total_in += usage.input_tokens
        total_out += usage.output_tokens

        # ---- Bước 3: lưu kết quả ----
        record = {
            'file': path.name,
            'loai_file': extracted.kind,
            'so_trang': extracted.pages,
            'da_cat_bot': extracted.truncated,
            'model': args.model,
            'input_tokens': usage.input_tokens,
            'output_tokens': usage.output_tokens,
            **summary.model_dump(),
        }
        result_path.write_text(json.dumps(record, ensure_ascii=False, indent=2), encoding='utf-8')
        print(f'  OK {path.name:42} {info}  {time.time() - started:.0f}s')

    if args.dry_run:
        cost = estimated_tokens / 1e6 * price_in + len(files) * 1000 / 1e6 * price_out
        print(f'\nƯớc lượng: ~{estimated_tokens:,} token đầu vào, khoảng ${cost:.2f} với {args.model}.')
        print('Đây là số ước lượng thô; số thật in ra sau khi chạy không có --dry-run.')
        return

    write_report(summary_dir, args.out)
    cost = total_in / 1e6 * price_in + total_out / 1e6 * price_out
    print(f'\nLần chạy này: {total_in:,} token vào, {total_out:,} token ra, khoảng ${cost:.2f}.')
    print(f'Kết quả: {args.out / "report.md"}')


def write_report(summary_dir: Path, out: Path):
    records = [json.loads(p.read_text(encoding='utf-8')) for p in sorted(summary_dir.glob('*.json'))]
    with open(out / 'summaries.jsonl', 'w', encoding='utf-8') as f:
        for r in records:
            f.write(json.dumps(r, ensure_ascii=False) + '\n')

    lines = ['# Tóm tắt tài liệu', '']
    for r in records:
        lines += [f'## {r["file"]}', '',
                  f'**Loại:** {r["loai_file"]} · **Trình độ:** {r["trinh_do"]} · '
                  f'**Ngôn ngữ gốc:** {r["ngon_ngu_goc"]}' + (' · *đã cắt bớt*' if r['da_cat_bot'] else ''), '',
                  r['tom_tat'], '', '**Ý chính:**']
        lines += [f'- {y}' for y in r['y_chinh']]
        lines += ['', f'**Phù hợp với:** {r["doi_tuong_phu_hop"]}',
                  f'**Từ khóa:** {", ".join(r["tu_khoa"])}', '']
    (out / 'report.md').write_text('\n'.join(lines), encoding='utf-8')


if __name__ == '__main__':
    main()
