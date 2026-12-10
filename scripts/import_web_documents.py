"""
Đưa một số tài liệu có giấy phép mở (lấy từ internet) vào thư viện Knowledge Hub,
để thư viện có đủ các loại file: PPTX, DOCX, ZIP, PDF.

Script sẽ:
  1. Tải file về thư mục --folder (file đã có sẵn thì không tải lại)
  2. Đăng tài liệu bằng tài khoản thành viên mẫu (ghi rõ nguồn và giấy phép trong mô tả)
  3. Đăng nhập quản trị viên quantri và duyệt tài liệu

Cần chạy scripts/seed_demo_data.py và scripts/create-demo-admin.sql trước.

Cách chạy (backend phải đang chạy ở cổng 8080):
    python scripts/import_web_documents.py --folder web-docs
"""
import argparse
import json
import os
import subprocess
import sys
import urllib.request

# Dùng lại các hàm gọi API của script dữ liệu mẫu
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from seed_demo_data import (ADMIN_PASSWORD, ADMIN_USERNAME, DEMO_PASSWORD, Api, category_ids,  # noqa: E402
                            multipart, my_document_titles)

# =========================================================
# DANH SÁCH TÀI LIỆU LẤY TỪ INTERNET
# =========================================================

WEB_DOCUMENTS = [
    {
        'author': 'doquangminh',
        'file': 'KITE-OpenCL-course.pptx',
        'url': 'https://github.com/HandsOnOpenCL/Lecture-Slides/releases/download/v1.2/KITE-OpenCL-course.pptx',
        'type': 'application/vnd.openxmlformats-officedocument.presentationml.presentation',
        'title': 'Slide khóa học Lập trình song song với OpenCL (Đại học Bristol)',
        'summary': 'Bộ slide bài giảng tiếng Anh về lập trình song song trên GPU/CPU với OpenCL: '
                   'mô hình nền tảng, bộ nhớ, kernel và tối ưu hiệu năng.',
        'category': 'Công nghệ phần mềm',
        'level': 'ADVANCED',
        'tags': ['opencl', 'lập trình song song', 'slide'],
        'source': 'Simon McIntosh-Smith, Tom Deakin (University of Bristol) — HandsOnOpenCL Lecture Slides v1.2',
        'license': 'Creative Commons Attribution 3.0 (CC BY 3.0)',
        'page': 'https://github.com/HandsOnOpenCL/Lecture-Slides',
    },
    {
        'author': 'vuthiha',
        'file': 'POGIL.docx',
        'url': 'https://cs.calvin.edu/courses/cs/108/24fa/POGIL.docx',
        'type': 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
        'title': 'Phiếu bài tập nhóm POGIL môn Nhập môn lập trình Python (Calvin University)',
        'summary': 'Phiếu hoạt động học nhóm tiếng Anh theo phương pháp POGIL, dùng cho môn CS108 '
                   'nhập môn lập trình Python.',
        'category': 'Lập trình Python',
        'level': 'BEGINNER',
        'tags': ['python', 'bài tập nhóm', 'pogil'],
        'source': 'Calvin University — CS 108, Fall 2024',
        'license': 'Creative Commons BY-NC-SA 4.0',
        'page': 'https://cs.calvin.edu/courses/cs/108/24fa/',
    },
    {
        'author': 'phamthidung',
        'file': 'python-3.14-docs-text.zip',
        'url': 'https://docs.python.org/3.14/archives/python-3.14-docs-text.zip',
        'type': 'application/zip',
        'title': 'Tài liệu chính thức Python 3.14 (bản văn bản, nén ZIP)',
        'summary': 'Toàn bộ tài liệu chính thức của Python 3.14 dạng văn bản thuần: hướng dẫn nhập môn, '
                   'thư viện chuẩn, tham chiếu ngôn ngữ. Đọc được không cần mạng.',
        'category': 'Lập trình Python',
        'level': 'INTERMEDIATE',
        'tags': ['python', 'tài liệu chính thức', 'tham khảo'],
        'source': 'Python Software Foundation — docs.python.org',
        'license': 'PSF Documentation License (Python Software Foundation License)',
        'page': 'https://docs.python.org/3.14/download.html',
    },
    {
        'author': 'nguyenvanan',
        'file': 'MIT6_0001F16_Lec1.pdf',
        'url': 'https://ocw.mit.edu/courses/6-0001-introduction-to-computer-science-and-programming-in-python-fall-2016/'
               'e921a690079369751bcce3e34da6c6ee_MIT6_0001F16_Lec1.pdf',
        'type': 'application/pdf',
        'title': 'Bài giảng 1 — Nhập môn khoa học máy tính và lập trình Python (MIT 6.0001)',
        'summary': 'Bài giảng tiếng Anh đầu tiên của môn MIT 6.0001: máy tính làm việc thế nào, '
                   'kiểu dữ liệu, biểu thức và biến trong Python.',
        'category': 'Lập trình Python',
        'level': 'BEGINNER',
        'tags': ['python', 'mit', 'bài giảng'],
        'source': 'Ana Bell, Eric Grimson, John Guttag — MIT OpenCourseWare 6.0001 (Fall 2016)',
        'license': 'Creative Commons BY-NC-SA 4.0',
        'page': 'https://ocw.mit.edu/courses/6-0001-introduction-to-computer-science-and-programming-in-python-fall-2016/',
    },
    # ----- Bổ sung: đủ 8 loại file backend nhận (PDF, PPT, PPTX, DOCX, MD, TXT, ZIP, RAR) -----
    {
        'author': 'hoangminhduc',
        'file': 'MIT6_006S20_lec1.pdf',
        'url': 'https://ocw.mit.edu/courses/6-006-introduction-to-algorithms-spring-2020/'
               '477c78e0af2df61fa205bcc6cb613ceb_MIT6_006S20_lec1.pdf',
        'type': 'application/pdf',
        'title': 'Ghi chú bài giảng 1 — Nhập môn thuật toán (MIT 6.006, 2020)',
        'summary': 'Ghi chú bài giảng tiếng Anh mở đầu môn MIT 6.006: bài toán, thuật toán, tính đúng đắn, '
                   'hiệu năng và mô hình tính toán.',
        'category': 'Cấu trúc dữ liệu & giải thuật',
        'level': 'INTERMEDIATE',
        'tags': ['thuật toán', 'mit', 'bài giảng'],
        'source': 'Erik Demaine, Jason Ku, Justin Solomon — MIT OpenCourseWare 6.006 (Spring 2020)',
        'license': 'Creative Commons BY-NC-SA 4.0',
        'page': 'https://ocw.mit.edu/courses/6-006-introduction-to-algorithms-spring-2020/',
    },
    {
        'author': 'lyvanphong',
        'file': 'MIT6_042JF10_chap01.pdf',
        'url': 'https://ocw.mit.edu/courses/6-042j-mathematics-for-computer-science-fall-2010/'
               '7853d585044ef21bce5f48ce5fc89d28_MIT6_042JF10_chap01.pdf',
        'type': 'application/pdf',
        'title': 'Toán cho khoa học máy tính — Chương 1: Chứng minh (MIT 6.042J)',
        'summary': 'Chương đầu giáo trình Mathematics for Computer Science (tiếng Anh): mệnh đề, tiên đề, '
                   'các phương pháp chứng minh cơ bản.',
        'category': 'Toán rời rạc',
        'level': 'INTERMEDIATE',
        'tags': ['toán rời rạc', 'chứng minh', 'mit'],
        'source': 'Eric Lehman, Tom Leighton, Albert R. Meyer — MIT OpenCourseWare 6.042J (Fall 2010)',
        'license': 'Creative Commons BY-NC-SA 4.0',
        'page': 'https://ocw.mit.edu/courses/6-042j-mathematics-for-computer-science-fall-2010/',
    },
    {
        'author': 'phamthidung',
        'file': 'thinkpython2.pdf',
        'url': 'https://greenteapress.com/thinkpython2/thinkpython2.pdf',
        'type': 'application/pdf',
        'title': 'Sách Think Python (ấn bản 2) — Allen B. Downey',
        'summary': 'Giáo trình nhập môn lập trình Python bằng tiếng Anh, đi từ biến, hàm, vòng lặp '
                   'đến lớp và đối tượng, kèm bài tập mỗi chương.',
        'category': 'Lập trình Python',
        'level': 'BEGINNER',
        'tags': ['python', 'sách', 'nhập môn'],
        'source': 'Allen B. Downey — Green Tea Press',
        'license': 'Creative Commons BY-NC 3.0',
        'page': 'https://greenteapress.com/wp/think-python-2e/',
    },
    {
        'author': 'trinhthuytrang',
        'file': 'progit.pdf',
        'url': 'https://github.com/progit/progit2/releases/download/2.1.450/progit.pdf',
        'type': 'application/pdf',
        'title': 'Sách Pro Git (ấn bản 2) — Scott Chacon, Ben Straub',
        'summary': 'Sách tiếng Anh đầy đủ về Git: commit, nhánh, làm việc nhóm với remote, GitHub, '
                   'và cách Git lưu dữ liệu bên trong.',
        'category': 'Công nghệ phần mềm',
        'level': 'INTERMEDIATE',
        'tags': ['git', 'sách', 'làm việc nhóm'],
        'source': 'Scott Chacon, Ben Straub — git-scm.com/book',
        'license': 'Creative Commons BY-NC-SA 3.0',
        'page': 'https://git-scm.com/book/en/v2',
    },
    {
        'author': 'dangvanhung',
        'file': 'MIT8_02T_presentation_w09d1.ppt',
        'url': 'https://ocw.mit.edu/courses/8-02t-electricity-and-magnetism-spring-2005/'
               '4f3e08129c1cc8b6b9ba02909de18a37_presentati_w09d1.ppt',
        'type': 'application/vnd.ms-powerpoint',
        'title': 'Slide Điện và Từ trường — Định luật Faraday (MIT 8.02T, tuần 9)',
        'summary': 'Slide PowerPoint (định dạng .ppt cũ) bài giảng vật lý tiếng Anh về định luật cảm ứng Faraday.',
        'category': 'Khác',
        'level': 'INTERMEDIATE',
        'tags': ['vật lý', 'slide', 'mit'],
        'source': 'MIT OpenCourseWare 8.02T Electricity and Magnetism (Spring 2005)',
        'license': 'Creative Commons BY-NC-SA 4.0',
        'page': 'https://ocw.mit.edu/courses/8-02t-electricity-and-magnetism-spring-2005/',
    },
    {
        'author': 'buithilan',
        'file': 'MITES_S10S13_Week1.pptx',
        'url': 'https://ocw.mit.edu/courses/es-s10-drugs-and-the-brain-spring-2013/'
               'a21e07b0b1ad34bcdafe63579a149386_MITES_S10S13_Week1.pptx',
        'type': 'application/vnd.openxmlformats-officedocument.presentationml.presentation',
        'title': 'Slide tuần 1 — Thuốc và Não bộ (MIT ES.S10)',
        'summary': 'Slide bài giảng tiếng Anh tuần đầu của môn Drugs and the Brain: tế bào thần kinh '
                   'và cách thuốc tác động lên não.',
        'category': 'Khác',
        'level': 'BEGINNER',
        'tags': ['sinh học', 'slide', 'mit'],
        'source': 'MIT OpenCourseWare ES.S10 Drugs and the Brain (Spring 2013)',
        'license': 'Creative Commons BY-NC-SA 4.0',
        'page': 'https://ocw.mit.edu/courses/es-s10-drugs-and-the-brain-spring-2013/',
    },
    {
        'author': 'vuthiha',
        'file': 'mitcms_595_s24_ses1.pptx',
        'url': 'https://ocw.mit.edu/courses/cms-595-learning-media-and-technology-spring-2024/mitcms_595_s24_ses1.pptx',
        'type': 'application/vnd.openxmlformats-officedocument.presentationml.presentation',
        'title': 'Slide buổi 1 — Học tập, Truyền thông và Công nghệ (MIT CMS.595, 2024)',
        'summary': 'Slide buổi học đầu tiên (tiếng Anh) về cách con người học và vai trò của công nghệ '
                   'trong học tập.',
        'category': 'Kỹ năng học tập',
        'level': 'BEGINNER',
        'tags': ['học tập', 'công nghệ giáo dục', 'slide'],
        'source': 'MIT OpenCourseWare CMS.595 Learning, Media, and Technology (Spring 2024)',
        'license': 'Creative Commons BY-NC-SA 4.0',
        'page': 'https://ocw.mit.edu/courses/cms-595-learning-media-and-technology-spring-2024/',
    },
    {
        'author': 'doquangminh',
        'file': 'MIT6_033S18_Crit2Worksheet.docx',
        'url': 'https://ocw.mit.edu/courses/6-033-computer-system-engineering-spring-2018/'
               '4c7f271a57d11aabe20056c36c3143fc_MIT6_033S18_Crit2Worksheet.docx',
        'type': 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
        'title': 'Phiếu bài tập phân tích bài báo hệ thống (MIT 6.033)',
        'summary': 'Phiếu Word (tiếng Anh) hướng dẫn đọc và phân tích một bài báo về thiết kế hệ thống máy tính.',
        'category': 'Hệ điều hành',
        'level': 'ADVANCED',
        'tags': ['hệ thống máy tính', 'bài tập', 'mit'],
        'source': 'MIT OpenCourseWare 6.033 Computer System Engineering (Spring 2018)',
        'license': 'Creative Commons BY-NC-SA 4.0',
        'page': 'https://ocw.mit.edu/courses/6-033-computer-system-engineering-spring-2018/',
    },
    {
        'author': 'dangvanhung',
        'file': 'the-art-of-command-line.md',
        'url': 'https://raw.githubusercontent.com/jlevy/the-art-of-command-line/master/README.md',
        'type': 'text/markdown',
        'title': 'The Art of Command Line — Làm chủ dòng lệnh Linux',
        'summary': 'Tổng hợp mẹo dùng dòng lệnh (bash, xử lý văn bản, gỡ lỗi hệ thống) dạng Markdown, tiếng Anh.',
        'category': 'Hệ điều hành',
        'level': 'INTERMEDIATE',
        'tags': ['linux', 'dòng lệnh', 'bash'],
        'source': 'Joshua Levy và cộng đồng — github.com/jlevy/the-art-of-command-line',
        'license': 'Creative Commons BY-SA 4.0',
        'page': 'https://github.com/jlevy/the-art-of-command-line',
    },
    {
        'author': 'dangvanhung',
        'file': 'rfc791-internet-protocol.txt',
        'url': 'https://www.rfc-editor.org/rfc/rfc791.txt',
        'type': 'text/plain',
        'title': 'RFC 791 — Đặc tả giao thức Internet (IPv4)',
        'summary': 'Văn bản gốc (tiếng Anh) đặc tả giao thức IP phiên bản 4: định dạng gói tin, địa chỉ, '
                   'phân mảnh và TTL.',
        'category': 'Mạng máy tính',
        'level': 'ADVANCED',
        'tags': ['ipv4', 'rfc', 'giao thức'],
        'source': 'Jon Postel (USC/ISI) — RFC Editor',
        'license': 'Được phép sao chép nguyên văn (RFC Editor / IETF Trust)',
        'page': 'https://www.rfc-editor.org/info/rfc791',
    },
    {
        'author': 'doquangminh',
        'file': 'http-rfc-9110-9112.rar',
        # Gói RAR tự đóng từ 3 file RFC gốc (cần WinRAR: Rar.exe)
        'rar_of': ['https://www.rfc-editor.org/rfc/rfc9110.txt',
                   'https://www.rfc-editor.org/rfc/rfc9111.txt',
                   'https://www.rfc-editor.org/rfc/rfc9112.txt'],
        'type': 'application/vnd.rar',
        'title': 'Bộ đặc tả HTTP: RFC 9110, 9111, 9112 (nén RAR)',
        'summary': 'Ba văn bản chuẩn HTTP hiện hành (tiếng Anh): ngữ nghĩa HTTP, bộ nhớ đệm (caching) '
                   'và HTTP/1.1, nén chung một file RAR.',
        'category': 'Mạng máy tính',
        'level': 'ADVANCED',
        'tags': ['http', 'rfc', 'web'],
        'source': 'R. Fielding, M. Nottingham, J. Reschke (IETF) — RFC Editor',
        'license': 'IETF Trust Legal Provisions (được phép sao chép nguyên văn)',
        'page': 'https://www.rfc-editor.org/info/rfc9110',
    },
]

