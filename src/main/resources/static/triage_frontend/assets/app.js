import * as O from "react";
import * as f from "react/jsx-runtime";
import { createRoot as oc } from "react-dom/client";

const STATUS_LABELS = {
  PENDING: "Chờ xác nhận",
  CONFIRMED: "Đã xác nhận",
  CHECKED_IN: "Đã check-in",
  COMPLETED: "Hoàn tất",
  CANCELLED: "Đã hủy",
  NO_SHOW: "Vắng mặt",
  WAITING: "Đang chờ",
  CALLED: "Đã gọi",
  IN_PROGRESS: "Đang khám",
  SKIPPED: "Bỏ qua",
};

const STATUS_BADGE_CLASS = {
  PENDING: "warn",
  WAITING: "warn",
  CALLED: "warn",
  CANCELLED: "no",
  NO_SHOW: "no",
  SKIPPED: "no",
  CHECKED_IN: "ok",
  COMPLETED: "ok",
  IN_PROGRESS: "ok",
};

const ROLE_LABELS = {
  ADMIN: "Quản trị viên",
  RECEPTIONIST: "Lễ tân",
  DOCTOR: "Bác sĩ",
  PATIENT: "Bệnh nhân",
};

const pad2 = (n) => String(n).padStart(2, "0");

const formatDateISO = (d) =>
  `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`;

const dateOffsetISO = (offsetDays) => {
  const d = new Date();
  d.setDate(d.getDate() + offsetDays);
  return formatDateISO(d);
};

const formatTimeVN = (val) =>
  new Date(val).toLocaleTimeString("vi-VN", {
    hour: "2-digit",
    minute: "2-digit",
  });

const formatDateTimeVN = (val) =>
  new Date(val).toLocaleString("vi-VN", {
    dateStyle: "short",
    timeStyle: "short",
  });

const toOptionalNumber = (val) =>
  val === "" || val == null ? undefined : Number(val);

const StatusTag = ({ s }) =>
  f.jsx("span", {
    className: "tag " + (STATUS_BADGE_CLASS[s] || ""),
    children: STATUS_LABELS[s] || s,
  });

let authToken = localStorage.getItem("tok");

