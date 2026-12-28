<#
.SYNOPSIS
  Kiểm thử tự động các tính năng đã làm: đăng nhập, đổi mật khẩu, phân quyền, đặt lịch,
  xác nhận/đổi/hủy lịch, check-in, cấp số thứ tự, (tùy chọn) đặt trùng đồng thời.

.EXAMPLE
  powershell -ExecutionPolicy Bypass -File .\test-all.ps1
  powershell -ExecutionPolicy Bypass -File .\test-all.ps1 -WalkInPatientId 6 -WalkInDepartmentId 2 -Concurrency

.NOTES
  Điều kiện: ứng dụng đang chạy; đã nạp seed_1..seed_3 (mật khẩu mọi tài khoản 123456);
  application.properties có app.checkin.same-day-only=false.
  Script tự tạo dữ liệu riêng (không phụ thuộc lịch hẹn mẫu của seed) nên chạy lại được nhiều lần;
  muốn sạch hoàn toàn thì chạy đoạn SQL reset trong hướng dẫn.
#>
param(
    [string]$Base = "http://localhost:8080",
    [string]$Password = "123456",
    [long]$WalkInPatientId = 0,
    [long]$WalkInDepartmentId = 0,
    [switch]$Concurrency
)

$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Net.Http
$script:client = New-Object System.Net.Http.HttpClient
$script:client.Timeout = [TimeSpan]::FromSeconds(30)
$script:pass = 0
$script:fail = 0

# ----------------------------------------------------------------------------- hàm trợ giúp

function New-Req($method, $path, $token, $body) {
    $m = New-Object System.Net.Http.HttpMethod -ArgumentList $method
    $req = New-Object System.Net.Http.HttpRequestMessage -ArgumentList $m, ($Base + $path)
    if ($token) {
        $req.Headers.Authorization = New-Object System.Net.Http.Headers.AuthenticationHeaderValue -ArgumentList "Bearer", $token
    }
    if ($null -ne $body) {
        $json = $body | ConvertTo-Json -Compress -Depth 5
        $req.Content = New-Object System.Net.Http.StringContent -ArgumentList $json, ([Text.Encoding]::UTF8), "application/json"
    }
    return $req
}

# Đọc phản hồi bằng UTF-8 (tránh lỗi font tiếng Việt của Windows PowerShell 5.1)
function Read-Res($resp) {
    $bytes = $resp.Content.ReadAsByteArrayAsync().GetAwaiter().GetResult()
    $text = [Text.Encoding]::UTF8.GetString($bytes)
    $obj = $null
    $items = @()
    if ($text) {
        try { $obj = ConvertFrom-Json -InputObject $text } catch { }
        if ($text.TrimStart().StartsWith("[")) {
            $items = @($obj | Where-Object { $null -ne $_ })
        }
    }
    return [pscustomobject]@{ Status = [int]$resp.StatusCode; Body = $obj; Items = $items; Text = $text }
}

function Call($method, $path, $token = $null, $body = $null) {
    $req = New-Req $method $path $token $body
    $resp = $script:client.SendAsync($req).GetAwaiter().GetResult()
    return Read-Res $resp
}

function Check($name, $ok, $detail = "") {
    if ($ok) {
        $script:pass++
        Write-Host ("  PASS  " + $name) -ForegroundColor Green
    } else {
        $script:fail++
        $extra = ""
        if ($detail) { $extra = "  -> " + $detail }
        Write-Host ("  FAIL  " + $name + $extra) -ForegroundColor Red
    }
}

function Expect($name, $res, [int]$status) {
    $ok = ($res.Status -eq $status)
    $detail = ""
    if (-not $ok) { $detail = "mong đợi $status, nhận $($res.Status): $($res.Text)" }
    Check $name $ok $detail
}

function Section($title) {
    Write-Host ""
    Write-Host ("=== " + $title) -ForegroundColor Cyan
}

function Login($email, $pw = $Password) {
    return Call POST "/api/auth/login" $null @{ email = $email; password = $pw }
}

