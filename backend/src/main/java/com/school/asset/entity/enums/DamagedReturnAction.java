// backend/src/main/java/com/school/asset/entity/enums/DamagedReturnAction.java
package com.school.asset.entity.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum DamagedReturnAction {
    RECORD_ONLY(
            "Lưu báo hỏng & cách ly chờ kiểm tra",
            "Khóa thiết bị ở trạng thái Hỏng và mở phiếu báo hỏng để Tổ Thiết bị kiểm tra kỹ thuật."
    ),
    CREATE_REPAIR(
            "Chuyển thẳng sang Tạo phiếu sửa chữa",
            "Lưu nhận trả, mở báo hỏng và chuyển ngay tới màn hình tạo phiếu sửa chữa / bảo hành."
    ),
    PROPOSE_DISPOSAL(
            "Gửi đề xuất Thanh lý trình BGH",
            "Lưu nhận trả, mở báo hỏng và tự động lập đề xuất Thanh lý chờ Ban giám hiệu phê duyệt."
    );

    private final String label;
    private final String description;
}