async function apiRequest(method, url, body) {
  const res = await fetch(url, {
    method,
    headers: {
      ...(body ? { "Content-Type": "application/json" } : {}),
      ...(authToken ? { Authorization: "Bearer " + authToken } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });

  const rawText = await res.text();
  let data = null;
  try {
    data = rawText ? JSON.parse(rawText) : null;
  } catch {}

  if (res.status === 401 && authToken && url !== "/api/auth/login") {
    localStorage.clear();
    location.reload();
  }

  if (!res.ok) {
    throw new Error(data?.error?.message || "Lỗi " + res.status);
  }

  return data;
}

function DataTable({ heads, rows }) {
  if (!rows.length) {
    return f.jsx("div", {
      className: "card mute",
      children: "Chưa có dữ liệu.",
    });
  }

  return f.jsxs("table", {
    children: [
      f.jsx("thead", {
        children: f.jsx("tr", {
          children: heads.map((h) => f.jsx("th", { children: h }, h)),
        }),
      }),
      f.jsx("tbody", {
        children: rows.map((row, rIdx) =>
          f.jsx(
            "tr",
            {
              children: row.map((cell, cIdx) =>
                f.jsx("td", { children: cell }, cIdx)
              ),
            },
            rIdx
          )
        ),
      }),
    ],
  });
}

function LoginView({ onLogin, toast }) {
  const [email, setEmail] = O.useState("");
  const [password, setPassword] = O.useState("");

  const handleSubmit = async (e) => {
    e.preventDefault();
    try {
      const res = await apiRequest("POST", "/api/auth/login", {
        email: email.trim(),
        password,
      });
      authToken = res.accessToken;
      localStorage.setItem("tok", authToken);
      localStorage.setItem("me", JSON.stringify(res.user));
      onLogin(res.user);
    } catch (err) {
      toast(err.message, true);
    }
  };

  return f.jsx("div", {
    className: "login",
    children: f.jsxs("form", {
      className: "card",
      onSubmit: handleSubmit,
      children: [
        f.jsx("h2", { children: "✚ Phòng khám Đa khoa" }),
        f.jsx("p", {
          className: "mute",
          children: "Tiếp nhận & phân luồng bệnh nhân",
        }),
        f.jsxs("label", {
          children: [
            "Email",
            f.jsx("input", {
              type: "email",
              required: true,
              value: email,
              onChange: (e) => setEmail(e.target.value),
            }),
          ],
        }),
        f.jsx("br", {}),
        f.jsxs("label", {
          children: [
            "Mật khẩu",
            f.jsx("input", {
              type: "password",
              required: true,
              value: password,
              onChange: (e) => setPassword(e.target.value),
            }),
          ],
        }),
        f.jsx("br", {}),
        f.jsx("button", { style: { width: "100%" }, children: "Đăng nhập" }),
        f.jsx("p", {
          className: "mute",
          style: { fontSize: 12 },
          children:
            "Thử: letan1@hc.vn · bn1@mail.com · bs.noi1@hc.vn (mật khẩu 123456)",
        }),
      ],
    }),
  });
}

function BookingView({ me, toast }) {
  const [date, setDate] = O.useState(dateOffsetISO(1));
  const [slots, setSlots] = O.useState([]);
  const isStaff = me.role !== "PATIENT";

  const loadSlots = () =>
    apiRequest("GET", "/api/slots/available?date=" + date)
      .then(setSlots)
      .catch((err) => toast(err.message, true));

  O.useEffect(() => {
    loadSlots();
  }, []);

  const handleBook = async (slot) => {
    const patientId = isStaff ? Number(prompt("Mã bệnh nhân:")) : me.patientId;
    if (!patientId) return;
    const reason = prompt("Lý do khám (triệu chứng chính):") || "";

    try {
      await apiRequest("POST", "/api/appointments", {
        patientId,
        slotId: slot.slotId,
        reason,
      });
      toast("Đặt lịch thành công");
      loadSlots();
    } catch (err) {
      toast(err.message, true);
    }
  };

  return f.jsxs(f.Fragment, {
    children: [
      f.jsx("h2", { children: "Đặt lịch khám" }),
      f.jsxs("div", {
        className: "card row",
        children: [
          f.jsxs("label", {
            children: [
              "Ngày khám",
              f.jsx("input", {
                type: "date",
                value: date,
                onChange: (e) => setDate(e.target.value),
              }),
            ],
          }),
          f.jsx("button", { onClick: loadSlots, children: "Tìm khung giờ" }),
        ],
      }),
      f.jsx("div", {
        className: "grid",
        children: slots.map((slot) =>
          f.jsxs(
            "div",
            {
              className: "card",
              children: [
                f.jsxs("b", {
                  children: [
                    formatTimeVN(slot.startAt),
                    " – ",
                    formatTimeVN(slot.endAt),
                  ],
                }),
                f.jsx("div", { children: slot.doctorName }),
                f.jsxs("small", {
                  className: "mute",
                  children: [slot.departmentName, " · ", slot.roomName],
                }),
                f.jsx("br", {}),
                f.jsx("button", {
                  className: "sm",
                  style: { marginTop: 8 },
                  onClick: () => handleBook(slot),
                  children: "Đặt lịch",
                }),
              ],
            },
            slot.slotId
          )
        ),
      }),
      !slots.length &&
        f.jsx("p", {
          className: "mute",
          children: "Không còn khung giờ trống.",
        }),
    ],
  });
}

function AppointmentsView({ me, toast }) {
  const [items, setItems] = O.useState([]);
  const [statusFilter, setStatusFilter] = O.useState("");
  const canManage = me.role === "ADMIN" || me.role === "RECEPTIONIST";

  const loadAppointments = () =>
    apiRequest(
      "GET",
      "/api/appointments" + (statusFilter ? "?status=" + statusFilter : "")
    )
      .then(setItems)
      .catch((err) => toast(err.message, true));

  O.useEffect(() => {
    loadAppointments();
  }, []);

  const runAction = (requestFn, successMsgFn) => async () => {
    try {
      const res = await requestFn();
      toast(successMsgFn(res));
      loadAppointments();
    } catch (err) {
      toast(err.message, true);
    }
  };

  return f.jsxs(f.Fragment, {
    children: [
      f.jsx("h2", {
        children: me.role === "PATIENT" ? "Lịch hẹn của tôi" : "Lịch hẹn",
      }),
      f.jsxs("div", {
        className: "card row",
        children: [
          f.jsxs("label", {
            children: [
              "Trạng thái",
              f.jsxs("select", {
                value: statusFilter,
                onChange: (e) => setStatusFilter(e.target.value),
                children: [
                  f.jsx("option", { value: "", children: "Tất cả" }),
                  [
                    "PENDING",
                    "CONFIRMED",
                    "CHECKED_IN",
                    "COMPLETED",
                    "CANCELLED",
                    "NO_SHOW",
                  ].map((st) =>
                    f.jsx(
                      "option",
                      { value: st, children: STATUS_LABELS[st] },
                      st
                    )
                  ),
                ],
              }),
            ],
          }),
          f.jsx("button", { onClick: loadAppointments, children: "Lọc" }),
        ],
      }),
      f.jsx(DataTable, {
        heads: ["Giờ khám", "Bệnh nhân", "Bác sĩ · Khoa", "Trạng thái", ""],
        rows: items.map((appt) => [
          formatDateTimeVN(appt.startAt),
          appt.patientName,
          `${appt.doctorName} · ${appt.departmentName || ""}`,
          f.jsx(StatusTag, { s: appt.status }),
          f.jsxs(f.Fragment, {
            children: [
              canManage &&
                appt.status === "PENDING" &&
                f.jsx("button", {
                  className: "sm",
                  onClick: runAction(
                    () => apiRequest("POST", `/api/appointments/${appt.id}/confirm`),
                    () => "Đã xác nhận"
                  ),
                  children: "Xác nhận",
                }),
              canManage &&
                appt.status === "CONFIRMED" &&
                f.jsx("button", {
                  className: "sm",
                  onClick: runAction(
                    () =>
                      apiRequest("POST", "/api/checkins", {
                        appointmentId: appt.id,
                      }),
                    (res) => "Số thứ tự: " + res.ticket.ticketCode
                  ),
                  children: "Check-in",
                }),
              me.role !== "DOCTOR" &&
                ["PENDING", "CONFIRMED"].includes(appt.status) &&
                f.jsx("button", {
                  className: "sm ghost",
                  onClick: runAction(
                    () =>
                      apiRequest("POST", `/api/appointments/${appt.id}/cancel`, {
                        reason: prompt("Lý do hủy:") || "Không nêu lý do",
                      }),
                    () => "Đã hủy"
                  ),
                  children: "Hủy",
                }),
            ],
          }),
        ]),
      }),
    ],
  });
}

function ReceptionView({ toast, openIntake }) {
  const [date, setDate] = O.useState(formatDateISO(new Date()));
  const [visits, setVisits] = O.useState([]);
  const [walkIn, setWalkIn] = O.useState({ patientId: "", departmentId: "" });

  const loadVisits = () =>
    apiRequest("GET", "/api/visits?date=" + date)
      .then(setVisits)
      .catch((err) => toast(err.message, true));

  O.useEffect(() => {
    loadVisits();
  }, []);

  const handleWalkInCheckin = async () => {
    try {
      const res = await apiRequest("POST", "/api/checkins", {
        patientId: Number(walkIn.patientId),
        departmentId: Number(walkIn.departmentId),
      });
      toast("Số thứ tự: " + res.ticket.ticketCode);
      loadVisits();
    } catch (err) {
      toast(err.message, true);
    }
  };

  const handleViewTicket = async (visitId) => {
    try {
      const res = await apiRequest("GET", "/api/visits/" + visitId);
      toast("Số thứ tự: " + (res.ticket?.ticketCode || "—"));
    } catch (err) {
      toast(err.message, true);
    }
  };

  return f.jsxs(f.Fragment, {
    children: [
      f.jsx("h2", { children: "Tiếp nhận & số thứ tự" }),
      f.jsxs("div", {
        className: "card row",
        children: [
          f.jsxs("label", {
            children: [
              "Ngày",
              f.jsx("input", {
                type: "date",
                value: date,
                onChange: (e) => setDate(e.target.value),
              }),
            ],
          }),
          f.jsx("button", { onClick: loadVisits, children: "Xem" }),
        ],
      }),
      f.jsxs("div", {
        className: "card row",
        children: [
          f.jsxs("label", {
            children: [
              "Mã bệnh nhân (vãng lai)",
              f.jsx("input", {
                value: walkIn.patientId,
                onChange: (e) =>
                  setWalkIn({ ...walkIn, patientId: e.target.value }),
              }),
            ],
          }),
          f.jsxs("label", {
            children: [
              "Mã khoa tiếp nhận",
              f.jsx("input", {
                value: walkIn.departmentId,
                onChange: (e) =>
                  setWalkIn({ ...walkIn, departmentId: e.target.value }),
              }),
            ],
          }),
          f.jsx("button", {
            onClick: handleWalkInCheckin,
            children: "Tiếp nhận",
          }),
        ],
      }),
      f.jsx(DataTable, {
        heads: [
          "Mã",
          "Giờ đến",
          "Bệnh nhân",
          "Khoa",
          "Hình thức",
          "Trạng thái",
          "",
        ],
        rows: visits.map((v) => [
          v.id,
          formatTimeVN(v.checkinAt),
          v.patientName,
          v.departmentName,
          v.arrivalType === "WALK_IN" ? "Vãng lai" : "Có lịch hẹn",
          f.jsx(StatusTag, { s: v.status }),
          f.jsxs(f.Fragment, {
            children: [
              f.jsx("button", {
                className: "sm ghost",
                onClick: () => handleViewTicket(v.id),
                children: "Xem số",
              }),
              f.jsx("button", {
                className: "sm",
                onClick: () => openIntake(v.id),
                children: "Nhập triệu chứng",
              }),
            ],
          }),
        ]),
      }),
    ],
  });
}

function IntakeView({ visitId, toast }) {
  const [id, setId] = O.useState(visitId || "");
  const [symptom, setSymptom] = O.useState({
    chiefComplaint: "",
    onset: "",
    durationHours: "",
    painScore: "",
  });
  const [vitals, setVitals] = O.useState({
    temperatureC: "",
    heartRate: "",
    systolicBp: "",
    diastolicBp: "",
    respRate: "",
    spo2: "",
  });
  const [history, setHistory] = O.useState({ s: [], v: [] });

  const loadIntake = async () => {
    if (!id) return;
    try {
      const [s, v] = await Promise.all([
        apiRequest("GET", `/api/visits/${id}/symptoms`),
        apiRequest("GET", `/api/visits/${id}/vitals`),
      ]);
      setHistory({ s, v });
    } catch (err) {
      toast(err.message, true);
    }
  };

  O.useEffect(() => {
    loadIntake();
  }, [id]);

  const saveSymptom = async () => {
    try {
      await apiRequest("POST", `/api/visits/${id}/symptoms`, {
        chiefComplaint: symptom.chiefComplaint,
        onset: symptom.onset || undefined,
        durationHours: toOptionalNumber(symptom.durationHours),
        painScore: toOptionalNumber(symptom.painScore),
      });
      toast("Đã lưu triệu chứng");
      loadIntake();
    } catch (err) {
      toast(err.message, true);
    }
  };

  const saveVitals = async () => {
    try {
      const payload = {};
      Object.keys(vitals).forEach((key) => {
        if (vitals[key] !== "") payload[key] = Number(vitals[key]);
      });
      await apiRequest("POST", `/api/visits/${id}/vitals`, payload);
      toast("Đã lưu sinh hiệu");
      loadIntake();
    } catch (err) {
      toast(err.message, true);
    }
  };

  const renderField = ({ state, setState, field, label }) =>
    f.jsxs("label", {
      children: [
        label,
        f.jsx("input", {
          value: state[field],
          onChange: (e) => setState({ ...state, [field]: e.target.value }),
        }),
      ],
    });

  return f.jsxs(f.Fragment, {
    children: [
      f.jsx("h2", { children: "Triệu chứng & sinh hiệu" }),
      f.jsx("div", {
        className: "card",
        children: f.jsxs("label", {
          children: [
            "Mã lượt khám",
            f.jsx("input", {
              value: id,
              onChange: (e) => setId(e.target.value),
            }),
          ],
        }),
      }),
      f.jsxs("div", {
        className: "card",
        children: [
          f.jsx("h3", { children: "Triệu chứng" }),
          f.jsxs("label", {
            children: [
              "Lý do khám / triệu chứng chính",
              f.jsx("textarea", {
                rows: "3",
                value: symptom.chiefComplaint,
                onChange: (e) =>
                  setSymptom({ ...symptom, chiefComplaint: e.target.value }),
              }),
            ],
          }),
          f.jsxs("div", {
            className: "row",
            children: [
              renderField({
                state: symptom,
                setState: setSymptom,
                field: "onset",
                label: "Khởi phát",
              }),
              renderField({
                state: symptom,
                setState: setSymptom,
                field: "durationHours",
                label: "Kéo dài (giờ)",
              }),
              renderField({
                state: symptom,
                setState: setSymptom,
                field: "painScore",
                label: "Điểm đau 0-10",
              }),
              f.jsx("button", { onClick: saveSymptom, children: "Lưu" }),
            ],
          }),
        ],
      }),
      f.jsxs("div", {
        className: "card",
        children: [
          f.jsx("h3", { children: "Sinh hiệu (nhân viên)" }),
          f.jsxs("div", {
            className: "row",
            children: [
              renderField({
                state: vitals,
                setState: setVitals,
                field: "temperatureC",
                label: "Nhiệt độ °C",
              }),
              renderField({
                state: vitals,
                setState: setVitals,
                field: "heartRate",
                label: "Nhịp tim",
              }),
              renderField({
                state: vitals,
                setState: setVitals,
                field: "systolicBp",
                label: "HA tâm thu",
              }),
              renderField({
                state: vitals,
                setState: setVitals,
                field: "diastolicBp",
                label: "HA tâm trương",
              }),
              renderField({
                state: vitals,
                setState: setVitals,
                field: "respRate",
                label: "Nhịp thở",
              }),
              renderField({
                state: vitals,
                setState: setVitals,
                field: "spo2",
                label: "SpO2 %",
              }),
              f.jsx("button", { onClick: saveVitals, children: "Lưu" }),
            ],
          }),
        ],
      }),
      f.jsx(DataTable, {
        heads: ["Triệu chứng đã ghi", "Nguồn", "Lúc"],
        rows: history.s.map((item) => [
          item.chiefComplaint,
          item.source,
          formatDateTimeVN(item.createdAt),
        ]),
      }),
    ],
  });
}

function QueueView({ me, toast }) {
  const [summary, setSummary] = O.useState([]);
  const [deptFilter, setDeptFilter] = O.useState("");
  const [tickets, setTickets] = O.useState([]);

  const loadQueue = async () => {
    try {
      const [sum, list] = await Promise.all([
        apiRequest("GET", "/api/queues/summary"),
        apiRequest(
          "GET",
          "/api/queues" + (deptFilter ? "?departmentId=" + deptFilter : "")
        ),
      ]);
      setSummary(sum);
      setTickets(list);
    } catch (err) {
      toast(err.message, true);
    }
  };

  O.useEffect(() => {
   // loadQueue();
  }, [deptFilter]);

  const handleTicketAction = (ticketId, action, payload) => async () => {
    try {
      await apiRequest(
        "POST",
        `/api/queues/tickets/${ticketId}/${action}`,
        payload
      );
      loadQueue();
    } catch (err) {
      toast(err.message, true);
    }
  };

  return f.jsxs(f.Fragment, {
    children: [
      f.jsx("h2", { children: "Hàng đợi theo khoa" }),
      f.jsx(DataTable, {
        heads: ["Khoa", "Đang chờ", "Đã gọi", "Đang khám"],
        rows: summary.map((row) => [
          f.jsx("a", {
            href: "#",
            onClick: (e) => {
              e.preventDefault();
              setDeptFilter(row.departmentId);
            },
            children: row.name,
          }),
          row.waiting,
          row.called,
          row.inProgress,
        ]),
      }),
      f.jsxs("h3", {
        children: [
          "Danh sách ",
          deptFilter ? "(khoa " + deptFilter + ")" : "(tất cả khoa)",
          " ",
          f.jsx("button", {
            className: "sm ghost",
            onClick: () => setDeptFilter(""),
            children: "Tất cả",
          }),
          " ",
          f.jsx("button", {
            className: "sm",
            onClick: loadQueue,
            children: "Làm mới",
          }),
        ],
      }),
      f.jsx(DataTable, {
        heads: ["Số", "Bệnh nhân", "Khoa", "Ưu tiên", "Trạng thái", ""],
        rows: tickets.map((t) => [
          f.jsx("b", { children: t.ticketCode }),
          t.patientName,
          t.departmentName,
          f.jsx("span", {
            className: "tag " + (t.priority === "URGENT" ? "no" : ""),
            children: t.priority,
          }),
          f.jsx(StatusTag, { s: t.status }),
          f.jsxs(f.Fragment, {
            children: [
              t.status === "WAITING" &&
                f.jsx("button", {
                  className: "sm",
                  onClick: handleTicketAction(t.ticketId, "call"),
                  children: "Gọi số",
                }),
              t.status === "CALLED" &&
                f.jsx("button", {
                  className: "sm",
                  onClick: handleTicketAction(t.ticketId, "start"),
                  children: "Vào khám",
                }),
              t.status === "IN_PROGRESS" &&
                f.jsx("button", {
                  className: "sm",
                  onClick: handleTicketAction(t.ticketId, "complete"),
                  children: "Hoàn tất",
                }),
              ["WAITING", "CALLED"].includes(t.status) &&
                f.jsxs(f.Fragment, {
                  children: [
                    f.jsx("button", {
                      className: "sm ghost",
                      onClick: handleTicketAction(t.ticketId, "skip"),
                      children: "Bỏ qua",
                    }),
                    f.jsx("button", {
                      className: "sm ghost",
                      onClick: () => {
                        const toDepartmentId = Number(
                          prompt("Chuyển sang mã khoa:")
                        );
                        const reason = prompt("Lý do chuyển khoa:");
                        if (toDepartmentId && reason) {
                          handleTicketAction(t.ticketId, "transfer", {
                            toDepartmentId,
                            reason,
                          })();
                        }
                      },
                      children: "Chuyển khoa",
                    }),
                  ],
                }),
            ],
          }),
        ]),
      }),
    ],
  });
}

function TriageRulesView({ toast }) {
  const [form, setForm] = O.useState({
    text: "",
    ageYears: "",
    temperatureC: "",
    heartRate: "",
    systolicBp: "",
    diastolicBp: "",
    respRate: "",
    spo2: "",
    painScore: "",
  });
  const [result, setResult] = O.useState(null);

  const evaluate = async () => {
    try {
      const payload = { text: form.text };
      Object.keys(form).forEach((key) => {
        if (key !== "text" && form[key] !== "") {
          payload[key] = Number(form[key]);
        }
      });
      setResult(await apiRequest("POST", "/api/ai/rules/evaluate", payload));
    } catch (err) {
      toast(err.message, true);
    }
  };

  const renderNumberInput = ({ field, label }) =>
    f.jsxs("label", {
      children: [
        label,
        f.jsx("input", {
          value: form[field],
          onChange: (e) => setForm({ ...form, [field]: e.target.value }),
        }),
      ],
    });

  return f.jsxs(f.Fragment, {
    children: [
      f.jsx("h2", { children: "Phân luồng (quy tắc cảnh báo)" }),
      f.jsx("p", {
        className: "mute",
        children:
          "Gợi ý hỗ trợ tiếp nhận, không phải chẩn đoán. Nhân viên y tế quyết định cuối cùng.",
      }),
      f.jsxs("div", {
        className: "card",
        children: [
          f.jsxs("label", {
            children: [
              "Mô tả triệu chứng",
              f.jsx("textarea", {
                rows: "3",
                value: form.text,
                onChange: (e) => setForm({ ...form, text: e.target.value }),
                placeholder:
                  "Ví dụ: Không sốt, đau ngực trái, vã mồ hôi",
              }),
            ],
          }),
          f.jsxs("div", {
            className: "row",
            children: [
              renderNumberInput({ field: "ageYears", label: "Tuổi" }),
              renderNumberInput({ field: "temperatureC", label: "Nhiệt độ" }),
              renderNumberInput({ field: "heartRate", label: "Nhịp tim" }),
              renderNumberInput({ field: "systolicBp", label: "HA tâm thu" }),
              renderNumberInput({
                field: "diastolicBp",
                label: "HA tâm trương",
              }),
              renderNumberInput({ field: "respRate", label: "Nhịp thở" }),
              renderNumberInput({ field: "spo2", label: "SpO2" }),
              renderNumberInput({ field: "painScore", label: "Điểm đau" }),
              f.jsx("button", { onClick: evaluate, children: "Đánh giá" }),
            ],
          }),
        ],
      }),
      result &&
        f.jsxs("div", {
          className: "card",
          children: [
            f.jsxs("h3", {
              children: ["Kết quả (quy tắc v", result.ruleVersion, ")"],
            }),
            f.jsx("p", {
              children: f.jsx("span", {
                className:
                  "tag " + (result.route === "URGENT_REVIEW" ? "no" : "ok"),
                children:
                  result.route === "URGENT_REVIEW"
                    ? "CẦN NHÂN VIÊN XEM NGAY"
                    : "Định tuyến thường",
              }),
            }),
            f.jsxs("p", {
              className: "mute",
              children: ["Văn bản chuẩn hóa: ", result.normalizedText || "—"],
            }),
            f.jsxs("p", {
              children: [
                "Triệu chứng: ",
                result.symptoms.length
                  ? result.symptoms.map((sym, idx) =>
                      f.jsxs(
                        "span",
                        {
                          className: "tag " + (sym.negated ? "neg" : ""),
                          style: { marginRight: 6 },
                          children: [
                            sym.nameVi,
                            sym.negated ? " (phủ định)" : "",
                          ],
                        },
                        idx
                      )
                    )
                  : f.jsx("span", {
                      className: "mute",
                      children: "không nhận diện được",
                    }),
              ],
            }),
            result.hits.map((hit) =>
              f.jsxs(
                "p",
                {
                  children: [
                    f.jsxs("b", {
                      className: "bad",
                      children: ["[", hit.ruleId, "] ", hit.title],
                    }),
                    f.jsx("br", {}),
                    f.jsx("small", {
                      className: "mute",
                      children: hit.evidence,
                    }),
                  ],
                },
                hit.ruleId
              )
            ),
            !!result.missingInfo.length &&
              f.jsxs("p", {
                className: "mute",
                children: ["Thiếu thông tin: ", result.missingInfo.join(", ")],
              }),
          ],
        }),
    ],
  });
}

function AccountView({ toast }) {
  const [pwd, setPwd] = O.useState({ currentPassword: "", newPassword: "" });

  const handleChangePassword = async () => {
    try {
      await apiRequest("POST", "/api/auth/change-password", pwd);
      toast("Đã đổi mật khẩu");
      setPwd({ currentPassword: "", newPassword: "" });
    } catch (err) {
      toast(err.message, true);
    }
  };

  return f.jsxs(f.Fragment, {
    children: [
      f.jsx("h2", { children: "Hồ sơ của tôi" }),
      f.jsxs("div", {
        className: "card row",
        children: [
          f.jsxs("label", {
            children: [
              "Mật khẩu hiện tại",
              f.jsx("input", {
                type: "password",
                value: pwd.currentPassword,
                onChange: (e) =>
                  setPwd({ ...pwd, currentPassword: e.target.value }),
              }),
            ],
          }),
          f.jsxs("label", {
            children: [
              "Mật khẩu mới (từ 8 ký tự)",
              f.jsx("input", {
                type: "password",
                value: pwd.newPassword,
                onChange: (e) => setPwd({ ...pwd, newPassword: e.target.value }),
              }),
            ],
          }),
          f.jsx("button", {
            onClick: handleChangePassword,
            children: "Đổi mật khẩu",
          }),
        ],
      }),
    ],
  });
}

function App() {
  const [me, setMe] = O.useState(() =>
    JSON.parse(localStorage.getItem("me") || "null")
  );
  const [tab, setTab] = O.useState("");
  const [toastState, setToastState] = O.useState(null);
  const [intakeVisitId, setIntakeVisitId] = O.useState("");

  const showToast = (text, err) => {
    setToastState({ text, err });
    setTimeout(() => setToastState(null), 3500);
  };

  if (!me) {
    return f.jsxs(f.Fragment, {
      children: [
        f.jsx(LoginView, {
          onLogin: (user) => {
            setMe(user);
            setTab("");
          },
          toast: showToast,
        }),
        toastState &&
          f.jsx("div", {
            className: "toast " + (toastState.err ? "err" : ""),
            children: toastState.text,
          }),
      ],
    });
  }

  const isStaff = me.role === "ADMIN" || me.role === "RECEPTIONIST";
  const navItems = [
    me.role !== "DOCTOR" && ["book", "🗓 Đặt lịch khám"],
    ["appts", "📋 Lịch hẹn"],
    isStaff && ["reception", "🎫 Tiếp nhận"],
    me.role !== "DOCTOR" && ["intake", "🩺 Triệu chứng & sinh hiệu"],
    me.role !== "PATIENT" && ["queue", "👥 Hàng đợi"],
    me.role !== "PATIENT" && ["triage", "⚠️ Phân luồng"],
    ["account", "🙂 Hồ sơ"],
  ].filter(Boolean);

  const activeTab = navItems.find(([key]) => key === tab)
    ? tab
    : navItems[0][0];

  const views = {
    book: f.jsx(BookingView, { me, toast: showToast }),
    appts: f.jsx(AppointmentsView, { me, toast: showToast }),
    reception: f.jsx(ReceptionView, {
      toast: showToast,
      openIntake: (id) => {
        setIntakeVisitId(id);
        setTab("intake");
      },
    }),
    intake: f.jsx(
      IntakeView,
      { visitId: intakeVisitId, toast: showToast },
      intakeVisitId
    ),
    queue: f.jsx(QueueView, { me, toast: showToast }),
    triage: f.jsx(TriageRulesView, { toast: showToast }),
    account: f.jsx(AccountView, { toast: showToast }),
  };

  return f.jsxs("div", {
    className: "app",
    children: [
      f.jsxs("aside", {
        children: [
          f.jsx("div", { className: "brand", children: "✚ Phòng khám" }),
          f.jsx("nav", {
            children: navItems.map(([key, label]) =>
              f.jsx(
                "button",
                {
                  className: key === activeTab ? "on" : "",
                  onClick: () => setTab(key),
                  children: label,
                },
                key
              )
            ),
          }),
        ],
      }),
      f.jsxs("section", {
        children: [
          f.jsxs("header", {
            children: [
              f.jsxs("span", {
                children: [me.fullName || me.email, " · ", ROLE_LABELS[me.role]],
              }),
              f.jsx("button", {
                className: "ghost",
                onClick: () => {
                  localStorage.clear();
                  authToken = null;
                  setMe(null);
                },
                children: "Đăng xuất",
              }),
            ],
          }),
          f.jsx("main", { children: views[activeTab] }),
        ],
      }),
      toastState &&
        f.jsx("div", {
          className: "toast " + (toastState.err ? "err" : ""),
          children: toastState.text,
        }),
    ],
  });
}

oc(document.getElementById("root")).render(f.jsx(App, {}));
