package com.triage.triage_backend.triage;

import com.triage.triage_backend.triage.TriageModel.Hit;
import java.util.List;

/**
 * F22: cổng kiểm soát (check_triage_route). Chia ca thành hai luồng dựa HOÀN TOÀN vào kết quả quy tắc:
 *  - URGENT_REVIEW : có ít nhất một dấu hiệu cảnh báo -> nhân viên phải xem NGAY
 *  - NORMAL_ROUTING: không có dấu hiệu cảnh báo     -> định tuyến thường
 *
 * Hai điều bắt buộc theo đề (được bảo đảm ở các bước sau):
 *  1. MỌI ca, kể cả NORMAL_ROUTING, đều phải qua nhân viên xác nhận/ghi đè (human-in-the-loop);
 *     hệ thống không tự đưa bệnh nhân vào hàng đợi.
 *  2. Luồng này KHÔNG phụ thuộc LLM: dù Agent hay LLM nói gì cũng không hạ được mức khẩn cấp
 *     mà quy tắc đã xác định.
 */
public final class TriageGate {

    public static final String URGENT = "URGENT_REVIEW";
    public static final String NORMAL = "NORMAL_ROUTING";

    private TriageGate() { }

    public static String checkTriageRoute(List<Hit> hits) {
        return hits == null || hits.isEmpty() ? NORMAL : URGENT;
    }
}