function Token($email) {
    $r = Login $email
    if ($r.Status -ne 200) {
        throw "Không đăng nhập được $email (HTTP $($r.Status)). Đã nạp seed_3 và ứng dụng đang chạy chưa?"
    }
    return $r.Body.accessToken
}

function Summary {
    Write-Host ""
    $color = "Red"
    if ($script:fail -eq 0) { $color = "Green" }
    Write-Host ("KẾT QUẢ: {0} đạt, {1} lỗi" -f $script:pass, $script:fail) -ForegroundColor $color
}

# ----------------------------------------------------------------------------- kịch bản

try {
    Write-Host "Kiểm thử trên $Base"
    $tAdmin = Token "admin@hc.vn"
    $tLetan = Token "letan1@hc.vn"
    $tDoctor = Token "bs.noi1@hc.vn"
    $tBn1 = Token "bn1@mail.com"
    $tBn2 = Token "bn2@mail.com"
    $meBn1 = (Call GET "/api/auth/me" $tBn1).Body
    $meBn2 = (Call GET "/api/auth/me" $tBn2).Body
    $meDoc = (Call GET "/api/auth/me" $tDoctor).Body

    # ------------------------------------------------------------------ A
    Section "A. Đăng nhập và xác thực"
    $r = Login "bn1@mail.com"
    Expect "Đăng nhập đúng -> 200" $r 200
    Check "Có accessToken, tokenType = Bearer" ($r.Body.accessToken -and $r.Body.tokenType -eq "Bearer")
    Check "Vai trò PATIENT và có patientId" ($r.Body.user.role -eq "PATIENT" -and $r.Body.user.patientId)
    Check "Phản hồi không lộ passHash" ($null -eq $r.Body.user.passHash)
    Expect "Sai mật khẩu -> 401" (Login "bn1@mail.com" "sai-mat-khau") 401
    Expect "Email không tồn tại -> 401" (Login "khong-co@mail.com") 401
    Expect "Thử SQL injection ở email -> 401 (không lỗi 500)" (Login "' OR '1'='1") 401
    Expect "Body rỗng -> 400" (Call POST "/api/auth/login" $null @{}) 400
    Expect "Không có token -> 401" (Call GET "/api/appointments") 401
    Expect "GET /api/auth/me không token -> 401" (Call GET "/api/auth/me") 401
    $bad = $tBn1.Substring(0, $tBn1.Length - 2) + "xx"
    Expect "Token bị sửa chữ ký -> 401" (Call GET "/api/auth/me" $bad) 401
    Check "/api/auth/me trả đúng người" ($meBn1.email -eq "bn1@mail.com")

    # ------------------------------------------------------------------ B
    Section "B. Đổi mật khẩu (dùng bn5@mail.com)"
    $cur = $null
    foreach ($p in @("123456", "Tam12345678", "Tam87654321")) {
        if ((Login "bn5@mail.com" $p).Status -eq 200) { $cur = $p; break }
    }
    if (-not $cur) {
        Check "Đăng nhập bn5" $false "không khớp mật khẩu nào, hãy reset mật khẩu bn5 bằng SQL trong hướng dẫn"
    } else {
        $new = "Tam12345678"
        if ($cur -eq "Tam12345678") { $new = "Tam87654321" }
        $t5 = (Login "bn5@mail.com" $cur).Body.accessToken
        Expect "Sai mật khẩu hiện tại -> 400" (Call POST "/api/auth/change-password" $t5 @{ currentPassword = "sai-mat-khau"; newPassword = $new }) 400
        Expect "Mật khẩu mới quá ngắn -> 400" (Call POST "/api/auth/change-password" $t5 @{ currentPassword = $cur; newPassword = "123" }) 400
        Expect "Mật khẩu mới trùng mật khẩu cũ -> 400" (Call POST "/api/auth/change-password" $t5 @{ currentPassword = $cur; newPassword = $cur }) 400
        Expect "Đổi mật khẩu hợp lệ -> 204" (Call POST "/api/auth/change-password" $t5 @{ currentPassword = $cur; newPassword = $new }) 204
        Expect "Mật khẩu cũ không đăng nhập được -> 401" (Login "bn5@mail.com" $cur) 401
        Expect "Mật khẩu mới đăng nhập được -> 200" (Login "bn5@mail.com" $new) 200
    }

    # ------------------------------------------------------------------ C
    Section "C. Phân quyền theo vai trò"
    $r = Call GET "/api/admin/users" $tAdmin
    Expect "ADMIN xem danh sách tài khoản -> 200" $r 200
    Check "Danh sách tài khoản không lộ hash mật khẩu" ($r.Text -notmatch "pass_?hash")
    Expect "RECEPTIONIST xem danh sách tài khoản -> 403" (Call GET "/api/admin/users" $tLetan) 403
    Expect "DOCTOR xem danh sách tài khoản -> 403" (Call GET "/api/admin/users" $tDoctor) 403
    Expect "PATIENT xem danh sách tài khoản -> 403" (Call GET "/api/admin/users" $tBn1) 403

    # ------------------------------------------------------------------ D
    Section "D. Khung giờ trống"
    $day = (Get-Date).AddDays(1).ToString("yyyy-MM-dd")
    Expect "Không có token -> 401" (Call GET "/api/slots/available?date=$day") 401
    $r = Call GET "/api/slots/available?date=$day" $tBn1
    Expect "Xem khung giờ trống ngày mai -> 200" $r 200
    $slots = @($r.Items)
    Check "Có ít nhất 8 khung giờ trống" ($slots.Count -ge 8) "chỉ có $($slots.Count) khung, kiểm tra seed_3 (lịch bác sĩ)"
    if ($slots.Count -lt 8) { Summary; exit 1 }

    # Chọn slot: s1 + sOverlap cùng giờ khác bác sĩ; s3 khác giờ
    $grp = $slots | Group-Object { "$($_.startAt)" } | Where-Object { $_.Count -ge 2 } | Select-Object -First 1
    if ($grp) {
        $s1 = $grp.Group[0]
        $sOverlap = $grp.Group[1]
    } else {
        $s1 = $slots[0]
        $sOverlap = $null
    }
    $s3 = $slots | Where-Object { "$($_.startAt)" -ne "$($s1.startAt)" } | Select-Object -First 1
    $sameDept = @($slots | Where-Object { $_.departmentId -eq $s1.departmentId -and $_.slotId -ne $s1.slotId })
    if ($sameDept.Count -lt 1) { Check "Có slot thứ hai cùng khoa" $false; Summary; exit 1 }
    $fb = $sameDept[0]

    # ------------------------------------------------------------------ E
    Section "E. Đặt, xác nhận, đổi và hủy lịch"
    $r = Call POST "/api/appointments" $tBn1 @{ patientId = $meBn1.patientId; slotId = $s1.slotId; reason = "Đau đầu, sốt nhẹ" }
    Expect "Bệnh nhân đặt lịch cho chính mình -> 201" $r 201
    Check "Trạng thái ban đầu PENDING" ($r.Body.status -eq "PENDING")
    Check "Bác sĩ được suy ra từ khung giờ" ($r.Body.doctorId -eq $s1.doctorId)
    $a1 = $r.Body
    Expect "Người khác đặt cùng khung giờ -> 409" (Call POST "/api/appointments" $tBn2 @{ patientId = $meBn2.patientId; slotId = $s1.slotId }) 409
    Expect "Bệnh nhân đặt hộ người khác -> 403" (Call POST "/api/appointments" $tBn1 @{ patientId = $meBn2.patientId; slotId = $s3.slotId }) 403
    if ($sOverlap) {
        Expect "Đặt khung giờ trùng giờ với lịch đã có -> 409" (Call POST "/api/appointments" $tBn1 @{ patientId = $meBn1.patientId; slotId = $sOverlap.slotId }) 409
    }
    Expect "Thiếu slotId -> 400" (Call POST "/api/appointments" $tBn1 @{ patientId = $meBn1.patientId }) 400
    Expect "slotId không tồn tại -> 404" (Call POST "/api/appointments" $tBn1 @{ patientId = $meBn1.patientId; slotId = 999999999 }) 404
    Expect "Bác sĩ đặt lịch -> 403" (Call POST "/api/appointments" $tDoctor @{ patientId = $meBn1.patientId; slotId = $s3.slotId }) 403
    Expect "Không có token -> 401" (Call POST "/api/appointments" $null @{ patientId = 1; slotId = 1 }) 401

    $r = Call GET "/api/appointments" $tBn1
    Check "Bệnh nhân chỉ thấy lịch của mình" (@($r.Items | Where-Object { $_.patientId -ne $meBn1.patientId }).Count -eq 0)
    $r = Call GET "/api/appointments?patientId=$($meBn2.patientId)" $tBn1
    Check "Cố tình lọc theo bệnh nhân khác vẫn chỉ thấy lịch của mình" (@($r.Items | Where-Object { $_.patientId -ne $meBn1.patientId }).Count -eq 0)
    $r = Call GET "/api/appointments" $tDoctor
    Check "Bác sĩ chỉ thấy lịch của mình" (@($r.Items | Where-Object { $_.doctorId -ne $meDoc.employeeId }).Count -eq 0)
    Expect "Nhân viên xem toàn bộ lịch hẹn -> 200" (Call GET "/api/appointments" $tLetan) 200
    Expect "Bệnh nhân khác xem lịch này -> 404" (Call GET "/api/appointments/$($a1.id)" $tBn2) 404

    Expect "Bệnh nhân xác nhận lịch -> 403" (Call POST "/api/appointments/$($a1.id)/confirm" $tBn1) 403
    $r = Call POST "/api/appointments/$($a1.id)/confirm" $tLetan
    Expect "Lễ tân xác nhận -> 200" $r 200
    Check "Trạng thái CONFIRMED" ($r.Body.status -eq "CONFIRMED")
    Expect "Xác nhận lần hai -> 409" (Call POST "/api/appointments/$($a1.id)/confirm" $tLetan) 409

    $r = Call POST "/api/appointments/$($a1.id)/reschedule" $tBn1 @{ newSlotId = $s3.slotId; reason = "Bận việc" }
    Expect "Đổi lịch sang khung giờ khác -> 200" $r 200
    $a1b = $r.Body
    Check "Lịch mới trỏ về lịch cũ (rescheduledFromId)" ($a1b.rescheduledFromId -eq $a1.id)
    Check "Lịch mới giữ trạng thái CONFIRMED" ($a1b.status -eq "CONFIRMED")
    Check "Lịch cũ chuyển CANCELLED" ((Call GET "/api/appointments/$($a1.id)" $tBn1).Body.status -eq "CANCELLED")
    $free = @((Call GET "/api/slots/available?date=$day" $tBn1).Items | Where-Object { $_.slotId -eq $s1.slotId })
    Check "Khung giờ cũ được trả về trống" ($free.Count -eq 1)

    Expect "Bệnh nhân khác hủy lịch -> 404" (Call POST "/api/appointments/$($a1b.id)/cancel" $tBn2 @{ reason = "x" }) 404
    Expect "Hủy không có lý do -> 400" (Call POST "/api/appointments/$($a1b.id)/cancel" $tBn1 @{}) 400
    $r = Call POST "/api/appointments/$($a1b.id)/cancel" $tBn1 @{ reason = "Không thể đến" }
    Expect "Bệnh nhân hủy lịch của mình -> 200" $r 200
    Check "Trạng thái CANCELLED" ($r.Body.status -eq "CANCELLED")
    Expect "Hủy lại lịch đã hủy -> 409" (Call POST "/api/appointments/$($a1b.id)/cancel" $tBn1 @{ reason = "lần hai" }) 409
    $free = @((Call GET "/api/slots/available?date=$day" $tBn1).Items | Where-Object { $_.slotId -eq $s3.slotId })
    Check "Khung giờ sau khi hủy được trả về trống" ($free.Count -eq 1)

    # ------------------------------------------------------------------ F
    Section "F. Check-in và số thứ tự"
    $b1 = (Call POST "/api/appointments" $tBn1 @{ patientId = $meBn1.patientId; slotId = $s1.slotId; reason = "Khám tổng quát" }).Body
    $r = Call POST "/api/appointments" $tLetan @{ patientId = $meBn2.patientId; slotId = $fb.slotId; reason = "Ho kéo dài" }
    Expect "Lễ tân đặt lịch hộ bệnh nhân -> 201" $r 201
    $b2 = $r.Body
    Expect "Check-in lịch chưa xác nhận (PENDING) -> 409" (Call POST "/api/checkins" $tLetan @{ appointmentId = $b2.id }) 409
    Call POST "/api/appointments/$($b1.id)/confirm" $tLetan | Out-Null
    Call POST "/api/appointments/$($b2.id)/confirm" $tLetan | Out-Null

    Expect "Bệnh nhân tự check-in -> 403" (Call POST "/api/checkins" $tBn1 @{ appointmentId = $b1.id }) 403
    Expect "Không có token -> 401" (Call POST "/api/checkins" $null @{ appointmentId = $b1.id }) 401
    Expect "Lịch hẹn không tồn tại -> 404" (Call POST "/api/checkins" $tLetan @{ appointmentId = 999999999 }) 404
    Expect "Gửi cả appointmentId lẫn patientId -> 400" (Call POST "/api/checkins" $tLetan @{ appointmentId = $b1.id; patientId = $meBn1.patientId }) 400
    Expect "Không gửi gì -> 400" (Call POST "/api/checkins" $tLetan @{}) 400

    $r = Call POST "/api/checkins" $tLetan @{ appointmentId = $b1.id }
    Expect "Lễ tân check-in theo lịch hẹn -> 201" $r 201
    $c1 = $r.Body
    Check "Lượt khám ở trạng thái WAITING, arrivalType APPOINTMENT" ($c1.visit.status -eq "WAITING" -and $c1.visit.arrivalType -eq "APPOINTMENT")
    Check "Mã số thứ tự đúng dạng KHOA-001" ($c1.ticket.ticketCode -match '^[A-Z]+-\d{3}$') "ticketCode = $($c1.ticket.ticketCode)"
    Check "Số thứ tự ở trạng thái WAITING, ưu tiên NORMAL" ($c1.ticket.status -eq "WAITING" -and $c1.ticket.priority -eq "NORMAL")
    Check "Lịch hẹn chuyển CHECKED_IN" ((Call GET "/api/appointments/$($b1.id)" $tLetan).Body.status -eq "CHECKED_IN")

    $r = Call POST "/api/checkins" $tLetan @{ appointmentId = $b2.id }
    Expect "Check-in bệnh nhân thứ hai cùng khoa -> 201" $r 201
    $c2 = $r.Body
    Check "Cùng khoa" ($c2.ticket.departmentId -eq $c1.ticket.departmentId)
    Check "Số thứ tự liên tiếp (không trùng, không nhảy cóc)" ($c2.ticket.ticketNumber -eq $c1.ticket.ticketNumber + 1) "$($c1.ticket.ticketCode) rồi $($c2.ticket.ticketCode)"
    Expect "Check-in lại cùng lịch hẹn -> 409" (Call POST "/api/checkins" $tLetan @{ appointmentId = $b1.id }) 409

    $r = Call GET "/api/visits/$($c1.visit.id)" $tBn1
    Expect "Bệnh nhân xem lượt khám của mình -> 200" $r 200
    Check "Kèm đúng số thứ tự" ($r.Body.ticket.ticketCode -eq $c1.ticket.ticketCode)
    Expect "Bệnh nhân khác xem lượt khám đó -> 404" (Call GET "/api/visits/$($c1.visit.id)" $tBn2) 404
    Expect "Bác sĩ xem lượt khám -> 403" (Call GET "/api/visits/$($c1.visit.id)" $tDoctor) 403
    $r = Call GET "/api/visits" $tLetan
    Expect "Lễ tân xem danh sách lượt khám hôm nay -> 200" $r 200
    Check "Danh sách có lượt khám vừa tạo" (@($r.Items | Where-Object { $_.id -eq $c1.visit.id }).Count -eq 1)
    Expect "Bệnh nhân xem danh sách lượt khám -> 403" (Call GET "/api/visits" $tBn1) 403

    # Quy tắc: bệnh nhân đang có lượt khám mở thì không check-in thêm; thất bại phải hoàn tác trọn vẹn
    $b3 = (Call POST "/api/appointments" $tBn1 @{ patientId = $meBn1.patientId; slotId = $s3.slotId; reason = "Tái khám" }).Body
    Call POST "/api/appointments/$($b3.id)/confirm" $tLetan | Out-Null
    Expect "Bệnh nhân đang có lượt khám mở, check-in thêm -> 409" (Call POST "/api/checkins" $tLetan @{ appointmentId = $b3.id }) 409
    Check "Check-in thất bại thì lịch hẹn vẫn CONFIRMED (transaction hoàn tác)" ((Call GET "/api/appointments/$($b3.id)" $tLetan).Body.status -eq "CONFIRMED")

    if ($WalkInPatientId -gt 0 -and $WalkInDepartmentId -gt 0) {
        $r = Call POST "/api/checkins" $tLetan @{ patientId = $WalkInPatientId; departmentId = $WalkInDepartmentId }
        Expect "Check-in khách vãng lai -> 201" $r 201
        if ($r.Status -eq 201) {
            Check "arrivalType = WALK_IN, không gắn lịch hẹn" ($r.Body.visit.arrivalType -eq "WALK_IN" -and $null -eq $r.Body.visit.appointmentId)
        }
        Expect "Khoa không tồn tại -> 404" (Call POST "/api/checkins" $tLetan @{ patientId = $WalkInPatientId; departmentId = 999999 }) 404
    } else {
        Write-Host "  (bỏ qua test vãng lai: chạy thêm -WalkInPatientId <id> -WalkInDepartmentId <id>)" -ForegroundColor Yellow
    }

    # ------------------------------------------------------------------ G
    if ($Concurrency) {
        Section "G. Hai người cùng đặt một khung giờ (kiểm tra chống đặt trùng)"
        $used = @("$($s1.startAt)", "$($s3.startAt)", "$($fb.startAt)")
        for ($i = 1; $i -le 5; $i++) {
            $cand = $slots | Where-Object { $used -notcontains "$($_.startAt)" } | Select-Object -First 1
            if (-not $cand) { Write-Host "  hết khung giờ để thử" -ForegroundColor Yellow; break }
            $used += "$($cand.startAt)"
            $reqA = New-Req POST "/api/appointments" $tBn1 @{ patientId = $meBn1.patientId; slotId = $cand.slotId }
            $reqB = New-Req POST "/api/appointments" $tBn2 @{ patientId = $meBn2.patientId; slotId = $cand.slotId }
            $t1 = $script:client.SendAsync($reqA)
            $t2 = $script:client.SendAsync($reqB)
            [System.Threading.Tasks.Task]::WaitAll([System.Threading.Tasks.Task[]]@($t1, $t2))
            $x = Read-Res $t1.Result
            $y = Read-Res $t2.Result
            $codes = (@($x.Status, $y.Status) | Sort-Object) -join ","
            Check "Vòng $i : gửi đồng thời, đúng 1 thành công và 1 bị từ chối ($codes)" ($codes -eq "201,409") "kết quả $codes (201,201 = đặt trùng!)"
        }
    }
}
catch {
    Write-Host ("LỖI KHI CHẠY: " + $_.Exception.Message) -ForegroundColor Red
    $script:fail++
}

Summary
if ($script:fail -gt 0) { exit 1 }