RAR_EXE = r'C:\Program Files\WinRAR\Rar.exe'


def download(doc, folder):
    """Tải file về thư mục (đã có thì bỏ qua)."""
    path = os.path.join(folder, doc['file'])
    if os.path.exists(path):
        return path
    if 'rar_of' in doc:
        # Tải từng phần rồi đóng gói RAR bằng WinRAR
        parts = []
        for url in doc['rar_of']:
            part = os.path.join(folder, url.rsplit('/', 1)[1])
            fetch(url, part)
            parts.append(part)
        subprocess.run([RAR_EXE, 'a', '-ep', '-m5', '-idq', path, *parts], check=True)
        return path
    fetch(doc['url'], path)
    return path


def fetch(url, path):
    if not os.path.exists(path):
        request = urllib.request.Request(url, headers={'User-Agent': 'Mozilla/5.0'})
        with urllib.request.urlopen(request) as response, open(path, 'wb') as out:
            out.write(response.read())


def description(doc):
    """Mô tả có ghi nguồn và giấy phép (giấy phép CC bắt buộc ghi nguồn)."""
    return (f"<p>{doc['summary']}</p>"
            f"<p><strong>Nguồn:</strong> {doc['source']}<br>"
            f"<strong>Giấy phép:</strong> {doc['license']}<br>"
            f"<strong>Trang gốc:</strong> <a href=\"{doc['page']}\">{doc['page']}</a></p>"
            "<p>Knowledge Hub chia sẻ lại nguyên bản, không chỉnh sửa nội dung.</p>")


