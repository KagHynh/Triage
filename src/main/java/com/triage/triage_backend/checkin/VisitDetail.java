package com.triage.triage_backend.checkin;

import com.triage.triage_backend.queue.TicketView;

/** Kết quả check-in và kết quả xem một lượt khám: lượt khám + số thứ tự hiện tại. */
public record VisitDetail(VisitView visit, TicketView ticket) { }
