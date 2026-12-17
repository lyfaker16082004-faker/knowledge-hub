import Icon from "../../shared/components/ui/Icon";

/* Trang Giới thiệu (#about): mục tiêu và các tính năng chính của Knowledge Hub. */

export default function AboutPage() {
  return (
    <>
      <section className="about-hero">
        <span className="hero-eyebrow">
          <span />
          CÂU CHUYỆN CỦA KNOWLEDGE HUB
        </span>
        <h1>
          Tri thức trở nên ý nghĩa hơn
          <br />
          khi được <em>chia sẻ.</em>
        </h1>
        <p>
          Chúng tôi xây dựng một không gian để việc tìm tài liệu, học điều mới
          và giữ lại kiến thức hữu ích trở nên gần gũi hơn mỗi ngày.
        </p>
        <div className="about-art" aria-hidden="true">
          <span>
            <Icon name="book" size={42} />
          </span>
          <i />
          <span>
            <Icon name="users" size={42} />
          </span>
          <i />
          <span>
            <Icon name="spark" size={42} />
          </span>
        </div>
      </section>
      <section className="about-story public-section">
        <div>
          <span className="section-kicker">VÌ SAO CÓ KHÔNG GIAN NÀY?</span>
          <h2>
            Một nơi để bắt đầu.
            <br />
            Một nơi để quay lại.
          </h2>
        </div>
        <div>
          <p>
            Giữa rất nhiều nội dung, đôi khi điều khó nhất là tìm được một tài
            liệu phù hợp với điều mình đang cần học.
          </p>
          <p>
            Knowledge Hub kết nối thư viện tài liệu với góc học tập cá nhân: bạn
            có thể tìm theo chủ đề, xem nội dung giới thiệu, lưu để đọc sau và
            tìm lại những tài liệu đã tải.
          </p>
          <p>
            Chúng tôi bắt đầu bằng những tài liệu thực hành ngắn về lập trình,
            cơ sở dữ liệu và phương pháp học. Từng bước nhỏ, được lưu giữ có chủ
            đích, sẽ tạo nên một hành trình học tập rõ ràng hơn.
          </p>
        </div>
      </section>
      <section className="public-section">
        <div className="section-heading">
          <div>
            <span className="section-kicker">
              NHỮNG ĐIỀU CHÚNG TÔI THEO ĐUỔI
            </span>
            <h2>Học hỏi theo cách gần gũi hơn</h2>
          </div>
        </div>
        <div className="values-grid">
          {[
            {
              icon: "book",
              title: "Dễ tiếp cận",
              text: "Thông tin rõ ràng, chủ đề dễ tìm và tài liệu miễn phí để bạn bắt đầu.",
            },
            {
              icon: "bookmark",
              title: "Có hệ thống",
              text: "Lưu lại điều quan tâm và tìm lại tài liệu đã tải trong cùng một không gian.",
            },
            {
              icon: "users",
              title: "Tôn trọng người học",
              text: "Hiển thị rõ tài liệu miễn phí hay dành cho tài khoản Pro, để bạn chủ động lựa chọn.",
            },
          ].map((item, index) => (
            <article key={item.title}>
              <span className="value-number">0{index + 1}</span>
              <span className="tile-icon purple">
                <Icon name={item.icon} size={25} />
              </span>
              <h3>{item.title}</h3>
              <p>{item.text}</p>
            </article>
          ))}
        </div>
      </section>
      <section className="about-bottom">
        <span className="section-kicker">MỞ MỘT TRANG MỚI HÔM NAY</span>
        <h2>Điều bạn muốn học đang ở đâu đó phía trước.</h2>
        <a className="button primary" href="#documents">
          Bắt đầu khám phá
          <Icon name="arrow" size={17} />
        </a>
      </section>
    </>
  );
}
