# Nguồn các tài liệu lấy từ internet

Các file dưới đây được đưa vào thư viện bằng `scripts/import_web_documents.py`, giữ nguyên bản gốc.
Mô tả của từng tài liệu trên web cũng ghi nguồn và giấy phép. Danh sách phủ đủ 8 loại file backend nhận:
PDF, PPT, PPTX, DOCX, MD, TXT, ZIP, RAR.

| Loại | File | Tác giả / Nguồn | Giấy phép |
|---|---|---|---|
| PDF | `MIT6_0001F16_Lec1.pdf` | Ana Bell, Eric Grimson, John Guttag — [MIT OCW 6.0001](https://ocw.mit.edu/courses/6-0001-introduction-to-computer-science-and-programming-in-python-fall-2016/) | CC BY-NC-SA 4.0 |
| PDF | `MIT6_006S20_lec1.pdf` | Erik Demaine, Jason Ku, Justin Solomon — [MIT OCW 6.006](https://ocw.mit.edu/courses/6-006-introduction-to-algorithms-spring-2020/) | CC BY-NC-SA 4.0 |
| PDF | `MIT6_042JF10_chap01.pdf` | Lehman, Leighton, Meyer — [MIT OCW 6.042J](https://ocw.mit.edu/courses/6-042j-mathematics-for-computer-science-fall-2010/) | CC BY-NC-SA 4.0 |
| PDF | `thinkpython2.pdf` | Allen B. Downey — [Green Tea Press](https://greenteapress.com/wp/think-python-2e/) | CC BY-NC 3.0 |
| PDF | `progit.pdf` | Scott Chacon, Ben Straub — [git-scm.com/book](https://git-scm.com/book/en/v2) | CC BY-NC-SA 3.0 |
| PPT | `MIT8_02T_presentation_w09d1.ppt` | [MIT OCW 8.02T](https://ocw.mit.edu/courses/8-02t-electricity-and-magnetism-spring-2005/) | CC BY-NC-SA 4.0 |
| PPTX | `KITE-OpenCL-course.pptx` | Simon McIntosh-Smith, Tom Deakin (University of Bristol) — [HandsOnOpenCL Lecture Slides](https://github.com/HandsOnOpenCL/Lecture-Slides) | CC BY 3.0 |
| PPTX | `MITES_S10S13_Week1.pptx` | [MIT OCW ES.S10](https://ocw.mit.edu/courses/es-s10-drugs-and-the-brain-spring-2013/) | CC BY-NC-SA 4.0 |
| PPTX | `mitcms_595_s24_ses1.pptx` | [MIT OCW CMS.595](https://ocw.mit.edu/courses/cms-595-learning-media-and-technology-spring-2024/) | CC BY-NC-SA 4.0 |
| DOCX | `POGIL.docx` | Calvin University — [CS 108, Fall 2024](https://cs.calvin.edu/courses/cs/108/24fa/) | CC BY-NC-SA 4.0 |
| DOCX | `MIT6_033S18_Crit2Worksheet.docx` | [MIT OCW 6.033](https://ocw.mit.edu/courses/6-033-computer-system-engineering-spring-2018/) | CC BY-NC-SA 4.0 |
| MD | `the-art-of-command-line.md` | Joshua Levy — [the-art-of-command-line](https://github.com/jlevy/the-art-of-command-line) | CC BY-SA 4.0 |
| TXT | `rfc791-internet-protocol.txt` | Jon Postel — [RFC 791](https://www.rfc-editor.org/info/rfc791) | Sao chép nguyên văn (RFC Editor) |
| ZIP | `python-3.14-docs-text.zip` | Python Software Foundation — [docs.python.org](https://docs.python.org/3.14/download.html) | PSF License |
| RAR | `http-rfc-9110-9112.rar` | IETF — [RFC 9110](https://www.rfc-editor.org/info/rfc9110), 9111, 9112 (tự đóng gói RAR bằng WinRAR) | IETF Trust Legal Provisions |

Giấy phép NC (phi thương mại) chỉ cho phép dùng trong dự án học tập, không dùng cho mục đích thương mại.

Cách chạy (backend đang chạy, đã chạy `seed_demo_data.py` trước; file RAR cần WinRAR):

```
python scripts/import_web_documents.py --folder web-docs
```