def main():
    parser = argparse.ArgumentParser(description='Đưa tài liệu mở từ internet vào Knowledge Hub')
    parser.add_argument('--folder', default='web-docs', help='Thư mục chứa file tải về')
    parser.add_argument('--api', default='http://localhost:8080/api')
    args = parser.parse_args()
    sys.stdout.reconfigure(encoding='utf-8')
    os.makedirs(args.folder, exist_ok=True)

    api = Api(args.api)
    categories = category_ids(api)
    admin = api.post('/auth/login', {'username': ADMIN_USERNAME, 'password': ADMIN_PASSWORD})['accessToken']

    titles = set()
    for doc in WEB_DOCUMENTS:
        path = download(doc, args.folder)
        token = api.post('/auth/login', {'username': doc['author'], 'password': DEMO_PASSWORD})['accessToken']
        titles.add(doc['title'])
        if doc['title'] in my_document_titles(api, token):
            print(f"  (bỏ qua, đã có) {doc['file']}")
            continue

        metadata = {
            'title': doc['title'],
            'summary': doc['summary'],
            'description': description(doc),
            'categoryId': categories[doc['category']],
            'level': doc['level'],
            'accessType': 'FREE',
            'tags': doc['tags'],
        }
        with open(path, 'rb') as f:
            body, content_type = multipart(
                {'metadata': (json.dumps(metadata).encode('utf-8'), 'application/json')},
                'file', doc['file'], f.read(), doc['type'])
        api.call('POST', '/documents', token=token, raw=body, content_type=content_type)
        print(f"  đã đăng {doc['file']} ({os.path.getsize(path) // 1024} KB)")

    # Quản trị viên duyệt
    pending = api.get('/admin/documents?status=PENDING&size=30', admin)
    approved = 0
    for item in pending['content']:
        if item['document']['title'] in titles:
            api.post(f"/admin/documents/{item['document']['id']}/review",
                     {'version': item['version'], 'action': 'APPROVE', 'note': None}, admin)
            approved += 1
    print(f'  {approved} tài liệu được duyệt')


if __name__ == '__main__':
    main()
